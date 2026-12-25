package com.example.aikey.actions

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.KeyEvent
import android.widget.Toast
import com.example.aikey.MessageDialogActivity
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.AppPrefs
import com.example.aikey.data.ActionType
import com.example.aikey.data.DeepLinkPreset
import com.example.aikey.data.OutputMode
import com.example.aikey.data.RingerStep
import com.example.aikey.nfc.NfcController
import com.example.aikey.shortcuts.ShortcutController
import com.example.aikey.shortcuts.ShortcutKind
import com.example.aikey.service.AiKeyAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ActionExecutor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = AppPrefs(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val cameraManager: CameraManager? by lazy {
        appContext.getSystemService(CameraManager::class.java)
    }

    private val flashCameraId: String? by lazy {
        val manager = cameraManager ?: return@lazy null
        runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    @Volatile
    private var torchOn = false

    init {
        runCatching {
            cameraManager?.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        torchOn = enabled
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        torchOn = false
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }
    }

    fun execute(action: ActionConfig) {
        when (action.type) {
            ActionType.NONE -> Unit
            ActionType.OPEN_APP -> openApp(action)
            ActionType.CAMERA -> openCamera()
            ActionType.FLASHLIGHT -> toggleFlashlight()
            ActionType.SCREENSHOT -> takeScreenshot()
            ActionType.NOTIFICATION_PANEL -> {
                if (!AiKeyAccessibilityService.performGlobalActionSafe(
                        AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                    )
                ) {
                    toast("通知栏需要开启无障碍服务")
                }
            }

            ActionType.QUICK_SETTINGS -> {
                if (!AiKeyAccessibilityService.performGlobalActionSafe(
                        AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
                    )
                ) {
                    toast("控制中心需要开启无障碍服务")
                }
            }

            ActionType.RING_MODE -> cycleRingerModeLegacy()
            ActionType.RINGER_NORMAL -> setRingerMode(AudioManager.RINGER_MODE_NORMAL)
            ActionType.RINGER_VIBRATE -> setRingerMode(AudioManager.RINGER_MODE_VIBRATE)
            ActionType.RINGER_SILENT -> setRingerMode(AudioManager.RINGER_MODE_SILENT)
            ActionType.RINGER_CYCLE -> cycleRingerSequence(action.ringerSequence)
            ActionType.MEDIA_GROUP, ActionType.RINGER_GROUP, ActionType.XIAOBU_GROUP -> Unit
            ActionType.MEDIA_PLAY_PAUSE -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ActionType.MEDIA_PREVIOUS -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ActionType.MEDIA_NEXT -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            ActionType.HOME -> goHome()
            ActionType.LOCK_SCREEN -> lockScreen()
            ActionType.POWER_MENU -> powerMenu()
            ActionType.DND_ON -> setDnd(true)
            ActionType.DND_OFF -> setDnd(false)
            ActionType.DND_TOGGLE -> toggleDnd()
            ActionType.NFC_ON -> setNfc(true)
            ActionType.NFC_OFF -> setNfc(false)
            ActionType.NFC_TOGGLE -> toggleNfc()
            ActionType.SHORTCUT_STATIC,
            ActionType.SHORTCUT_DYNAMIC,
            ActionType.SHORTCUT_PINNED -> launchShortcut(action)
            ActionType.DND_GROUP, ActionType.NFC_GROUP -> Unit
            ActionType.SHIZUKU_COMMAND -> runShizukuCommand(action)
            ActionType.DEEP_LINK -> openDeepLink(action.deepLink)
            ActionType.PRESET_DEEP_LINK -> openPresetDeepLink(action.presetId)
            ActionType.WAKE_XIAOBU -> wakeXiaobu()
            ActionType.XIAOBU_SCREEN_MEMORY -> xiaobuScreenMemory()
            ActionType.XIAOBU_SCREEN_RECOGNITION -> xiaobuScreenRecognition()
        }
    }

    private fun openApp(action: ActionConfig) {
        val packageName = action.packageName
        if (packageName.isNullOrBlank()) {
            showDialog("打开应用", "还没有选择要打开的应用")
            return
        }
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            showDialog("无法打开应用", "应用可能已卸载，或没有可启动的界面")
            return
        }
        startActivitySafely(intent, "无法打开应用")
    }

    private fun openCamera() {
        startActivitySafely(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            "无法打开相机"
        )
    }

    private fun toggleFlashlight() {
        val manager = cameraManager
        val cameraId = flashCameraId
        if (manager == null || cameraId == null) {
            toast("没有可用的闪光灯")
            return
        }
        val newState = !torchOn
        try {
            manager.setTorchMode(cameraId, newState)
            torchOn = newState
            toast(if (newState) "手电筒已开启" else "手电筒已关闭")
        } catch (t: Throwable) {
            showDialog("手电筒不可用", t.message ?: "无法控制闪光灯")
        }
    }

    private fun takeScreenshot() {
        AiKeyAccessibilityService.performGlobalActionSafe(
            AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
        )
    }

    private fun goHome() {
        if (AiKeyAccessibilityService.performGlobalActionSafe(
                AccessibilityService.GLOBAL_ACTION_HOME
            )
        ) {
            return
        }
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivitySafely(intent, "无法回到桌面")
    }

    private fun lockScreen() {
        if (AiKeyAccessibilityService.performGlobalActionSafe(
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            )
        ) {
            return
        }
        if (ShizukuManager.status.value == ShizukuManager.Status.GRANTED) {
            scope.launch {
                val result = ShizukuShell.exec("input keyevent 26", 3000L)
                if (!result.isSuccess) {
                    toast("锁屏失败：${result.error ?: result.stderr.ifBlank { "退出码 ${result.exitCode}" }}")
                }
            }
        } else {
            toast("锁屏需要开启无障碍服务或授权 Shizuku")
        }
    }

    private fun setRingerMode(mode: Int) {
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            showDialog("Shizuku 未授权", "切换铃声模式需要先授权 Shizuku。")
            return
        }
        val command = when (mode) {
            AudioManager.RINGER_MODE_NORMAL -> "cmd audio set-ringer-mode NORMAL"
            AudioManager.RINGER_MODE_VIBRATE -> "cmd audio set-ringer-mode VIBRATE"
            AudioManager.RINGER_MODE_SILENT -> "cmd audio set-ringer-mode SILENT"
            else -> return
        }
        scope.launch {
            val result = ShizukuShell.exec(command, COMMAND_TIMEOUT_MS)
            if (!result.isSuccess) {
                showDialog(
                    "切换铃声模式失败",
                    result.error ?: result.stderr.ifBlank {
                        if (result.timedOut) "执行超时" else "退出码 ${result.exitCode}"
                    }
                )
                return@launch
            }

            val notificationManager = appContext.getSystemService(NotificationManager::class.java)
            if (mode == AudioManager.RINGER_MODE_SILENT && prefs.silentDndEnabled) {
                if (notificationManager?.isNotificationPolicyAccessGranted != true) {
                    showDialog(
                        "静音已设置",
                        "开启免打扰需要授予本应用「勿扰」权限。"
                    )
                    return@launch
                }
                runCatching {
                    notificationManager.setInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    )
                    prefs.dndAppliedByApp = true
                }.onFailure {
                    showDialog("无法开启免打扰", it.message ?: "系统拒绝了本次操作")
                }
            } else if (mode != AudioManager.RINGER_MODE_SILENT &&
                prefs.dndAppliedByApp &&
                notificationManager?.isNotificationPolicyAccessGranted == true
            ) {
                runCatching {
                    notificationManager.setInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                }
                prefs.dndAppliedByApp = false
            }
        }
    }

    private fun cycleRingerSequence(rawSequence: List<String>) {
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return
        val sequence = rawSequence.mapNotNull { RingerStep.fromKey(it) }
        if (sequence.isEmpty()) {
            showDialog("铃声循环", "循环序列为空，请先编辑动作")
            return
        }
        val currentMode = audioManager.ringerMode
        val currentIndex = sequence.indexOfFirst { it.mode == currentMode }
        val next = if (currentIndex < 0) sequence.first()
        else sequence[(currentIndex + 1) % sequence.size]
        setRingerMode(next.mode)
    }

    private fun cycleRingerModeLegacy() {
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return
        val next = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        setRingerMode(next)
    }

    private fun setDnd(enabled: Boolean) {
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        if (notificationManager?.isNotificationPolicyAccessGranted != true) {
            showDialog("需要勿扰权限", "请在权限设置中授予本应用「勿扰」权限。")
            return
        }
        val filter = if (enabled) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        runCatching {
            notificationManager.setInterruptionFilter(filter)
        }.onFailure {
            showDialog("无法修改免打扰", it.message ?: "系统拒绝了本次操作")
        }
    }

    private fun toggleDnd() {
        val notificationManager = appContext.getSystemService(NotificationManager::class.java)
        if (notificationManager?.isNotificationPolicyAccessGranted != true) {
            showDialog("需要勿扰权限", "请在权限设置中授予本应用「勿扰」权限。")
            return
        }
        val enabled = notificationManager.currentInterruptionFilter !=
            NotificationManager.INTERRUPTION_FILTER_ALL
        setDnd(!enabled)
    }

    private fun setNfc(enabled: Boolean) {
        scope.launch {
            val result = NfcController.setNfcEnabled(enabled)
            if (!result.success) {
                showDialog(
                    if (enabled) "开启 NFC 失败" else "关闭 NFC 失败",
                    result.error ?: "未知错误"
                )
            }
        }
    }

    private fun toggleNfc() {
        scope.launch {
            val result = NfcController.toggleNfc()
            if (!result.success) {
                showDialog("切换 NFC 失败", result.error ?: "未知错误")
            }
        }
    }

    private fun launchShortcut(action: ActionConfig) {
        val kind = ShortcutKind.fromActionType(action.type) ?: return
        val packageName = action.packageName
        val shortcutId = action.shortcutId
        if (packageName.isNullOrBlank() || shortcutId.isNullOrBlank()) {
            showDialog("启动快捷方式失败", "快捷方式信息不完整")
            return
        }
        scope.launch {
            val result = ShortcutController.startShortcut(packageName, shortcutId, kind)
            if (!result.success) {
                showDialog("启动快捷方式失败", result.error ?: "未知错误")
            }
        }
    }

    private fun powerMenu() {
        if (!AiKeyAccessibilityService.performGlobalActionSafe(
                AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            )
        ) {
            showDialog("电源菜单", "需要开启无障碍服务，或当前系统不支持电源菜单。")
        }
    }

    private fun wakeXiaobu() {
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            showDialog("Shizuku 未授权", "唤醒小布需要先授权 Shizuku。")
            return
        }
        scope.launch {
            val result = ShizukuShell.exec(
                "am start -n com.heytap.speechassist/.business.lockscreen.FloatSpeechActivity",
                COMMAND_TIMEOUT_MS
            )
            if (!result.isSuccess) {
                showDialog(
                    "唤醒小布失败",
                    result.error ?: result.stderr.ifBlank {
                        if (result.timedOut) "执行超时" else "退出码 ${result.exitCode}"
                    }
                )
            }
        }
    }

    private fun xiaobuScreenMemory() {
        val success = AiKeyAccessibilityService.instance?.performThreeFingerSwipeUp() == true
        if (!success) {
            showDialog("小布记屏", "需要开启无障碍服务，且系统接受手势注入。")
        }
    }

    private fun xiaobuScreenRecognition() {
        val success = AiKeyAccessibilityService.instance?.performTwoFingerLongPress() == true
        if (!success) {
            showDialog("小布识屏", "需要开启无障碍服务，且系统接受手势注入。")
        }
    }

    private fun mediaKey(keyCode: Int) {
        val audioManager = appContext.getSystemService(AudioManager::class.java) ?: return
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun runShizukuCommand(action: ActionConfig) {
        val command = action.command?.trim().orEmpty()
        if (command.isEmpty()) {
            showDialog("Shizuku 命令", "命令为空，请先编辑动作")
            return
        }
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            showDialog("Shizuku 未授权", "请先在权限页授权 Shizuku，再执行命令。")
            return
        }
        scope.launch {
            val result = ShizukuShell.exec(command, COMMAND_TIMEOUT_MS)
            val text = formatCommandResult(command, result)
            val hasFeedback = action.showOutput || action.showExitCode
            if (!hasFeedback) {
                if (!result.isSuccess) {
                    toast(text.take(600))
                }
                return@launch
            }
            if (action.outputMode == OutputMode.DIALOG) {
                showDialog("Shizuku 命令", text)
            } else {
                toast(text.take(600))
            }
        }
    }

    private fun openPresetDeepLink(presetId: String?) {
        val preset = DeepLinkPreset.fromId(presetId)
        if (preset == null) {
            showDialog("预设跳转", "预设不存在，请重新选择")
            return
        }
        if (preset.isCommand) {
            runPresetCommand(preset)
        } else {
            openDeepLink(preset.uri)
        }
    }

    private fun runPresetCommand(preset: DeepLinkPreset) {
        val command = preset.command?.trim().orEmpty()
        if (command.isEmpty()) {
            showDialog("预设跳转", "预设命令为空，请重新选择")
            return
        }
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            showDialog("Shizuku 未授权", "请先在权限页授权 Shizuku，再执行命令。")
            return
        }
        scope.launch {
            val result = ShizukuShell.exec(command, COMMAND_TIMEOUT_MS)
            if (!result.isSuccess) {
                showDialog(
                    "预设命令失败",
                    result.error ?: result.stderr.ifBlank {
                        if (result.timedOut) "执行超时" else "退出码 ${result.exitCode}"
                    }
                )
            }
        }
    }

    private fun openDeepLink(rawLink: String?) {
        val link = rawLink?.trim().orEmpty()
        if (link.isEmpty()) {
            showDialog("打开深度链接", "链接为空，请先编辑动作")
            return
        }
        var intent = try {
            DeepLinkParser.parse(link)
        } catch (t: Throwable) {
            showDialog("链接无效", t.message ?: "无法解析这个链接")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        var handlers = runCatching {
            appContext.packageManager.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())

        // 某些 app 只认带 #Intent 片段的原始 URI，解析后反而找不到组件，做个兜底。
        if (handlers.isEmpty() && link.contains("#Intent;", ignoreCase = true)) {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(link))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val fallbackHandlers = runCatching {
                appContext.packageManager.queryIntentActivities(fallback, 0)
            }.getOrDefault(emptyList())
            if (fallbackHandlers.isNotEmpty()) {
                intent = fallback
                handlers = fallbackHandlers
            }
        }

        if (handlers.isEmpty()) {
            showDialog("无法打开链接", "没有应用可以处理这个链接。")
            return
        }
        try {
            if (handlers.size > 1) {
                appContext.startActivity(
                    Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } else {
                appContext.startActivity(intent)
            }
        } catch (t: Throwable) {
            showDialog("无法打开链接", t.message ?: "系统拒绝了这次跳转")
        }
    }

    private fun startActivitySafely(intent: Intent, errorTitle: String) {
        try {
            appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            showDialog(errorTitle, "没有找到可以处理该操作的应用。")
        } catch (t: Throwable) {
            showDialog(errorTitle, t.message ?: "系统拒绝了这次操作")
        }
    }

    private fun formatCommandResult(command: String, result: ShizukuShell.Result): String {
        return buildString {
            appendLine("命令：")
            appendLine(command)
            appendLine()
            if (result.error != null) {
                appendLine("错误：${result.error}")
            }
            if (result.timedOut) {
                appendLine("执行超时（${COMMAND_TIMEOUT_MS / 1000} 秒）")
            }
            result.exitCode?.let { appendLine("退出码：$it") }
            if (result.stdout.isNotBlank()) {
                appendLine()
                appendLine("--- 标准输出 ---")
                append(result.stdout.take(MAX_DIALOG_CHARS))
            }
            if (result.stderr.isNotBlank()) {
                appendLine()
                appendLine("--- 错误输出 ---")
                append(result.stderr.take(MAX_DIALOG_CHARS))
            }
        }.trim()
    }

    private fun showDialog(title: String, message: String) {
        val intent = Intent(appContext, MessageDialogActivity::class.java)
            .putExtra(MessageDialogActivity.EXTRA_TITLE, title)
            .putExtra(MessageDialogActivity.EXTRA_MESSAGE, message)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            appContext.startActivity(intent)
        }.onFailure {
            toast("$title：$message")
        }
    }

    private fun toast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        } else {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val COMMAND_TIMEOUT_MS = 20_000L
        private const val MAX_DIALOG_CHARS = 8_000
    }
}
