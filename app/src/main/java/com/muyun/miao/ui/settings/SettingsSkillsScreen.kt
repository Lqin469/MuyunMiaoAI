// 插件 / Skills 管理页（原名「插件」，现改名「插件/skills」）：
// - 顶部两个切换按钮：插件（新建/导入的插件）与 Skills（内置技能）；导入的 skills 不管包/文件夹里分多少，
//   都合并归类为同一个插件（插件就是插件）。
// - 添加插件改为从底部弹出覆盖层（参考 dsh-Go app_sheet：遮罩 + 拖动把手 + 顶部圆角底部弹层），
//   提供 新建空白插件 / 导入文件 / 导入 ZIP / 导入文件夹。
// - 列表页管理启停与进入编辑；启用后注入对话系统提示。
package com.muyun.miao.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.SkillItem
import com.muyun.miao.core.skill.SkillImport
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

/** 插件 / Skills 列表页（双切换 + 底部弹层添加 + 文件 / ZIP / 文件夹导入）。 */
@Composable
fun SettingsSkillsScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    var addOpen by remember { mutableStateOf(false) }
    // v0.1.36：当前分类记录在 ViewModel，进入详情页返回后仍停留在原分类（不会退回插件页）
    var tab by remember { mutableStateOf(vm.skillsTab) }
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    val plugins = state.skills.filter { it.kind != "skill" }
    val skills = state.skills.filter { it.kind == "skill" }
    val shown = if (tab == "skill") skills else plugins
    val enabledCount = state.skills.count { it.enabled }

    fun switchTab(next: String) {
        tab = next
        vm.skillsTab = next
        selecting = false
        selectedIds = emptySet()
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            SkillImport.fromFile(context, uri)
                .onSuccess { vm.importSkills(it) }
                .onFailure { vm.notify(it.message ?: "导入文件失败") }
        }
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            SkillImport.fromZip(context, uri)
                .onSuccess { vm.importSkills(it) }
                .onFailure { vm.notify(it.message ?: "导入 ZIP 失败") }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            SkillImport.fromFolder(context, uri)
                .onSuccess { vm.importSkills(it) }
                .onFailure { vm.notify(it.message ?: "导入文件夹失败") }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowLeft,
                    contentDescription = "返回",
                    onClick = onBack,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "插件/skills", color = palette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "已启用 $enabledCount / ${state.skills.size} · 插件 ${plugins.size} · 技能 ${skills.size}",
                        color = palette.textSub,
                        fontSize = 12.sp,
                    )
                }
                if (selecting) {
                    PillChip(
                        text = "取消选择",
                        selected = false,
                        onClick = { selecting = false; selectedIds = emptySet() },
                    )
                } else {
                    GlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = if (addOpen) "收起添加弹层" else "添加插件",
                        onClick = { addOpen = !addOpen },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // 两个切换按钮：插件 / Skills
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip(
                    text = "插件 ${plugins.size}",
                    selected = tab == "plugin",
                    onClick = { switchTab("plugin") },
                )
                PillChip(
                    text = "技能 ${skills.size}",
                    selected = tab == "skill",
                    onClick = { switchTab("skill") },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = when {
                        selecting -> "已选 ${selectedIds.size} 项"
                        tab == "skill" -> "内置 / 导入的技能 · 长按多选卸载"
                        else -> "手动创建的插件 · 长按多选卸载"
                    },
                    color = if (selecting) palette.primary else palette.textFaint,
                    fontSize = 11.sp,
                )
            }
            // v0.4.4：技能/插件调用审计（最近 3 次，来自本地审计文件）
            val recentAudits = remember(state.skills, tab) { vm.recentSkillAudits(3) }
            if (recentAudits.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "最近调用：" + recentAudits.joinToString(" · ") { e ->
                        "${e.skillName}（${if (e.ok) "完成" else "未完成"}）"
                    },
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))

            if (shown.isEmpty()) {
                if (tab == "skill") {
                    EmptyHint(
                        icon = MiaoIcons.Spark,
                        title = "还没有技能",
                        description = "点下方「恢复内置技能」可还原内置技能",
                    )
                } else {
                    EmptyHint(
                        icon = MiaoIcons.Spark,
                        title = "还没有插件",
                        description = "点右上角 ＋ 从底部弹出添加：新建空白 / 导入文件 / ZIP / 文件夹（多技能自动合并为一个插件）",
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.forEach { skill ->
                        val checked = skill.id in selectedIds
                        SkillCard(
                            skill = skill,
                            selected = checked,
                            selectionMode = selecting,
                            onOpen = { onEdit(skill.id) },
                            onToggle = { vm.toggleSkill(skill.id, it) },
                            onSelectClick = {
                                selectedIds = if (checked) selectedIds - skill.id else selectedIds + skill.id
                            },
                            onLongPress = {
                                selecting = true
                                selectedIds = selectedIds + skill.id
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "恢复内置技能（保留自定义插件）",
                color = palette.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .pressable(onClick = { vm.restoreBuiltinSkills() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.97f)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(if (selecting) 96.dp else 24.dp))
        }

        // 多选底部操作栏：长按进入多选后可一键卸载所选插件 / Skills
        if (selecting) {
            val allShownIds = shown.map { it.id }.toSet()
            val allChecked = allShownIds.isNotEmpty() && selectedIds.containsAll(allShownIds)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(18.dp),
                        clip = false,
                        ambientColor = palette.primary.copy(alpha = 0.22f),
                        spotColor = palette.primary.copy(alpha = 0.16f),
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface.copy(alpha = 0.98f))
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "已选 ${selectedIds.size} 项",
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                PillChip(
                    text = if (allChecked) "取消全选" else "全选",
                    selected = false,
                    onClick = {
                        selectedIds = if (allChecked) emptySet() else allShownIds
                    },
                )
                Box(
                    modifier = Modifier
                        .pressable(
                            onClick = { if (selectedIds.isNotEmpty()) confirmBatchDelete = true },
                            shape = RoundedCornerShape(999.dp),
                            scaleDown = 0.94f,
                        )
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selectedIds.isEmpty()) palette.text.copy(alpha = 0.08f) else palette.danger.copy(alpha = 0.14f))
                        .border(1.dp, if (selectedIds.isEmpty()) palette.hairline else palette.danger.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "卸载所选（${selectedIds.size}）",
                        color = if (selectedIds.isEmpty()) palette.textFaint else palette.danger,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // —— 添加插件：底部弹出覆盖下层窗口（参考 dsh-Go app_sheet） ——
        AnimatedVisibility(
            visible = addOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { addOpen = false },
            )
        }
        AnimatedVisibility(
            visible = addOpen,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Emphasized)) { it } +
                fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = slideOutVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it } +
                fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            PluginAddBottomSheet(
                onNew = {
                    addOpen = false
                    onAdd()
                },
                onFile = {
                    addOpen = false
                    runCatching { filePicker.launch(arrayOf("*/*")) }
                        .onFailure { vm.notify("无法打开文件选择器") }
                },
                onZip = {
                    addOpen = false
                    runCatching { zipPicker.launch(arrayOf("*/*")) }
                        .onFailure { vm.notify("无法打开文件选择器") }
                },
                onFolder = {
                    addOpen = false
                    runCatching { folderPicker.launch(null) }
                        .onFailure { vm.notify("无法打开文件夹选择器") }
                },
            )
        }
    }

    if (confirmBatchDelete) {
        AlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("卸载所选", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定卸载选中的 ${selectedIds.size} 项${if (tab == "skill") "技能" else "插件"} 吗？卸载后不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSkills(selectedIds)
                    selectedIds = emptySet()
                    selecting = false
                    confirmBatchDelete = false
                }) {
                    Text("卸载", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatchDelete = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

/** 添加插件底部弹层：拖动把手 + 四种添加方式（覆盖在下层页面之上）。 */
@Composable
private fun PluginAddBottomSheet(
    onNew: () -> Unit,
    onFile: () -> Unit,
    onZip: () -> Unit,
    onFolder: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.24f),
                spotColor = palette.primary.copy(alpha = 0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 18.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(14.dp))
        Text(text = "添加插件", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "插件与技能分开归类：新建插件进「插件」，导入的技能合并归为同一个进「技能」",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        PluginAddRow(
            icon = MiaoIcons.Spark,
            title = "新建空白插件",
            desc = "手动填写名称、适用场景与指令正文",
            onClick = onNew,
        )
        PluginAddRow(
            icon = MiaoIcons.Copy,
            title = "导入文件",
            desc = "选择 .md / .txt 插件文件（也支持直接选 .zip）",
            onClick = onFile,
        )
        PluginAddRow(
            icon = MiaoIcons.Layers,
            title = "导入 ZIP",
            desc = "解压读取 SKILL.md / CLAUDE.md / Markdown，合并为一个技能",
            onClick = onZip,
        )
        PluginAddRow(
            icon = MiaoIcons.Folder,
            title = "导入文件夹",
            desc = "读取所选目录及下一层子目录的 SKILL.md / CLAUDE.md，合并为一个技能",
            onClick = onFolder,
        )
    }
}

@Composable
private fun PluginAddRow(
    icon: ImageVector,
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(14.dp), scaleDown = 0.98f)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(palette.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SkillCard(
    skill: SkillItem,
    selected: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSelectClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (selectionMode) onSelectClick() else onOpen() },
                onLongClick = onLongPress,
            ),
        shape = shape,
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (selected) palette.primary else Color.Transparent)
                        .border(1.5.dp, if (selected) palette.primary else palette.textFaint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(9.dp))
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = if (skill.enabled) palette.primary else palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = skill.name,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (skill.kind == "skill") "技能" else "插件",
                            color = palette.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (skill.description.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = skill.description,
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!selectionMode) {
                Spacer(Modifier.width(8.dp))
                MiaoSwitch(checked = skill.enabled, onCheckedChange = onToggle)
            }
        }
    }
}

