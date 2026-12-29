@file:Suppress("unused")

package com.lagradost.cloudstream3.utils

import java.util.concurrent.CopyOnWriteArraySet

/**
 * Minimal desktop JVM compatibility shim for `com.lagradost.cloudstream3.utils.Event`.
 */
class Event<T> {
    private val observers = CopyOnWriteArraySet<(T) -> Unit>()

    operator fun plusAssign(observer: (T) -> Unit) {
        observers.add(observer)
    }

    operator fun minusAssign(observer: (T) -> Unit) {
        observers.remove(observer)
    }

    operator fun invoke(value: T) {
        for (observer in observers) {
            runCatching { observer(value) }
        }
    }
}
