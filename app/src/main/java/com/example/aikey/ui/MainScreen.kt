package com.example.aikey.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aikey.BuildConfig
import com.example.aikey.actions.ShizukuManager
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.ActionType
import com.example.aikey.data.AppPrefs
import com.example.aikey.data.DeepLinkPreset
import com.example.aikey.data.Gesture
import com.example.aikey.data.VibrationStrength
import com.example.aikey.shortcuts.ShortcutKind
import com.example.aikey.input.KeyLogStore
import com.example.aikey.service.AiKeyService
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    var showPermissions by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var expandedGesture by remember { mutableStateOf<Gesture?>(null) }
    if (showPermissions) {
        PermissionsScreen(viewModel = viewModel, onBack = { showPermissions = false })
        return
    }
    val context = LocalContext.current
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val serviceRunning by viewModel.serviceRunning.collectAsStateWithLifecycle()
    val lastGesture by viewModel.lastGesture.collectAsStateWithLifecycle()
    val nfcState by viewModel.nfcState.collectAsStateWithLifecycle()
    val nfcError by viewModel.nfcError.collectAsStateWithLifecycle()

    var actionPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var appPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var commandDialogFor by remember { mutableStateOf<Gesture?>(null) }
    var deepLinkDialogFor by remember { mutableStateOf<Gesture?>(null) }
    var presetPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var mediaPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var ringerCycleFor by remember { mutableStateOf<Gesture?>(null) }
    var xiaobuPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var dndPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var nfcPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var shortcutPickerFor by remember { mutableStateOf<Gesture?>(null) }
    var shortcutPickerKind by remember { mutableStateOf(ShortcutKind.STATIC) }
    var blacklistPickerVisible by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemState()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selectedTab == 0) "侧键设置" else "其它",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text("侧键") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.MoreHoriz, contentDescription = null) },
                    label = { Text("其它") }
                )
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = selectedTab,
            animationSpec = tween(150),
            label = "tabSwitch"
        ) { tab ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tab == 0) {
            item {
                ServiceCard(
                    serviceEnabled = viewModel.serviceEnabled,
                    serviceRunning = serviceRunning,
                    onServiceChanged = { enabled ->
                        if (enabled && !viewModel.notificationGranted &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.updateServiceEnabled(enabled)
                    },
                    onStartService = { viewModel.updateServiceEnabled(true) }
                )
            }

            item {
                PermissionEntryCard(onClick = { showPermissions = true })
            }

            item {
                SectionTitle("侧键动作")
            }

            items(Gesture.entries.size) { index ->
                val gesture = Gesture.entries[index]
                val config = viewModel.actions[gesture] ?: ActionConfig()
                ActionRow(
                    gesture = gesture,
                    config = config,
                    expanded = expandedGesture == gesture,
                    runWhenLocked = viewModel.runWhenLocked[gesture] == true,
                    hapticEnabled = viewModel.haptics[gesture] == true,
                    longPressMs = viewModel.longPressMs,
                    longPressReleaseTrigger = viewModel.longPressReleaseTrigger,
                    onToggleExpanded = {
                        expandedGesture = if (expandedGesture == gesture) null else gesture
                    },
                    onSelectAction = { actionPickerFor = gesture },
                    onRunWhenLockedChange = { viewModel.updateRunWhenLocked(gesture, it) },
                    onHapticChange = { viewModel.updateHapticEnabled(gesture, it) },
                    onLongPressChange = viewModel::updateLongPressMs,
                    onLongPressReleaseTriggerChange = viewModel::updateLongPressReleaseTrigger
                )
            }

            item {
                SectionTitle("屏蔽应用")
            }

            item {
                BlacklistCard(
                    enabled = viewModel.blacklistEnabled,
                    packages = viewModel.blacklistPackages,
                    onEnabledChange = viewModel::updateBlacklistEnabled,
                    onAdd = { blacklistPickerVisible = true },
                    onRemove = viewModel::removeBlacklistedPackage
                )
            }

            item {
                AdvancedCard(
                    doubleTapWindowMs = viewModel.doubleTapWindowMs,
                    vibrationStrength = viewModel.vibrationStrength,
                    silentDndEnabled = viewModel.silentDndEnabled,
                    hideFromRecents = viewModel.hideFromRecents,
                    onDoubleTapWindowChange = viewModel::updateDoubleTapWindowMs,
                    onVibrationStrengthChange = viewModel::updateVibrationStrength,
                    onSilentDndChange = viewModel::updateSilentDndEnabled,
                    onHideFromRecentsChange = viewModel::updateHideFromRecents
                )
            }

            } else {
            item {
                MonitorCard(lastGesture = lastGesture)
            }

            item {
                AboutCard()
            }

            item {
                DiagnosticsCard(
                    logEnabled = viewModel.logExportEnabled,
                    onLogEnabledChange = viewModel::updateLogExportEnabled,
                    onExport = { shareLog(context) },
                    onClear = {
                        KeyLogStore.clear()
                        Toast.makeText(context, "日志已清空", Toast.LENGTH_SHORT).show()
                    },
                    onCaptureAll = { AiKeyService.captureLogs(context) },
                    logPath = KeyLogStore.logFilePath(context)
                )
            }
            }
        }
        }
    }

    actionPickerFor?.let { gesture ->
        ActionPickerSheet(
            current = viewModel.actions[gesture] ?: ActionConfig(),
            onDismiss = { actionPickerFor = null },
            onSelect = { type ->
                expandedGesture = null
                when (type) {
                    ActionType.OPEN_APP -> {
                        appPickerFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.SHIZUKU_COMMAND -> {
                        commandDialogFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.DEEP_LINK -> {
                        deepLinkDialogFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.PRESET_DEEP_LINK -> {
                        presetPickerFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.MEDIA_GROUP -> {
                        mediaPickerFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.RINGER_CYCLE -> {
                        ringerCycleFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.XIAOBU_GROUP -> {
                        xiaobuPickerFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.DND_GROUP -> {
                        dndPickerFor = gesture
                        actionPickerFor = null
                    }

                    ActionType.NFC_GROUP -> {
                        nfcPickerFor = gesture
                        viewModel.refreshNfcState()
                        actionPickerFor = null
                    }

                    ActionType.SHORTCUT_STATIC,
                    ActionType.SHORTCUT_DYNAMIC,
                    ActionType.SHORTCUT_PINNED -> {
                        ShortcutKind.fromActionType(type)?.let { kind ->
                            shortcutPickerKind = kind
                            shortcutPickerFor = gesture
                        }
                        actionPickerFor = null
                    }

                    else -> {
                        viewModel.setAction(gesture, ActionConfig(type = type))
                        actionPickerFor = null
                    }
                }
            }
        )
    }

    appPickerFor?.let { gesture ->
        AppPickerDialog(
            onDismiss = { appPickerFor = null },
            onSelect = { app ->
                viewModel.setAction(
                    gesture,
                    ActionConfig(
                        type = ActionType.OPEN_APP,
                        packageName = app.packageName,
                        appLabel = app.label
                    )
                )
                appPickerFor = null
            },
            loadApps = viewModel::loadInstalledApps
        )
    }

    commandDialogFor?.let { gesture ->
        CommandDialog(
            initial = viewModel.actions[gesture] ?: ActionConfig(type = ActionType.SHIZUKU_COMMAND),
            onDismiss = { commandDialogFor = null },
            onSave = { config ->
                viewModel.setAction(gesture, config)
                commandDialogFor = null
            },
            onTest = viewModel::testCommand
        )
    }

    deepLinkDialogFor?.let { gesture ->
        DeepLinkDialog(
            initial = viewModel.actions[gesture] ?: ActionConfig(type = ActionType.DEEP_LINK),
            onDismiss = { deepLinkDialogFor = null },
            onSave = { config ->
                viewModel.setAction(gesture, config)
                deepLinkDialogFor = null
            }
        )
    }

    presetPickerFor?.let { gesture ->
        PresetPickerSheet(
            onDismiss = { presetPickerFor = null },
            onSelect = { preset: DeepLinkPreset ->
                viewModel.setAction(
                    gesture,
                    ActionConfig(type = ActionType.PRESET_DEEP_LINK, presetId = preset.id)
                )
                presetPickerFor = null
            }
        )
    }

    mediaPickerFor?.let { gesture ->
        MediaPickerSheet(
            onDismiss = { mediaPickerFor = null },
            onSelect = { type ->
                viewModel.setAction(gesture, ActionConfig(type = type))
                mediaPickerFor = null
            }
        )
    }

    ringerCycleFor?.let { gesture ->
        RingerCycleDialog(
            initial = viewModel.actions[gesture] ?: ActionConfig(type = ActionType.RINGER_CYCLE),
            onDismiss = { ringerCycleFor = null },
            onSave = { config ->
                viewModel.setAction(gesture, config)
                ringerCycleFor = null
            }
        )
    }

    xiaobuPickerFor?.let { gesture ->
        XiaobuPickerSheet(
            onDismiss = { xiaobuPickerFor = null },
            onSelect = { type ->
                viewModel.setAction(gesture, ActionConfig(type = type))
                xiaobuPickerFor = null
            }
        )
    }

    dndPickerFor?.let { gesture ->
        DndPickerSheet(
            onDismiss = { dndPickerFor = null },
            onSelect = { type ->
                viewModel.setAction(gesture, ActionConfig(type = type))
                dndPickerFor = null
            }
        )
    }

    nfcPickerFor?.let { gesture ->
        NfcPickerSheet(
            state = nfcState,
            error = nfcError,
            onDismiss = { nfcPickerFor = null },
            onSelect = { type ->
                viewModel.setAction(gesture, ActionConfig(type = type))
                nfcPickerFor = null
            }
        )
    }

    shortcutPickerFor?.let { gesture ->
        ShortcutPickerDialog(
            kind = shortcutPickerKind,
            onDismiss = { shortcutPickerFor = null },
            onSelect = { shortcut ->
                viewModel.setAction(
                    gesture,
                    ActionConfig(
                        type = shortcut.kind.actionType,
                        packageName = shortcut.packageName,
                        appLabel = shortcut.appLabel,
                        shortcutId = shortcut.shortcutId,
                        shortcutLabel = shortcut.title
                    )
                )
                shortcutPickerFor = null
            },
            loadShortcuts = viewModel::loadShortcuts,
            testShortcut = viewModel::testShortcut
        )
    }

    if (blacklistPickerVisible) {
        AppPickerDialog(
            onDismiss = { blacklistPickerVisible = false },
            onSelect = { app ->
                viewModel.addBlacklistedPackage(app.packageName)
                blacklistPickerVisible = false
            },
            loadApps = viewModel::loadAllInstalledApps,
            enableSystemAppFilter = true
        )
    }
}

@Composable
private fun ServiceCard(
    serviceEnabled: Boolean,
    serviceRunning: Boolean,
    onServiceChanged: (Boolean) -> Unit,
    onStartService: () -> Unit
) {
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("侧键监听", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (serviceRunning) "服务运行中" else "服务未运行",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (serviceRunning) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                Switch(
                    checked = serviceEnabled,
                    onCheckedChange = onServiceChanged
                )
            }

            if (serviceEnabled && !serviceRunning) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(
                    "服务尚未运行；如果一直未运行，请检查通知权限和电池优化。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onStartService) {
                    Text("启动服务")
                }
            }

        }
    }
}

@Composable
private fun StatusRow(
    title: String,
    status: String,
    ok: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    CircleShape
                )
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun AutoStartRow(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    CircleShape
                )
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("自启动", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (enabled) "已开启（请确保 ColorOS 允许自启动）" else "未开启（开启后开机才会自动启动）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = enabled, onCheckedChange = onEnabledChange)
        TextButton(onClick = onOpenSettings) {
            Text("去设置")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
    )
}

@Composable
private fun ActionRow(
    gesture: Gesture,
    config: ActionConfig,
    expanded: Boolean,
    runWhenLocked: Boolean,
    hapticEnabled: Boolean,
    longPressMs: Int,
    longPressReleaseTrigger: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectAction: () -> Unit,
    onRunWhenLockedChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onLongPressChange: (Int) -> Unit,
    onLongPressReleaseTriggerChange: (Boolean) -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(200),
        label = "gestureArrow"
    )
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = actionIcon(config.type),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(gesture.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        actionLabel(config),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(arrowRotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(200)) +
                    fadeIn(animationSpec = tween(200)),
                exit = shrinkVertically(animationSpec = tween(200)) +
                    fadeOut(animationSpec = tween(200))
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSelectAction)
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("选择动作", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                actionLabel(config),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (gesture == Gesture.LONG) {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            Text(
                                "长按阈值：${longPressMs} ms",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Slider(
                                value = longPressMs.toFloat(),
                                onValueChange = {
                                    val stepped = (it / 50f).roundToInt() * 50
                                    onLongPressChange(stepped)
                                },
                                valueRange = AppPrefs.MIN_LONG_PRESS_MS.toFloat()..
                                    AppPrefs.MAX_LONG_PRESS_MS.toFloat(),
                                steps = 24
                            )
                            Text(
                                "范围 200–1500 ms，默认 500 ms。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("松手触发", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "开启后达到阈值不立即执行，松手才执行",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = longPressReleaseTrigger,
                                    onCheckedChange = onLongPressReleaseTriggerChange
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("锁屏 / 熄屏执行", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "关闭时锁屏或熄屏不执行该手势",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = runWhenLocked,
                            onCheckedChange = onRunWhenLockedChange
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("触感反馈", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "识别到该手势时轻微振动",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = hapticEnabled,
                            onCheckedChange = onHapticChange
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlacklistCard(
    enabled: Boolean,
    packages: Set<String>,
    onEnabledChange: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    var expanded by rememberSaveable { mutableStateOf(false) }
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用黑名单", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "选中应用在前台时，侧键不执行、不震动",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            if (enabled) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "已屏蔽 ${packages.size} 个应用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (packages.isNotEmpty()) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "收起" else "展开")
                        }
                    }
                }
                if (expanded) {
                    packages.sorted().forEach { packageName ->
                    val label = remember(packageName) {
                        runCatching {
                            packageManager.getApplicationLabel(
                                packageManager.getApplicationInfo(packageName, 0)
                            ).toString()
                        }.getOrDefault(packageName)
                    }
                    val icon = remember(packageName) {
                        runCatching {
                            packageManager.getApplicationIcon(packageName)
                                .toBitmap(48, 48)
                                .asImageBitmap()
                        }.getOrNull()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (icon != null) {
                            Image(
                                bitmap = icon,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp)
                            )
                        } else {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRemove(packageName) }) {
                            Icon(Icons.Default.Close, contentDescription = "移除")
                        }
                    }
                    }
                }
                TextButton(onClick = onAdd) {
                    Text("添加应用")
                }
            }
        }
    }
}

