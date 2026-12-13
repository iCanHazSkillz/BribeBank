package com.homeflixlab.bribebank.feature.parent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Gives wait here for a few seconds before they're sent, so a parent can undo one given by
 * accident (the kid hears nothing about it). Nothing is sent and then taken back: the API can't
 * take tickets away, and the kid would already have had the push.
 *
 * Each held give is sent exactly once, by whichever comes first:
 *  - [release]: its Undo snackbar went away without Undo being tapped;
 *  - the [fallbackMillis] timer, in case the snackbar never reports back;
 *  - the app leaving the screen ([foreground] false), so closing the app doesn't lose it.
 * [cancel] drops it instead, if it hasn't gone yet.
 *
 * Runs in the app's scope, so leaving a screen doesn't cancel a give that's on its way.
 */
class PendingGives(
    private val scope: CoroutineScope,
    foreground: Flow<Boolean>,
    private val fallbackMillis: Long = FALLBACK_MILLIS,
) {
    private class Held(val timer: Job, val send: suspend () -> Unit)

    private val held = ConcurrentHashMap<Long, Held>()
    private val ids = AtomicLong()

    init {
        scope.launch {
            foreground.distinctUntilChanged().filter { visible -> !visible }.collect { releaseAll() }
        }
    }

    /** Holds [send] until it's released, cancelled or the fallback timer runs out. Returns its id. */
    fun hold(send: suspend () -> Unit): Long {
        val id = ids.incrementAndGet()
        val timer = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            delay(fallbackMillis)
            held.remove(id)?.let { it.send() }
        }
        held[id] = Held(timer, send)
        timer.start()
        return id
    }

    /** Sends it now. Does nothing if it was already sent or cancelled. */
    fun release(id: Long) {
        val give = held.remove(id) ?: return
        give.timer.cancel()
        scope.launch { give.send() }
    }

    /** Drops it unsent. False if it's too late: it was already sent. */
    fun cancel(id: Long): Boolean {
        val give = held.remove(id) ?: return false
        give.timer.cancel()
        return true
    }

    /** Sends everything still held (an earlier give's snackbar is about to be replaced, or the app is closing). */
    fun releaseAll() {
        held.keys.toList().forEach(::release)
    }

    val isEmpty: Boolean get() = held.isEmpty()

    companion object {
        /** The Undo snackbar normally decides well before this; it's only a safety net. */
        const val FALLBACK_MILLIS = 15_000L
    }
}
