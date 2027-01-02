package com.muyun.miao.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 按下缩放 0.94 / 90ms（动效数值见 MiaoMotion），无系统水波，玻璃界面上更干净。 */
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(28.dp),
    enabled: Boolean = true,
    scaleDown: Float = MiaoMotion.PRESS_SCALE,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = tween(MiaoMotion.PRESS_MS, easing = MiaoMotion.Standard),
        label = "miaoPress",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/** 同时支持点击与长按的按压缩放（会话条目长按弹出选择菜单，参考 Aiqyll）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressableLong(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    shape: Shape = RoundedCornerShape(28.dp),
    scaleDown: Float = MiaoMotion.PRESS_SCALE,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = tween(MiaoMotion.PRESS_MS, easing = MiaoMotion.Standard),
        label = "miaoPressLong",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .combinedClickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

/** 全应用背景：主题柔和渐变 + 两团低透明度光晕，模拟晨雾空间感。 */
@Composable
fun MiaoBackground(content: @Composable BoxScope.() -> Unit) {
    val palette = MiaoColors.current
    val wallpaper = LocalWallpaper.current
    if (wallpaper.active) {
        // 自定义背景图：图片 + 页面色薄纱铺满整个应用（首页 / 对话 / 抽屉 / 设置）
        Box(modifier = Modifier.fillMaxSize()) {
            WallpaperBackdrop(
                config = wallpaper,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
            content()
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (palette.id == "white") androidx.compose.ui.graphics.SolidColor(palette.bgTop)
                else Brush.linearGradient(listOf(palette.bgTop, palette.bgBottom)),
            ),
    ) {
        // 纯白外观：不绘制光晕，保持纯白底；玻璃液态模式例外（需要流动光斑承托半透明玻璃控件）
        if (palette.glassLiquid || palette.id != "white") Canvas(modifier = Modifier.fillMaxSize()) {
            val topCenter = Offset(size.width * 0.12f, size.height * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.primary.copy(alpha = 0.14f), Color.Transparent),
                    center = topCenter,
                    radius = size.width * 0.72f,
                ),
                radius = size.width * 0.72f,
                center = topCenter,
            )
            val bottomCenter = Offset(size.width * 0.95f, size.height * 0.78f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.16f), Color.Transparent),
                    center = bottomCenter,
                    radius = size.width * 0.66f,
                ),
                radius = size.width * 0.66f,
                center = bottomCenter,
            )
            if (palette.glassLiquid) {
                // v0.6.0 玻璃液态：追加两团主色/强调色折射光斑 + 一条斜向高光带（静态绘制，零重组/零实时模糊开销）
                val liquidTop = Offset(size.width * 0.80f, size.height * 0.16f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.22f), Color.Transparent),
                        center = liquidTop,
                        radius = size.width * 0.52f,
                    ),
                    radius = size.width * 0.52f,
                    center = liquidTop,
                )
                val liquidMid = Offset(size.width * 0.22f, size.height * 0.74f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.primary.copy(alpha = 0.18f), Color.Transparent),
                        center = liquidMid,
                        radius = size.width * 0.58f,
                    ),
                    radius = size.width * 0.58f,
                    center = liquidMid,
                )
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (palette.isDark) 0.07f else 0.16f),
                            Color.Transparent,
                        ),
                        start = Offset(0f, size.height * 0.20f),
                        end = Offset(size.width, size.height * 0.46f),
                    ),
                )
            }
        }
        content()
    }
}

/** 白玻璃卡片：投影 → 裁剪 → 底色 → 发丝描边（顺序不可换，否则投影会被裁掉）。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevation: Dp = 8.dp,
    color: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = MiaoColors.current
    val background = if (color == Color.Unspecified) palette.glass else color
    Column(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.18f),
                spotColor = palette.primary.copy(alpha = 0.16f),
            )
            .clip(shape)
            .glassSurface(shape = shape, palette = palette, fill = background, borderColor = palette.hairline)
            .padding(contentPadding),
        content = content,
    )
}

/** 主题主渐变画刷。 */
fun MiaoPalette.primaryBrush(): Brush =
    Brush.linearGradient(listOf(primary, primaryDeep))

