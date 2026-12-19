package com.example.aikey.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.example.aikey.actions.DeepLinkParser
import com.example.aikey.actions.ShizukuShell
import com.example.aikey.data.ActionConfig
import com.example.aikey.data.ActionType
import com.example.aikey.data.OutputMode
import com.example.aikey.data.RingerStep
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (InstalledApp) -> Unit,
    loadApps: suspend () -> List<InstalledApp>,
    enableSystemAppFilter: Boolean = false
) {
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var showSystemApps by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        apps = runCatching { loadApps() }.getOrDefault(emptyList())
        loading = false
    }

    val filtered = remember(query, apps, enableSystemAppFilter, showSystemApps) {
        apps.asSequence()
            .filter { !enableSystemAppFilter || it.isSystem == showSystemApps }
            .filter {
                query.isBlank() ||
                    it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
            .toList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("选择应用") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "关闭")
                        }
                    },
                    actions = {
                        if (enableSystemAppFilter) {
                            TextButton(onClick = { showSystemApps = !showSystemApps }) {
                                Text(if (showSystemApps) "系统应用" else "用户应用")
                            }
                        }
                    }
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    singleLine = true,
                    label = { Text("搜索应用") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    }
                )
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(32.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        if (filtered.isEmpty()) {
                            item {
                                Text(
                                    "没有匹配的应用",
                                    modifier = Modifier.padding(20.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(filtered, key = { it.packageName }) { app ->
                                AppPickerRow(app, onSelect)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerRow(app: InstalledApp, onSelect: (InstalledApp) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect(app) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bitmap = remember(app.packageName) {
            runCatching {
                app.icon.toBitmap(64, 64).asImageBitmap()
            }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Icon(
                Icons.Default.Apps,
                contentDescription = null,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RingerCycleDialog(
    initial: ActionConfig,
    onDismiss: () -> Unit,
    onSave: (ActionConfig) -> Unit
) {
    var sequence by remember {
        mutableStateOf(initial.ringerSequence.mapNotNull { RingerStep.fromKey(it) })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("铃声循环") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("当前顺序", style = MaterialTheme.typography.titleSmall)
                if (sequence.isEmpty()) {
                    Text(
                        "还没有步骤，请从下面添加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    sequence.forEachIndexed { index, step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${index + 1}. ${step.label}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    sequence = sequence.toMutableList().apply {
                                        add(index - 1, removeAt(index))
                                    }
                                }
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "上移")
                            }
                            IconButton(
                                enabled = index < sequence.lastIndex,
                                onClick = {
                                    sequence = sequence.toMutableList().apply {
                                        add(index + 1, removeAt(index))
                                    }
                                }
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "下移")
                            }
                            IconButton(
                                onClick = {
                                    sequence = sequence.toMutableList().apply { removeAt(index) }
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "删除")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("添加步骤", style = MaterialTheme.typography.titleSmall)
                Row {
                    RingerStep.entries.forEach { step ->
                        TextButton(
                            enabled = step !in sequence,
                            onClick = { sequence = sequence + step }
                        ) {
                            Text(step.label)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("常用预设", style = MaterialTheme.typography.titleSmall)
                val presets = listOf(
                    "仅响铃" to listOf(RingerStep.NORMAL),
                    "仅振动" to listOf(RingerStep.VIBRATE),
                    "仅静音" to listOf(RingerStep.SILENT),
                    "响铃→静音" to listOf(RingerStep.NORMAL, RingerStep.SILENT),
                    "响铃→振动" to listOf(RingerStep.NORMAL, RingerStep.VIBRATE),
                    "响铃→振动→静音" to listOf(
                        RingerStep.NORMAL,
                        RingerStep.VIBRATE,
                        RingerStep.SILENT
                    )
                )
                presets.forEach { (label, preset) ->
                    TextButton(onClick = { sequence = preset }) {
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = sequence.isNotEmpty(),
                onClick = {
                    onSave(
                        ActionConfig(
                            type = ActionType.RINGER_CYCLE,
                            ringerSequence = sequence.map { it.key }
                        )
                    )
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun CommandDialog(
    initial: ActionConfig,
    onDismiss: () -> Unit,
    onSave: (ActionConfig) -> Unit,
    onTest: suspend (String) -> ShizukuShell.Result
) {
    var command by remember { mutableStateOf(initial.command.orEmpty()) }
    var showOutput by remember { mutableStateOf(initial.showOutput) }
    var showExitCode by remember { mutableStateOf(initial.showExitCode) }
    var outputMode by remember { mutableStateOf(initial.outputMode) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ShizukuShell.Result?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shizuku 命令") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("命令") },
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    )
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "以 sh -c 执行，Shell 身份（UID 2000），不是 Root；超时 20 秒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !testing && command.isNotBlank(),
                        onClick = {
                            testing = true
                            testResult = null
                            scope.launch {
                                testResult = onTest(command)
                                testing = false
                            }
                        }
                    ) {
                        if (testing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("测试运行")
                    }
                }
                testResult?.let { result ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                formatTestResult(result),
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text("执行结果", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = showOutput, onCheckedChange = { showOutput = it })
                    Spacer(Modifier.width(8.dp))
                    Text("显示输出", modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = showExitCode, onCheckedChange = { showExitCode = it })
                    Spacer(Modifier.width(8.dp))
                    Text("显示退出码", modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("显示方式", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = outputMode == OutputMode.TOAST,
                        onClick = { outputMode = OutputMode.TOAST }
                    )
                    Text("Toast", modifier = Modifier.weight(1f))
                    RadioButton(
                        selected = outputMode == OutputMode.DIALOG,
                        onClick = { outputMode = OutputMode.DIALOG }
                    )
                    Text("弹窗")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = command.isNotBlank(),
                onClick = {
                    onSave(
                        ActionConfig(
                            type = ActionType.SHIZUKU_COMMAND,
                            command = command,
                            outputMode = outputMode,
                            showOutput = showOutput,
                            showExitCode = showExitCode
                        )
                    )
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun DeepLinkDialog(
    initial: ActionConfig,
    onDismiss: () -> Unit,
    onSave: (ActionConfig) -> Unit
) {
    var link by remember { mutableStateOf(initial.deepLink.orEmpty()) }
    val validationError = validateDeepLink(link)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打开深度链接") },
        text = {
            Column {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("URI") },
                    placeholder = { Text("https://…、taobao://… 或 #Intent;…") },
                    singleLine = true,
                    isError = link.isNotBlank() && validationError != null,
                    supportingText = {
                        Text(
                            if (link.isBlank()) "支持 http/https、app scheme、intent:// 和 #Intent; 片段；不允许 file/content/javascript/data。"
                            else validationError.orEmpty()
                        )
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = link.isNotBlank() && validationError == null,
                onClick = {
                    onSave(ActionConfig(type = ActionType.DEEP_LINK, deepLink = link.trim()))
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun validateDeepLink(raw: String): String? {
    val link = raw.trim()
    if (link.isBlank()) return null
    return runCatching {
        DeepLinkParser.parse(link)
        null
    }.getOrElse { t ->
        t.message ?: "无法解析这个链接"
    }
}

private fun formatTestResult(result: ShizukuShell.Result): String {
    return buildString {
        if (result.error != null) appendLine("错误：${result.error}")
        if (result.timedOut) appendLine("执行超时")
        result.exitCode?.let { appendLine("退出码：$it") }
        if (result.stdout.isNotBlank()) {
            appendLine("--- 输出 ---")
            append(result.stdout.take(4000))
        }
        if (result.stderr.isNotBlank()) {
            appendLine()
            appendLine("--- 错误输出 ---")
            append(result.stderr.take(4000))
        }
    }.trim().ifBlank { "已执行，无输出" }
}

