// 参考 dsh-Go 外观设置页设计：明暗模式预览卡、配色预设色环、自定义色相条与推荐色。
// 仅参考交互与视觉口径，Compose 代码独立实现。
package com.muyun.miao.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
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
import com.muyun.miao.core.model.CustomThemeColors
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoPalette
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.WallpaperBackdrop
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import java.util.Locale
import kotlin.math.roundToInt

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

/** 颜色选择器目标：custom = 自定义配色槽位，image = 图片主题槽位。 */
private data class PickerTarget(
    val target: String,
    val slot: String,
    val title: String,
    val initial: Long,
)

private fun hexOf(argb: Long): String = String.format(Locale.US, "#%06X", argb and 0xFFFFFFL)

private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

@Composable
fun SettingsAppearanceScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val lightPreview = MiaoPalettes.resolve(state.themeId, state.customThemeColor, dark = false, imageTheme = state.imageTheme, customColors = state.customThemeColors)
    val darkPreview = MiaoPalettes.resolve(state.themeId, state.customThemeColor, dark = true, imageTheme = state.imageTheme, customColors = state.customThemeColors)
    val modeLabel = modeLabels.firstOrNull { it.first == state.themeMode }?.second ?: "浅色"
    var picker by remember { mutableStateOf<PickerTarget?>(null) }

    SettingsPage(
        title = "外观主题",
        subtitle = "明暗模式、配色与自定义背景图",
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
        Spacer(Modifier.height(16.dp))

        // ---------------- 玻璃液态模式（v0.6.0：全局按钮 / 输入框 / 卡片 / 主要交互控件适配） ----------------
        SettingsGroupLabel("玻璃液态模式")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "玻璃液态模式",
                        color = palette.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (state.glassLiquid) {
                            "已开启：按钮、输入框、卡片与主要交互控件使用半透明液态玻璃质感，自动适配当前明暗与配色，并保持文字可读"
                        } else {
                            "开启后全局按钮、输入框、卡片及主要交互控件呈现半透明液态玻璃质感，自动跟随明暗模式与配色预设"
                        },
                        color = palette.textSub,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(
                    checked = state.glassLiquid,
                    onCheckedChange = { vm.setGlassLiquid(it) },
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
                        val isWhitePreset = !isCustom && preset.id == "white"
                        val swatchColor = if (isCustom) {
                            Color(state.customThemeColors.primary.toInt())
                        } else {
                            // v0.6.2：纯白预设色环显示纯白本身（旧实现取主色，与晨雾同为蓝色，看着“纯白不是白”）
                            MiaoPalettes.swatchColor(
                                MiaoPalettes.resolve(preset.id, state.customThemeColor, palette.isDark, customColors = state.customThemeColors),
                            )
                        }
                        SwatchItem(
                            label = if (isCustom) "自定义" else preset.name,
                            color = swatchColor,
                            ringColor = if (isWhitePreset) palette.primary else swatchColor,
                            selected = if (isCustom) state.themeId == "custom" else state.themeId == preset.id,
                            customWheel = isCustom,
                            holeColor = palette.surface,
                            edgeColor = if (isWhitePreset) palette.text.copy(alpha = 0.24f) else palette.text.copy(alpha = 0.10f),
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

        Spacer(Modifier.height(14.dp))
        CustomPalettePanel(
            colors = state.customThemeColors,
            isActive = state.themeId == "custom",
            palette = palette,
            onClickSlot = { slot, title ->
                val cur = when (slot) {
                    "primary" -> state.customThemeColors.primary
                    "accent" -> state.customThemeColors.accent
                    "bgTop" -> state.customThemeColors.bgTop
                    else -> state.customThemeColors.bgBottom
                }
                picker = PickerTarget("custom", slot, title, cur)
            },
        )
        Spacer(Modifier.height(20.dp))

        // ---------------- 背景图与主题色（v0.1.38：背景图更换与提取主题色一体化） ----------------
        SettingsGroupLabel("背景图与主题色")
        WallpaperSettingsCard(
            state = state,
            vm = vm,
            palette = palette,
            onClickImageSlot = { slot, title, initial ->
                picker = PickerTarget("image", slot, title, initial)
            },
        )

        picker?.let { t ->
            ColorPickerDialog(
                title = t.title,
                initial = t.initial,
                palette = palette,
                onDismiss = { picker = null },
                onConfirm = { argb ->
                    if (t.target == "custom") vm.setCustomThemeSlot(t.slot, argb) else vm.setImageThemeSlot(t.slot, argb)
                    picker = null
                },
            )
        }
    }
}

/** 一体化背景图设置卡：实时预览 + 更换背景图 + 「使用背景图提取主题色」开关 + 取景/模糊/提亮压暗/文字清晰保护。 */
@Composable
private fun WallpaperSettingsCard(
    state: MiaoUiState,
    vm: MiaoViewModel,
    palette: MiaoPalette,
    onClickImageSlot: (slot: String, title: String, initial: Long) -> Unit = { _, _, _ -> },
) {
    val wp = state.wallpaper
    val imageTheme = state.imageTheme
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importWallpaper(uri)
    }
    val previewShape = RoundedCornerShape(18.dp)
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        // —— 实时预览（与全应用背景同一渲染） ——
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(previewShape)
                .border(1.dp, palette.hairline, previewShape),
        ) {
            if (wp.hasImage) {
                WallpaperBackdrop(
                    config = wp,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                )
                // 预览上的示例前景，帮助判断文字可读性
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.glass)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "示例 · 顶栏胶囊",
                            color = palette.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.glass)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "示例文字：保持背景图上清晰可读",
                            color = palette.textSub,
                            fontSize = 11.sp,
                        )
                    }
                }
                if (!wp.enabled) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.surface.copy(alpha = 0.92f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "未启用 · 仅预览",
                            color = palette.textSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(palette.bgTop, palette.bgBottom))),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = MiaoIcons.Image,
                            contentDescription = null,
                            tint = palette.textFaint,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "还没有自定义背景图",
                            color = palette.textSub,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "选一张图片铺在首页、对话和抽屉后面",
                            color = palette.textFaint,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // —— 启停 + 选择 / 更换 / 移除 ——
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (wp.hasImage) "启用背景图" else "选择背景图",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        !wp.hasImage -> "从相册选择图片（≤15MB）铺在首页、对话和抽屉后面"
                        wp.extractTheme -> "已选图片 · 开启提取主题色：更换背景图会自动识别颜色并应用图片主题"
                        else -> "已选图片 · 未开启提取主题色：更换背景图不会改变当前配色"
                    },
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
            if (wp.hasImage) {
                Spacer(Modifier.width(8.dp))
                MiaoSwitch(
                    checked = wp.enabled,
                    onCheckedChange = { vm.setWallpaperEnabled(it) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WallpaperButton(
                text = if (wp.hasImage) "更换图片" else "选择图片",
                primary = true,
                onClick = {
                    runCatching { picker.launch("image/*") }
                        .onFailure { vm.notify("无法打开图片选择器") }
                },
            )
            if (wp.hasImage) {
                WallpaperButton(
                    text = "移除",
                    primary = false,
                    onClick = { vm.removeWallpaper() },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.hairline),
        )
        Spacer(Modifier.height(12.dp))
        // —— 一体化开关：是否使用背景图提取主题色 ——
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "使用背景图提取主题色",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (wp.extractTheme) {
                        "开启：选择/更换背景图时自动提取主色与强调色并应用主题配色；手动选择其他配色会关闭此开关"
                    } else {
                        "关闭：仅更换或显示背景图，主题配色保持手动选择的预设/自定义色"
                    },
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            MiaoSwitch(
                checked = wp.extractTheme,
                onCheckedChange = { vm.setWallpaperExtractTheme(it) },
            )
        }
        if (imageTheme.active) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Triple("primary", "主色", Color(imageTheme.primary.toInt())),
                    Triple("accent", "强调色", Color(imageTheme.accent.toInt())),
                    Triple("bgTop", "背景顶", Color(imageTheme.bgTop.toInt())),
                    Triple("bgBottom", "背景底", Color(imageTheme.bgBottom.toInt())),
                ).forEach { (slot, label, color) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .pressable(
                                onClick = { onClickImageSlot(slot, label, color.toArgbLong()) },
                                shape = RoundedCornerShape(12.dp),
                                scaleDown = 0.93f,
                            )
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(color)
                                .border(1.dp, palette.hairline, RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label, color = palette.textSub, fontSize = 10.sp)
                        Text(hexOf(color.toArgbLong()), color = palette.textFaint, fontSize = 8.5.sp)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点击任意色块可自行调整该颜色",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (state.themeId == "image") "已提取配色 · 当前正在使用图片主题"
                    else "已提取配色 · 当前使用手动配色",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                if (state.themeId != "image") {
                    WallpaperButton(
                        text = "应用图片主题",
                        primary = false,
                        onClick = { vm.setTheme("image") },
                    )
                }
            }
        }

        if (wp.hasImage) {
            Spacer(Modifier.height(14.dp))
            WallpaperSliderRow(
                label = "模糊",
                valueText = "${(wp.blur * 100).roundToInt()}%",
                value = wp.blur,
                range = 0f..1f,
                onChange = { vm.setWallpaperBlur(it) },
            )
            WallpaperSliderRow(
                label = "缩放",
                valueText = String.format(Locale.US, "%.1fx", wp.zoom),
                value = wp.zoom,
                range = 1f..4f,
                onChange = { vm.setWallpaperFrame(it, wp.alignX, wp.alignY) },
            )
            WallpaperSliderRow(
                label = "水平取景",
                valueText = formatAlign(wp.alignX),
                value = wp.alignX,
                range = -1f..1f,
                onChange = { vm.setWallpaperFrame(wp.zoom, it, wp.alignY) },
            )
            WallpaperSliderRow(
                label = "垂直取景",
                valueText = formatAlign(wp.alignY),
                value = wp.alignY,
                range = -1f..1f,
                onChange = { vm.setWallpaperFrame(wp.zoom, wp.alignX, it) },
            )
            WallpaperSliderRow(
                label = if (palette.isDark) "压暗" else "提亮",
                valueText = "${((if (palette.isDark) wp.dim else wp.lighten) * 100).roundToInt()}%",
                value = if (palette.isDark) wp.dim else wp.lighten,
                range = 0f..1f,
                onChange = { vm.setWallpaperTone(palette.isDark, it) },
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自动保证文字清晰",
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "开启后至少保留一层页面色薄纱，并加强顶底栏渐变",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MiaoSwitch(
                    checked = wp.guard,
                    onCheckedChange = { vm.setWallpaperGuard(it) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "背景图参数即时生效并自动保存。",
            color = palette.textFaint,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        )
    }
}

private fun formatAlign(v: Float): String = when {
    v > 0.02f -> "+${(v * 100).roundToInt()}%"
    v < -0.02f -> "${(v * 100).roundToInt()}%"
    else -> "居中"
}

@Composable
private fun WallpaperButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(38.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f)
            .then(
                if (primary) {
                    Modifier
                        .shadow(
                            elevation = 4.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = palette.primary.copy(alpha = 0.30f),
                            spotColor = palette.primary.copy(alpha = 0.22f),
                        )
                        .clip(shape)
                        .background(palette.primaryBrush(), shape)
                } else {
                    Modifier
                        .clip(shape)
                        .background(palette.surface.copy(alpha = 0.85f))
                        .border(1.dp, palette.hairline, shape)
                },
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) Color.White else palette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun WallpaperSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val palette = MiaoColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = palette.textSub,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = valueText,
                color = palette.textFaint,
                fontSize = 11.sp,
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = palette.primary,
                activeTrackColor = palette.primary,
                inactiveTrackColor = palette.text.copy(alpha = 0.12f),
            ),
        )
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
    ringColor: Color = color,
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
                    color = ringColor,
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

