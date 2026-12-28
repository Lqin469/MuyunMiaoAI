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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.muyun.miao.core.ui.pressable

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
    // v0.3.09：行内代码改为明显的主题色药丸底 + 主色等宽字，和普通思考/正文一眼区分
    val annotated = remember(text, baseSizeSp, palette.primary, palette.primaryDeep) {
        inlineMd(text, baseSizeSp, palette.primaryDeep, palette.primary.copy(alpha = 0.12f))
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
 * AI 回复正文的轻量 Markdown 排版（v0.1.29 紧凑字号，v0.1.54 代码默认折叠）：
 * 正文 14sp / 行高 1.5（21sp），标题 h1 17sp、h2 15.5sp、h3 14.5sp，
 * 代码/行内代码为正文的 0.875 倍（12.25sp）；块间距收紧到 4dp。
 * 所有围栏代码块默认完全收起（只显示「语言 · N 行 · M 字 · 查看代码」），点击后才展开源码，
 * 对话区不展示 AI 生成的整段代码（参考 Aiqyll 折叠代码的展示方式）。
 */
@Composable
fun AssistantMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    secondary: Boolean = false,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 21.sp,
) {
    val palette = MiaoColors.current
    val blocks = remember(text) { parseAssistantMarkdown(text) }
    val mainColor = when {
        error -> palette.danger
        secondary -> palette.textSub
        else -> palette.text
    }
    val baseSp = fontSize.value
    val codeSize = (baseSp * 0.875f).sp
    val codeLineHeight = (baseSp * 0.875f * 1.5f).sp
    val tableSizeSp = (baseSp - 1f).coerceAtLeast(10f)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val sizeSp = when (block.level) {
                        1 -> baseSp + 3f
                        2 -> baseSp + 1.5f
                        else -> baseSp + 0.5f
                    }
                    val heightSp = sizeSp * if (block.level <= 2) 1.35f else 1.4f
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = sizeSp,
                        fontSize = sizeSp.sp,
                        lineHeight = heightSp.sp,
                        color = mainColor,
                        // v0.1.65：标题（如「结论」「任务完成」）统一粗体；非错误态使用正文黑色
                        fontWeight = FontWeight.Bold,
                    )
                }
                is MdBlock.Paragraph -> {
                    // v0.1.65：短状态行「结论」「任务完成」「总结」等用粗黑字体，仅报错态显示红色
                    val trimmed = block.text.trim()
                    val statusLine = trimmed.isNotEmpty() && trimmed.length <= 30 && listOf(
                        "结论", "任务完成", "全部完成", "已完成", "总结", "分析结论", "完成情况", "交付结果", "处理结果", "最终结果",
                    ).any { trimmed.startsWith(it) }
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = if (statusLine) baseSp + 1f else baseSp,
                        fontSize = if (statusLine) (baseSp + 1f).sp else fontSize,
                        lineHeight = if (statusLine) ((baseSp + 1f) * 1.45f).sp else lineHeight,
                        color = mainColor,
                        fontWeight = if (statusLine) FontWeight.Bold else null,
                    )
                }
                is MdBlock.Bullet -> Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "•",
                        color = palette.textSub,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        modifier = Modifier.width(14.dp),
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
                        modifier = Modifier.width(22.dp),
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
                        .background(palette.primary.copy(alpha = 0.05f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                ) {
                    MdInlineText(
                        text = block.text,
                        baseSizeSp = baseSp,
                        fontSize = (baseSp - 0.5f).sp,
                        lineHeight = (baseSp * 1.45f).sp,
                        color = palette.textSub,
                    )
                }
                is MdBlock.Code -> {
                    // v0.3.09：代码块重设计为「深色代码卡片」—— 与浅色思考面板 / 正文形成强烈视觉区分：
                    // 深色底 + 等宽字体 + 头部 `</>` 代码徽标与语言/行数统计 + 左侧主题色代码条；展开后浅色等宽文字。
                    val lines = remember(block.text) { block.text.split('\n') }
                    var expanded by remember(block.text) { mutableStateOf(false) }
                    val langLabel = block.lang.lowercase().ifBlank { "text" }
                    val codeBg = Color(0xFF141B26)
                    val codeHeaderBg = Color(0xFF1D2636)
                    val codeText = Color(0xFFE8EEF9)
                    val codeMuted = Color(0xFF9AA8BE)
                    val codeAccent = Color(0xFF9CC0FF)
                    val codeShape = RoundedCornerShape(10.dp)
                    val codeFont = (baseSp * 0.9f).coerceAtLeast(10.5f).sp
                    val codeLine = (baseSp * 0.9f * 1.55f).coerceAtLeast(16f).sp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(codeShape)
                            .background(codeBg)
                            .border(1.dp, Color(0x40303D55), codeShape),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(codeHeaderBg)
                                .pressable(
                                    onClick = { expanded = !expanded },
                                    shape = codeShape,
                                    scaleDown = 0.99f,
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 代码徽标（一眼识别「这是代码，不是思考内容」）
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF2A3B57))
                                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
                            ) {
                                Text(
                                    text = "</>",
                                    color = codeAccent,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "代码 · $langLabel · ${lines.size} 行 · ${block.text.length} 字",
                                color = codeMuted,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (expanded) "收起" else "查看代码",
                                color = codeAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                        if (expanded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                            ) {
                                // 左侧代码强调条（与代码正文等高）
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight()
                                        .background(codeAccent.copy(alpha = 0.65f)),
                                )
                                Box(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = block.text,
                                        color = codeText,
                                        fontSize = codeFont,
                                        lineHeight = codeLine,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
                is MdBlock.TableRow -> if (!block.divider) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    block.cells.forEachIndexed { i, cell ->
                        MdInlineText(
                            text = cell,
                            baseSizeSp = tableSizeSp,
                            fontSize = tableSizeSp.sp,
                            lineHeight = (tableSizeSp * 1.45f).sp,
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
