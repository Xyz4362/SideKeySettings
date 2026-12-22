package com.example.aikey.input

import android.os.SystemClock
import com.example.aikey.data.ActionType
import com.example.aikey.data.AppPrefs
import com.example.aikey.data.Gesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class GestureDetector(
    private val scope: CoroutineScope,
    private val prefs: AppPrefs,
    private val onGesture: (Gesture) -> Unit
) {
    private var isDown = false
    private var longFired = false
    private var longArmed = false
    private var tapCount = 0
    private var longJob: Job? = null
    private var pendingJob: Job? = null

    private var lastDownAt = 0L
    private var lastUpAt = 0L
    private var lastClickAt = 0L

    fun onSignal(signal: KeySignal) {
        val now = SystemClock.elapsedRealtime()
        when (signal.type) {
            KeySignalType.DOWN -> {
                if (now - lastDownAt < DEDUPE_MS) return
                lastDownAt = now
                handleDown()
            }

            KeySignalType.UP -> {
                if (now - lastUpAt < DEDUPE_MS) return
                lastUpAt = now
                handleUp()
            }

            KeySignalType.CLICK -> {
                if (now - lastClickAt < DEDUPE_MS) return
                lastClickAt = now
                if (now - lastUpAt < CLICK_AFTER_UP_IGNORE_MS) return
                signal.gestureHint?.let { fire(it) }
            }
        }
    }

    private fun handleDown() {
        pendingJob?.cancel()
        pendingJob = null
        isDown = true
        longFired = false
        longArmed = false
        longJob?.cancel()
        longJob = scope.launch {
            delay(prefs.longPressMs.toLong())
            if (isDown && !longFired) {
                if (prefs.longPressReleaseTrigger) {
                    longArmed = true
                } else {
                    longFired = true
                    tapCount = 0
                    fire(Gesture.LONG)
                }
            }
        }
    }

    private fun handleUp() {
        longJob?.cancel()
        longJob = null
        if (!isDown) return
        isDown = false
        if (longFired) {
            longFired = false
            tapCount = 0
            return
        }
        if (longArmed) {
            longArmed = false
            tapCount = 0
            fire(Gesture.LONG)
            return
        }

        tapCount += 1
        val windowMs = prefs.doubleTapWindowMs.toLong()
        when {
            tapCount >= 3 -> {
                fire(Gesture.TRIPLE)
                tapCount = 0
            }

            tapCount == 2 -> {
                if (isConfigured(Gesture.TRIPLE)) {
                    pendingJob?.cancel()
                    pendingJob = scope.launch {
                        delay(windowMs)
                        if (tapCount == 2) {
                            fire(Gesture.DOUBLE)
                            tapCount = 0
                        }
                    }
                } else {
                    fire(Gesture.DOUBLE)
                    tapCount = 0
                }
            }

            else -> {
                val waitMs = when {
                    isConfigured(Gesture.TRIPLE) -> windowMs * 2
                    isConfigured(Gesture.DOUBLE) -> windowMs
                    else -> 0L
                }
                if (waitMs > 0) {
                    pendingJob?.cancel()
                    pendingJob = scope.launch {
                        delay(waitMs)
                        if (tapCount == 1) {
                            fire(Gesture.SINGLE)
                            tapCount = 0
                        }
                    }
                } else {
                    fire(Gesture.SINGLE)
                    tapCount = 0
                }
            }
        }
    }

    private fun isConfigured(gesture: Gesture): Boolean {
        return prefs.getAction(gesture).type != ActionType.NONE
    }

    private fun fire(gesture: Gesture) {
        onGesture(gesture)
    }

    fun reset() {
        pendingJob?.cancel()
        longJob?.cancel()
        pendingJob = null
        longJob = null
        isDown = false
        longFired = false
        longArmed = false
        tapCount = 0
    }

    private companion object {
        const val DEDUPE_MS = 80L
        const val CLICK_AFTER_UP_IGNORE_MS = 250L
    }
}
