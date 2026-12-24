package com.opus.piano.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The version text is the only manual update-check control.
 * - One or more taps inside the window schedule exactly one check after [delayMillis].
 * - Seven taps inside the same window cancel the pending check and open the Harpsichord.
 * - A running practice keeps the existing warning instead of opening the easter egg.
 */
class AboutVersionTap(
    private val scope: CoroutineScope,
    private val delayMillis: Long = WINDOW_MILLIS,
    private val onUpdateCheck: () -> Unit,
    private val isPracticeRunning: () -> Boolean,
    private val onPracticeWarning: () -> Unit,
    private val onEasterEgg: () -> Unit,
) {
    private var taps = 0
    private var windowStart = 0L
    private var pending: Job? = null

    fun onTap(now: Long) {
        if (taps == 0 || now - windowStart > WINDOW_MILLIS) {
            pending?.cancel()
            taps = 1
            windowStart = now
            pending = scope.launch {
                delay(delayMillis)
                pending = null
                taps = 0
                windowStart = 0L
                onUpdateCheck()
            }
            return
        }
        taps++
        if (taps >= 7) {
            pending?.cancel()
            pending = null
            taps = 0
            windowStart = 0L
            if (isPracticeRunning()) onPracticeWarning() else onEasterEgg()
        }
    }

    fun cancel() {
        pending?.cancel()
        pending = null
        taps = 0
        windowStart = 0L
    }

    companion object {
        const val WINDOW_MILLIS = 1500L
        const val EASTER_EGG_TAPS = 7
    }
}
