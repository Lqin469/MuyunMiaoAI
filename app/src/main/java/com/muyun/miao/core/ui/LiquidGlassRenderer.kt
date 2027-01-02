package com.muyun.miao.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.min

/**
 * v0.6.3：玻璃液态表面渲染器（API 33+ 真实采样折射，低版本/失败自动回退矢量材质）。
 *
 * 折射逻辑（与 web/liquid-glass 的 WebGL2 参考实现同构）：
 * 1. 圆角矩形 SDF 求片元到边缘的厚度 t，按曲率 bend = (1 - t)^1.75 求法线方向偏移；
 * 2. 以「窗口坐标 → 环境光场位图」的映射，沿法线向内偏移采样环境纹理（中心 bend=0 → 不偏移，透出原始背景）；
 * 3. R/G/B 三通道按不同色散系数采样 → 边缘出现真实 RGB 棱镜彩边；
 * 4. 叠加菲涅尔描边、左上高光、灰白发丝线；中心只保留极薄色调（uCenterAlpha）→ 通透不发灰；
 * 5. 单次 drawPath（RuntimeShader paint），无逐帧动画/无额外重组；位图与环境仅在主题/尺寸变化时生成。
 */
class LiquidGlassRenderer {
    var originX: Float = 0f
    var originY: Float = 0f

    private var shader: RuntimeShader? = null
    private var paint: Paint? = null
    private var failed = false
    private var bitmapShader: BitmapShader? = null
    private var bitmapShaderFor: Bitmap? = null

    fun draw(
        scope: DrawScope,
        path: Path,
        size: Size,
        radiusPx: Float,
        palette: MiaoPalette,
        fill: Color,
    ): Boolean {
        if (Build.VERSION.SDK_INT < 33 || failed) return false
        val env = LiquidGlassEnv.bitmap ?: return false
        if (env.isRecycled) return false
        val w = size.width
        val h = size.height
        if (w < 2f || h < 2f) return false

        val sh = ensureShader() ?: return false
        if (bitmapShaderFor !== env) {
            val bs = BitmapShader(env, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            bitmapShader = bs
            bitmapShaderFor = env
            sh.setInputShader("uBg", bs)
        }

        val density = scope.density
        val minDim = min(w, h)
        val bevel = min(26f * density, minDim * 0.46f).coerceAtLeast(6f * density)
        val refraction = min(28f * density, minDim * 0.62f).coerceAtLeast(6f * density)
        // 中心清透：只保留很薄的色调（不再是 v0.6.2 的半透明白雾）；输入框/按钮等 fill 越不透明中心略厚一点保证可读
        val centerAlpha = (fill.alpha * 0.42f).coerceIn(0.10f, 0.58f)
        val argb = fill.toArgb()
        val tr = ((argb shr 16) and 0xFF) / 255f
        val tg = ((argb shr 8) and 0xFF) / 255f
        val tb = (argb and 0xFF) / 255f

        try {
            sh.setFloatUniform("uOrigin", originX, originY)
            sh.setFloatUniform("uSize", w, h)
            sh.setFloatUniform("uHalf", w * 0.5f, h * 0.5f)
            sh.setFloatUniform("uWindow", LiquidGlassEnv.windowW.toFloat(), LiquidGlassEnv.windowH.toFloat())
            sh.setFloatUniform("uBgSize", env.width.toFloat(), env.height.toFloat())
            sh.setFloatUniform("uRadius", radiusPx)
            sh.setFloatUniform("uBevel", bevel)
            sh.setFloatUniform("uRefraction", refraction)
            sh.setFloatUniform("uDispersion", 0.16f)
            sh.setFloatUniform("uCenterAlpha", centerAlpha)
            sh.setFloatUniform("uTint", tr, tg, tb, 1f)
            sh.setFloatUniform("uDark", if (palette.isDark) 1f else 0f)
        } catch (t: Throwable) {
            Log.w(TAG, "AGSL uniform update failed, fallback to vector glass", t)
            failed = true
            return false
        }

        return try {
            var drawn = false
            scope.drawIntoCanvas { canvas ->
                val p = paint ?: return@drawIntoCanvas
                canvas.nativeCanvas.drawPath(path.asAndroidPath(), p)
                drawn = true
            }
            drawn
        } catch (t: Throwable) {
            Log.w(TAG, "AGSL draw failed, fallback to vector glass", t)
            failed = true
            false
        }
    }

    private fun ensureShader(): RuntimeShader? {
        shader?.let { return it }
        if (failed || Build.VERSION.SDK_INT < 33) return null
        return try {
            val s = RuntimeShader(LIQUID_GLASS_AGSL)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isFilterBitmap = true
                shader = s
            }
            shader = s
            paint = p
            s
        } catch (t: Throwable) {
            Log.w(TAG, "AGSL compile failed, fallback to vector glass", t)
            failed = true
            null
        }
    }

