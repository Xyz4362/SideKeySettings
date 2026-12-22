package com.example.aikey.data

enum class VibrationStrength(
    val key: String,
    val label: String,
    val amplitude: Int
) {
    WEAK("weak", "弱", 80),
    MEDIUM("medium", "中", 160),
    STRONG("strong", "强", 255);

    companion object {
        fun fromKey(key: String?): VibrationStrength {
            return entries.firstOrNull { it.key == key } ?: STRONG
        }
    }
}
