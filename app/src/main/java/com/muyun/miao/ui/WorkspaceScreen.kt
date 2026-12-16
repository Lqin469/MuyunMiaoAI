package com.muyun.miao.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.DevCategories
import com.muyun.miao.core.dev.DevFile
import com.muyun.miao.core.dev.DevStorageAccess
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.dev.DevFileBadge
import com.muyun.miao.ui.dev.DevFilePreviewDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 开发沙盒（Mychangwu）：
 * 显示内置开发环境状态 + /storage/emulated/0/Mychangwu 的产物文件（按 应用/代码/文档/图片/数据/其他 分类）。
 * 点击文件直接预览：HTML 在 WebView 沙盒中运行、图片显示图像、文本/代码显示源码。
 */
@Composable
fun WorkspaceScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var refresh by remember { mutableStateOf(0) }
    var access by remember { mutableStateOf(DevStorageAccess.PUBLIC_OK) }
    var root by remember { mutableStateOf(DevWorkspace.publicRoot()) }
    var files by remember { mutableStateOf<List<DevFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("all") }
    var previewPath by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<DevFile?>(null) }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh++ }

    // 从系统设置授权返回后自动重新检测
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refresh) {
        loading = true
        val res = withContext(Dispatchers.IO) {
            val r = DevWorkspace.resolveRoot(context)
            r to DevWorkspace.listFiles(r.first)
        }
        root = res.first.first
        access = res.first.second
        files = res.second
        loading = false
    }

    val filtered = remember(files, category) {
        if (category == "all") files else files.filter { it.category == category }
    }
    val countOf = remember(files) {
        DevCategories.associate { cat -> cat.key to files.count { it.category == cat.key } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle(
                title = "开发沙盒",
                subtitle = "/storage/emulated/0/${DevWorkspace.ROOT_NAME}",
                onBack = onBack,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // v0.1.21：直接导出项目源码（zip 到 Mychangwu/导出/）
                        GlassIconButton(
                            icon = MiaoIcons.FileDoc,
                            contentDescription = "导出项目源码",
                            onClick = {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val (ws, _) = DevWorkspace.resolveRoot(context)
                                            val out = DevWorkspace.exportSourceZip(ws)
                                            if (out != null) {
                                                val rel = DevWorkspace.relPathOf(ws, out.first)
                                                Triple(rel, out.second, out.first.length())
                                            } else null
                                        }.getOrNull()
                                    }
                                    if (res != null) {
                                        val (rel, count, size) = res
                                        vm.notify("已导出项目源码：Mychangwu/$rel（$count 个文件 · ${DevWorkspace.sizeLabel(size)}）")
                                        refresh++
                                    } else {
                                        vm.notify("还没有可导出的项目源码")
                                    }
                                }
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        GlassIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "刷新产物",
                            onClick = { refresh++ },
                        )
                    }
                },
            )
        }

        // 内置开发环境状态卡
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 4.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiaoIcons.Grid,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "内置开发环境 · 本地沙盒",
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "AI 可直接写文件 / 建目录 / 运行 HTML 应用",
                            color = palette.textSub,
                            fontSize = 12.sp,
                        )
                    }
                    val (statusText, statusColor) = when (access) {
                        DevStorageAccess.PUBLIC_OK -> "公共目录就绪" to palette.success
                        DevStorageAccess.NEED_PERMISSION -> "待授权" to palette.warning
                        DevStorageAccess.FALLBACK -> "应用目录" to palette.warning
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusColor.copy(alpha = 0.12f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "在 AI 对话里描述开发需求，模型会调用内置沙盒工具完成开发；成品按类型自动分类存入 Mychangwu，并在下方与对话交付卡片中直接显示。点击文件可预览，HTML 应用在 WebView 中直接运行。",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "当前目录：${root.absolutePath}",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                if (access != DevStorageAccess.PUBLIC_OK) {
                    Spacer(Modifier.height(10.dp))
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.warning.copy(alpha = 0.10f))
                            .border(1.dp, palette.warning.copy(alpha = 0.25f), shape)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "要把产物保存到 /storage/emulated/0/${DevWorkspace.ROOT_NAME}，需要授予「所有文件访问权限」。未授权期间产物暂存在应用专属目录。",
                            color = palette.textSub,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        PillChip(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "去授予所有文件访问权限" else "授予存储权限",
                            selected = true,
                            onClick = {
                                runCatching {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                        context.startActivity(intent)
                                    } else {
                                        writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    }
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                    }
                                    vm.notify("请手动为沐云杪AI开启文件访问权限")
                                }
                            },
                        )
                    }
                }
            }
        }

        // 分类筛选胶囊
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillChip(
                    text = "全部 ${files.size}",
                    selected = category == "all",
                    onClick = { category = "all" },
                )
                DevCategories.forEach { cat ->
                    PillChip(
                        text = "${cat.label} ${countOf[cat.key] ?: 0}",
                        selected = category == cat.key,
                        onClick = { category = cat.key },
                    )
                }
            }
        }

        // 产物列表标题
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "产物文件",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        loading -> "读取中…"
                        else -> "${filtered.size} 个 · 点击预览"
                    },
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }

        if (!loading && filtered.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    elevation = 2.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = if (category == "all") "Mychangwu 里还没有产物" else "这个分类里还没有产物",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "回到 AI 对话，发送例如「开发一个番茄钟网页应用」或「写一份项目周报 Markdown」，AI 会在沙盒中创建文件并自动分类保存到这里。",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        } else {
            items(filtered, key = { it.filePath }) { item ->
                DevFileRow(
                    item = item,
                    onClick = { previewPath = item.relPath },
                    onDelete = { deleteTarget = item },
                )
            }
        }

        item {
            Text(
                text = "内置沙盒支持：写文件、读文件、列目录、建目录、基础 shell（mkdir/ls/cat/echo/pwd/rm）与 HTML/CSS/JS 的 WebView 运行预览。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    previewPath?.let { path ->
        DevFilePreviewDialog(relPath = path, onDismiss = { previewPath = null })
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除产物", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除「${target.name}」（${target.relPath}）吗？删除后文件将从 Mychangwu 移除且不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    val deleting = target
                    scope.launch {
                        withContext(Dispatchers.IO) { DevWorkspace.delete(root, File(deleting.filePath)) }
                        vm.notify("已删除 ${deleting.name}")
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
private fun DevFileRow(
    item: DevFile,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.985f)
            .background(palette.surface.copy(alpha = 0.78f), shape)
            .border(1.dp, palette.hairline, shape)
            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DevFileBadge(name = item.name, size = 40)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = "${item.categoryLabel} · ${item.relPath}",
                color = palette.textSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = "${DevWorkspace.sizeLabel(item.size)} · ${DevWorkspace.timeLabel(item.lastModified)}",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .pressable(onClick = onDelete, shape = CircleShape, scaleDown = 0.86f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = "删除 ${item.name}",
                tint = palette.textFaint,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
