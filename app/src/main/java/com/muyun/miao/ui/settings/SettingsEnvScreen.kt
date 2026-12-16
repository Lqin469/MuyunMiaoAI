package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.BuiltinEnv
import com.muyun.miao.core.dev.DevEnvironment
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.EnvRecord
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 内置环境与 AI 统一工具目录（v0.1.21）：
 * - 四套内置环境：Android 应用开发 / 快速开发工具 / 逆向开发 / 编译 APK 与其他内容；
 * - 所有 AI 下载或登记的环境与工具统一存放在 Mychangwu/环境/，并记录到 manifest.json 与 工具清单.md；
 * - 支持一键初始化内置环境、查看工具组成、运行自检脚本、逐项自定义删除。
 */
@Composable
fun SettingsEnvScreen(
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<EnvRecord>>(emptyList()) }
    var envRootPath by remember { mutableStateOf("") }
    var totalBytes by remember { mutableStateOf(0L) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<EnvRecord?>(null) }
    var detailEnv by remember { mutableStateOf<BuiltinEnv?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        val computed = withContext(Dispatchers.IO) {
            runCatching {
                val ws = DevWorkspace.resolveRoot(context).first
                val list = DevEnvironment.refreshSizes(ws)
                Triple(list, DevEnvironment.envRoot(ws).absolutePath, DevEnvironment.totalBytes(ws))
            }.getOrDefault(Triple(emptyList(), "", 0L))
        }
        items = computed.first
        envRootPath = computed.second
        totalBytes = computed.third
        loading = false
    }

    fun installBuiltin(key: String) {
        if (busyKey != null) return
        busyKey = key
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ws = DevWorkspace.resolveRoot(context).first
                    DevEnvironment.installBuiltin(ws, key)
                }.getOrNull()
            }
            busyKey = null
            vm.notify(result?.message ?: "安装失败：无法访问工作区")
            refresh++
        }
    }

    fun callRecord(record: EnvRecord) {
        if (busyKey != null) return
        busyKey = record.id
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ws = DevWorkspace.resolveRoot(context).first
                    DevEnvironment.call(ws, record.name)
                }.getOrNull()
            }
            busyKey = null
            val msg = result?.message?.lineSequence()?.take(2)?.joinToString(" ") ?: "调用失败"
            vm.notify(msg.take(120))
            refresh++
        }
    }

    SettingsPage(
        title = "内置环境",
        subtitle = "Android 开发 · 快速开发 · 逆向 · 编译 APK",
        onBack = onBack,
    ) {
        // 统一目录说明卡
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("统一环境与工具目录", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "AI 下载的环境/工具都存到这里并记录，调用前先查记录，已装不重复下载",
                        color = palette.textFaint,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "目录：${envRootPath.ifBlank { "Mychangwu/环境" }}",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Text(
                text = "记录：manifest.json（机器清单） · 工具清单.md（人工可读）",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(text = if (loading) "统计中…" else "已装 ${items.size} 项", selected = true, onClick = { refresh++ })
                PillChip(text = if (loading) "占用 …" else "占用 ${DevWorkspace.sizeLabel(totalBytes)}", selected = false, onClick = { refresh++ })
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "AI 调用：env_list 查记录 → env_install 安装内置环境或下载/登记工具（已存在直接复用）→ env_call 直接调用 → env_remove 删除。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("内置环境")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DevEnvironment.builtinEnvs.forEach { env ->
                val record = items.firstOrNull { it.kind == "environment" && it.envKey == env.key }
                BuiltinEnvCard(
                    env = env,
                    record = record,
                    busy = busyKey == env.key,
                    onInstall = { installBuiltin(env.key) },
                    onDetail = { detailEnv = env },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("已安装与已登记（可自定义删除）")
        if (items.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 3.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (loading) "读取中…" else "还没有安装任何环境或工具。点上方「安装」初始化内置环境，或让 AI 在对话中下载工具到统一目录。",
                    color = palette.textSub,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                )
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = 5.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                items.forEachIndexed { index, record ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    EnvRecordRow(
                        record = record,
                        busy = busyKey == record.id,
                        onRun = { callRecord(record) },
                        onDelete = { deleteTarget = record },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "删除某项环境/工具时只清理它自己的目录与记录，不影响其他项；也可在「存储空间分析与清理」中逐项自定义删除。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    detailEnv?.let { env ->
        AlertDialog(
            onDismissRequest = { detailEnv = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(env.name, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(env.subtitle, color = palette.primary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Text(env.desc, color = palette.textSub, fontSize = 12.5.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(2.dp))
                    Text("包含工具", color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    env.tools.forEach { t ->
                        Text("• $t", color = palette.textSub, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "安装位置：Mychangwu/环境/${env.key}/（自检脚本 bin/${env.mainScript}）\nAI 调用：env_call name=${env.key}",
                        color = palette.textFaint,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailEnv = null }) {
                    Text("关闭", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除环境 / 工具", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除「${target.name}」（${target.kindLabel} · ${target.envKey} · ${DevWorkspace.sizeLabel(target.sizeBytes)}）吗？\n将删除它的文件并同步更新 manifest.json 与 工具清单.md，删除后不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val ws = DevWorkspace.resolveRoot(context).first
                                DevEnvironment.remove(ws, target.id)
                            }.getOrNull()
                        }
                        vm.notify(result?.message ?: "删除失败")
                        refresh++
                    }
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun BuiltinEnvCard(
    env: BuiltinEnv,
    record: EnvRecord?,
    busy: Boolean,
    onInstall: () -> Unit,
    onDetail: () -> Unit,
) {
    val palette = MiaoColors.current
    val installed = record != null
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.78f))
            .border(1.dp, if (installed) palette.primary.copy(alpha = 0.30f) else palette.hairline, shape)
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Layers,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(env.name, color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Text(env.subtitle, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background((if (installed) palette.success else palette.text).copy(alpha = if (installed) 0.12f else 0.06f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (installed) "已安装" else "未安装",
                    color = if (installed) palette.success else palette.textFaint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(env.desc, color = palette.textSub, fontSize = 12.sp, lineHeight = 18.sp)
        if (installed && record != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "占用 ${DevWorkspace.sizeLabel(record.sizeBytes)} · 入口 环境/${record.entry}",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillChip(text = "查看说明", selected = false, onClick = onDetail)
            PillChip(
                text = when {
                    busy -> "处理中…"
                    installed -> "重新生成脚本"
                    else -> "安装"
                },
                selected = true,
                onClick = onInstall,
            )
        }
    }
}

@Composable
private fun EnvRecordRow(
    record: EnvRecord,
    busy: Boolean,
    onRun: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    val time = remember(record.installedAt) {
        if (record.installedAt > 0) SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(record.installedAt)) else "—"
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(record.name, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = record.kindLabel,
                        color = palette.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "环境 ${record.envKey} · 入口 环境/${record.entry}",
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Text(
                    text = "${DevWorkspace.sizeLabel(record.sizeBytes)} · 来源 ${record.source} · 安装 $time",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip(text = if (busy) "调用中…" else "调用自检", selected = true, onClick = onRun)
            PillChip(text = "删除", selected = false, onClick = onDelete)
        }
    }
}
