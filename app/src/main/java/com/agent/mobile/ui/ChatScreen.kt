package com.agent.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agent.mobile.ChatViewModel
import com.agent.mobile.update.UpdateViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agent.mobile.data.ChatMessage
import com.agent.mobile.ui.components.ConversationList
import com.agent.mobile.ui.components.NotesDialog
import com.agent.mobile.ui.components.MarkdownText
import com.agent.mobile.ui.components.MessageBubble
import com.agent.mobile.ui.components.SettingsDialog
import com.agent.mobile.ui.components.ToolCallCard
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: ChatViewModel) {
    val scope = rememberCoroutineScope()
    val updateVM: UpdateViewModel = viewModel()
    val conversations by vm.conversations.collectAsState()
    val activeId by vm.activeId.collectAsState()
    val settings by vm.settings.collectAsState()
    val run by vm.run.collectAsState()
    val notes by vm.notes.collectAsState()

    val conv = vm.active
    val visibleMessages: List<ChatMessage> =
        remember(conv?.messages) { conv?.messages?.filterNot { it.hidden } ?: emptyList() }

    val listState = rememberLazyListState()
    // 抽屉状态必须存活于重组之间，否则点菜单会被立刻复位
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }

    // 流式输出 / 新消息时自动滚到底部
    LaunchedEffect(listState, visibleMessages.size, run.streamingText, run.toolCalls.size, run.running) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(visibleMessages.size, run.streamingText.length, last)
        }.distinctUntilChanged().collect {
            val total = visibleMessages.size + if (run.toolCalls.isNotEmpty() || run.streamingText.isNotEmpty()) 1 else 0
            if (total > 0) runCatching { listState.animateScrollToItem(total) }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(320.dp)) {
                Column(Modifier.fillMaxSize()) {
                    Text(
                        "会话",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp),
                    )
                    ConversationList(
                        conversations = conversations,
                        activeId = activeId,
                        onSelect = { vm.select(it); scope.launch { drawerState.close() } },
                        onNew = { vm.newConversation(); scope.launch { drawerState.close() } },
                        onDelete = { vm.delete(it) },
                        onOpenNotes = { scope.launch { drawerState.close() }; notesOpen = true },
                        onOpenSettings = { scope.launch { drawerState.close() }; settingsOpen = true },
                    )
                }
            }
        },
        gesturesEnabled = true,
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(conv?.title?.ifBlank { "新会话" } ?: "Agent", maxLines = 1)
                            Text(
                                text = when {
                                    run.running -> "运行中 · 第 ${run.step} 步 · ${settings.model}"
                                    settings.apiKey.isBlank() -> "未配置 API Key · ${settings.model}"
                                    else -> settings.model
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            scope.launch {
                                if (drawerState.currentValue == DrawerValue.Closed) drawerState.open() else drawerState.close()
                            }
                        }) { Icon(Icons.Filled.Menu, "会话列表") }
                    },
                    windowInsets = TopAppBarDefaults.windowInsets,
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                ) {
                    Column {
                        if (run.running) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        run.error?.let { msg ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Row(
                                    Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { vm.clearError() }) {
                                        Icon(Icons.Filled.Close, "关闭提示")
                                    }
                                }
                            }
                        }
                    Composer(
                        value = input,
                        onValueChange = { input = it },
                        enabled = !run.running,
                        hasKey = settings.apiKey.isNotBlank(),
                        onSend = {
                            vm.send(input)
                            input = ""
                        },
                        onStop = { vm.stop() },
                        running = run.running,
                    )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (visibleMessages.isEmpty() && !run.running) {
                    EmptyState(
                        modelName = settings.model,
                        configured = settings.apiKey.isNotBlank(),
                        onExample = { vm.send(it) },
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(visibleMessages, key = { it.id }) { m -> MessageBubble(m) }
                        if (run.running || run.toolCalls.isNotEmpty()) {
                            item(key = "live") {
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalAlignment = Alignment.Start,
                                ) {
                                    run.toolCalls.forEach { call -> ToolCallCard(call) }
                                    if (run.streamingText.isNotBlank()) {
                                        StreamingBubble(run.streamingText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (notesOpen) {
        NotesDialog(
            content = notes,
            onDismiss = { notesOpen = false },
        )
    }

    if (settingsOpen) {
        LaunchedEffect(Unit) { updateVM.checkIfNeeded() }
        SettingsDialog(
            settings = settings,
            onDismiss = { settingsOpen = false },
            onSave = { vm.saveSettings(it) },
        )
    }
}

@Composable
private fun StreamingBubble(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                MarkdownText(text)
            }
        }
    }
}

@Composable
private fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    hasKey: Boolean,
    running: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(10.dp)) {
        if (!hasKey) {
            Text(
                "还没有 API Key，点右上角设置填入 Base URL / Key / 模型即可开始",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                placeholder = { Text("问点什么，或让 agent 调工具…") },
                shape = RoundedCornerShape(22.dp),
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            if (running) {
                FilledIconButton(onClick = onStop) { Icon(Icons.Filled.StopCircle, "停止") }
            } else {
                FilledIconButton(
                    onClick = onSend,
                    enabled = enabled && value.isNotBlank(),
                ) {
                    if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Filled.Send, "发送")
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modelName: String, configured: Boolean, onExample: (String) -> Unit) {
    val examples = listOf(
        "现在几点？北京天气怎么样",
        "帮我算 (128*7+35)/3 精确到两位小数",
        "把「买牛奶、交电费、约牙医」记到便签里，然后读出来",
        "搜一下 Android 15 有什么新特性",
    )
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Agent", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = if (configured) "模型：$modelName" else "未配置 API Key",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("试试：", modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        examples.forEach { e ->
            Surface(
                onClick = { onExample(e) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Text(e, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
        }
    }
}
