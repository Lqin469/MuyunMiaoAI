package com.muyun.miao.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.R
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors

@Composable
fun SettingsAboutScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    SettingsPage(
        title = "关于",
        subtitle = "版本信息与开源说明",
        onBack = onBack,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v0.1.68：新吉祥物「沐沐」立绘（蓝发鲸鱼少女，抱小鲸鱼）
                Box(
                    modifier = Modifier
                        .size(width = 58.dp, height = 82.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(palette.primary.copy(alpha = 0.14f), palette.accent.copy(alpha = 0.10f)),
                            ),
                        )
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.miao_mascot),
                        contentDescription = "吉祥物沐沐",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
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
                        text = "版本 ${com.muyun.miao.BuildConfig.VERSION_NAME}（测试版 · 全新重写）",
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
    }
}
