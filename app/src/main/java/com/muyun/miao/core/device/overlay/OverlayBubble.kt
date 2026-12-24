package com.muyun.miao.core.device.overlay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.R
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.OVERLAY_ENTER_MS
import com.muyun.miao.core.ui.OVERLAY_EXIT_MS
import com.muyun.miao.core.ui.Radius
import com.muyun.miao.core.ui.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

/**
 * 形象基准直径（dp）；实际尺寸 = 基准 × 球缩放。
 *
 * 数值来自 [OverlayWindowGeometry]：服务侧算窗口宽也用它，这里再写一份字面量就会
 * 出现"内容比窗口宽 / 窄"的裁切与偏移（V1.82）。
 */
private val AVATAR_BASE_SIZE = OverlayWindowGeometry.AVATAR_BASE_SIZE_DP.toFloat()

/** 气泡基准宽度（dp）；实际宽度 = 基准 × 缩放，与服务侧窗口宽共用同一常量，固定值不再是内容驱动。 */
private val BUBBLE_BASE_WIDTH_DP = OverlayWindowGeometry.BUBBLE_BASE_WIDTH_DP.toFloat()

/** 「好的，继续～」这类过渡语停留时长。 */
private const val ACK_VISIBLE_MS = 1_600L

/**
 * 判定「用户已回到底部」的容差（dp）。
 *
 * 只在**手势/惯性结束的那一刻**读一次，不参与逐帧判定，所以它只影响「差几个像素算到底」这一点体感：
 * 贴底后常残留 1-3px（像素位置由浮点累加而来），给 0 会把"明明已经到底"判成没到底；
 * 24dp 又小于一行正文高，用户真想停在半途看历史时不会被误判成"已回底部"。
 */
private val BUBBLE_FOLLOW_BOTTOM_SLACK: Dp = 24.dp

/**
 * [androidx.compose.foundation.ScrollState.maxValue] 在**首次布局之前**的哨兵值。
 *
 * foundation 1.10 实测 ScrollState 的 `_maxValueState` 初值就是 Int.MAX_VALUE（表示"内容高度还未知"，
 * 由 setter 在首帧 measure 后夹取）。把它当成滚动目标会把 value 写成 2.1e9，
 * 因此每次读 maxValue 都要先跳过它。
 */
private const val SCROLL_UNMEASURED = Int.MAX_VALUE


/**
 * 悬浮窗的全部内容：状态收藏（形象）、展开气泡、问题卡片、授权卡片。
 *
 * 组件不持有服务引用，所有动作经 lambda 回调给服务——这样 Compose 部分可以脱离
 * WindowManager 单独预览/测试，服务那边只管窗口生命周期。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/presentation/OverlayBubble.kt
 * Modified: 主题色从 MaterialTheme.semanticColors/colorScheme 适配为沐云杪AI 的 MiaoColors；FeatherIcons 换为 material-icons-core；
 *           collectAsStateWithLifecycle 换为 collectAsState；其余布局、文案与交互逻辑照搬。
 */
@Composable
internal fun AgentOverlayContent(
    feed: OverlayFeed,
    settings: OverlaySettingsRepository,
    questions: AskUserQuestionManager,
    permissions: ToolPermissionManager,
    onToggleCollapsed: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    /** 长按悬浮球：直接回到主软件（用户原话：长按快速返回主软件）。 */
    onLongPress: () -> Unit
) {
    val display by settings.displayFlow.collectAsState(initial = OverlayDisplaySettings())
    val render = rememberOverlayState(feed, questions, permissions)

    OverlayBall(
        display = display,
        phase = render.phase,
        onToggleCollapsed = onToggleCollapsed,
        onDrag = onDrag,
        onDragEnd = onDragEnd,
        onLongPress = onLongPress
    )
}

