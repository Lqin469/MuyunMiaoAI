package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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

/**
 * 轻量行内 Markdown：**粗体**、`行内代码`、[链接文字](url) 只显示文字。
 * 行内代码按 dsh-Go 使用 0.875 倍字号（正文 16sp 时约 14sp）。
 */
private fun inlineMd(text: String, baseSizeSp: Float, codeColor: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
    val codeFontSize = (baseSizeSp * 0.875f).sp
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
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = codeFontSize,
                            color = codeColor,
                            background = codeBg,
                        ),
                    ) {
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
 * 行内文本（带 remember 缓存）：流式输出时已完成的块文本不变，
 * 可复用旧的 AnnotatedString 与布局，避免整段反复重排导致画面抽搐。
 */
@Composable
private fun MdInlineText(
    text: String,
    baseSizeSp: Float,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    val palette = MiaoColors.current
    val annotated = remember(text, baseSizeSp, palette.primary, palette.text) {
        inlineMd(text, baseSizeSp, palette.primary, palette.text.copy(alpha = 0.06f))
    }
    if (fontWeight != null) {
        Text(
            text = annotated,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            modifier = modifier,
        )
    } else {
        Text(
            text = annotated,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            modifier = modifier,
        )
    }
}

/**
 * AI 回复正文的轻量 Markdown 排版（v0.1.24）：
 * 字号与行高按 dsh-Go 同款：正文 16sp / 行高 1.65（26.4sp），
 * 标题 h1 20sp、h2 18sp、h3 16.5sp（行高 1.4），代码块/行内代码为正文的 0.875 倍（14sp）。
 */
@Composable
fun AssistantMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    fontSize: TextUnit = 16.sp,
    lineHeight: TextUnit = 26.4.sp,
) {
    val palette = MiaoColors.current
    val blocks = remember(text) { parseAssistantMarkdown(text) }
    val mainColor = if (error) palette.danger else palette.text
    val baseSp = fontSize.value
    val codeSize = (baseSp * 0.875f).sp
    val codeLineHeight = (baseSp * 0.875f * 1.55f).sp
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val sizeSp = when (block.level) {
                        1 -> 20f
                        2 -> 18f
                        else -> 16.5f
                    }
                    val heightSp = if (block.level <= 2) sizeSp * 1.4f else sizeSp * 1.45f
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = sizeSp,
                        fontSize = sizeSp.sp,
                        lineHeight = heightSp.sp,
                        color = mainColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                is MdBlock.Paragraph -> MdInlineText(
                    text = block.text,
                    baseSizeSp = baseSp,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    color = mainColor,
                )
                is MdBlock.Bullet -> Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "•",
                        color = palette.textSub,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        modifier = Modifier.width(16.dp),
                    )
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = baseSp,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = mainColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Numbered -> Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${block.marker}.",
                        color = palette.textSub,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(24.dp),
                    )
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = baseSp,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = mainColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.Quote -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.primary.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                ) {
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = baseSp,
                        fontSize = (baseSp - 0.5f).sp,
                        lineHeight = (lineHeight.value - 1f).sp,
                        color = palette.textSub,
                    )
                }
                is MdBlock.Code -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.text.copy(alpha = 0.055f), RoundedCornerShape(10.dp))
                        .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                        .padding(vertical = 8.dp),
                ) {
                    if (block.lang.isNotBlank()) {
                        Text(
                            text = block.lang.lowercase(),
                            color = palette.textFaint,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 0.dp),
                        )
                        Spacer(Modifier.padding(top = 4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = block.text,
                            color = mainColor,
                            fontSize = codeSize,
                            lineHeight = codeLineHeight,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                is MdBlock.TableRow -> if (!block.divider) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    block.cells.forEachIndexed { i, cell ->
                        MdInlineText(
                            text = cell,
                            baseSizeSp = 14.5f,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            color = if (i == 0) mainColor else palette.textSub,
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            fontWeight = if (i == 0) FontWeight.SemiBold else null,
                        )
                    }
                }
            }
        }
    }
}
