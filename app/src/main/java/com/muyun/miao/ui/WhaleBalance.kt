// 余额悬浮气泡 + 大肥鱼桌宠（用户上传原图透明底精灵：画风与原图完全一致）：
// v0.1.20 余额显示优化：
// - 整体收紧到 46dp 高的紧凑一行（原先 90dp 且桌宠向上溢出遮住消息文字），不再压住聊天气泡
// - 余额与「本轮消耗」合并为单行胶囊：¥5.08 · -¥0.0175（去掉「本轮消耗」长文案，窄一半）
// - 桌宠缩到 32×42 / 40×44，站在胶囊左侧/沿底部走动（不再向上溢出到消息区）
// - 保留点击互动（换开心素材弹跳说话 + 泡泡/爱心 + 收起本轮消耗红字）
package com.muyun.miao.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

private val WhaleBarWidth = 208.dp
// v0.1.20：整体高度 90dp → 46dp，桌宠与胶囊都落在同一行内，不再向上溢出遮挡对话
private val WhaleBarHeight = 46.dp
private val PetIdleHeight = 42.dp
private val PetIdleWidth = 32.dp
private val PetHappyHeight = 44.dp
private val PetHappyWidth = 40.dp

/** 开心原图中嘴巴中心在精灵内的归一化坐标（0–1，经网格核对）。 */
private const val MouthNormX = 0.49f
private const val MouthNormY = 0.555f

/**
 * 聊天输入框右上方的余额悬浮条：
 * 气泡内单行显示「¥金额 · 本轮消耗（红色小字）」，气泡宽度随文字自适应；左侧为可互动的大肥鱼桌宠。
 */
@Composable
fun WhaleBalanceBar(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val local = state.engineMode == EngineMode.LOCAL
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    val balanceLabel = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "¥ —"
        state.balanceLoading && state.balance == null -> "¥ …"
        state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency)
        else -> "¥ —"
    }
    // 单行紧凑显示：只保留红色负号金额（去掉「本轮消耗」长文案，避免胶囊过宽遮住消息）
    val costLabel = turnCost?.let {
        "-${CostEstimator.formatCost(it.cost, it.currency)}"
    }
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("点右上角云端胶囊去配置吧～", "大肥鱼：还没有 API Key 呢", "配好之后我帮你盯余额～")
        else -> listOf("噗噜噗噜～", "余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        WhaleBalancePet(
            balanceLabel = balanceLabel,
            costLabel = costLabel,
            local = local,
            bubbleLines = bubbleLines,
            onTapAction = onDismissCost,
        )
    }
}

