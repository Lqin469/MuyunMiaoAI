// 技能（Skills）：参考 Aiqyll 技能体系（name / description / instructions + 启用开关）。
// 列表页管理内置与自定义技能；编辑页新建/修改技能名称、描述与指令正文；启用后注入对话系统提示。
package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.SkillItem
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

/** 技能列表页。 */
@Composable
fun SettingsSkillsScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val palette = MiaoColors.current
    val enabledCount = state.skills.count { it.enabled }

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
                Text(text = "技能", color = palette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "已启用 $enabledCount / ${state.skills.size} · 启用后注入对话提示词",
                    color = palette.textSub,
                    fontSize = 12.sp,
                )
            }
            GlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "新建技能",
                onClick = onAdd,
            )
        }
        Spacer(Modifier.height(16.dp))

        if (state.skills.isEmpty()) {
            EmptyHint(
                icon = MiaoIcons.Spark,
                title = "还没有技能",
                description = "点右上角 ＋ 新建一个技能，或恢复内置技能",
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.skills.forEach { skill ->
                    SkillCard(
                        skill = skill,
                        onOpen = { onEdit(skill.id) },
                        onToggle = { vm.toggleSkill(skill.id, it) },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "恢复内置技能（保留自定义技能）",
            color = palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .pressable(onClick = { vm.restoreBuiltinSkills() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.97f)
                .padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SkillCard(
    skill: SkillItem,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onOpen, shape = shape, scaleDown = 0.98f),
        shape = shape,
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    if (skill.builtin) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.primary.copy(alpha = 0.10f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(text = "内置", color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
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
            Spacer(Modifier.width(8.dp))
            MiaoSwitch(checked = skill.enabled, onCheckedChange = onToggle)
        }
    }
}

/** 技能编辑页（新建 / 编辑 / 删除）。 */
@Composable
fun SettingsSkillEditScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    skillId: Long?,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val existing = skillId?.let { id -> state.skills.firstOrNull { it.id == id } }
    var name by remember(skillId) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(skillId) { mutableStateOf(existing?.description.orEmpty()) }
    var instructions by remember(skillId) { mutableStateOf(existing?.instructions.orEmpty()) }
    var enabled by remember(skillId) { mutableStateOf(existing?.enabled ?: true) }
    var confirmDelete by remember { mutableStateOf(false) }

    SettingsPage(
        title = if (existing == null) "新建技能" else "编辑技能",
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
                placeholder = "何时使用这个技能（一句话）",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("指令正文", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${instructions.length}/8000", color = palette.textFaint, fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = instructions,
                onValueChange = { if (it.length <= 8000) instructions = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "告诉 AI 匹配该技能时应如何回答、遵循哪些步骤或格式",
                singleLine = false,
                minHeight = 150.dp,
                shape = RoundedCornerShape(14.dp),
            )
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
                    Text("启用技能", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
                    ),
                )
                if (ok) onBack()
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
                Text(text = "删除技能", color = palette.danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除技能", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除技能「${existing.name}」吗？",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSkill(existing.id)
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
