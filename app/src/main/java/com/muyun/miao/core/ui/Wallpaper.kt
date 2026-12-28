// 自定义背景图（参考 dsh-Go 壁纸功能设计，Compose 独立实现）：
// - 图片复制到应用私有目录，设置项保存取景（缩放 + 位置）、模糊、提亮/压暗、自动保证文字清晰
// - 取景窗口算法与 dsh-Go CustomWallpaper.windowIn 同口径（居中铺满 + zoom + alignX/alignY）
// - 渲染：按窗口裁切绘制 → 可选模糊 → 页面色薄纱（浅色提亮 / 深色压暗）保证文字可读
package com.muyun.miao.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.muyun.miao.core.model.WallpaperConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** 全局背景图配置（由 MiaoTheme 提供，MiaoBackground / 设置页预览读取）。 */
val LocalWallpaper = staticCompositionLocalOf { WallpaperConfig() }

/**
 * 背景图渲染层：底板渐变 + 图片（按取景窗口裁切）+ 模糊 + 页面色薄纱。
 * 无图 / 未启用时只画主题渐变，页面其它内容不受影响。
 */
@Composable
fun WallpaperBackdrop(
    config: WallpaperConfig,
    palette: MiaoPalette,
    modifier: Modifier = Modifier,
) {
    val image by produceState<ImageBitmap?>(initialValue = null, config.path) {
        value = withContext(Dispatchers.IO) { decodeWallpaperImage(config.path) }
    }
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(palette.bgTop, palette.bgBottom))),
    ) {
        val bitmap = image
        if (bitmap != null && config.path.isNotBlank()) {
            val blurDp = (config.blur.coerceIn(0f, 1f) * 28f).dp
            val imageModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 轻微放大，模糊后四边不露底
                    val s = 1.03f + config.blur.coerceIn(0f, 1f) * 0.05f
                    scaleX = s
                    scaleY = s
                }
                .then(
                    if (config.blur > 0.01f) {
                        Modifier.blur(radius = blurDp)
                    } else {
                        Modifier
                    },
                )
            Canvas(modifier = imageModifier) {
                drawWallpaperWindow(bitmap, config)
            }
            WallpaperVeil(config = config, palette = palette)
        }
    }
}

/** 页面色薄纱：浅色提亮 / 深色压暗；开启「自动保证文字清晰」时至少保留一层底纱并加强顶底栏。 */
@Composable
private fun WallpaperVeil(config: WallpaperConfig, palette: MiaoPalette) {
    val dark = palette.isDark
    val tone = config.toneFor(dark).coerceIn(0f, 1f)
    // v0.3.09：提高「自动保证文字清晰」的最低薄纱强度，避免复杂/高亮壁纸下聊天文字看不清
    val guardMin = if (dark) 0.58f else 0.48f
    val veil = if (config.guard) maxOf(tone, guardMin) else tone
    val veilAlpha = (veil * 0.92f).coerceIn(0f, 0.94f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(
                    palette.bgTop.copy(alpha = veilAlpha),
                    palette.bgBottom.copy(alpha = veilAlpha),
                ),
            ),
        )
        if (config.guard) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.bgTop.copy(alpha = 0.62f),
                    0.24f to Color.Transparent,
                    0.76f to Color.Transparent,
                    1f to palette.bgBottom.copy(alpha = 0.56f),
                ),
            )
        }
    }
}

/** 按 dsh-Go 的窗口口径把图片铺满：cover → zoom 裁切 → alignX / alignY 平移取景。 */
private fun DrawScope.drawWallpaperWindow(image: ImageBitmap, config: WallpaperConfig) {
    val iw = image.width.toFloat()
    val ih = image.height.toFloat()
    val sw = size.width
    val sh = size.height
    if (iw <= 0f || ih <= 0f || sw <= 0f || sh <= 0f) return

    val coverW: Float
    val coverH: Float
    if (iw / ih > sw / sh) {
        coverH = ih
        coverW = ih * sw / sh
    } else {
        coverW = iw
        coverH = iw * sh / sw
    }
    val z = config.zoom.coerceIn(1f, 5f)
    val seenW = coverW / z
    val seenH = coverH / z
    val spareX = (iw - seenW).coerceAtLeast(0f)
    val spareY = (ih - seenH).coerceAtLeast(0f)
    val sx = spareX / 2f * (1f + config.alignX.coerceIn(-1f, 1f))
    val sy = spareY / 2f * (1f + config.alignY.coerceIn(-1f, 1f))

    drawImage(
        image = image,
        srcOffset = IntOffset(sx.roundToInt().coerceAtLeast(0), sy.roundToInt().coerceAtLeast(0)),
        srcSize = IntSize(
            seenW.roundToInt().coerceIn(1, image.width),
            seenH.roundToInt().coerceIn(1, image.height),
        ),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(sw.roundToInt().coerceAtLeast(1), sh.roundToInt().coerceAtLeast(1)),
        filterQuality = FilterQuality.Medium,
    )
}

/** 解码背景图（长边采样到 ≤ 1440px，避免大图占用过多内存）。 */
private fun decodeWallpaperImage(path: String): ImageBitmap? {
    if (path.isBlank()) return null
    return runCatching {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1440 || bounds.outHeight / (sample * 2) >= 1440) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
    }.getOrNull()
}