@Composable
private fun WhaleBalancePet(
    balanceLabel: String,
    costLabel: String?,
    local: Boolean,
    bubbleLines: List<String>,
    onTapAction: () -> Unit,
) {
    val palette = MiaoColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var bubble by remember { mutableStateOf<String?>(null) }
    var talking by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var frameMs by remember { mutableLongStateOf(0L) }
    var walkStart by remember { mutableLongStateOf(0L) }
    var talkStart by remember { mutableLongStateOf(0L) }
    var talkGen by remember { mutableIntStateOf(0) }
    var capSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }

    val barWpx = with(density) { WhaleBarWidth.toPx() }
    val barHpx = with(density) { WhaleBarHeight.toPx() }
    val dpPx = with(density) { 1.dp.toPx() }
    val petIdleH = with(density) { PetIdleHeight.toPx() }
    val petIdleW = with(density) { PetIdleWidth.toPx() }
    val petHappyH = with(density) { PetHappyHeight.toPx() }
    val petHappyW = with(density) { PetHappyWidth.toPx() }
    val capWpx = if (capSize.width > 0) capSize.width.toFloat() else 92f * dpPx
    val capHpx = if (capSize.height > 0) capSize.height.toFloat() else 30f * dpPx
    val capLeft = barWpx - capWpx
    val capTop = barHpx - 2f * dpPx - capHpx

    // 走动/说话/休息的锚点（实际像素）：全部贴底，不再向上溢出遮挡消息文字
    val restLeft = (capLeft - petIdleW + 4f * dpPx).coerceIn(2f * dpPx, (barWpx - petIdleW - 2f * dpPx).coerceAtLeast(2f * dpPx))
    val restTopBase = (barHpx - petIdleH).coerceAtLeast(0f)
    val walkSpan = (barWpx - petIdleW - 8f * dpPx).coerceAtLeast(0f)
    val walkLeftBase = 4f * dpPx
    val walkTopBase = (barHpx - petIdleH).coerceAtLeast(0f)
    val talkLeft = (capLeft - petHappyW + 14f * dpPx).coerceIn(2f * dpPx, (barWpx - petHappyW - 2f * dpPx).coerceAtLeast(2f * dpPx))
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
        val y = (mouth.y - bh - 8f * dpPx).coerceAtLeast(-52f * dpPx)
        return IntOffset(x.roundToInt(), y.roundToInt())
    }

    // 帧时钟：仅在 offset / graphicsLayer / Canvas 绘制阶段读取，不触发整块重组
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameMs = it / 1_000_000L }
        }
    }
    // 每 9–16 秒沿底部来回走动约 4.8 秒
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(9000L, 16000L))
            if (walking || talking) continue
            walking = true
            walkStart = frameMs
            delay(4800L)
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
            delay(2400L)
            if (talkGen == gen) {
                talking = false
                bubble = null
            }
        }
    }

    // 高度由外层 ComposerTopRow 的 Layout 解除限制后完整测量（46dp），所有元素都落在容器内
    Box(modifier = Modifier.width(WhaleBarWidth).height(WhaleBarHeight)) {
        // ① 休息：站立原图精灵在余额左侧轻晃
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
                            (restTopBase + sin(t * 1.9f) * 1.0f * dpPx).roundToInt().coerceAtLeast(0),
                        )
                    }
                    .size(PetIdleWidth, PetIdleHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        rotationZ = -2f + sin(frameMs / 1000f * 1.3f) * 1.6f
                    },
            )
        }

        // ② 定时走动：沿底边左右来回、小跳、转向（在胶囊后侧穿过）
        if (walking && !talking) {
            Image(
                painter = painterResource(R.drawable.pet_whale_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset {
                        val elapsed = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val period = 2.4f
                        val phase = (elapsed % (period * 2f)) / period
                        val pos = if (phase <= 1f) phase else 2f - phase
                        val hop = abs(sin(elapsed * 7.5f)) * 1.6f * dpPx
                        IntOffset(
                            (walkLeftBase + pos * walkSpan).roundToInt(),
                            (walkTopBase - hop).roundToInt().coerceAtLeast(0),
                        )
                    }
                    .size(PetIdleWidth, PetIdleHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        val elapsed = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val phase = (elapsed % 4.8f) / 2.4f
                        scaleX = if (phase <= 1f) 1f else -1f
                        rotationZ = sin(elapsed * 7.5f) * 2.6f
                    },
            )
        }

        // ③ 互动说话：开心张嘴原图精灵弹跳（画风与原图一致）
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
                        rotationZ = sin(elapsed * 6f) * 2.2f
                        val s = 1f + 0.025f * sin(elapsed * 12f)
                        scaleX = s
                        scaleY = 1f + 0.02f * abs(sin(elapsed * 12f))
                    },
            )
        }

        // ④ 余额气泡：单行胶囊（余额 + 本轮消耗红字），宽度随文字长度自适应
        val capsuleShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 2.dp)
                .animateContentSize(
                    animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
                )
                .onSizeChanged { capSize = it }
                .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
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
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = balanceLabel,
                    color = if (local) palette.success else palette.text,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (costLabel != null) {
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(10.dp)
                            .background(palette.hairline),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = costLabel,
                        color = palette.danger,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ⑤ 气泡尾巴（指向嘴巴）+ 嘴巴周围冒出的小泡泡 / 爱心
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
                    moveTo(o.x + bw / 2f - 5f * u, o.y + bh - 1.5f * u)
                    lineTo(o.x + bw / 2f + 5f * u, o.y + bh - 1.5f * u)
                    lineTo(mouth.x, mouth.y - 2f * u)
                    close()
                }
                drawPath(tail, palette.surface.copy(alpha = 0.97f))
                drawPath(tail, palette.primary.copy(alpha = 0.22f), style = Stroke(width = 1f * u))
            }
            if (talking && elapsed < 2.35f) {
                for (i in 0 until 5) {
                    val lt = elapsed - i * 0.14f
                    if (lt in 0f..1.2f) {
                        val q = lt / 1.2f
                        val dir = if (i % 2 == 0) -1f else 1f
                        val ang = dir * (0.50f + i * 0.10f)
                        val dist = (4f * u + q * 18f * u)
                        val bx = mouth.x + sin(ang) * dist
                        val by = mouth.y - cos(ang) * dist * 0.82f
                        val alpha = ((1f - q) * 0.9f).coerceIn(0f, 1f)
                        val r = (1.6f + q * 1.8f) * u
                        if (i == 2) {
                            drawHeart(Offset(bx, by), r * 1.5f, Color(0xFFFF86AC).copy(alpha = alpha))
                        } else {
                            drawCircle(Color(0xFF8FD0FF).copy(alpha = alpha * 0.9f), r, Offset(bx, by))
                            drawCircle(Color.White.copy(alpha = alpha * 0.75f), r * 0.36f, Offset(bx - r * 0.3f, by - r * 0.3f))
                        }
                    }
                }
            }
        }

        // ⑥ 主台词气泡（位置跟随嘴巴，带指向嘴巴的尾巴）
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
                    .widthIn(max = 160.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface.copy(alpha = 0.97f))
                    .border(1.dp, palette.primary.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = bubble.orEmpty(),
                    color = palette.text,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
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