    private companion object {
        const val TAG = "LiquidGlass"

        /**
         * AGSL（Android 13+ RuntimeShader）。坐标单位：本地画布 px；uBg 为环境光场位图（像素坐标采样）。
         * 返回预乘 alpha 颜色（Skia 着色器约定）。
         */
        const val LIQUID_GLASS_AGSL = """
uniform shader uBg;
uniform float2 uOrigin;
uniform float2 uSize;
uniform float2 uHalf;
uniform float2 uWindow;
uniform float2 uBgSize;
uniform float uRadius;
uniform float uBevel;
uniform float uRefraction;
uniform float uDispersion;
uniform float uCenterAlpha;
uniform float4 uTint;
uniform float uDark;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0, 0.0))) - r;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uSize * 0.5;
    float2 halfSize = uHalf - 0.5;
    float r = clamp(uRadius, 0.0, min(halfSize.x, halfSize.y));
    float d = sdRoundBox(p, halfSize, r);
    float coverage = smoothstep(0.9, -0.9, d);
    if (coverage <= 0.001) {
        return half4(0.0, 0.0, 0.0, 0.0);
    }

    // 解析法线（圆角矩形 SDF 梯度）：比 4 次额外 SDF 采样便宜，软件渲染也不拖帧
    float2 sgn = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 q = abs(p) - halfSize + r;
    float2 n;
    if (q.x > 0.0 || q.y > 0.0) {
        n = sgn * normalize(max(q, float2(0.0, 0.0)));
    } else if (q.x > q.y) {
        n = float2(sgn.x, 0.0);
    } else {
        n = float2(0.0, sgn.y);
    }

    float bevel = max(uBevel, 4.0);
    float t = clamp(-d / bevel, 0.0, 1.0);
    float bend = pow(1.0 - t, 1.35);
    float2 inward = -n;

    // 边缘折射带：越靠边越显示被偏移采样的环境色；中心保持清透只留薄色调
    float edge = smoothstep(0.02, 0.62, bend);
    float3 col = uTint.rgb;
    float alpha = uCenterAlpha;
    if (edge > 0.002) {
        // 窗口坐标 → 环境位图坐标；沿法线向内偏移采样（中心 bend=0 不偏移）
        float2 win = max(uWindow, float2(1.0, 1.0));
        float2 screenPx = uOrigin + fragCoord;
        float2 baseUv = screenPx / win * uBgSize;
        float2 disp = inward * (uRefraction * bend) / win * uBgSize;
        half4 bgR = uBg.eval(baseUv + disp * (1.0 + uDispersion));
        half4 bgG = uBg.eval(baseUv + disp);
        half4 bgB = uBg.eval(baseUv + disp * (1.0 - uDispersion));
        float3 bg = float3(float(bgR.r), float(bgG.g), float(bgB.b));
        col = mix(uTint.rgb, bg, edge);
        alpha = mix(uCenterAlpha, 0.96, edge);
    }

    // 左上斜向镜面光泽
    float diag = clamp(1.0 - (p.x + p.y + uHalf.x + uHalf.y) / max(uSize.x + uSize.y, 1.0), 0.0, 1.0);
    float sheen = pow(diag, 2.2) * mix(0.20, 0.14, uDark);
    col = mix(col, float3(1.0, 1.0, 1.0), sheen);
    alpha = max(alpha, sheen * 0.85);

    // 菲涅尔高光描边（左上主光）
    float rim = pow(1.0 - t, 2.5);
    float2 L = normalize(float2(-0.55, -0.84));
    float facing = max(dot(n, L), 0.0);
    float spec = pow(facing, 5.0) * rim;
    float hi = clamp(rim * 0.12 + spec * 0.95, 0.0, 0.92);
    col = mix(col, float3(1.0, 1.0, 1.0), hi);
    alpha = max(alpha, hi);

    // RGB 棱镜色散细边：左上偏青蓝、右下偏粉红（克制强度，避免霓虹感）
    float shift = n.x * 0.62 + n.y * 0.78;
    float cyanW = clamp(-shift, 0.0, 1.0) * rim * 0.60;
    float pinkW = clamp(shift, 0.0, 1.0) * rim * 0.55;
    col = mix(col, float3(0.39, 0.90, 1.0), cyanW);
    col = mix(col, float3(1.0, 0.60, 0.85), pinkW);
    alpha = max(alpha, max(cyanW, pinkW) * 0.48);

    // 外缘发丝线
    float hair = smoothstep(1.8, 0.0, abs(d + 0.7));
    col = mix(col, float3(1.0, 1.0, 1.0), hair * mix(0.45, 0.30, uDark));
    alpha = max(alpha, hair * 0.5);

    float outA = clamp(alpha, 0.0, 1.0) * coverage;
    float3 outC = clamp(col, 0.0, 1.0) * outA;
    return half4(half3(outC), half(outA));
}
"""
    }
}