@Composable
private fun OverlayBall(
    display: OverlayDisplaySettings,
    phase: OverlayPhase,
    onToggleCollapsed: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onLongPress: () -> Unit
) {
    // 球用 **ballScale**，与气泡缩放解耦：用户可以把球单独调小而不影响正文字号。
    val avatar = rememberAvatar(display.avatarPath)
    val avatarSize = (AVATAR_BASE_SIZE * display.ballScale).dp
    // 悬浮球是纯图形按钮，没有文字：TalkBack 用户靠这条语义才知道它是什么、点了会怎样。
    val ballDescription = stringResource(R.string.overlay_ball_content_desc)

    var dragging by remember { mutableStateOf(false) }
    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { dragging = true },
            onDragEnd = {
                dragging = false
                onDragEnd()
            },
            onDragCancel = { dragging = false }
        ) { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
        }
    }

    Box(
        modifier = Modifier
            .wrapContentSize()
            // 内边距必须跟着球一起缩放：窗口宽是 (56 + 2×2)×ballScale，写死 2dp 的话
            // ballScale=0.6 时内容 37.6dp 会撑破 36dp 的窗口，头像被压小、右下状态点被裁掉（V1.82）。
            // 单边值取自 OverlayWindowGeometry，与服务侧算窗口宽共用同一常量，避免改一边漏一边。
            .padding((OverlayWindowGeometry.BALL_PADDING_DP * display.ballScale).dp)
            .alpha(if (dragging) 0.88f else 1f)
            .graphicsLayer {
                val s = if (dragging) 0.94f else 1f
                scaleX = s
                scaleY = s
            }
            .then(dragModifier)
    ) {
        OverlayAvatar(
            size = avatarSize,
            bitmap = avatar,
            phase = phase,
            expanded = !display.collapsed,
            // 先裁成圆形再 clickable：否则点击涟漪按矩形范围绘制，按下瞬间会出现一块
            // 方形阴影/涟漪（用户反馈的"正方形黑影"）。裁圆后涟漪只落在圆内。
            modifier = Modifier
                .clip(CircleShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = ballDescription
                    role = Role.Button
                }
                // 单击展开/收起，长按回主软件：两个动作都落在同一个圆上，
                // 且必须放在 clip 之后，涟漪才只在圆内绘制（同 V1.83 的方形黑影修复）
                .combinedClickable(
                    onClick = onToggleCollapsed,
                    onLongClick = onLongPress
                )
        )
    }
}

/**
 * 气泡窗口的内容：**只有卡片**，不含形象。
 *
 * 形象单独占一个窗口（[OverlayBall]），两窗口各管各的尺寸：气泡高度怎么变都影响不到球的窗口，
 * 所以点开/收起时球不会位移（V1.79 修"上下跳动"）。气泡的显示/隐藏由服务做透明度渐变动画。
 */
@Composable
internal fun AgentBubbleContent(
    feed: OverlayFeed,
    settings: OverlaySettingsRepository,
    questions: AskUserQuestionManager,
    permissions: ToolPermissionManager,
    onOpenInApp: () -> Unit,
    /**
     * 气泡相对球的位置（服务侧算好灌进来）。
     *
     * 有默认值：老的调用点/预览不需要改签名；默认值与原来"球在左下"的假定一致。
     */
    anchor: StateFlow<BubbleAnchor> = MutableStateFlow(BubbleAnchor()),
    /** 点气泡标题栏的「收起」：与点球是同一个动作，不另存状态。 */
    onCollapse: () -> Unit = {},
    /**
     * 从气泡直接跳到「本次任务所属的会话」。
     *
     * 与「长按球回主软件」的分工：长按是"回到 App 当前所在的页面"，本回调是"回到**这条任务**
     * 的会话"。后台跑着多条会话时，只回 App 很可能落在另一个会话上，用户得自己在抽屉里找。
     */
    onOpenSession: (String) -> Unit = {}
) {
    val display by settings.displayFlow.collectAsState(initial = OverlayDisplaySettings())
    val render = rememberOverlayState(feed, questions, permissions)
    val bubbleAnchor by anchor.collectAsState()

    var ackVisible by remember { mutableStateOf(false) }
    LaunchedEffect(ackVisible) {
        if (ackVisible) {
            delay(ACK_VISIBLE_MS)
            ackVisible = false
        }
    }
    val onAnswered: () -> Unit = {
        feed.onPhase(OverlayPhase.WORKING)
        ackVisible = true
    }

    BubbleCard(
        state = render,
        display = display,
        anchor = bubbleAnchor,
        onCollapse = onCollapse,
        onOpenSession = onOpenSession,
        ackVisible = ackVisible,
        onOpenInApp = onOpenInApp,
        onAnswerSingle = { payload, questionText, label ->
            questions.resolve(
                payload.id,
                UserQuestionAnswer(listOf(SingleAnswer(questionText, listOf(label))))
            )
            onAnswered()
        },
        onAnswerMulti = { payload, questionText, labels ->
            questions.resolve(
                payload.id,
                UserQuestionAnswer(listOf(SingleAnswer(questionText, labels.toList())))
            )
            onAnswered()
        },
        onPermission = { request, choice ->
            permissions.resolve(request.id, choice)
            onAnswered()
        }
    )
}

