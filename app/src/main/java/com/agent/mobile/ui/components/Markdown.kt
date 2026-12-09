package com.agent.mobile.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Color

/**
 * 极简 Markdown 渲染：代码块 / 行内代码 / 粗体 / 斜体 / 列表项 / 链接。
 * 不引外部库，够用且零依赖。
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    Text(text = text.toMarkdown(), style = style, modifier = modifier)
}

private val codeFence = Regex("```([a-zA-Z0-9]*)\\n?(.*?)```", RegexOption.DOT_MATCHES_ALL)
private val inlineCode = Regex("`([^`\\n]+)`")
private val bold = Regex("\\*\\*([^*]+)\\*\\*")
private val italic = Regex("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)")
private val link = Regex("\\[([^\\]]+)]\\(([^)\\s]+)\\)")

private fun String.toMarkdown(): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    codeFence.findAll(this@toMarkdown).forEach { m ->
        appendPlain(this@toMarkdown.substring(cursor, m.range.first))
        val body = m.groupValues[2].trimEnd('\n')
        withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(body) }
        append("\n")
        cursor = m.range.last + 1
    }
    appendPlain(this@toMarkdown.substring(cursor))
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendPlain(chunk: String) {
    if (chunk.isEmpty()) return
    val codeStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x14000000))
    val strongStyle = SpanStyle(fontWeight = FontWeight.Bold)
    val emStyle = SpanStyle(fontStyle = FontStyle.Italic)
    val linkStyle = SpanStyle(fontWeight = FontWeight.Medium, color = Color(0xFF2E5BFF))

    // 按 (起点, 终点, 样式) 收集所有标记，互不嵌套时直接顺序渲染
    data class Mark(val from: Int, val to: Int, val style: SpanStyle)
    val marks = mutableListOf<Mark>()
    fun collect(regex: Regex, style: SpanStyle) =
        regex.findAll(chunk).forEach { marks.add(Mark(it.range.first, it.range.last + 1, style)) }

    collect(inlineCode, codeStyle)
    collect(bold, strongStyle)
    collect(italic, emStyle)
    collect(link, linkStyle)
    marks.sortBy { it.from }

    var i = 0
    while (i < chunk.length) {
        val hit = marks.firstOrNull { it.from <= i && i < it.to }
        if (hit == null) {
            append(chunk[i].toString())
            i++
        } else {
            val end = minOf(hit.to, chunk.length)
            withStyle(hit.style) { append(chunk.substring(i, end)) }
            i = end
        }
    }
}
