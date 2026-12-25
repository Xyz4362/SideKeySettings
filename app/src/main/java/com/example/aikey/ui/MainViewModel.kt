package com.example.aikey.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.PowerManager
import android.service.quicksettings.TileService
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.actions.ShizukuShell
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.AppPrefs
import com.example.aikey.data.Gesture
import com.example.aikey.data.VibrationStrength
import com.example.aikey.input.KeyLogStore
import com.example.aikey.nfc.NfcController
import com.example.aikey.shortcuts.AppShortcut
import com.example.aikey.shortcuts.ShortcutActionResult
import com.example.aikey.shortcuts.ShortcutController
import com.example.aikey.shortcuts.ShortcutKind
import com.example.aikey.shortcuts.ShortcutLoadResult
import com.example.aikey.service.AiKeyAccessibilityService
import com.example.aikey.service.AiKeyService
import com.example.aikey.service.SideKeyTileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val isSystem: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val prefs = AppPrefs(application)

    var serviceEnabled by mutableStateOf(prefs.serviceEnabled)
        private set

    var longPressMs by mutableStateOf(prefs.longPressMs)
        private set

    var longPressReleaseTrigger by mutableStateOf(prefs.longPressReleaseTrigger)
        private set

    var vibrationStrength by mutableStateOf(prefs.vibrationStrength)
        private set

    var logExportEnabled by mutableStateOf(prefs.logExportEnabled)
        private set

    var autoStartEnabled by mutableStateOf(prefs.autoStartEnabled)
        private set

    var doubleTapWindowMs by mutableStateOf(prefs.doubleTapWindowMs)
        private set

    var hideFromRecents by mutableStateOf(prefs.hideFromRecents)
        private set

    var silentDndEnabled by mutableStateOf(prefs.silentDndEnabled)
        private set

    var runWhenLocked by mutableStateOf(
        Gesture.entries.associateWith { prefs.isRunWhenLocked(it) }
    )
        private set

    var haptics by mutableStateOf(
        Gesture.entries.associateWith { prefs.isHapticEnabled(it) }
    )
        private set

    var blacklistEnabled by mutableStateOf(prefs.blacklistEnabled)
        private set

    var blacklistPackages by mutableStateOf(prefs.blacklistPackages)
        private set

    var actions by mutableStateOf(
        Gesture.entries.associateWith { prefs.getAction(it) }
    )
        private set

    var notificationGranted by mutableStateOf(checkNotificationPermission())
        private set

    var accessibilityEnabled by mutableStateOf(isAccessibilityEnabled())
        private set

    var batteryOptimizationIgnored by mutableStateOf(isBatteryOptimizationIgnored())
        private set

    var dndAccessGranted by mutableStateOf(checkDndAccess())
        private set

    val shizukuStatus = ShizukuManager.status
    val accessibilityConnected = AiKeyAccessibilityService.connected
    val serviceRunning = AiKeyService.isRunning
    val lastGesture = AiKeyService.lastGesture
    val nfcState = NfcController.state
    val nfcError = NfcController.lastError

    fun refreshNfcState() {
        NfcController.refreshAsync()
    }

    fun refreshSystemState() {
        notificationGranted = checkNotificationPermission()
        accessibilityEnabled = isAccessibilityEnabled()
        batteryOptimizationIgnored = isBatteryOptimizationIgnored()
        dndAccessGranted = checkDndAccess()
        ShizukuManager.refresh(app)
    }

    fun updateServiceEnabled(enabled: Boolean) {
        serviceEnabled = enabled
        prefs.serviceEnabled = enabled
        if (enabled) {
            AiKeyService.start(app)
        } else {
            AiKeyService.stop(app)
        }
        runCatching {
            TileService.requestListeningState(
                app,
                ComponentName(app, SideKeyTileService::class.java)
            )
        }
    }

    fun updateLongPressMs(value: Int) {
        val coerced = value.coerceIn(AppPrefs.MIN_LONG_PRESS_MS, AppPrefs.MAX_LONG_PRESS_MS)
        longPressMs = coerced
        prefs.longPressMs = coerced
    }

    fun updateLongPressReleaseTrigger(enabled: Boolean) {
        longPressReleaseTrigger = enabled
        prefs.longPressReleaseTrigger = enabled
    }

    fun updateVibrationStrength(strength: VibrationStrength) {
        vibrationStrength = strength
        prefs.vibrationStrength = strength
    }

    fun updateHapticEnabled(gesture: Gesture, enabled: Boolean) {
        prefs.setHapticEnabled(gesture, enabled)
        haptics = haptics.toMutableMap().apply { put(gesture, enabled) }
    }

    fun updateLogExportEnabled(enabled: Boolean) {
        logExportEnabled = enabled
        prefs.logExportEnabled = enabled
        KeyLogStore.enabled = enabled
        if (!enabled) {
            KeyLogStore.clear()
            KeyLogStore.deleteLogFile(app)
        }
    }

    fun updateAutoStartEnabled(enabled: Boolean) {
        autoStartEnabled = enabled
        prefs.autoStartEnabled = enabled
    }

    fun updateDoubleTapWindowMs(value: Int) {
        val coerced = value.coerceIn(
            AppPrefs.MIN_DOUBLE_TAP_WINDOW_MS,
            AppPrefs.MAX_DOUBLE_TAP_WINDOW_MS
        )
        doubleTapWindowMs = coerced
        prefs.doubleTapWindowMs = coerced
    }

    fun updateSilentDndEnabled(enabled: Boolean) {
        silentDndEnabled = enabled
        prefs.silentDndEnabled = enabled
    }

    fun updateHideFromRecents(enabled: Boolean) {
        hideFromRecents = enabled
        prefs.hideFromRecents = enabled
        val activityManager = app.getSystemService(android.app.ActivityManager::class.java)
        activityManager?.appTasks?.forEach { task ->
            runCatching { task.setExcludeFromRecents(enabled) }
        }
    }

    fun updateRunWhenLocked(gesture: Gesture, enabled: Boolean) {
        prefs.setRunWhenLocked(gesture, enabled)
        runWhenLocked = runWhenLocked.toMutableMap().apply { put(gesture, enabled) }
    }

    fun updateBlacklistEnabled(enabled: Boolean) {
        blacklistEnabled = enabled
        prefs.blacklistEnabled = enabled
    }

    fun addBlacklistedPackage(packageName: String) {
        blacklistPackages = blacklistPackages + packageName
        prefs.blacklistPackages = blacklistPackages
    }

    fun removeBlacklistedPackage(packageName: String) {
        blacklistPackages = blacklistPackages - packageName
        prefs.blacklistPackages = blacklistPackages
    }

    fun setAction(gesture: Gesture, config: ActionConfig) {
        prefs.setAction(gesture, config)
        actions = actions.toMutableMap().apply { put(gesture, config) }
    }

    fun requestShizukuPermission() {
        ShizukuManager.requestPermission()
    }

    fun openShizuku() {
        ShizukuManager.openShizuku(app)
    }

    fun openAccessibilitySettings() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun requestIgnoreBatteryOptimizations() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(android.net.Uri.parse("package:${app.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            app.startActivity(intent)
        }.onFailure {
            openBatteryOptimizationSettings()
        }
    }

    fun openNotificationPolicySettings() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openBatteryOptimizationSettings() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            openAppDetailsSettings()
        }
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            app.startActivity(intent)
        }.onFailure {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAutoStartSettings() {
        val candidates = listOf(
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
            ),
            ComponentName(
                "com.oplus.safecenter",
                "com.oplus.safecenter.permission.startup.StartupAppListActivity"
            ),
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.startupapp.StartupAppListActivity"
            )
        )
        for (component in candidates) {
            val intent = Intent().setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (app.packageManager.resolveActivity(intent, 0) != null) {
                runCatching { app.startActivity(intent) }
                return
            }
        }
        runCatching {
            app.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    suspend fun loadShortcuts(kind: ShortcutKind): ShortcutLoadResult {
        val apps = loadInstalledApps()
        return ShortcutController.loadShortcuts(kind, apps)
    }

    suspend fun testShortcut(shortcut: AppShortcut): ShortcutActionResult {
        return ShortcutController.startShortcut(
            shortcut.packageName,
            shortcut.shortcutId,
            shortcut.kind
        )
    }

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = app.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName ?: return@mapNotNull null
                val label = resolveInfo.loadLabel(pm).toString().ifBlank { packageName }
                val icon = resolveInfo.loadIcon(pm)
                val isSystem = (activityInfo.applicationInfo.flags and
                    (android.content.pm.ApplicationInfo.FLAG_SYSTEM or
                        android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                InstalledApp(packageName, label, icon, isSystem)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    suspend fun loadAllInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = app.packageManager
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != app.packageName }
            .map { info ->
                val label = runCatching { info.loadLabel(pm).toString() }
                    .getOrDefault(info.packageName)
                val icon = runCatching { info.loadIcon(pm) }
                    .getOrDefault(pm.getDefaultActivityIcon())
                val isSystem = (info.flags and
                    (android.content.pm.ApplicationInfo.FLAG_SYSTEM or
                        android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                InstalledApp(info.packageName, label, icon, isSystem)
            }
            .filter { it.label.isNotBlank() }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    suspend fun testCommand(command: String): ShizukuShell.Result {
        return ShizukuShell.exec(command)
    }

    private fun checkNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            app,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isAccessibilityEnabled(): Boolean {
        if (AiKeyAccessibilityService.isConnected()) return true
        val expected = ComponentName(app, AiKeyAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            app.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        if (!enabled.isNullOrBlank() && enabled.split(':').any { flattened ->
                ComponentName.unflattenFromString(flattened) == expected
            }
        ) {
            return true
        }
        val manager = app.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                serviceInfo.packageName == app.packageName &&
                    serviceInfo.name == AiKeyAccessibilityService::class.java.name
            }
    }

    private fun isBatteryOptimizationIgnored(): Boolean {
        val powerManager = app.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(app.packageName)
    }

    private fun checkDndAccess(): Boolean {
        val notificationManager = app.getSystemService(NotificationManager::class.java) ?: return false
        return notificationManager.isNotificationPolicyAccessGranted
    }
}