/**
 * 把会话流状态与两个待决 Manager 合成一份展示态。
 *
 * 三者用**同一个 combine**：分别收集会在两个 Manager 各自 emit 的间隙出现"一帧 question 已空、
 * permission 还没到"的中间态，表现为内容类型抖动。
 */
@Composable
private fun rememberOverlayState(
    feed: OverlayFeed,
    questions: AskUserQuestionManager,
    permissions: ToolPermissionManager
): OverlayUiState {
    val render by remember(feed, questions, permissions) {
        combine(
            feed.state,
            questions.pendingQuestion,
            permissions.pendingRequest
        ) { state, question, permission ->
            val waiting = question != null || permission != null
            state.copy(
                question = question,
                permission = permission,
                phase = if (waiting) OverlayPhase.WAITING_USER else state.phase
            )
        }
    }.collectAsState(initial = feed.state.value)
    return render
}

/** 气泡卡片本体：状态正文 / 问题卡片 / 授权卡片三选一，固定宽度、限高内滚。 */
@Composable
private fun BubbleCard(
    state: OverlayUiState,
    display: OverlayDisplaySettings,
    anchor: BubbleAnchor,
    onCollapse: () -> Unit,
    onOpenSession: (String) -> Unit,
    ackVisible: Boolean,
    onOpenInApp: () -> Unit,
    onAnswerSingle: (PendingUserQuestion, String, String) -> Unit,
    onAnswerMulti: (PendingUserQuestion, String, Set<String>) -> Unit,
    onPermission: (PendingToolPermission, PermissionChoice) -> Unit
) {
    val palette = MiaoColors.current
    val scale = display.bubbleScale
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxBubbleHeight = OverlayWindowGeometry.maxBubbleHeightDp(screenHeightDp).dp
    // 贴合角跟着球的位置走：球在左下 → 左下收小；球在右上 → 右上收小。
    // 固定左下角是旧实现的问题——球一翻到右边/下方，"小尖角"就指向空气，看着像两张无关的卡片。
    val bubbleShape = when (anchor.corner) {
        BubbleCorner.BOTTOM_START -> RoundedCornerShape(Radius.xl, Radius.xl, Radius.xl, Radius.xs)
        BubbleCorner.BOTTOM_END -> RoundedCornerShape(Radius.xl, Radius.xl, Radius.xs, Radius.xl)
        BubbleCorner.TOP_START -> RoundedCornerShape(Radius.xs, Radius.xl, Radius.xl, Radius.xl)
        BubbleCorner.TOP_END -> RoundedCornerShape(Radius.xl, Radius.xs, Radius.xl, Radius.xl)
    }

    // 滚动容器必须活过重组：流式更新时悬浮窗每秒都在重组，每次新建 ScrollState 等于每次把
    // 视口重置回顶部——这正是 V1.82 修复的「内容超高后停在顶部、跟不上下游」的根因。
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val bottomSlackPx = with(density) { BUBBLE_FOLLOW_BOTTOM_SLACK.roundToPx() }
    // 是否跟随底部。**只有用户自己的手势能改它**（下面两个 effect）：
    // 内容变高、程序性 scrollTo 都不参与判定——否则"内容变高"会被误判成"用户上滚"，
    // 且一帧走错就永久失去跟随（V1.82 QA 复核出的原实现缺陷）。
    var followBottom by remember { mutableStateOf(true) }
    // 区分「用户手势引起的滚动结束」与「程序 scrollTo 引起的滚动结束」——后者不该参与跟随意愿判定，
    // 否则块级增长落在投递延迟里会被误判成用户上滚（V1.82 已知低危残留）。
    var userScrollPending by remember { mutableStateOf(false) }

    val contentKind = OverlayContentKind.of(state)
    // 问题/授权卡片的身份 key：同一类内容换一张卡（id 变了）也要跳回顶部重新读。
    val cardId = state.question?.id ?: state.permission?.id

    // 用户一按下拖动就立刻退出跟随：他要回看历史，这期间内容再变高也不能把视口从他手指下抽走。
    // 用"拖动开始"这个事实而不是"逐帧比离底距离"，是为了让流式增长永远无法影响意愿。
    // 拖动开始/抬起/取消都置 userScrollPending：只有这一类滚动结束时才允许重新判定意愿。
    LaunchedEffect(scrollState) {
        scrollState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    followBottom = false
                    userScrollPending = true
                }

                is DragInteraction.Stop, is DragInteraction.Cancel -> userScrollPending = true
                else -> Unit
            }
        }
    }

    // 手势与惯性都停下时，按"当下这一刻"的位置决定是否恢复跟随（距底 ≤ 容差即恢复）。
    // 之所以用 isScrollInProgress：内容变高不会让这条 flow 发射，于是流式追加正文永远
    // 不会把 followBottom 翻成 false。bottomSlackPx 进 key，density 变化后按新密度重算。
    LaunchedEffect(scrollState, bottomSlackPx) {
        snapshotFlow { scrollState.isScrollInProgress }
            .collect { scrolling ->
                // 只有"用户手势那次滚动"结束才判定一次：程序性 scrollTo 也会让 isScrollInProgress
                // 翻 false，若参与判定，投递延迟内的块级增长会被误算成"用户上滚"。
                if (!scrolling && userScrollPending) {
                    userScrollPending = false
                    val max = scrollState.maxValue
                    // 布局之前 maxValue 是哨兵值，此时没有"底部"可言，跳过（首次测量后由第 3 段贴底）
                    if (max != SCROLL_UNMEASURED) {
                        followBottom = max - scrollState.value <= bottomSlackPx
                    }
                }
            }
    }

    // 内容变高（maxValue 变化）后，若仍在跟随就贴底。scrollTo 用挂起版而非 animateScrollTo：
    // 流式更新期间动画会不断被新高度打断并排队累积，看起来像上下抖动（V1.74 的教训）。
    // contentKind == STATUS 守卫是刻意冗余：卡片模式下这里彻底不参与，避免与第 4 段的
    // "卡片回顶部"在同一帧争抢滚动目标（两个 effect 的协程次序不该决定用户看到顶部还是底部）。
    LaunchedEffect(scrollState.maxValue) {
        val max = scrollState.maxValue
        if (followBottom && contentKind == OverlayContentKind.STATUS && max != SCROLL_UNMEASURED) {
            scrollState.scrollTo(max)
        }
    }

    // 内容类型切换：
    // · 问题/授权卡片 → 回顶部并退出跟随（读题要从「问题文本」开始，贴底只能看到最后一个选项）
    // · 回到状态正文 → 恢复跟随并贴底，否则长回复永久停在顶部（QA 复核缺陷 1）
    LaunchedEffect(contentKind, cardId) {
        if (contentKind == OverlayContentKind.STATUS) {
            followBottom = true
            val max = scrollState.maxValue
            if (max != SCROLL_UNMEASURED) scrollState.scrollTo(max)
        } else {
            followBottom = false
            scrollState.scrollTo(0)
        }
    }

    Surface(
        shape = bubbleShape,
        color = palette.surface,
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.16f))
    ) {
        // 固定宽度（基准 240dp × 缩放）+ 限高内滚：窗口只跟高度打交道，横向永远不变。
        // 正文**不做任何交叉淡入淡出**：流式文本逐字更新，两层同时存在就会叠字（V1.75）。
        Column(
            modifier = Modifier
                .width((BUBBLE_BASE_WIDTH_DP * scale).dp)
                .heightIn(max = maxBubbleHeight)
                .clipToBounds()
                // v0.2.00：顶部品牌色微渐变（克制，不抢正文），与悬浮球展开态光环呼应
                .background(
                    Brush.verticalGradient(
                        listOf(
                            palette.primary.copy(alpha = 0.055f),
                            Color.Transparent,
                            Color.Transparent,
                        ),
                    ),
                )
                .verticalScroll(scrollState)
                .padding((12 * scale).dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            when (contentKind) {
                OverlayContentKind.QUESTION -> state.question?.let { question ->
                    QuestionCard(
                        payload = question,
                        scale = scale,
                        onAnswerSingle = onAnswerSingle,
                        onAnswerMulti = onAnswerMulti,
                        onOpenInApp = onOpenInApp
                    )
                }

                OverlayContentKind.PERMISSION -> state.permission?.let { request ->
                    PermissionCard(
                        request = request,
                        scale = scale,
                        onResolve = onPermission,
                        onOpenInApp = onOpenInApp
                    )
                }

                OverlayContentKind.STATUS -> StatusBubble(
                    state = state,
                    display = display,
                    ackVisible = ackVisible,
                    onCollapse = onCollapse,
                    onOpenSession = {
                        state.sessionId?.let { sid -> onOpenSession(sid) }
                    }
                )
            }
        }
    }
}

