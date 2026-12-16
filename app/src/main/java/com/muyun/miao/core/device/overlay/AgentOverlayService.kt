package com.muyun.miao.core.device.overlay

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.muyun.miao.MainActivity
import com.muyun.miao.R
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.ui.OVERLAY_ENTER_MS
import com.muyun.miao.core.ui.OVERLAY_EXIT_MS
import com.muyun.miao.core.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 气泡入场的起始缩放：只影响 View 绘制，不改窗口尺寸。 */
private const val BUBBLE_ENTER_SCALE = 0.96f

/** 气泡入场/退场的位移（dp）：从球那一侧"推出来"，收起时再推回去。 */
private const val BUBBLE_SLIDE_DP = 6f

/**
 * 后台悬浮窗：把 Agent 的实时状态画成一个可拖可点的小鲸鱼。
 *
 * 几个必须遵守的约束（都是踩过坑的）：
 * 1. **窗口 flag 绝不能带 FLAG_NOT_TOUCHABLE**——那样气泡里的按钮永远点不到；
 *    只用 `FLAG_NOT_FOCUSABLE`（不抢输入法）保证既能点又不抢焦点。
 * 2. **Compose 需要一个完整的宿主**：WindowManager 里没有 Activity，必须自己提供
 *    Lifecycle + SavedStateRegistry + ViewModelStore 三者，否则 `rememberSaveable` 直接抛异常。
 * 3. **解绑要彻底**：`removeViewImmediate` + `DisposeOnDetachedFromWindowOrReleasedFromPool`，
 *    否则 Compose 的 recomposer 会挂着旧 View 不放，表现为内存只涨不降。
 * 4. **不自启**：`START_NOT_STICKY`。被系统杀掉后由"下一次任务开始"重新拉起，
 *    这是 Android 12+ 后台启动前台服务限制下唯一稳妥的路径（也避免死循环重启）。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/service/AgentOverlayService.kt
 * Modified: 去 Hilt 注入改为 MiaoServices 单例；基类由 LifecycleService 改为普通 Service（不新增 lifecycle-service 依赖，生命周期仍由自带 scope 管理）；
 *           主题容器改为 OverlayMiaoTheme；通知小图标换为应用自有图标；EXTRA_OPEN_SESSION_ID 包名改为 com.muyun.miao；其余逻辑照搬。
 */
class AgentOverlayService : android.app.Service() {

