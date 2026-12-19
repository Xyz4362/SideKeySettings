package com.example.aikey.data

import android.media.AudioManager

enum class RingerStep(
    val key: String,
    val label: String,
    val mode: Int
) {
    NORMAL("normal", "响铃", AudioManager.RINGER_MODE_NORMAL),
    VIBRATE("vibrate", "振动", AudioManager.RINGER_MODE_VIBRATE),
    SILENT("silent", "静音", AudioManager.RINGER_MODE_SILENT);

    companion object {
        fun fromKey(key: String?): RingerStep? {
            return entries.firstOrNull { it.key == key }
        }
    }
}
