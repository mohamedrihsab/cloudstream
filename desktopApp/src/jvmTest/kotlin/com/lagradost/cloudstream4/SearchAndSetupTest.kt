package com.lagradost.cloudstream4

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.providers.ContentFilters
import com.lagradost.cloudstream4.providers.ProviderEntry
import com.lagradost.cloudstream4.providers.ProviderSearchStatus
import com.lagradost.cloudstream4.providers.SearchCoordinator
import com.mihon.common.preference.JvmPreferenceStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

import com.lagradost.cloudstream3.newMovieSearchResponse

class SearchAndSetupTest {

    private fun tempPrefs(): Pair<AppSettings, DesktopPreferences> {
        val dir = Files.createTempDirectory("cs-search-setup").toFile()
        val file = File(dir, "prefs.properties")
        val store = JvmPreferenceStore(file)
        return AppSettings(file) to DesktopPreferences(store)
    }

    private fun fakeProvider(
        providerName: String,
        types: Set<TvType> = setOf(TvType.Movie),
    ): ProviderEntry {
        val api = object : MainAPI() {
            override var name: String = providerName
            override val supportedTypes: Set<TvType> = types
        }
        return ProviderEntry(api, isBuiltIn = false)
    }

    private fun fakeItem(name: String, apiName: String, type: TvType = TvType.Movie): SearchResponse {
        val api = fakeProvider(apiName, setOf(type)).api
        return api.newMovieSearchResponse(
            name = name,
            url = "https://example.com/$apiName/$name",
            type = type,
        )
    }

    @Test
    fun setupAndSearchPreferencesPersistAcrossReload() {
        val dir = Files.createTempDirectory("cs-setup-persist").toFile()
        val file = File(dir, "prefs.properties")
        val prefs = DesktopPreferences(JvmPreferenceStore(file))

        assertFalse(prefs.hasCompletedSetup.get())
        assertEquals(8, prefs.searchTimeoutSeconds.get())
        assertTrue(prefs.searchGroupedByProvider.get())

        prefs.hasCompletedSetup.set(true)
        prefs.searchTimeoutSeconds.set(12)
        prefs.searchGroupedByProvider.set(false)

        val reloaded = DesktopPreferences(JvmPreferenceStore(file))
        assertTrue(reloaded.hasCompletedSetup.get())
        assertEquals(12, reloaded.searchTimeoutSeconds.get())
        assertFalse(reloaded.searchGroupedByProvider.get())
    }

    @Test
    fun contentFiltersToggleNsfwWithoutDroppingOtherTypes() {
        val (settings, _) = tempPrefs()
        assertFalse(ContentFilters.isNsfwEnabled(settings))
        val initialTypes = ContentFilters.getSelectedMediaTypes(settings)
        assertTrue(TvType.Movie in initialTypes)
        assertFalse(TvType.NSFW in initialTypes)

        ContentFilters.setNsfwEnabled(settings, true)
        assertTrue(ContentFilters.isNsfwEnabled(settings))
        assertTrue(settings.provider.enableNsfwOnProviders.get())
        assertTrue(settings.provider.preferredMedia.get().contains(TvType.NSFW.ordinal.toString()))
        assertTrue(TvType.Movie in ContentFilters.getSelectedMediaTypes(settings))

        ContentFilters.setNsfwEnabled(settings, false)
        assertFalse(ContentFilters.isNsfwEnabled(settings))
        assertFalse(settings.provider.enableNsfwOnProviders.get())
        assertTrue(TvType.Movie in ContentFilters.getSelectedMediaTypes(settings))
    }

    @Test
    fun contentFiltersHideNsfwOnlyProvidersWhenDisabled() {
        val normal = fakeProvider("Normal", setOf(TvType.Movie, TvType.TvSeries))
        val mixed = fakeProvider("Mixed", setOf(TvType.Movie, TvType.NSFW))
        val nsfwOnly = fakeProvider("AdultOnly", setOf(TvType.NSFW))

        val hidden = ContentFilters.filterVisibleProviders(listOf(normal, mixed, nsfwOnly), nsfwEnabled = false)
        assertEquals(listOf("Normal", "Mixed"), hidden.map { it.name })

        val shown = ContentFilters.filterVisibleProviders(listOf(normal, mixed, nsfwOnly), nsfwEnabled = true)
        assertEquals(listOf("Normal", "Mixed", "AdultOnly"), shown.map { it.name })
    }