/** 自定义四槽位配色面板（v0.1.53）：主题色 / 强调色 / 背景顶 / 背景底，点击色块即可单独调色。 */
@Composable
private fun CustomPalettePanel(
    colors: CustomThemeColors,
    isActive: Boolean,
    palette: MiaoPalette,
    onClickSlot: (slot: String, title: String) -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "自定义主题配色",
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (isActive) {
                Text(
                    text = "使用中",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = "点击任意色块自行调色：主题色用于按钮与高亮，强调色用于次要高亮，背景顶/背景底决定页面渐变；修改后自动切换到自定义配色。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple("primary", "主题色", Color(colors.primary.toInt())),
                Triple("accent", "强调色", Color(colors.accent.toInt())),
                Triple("bgTop", "背景顶", Color(colors.bgTop.toInt())),
                Triple("bgBottom", "背景底", Color(colors.bgBottom.toInt())),
            ).forEach { (slot, label, color) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressable(
                            onClick = { onClickSlot(slot, label) },
                            shape = RoundedCornerShape(12.dp),
                            scaleDown = 0.93f,
                        )
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(color)
                            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(label, color = palette.textSub, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    Text(hexOf(color.toArgbLong()), color = palette.textFaint, fontSize = 9.sp)
                }
            }
        }
    }
}

