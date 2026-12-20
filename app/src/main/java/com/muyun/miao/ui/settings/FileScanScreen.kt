package com.muyun.miao.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.PhoneFileScanner
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CategoryColors = mapOf(
    "压缩包" to Color(0xFFD97706),
    "安装包" to Color(0xFF0F766E),
    "文档" to Color(0xFF4F6BED),
    "图片" to Color(0xFF16A36A),
    "视频" to Color(0xFFBE123C),
    "音频" to Color(0xFF7C5CE6),
    "代码" to Color(0xFF0E8A8A),
    "其他" to Color(0xFF64748B),
)

/**
 * 文件扫描页（v0.1.71，入口位于设置页「使用手册」右侧）：
 * - 显示权限状态（缺少所有文件访问权限时无法扫描，可跳转授权）；
 * - 扫描进度条（按顶层目录进度 + 已发现文件数与当前扫描项）；
 * - 分类统计（压缩包 / 安装包 / 文档 / 图片 / 视频 / 音频 / 代码 / 其他）与压缩包文件列表；
 * - 扫描完成写入知识库置顶摘要，AI 可用 phone_files 快速搜索。
 */
@Composable
fun FileScanScreen(
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }
    var hasPermission by remember { mutableStateOf(PhoneFileScanner.hasPermission(context)) }
    var meta by remember { mutableStateOf(PhoneFileScanner.loadMeta(context)) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var scannedCount by remember { mutableStateOf(0) }
    var currentName by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var showPermDialog by remember { mutableStateOf(false) }

    fun startScan() {
        if (scanning) return
        hasPermission = PhoneFileScanner.hasPermission(context)
        if (!hasPermission) {
            showPermDialog = true
            return
        }
        scanning = true
        progress = 0f
        scannedCount = 0
        currentName = "准备扫描…"
        status = "正在扫描整个手机文件，请保持应用在前台…"
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    PhoneFileScanner.scan(context) { p, count, name ->
                        mainHandler.post {
                            progress = p.coerceIn(0f, 1f)
                            scannedCount = count
                            currentName = name
                        }
                    }
                }.getOrNull()
            }
            if (res != null) {
                if (res.ok) {
                    vm.applyPhoneScanResult(res)
                    meta = PhoneFileScanner.loadMeta(context)
                    progress = 1f
                    status = res.message
                } else {
                    status = res.message
                }
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            } else {
                status = "扫描失败：读取存储异常"
            }
            scanning = false
        }
    }

    val readPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = PhoneFileScanner.hasPermission(context)
        if (granted) startScan() else status = "未获得读取存储权限，无法扫描手机文件"
    }

    // 从系统授权页返回时刷新权限与最新扫描数据
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = PhoneFileScanner.hasPermission(context)
                meta = PhoneFileScanner.loadMeta(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        hasPermission = PhoneFileScanner.hasPermission(context)
        meta = PhoneFileScanner.loadMeta(context)
    }

    SettingsPage(
        title = "文件扫描",
        subtitle = "全盘文件索引 · 分类统计 · 同步知识库",
        onBack = onBack,
        tourAnchor = "filescan.header",
    ) {
        // 权限 + 扫描操作
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (hasPermission) palette.success else palette.warning),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasPermission) "所有文件访问权限已授权" else "缺少「所有文件访问权限」",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (hasPermission) {
                            "可以扫描整个手机文件；扫描结果摘要会写入知识库，AI 可通过 phone_files 搜索。"
                        } else {
                            "缺少权限时无法扫描手机文件；请先授权后返回本页再扫描。"
                        },
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (!hasPermission) {
                    PillChip(text = "去授权", selected = true, onClick = { showPermDialog = true })
                } else {
                    PillChip(
                        text = when {
                            scanning -> "扫描中…"
                            meta == null -> "开始扫描"
                            else -> "重新扫描"
                        },
                        selected = true,
                        onClick = { if (!scanning) startScan() },
                    )
                }
            }
            if (hasPermission && meta != null && !scanning) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillChip(text = "重新扫描", selected = false, onClick = { if (!scanning) startScan() })
                    Text(
                        text = "最近扫描：${timeFmt.format(Date(meta!!.scannedAt))}",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // 扫描进度
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (scanning) "正在扫描手机文件（含所有子文件夹内文件）…" else if (status.isNotBlank()) "扫描状态" else "扫描进度",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (scanning) "${(progress * 100f).toInt().coerceIn(0, 100)}%" else if (status.isNotBlank()) "完成" else "待扫描",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { if (scanning || status.isNotBlank()) progress.coerceIn(0f, 1f) else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = palette.primary,
                trackColor = palette.primary.copy(alpha = 0.14f),
            )
            Spacer(Modifier.height(8.dp))
            if (scanning) {
                Text(
                    text = "已发现 $scannedCount 个文件 · 当前：$currentName",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (status.isNotBlank()) {
                Text(
                    text = status,
                    color = if (status.contains("失败") || status.contains("缺少") || status.contains("无法")) palette.danger else palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            } else {
                Text(
                    text = "点击「开始扫描」扫描整个手机共享存储；文件更新/移动后会自动重扫并刷新知识库。",
                    color = palette.textFaint,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
            }
            meta?.let { m ->
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScanStatTile("文件", m.totalFiles.toString(), Modifier.weight(1f))
                    ScanStatTile("目录", m.totalDirs.toString(), Modifier.weight(1f))
                    ScanStatTile("占用", PhoneFileScanner.sizeLabel(m.totalBytes), Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // 分类统计
        SettingsGroupLabel("文件分类统计")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            val cats = meta?.categories ?: PhoneFileScanner.CATEGORY_ORDER.map { com.muyun.miao.core.device.PhoneCategoryStat(it, 0, 0L) }
            val totalBytes = meta?.totalBytes?.coerceAtLeast(1L) ?: 1L
            cats.forEachIndexed { index, cat ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                }
                val color = CategoryColors[cat.name] ?: palette.primary
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = cat.name,
                            color = palette.text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${cat.files} 个",
                            color = palette.textSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = PhoneFileScanner.sizeLabel(cat.bytes),
                            color = palette.textFaint,
                            fontSize = 11.5.sp,
                            modifier = Modifier.width(72.dp),
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.text.copy(alpha = 0.05f)),
                    ) {
                        val frac = (cat.bytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        if (frac > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceAtLeast(0.015f))
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(color.copy(alpha = 0.82f)),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // 文件夹分布（递归统计每个文件夹及其所有子文件夹内的文件数量与占用）
        SettingsGroupLabel("文件夹分布（${meta?.topDirs?.size ?: 0}）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            val dirs = meta?.topDirs.orEmpty()
            if (dirs.isEmpty()) {
                Text(
                    text = if (meta == null) "尚未扫描；扫描会递归遍历每个文件夹及其内部所有文件（含隐藏目录）。" else "根目录下暂无可统计文件夹",
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            } else {
                dirs.take(16).forEachIndexed { index, dir ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.primary.copy(alpha = 0.11f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("夹", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dir.name}/",
                                color = palette.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${dir.files} 个文件（含全部子文件夹）",
                                color = palette.textFaint,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = PhoneFileScanner.sizeLabel(dir.bytes),
                            color = palette.textSub,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // 压缩包列表
        SettingsGroupLabel("压缩包（${meta?.archives?.size ?: 0}）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            val archives = meta?.archives.orEmpty()
            if (archives.isEmpty()) {
                Text(
                    text = if (meta == null) "尚未扫描，扫描后这里会按体积显示压缩包（zip / rar / 7z / tar / gz 等）。" else "未发现压缩包文件",
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            } else {
                archives.forEachIndexed { index, a ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFFD97706).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("包", color = Color(0xFFD97706), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = a.path.substringAfterLast('/'),
                                color = palette.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = a.path,
                                color = palette.textFaint,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = PhoneFileScanner.sizeLabel(a.size),
                            color = palette.textSub,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "扫描结果会写入知识库置顶条目「手机文件索引（全盘扫描）」，AI 可直接用 phone_files 工具按关键词/扩展名搜索；文件更新、移动或应用升级后会自动刷新索引与知识库。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }

    if (showPermDialog) {
        AlertDialog(
            onDismissRequest = { showPermDialog = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("需要所有文件访问权限", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "扫描整个手机文件需要「所有文件访问权限」。缺少权限时无法扫描；授权后返回本页再点击「开始扫描」即可。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermDialog = false
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                            context.startActivity(intent)
                        } else {
                            readPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                        Toast.makeText(context, "请手动为沐云杪AI开启所有文件访问权限", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("去授权", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermDialog = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun ScanStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.primary.copy(alpha = 0.06f))
            .padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = palette.textSub, fontSize = 10.5.sp, maxLines = 1)
    }
}
