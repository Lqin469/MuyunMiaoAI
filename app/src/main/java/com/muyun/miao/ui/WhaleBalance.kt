// 余额悬浮条 + 大肥鱼桌宠（参考用户提供的鲸娘女仆素材图片，sprite 为透明底 PNG）：
// - 余额胶囊缩小显示在聊天输入框右上方；本轮消耗（红色小字）合并进同一个气泡里
// - 气泡后方/上方桌宠：休息时趴着的鲸娘、定时爬上余额来回走动、点击余额触发开心互动
// - 桌宠三态素材：pet_whale_lie（趴）/ pet_whale_idle（站立走动）/ pet_whale_happy（开心互动）
package com.muyun.miao.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val WhaleBarWidth = 196.dp
private val WhaleBarHeight = 98.dp
private val WhaleCapsuleWidth = 134.dp
private val WhalePetLieSize = 68.dp
private val WhalePetWalkWidth = 46.dp
private val WhalePetWalkHeight = 56.dp
private val WhalePetHappySize = 72.dp

/**
 * 聊天输入框右上方的余额悬浮条：
 * 一个气泡内显示「余额 + 本轮消耗（红色小字）」，气泡后方/上方为可互动的大肥鱼桌宠。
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
        !state.config.isConfigured -> "未配置"
        state.balanceLoading && state.balance == null -> "余额 …"
        state.balance != null -> "余额 ${CostEstimator.formatBalance(state.balance.amount, state.balance.currency)}"
        else -> "余额 —"
    }
    val costLabel = turnCost?.let {
        "本轮消耗 -${CostEstimator.formatCost(it.cost, it.currency)}"
    }
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("先去 AI 设置里配置云端吧～", "大肥鱼：还没有 API Key 呢", "点右上角的云端胶囊，再点右上角配置～")
        else -> listOf("噗噜噗噜～", "大肥鱼：余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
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
    var happy by remember { mutableStateOf(false) }
    var walking by remember { mutableStateOf(false) }
    var frameMs by remember { mutableLongStateOf(0L) }
    var walkStart by remember { mutableLongStateOf(0L) }
    var happyStart by remember { mutableLongStateOf(0L) }
    var happyGen by remember { mutableStateOf(0) }

    val capsuleH by animateDpAsState(
        targetValue = if (costLabel != null) 46.dp else 34.dp,
        animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
        label = "whaleCapsuleH",
    )
    val capsuleWpx = with(density) { WhaleCapsuleWidth.toPx() }
    val petWpx = with(density) { WhalePetWalkWidth.toPx() }
    val barWpx = with(density) { WhaleBarWidth.toPx() }
    val walkLeftPx = barWpx - capsuleWpx + with(density) { 4.dp.toPx() }
    val walkSpanPx = (capsuleWpx - petWpx - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)
    val walkTopPx = with(density) {
        (WhaleBarHeight - 2.dp - capsuleH - WhalePetWalkHeight + 4.dp).toPx()
    }
    val hopPx = with(density) { 1.6.dp.toPx() }
    val happyBouncePx = with(density) { 5.dp.toPx() }

    // 帧时钟：仅驱动桌宠位移动画（在 offset / graphicsLayer lambda 中读取，不触发整块重组）
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameMs = it / 1_000_000L }
        }
    }
    // 每隔一段时间（9–16 秒）爬上余额来回走动 5.2 秒
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(9000L, 16000L))
            if (walking || happy) continue
            walking = true
            walkStart = frameMs
            delay(5200L)
            walking = false
        }
    }

    fun interact() {
        val text = bubbleLines.random()
        bubble = text
        happy = true
        walking = false
        happyStart = frameMs
        onTapAction()
        val gen = happyGen + 1
        happyGen = gen
        scope.launch {
            delay(2300L)
            if (happyGen == gen) {
                happy = false
                if (bubble == text) bubble = null
            }
        }
    }

    Box(modifier = Modifier.width(WhaleBarWidth).height(WhaleBarHeight)) {
        // ① 休息：趴在余额上方（素材 3）
        if (!walking && !happy) {
            Image(
                painter = painterResource(R.drawable.pet_whale_lie),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 58.dp, bottom = 2.dp + capsuleH - 10.dp)
                    .size(WhalePetLieSize)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        // 轻轻起伏
                        translationY = sin(frameMs / 1000f * 1.9f) * 1.1.dp.toPx()
                        rotationZ = sin(frameMs / 1000f * 1.3f) * 1.2f
                    },
            )
        }

        // ② 定时走动：站立素材沿余额上沿来回走（素材 2）
        if (walking && !happy) {
            Image(
                painter = painterResource(R.drawable.pet_whale_idle),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        val t = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val period = 2.6f
                        val phase = (t % (period * 2f)) / period
                        val pos = if (phase <= 1f) phase else 2f - phase
                        val hop = abs(sin(t * 7.5f)) * hopPx
                        IntOffset(
                            (walkLeftPx + pos * walkSpanPx).roundToInt(),
                            (walkTopPx - hop).roundToInt(),
                        )
                    }
                    .size(WhalePetWalkWidth, WhalePetWalkHeight)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        val t = ((frameMs - walkStart) / 1000f).coerceAtLeast(0f)
                        val phase = (t % 5.2f) / 2.6f
                        scaleX = if (phase <= 1f) 1f else -1f
                        rotationZ = sin(t * 7.5f) * 2.2f
                    },
            )
        }

        // ③ 互动：开心素材弹跳（素材 1）
        if (happy) {
            Image(
                painter = painterResource(R.drawable.pet_whale_happy),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 54.dp, bottom = 2.dp + capsuleH - 8.dp)
                    .size(WhalePetHappySize)
                    .pointerInput(Unit) { detectTapGestures(onTap = { interact() }) }
                    .graphicsLayer {
                        val t = ((frameMs - happyStart) / 1000f).coerceAtLeast(0f)
                        val b = abs(sin(t * 7f))
                        translationY = -b * happyBouncePx
                        val s = 1f + 0.035f * sin(t * 7f)
                        scaleX = s
                        scaleY = 1f + 0.05f * b
                    },
            )
        }

        // 余额气泡：余额 + 本轮消耗（红色小字）合并在同一个胶囊里
        val capsuleShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 2.dp)
                .width(WhaleCapsuleWidth)
                .height(capsuleH)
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
                .border(1.dp, palette.hairline, capsuleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (costLabel == null) {
                Text(
                    text = balanceLabel,
                    color = if (local) palette.success else palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = balanceLabel,
                        color = palette.text,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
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

        // 互动气泡（点击余额/桌宠时出现）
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
                    .widthIn(max = 188.dp)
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
                )
            }
        }
    }
}
