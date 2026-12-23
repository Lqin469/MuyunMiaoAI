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
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.LinuxEnv
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.ui.manual.tourAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 容器终端（v0.1.84）：只连接应用内唯一维护的真实 Alpine Linux（PRoot）容器（LinuxEnv）。
 * 旧的内置伪 shell 沙箱与 Root 终端模式已清理，避免多套执行环境导致工作区/路径/行为不一致。
 * 首次进入若基础环境未释放会自动离线初始化（与 Aiqyll 终端引擎唯一初始化入口一致）。
 */
@Composable
fun TerminalScreen(
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var linuxReady by remember { mutableStateOf(false) }
    var initializing by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var command by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf<String>()) }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        val (root, ready) = withContext(Dispatchers.IO) {
            val workspace = DevWorkspace.resolveRoot(context).first
            if (!LinuxEnv.isInstalled(context)) {
                runCatching { LinuxEnv.ensureInstalled(context) }
            }
            workspace to LinuxEnv.isInstalled(context)
        }
        linuxReady = ready
        lines = listOf(
            "沐云杪AI 容器终端 · Alpine Linux（PRoot，无 Root）",
            "工作区：${root.absolutePath} ↔ 容器 /root/workspace",
            if (ready) "容器已就绪：输入 Linux 命令执行（apk / sh / java / node / python3 等），每条命令在 /root/workspace 下运行。"
            else "容器尚未就绪：请确认 APK 含 PRoot 原生库与 Alpine rootfs 资产，然后点击上方「初始化容器」重试。",
            "输入 help 查看说明，clear 清屏。",
        )
    }

    LaunchedEffect(lines.size) {
        scroll.animateScrollTo(scroll.maxValue)
    }

    fun initContainer() {
        if (initializing || running) return
        initializing = true
        lines = lines + "正在释放内置 Alpine Linux 基础环境（离线，无需联网）…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { LinuxEnv.ensureInstalled(context) }.getOrNull()
            }
            linuxReady = LinuxEnv.isInstalled(context)
            lines = lines + (result?.output ?: "初始化失败：未知错误")
            initializing = false
        }
    }

    fun runCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty() || running || initializing) return
        command = ""
        if (cmd == "clear") {
            lines = emptyList()
            return
        }
        if (cmd == "help") {
            lines = lines + listOf(
                "$ $cmd",
                "当前终端直接运行在真实 Alpine Linux（PRoot 伪 root）容器内：",
                "· 工作目录：/root/workspace（宿主机 Mychangwu）；共享存储：/sdcard；工具目录：/root/env",
                "· 可执行完整 Linux 命令（ls/cat/grep/sed/apk/sh/java/node/python3/gradle 等）",
                "· 每条命令独立执行，工作目录固定 /root/workspace；需要切换目录可写 `cd ... && 命令`",
                "· 内置环境（逆向/编译/快速/Android）可在「设置 → 内置环境」查看与安装",
                "· 输入 clear 清屏",
            )
            return
        }
        lines = lines + "$ $cmd"
        running = true
        scope.launch {
            val (root, ready) = withContext(Dispatchers.IO) {
                val workspace = DevWorkspace.resolveRoot(context).first
                var installed = LinuxEnv.isInstalled(context)
                if (!installed) {
                    val init = runCatching { LinuxEnv.ensureInstalled(context) }.getOrNull()
                    installed = init?.ok == true && LinuxEnv.isInstalled(context)
                }
                workspace to installed
            }
            linuxReady = ready
            if (!ready) {
                lines = lines + "错误：Alpine Linux 容器尚未就绪，无法执行命令"
                running = false
                return@launch
            }
            val output = withContext(Dispatchers.IO) {
                runCatching {
                    val r = LinuxEnv.run(context, root, cmd, timeoutSec = 180L)
                    if (r.ok) r.output.ifBlank { "（无输出）" } else "错误（退出码 ${r.exitCode}）：${r.output}"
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
            subtitle = "Alpine Linux 容器 · 工作区 /root/workspace",
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        // 快捷命令与容器状态（保留 tourAnchor 供聚光灯定位）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tourAnchor("terminal.modes")
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!linuxReady) {
                PillChip(
                    text = if (initializing) "初始化中…" else "初始化容器",
                    selected = !initializing,
                    onClick = { initContainer() },
                )
            }
            listOf("help", "pwd", "ls", "uname -a", "df -h /root/workspace", "clear").forEach { label ->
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
                val isError = line.startsWith("错误") || line.startsWith("执行失败")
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
            if (running || initializing) {
                Text(
                    text = if (initializing) "… 正在初始化容器" else "… 执行中",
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
                placeholder = "输入 Linux 命令，如 ls /root/workspace / node -v / apk --version…",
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
                text = if (running) "运行中…" else if (initializing) "初始化中…" else "运行",
                selected = true,
                onClick = { if (!running && !initializing) runCommand(command) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "当前在真实 Alpine Linux（PRoot）容器内执行，工作区 Mychangwu 挂载为 /root/workspace；" +
                "PRoot 不是安全隔离边界，请只运行可信命令。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}