/** 气泡正文的三种结构；只用于内容切换动画的 targetState，不参与业务判断。 */
private enum class OverlayContentKind {
    STATUS, QUESTION, PERMISSION;

    companion object {
        fun of(state: OverlayUiState): OverlayContentKind = when {
            state.question != null -> QUESTION
            state.permission != null -> PERMISSION
            else -> STATUS
        }
    }
}

// region 形象

/**
 * 读形象：优先用户自定义文件，缺失/解码失败回退 assets 默认图；两者都没有返回 null，
 * 由 [OverlayAvatar] 画占位。默认图由设计侧后补，所以这里必须对"文件不存在/损坏"完全免疫。
 *
 * [remember] 以路径为 key：只在换形象时解码一次。悬浮窗每秒都会重组（计时器），
 * 每次重组重新解码 512px 的位图会直接把主线程拖住。
 */
@Composable
private fun rememberAvatar(path: String?): ImageBitmap? {
    val context = LocalContext.current
    return remember(path) {
        runCatching {
            // 悬浮球默认形象 = 打包素材：`assets/overlay/whale_girl.webp`（v0.1.68 重新设计：蓝发鲸鱼少女）
            // 换图只需替换这一份素材即可。
            if (path.isNullOrBlank()) {
                context.assets.open(OverlaySettingsRepository.DEFAULT_AVATAR_ASSET)
                    .use { decodeAvatar(it)?.asImageBitmap() }
            } else {
                File(path).inputStream().use { decodeAvatar(it)?.asImageBitmap() }
            }
        }.getOrNull()
    }
}


