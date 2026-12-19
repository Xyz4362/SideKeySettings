package com.example.aikey.input

import android.content.Context
import android.os.Build
import com.example.aikey.actions.ShizukuManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

object KeyLogStore {
    @Volatile
    var enabled: Boolean = false

    private val buffer = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun add(source: String, message: String) {
        if (!enabled) return
        val line = "${timeFormat.format(Date())} [$source] $message"
        synchronized(buffer) {
            buffer.addLast(line)
            while (buffer.size > MAX_LINES) {
                buffer.removeFirst()
            }
        }
    }

    fun snapshot(): String {
        synchronized(buffer) {
            return buffer.joinToString("\n")
        }
    }

    fun clear() {
        synchronized(buffer) {
            buffer.clear()
        }
    }

    fun buildExportText(context: Context): String {
        val shizuku = when (ShizukuManager.status.value) {
            ShizukuManager.Status.GRANTED -> "已授权"
            ShizukuManager.Status.PERMISSION_DENIED -> "未授权"
            ShizukuManager.Status.NOT_RUNNING -> "未运行"
            ShizukuManager.Status.NOT_INSTALLED -> "未安装"
        }
        val header = buildString {
            appendLine("# 侧键设置按键日志")
            appendLine("# 时间: ${Date()}")
            appendLine("# 设备: ${Build.BRAND} ${Build.MODEL}")
            appendLine("# 系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("# Shizuku: $shizuku")
            appendLine("# 无障碍: ${if (com.example.aikey.service.AiKeyAccessibilityService.isConnected()) "已连接" else "未连接"}")
            appendLine("# ------------------------------")
        }
        return header + snapshot()
    }

    fun logFile(context: Context): File {
        return File(File(context.filesDir, "logs"), "ai_key_log.txt")
    }

    fun logFilePath(context: Context): String {
        return logFile(context).absolutePath
    }

    fun writeExportFile(context: Context): File? {
        if (!enabled) return null
        if (snapshot().isBlank()) return null
        val file = logFile(context)
        file.parentFile?.mkdirs()
        file.writeText(buildExportText(context))
        return file
    }

    fun deleteLogFile(context: Context) {
        val file = logFile(context)
        runCatching { if (file.exists()) file.delete() }
        runCatching {
            val dir = file.parentFile
            if (dir != null && dir.exists() && dir.list()?.isEmpty() == true) {
                dir.delete()
            }
        }
    }

    private const val MAX_LINES = 2000
}
