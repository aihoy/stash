package com.stash.app.notifications

import java.util.concurrent.atomic.AtomicInteger

/** Tracks whether any Stash activity is currently visible to the user. */
object AppVisibility {
    private val startedCount = AtomicInteger(0)
    val isForeground: Boolean get() = startedCount.get() > 0

    fun onStarted() {
        startedCount.incrementAndGet()
    }

    fun onStopped() {
        startedCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }
}
