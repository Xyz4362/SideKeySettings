package com.example.aikey.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.net.Uri
import com.example.aikey.ui.InstalledApp
import org.xmlpull.v1.XmlPullParser

/**
 * Best-effort static shortcut reader used when Shizuku is unavailable.
 * Dynamic and pinned shortcuts cannot be read without the launcher /
 * ACCESS_SHORTCUTS permission, so only manifest-declared shortcuts are
 * available in that case.
 */
object StaticShortcutParser {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val SHORTCUTS_META_KEY = "android.app.shortcuts"

    private data class ParsedShortcut(
        val id: String,
        val title: String,
        val intent: Intent?
    )

    fun loadStaticShortcuts(context: Context, apps: List<InstalledApp>): List<AppShortcut> {
        val pm = context.packageManager
        val result = mutableListOf<AppShortcut>()
        for (app in apps) {
            val parsed = runCatching { parsePackage(pm, app.packageName) }.getOrDefault(emptyList())
            for (shortcut in parsed) {
                result.add(
                    AppShortcut(
                        packageName = app.packageName,
                        appLabel = app.label,
                        shortcutId = shortcut.id,
                        title = shortcut.title,
                        kind = ShortcutKind.STATIC,
                        icon = app.icon
                    )
                )
            }
        }
        return result.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.title.lowercase() }))
    }

    fun launchStaticShortcut(
        context: Context,
        packageName: String,
        shortcutId: String
    ): ShortcutActionResult {
        val parsed = runCatching {
            parsePackage(context.packageManager, packageName)
        }.getOrDefault(emptyList())
        val shortcut = parsed.firstOrNull { it.id == shortcutId }
            ?: return ShortcutActionResult(false, "未找到该静态快捷方式")
        val intent = shortcut.intent
            ?: return ShortcutActionResult(false, "该快捷方式缺少启动 Intent")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
        }.fold(
            onSuccess = { ShortcutActionResult(true, null) },
            onFailure = {
                ShortcutActionResult(
                    false,
                    "启动静态快捷方式失败：${it.javaClass.simpleName}: ${it.message ?: "无错误信息"}"
                )
            }
        )
    }

    private fun parsePackage(pm: PackageManager, packageName: String): List<ParsedShortcut> {
        val launcherIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
        val activities = runCatching {
            pm.queryIntentActivities(launcherIntent, PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())
        val resources = runCatching {
            pm.getResourcesForApplication(packageName)
        }.getOrNull() ?: return emptyList()

        val output = mutableListOf<ParsedShortcut>()
        val seen = HashSet<String>()
        for (resolveInfo in activities) {
            val metaData = resolveInfo.activityInfo?.metaData ?: continue
            val resId = when (val value = metaData.get(SHORTCUTS_META_KEY)) {
                is Int -> value
                is String -> value.toIntOrNull() ?: 0
                else -> 0
            }
            if (resId == 0) continue
            val parser = runCatching { resources.getXml(resId) }.getOrNull() ?: continue
            try {
                for (shortcut in parseXml(parser, resources)) {
                    if (seen.add(shortcut.id)) output.add(shortcut)
                }
            } catch (_: Throwable) {
                // 单个应用的 XML 异常不影响其他应用。
            } finally {
                runCatching { parser.close() }
            }
        }
        return output
    }

    private fun parseXml(
        parser: XmlResourceParser,
        resources: Resources
    ): List<ParsedShortcut> {
        val output = mutableListOf<ParsedShortcut>()
        var inShortcut = false
        var inCategories = false
        var inExtras = false
        var id: String? = null
        var title: String? = null
        var enabled = true
        var intent: Intent? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "shortcut" -> {
                        if (!inShortcut) {
                            inShortcut = true
                            id = parser.getAttributeValue(ANDROID_NS, "shortcutId")
                            enabled = parser.getAttributeValue(ANDROID_NS, "enabled")
                                ?.toBooleanStrictOrNull() ?: true
                            title = resolveText(resources, parser, "shortcutShortLabel")
                                ?: resolveText(resources, parser, "shortcutLongLabel")
                            intent = null
                        }
                    }

                    "intent" -> {
                        if (inShortcut) intent = buildIntent(parser)
                    }

                    "categories" -> {
                        if (inShortcut) inCategories = true
                    }

                    "category" -> {
                        if (inShortcut && inCategories) {
                            parser.getAttributeValue(ANDROID_NS, "name")
                                ?.takeIf { it.isNotBlank() }
                                ?.let { intent?.addCategory(it) }
                        }
                    }

                    "extras" -> {
                        if (inShortcut) inExtras = true
                    }

                    "extra" -> {
                        if (inShortcut && inExtras) {
                            val name = parser.getAttributeValue(ANDROID_NS, "name")
                            val value = parser.getAttributeValue(ANDROID_NS, "value")
                            if (!name.isNullOrBlank() && value != null) {
                                intent?.putExtra(name, value)
                            }
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG) {
                when (parser.name) {
                    "shortcut" -> {
                        if (inShortcut) {
                            val currentId = id?.takeIf { it.isNotBlank() }
                            if (enabled && currentId != null) {
                                output.add(
                                    ParsedShortcut(
                                        id = currentId,
                                        title = title?.takeIf { it.isNotBlank() } ?: currentId,
                                        intent = intent
                                    )
                                )
                            }
                            inShortcut = false
                            inCategories = false
                            inExtras = false
                            id = null
                            title = null
                            intent = null
                        }
                    }

                    "categories" -> inCategories = false
                    "extras" -> inExtras = false
                }
            }
            event = parser.next()
        }
        return output
    }

    private fun buildIntent(parser: XmlResourceParser): Intent {
        val intent = Intent()
        parser.getAttributeValue(ANDROID_NS, "action")
            ?.takeIf { it.isNotBlank() }
            ?.let { intent.action = it }
        val targetPackage = parser.getAttributeValue(ANDROID_NS, "targetPackage")
        val targetClass = parser.getAttributeValue(ANDROID_NS, "targetClass")
        if (!targetPackage.isNullOrBlank()) {
            intent.setPackage(targetPackage)
            if (!targetClass.isNullOrBlank()) {
                intent.component = ComponentName(targetPackage, targetClass)
            }
        }
        parser.getAttributeValue(ANDROID_NS, "data")
            ?.takeIf { it.isNotBlank() }
            ?.let { intent.data = Uri.parse(it) }
        return intent
    }

    private fun resolveText(
        resources: Resources,
        parser: XmlResourceParser,
        attribute: String
    ): String? {
        val resId = parser.getAttributeResourceValue(ANDROID_NS, attribute, 0)
        if (resId != 0) {
            return runCatching { resources.getText(resId).toString() }.getOrNull()
        }
        return parser.getAttributeValue(ANDROID_NS, attribute)?.takeIf { it.isNotBlank() }
    }
}
