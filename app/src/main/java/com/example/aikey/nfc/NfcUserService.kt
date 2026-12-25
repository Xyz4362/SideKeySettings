package com.example.aikey.nfc

import android.content.Context
import android.os.IBinder
import android.util.Log
import org.json.JSONObject
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Runs inside Shizuku's UserService process (shell uid), so non-SDK Android
 * framework interfaces such as ServiceManager and INfcAdapter can be accessed
 * through reflection without the app process hidden-API restrictions.
 */
class NfcUserService : INfcUserService.Stub {
    private var nfcService: Any? = null
    private var methodsLoaded = false
    private var enableMethods: List<Method> = emptyList()
    private var disableMethods: List<Method> = emptyList()
    private var isEnabledMethods: List<Method> = emptyList()
    private var getStateMethods: List<Method> = emptyList()
    private var methodsInfo: String = ""

    @Suppress("unused")
    constructor() : super()

    @Suppress("unused")
    constructor(context: Context?) : super()

    @Synchronized
    override fun getStatus(): String {
        val error = ensureService()
        if (error != null) {
            return resultJson(false, STATE_UNKNOWN, error)
        }
        val (state, queryError) = queryState()
        if (queryError != null) {
            return resultJson(false, STATE_UNKNOWN, queryError)
        }
        return resultJson(true, state, null)
    }

    @Synchronized
    override fun setEnabled(enabled: Boolean): String {
        val error = ensureService()
        if (error != null) {
            return resultJson(false, STATE_UNKNOWN, error)
        }

        val (state, queryError) = queryState()
        if (queryError != null) {
            return resultJson(false, STATE_UNKNOWN, queryError)
        }
        if (state == STATE_TURNING_ON || state == STATE_TURNING_OFF) {
            return resultJson(false, state, "NFC 正在切换中，请稍后再试")
        }
        if (enabled && state == STATE_ON) {
            return resultJson(true, state, null)
        }
        if (!enabled && state == STATE_OFF) {
            return resultJson(true, state, null)
        }

        val candidates = if (enabled) enableMethods else disableMethods
        if (candidates.isEmpty()) {
            return resultJson(
                false,
                state,
                "系统未提供 ${if (enabled) "enable" else "disable"} 方法；$methodsInfo"
            )
        }

        val (accepted, callError) = invokeBooleanAction(candidates)
        if (!accepted) {
            return resultJson(
                false,
                state,
                callError ?: "NFC 操作被系统拒绝；$methodsInfo"
            )
        }

        // 系统接受请求不代表硬件已完成切换；返回当前查询到的最新状态。
        val (newState, _) = queryState()
        return resultJson(true, if (newState in 1..4) newState else STATE_UNKNOWN, null)
    }

    override fun exit() {
        destroy()
    }

    override fun destroy() {
        Log.i(TAG, "destroy")
        System.exit(0)
    }

    private fun ensureService(): String? {
        if (nfcService != null && methodsLoaded) return null
        return try {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getDeclaredMethod("getService", String::class.java)
            getService.isAccessible = true
            val binder = getService.invoke(null, "nfc") as? IBinder
                ?: return "NFC 系统服务不存在：ServiceManager.getService(\"nfc\") 返回 null"

            if (!binder.pingBinder()) {
                return "NFC 系统服务 Binder 不可用"
            }

            val stubClass = Class.forName("android.nfc.INfcAdapter\$Stub")
            val asInterface = stubClass.getDeclaredMethod("asInterface", IBinder::class.java)
            asInterface.isAccessible = true
            val service = asInterface.invoke(null, binder)
                ?: return "无法将 NFC Binder 转换为 INfcAdapter 接口"

            nfcService = service
            refreshMethods(service)
            methodsLoaded = true
            Log.i(TAG, "NFC service resolved: ${service.javaClass.name}")
            Log.i(TAG, "NFC methods: $methodsInfo")
            null
        } catch (t: Throwable) {
            nfcService = null
            methodsLoaded = false
            resetMethods()
            val cause = unwrap(t)
            val message = "无法获取 NFC 服务：${cause.javaClass.name}: ${cause.message ?: "无错误信息"}"
            Log.w(TAG, message, cause)
            message
        }
    }