/** 主按钮：52dp 高、20dp 圆角、渐变底、白字。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    val background = if (enabled) {
        liquidPrimaryBrush(palette)
    } else {
        SolidColor(palette.text.copy(alpha = 0.10f))
    }
    Box(
        modifier = modifier
            .height(52.dp)
            .pressable(onClick = onClick, shape = shape, enabled = enabled, scaleDown = 0.97f)
            .background(background, shape)
            .then(
                if (palette.glassLiquid && enabled) Modifier.border(1.dp, liquidStrokeBrush(palette), shape)
                else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = text,
                color = if (enabled) Color.White else palette.textFaint,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 胶囊标签/筛选项：选中用主题色浅底 + 深字，未选中用玻璃底。 */
@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) palette.primary.copy(alpha = 0.14f) else palette.glassSoft,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "chipBg",
    )
    val line by animateColorAsState(
        targetValue = if (selected) palette.primary.copy(alpha = 0.35f) else palette.hairline,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "chipLine",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) palette.primary else palette.textSub,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "chipFg",
    )
    Box(
        modifier = modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.93f)
            .glassSurface(shape = shape, palette = palette, fill = bg, borderColor = line)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 40dp 圆形玻璃图标键。 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 40.dp,
) {
    val palette = MiaoColors.current
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.88f)
            .glassSurface(shape = shape, palette = palette, fill = palette.glass, borderColor = palette.hairline),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: palette.text,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** 统一输入框：玻璃底 + 发丝描边；支持前后插槽与密码遮罩。 */
@Composable
fun MiaoInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minHeight: Dp = 52.dp,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = Color.Unspecified,
    textStyle: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val palette = MiaoColors.current
    val bg = if (containerColor == Color.Unspecified) palette.glassSoft else containerColor
    val style = textStyle.copy(
        color = if (textStyle.color == Color.Unspecified) palette.text else textStyle.color,
    )
    Box(
        modifier = modifier
            .clip(shape)
            .glassSurface(shape = shape, palette = palette, fill = bg, borderColor = palette.hairline),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            textStyle = style,
            cursorBrush = SolidColor(palette.primary),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            decorationBox = { inner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minHeight)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    if (leading != null) {
                        leading()
                        Spacer(Modifier.width(10.dp))
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(text = placeholder, style = style.copy(color = palette.textFaint))
                        }
                        inner()
                    }
                    if (trailing != null) {
                        Spacer(Modifier.width(10.dp))
                        trailing()
                    }
                }
            },
        )
    }
}

/** 页面大标题 + 副标题。 */
@Composable
fun ScreenTitle(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(text = subtitle, color = palette.textSub, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        if (trailing != null) trailing()
    }
}

/** 分组小标题。 */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = modifier,
    )
}

/** 空态提示。 */
@Composable
fun EmptyHint(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(palette.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(text = title, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            color = palette.textFaint,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

/** 子页顶栏（返回键 + 标题 + 右侧操作）。 */
@Composable
fun SubHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            icon = Icons.Rounded.KeyboardArrowLeft,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actions != null) actions()
    }
}

/** 自绘开关（抽屉与设置页共用）：40×24dp，160ms 轨道/滑块过渡。 */
@Composable
fun MiaoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val track: Brush = if (palette.glassLiquid && checked) {
        Brush.verticalGradient(
            listOf(
                androidx.compose.ui.graphics.lerp(palette.primary, Color.White, 0.24f).copy(alpha = 0.92f),
                palette.primaryDeep.copy(alpha = 0.88f),
            ),
        )
    } else {
        SolidColor(if (checked) palette.primary else palette.text.copy(alpha = 0.14f))
    }
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
        label = "miaoSwitchThumb",
    )
    Box(
        modifier = modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(track)
            .then(
                if (palette.glassLiquid) Modifier.border(1.dp, liquidStrokeBrush(palette), RoundedCornerShape(999.dp))
                else Modifier,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(20.dp)
                .shadow(2.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}