@Composable
private fun MonitorCard(lastGesture: String) {
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("侧键监测", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "最近手势：${lastGesture.ifBlank { "等待按键" }}",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                "同时从无障碍 KeyEvent 与 Shizuku logcat 采集侧键事件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiagnosticsCard(
    logEnabled: Boolean,
    onLogEnabledChange: (Boolean) -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    onCaptureAll: () -> Unit,
    logPath: String
) {
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Build, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("诊断", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("记录按键日志", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "仅保存在本机，用于适配 ColorOS 按键格式",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = logEnabled, onCheckedChange = onLogEnabledChange)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "日志目录：$logPath",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "关闭开关后不会创建日志文件或目录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (logEnabled) {
                Row {
                    TextButton(onClick = onExport) {
                        Text("导出按键日志")
                    }
                    TextButton(onClick = onClear) {
                        Text("清空")
                    }
                }
                TextButton(onClick = onCaptureAll) {
                    Text("抓取 20 秒全部日志")
                }
                Text(
                    "如果已知日志标签抓不到侧键，点此抓取 20 秒全量 logcat，期间按几次侧键后再导出。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AdvancedCard(
    doubleTapWindowMs: Int,
    vibrationStrength: VibrationStrength,
    silentDndEnabled: Boolean,
    hideFromRecents: Boolean,
    onDoubleTapWindowChange: (Int) -> Unit,
    onVibrationStrengthChange: (VibrationStrength) -> Unit,
    onSilentDndChange: (Boolean) -> Unit,
    onHideFromRecentsChange: (Boolean) -> Unit
) {
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("高级设置", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            Text("双击 / 三击判定窗口：${doubleTapWindowMs} ms", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = doubleTapWindowMs.toFloat(),
                onValueChange = {
                    val stepped = (it / 50f).roundToInt() * 50
                    onDoubleTapWindowChange(stepped)
                },
                valueRange = AppPrefs.MIN_DOUBLE_TAP_WINDOW_MS.toFloat()..
                    AppPrefs.MAX_DOUBLE_TAP_WINDOW_MS.toFloat(),
                steps = 8
            )
            Text(
                "窗口越小单击响应越快，但双击/三击需要按得更快。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Text("震动强度", style = MaterialTheme.typography.bodyLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VibrationStrength.entries.forEach { strength ->
                    FilterChip(
                        selected = vibrationStrength == strength,
                        onClick = { onVibrationStrengthChange(strength) },
                        label = { Text(strength.label) }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("静音时同时开启免打扰", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "关闭后只切静音，不修改勿扰状态",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = silentDndEnabled, onCheckedChange = onSilentDndChange)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("不在最近任务中显示", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "隐藏后台卡片，不影响前台服务",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = hideFromRecents, onCheckedChange = onHideFromRecentsChange)
            }
            Text(
                "Shizuku 命令超时：20 秒",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AboutCard() {
    ElevatedCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("关于", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text("侧键设置 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
            Text(
                "仅使用 Shizuku 与无障碍服务。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "提示：ColorOS 的侧键建议在系统设置里设为「无操作」，避免同时唤起系统助手。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionEntryCard(onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("权限设置", style = MaterialTheme.typography.titleMedium)
                Text(
                    "无障碍、通知、电池优化、勿扰、自启动",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.refreshSystemState()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("权限设置", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ElevatedCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        StatusRow(
                            title = "Shizuku",
                            status = when (shizukuStatus) {
                                ShizukuManager.Status.GRANTED -> "已授权"
                                ShizukuManager.Status.PERMISSION_DENIED -> "未授权"
                                ShizukuManager.Status.NOT_RUNNING -> "未运行"
                                ShizukuManager.Status.NOT_INSTALLED -> "未安装"
                            },
                            ok = shizukuStatus == ShizukuManager.Status.GRANTED,
                            actionLabel = when (shizukuStatus) {
                                ShizukuManager.Status.GRANTED -> null
                                ShizukuManager.Status.PERMISSION_DENIED -> "授权"
                                ShizukuManager.Status.NOT_RUNNING -> "打开"
                                ShizukuManager.Status.NOT_INSTALLED -> "安装"
                            },
                            onAction = {
                                when (shizukuStatus) {
                                    ShizukuManager.Status.GRANTED -> Unit
                                    ShizukuManager.Status.PERMISSION_DENIED -> viewModel.requestShizukuPermission()
                                    else -> viewModel.openShizuku()
                                }
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        PermissionSettingsRow(
                            title = "无障碍服务",
                            status = if (viewModel.accessibilityEnabled || accessibilityConnected) {
                                "已开启"
                            } else {
                                "未开启"
                            },
                            ok = viewModel.accessibilityEnabled || accessibilityConnected,
                            onAction = viewModel::openAccessibilitySettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        PermissionSettingsRow(
                            title = "通知权限",
                            status = if (viewModel.notificationGranted) "已允许" else "未允许",
                            ok = viewModel.notificationGranted,
                            onAction = viewModel::openNotificationSettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        PermissionSettingsRow(
                            title = "电池优化",
                            status = if (viewModel.batteryOptimizationIgnored) "已忽略" else "未忽略",
                            ok = viewModel.batteryOptimizationIgnored,
                            onAction = viewModel::openBatteryOptimizationSettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        PermissionSettingsRow(
                            title = "勿扰权限",
                            status = if (viewModel.dndAccessGranted) "已授予" else "未授予（静音切换需要）",
                            ok = viewModel.dndAccessGranted,
                            onAction = viewModel::openNotificationPolicySettings
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        AutoStartRow(
                            enabled = viewModel.autoStartEnabled,
                            onEnabledChange = viewModel::updateAutoStartEnabled,
                            onOpenSettings = viewModel::openAutoStartSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSettingsRow(
    title: String,
    status: String,
    ok: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    CircleShape
                )
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onAction) {
            Text("去设置")
        }
    }
}

private fun shareLog(context: Context) {
    val file = KeyLogStore.writeExportFile(context)
    if (file == null) {
        Toast.makeText(context, "暂无日志，请先开启记录并按几次侧键", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(
            Intent.createChooser(send, "导出按键日志")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        Toast.makeText(context, "导出失败：${it.message}", Toast.LENGTH_SHORT).show()
    }
}
