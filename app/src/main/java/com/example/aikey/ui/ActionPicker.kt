package com.example.aikey.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.ActionType
import com.example.aikey.data.DeepLinkPreset
import com.example.aikey.nfc.NfcState

private data class ActionOption(
    val type: ActionType,
    val title: String,
    val subtitle: String
)

private data class ActionSection(
    val title: String,
    val options: List<ActionOption>
)

private val actionSections = listOf(
    ActionSection(
        "常用",
        listOf(
            ActionOption(ActionType.NONE, "无动作", "不执行任何操作"),
            ActionOption(ActionType.OPEN_APP, "打开应用", "选择设备上已安装的应用"),
            ActionOption(ActionType.PRESET_DEEP_LINK, "预设跳转", "微信 / 支付宝快捷入口")
        )
    ),
    ActionSection(
        "媒体与声音",
        listOf(
            ActionOption(ActionType.MEDIA_GROUP, "媒体控制", "播放暂停、上一首、下一首"),
            ActionOption(ActionType.RINGER_CYCLE, "铃声循环", "自定义响铃、振动、静音的循环顺序")
        )
    ),
    ActionSection(
        "系统",
        listOf(
            ActionOption(ActionType.POWER_MENU, "电源菜单", "打开系统电源菜单"),
            ActionOption(ActionType.DND_GROUP, "免打扰", "开启、关闭、循环切换"),
            ActionOption(ActionType.NFC_GROUP, "NFC", "开启、关闭、切换"),
            ActionOption(ActionType.SCREENSHOT, "截图", "使用无障碍服务截屏"),
            ActionOption(ActionType.NOTIFICATION_PANEL, "通知栏", "下拉通知栏"),
            ActionOption(ActionType.QUICK_SETTINGS, "控制中心", "打开快捷设置面板"),
            ActionOption(ActionType.HOME, "回到桌面", "返回系统桌面"),
            ActionOption(ActionType.LOCK_SCREEN, "锁屏", "锁定屏幕"),
            ActionOption(ActionType.CAMERA, "打开相机", "启动系统相机"),
            ActionOption(ActionType.FLASHLIGHT, "手电筒开关", "打开或关闭闪光灯")
        )
    ),
    ActionSection(
        "应用快捷方式",
        listOf(
            ActionOption(ActionType.SHORTCUT_STATIC, "静态快捷方式", "应用 manifest 中声明的快捷方式"),
            ActionOption(ActionType.SHORTCUT_DYNAMIC, "动态快捷方式", "应用运行时注册的快捷方式"),
            ActionOption(ActionType.SHORTCUT_PINNED, "固定快捷方式", "已固定到桌面的快捷方式")
        )
    ),
    ActionSection(
        "高级",
        listOf(
            ActionOption(ActionType.XIAOBU_GROUP, "小布相关（ColorOS）", "唤醒小布、小布记屏"),
            ActionOption(ActionType.SHIZUKU_COMMAND, "Shizuku 命令", "以 Shell 身份执行多行命令"),
            ActionOption(ActionType.DEEP_LINK, "打开深度链接", "打开浏览器、app scheme 或 intent://")
        )
    )
)

private val mediaOptions = listOf(
    ActionOption(ActionType.MEDIA_PLAY_PAUSE, "播放 / 暂停", "发送媒体播放暂停键"),
    ActionOption(ActionType.MEDIA_PREVIOUS, "上一首", "发送媒体上一首键"),
    ActionOption(ActionType.MEDIA_NEXT, "下一首", "发送媒体下一首键")
)

private val dndOptions = listOf(
    ActionOption(ActionType.DND_ON, "开启免打扰", "设为优先模式"),
    ActionOption(ActionType.DND_OFF, "关闭免打扰", "恢复为全部通知"),
    ActionOption(ActionType.DND_TOGGLE, "循环切换", "在开启与关闭之间切换")
)

private val nfcOptions = listOf(
    ActionOption(ActionType.NFC_ON, "开启 NFC", "通过 Shizuku 打开 NFC"),
    ActionOption(ActionType.NFC_OFF, "关闭 NFC", "通过 Shizuku 关闭 NFC"),
    ActionOption(ActionType.NFC_TOGGLE, "切换 NFC", "根据当前状态自动切换")
)

private val ringerOptions = listOf(
    ActionOption(ActionType.RINGER_NORMAL, "响铃", "设为响铃模式"),
    ActionOption(ActionType.RINGER_VIBRATE, "振动", "设为振动模式"),
    ActionOption(ActionType.RINGER_SILENT, "静音", "设为静音模式")
)

