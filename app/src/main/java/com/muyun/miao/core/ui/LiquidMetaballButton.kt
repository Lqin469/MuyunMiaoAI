package com.muyun.miao.core.ui

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * v0.6.4：Metaball 按钮 · 水滴拉丝融合（对齐参考页 `web/liquid-glass`）。
 *
 * - 图标水滴圆 + 按钮本体圆角矩形 + 拉丝胶囊是三个 SDF，经 smooth-min 融成一体；
 * - 悬停 / 聚焦 / 按下时 uMerge 0→1（spring 平滑），水滴拉丝被“吸”进按钮本体；
 * - 图标与文字都在顶层 Compose（DOM 等价物），不进入折射/融合画布；
 * - API < 33 或着色器创建失败：回退为原液态主按钮（渐变 + 玻璃高光），不影响功能。
 */
@Composable
fun LiquidMetaballButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = MiaoColors.current
    val renderer = remember { MetaballRenderer() }
    if (!palette.glassLiquid || !renderer.ok) {
        LegacyMetaballFallback(text, icon, onClick, modifier, enabled)
        return
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val engaged = enabled && (pressed || focused || hovered)
    val merge by animateFloatAsState(
        targetValue = if (engaged) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 300f),
        label = "metaballMerge",
    )

    Box(
        modifier = modifier
            .height(52.dp)
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        // Layer 2：WebGL/AGSL 等效的 SDF Metaball 光学层（不画文字/图标）
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@Canvas
            val iconR = 15.dp.toPx()
            val iconX = 22.dp.toPx()
            val iconY = h * 0.5f
            val bodyLeft = 42.dp.toPx()
            val bodyH = 44.dp.toPx()
            val bodyTop = (h - bodyH) * 0.5f
            val bodyW = (w - bodyLeft).coerceAtLeast(1f)
            renderer.draw(this, w, h, iconX, iconY, iconR, bodyLeft, bodyTop, bodyW, bodyH, merge, palette, enabled)
        }
        // Layer 3：独立顶层文字 / 图标（保持锐利）
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(42.dp))
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    color = Color.White.copy(alpha = if (enabled) 1f else 0.6f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.6f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = 13.dp)
                .size(18.dp),
        )
    }
}

