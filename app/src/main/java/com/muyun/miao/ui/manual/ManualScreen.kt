package com.muyun.miao.ui.manual

import com.muyun.miao.ui.common.AppBackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.nav.Screen
import com.muyun.miao.ui.manual.tourAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 内置使用手册（v0.1.35，参考 Aiqyll 手册结构）：
 * 离线读取 assets/docs/guide 下的 Markdown，支持分组目录、关键词搜索与正文阅读；
 * 每个功能介绍关联对应功能页面：目录行带圈形「进入功能」、正文底部带圈形「打开该功能页面」与相关章节，
 * 点击直接跳转到对应功能页面（目录 ↔ 正文由页面内部状态切换，返回键先回目录、再退出）。
 */
@Composable
fun ManualScreen(
    onBack: () -> Unit,
    onNavigate: (Screen) -> Unit = {},
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    var selectedSlug by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = selectedSlug?.let { ManualCatalog.entry(it) }

    AppBackHandler(enabled = selectedSlug != null) { selectedSlug = null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().tourAnchor("manual.header"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = { if (selected != null) selectedSlug = null else onBack() },
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selected?.title ?: "使用手册",
                    color = palette.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (selected != null) "离线手册 · 正文底部可直达功能页 · 左上角返回目录" else "离线可用 · 共 ${ManualCatalog.all.size} 篇 · 搜索或点圈形「进入功能」直达",
                    color = palette.textFaint,
                    fontSize = 11.5.sp,
                )
            }
            // v0.1.72：功能教学引导入口（聚光灯 + 操作封锁 + 跳过）
            Spacer(Modifier.width(8.dp))
            val tourShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .pressable(onClick = { SpotlightTour.start() }, shape = tourShape, scaleDown = 0.94f)
                    .clip(tourShape)
                    .background(palette.primary.copy(alpha = 0.12f))
                    .border(1.dp, palette.primary.copy(alpha = 0.28f), tourShape)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "功能引导",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        if (selected != null) {
            ManualReader(
                entry = selected,
                onOpenEntry = { selectedSlug = it.slug },
                onNavigate = onNavigate,
            )
        } else {
            ManualIndex(
                query = query,
                onQueryChange = { if (it.length <= 40) query = it },
                onOpen = { selectedSlug = it.slug },
                onNavigate = onNavigate,
            )
        }
    }
}

