package com.muyun.miao.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.data.BackupFile
import com.muyun.miao.core.data.BackupManager
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 备份与恢复（v0.1.70）：
 * - 一键备份 DataStore（对话/知识库/笔记/待办/设置/记忆等）+ SharedPreferences 到 Mychangwu/备份 目录下的 zip 文件；
 * - 支持恢复、删除、从其他应用的 zip 导入后恢复；恢复完成自动重启应用生效。
 */
@Composable
fun SettingsBackupScreen(onBack: () -> Unit) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backups by remember { mutableStateOf<List<BackupFile>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<BackupFile?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupFile?>(null) }
    var refresh by remember { mutableStateOf(0) }
    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }

    LaunchedEffect(refresh) {
        backups = withContext(Dispatchers.IO) { runCatching { BackupManager.list(context) }.getOrDefault(emptyList()) }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && !busy) {
            busy = true
            status = "正在导入备份文件…"
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    BackupManager.importFromUri(context, uri).getOrNull()
                }
                busy = false
                if (imported != null) {
                    status = "已导入 ${imported.name}，可在下方列表选择恢复"
                    Toast.makeText(context, "已导入备份文件", Toast.LENGTH_SHORT).show()
                    refresh++
                } else {
                    status = "导入失败：所选文件无法读取或为空"
                }
            }
        }
    }

    SettingsPage(
        title = "备份与恢复",
        subtitle = "本地备份对话、知识库、设置与记忆",
        onBack = onBack,
        tourAnchor = "settings.backup",
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text("本地备份", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "备份包含：对话记录、笔记、知识库、待办、供应商与模型配置、技能/MCP、用户记忆、酒馆角色卡、界面主题与云控本地统计。\n不包含：开发环境与 rootfs、本地模型文件、附件图片、Mychangwu 产物。备份含 API Key，请妥善保管。",
                color = palette.textFaint,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillChip(
                    text = if (busy) "处理中…" else "立即备份",
                    selected = true,
                    onClick = {
                        if (busy) return@PillChip
                        busy = true
                        status = "正在创建备份…"
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { BackupManager.create(context) }
                            busy = false
                            result.onSuccess { bf ->
                                status = "备份完成：${bf.name}（${DevWorkspace.sizeLabel(bf.size)}）"
                                Toast.makeText(context, "备份已完成", Toast.LENGTH_SHORT).show()
                                refresh++
                            }.onFailure { e ->
                                status = "备份失败：${e.message ?: "写入失败"}"
                                Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
                PillChip(
                    text = "从文件导入",
                    selected = false,
                    onClick = {
                        if (!busy) {
                            val launched = runCatching { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                            if (launched.isFailure) {
                                Toast.makeText(context, "无法打开文件选择器", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(status, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "备份目录：${runCatching { BackupManager.backupDir(context).absolutePath }.getOrDefault("Mychangwu/备份")}",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        SettingsGroupLabel("已有备份（${backups.size}）")
        if (backups.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                elevation = 2.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text("还没有备份文件，点击上方「立即备份」创建第一份备份。", color = palette.textSub, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = 5.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                backups.forEachIndexed { index, bf ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(
                            text = bf.name,
                            color = palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${timeFmt.format(Date(bf.modifiedAt))} · ${DevWorkspace.sizeLabel(bf.size)}",
                            color = palette.textFaint,
                            fontSize = 11.sp,
                        )
                        Spacer(Modifier.height(7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillChip(text = "恢复", selected = true, onClick = { if (!busy) pendingRestore = bf })
                            PillChip(text = "删除", selected = false, onClick = { if (!busy) pendingDelete = bf })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "恢复会覆盖当前全部应用数据（对话、知识库、设置等）并自动重启应用；建议先在当前设备创建一份备份再恢复。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }

    pendingRestore?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("恢复备份", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定用「${target.name}」覆盖当前全部应用数据吗？\n\n恢复后应用会自动重启；若备份包含旧版本配置，部分新功能将使用默认值。此操作不可撤销。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val file = target.file
                    pendingRestore = null
                    if (busy) return@TextButton
                    busy = true
                    status = "正在恢复备份…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { BackupManager.restore(context, file) }
                        if (result.isSuccess) {
                            status = "恢复成功，正在重启应用…"
                            Toast.makeText(context, "恢复成功，正在重启应用…", Toast.LENGTH_SHORT).show()
                            delay(800L)
                            BackupManager.restartApp(context)
                        } else {
                            busy = false
                            status = "恢复失败：${result.exceptionOrNull()?.message ?: "备份文件无效"}"
                            Toast.makeText(context, status, Toast.LENGTH_LONG).show()
                        }
                    }
                }) {
                    Text("确认恢复", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除备份", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除备份「${target.name}」吗？删除后不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val file = target.file
                    pendingDelete = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { BackupManager.delete(file) }
                        Toast.makeText(context, if (ok) "已删除备份" else "删除失败", Toast.LENGTH_SHORT).show()
                        refresh++
                    }
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}