    @Test
    fun incrementalSearchStreamsFastResultsIsolatesErrorsAndTimeouts() = runTest {
        val fast = fakeProvider("Fast")
        val slow = fakeProvider("Slow")
        val broken = fakeProvider("Broken")
        val nsfw = fakeProvider("Adult", setOf(TvType.NSFW))

        val emissions = SearchCoordinator.searchIncremental(
            targetProviders = listOf(fast, slow, broken, nsfw),
            query = "matrix",
            timeoutMs = 300L,
            maxConcurrency = 4,
            nsfwEnabled = false,
            searchFn = { api, _ ->
                when (api.name) {
                    "Fast" -> listOf(fakeItem("The Matrix", "Fast", TvType.Movie))
                    "Slow" -> {
                        delay(1_200L)
                        listOf(fakeItem("Slow Matrix", "Slow", TvType.Movie))
                    }
                    "Broken" -> error("HTTP 500")
                    "Adult" -> listOf(fakeItem("NSFW Item", "Adult", TvType.NSFW))
                    else -> emptyList()
                }
            },
        ).toList()

        // Initial snapshot + one per provider
        assertEquals(5, emissions.size)
        val finalSnapshot = emissions.last()
        assertFalse(finalSnapshot.isRunning)
        assertEquals(4, finalSnapshot.completedProviders)

        assertEquals(ProviderSearchStatus.Done, finalSnapshot.resultsByProvider["Fast"]?.status)
        assertEquals(ProviderSearchStatus.TimedOut, finalSnapshot.resultsByProvider["Slow"]?.status)
        assertEquals(ProviderSearchStatus.Failed, finalSnapshot.resultsByProvider["Broken"]?.status)
        assertEquals(ProviderSearchStatus.Empty, finalSnapshot.resultsByProvider["Adult"]?.status)

        val groups = SearchCoordinator.matchedGroups(finalSnapshot, emptySet(), null, nsfwEnabled = false)
        assertEquals(listOf("Fast"), groups.map { it.providerName })
        assertEquals(1, SearchCoordinator.flatItems(groups).size)

        val (timedOut, failed, empty) = SearchCoordinator.summaryBuckets(finalSnapshot)
        assertEquals(listOf("Slow"), timedOut.map { it.providerName })
        assertEquals(listOf("Broken"), failed.map { it.providerName })
        assertEquals(listOf("Adult"), empty.map { it.providerName })
    }

    @Test
    fun matchedGroupsFiltersBySelectedProvidersAndTvType() = runTest {
        val p1 = fakeProvider("Alpha")
        val p2 = fakeProvider("Beta")

        val finalSnapshot = SearchCoordinator.searchIncremental(
            targetProviders = listOf(p1, p2),
            query = "test",
            searchFn = { api, _ ->
                when (api.name) {
                    "Alpha" -> listOf(
                        fakeItem("Movie A", "Alpha", TvType.Movie),
                        fakeItem("Anime A", "Alpha", TvType.Anime),
                    )
                    else -> listOf(fakeItem("Movie B", "Beta", TvType.Movie))
                }
            },
        ).toList().last()

        val alphaAnime = SearchCoordinator.matchedGroups(finalSnapshot, setOf("Alpha"), TvType.Anime, nsfwEnabled = false)
        assertEquals(1, alphaAnime.size)
        assertEquals("Anime A", alphaAnime.first().items.single().name)

        val allMovies = SearchCoordinator.matchedGroups(finalSnapshot, emptySet(), TvType.Movie, nsfwEnabled = false)
        assertEquals(2, allMovies.size)
    }