/** 形象解码：按 512 目标算 inSampleSize，避免大图（自定义形象可能被用户塞了原图）整张进内存。 */
private fun decodeAvatar(input: InputStream, targetPx: Int = 512): Bitmap? {
    val bytes = input.readBytes()
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest > 0 && longest / sample > targetPx) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

/** 占位提示：拿不到图就画主色圆底 + 一个字，绝不空白。 */
@Composable
private fun OverlayAvatar(
    size: Dp,
    bitmap: ImageBitmap?,
    phase: OverlayPhase,
    modifier: Modifier = Modifier,
    /** 气泡是否展开：展开时球外面加一圈主色描边，让"球开着"这件事在球上就能看出来。 */
    expanded: Boolean = false
) {
    val palette = MiaoColors.current
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                // 不用 shadow：悬浮窗本身浮在系统层，再叠一层阴影收益低，
                // 且个别 ROM 会把圆形阴影画成方形色块（点击时尤其明显）。
                // v0.2.00：占位底改为品牌色渐变，头像透明边缘不再透出硬色块
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.primary, palette.primaryDeep))),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(size).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = stringResource(R.string.overlay_avatar_placeholder),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.onPrimary
                )
            }
        }
        // 展开态：外圈品牌色柔光环 + 1.5dp 主色描边，让「气泡开着」在球上就能看出来
        if (expanded) {
            Box(
                modifier = Modifier
                    .size(size)
                    .border(3.dp, palette.primary.copy(alpha = 0.16f), CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                // 展开态用主色细环（1.5dp）+ 常态 1dp 弱边框：两态是同一根线变色变粗，
                // 不是再加一层圆，避免球看起来"胖了一圈"和窗口宽对不上。
                .border(
                    width = if (expanded) 1.5.dp else 1.dp,
                    color = if (expanded) {
                        palette.primary.copy(alpha = 0.78f)
                    } else {
                        palette.hairline
                    },
                    shape = CircleShape
                )
        )
        statusDotColor(phase)?.let { color ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((11 * (size.value / AVATAR_BASE_SIZE)).dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.5.dp, palette.surface, CircleShape)
            )
        }
    }
}

