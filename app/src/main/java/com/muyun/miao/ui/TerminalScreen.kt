package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.BuiltinShell
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.LinuxEnv
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.PrivilegedShell
import com.muyun.miao.core.device.ShizukuSupport
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.ui.manual.tourAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 内置终端（v0.1.59，参考 Aiqyll 终端与沙箱体验）：
 * - 默认使用「内置沙箱」：纯 Kotlin 实现的即时终端，安装 App 后立刻可用，无需下载、无需加载 rootfs；
 * - 可选「Linux 容器」（Alpine PRoot，就绪后可用完整 Linux 命令）与「Root」（已授权时 su 执行）。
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
    var rootReady by remember { mutableStateOf(false) }
    var linuxReady by remember { mutableStateOf(false) }
    var shellKind by remember { mutableStateOf("builtin") }
    var cwdVirtual by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(listOf<String>()) }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        val (hasRoot, ready) = withContext(Dispatchers.IO) {
            PhoneControl.hasRoot() to LinuxEnv.isInstalled(context)
        }
        rootReady = hasRoot
        linuxReady = ready
        shellKind = "builtin"
        val (root, _) = withContext(Dispatchers.IO) { DevWorkspace.resolveRoot(context) }
        lines = listOf(
            "沐云杪AI 内置终端 · 立即就绪（无需下载 / 无需加载）",
            "工作区：${root.absolutePath}（沙箱内路径 /）",
            "输入 help 查看命令；支持 ls / cd / cat / echo > 文件 / mkdir / rm / cp / mv / grep / find / head / tail / wc / tree / js / df 与管道 |",
            if (ready) "Alpine Linux 容器已就绪：可切换「Linux 容器」执行 apk add / node / python3 / java 等完整 Linux 命令"
            else "完整 Linux 环境在后台自动准备，就绪前可直接使用内置沙箱与 js 引擎",
        )
    }

    LaunchedEffect(lines.size) {
        scroll.animateScrollTo(scroll.maxValue)
    }

    fun switchShell(kind: String) {
        shellKind = kind
        val label = when (kind) {
            "linux" -> "已切换到 Alpine Linux 容器（工作区 /root/workspace）"
            "root" -> "已切换到 Root shell（su）"
            else -> "已切换到内置沙箱（免下载免加载，立即可用）"
        }
        lines = lines + label
    }

    fun runCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty() || running) return
        command = ""
        if (cmd == "clear") {
            lines = emptyList()
            return
        }
        if (cmd == "help" && shellKind != "builtin") {
            lines = lines + listOf(
                "$ $cmd",
                when (shellKind) {
                    "root" -> "Root 模式：执行完整 sh 命令（ls/cat/mkdir/echo/rm/pwd 等）"
                    else -> "Alpine Linux 容器：可执行任意 Linux 命令（apk add / node -v / python3 --version / java -version / ls /root/workspace 等）；输入 模式 切回内置沙箱"
                },
            )
            return
        }
        if (cmd == "模式") {
            when {
                shellKind == "builtin" && linuxReady -> switchShell("linux")
                shellKind == "linux" && rootReady -> switchShell("root")
                else -> switchShell("builtin")
            }
            return
        }
        lines = lines + "$ $cmd"
        running = true
        scope.launch {
            var nextCwd: String? = null
            val output = withContext(Dispatchers.IO) {
                runCatching {
                    when (shellKind) {
                        "root" -> {
                            val shell = PrivilegedShell.run(context, cmd, "root", 25_000L)
                            if (shell.ok) shell.output.ifBlank { "（无输出）" } else "错误：${shell.output}"
                        }
                        "linux" -> {
                            if (!LinuxEnv.isInstalled(context)) {
                                "错误：Linux 容器尚未就绪，请切回内置沙箱（无需加载）"
                            } else {
                                val (root, _) = DevWorkspace.resolveRoot(context)
                                val r = LinuxEnv.run(context, root, cmd, timeoutSec = 180L)
                                if (r.ok) r.output.ifBlank { "（无输出）" } else "错误：${r.output}"
                            }
                        }
                        else -> {
                            val (root, _) = DevWorkspace.resolveRoot(context)
                            val r = BuiltinShell.run(root, cwdVirtual, cmd)
                            nextCwd = r.cwd
                            if (r.ok || r.output.isNotBlank()) r.output.ifBlank { "（无输出）" } else "错误：${r.output}"
                        }
                    }
                }.getOrElse { "执行失败：${it.message ?: "未知错误"}" }
            }
            nextCwd?.let { cwdVirtual = it }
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
                shellKind == "root" -> "Root 模式 · su shell"
                shellKind == "linux" -> "Alpine Linux 容器 · 工作区 /root/workspace"
                else -> "内置沙箱终端 · 免下载免加载 · Mychangwu"
            },
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        // 快捷命令与模式切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tourAnchor("terminal.modes")
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PillChip(
                text = "内置沙箱",
                selected = shellKind == "builtin",
                onClick = { if (shellKind != "builtin") switchShell("builtin") },
            )
            if (linuxReady) {
                PillChip(
                    text = "Linux 容器",
                    selected = shellKind == "linux",
                    onClick = { if (shellKind != "linux") switchShell("linux") },
                )
            }
            if (rootReady) {
                PillChip(
                    text = "Root",
                    selected = shellKind == "root",
                    onClick = { if (shellKind != "root") switchShell("root") },
                )
            }
            listOf("help", "pwd", "ls", "uname -a", "df", "clear").forEach { label ->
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
                onValueChange = { if (it.length <= 2000) command = it },
                modifier = Modifier.weight(1f),
                placeholder = when (shellKind) {
                    "root" -> "输入 shell 命令，如 ls /sdcard…"
                    "linux" -> "输入 Linux 命令，如 node -v / ls /root/workspace…"
                    else -> if (cwdVirtual.isBlank()) "输入命令，如 ls / cat 应用/xxx.html / js \"1+1\"…" else "输入命令，当前 /$cwdVirtual"
                },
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
                shellKind == "root" -> "Root 已授权：命令以 su 执行，请谨慎操作系统文件。"
                shellKind == "linux" -> "当前在 Alpine Linux（PRoot）容器内执行，工作区 Mychangwu 挂载为 /root/workspace。"
                features.phoneMode == "shizuku" && ShizukuSupport.hasPermission() && shellKind != "builtin" -> "Shizuku 已授权：命令以 Shizuku 身份执行。"
                else -> "内置沙箱终端：安装后即可使用，无需下载或加载任何环境；支持管道 | 与重定向 > >>；js 命令可离线运行 JavaScript。"
            },
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}
