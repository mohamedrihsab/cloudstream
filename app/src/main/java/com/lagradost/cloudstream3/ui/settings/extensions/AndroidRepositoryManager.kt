package com.lagradost.cloudstream3.ui.settings.extensions

import com.lagradost.cloudstream3.CloudStreamApp.Companion.getKey
import com.lagradost.cloudstream3.CommonActivity
import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.InternalAPI
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.cmap
import com.lagradost.cloudstream3.plugins.PLUGIN_VERSION_NOT_SET
import com.lagradost.cloudstream3.plugins.PluginData
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.PluginManager.deletePlugin
import com.lagradost.cloudstream3.plugins.PluginManager.getPluginPath
import com.lagradost.cloudstream3.plugins.PluginManager.unloadPlugin
import com.lagradost.cloudstream3.plugins.RepositoryManager.PREBUILT_REPOSITORIES
import com.lagradost.cloudstream3.plugins.RepositoryManager.addRepository
import com.lagradost.cloudstream3.plugins.RepositoryManager.convertRawGitUrl
import com.lagradost.cloudstream3.plugins.RepositoryManager.parseRepoUrl
import com.lagradost.cloudstream3.plugins.RepositoryManager.removeRepository
import com.lagradost.cloudstream3.plugins.SitePlugin
import com.lagradost.cloudstream3.ui.settings.ApkUpdater
import com.lagradost.cloudstream3.ui.settings.ApkUpdater.isFileDigest
import app.lumora.stream.viewmodels.DigestPair
import app.lumora.stream.viewmodels.Plugin
import app.lumora.stream.viewmodels.PluginDownloadSource
import app.lumora.stream.viewmodels.PluginInfo
import app.lumora.stream.viewmodels.PluginStatus
import app.lumora.stream.viewmodels.RepositoryInfo
import app.lumora.stream.viewmodels.RepositoryManager
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

@InternalAPI
object AndroidRepositoryManager : RepositoryManager {
    private val downloadSemaphore = Semaphore(4)

    fun RepositoryInfo.toData() =
        RepositoryData(
            name = name,
            url = url,
            iconUrl = iconUrl,
            description = description
        )

    fun RepositoryData.toInfo() =
        RepositoryInfo(
            name = name,
            url = url,
            iconUrl = iconUrl,
            description = description
        )

    override fun getRepositories(): List<RepositoryInfo> {
        return ((getKey<Array<RepositoryData>>(REPOSITORIES_KEY)
            ?: emptyArray()) + PREBUILT_REPOSITORIES).map { info ->
            info.toInfo()
        }
    }

    override suspend fun getPlugins(
        repository: RepositoryInfo,
        repositoryUuid: Uuid
    ): Pair<RepositoryInfo, List<Plugin>> =
        withContext(Dispatchers.IO) {
            val activity =
                CommonActivity.activity ?: throw ErrorLoadingException("No activity found")

            val url = parseRepoUrl(repository.url)
            if (url.isNullOrBlank()) {
                throw ErrorLoadingException(activity.getString(R.string.error_invalid_url))
            }

            val parsedRepository = com.lagradost.cloudstream3.plugins.RepositoryManager.parseRepository(url)
                ?: throw ErrorLoadingException(activity.getString(R.string.error_invalid_data))

            /**
             * No sane repository should be able to DDoS the app when navigating to settings, so
             * we cap the fetched lists safely instead of crashing the whole repository screen.
             * */
            val cappedPluginLists = parsedRepository.pluginLists.take(25)

            /** Add this as a new repository -> replaces the old data with new icon,name and description */
            addRepository(
                RepositoryData(
                    iconUrl = parsedRepository.iconUrl,
                    url = url,
                    name = parsedRepository.name,
                    description = parsedRepository.description
                )
            )

            val plugins = cappedPluginLists.cmap { pluginListUrl ->
                val resolvedListUrl = com.lagradost.cloudstream3.plugins.RepositoryManager.resolveUrl(url, pluginListUrl)
                val primaryListUrl = convertRawGitUrl(resolvedListUrl)
                val candidates = if (primaryListUrl != resolvedListUrl) {
                    listOf(primaryListUrl, resolvedListUrl)
                } else {
                    listOf(resolvedListUrl)
                }
                var parsedList: Array<SitePlugin>? = null
                for (candidate in candidates) {
                    val result = runCatching {
                        val listResponse = app.get(
                            url = candidate,
                            cacheTime = 15,
                            cacheUnit = TimeUnit.MINUTES
                        )
                        if (!listResponse.isSuccessful || listResponse.text.trimStart().startsWith("<")) null
                        else listResponse.parsedSafe<Array<SitePlugin>>()
                    }.getOrNull()
                    if (!result.isNullOrEmpty()) {
                        parsedList = result
                        break
                    }
                }
                resolvedListUrl to (parsedList ?: emptyArray())
            }.flatMap { (resolvedListUrl, plugins) ->
                plugins.map { plugin ->
                    val resolvedPluginUrl = com.lagradost.cloudstream3.plugins.RepositoryManager.resolveUrl(
                        resolvedListUrl,
                        plugin.url
                    )
                    val file = getPluginPath(
                        context = activity,
                        internalName = plugin.internalName,
                        repositoryUrl = url
                    )
                    val language = plugin.language?.trim()
                    Plugin(
                        info = PluginInfo(
                            name = plugin.name,
                            status = plugin.status,
                            internalName = plugin.internalName,
                            version = plugin.version,
                            tvTypes = plugin.tvTypes?.mapNotNull { runCatching { TvType.valueOf(it) }.getOrNull() }
                                ?.toPersistentList()
                                ?: persistentListOf(),
                            authors = plugin.authors.toPersistentList(),
                            iconUrl = plugin.iconUrl,
                            language = if (language.isNullOrBlank()) {
                                null
                            } else {
                                language
                            },
                            description = plugin.description,
                            repositoryUrl = plugin.repositoryUrl
                        ),
                        source = PluginDownloadSource(
                            size = plugin.fileSize,
                            repositoryUrl = url,
                            pluginUrl = resolvedPluginUrl,
                            internalName = plugin.internalName,
                            digest = DigestPair.parse(plugin.fileHash)
                        ),
                        status = PluginStatus.Idle,
                        downloadLocation = if (file.exists()) {
                            file.absolutePath
                        } else {
                            null
                        },
                        repository = repositoryUuid,
                    )
                }
            }

            val info = RepositoryInfo(
                iconUrl = parsedRepository.iconUrl,
                url = url,
                name = parsedRepository.name,
                description = parsedRepository.description,
            )
            info to plugins
        }

