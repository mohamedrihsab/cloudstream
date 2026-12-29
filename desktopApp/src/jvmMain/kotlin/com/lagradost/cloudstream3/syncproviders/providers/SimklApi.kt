@file:Suppress("unused", "UNUSED_PARAMETER")

package com.lagradost.cloudstream3.syncproviders.providers

import com.lagradost.cloudstream3.syncproviders.SyncAPI
import com.lagradost.cloudstream3.syncproviders.SyncIdName

open class SimklApi : SyncAPI {
    override val syncIdName: SyncIdName = SyncIdName.Simkl
    override var requireLibraryRefresh: Boolean = false
}

open class AniListApi : SyncAPI {
    override val syncIdName: SyncIdName = SyncIdName.Anilist
    override var requireLibraryRefresh: Boolean = false
}

open class MALApi : SyncAPI {
    override val syncIdName: SyncIdName = SyncIdName.MyAnimeList
    override var requireLibraryRefresh: Boolean = false
}

open class KitsuApi : SyncAPI {
    override val syncIdName: SyncIdName = SyncIdName.Kitsu
    override var requireLibraryRefresh: Boolean = false
}

open class LocalList : SyncAPI {
    override val syncIdName: SyncIdName = SyncIdName.LocalList
    override var requireLibraryRefresh: Boolean = false
}

open class OpenSubtitlesApi {
    open val name: String = "OpenSubtitles"
}

open class SubDlApi {
    open val name: String = "SubDL"
}

open class SubSourceApi {
    open val name: String = "SubSource"
}
