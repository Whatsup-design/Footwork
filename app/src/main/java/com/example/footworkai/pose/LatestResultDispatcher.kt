package com.example.footworkai.pose

import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

sealed interface PoseUiEvent<out T> {
    data class PoseFound<T>(val value: T) : PoseUiEvent<T>
    data object NoPose : PoseUiEvent<Nothing>
    data class Error(val throwable: Throwable) : PoseUiEvent<Nothing>
    data object Closed : PoseUiEvent<Nothing>
}

/**
 * Conflates asynchronous pose callbacks before they reach Compose. It never replays a backlog:
 * if rendering falls behind, the next draw receives only the most recent pose/no-pose/error event.
 */
class LatestResultDispatcher<T>(
    private val onEvent: (PoseUiEvent<T>) -> Unit,
    private val isActive: () -> Boolean = { true },
    private val mainHandler: Handler = Handler(Looper.getMainLooper())
) {
    private val latest = AtomicReference<PoseUiEvent<T>?>(null)
    private val posted = AtomicBoolean(false)

    fun dispatch(event: PoseUiEvent<T>) {
        latest.set(event)
        postIfNeeded()
    }

    fun clear() {
        latest.set(null)
    }

    private fun postIfNeeded() {
        if (!posted.compareAndSet(false, true)) return
        mainHandler.post {
            try {
                if (isActive()) latest.getAndSet(null)?.let(onEvent)
            } finally {
                posted.set(false)
                if (isActive() && latest.get() != null) postIfNeeded()
            }
        }
    }
}
