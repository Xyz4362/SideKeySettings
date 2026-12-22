package com.example.aikey.data

import android.content.Context

class AppPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAction(gesture: Gesture): ActionConfig {
        return ActionConfig.fromJson(prefs.getString(gesture.prefsKey, null))
    }

    fun setAction(gesture: Gesture, config: ActionConfig) {
        prefs.edit().putString(gesture.prefsKey, config.toJson()).apply()
    }

    var serviceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()

    var longPressMs: Int
        get() = prefs.getInt(KEY_LONG_PRESS_MS, DEFAULT_LONG_PRESS_MS)
            .coerceIn(MIN_LONG_PRESS_MS, MAX_LONG_PRESS_MS)
        set(value) = prefs.edit()
            .putInt(KEY_LONG_PRESS_MS, value.coerceIn(MIN_LONG_PRESS_MS, MAX_LONG_PRESS_MS))
            .apply()

    var longPressReleaseTrigger: Boolean
        get() = prefs.getBoolean(KEY_LONG_PRESS_RELEASE_TRIGGER, false)
        set(value) = prefs.edit().putBoolean(KEY_LONG_PRESS_RELEASE_TRIGGER, value).apply()

    var vibrationStrength: VibrationStrength
        get() = VibrationStrength.fromKey(prefs.getString(KEY_VIBRATION_STRENGTH, null))
        set(value) = prefs.edit().putString(KEY_VIBRATION_STRENGTH, value.key).apply()

    var logExportEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOG_EXPORT_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOG_EXPORT_ENABLED, value).apply()

    var autoStartEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START_ENABLED, value).apply()

    var doubleTapWindowMs: Int
        get() = prefs.getInt(KEY_DOUBLE_TAP_WINDOW_MS, DEFAULT_DOUBLE_TAP_WINDOW_MS)
            .coerceIn(MIN_DOUBLE_TAP_WINDOW_MS, MAX_DOUBLE_TAP_WINDOW_MS)
        set(value) = prefs.edit()
            .putInt(
                KEY_DOUBLE_TAP_WINDOW_MS,
                value.coerceIn(MIN_DOUBLE_TAP_WINDOW_MS, MAX_DOUBLE_TAP_WINDOW_MS)
            )
            .apply()

    var hideFromRecents: Boolean
        get() = prefs.getBoolean(KEY_HIDE_FROM_RECENTS, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_FROM_RECENTS, value).apply()

    var dndAppliedByApp: Boolean
        get() = prefs.getBoolean(KEY_DND_APPLIED_BY_APP, false)
        set(value) = prefs.edit().putBoolean(KEY_DND_APPLIED_BY_APP, value).apply()

    var silentDndEnabled: Boolean
        get() = prefs.getBoolean(KEY_SILENT_DND_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SILENT_DND_ENABLED, value).apply()

    var blacklistEnabled: Boolean
        get() = prefs.getBoolean(KEY_BLACKLIST_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BLACKLIST_ENABLED, value).apply()

    var blacklistPackages: Set<String>
        get() = prefs.getStringSet(KEY_BLACKLIST_PACKAGES, emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_BLACKLIST_PACKAGES, value).apply()

    fun isRunWhenLocked(gesture: Gesture): Boolean {
        return prefs.getBoolean(KEY_RUN_WHEN_LOCKED_PREFIX + gesture.name.lowercase(), false)
    }

    fun isHapticEnabled(gesture: Gesture): Boolean {
        val key = KEY_HAPTIC_PREFIX + gesture.name.lowercase()
        // 兼容旧版本的全局触感设置。
        val fallback = prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
        return prefs.getBoolean(key, fallback)
    }

    fun setHapticEnabled(gesture: Gesture, enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_HAPTIC_PREFIX + gesture.name.lowercase(), enabled)
            .apply()
    }

    fun setRunWhenLocked(gesture: Gesture, value: Boolean) {
        prefs.edit()
            .putBoolean(KEY_RUN_WHEN_LOCKED_PREFIX + gesture.name.lowercase(), value)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "aikey_prefs"
        private const val KEY_SERVICE_ENABLED = "service_enabled"
        private const val KEY_LONG_PRESS_MS = "long_press_ms"
        private const val KEY_LONG_PRESS_RELEASE_TRIGGER = "long_press_release_trigger"
        private const val KEY_VIBRATION_STRENGTH = "vibration_strength"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_HAPTIC_PREFIX = "haptic_"
        private const val KEY_LOG_EXPORT_ENABLED = "log_export_enabled"
        private const val KEY_AUTO_START_ENABLED = "auto_start_enabled"
        private const val KEY_DOUBLE_TAP_WINDOW_MS = "double_tap_window_ms"
        private const val KEY_HIDE_FROM_RECENTS = "hide_from_recents"
        private const val KEY_DND_APPLIED_BY_APP = "dnd_applied_by_app"
        private const val KEY_RUN_WHEN_LOCKED_PREFIX = "run_when_locked_"
        private const val KEY_BLACKLIST_ENABLED = "blacklist_enabled"
        private const val KEY_SILENT_DND_ENABLED = "silent_dnd_enabled"
        private const val KEY_BLACKLIST_PACKAGES = "blacklist_packages"

        const val MIN_LONG_PRESS_MS = 200
        const val MAX_LONG_PRESS_MS = 1500
        const val DEFAULT_LONG_PRESS_MS = 500
        const val MIN_DOUBLE_TAP_WINDOW_MS = 150
        const val MAX_DOUBLE_TAP_WINDOW_MS = 600
        const val DEFAULT_DOUBLE_TAP_WINDOW_MS = 300
    }
}
