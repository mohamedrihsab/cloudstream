@file:Suppress("unused", "UNUSED_PARAMETER")

package com.lagradost.cloudstream3.syncproviders

import com.lagradost.cloudstream3.syncproviders.providers.AniListApi
import com.lagradost.cloudstream3.syncproviders.providers.KitsuApi
import com.lagradost.cloudstream3.syncproviders.providers.LocalList
import com.lagradost.cloudstream3.syncproviders.providers.MALApi
import com.lagradost.cloudstream3.syncproviders.providers.OpenSubtitlesApi
import com.lagradost.cloudstream3.syncproviders.providers.SimklApi
import com.lagradost.cloudstream3.syncproviders.providers.SubDlApi
import com.lagradost.cloudstream3.syncproviders.providers.SubSourceApi

/**
 * Minimal desktop JVM no-op shims for Android OAuth sync classes referenced by extensions
 * such as `CineStream`, `StreamPlay`, and `TorraStream`. Personal list syncing returns
 * unauthenticated/empty so the extension's catalog and search providers still load and work
 * normally on desktop.
 */
data class AuthUser(
    val id: Int = 0,
    val name: String = "",
    val profilePicture: String? = null,
)

interface SyncAPI {
    val syncIdName: SyncIdName
    var requireLibraryRefresh: Boolean

    data class LibraryMetadata(
        val allLibraryLists: List<LibraryList> = emptyList(),
        val supportedListSorting: Set<Any> = emptySet(),
    )

    data class LibraryList(
        val name: Any? = null,
        val items: List<Any> = emptyList(),
    )
}

open class SyncRepo(open val api: SyncAPI) {
    val syncIdName: SyncIdName get() = api.syncIdName

    open fun authUser(): AuthUser? = null

    open suspend fun library(): Result<SyncAPI.LibraryMetadata?> = Result.success(null)
}

open class AccountManager {
    companion object {
        val malApi: MALApi = MALApi()
        val kitsuApi: KitsuApi = KitsuApi()
        val aniListApi: AniListApi = AniListApi()
        val simklApi: SimklApi = SimklApi()
        val localListApi: LocalList = LocalList()
        val openSubtitlesApi: OpenSubtitlesApi = OpenSubtitlesApi()
        val subDlApi: SubDlApi = SubDlApi()
        val subSourceApi: SubSourceApi = SubSourceApi()
    }
}