/** 插件编辑页（新建 / 编辑 / 删除）；保留原分类 kind（插件 / Skills）。 */
@Composable
fun SettingsSkillEditScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    skillId: Long?,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val existing = skillId?.let { id -> state.skills.firstOrNull { it.id == id } }
    val isSkill = existing?.kind == "skill"
    val itemLabel = if (isSkill) "技能" else "插件"
    // v0.3.14：编辑草稿（内存保留）：返回/关闭键盘后再次进入编辑页可继续编辑，不丢失未保存输入
    val draftKey = "skill:${skillId ?: 0L}"
    val draft = remember(skillId) { vm.formDraft(draftKey) }
    var name by remember(skillId) { mutableStateOf(draft?.get("name") ?: existing?.name.orEmpty()) }
    var description by remember(skillId) { mutableStateOf(draft?.get("description") ?: existing?.description.orEmpty()) }
    var instructions by remember(skillId) { mutableStateOf(draft?.get("instructions") ?: existing?.instructions.orEmpty()) }
    var enabled by remember(skillId) { mutableStateOf(draft?.get("enabled")?.toBooleanStrictOrNull() ?: (existing?.enabled ?: true)) }
    var contentExpanded by remember(skillId) { mutableStateOf(draft?.get("expanded")?.toBooleanStrictOrNull() ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(name, description, instructions, enabled, contentExpanded) {
        vm.saveFormDraft(
            draftKey,
            mapOf(
                "name" to name,
                "description" to description,
                "instructions" to instructions,
                "enabled" to enabled.toString(),
                "expanded" to contentExpanded.toString(),
            ),
        )
    }

    SettingsPage(
        title = if (existing == null) "新建插件" else "编辑$itemLabel",
        subtitle = if (existing == null) "填写名称、适用场景与指令正文" else "修改后保存立即生效",
        onBack = onBack,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text("名称", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = name,
                onValueChange = { if (it.length <= 24) name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：会议纪要",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("适用场景", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = description,
                onValueChange = { if (it.length <= 120) description = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "何时使用这个$itemLabel（一句话）",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("指令正文", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${instructions.length}/8000", color = palette.textFaint, fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                PillChip(
                    text = if (contentExpanded) "收起" else "展开",
                    selected = contentExpanded,
                    onClick = { contentExpanded = !contentExpanded },
                )
            }
            Spacer(Modifier.height(6.dp))
            if (contentExpanded) {
                MiaoInput(
                    value = instructions,
                    onValueChange = { if (it.length <= 8000) instructions = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "告诉 AI 匹配该${itemLabel}时应如何回答、遵循哪些步骤或格式",
                    singleLine = false,
                    minHeight = 150.dp,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "点击右上角「收起」可折叠正文；返回后仍停留在进入前的列表分类。",
                    color = palette.textFaint,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            } else {
                val previewShape = RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = { contentExpanded = true }, shape = previewShape, scaleDown = 0.99f)
                        .clip(previewShape)
                        .background(palette.surface.copy(alpha = 0.62f))
                        .border(1.dp, palette.hairline, previewShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = instructions.trim().ifBlank { "（暂无内容，点击展开编辑）" },
                        color = if (instructions.isBlank()) palette.textFaint else palette.textSub,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (instructions.length > 60) "已折叠 · 共 ${instructions.length} 字 · 点击展开编辑"
                        else "点击展开编辑",
                        color = palette.primary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            elevation = 2.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用$itemLabel", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("启用后注入对话系统提示", color = palette.textFaint, fontSize = 11.sp)
                }
                MiaoSwitch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "保存",
            onClick = {
                val ok = vm.saveSkill(
                    SkillItem(
                        id = existing?.id ?: 0L,
                        name = name,
                        description = description,
                        instructions = instructions,
                        enabled = enabled,
                        builtin = existing?.builtin ?: false,
                        kind = existing?.kind ?: "plugin",
                    ),
                )
                if (ok) {
                    vm.clearFormDraft(draftKey)
                    onBack()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && instructions.isNotBlank(),
        )
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "删除$itemLabel", color = palette.danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除$itemLabel", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除$itemLabel「${existing.name}」吗？",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSkill(existing.id)
                    vm.clearFormDraft(draftKey)
                    confirmDelete = false
                    onBack()
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}
