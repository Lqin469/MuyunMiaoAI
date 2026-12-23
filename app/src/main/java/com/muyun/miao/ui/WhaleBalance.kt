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
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.platform.LocalContext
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
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val WhaleBarHeight = 40.dp
private val PetSize = 40.dp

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
    onSaveBalanceAlert: (Double) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val local = state.engineMode == EngineMode.LOCAL
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    val sessionCost = state.currentConversation?.totalCost ?: 0.0
    val sessionCurrency = state.currentConversation?.costCurrency ?: "CNY"
    val balanceLabel = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "¥ —"
        state.balanceLoading && state.balance == null -> "¥ …"
        state.balanceLoading && state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency) + " ↻"
        state.balance != null -> CostEstimator.formatBalance(state.balance.amount, state.balance.currency)
        else -> "¥ —"
    }
    // v0.1.92：点击余额气泡显示已消耗；会话完成后固定显示本次会话总消耗；DeepSeek 余额低于预警值时点击跳转官方充值页
    val spentLabel = "已消耗 ${CostEstimator.formatCost(sessionCost, sessionCurrency)}"
    val sessionLabel = if (!local && sessionCost > 0.0) "本次 -${CostEstimator.formatCost(sessionCost, sessionCurrency)}" else null
    val turnCostLabel = turnCost?.let { "本轮 -${CostEstimator.formatCost(it.cost, it.currency)}" }
    val defaultCostLabel = when {
        !state.streaming && sessionLabel != null -> sessionLabel
        turnCostLabel != null -> turnCostLabel
        sessionLabel != null -> sessionLabel
        else -> null
    }
    val isDeepSeek = listOf(
        state.config.baseUrl,
        state.config.model,
        state.effectiveProvider?.name.orEmpty(),
    ).any { it.contains("deepseek", true) }
    val alertLow = state.features.balanceAlertLow
    val lowBalance = isDeepSeek && alertLow > 0.0 && state.balance != null && state.balance.amount <= alertLow
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("点右上角云端胶囊去配置吧～", "大肥鱼：还没有 API Key 呢", "配好之后我帮你盯余额～")
        else -> listOf("噗噜噗噜～", "余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    WhaleBalancePet(
        balanceLabel = balanceLabel,
        spentLabel = spentLabel,
        costLabel = defaultCostLabel,
        local = local,
        lowBalance = lowBalance,
        lowThreshold = alertLow,
        bubbleLines = bubbleLines,
        onTapAction = onDismissCost,
        onRefreshAction = onRefreshBalance,
        onSaveBalanceAlert = onSaveBalanceAlert,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun WhaleBalancePet(
    balanceLabel: String,
    spentLabel: String,
    costLabel: String?,
    local: Boolean,
    lowBalance: Boolean,
    lowThreshold: Double,
    bubbleLines: List<String>,
    onTapAction: () -> Unit,
    onRefreshAction: () -> Unit,
    onSaveBalanceAlert: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var showSpent by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    // 余额气泡 Q 弹缩放（点击刷新余额时：先压缩再弹性回弹）
    val bubbleBounce = remember { Animatable(1f) }
    fun playBubbleBounce() {
        scope.launch {
            bubbleBounce.animateTo(0.84f, animationSpec = tween(60))
            bubbleBounce.animateTo(1f, animationSpec = spring(dampingRatio = 0.32f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    var bubble by remember { mutableStateOf<String?>(null) }
    var frameMs by remember { mutableLongStateOf(0L) }
    var actionKey by remember { mutableStateOf(PetActions.idleAction.key) }
    var actionStart by remember { mutableLongStateOf(0L) }
    var actionGen by remember { mutableIntStateOf(0) }
    var bubbleStart by remember { mutableLongStateOf(0L) }
    var bubbleGen by remember { mutableIntStateOf(0) }
    // 点击循环切换 30 个动作：首次点击从「挥手」开始
    var tapSeq by remember { mutableIntStateOf(PetActions.all.indexOfFirst { it.key == "wave" }.let { if (it < 0) 0 else it } - 1) }
    var capSize by remember { mutableStateOf(IntSize.Zero) }
    var bubbleSize by remember { mutableStateOf(IntSize.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val action = PetActions.byKey(actionKey)

    fun playAction(key: String, speak: Boolean, customText: String? = null) {
        val act = PetActions.byKey(key)
        val gen = actionGen + 1
        actionGen = gen
        actionKey = act.key
        actionStart = frameMs
        if (speak) {
            bubble = customText ?: "${act.label} · ${act.bubble.ifBlank { bubbleLines.random() }}"
            bubbleStart = frameMs
            bubbleSize = IntSize.Zero
            val bGen = bubbleGen + 1
            bubbleGen = bGen
            val hideAfter = maxOf(1900L, if (act.loop) 2200L else act.durationMs + 500L)
            scope.launch {
                delay(hideAfter)
                if (bubbleGen == bGen) bubble = null
            }
        }
        if (!act.loop) {
            scope.launch {
                delay(act.durationMs)
                if (actionGen == gen) {
                    actionKey = PetActions.idleAction.key
                    actionStart = frameMs
                }
            }
        }
    }

    fun nextPetAction() {
        val size = PetActions.all.size
        tapSeq = ((tapSeq + 1) % size + size) % size
        val next = PetActions.all[tapSeq]
        playAction(next.key, speak = true)
        onTapAction()
    }
    val tapHandler = rememberUpdatedState { nextPetAction() }

    val dpPx = with(density) { 1.dp.toPx() }
    val barWpx = if (containerSize.width > 0) containerSize.width.toFloat() else with(density) { 240.dp.toPx() }
    val barHpx = with(density) { WhaleBarHeight.toPx() }
    val petSizePx = with(density) { PetSize.toPx() }
    val capWpx = if (capSize.width > 0) capSize.width.toFloat() else 86f * dpPx
    val capHpx = if (capSize.height > 0) capSize.height.toFloat() else 28f * dpPx
    val capLeft = barWpx - capWpx
    val restLeft = (capLeft - petSizePx + 7f * dpPx).coerceIn(2f * dpPx, (barWpx - petSizePx - 2f * dpPx).coerceAtLeast(2f * dpPx))
    val baseTop = (barHpx - petSizePx).coerceAtLeast(0f)
    val walkSpan = (barWpx - petSizePx - 8f * dpPx).coerceAtLeast(0f)
    val walkLeftBase = 4f * dpPx

    // 帧时钟：仅在 offset / graphicsLayer / Canvas 绘制阶段读取，不触发整块重组
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameMs = it / 1_000_000L }
        }
    }
    // 空闲时每 7–15 秒自动随机播放一个日常动作（待机时不打断交互）
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(7000L, 15000L))
            if (actionKey == PetActions.idleAction.key) {
                val act = PetActions.daily.filter { !it.loop }.random()
                playAction(act.key, speak = false)
            }
        }
    }

    fun petOffset(): Offset {
        val elapsed = ((frameMs - actionStart) / 1000f).coerceAtLeast(0f)
        val t = frameMs / 1000f
        val dur = (action.durationMs.coerceAtLeast(1L) / 1000f)
        val frac = (elapsed / dur).coerceIn(0f, 1f)
        return when (action.key) {
            "walk", "run" -> {
                val phase = (frac * 2f).coerceIn(0f, 2f)
                val pos = if (phase <= 1f) phase else 2f - phase
                val fast = action.key == "run"
                val hop = abs(sin(elapsed * (if (fast) 14f else 8f))) * (if (fast) 3.2f else 1.4f) * dpPx
                Offset(walkLeftBase + pos * walkSpan, baseTop - hop)
            }
            "jump" -> {
                val j = if (frac < 0.82f) abs(sin(frac / 0.82f * PI.toFloat())) else 0f
                Offset(restLeft, baseTop - j * 8f * dpPx)
            }
            "drop" -> {
                val b = if (frac < 1f) abs(sin(frac * PI.toFloat() * 2.5f)) * (1f - frac) * 6f else 0f
                Offset(restLeft, baseTop - b * dpPx)
            }
            "climb" -> Offset(
                restLeft + sin(elapsed * 6f) * 1.5f * dpPx,
                baseTop - abs(sin(elapsed * 5f)) * 2.4f * dpPx,
            )
            "welcome", "gift", "celebrate", "cuddle", "laugh" ->
                Offset(restLeft, baseTop - abs(sin(elapsed * 6f)) * 3f * dpPx)
            "angry" -> Offset(restLeft + sin(t * 26f) * 1.6f * dpPx, baseTop)
            "sit", "daydream", "sleep", "drowsy" -> Offset(restLeft, baseTop + 1f * dpPx)
            else -> Offset(restLeft, baseTop - abs(sin(t * 2f)) * 0.6f * dpPx)
        }
    }

    fun petRotation(): Float = when (action.key) {
        "spin" -> (((frameMs - actionStart).coerceAtLeast(0L) / 1000f * 360f) % 360f)
        "angry" -> sin(frameMs / 1000f * 24f) * 4f
        "pat" -> sin(frameMs / 1000f * 9f) * 6f
        "shy" -> sin(frameMs / 1000f * 4f) * 3f
        "think" -> -3f
        else -> -1.5f + sin(frameMs / 1000f * 1.3f) * 1.2f
    }

    fun petFlip(): Float {
        if (action.key != "walk" && action.key != "run") return 1f
        val elapsed = ((frameMs - actionStart) / 1000f).coerceAtLeast(0f)
        val dur = (action.durationMs.coerceAtLeast(1L) / 1000f)
        val frac = (elapsed / dur).coerceIn(0f, 1f)
        return if (frac * 2f <= 1f) 1f else -1f
    }

    fun mouthPosition(): Offset {
        val o = petOffset()
        return Offset(o.x + petSizePx * 0.50f, o.y + petSizePx * 0.66f)
    }

    fun bubbleOffset(): IntOffset {
        val mouth = mouthPosition()
        val bw = bubbleSize.width.toFloat()
        val bh = bubbleSize.height.toFloat()
        val x = (mouth.x - bw / 2f).coerceIn(0f, (barWpx - bw).coerceAtLeast(0f))
        val y = mouth.y - bh - 6f * dpPx
        return IntOffset(x.roundToInt(), y.roundToInt())
    }

    Box(
        modifier = modifier
            .height(WhaleBarHeight)
            .onSizeChanged { containerSize = it },
    ) {
        // ① 桌宠本体：30 个抠图动作精灵（点击切换动作并说话，空闲自动日常动作）
        Image(
            painter = painterResource(action.iconRes),
            contentDescription = action.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset {
                    val o = petOffset()
                    IntOffset(o.x.roundToInt(), o.y.roundToInt().coerceAtLeast(0))
                }
                .size(PetSize)
                .pointerInput(Unit) { detectTapGestures(onTap = { tapHandler.value() }) }
                .graphicsLayer {
                    rotationZ = petRotation()
                    val flip = petFlip()
                    scaleX = flip
                    scaleY = if (action.key == "jump" || action.key == "drop") 1f + 0.02f * sin(frameMs / 90f) else 1f
                    alpha = if (action.key == "sleep") 0.92f else 1f
                },
        )

        // ② 余额气泡（缩小版）：底部右对齐，宽度随文字自适应
        val shownBalance = if (showSpent && !lowBalance) spentLabel else balanceLabel
        val shownCost = when {
            lowBalance && !showSpent -> "低于预警 · 点击充值"
            else -> costLabel
        }
        val capsuleShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 2.dp)
                .animateContentSize(
                    animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
                )
                .onSizeChanged { capSize = it }
                .pointerInput(lowBalance) {
                    detectTapGestures(onLongPress = { settingsOpen = true }, onTap = {
                        playBubbleBounce()
                        if (lowBalance) {
                            // DeepSeek 余额低于预警值：点击跳转官方充值页面
                            val opened = runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/top_up"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.isSuccess
                            if (!opened) {
                                Toast.makeText(context, "无法打开充值页，请手动访问 platform.deepseek.com/top_up", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            // 点击余额气泡切换显示「已消耗多少」
                            showSpent = !showSpent
                        }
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
                    text = shownBalance,
                    color = when {
                        local -> palette.success
                        lowBalance && !showSpent -> palette.danger
                        showSpent -> palette.primary
                        else -> palette.text
                    },
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (shownCost != null) {
                    Text(
                        text = shownCost,
                        color = if (lowBalance && !showSpent) palette.danger else palette.danger,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ③ 气泡尾巴 + 嘴巴周围小泡泡/爱心
        Canvas(modifier = Modifier.fillMaxSize()) {
            val u = dpPx
            val frame = frameMs
            val elapsed = ((frame - bubbleStart) / 1000f).coerceAtLeast(0f)
            val mouth = mouthPosition()
            if (bubble != null && bubbleSize.width > 0) {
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
            if (bubble != null && elapsed < 1.4f) {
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

        // ④ 主台词气泡（缩小，跟随嘴巴；显示动作名 + 台词）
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
                    .widthIn(max = 156.dp)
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
        // v0.1.93：长按余额气泡进入余额设置（修改 DeepSeek 预警阈值；点击仍为查看已消耗/刷新）
        if (settingsOpen) {
            var draft by remember(lowThreshold) {
                mutableStateOf(
                    if (lowThreshold > 0.0) String.format(java.util.Locale.US, "%.2f", lowThreshold).trimEnd('0').trimEnd('.') else "",
                )
            }
            AlertDialog(
                onDismissRequest = { settingsOpen = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("余额设置", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "当前余额：$balanceLabel" + (costLabel?.let { " · $it" } ?: ""),
                            color = palette.textSub,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "DeepSeek 余额预警阈值（元）：低于该值时点击余额气泡会跳转官方充值页；填 0 或留空关闭预警。",
                            color = palette.textFaint,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        MiaoInput(
                            value = draft,
                            onValueChange = { v ->
                                if (v.length <= 10 && v.all { it.isDigit() || it == '.' }) draft = v
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "例如 10（0 = 关闭预警）",
                            singleLine = true,
                            minHeight = 44.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val value = draft.trim().toDoubleOrNull() ?: 0.0
                        onSaveBalanceAlert(value)
                        settingsOpen = false
                    }) { Text("保存", color = palette.primary, fontWeight = FontWeight.SemiBold) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            draft = ""
                            onSaveBalanceAlert(0.0)
                            settingsOpen = false
                        }) { Text("关闭预警", color = palette.textSub) }
                        TextButton(onClick = { settingsOpen = false }) { Text("取消", color = palette.textSub) }
                    }
                },
            )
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
