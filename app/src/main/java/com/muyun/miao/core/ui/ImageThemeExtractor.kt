package com.muyun.miao.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import com.muyun.miao.core.model.ImageThemeColors
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 图片主题取色（v0.1.28）：从背景图 / 所选图片提取主色与强调色，
 * 生成浅色渐变底色与按钮主色，交给 [MiaoPalettes.imageOf] 派生整套明暗主题。
 * 纯本地像素统计（降采样到 ≤96px），无第三方依赖。
 */
object ImageThemeExtractor {

    private data class Bucket(
        var weight: Double = 0.0,
        var r: Double = 0.0,
        var g: Double = 0.0,
        var b: Double = 0.0,
        var hue: Double = 0.0,
        var sat: Double = 0.0,
        var value: Double = 0.0,
    )

    fun extract(file: File): ImageThemeColors? = runCatching {
        if (!file.isFile || file.length() <= 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 96 || bounds.outHeight / sample > 96) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            // 12 个色相桶，按饱和度/亮度加权，避免接近纯黑/纯白的像素主导
            val buckets = Array(12) { Bucket() }
            var totalWeight = 0.0
            var avgR = 0.0
            var avgG = 0.0
            var avgB = 0.0
            var count = 0
            val step = max(1, pixels.size / 4096)
            val hsv = FloatArray(3)
            var i = 0
            while (i < pixels.size) {
                val p = pixels[i]
                val a = (p ushr 24) and 0xFF
                if (a >= 24) {
                    val r = ((p shr 16) and 0xFF) / 255f
                    val g = ((p shr 8) and 0xFF) / 255f
                    val b = (p and 0xFF) / 255f
                    avgR += r; avgG += g; avgB += b; count++
                    AndroidColor.RGBToHSV(
                        (r * 255).toInt(),
                        (g * 255).toInt(),
                        (b * 255).toInt(),
                        hsv,
                    )
                    val hue = hsv[0]
                    val sat = hsv[1]
                    val value = hsv[2]
                    // 权重：饱和度越高越有代表性；极黑/极白降权
                    val tone = if (value < 0.10f) 0.15 else if (value > 0.96f) 0.35 else 1.0
                    val weight = (0.20 + sat * sat * 2.2) * tone
                    val idx = ((hue / 30f).toInt().coerceIn(0, 11))
                    val bk = buckets[idx]
                    bk.weight += weight
                    bk.r += r * weight
                    bk.g += g * weight
                    bk.b += b * weight
                    bk.hue += hue * weight
                    bk.sat += sat * weight
                    bk.value += value * weight
                    totalWeight += weight
                }
                i += step
            }
            if (count == 0 || totalWeight <= 0.0) return null
            // 选代表性最强的色相桶（按权重 + 饱和度轻微修正）
            val ranked = buckets.filter { it.weight > 0.0 }.sortedByDescending { it.weight }
            val best = ranked.first()
            val bh = (best.hue / best.weight).toFloat()
            val bs = (best.sat / best.weight).toFloat()
            val bv = (best.value / best.weight).toFloat()
            // 主色：保证饱和度与明度足够作为浅底上的主色（对比度可读）
            val primaryHsv = floatArrayOf(
                bh,
                bs.coerceIn(0.46f, 0.86f),
                bv.coerceIn(0.50f, 0.68f),
            )
            val primary = AndroidColor.HSVToColor(primaryHsv)
            // 强调色：优先取与主色相差 > 40° 的次强色相桶，否则由主色偏移色相派生
            val second = ranked.drop(1).firstOrNull { bk ->
                val h2 = (bk.hue / bk.weight).toFloat()
                val diff = abs(h2 - bh).let { if (it > 180f) 360f - it else it }
                diff > 40f && bk.weight > totalWeight * 0.12
            }
            val accent: Int
            if (second != null) {
                val ah = (second.hue / second.weight).toFloat()
                val asat = (second.sat / second.weight).toFloat()
                accent = AndroidColor.HSVToColor(
                    floatArrayOf(ah, asat.coerceIn(0.45f, 0.80f), 0.78f),
                )
            } else {
                accent = AndroidColor.HSVToColor(
                    floatArrayOf((bh + 32f) % 360f, (bs * 0.75f).coerceIn(0.36f, 0.72f), 0.80f),
                )
            }
            // 背景渐变：沿用主色相的低饱和高明度染色，让整页底色随图片变化又不影响文字可读
            val bgTop = AndroidColor.HSVToColor(
                floatArrayOf(bh, (bs * 0.16f).coerceIn(0.03f, 0.16f), 0.985f),
            )
            val bgBottom = AndroidColor.HSVToColor(
                floatArrayOf(bh, (bs * 0.28f).coerceIn(0.05f, 0.26f), 0.945f),
            )
            ImageThemeColors(
                primary = primary.toLong() and 0xFFFFFFFFL,
                accent = accent.toLong() and 0xFFFFFFFFL,
                bgTop = bgTop.toLong() and 0xFFFFFFFFL,
                bgBottom = bgBottom.toLong() and 0xFFFFFFFFL,
                active = true,
            )
        } finally {
            runCatching { bitmap.recycle() }
        }
    }.getOrNull()
}
