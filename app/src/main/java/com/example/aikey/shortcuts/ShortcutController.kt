package com.example.aikey.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.graphics.drawable.Drawable
import android.os.IBinder
import android.util.Log
import com.example.aikey.BuildConfig
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.input.KeyLogStore
import com.example.aikey.ui.InstalledApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import rikka.shizuku.Shizuku

/**
 * App-side access to other apps' static / dynamic / pinned shortcuts.
 * Queries and launches go through [ShortcutUserService] under Shizuku.
 * Without Shizuku permission, static shortcuts are read on a best-effort
 * basis from manifest XML; dynamic and pinned shortcuts are unavailable.
 */
object ShortcutController {
    private const val TAG = "ShortcutController"
    private const val CONNECT_TIMEOUT_MS = 12_000L
    private const val BINDER_TIMEOUT = "连接快捷方式 UserService 超时"
    private const val SHIZUKU_DENIED = "当前没有shizuku权限"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var service: IShortcutUserService? = null

    @Volatile
    private var pendingConnect: CompletableDeferred<Unit>? = null

    private val mutex = Mutex()
    private var initialized = false
    private var listenerRegistered = false

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(
                requireContext().packageName,
                ShortcutUserService::class.java.name
            )
        )
            .daemon(false)
            .tag("shortcuts")
            .processNameSuffix("shortcuts")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) {
                failPending("快捷方式 UserService 返回了无效 Binder")
                return
            }
            service = IShortcutUserService.Stub.asInterface(binder)
            Log.i(TAG, "Shortcut UserService connected: ${name?.className}")
            KeyLogStore.add("Shortcut", "UserService 已连接")
            pendingConnect?.complete(Unit)
            pendingConnect = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            Log.w(TAG, "Shortcut UserService disconnected")
            KeyLogStore.add("Shortcut", "UserService 已断开")
            failPending("快捷方式 UserService 已断开")
        }

        override fun onBindingDied(name: ComponentName?) {
            service = null
            Log.w(TAG, "Shortcut UserService binding died")
            KeyLogStore.add("Shortcut", "UserService Binder 已死亡")
            failPending("快捷方式 UserService Binder 已死亡")
        }

        override fun onNullBinding(name: ComponentName?) {
            service = null
            Log.w(TAG, "Shortcut UserService returned null binding")
            KeyLogStore.add("Shortcut", "UserService 无法绑定")
            failPending("无法绑定快捷方式 UserService")
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        initialized = true
        try {
            if (!listenerRegistered) {
                Shizuku.addBinderDeadListener {
                    service = null
                    failPending("Shizuku 连接已断开")
                }
                listenerRegistered = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "register Shizuku dead listener failed", t)
        }
    }

    suspend fun loadShortcuts(
        kind: ShortcutKind,
        apps: List<InstalledApp>
    ): ShortcutLoadResult {
        val context = appContext ?: return ShortcutLoadResult(error = "快捷方式控制器未初始化")
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            return loadFallback(context, kind, apps, shizukuDenied = true)
        }
        return mutex.withLock {
            loadLocked(context, kind, apps)
        }
    }

    suspend fun startShortcut(
        packageName: String?,
        shortcutId: String?,
        kind: ShortcutKind
    ): ShortcutActionResult {
        val context = appContext ?: return ShortcutActionResult(false, "快捷方式控制器未初始化")
        if (packageName.isNullOrBlank() || shortcutId.isNullOrBlank()) {
            return ShortcutActionResult(false, "快捷方式信息不完整")
        }
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            return if (kind == ShortcutKind.STATIC) {
                withContext(Dispatchers.IO) {
                    StaticShortcutParser.launchStaticShortcut(context, packageName, shortcutId)
                }
            } else {
                ShortcutActionResult(false, SHIZUKU_DENIED)
            }
        }
        return mutex.withLock {
            startLocked(context, packageName, shortcutId, kind)
        }
    }

    private suspend fun loadLocked(
        context: Context,
        kind: ShortcutKind,
        apps: List<InstalledApp>
    ): ShortcutLoadResult {
        val connectError = ensureService()
        if (connectError != null) {
            return fallbackWithError(context, kind, apps, connectError)
        }
        val svc = service
        if (svc == null) {
            return fallbackWithError(context, kind, apps, "快捷方式 UserService 未连接")
        }
        return try {
            val packages = apps.map { it.packageName }.distinct().toTypedArray()
            val raw = withContext(Dispatchers.IO) { svc.listShortcuts(packages, kind.code) }
            val parsed = parseList(raw, apps, kind)
            if (parsed.shortcuts.isEmpty() && parsed.error != null) {
                val fallback = loadStaticIfNeeded(context, kind, apps)
                parsed.copy(shortcuts = fallback)
            } else {
                parsed
            }
        } catch (t: Throwable) {
            clearServiceAfterFailure(t)
            fallbackWithError(context, kind, apps, "读取快捷方式失败：${describe(t)}")
        }
    }

    private suspend fun startLocked(
        context: Context,
        packageName: String,
        shortcutId: String,
        kind: ShortcutKind
    ): ShortcutActionResult {
        val connectError = ensureService()
        if (connectError != null) {
            return startWithFallback(context, packageName, shortcutId, kind, connectError)
        }
        val svc = service
        if (svc == null) {
            return startWithFallback(context, packageName, shortcutId, kind, "快捷方式 UserService 未连接")
        }
        return try {
            val raw = withContext(Dispatchers.IO) { svc.startShortcut(packageName, shortcutId) }
            val result = parseAction(raw)
            if (result.success) return result
            if (kind == ShortcutKind.STATIC) {
                val fallback = withContext(Dispatchers.IO) {
                    StaticShortcutParser.launchStaticShortcut(context, packageName, shortcutId)
                }
                if (fallback.success) fallback else result
            } else {
                result
            }
        } catch (t: Throwable) {
            clearServiceAfterFailure(t)
            startWithFallback(context, packageName, shortcutId, kind, "启动快捷方式失败：${describe(t)}")
        }
    }

    private suspend fun startWithFallback(
        context: Context,
        packageName: String,
        shortcutId: String,
        kind: ShortcutKind,
        error: String
    ): ShortcutActionResult {
        if (kind != ShortcutKind.STATIC) return ShortcutActionResult(false, error)
        val fallback = withContext(Dispatchers.IO) {
            StaticShortcutParser.launchStaticShortcut(context, packageName, shortcutId)
        }
        return if (fallback.success) fallback else ShortcutActionResult(false, error)
    }

    private suspend fun fallbackWithError(
        context: Context,
        kind: ShortcutKind,
        apps: List<InstalledApp>,
        error: String
    ): ShortcutLoadResult {
        val fallback = loadStaticIfNeeded(context, kind, apps)
        return ShortcutLoadResult(
            shortcuts = fallback,
            error = error,
            shizukuDenied = false,
            notice = if (fallback.isNotEmpty()) "仅显示无 Shizuku 时可读取的静态快捷方式" else null
        )
    }

    private suspend fun loadStaticIfNeeded(
        context: Context,
        kind: ShortcutKind,
        apps: List<InstalledApp>
    ): List<AppShortcut> {
        if (kind != ShortcutKind.STATIC) return emptyList()
        return withContext(Dispatchers.IO) {
            StaticShortcutParser.loadStaticShortcuts(context, apps)
        }
    }

    private suspend fun loadFallback(
        context: Context,
        kind: ShortcutKind,
        apps: List<InstalledApp>,
        shizukuDenied: Boolean
    ): ShortcutLoadResult {
        if (kind != ShortcutKind.STATIC) {
            return ShortcutLoadResult(
                shortcuts = emptyList(),
                error = null,
                shizukuDenied = shizukuDenied,
                notice = "没有 Shizuku 权限时无法读取其他应用的${kind.label}"
            )
        }
        return ShortcutLoadResult(
            shortcuts = withContext(Dispatchers.IO) {
                StaticShortcutParser.loadStaticShortcuts(context, apps)
            },
            error = null,
            shizukuDenied = shizukuDenied,
            notice = "没有 Shizuku 权限，仅显示可直接读取的静态快捷方式"
        )
    }

    private suspend fun ensureService(): String? {
        if (service != null) return null
        val context = appContext ?: return "快捷方式控制器未初始化"
        if (ShizukuManager.status.value != ShizukuManager.Status.GRANTED) {
            return SHIZUKU_DENIED
        }
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return "Shizuku 未运行或连接已断开"
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
        if (version < 10) return "Shizuku 版本过低，需要 v10 及以上的 UserService 支持"

        val existing = pendingConnect
        val deferred = existing ?: CompletableDeferred<Unit>().also { created ->
            pendingConnect = created
            try {
                Shizuku.bindUserService(serviceArgs, serviceConnection)
            } catch (t: Throwable) {
                pendingConnect = null
                created.completeExceptionally(t)
            }
        }

        val waitError: String? = withContext(Dispatchers.Main) {
            val outcome: String? = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                try {
                    deferred.await()
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    describe(t)
                }
            }
            when {
                outcome != null -> outcome
                service != null -> null
                else -> BINDER_TIMEOUT
            }
        }
        if (waitError != null) {
            if (pendingConnect === deferred) pendingConnect = null
            log("绑定快捷方式 UserService 失败：$waitError")
            return "连接快捷方式 UserService 失败：$waitError"
        }
        if (service == null) return "连接快捷方式 UserService 失败：未获取到服务"
        return null
    }

    private fun parseList(raw: String, apps: List<InstalledApp>, kind: ShortcutKind): ShortcutLoadResult {
        val appMap = apps.associateBy { it.packageName }
        val context = appContext
        return try {
            val json = JSONObject(raw)
            val success = json.optBoolean("success", false)
            val error = if (json.isNull("error")) null else json.optString("error")
                .takeIf { it.isNotBlank() && it != "null" }
            if (!success) {
                return ShortcutLoadResult(error = error ?: "读取快捷方式失败")
            }
            val array = json.optJSONArray("shortcuts")
            val shortcuts = mutableListOf<AppShortcut>()
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val pkg = item.optString("packageName").takeIf { it.isNotBlank() } ?: continue
                    val shortcutId = item.optString("shortcutId").takeIf { it.isNotBlank() } ?: continue
                    val title = item.optString("title").takeIf { it.isNotBlank() } ?: shortcutId
                    val app = appMap[pkg] ?: resolveApp(context, pkg)
                    shortcuts.add(
                        AppShortcut(
                            packageName = pkg,
                            appLabel = app?.label ?: pkg,
                            shortcutId = shortcutId,
                            title = title,
                            kind = kind,
                            icon = app?.icon
                        )
                    )
                }
            }
            ShortcutLoadResult(shortcuts = shortcuts, error = error)
        } catch (t: Throwable) {
            ShortcutLoadResult(error = "解析快捷方式失败：${describe(t)}")
        }
    }

    private fun parseAction(raw: String): ShortcutActionResult {
        return try {
            val json = JSONObject(raw)
            val success = json.optBoolean("success", false)
            val error = if (json.isNull("error")) null else json.optString("error")
                .takeIf { it.isNotBlank() && it != "null" }
            ShortcutActionResult(success, if (success) null else (error ?: "启动快捷方式失败"))
        } catch (t: Throwable) {
            ShortcutActionResult(false, "解析启动结果失败：${describe(t)}")
        }
    }

    private fun resolveApp(context: Context?, packageName: String): InstalledApp? {
        val appContext = context ?: return null
        return runCatching {
            val pm = appContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            val label = info.loadLabel(pm).toString().ifBlank { packageName }
            val icon: Drawable = info.loadIcon(pm)
            InstalledApp(packageName, label, icon)
        }.getOrNull()
    }

    private fun clearServiceAfterFailure(t: Throwable) {
        service = null
        pendingConnect = null
        val cause = unwrap(t)
        Log.w(TAG, "Shortcut UserService call failed", cause)
        KeyLogStore.add("Shortcut", "UserService 调用失败: ${cause.javaClass.simpleName}: ${cause.message}")
    }

    private fun failPending(message: String) {
        val pending = pendingConnect
        pendingConnect = null
        if (pending != null && !pending.isCompleted) {
            pending.completeExceptionally(IllegalStateException(message))
        }
    }

    private fun requireContext(): Context {
        return appContext ?: error("ShortcutController 尚未初始化")
    }

    private fun log(message: String) {
        Log.i(TAG, message)
        KeyLogStore.add("Shortcut", message)
    }

    private fun describe(t: Throwable): String {
        val cause = unwrap(t)
        return "${cause.javaClass.simpleName}: ${cause.message ?: "无错误信息"}"
    }

    private fun unwrap(t: Throwable): Throwable {
        var current = t
        while (current.cause != null && current.cause !== current) {
            current = current.cause!!
        }
        return current
    }
}
