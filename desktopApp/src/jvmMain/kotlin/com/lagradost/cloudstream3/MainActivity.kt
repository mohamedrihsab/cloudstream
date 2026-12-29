@file:Suppress("unused", "UNUSED_PARAMETER")

package com.lagradost.cloudstream3

import androidx.appcompat.app.AppCompatActivity
import com.lagradost.cloudstream3.utils.Event

/**
 * Minimal desktop JVM compatibility shim for `com.lagradost.cloudstream3.MainActivity`
 * referenced by Android extensions such as `Ultima`.
 */
open class MainActivity : AppCompatActivity() {
    companion object {
        @JvmField var lastError: String? = null
        val afterPluginsLoadedEvent: Event<Boolean> = Event()
        val afterRepositoryLoadedEvent: Event<Boolean> = Event()
        val bookmarksUpdatedEvent: Event<Boolean> = Event()
        val reloadHomeEvent: Event<Boolean> = Event()
        val reloadLibraryEvent: Event<Boolean> = Event()
        val reloadAccountEvent: Event<Boolean> = Event()
    }
}
