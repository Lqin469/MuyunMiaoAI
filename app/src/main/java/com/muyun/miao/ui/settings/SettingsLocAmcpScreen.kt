package com.muyun.miao.ui.settings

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.LocAmcpCatalog
import com.muyun.miao.core.dev.LocAmcpServer
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip

/**
 * 逆向与系统控制（内置 LOCAmcp 服务设置，v0.1.33）：
 * - LOCAmcp（MIT）总提供 215+ 工具：逆向分析 / 文件系统 / 系统控制 / 屏幕输入 / 网络与部署 / 其他；
 * - 本软件适配：仅本机 127.0.0.1 监听 + Bearer Token、工作目录迁入统一数据根 软件/LOCAmcp、
 *   通过内置 MCP 客户端以 Streamable HTTP 注入 AI；支持分类启用/停用与启动/停止/重启/刷新工具/日志查看。
 */
@Composable
fun SettingsLocAmcpScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val server = state.mcpServers.firstOrNull { it.builtin == "locamcp" }
    val locState by LocAmcpServer.state.collectAsState()
    val binaryAvailable = remember { LocAmcpServer.resolveBinary(context) != null }
    val enabled = server?.enabled == true
    val tools = server?.tools.orEmpty()
    val enabledTools = tools.count { it.enabled }

    SettingsPage(
        title = "逆向与系统控制",
        subtitle = "内置 LOCAmcp · 逆向分析 / 系统控制 / 网络与部署",
        onBack = onBack,
    ) {
        // 服务状态卡
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                locState.running -> palette.success
                                locState.starting -> palette.primary
                                else -> palette.textFaint
                            },
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LOCAmcp 内置服务",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            !binaryAvailable -> "未内置当前 ABI（仅 arm64-v8a / x86_64）"
                            locState.statusText.isNotBlank() -> locState.statusText
                            else -> "未启动"
                        },
                        color = if (locState.lastError.isNotBlank() && !locState.running) palette.danger else palette.textSub,
                        fontSize = 11.5.sp,
                    )
                }
                MiaoSwitch(
                    checked = enabled,
                    onCheckedChange = { vm.toggleLocAmcp(it) },
                )
            }
            Spacer(Modifier.height(10.dp))
            InfoLine("服务地址", LocAmcpServer.baseUrl())
            InfoLine("工作目录", locState.workDir.ifBlank { "统一数据根/软件/LOCAmcp" })
            InfoLine(
                "工具清单",
                if (tools.isEmpty()) "尚未拉取（启动后自动获取）"
                else "共 ${tools.size} 个 · 已启用 $enabledTools 个",
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(
                    text = if (locState.running) "重启服务" else "启动服务",
                    selected = !locState.running,
                    onClick = {
                        if (locState.running) vm.restartLocAmcp() else vm.toggleLocAmcp(true)
                    },
                )
                PillChip(
                    text = "刷新工具",
                    selected = false,
                    onClick = { vm.refreshLocAmcpTools() },
                )
                if (locState.running) {
                    PillChip(
                        text = "停止",
                        selected = false,
                        onClick = { vm.toggleLocAmcp(false) },
                    )
                }
            }
            if (locState.lastError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "最近错误：${locState.lastError}",
                    color = palette.danger,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        SettingsGap(16)

        // 工具分类开关（按分类批量启用/停用注入 AI 的工具）
        SettingsGroupLabel("工具分类（按需启用/停用）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Column {
                LocAmcpCatalog.CATEGORIES.forEachIndexed { index, cat ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.hairline),
                        )
                    }
                    val catTools = tools.filter { LocAmcpCatalog.categoryOf(it.name) == cat }
                    val catEnabled = catTools.isNotEmpty() && catTools.all { it.enabled }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$cat · ${catTools.size} 个",
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = when (cat) {
                                    LocAmcpCatalog.REVERSE -> "APK/DEX/Smali/ARSC/AXML/ELF/SO 解析、反编译、签名与校验（沙盒内可直接使用）"
                                    LocAmcpCatalog.FILES -> "文件读写/复制/移动/删除/搜索/哈希（应用可访问的存储范围）"
                                    LocAmcpCatalog.SYSTEM -> "Shell 脚本、进程、应用管理、系统属性/设置、设备信息"
                                    LocAmcpCatalog.INPUT -> "截图录屏、UI 树、坐标点击/滑动/输入（受系统/无障碍/Root 权限限制）"
                                    LocAmcpCatalog.NETDEPLOY -> "HTTP 请求、Ping、本地静态服务、远程站点发布/部署（需网络/SSH 凭据）"
                                    else -> "其他扩展工具"
                                },
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        MiaoSwitch(
                            checked = catEnabled,
                            onCheckedChange = { vm.setLocAmcpCategoryEnabled(cat, it) },
                        )
                    }
                }
            }
        }

        SettingsGap(16)

        // 服务日志
        SettingsGroupLabel("服务日志（最近 ${locState.logs.size} 条）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val tail = locState.logs.takeLast(12)
            if (tail.isEmpty()) {
                Text(
                    text = "暂无日志。启动服务后可在此查看 LOCAmcp 输出。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    tail.forEach { line ->
                        Text(
                            text = line.take(180),
                            color = palette.textSub,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        SettingsGap(12)
        Text(
            text = "适配说明：LOCAmcp 内置二进制来自 MIT 开源的 LOCAmcp 社区版（许可见 开源许可）。沐云杪仅在本机 127.0.0.1 启动并在收到任务时通过 MCP 调用；工具在应用沙盒权限内运行，Root/系统级输入注入、录屏、内存修改等能力取决于设备授权，失败会如实返回原因。统一工作目录位于统一数据根 软件/LOCAmcp，可在「存储空间 → 统一开发数据管理」查看。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        SettingsGap(18)
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val palette = MiaoColors.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = palette.textFaint, fontSize = 11.sp, modifier = Modifier.width(60.dp))
        Text(
            text = value,
            color = palette.textSub,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
