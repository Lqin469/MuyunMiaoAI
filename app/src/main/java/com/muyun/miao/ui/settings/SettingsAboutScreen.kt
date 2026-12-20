package com.muyun.miao.ui.settings

import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.BuildConfig
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.R
import com.muyun.miao.core.net.WebcatClient
import com.muyun.miao.core.net.WebcatDialog
import com.muyun.miao.core.net.WebcatFetchResult
import com.muyun.miao.core.net.WebcatManager
import com.muyun.miao.core.net.WebcatUpdate
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsAboutScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var updateFound by remember { mutableStateOf<WebcatUpdate?>(null) }

    SettingsPage(
        title = "关于",
        subtitle = "版本信息、检测更新与免责声明",
        onBack = onBack,
        tourAnchor = "settings.about",
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v0.1.68：吉祥物「沐沐」立绘（蓝发鲸鱼少女，抱小鲸鱼）
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 82.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(palette.primary.copy(alpha = 0.14f), palette.accent.copy(alpha = 0.10f)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.miao_mascot),
                        contentDescription = "吉祥物沐沐",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(50.dp, 76.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "沐云杪AI",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "版本 ${BuildConfig.VERSION_NAME}（versionCode ${BuildConfig.VERSION_CODE} · 测试版）",
                        color = palette.textSub,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "安静的个人 AI 知识库与对话应用：界面设计沿用沐云杪风格，页面转场与微动效参考 dsh-Go 与 Aiqyll，代码全部重新实现；多供应商协议参考 Aiqyll（GPL-3.0）。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(14.dp))

        // v0.1.70：检测更新（复用 webcat 云控更新配置，与启动弹窗使用同一更新逻辑）
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 3.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "检测更新", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "当前版本 v${BuildConfig.VERSION_NAME} · 联网检查云端是否有新版本",
                        color = palette.textFaint,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                PillChip(
                    text = if (checking) "检测中…" else "检测更新",
                    selected = true,
                    onClick = {
                        if (checking) return@PillChip
                        checking = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { runCatching { WebcatClient.fetchConfig() }.getOrNull() }
                            checking = false
                            when (result) {
                                is WebcatFetchResult.Ok -> {
                                    val up = result.remote.update
                                    if (up.enabled && up.versionCode > BuildConfig.VERSION_CODE) {
                                        updateFound = up
                                    } else {
                                        Toast.makeText(context, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                is WebcatFetchResult.Fail -> Toast.makeText(context, "网络不可用，请稍后重试", Toast.LENGTH_SHORT).show()
                                null -> Toast.makeText(context, "网络不可用，请稍后重试", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 3.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "许可与来源", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "本应用以 GPL-3.0 发布；云端协议层参考 Aiqyll（GPL-3.0），动效曲线与抽屉布局参考 dsh-Go（AGPL-3.0，仅参考设计未复制代码）；PRoot / Alpine 等第三方组件许可全文随包见 licenses 目录与开源许可页。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "仓库", color = palette.textFaint, fontSize = 11.sp)
                Text(text = "github.com/Lqin469/MuyunMiaoAI", color = palette.primary, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(14.dp))

        // v0.1.70：免责声明
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 3.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "免责声明", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "1. 本应用为本地个人工具，AI 生成的文字、代码、文件与操作建议仅供参考，不保证准确性、完整性或适用性，请自行核实后使用。\n\n" +
                    "2. 应用提供的文件读写、设备控制、Shell 命令、环境安装与网络访问等能力，仅在您授予相应权限并确认后执行；由此产生的数据变更、设备状态变化或第三方服务影响由使用者自行承担。\n\n" +
                    "3. 云端模型、云控配置与更新服务由第三方提供，其可用性、内容与定价以对应服务商为准；请勿在对话中输入密钥、密码等敏感隐私信息。\n\n" +
                    "4. 所有对话、笔记、知识库与备份数据均保存在本机，卸载应用或清理数据将导致数据丢失，请自行做好备份。\n\n" +
                    "5. 本应用按“现状”提供，开发者不对因使用或无法使用本应用造成的任何直接或间接损失承担责任。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
        }
    }

    updateFound?.let { up ->
        val dialog = remember(up) {
            WebcatDialog.Update(
                versionCode = up.versionCode,
                versionName = up.versionName.ifBlank { up.versionCode.toString() },
                type = if (up.type.equals("apkDirect", ignoreCase = true)) "apkDirect" else "jumpUrl",
                url = up.url,
                content = up.content,
                force = up.force,
                sha256 = up.sha256,
            )
        }
        AlertDialog(
            onDismissRequest = { if (!up.force) updateFound = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("发现新版本", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = "检测到新版本 v${up.versionName.ifBlank { up.versionCode.toString() }}（当前 v${BuildConfig.VERSION_NAME}）",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (up.content.isNotBlank()) {
                        Text(text = "\n${up.content}", color = palette.textSub, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                    Text(
                        text = if (up.force) "\n\n本次更新为强制更新，请完成后继续使用。" else "\n\n是否立即更新？",
                        color = palette.textSub,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val err = WebcatManager.performUpdate(context, dialog)
                    if (err != null) Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                    updateFound = null
                }) {
                    Text("去更新", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = if (up.force) {
                null
            } else {
                {
                    TextButton(onClick = { updateFound = null }) {
                        Text("稍后", color = palette.textSub)
                    }
                }
            },
        )
    }
}