/** 状态点：运行中=success、等你决定=warning、结束=primary、用户主动停止=中性灰、空闲=不画。 */
@Composable
private fun statusDotColor(phase: OverlayPhase): Color? {
    val palette = MiaoColors.current
    return when (phase) {
        OverlayPhase.THINKING, OverlayPhase.WORKING -> palette.success
        OverlayPhase.WAITING_USER -> palette.warning
        OverlayPhase.DONE, OverlayPhase.FAILED -> palette.primary
        // 主动停止不是"出问题"，用中性色：红色/强调色会让人以为任务异常结束
        OverlayPhase.CANCELLED -> palette.textFaint
        // v0.1.45：交付了文件但模型没声明完成，同样用中性色（既不是完成也不是出错）
        OverlayPhase.DELIVERED -> palette.textSub
        OverlayPhase.IDLE -> null
    }
}

// endregion

// region 状态气泡

@Composable
private fun StatusBubble(
    state: OverlayUiState,
    display: OverlayDisplaySettings,
    ackVisible: Boolean,
    onCollapse: () -> Unit,
    onOpenSession: () -> Unit
) {
    val palette = MiaoColors.current
    val scale = display.bubbleScale
    val bodyStyle = MaterialTheme.typography.bodySmall.copy(fontSize = (12 * scale).sp)

    // 标题行：状态圆点 + 阶段词 + 圆形收起键（点球也能收起；气泡里保留同一个出口）
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val accent = statusDotColor(state.phase) ?: palette.primary
        Box(
            modifier = Modifier
                .size((7 * scale).dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width((6 * scale).dp))
        Text(
            text = phaseLabel(state.phase),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = (11 * scale).sp),
            color = palette.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size((24 * scale).dp)
                .clip(CircleShape)
                .background(palette.text.copy(alpha = 0.05f))
                .clickable(role = Role.Button, onClick = onCollapse),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.overlay_collapse),
                tint = palette.textSub,
                modifier = Modifier.size((12 * scale).dp)
            )
        }
    }
    AnimatedVisibility(
        visible = ackVisible,
        enter = fadeIn(tween(OVERLAY_ENTER_MS)),
        exit = fadeOut(tween(OVERLAY_EXIT_MS))
    ) {
        Text(
            text = stringResource(R.string.overlay_ack_continue),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = (12 * scale).sp),
            color = palette.success
        )
    }
    state.title?.takeIf { it.isNotBlank() }?.let { title ->
        if (state.sessionId != null) {
            // 「打开会话」= 标题本身。v0.2.00：做成带底色/描边的链接卡，可点性一眼可见；
            // 240dp 的标题栏只放得下一个图标按钮（×），任务名兼作链接最省高度。
            val linkShape = RoundedCornerShape(Radius.md)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(linkShape)
                    .background(palette.primary.copy(alpha = 0.07f))
                    .border(1.dp, palette.primary.copy(alpha = 0.14f), linkShape)
                    // onClickLabel 让 TalkBack 读成「任务名，打开会话」而不是只有一个标题：
                    // 标题本身没有"可点"的形态线索（没有按钮外观），读屏用户需要这半句
                    .clickable(
                        onClickLabel = stringResource(R.string.overlay_open_session),
                        role = Role.Button,
                        onClick = onOpenSession
                    )
                    .padding(horizontal = (8 * scale).dp, vertical = (5 * scale).dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = (13 * scale).sp),
                    color = palette.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                // 「›」不参与省略：标题被截断时它仍在，链接属性不会消失
                Text(
                    text = "›",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = (14 * scale).sp),
                    color = palette.primary.copy(alpha = 0.75f),
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = (13 * scale).sp),
                color = palette.text,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (display.showProgress) {
        state.progress?.let { progress ->
            val fraction = (OverlayFeed.progressPercent(progress.done, progress.total) / 100f).coerceIn(0f, 1f)
            // v0.2.00：自绘圆角进度条 + 右侧百分比（替代默认 Material 进度条，更贴合气泡圆角语言）
            Column(verticalArrangement = Arrangement.spacedBy((4 * scale).dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((5 * scale).dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.text.copy(alpha = 0.08f))
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            palette.primary.copy(alpha = 0.72f),
                                            palette.primary,
                                        ),
                                    ),
                                ),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.overlay_progress_format,
                            progress.done,
                            progress.total
                        ) + (progress.current?.let { " · $it" } ?: ""),
                        style = bodyStyle,
                        color = palette.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(fraction * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = (10 * scale).sp),
                        color = palette.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (display.showThinking) {
        state.thinking?.takeIf { it.isNotBlank() }?.let { thinking ->
            Text(
                text = thinking,
                style = bodyStyle.copy(lineHeight = (17 * scale).sp),
                color = palette.textSub,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (display.showReply) {
        state.reply?.takeIf { it.isNotBlank() }?.let { reply ->
            Text(
                text = reply,
                style = bodyStyle.copy(lineHeight = (18 * scale).sp, fontWeight = FontWeight.Medium),
                color = palette.text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val meta = buildList {
        if (display.showTokens && state.phase != OverlayPhase.IDLE &&
            (state.tokensIn > 0 || state.tokensOut > 0)
        ) {
            add(
                stringResource(
                    R.string.overlay_tokens_format,
                    OverlayFeed.formatTokens(state.tokensIn),
                    OverlayFeed.formatTokens(state.tokensOut)
                )
            )
        }
        if (display.showModel) add(state.model ?: "—")
        if (display.showBalance) add(state.balance ?: "—")
        if (display.showElapsed) add(elapsedLabel(state))
    }.filter { it.isNotBlank() }
    if (meta.isNotEmpty()) {
        Text(
            text = meta.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (10 * scale).sp,
                fontFeatureSettings = "tnum",
            ),
            color = palette.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 已运行时长；结束时停在总时长上（不再涨）。 */
@Composable
private fun elapsedLabel(state: OverlayUiState): String {
    val startedAt = state.startedAtMs ?: return ""
    val running = state.phase == OverlayPhase.THINKING ||
        state.phase == OverlayPhase.WORKING ||
        state.phase == OverlayPhase.WAITING_USER
    val now by produceState(initialValue = System.currentTimeMillis(), running) {
        while (running) {
            value = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val anchor = if (running) now else state.updatedAtMs
    val seconds = ((anchor - startedAt) / 1000L).coerceAtLeast(0L)
    val minutes = seconds / 60
    return if (minutes > 0) "${minutes}m${seconds % 60}s" else "${seconds}s"
}

@Composable
private fun phaseLabel(phase: OverlayPhase): String = stringResource(
    when (phase) {
        OverlayPhase.IDLE -> R.string.overlay_state_idle
        OverlayPhase.THINKING -> R.string.overlay_state_thinking
        OverlayPhase.WORKING -> R.string.overlay_state_working
        OverlayPhase.WAITING_USER -> R.string.overlay_state_waiting
        OverlayPhase.DONE -> R.string.overlay_state_done
        OverlayPhase.FAILED -> R.string.overlay_state_failed
        // 用户主动停止不能报「出错了」：任务是被叫停的，不是异常终止
        OverlayPhase.CANCELLED -> R.string.overlay_state_cancelled
        // v0.1.45：交付了文件但模型没声明完成，不能标「已完成」
        OverlayPhase.DELIVERED -> R.string.overlay_state_delivered
    }
)

// endregion

// region 问题卡片 / 授权卡片

@Composable
private fun QuestionCard(
    payload: PendingUserQuestion,
    scale: Float,
    onAnswerSingle: (PendingUserQuestion, String, String) -> Unit,
    onAnswerMulti: (PendingUserQuestion, String, Set<String>) -> Unit,
    onOpenInApp: () -> Unit
) {
    val palette = MiaoColors.current
    val item = payload.questions.firstOrNull() ?: return
    // 只做第一题：多题/自由输入属于长表单，悬浮窗里做会挡视线，引导回 App
    var picked by remember(payload.id) { mutableStateOf<Set<String>>(emptySet()) }

    Text(
        text = item.header,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = (10 * scale).sp),
        color = palette.primary
    )
    Text(
        text = item.question,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = (12 * scale).sp),
        color = palette.text,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
    )
    if (payload.questions.size > 1) {
        Text(
            text = stringResource(
                R.string.overlay_more_questions,
                payload.questions.size - 1
            ),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = (10 * scale).sp),
            color = palette.textFaint
        )
    }

    item.options.forEach { option ->
        val selected = option.label in picked
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.md))
                .background(
                    if (selected) palette.primary.copy(alpha = 0.14f)
                    else palette.glassSoft
                )
                .clickable {
                    if (item.multiSelect) {
                        picked = if (selected) picked - option.label else picked + option.label
                    } else {
                        onAnswerSingle(payload, item.question, option.label)
                    }
                }
                .padding(horizontal = Spacing.sm, vertical = 8.dp)
        ) {
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = (12 * scale).sp),
                color = if (selected) palette.primary else palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (item.multiSelect) {
        TextButton(
            enabled = picked.isNotEmpty(),
            onClick = { onAnswerMulti(payload, item.question, picked) }
        ) {
            Text(stringResource(R.string.overlay_confirm))
        }
    }
    TextButton(onClick = onOpenInApp) {
        Text(
            text = stringResource(R.string.overlay_answer_in_app),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun PermissionCard(
    request: PendingToolPermission,
    scale: Float,
    onResolve: (PendingToolPermission, PermissionChoice) -> Unit,
    onOpenInApp: () -> Unit
) {
    val palette = MiaoColors.current
    Text(
        text = stringResource(R.string.overlay_permission_wants, request.toolName),
        style = MaterialTheme.typography.bodySmall.copy(fontSize = (12 * scale).sp),
        color = palette.text,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    // 只给两行摘要：完整参数在 App 里看，悬浮窗里放长文本会盖住半个屏幕
    val summary = remember(request.id) {
        request.summary.lineSequence()
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("\n")
            .take(160)
    }
    Text(
        text = summary,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = (10 * scale).sp),
        color = palette.textSub,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.heightIn(max = (40 * scale).dp)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        // 「始终允许」故意不给：悬浮窗误触代价太大，记忆型授权只留在 App 内
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(Radius.md))
                .background(palette.primary.copy(alpha = 0.14f))
                .clickable { onResolve(request, PermissionChoice.ONCE) }
                .padding(horizontal = Spacing.sm, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.overlay_permission_allow_once),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = (11 * scale).sp),
                color = palette.primary
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(Radius.md))
                .background(palette.glassSoft)
                .clickable { onResolve(request, PermissionChoice.REJECT) }
                .padding(horizontal = Spacing.sm, vertical = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.overlay_permission_reject),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = (11 * scale).sp),
                color = palette.textSub
            )
        }
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text = stringResource(R.string.overlay_answer_in_app),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = (10 * scale).sp),
            color = palette.primary,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .clickable { onOpenInApp() }
        )
    }
}

// endregion
