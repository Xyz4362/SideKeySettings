package com.example.aikey.service

import android.app.NotificationChannel
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.aikey.MainActivity
import com.example.aikey.R
import com.example.aikey.actions.ActionExecutor
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.actions.ShizukuShell
import com.example.aikey.data.ActionType
import com.example.aikey.data.AppPrefs
import com.example.aikey.data.Gesture
import com.example.aikey.input.AiKeyRouter
import com.example.aikey.input.GestureDetector
import com.example.aikey.input.KeyLogStore
import com.example.aikey.input.KeySignal
import com.example.aikey.input.LogcatMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

class AiKeyService : Service(), CoroutineScope {
    private val serviceJob = SupervisorJob()
    override val coroutineContext: CoroutineContext
        get() = Dispatchers.Main + serviceJob

    private lateinit var prefs: AppPrefs
    private lateinit var executor: ActionExecutor
    private lateinit var gestureDetector: GestureDetector
    private lateinit var logcatMonitor: LogcatMonitor
    private var foregroundStarted = false

    private val routerListener: (KeySignal) -> Unit = { signal ->
        gestureDetector.onSignal(signal)
    }

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        executor = ActionExecutor(this)
        gestureDetector = GestureDetector(this, prefs) { gesture ->
            handleGesture(gesture)
        }
        logcatMonitor = LogcatMonitor(this) { signal ->
            AiKeyRouter.emit(signal)
        }
        KeyLogStore.enabled = prefs.logExportEnabled
        AiKeyRouter.addListener(routerListener)
        createNotificationChannel()
        startForegroundCompat(buildNotification())
        _isRunning.value = true
        KeyLogStore.add("service", "service created")

        launch {
            ShizukuManager.status.collect {
                syncLogcat()
            }
        }

        if (!prefs.serviceEnabled) {
            stopSelf()
            return
        }
        syncLogcat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!prefs.serviceEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!foregroundStarted) {
            startForegroundCompat(buildNotification())
        }
        _isRunning.value = true
        syncLogcat()
        if (intent?.action == ACTION_CAPTURE_ALL_LOGS) {
            captureAllLogs()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        KeyLogStore.add("service", "service destroyed")
        AiKeyRouter.removeListener(routerListener)
        gestureDetector.reset()
        logcatMonitor.stop()
        _isRunning.value = false
        serviceJob.cancel()
        super.onDestroy()
    }

    private fun handleGesture(gesture: Gesture) {
        _lastGesture.value = gesture.label
        KeyLogStore.add("gesture", "detected ${gesture.label}")

        if (prefs.blacklistEnabled && AiKeyAccessibilityService.isConnected()) {
            val foreground = AiKeyAccessibilityService.currentForegroundPackage()
            if (foreground != null && foreground in prefs.blacklistPackages) {
                KeyLogStore.add("gesture", "ignored: foreground package blacklisted: $foreground")
                return
            }
        }

        val action = prefs.getAction(gesture)
        if (action.type == ActionType.NONE) {
            KeyLogStore.add("gesture", "ignored: action is NONE")
            return
        }
        if (isLockedOrScreenOff() && !prefs.isRunWhenLocked(gesture)) {
            KeyLogStore.add("gesture", "ignored: screen locked/off and not allowed")
            return
        }
        if (prefs.isHapticEnabled(gesture)) {
            vibrate()
        }
        executor.execute(action)
    }

    private fun isLockedOrScreenOff(): Boolean {
        val powerManager = getSystemService(PowerManager::class.java)
        if (powerManager?.isInteractive != true) return true
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        return keyguardManager?.isKeyguardLocked == true
    }

    private fun vibrate() {
        runCatching {
            val manager = getSystemService(VibratorManager::class.java)
            manager.defaultVibrator.vibrate(
                VibrationEffect.createOneShot(30L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    private fun syncLogcat() {
        if (prefs.serviceEnabled && ShizukuManager.status.value == ShizukuManager.Status.GRANTED) {
            logcatMonitor.start()
        } else {
            logcatMonitor.stop()
        }
    }


    private fun captureAllLogs() {
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            Toast.makeText(this, "Shizuku 未授权，无法抓取日志", Toast.LENGTH_SHORT).show()
            return
        }
        if (!prefs.logExportEnabled) {
            Toast.makeText(this, "请先开启「记录按键日志」", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "开始抓取 20 秒日志，请按侧键", Toast.LENGTH_SHORT).show()
        launch(Dispatchers.IO) {
            val process = runCatching {
                ShizukuShell.newProcess(arrayOf("sh", "-c", "logcat -T 1 -v brief *:V"))
            }.getOrNull()
            if (process == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@AiKeyService, "无法启动 logcat", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val killer = launch {
                delay(CAPTURE_ALL_TIMEOUT_MS)
                runCatching { process.destroy() }
            }
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        if (isInterestingLogLine(line)) {
                            KeyLogStore.add("broad", line)
                        }
                    }
                }
            } catch (_: Throwable) {
                // 超时或进程被终止时直接结束抓取
            } finally {
                killer.cancel()
                runCatching { process.destroy() }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(this@AiKeyService, "抓取结束，请导出按键日志", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun isInterestingLogLine(line: String): Boolean {
        val lower = line.lowercase()
        return INTERESTING_LOG_WORDS.any { lower.contains(it) }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_service),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): android.app.Notification {
        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = getString(R.string.notification_text)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(launchIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        foregroundStarted = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL_ID = "ai_key_service"
        private const val NOTIFICATION_ID = 100
        private const val ACTION_CAPTURE_ALL_LOGS = "com.example.aikey.action.CAPTURE_ALL_LOGS"
        private const val CAPTURE_ALL_TIMEOUT_MS = 20_000L
        private val INTERESTING_LOG_WORDS = listOf(
            "keycode", "key_event", "keyevent", "action_button", "ai_key", "f13",
            "326", "690", "oplus", "keylog", "actionbutton"
        )

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastGesture = MutableStateFlow("")
        val lastGesture: StateFlow<String> = _lastGesture.asStateFlow()

        fun start(context: Context) {
            if (!AppPrefs(context).serviceEnabled) return
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AiKeyService::class.java)
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AiKeyService::class.java))
        }

        fun captureLogs(context: Context) {
            if (!AppPrefs(context).serviceEnabled) return
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AiKeyService::class.java).setAction(ACTION_CAPTURE_ALL_LOGS)
                )
            }
        }
    }
}
