package com.muyun.miao.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max

/**
 * v0.6.3：液态玻璃环境光场（供 AGSL 折射着色器采样的背景纹理）。
 *
 * 为什么需要它：
 * - v0.6.2 的 Compose 矢量表面只能模拟高光/描边，**没有对背景做任何采样**，所以“折射”实际不可见、通透感也靠半透明叠加；
 * - 这里把与 [MiaoBackground] 玻璃液态模式一致的「渐变底 + 3 团主色/强调色光斑」预渲染成 1/2 分辨率位图
 *   （1080×2340 → 540×1170，约 2.5MB），供每个玻璃表面在边缘按 SDF 曲率偏移采样 → 真正可见的折射 + RGB 色散；
 * - 只在主题 / 窗口尺寸变化时重建一次（签名命中直接复用），**非逐帧生成**，不新增依赖、不增加每帧 CPU 开销；
 * - 纯白预设生成纯白位图，保证折射层不会把纯白画面染成淡蓝。
 */
object LiquidGlassEnv {
    @Volatile
    var bitmap: Bitmap? = null
        private set

    @Volatile
    var windowW: Int = 1
        private set

    @Volatile
    var windowH: Int = 1
        private set

    private var key: Long = Long.MIN_VALUE

    /**
     * 确保环境位图与当前主题 / 窗口尺寸一致；命中缓存时直接返回，不重建。
     * 非玻璃液态模式返回 null（着色器层回退到矢量材质）。
     */
    fun update(palette: MiaoPalette, widthPx: Int, heightPx: Int): Bitmap? {
        if (!palette.glassLiquid) return null
        val w = widthPx.coerceAtLeast(1)
        val h = heightPx.coerceAtLeast(1)
        val nextKey = signature(palette, w, h)
        val cached = bitmap
        if (nextKey == key && cached != null && !cached.isRecycled) return cached
        val created = render(palette, w, h)
        bitmap = created
        windowW = w
        windowH = h
        key = nextKey
        return created
    }

    /** 测试/主题重置用：清空缓存。 */
    fun clear() {
        bitmap = null
        key = Long.MIN_VALUE
        windowW = 1
        windowH = 1
    }

    private fun signature(palette: MiaoPalette, w: Int, h: Int): Long {
        var acc = palette.id.hashCode().toLong()
        acc = acc * 31 + palette.bgTop.value.toLong()
        acc = acc * 31 + palette.bgBottom.value.toLong()
        acc = acc * 31 + palette.primary.value.toLong()
        acc = acc * 31 + palette.accent.value.toLong()
        acc = acc * 31 + palette.primaryDeep.value.toLong()
        acc = acc * 31 + (if (palette.isDark) 1 else 0)
        acc = acc * 31 + w
        acc = acc * 31 + h
        return acc
    }

    private fun render(palette: MiaoPalette, w: Int, h: Int): Bitmap {
        val bw = max(32, w / 2)
        val bh = max(32, h / 2)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(palette.bgTop.toArgb())
        // 纯白预设：保持纯白环境（只保留玻璃自身高光与描边，不染蓝）
        if (palette.id == "white") return bmp

        val dark = palette.isDark
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val mid = lerp(palette.bgTop, palette.accent, 0.30f)
        paint.shader = LinearGradient(
            0f,
            0f,
            bw.toFloat(),
            bh.toFloat(),
            intArrayOf(palette.bgTop.toArgb(), mid.toArgb(), palette.bgBottom.toArgb()),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)

        fun glow(cxFrac: Float, cyFrac: Float, radiusOfWidth: Float, color: Color, alpha: Float) {
            val cx = bw * cxFrac
            val cy = bh * cyFrac
            val radius = max(1f, bw * radiusOfWidth)
            paint.shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(color.copy(alpha = alpha).toArgb(), Color.Transparent.toArgb()),
                null,
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, radius, paint)
        }
        // 与 MiaoBackground 玻璃液态模式的 3 团光斑保持一致
        glow(0.14f, 0.12f, 0.84f, palette.primary, if (dark) 0.46f else 0.32f)
        glow(0.94f, 0.20f, 0.74f, palette.accent, if (dark) 0.40f else 0.38f)
        glow(
            0.12f,
            0.86f,
            0.80f,
            lerp(palette.accent, palette.primaryDeep, 0.45f),
            if (dark) 0.40f else 0.30f,
        )
        // 额外的高频光带：只在折射带（边缘）被偏移采样到，让“背景被玻璃弯折”一眼可见；
        // 中心区域由真实背景透出，不受这些光带影响。
        val band1 = Paint(Paint.ANTI_ALIAS_FLAG)
        band1.shader = LinearGradient(
            0f,
            bh * 0.34f,
            bw.toFloat(),
            bh * 0.02f,
            intArrayOf(
                Color.Transparent.toArgb(),
                Color.White.copy(alpha = if (dark) 0.12f else 0.22f).toArgb(),
                Color.Transparent.toArgb(),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), band1)
        val band2 = Paint(Paint.ANTI_ALIAS_FLAG)
        band2.shader = LinearGradient(
            0f,
            bh * 0.68f,
            bw.toFloat(),
            bh * 0.94f,
            intArrayOf(
                Color.Transparent.toArgb(),
                lerp(palette.accent, Color.White, 0.25f)
                    .copy(alpha = if (dark) 0.16f else 0.24f)
                    .toArgb(),
                Color.Transparent.toArgb(),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), band2)
        return bmp
    }
}
