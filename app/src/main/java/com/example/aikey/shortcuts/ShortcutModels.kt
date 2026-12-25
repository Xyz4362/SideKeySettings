package com.example.aikey.shortcuts

import android.graphics.drawable.Drawable
import com.example.aikey.data.ActionType

enum class ShortcutKind(val code: Int, val label: String, val actionType: ActionType) {
    STATIC(1, "静态快捷方式", ActionType.SHORTCUT_STATIC),
    DYNAMIC(2, "动态快捷方式", ActionType.SHORTCUT_DYNAMIC),
    PINNED(3, "固定快捷方式", ActionType.SHORTCUT_PINNED);

    companion object {
        fun fromActionType(type: ActionType): ShortcutKind? {
            return entries.firstOrNull { it.actionType == type }
        }

        fun fromCode(code: Int): ShortcutKind? {
            return entries.firstOrNull { it.code == code }
        }
    }
}

data class AppShortcut(
    val packageName: String,
    val appLabel: String,
    val shortcutId: String,
    val title: String,
    val kind: ShortcutKind,
    val icon: Drawable? = null
)

data class ShortcutLoadResult(
    val shortcuts: List<AppShortcut> = emptyList(),
    val error: String? = null,
    val shizukuDenied: Boolean = false,
    val notice: String? = null
)

data class ShortcutActionResult(
    val success: Boolean,
    val error: String? = null
)
