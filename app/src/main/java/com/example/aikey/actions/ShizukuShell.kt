package com.example.aikey.actions

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.Reader
import java.util.concurrent.TimeUnit

object ShizukuShell {
    data class Result(
        val exitCode: Int?,
        val stdout: String,
        val stderr: String,
        val timedOut: Boolean,
        val error: String? = null
    ) {
        val isSuccess: Boolean
            get() = error == null && !timedOut && exitCode == 0
    }

    suspend fun exec(command: String, timeoutMs: Long = 20_000L): Result = withContext(Dispatchers.IO) {
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            return@withContext Result(null, "", "", false, "Shizuku 未授权")
        }
        if (command.isBlank()) {
            return@withContext Result(null, "", "", false, "命令为空")
        }
        val process = try {
            newProcess(arrayOf("sh", "-c", command))
        } catch (t: Throwable) {
            return@withContext Result(null, "", "", false, t.message ?: "无法启动 Shizuku 进程")
        }

        coroutineScope {
            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val stdoutJob = async(Dispatchers.IO) {
                runCatching {
                    process.inputStream.bufferedReader().use { readLimited(it, stdout) }
                }
            }
            val stderrJob = async(Dispatchers.IO) {
                runCatching {
                    process.errorStream.bufferedReader().use { readLimited(it, stderr) }
                }
            }

            var finished = try {
                if (process is ShizukuRemoteProcess) {
                    process.waitForTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                } else {
                    process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
                }
            } catch (_: Throwable) {
                runCatching {
                    process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
                }.getOrDefault(false)
            }
            if (!finished && process is ShizukuRemoteProcess) {
                // 某些 Shizuku 版本对 waitForTimeout 的实现有差异，
                // 用 alive() 兜底判断进程是否已经退出。
                finished = runCatching { !process.alive() }.getOrDefault(false)
            }
            if (!finished) {
                runCatching { process.destroyForcibly() }
            }
            stdoutJob.await()
            stderrJob.await()

            Result(
                exitCode = if (finished) runCatching { process.exitValue() }.getOrNull() else null,
                stdout = stdout.toString(),
                stderr = stderr.toString(),
                timedOut = !finished
            )
        }
    }

    fun newProcess(command: Array<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        return method.invoke(null, command, null, null) as Process
    }

    private fun readLimited(reader: Reader, out: StringBuilder) {
        val buffer = CharArray(4096)
        var total = 0
        while (total < MAX_OUTPUT_CHARS) {
            val count = reader.read(buffer)
            if (count < 0) break
            val take = minOf(count, MAX_OUTPUT_CHARS - total)
            out.append(buffer, 0, take)
            total += take
            if (take < count) break
        }
    }

    private const val MAX_OUTPUT_CHARS = 64 * 1024
}