private val xiaobuOptions = listOf(
    ActionOption(ActionType.WAKE_XIAOBU, "唤醒小布", "通过 Shizuku 启动小布语音"),
    ActionOption(ActionType.XIAOBU_SCREEN_MEMORY, "小布记屏", "模拟三指上滑，记录当前屏幕"),
    ActionOption(ActionType.XIAOBU_SCREEN_RECOGNITION, "小布识屏", "模拟双指长按状态栏下方，识别屏幕；需在小布识屏设置中打开“双指触发”")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionPickerSheet(
    current: ActionConfig,
    onDismiss: () -> Unit,
    onSelect: (ActionType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                "选择动作",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            HorizontalDivider()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
            ) {
                actionSections.forEach { section ->
                    item(key = "header_${section.title}") {
                        Text(
                            section.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = 14.dp,
                                bottom = 4.dp
                            )
                        )
                    }
                    items(section.options, key = { it.type.name }) { option ->
                        ActionOptionRow(
                            option = option,
                            selected = isSelected(option.type, current.type),
                            onClick = { onSelect(option.type) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPickerSheet(onDismiss: () -> Unit, onSelect: (ActionType) -> Unit) {
    ChoicePickerSheet("媒体控制", mediaOptions, onDismiss, onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DndPickerSheet(onDismiss: () -> Unit, onSelect: (ActionType) -> Unit) {
    ChoicePickerSheet("免打扰", dndOptions, onDismiss, onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcPickerSheet(
    state: NfcState,
    error: String?,
    onDismiss: () -> Unit,
    onSelect: (ActionType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                "NFC",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            HorizontalDivider()
            Text(
                "当前状态：${state.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (state == NfcState.ON) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            if (!error.isNullOrBlank()) {
                Text(
                    "上次操作失败：$error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            nfcOptions.forEach { option ->
                ActionOptionRow(
                    option = option,
                    selected = false,
                    onClick = { onSelect(option.type) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingerPickerSheet(onDismiss: () -> Unit, onSelect: (ActionType) -> Unit) {
    ChoicePickerSheet("铃声模式", ringerOptions, onDismiss, onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiaobuPickerSheet(onDismiss: () -> Unit, onSelect: (ActionType) -> Unit) {
    ChoicePickerSheet("小布相关（ColorOS）", xiaobuOptions, onDismiss, onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoicePickerSheet(
    title: String,
    options: List<ActionOption>,
    onDismiss: () -> Unit,
    onSelect: (ActionType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            HorizontalDivider()
            options.forEach { option ->
                ActionOptionRow(
                    option = option,
                    selected = false,
                    onClick = { onSelect(option.type) }
                )
            }
        }
    }
}

@Composable
private fun ActionOptionRow(
    option: ActionOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = actionIcon(option.type),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                option.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = "已选择",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun isSelected(option: ActionType, current: ActionType): Boolean {
    return when (option) {
        ActionType.MEDIA_GROUP -> current in setOf(
            ActionType.MEDIA_PLAY_PAUSE,
            ActionType.MEDIA_PREVIOUS,
            ActionType.MEDIA_NEXT
        )

        ActionType.RINGER_GROUP -> current in setOf(
            ActionType.RINGER_NORMAL,
            ActionType.RINGER_VIBRATE,
            ActionType.RINGER_SILENT,
            ActionType.RING_MODE
        )

        ActionType.XIAOBU_GROUP -> current in setOf(
            ActionType.WAKE_XIAOBU,
            ActionType.XIAOBU_SCREEN_MEMORY,
            ActionType.XIAOBU_SCREEN_RECOGNITION
        )

        ActionType.DND_GROUP -> current in setOf(
            ActionType.DND_ON,
            ActionType.DND_OFF,
            ActionType.DND_TOGGLE
        )

        ActionType.NFC_GROUP -> current in setOf(
            ActionType.NFC_ON,
            ActionType.NFC_OFF,
            ActionType.NFC_TOGGLE
        )

        else -> option == current
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetPickerSheet(
    onDismiss: () -> Unit,
    onSelect: (DeepLinkPreset) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                "预设跳转",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            HorizontalDivider()
            DeepLinkPreset.entries.forEach { preset ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(preset) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = actionIcon(ActionType.PRESET_DEEP_LINK),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}
