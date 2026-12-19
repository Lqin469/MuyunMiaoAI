package com.muyun.miao.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.DevSandbox
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.LinuxEnv
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.PrivilegedShell
import com.muyun.miao.core.device.ShizukuSupport
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 内置终端（参考 dsh-Go 工作区终端 / Aiqyll 容器命令执行）：
 * 默认执行内置沙盒基础命令（mkdir/ls/cat/echo/pwd/rm，Mychangwu 工作区）；
 * 在「设备控制与权限」选择 Root/自动模式并授权后自动切换为 su 执行完整 shell。
 */
@Composable
fun TerminalScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val features = state.features
    var rootMode by remember { mutableStateOf(false) }
    var rootChecked by remember { mutableStateOf(false) }
    var command by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(listOf<String>()) }
    var linuxReady by remember { mutableStateOf(false) }
    var linuxMode by remember { mutableStateOf(true) }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
        rootChecked = true
        rootMode = (features.phoneMode == "root" || features.phoneMode == "auto") && ok
        val ready = withContext(Dispatchers.IO) { LinuxEnv.isInstalled(context) }
        linuxReady = ready
        linuxMode = ready
        val (root, _) = withContext(Dispatchers.IO) { DevWorkspace.resolveRoot(context) }
        lines = listOf(
            "沐云杪AI 内置终端 · ${when {
                rootMode -> "Root shell"
                ready -> "真实 Alpine Linux 环境（PRoot）"
                else -> "沙盒基础 shell"
            }}",
            "工作区：${root.absolutePath}${if (ready && !rootMode) "（容器内 /root/workspace）" else ""}",
            if (ready) "输入 help 查看命令；真实 Linux 命令如 apk add / node / python3 / java 可直接执行，Mychangwu 挂载在 /root/workspace" else "输入 help 查看可用命令；沙盒命令：mkdir / ls / cat / echo > 文件 / pwd / rm",
        )
    }

    LaunchedEffect(lines.size) {
        scroll.animateScrollTo(scroll.maxValue)
    }

    LaunchedEffect(features.phoneMode) {
        if (rootChecked) {
            val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
            rootMode = (features.phoneMode == "root" || features.phoneMode == "auto") && ok
        }
    }

    fun runCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty() || running) return
        command = ""
        if (cmd == "clear") {
            lines = emptyList()
            return
        }
        if (cmd == "help") {
            lines = lines + listOf(
                "$ $cmd",
                when {
                    rootMode -> "Root 模式：执行完整 sh 命令（ls/cat/mkdir/echo/rm/pwd 等）"
                    linuxReady && linuxMode -> "真实 Alpine Linux 环境：可执行任意 Linux 命令（apk add / node -v / python3 --version / java -version / ls /root/workspace 等），工作区挂载在 /root/workspace；输入「模式」可切回沙盒命令"
                    else -> "沙盒命令：mkdir [-p] 路径 · ls [目录] · cat 文件 · echo 文本 > 文件 · pwd · rm 文件 · clear；初始化内置环境后可在真实 Linux 环境运行完整命令"
                },
            )
            return
        }
        if (cmd == "模式" && linuxReady) {
            linuxMode = !linuxMode
            lines = lines + listOf("$ $cmd", if (linuxMode) "已切换到真实 Alpine Linux 环境" else "已切换到沙盒基础命令模式")
            return
        }
        lines = lines + "$ $cmd"
        running = true
        scope.launch {
            val output = withContext(Dispatchers.IO) {
                runCatching {
                    // v0.1.55：统一走 PrivilegedShell（自动：有 Root 先用 Root，否则 Shizuku）
                    val mode = features.phoneMode.ifBlank { "auto" }
                    val shell = PrivilegedShell.run(context, cmd, mode, 20_000L)
                    if (shell.backend == "root" || shell.backend == "shizuku") {
                        if (shell.ok) shell.output.ifBlank { "（无输出）" }
                        else "${PrivilegedShell.backendLabel(shell.backend)} 执行错误：${shell.output}"
                    } else if (mode == "root" || mode == "shizuku") {
                        "错误：${shell.output}"
                    } else {
                        // 自动模式且无 Root/Shizuku，或无障碍模式：回退 Alpine 容器 / 沙盒基础命令
                        val (root, _) = DevWorkspace.resolveRoot(context)
                        if (linuxReady && linuxMode && LinuxEnv.isInstalled(context)) {
                            val r = LinuxEnv.run(context, root, cmd, timeoutSec = 60L)
                            if (r.ok) r.output.ifBlank { "（无输出）" } else "错误：${r.output}"
                        } else {
                            val r = DevSandbox.runCommand(root, cmd)
                            if (r.ok) r.output.ifBlank { "（无输出）" } else "错误：${r.output}"
                        }
                    }
                }.getOrElse { "执行失败：${it.message ?: "未知错误"}" }
            }
            lines = lines + output
            running = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "终端",
            subtitle = when {
                rootMode -> "Root 模式 · su shell"
                linuxReady && linuxMode -> "真实 Alpine Linux 环境 · 工作区 /root/workspace"
                else -> "沙盒模式 · Mychangwu 工作区"
            },
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        // 快捷命令
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (linuxReady) {
                PillChip(
                    text = if (linuxMode) "Linux 环境" else "沙盒命令",
                    selected = linuxMode,
                    onClick = {
                        linuxMode = !linuxMode
                        lines = lines + if (linuxMode) "已切换到真实 Alpine Linux 环境" else "已切换到沙盒基础命令模式"
                    },
                )
            }
            listOf("help", "pwd", "ls", "ls /root/workspace", "uname -a", "clear").forEach { label ->
                PillChip(
                    text = label,
                    selected = false,
                    onClick = { runCommand(label) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // 终端输出卡（深色）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0E1320))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
                .verticalScroll(scroll)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            lines.forEach { line ->
                val isPrompt = line.startsWith("$")
                val isError = line.startsWith("错误：") || line.startsWith("执行失败")
                Text(
                    text = line,
                    color = when {
                        isError -> Color(0xFFF87171)
                        isPrompt -> Color(0xFF7DD3FC)
                        else -> Color(0xFFD7E2F5)
                    },
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            if (running) {
                Text(
                    text = "… 执行中",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            MiaoInput(
                value = command,
                onValueChange = { if (it.length <= 500) command = it },
                modifier = Modifier.weight(1f),
                placeholder = if (rootMode) "输入 shell 命令，如 ls /sdcard…" else "输入命令，如 ls / cat 应用/xxx.html…",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(16.dp),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    color = palette.text,
                ),
            )
            Spacer(Modifier.width(8.dp))
            PillChip(
                text = if (running) "运行中…" else "运行",
                selected = true,
                onClick = { if (!running) runCommand(command) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                rootMode -> "Root 已授权：命令以 su 执行，请谨慎操作系统文件。"
                linuxReady && linuxMode -> "当前终端在真实 Alpine Linux（PRoot）容器内执行，工作区 Mychangwu 挂载为 /root/workspace；输入「模式」可切回沙盒命令。"
                features.phoneMode == "shizuku" && ShizukuSupport.hasPermission() -> "Shizuku 已授权：命令以 Shizuku 身份执行（自动模式无 Root 时优先使用 Shizuku）。"
                features.phoneMode == "accessibility" -> "当前为无障碍模式：终端执行 Mychangwu 沙盒 / Alpine 环境命令，不执行系统 Shell。"
                else -> "未检测到已授权的 Root / Shizuku：终端回退到 Mychangwu 沙盒 / Alpine 环境；可在「设备控制与权限」授权（自动模式有 Root 先用 Root，否则 Shizuku）。"
            },
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