/** API < 33 / 无 AGSL 时的回退：沿用液态主按钮（渐变胶囊 + 图标 + 文字）。 */
@Composable
private fun LegacyMetaballFallback(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    val background = if (enabled) liquidPrimaryBrush(palette) else androidx.compose.ui.graphics.SolidColor(palette.text.copy(alpha = 0.10f))
    Box(
        modifier = modifier
            .height(52.dp)
            .pressable(onClick = onClick, shape = shape, enabled = enabled, scaleDown = 0.97f)
            .background(background, shape)
            .glassAccent(shape, palette, enabled),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) Color.White else palette.textFaint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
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

/** 单按钮的 AGSL Metaball 渲染器（remember 一次，失败自动回退）。 */
private class MetaballRenderer {
    var ok: Boolean = false
        private set
    private var shader: RuntimeShader? = null
    private var paint: Paint? = null

    init {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val s = RuntimeShader(METABALL_AGSL)
                shader = s
                paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    isFilterBitmap = true
                    shader = s
                }
                ok = true
            } catch (t: Throwable) {
                android.util.Log.w("LiquidGlass", "AGSL metaball init failed, fallback to primary button", t)
                ok = false
            }
        }
    }

    fun draw(
        scope: DrawScope,
        w: Float,
        h: Float,
        iconX: Float,
        iconY: Float,
        iconR: Float,
        bodyLeft: Float,
        bodyTop: Float,
        bodyW: Float,
        bodyH: Float,
        merge: Float,
        palette: MiaoPalette,
        enabled: Boolean,
    ) {
        val s = shader ?: return
        val p = paint ?: return
        val top = lerp(palette.primary, Color.White, 0.34f)
        val bottom = lerp(palette.primaryDeep, Color.Black, 0.06f)
        val topA = top.toArgb()
        val botA = bottom.toArgb()
        fun r(a: Int) = ((a shr 16) and 0xFF) / 255f
        fun g(a: Int) = ((a shr 8) and 0xFF) / 255f
        fun b(a: Int) = (a and 0xFF) / 255f
        try {
            s.setFloatUniform("uSize", w, h)
            s.setFloatUniform("uIcon", iconX, iconY)
            s.setFloatUniform("uIconR", iconR)
            s.setFloatUniform("uBody", bodyLeft, bodyTop)
            s.setFloatUniform("uBodySize", bodyW, bodyH)
            s.setFloatUniform("uMerge", merge.coerceIn(0f, 1f))
            s.setFloatUniform("uColorA", r(topA), g(topA), b(topA), 1f)
            s.setFloatUniform("uColorB", r(botA), g(botA), b(botA), 1f)
            s.setFloatUniform("uAlpha", if (enabled) 1f else 0.5f)
        } catch (t: Throwable) {
            ok = false
            return
        }
        scope.drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, p)
        }
    }

    private companion object {
        const val METABALL_AGSL = """
uniform float2 uSize;
uniform float2 uIcon;
uniform float uIconR;
uniform float2 uBody;
uniform float2 uBodySize;
uniform float uMerge;
uniform float4 uColorA;
uniform float4 uColorB;
uniform float uAlpha;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0, 0.0))) - r;
}

float sdCapsule(float2 p, float2 a, float2 b, float r) {
    float2 pa = p - a;
    float2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-4), 0.0, 1.0);
    return length(pa - ba * h) - r;
}

float smin(float a, float b, float k) {
    if (k < 1e-3) return min(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float bodyRadius() {
    return min(uBodySize.y * 0.5 - 0.5, uBodySize.x * 0.5);
}

float field(float2 p) {
    float2 bodyCenter = uBody + uBodySize * 0.5;
    float dBtn = sdRoundBox(p - bodyCenter, uBodySize * 0.5 - 0.5, bodyRadius());
    float dIcon = length(p - uIcon) - uIconR;
    float k = mix(1.0, max(uIconR * 1.25, 18.0), uMerge);
    float dPair = mix(min(dBtn, dIcon), smin(dBtn, dIcon, k), smoothstep(0.0, 0.35, uMerge));
    // 拉丝胶囊：从图标水滴中心伸入按钮本体左内侧
    float2 anchor = float2(uBody.x + min(bodyRadius() * 0.85, uBodySize.x * 0.5), uIcon.y);
    float bridgeR = uIconR * (0.22 + 0.66 * uMerge);
    float dBridge = sdCapsule(p, uIcon, anchor, bridgeR);
    float gate = smoothstep(0.04, 0.70, uMerge);
    dBridge += (1.0 - gate) * 140.0;
    return smin(dPair, dBridge, max(k, 7.0 * gate));
}

half4 main(float2 fragCoord) {
    float d = field(fragCoord);
    float cov = smoothstep(0.9, -0.9, d);
    if (cov <= 0.001) {
        return half4(0.0, 0.0, 0.0, 0.0);
    }
    float e = 1.0;
    float gx = field(fragCoord + float2(e, 0.0)) - field(fragCoord - float2(e, 0.0));
    float gy = field(fragCoord + float2(0.0, e)) - field(fragCoord - float2(0.0, e));
    float2 n = normalize(float2(gx, gy) + float2(1e-5, 0.0));

    float bevel = max(uIconR * 1.15, 8.0);
    float t = clamp(-d / bevel, 0.0, 1.0);
    float bend = pow(1.0 - t, 1.4);

    // 本体主色渐变（上亮下深）
    float gyMix = clamp((fragCoord.y - uBody.y) / max(uBodySize.y, 1.0), 0.0, 1.0);
    float3 col = mix(uColorA.rgb, uColorB.rgb, gyMix);

    // 左上斜向镜面光泽（偏边缘更亮，中心保持饱满主色）
    float diag = clamp(1.0 - (fragCoord.x + fragCoord.y) / max(uSize.x + uSize.y, 1.0), 0.0, 1.0);
    float sheen = pow(diag, 2.0) * 0.30 * smoothstep(0.95, 0.0, t);
    col = mix(col, float3(1.0, 1.0, 1.0), sheen);

    // 菲涅尔高光描边
    float rim = pow(1.0 - t, 2.4);
    float2 L = normalize(float2(-0.55, -0.84));
    float spec = pow(max(dot(n, L), 0.0), 5.0) * rim;
    float hi = clamp(rim * 0.16 + spec * 0.9, 0.0, 0.92);
    col = mix(col, float3(1.0, 1.0, 1.0), hi);
    float alpha = max(cov, hi);

    // RGB 棱镜色散细边：左上偏青蓝、右下偏粉红
    float shift = n.x * 0.62 + n.y * 0.78;
    float cyanW = clamp(-shift, 0.0, 1.0) * rim * 0.55;
    float pinkW = clamp(shift, 0.0, 1.0) * rim * 0.50;
    col = mix(col, float3(0.39, 0.90, 1.0), cyanW);
    col = mix(col, float3(1.0, 0.60, 0.85), pinkW);

    // 外缘发丝线
    float hair = smoothstep(1.8, 0.0, abs(d + 0.7));
    col = mix(col, float3(1.0, 1.0, 1.0), hair * 0.42);

    float outA = cov * uAlpha;
    float3 outC = clamp(col, 0.0, 1.0) * outA;
    return half4(half3(outC), half(outA));
}
"""
    }
}
