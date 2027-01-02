package com.muyun.miao.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max

/**
 * v0.6.3：液态玻璃环境光场（供 AGSL 折射着色器采样的背景纹理）。
 *
 * 为什么需要它：
 * - v0.6.2 的 Compose 矢量表面只能模拟高光/描边，**没有对背景做任何采样**，所以“折射”实际不可见、通透感也靠半透明叠加；
 * - 这里把 **MiaoBackground 实际绘制的背景**（主题底渐变 + 两团极淡光晕；v0.6.5 起不再有彩色大光斑）
 *   预渲染成 1/2 分辨率位图（1080×2340 → 540×1170，约 2.5MB），供每个玻璃表面在边缘按 SDF 曲率偏移采样
 *   → 无色透明玻璃：折射到的就是背后的真实画面，不会凭空染色；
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

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // v0.6.5：环境位图严格镜像 MiaoBackground 实际背景 —— 主题底渐变 + 两团极淡光晕（不再叠加彩色大光斑/光带），
        // 这样玻璃折射采到的就是“后面的真实背景”，不会凭空出现蓝/绿色块，也不会出现边缘与中心对不上的色差。
        paint.shader = LinearGradient(
            0f,
            0f,
            bw.toFloat(),
            bh.toFloat(),
            intArrayOf(palette.bgTop.toArgb(), palette.bgBottom.toArgb()),
            null,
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
        val dark = palette.isDark
        // v0.6.5：与 MiaoBackground 玻璃液态模式一致 —— 中性明暗光晕（白/黑），不含任何色相
        glow(0.12f, 0.08f, 0.72f, Color.White, if (dark) 0.10f else 0.90f)
        glow(0.95f, 0.78f, 0.66f, Color.Black, if (dark) 0.45f else 0.05f)
        return bmp
    }
}
