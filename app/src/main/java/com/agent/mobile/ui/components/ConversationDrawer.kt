package com.agent.mobile.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agent.mobile.data.Conversation
import com.agent.mobile.data.Role
import com.agent.mobile.update.UpdateInstaller
import com.agent.mobile.update.UpdateViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agent.mobile.data.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ConversationList(
    conversations: List<Conversation>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onNew: () -> Unit,
    onDelete: (String) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = onNew, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Add, null)
                Text("  新会话")
            }
            IconButton(onClick = onOpenNotes) { Icon(Icons.Outlined.StickyNote2, "便签") }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "设置") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val fmt = remember { SimpleDateFormat("M-d HH:mm", Locale.getDefault()) }
        LazyColumn(Modifier.fillMaxWidth()) {
            items(conversations, key = { it.id }) { c ->
                val selected = c.id == activeId
                ListItem(
                    headlineContent = {
                        Text(
                            c.title.ifBlank { "新会话" },
                            maxLines = 1,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            ),
                        )
                    },
                    supportingContent = {
                        Text(
                            "${c.messages.count { it.role == Role.USER }} 条消息 · ${fmt.format(Date(c.updatedAt))}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingContent = {
                        Icon(
                            Icons.Outlined.ChatBubbleOutline, null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { onDelete(c.id) }) {
                            Icon(Icons.Filled.DeleteOutline, "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    colors = androidx.compose.material3.ListItemDefaults.colors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        else MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(c.id) },
                )
            }
        }
    }
}

@Composable
fun SettingsDialog(
    settings: Settings,
    onDismiss: () -> Unit,
    onSave: (Settings) -> Unit,
) {
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var prompt by remember { mutableStateOf(settings.systemPrompt) }
    var temp by remember { mutableStateOf(settings.temperature) }
    var maxSteps by remember { mutableStateOf(settings.maxSteps) }
    var stream by remember { mutableStateOf(settings.stream) }
    var city by remember { mutableStateOf(settings.city) }
    var autoNet by remember { mutableStateOf(settings.autoNet) }
    var repo by remember { mutableStateOf(settings.repo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    OutlinedTextField(
                        value = baseUrl, onValueChange = { baseUrl = it },
                        label = { Text("API Base URL") },
                        supportingText = { Text("OpenAI 兼容地址，如 https://api.openai.com/v1 或 https://api.deepseek.com/v1") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                }
                item {
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                }
                item {
                    OutlinedTextField(
                        value = model, onValueChange = { model = it },
                        label = { Text("模型") },
                        supportingText = { Text("如 gpt-4o-mini、deepseek-chat、qwen-plus") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                }
                item {
                    OutlinedTextField(
                        value = prompt, onValueChange = { prompt = it },
                        label = { Text("系统提示词（可选）") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3,
                    )
                }
                item {
                    Column {
                        Text("temperature：%.1f".format(temp))
                        Slider(value = temp, onValueChange = { temp = it }, valueRange = 0f..2f, steps = 19)
                    }
                }
                item {
                    Column {
                        Text("最大工具调用步数：$maxSteps")
                        Slider(
                            value = maxSteps.toFloat(),
                            onValueChange = { maxSteps = it.roundToInt() },
                            valueRange = 1f..16f, steps = 14,
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = city, onValueChange = { city = it },
                        label = { Text("联网城市") },
                        supportingText = { Text("发消息前自动抓这个城市的天气") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("自动联网")
                            Text(
                                "每条消息前抓取实时信息",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = autoNet, onCheckedChange = { autoNet = it })
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("流式输出", modifier = Modifier.weight(1f))
                        Switch(checked = stream, onCheckedChange = { stream = it })
                    }
                }
                item {
                    OutlinedTextField(
                        value = repo, onValueChange = { repo = it },
                        label = { Text("更新源仓库") },
                        supportingText = { Text("owner/repo，从 GitHub Releases 取 apk 附件") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                    )
                }
                item { UpdateSection(repo) }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    settings.copy(
                        baseUrl = baseUrl.trim().ifBlank { settings.baseUrl },
                        apiKey = apiKey.trim(),
                        model = model.trim().ifBlank { settings.model },
                        systemPrompt = prompt,
                        temperature = temp,
                        maxSteps = maxSteps,
                        stream = stream,
                        city = city.trim().ifBlank { settings.city },
                        repo = repo.trim().ifBlank { settings.repo },
                        autoNet = autoNet,
                    )
                )
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun UpdateSection(repo: String) {
    val vm: UpdateViewModel = viewModel()
    // repo 变化后重新检查；repo 为空表示还没配，跳过自动检查
    LaunchedEffect(repo) {
        if (repo.isBlank()) vm.setRepo(repo)
        else { vm.setRepo(repo); vm.check() }
    }
    val state by vm.state.collectAsState()
    val info = state.info

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("应用更新")
                Text(
                    text = when {
                        state.checking -> "正在检查 GitHub Releases…"
                        state.downloading -> "下载中 ${(state.progress * 100).toInt()}%"
                        info != null -> "发现 ${info.tagName}"
                        state.upToDate -> "已是最新"
                        state.error != null -> state.error!!
                        else -> "检查 GitHub 上的新版本"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                info != null && vm.hasPending() ->
                    Button(onClick = { vm.install() }) { Text("安装") }
                info != null ->
                    Button(onClick = { vm.download(info) }) { Text("下载") }
                else ->
                    TextButton(onClick = { vm.check() }, enabled = !state.checking && !state.downloading) {
                        Text("检查")
                    }
            }
        }
        if (state.downloading) {
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
        }
        if (info != null && !state.downloading) {
            Text(
                text = info.notes.lineSequence().take(6).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
            )
        }
        if (!UpdateInstaller.canInstall(LocalContext.current)) {
            Text(
                "需要「安装未知应用」权限",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun NotesDialog(content: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = { Text("便签") },
        text = {
            if (content.isBlank()) {
                Text(
                    "还没有便签。让 agent 记点东西，比如「把买牛奶、交电费记到便签里」。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    content,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                )
            }
        },
    )
}
