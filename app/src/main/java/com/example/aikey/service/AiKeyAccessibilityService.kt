package com.example.aikey.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.WindowInsets
import android.view.WindowManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.example.aikey.data.AppPrefs
import com.example.aikey.input.AiKeyRouter
import com.example.aikey.input.KeyLogStore
import com.example.aikey.input.KeySignal
import com.example.aikey.input.KeySignalType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class AiKeyAccessibilityService : AccessibilityService() {
    private var lastKeepAliveAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
        serviceInfo?.let {
            it.flags = it.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            setServiceInfo(it)
        }
        KeyLogStore.add("a11y", "service connected")
        AiKeyService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            event.packageName?.toString()?.takeIf { it.isNotBlank() }?.let {
                foregroundPackage = it
            }
            val now = SystemClock.elapsedRealtime()
            if (now - lastKeepAliveAt > KEEP_ALIVE_INTERVAL_MS) {
                lastKeepAliveAt = now
                AiKeyService.start(this)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!AppPrefs(this).serviceEnabled) return false
        if (!isAiKey(event)) return false

        KeyLogStore.add(
            "a11y",
            "keyCode=${event.keyCode} (${KeyEvent.keyCodeToString(event.keyCode)}) " +
                "action=${event.action} repeat=${event.repeatCount} downTime=${event.downTime}"
        )

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    AiKeyRouter.emit(KeySignal(KeySignalType.DOWN, source = "a11y"))
                }
            }

            KeyEvent.ACTION_UP -> {
                AiKeyRouter.emit(KeySignal(KeySignalType.UP, source = "a11y"))
            }
        }
        return true
    }

    fun performTwoFingerLongPress(): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val density = metrics.density
        val statusBarTop = runCatching {
            val windowManager = getSystemService(WindowManager::class.java)
            windowManager.currentWindowMetrics.windowInsets.getInsets(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
            ).top
        }.getOrDefault(0)
        // 参考真机 1272x2800：x=469/788，y=122。使用比例 + 状态栏安全距离适配。
        // 在真机参考 y=122 的基础上继续上移一点，靠近状态栏下缘。
        val y = maxOf(statusBarTop + 2f * density, height * 0.0412f)
        val x1 = width * 0.3687f
        val x2 = width * 0.6195f
        val duration = 800L
        val builder = GestureDescription.Builder()
        listOf(x1, x2).forEach { x ->
            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 1f, y)
            }
            builder.addStroke(
                GestureDescription.StrokeDescription(path, 0L, duration)
            )
        }
        return runCatching {
            dispatchGesture(builder.build(), null, null)
        }.getOrDefault(false)
    }

    fun performThreeFingerSwipeUp(): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val startY = height * 0.78f
        val endY = height * 0.53f
        val builder = GestureDescription.Builder()
        listOf(0.35f, 0.5f, 0.65f).forEach { fraction ->
            val x = width * fraction
            val path = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }
            builder.addStroke(
                GestureDescription.StrokeDescription(path, 0L, 300L)
            )
        }
        return runCatching {
            dispatchGesture(builder.build(), null, null)
        }.getOrDefault(false)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        _connected.value = false
        if (instance === this) instance = null
        foregroundPackage = null
        KeyLogStore.add("a11y", "service unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _connected.value = false
        if (instance === this) instance = null
        foregroundPackage = null
        Log.i(TAG, "accessibility destroyed")
        super.onDestroy()
    }

    private fun isAiKey(event: KeyEvent): Boolean {
        if (event.keyCode == 326 || event.keyCode == 690) return true
        val name = KeyEvent.keyCodeToString(event.keyCode).uppercase(Locale.US)
        return name.contains("ACTION_BUTTON") ||
            name.contains("AI_KEY") ||
            name.contains("F13")
    }

    companion object {
        private const val TAG = "AiKeyA11y"
        private const val KEEP_ALIVE_INTERVAL_MS = 10_000L

        @Volatile
        var instance: AiKeyAccessibilityService? = null
            private set

        @Volatile
        var foregroundPackage: String? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        fun isConnected(): Boolean = instance != null

        fun currentForegroundPackage(): String? = foregroundPackage

        fun performGlobalActionSafe(action: Int): Boolean {
            val service = instance ?: return false
            return runCatching { service.performGlobalAction(action) }.getOrDefault(false)
        }
    }
}
