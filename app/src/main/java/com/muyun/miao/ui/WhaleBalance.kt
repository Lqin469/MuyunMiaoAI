// 余额悬浮气泡 + 大肥鱼桌宠（用户上传原图透明底精灵：画风与原图完全一致）：
// v0.1.22 调整：桌宠缩小、余额气泡缩小；桌宠大部分时间待在余额气泡左侧，定时沿聊天输入框上沿全宽走动。
package com.muyun.miao.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.R
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val WhaleBarHeight = 40.dp
private val PetIdleHeight = 36.dp
private val PetIdleWidth = 30.dp
private val PetHappyHeight = 44.dp
private val PetHappyWidth = 36.dp

/** 开心原图中嘴巴中心在精灵内的归一化坐标（0–1，经网格核对）。 */
private const val MouthNormX = 0.49f
private const val MouthNormY = 0.555f

/**
 * 聊天输入框上方的余额条（v0.1.22）：
 * 气泡更小更紧凑，桌宠缩小后长待在余额左侧，偶尔沿输入框上沿全宽来回走动；点击可互动说话。
 */
@Composable
fun WhaleBalanceBar(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    onRefreshBalance: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val local = state.engineMode == EngineMode.LOCAL
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    val balanceLabel = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "¥ —"
        state.balanceLoading && state.balance == null -> "¥ …"
        state.balanceLoading && state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency) + " ↻"
        state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency)
        else -> "¥ —"
    }
    val costLabel = turnCost?.let {
        "本轮 -${CostEstimator.formatCost(it.cost, it.currency)}"
    }
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("点右上角云端胶囊去配置吧～", "大肥鱼：还没有 API Key 呢", "配好之后我帮你盯余额～")
        else -> listOf("噗噜噗噜～", "余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    WhaleBalancePet(
        balanceLabel = balanceLabel,
        costLabel = costLabel,
        local = local,
        bubbleLines = bubbleLines,
        onTapAction = onDismissCost,
        onRefreshAction = onRefreshBalance,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun WhaleBalancePet(
    balanceLabel: String,
    costLabel: String?,
    local: Boolean,
    bubbleLines: List<String>,
    onTapAction: () -> Unit,
    onRefreshAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 余额气泡 Q 弹缩放（点击刷新余额时：先压缩再弹性回弹）
    val bubbleBounce = remember { Animatable(1f) }
    fun playBubbleBounce() {
        scope.launch {
            bubbleBounce.animateTo(0.84f, animationSpec = tween(60))
            bubbleBounce.animateTo(1f, animationSpec = spring(dampingRatio = 0.32f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    var bubble by remember { mutableStateOf<String?>(null) }
    var talking by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var frameMs by remember { mutableLongStateOf(0L) }
    var walkStart by remember { mutableLongStateOf(0L) }
    var talkStart by remember { mutableLongStateOf(0L) }
    var talkGen by remember { mutableIntStateOf(0) }
    var capSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val dpPx = with(density) { 1.dp.toPx() }
    val barWpx = if (containerSize.width > 0) containerSize.width.toFloat() else with(density) { 240.dp.toPx() }
    val barHpx = with(density) { WhaleBarHeight.toPx() }
    val petIdleH = with(density) { PetIdleHeight.toPx() }
    val petIdleW = with(density) { PetIdleWidth.toPx() }
    val petHappyH = with(density) { PetHappyHeight.toPx() }
    val petHappyW = with(density) { PetHappyWidth.toPx() }
    val capWpx = if (capSize.width > 0) capSize.width.toFloat() else 86f * dpPx
    val capHpx = if (capSize.height > 0) capSize.height.toFloat() else 28f * dpPx
    val capLeft = barWpx - capWpx
    val capBottom = barHpx - 2f * dpPx
    val capTop = capBottom - capHpx

    // 长待在余额气泡左侧（紧贴气泡，脚踩输入框上沿）
    val restLeft = (capLeft - petIdleW + 3f * dpPx).coerceIn(2f * dpPx, (barWpx - petIdleW - 2f * dpPx).coerceAtLeast(2f * dpPx))
    val restTopBase = (barHpx - petIdleH).coerceAtLeast(0f)
    // 偶尔沿整个输入框上沿（全宽）来回走动
    val walkSpan = (barWpx - petIdleW - 8f * dpPx).coerceAtLeast(0f)
    val walkLeftBase = 4f * dpPx
    val walkTopBase = (barHpx - petIdleH).coerceAtLeast(0f)
    // 互动说话：仍在余额旁边弹跳
    val talkLeft = (capLeft - petHappyW + 8f * dpPx).coerceIn(2f * dpPx, (barWpx - petHappyW - 2f * dpPx).coerceAtLeast(2f * dpPx))
    val talkTopBase = (barHpx - petHappyH).coerceAtLeast(0f)

    fun mouthPosition(): Offset {
        val elapsed = ((frameMs - talkStart) / 1000f).coerceAtLeast(0f)
        val bounce = if (talking) abs(sin(elapsed * 6f)) * 3f * dpPx else 0f
        return Offset(
            talkLeft + MouthNormX * petHappyW,
            talkTopBase - bounce + MouthNormY * petHappyH,
        )
    }

    fun bubbleOffset(): IntOffset {
        val mouth = mouthPosition()
        val bw = bubbleSize.width.toFloat()
        val bh = bubbleSize.height.toFloat()
        val x = (mouth.x - bw / 2f).coerceIn(0f, (barWpx - bw).coerceAtLeast(0f))
        val y = mouth.y - bh - 6f * dpPx
        return IntOffset(x.roundToInt(), y.roundToInt())
    }

    // 帧时钟：仅在 offset / graphicsLayer / Canvas 绘制阶段读取，不触发整块重组
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameMs = it / 1_000_000L }
        }
    }
    // 长待在余额旁，每 14–26 秒沿输入框上沿走动约 3.6 秒
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(14000L, 26000L))
            if (walking || talking) continue
            walking = true
            walkStart = frameMs
            delay(3600L)
            walking = false
        }
    }

    fun interact() {
        val text = bubbleLines.random()
        bubble = text
        talking = true
        walking = false
        talkStart = frameMs
        bubbleSize = IntSize.Zero
        onTapAction()
        val gen = talkGen + 1
        talkGen = gen
        scope.launch {
            delay(2200L)
            if (talkGen == gen) {
                talking = false
                bubble = null
            }
        }
    }

    Box(
        modifier = modifier
            .height(WhaleBarHeight)
            .onSizeChanged { containerSize = it },
    ) {
        // ① 休息：缩小后的桌宠站在余额气泡左侧轻晃（底部贴在输入框上沿）
        if (!walking && !talking) {
            Image(
                painter = painterResource(R.drawable.pet_whale_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset {
                        val t = frameMs / 1000f
                        IntOffset(
                            restLeft.roundToInt(),
                            (restTopBase + sin(t * 1.9f) * 0.8f * dpPx).roundToInt().coerceAtLeast(0),
                        )
                    }
                    .size(PetIdleWidth, PetIdleHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        rotationZ = -2f + sin(frameMs / 1000f * 1.3f) * 1.4f
                    },
            )
        }

        // ② 定时走动：沿整个聊天输入框上沿左右来回、小跳、转向
        if (walking && !talking) {
            Image(
                painter = painterResource(R.drawable.pet_whale_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset {
                        val elapsed = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val period = 1.8f
                        val phase = (elapsed % (period * 2f)) / period
                        val pos = if (phase <= 1f) phase else 2f - phase
                        val hop = abs(sin(elapsed * 7.5f)) * 1.3f * dpPx
                        IntOffset(
                            (walkLeftBase + pos * walkSpan).roundToInt(),
                            (walkTopBase - hop).roundToInt().coerceAtLeast(0),
                        )
                    }
                    .size(PetIdleWidth, PetIdleHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        val elapsed = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val phase = (elapsed % 3.6f) / 1.8f
                        scaleX = if (phase <= 1f) 1f else -1f
                        rotationZ = sin(elapsed * 7.5f) * 2.2f
                    },
            )
        }

        // ③ 互动说话：开心张嘴精灵在余额旁弹跳
        if (talking) {
            Image(
                painter = painterResource(R.drawable.pet_whale_happy),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset {
                        val elapsed = ((frameMs - talkStart) / 1000f).coerceAtLeast(0f)
                        val bounce = abs(sin(elapsed * 6f)) * 3f * dpPx
                        IntOffset(talkLeft.roundToInt(), (talkTopBase - bounce).roundToInt().coerceAtLeast(0))
                    }
                    .size(PetHappyWidth, PetHappyHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        val elapsed = ((frameMs - talkStart) / 1000f).coerceAtLeast(0f)
                        rotationZ = sin(elapsed * 6f) * 2.0f
                        val s = 1f + 0.02f * sin(elapsed * 12f)
                        scaleX = s
                        scaleY = 1f + 0.018f * abs(sin(elapsed * 12f))
                    },
            )
        }

        // ④ 余额气泡（缩小版）：底部右对齐，宽度随文字自适应
        val capsuleShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 2.dp)
                .animateContentSize(
                    animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
                )
                .onSizeChanged { capSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        playBubbleBounce()
                        onRefreshAction()
                    })
                }
                .graphicsLayer {
                    scaleX = bubbleBounce.value
                    scaleY = bubbleBounce.value
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .shadow(
                    elevation = 3.dp,
                    shape = capsuleShape,
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.14f),
                    spotColor = palette.primary.copy(alpha = 0.10f),
                )
                .clip(capsuleShape)
                .background(palette.surface.copy(alpha = 0.94f))
                .border(1.dp, palette.hairline, capsuleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = balanceLabel,
                    color = if (local) palette.success else palette.text,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (costLabel != null) {
                    Text(
                        text = costLabel,
                        color = palette.danger,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ⑤ 气泡尾巴 + 嘴巴周围小泡泡/爱心
        Canvas(modifier = Modifier.fillMaxSize()) {
            val u = dpPx
            val frame = frameMs
            val elapsed = ((frame - talkStart) / 1000f).coerceAtLeast(0f)
            val mouth = mouthPosition()
            if ((talking || bubble != null) && bubbleSize.width > 0) {
                val o = bubbleOffset()
                val bw = bubbleSize.width.toFloat()
                val bh = bubbleSize.height.toFloat()
                val tail = Path().apply {
                    moveTo(o.x + bw / 2f - 4f * u, o.y + bh - 1.2f * u)
                    lineTo(o.x + bw / 2f + 4f * u, o.y + bh - 1.2f * u)
                    lineTo(mouth.x, mouth.y - 1.6f * u)
                    close()
                }
                drawPath(tail, palette.surface.copy(alpha = 0.97f))
                drawPath(tail, palette.primary.copy(alpha = 0.22f), style = Stroke(width = 0.8f * u))
            }
            if (talking && elapsed < 2.15f) {
                for (i in 0 until 4) {
                    val lt = elapsed - i * 0.14f
                    if (lt in 0f..1.1f) {
                        val q = lt / 1.1f
                        val dir = if (i % 2 == 0) -1f else 1f
                        val ang = dir * (0.50f + i * 0.10f)
                        val dist = (3f * u + q * 15f * u)
                        val bx = mouth.x + sin(ang) * dist
                        val by = mouth.y - cos(ang) * dist * 0.82f
                        val alpha = ((1f - q) * 0.9f).coerceIn(0f, 1f)
                        val r = (1.3f + q * 1.5f) * u
                        if (i == 2) {
                            drawHeart(Offset(bx, by), r * 1.4f, Color(0xFFFF86AC).copy(alpha = alpha))
                        } else {
                            drawCircle(Color(0xFF8FD0FF).copy(alpha = alpha * 0.9f), r, Offset(bx, by))
                            drawCircle(Color.White.copy(alpha = alpha * 0.75f), r * 0.36f, Offset(bx - r * 0.3f, by - r * 0.3f))
                        }
                    }
                }
            }
        }

        // ⑥ 主台词气泡（缩小，跟随嘴巴）
        AnimatedVisibility(
            visible = bubble != null,
            modifier = Modifier.align(Alignment.TopStart),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + scaleIn(
                initialScale = 0.86f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
            ),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + scaleOut(
                targetScale = 0.9f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
            ),
        ) {
            Box(
                modifier = Modifier
                    .offset { bubbleOffset() }
                    .onSizeChanged { bubbleSize = it }
                    .widthIn(max = 138.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface.copy(alpha = 0.97f))
                    .border(1.dp, palette.primary.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = bubble.orEmpty(),
                    color = palette.text,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.55f)
        cubicTo(
            center.x - size * 1.1f, center.y - size * 0.15f,
            center.x - size * 0.45f, center.y - size * 0.95f,
            center.x, center.y - size * 0.3f,
        )
        cubicTo(
            center.x + size * 0.45f, center.y - size * 0.95f,
            center.x + size * 1.1f, center.y - size * 0.15f,
            center.x, center.y + size * 0.55f,
        )
        close()
    }
    drawPath(path, color)
}
