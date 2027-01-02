// 余额悬浮气泡 + 大肥鱼桌宠（用户上传原图透明底精灵：画风与原图完全一致）：
// v0.1.22 调整：桌宠缩小、余额气泡缩小；桌宠大部分时间待在余额气泡左侧，定时沿聊天输入框上沿全宽走动。
package com.muyun.miao.ui

import com.muyun.miao.core.model.CloudProvider

import androidx.compose.material3.Icon

import androidx.compose.material.icons.rounded.KeyboardArrowUp

import androidx.compose.material.icons.rounded.KeyboardArrowDown

import androidx.compose.material.icons.Icons

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.clickable

import androidx.compose.animation.shrinkVertically

import androidx.compose.animation.expandVertically

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
import com.muyun.miao.core.model.TurnCost
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.MiaoMotion
import java.util.Locale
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
    val currentStreaming = state.isStreamingConversation(state.currentConversationId)
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    val sessionCost = state.currentConversation?.totalCost ?: 0.0
    val sessionCurrency = state.currentConversation?.costCurrency ?: "CNY"
    // v0.3.12：思考框余额胶囊与详情卡「累计消耗」显示全部消耗金额（优先按 usage 记录汇总，多币种取占比最高币种；无记录回退全部会话累计）
    val (totalSpentCost, totalSpentCurrency) = run {
        val recs = state.usageRecords
        if (recs.isNotEmpty()) {
            val byCurrency = recs.groupBy { it.currency.ifBlank { "CNY" }.uppercase(Locale.ROOT) }
                .mapValues { (_, list) -> list.sumOf { it.cost } }
            val best = byCurrency.maxByOrNull { it.value }
            if (best != null) best.value to best.key else 0.0 to "CNY"
        } else {
            val sum = state.conversations.sumOf { it.totalCost }
            val cur = state.conversations.firstOrNull { it.costCurrency.isNotBlank() }?.costCurrency ?: "CNY"
            sum to cur
        }
    }
    val totalSpentLabel = CostEstimator.formatCost(totalSpentCost, totalSpentCurrency)
    val loading = state.balanceLoading && state.config.isConfigured && !local
    val providerName = state.effectiveProvider?.name?.takeIf { it.isNotBlank() } ?: when (state.config.provider) {
        CloudProvider.ANTHROPIC -> "Claude"
        CloudProvider.GEMINI -> "Gemini"
        else -> "OpenAI"
    }
    val balance = state.balance
    val amountText = balance?.let { CostEstimator.formatBalance(it.amount, it.currency) } ?: "¥ —"
    val currencyText = balance?.currency ?: "—"
    // v0.2.02：对齐 Aiqyll ProviderBalanceBar 的收起态文案「可用余额 ¥x」
    val compactBalance = when {
        local -> "本地 · 免消耗"
        !state.config.isConfigured -> "未配置 API Key"
        loading && balance == null -> "可用余额 查询中…"
        balance == null && state.balanceError.isNotBlank() -> "余额查询失败 · 点击重试"
        balance != null -> "可用余额 $amountText" + if (loading) " ↻" else ""
        else -> "可用余额 —"
    }
    val isDeepSeek = listOf(
        state.config.baseUrl,
        state.config.model,
        state.effectiveProvider?.name.orEmpty(),
    ).any { it.contains("deepseek", true) }
    val alertLow = state.features.balanceAlertLow
    val lowBalance = isDeepSeek && alertLow > 0.0 && balance != null && balance.amount <= alertLow
    val statusLabel = when {
        local -> "本地引擎运行中"
        !state.config.isConfigured -> "等待配置"
        loading && balance == null -> "正在查询余额"
        balance == null && state.balanceError.isNotBlank() -> "查询失败"
        balance != null && !balance.available -> "账户不可用"
        lowBalance -> "低于预警值 · 建议充值"
        balance != null -> "可用"
        else -> "待查询"
    }
    // v0.2.02：DeepSeek 余额构成（充值 / 赠送），对齐 Aiqyll 展开卡「余额构成」
    val breakdownText = balance?.let { b ->
        val granted = b.granted
        val topped = b.toppedUp
        if (granted == null && topped == null) null else buildString {
            if (topped != null) append("充值 ").append(CostEstimator.formatBalance(topped, b.currency))
            if (granted != null) {
                if (isNotEmpty()) append(" · ")
                append("赠送 ").append(CostEstimator.formatBalance(granted, b.currency))
            }
        }
    }
    val sessionLabel = "本次会话消耗 ${CostEstimator.formatCost(sessionCost, sessionCurrency)}"
    // v0.4.9：单轮金额文案改为「本轮」，避免与“本次会话消耗”混淆造成显示口径异常
    val turnLabel = turnCost?.let { "本轮 -${CostEstimator.formatCost(it.cost, it.currency)}" }
    val cacheRate = state.cacheHitRateByConv[state.currentConversationId] ?: state.cacheHitRate
    val cacheLabel = cacheRate?.let { "${(it * 100f).roundToInt().coerceIn(0, 100)}%" } ?: "—"
    val bubbleLines = when {
        local -> listOf("本地引擎不花钱哦～", "大肥鱼：本地模式启动！", "噗噜～我先在本地陪着你")
        !state.config.isConfigured -> listOf("点右上角云端胶囊去配置吧～", "大肥鱼：还没有 API Key 呢", "配好之后我帮你盯余额～")
        else -> listOf("噗噜噗噜～", "余额还够用哦", "蹭蹭～好运分你一点", "我在帮你盯着余额呢", "别担心，还能聊很久～")
    }

    WhaleBalancePet(
        providerName = providerName,
        compactBalance = compactBalance,
        amountText = amountText,
        statusLabel = statusLabel,
        currencyText = currencyText,
        sessionLabel = sessionLabel,
        turnLabel = turnLabel,
        breakdownText = breakdownText,
        cacheLabel = cacheLabel,
        modelLabel = state.config.model.takeIf { it.isNotBlank() } ?: "未配置",
        local = local,
        configured = state.config.isConfigured,
        loading = loading,
        lowBalance = lowBalance,
        lowThreshold = alertLow,
        isDeepSeek = isDeepSeek,
        hasError = state.balanceError.isNotBlank(),
        turnCostLabel = turnLabel,
        bubbleLines = bubbleLines,
        onTapAction = onDismissCost,
        onRefreshAction = onRefreshBalance,
        onSaveBalanceAlert = onSaveBalanceAlert,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun WhaleBalancePet(
    providerName: String,
    compactBalance: String,
    amountText: String,
    statusLabel: String,
    currencyText: String,
    sessionLabel: String,
    turnLabel: String?,
    breakdownText: String?,
    cacheLabel: String,
    modelLabel: String,
    local: Boolean,
    configured: Boolean,
    loading: Boolean = false,
    lowBalance: Boolean,
    lowThreshold: Double,
    isDeepSeek: Boolean,
    hasError: Boolean,
    turnCostLabel: String?,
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
    var settingsOpen by remember { mutableStateOf(false) }
    // v0.2.02：Aiqyll ProviderBalanceBar 同款：收起态一行（服务商 + 可用余额 + 箭头），点击展开明细卡
    var expanded by remember { mutableStateOf(false) }
    fun openTopUp() {
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/top_up"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, "无法打开充值页，请手动访问 platform.deepseek.com/top_up", Toast.LENGTH_SHORT).show()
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
    val petSizePx = with(density) { PetSize.toPx() }
    // v0.2.02：桌宠固定在卡片头部左上角（不再绕开右下气泡走位），避免遮挡卡片文字
    val restLeft = 3f * dpPx
    val baseTop = 4f * dpPx
    val walkSpan = 0f
    val walkLeftBase = restLeft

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
        val y = mouth.y - bh - 8f * dpPx
        return IntOffset(x.roundToInt(), y.roundToInt())
    }

    Box(
        modifier = modifier
            .onSizeChanged { containerSize = it },
    ) {
        // ⓪ v0.2.02：Aiqyll ProviderBalanceBar 同款余额卡片：收起态单行（服务商 + 状态点 + 可用余额 + 箭头），
        // 点击展开账户余额/本次会话/模型/缓存/操作（刷新、充值、预警），桌宠作为左侧吉祥物站在卡片头部。
        val cardShape = RoundedCornerShape(18.dp)
        val cardBorder = when {
            lowBalance || hasError -> palette.danger.copy(alpha = 0.30f)
            local -> palette.success.copy(alpha = 0.24f)
            else -> palette.hairline
        }
        val dotColor = when {
            local -> palette.success
            hasError || lowBalance -> palette.danger
            loading -> palette.primary.copy(alpha = 0.55f)
            else -> palette.primary
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 6.dp,
                    shape = cardShape,
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.12f),
                    spotColor = palette.primary.copy(alpha = 0.08f),
                )
                .clip(cardShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.surface.copy(alpha = 0.98f),
                            palette.surface.copy(alpha = 0.94f),
                        ),
                    ),
                )
                .border(1.dp, cardBorder, cardShape),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .pointerInput(lowBalance, loading) {
                        detectTapGestures(
                            onLongPress = { settingsOpen = true },
                            onTap = {
                                expanded = !expanded
                                if (expanded) onRefreshAction()
                            },
                        )
                    }
                    .padding(start = 48.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = providerName,
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                BalanceStatusDot(color = dotColor, pulsing = loading)
                Spacer(Modifier.width(5.dp))
                Text(
                    text = compactBalance,
                    color = when {
                        local -> palette.success
                        lowBalance || hasError -> palette.danger
                        else -> palette.text
                    },
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起余额明细" else "展开余额明细",
                    tint = palette.textSub,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard)) + fadeIn(tween(MiaoMotion.QUICK_MS)),
                exit = shrinkVertically(animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard)) + fadeOut(tween(MiaoMotion.QUICK_MS)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline.copy(alpha = 0.7f)))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text("账户余额", color = palette.textSub, fontSize = 10.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = amountText,
                                color = when {
                                    local -> palette.success
                                    lowBalance || hasError -> palette.danger
                                    else -> palette.primary
                                },
                                style = TextStyle(
                                    fontSize = 22.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = statusLabel,
                                color = if (lowBalance || hasError) palette.danger else palette.textSub,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                            )
                            if (!breakdownText.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = breakdownText,
                                    color = palette.textSub,
                                    style = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("本次会话", color = palette.textSub, fontSize = 10.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = sessionLabel,
                                color = palette.text,
                                style = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            if (!turnLabel.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = turnLabel,
                                    color = palette.textSub,
                                    style = TextStyle(fontSize = 10.5.sp, lineHeight = 14.sp, fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline.copy(alpha = 0.7f)))
                    Spacer(Modifier.height(8.dp))
                    BalanceFactRow("当前模型", modelLabel)
                    Spacer(Modifier.height(4.dp))
                    BalanceFactRow("缓存命中率", cacheLabel)
                    Spacer(Modifier.height(4.dp))
                    BalanceFactRow("计费货币", currencyText)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (loading) "刷新中…" else "刷新余额",
                            color = palette.primary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(enabled = !loading) { onRefreshAction() }
                                .padding(vertical = 4.dp),
                        )
                        if (isDeepSeek) {
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = "去充值",
                                color = palette.primary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable { openTopUp() }
                                    .padding(vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "余额预警",
                            color = palette.textSub,
                            fontSize = 11.5.sp,
                            modifier = Modifier
                                .clickable { settingsOpen = true }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // ① 地面投影（v0.2.00）：随跳跃/走动高度缩放，给桌宠落地感；先画在桌宠下方
        Canvas(modifier = Modifier.matchParentSize()) {
            val o = petOffset()
            val lift = (baseTop - o.y).coerceAtLeast(0f)
            val k = (1f - lift / (14f * dpPx)).coerceIn(0.55f, 1f)
            val shadowW = petSizePx * 0.62f * k
            val shadowH = 4.2f * dpPx * k
            val cx = o.x + petSizePx * 0.5f
            val cy = baseTop + petSizePx - 1.6f * dpPx
            drawOval(
                color = palette.text.copy(alpha = 0.13f * k),
                topLeft = Offset(cx - shadowW / 2f, cy - shadowH / 2f),
                size = Size(shadowW, shadowH),
            )
        }

        // ② 桌宠本体：30 个抠图动作精灵（点击切换动作并说话，空闲自动日常动作）
        // v0.2.00：动作切换短淡入过渡 + 待机轻微呼吸，避免生硬跳帧
        Box(
            modifier = Modifier
                .offset {
                    val o = petOffset()
                    // v0.2.00：不再把 y 钳到 0，跳跃/掉落/迎接等动作可向上越过条形区域（父容器不裁剪）
                    IntOffset(o.x.roundToInt(), o.y.roundToInt())
                }
                .size(PetSize)
                .pointerInput(Unit) { detectTapGestures(onTap = { tapHandler.value() }) }
                .graphicsLayer {
                    rotationZ = petRotation()
                    val flip = petFlip()
                    scaleX = flip
                    val breathe = if (action.key == "idle") 1f + 0.012f * sin(frameMs / 1000f * 2.1f) else 1f
                    scaleY = breathe * if (action.key == "jump" || action.key == "drop") 1f + 0.02f * sin(frameMs / 90f) else breathe
                    alpha = if (action.key == "sleep") 0.92f else 1f
                },
        ) {
            Crossfade(
                targetState = action.iconRes,
                animationSpec = tween(150),
                label = "petSprite",
            ) { res ->
                Image(
                    painter = painterResource(res),
                    contentDescription = action.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // ③ 气泡尾巴 + 嘴巴周围小泡泡/爱心
        Canvas(modifier = Modifier.matchParentSize()) {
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
                drawPath(tail, palette.surface.copy(alpha = 0.98f))
                drawPath(tail, palette.primary.copy(alpha = 0.24f), style = Stroke(width = 0.8f * u))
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
                    .widthIn(max = 168.dp)
                    .shadow(
                        elevation = 5.dp,
                        shape = RoundedCornerShape(14.dp),
                        clip = false,
                        ambientColor = palette.primary.copy(alpha = 0.16f),
                        spotColor = palette.primary.copy(alpha = 0.10f),
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                palette.surface.copy(alpha = 0.99f),
                                palette.surface.copy(alpha = 0.96f),
                            ),
                        ),
                    )
                    .border(1.dp, palette.primary.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = bubble.orEmpty(),
                    color = palette.text,
                    style = TextStyle(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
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
                            text = "当前余额：$amountText" + (turnLabel?.let { " · $it" } ?: ""),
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

/** v0.2.02：Aiqyll 展开卡片的 FactSet 单行（左标题右值）。 */
@Composable
private fun BalanceFactRow(title: String, value: String) {
    val palette = MiaoColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, color = palette.textSub, fontSize = 11.sp, lineHeight = 15.sp)
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            color = palette.text,
            style = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** v0.2.00：余额气泡状态圆点；刷新余额时做克制的呼吸提示（仅进度态动画，不常驻循环）。 */
@Composable
private fun BalanceStatusDot(color: Color, pulsing: Boolean) {
    // v0.3.11：呼吸透明度改为在绘制阶段读取（旧实现 .value 写在组合里，加载余额期间每帧重组状态点）
    val alphaState = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "balanceDot")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), repeatMode = RepeatMode.Reverse),
            label = "balanceDotAlpha",
        )
    } else null
    Box(
        modifier = Modifier
            .size(6.dp)
            .graphicsLayer { this.alpha = alphaState?.value ?: 1f }
            .clip(CircleShape)
            .background(color),
    )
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


/** v0.3.05：余额展示模型（胶囊与详情面板共用，避免两处口径不一致）。 */
private data class BalanceUiModel(
    val local: Boolean,
    val configured: Boolean,
    val loading: Boolean,
    val providerName: String,
    val amountText: String,
    val currencyText: String,
    val statusLabel: String,
    val breakdownText: String?,
    val sessionLabel: String,
    /** v0.3.12：全部已消耗金额（水滴余额按钮点击后的切换文案）。 */
    val spentText: String,
    /** v0.4.0：今日累计消耗（当前软件当天 usageRecords 汇总）。 */
    val todaySpentLabel: String,
    /** v0.4.0：官方总消耗（余额扩展面板中可用余额下方小字展示）。 */
    val officialTotalLabel: String,
    /** v0.4.0：本次会话消耗（扩展面板展示）。 */
    val sessionSpentLabel: String,
    /** v0.5.4：思考框内余额胶囊默认展示「本次消耗」（本次会话累计消耗金额）。 */
    val sessionShortLabel: String,
    val turnLabel: String?,
    val cacheLabel: String,
    val modelLabel: String,
    val isDeepSeek: Boolean,
    val lowBalance: Boolean,
    val hasError: Boolean,
    val capsuleText: String,
    val dotColor: Color,
)

private fun balanceUiModel(state: MiaoUiState, palette: com.muyun.miao.core.ui.MiaoPalette): BalanceUiModel {
    val local = state.engineMode == EngineMode.LOCAL
    val loading = state.balanceLoading && state.config.isConfigured && !local
    val providerName = state.effectiveProvider?.name?.takeIf { it.isNotBlank() } ?: when (state.config.provider) {
        CloudProvider.ANTHROPIC -> "Claude"
        CloudProvider.GEMINI -> "Gemini"
        else -> "OpenAI"
    }
    val balance = state.balance
    val amountText = balance?.let { CostEstimator.formatBalance(it.amount, it.currency) } ?: "¥ —"
    val currencyText = balance?.currency ?: "—"
    val isDeepSeek = listOf(
        state.config.baseUrl,
        state.config.model,
        state.effectiveProvider?.name.orEmpty(),
    ).any { it.contains("deepseek", true) }
    val alertLow = state.features.balanceAlertLow
    val lowBalance = isDeepSeek && alertLow > 0.0 && balance != null && balance.amount <= alertLow
    val hasError = state.balanceError.isNotBlank() && balance == null
    val statusLabel = when {
        local -> "本地引擎运行中"
        !state.config.isConfigured -> "等待配置"
        loading && balance == null -> "正在查询余额"
        hasError -> "查询失败 · 可点击刷新重试"
        balance != null && !balance.available -> "账户不可用"
        lowBalance -> "低于预警值 · 建议充值"
        balance != null -> "可用"
        else -> "待查询"
    }
    val breakdownText = balance?.let { b ->
        val granted = b.granted
        val topped = b.toppedUp
        if (granted == null && topped == null) null else buildString {
            if (topped != null) append("充值 ").append(CostEstimator.formatBalance(topped, b.currency))
            if (granted != null) {
                if (isNotEmpty()) append(" · ")
                append("赠送 ").append(CostEstimator.formatBalance(granted, b.currency))
            }
        }
    }
    val sessionCost = state.currentConversation?.totalCost ?: 0.0
    val sessionCurrency = state.currentConversation?.costCurrency ?: "CNY"
    // v0.3.12：思考框余额胶囊与详情卡「累计消耗」显示全部消耗金额（优先按 usage 记录汇总，多币种取占比最高币种；无记录回退全部会话累计）
    val (totalSpentCost, totalSpentCurrency) = run {
        val recs = state.usageRecords
        if (recs.isNotEmpty()) {
            val byCurrency = recs.groupBy { it.currency.ifBlank { "CNY" }.uppercase(Locale.ROOT) }
                .mapValues { (_, list) -> list.sumOf { it.cost } }
            val best = byCurrency.maxByOrNull { it.value }
            if (best != null) best.value to best.key else 0.0 to "CNY"
        } else {
            val sum = state.conversations.sumOf { it.totalCost }
            val cur = state.conversations.firstOrNull { it.costCurrency.isNotBlank() }?.costCurrency ?: "CNY"
            sum to cur
        }
    }
    // v0.4.0：金额统一 ¥ + 两位小数；今日累计消耗 = 软件当天 usageRecords；官方总消耗 = 服务商字段（缺省回退历史累计）
    val todayCost = CostEstimator.todayCost(state.usageRecords)
    val todaySpentLabel = CostEstimator.formatCost(todayCost, "CNY")
    val officialTotalLabel = CostEstimator.formatCost(balance?.totalSpent ?: totalSpentCost, balance?.currency ?: totalSpentCurrency)
    val sessionSpentLabel = CostEstimator.formatCost(sessionCost, sessionCurrency)
    val sessionShortLabel = "本次消耗 $sessionSpentLabel"
    val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !local }
    val cacheRate = state.cacheHitRateByConv[state.currentConversationId] ?: state.cacheHitRate
    val capsuleText = when {
        local -> "本地"
        !state.config.isConfigured -> "未配置"
        loading && balance == null -> "查询中"
        hasError -> "余额重试"
        balance != null -> amountText
        else -> "余额 —"
    }
    val dotColor = when {
        local -> palette.success
        hasError || lowBalance -> palette.danger
        loading -> palette.primary.copy(alpha = 0.55f)
        else -> palette.primary
    }
    return BalanceUiModel(
        local = local,
        configured = state.config.isConfigured,
        loading = loading,
        providerName = providerName,
        amountText = amountText,
        currencyText = currencyText,
        statusLabel = statusLabel,
        breakdownText = breakdownText,
        sessionLabel = "本次会话消耗 $sessionSpentLabel",
        spentText = "今日已耗 $todaySpentLabel",
        todaySpentLabel = todaySpentLabel,
        officialTotalLabel = officialTotalLabel,
        sessionSpentLabel = sessionSpentLabel,
        sessionShortLabel = sessionShortLabel,
        turnLabel = turnCost?.let { "本轮 -${CostEstimator.formatCost(it.cost, it.currency)}" },
        cacheLabel = cacheRate?.let { "${(it * 100f).roundToInt().coerceIn(0, 100)}%" } ?: "—",
        modelLabel = state.config.model.takeIf { it.isNotBlank() } ?: "未配置",
        isDeepSeek = isDeepSeek,
        lowBalance = lowBalance,
        hasError = hasError,
        capsuleText = capsuleText,
        dotColor = dotColor,
    )
}

/**
 * v0.3.06：余额「胶囊 ⇄ 卡片」形态融合组件。
 * - 收起态：右上角圆形胶囊（状态点 + 余额 + 脉动）；
 * - 点击展开：胶囊本体不消失，圆角 / 宽度 / 阴影连续形变为整行卡片；
 *   原胶囊的状态点（含脉动）与余额数字随 Crossfade 融入卡片头部，形成「胶囊长成卡片」的连续动效；
 * - 点击卡片头部或「收起」：形变回胶囊。
 */
@Composable
fun BalanceMorphCard(
    state: MiaoUiState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRefreshBalance: () -> Unit,
    onSaveBalanceAlert: (Double) -> Unit,
    onClose: () -> Unit,
    onDismissCost: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val m = balanceUiModel(state, palette)
    // v0.4.0（对齐 Aiqyll）：每轮会话结束，胶囊临时显示「本次会话消耗 ¥X.XX」5 秒后恢复正常可用余额；
    // 切换会话会重排 LaunchedEffect 键，自动取消旧计时，避免定时器叠加。
    val lastTurn = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId && !m.local }
    var flashTurn by remember { mutableStateOf<TurnCost?>(null) }
    LaunchedEffect(state.currentConversationId, lastTurn?.ts) {
        val ft = lastTurn
        if (ft != null) {
            flashTurn = ft
            delay(5000L)
            if (flashTurn?.ts == ft.ts) flashTurn = null
            onDismissCost()
        } else {
            flashTurn = null
        }
    }
    // v0.4.9（修复消耗余额显示异常）：闪现文案为「本次会话消耗」时展示会话累计总额（含本轮），
    // 旧实现误展示单轮 cost（复用 TurnCost），与「本次会话」口径不符看起来数字异常。
    val capsuleDisplay = flashTurn?.let { ft ->
        val total = state.currentConversation?.totalCost?.takeIf { it > 0.0 } ?: ft.cost
        val currency = state.currentConversation?.costCurrency?.takeIf { it.isNotBlank() } ?: ft.currency
        "本次会话消耗 ${CostEstimator.formatCost(total, currency)}"
    } ?: m.capsuleText
    var settingsOpen by remember { mutableStateOf(false) }
    val alertLow = state.features.balanceAlertLow
    fun openTopUp() {
        val opened = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/top_up"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, "无法打开充值页，请手动访问 platform.deepseek.com/top_up", Toast.LENGTH_SHORT).show()
        }
    }
    val accent = when {
        m.local -> palette.success
        m.lowBalance || m.hasError -> palette.danger
        else -> palette.primary
    }
    // v0.3.11：恢复完整形态融合动效（圆角 / 阴影高度 / 宽度高度 / 边框色 / 水带），但全部移入绘制阶段计算：
    // flow 在 graphicsLayer / drawWithContent 中读取，动画期间不再触发 BalanceMorphCard 重组（旧实现用
    // animateDpAsState / animateColorAsState 每帧重组整张卡片 + shadow 修饰符每帧重算阴影，造成掉帧）。
    val baseBorder = when {
        m.lowBalance || m.hasError -> palette.danger.copy(alpha = 0.35f)
        m.local -> palette.success.copy(alpha = 0.30f)
        else -> palette.hairline
    }
    val activeBorder = palette.primary.copy(alpha = 0.55f)
    val capsuleTextColor = when {
        m.lowBalance || m.hasError -> palette.danger
        m.local -> palette.success
        else -> palette.text
    }
    // v0.3.07：展开/收起「水流」过渡 —— flow 1=展开 0=收起；wave 两端为 0、中途为 1：
    // - 收起时：卡片以右上角为原点轻微压扁回弹、宽高向右上角收拢，高光水带从左向右流回原位并缩成胶囊；
    // - 展开时：方向相反，从右上角胶囊位置向左铺开成卡片。
    val flow = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded) {
        flow.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = tween(520, easing = MiaoMotion.Standard),
        )
    }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
        Column(
            modifier = Modifier
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
                .animateContentSize(
                    animationSpec = tween(440, easing = MiaoMotion.Standard),
                    alignment = Alignment.TopEnd,
                )
                .graphicsLayer {
                    // 始终锚定右上角（原胶囊位置）：圆角 999→20dp、阴影 4→9dp、轻微水波压扁/回弹
                    val p = flow.value.coerceIn(0f, 1f)
                    val radiusDp = 999.dp + (20.dp - 999.dp) * p
                    shape = RoundedCornerShape(radiusDp)
                    clip = true
                    shadowElevation = (4.dp + (9.dp - 4.dp) * p).toPx()
                    ambientShadowColor = accent.copy(alpha = 0.18f)
                    spotShadowColor = accent.copy(alpha = 0.10f)
                    transformOrigin = TransformOrigin(1f, 0f)
                    val w = sin(p * PI.toFloat()).coerceAtLeast(0f)
                    scaleX = 1f - 0.035f * w
                    scaleY = 1f - 0.022f * w
                }
                .background(palette.surface.copy(alpha = 0.97f))
                .drawWithContent {
                    drawContent()
                    val p = flow.value.coerceIn(0f, 1f)
                    // 描边：展开时由基础色渐变到主色（旧实现 animateColorAsState 每帧重组）
                    val inset = 0.5.dp.toPx()
                    val radiusPx = (999.dp.toPx() + (20.dp.toPx() - 999.dp.toPx()) * p)
                        .coerceAtMost(size.minDimension / 2f)
                    drawRoundRect(
                        color = lerp(baseBorder, activeBorder, p),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2f, size.height - inset * 2f),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    // 水流高光带：收起时从左向右扫回原胶囊位置，展开时从右向左铺开
                    val w = sin(p * PI.toFloat()).coerceAtLeast(0f)
                    if (w > 0.01f) {
                        val x = size.width * (1f - p)
                        val band = size.width * 0.30f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, accent.copy(alpha = 0.20f * w), Color.Transparent),
                                startX = x - band,
                                endX = x + band,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(size.width, size.height),
                        )
                    }
                },
        ) {
            // 头部：折叠态 = 原胶囊；展开态 = 卡片头部（同一状态点持续渲染，脉动动效不中断地融入卡片）
            Row(
                modifier = Modifier
                    .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
                    .heightIn(min = 38.dp)
                    .clickable(onClick = { if (expanded) onClose() else onToggle() })
                    .semantics {
                        contentDescription = if (expanded) "余额详情已展开，点击收起"
                        else "余额 ${m.capsuleText}，点击展开余额详情"
                    }
                    // v0.3.11：头部内边距固定，避免展开/收起时每帧重排文字（旧动画只差 3dp，视觉几乎无感）
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BalanceStatusDot(color = m.dotColor, pulsing = m.loading)
                Spacer(Modifier.width(if (expanded) 7.dp else 5.dp))
                // 收起态不占权重（胶囊按内容宽度紧贴右侧）；展开态占满剩余宽度（生长为卡片头部）
                val headSlotModifier = if (expanded) Modifier.weight(1f) else Modifier
                Box(modifier = headSlotModifier, contentAlignment = Alignment.CenterStart) {
                    Crossfade(targetState = expanded, animationSpec = tween(240), label = "balanceHeadMorph") { open ->
                        if (!open) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = capsuleDisplay,
                                    color = if (flashTurn != null) palette.primary else capsuleTextColor,
                                    style = TextStyle(
                                        fontSize = 11.5.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    maxLines = 1,
                                )
                                if (m.lowBalance && flashTurn == null) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "预警",
                                        color = palette.danger,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(palette.danger.copy(alpha = 0.10f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = m.providerName,
                                        color = palette.text,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = m.statusLabel,
                                        color = if (m.lowBalance || m.hasError) palette.danger else palette.textSub,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "收起",
                                    color = palette.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = expanded,
                // v0.3.11：恢复详情区展开/收起动效
                enter = fadeIn(tween(240, delayMillis = 60)) + expandVertically(
                    animationSpec = tween(360, easing = MiaoMotion.Standard),
                ),
                exit = fadeOut(tween(160)) + shrinkVertically(
                    animationSpec = tween(320, easing = MiaoMotion.Standard),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 11.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text("可用余额", color = palette.textSub, fontSize = 10.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = m.amountText,
                                color = when {
                                    m.local -> palette.success
                                    m.lowBalance || m.hasError -> palette.danger
                                    else -> palette.primary
                                },
                                style = TextStyle(fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                            // v0.4.0：官方总消耗仅在扩展面板中显示，位于可用余额下方小字弱化
                            Text(
                                text = "官方总消耗 ${m.officialTotalLabel}",
                                color = palette.textFaint,
                                fontSize = 9.5.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                            )
                            if (!m.breakdownText.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(text = m.breakdownText, color = palette.textSub, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("今日累计消耗", color = palette.textSub, fontSize = 10.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(text = m.todaySpentLabel, color = palette.text, style = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "本次会话消耗 ${m.sessionSpentLabel}",
                                color = palette.textSub,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline.copy(alpha = 0.7f)))
                    Spacer(Modifier.height(7.dp))
                    BalanceFactRow("当前模型", m.modelLabel)
                    Spacer(Modifier.height(3.dp))
                    BalanceFactRow("缓存命中率", m.cacheLabel)
                    Spacer(Modifier.height(3.dp))
                    BalanceFactRow("计费货币", m.currencyText)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (m.loading) "刷新中…" else "刷新余额",
                            color = palette.primary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(enabled = !m.loading) { onRefreshBalance() }.padding(vertical = 4.dp),
                        )
                        if (m.isDeepSeek) {
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = "去充值",
                                color = palette.primary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { openTopUp() }.padding(vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "余额预警",
                            color = palette.textSub,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable { settingsOpen = true }.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
    if (settingsOpen) {
        // v0.4.0：余额预警交互精简 —— 只展示当前余额 / 预警阈值 / 是否触发；快捷档位 + 数值校验 + 防抖保存
        val triggered = m.lowBalance
        var draft by remember(alertLow) {
            mutableStateOf(if (alertLow > 0.0) String.format(java.util.Locale.US, "%.2f", alertLow) else "")
        }
        var edited by remember { mutableStateOf(false) }
        val parsed = draft.trim().toDoubleOrNull()
        val invalid = draft.isNotBlank() && (parsed == null || parsed < 0.0 || parsed > 1_000_000.0)
        val validValue = when {
            draft.isBlank() -> 0.0
            invalid -> null
            else -> parsed?.let { Math.round(it * 100.0) / 100.0 }
        }
        LaunchedEffect(draft) {
            if (!edited || validValue == null) return@LaunchedEffect
            delay(450L)
            if (validValue != alertLow) onSaveBalanceAlert(validValue)
        }
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("余额预警", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("当前余额", color = palette.textSub, fontSize = 11.sp)
                            Text(m.amountText, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("预警阈值", color = palette.textSub, fontSize = 11.sp)
                            Text(
                                text = if (alertLow > 0.0) CostEstimator.formatBalance(alertLow, "CNY") else "未开启",
                                color = palette.text,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column {
                            Text("是否触发", color = palette.textSub, fontSize = 11.sp)
                            Text(
                                text = if (triggered) "已触发" else "未触发",
                                color = if (triggered) palette.danger else palette.textSub,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0.0, 5.0, 10.0, 20.0, 50.0, 100.0).forEach { preset ->
                            val selected = (validValue ?: alertLow) == preset
                            PillChip(
                                text = if (preset <= 0.0) "关闭" else "¥${preset.toInt()}",
                                selected = selected,
                                onClick = {
                                    edited = true
                                    draft = if (preset <= 0.0) "" else preset.toInt().toString()
                                    onSaveBalanceAlert(preset)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MiaoInput(
                        value = draft,
                        onValueChange = { v ->
                            if (v.length <= 10 && v.all { it.isDigit() || it == '.' }) {
                                edited = true
                                draft = v
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "自定义阈值（元），留空关闭",
                        singleLine = true,
                        minHeight = 44.dp,
                        shape = RoundedCornerShape(14.dp),
                        containerColor = palette.surface.copy(alpha = 0.72f),
                    )
                    if (invalid) {
                        Spacer(Modifier.height(4.dp))
                        Text("请输入 0–1000000 的金额", color = palette.danger, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = validValue
                    if (value != null) onSaveBalanceAlert(value)
                    settingsOpen = false
                }, enabled = !invalid) { Text("完成", color = palette.primary, fontWeight = FontWeight.SemiBold) }
            },
        )
    }
}

/**
 * v0.3.08：思考框右侧的轻量余额胶囊。
 * - 沿用原余额胶囊样式（状态点 + 余额文案），整体淡化（低透明度 + 细描边 + 无阴影）；
 * - 入场随思考框一起淡入（不再单独做水滴弹跳）；
 * - v0.5.4（用户要求）：默认显示「本次消耗 ¥x」（本次会话累计消耗），点击切换到「官网剩余余额」，再点切回；
 * - 不打开详情面板（详情面板由非运行态的余额胶囊展开）。
 */
@Composable
fun DropletBalanceButton(
    state: MiaoUiState,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val palette = MiaoColors.current
    val m = balanceUiModel(state, palette)
    // false = 默认「本次消耗」；true = 官网剩余余额（点击切换）
    var showRemaining by remember { mutableStateOf(false) }
    LaunchedEffect(state.currentConversationId) { showRemaining = false }
    // v0.3.11：恢复淡胶囊入场动画（透明度 + 缩放 460ms），但用 Animatable 在 graphicsLayer 读取，避免逐帧重组
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(460, easing = MiaoMotion.Standard)) }
    val hasBalance = state.balance != null
    // v0.3.14：即使官网余额暂未取到，点击也可查看「软件使用累计消耗」（按 usageRecords 统计）
    val canToggle = !preview && !m.local && m.configured
    val remainingText = when {
        preview -> "—"
        m.local -> "本地"
        !m.configured -> "未配置"
        m.loading && !hasBalance -> "查询中"
        m.hasError -> "重试"
        hasBalance -> m.capsuleText
        else -> "—"
    }
    // 默认展示本次会话消耗；不可切换（本地/未配置/预览）时保持原状态文案
    val display = when {
        preview -> remainingText
        !m.configured || m.local -> remainingText
        canToggle && !showRemaining -> m.sessionShortLabel
        else -> remainingText
    }
    val accent = when {
        m.local -> palette.success
        canToggle && !showRemaining -> palette.warning
        m.lowBalance || m.hasError -> palette.danger
        else -> palette.primary
    }
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .graphicsLayer {
                val a = appear.value
                transformOrigin = TransformOrigin(1f, 0.5f)
                alpha = (0.78f * a).coerceIn(0f, 1f)
                scaleX = 0.88f + 0.12f * a
                scaleY = 0.88f + 0.12f * a
            }
            .animateContentSize(animationSpec = tween(220, easing = MiaoMotion.Standard))
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.55f))
            .border(1.dp, accent.copy(alpha = 0.22f), shape)
            .clickable(enabled = canToggle) { showRemaining = !showRemaining }
            .semantics {
                contentDescription = if (canToggle) {
                    if (showRemaining) "余额胶囊：当前显示官网剩余余额 ${m.capsuleText}，点击切回本次消耗"
                    else "余额胶囊：当前显示${m.sessionShortLabel}，点击查看官网剩余余额"
                } else "余额胶囊：$display"
            }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 原胶囊同款状态点（淡化）
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.70f)),
        )
        Spacer(Modifier.width(4.dp))
        Crossfade(targetState = display, animationSpec = tween(180), label = "softCapsuleText") { text ->
            Text(
                text = text,
                color = accent.copy(alpha = 0.86f),
                style = TextStyle(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}
