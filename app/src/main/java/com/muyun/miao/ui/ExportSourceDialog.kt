package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.dev.DevProject
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 导出项目源码弹窗（v0.1.22）：列出 Mychangwu 中的开发项目，自定义选择导出某一个项目或全部项目。
 * 导出为 zip 到 Mychangwu/导出/。
 */
@Composable
fun ExportSourceDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onExport: (String?) -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    var projects by remember { mutableStateOf<List<DevProject>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            loading = true
            projects = withContext(Dispatchers.IO) {
                runCatching {
                    val (root, _) = DevWorkspace.resolveRoot(context)
                    DevWorkspace.listProjects(root)
                }.getOrDefault(emptyList())
            }
            loading = false
        }
    }

    if (!show) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("导出项目源码", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "选择要导出的项目（打包为 zip 到 Mychangwu/导出/，不含 环境/ 与 导出/）：",
                    color = palette.textSub,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 330.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (loading) {
                        Text("正在扫描项目…", color = palette.textFaint, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                    } else if (projects.isEmpty()) {
                        Text(
                            "Mychangwu 里还没有识别到项目目录。可先让 AI 用项目名开发，或选择下方「导出全部项目源码」。",
                            color = palette.textFaint,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    } else {
                        projects.forEach { project ->
                            ExportChoiceRow(
                                title = project.name,
                                subtitle = "${project.relPaths.joinToString(" · ")} · ${DevWorkspace.sizeLabel(project.sizeBytes)}",
                                primary = true,
                                onClick = {
                                    onExport(project.name)
                                    onDismiss()
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    ExportChoiceRow(
                        title = "导出全部项目源码",
                        subtitle = "打包 应用 / 代码 / 文档 / 图片 / 数据 / 其他 下的全部文件（${projects.size} 个项目）",
                        primary = false,
                        onClick = {
                            onExport(null)
                            onDismiss()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.textSub)
            }
        },
    )
}

@Composable
private fun ExportChoiceRow(
    title: String,
    subtitle: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.985f)
            .background(
                if (primary) palette.primary.copy(alpha = 0.06f) else palette.text.copy(alpha = 0.03f),
                shape,
            )
            .border(1.dp, if (primary) palette.primary.copy(alpha = 0.18f) else palette.hairline, shape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(palette.primary.copy(alpha = 0.11f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (primary) MiaoIcons.Folder else MiaoIcons.FileDoc,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text("导出", color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