/** 颜色选择器：色相 / 饱和度 / 明度滑条 + 十六进制输入 + 推荐色，实时预览后确认应用。 */
@Composable
private fun ColorPickerDialog(
    title: String,
    initial: Long,
    palette: MiaoPalette,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val initHsv = remember(initial) {
        FloatArray(3).also { android.graphics.Color.colorToHSV((initial or 0xFF000000L).toInt(), it) }
    }
    var hue by remember(initial) { mutableStateOf(initHsv[0]) }
    var sat by remember(initial) { mutableStateOf(initHsv[1]) }
    var value by remember(initial) { mutableStateOf(initHsv[2]) }
    var argb by remember(initial) { mutableStateOf((initial or 0xFF000000L) and 0xFFFFFFFFL) }
    var hexInput by remember(initial) { mutableStateOf(hexOf(initial)) }

    fun applyHsv(h: Float, s: Float, v: Float) {
        hue = h
        sat = s
        value = v
        val c = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
        argb = (c.toLong() and 0xFFFFFFFFL)
        hexInput = hexOf(argb)
    }

    fun applyArgb(next: Long) {
        argb = next
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(next.toInt(), out)
        hue = out[0]
        sat = out[1]
        value = out[2]
        hexInput = hexOf(next)
    }

    val current = Color(argb.toInt())
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false),
    ) {
        // v0.3.15：键盘打开（如输入色值）时返回键只收键盘，不关闭取色弹窗
        com.muyun.miao.ui.common.AppDialogBackGuard(onDismiss = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.surface)
                .border(1.dp, palette.hairline, RoundedCornerShape(24.dp))
                .padding(18.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("调整$title", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(current),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = hexOf(argb),
                        color = if (current.luminance() > 0.58f) Color(0xFF101418) else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                PickerSliderRow("色相", "${hue.roundToInt()}°") {
                    Slider(
                        value = hue,
                        onValueChange = { applyHsv(it, sat, value) },
                        valueRange = 0f..360f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = current,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = palette.text.copy(alpha = 0.12f),
                        ),
                    )
                }
                PickerSliderRow("饱和度", "${(sat * 100).roundToInt()}%") {
                    Slider(
                        value = sat,
                        onValueChange = { applyHsv(hue, it, value) },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = current,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = palette.text.copy(alpha = 0.12f),
                        ),
                    )
                }
                PickerSliderRow("明度", "${(value * 100).roundToInt()}%") {
                    Slider(
                        value = value,
                        onValueChange = { applyHsv(hue, sat, it) },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = current,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = palette.text.copy(alpha = 0.12f),
                        ),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    suggestedColors.forEach { (preset, name) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .pressable(
                                        onClick = { applyArgb((preset or 0xFF000000L) and 0xFFFFFFFFL) },
                                        shape = CircleShape,
                                        scaleDown = 0.86f,
                                    )
                                    .clip(CircleShape)
                                    .background(Color(preset.toInt()))
                                    .border(1.dp, palette.hairline, CircleShape),
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(name, color = palette.textFaint, fontSize = 9.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiaoInput(
                        value = hexInput,
                        onValueChange = { raw ->
                            val clean = raw.trim().removePrefix("#").filter { it.isLetterOrDigit() }.take(8).uppercase(Locale.US)
                            hexInput = "#$clean"
                            if (clean.length == 6) {
                                clean.toLongOrNull(16)?.let { v ->
                                    applyArgb(0xFF000000L or v)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = "#RRGGBB",
                        minHeight = 44.dp,
                        shape = RoundedCornerShape(12.dp),
                        containerColor = palette.glassSoft,
                        textStyle = TextStyle(fontSize = 13.sp),
                    )
                    Spacer(Modifier.width(10.dp))
                    WallpaperButton(text = "应用", primary = true, onClick = { onConfirm(argb) })
                    Spacer(Modifier.width(8.dp))
                    WallpaperButton(text = "取消", primary = false, onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun PickerSliderRow(label: String, valueText: String, content: @Composable () -> Unit) {
    val palette = MiaoColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = palette.textSub, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(valueText, color = palette.textFaint, fontSize = 11.sp)
        }
        content()
    }
}
