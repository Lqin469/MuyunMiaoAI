package com.muyun.miao.ui

import com.muyun.miao.ui.common.AppBackHandler

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.NoteTags
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.SubHeader

@Composable
fun EditorScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    noteId: Long?,
    onBack: () -> Unit,
    knowledge: Boolean = false,
) {
    val palette = MiaoColors.current
    val source = if (knowledge) state.knowledge else state.notes
    val itemLabel = if (knowledge) "知识" else "笔记"
    val existing = remember(noteId, source) { source.firstOrNull { it.id == noteId } }
    var title by remember(noteId) { mutableStateOf(existing?.title.orEmpty()) }
    var body by remember(noteId) { mutableStateOf(existing?.body.orEmpty()) }
    var tag by remember(noteId) { mutableStateOf(existing?.tag ?: NoteTags.first()) }
    var pinned by remember(noteId) { mutableStateOf(existing?.pinned ?: false) }

    fun saveAndBack() {
        if (title.isNotBlank() || body.isNotBlank()) {
            if (knowledge) {
                vm.saveKnowledge(noteId, title, body, tag, pinned)
            } else {
                vm.saveNote(noteId, title, body, tag, pinned)
            }
        }
        onBack()
    }
    // v0.3.14：键盘打开时返回键只收键盘（AppBackHandler 自动禁用）；键盘关闭后返回先保存当前编辑内容再退出
    AppBackHandler { saveAndBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        SubHeader(
            title = if (noteId == null) "新建$itemLabel" else "编辑$itemLabel",
            onBack = { saveAndBack() },
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (noteId != null) {
                        GlassIconButton(
                            icon = Icons.Rounded.Delete,
                            contentDescription = "删除$itemLabel",
                            onClick = {
                                if (knowledge) vm.deleteKnowledge(noteId) else vm.deleteNote(noteId)
                                onBack()
                            },
                            tint = palette.danger,
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Rounded.Check,
                        contentDescription = "保存$itemLabel",
                        onClick = { saveAndBack() },
                        tint = palette.primary,
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MiaoInput(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "标题",
                minHeight = 58.dp,
                shape = RoundedCornerShape(22.dp),
                textStyle = TextStyle(
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.text,
                ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteTags.forEach { item ->
                    PillChip(text = item, selected = tag == item, onClick = { tag = item })
                }
                PillChip(text = "置顶", selected = pinned, onClick = { pinned = !pinned })
            }
            MiaoInput(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = if (knowledge) "记录知识内容（保存后 AI 对话会直接参考，置顶与相关条目优先）…" else "开始记录…",
                singleLine = false,
                minHeight = 300.dp,
                shape = RoundedCornerShape(24.dp),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 24.sp, color = palette.text),
            )
            if (existing != null) {
                Text(
                    text = "最后编辑 · ${formatDate(existing.updatedAt)}",
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            PrimaryButton(
                text = if (noteId == null) "保存$itemLabel" else "保存修改",
                icon = if (pinned) Icons.Rounded.Star else Icons.Rounded.Check,
                onClick = { saveAndBack() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
