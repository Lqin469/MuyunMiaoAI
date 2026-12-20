package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.manual.tourAnchor

/** 设置子页统一骨架：大标题 + 返回键 + 可滚动内容；tourAnchor 用于教学引导把聚光灯对准本页页头。 */
@Composable
internal fun SettingsPage(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    tourAnchor: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            modifier = if (tourAnchor != null) Modifier.tourAnchor(tourAnchor) else Modifier,
        )
        Spacer(Modifier.height(18.dp))
        content()
        Spacer(Modifier.height(28.dp))
    }
}

/** 设置中心入口卡片：图标圆底 + 标题/副标题 + 右箭头。 */
@Composable
internal fun SettingsEntryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(22.dp)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.98f),
        shape = shape,
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 子页内的分组标题（与 SettingsPage 配合）。 */
@Composable
internal fun SettingsGroupLabel(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
    )
}

/** 通用内边距小工具：分组间距。 */
@Composable
internal fun SettingsGap(height: Int = 16) {
    Spacer(Modifier.height(height.dp))
}

/** 状态胶囊（设置子页内用于显示启用/未配置等状态）。 */
@Composable
internal fun SettingsStatusPill(text: String, active: Boolean) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val dotColor = if (active) palette.success else palette.warning
    Row(
        modifier = Modifier
            .clip(shape)
            .background(dotColor.copy(alpha = 0.12f))
            .border(1.dp, dotColor.copy(alpha = 0.24f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = text,
            color = if (active) palette.success else palette.warning,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 浅色强调色块（无主题冲突）。 */
internal val SettingsTransparent: Color = Color.Transparent


/** 次级 ghost 小按钮（细描边、浅底、小字号，用于设置页顶栏/卡片内小操作）。 */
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
