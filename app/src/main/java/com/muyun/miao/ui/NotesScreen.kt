package com.muyun.miao.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.NoteTags
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.pressable

@Composable
fun NotesScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpenNote: (Long?) -> Unit,
) {
    val palette = MiaoColors.current
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("全部") }

    val filtered = state.notes.filter { note ->
        val tagOk = selectedTag == "全部" || note.tag == selectedTag
        val queryOk = query.isBlank() ||
            note.title.contains(query.trim(), ignoreCase = true) ||
            note.body.contains(query.trim(), ignoreCase = true)
        tagOk && queryOk
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "知识库",
            subtitle = "共 ${state.notes.size} 条 · 置顶优先",
            onBack = onBack,
            trailing = {
                GradientRoundButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "新建知识",
                    onClick = { onOpenNote(null) },
                )
            },
        )
        Spacer(Modifier.height(14.dp))
        MiaoInput(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索知识库标题或正文…",
            minHeight = 48.dp,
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
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空搜索",
                        tint = palette.textFaint,
                        modifier = Modifier
                            .size(24.dp)
                            .pressable(onClick = { query = "" }, shape = androidx.compose.foundation.shape.CircleShape)
                            .padding(3.dp),
                    )
                }
            } else null,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillChip(text = "全部", selected = selectedTag == "全部", onClick = { selectedTag = "全部" })
            NoteTags.forEach { tag ->
                PillChip(text = tag, selected = selectedTag == tag, onClick = { selectedTag = tag })
            }
        }
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                EmptyHint(
                    icon = if (state.notes.isEmpty()) Icons.Rounded.Add else Icons.Rounded.Search,
                    title = if (state.notes.isEmpty()) "知识库还没有内容" else "没有匹配的知识",
                    description = if (state.notes.isEmpty()) "点右上角 + 记录第一条知识，或回常规页快速记录" else "换个关键词或标签试试",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        onClick = { onOpenNote(note.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}
