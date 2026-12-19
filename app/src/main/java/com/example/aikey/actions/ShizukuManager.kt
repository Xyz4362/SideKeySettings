package com.example.aikey.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

object ShizukuManager {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val PERMISSION_API_V23 = "moe.shizuku.manager.permission.API_V23"
    const val REQUEST_CODE = 1001

    enum class Status {
        NOT_INSTALLED,
        NOT_RUNNING,
        PERMISSION_DENIED,
        GRANTED
    }

    private val _status = MutableStateFlow(Status.NOT_INSTALLED)
    val status: StateFlow<Status> = _status.asStateFlow()

    private var initialized = false
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) {
            refresh(appContext)
            return
        }
        initialized = true
        try {
            Shizuku.addBinderReceivedListenerSticky {
                refresh(appContext)
            }
            Shizuku.addBinderDeadListener {
                refresh(appContext)
            }
            Shizuku.addRequestPermissionResultListener { _, _ ->
                refresh(appContext)
            }
        } catch (_: Throwable) {
            // Shizuku 未安装或版本过旧时忽略，refresh() 会给出准确状态。
        }
        refresh(appContext)
    }

    fun refresh(context: Context) {
        // 先看 Binder，而不是先查官方包名。
        // 这样 Shizuku 的分支/变体（不同包名）只要服务在运行也能被识别。
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!alive) {
            _status.value = if (isManagerInstalled(context)) {
                Status.NOT_RUNNING
            } else {
                Status.NOT_INSTALLED
            }
            return
        }
        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        _status.value = if (granted) Status.GRANTED else Status.PERMISSION_DENIED
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        } catch (_: Throwable) {
            // 状态页会提示用户先启动 Shizuku。
        }
    }

    fun isManagerInstalled(context: Context): Boolean {
        if (isPackageInstalled(context, SHIZUKU_PACKAGE)) return true
        return try {
            context.packageManager.getPackagesHoldingPermissions(
                arrayOf(PERMISSION_API_V23),
                0
            ).isNotEmpty()
        } catch (_: Throwable) {
            false
        }
    }

    fun openShizuku(context: Context) {
        val packageManager = context.packageManager
        val candidates = mutableListOf<String>()
        runCatching {
            packageManager.getPackagesHoldingPermissions(
                arrayOf(PERMISSION_API_V23),
                0
            ).forEach { candidates.add(it.packageName) }
        }
        if (SHIZUKU_PACKAGE !in candidates) candidates.add(SHIZUKU_PACKAGE)

        val launchIntent = candidates.asSequence()
            .sortedBy { if (it == SHIZUKU_PACKAGE) 0 else 1 }
            .mapNotNull { packageManager.getLaunchIntentForPackage(it) }
            .firstOrNull()

        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }
                .onFailure { openDownloadPage(context) }
        } else {
            openDownloadPage(context)
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun openDownloadPage(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