    private fun refreshMethods(service: Any) {
        enableMethods = findMethods(service.javaClass, "enable")
        disableMethods = findMethods(service.javaClass, "disable")
        isEnabledMethods = findMethods(service.javaClass, "isEnabled")
        getStateMethods = findMethods(service.javaClass, "getState")
        methodsInfo = buildString {
            append("enable=[")
            append(enableMethods.joinToString(", ") { signature(it) })
            append("], disable=[")
            append(disableMethods.joinToString(", ") { signature(it) })
            append("], isEnabled=[")
            append(isEnabledMethods.joinToString(", ") { signature(it) })
            append("], getState=[")
            append(getStateMethods.joinToString(", ") { signature(it) })
            append("]")
        }
    }

    private fun resetMethods() {
        enableMethods = emptyList()
        disableMethods = emptyList()
        isEnabledMethods = emptyList()
        getStateMethods = emptyList()
        methodsInfo = ""
    }

    private fun findMethods(clazz: Class<*>, name: String): List<Method> {
        val result = LinkedHashMap<String, Method>()
        val visited = HashSet<Class<*>>()
        collectMethods(clazz, name, result, visited)
        return result.values.sortedWith(
            compareBy<Method>(
                { method -> method.parameterTypes.count { !isSupportedParam(it) } },
                { method -> method.parameterTypes.size }
            )
        )
    }

    private fun collectMethods(
        clazz: Class<*>?,
        name: String,
        out: MutableMap<String, Method>,
        visited: MutableSet<Class<*>>
    ) {
        if (clazz == null || clazz == Any::class.java || !visited.add(clazz)) return
        clazz.declaredMethods
            .filter { it.name == name }
            .forEach { method ->
                runCatching { method.isAccessible = true }
                out.putIfAbsent(signature(method), method)
            }
        collectMethods(clazz.superclass, name, out, visited)
        clazz.interfaces.forEach { collectMethods(it, name, out, visited) }
    }

    private fun queryState(): Pair<Int, String?> {
        var lastError: String? = null
        if (getStateMethods.isNotEmpty()) {
            for (method in getStateMethods) {
                try {
                    val result = method.invoke(requireService(), *buildArgs(method))
                    Log.i(TAG, "getState via ${signature(method)} => $result")
                    if (result is Int) {
                        if (result in 1..4) return result to null
                        // getState 返回未知值时不把它当作关闭，也不回退到 isEnabled 猜测。
                        return STATE_UNKNOWN to "getState 返回未知状态: $result"
                    }
                    lastError = "${signature(method)} 返回非 int: $result"
                } catch (t: Throwable) {
                    lastError = describeCallFailure(method, t)
                    Log.w(TAG, lastError, unwrap(t))
                }
            }
        }

        if (isEnabledMethods.isNotEmpty()) {
            for (method in isEnabledMethods) {
                try {
                    val result = method.invoke(requireService(), *buildArgs(method))
                    Log.i(TAG, "isEnabled via ${signature(method)} => $result")
                    if (result is Boolean) {
                        return (if (result) STATE_ON else STATE_OFF) to null
                    }
                    lastError = "${signature(method)} 返回非 boolean: $result"
                } catch (t: Throwable) {
                    lastError = describeCallFailure(method, t)
                    Log.w(TAG, lastError, unwrap(t))
                }
            }
        }

        return STATE_UNKNOWN to (lastError ?: "系统未提供 getState/isEnabled 方法；$methodsInfo")
    }

    private fun invokeBooleanAction(methods: List<Method>): Pair<Boolean, String?> {
        var lastError: String? = null
        for (method in methods) {
            try {
                val args = buildArgs(method)
                val result = method.invoke(requireService(), *args)
                Log.i(TAG, "invoke ${signature(method)} => $result")
                val accepted = when (result) {
                    is Boolean -> result
                    null -> method.returnType == Void.TYPE
                    else -> result.toString().toBoolean()
                }
                if (accepted) return true to null
                lastError = "${signature(method)} 返回 $result"
            } catch (t: Throwable) {
                lastError = describeCallFailure(method, t)
                Log.w(TAG, lastError, unwrap(t))
            }
        }
        return false to lastError
    }

