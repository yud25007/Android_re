package com.agent.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agent.mobile.data.ChatMessage
import com.agent.mobile.data.Role

@Composable
fun MessageBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val fromUser = message.role == Role.USER
    val bubble = RoundedCornerShape(
        topStart = 18.dp, topEnd = 18.dp,
        bottomStart = if (fromUser) 18.dp else 4.dp,
        bottomEnd = if (fromUser) 4.dp else 18.dp,
    )
    val container = when {
        message.error -> MaterialTheme.colorScheme.errorContainer
        fromUser -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val content = when {
        message.error -> MaterialTheme.colorScheme.onErrorContainer
        fromUser -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = bubble,
            color = container,
            shadowElevation = if (fromUser) 0.dp else 1.dp,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                message.attachments.forEach { a ->
                    Text(
                        text = "🖼 ${a.label.ifBlank { a.uri }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = content,
                    )
                }
                if (message.text.isNotBlank()) {
                    if (fromUser) {
                        Text(message.text, style = MaterialTheme.typography.bodyLarge, color = content)
                    } else {
                        MarkdownText(message.text, style = MaterialTheme.typography.bodyLarge.copy(color = content))
                    }
                }
            }
        }
    }
}
