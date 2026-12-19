package com.example.aikey.actions

import android.content.ComponentName
import android.content.Intent
import android.net.Uri

object DeepLinkParser {
    fun parse(raw: String): Intent {
        val link = raw.trim()
        require(link.isNotEmpty()) { "链接为空" }

        if (link.startsWith("#Intent;", ignoreCase = true)) {
            return parseIntentFragment(link)
        }

        if (link.startsWith("intent:", ignoreCase = true)) {
            val intent = Intent.parseUri(link, Intent.URI_INTENT_SCHEME)
            checkDataScheme(intent)
            return intent
        }

        val fragmentIndex = link.indexOf("#Intent;", ignoreCase = true)
        if (fragmentIndex > 0) {
            val dataPart = link.substring(0, fragmentIndex)
            val dataUri = Uri.parse(dataPart)
            val scheme = dataUri.scheme?.lowercase()
                ?: throw IllegalArgumentException("链接需要包含 scheme")
            require(scheme !in FORBIDDEN_SCHEMES) {
                "不允许打开 file/content/javascript/data 链接"
            }
            val intent = Intent(Intent.ACTION_VIEW, dataUri)
            parseIntentFragment(link.substring(fragmentIndex), intent)
            return intent
        }

        val uri = Uri.parse(link)
        val scheme = uri.scheme?.lowercase()
            ?: throw IllegalArgumentException("链接需要包含 scheme，例如 https:// 或 taobao://")
        require(scheme !in FORBIDDEN_SCHEMES) {
            "不允许打开 file/content/javascript/data 链接"
        }
        return Intent(Intent.ACTION_VIEW, uri)
    }

    private fun checkDataScheme(intent: Intent) {
        val scheme = intent.data?.scheme?.lowercase() ?: return
        require(scheme !in FORBIDDEN_SCHEMES) {
            "不允许打开 file/content/javascript/data 链接"
        }
    }

    private fun parseIntentFragment(
        fragment: String,
        base: Intent = Intent()
    ): Intent {
        require(fragment.startsWith("#Intent;", ignoreCase = true)) {
            "不是有效的 Intent 链接"
        }
        val body = fragment.substring("#Intent;".length)
        body.split(';').forEach { token ->
            if (token.isBlank() || token.equals("end", ignoreCase = true)) {
                return@forEach
            }
            val index = token.indexOf('=')
            if (index <= 0) return@forEach
            val key = token.substring(0, index)
            val value = runCatching { Uri.decode(token.substring(index + 1)) }
                .getOrDefault(token.substring(index + 1))
            when {
                key == "action" -> base.action = value
                key == "package" -> base.setPackage(value)
                key == "component" -> base.component = parseComponent(value)
                key == "launchFlags" -> {
                    val flags = value.removePrefix("0x").removePrefix("0X")
                        .toLongOrNull(16)?.toInt() ?: 0
                    base.flags = base.flags or flags
                }

                key.startsWith("S.") -> base.putExtra(key.substring(2), value)
                key.startsWith("B.") -> base.putExtra(
                    key.substring(2),
                    value.equals("true", ignoreCase = true) || value == "1"
                )

                key.startsWith("i.") -> base.putExtra(
                    key.substring(2),
                    value.toIntOrNull() ?: 0
                )

                key.startsWith("l.") -> base.putExtra(
                    key.substring(2),
                    value.toLongOrNull() ?: 0L
                )

                key.startsWith("f.") -> base.putExtra(
                    key.substring(2),
                    value.toFloatOrNull() ?: 0f
                )

                key.startsWith("d.") -> base.putExtra(
                    key.substring(2),
                    value.toDoubleOrNull() ?: 0.0
                )
            }
        }
        return base
    }

    private fun parseComponent(value: String): ComponentName? {
        val parts = value.split('/', limit = 2)
        if (parts.size != 2) return null
        val packageName = parts[0]
        val className = if (parts[1].startsWith('.')) {
            packageName + parts[1]
        } else {
            parts[1]
        }
        return ComponentName(packageName, className)
    }

    private val FORBIDDEN_SCHEMES = setOf(
        "file", "content", "javascript", "data"
    )
}
