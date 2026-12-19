package com.example.aikey.input

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArrayList

object AiKeyRouter {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(KeySignal) -> Unit>()

    @Volatile
    private var lastA11yEventAt = 0L

    fun addListener(listener: (KeySignal) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: (KeySignal) -> Unit) {
        listeners.remove(listener)
    }

    fun emit(signal: KeySignal) {
        if (signal.source == "a11y") {
            lastA11yEventAt = SystemClock.elapsedRealtime()
        } else if (signal.source == "logcat" &&
            SystemClock.elapsedRealtime() - lastA11yEventAt < 1500L
        ) {
            // 无障碍已经能收到 侧键事件时，忽略 logcat 的重复事件。
            return
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch(signal)
        } else {
            mainHandler.post { dispatch(signal) }
        }
    }

    private fun dispatch(signal: KeySignal) {
        listeners.forEach { it(signal) }
    }
}
