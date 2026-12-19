package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.KeepAliveHelper
import com.muyun.miao.core.device.MiaoNotificationCenter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle

/**
 * 后台任务（参考 dsh-Go「后台任务」与运行状态）：
 * 查看当前生成状态并可停止、查看最近工具调用与子代理记录，以及后台运行/悬浮球快捷开关。
 */
@Composable
fun BackgroundTasksScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpenOverlay: () -> Unit = {},
) {
    val palette = MiaoColors.current
    val features = state.features
    val conv = state.currentConversation
    val lastAi = conv?.messages?.lastOrNull { it.role == "assistant" }
    val toolMsgs = conv?.messages.orEmpty().filter { it.role == "tool" }.takeLast(6).reversed()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "后台任务", subtitle = "执行状态、最近工具调用与后台开关", onBack = onBack)
        Spacer(Modifier.height(14.dp))

        // 当前任务状态
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (state.streaming) palette.primary else palette.textFaint),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.streaming) "正在生成回复" else "当前没有运行中的任务",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            state.streaming -> "会话「${conv?.title ?: "新对话"}」 · 已生成 ${lastAi?.content?.length ?: 0} 字"
                            conv?.messages?.isNotEmpty() == true -> "最近回复：${lastAi?.content?.take(40)?.replace("\n", " ") ?: "—"}"
                            else -> "在 AI 对话发送消息后会在这里显示运行状态"
                        },
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.streaming) {
                    Spacer(Modifier.width(8.dp))
                    PillChip(text = "停止生成", selected = false, onClick = { vm.stopGeneration() })
                }
            }
            if (state.promptOptimizing) {
                Spacer(Modifier.height(8.dp))
                Text("提示词优化请求进行中…", color = palette.primary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))

        // v0.1.42 保活增强：电池优化白名单 / 通知权限 / 前台服务与唤醒锁实时状态
        val context = LocalContext.current
        var batteryIgnored by remember { mutableStateOf(KeepAliveHelper.isIgnoringBatteryOptimizations(context)) }
        var notifyOk by remember { mutableStateOf(MiaoNotificationCenter.canPostNotifications(context)) }
        LaunchedEffect(Unit) {
            while (isActive) {
                delay(1200L)
                val ignored = KeepAliveHelper.isIgnoringBatteryOptimizations(context)
                val canNotify = MiaoNotificationCenter.canPostNotifications(context)
                if (ignored != batteryIgnored) batteryIgnored = ignored
                if (canNotify != notifyOk) notifyOk = canNotify
            }
        }
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("保活增强", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "常驻前台服务 + CPU/网络唤醒锁 + 划掉任务后自动拉起 + 看门狗；完全允许后台操作时看门狗缩短到 3 分钟、使用低延迟网络锁并在开机后自动恢复。建议同时加入电池优化白名单并允许自启动（部分机型需在系统管家中手动放行）。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                KeepAliveStatusRow(
                    "后台运行模式",
                    when {
                        !features.backgroundRun -> "已关闭"
                        features.backgroundFull -> "完全允许后台操作（3 分钟看门狗 / 开机自启）"
                        else -> "标准（15 分钟看门狗）"
                    },
                    features.backgroundRun,
                )
                KeepAliveStatusRow("前台保活服务", if (features.backgroundRun) "已开启" else "未开启", features.backgroundRun)
                KeepAliveStatusRow("电池优化白名单", if (batteryIgnored) "已放行（不受省电限制）" else "未加入（可能被系统限制后台）", batteryIgnored)
                KeepAliveStatusRow("通知权限", if (notifyOk) "已允许" else "未允许（保活通知不可见）", notifyOk)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!batteryIgnored) {
                        PillChip(
                            text = "加入电池优化白名单",
                            selected = true,
                            onClick = {
                                KeepAliveHelper.requestIgnoreBatteryOptimization(context)
                                vm.notify("请在系统弹窗中选择「允许」")
                            },
                        )
                    }
                    PillChip(
                        text = "系统应用设置",
                        selected = false,
                        onClick = {
                            KeepAliveHelper.openAppSettings(context)
                            vm.notify("可在系统设置中开启自启动 / 后台无限制")
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // 后台开关（v0.1.53：关闭 / 标准 / 完全允许后台操作）
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("后台运行", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(
                    when {
                        !features.backgroundRun -> "关闭：退出前台后不保持在线"
                        features.backgroundFull -> "完全允许后台操作：常驻唤醒锁 + 低延迟网络锁 + 3 分钟看门狗 + 开机自恢复；耗电会增加，建议加入电池优化白名单"
                        else -> "标准：前台保活服务 + 常驻通知 + 15 分钟看门狗，保持对话与任务在线（需通知权限）"
                    },
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip(
                        text = "关闭",
                        selected = !features.backgroundRun,
                        onClick = {
                            if (features.backgroundRun) {
                                vm.updateFeatures { it.copy(backgroundRun = false, backgroundFull = false) }
                                vm.notify("后台运行已关闭")
                            }
                        },
                    )
                    PillChip(
                        text = "标准",
                        selected = features.backgroundRun && !features.backgroundFull,
                        onClick = {
                            vm.updateFeatures { it.copy(backgroundRun = true, backgroundFull = false) }
                            vm.notify("后台运行已开启（标准）")
                        },
                    )
                    PillChip(
                        text = "完全允许后台操作",
                        selected = features.backgroundRun && features.backgroundFull,
                        onClick = {
                            vm.updateFeatures { it.copy(backgroundRun = true, backgroundFull = true) }
                            if (!KeepAliveHelper.isIgnoringBatteryOptimizations(context)) {
                                KeepAliveHelper.requestIgnoreBatteryOptimization(context)
                                vm.notify("已开启完全允许后台操作，请在弹窗中选择「允许」加入电池优化白名单")
                            } else {
                                vm.notify("已开启完全允许后台操作")
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            // 悬浮球/悬浮窗助手（Aiqyll 移植）：完整配置在独立设置页，这里只做入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenOverlay() }
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("悬浮窗助手", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "任务时显示小鲸鱼状态气泡；点此开启、调形象与显示内容（需悬浮窗权限）",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // 最近工具调用
        Text(
            text = "最近工具调用（${toolMsgs.size}）",
            color = palette.textSub,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
        )
        if (toolMsgs.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                elevation = 2.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text("当前会话还没有工具调用记录。", color = palette.textSub, fontSize = 12.sp)
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 3.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                toolMsgs.forEachIndexed { index, m ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = toolTitle(m.toolName),
                                color = if (m.error) palette.danger else palette.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (m.toolDetail.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = m.toolDetail,
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (m.toolOutput.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = m.toolOutput.take(120).replace("\n", " "),
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

private fun toolTitle(name: String): String = when (name) {
    "write_file" -> "写入文件"
    "append_file" -> "追加写入文件"
    "read_file" -> "读取文件"
    "list_files" -> "列出文件"
    "make_dir" -> "创建目录"
    "run" -> "运行"
    "preview" -> "预览"
    "delete_file" -> "删除文件"
    "edit_file" -> "编辑文件"
    "search_files" -> "搜索文件"
    "system_info" -> "系统信息"
    "apk_info" -> "APK 信息"
    "apk_analyze" -> "APK 深度分析"
    "apk_verify" -> "APK 签名校验"
    "axml_dump" -> "Manifest 解析"
    "dex_info" -> "DEX 信息"
    "dex_strings" -> "DEX 字符串"
    "dex_search" -> "DEX 搜索"
    "browse" -> "内置浏览器"
    "subagent" -> "子代理"
    "env_list" -> "环境与工具清单"
    "env_check" -> "沙箱读写检测"
    "env_install" -> "安装环境/工具"
    "env_call" -> "调用环境工具"
    "env_remove" -> "移除环境/工具"
    "data_list" -> "统一数据清单"
    "app_send_message" -> "应用发消息"
    "device_ui" -> "设备界面操作"
    "device_shell" -> "系统命令"
    "js_run" -> "运行 JavaScript"
    else -> "工具"
}

@Composable
private fun TaskToggleRow(
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        MiaoSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun KeepAliveStatusRow(label: String, value: String, ok: Boolean) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (ok) Color(0xFF16A36A) else palette.danger),
        )
        Spacer(Modifier.width(7.dp))
        Text(label, color = palette.textSub, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            color = if (ok) Color(0xFF16A36A) else palette.danger,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).weight(1.2f, fill = false),
        )
    }
}
