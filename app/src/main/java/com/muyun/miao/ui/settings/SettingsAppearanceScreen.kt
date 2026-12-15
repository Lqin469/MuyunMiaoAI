// 参考 dsh-Go 外观设置页设计：明暗模式预览卡、配色预设色环、自定义色相条与推荐色。
// 仅参考交互与视觉口径，Compose 代码独立实现。
package com.muyun.miao.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoPalette
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.pressable

private val modeLabels = listOf("light" to "浅色", "dark" to "深色", "system" to "跟随系统")

private val hueWheelColors = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFF00FFFF),
    Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)

private val suggestedColors = listOf(
    0xFFE06B5AL to "珊瑚",
    0xFFC94F64L to "胭脂",
    0xFFB3862FL to "赭石",
    0xFF5F7A55L to "苔绿",
    0xFF4F7FB4L to "湖蓝",
    0xFF6B5FD6L to "靛青",
)

@Composable
fun SettingsAppearanceScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val lightPreview = MiaoPalettes.resolve(state.themeId, state.customThemeColor, dark = false)
    val darkPreview = MiaoPalettes.resolve(state.themeId, state.customThemeColor, dark = true)
    val modeLabel = modeLabels.firstOrNull { it.first == state.themeMode }?.second ?: "浅色"

    SettingsPage(
        title = "外观主题",
        subtitle = "明暗模式、配色预设与自定义主色，实时生效并自动保存",
        onBack = onBack,
    ) {
        // ---------------- 外观模式（浅色 / 深色 / 跟随系统） ----------------
        SettingsGroupLabel("外观模式")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            modeLabels.forEach { (mode, label) ->
                ModePreviewTile(
                    label = label,
                    selected = state.themeMode == mode,
                    light = lightPreview,
                    dark = darkPreview,
                    mode = mode,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setThemeMode(mode) },
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 配色预设 + 自定义色环 ----------------
        SettingsGroupLabel("配色预设")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val items = MiaoPalettes.all.map { it to false } + (MiaoPalettes.mist to true)
            items.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    row.forEach { (preset, isCustom) ->
                        SwatchItem(
                            label = if (isCustom) "自定义" else preset.name,
                            color = if (isCustom) {
                                Color(state.customThemeColor.toInt())
                            } else {
                                MiaoPalettes.resolve(preset.id, state.customThemeColor, palette.isDark).primary
                            },
                            selected = if (isCustom) state.themeId == "custom" else state.themeId == preset.id,
                            customWheel = isCustom,
                            holeColor = palette.surface,
                            edgeColor = palette.text.copy(alpha = 0.10f),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (isCustom) {
                                    vm.setTheme("custom")
                                } else {
                                    vm.setTheme(preset.id)
                                }
                            },
                        )
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (state.themeId == "custom") {
            Spacer(Modifier.height(14.dp))
            CustomAccentPanel(
                argb = state.customThemeColor,
                palette = palette,
                onPick = { vm.setCustomColor(it) },
            )
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 当前外观说明 ----------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "当前外观：${palette.name} · $modeLabel",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "切换即时生效：背景光晕、主色渐变、卡片表面与文字层级随明暗和配色联动；深色模式会同步切换页面与输入框表面。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

/** 明暗模式小样：浅色 / 深色 / 跟随系统（左浅右深）。 */
@Composable
private fun ModePreviewTile(
    label: String,
    selected: Boolean,
    light: MiaoPalette,
    dark: MiaoPalette,
    mode: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier.pressable(onClick = onClick, shape = shape, scaleDown = 0.95f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(shape)
                .background(palette.primary.copy(alpha = if (selected) 0.08f else 0.0f))
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) palette.primary else palette.hairline,
                    shape = shape,
                )
                .padding(8.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                fun drawPreview(p: MiaoPalette, clipLeft: Float = 0f, clipRight: Float = 1f) {
                    val w = size.width
                    val h = size.height
                    val cr = CornerRadius(10.dp.toPx())
                    clipRect(left = w * clipLeft, right = w * clipRight) {
                        drawRoundRect(
                            color = p.bgTop,
                            size = Size(w, h),
                            cornerRadius = cr,
                        )
                        // 顶部小胶囊
                        drawRoundRect(
                            color = p.surface.copy(alpha = 0.92f),
                            topLeft = Offset(w * 0.10f, h * 0.12f),
                            size = Size(w * 0.80f, h * 0.18f),
                            cornerRadius = CornerRadius(h * 0.09f),
                        )
                        drawCircle(color = p.primary, radius = h * 0.055f, center = Offset(w * 0.20f, h * 0.21f))
                        drawRoundRect(
                            color = p.primary.copy(alpha = 0.85f),
                            topLeft = Offset(w * 0.30f, h * 0.17f),
                            size = Size(w * 0.26f, h * 0.075f),
                            cornerRadius = CornerRadius(h * 0.04f),
                        )
                        // 内容卡
                        drawRoundRect(
                            color = p.surface.copy(alpha = 0.96f),
                            topLeft = Offset(w * 0.10f, h * 0.38f),
                            size = Size(w * 0.80f, h * 0.24f),
                            cornerRadius = CornerRadius(h * 0.08f),
                        )
                        drawRoundRect(
                            color = p.primary.copy(alpha = 0.20f),
                            topLeft = Offset(w * 0.18f, h * 0.46f),
                            size = Size(w * 0.42f, h * 0.075f),
                            cornerRadius = CornerRadius(h * 0.04f),
                        )
                        // 底部两条
                        drawRoundRect(
                            color = p.text.copy(alpha = 0.16f),
                            topLeft = Offset(w * 0.10f, h * 0.72f),
                            size = Size(w * 0.56f, h * 0.075f),
                            cornerRadius = CornerRadius(h * 0.04f),
                        )
                        drawRoundRect(
                            color = p.primary.copy(alpha = 0.35f),
                            topLeft = Offset(w * 0.70f, h * 0.70f),
                            size = Size(w * 0.20f, h * 0.125f),
                            cornerRadius = CornerRadius(h * 0.06f),
                        )
                    }
                }
                when (mode) {
                    "dark" -> drawPreview(dark)
                    "system" -> {
                        drawPreview(light, clipRight = 0.5f)
                        drawPreview(dark, clipLeft = 0.5f)
                    }
                    else -> drawPreview(light)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            color = if (selected) palette.primary else palette.textSub,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

/** 配色圆片：选中显示主色环；自定义槽位画色相环 + 当前色。 */
@Composable
private fun SwatchItem(
    label: String,
    color: Color,
    selected: Boolean,
    customWheel: Boolean,
    holeColor: Color,
    edgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    Column(
        modifier = modifier
            .pressable(onClick = onClick, shape = RoundedCornerShape(16.dp), scaleDown = 0.93f)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(modifier = Modifier.size(42.dp)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = 15.dp.toPx()
            if (selected) {
                drawCircle(
                    color = color,
                    radius = r + 6.dp.toPx(),
                    center = c,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            if (customWheel) {
                drawCircle(
                    brush = Brush.sweepGradient(hueWheelColors),
                    radius = r,
                    center = c,
                )
                drawCircle(color = holeColor, radius = r * 0.62f, center = c)
                drawCircle(color = color, radius = r * 0.44f, center = c)
            } else {
                drawCircle(color = color, radius = r, center = c)
            }
            drawCircle(
                color = edgeColor,
                radius = r - 0.25.dp.toPx(),
                center = c,
                style = Stroke(width = 0.5.dp.toPx()),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (selected) palette.primary else palette.textSub,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 自定义主色面板：色相条 + 推荐色（参考 dsh-Go 自定义配色）。 */
@Composable
private fun CustomAccentPanel(
    argb: Long,
    palette: MiaoPalette,
    onPick: (Long) -> Unit,
) {
    val density = LocalDensity.current
    val hsv = remember(argb) {
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(argb.toInt(), out)
        out
    }
    var sliderSize by remember { mutableStateOf(IntSize.Zero) }
    val hueFraction = (hsv[0] / 360f).coerceIn(0f, 1f)
    val pickHue = { fraction: Float ->
        val hue = fraction.coerceIn(0f, 0.9999f) * 360f
        val colorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.50f, 0.82f))
        onPick((colorInt.toLong() and 0xFFFFFFFFL))
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = "自定义主色",
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "拖动色相条，或点选下方推荐色；背景与渐变会跟随主色微染。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(12.dp))

        // 色相条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { sliderSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (sliderSize.width > 0) pickHue(offset.x / sliderSize.width)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        if (sliderSize.width > 0) pickHue(change.position.x / sliderSize.width)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barHeight = 16.dp.toPx()
                val top = (size.height - barHeight) / 2f
                drawRoundRect(
                    brush = Brush.horizontalGradient(hueWheelColors),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, barHeight),
                    cornerRadius = CornerRadius(barHeight / 2f),
                )
                val thumbX = size.width * hueFraction
                val thumbR = 8.dp.toPx()
                drawCircle(
                    color = Color.White,
                    radius = thumbR,
                    center = Offset(thumbX.coerceIn(thumbR, size.width - thumbR), size.height / 2f),
                )
                drawCircle(
                    color = Color(0xFF4F6BED).copy(alpha = 0.22f),
                    radius = thumbR,
                    center = Offset(thumbX.coerceIn(thumbR, size.width - thumbR), size.height / 2f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // 推荐色
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            suggestedColors.forEach { (colorArgb, name) ->
                val selected = argb == colorArgb
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pressable(
                                onClick = { onPick(colorArgb) },
                                shape = CircleShape,
                                scaleDown = 0.88f,
                            )
                            .then(
                                if (selected) {
                                    Modifier
                                        .border(2.dp, palette.primary, CircleShape)
                                        .padding(4.dp)
                                } else {
                                    Modifier
                                },
                            )
                            .clip(CircleShape)
                            .background(Color(colorArgb.toInt())),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = name,
                        color = if (selected) palette.primary else palette.textFaint,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
