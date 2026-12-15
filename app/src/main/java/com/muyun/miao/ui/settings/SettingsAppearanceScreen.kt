package com.muyun.miao.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoPalette
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.pressable

@Composable
fun SettingsAppearanceScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    SettingsPage(
        title = "外观主题",
        subtitle = "选择界面主色调，实时生效并自动保存",
        onBack = onBack,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiaoPalettes.all.forEach { item ->
                ThemeSwatch(
                    palette = item,
                    selected = state.themeId == item.id,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setTheme(item.id) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "当前主题：${MiaoPalettes.byId(state.themeId).name}",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "主题会同步影响背景光晕、主色渐变、按钮与卡片描边；所有页面即时生效。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun ThemeSwatch(
    palette: MiaoPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    val border by animateColorAsState(
        targetValue = if (selected) current.primary else current.hairline,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "themeBorder",
    )
    Column(
        modifier = modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f)
            .background(if (selected) current.primary.copy(alpha = 0.08f) else current.glassSoft, shape)
            .border(if (selected) 1.5.dp else 1.dp, border, shape)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = palette.name,
            color = if (selected) current.primary else current.textSub,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
