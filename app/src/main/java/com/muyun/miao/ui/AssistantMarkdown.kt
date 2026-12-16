package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.MiaoColors

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val marker: String, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String, val lang: String) : MdBlock
    data class TableRow(val cells: List<String>, val divider: Boolean) : MdBlock
}

private fun parseAssistantMarkdown(raw: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    var inCode = false
    var codeLang = ""
    val codeBuf = StringBuilder()
    raw.replace("\r\n", "\n").split('\n').forEach { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                out += MdBlock.Code(codeBuf.toString().trimEnd(), codeLang)
                codeBuf.setLength(0)
                inCode = false
                codeLang = ""
            } else {
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
            }
            return@forEach
        }
        if (inCode) {
            codeBuf.append(line).append('\n')
            return@forEach
        }
        when {
            trimmed.isEmpty() -> Unit
            trimmed.startsWith("### ") -> out += MdBlock.Heading(3, trimmed.removePrefix("### ").trim())
            trimmed.startsWith("## ") -> out += MdBlock.Heading(2, trimmed.removePrefix("## ").trim())
            trimmed.startsWith("# ") -> out += MdBlock.Heading(1, trimmed.removePrefix("# ").trim())
            trimmed.startsWith("> ") -> out += MdBlock.Quote(trimmed.removePrefix("> ").trim())
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> out += MdBlock.Bullet(trimmed.drop(2).trim())
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> out += MdBlock.Numbered(
                trimmed.substringBefore(' '),
                trimmed.substringAfter(' ').trim(),
            )
            trimmed.startsWith("|") && trimmed.endsWith("|") -> {
                val cells = trimmed.trim('|').split('|').map { it.trim() }
                val divider = cells.all { it.isNotEmpty() && it.all { ch -> ch == '-' || ch == ':' || ch == ' ' } }
                out += MdBlock.TableRow(cells, divider)
            }
            else -> out += MdBlock.Paragraph(trimmed)
        }
    }
    if (inCode && codeBuf.isNotEmpty()) out += MdBlock.Code(codeBuf.toString().trimEnd(), codeLang)
    return out
}

/** 轻量行内 Markdown：**粗体**、`行内代码`、[链接文字](url) 只显示文字。 */
private fun inlineMd(text: String, codeColor: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, end)) }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor, background = codeBg)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            text[i] == '[' -> {
                val close = text.indexOf(']', i + 1)
                val openParen = if (close > i) text.indexOf('(', close) else -1
                val closeParen = if (openParen == close + 1) text.indexOf(')', openParen) else -1
                if (close > i && closeParen > openParen) {
                    append(text.substring(i + 1, close))
                    i = closeParen + 1
                } else {
                    append(text[i]); i++
                }
            }
            else -> {
                append(text[i]); i++
            }
        }
    }
}

/**
 * AI 回复正文的轻量 Markdown 排版（v0.1.23，参考视频的紧凑聊天输出字号）：
 * 正文 13.5sp/20sp、代码块 11.5sp 等宽软底、标题/列表/引用/表格紧凑展示，保证开发内容完整可读。
 */
@Composable
fun AssistantMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    fontSize: TextUnit = 13.5.sp,
    lineHeight: TextUnit = 20.sp,
) {
    val palette = MiaoColors.current
    val blocks = remember(text) { parseAssistantMarkdown(text) }
    val mainColor = if (error) palette.danger else palette.text
    Column(modifier = modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    text = inlineMd(block.text, palette.primary, palette.text.copy(alpha = 0.06f)),
                    color = mainColor,
                    fontSize = when (block.level) {
                        1 -> (fontSize.value + 3.5f).sp
                        2 -> (fontSize.value + 2f).sp
                        else -> (fontSize.value + 1f).sp
                    },
                    lineHeight = (lineHeight.value + 4f).sp,
                    fontWeight = FontWeight.Bold,
                )
                is MdBlock.Paragraph -> Text(
                    text = inlineMd(block.text, palette.primary, palette.text.copy(alpha = 0.06f)),
                    color = mainColor,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                )
                is MdBlock.Bullet -> Row(modifier = Modifier.fillMaxWidth()) {
                    Text("•", color = palette.primary, fontSize = fontSize, lineHeight = lineHeight, modifier = Modifier.width(12.dp))
                    Text(
                        text = inlineMd(block.text, palette.primary, palette.text.copy(alpha = 0.06f)),
                        color = mainColor,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Numbered -> Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${block.marker}.",
                        color = palette.primary,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(20.dp),
                    )
                    Text(
                        text = inlineMd(block.text, palette.primary, palette.text.copy(alpha = 0.06f)),
                        color = mainColor,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Quote -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.primary.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = inlineMd(block.text, palette.primary, palette.text.copy(alpha = 0.06f)),
                        color = palette.textSub,
                        fontSize = (fontSize.value - 1f).sp,
                        lineHeight = (lineHeight.value - 2f).sp,
                    )
                }
                is MdBlock.Code -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.text.copy(alpha = 0.055f), RoundedCornerShape(10.dp))
                        .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                        .padding(vertical = 7.dp),
                ) {
                    if (block.lang.isNotBlank()) {
                        Text(
                            text = block.lang.lowercase(),
                            color = palette.textFaint,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 0.dp),
                        )
                        Spacer(Modifier.padding(top = 3.dp))
                    }
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                        Text(
                            text = block.text,
                            color = mainColor,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                is MdBlock.TableRow -> if (!block.divider) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    block.cells.forEachIndexed { i, cell ->
                        Text(
                            text = inlineMd(cell, palette.primary, palette.text.copy(alpha = 0.06f)),
                            color = if (i == 0) mainColor else palette.textSub,
                            fontSize = (fontSize.value - 1.5f).sp,
                            lineHeight = (lineHeight.value - 4f).sp,
                            fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f).padding(end = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
