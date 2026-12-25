package com.example.aikey.shortcuts

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.UserHandle
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs as a Shizuku UserService (shell uid). The shell uid has
 * ACCESS_SHORTCUTS, so LauncherApps can query and launch other apps'
 * static, dynamic and pinned shortcuts.
 */
class ShortcutUserService : IShortcutUserService.Stub {
    private val appContext: Context?
    private var launcherApps: LauncherApps? = null
    private var launcherAppsError: String? = null
    private var userHandle: UserHandle = Process.myUserHandle()

    @Suppress("unused")
    constructor() : super() {
        appContext = null
    }

    @Suppress("unused")
    constructor(context: Context?) : super() {
        appContext = context
    }

    @Synchronized
    override fun listShortcuts(packages: Array<String>?, kind: Int): String {
        val ensureError = ensureLauncherApps()
        if (ensureError != null) return errorJson(ensureError)
        val flags = queryFlags(kind) ?: return errorJson("未知快捷方式类型: $kind")

        val result = JSONArray()
        val seen = HashSet<String>()
        var lastError: String? = null
        val queryPackages = packages ?: emptyArray()

        for (packageName in queryPackages) {
            if (packageName.isBlank()) continue
            val query = LauncherApps.ShortcutQuery()
                .setPackage(packageName)
                .setQueryFlags(flags)
            val shortcuts = try {
                launcherApps?.getShortcuts(query, userHandle).orEmpty()
            } catch (t: Throwable) {
                lastError = "查询 $packageName 失败：${describe(t)}"
                Log.w(TAG, lastError, t)
                // 权限/服务级错误对每个包都一样，避免重复查询几十次。
                if (t is SecurityException) break
                continue
            }
            for (shortcut in shortcuts) {
                if (!matchesKind(shortcut, kind)) continue
                val enabled = runCatching { shortcut.isEnabled }.getOrDefault(true)
                if (!enabled) continue
                val id = runCatching { shortcut.id }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
                val key = "$packageName:$id"
                if (!seen.add(key)) continue
                val title = shortcutTitle(shortcut, id)
                result.put(
                    JSONObject()
                        .put("packageName", packageName)
                        .put("shortcutId", id)
                        .put("title", title)
                )
            }
        }

        Log.i(TAG, "listShortcuts kind=$kind packages=${queryPackages.size} result=${result.length()} error=$lastError")
        val json = JSONObject()
        json.put("success", true)
        json.put("shortcuts", result)
        json.put("error", lastError ?: JSONObject.NULL)
        return json.toString()
    }

    @Synchronized
    override fun startShortcut(packageName: String, shortcutId: String): String {
        val ensureError = ensureLauncherApps()
        if (ensureError != null) return actionJson(false, ensureError)
        if (packageName.isBlank() || shortcutId.isBlank()) {
            return actionJson(false, "快捷方式信息不完整")
        }
        return try {
            launcherApps?.startShortcut(packageName, shortcutId, null, null, userHandle)
            Log.i(TAG, "startShortcut ok: $packageName/$shortcutId")
            actionJson(true, null)
        } catch (t: Throwable) {
            val message = "启动快捷方式失败：${describe(t)}"
            Log.w(TAG, message, t)
            actionJson(false, message)
        }
    }

    override fun exit() {
        destroy()
    }

    override fun destroy() {
        Log.i(TAG, "destroy")
        System.exit(0)
    }

    private fun ensureLauncherApps(): String? {
        if (launcherApps != null) return null
        if (launcherAppsError != null) return launcherAppsError
        return try {
            val context = createShellContext()
            val service = context.getSystemService(LauncherApps::class.java)
                ?: Class.forName("android.content.pm.LauncherApps")
                    .getDeclaredConstructor(Context::class.java)
                    .apply { isAccessible = true }
                    .newInstance(context) as LauncherApps
            launcherApps = service
            userHandle = Process.myUserHandle()
            launcherAppsError = null
            Log.i(TAG, "LauncherApps ready, context pkg=${context.packageName}, uid=${Process.myUid()}")
            null
        } catch (t: Throwable) {
            val message = "无法获取 LauncherApps：${describe(t)}"
            launcherAppsError = message
            Log.w(TAG, message, t)
            message
        }
    }

    private fun createShellContext(): Context {
        val flags = Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY
        var last: Throwable? = null

        runCatching {
            appContext?.createPackageContext(SHELL_PACKAGE, flags)
        }.onSuccess { if (it != null) return it }.onFailure { last = it }

        val activityThreadClass = runCatching {
            Class.forName("android.app.ActivityThread")
        }.getOrNull()
        val systemContext = if (activityThreadClass != null) {
            runCatching {
                val current = activityThreadClass.getDeclaredMethod("currentActivityThread").invoke(null)
                activityThreadClass.getDeclaredMethod("getSystemContext").invoke(current) as Context
            }.getOrNull() ?: runCatching {
                val systemMain = activityThreadClass.getDeclaredMethod("systemMain").invoke(null)
                activityThreadClass.getDeclaredMethod("getSystemContext").invoke(systemMain) as Context
            }.getOrNull()
        } else {
            null
        }

        if (systemContext != null) {
            runCatching {
                systemContext.createPackageContext(SHELL_PACKAGE, flags)
            }.onSuccess { return it }.onFailure { last = it }

            runCatching {
                val method = systemContext.javaClass.getMethod(
                    "createPackageContextAsUser",
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    UserHandle::class.java
                )
                method.invoke(systemContext, SHELL_PACKAGE, flags, Process.myUserHandle()) as Context
            }.onSuccess { return it }.onFailure { last = it }
        }

        throw IllegalStateException(
            "无法创建 $SHELL_PACKAGE Context：${last?.let { describe(it) } ?: "未知错误"}"
        )
    }

    private fun queryFlags(kind: Int): Int? {
        return when (kind) {
            KIND_STATIC -> LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            KIND_DYNAMIC -> LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
            KIND_PINNED ->
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED_BY_ANY_LAUNCHER
            else -> null
        }
    }

    private fun matchesKind(shortcut: ShortcutInfo, kind: Int): Boolean {
        return when (kind) {
            KIND_STATIC -> shortcut.isDeclaredInManifest
            KIND_DYNAMIC -> shortcut.isDynamic
            KIND_PINNED -> shortcut.isPinned
            else -> false
        }
    }

    private fun shortcutTitle(shortcut: ShortcutInfo, fallback: String): String {
        return runCatching { shortcut.shortLabel?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: runCatching { shortcut.longLabel?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private fun actionJson(success: Boolean, error: String?): String {
        return JSONObject()
            .put("success", success)
            .put("error", error ?: JSONObject.NULL)
            .toString()
    }

    private fun errorJson(error: String): String {
        return JSONObject()
            .put("success", false)
            .put("error", error)
            .toString()
    }

    private fun describe(t: Throwable): String {
        var current = t
        while (current.cause != null && current.cause !== current) {
            current = current.cause!!
        }
        return "${current.javaClass.simpleName}: ${current.message ?: "无错误信息"}"
    }

    companion object {
        private const val TAG = "ShortcutUserService"
        private const val SHELL_PACKAGE = "com.android.shell"
        const val KIND_STATIC = 1
        const val KIND_DYNAMIC = 2
        const val KIND_PINNED = 3
    }
}
