// 参考 dsh-Go 小鲸娘/余额气泡的互动设想，Compose Canvas 独立绘制吉祥物与动画：
// - 余额胶囊缩小显示在聊天输入框右上方；气泡后方小鲸娘趴在余额上
// - 点击余额触发小鲸娘互动（台词气泡 + 开心表情 + 上浮水泡/爱心）
// - 每隔一段时间小鲸娘会爬上余额上方来回走动
package com.muyun.miao.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.model.TurnCost
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoPalette
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.math.abs
import kotlin.math.sin

/**
 * 聊天输入框右上方的余额悬浮条：
 * 左侧展示本轮余额消耗（红色小字，点击可收起）；右侧为缩小的余额胶囊 + 小鲸娘。
 */
@Composable
fun WhaleBalanceBar(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val local = state.engineMode == EngineMode.LOCAL
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId }
    val balanceLabel = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "未配置"
        state.balanceLoading && state.balance == null -> "余额 …"
        state.balance != null -> "余额 ${CostEstimator.formatBalance(state.balance.amount, state.balance.currency)}"
        else -> "余额 —"
    }
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "小鲸娘：本地模式启动！", "蹭蹭～我先在本地陪着你")
        !state.config.isConfigured -> listOf("先去 AI 设置里配置云端吧～", "小鲸娘：还没有 API Key 呢", "点顶部的云端/本地，再点右上角配置～")
        else -> listOf("噗噜噗噜～", "小鲸娘：余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            // 余额气泡 + 小鲸娘（气泡后方）
            WhaleBalanceCapsule(
                balanceLabel = balanceLabel,
                local = local,
                bubbleLines = bubbleLines,
            )
            if (turnCost != null && !local) {
                Spacer(Modifier.height(3.dp))
                TurnCostLine(turnCost = turnCost, onClick = onDismissCost)
            }
        }
    }
}

