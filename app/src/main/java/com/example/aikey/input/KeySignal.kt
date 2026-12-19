package com.example.aikey.input

import android.os.SystemClock
import com.example.aikey.data.Gesture

enum class KeySignalType {
    DOWN,
    UP,
    CLICK
}

data class KeySignal(
    val type: KeySignalType,
    val gestureHint: Gesture? = null,
    val source: String,
    val raw: String? = null,
    val timestamp: Long = SystemClock.elapsedRealtime()
)
