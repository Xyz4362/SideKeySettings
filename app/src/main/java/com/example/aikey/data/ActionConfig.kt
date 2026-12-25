package com.example.aikey.data

import org.json.JSONObject

enum class OutputMode {
    TOAST,
    DIALOG
}

data class ActionConfig(
    val type: ActionType = ActionType.NONE,
    val packageName: String? = null,
    val appLabel: String? = null,
    val shortcutId: String? = null,
    val shortcutLabel: String? = null,
    val command: String? = null,
    val deepLink: String? = null,
    val presetId: String? = null,
    val ringerSequence: List<String> = emptyList(),
    val outputMode: OutputMode = OutputMode.TOAST,
    val showOutput: Boolean = true,
    val showExitCode: Boolean = false
) {
    fun toJson(): String = JSONObject().apply {
        put("type", type.name)
        packageName?.let { put("packageName", it) }
        appLabel?.let { put("appLabel", it) }
        shortcutId?.let { put("shortcutId", it) }
        shortcutLabel?.let { put("shortcutLabel", it) }
        command?.let { put("command", it) }
        deepLink?.let { put("deepLink", it) }
        presetId?.let { put("presetId", it) }
        if (ringerSequence.isNotEmpty()) {
            put("ringerSequence", org.json.JSONArray(ringerSequence))
        }
        put("outputMode", outputMode.name)
        put("showOutput", showOutput)
        put("showExitCode", showExitCode)
    }.toString()

    companion object {
        fun fromJson(raw: String?): ActionConfig {
            if (raw.isNullOrBlank()) return ActionConfig()
            return runCatching {
                val json = JSONObject(raw)
                ActionConfig(
                    type = runCatching {
                        ActionType.valueOf(json.optString("type", ActionType.NONE.name))
                    }.getOrDefault(ActionType.NONE),
                    packageName = json.optString("packageName").takeIf { it.isNotBlank() },
                    appLabel = json.optString("appLabel").takeIf { it.isNotBlank() },
                    shortcutId = json.optString("shortcutId").takeIf { it.isNotBlank() },
                    shortcutLabel = json.optString("shortcutLabel").takeIf { it.isNotBlank() },
                    command = json.optString("command").takeIf { it.isNotBlank() },
                    deepLink = json.optString("deepLink").takeIf { it.isNotBlank() },
                    presetId = json.optString("presetId").takeIf { it.isNotBlank() },
                    ringerSequence = runCatching {
                        val array = json.optJSONArray("ringerSequence") ?: return@runCatching emptyList()
                        buildList {
                            for (i in 0 until array.length()) {
                                array.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }.getOrDefault(emptyList()),
                    outputMode = runCatching {
                        OutputMode.valueOf(json.optString("outputMode", OutputMode.TOAST.name))
                    }.getOrDefault(OutputMode.TOAST),
                    showOutput = json.optBoolean("showOutput", true),
                    showExitCode = json.optBoolean("showExitCode", false)
                )
            }.getOrDefault(ActionConfig())
        }
    }
}
