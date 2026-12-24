package com.muyun.miao.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.SandboxProject
import com.muyun.miao.core.model.SandboxProjects
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.settings.OnAppResume
import kotlinx.coroutines.launch

/**
 * v0.1.96：会话项目绑定面板（输入框右上角项目按钮 / 侧栏长按共用）。
 * - 双来源：本地目录（沿用现有 SAF 授权流程） / 沙盒项目（新建 + 一键快选）；
 * - 沙盒新建校验非空、名称不重复，创建 Mychangwu/projects/<slug>/ 后写入列表并立即绑定当前会话；
 * - 快选列表：项目名 + 「选择」，点击即写入会话字段并关闭；有 lastUsedAt 最近使用置顶，其余 createdAt 倒序。
 */
@Composable
fun ProjectBindOverlay(
    conversation: Conversation,
    sandboxProjects: List<SandboxProject>,
    onDismiss: () -> Unit,
    onBindLocal: (uri: String, name: String) -> Unit,
    onCreateSandbox: suspend (name: String) -> String?,
    onBindSandbox: (SandboxProject) -> Unit,
    onUnbind: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember(conversation.id) {
        mutableStateOf(if (conversation.projectType == SandboxProjects.TYPE_SANDBOX) "sandbox" else "local")
    }
    var newName by remember(conversation.id) { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // v0.1.99：授权引导状态——仅当报错确由未授予「所有文件访问权限」导致时显示「去授权」
    var permissionEpoch by remember { mutableStateOf(0) }
    var grantHint by remember { mutableStateOf<String?>(null) }
    var grantFallback by remember { mutableStateOf<String?>(null) }
    // 读 permissionEpoch 建立订阅：从系统授权页返回时强制重算授权态与按钮显隐（复用现有 DevWorkspace.needsAllFilesAccess）
    val allFilesGranted = remember(permissionEpoch) { !DevWorkspace.needsAllFilesAccess(context) }
    OnAppResume {
        val grantedNow = !DevWorkspace.needsAllFilesAccess(context)
        if (grantedNow) {
            grantFallback = null
            error?.let { err ->
                if (isAllFilesPermissionError(err)) {
                    error = null
                    grantHint = "已获得所有文件访问权限，可以重新创建项目了"
                }
            }
        }
        permissionEpoch++
    }
    val sortedProjects = remember(sandboxProjects) { SandboxProjects.sortedForPicker(sandboxProjects) }
    val showGrantEntry = !allFilesGranted && error?.let { isAllFilesPermissionError(it) } == true

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // 持久化读取授权，重启后绑定目录仍可访问（沿用原有本地目录流程）
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val folderName = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.ifBlank { "已绑定目录" } ?: "已绑定目录"
            onBindLocal(uri.toString(), folderName)
            onDismiss()
        }
    }

    val currentName = conversation.projectName.trim()
        .ifBlank { conversation.boundDirName.trim() }
        .ifBlank { conversation.projectDir.trim().ifBlank { conversation.boundDir.trim() } }
    val hasBinding = currentName.isNotBlank() || conversation.projectDir.isNotBlank() || conversation.boundDir.isNotBlank()
    val typeLabel = when (conversation.projectType) {
        SandboxProjects.TYPE_SANDBOX -> "沙盒项目"
        SandboxProjects.TYPE_LOCAL -> "本地目录"
        else -> if (hasBinding) "旧版项目" else "未绑定"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 全屏遮罩（避开顶部栏区域，避免顶栏毛玻璃采样变黑）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 64.dp)
                .background(Color(0x52101420))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.24f),
                    spotColor = palette.primary.copy(alpha = 0.18f),
                )
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(palette.surface.copy(alpha = 0.98f))
                .border(1.dp, palette.hairline, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {}
                .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.16f)),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasBinding) "更改项目绑定" else "绑定项目目录",
                        color = palette.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (hasBinding) "当前：$typeLabel · $currentName" else "选择本地目录或沙盒项目，工具层按当前工作目录解析路径",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "关闭",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .pressable(onClick = onDismiss, shape = RoundedCornerShape(10.dp), scaleDown = 0.94f)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }

            // 当前绑定摘要 + 解除绑定
            if (hasBinding) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primary.copy(alpha = 0.07f))
                        .border(1.dp, palette.primary.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$typeLabel · $currentName",
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dirText = conversation.projectDir.trim().ifBlank { conversation.boundDir.trim() }
                        if (dirText.isNotBlank()) {
                            Text(
                                text = if (conversation.projectType == SandboxProjects.TYPE_SANDBOX) "Mychangwu/$dirText" else dirText,
                                color = palette.textFaint,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            onUnbind()
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text("解除绑定", color = palette.danger, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // 双来源切换
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.05f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BindSourceTab(
                    text = "本地目录",
                    icon = MiaoIcons.Folder,
                    selected = tab == "local",
                    onClick = {
                        tab = "local"
                        error = null
                        grantHint = null
                        grantFallback = null
                    },
                    modifier = Modifier.weight(1f),
                )
                BindSourceTab(
                    text = "沙盒项目",
                    icon = MiaoIcons.Layers,
                    selected = tab == "sandbox",
                    onClick = {
                        tab = "sandbox"
                        error = null
                        grantHint = null
                        grantFallback = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))

            if (tab == "local") {
                Text(
                    text = "为会话关联一个本地目录（沿用原有 SAF 授权流程）；后续工具层的相对路径会落在该目录，项目根外绝对路径返回 outside_workspace 并等待确认。",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                val buttonShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .pressable(
                            onClick = { runCatching { launcher.launch(null) } },
                            shape = buttonShape,
                            scaleDown = 0.97f,
                        )
                        .clip(buttonShape)
                        .background(palette.primary)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (conversation.projectType == SandboxProjects.TYPE_LOCAL && hasBinding) "重新选择文件夹" else "选择文件夹",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Text(
                    text = "新建项目",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MiaoInput(
                        value = newName,
                        onValueChange = {
                            if (it.length <= 40) {
                                newName = it
                                error = null
                                grantHint = null
                                grantFallback = null
                            }
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = "输入项目名称（必填）",
                        singleLine = true,
                        minHeight = 42.dp,
                        shape = RoundedCornerShape(13.dp),
                        containerColor = palette.glassSoft,
                        textStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = palette.text),
                    )
                    val createShape = RoundedCornerShape(13.dp)
                    // 空名也允许点击：由 ViewModel 校验并返回「项目名称不能为空」，面板内明确报错
                    val canCreate = !creating
                    Row(
                        modifier = Modifier
                            .height(42.dp)
                            .pressable(
                                onClick = {
                                    if (!canCreate) return@pressable
                                    creating = true
                                    error = null
                                    grantHint = null
                                    grantFallback = null
                                    scope.launch {
                                        val err = onCreateSandbox(newName.trim())
                                        creating = false
                                        if (err == null) {
                                            newName = ""
                                            onDismiss()
                                        } else {
                                            error = err
                                            grantHint = null
                                            grantFallback = null
                                        }
                                    }
                                },
                                shape = createShape,
                                scaleDown = 0.96f,
                            )
                            .clip(createShape)
                            .background(
                                if (canCreate && newName.isNotBlank()) palette.primary
                                else if (canCreate) palette.primary.copy(alpha = 0.55f)
                                else palette.text.copy(alpha = 0.10f),
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (creating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = palette.primary,
                            )
                        } else {
                            Text(
                                text = "创建并绑定",
                                color = if (canCreate) Color.White else palette.textFaint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                error?.let { err ->
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = err,
                            color = palette.danger,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        // v0.1.99：仅未授予「所有文件访问权限」导致的创建失败才展示直达授权页入口
                        if (showGrantEntry) {
                            val grantShape = RoundedCornerShape(999.dp)
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .pressable(
                                        onClick = {
                                            grantFallback = null
                                            if (!openAllFilesAccessSettings(context)) {
                                                grantFallback = "无法打开系统授权页，请手动前往：系统设置 → 应用 → 沐云杪AI → 权限 → 所有文件访问权限"
                                            }
                                        },
                                        shape = grantShape,
                                        scaleDown = 0.94f,
                                    )
                                    .clip(grantShape)
                                    .background(palette.primary.copy(alpha = 0.12f))
                                    .border(1.dp, palette.primary.copy(alpha = 0.28f), grantShape)
                                    .padding(horizontal = 12.dp)
                                    .semantics { contentDescription = "去授权：打开所有文件访问权限设置" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "去授权",
                                    color = palette.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                grantHint?.let { hint ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = hint,
                        color = palette.primary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                grantFallback?.let { hint ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = hint,
                        color = palette.textSub,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "已有沙盒项目 · 一键快选",
                        color = palette.text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${sortedProjects.size} 个",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (sortedProjects.isEmpty()) {
                    Text(
                        text = "还没有沙盒项目。输入项目名称新建一个，会在 Mychangwu/projects/<slug>/ 创建独立项目目录。",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.text.copy(alpha = 0.04f))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sortedProjects.forEach { project ->
                            SandboxProjectRow(
                                project = project,
                                selected = conversation.projectType == SandboxProjects.TYPE_SANDBOX &&
                                    conversation.projectSlug == project.slug,
                                onPick = {
                                    onBindSandbox(project)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun BindSourceTab(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .height(36.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f)
            .clip(shape)
            .background(if (selected) palette.primary else Color.Transparent)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else palette.textSub,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            color = if (selected) Color.White else palette.textSub,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SandboxProjectRow(
    project: SandboxProject,
    selected: Boolean,
    onPick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.primary.copy(alpha = 0.08f) else palette.text.copy(alpha = 0.035f))
            .border(1.dp, if (selected) palette.primary.copy(alpha = 0.25f) else palette.hairline, shape)
            .padding(start = 11.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = project.name,
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text("当前", color = palette.primary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Mychangwu/${project.dir}",
                color = palette.textFaint,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        val pickShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .height(30.dp)
                .pressable(onClick = onPick, shape = pickShape, scaleDown = 0.93f)
                .clip(pickShape)
                .background(palette.primary.copy(alpha = 0.10f))
                .border(1.dp, palette.primary.copy(alpha = 0.24f), pickShape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "选择",
                color = palette.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/** v0.1.99：创建失败是否由「未授予所有文件访问权限」导致（仅匹配 requirePublicRoot 的明确文案；空名/重名不会命中）。 */
private fun isAllFilesPermissionError(message: String): Boolean =
    message.contains("所有文件访问权限") || message.contains("无法写入公共目录")

/** v0.1.99：打开本应用「所有文件访问权限」系统设置页；失败回退全局页，仍失败返回 false（由调用方展示降级提示，不崩溃）。 */
private fun openAllFilesAccessSettings(context: Context): Boolean {
    val appPage = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    if (runCatching { context.startActivity(appPage) }.isSuccess) return true
    val globalPage = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    return runCatching { context.startActivity(globalPage) }.isSuccess
}
