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
import com.muyun.miao.ui.manual.tourAnchor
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
    var showExportDialog by remember { mutableStateOf(false) }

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
                subtitle = "AI 开发产物 · 点击直接预览",
                onBack = onBack,
                modifier = Modifier.tourAnchor("workspace.header"),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // v0.1.22：打开项目选择弹窗，自定义选择导出哪个项目的源码
                        GlassIconButton(
                            icon = MiaoIcons.FileDoc,
                            contentDescription = "导出项目源码",
                            onClick = { showExportDialog = true },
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

        // 简洁状态条：工作区 + 产物数量/占用 + 权限状态（仅未授权时显示授权提示）
        item {
            val sizeText = remember(files) { DevWorkspace.sizeLabel(files.sumOf { it.size }) }
            val (statusText, statusColor) = when (access) {
                DevStorageAccess.PUBLIC_OK -> "公共目录就绪" to palette.success
                DevStorageAccess.NEED_PERMISSION -> "待授权" to palette.warning
                DevStorageAccess.FALLBACK -> "应用目录" to palette.warning
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = 2.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.primary.copy(alpha = 0.11f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiaoIcons.Grid,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Mychangwu 工作区",
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(statusColor.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = statusText,
                                    color = statusColor,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (loading) "读取中…" else "${files.size} 个产物 · $sizeText · ${root.absolutePath}",
                            color = palette.textFaint,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (access != DevStorageAccess.PUBLIC_OK) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "未授权：产物暂存应用目录，授权后写入公共 Mychangwu。",
                            color = palette.textSub,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        PillChip(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "去授权" else "授权存储",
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
                    text = if (category == "all") "产物文件" else DevCategories.firstOrNull { it.key == category }?.label ?: "产物文件",
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (loading) "读取中…" else "${filtered.size} 个 · 点击预览",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }

        if (!loading && filtered.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    elevation = 2.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Text(
                        text = if (category == "all") "还没有产物" else "这个分类里还没有产物",
                        color = palette.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "在 AI 对话里描述开发需求，产物会自动归类保存在这里。",
                        color = palette.textSub,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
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
    }

    ExportSourceDialog(
        show = showExportDialog,
        onDismiss = { showExportDialog = false },
        onExport = { project -> vm.exportProjectSource(project) },
    )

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