    @Test
    fun incrementalSearchEmitsStrictlyMonotonicProgress() = runTest {
        val providers = (1..20).map { fakeProvider("Provider$it") }
        val emissions = SearchCoordinator.searchIncremental(
            targetProviders = providers,
            query = "monotonic",
            timeoutMs = 1_000L,
            maxConcurrency = 8,
            nsfwEnabled = false,
            searchFn = { api, _ ->
                // Mix fast and slightly delayed completions to encourage interleaving
                val idx = api.name.removePrefix("Provider").toInt()
                delay(((21 - idx) % 5) * 10L)
                listOf(fakeItem("Item $idx", api.name, TvType.Movie))
            },
        ).toList()

        assertEquals(21, emissions.size)
        val counts = emissions.map { it.completedProviders }
        assertEquals((0..20).toList(), counts)
        emissions.dropLast(1).forEach { assertTrue(it.isRunning) }
        assertFalse(emissions.last().isRunning)
    }

    @Test
    fun nullResponseIsEmptyNotTimedOutEvenNearTimeout() = runTest {
        val slowNull = fakeProvider("SlowNull")
        val finalSnapshot = SearchCoordinator.searchIncremental(
            targetProviders = listOf(slowNull),
            query = "edge",
            timeoutMs = 200L,
            searchFn = { _, _ ->
                delay(185L)
                null
            },
        ).toList().last()

        assertEquals(ProviderSearchStatus.Empty, finalSnapshot.resultsByProvider["SlowNull"]?.status)
    }

    @Test
    fun callerCancellationPropagatesAndStopsSearch() = runTest {
        val p1 = fakeProvider("Hanging")
        var cancelled = false
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            try {
                SearchCoordinator.searchIncremental(
                    targetProviders = listOf(p1),
                    query = "cancel",
                    timeoutMs = 10_000L,
                    searchFn = { _, _ ->
                        delay(10_000L)
                        emptyList()
                    },
                ).toList()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                cancelled = true
                throw ce
            }
        }
        job.cancel()
        job.join()
        assertTrue(cancelled)
    }

    @Test
    fun preferencesExportImportPreservesStringSetAndBooleansSafely() {
        val dir1 = Files.createTempDirectory("cs-exp").toFile()
        val file1 = File(dir1, "prefs.properties")
        val settings1 = AppSettings(file1)
        ContentFilters.setNsfwEnabled(settings1, true)

        val prefs1 = DesktopPreferences(JvmPreferenceStore(file1))
        prefs1.customPlayerArgs.set("true") // string value that happens to be literal "true"
        prefs1.reduceMotion.set(true)
        prefs1.searchTimeoutSeconds.set(20)
        val exported = prefs1.exportAll()

        val dir2 = Files.createTempDirectory("cs-imp").toFile()
        val file2 = File(dir2, "prefs.properties")
        val prefs2 = DesktopPreferences(JvmPreferenceStore(file2))
        prefs2.importAll(exported)
        val settings2 = AppSettings(file2)

        assertTrue(ContentFilters.isNsfwEnabled(settings2))
        assertEquals("true", prefs2.customPlayerArgs.get())
        assertTrue(prefs2.reduceMotion.get())
        assertEquals(20, prefs2.searchTimeoutSeconds.get())
    }

    @Test
    fun resolveVisibleDefaultProviderClearsStaleOrHiddenProvider() {
        val (_, prefs) = tempPrefs()
        prefs.defaultProviderName.set("HiddenAdultSource")
        val resolved = prefs.resolveVisibleDefaultProvider(listOf("TMDB Discovery", "CineStream"))
        assertEquals("TMDB Discovery", resolved)
        assertEquals("TMDB Discovery", prefs.defaultProviderName.get())
    }

    @Test
    fun simplifiedThemesAndAccentsStayBackwardsCompatible() {
        assertEquals(4, com.lagradost.cloudstream4.ui.DesktopThemeUtils.simplifiedThemes.size)
        assertEquals(6, com.lagradost.cloudstream4.ui.DesktopThemeUtils.curatedAccents.size)
        assertEquals(
            com.lagradost.cloudstream4.theme.CloudStreamThemeMode.Dracula,
            com.lagradost.cloudstream4.ui.DesktopThemeUtils.parseThemeMode("Dracula"),
        )
    }
}