    override suspend fun downloadPlugin(
        source: PluginDownloadSource,
        downloadProgress: (Long, Long?) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val context = CommonActivity.activity
            ?: com.lagradost.cloudstream3.CloudStreamApp.context
            ?: throw ErrorLoadingException("No context found")
        val file = getPluginPath(
            context = context,
            internalName = source.internalName,
            repositoryUrl = source.repositoryUrl
        )

        /**
         * Skip re-downloading if the exact file digest is already on disk,
         * but still ensure the plugin is actually loaded into APIHolder.
         */
        if (isFileDigest(file, source.digest) &&
            com.lagradost.cloudstream3.plugins.RepositoryManager.isValidZipFile(file)
        ) {
            val loaded = PluginManager.loadPlugin(
                context = context,
                file = file,
                data = PluginData(
                    internalName = source.internalName,
                    url = source.pluginUrl,
                    isOnline = true,
                    filePath = file.absolutePath,
                    version = PLUGIN_VERSION_NOT_SET
                )
            )
            if (loaded) {
                com.lagradost.cloudstream3.MainActivity.afterPluginsLoadedEvent.invoke(false)
                return@withContext file.absolutePath
            }
        }

        val cleanUrl = source.pluginUrl.trim()
        val primaryUrl = convertRawGitUrl(cleanUrl)
        val candidates = if (primaryUrl != cleanUrl) listOf(primaryUrl, cleanUrl) else listOf(cleanUrl)

        downloadSemaphore.withPermit {
            var lastError: Throwable? = null
            var downloaded = false

            for (candidate in candidates) {
                val tempFile = File.createTempFile(file.name, ".tmp", context.cacheDir)
                try {
                    val response = app.get(candidate)
                    if (!response.isSuccessful) {
                        response.okhttpResponse.close()
                        throw ErrorLoadingException("HTTP ${response.code} downloading ${source.internalName}")
                    }

                    tempFile.outputStream().use { writeStream ->
                        response.body.use { body ->
                            val readStream = body.byteStream()
                            ApkUpdater.transfer(
                                writeStream = writeStream,
                                readStream = readStream,
                                length = source.size,
                                downloadProgress = downloadProgress,
                                digest = source.digest
                            )
                        }
                    }

                    if (!com.lagradost.cloudstream3.plugins.RepositoryManager.isValidZipFile(tempFile)) {
                        throw ErrorLoadingException("Invalid extension archive for ${source.internalName}")
                    }

                    // Always load the plugin
                    unloadPlugin(file.absolutePath)

                    if (file.exists() && !file.canWrite()) {
                        file.setWritable(true)
                    }
                    file.delete()
                    file.parentFile?.mkdirs()

                    try {
                        Files.move(
                            tempFile.toPath(),
                            file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(
                            tempFile.toPath(),
                            file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                        )
                    }
                    downloaded = true
                    break
                } catch (t: Throwable) {
                    tempFile.delete()
                    lastError = t
                }
            }

            if (!downloaded) {
                throw lastError ?: ErrorLoadingException("Failed to download ${source.internalName}")
            }
        }

        val result = PluginManager.loadPlugin(
            context = context,
            file = file,
            data = PluginData(
                internalName = source.internalName,
                url = cleanUrl,
                isOnline = true,
                filePath = file.absolutePath,
                version = PLUGIN_VERSION_NOT_SET
            )
        )
        if (!result) {
            throw ErrorLoadingException("Unable to load plugin ${source.internalName}")
        }

        com.lagradost.cloudstream3.MainActivity.afterPluginsLoadedEvent.invoke(false)
        return@withContext file.absolutePath
    }

    override fun getLocalPlugins(localUuid: Uuid): List<Plugin> {
        val plugins = PluginManager.getPluginsLocal()
        return plugins.map { plugin ->
            Plugin(
                info = PluginInfo(
                    name = plugin.internalName,
                    internalName = plugin.internalName,
                    version = plugin.version,
                    tvTypes = persistentListOf(),
                    authors = persistentListOf(),
                    status = 1,
                    iconUrl = null,
                    language = null,
                    description = null,
                    repositoryUrl = null
                ),
                source = null,
                status = PluginStatus.Idle,
                downloadLocation = plugin.filePath,
                repository = localUuid,
            )
        }
    }

    override suspend fun deletePlugin(location: String) {
        deletePlugin(File(location))
    }

    override suspend fun deleteRepository(repository: RepositoryInfo) {
        val context = CommonActivity.activity ?: throw ErrorLoadingException("No activity found")
        removeRepository(
            context,
            repository.toData()
        )
    }

    override suspend fun updateRepositoryInfo(repository: RepositoryInfo) {
        addRepository(
            repository.toData()
        )
    }
}