    private fun requireService(): Any {
        return nfcService ?: throw IllegalStateException("NFC service 未初始化")
    }

    private fun buildArgs(method: Method): Array<Any?> {
        return Array(method.parameterTypes.size) { index ->
            when (val type = method.parameterTypes[index]) {
                String::class.java -> "com.android.shell"
                Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> false
                Int::class.javaPrimitiveType, Int::class.javaObjectType -> 0
                else -> if (type.name == ATTRIBUTION_SOURCE_CLASS) {
                    createAttributionSource()
                } else {
                    // 不支持的类型不应被优先选中；若被调用让反射给出明确异常。
                    throw IllegalArgumentException("不支持的 NFC 方法参数类型: ${type.name}")
                }
            }
        }
    }

    private fun createAttributionSource(): Any {
        val uid = android.os.Process.myUid()
        val packageName = "com.android.shell"
        val builderClass = Class.forName("android.content.AttributionSource\$Builder")
        val builder = try {
            builderClass.getConstructor(Int::class.javaPrimitiveType).newInstance(uid)
        } catch (_: NoSuchMethodException) {
            builderClass.getConstructor(
                Int::class.javaPrimitiveType,
                String::class.java,
                String::class.java
            ).newInstance(uid, packageName, null)
        }

        runCatching {
            builderClass.getMethod("setPackageName", String::class.java)
                .invoke(builder, packageName)
        }
        runCatching {
            builderClass.getMethod("setAttributionTag", String::class.java)
                .invoke(builder, null)
        }
        runCatching {
            builderClass.getMethod("setPermission", String::class.java)
                .invoke(builder, null)
        }

        return runCatching {
            builderClass.getMethod("build").invoke(builder)
        }.getOrElse {
            val cls = Class.forName(ATTRIBUTION_SOURCE_CLASS)
            cls.getConstructor(
                Int::class.javaPrimitiveType,
                String::class.java,
                String::class.java
            ).newInstance(uid, packageName, null)
        }
    }

    private fun isSupportedParam(type: Class<*>): Boolean {
        return type == String::class.java ||
            type == Boolean::class.javaPrimitiveType ||
            type == Boolean::class.javaObjectType ||
            type == Int::class.javaPrimitiveType ||
            type == Int::class.javaObjectType ||
            type.name == ATTRIBUTION_SOURCE_CLASS
    }

    private fun signature(method: Method): String {
        val params = method.parameterTypes.joinToString(", ") { it.simpleName }
        return "${method.name}($params): ${method.returnType.simpleName}"
    }

    private fun describeCallFailure(method: Method, t: Throwable): String {
        val cause = unwrap(t)
        return "${signature(method)} 调用失败: ${cause.javaClass.simpleName}: ${cause.message ?: "无错误信息"}"
    }

    private fun unwrap(t: Throwable): Throwable {
        var current = t
        while (current is InvocationTargetException && current.targetException != null) {
            current = current.targetException
        }
        return current
    }

    private fun resultJson(success: Boolean, state: Int, error: String?): String {
        val json = JSONObject()
        json.put("success", success)
        json.put("state", state)
        json.put(
            "enabled",
            when (state) {
                STATE_ON -> true
                STATE_OFF -> false
                else -> JSONObject.NULL
            }
        )
        json.put("error", error ?: JSONObject.NULL)
        json.put("methods", methodsInfo)
        return json.toString()
    }

    companion object {
        private const val TAG = "NfcUserService"
        private const val ATTRIBUTION_SOURCE_CLASS = "android.content.AttributionSource"
        const val STATE_UNKNOWN = -1
        const val STATE_OFF = 1
        const val STATE_TURNING_ON = 2
        const val STATE_ON = 3
        const val STATE_TURNING_OFF = 4
    }
}
