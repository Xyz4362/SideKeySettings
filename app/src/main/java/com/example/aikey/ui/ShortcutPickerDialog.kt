package com.example.aikey.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.example.aikey.shortcuts.AppShortcut
import com.example.aikey.shortcuts.ShortcutActionResult
import com.example.aikey.shortcuts.ShortcutKind
import com.example.aikey.shortcuts.ShortcutLoadResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutPickerDialog(
    kind: ShortcutKind,
    onDismiss: () -> Unit,
    onSelect: (AppShortcut) -> Unit,
    loadShortcuts: suspend (ShortcutKind) -> ShortcutLoadResult,
    testShortcut: suspend (AppShortcut) -> ShortcutActionResult
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shortcuts by remember(kind) { mutableStateOf<List<AppShortcut>>(emptyList()) }
    var loading by remember(kind) { mutableStateOf(true) }
    var error by remember(kind) { mutableStateOf<String?>(null) }
    var notice by remember(kind) { mutableStateOf<String?>(null) }
    var query by remember(kind) { mutableStateOf("") }
    var testingKey by remember(kind) { mutableStateOf<String?>(null) }
    var testError by remember(kind) { mutableStateOf<String?>(null) }

    LaunchedEffect(kind) {
        loading = true
        val result = runCatching { loadShortcuts(kind) }.getOrElse {
            ShortcutLoadResult(error = it.message ?: "加载失败")
        }
        shortcuts = result.shortcuts
        error = result.error
        notice = result.notice
        if (result.shizukuDenied) {
            Toast.makeText(context, "当前没有shizuku权限", Toast.LENGTH_SHORT).show()
        }
        loading = false
    }

    val filtered = remember(query, shortcuts) {
        if (query.isBlank()) {
            shortcuts
        } else {
            shortcuts.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.appLabel.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(kind.label) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "关闭")
                        }
                    }
                )
                Text(
                    "不是所有的快捷方式都能正常运行，选择前请测试",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    singleLine = true,
                    label = { Text("搜索快捷方式") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null)
                    }
                )
                val noticeText = notice
                if (!noticeText.isNullOrBlank()) {
                    Text(
                        noticeText,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val errorText = error
                if (!errorText.isNullOrBlank()) {
                    Text(
                        "加载失败：$errorText",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(32.dp)
                    )
                } else if (filtered.isEmpty()) {
                    Text(
                        if (shortcuts.isEmpty()) "没有找到${kind.label}" else "没有匹配的快捷方式",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(
                            filtered,
                            key = { "${it.kind.code}:${it.packageName}:${it.shortcutId}" }
                        ) { shortcut ->
                            val shortcutKey = "${shortcut.kind.code}:${shortcut.packageName}:${shortcut.shortcutId}"
                            val testing = testingKey == shortcutKey
                            ShortcutRow(
                                shortcut = shortcut,
                                testing = testing,
                                enabled = testingKey == null,
                                onSelect = onSelect,
                                onTest = {
                                    if (testingKey == null) {
                                        testingKey = shortcutKey
                                        testError = null
                                        scope.launch {
                                            val result = runCatching { testShortcut(shortcut) }.getOrElse {
                                                ShortcutActionResult(false, it.message ?: "测试失败")
                                            }
                                            testingKey = null
                                            when {
                                                result.success -> Toast.makeText(
                                                    context,
                                                    "已发送启动请求",
                                                    Toast.LENGTH_SHORT
                                                ).show()

                                                result.error?.contains("shizuku权限", ignoreCase = true) == true ->
                                                    Toast.makeText(
                                                        context,
                                                        "当前没有shizuku权限",
                                                        Toast.LENGTH_SHORT
                                                    ).show()

                                                else -> testError = result.error ?: "测试失败"
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val errorMessage = testError
    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = { testError = null },
            title = { Text("测试失败") },
            text = { Text(errorMessage) },
            confirmButton = {
                TextButton(onClick = { testError = null }) { Text("确定") }
            }
        )
    }
}

@Composable
private fun ShortcutRow(
    shortcut: AppShortcut,
    testing: Boolean,
    enabled: Boolean,
    onSelect: (AppShortcut) -> Unit,
    onTest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onSelect(shortcut) }
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bitmap = remember(shortcut.packageName, shortcut.shortcutId) {
            runCatching {
                shortcut.icon?.toBitmap(64, 64)?.asImageBitmap()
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
            Text(shortcut.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${shortcut.appLabel} · ${shortcut.kind.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = onTest,
            enabled = enabled
        ) {
            Text(if (testing) "测试中" else "测试")
        }
    }
}
