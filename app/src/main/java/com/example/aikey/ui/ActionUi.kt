package com.example.aikey.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.ActionType
import com.example.aikey.data.DeepLinkPreset
import com.example.aikey.data.RingerStep

fun actionLabel(config: ActionConfig): String = when (config.type) {
    ActionType.NONE -> "无动作"
    ActionType.OPEN_APP -> config.appLabel ?: "打开应用"
    ActionType.CAMERA -> "打开相机"
    ActionType.FLASHLIGHT -> "手电筒开关"
    ActionType.SCREENSHOT -> "截图"
    ActionType.NOTIFICATION_PANEL -> "通知栏"
    ActionType.QUICK_SETTINGS -> "控制中心"
    ActionType.RING_MODE -> "铃声切换（旧）"
    ActionType.RINGER_NORMAL -> "响铃"
    ActionType.RINGER_VIBRATE -> "振动"
    ActionType.RINGER_SILENT -> "静音"
    ActionType.RINGER_CYCLE -> "铃声循环"
    ActionType.MEDIA_PLAY_PAUSE -> "播放 / 暂停"
    ActionType.MEDIA_PREVIOUS -> "上一首"
    ActionType.MEDIA_NEXT -> "下一首"
    ActionType.HOME -> "回到桌面"
    ActionType.LOCK_SCREEN -> "锁屏"
    ActionType.POWER_MENU -> "电源菜单"
    ActionType.DND_ON -> "开启免打扰"
    ActionType.DND_OFF -> "关闭免打扰"
    ActionType.DND_TOGGLE -> "免打扰循环"
    ActionType.NFC_ON -> "开启 NFC"
    ActionType.NFC_OFF -> "关闭 NFC"
    ActionType.NFC_TOGGLE -> "切换 NFC"
    ActionType.SHORTCUT_STATIC -> config.shortcutLabel ?: "静态快捷方式"
    ActionType.SHORTCUT_DYNAMIC -> config.shortcutLabel ?: "动态快捷方式"
    ActionType.SHORTCUT_PINNED -> config.shortcutLabel ?: "固定快捷方式"
    ActionType.SHIZUKU_COMMAND -> "Shizuku 命令"
    ActionType.DEEP_LINK -> "打开深度链接"
    ActionType.PRESET_DEEP_LINK -> DeepLinkPreset.fromId(config.presetId)?.label ?: "预设跳转"
    ActionType.WAKE_XIAOBU -> "唤醒小布"
    ActionType.XIAOBU_SCREEN_MEMORY -> "小布记屏"
    ActionType.XIAOBU_SCREEN_RECOGNITION -> "小布识屏"
    ActionType.MEDIA_GROUP -> "媒体控制"
    ActionType.RINGER_GROUP -> "铃声模式"
    ActionType.XIAOBU_GROUP -> "小布相关（ColorOS）"
    ActionType.DND_GROUP -> "免打扰"
    ActionType.NFC_GROUP -> "NFC"
}

fun actionDescription(config: ActionConfig): String = when (config.type) {
    ActionType.OPEN_APP -> config.packageName.orEmpty()
    ActionType.SHIZUKU_COMMAND -> config.command?.lineSequence()?.firstOrNull().orEmpty()
    ActionType.DEEP_LINK -> config.deepLink.orEmpty()
    ActionType.RINGER_CYCLE -> config.ringerSequence
        .mapNotNull { RingerStep.fromKey(it)?.label }
        .joinToString(" → ")
    ActionType.PRESET_DEEP_LINK -> DeepLinkPreset.fromId(config.presetId)
        ?.let { if (it.isCommand) it.command.orEmpty() else it.uri }
        .orEmpty()
    ActionType.SHORTCUT_STATIC,
    ActionType.SHORTCUT_DYNAMIC,
    ActionType.SHORTCUT_PINNED -> {
        val kind = when (config.type) {
            ActionType.SHORTCUT_DYNAMIC -> "动态快捷方式"
            ActionType.SHORTCUT_PINNED -> "固定快捷方式"
            else -> "静态快捷方式"
        }
        "${config.appLabel ?: config.packageName.orEmpty()} · $kind"
    }
    ActionType.NONE -> "不执行任何操作"
    else -> ""
}

fun actionIcon(type: ActionType): ImageVector = when (type) {
    ActionType.NONE -> Icons.Default.Block
    ActionType.OPEN_APP -> Icons.Default.Apps
    ActionType.CAMERA -> Icons.Default.PhotoCamera
    ActionType.FLASHLIGHT -> Icons.Default.FlashlightOn
    ActionType.SCREENSHOT -> Icons.Default.Image
    ActionType.NOTIFICATION_PANEL -> Icons.Default.Notifications
    ActionType.QUICK_SETTINGS -> Icons.Default.Settings
    ActionType.RING_MODE -> Icons.Default.VolumeUp
    ActionType.RINGER_NORMAL -> Icons.Default.VolumeUp
    ActionType.RINGER_VIBRATE -> Icons.Default.Vibration
    ActionType.RINGER_SILENT -> Icons.Default.VolumeOff
    ActionType.RINGER_CYCLE -> Icons.Default.Loop
    ActionType.MEDIA_PLAY_PAUSE -> Icons.Default.PlayArrow
    ActionType.MEDIA_PREVIOUS -> Icons.Default.SkipPrevious
    ActionType.MEDIA_NEXT -> Icons.Default.SkipNext
    ActionType.HOME -> Icons.Default.Home
    ActionType.LOCK_SCREEN -> Icons.Default.Lock
    ActionType.POWER_MENU -> Icons.Default.PowerSettingsNew
    ActionType.DND_ON, ActionType.DND_OFF, ActionType.DND_TOGGLE, ActionType.DND_GROUP ->
        Icons.Default.DoNotDisturbOn

    ActionType.NFC_ON, ActionType.NFC_OFF, ActionType.NFC_TOGGLE, ActionType.NFC_GROUP ->
        Icons.Default.Nfc

    ActionType.SHORTCUT_STATIC, ActionType.SHORTCUT_DYNAMIC, ActionType.SHORTCUT_PINNED ->
        Icons.Default.Apps

    ActionType.SHIZUKU_COMMAND -> Icons.Default.Build
    ActionType.DEEP_LINK -> Icons.Default.Link
    ActionType.PRESET_DEEP_LINK -> Icons.Default.Link
    ActionType.WAKE_XIAOBU -> Icons.Default.Mic
    ActionType.XIAOBU_SCREEN_MEMORY -> Icons.Default.Image
    ActionType.XIAOBU_SCREEN_RECOGNITION -> Icons.Default.Search
    ActionType.MEDIA_GROUP -> Icons.Default.PlayArrow
    ActionType.RINGER_GROUP -> Icons.Default.VolumeUp
    ActionType.XIAOBU_GROUP -> Icons.Default.Mic
}