    companion object {
        private const val TAG = "AgentOverlay"

        /** 通知渠道 id；在 MiaoNotificationCenter.ensureChannels 里注册。 */
        const val CHANNEL_ID = "agent_overlay"
        private const val NOTIFICATION_ID = 1003

        /**
         * 「从气泡跳到会话」的 Intent extra：值为会话 id。
         *
         * 放在服务里而不是 MainActivity 里，是为了让"谁发、谁收"共用同一个常量：
         * 两端各写一份字符串，改一边就静默失效（点了跳不过去，还查不出原因）。
         */
        const val EXTRA_OPEN_SESSION_ID = "com.muyun.miao.extra.OPEN_SESSION_ID"

        /** 服务是否在跑；OverlayController 用它避免重复 startForegroundService。 */
        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private val feed: OverlayFeed
        get() = MiaoServices.overlayFeed
    private val settings: OverlaySettingsRepository
        get() = MiaoServices.overlaySettings
    private val questions: AskUserQuestionManager
        get() = MiaoServices.askUserQuestions
    private val permissions: ToolPermissionManager
        get() = MiaoServices.toolPermissions

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    // 两个窗口：球一个、气泡一个。球窗口尺寸恒定（形象大小），展开/收起都不改它 →
    // 球在屏幕上的位置天然不会动（V1.79 修"点一下上下跳动"）。
    private var ballView: ComposeView? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var ballOwner: OverlayViewOwner? = null

    private var bubbleView: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleOwner: OverlayViewOwner? = null

    /**
     * 气泡高度变化监听。
     *
     * 抽成字段而不是内联 lambda：解绑时必须把它摘掉，否则 WindowManager 回收 View 的瞬间
     * 还会回调到已销毁的服务；`setOnLayoutChangeListener` 是 @hide API，只能靠
     * `removeOnLayoutChangeListener` 摘，所以必须持有引用。
     */
    private var bubbleLayoutListener: View.OnLayoutChangeListener? = null

    /** 由"收起 X 秒无事件"策略隐藏窗口时记下的时间戳；有新事件再显示。 */
    private var hiddenAtMs: Long = 0L
    private var destroying: Boolean = false
    private var latestDisplay = OverlayDisplaySettings()

    /**
     * 是否已经从 DataStore 对齐过持久化的收起态。
     *
     * 只对齐一次：之后 latestDisplay.collapsed 由服务内存态独占维护（[setCollapsed]），
     * 回读只更新其余显示项，避免"写库 → 回读 → 再驱动一次动画"打乱连点节奏。
     */
    private var collapsedStateAdopted = false

    /** 球与气泡的视觉间隙（dp）。 */
    private val bubbleGapDp = 2f

    /** 气泡淡入淡出序号：每次显隐自增，用来丢弃过期的动画结束回调。 */
    private var bubbleAnimToken = 0

    /** 气泡当前相对球的位置；Compose 侧据此决定"贴合角"收哪一边。 */
    private val bubbleAnchor = MutableStateFlow(BubbleAnchor())

    /**
     * 本次展开是否由用户**手动点开**。
     *
     * 用户点球的本意是"我要看"，所以只要期间没有新任务跑起来，就**不许**被空闲自动收起
     * （V2.21 修"点开几秒就自己消失"）。一旦有新任务事件（思考/执行/等待）到来，就交还给
     * 自动收起策略：任务结束后的安静窗口到了仍然会收起，避免气泡永远占屏。
     */
    private var expandedByUser = false

    /** v0.1.20 优化：任务开始时自动展开气泡、任务结束停留片刻后自动收起（用户点过球则交还用户控制）。 */
    private var prevTaskActive = false
    private var autoExpandedByTask = false
    private var autoCollapseAtMs = 0L

    private var latestPositionX = 0.02f
    private var latestPositionY = 0.55f

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundSafely()

        // 缓存显示配置：策略循环每秒都要用，不能每秒去读一次 DataStore
        scope.launch {
            settings.displayFlow.collect { display ->
                val sizeChanged = display.bubbleScale != latestDisplay.bubbleScale ||
                    display.ballScale != latestDisplay.ballScale
                val alphaChanged = display.bubbleAlpha != latestDisplay.bubbleAlpha
                // 收起态由内存态**独占**（入口只有 [setCollapsed]）：持久化值只在首次对齐一次，
                // 之后不再由回读驱动。之前两条路径各驱动一次显隐动画，动画互相 cancel，
                // 且连点时 DataStore 还没写完 → 第二次点击读到旧值，等于没点（V1.82）。
                val adoptPersistedCollapsed = !collapsedStateAdopted
                collapsedStateAdopted = true
                latestDisplay = if (adoptPersistedCollapsed) {
                    display
                } else {
                    display.copy(collapsed = latestDisplay.collapsed)
                }
                if (sizeChanged) applyScale()
                if (alphaChanged) applyBubbleVisibility(expanded = !latestDisplay.collapsed, animate = false)
                // 首次对齐：重启后要把上次的收起/展开状态还原出来（窗口已挂时才有意义）
                if (adoptPersistedCollapsed && ballView != null) {
                    applyBubbleVisibility(expanded = !latestDisplay.collapsed, animate = false)
                }
            }
        }

        if (hasOverlayPermission(this)) {
            attachOverlay()
        } else {
            // 没有权限时不添加窗口、也不循环弹权限框，只在通知里提示去开启
            FileLogger.w(TAG, "缺悬浮窗权限，仅保留通知")
        }

        scope.launch { policyLoop() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    /**
     * 屏幕尺寸变了（旋转/分屏/折叠屏展开）后按持久化比例重新落位。
     *
     * 窗口的 x/y 是像素，不会跟着 Configuration 自动换算；不重新落位就会出现
     * "竖屏拖到右下角 → 转横屏后球跑到屏幕外"。这只是越界回收，不是边缘吸附。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyPosition(latestPositionX, latestPositionY)
        syncBubblePosition()
    }

    override fun onDestroy() {
        destroying = true
        detachOverlay()
        scope.cancel()
        isRunning = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    // region 窗口挂载

    private fun attachOverlay() {
        if (destroying || ballView != null) return
        val (screenW, screenH) = screenSize()

        val ballOwnerLocal = OverlayViewOwner().apply { onCreate() }
        val ballSizePx = ballWidthPx(latestDisplay)
        val ball = ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool
            )
            setViewTreeLifecycleOwner(ballOwnerLocal)
            setViewTreeSavedStateRegistryOwner(ballOwnerLocal)
            setViewTreeViewModelStoreOwner(ballOwnerLocal)
            setContent {
                OverlayMiaoTheme {
                    AgentOverlayContent(
                        feed = feed,
                        settings = settings,
                        questions = questions,
                        permissions = permissions,
                        onToggleCollapsed = { toggleCollapsed() },
                        onDrag = { dx, dy -> moveBy(dx, dy) },
                        // 松手即定：只把当前位置落库，不做任何吸附/回弹动画
                        onDragEnd = { persistPosition() },
                        // 长按悬浮球 = 回主软件：不展开气泡、不打断当前 AI 任务
                        onLongPress = { openApp() }
                    )
                }
            }
        }
        val ballLp = baseParams(ballSizePx).apply {
            x = (screenW * latestPositionX).toInt()
            // y 语义：距屏幕底部的距离（越大越靠上）
            y = (screenH * latestPositionY).toInt()
        }

        val bubbleOwnerLocal = OverlayViewOwner().apply { onCreate() }
        val bubble = ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool
            )
            setViewTreeLifecycleOwner(bubbleOwnerLocal)
            setViewTreeSavedStateRegistryOwner(bubbleOwnerLocal)
            setViewTreeViewModelStoreOwner(bubbleOwnerLocal)
            setContent {
                OverlayMiaoTheme {
                    AgentBubbleContent(
                        feed = feed,
                        settings = settings,
                        questions = questions,
                        permissions = permissions,
                        onOpenInApp = { openApp() },
                        anchor = bubbleAnchor,
                        onCollapse = { setCollapsed(true) },
                        // 点气泡里的「打开会话」：带 sessionId 回主软件，直达这条任务
                        onOpenSession = { sessionId -> openApp(sessionId) }
                    )
                }
            }
        }
        val bubbleLp = baseParams(bubbleWidthPx(latestDisplay)).apply {
            // 注意：这里**不要**设 params.alpha。窗口 alpha 与 View alpha 是两套机制，
            // 之前两者混用导致窗口整体透明、而动画只改 View alpha → 气泡永远看不见（V1.80 修）。
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        bubble.alpha = 0f

        // 气泡高度随流式正文增长，"贴球上方还是翻到球下方"要按实测高度重算。
        // 只在高度真的变了才重排：updateViewLayout 会再触发一轮布局，靠尺寸比较打断递归。
        val layoutListener = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@OnLayoutChangeListener
            syncBubblePosition()
        }
        bubble.addOnLayoutChangeListener(layoutListener)
        bubbleLayoutListener = layoutListener

        runCatching {
            windowManager.addView(ball, ballLp)
            windowManager.addView(bubble, bubbleLp)
        }.onFailure {
            FileLogger.e(TAG, "添加悬浮窗失败", it)
            bubble.removeOnLayoutChangeListener(layoutListener)
            bubbleLayoutListener = null
            runCatching { windowManager.removeViewImmediate(ball) }
            runCatching { windowManager.removeViewImmediate(bubble) }
            ballOwnerLocal.onDestroy()
            bubbleOwnerLocal.onDestroy()
            return
        }

        ballView = ball
        ballParams = ballLp
        ballOwner = ballOwnerLocal
        bubbleView = bubble
        bubbleParams = bubbleLp
        bubbleOwner = bubbleOwnerLocal
        hiddenAtMs = 0L

        syncBubblePosition()
        applyBubbleVisibility(expanded = !latestDisplay.collapsed, animate = false)

        // 位置是比例值，需要等 px 换算后才能落位；先做一次语义迁移（顶部比例 → 底部比例），
        // 再读出来应用，避免老用户升级后悬浮窗跳到屏幕另一头
        scope.launch {
            runCatching { settings.migratePositionToBottomAnchor() }
            val (rx, ry) = settings.positionFlow.first()
            latestPositionX = rx
            latestPositionY = ry
            applyPosition(rx, ry)
        }
    }

    /** 两类窗口共用的参数：宽固定、高自适应、底部锚定、不抢焦点。 */
    private fun baseParams(widthPx: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            // 只 NOT_FOCUSABLE（不抢输入法/回车键）；一定不能加 NOT_TOUCHABLE，否则卡片按钮点不动。
            // 气泡在隐藏态时由 [applyBubbleVisibility] 单独加 NOT_TOUCHABLE，让空白区放行触摸。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            // 底部锚定：球以底边为基准，气泡向上长，球不受影响
            gravity = Gravity.BOTTOM or Gravity.START
        }

    private fun detachOverlay() {
        val ball = ballView ?: return
        val bubble = bubbleView
        ballView = null
        ballParams = null
        bubbleView = null
        bubbleParams = null
        // 先摘布局监听再移除窗口：否则 removeViewImmediate 触发的最后一次布局回调
        // 还会拿着已经要销毁的 params 去 updateViewLayout，抛异常刷日志。
        val listener = bubbleLayoutListener
        bubbleLayoutListener = null
        if (listener != null && bubble != null) {
            runCatching { bubble.removeOnLayoutChangeListener(listener) }
        }
        bubble?.let { runCatching { windowManager.removeViewImmediate(it) } }
        runCatching { windowManager.removeViewImmediate(ball) }
            .onFailure { FileLogger.w(TAG, "移除悬浮球失败: ${it.message}") }
        ballOwner?.onDestroy()
        ballOwner = null
        bubbleOwner?.onDestroy()
        bubbleOwner = null
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        @Suppress("DEPRECATION")
        val metrics = resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /**
     * 气泡贴顶时至少要留出的竖直空间：真实状态栏（含刘海/挖孔）高度。
     *
     * 写死 24dp 在刘海屏上会让气泡顶边压进状态栏甚至挖孔区，平板上又留白过多，
     * 所以优先读系统 insets；拿不到（API < 30 / 异常）时回退 24dp。
     */
    private fun topSafeInsetPx(): Int {
        val fallback = (24 * resources.displayMetrics.density).toInt()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return fallback
        return runCatching {
            windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(
                    WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
                )
                .top
                .coerceAtLeast(fallback)
        }.getOrDefault(fallback)
    }

    // endregion

    // region 拖动与位置

    /**
     * 气泡贴在球的**右上角**：左边贴球右边缘、底边高于球顶一个 gap。
     *
     * y 是"距屏幕底部的距离"（越大越靠上），所以"贴在球上方"就是把球的 y 再加上球高与 gap。
     * 球越靠近屏幕顶部，这个值越大——大到超过屏幕高度时气泡就整个跑到屏幕之外，
     * 用户看到的现象是"点了球什么都没出现"（V1.82）。因此必须按实测高度做一次翻转判定：
     * 上方放得下就放上方（并把顶边压在状态栏以下），放不下就翻到球的下方。
     */
    private fun syncBubblePosition() {
        val bp = ballParams ?: return
        val bubbleLp = bubbleParams ?: return
        val view = bubbleView ?: return
        val density = resources.displayMetrics.density
        val ballSize = ballWidthPx(latestDisplay)
        val bubbleWidth = bubbleWidthPx(latestDisplay)
        val gap = (bubbleGapDp * density).toInt()
        val (screenW, screenH) = screenSize()

        // 落位与"贴合角"在同一个纯函数里算：位置和视觉朝向必须来自同一次判断，
        // 分两处算一定会出现"气泡翻到左边、圆角还收在左下"的错位。
        val placement = placeBubble(
            ballX = bp.x,
            ballY = bp.y,
            ballSize = ballSize,
            bubbleWidth = bubbleWidth,
            bubbleHeight = view.height,
            screenWidth = screenW,
            screenHeight = screenH,
            gapPx = gap,
            topInsetPx = topSafeInsetPx()
        )
        bubbleLp.x = placement.x
        bubbleLp.y = placement.y
        if (bubbleAnchor.value != placement.anchor) {
            bubbleAnchor.value = placement.anchor
        }
        applyBubblePivot(view, placement.anchor)
        runCatching { windowManager.updateViewLayout(view, bubbleLp) }
    }

    /** 缩放入场要从"球那一侧"长出来：把变换原点设成贴合角。 */
    private fun applyBubblePivot(view: View, anchor: BubbleAnchor) {
        if (view.width <= 0 || view.height <= 0) return
        view.pivotX = if (anchor.ballOnRight) view.width.toFloat() else 0f
        view.pivotY = if (anchor.ballBelow) view.height.toFloat() else 0f
    }

    /** 沿"远离球"的方向的位移（px）；入场从该位移回到 0，退场再推回去。 */
    private fun bubbleSlideOffset(anchor: BubbleAnchor): Pair<Float, Float> {
        val off = BUBBLE_SLIDE_DP * resources.displayMetrics.density * latestDisplay.bubbleScale
        val dx = if (anchor.ballOnRight) off else -off
        val dy = if (anchor.ballBelow) -off / 2f else off / 2f
        return dx to dy
    }

    private fun moveBy(dx: Float, dy: Float) {
        val params = ballParams ?: return
        val view = ballView ?: return
        val (screenW, screenH) = screenSize()
        val ballSize = ballWidthPx(latestDisplay)
        params.x = (params.x + dx.toInt()).coerceIn(0, (screenW - ballSize).coerceAtLeast(0))
        // 底部锚点：手指往下拖（dy > 0）时窗口离底部更近 → y 减小
        params.y = (params.y - dy.toInt()).coerceIn(0, (screenH - ballSize).coerceAtLeast(0))
        runCatching { windowManager.updateViewLayout(view, params) }
        syncBubblePosition()
    }

    /**
     * 松手只落位，**不做任何吸附**。
     *
     * 早期版本松手会贴到最近的左右边缘（V2.17）。那是把"别挡视线"当成了普适诉求，
     * 但用户实际会把球停在任意位置：贴在半屏中间盯进度、挂在某个按钮旁边随手点、
     * 分屏时贴着自己那一侧的角落。吸附会把"我放这里"直接改写成"系统认为该在那里"，
     * 手感上是一次无法撤销的位移，比挡一点内容更难受。
     *
     * 因此拖动结束只做两件事：钳进屏幕内（moveBy 已经做了）+ 落库。
     * 不要在这里加回弹/惯性/边缘动画——那只是把"吸附"换个名字。
     */
    private fun persistPosition() {
        val params = ballParams ?: return
        val (screenW, screenH) = screenSize()
        if (screenW <= 0 || screenH <= 0) return
        latestPositionX = (params.x.toFloat() / screenW).coerceIn(0f, 1f)
        latestPositionY = (params.y.toFloat() / screenH).coerceIn(0f, 1f)
        scope.launch { settings.setPosition(latestPositionX, latestPositionY) }
    }

    private fun applyPosition(rx: Float, ry: Float) {
        val params = ballParams ?: return
        val view = ballView ?: return
        val (screenW, screenH) = screenSize()
        // 比例是跨屏幕尺寸的语义，换算完必须再钳一次：横竖屏切换后同一个比例可能落到新屏幕外，
        // 不钳的话球会"消失"（窗口在屏幕外，点不到）。
        val ballSize = ballWidthPx(latestDisplay)
        params.x = (screenW * rx).toInt().coerceIn(0, (screenW - ballSize).coerceAtLeast(0))
        params.y = (screenH * ry).toInt().coerceIn(0, (screenH - ballSize).coerceAtLeast(0))
        runCatching { windowManager.updateViewLayout(view, params) }
        syncBubblePosition()
    }

    // endregion

    /**
     * 气泡显示/隐藏：透明度 + 轻微缩放（0.96→1），球窗口一个像素都不动。
     *
     * 只改 View 的 alpha/scale，不改窗口 LayoutParams 的宽高：窗口重排会让球跟着跳。
     * 入场用减速插值、退场用加速插值，与全站弹层节奏一致；缩放是纯装饰，不参与命中判定。
     *
     * 隐藏时补 `FLAG_NOT_TOUCHABLE`，让气泡原位置的触摸穿到下面去；显示时先摘掉该 flag 再加淡入，
     * 否则淡入期间点不到按钮。
     */
    private fun applyBubbleVisibility(expanded: Boolean, animate: Boolean = true) {
        val view = bubbleView ?: return
        val lp = bubbleParams ?: return
        // 连续快速点击时，上一段动画可能还在跑：先取消，避免两段动画叠加导致
        // 透明度在中间值抖动、或淡出结束回调把刚展开的气泡又设成不可点（V1.81）。
        view.animate().cancel()
        val token = ++bubbleAnimToken
        if (expanded) {
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            lp.alpha = 1f
            runCatching { windowManager.updateViewLayout(view, lp) }
            val target = latestDisplay.bubbleAlpha
            val (dx, dy) = bubbleSlideOffset(bubbleAnchor.value)
            applyBubblePivot(view, bubbleAnchor.value)
            if (animate) {
                // 只有从「完全隐藏」展开时才压到 0.96 并带上位移：淡出中途又点开时保留当前状态，
                // 动画自然接续，不会突然跳回小尺寸/跳一下位置。
                if (view.alpha < 0.01f) {
                    view.scaleX = BUBBLE_ENTER_SCALE
                    view.scaleY = BUBBLE_ENTER_SCALE
                    view.translationX = dx
                    view.translationY = dy
                }
                view.animate().alpha(target)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationX(0f)
                    .translationY(0f)
                    .setDuration(OVERLAY_ENTER_MS.toLong())
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                view.alpha = target
                view.scaleX = 1f
                view.scaleY = 1f
                view.translationX = 0f
                view.translationY = 0f
            }
        } else {
            if (animate) {
                val (dx, dy) = bubbleSlideOffset(bubbleAnchor.value)
                view.animate().alpha(0f)
                    .scaleX(BUBBLE_ENTER_SCALE)
                    .scaleY(BUBBLE_ENTER_SCALE)
                    .translationX(dx)
                    .translationY(dy)
                    .setDuration(OVERLAY_EXIT_MS.toLong())
                    .setInterpolator(AccelerateInterpolator())
                    .withEndAction {
                        // 只有"仍然处在收起态"才补 NOT_TOUCHABLE：防止用户在淡出中途又点开时，
                        // 这段延迟回调把可见的气泡设成点不动（表现为"气泡亮着但按钮没反应"）。
                        if (token != bubbleAnimToken) return@withEndAction
                        // 退场结束复位缩放/位移：隐藏态不留 0.96 与偏移残值，下次展开由入场分支统一设起点
                        view.scaleX = 1f
                        view.scaleY = 1f
                        view.translationX = 0f
                        view.translationY = 0f
                        val cur = bubbleParams ?: return@withEndAction
                        cur.flags = cur.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        bubbleView?.let { runCatching { windowManager.updateViewLayout(it, cur) } }
                    }
                    .start()
            } else {
                view.alpha = 0f
                view.scaleX = 1f
                view.scaleY = 1f
                view.translationX = 0f
                view.translationY = 0f
                lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                runCatching { windowManager.updateViewLayout(view, lp) }
            }
        }
        syncBubblePosition()
    }

    /**
     * 唯一的收起/展开入口：写内存态 → 立刻触发一次显隐动画 → 异步落库。
     *
     * 点球和"空闲自动收起"都走这里，保证一次状态变化只驱动一次动画。
     * 内存态先写：连点时第二次点击必须看到刚刚的结果，否则两次读到同一个旧值等于没点（V1.82）。
     */
    private fun setCollapsed(collapsed: Boolean, animate: Boolean = true) {
        if (latestDisplay.collapsed == collapsed) return
        latestDisplay = latestDisplay.copy(collapsed = collapsed)
        applyBubbleVisibility(expanded = !collapsed, animate = animate)
        scope.launch { settings.setCollapsed(collapsed) }
    }

    /** 点球：只切气泡显隐，球不动。 */
    private fun toggleCollapsed() {
        val collapsing = !latestDisplay.collapsed
        // 展开=用户主动要看：锁定"不自动收起"，直到有新任务事件接管
        expandedByUser = !collapsing
        // 用户手动操作后不再自动收起/自动展开
        autoExpandedByTask = false
        autoCollapseAtMs = 0L
        setCollapsed(collapsing)
    }

    /** 缩放变化：两个窗口的宽度都要跟着改，再同步一次相对位置。 */
    private fun applyScale() {
        val ball = ballView ?: return
        val bubble = bubbleView ?: return
        val (screenW, screenH) = screenSize()
        val ballSize = ballWidthPx(latestDisplay)
        ballParams?.let { lp ->
            lp.width = ballSize
            // 放大后原来贴边的位置可能把窗口顶出屏幕：按新尺寸重新钳一次再落位。
            // 只缩小场景下这行是空操作（值本来就在范围内）。
            lp.x = lp.x.coerceIn(0, (screenW - ballSize).coerceAtLeast(0))
            lp.y = lp.y.coerceIn(0, (screenH - ballSize).coerceAtLeast(0))
            runCatching { windowManager.updateViewLayout(ball, lp) }
        }
        bubbleParams?.let { lp ->
            lp.width = bubbleWidthPx(latestDisplay)
            runCatching { windowManager.updateViewLayout(bubble, lp) }
        }
        syncBubblePosition()
    }

    private fun openApp(sessionId: String? = null) {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    // 只有"打开会话"才带 extra：长按球仍是原来的"回主软件"，不该改变用户所在的页面
                    if (!sessionId.isNullOrBlank()) {
                        putExtra(EXTRA_OPEN_SESSION_ID, sessionId)
                    }
                }
            )
        }.onFailure { FileLogger.w(TAG, "打开应用失败: ${it.message}") }
    }