@Composable
private fun TurnCostLine(
    turnCost: TurnCost,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Column(
        modifier = Modifier
            .pressable(onClick = onClick, shape = RoundedCornerShape(8.dp), scaleDown = 0.96f)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = "本轮消耗 -${CostEstimator.formatCost(turnCost.cost, turnCost.currency)}",
            color = palette.danger,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Text(
            text = "输入 ${turnCost.inputTokens} / 输出 ${turnCost.outputTokens} · 点击收起",
            color = palette.danger.copy(alpha = 0.68f),
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WhaleBalanceCapsule(
    balanceLabel: String,
    local: Boolean,
    bubbleLines: List<String>,
) {
    val palette = MiaoColors.current
    val scope = rememberCoroutineScope()
    var bubble by remember { mutableStateOf<String?>(null) }
    var frameTime by remember { mutableLongStateOf(0L) }
    var interactionStart by remember { mutableLongStateOf(-10_000L) }
    var walking by remember { mutableStateOf(false) }

    // 帧时钟：仅驱动小鲸娘画布重绘
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameTime = it / 1_000_000L }
        }
    }
    // 每隔一段时间爬上余额来回走动
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(9000L, 16000L))
            if (!walking) {
                walking = true
                delay(5200L)
                walking = false
            }
        }
    }

    fun triggerInteraction() {
        val text = bubbleLines.random()
        bubble = text
        interactionStart = frameTime
        scope.launch {
            delay(2300L)
            if (bubble == text) bubble = null
        }
    }

    // 外层固定尺寸：上方留出互动气泡位置，下方为小鲸娘 + 余额胶囊
    Box(
        modifier = Modifier.width(154.dp).height(72.dp),
    ) {
        // 小鲸娘画布：置于余额胶囊后方（先绘制，后被胶囊遮住下半身）
        Canvas(modifier = Modifier.fillMaxWidth().height(72.dp)) {
            val u = 1.dp.toPx()
            val pillW = 108.dp.toPx()
            val pillH = 28.dp.toPx()
            val pillLeft = size.width - pillW
            val pillTop = size.height - pillH
            val t = frameTime / 1000f
            val interactingElapsed = (frameTime - interactionStart) / 1000f
            val happy = interactingElapsed in 0f..1.8f

            val mascotW = 26.dp.toPx()
            val cx: Float
            val baseY: Float
            val facing: Float
            if (walking) {
                val span = pillW - mascotW - 4 * u
                val period = 2.4f
                val phase = (t % (period * 2f)) / period // 0..2
                val pos = if (phase <= 1f) phase else 2f - phase // 三角波来回
                cx = pillLeft + 2 * u + pos * span + mascotW / 2f
                facing = if (phase <= 1f) 1f else -1f
                baseY = pillTop - abs(sin(t * 8f)) * 2.4f * u + 1 * u
            } else {
                cx = pillLeft + 20 * u
                facing = 1f
                baseY = pillTop + 11 * u + sin(t * 2.1f) * 1.2f * u
            }
            drawWhaleGirl(
                cx = cx,
                baseY = baseY,
                facing = facing,
                happy = happy,
                t = t,
                walking = walking,
            )
            // 互动水泡 / 爱心
            if (interactingElapsed in 0f..1.6f) {
                val progress = interactingElapsed / 1.6f
                val originX = cx - 6 * u
                val originY = baseY - 32 * u
                repeat(3) { i ->
                    val delayFactor = i * 0.14f
                    val p = (progress - delayFactor).coerceIn(0f, 1f)
                    if (p > 0f) {
                        val alpha = (1f - p) * 0.9f
                        val rise = p * 24 * u
                        val drift = sin((p + i) * 6f) * 4 * u
                        val bx = originX + (i - 1) * 9 * u + drift
                        val by = originY - rise + (i * 2) * u
                        val r = (2.2f + i * 0.5f) * u * (0.8f + p * 0.3f)
                        if (i == 1) {
                            drawHeart(Offset(bx, by), r * 1.4f, Color(0xFFFF7FA6).copy(alpha = alpha))
                        } else {
                            drawCircle(color = Color(0xFF8FD0FF).copy(alpha = alpha), radius = r, center = Offset(bx, by))
                            drawCircle(
                                color = Color.White.copy(alpha = alpha * 0.7f),
                                radius = r * 0.32f,
                                center = Offset(bx - r * 0.3f, by - r * 0.3f),
                            )
                        }
                    }
                }
            }
        }

        // 余额胶囊（在鲸娘前方，遮住趴着时的下半身）
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 2.dp)
                .width(108.dp)
                .height(28.dp)
                .pointerInput(balanceLabel) {
                    detectTapGestures(onTap = { triggerInteraction() })
                }
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(999.dp),
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.16f),
                    spotColor = palette.primary.copy(alpha = 0.10f),
                )
                .clip(RoundedCornerShape(999.dp))
                .background(palette.surface.copy(alpha = 0.94f))
                .border(1.dp, palette.hairline, RoundedCornerShape(999.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = balanceLabel,
                color = if (local) palette.success else palette.text,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        // 互动气泡（点击余额时出现，位于余额上方偏右）
        AnimatedVisibility(
            visible = bubble != null,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
            ) + slideInVertically(tween(MiaoMotion.QUICK_MS)) { it / 4 },
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + scaleOut(
                targetScale = 0.9f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
            ),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface.copy(alpha = 0.97f))
                    .border(1.dp, palette.primary.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    text = bubble.orEmpty(),
                    color = palette.text,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 自绘小鲸娘（约 30dp 高）：鲸鱼兜帽 + 蓝发 + 白肚兜 + 小尾巴，趴在余额上/在余额上走动。
 * baseY 为脚底位置；facing=±1 控制朝向。
 */
private fun DrawScope.drawWhaleGirl(
    cx: Float,
    baseY: Float,
    facing: Float,
    happy: Boolean,
    t: Float,
    walking: Boolean,
) {
    val u = 1.dp.toPx()
    val whaleBlue = Color(0xFF7FB6F5)
    val whaleLight = Color(0xFFA9D4FF)
    val hairBlue = Color(0xFF5B86DD)
    val skin = Color(0xFFFFE4D5)
    val ink = Color(0xFF2B3A55)
    val blush = Color(0xFFFF8CA8)

    scale(scaleX = facing, scaleY = 1f, pivot = Offset(cx, baseY)) {
        // 小尾巴（身后左侧）
        val tail = Path().apply {
            moveTo(-7 * u, -9 * u)
            cubicTo(-13 * u, -14 * u, -17 * u, -9 * u, -15 * u, -5 * u)
            cubicTo(-13 * u, -2 * u, -9 * u, -4 * u, -7 * u, -6 * u)
            close()
        }
        drawPath(tail, whaleBlue)

        // 身体（鲸鱼兜帽圆滚滚）
        drawOval(
            color = whaleBlue,
            topLeft = Offset(-9.5f * u, -24 * u),
            size = Size(19 * u, 20 * u),
        )
        // 白色肚兜
        drawOval(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = Offset(-5.5f * u, -13 * u),
            size = Size(11 * u, 10 * u),
        )
        // 小手（搭在余额上）
        drawCircle(color = whaleLight, radius = 2.2f * u, center = Offset(-9 * u, -10 * u))
        drawCircle(color = whaleLight, radius = 2.2f * u, center = Offset(9 * u, -10 * u))

        // 小脚（走路时交替抬起）
        val step = if (walking) sin(t * 9f) * 1.6f * u else 0f
        drawOval(color = hairBlue, topLeft = Offset(-6 * u, -3 * u - step), size = Size(5.5f * u, 3.4f * u))
        drawOval(color = hairBlue, topLeft = Offset(1.5f * u, -3 * u + step), size = Size(5.5f * u, 3.4f * u))

        // 脸
        drawCircle(color = skin, radius = 8.2f * u, center = Offset(0f, -18.5f * u))

        // 蓝色头发（刘海半圆 + 两侧发丝）
        drawArc(
            color = hairBlue,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(-8.8f * u, -27.2f * u),
            size = Size(17.6f * u, 16.5f * u),
        )
        drawOval(color = hairBlue, topLeft = Offset(-10 * u, -22 * u), size = Size(3.6f * u, 8 * u))
        drawOval(color = hairBlue, topLeft = Offset(6.4f * u, -22 * u), size = Size(3.6f * u, 8 * u))

        // 鲸鱼兜帽（头顶小鲸鱼帽 + 小水柱 + 侧鳍）
        drawOval(color = whaleLight, topLeft = Offset(-7.5f * u, -31.5f * u), size = Size(15 * u, 10 * u))
        drawOval(color = whaleBlue, topLeft = Offset(-10.5f * u, -27 * u), size = Size(4.5f * u, 2.8f * u))
        drawOval(color = whaleBlue, topLeft = Offset(6f * u, -27 * u), size = Size(4.5f * u, 2.8f * u))
        // 小水柱
        drawCircle(color = Color(0xFF8FD0FF), radius = 1.2f * u, center = Offset(-1 * u, -34 * u))
        drawCircle(color = Color(0xFFB7E2FF), radius = 0.9f * u, center = Offset(2 * u, -35.5f * u))

        // 眼睛：开心时弯成 ^ ^，平时眨眼
        val blinking = !happy && (t % 3.8f) < 0.13f
        if (happy) {
            drawArc(
                color = ink, startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(-5.2f * u, -20.3f * u), size = Size(3.4f * u, 2.6f * u),
                style = Stroke(width = 1.2f * u, cap = StrokeCap.Round),
            )
            drawArc(
                color = ink, startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(1.8f * u, -20.3f * u), size = Size(3.4f * u, 2.6f * u),
                style = Stroke(width = 1.2f * u, cap = StrokeCap.Round),
            )
        } else if (blinking) {
            drawLine(ink, Offset(-4.6f * u, -18.6f * u), Offset(-2f * u, -18.6f * u), strokeWidth = 1.2f * u, cap = StrokeCap.Round)
            drawLine(ink, Offset(2f * u, -18.6f * u), Offset(4.6f * u, -18.6f * u), strokeWidth = 1.2f * u, cap = StrokeCap.Round)
        } else {
            drawCircle(color = ink, radius = 1.45f * u, center = Offset(-3.2f * u, -18.6f * u))
            drawCircle(color = ink, radius = 1.45f * u, center = Offset(3.2f * u, -18.6f * u))
            drawCircle(color = Color.White, radius = 0.5f * u, center = Offset(-2.8f * u, -19.1f * u))
            drawCircle(color = Color.White, radius = 0.5f * u, center = Offset(3.6f * u, -19.1f * u))
        }

        // 腮红 & 嘴巴
        drawCircle(color = blush.copy(alpha = 0.45f), radius = 1.5f * u, center = Offset(-5.4f * u, -16 * u))
        drawCircle(color = blush.copy(alpha = 0.45f), radius = 1.5f * u, center = Offset(5.4f * u, -16 * u))
        if (happy) {
            drawArc(
                color = Color(0xFFC0576B), startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(-1.8f * u, -16.6f * u), size = Size(3.6f * u, 2.4f * u),
                style = Stroke(width = 1.05f * u, cap = StrokeCap.Round),
            )
        } else {
            drawLine(
                Color(0xFFC0576B),
                Offset(-1.2f * u, -15.6f * u),
                Offset(1.2f * u, -15.6f * u),
                strokeWidth = 1.0f * u,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.55f)
        cubicTo(center.x - size * 1.1f, center.y - size * 0.15f, center.x - size * 0.45f, center.y - size * 0.95f, center.x, center.y - size * 0.3f)
        cubicTo(center.x + size * 0.45f, center.y - size * 0.95f, center.x + size * 1.1f, center.y - size * 0.15f, center.x, center.y + size * 0.55f)
        close()
    }
    drawPath(path, color)
}
