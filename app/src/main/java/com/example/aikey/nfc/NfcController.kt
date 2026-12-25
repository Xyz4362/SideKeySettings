package com.example.aikey.nfc

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.aikey.BuildConfig
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.input.KeyLogStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import rikka.shizuku.Shizuku

/**
 * App-side facade for NFC control. All actual binder work happens in
 * [NfcUserService] under Shizuku's shell uid.
 */
object NfcController {
    private const val TAG = "NfcController"
    private const val CONNECT_TIMEOUT_MS = 12_000L
    private const val NOT_SUPPORTED = "设备不支持 NFC"
    private const val SHIZUKU_DENIED = "Shizuku 未授权"
    private const val BINDER_TIMEOUT = "连接 NFC UserService 超时"

    private val _state = MutableStateFlow(NfcState.UNKNOWN)
    val state: StateFlow<NfcState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var service: INfcUserService? = null

    @Volatile
    private var pendingConnect: CompletableDeferred<Unit>? = null

    private var receiverRegistered = false
    private var initialized = false
    private var listenerRegistered = false

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(
                requireContext().packageName,
                NfcUserService::class.java.name
            )
        )
            .daemon(false)
            .tag("nfc")
            .processNameSuffix("nfc")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || !binder.pingBinder()) {
                failPending("NFC UserService 返回了无效 Binder")
                return
            }
            service = INfcUserService.Stub.asInterface(binder)
            Log.i(TAG, "NFC UserService connected: ${name?.className}")
            KeyLogStore.add("NFC", "UserService 已连接")
            pendingConnect?.complete(Unit)
            pendingConnect = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            Log.w(TAG, "NFC UserService disconnected")
            KeyLogStore.add("NFC", "UserService 已断开")
            failPending("NFC UserService 已断开")
        }

        override fun onBindingDied(name: ComponentName?) {
            service = null
            Log.w(TAG, "NFC UserService binding died")
            KeyLogStore.add("NFC", "UserService Binder 已死亡")
            failPending("NFC UserService Binder 已死亡")
        }

        override fun onNullBinding(name: ComponentName?) {
            service = null
            Log.w(TAG, "NFC UserService returned null binding")
            KeyLogStore.add("NFC", "UserService 无法绑定")
            failPending("无法绑定 NFC UserService")
        }
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) return
            val code = intent.getIntExtra(
                NfcAdapter.EXTRA_ADAPTER_STATE,
                NfcState.UNKNOWN.code
            )
            val newState = NfcState.fromCode(code)
            _state.value = newState
            if (newState == NfcState.ON || newState == NfcState.OFF) {
                _lastError.value = null
            }
            log("广播状态: ${newState.label} ($code)")
            // 广播到达后如果 UserService 已连接，再查询一次实际状态，避免通知与硬件状态短暂不一致。
            if (service != null && newState != NfcState.UNKNOWN) {
                scope.launch {
                    runCatching { isNfcEnabled() }
                }
            }
        }
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (initialized) return
        initialized = true

        try {
            if (!receiverRegistered) {
                val filter = IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
                ContextCompat.registerReceiver(
                    app,
                    stateReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                receiverRegistered = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "register NFC receiver failed", t)
        }

        try {
            if (!listenerRegistered) {
                Shizuku.addBinderDeadListener {
                    onShizukuDead()
                }
                listenerRegistered = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "register Shizuku dead listener failed", t)
        }
    }

    /**
     * 开启或关闭 NFC。[NfcResult.success] 表示系统是否接受请求，不代表硬件已完成切换。
     */
    suspend fun setNfcEnabled(enabled: Boolean): NfcResult {
        return mutex.withLock {
            setEnabledLocked(enabled)
        }
    }

    /** 查询 NFC 当前状态；失败时 success=false，绝不把失败当成已关闭。 */
    suspend fun isNfcEnabled(): NfcResult {
        return mutex.withLock {
            queryLocked()
        }
    }

    /** 切换 NFC：开启 -> 关闭，关闭 -> 开启；切换中状态会被拒绝。 */
    suspend fun toggleNfc(): NfcResult {
        return mutex.withLock {
            val current = queryLocked()
            if (!current.success) return@withLock current
            when (current.state) {
                NfcState.ON -> setEnabledLocked(false)
                NfcState.OFF -> setEnabledLocked(true)
                NfcState.TURNING_ON, NfcState.TURNING_OFF -> NfcResult(
                    success = false,
                    state = current.state,
                    error = "NFC 正在${current.state.label}，请稍后再试"
                )
                NfcState.UNKNOWN -> NfcResult(
                    success = false,
                    state = current.state,
                    error = "无法判断 NFC 当前状态"
                )
            }
        }
    }

    /** 供 UI 触发异步刷新，不阻塞调用线程。 */
    fun refreshAsync() {
        scope.launch {
            runCatching { isNfcEnabled() }
        }
    }

    private suspend fun queryLocked(): NfcResult {
        val connectError = ensureService()
        if (connectError != null) {
            return failure(connectError, resetState = true)
        }
        val svc = service
        if (svc == null) {
            return failure("NFC UserService 未连接", resetState = true)
        }
        return try {
            val raw = withContext(Dispatchers.IO) { svc.getStatus() }
            parseAndApply(raw)
        } catch (t: Throwable) {
            clearServiceAfterFailure(t)
            failure("查询 NFC 状态失败：${describe(t)}", resetState = true)
        }
    }

    private suspend fun setEnabledLocked(enabled: Boolean): NfcResult {
        val connectError = ensureService()
        if (connectError != null) {
            return failure(connectError)
        }
        val svc = service
        if (svc == null) {
            return failure("NFC UserService 未连接")
        }
        return try {
            val raw = withContext(Dispatchers.IO) { svc.setEnabled(enabled) }
            val result = parseAndApply(raw)
            if (!result.success) {
                log("设置 NFC ${if (enabled) "开启" else "关闭"} 失败：${result.error}")
            }
            result
        } catch (t: Throwable) {
            clearServiceAfterFailure(t)
            failure("设置 NFC 失败：${describe(t)}")
        }
    }

    private suspend fun ensureService(): String? {
        if (service != null) return null
        val context = appContext ?: return "NFC 控制器未初始化"

        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC)) {
            return NOT_SUPPORTED
        }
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
            log("绑定 NFC UserService 失败：$waitError")
            return "连接 NFC UserService 失败：$waitError"
        }
        if (service == null) {
            return "连接 NFC UserService 失败：未获取到服务"
        }
        return null
    }

    private fun parseAndApply(raw: String): NfcResult {
        val result = try {
            val json = JSONObject(raw)
            val success = json.optBoolean("success", false)
            val state = NfcState.fromCode(json.optInt("state", NfcState.UNKNOWN.code))
            val error = if (json.isNull("error")) null else json.optString("error")
                .takeIf { it.isNotBlank() && it != "null" }
            val methods = if (json.isNull("methods")) null else json.optString("methods")
                .takeIf { it.isNotBlank() && it != "null" }
            NfcResult(success, state, error, methods)
        } catch (t: Throwable) {
            NfcResult(false, NfcState.UNKNOWN, "解析 NFC 返回失败：${describe(t)}")
        }

        if (result.methods != null && result.methods != loggedMethods) {
            loggedMethods = result.methods
            log("NFC 接口方法: ${result.methods}")
        }
        // 统一以服务返回的状态为准；失败时服务返回 STATE_UNKNOWN，避免把失败残留成“已关闭”。
        _state.value = result.state
        _lastError.value = result.error
        if (result.success) {
            log("状态: ${result.state.label}")
        } else {
            log("操作失败: ${result.error ?: "未知错误"}")
        }
        return result
    }

    private fun failure(error: String, resetState: Boolean = false): NfcResult {
        if (resetState) {
            _state.value = NfcState.UNKNOWN
        }
        val current = _state.value
        _lastError.value = error
        log("失败: $error")
        return NfcResult(false, current, error)
    }

    private fun clearServiceAfterFailure(t: Throwable) {
        val cause = unwrap(t)
        service = null
        pendingConnect = null
        Log.w(TAG, "NFC UserService call failed", cause)
        KeyLogStore.add("NFC", "UserService 调用失败: ${cause.javaClass.simpleName}: ${cause.message}")
    }

    private fun failPending(message: String) {
        val pending = pendingConnect
        pendingConnect = null
        if (pending != null && !pending.isCompleted) {
            pending.completeExceptionally(IllegalStateException(message))
        }
    }

    private fun onShizukuDead() {
        service = null
        failPending("Shizuku 连接已断开")
        _state.value = NfcState.UNKNOWN
        _lastError.value = "Shizuku 连接已断开"
        log("Shizuku Binder 已断开")
    }

    private fun requireContext(): Context {
        return appContext ?: error("NfcController 尚未初始化")
    }

    private fun log(message: String) {
        Log.i(TAG, message)
        KeyLogStore.add("NFC", message)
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

    private var loggedMethods: String? = null
}
