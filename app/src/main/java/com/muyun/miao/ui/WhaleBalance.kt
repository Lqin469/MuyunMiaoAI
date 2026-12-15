// 余额悬浮气泡 + 大肥鱼桌宠（根据用户上传的鲸娘女仆参考图，用 Compose Canvas 重新绘制整套矢量桌宠）：
// - 余额胶囊宽度随文字长度自适应，只显示货币符号（¥）不显示「余额」字样；本轮消耗红字并入同一气泡
// - 桌宠三态：趴姿休息（Lie）/ 定时爬上余额来回走动（Walk）/ 点击开心说话（Talk）
// - 点击互动时：嘴巴开合说话，气泡与小泡泡从嘴巴周围冒出、主台词气泡带指向嘴巴的尾巴
package com.muyun.miao.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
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

private val WhaleBarWidth = 200.dp
private val WhaleBarHeight = 104.dp

private enum class MascotPose { Lie, Walk, Talk }

/**
 * 聊天输入框右上方的余额悬浮条：
 * 气泡内显示「¥金额 + 本轮消耗（红色小字）」，气泡宽度随文字自适应；上方/后方为可互动的大肥鱼桌宠。
 */
@Composable
fun WhaleBalanceBar(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val local = state.engineMode == EngineMode.LOCAL
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    // 只显示货币符号，不显示「余额」两个字
    val balanceLabel = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "¥ —"
        state.balanceLoading && state.balance == null -> "¥ …"
        state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency)
        else -> "¥ —"
    }
    val costLabel = turnCost?.let {
        "本轮消耗 -${CostEstimator.formatCost(it.cost, it.currency)}"
    }
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("点右上角云端胶囊去配置吧～", "大肥鱼：还没有 API Key 呢", "配好之后我帮你盯余额～")
        else -> listOf("噗噜噗噜～", "余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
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
    val capWpx = if (capSize.width > 0) capSize.width.toFloat() else 92.dp.value * dpPx
    val capHpx = if (capSize.height > 0) capSize.height.toFloat() else 34.dp.value * dpPx
    val capLeft = barWpx - capWpx
    val capTop = barHpx - 2f * dpPx - capHpx
    val mouthX = capLeft + 31f * dpPx
    val mouthY = capTop - 33f * dpPx

    // 帧时钟：仅在 Canvas 绘制阶段读取，不驱动整块重组
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameMs = it / 1_000_000L }
        }
    }
    // 每隔 9–16 秒爬上余额上沿来回走动约 4.8 秒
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

    Box(modifier = Modifier.width(WhaleBarWidth).height(WhaleBarHeight)) {
        // ① 桌宠画布（在余额气泡后方；下半身被气泡上沿遮住，像趴在/站在余额上）
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) },
        ) {
            val u = dpPx
            val t = frameMs / 1000f
            val frame = frameMs
            val cW = if (capSize.width > 0) capSize.width.toFloat() else 92f * u
            val cH = if (capSize.height > 0) capSize.height.toFloat() else 34f * u
            val cLeft = size.width - cW
            val cTop = size.height - 2f * u - cH
            when {
                talking -> {
                    val elapsed = ((frame - talkStart) / 1000f).coerceAtLeast(0f)
                    val bounce = abs(sin(elapsed * 7f)) * 3f * u
                    drawBigFishMaid(
                        cx = cLeft + 31f * u,
                        baseY = cTop + 4f * u - bounce,
                        facing = 1f,
                        t = t,
                        pose = MascotPose.Talk,
                        elapsed = elapsed,
                    )
                }
                walking -> {
                    val elapsed = ((frame - walkStart) / 1000f).coerceAtLeast(0f)
                    val period = 2.4f
                    val phase = (elapsed % (period * 2f)) / period
                    val pos = if (phase <= 1f) phase else 2f - phase
                    val petW = 42f * u
                    val span = (cW - petW - 8f * u).coerceAtLeast(0f)
                    val cx = cLeft + 4f * u + pos * span + petW / 2f
                    val facing = if (phase <= 1f) 1f else -1f
                    val hop = abs(sin(elapsed * 8f)) * 1.5f * u
                    drawBigFishMaid(
                        cx = cx,
                        baseY = cTop + 3f * u - hop,
                        facing = facing,
                        t = t,
                        pose = MascotPose.Walk,
                        elapsed = elapsed,
                    )
                }
                else -> {
                    drawBigFishMaid(
                        cx = cLeft + 31f * u,
                        baseY = cTop + 14f * u,
                        facing = 1f,
                        t = t,
                        pose = MascotPose.Lie,
                        elapsed = t,
                    )
                }
            }
        }

        // ② 余额气泡：宽度随文字长度自适应，符号代替「余额」二字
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
                    elevation = 4.dp,
                    shape = capsuleShape,
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.16f),
                    spotColor = palette.primary.copy(alpha = 0.10f),
                )
                .clip(capsuleShape)
                .background(palette.surface.copy(alpha = 0.95f))
                .border(1.dp, palette.hairline, capsuleShape)
                .padding(horizontal = 12.dp, vertical = if (costLabel != null) 5.dp else 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (costLabel == null) {
                Text(
                    text = balanceLabel,
                    color = if (local) palette.success else palette.text,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = balanceLabel,
                        color = palette.text,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = costLabel,
                        color = palette.danger,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ③ 说话气泡与嘴巴周围冒出的小泡泡（在桌宠与气泡之上）
        val bubblePos = {
            val bw = bubbleSize.width.toFloat()
            val bh = bubbleSize.height.toFloat()
            val x = (mouthX - bw / 2f).coerceIn(0f, (barWpx - bw).coerceAtLeast(0f))
            val y = mouthY - bh - 11f * dpPx
            Offset(x, y)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val u = dpPx
            val frame = frameMs
            val elapsed = ((frame - talkStart) / 1000f).coerceAtLeast(0f)
            // 主气泡尾巴：从气泡底部指向嘴巴
            if (bubble != null && bubbleSize.width > 0) {
                val pos = bubblePos()
                val bw = bubbleSize.width.toFloat()
                val bh = bubbleSize.height.toFloat()
                val tail = Path().apply {
                    moveTo(pos.x + bw / 2f - 5f * u, pos.y + bh - 1.5f * u)
                    lineTo(pos.x + bw / 2f + 5f * u, pos.y + bh - 1.5f * u)
                    lineTo(mouthX, mouthY - 2f * u)
                    close()
                }
                drawPath(tail, palette.surface.copy(alpha = 0.97f))
                drawPath(
                    tail,
                    palette.primary.copy(alpha = 0.22f),
                    style = Stroke(width = 1f * u),
                )
            }
            // 嘴巴周围冒出的气泡 / 爱心（像在说话）
            if (talking && elapsed < 2.35f) {
                for (i in 0 until 5) {
                    val lt = elapsed - i * 0.14f
                    if (lt in 0f..1.2f) {
                        val q = lt / 1.2f
                        val dir = if (i % 2 == 0) -1f else 1f
                        val ang = dir * (0.50f + i * 0.10f)
                        val dist = (4f * u + q * 20f * u)
                        val bx = mouthX + sin(ang) * dist
                        val by = mouthY - cos(ang) * dist * 0.82f
                        val alpha = ((1f - q) * 0.9f).coerceIn(0f, 1f)
                        val r = (1.7f + q * 2.0f) * u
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

        // ④ 主台词气泡（位置跟随嘴巴，带尾巴）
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
                    .offset { IntOffset(bubblePos().x.roundToInt(), bubblePos().y.roundToInt()) }
                    .onSizeChanged { bubbleSize = it }
                    .widthIn(max = 172.dp)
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

// ============================================================
// 大肥鱼桌宠矢量绘制（参考用户素材：蓝发鲸娘女仆 + 白色荷叶头饰 + 鲸鳍耳 + 鲸尾 + 围裙小鲸鱼）
// ============================================================

private fun DrawScope.drawBigFishMaid(
    cx: Float,
    baseY: Float,
    facing: Float,
    t: Float,
    pose: MascotPose,
    elapsed: Float,
) {
    val u = 1.dp.toPx()
    val hair = Color(0xFF7FB2F0)
    val hairDeep = Color(0xFF5A86D8)
    val hairLight = Color(0xFFB7DAFF)
    val skin = Color(0xFFFFE7DA)
    val skinShade = Color(0xFFF6C9B8)
    val navy = Color(0xFF3E4A78)
    val navyDeep = Color(0xFF2F3A63)
    val white = Color(0xFFFDFEFF)
    val apronShade = Color(0xFFEAF1FB)
    val finBlue = Color(0xFF8EC5F6)
    val finDeep = Color(0xFF6BA6E6)
    val ink = Color(0xFF2B3450)
    val iris = Color(0xFF3F63B8)
    val irisLight = Color(0xFF7DA8F2)
    val blush = Color(0xFFFF95AE)
    val mouthDark = Color(0xFF8C3A50)
    val tongue = Color(0xFFFF8CA0)

    val rot = when (pose) {
        MascotPose.Lie -> -7f + sin(t * 1.5f) * 1.2f
        MascotPose.Walk -> sin(elapsed * 6f) * 4.5f
        MascotPose.Talk -> sin(elapsed * 8f) * 2.2f
    }

    withTransform({
        translate(left = cx, top = baseY)
        rotate(degrees = rot, pivot = Offset(0f, -12f * u))
        scale(scaleX = facing, scaleY = 1f, pivot = Offset.Zero)
    }) {
        // 1) 鲸尾（身后左侧，摇摆）
        val wag = when (pose) {
            MascotPose.Lie -> sin(t * 1.8f) * 7f
            MascotPose.Walk -> sin(elapsed * 6f) * 10f
            MascotPose.Talk -> sin(elapsed * 9f) * 12f
        }
        withTransform({ rotate(degrees = wag, pivot = Offset(-8f * u, -16f * u)) }) {
            val tailBody = Path().apply {
                moveTo(-8f * u, -18f * u)
                cubicTo(-16f * u, -20f * u, -23f * u, -21f * u, -25f * u, -27f * u)
                cubicTo(-27f * u, -32f * u, -20f * u, -31f * u, -18f * u, -26f * u)
                cubicTo(-16f * u, -24f * u, -12f * u, -23f * u, -8f * u, -23f * u)
                close()
            }
            drawPath(tailBody, finDeep)
            // 尾鳍两片（鲸尾叶）
            val fluke = Path().apply {
                moveTo(-24f * u, -27f * u)
                cubicTo(-30f * u, -35f * u, -37f * u, -34f * u, -35f * u, -29f * u)
                cubicTo(-33f * u, -26f * u, -27f * u, -25f * u, -24f * u, -27f * u)
                close()
            }
            drawPath(fluke, finBlue)
            val fluke2 = Path().apply {
                moveTo(-23f * u, -27f * u)
                cubicTo(-22f * u, -34f * u, -27f * u, -39f * u, -31f * u, -34f * u)
                cubicTo(-32f * u, -31f * u, -27f * u, -27f * u, -23f * u, -27f * u)
                close()
            }
            drawPath(fluke2, finBlue)
            drawPath(tailBody, finDeep.copy(alpha = 0.35f), style = Stroke(0.8f * u))
        }

        // 2) 后发（深蓝大波浪，垂到肩下）
        drawOval(hairDeep, topLeft = Offset(-17f * u, -62f * u), size = Size(34f * u, 34f * u))
        drawOval(hairDeep, topLeft = Offset(-18.5f * u, -46f * u), size = Size(9f * u, 20f * u))
        drawOval(hairDeep, topLeft = Offset(9.5f * u, -46f * u), size = Size(9f * u, 20f * u))

        // 3) 鲸鳍耳（头两侧的鲸鱼鳍，浅蓝）
        val leftFin = Path().apply {
            moveTo(-14f * u, -50f * u)
            cubicTo(-23f * u, -52f * u, -28f * u, -45f * u, -22f * u, -41f * u)
            cubicTo(-18f * u, -42f * u, -15f * u, -45f * u, -14f * u, -50f * u)
            close()
        }
        drawPath(leftFin, finBlue)
        drawPath(leftFin, finDeep.copy(alpha = 0.4f), style = Stroke(0.8f * u))
        val rightFin = Path().apply {
            moveTo(14f * u, -50f * u)
            cubicTo(23f * u, -52f * u, 28f * u, -45f * u, 22f * u, -41f * u)
            cubicTo(18f * u, -42f * u, 15f * u, -45f * u, 14f * u, -50f * u)
            close()
        }
        drawPath(rightFin, finBlue)
        drawPath(rightFin, finDeep.copy(alpha = 0.4f), style = Stroke(0.8f * u))

        // 4) 小短腿 + 白袜 + 深蓝鞋（走动时交替迈步）
        if (pose != MascotPose.Lie) {
            val step = when (pose) {
                MascotPose.Walk -> sin(elapsed * 8f) * 2.2f * u
                MascotPose.Talk -> sin(elapsed * 6f) * 0.8f * u
                else -> 0f
            }
            // 左腿
            drawOval(skinShade, topLeft = Offset(-7.5f * u, -12f * u - step * 0.3f), size = Size(6f * u, 5f * u))
            drawOval(white, topLeft = Offset(-8f * u, -9f * u - step * 0.3f), size = Size(7f * u, 5f * u))
            drawOval(navyDeep, topLeft = Offset(-9.2f * u, -4.6f * u - step * 0.3f), size = Size(9f * u, 4.4f * u))
            // 右腿
            drawOval(skinShade, topLeft = Offset(1.5f * u, -12f * u + step * 0.3f), size = Size(6f * u, 5f * u))
            drawOval(white, topLeft = Offset(1f * u, -9f * u + step * 0.3f), size = Size(7f * u, 5f * u))
            drawOval(navyDeep, topLeft = Offset(-0.2f * u, -4.6f * u + step * 0.3f), size = Size(9f * u, 4.4f * u))
        }

        // 5) 圆滚滚的身体 + 深蓝女仆裙
        drawOval(navy, topLeft = Offset(-14f * u, -36f * u), size = Size(28f * u, 27f * u))
        drawArc(
            color = navyDeep,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = true,
            topLeft = Offset(-14f * u, -36f * u),
            size = Size(28f * u, 27f * u),
        )
        // 裙摆荷叶边（白色小圆弧）
        for (i in -2..2) {
            val fx = i * 5.2f * u
            drawCircle(white, radius = 2.4f * u, center = Offset(fx, -9f * u + abs(i) * 0.5f * u))
        }

        // 6) 白色围裙 + 小鲸鱼图案
        val apron = Path().apply {
            moveTo(-9f * u, -30f * u)
            lineTo(9f * u, -30f * u)
            cubicTo(11.5f * u, -22f * u, 11f * u, -14f * u, 8f * u, -11.5f * u)
            lineTo(-8f * u, -11.5f * u)
            cubicTo(-11f * u, -14f * u, -11.5f * u, -22f * u, -9f * u, -30f * u)
            close()
        }
        drawPath(apron, white)
        drawPath(apron, apronShade, style = Stroke(0.9f * u))
        // 围裙上的小鲸鱼徽章
        drawOval(Color(0xFF7FC4FF), topLeft = Offset(-4.6f * u, -22.5f * u), size = Size(8.4f * u, 5.2f * u))
        drawCircle(white, radius = 0.6f * u, center = Offset(-2f * u, -20.6f * u))
        drawPath(
            Path().apply {
                moveTo(-4.4f * u, -20f * u)
                lineTo(-7.4f * u, -22f * u)
                lineTo(-6.6f * u, -18.6f * u)
                close()
            },
            Color(0xFF6FB4F2),
        )
        // 小水柱
        drawCircle(Color(0xFF9BD6FF), radius = 0.8f * u, center = Offset(0f, -24f * u))
        drawCircle(Color(0xFFB9E4FF), radius = 0.55f * u, center = Offset(1.4f * u, -25.2f * u))

        // 7) 白色领口 + 蓝色蝴蝶结（位于下巴下方，避免被头部遮住）
        drawOval(white, topLeft = Offset(-7f * u, -33.2f * u), size = Size(6.5f * u, 4.2f * u))
        drawOval(white, topLeft = Offset(0.5f * u, -33.2f * u), size = Size(6.5f * u, 4.2f * u))
        val bowY = -30.2f * u
        drawPath(
            Path().apply {
                moveTo(0f, bowY)
                lineTo(-4.8f * u, bowY - 2.4f * u)
                lineTo(-4.8f * u, bowY + 2.4f * u)
                close()
            },
            hairDeep,
        )
        drawPath(
            Path().apply {
                moveTo(0f, bowY)
                lineTo(4.8f * u, bowY - 2.4f * u)
                lineTo(4.8f * u, bowY + 2.4f * u)
                close()
            },
            hairDeep,
        )
        drawCircle(Color(0xFF8FBCF5), radius = 1.4f * u, center = Offset(0f, bowY))

        // 8) 手臂（短胖小手）
        when (pose) {
            MascotPose.Lie -> {
                // 趴在余额上：双手垫在脸下
                drawOval(skin, topLeft = Offset(-13f * u, -36f * u), size = Size(8f * u, 5f * u))
                drawOval(skin, topLeft = Offset(5f * u, -36f * u), size = Size(8f * u, 5f * u))
            }
            MascotPose.Walk -> {
                val swing = sin(elapsed * 8f) * 4f * u
                // 左臂
                withTransform({ rotate(degrees = 18f + swing, pivot = Offset(-10f * u, -29f * u)) }) {
                    drawOval(navyDeep, topLeft = Offset(-14.5f * u, -28f * u), size = Size(5.5f * u, 8.5f * u))
                    drawCircle(skin, radius = 2.9f * u, center = Offset(-11.8f * u, -20.5f * u))
                }
                // 右臂
                withTransform({ rotate(degrees = -18f + swing, pivot = Offset(10f * u, -29f * u)) }) {
                    drawOval(navyDeep, topLeft = Offset(9f * u, -28f * u), size = Size(5.5f * u, 8.5f * u))
                    drawCircle(skin, radius = 2.9f * u, center = Offset(11.8f * u, -20.5f * u))
                }
            }
            MascotPose.Talk -> {
                val wave = sin(elapsed * 10f) * 16f
                // 左臂自然下垂轻摆
                withTransform({ rotate(degrees = 15f + sin(elapsed * 8f) * 5f, pivot = Offset(-10f * u, -29f * u)) }) {
                    drawOval(navyDeep, topLeft = Offset(-14.5f * u, -28f * u), size = Size(5.5f * u, 8.5f * u))
                    drawCircle(skin, radius = 2.9f * u, center = Offset(-11.8f * u, -20.5f * u))
                }
                // 右臂举起挥手
                withTransform({ rotate(degrees = -125f + wave, pivot = Offset(10f * u, -29f * u)) }) {
                    drawOval(navyDeep, topLeft = Offset(9f * u, -28f * u), size = Size(5.5f * u, 8.5f * u))
                    drawCircle(skin, radius = 3.1f * u, center = Offset(11.8f * u, -20.5f * u))
                    // 小手指
                    drawCircle(skin, radius = 1.1f * u, center = Offset(13.8f * u, -18f * u))
                }
            }
        }

        // 9) 大头（胖嘟嘟脸）
        drawCircle(skin, radius = 15f * u, center = Offset(0f, -46f * u))
        // 脸颊肉感
        drawCircle(skin, radius = 4.2f * u, center = Offset(-10.5f * u, -40.5f * u))
        drawCircle(skin, radius = 4.2f * u, center = Offset(10.5f * u, -40.5f * u))

        // 10) 前发：刘海波浪 + 两侧鬓发（刘海止于眼睛上方，不遮脸）
        drawOval(hair, topLeft = Offset(-15.2f * u, -62f * u), size = Size(30.4f * u, 13.5f * u))
        // 刘海三个波浪
        drawCircle(hair, radius = 4.8f * u, center = Offset(-8.3f * u, -53.2f * u))
        drawCircle(hair, radius = 5.2f * u, center = Offset(0f, -52.0f * u))
        drawCircle(hair, radius = 4.8f * u, center = Offset(8.3f * u, -53.2f * u))
        // 鬓发（垂到脸颊两侧）
        drawOval(hair, topLeft = Offset(-16.8f * u, -56f * u), size = Size(6.2f * u, 20f * u))
        drawOval(hair, topLeft = Offset(10.6f * u, -56f * u), size = Size(6.2f * u, 20f * u))
        // 鬓发发梢浅蓝渐变块
        drawOval(hairLight, topLeft = Offset(-15.8f * u, -42f * u), size = Size(4.4f * u, 5f * u))
        drawOval(hairLight, topLeft = Offset(11.4f * u, -42f * u), size = Size(4.4f * u, 5f * u))
        // 头发高光弧
        drawArc(
            color = hairLight.copy(alpha = 0.75f),
            startAngle = 205f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(-11.5f * u, -60.5f * u),
            size = Size(23f * u, 15f * u),
            style = Stroke(width = 1.6f * u, cap = StrokeCap.Round),
        )

        // 11) 白色女仆荷叶头饰（蕾丝扇边）
        drawArc(
            color = white,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(-14.5f * u, -66f * u),
            size = Size(29f * u, 23f * u),
            style = Stroke(width = 4.6f * u, cap = StrokeCap.Round),
        )
        // 荷叶边小圆
        val laceCenters = listOf(
            -12.6f to -55.2f, -7.4f to -59.0f, -2.5f to -61.0f, 2.5f to -61.0f,
            7.4f to -59.0f, 12.6f to -55.2f,
        )
        laceCenters.forEach { (lx, ly) ->
            drawCircle(white, radius = 2.6f * u, center = Offset(lx * u, ly * u))
        }
        // 头饰中线淡蓝装饰
        drawCircle(Color(0xFF9DC9FA), radius = 1.5f * u, center = Offset(0f, -60.6f * u))

        // 12) 腮红
        drawOval(blush.copy(alpha = 0.5f), topLeft = Offset(-11.6f * u, -41f * u), size = Size(4.6f * u, 2.6f * u))
        drawOval(blush.copy(alpha = 0.5f), topLeft = Offset(7f * u, -41f * u), size = Size(4.6f * u, 2.6f * u))

        // 13) 眼睛（大圆蓝眼 + 高光；眨眼 / 闭眼）
        val blink = when (pose) {
            MascotPose.Lie -> (t % 4.2f) < 0.55f || (t % 4.2f) > 3.85f
            else -> (t % 3.7f) < 0.13f
        }
        val eyeY = -46.2f * u
        val eyeDx = 5.6f * u
        if (blink) {
            for (sign in listOf(-1f, 1f)) {
                drawArc(
                    color = ink,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(sign * eyeDx - 3f * u, eyeY - 2.2f * u),
                    size = Size(6f * u, 4f * u),
                    style = Stroke(width = 1.35f * u, cap = StrokeCap.Round),
                )
            }
        } else {
            for (sign in listOf(-1f, 1f)) {
                val ex = sign * eyeDx
                drawOval(ink, topLeft = Offset(ex - 3.2f * u, eyeY - 4.1f * u), size = Size(6.4f * u, 8.2f * u))
                drawOval(iris, topLeft = Offset(ex - 2.5f * u, eyeY - 2.6f * u), size = Size(5f * u, 5.6f * u))
                drawOval(irisLight, topLeft = Offset(ex - 1.9f * u, eyeY - 0.2f * u), size = Size(3.8f * u, 3f * u))
                drawCircle(Color.White, radius = 1.15f * u, center = Offset(ex - 0.9f * u, eyeY - 2.4f * u))
                drawCircle(Color.White.copy(alpha = 0.85f), radius = 0.55f * u, center = Offset(ex + 1f * u, eyeY + 1.4f * u))
                // 上睫毛
                drawArc(
                    color = ink,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(ex - 3.6f * u, eyeY - 4.6f * u),
                    size = Size(7.2f * u, 5.5f * u),
                    style = Stroke(width = 1.1f * u, cap = StrokeCap.Round),
                )
            }
        }

        // 14) 嘴巴（说话时开合）
        val mouthY = -38.2f * u
        if (pose == MascotPose.Talk && elapsed < 2.25f) {
            val open = abs(sin(elapsed * 15f))
            val mw = (3.2f + 1.8f * open) * u
            val mh = (1.6f + 2.6f * open) * u
            drawOval(mouthDark, topLeft = Offset(-mw / 2f, mouthY - mh / 2f), size = Size(mw, mh))
            if (open > 0.25f) {
                drawOval(
                    tongue,
                    topLeft = Offset(-mw * 0.28f, mouthY + mh * 0.08f),
                    size = Size(mw * 0.56f, mh * 0.36f),
                )
            }
        } else {
            drawArc(
                color = mouthDark,
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(-2.4f * u, mouthY - 1.4f * u),
                size = Size(4.8f * u, 3.2f * u),
                style = Stroke(width = 1.15f * u, cap = StrokeCap.Round),
            )
        }
    }
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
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