    /**
     * 每秒跑一次的"该收起来了吗/该藏起来了吗"判定。
     *
     * 用轮询而不是在每个事件上算：收起依赖"安静了多久"，本质是时间维度，只有定时器能表达。
     * 1s 粒度对 8/15/30s 的阈值足够，代价可忽略（一次 StateFlow 读 + 一次属性判断）。
     */
    private suspend fun policyLoop() {
        while (scope.isActive) {
            delay(1_000L)
            if (destroying) return
            // 用户中途给了权限（从系统设置返回）：把窗口补上
            if (ballView == null && hiddenAtMs == 0L && hasOverlayPermission(this)) {
                attachOverlay()
            }
            val state = feed.state.value
            val now = System.currentTimeMillis()
            // 等待用户拍板（回答提问 / 授权）期间一律不收也不藏：OverlayPhase.WAITING_USER
            // 是 Compose 侧把两个 Manager 的待决请求合成出来的，feed 里根本不存在这个 phase，
            // 所以必须在这里单独判一次——否则 waiting 期间 feed.phase 可能是 DONE
            // （任务收尾再追问），被"安静够久"判定收掉，用户看不到要选的选项（V1.82）。
            val waiting = questions.pendingQuestion.value != null ||
                permissions.pendingRequest.value != null
            // v0.1.20 优化：新任务开始时自动展开气泡展示实时进度；进入终态后先停留约 2.6 秒再自动收起
            val taskActive = state.phase == OverlayPhase.THINKING ||
                state.phase == OverlayPhase.WORKING
            if (taskActive && !prevTaskActive && !waiting) {
                if (latestDisplay.collapsed) {
                    autoExpandedByTask = true
                    setCollapsed(false)
                }
            }
            if (!taskActive && prevTaskActive && autoExpandedByTask) {
                autoCollapseAtMs = now + 2600L
            }
            prevTaskActive = taskActive
            if (autoCollapseAtMs > 0L && now >= autoCollapseAtMs) {
                autoCollapseAtMs = 0L
                if (autoExpandedByTask) {
                    autoExpandedByTask = false
                    setCollapsed(true)
                }
            }
            // 新任务开始就把展开控制权交还自动策略：之后任务结束的安静窗口到了仍会收起
            if (state.phase == OverlayPhase.THINKING ||
                state.phase == OverlayPhase.WORKING ||
                waiting
            ) {
                expandedByUser = false
            }
            if (!waiting && !expandedByUser && !latestDisplay.collapsed && OverlayPolicy.shouldCollapse(
                    nowMs = now,
                    updatedAtMs = state.updatedAtMs,
                    phase = state.phase,
                    idleHideSeconds = latestDisplay.idleHideSeconds
                )
            ) {
                // 走统一入口：自动收起也必须真的把气泡淡出，不能只写库
                setCollapsed(true)
            }
            if (!waiting && ballView != null && OverlayPolicy.shouldHideBody(
                    nowMs = now,
                    updatedAtMs = state.updatedAtMs,
                    phase = state.phase,
                    collapsed = latestDisplay.collapsed
                )
            ) {
                // 记"真正藏起来的时刻"，不能用 state.updatedAtMs：未开始任务时它是 0，
                // 会把 hiddenAtMs 也置成 0，紧接着被"补上窗口"分支重新挂上 →
                // 每秒 attach/detach，真机上就是球一闪一闪（V1.82）。
                hiddenAtMs = now
                detachOverlay()
            }
            // 有新事件就把藏起来的窗口放回来（服务始终保留，不重新申请前台服务）
            if (ballView == null && hiddenAtMs > 0L && state.updatedAtMs > hiddenAtMs) {
                attachOverlay()
            }
        }
    }

