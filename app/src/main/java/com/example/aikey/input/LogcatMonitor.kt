package com.example.aikey.input

import android.util.Log
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.actions.ShizukuShell
import com.example.aikey.data.Gesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LogcatMonitor(
    private val scope: CoroutineScope,
    private val onSignal: (KeySignal) -> Unit
) {
    @Volatile
    private var process: Process? = null
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) return
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val p = ShizukuShell.newProcess(arrayOf("sh", "-c", LOGCAT_COMMAND))
                    process = p
                    p.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            KeyLogStore.add("logcat", line)
                            parse(line)?.let(onSignal)
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "logcat monitor stopped", t)
                    KeyLogStore.add("logcat", "monitor error: ${t.message}")
                } finally {
                    process = null
                }
                if (isActive) {
                    delay(2000L)
                }
            }
        }
    }

    fun stop() {
        runCatching { process?.destroy() }
        process = null
        job?.cancel()
        job = null
    }

    fun isRunning(): Boolean = job != null

    private fun parse(rawLine: String): KeySignal? {
        val line = rawLine.lowercase()
        if (!isAiKeyLine(line)) return null

        return when {
            line.contains("clickcount=3") || line.contains("clickcount: 3") ||
                line.contains("tripleclick") || line.contains("triple_click") ||
                line.contains("triple tap") -> KeySignal(
                KeySignalType.CLICK,
                Gesture.TRIPLE,
                "logcat",
                rawLine
            )

            line.contains("clickcount=2") || line.contains("clickcount: 2") ||
                line.contains("doubleclick") || line.contains("double_click") ||
                line.contains("double tap") -> KeySignal(
                KeySignalType.CLICK,
                Gesture.DOUBLE,
                "logcat",
                rawLine
            )

            line.contains("longpress") || line.contains("long_press") ||
                line.contains("long press") || line.contains("longclick") -> KeySignal(
                KeySignalType.CLICK,
                Gesture.LONG,
                "logcat",
                rawLine
            )

            ACTION_DOWN_REGEX.containsMatchIn(line) -> KeySignal(
                KeySignalType.DOWN,
                source = "logcat",
                raw = rawLine
            )

            ACTION_UP_REGEX.containsMatchIn(line) -> KeySignal(
                KeySignalType.UP,
                source = "logcat",
                raw = rawLine
            )

            line.contains("click") || line.contains("single") -> KeySignal(
                KeySignalType.CLICK,
                Gesture.SINGLE,
                "logcat",
                rawLine
            )

            else -> null
        }
    }

    private fun isAiKeyLine(line: String): Boolean {
        return AI_KEYCODE_REGEX.containsMatchIn(line) ||
            line.contains("keycode_f13") ||
            line.contains("action_button") ||
            line.contains("ai_key") ||
            line.contains("actionbuttonkeyutils") ||
            line.contains("keylog_opluskeyeventutil")
    }

    companion object {
        private const val TAG = "AiKeyLogcat"
        private const val LOGCAT_COMMAND =
            "logcat -T 1 -v brief Key_event:V OplusKeyEvent:V OplusGesture:V " +
                "KEYLOG_PhoneWindowManagerExtImpl:V MiuiInputKeyEventLog:V MIUIInput:V " +
                "MiAiKeyRule:V ActionButtonKeyUtils:V *:S"

        private val AI_KEYCODE_REGEX = Regex("""keycode\s*[:=]\s*(326|690)\b""")
        private val ACTION_DOWN_REGEX = Regex("""action\s*[:=]\s*(0|action_down)\b""")
        private val ACTION_UP_REGEX = Regex("""action\s*[:=]\s*(1|action_up)\b""")
    }
}