@Composable
private fun ManualIndex(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpen: (ManualEntry) -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val trimmed = query.trim()
    val results = remember(trimmed) { ManualCatalog.search(trimmed) }

    // v0.1.72：功能教学引导卡片（每个功能逐步聚光灯高亮 + 操作封锁 + 右上角跳过）
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "功能介绍 · 聚光灯教学引导",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "共 ${SpotlightTour.steps.size} 步，每步单独对准一个真实功能位置：顶部菜单、常规/AI、云端/本地、抽屉、输入框、默认/计划/危险模式、状态条、余额、工作台与底部功能栏（使用手册 / 扫描文件 / 产物 / 设置）、扫描文件、环境、权限、统计、存储、备份等；引导期间锁定其他操作，右上角可随时跳过。",
                    color = palette.textFaint,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            PillChip(
                text = "开始引导",
                selected = true,
                onClick = { SpotlightTour.start() },
            )
        }
    }
    Spacer(Modifier.height(12.dp))

    MiaoInput(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = "搜索手册",
        singleLine = true,
        minHeight = 44.dp,
        shape = RoundedCornerShape(999.dp),
        containerColor = palette.surface.copy(alpha = 0.78f),
        leading = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(18.dp),
            )
        },
        trailing = if (query.isNotEmpty()) {
            {
                Text(
                    text = "清空",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .pressable(onClick = { onQueryChange("") }, shape = RoundedCornerShape(8.dp), scaleDown = 0.92f)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        } else null,
    )
    Spacer(Modifier.height(10.dp))

    if (trimmed.isNotBlank()) {
        if (results.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("没有找到匹配「$trimmed」的手册条目", color = palette.textSub, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text("试试：思考、交付文件、内置环境、悬浮球、防烧屏、导出源码", color = palette.textFaint, fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = "搜索结果 · ${results.size} 篇",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
                    )
                }
                items(results, key = { it.slug }) { entry ->
                    ManualRow(
                        entry = entry,
                        onClick = { onOpen(entry) },
                        onJumpFeature = manualTargetOf(entry.slug)?.let { target -> { onNavigate(target.screen) } },
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ManualCatalog.groups.forEach { group ->
            item(key = "header_${group.title}") {
                Text(
                    text = group.title,
                    color = palette.textSub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                )
            }
            items(group.entries, key = { it.slug }) { entry ->
                ManualRow(
                    entry = entry,
                    onClick = { onOpen(entry) },
                    onJumpFeature = manualTargetOf(entry.slug)?.let { target -> { onNavigate(target.screen) } },
                )
            }
        }
        item(key = "footer") {
            Text(
                text = "手册离线保存在应用内，不联网、不跳浏览器；随版本更新。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp),
            )
        }
    }
}

@Composable
private fun ManualRow(
    entry: ManualEntry,
    onClick: () -> Unit,
    onJumpFeature: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.985f)
            .background(palette.surface.copy(alpha = 0.74f), shape)
            .border(1.dp, palette.hairline, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(palette.primary.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiaoIcons.FileDoc,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.keywords.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.keywords.replace(" ", " · "),
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onJumpFeature != null) {
            Spacer(Modifier.width(6.dp))
            CircledActionChip(
                text = "进入功能",
                onClick = onJumpFeature,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ManualReader(
    entry: ManualEntry,
    onOpenEntry: (ManualEntry) -> Unit,
    onNavigate: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val doc by produceState<Result<String>?>(null, entry.slug) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(entry.assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        }
    }
    val current = doc
    when {
        current == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = palette.primary)
        }
        current.isFailure -> GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 2.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text("手册内容加载失败：${current.exceptionOrNull()?.message ?: "未知错误"}", color = palette.textSub, fontSize = 13.sp)
        }
        else -> {
            val body = current.getOrThrow()
            val blocks = remember(body) { parseManualBlocks(body) }
            val target = manualTargetOf(entry.slug)
            val related = remember(entry.slug) {
                ManualCatalog.groups
                    .firstOrNull { group -> group.entries.any { it.slug == entry.slug } }
                    ?.entries
                    ?.filter { it.slug != entry.slug }
                    ?.take(4)
                    .orEmpty()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                blocks.forEach { block -> ManualBlockView(block) }
                if (target != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "功能入口",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                    CircledActionButton(
                        text = "打开「${target.label}」页面",
                        onClick = { onNavigate(target.screen) },
                    )
                    Text(
                        text = "点击后直接跳转到该功能介绍对应的功能页面，可立即使用或配置。",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
                if (related.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "相关章节",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                    related.forEach { item ->
                        CircledActionButton(
                            text = item.title,
                            onClick = { onOpenEntry(item) },
                        )
                    }
                }
            }
        }
    }
}

/** 手册条目的功能页映射：点击手册中的功能介绍可直接跳转到对应功能页面（参考 Aiqyll 相关章节跳转）。 */
private data class ManualTarget(val screen: Screen, val label: String)

private fun manualTargetOf(slug: String): ManualTarget? = when (slug) {
    "quick-start", "chat", "thinking-delivery" -> ManualTarget(Screen.Chat, "聊天")
    "overview", "export-source", "extension" -> ManualTarget(Screen.AllFeatures, "更多功能")
    "dev-sandbox" -> ManualTarget(Screen.Workspace, "开发沙盒")
    "builtin-env" -> ManualTarget(Screen.SettingsEnv, "内置环境")
    "reverse-control" -> ManualTarget(Screen.SettingsPhoneControl, "设备控制与权限")
    "overlay" -> ManualTarget(Screen.SettingsOverlay, "悬浮窗助手")
    "anti-burn-in" -> ManualTarget(Screen.SettingsAntiBurn, "防烧屏")
    "notifications" -> ManualTarget(Screen.SettingsNotifications, "通知与实时活动")
    "storage" -> ManualTarget(Screen.SettingsData, "存储空间")
    "faq" -> ManualTarget(Screen.Settings, "设置中心")
    else -> null
}

/** 圈形操作按钮（主操作）：胶囊描边 + 主色文字 + 箭头，点击直达功能页。 */
@Composable
private fun CircledActionButton(text: String, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.985f)
            .background(palette.primary.copy(alpha = 0.08f), shape)
            .border(1.2.dp, palette.primary.copy(alpha = 0.55f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiaoIcons.FileDoc,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(12.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            color = palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.primary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/** 圈形功能入口小胶囊（目录行内）：点击直接进入对应功能页面。 */
@Composable
private fun CircledActionChip(text: String, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.92f)
            .background(palette.primary.copy(alpha = 0.07f), shape)
            .border(1.dp, palette.primary.copy(alpha = 0.45f), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.primary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ---------------- 轻量 Markdown 渲染（标题 / 列表 / 引用 / 代码块 / 表格行 / 段落） ----------------

private sealed interface ManualBlock {
    data class Heading(val level: Int, val text: String) : ManualBlock
    data class Paragraph(val text: String) : ManualBlock
    data class Bullet(val text: String) : ManualBlock
    data class Numbered(val marker: String, val text: String) : ManualBlock
    data class Quote(val text: String) : ManualBlock
    data class Code(val text: String) : ManualBlock
    data class TableRow(val cells: List<String>, val header: Boolean, val divider: Boolean) : ManualBlock
}

private fun parseManualBlocks(raw: String): List<ManualBlock> {
    val out = mutableListOf<ManualBlock>()
    var inCode = false
    val codeBuf = StringBuilder()
    raw.replace("\r\n", "\n").split('\n').forEach { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                out += ManualBlock.Code(codeBuf.toString().trimEnd())
                codeBuf.setLength(0)
                inCode = false
            } else {
                inCode = true
            }
            return@forEach
        }
        if (inCode) {
            codeBuf.append(line).append('\n')
            return@forEach
        }
        when {
            trimmed.isEmpty() -> Unit
            trimmed.startsWith("### ") -> out += ManualBlock.Heading(3, trimmed.removePrefix("### ").trim())
            trimmed.startsWith("## ") -> out += ManualBlock.Heading(2, trimmed.removePrefix("## ").trim())
            trimmed.startsWith("# ") -> out += ManualBlock.Heading(1, trimmed.removePrefix("# ").trim())
            trimmed.startsWith("> ") -> out += ManualBlock.Quote(trimmed.removePrefix("> ").trim())
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> out += ManualBlock.Bullet(trimmed.drop(2).trim())
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val marker = trimmed.substringBefore(' ')
                val rest = trimmed.substringAfter(' ').trim()
                out += ManualBlock.Numbered(marker, rest)
            }
            trimmed.startsWith("|") && trimmed.endsWith("|") -> {
                val cells = trimmed.trim('|').split('|').map { it.trim() }
                val divider = cells.all { it.isNotEmpty() && it.all { ch -> ch == '-' || ch == ':' || ch == ' ' } }
                out += ManualBlock.TableRow(cells, header = false, divider = divider)
            }
            else -> out += ManualBlock.Paragraph(trimmed)
        }
    }
    if (inCode && codeBuf.isNotEmpty()) out += ManualBlock.Code(codeBuf.toString().trimEnd())
    return out
}

@Composable
private fun ManualBlockView(block: ManualBlock) {
    val palette = MiaoColors.current
    when (block) {
        is ManualBlock.Heading -> {
            val size = when (block.level) {
                1 -> 21.sp
                2 -> 16.sp
                else -> 14.sp
            }
            Text(
                text = inlineMarkdown(block.text, palette.primary, palette.textFaint),
                fontSize = size,
                fontWeight = FontWeight.Bold,
                lineHeight = (size.value + 7).sp,
                color = palette.text,
                modifier = Modifier.padding(top = if (block.level == 1) 4.dp else 8.dp),
            )
        }
        is ManualBlock.Paragraph -> Text(
            text = inlineMarkdown(block.text, palette.primary, palette.textFaint),
            color = palette.text,
            fontSize = 13.5.sp,
            lineHeight = 21.sp,
        )
        is ManualBlock.Bullet -> Row(modifier = Modifier.fillMaxWidth()) {
            Text("•", color = palette.primary, fontSize = 13.5.sp, lineHeight = 21.sp, modifier = Modifier.width(14.dp))
            Text(
                text = inlineMarkdown(block.text, palette.primary, palette.textFaint),
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.weight(1f),
            )
        }
        is ManualBlock.Numbered -> Row(modifier = Modifier.fillMaxWidth()) {
            Text("${block.marker}.", color = palette.primary, fontSize = 13.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(22.dp))
            Text(
                text = inlineMarkdown(block.text, palette.primary, palette.textFaint),
                color = palette.text,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.weight(1f),
            )
        }
        is ManualBlock.Quote -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.primary.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
            Text(
                text = inlineMarkdown(block.text, palette.primary, palette.textFaint),
                color = palette.textSub,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
            )
        }
        is ManualBlock.Code -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.text.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
                .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Text(
                text = block.text,
                color = palette.text,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        is ManualBlock.TableRow -> {
            if (block.divider) return
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                block.cells.forEachIndexed { i, cell ->
                    Text(
                        text = inlineMarkdown(cell, palette.primary, palette.textFaint),
                        color = if (i == 0) palette.text else palette.textSub,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                    )
                }
            }
        }
    }
}

/** 轻量行内样式：`代码` 与 **加粗**。 */
private fun inlineMarkdown(text: String, codeColor: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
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
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor, background = codeBg.copy(alpha = 0.10f))) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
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