    /**
     * 球窗口宽度：形象基准 × 球缩放（下限已放宽到 0.6）。
     *
     * 比头像多出的部分是 OverlayBall 的左右内边距（单边 [OverlayWindowGeometry.BALL_PADDING_DP]，
     * 且同样跟着 ballScale 缩放）。两者共用同一个常量，内边距一旦不占这份余量就会出现
     * "内容比窗口宽"→ 头像被压小、状态点被裁（V1.82）。
     */
    private fun ballWidthPx(display: OverlayDisplaySettings): Int {
        val baseDp = OverlayWindowGeometry.BALL_WINDOW_BASE_WIDTH_DP
        return (baseDp * display.ballScale * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    }

    /**
     * 气泡窗口宽度：**严格等于内容宽度**（基准 240dp × 缩放）。
     *
     * 不能再加余量：窗口是透明的但仍会拦截触摸，比内容宽出来的那几 dp 就是一片
     * "点了没反应"的死区，也会让球靠右翻转到左侧时贴合间隙看起来不对（V1.82）。
     * 1dp 边框画在内容内部，不需要额外留量。
     */
    private fun bubbleWidthPx(display: OverlayDisplaySettings): Int {
        val baseDp = OverlayWindowGeometry.BUBBLE_BASE_WIDTH_DP
        return (baseDp * display.bubbleScale * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    }

    // region 前台通知

    private fun startForegroundSafely() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_miao)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(
                getString(
                    if (hasOverlayPermission(this)) R.string.overlay_notification_text
                    else R.string.overlay_notification_no_permission
                )
            )
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    android.app.PendingIntent.FLAG_IMMUTABLE or
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
        runCatching { startForeground(NOTIFICATION_ID, notification) }
            .onFailure { FileLogger.w(TAG, "startForeground 失败: ${it.message}") }
    }

    // endregion
}

/**
 * 给 ComposeView 用的最小宿主：Lifecycle + SavedStateRegistry + ViewModelStore。
 *
 * WindowManager 里的 View 没有 Activity 兜底，三者缺一都会在用到 `rememberSaveable`
 * 或 `viewModel()` 时抛 IllegalStateException。用 `LifecycleRegistry` 手动推到 RESUMED，
 * 才能让 `collectAsStateWithLifecycle` 真正开始收集。
 */
private class OverlayViewOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry: LifecycleRegistry by lazy { LifecycleRegistry(this) }
    private val savedStateController: SavedStateRegistryController =
        SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun onCreate() {
        savedStateController.performAttach()
        // 悬浮窗没有需要恢复的实例状态，传 null 即可
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
