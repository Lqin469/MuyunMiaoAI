package com.muyun.miao.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.BuildConfig
import com.muyun.miao.core.net.WebcatConfig
import com.muyun.miao.core.net.WebcatManager
import com.muyun.miao.core.net.WebcatStatsSnapshot
import com.muyun.miao.core.net.WebcatStore
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.pressable

/**
 * 使用统计（v0.1.69 webcat 云控）：本机启动次数与前台使用时长。
 * 2×2 数据卡 + 服务信息行（统计 ID / 版本 + 刷新）+ 说明行；全部沿用项目主题变量与卡片样式。
 */
@Composable
fun SettingsStatsScreen(onBack: () -> Unit) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(WebcatStore.snapshot(context)) }
    var refreshing by remember { mutableStateOf(false) }

    SettingsPage(
        title = "使用统计",
        subtitle = "本机启动次数与使用时长",
        onBack = onBack,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCell(
                    value = snapshot.todayLaunches.toString(),
                    label = "今日启动（次）",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    value = snapshot.totalLaunches.toString(),
                    label = "累计启动（次）",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCell(
                    value = snapshot.totalMinutes.toString(),
                    label = "累计使用（分钟）",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    value = snapshot.lastUseDate.ifBlank { "0" },
                    label = "最近使用（日期）",
                    fontSize = if (snapshot.lastUseDate.isBlank()) 24 else 17,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "统计 ID：${WebcatConfig.APP_ID} · 版本 v${BuildConfig.VERSION_NAME}",
                color = palette.textSub,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            GhostActionButton(
                text = if (refreshing) "刷新中…" else "刷新",
                enabled = !refreshing,
                onClick = {
                    if (refreshing) return@GhostActionButton
                    refreshing = true
                    WebcatManager.refresh(context) { ok ->
                        refreshing = false
                        snapshot = WebcatStore.snapshot(context)
                        Toast.makeText(
                            context,
                            if (ok) "已刷新" else "网络不可用",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "仅统计本机启动次数与使用时长，不上传任何个人信息。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    fontSize: Int = 24,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.06f))
            .border(1.dp, palette.hairline, shape)
            .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = palette.text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = palette.textSub,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

/** 次级 ghost 小按钮（与设置页顶栏操作按钮同款：细描边、浅底、小字号）。 */
@Composable
internal fun GhostActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .pressable(onClick = { if (enabled) onClick() }, shape = shape, scaleDown = 0.94f)
            .clip(shape)
            .background(palette.surface.copy(alpha = if (enabled) 0.72f else 0.4f))
            .border(1.dp, palette.hairline, shape)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) palette.textSub else palette.textFaint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
