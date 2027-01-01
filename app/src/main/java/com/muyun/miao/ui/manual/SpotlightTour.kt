package com.muyun.miao.ui.manual

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.util.FileLogger
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.nav.Screen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 聚光灯高亮区域（按屏幕宽高比例 0..1 定义，仅作为锚点尚未测量时的兜底）。 */
data class TourTarget(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * 单个功能教学步骤：
 * - anchor：真实控件锚点 id（由界面上的 Modifier.tourAnchor(id) 测量实际布局坐标，聚光灯与按钮完全对齐）；
 * - target：无 anchor 或锚点未就绪时的比例兜底；两者都为 null 时整屏压暗、居中展示卡片（完成页）。
 * - openDrawer / openWorkbench：该功能位于抽屉或工作台内时，进入此步自动展开对应面板。
 */
data class TourStep(
    val id: String,
    val title: String,
    val desc: String,
    val screen: Screen?,
    val anchor: String? = null,
    val target: TourTarget? = null,
    val openDrawer: Boolean = false,
    val openWorkbench: Boolean = false,
)

/**
 * 聚光灯锚点注册表（v0.1.73）：
 * 页面上真实功能控件通过 Modifier.tourAnchor(id) 上报其在根布局中的矩形；
 * 覆盖层按当前步骤的 anchor 取真实矩形绘制高亮孔，彻底替代原先写死的屏幕比例（会因机型/字体/状态栏偏移）。
 */
object TourAnchors {
    private val _bounds = androidx.compose.runtime.mutableStateMapOf<String, Rect>()
    val bounds: Map<String, Rect> get() = _bounds
    // v0.3.11：未在引导期间时只写普通缓存，不写 SnapshotStateMap；避免余额展开/输入框高度变化等
    // 任意布局动画每帧触发 onGloballyPositioned → 快照状态写入（重复重组/无效化来源之一）
    private val cache = HashMap<String, Rect>()

    fun update(id: String, rect: Rect) {
        if (rect.width <= 1f || rect.height <= 1f) return
        val old = cache[id]
        if (old != null &&
            old.left == rect.left && old.top == rect.top &&
            old.right == rect.right && old.bottom == rect.bottom
        ) {
            return
        }
        cache[id] = rect
        if (SpotlightTour.isActive) _bounds[id] = rect
    }

    /** 引导开始时把已有缓存同步到可观察 Map，供覆盖层首帧取到真实控件矩形。 */
    fun syncActive() {
        cache.forEach { (id, rect) -> _bounds[id] = rect }
    }

    fun remove(id: String) {
        cache.remove(id)
        _bounds.remove(id)
    }
}

/** 在真实控件上注册聚光灯锚点：覆盖层据此把高亮孔精确套在该控件外框上。 */
fun Modifier.tourAnchor(id: String): Modifier = this.onGloballyPositioned { coords ->
    if (coords.isAttached) {
        TourAnchors.update(id, coords.boundsInRoot())
    }
}

/**
 * 功能教学引导（v0.1.73）：
 * - 每一步对应一个真实功能按钮/区域（anchor 实测坐标），聚光灯位置与控件位置一致；
 * - 聚光灯（spotlight）高亮 + 深色遮罩 + 右上角「跳过」按钮 + 上一步/下一步；
 * - 操作封锁：遮罩层消费全部触摸事件，引导期间底层页面不可点击/滑动；
 * - 每个功能单独配置步骤与文案，切步骤时自动打开对应页面（结束后恢复进入引导前的页面栈）。
 */
object SpotlightTour {
    val steps: List<TourStep> = listOf(
        TourStep(
            id = "menu",
            title = "菜单键与会话抽屉",
            desc = "左上角菜单键可拉出会话抽屉（主页任意位置向右滑也能拉出）。抽屉里可以新建对话、搜索与筛选会话、置顶、多选或绑定目录；长按会话可导出 Markdown、复制全文、重命名或删除。",
            screen = Screen.Chat,
            anchor = "topbar.menu",
            target = TourTarget(0.02f, 0.04f, 0.22f, 0.12f),
        ),
        TourStep(
            id = "mode",
            title = "常规 / AI 切换",
            desc = "「常规 | AI」在常规首页与 AI 对话之间切换；对话进行中 AI 按钮会显示已用小时数，任务结束后约 3 秒自动收缩回「AI」。",
            screen = Screen.Chat,
            anchor = "topbar.mode",
            target = TourTarget(0.18f, 0.04f, 0.56f, 0.12f),
        ),
        TourStep(
            id = "engine",
            title = "云端 / 本地引擎胶囊",
            desc = "右上角胶囊显示当前引擎（云端 / 本地）。点击打开当前会话的模型与供应商配置；长按在云端与本地引擎之间切换。",
            screen = Screen.Chat,
            anchor = "topbar.engine",
            target = TourTarget(0.70f, 0.04f, 0.98f, 0.12f),
        ),
        TourStep(
            id = "api",
            title = "配置 API（添加供应商）",
            desc = "AI 设置里点右上角「＋」添加供应商（DeepSeek / OpenAI / Anthropic / Gemini 等），填入 API 地址、API Key 后拉取模型即可使用；可随时编辑模型、停用或删除供应商。云端胶囊点击也可直达当前会话的模型配置。",
            screen = Screen.SettingsAi,
            anchor = "settings.ai",
            target = TourTarget(0.03f, 0.10f, 0.97f, 0.62f),
        ),
        TourStep(
            id = "drawer",
            title = "会话抽屉：新对话、搜索与更多入口",
            desc = "抽屉顶部可新建对话、搜索会话，层叠键展开更多入口（知识库、待办、记忆与设置）；下方会话列表支持置顶、多选与长按导出。",
            screen = Screen.Chat,
            anchor = "drawer.header",
            target = TourTarget(0.02f, 0.08f, 0.74f, 0.34f),
            openDrawer = true,
        ),
        TourStep(
            id = "composer",
            title = "聊天输入框",
            desc = "输入框支持文字、图片与文件附件、@ 引用文件 / 项目 / 对话和技能（Skills）；输入满 150 字出现全屏展开键；右侧按钮发送，生成中变为停止 / 插话。",
            screen = Screen.Chat,
            anchor = "chat.composer",
            target = TourTarget(0.02f, 0.80f, 0.98f, 0.98f),
        ),
        TourStep(
            id = "askmode",
            title = "左下角模式：默认 / 计划 / 危险",
            desc = "「默认（绿）」按风险弹窗确认；「计划（淡蓝）」先让 AI 给出计划再输出内容，工具调用仍弹窗确认；「危险（红）」全部工具调用默认同意、无需询问（原硬闸门开关已并入危险模式）。点按即可切换，切换后立即影响后续调用。",
            screen = Screen.Chat,
            anchor = "chat.askmode",
            target = TourTarget(0.03f, 0.86f, 0.20f, 0.94f),
        ),
        TourStep(
            id = "streaming",
            title = "思考状态条与立即读 / 排队读取",
            desc = "任务执行时输入框正上方固定显示此状态条与已用时。此时再发送内容：「立即读」打断当前生成并带上上下文继续处理；「排队读取」等当前任务完成后再自动读取。",
            screen = Screen.Chat,
            anchor = "chat.streaming",
            target = TourTarget(0.03f, 0.73f, 0.97f, 0.82f),
        ),
        TourStep(
            id = "balance",
            title = "余额行与环境进度",
            desc = "输入框上方一行显示余额气泡与桌宠：点击余额可刷新，桌宠可切换动作；环境下载时进度条在左、余额在右并排显示。",
            screen = Screen.Chat,
            anchor = "chat.balance",
            target = TourTarget(0.02f, 0.75f, 0.98f, 0.82f),
        ),
        TourStep(
            id = "home",
            title = "常规首页：笔记 / 待办 / 问 AI",
            desc = "顶部卡片可直接新建笔记或跳到 AI 对话；下方依次是笔记、待办完成统计与快捷入口（待办清单 / 问 AI / 全部笔记），笔记与待办均在首页直接操作。",
            screen = Screen.Home,
            anchor = "home.hero",
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.42f),
        ),
        TourStep(
            id = "workspace",
            title = "开发沙盒 Mychangwu",
            desc = "AI 写的文件与产物按类型分类存放；点击文件直接预览，右上角可导出项目源码，存储占用统计与逐项删除都在本页。",
            screen = Screen.Workspace,
            anchor = "workspace.header",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "env",
            title = "内置真实开发环境",
            desc = "基于 Alpine Linux（Proot）的真实容器环境：默认开发环境就绪，可按需安装 Android 开发 / 快速开发 / 逆向 / 编译 APK；每项支持调用、导出 zip 与删除。",
            screen = Screen.SettingsEnv,
            anchor = "settings.env",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "workbench",
            title = "开发工作台：信息 / 直显",
            desc = "主页任意位置向左滑可拉出右侧开发工作台。「信息」显示用时、步骤、上下文占用、工作区、模型、思考深度、权限与计划模式；「直显」实时预览 HTML 并支持点选元素、涂画标注与全屏。",
            screen = Screen.Chat,
            anchor = "workbench.tabs",
            target = TourTarget(0.30f, 0.08f, 0.98f, 0.22f),
            openWorkbench = true,
        ),
        TourStep(
            id = "workbenchbar",
            title = "工作台底部快捷栏",
            desc = "工作台底部固定四个等宽入口：使用手册、扫描文件、产物、设置，各自独立点击区域；「扫描文件」进入全盘文件索引页。",
            screen = Screen.Chat,
            anchor = "workbench.actions",
            target = TourTarget(0.14f, 0.90f, 0.98f, 0.98f),
            openWorkbench = true,
        ),
        TourStep(
            id = "filescan",
            title = "扫描文件（全盘索引入知识库）",
            desc = "首次使用先授予「所有文件访问权限」；扫描会递归整个手机（含所有子文件夹内的文件），显示进度条、文件分类统计、文件夹分布与压缩包列表；结果写入知识库，AI 可通过 phone_files 快速搜索，文件变化自动刷新。",
            screen = Screen.FileScan,
            anchor = "filescan.header",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "manual",
            title = "使用手册与功能引导",
            desc = "使用手册离线可读、支持搜索与直达功能页；右上角「功能引导」可随时从第一步重新播放本聚光灯引导。",
            screen = Screen.Manual,
            anchor = "manual.header",
            target = TourTarget(0.02f, 0.04f, 0.98f, 0.14f),
        ),
        TourStep(
            id = "allfeatures",
            title = "更多功能与搜索",
            desc = "终端、产出的文件、内置环境、浏览器、悬浮球、防烧屏、酒馆、子代理、后台任务、导出项目源码与对话日志等入口集中在此；顶部搜索框按标题或关键词实时筛选。",
            screen = Screen.AllFeatures,
            anchor = "allfeatures.search",
            target = TourTarget(0.05f, 0.16f, 0.95f, 0.26f),
        ),
        TourStep(
            id = "terminal",
            title = "Alpine 容器终端",
            desc = "终端直接连接真实 Alpine Linux（Proot）容器，工作目录 /root/workspace（宿主 Mychangwu）；未初始化会自动离线释放 rootfs，顶部提供 help / pwd / ls / uname -a / df / clear 快捷命令。",
            screen = Screen.Terminal,
            anchor = "terminal.modes",
            target = TourTarget(0.03f, 0.14f, 0.97f, 0.28f),
        ),
        TourStep(
            id = "permissions",
            title = "设备控制与权限",
            desc = "检测并授权无障碍 / Shizuku / root / 通知 / 悬浮窗 / 所有文件访问权限；权限不足时页面明确列出缺少项，AI 会提示去授权而不会盲目重试。",
            screen = Screen.SettingsPhoneControl,
            anchor = "settings.permissions",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "notifications",
            title = "通知、灵动岛与实时活动",
            desc = "配置完成 / 出错 / 确认 / 提问通知与系统实时活动；执行时顶部灵动岛展示阶段、进度、模型与步骤，Android 16 支持系统提升通知。",
            screen = Screen.SettingsNotifications,
            anchor = "settings.notifications",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "usage",
            title = "使用统计与超级详情",
            desc = "按今天 / 昨天 / 本月 / 上月 / 全部统计 Token、金额与 AI / 应用使用时长；超级详情展示余额消耗对照、按模型拆分与逐轮明细。",
            screen = Screen.SettingsUsage,
            anchor = "settings.usage",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "storage",
            title = "存储空间与细粒度清理",
            desc = "分别统计对话、笔记、知识库、待办、插件、MCP、记忆、酒馆、子代理、附件、缓存、产物、环境与日志；每一项都可单独清理并二次确认。",
            screen = Screen.SettingsData,
            anchor = "settings.data",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "backup",
            title = "备份与恢复",
            desc = "一键把对话、知识库、待办、设置、技能 / MCP、记忆与云控统计打包为 zip 存入 Mychangwu/备份；支持恢复（自动重启）、删除与外部导入。",
            screen = Screen.SettingsBackup,
            anchor = "settings.backup",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "about",
            title = "关于、检测更新与免责声明",
            desc = "关于页展示版本与吉祥物，可联网检测新版本、查看许可来源与免责声明。",
            screen = Screen.SettingsAbout,
            anchor = "settings.about",
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.24f),
        ),
        TourStep(
            id = "settings",
            title = "设置搜索与个性化",
            desc = "设置页搜索支持关键词与模糊匹配（漏字、错序也能搜到）并直达对应功能；外观主题、壁纸、模型、记忆、存储与备份都在这里。",
            screen = Screen.Settings,
            anchor = "settings.search",
            target = TourTarget(0.05f, 0.14f, 0.95f, 0.24f),
        ),
        TourStep(
            id = "done",
            title = "引导完成",
            desc = "在「使用手册」右上角「功能引导」可随时重新播放；按右上角「跳过」或下方「完成」返回。祝你使用愉快！",
            screen = Screen.Chat,
        ),
    )

    private val _step = MutableStateFlow<Int?>(null)
    val step: StateFlow<Int?> = _step.asStateFlow()

    val isActive: Boolean get() = _step.value != null

    fun start(from: Int = 0) {
        val idx = from.coerceIn(0, steps.lastIndex)
        _step.value = idx
        TourAnchors.syncActive()
        FileLogger.i("Tour", "开始功能引导 step=${idx + 1} id=${steps[idx].id}")
    }

    fun next() {
        val cur = _step.value ?: return
        if (cur >= steps.lastIndex) {
            FileLogger.i("Tour", "引导完成（最后一步点完成）")
            finish()
        } else {
            val nextIdx = cur + 1
            FileLogger.i("Tour", "下一步 ${cur + 1} → ${nextIdx + 1} id=${steps[nextIdx].id}")
            _step.value = nextIdx
        }
    }

    fun prev() {
        val cur = _step.value ?: return
        if (cur > 0) {
            FileLogger.i("Tour", "上一步 ${cur + 1} → $cur id=${steps[cur - 1].id}")
            _step.value = cur - 1
        }
    }

    fun finish() {
        if (_step.value != null) FileLogger.i("Tour", "结束功能引导")
        _step.value = null
    }
}

/**
 * 聚光灯覆盖层（v0.1.73）：
 * - 深色遮罩 + 以真实控件坐标为基准的高亮圆角缺口（EvenOdd 挖孔）+ 主色描边；
 * - 遮罩 Canvas 消费全部触摸 → 操作封锁；仅右上角跳过与卡片按钮可用；
 * - 卡片按高亮位置与自身实测高度自动放在上方/下方，始终完整可见且不遮挡被高亮控件。
 */
@Composable
fun SpotlightTourOverlay(
    stepIndex: Int,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSkip: () -> Unit,
) {
    val palette = MiaoColors.current
    val step = SpotlightTour.steps.getOrNull(stepIndex) ?: return
    LaunchedEffect(stepIndex) { TourAnchors.syncActive() }
    val anchors = TourAnchors.bounds
    // 仅采用与当前可视区域有交集的锚点：面板/抽屉滑入动画期间控件在屏幕外，避免生成非法矩形
    val measured = step.anchor?.let { anchors[it] }
    var cardHeightPx by remember(stepIndex) { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val padPx = with(density) { 8.dp.toPx() }
        val minEdge = with(density) { 4.dp.toPx() }
        val statusTop = with(density) {
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx()
        }
        val navBottom = with(density) {
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
        }
        val t = step.target
        // 优先真实控件坐标；未测量到（或仍在屏幕外滑入）才退回比例兜底；两者都没有 = 无孔（完成页）
        val safeLeftMax = (w - minEdge - 1f).coerceAtLeast(minEdge)
        val safeTopMax = (h - minEdge - 1f).coerceAtLeast(minEdge)
        val safeRightMax = (w - minEdge).coerceAtLeast(minEdge + 1f)
        val safeBottomMax = (h - minEdge).coerceAtLeast(minEdge + 1f)
        val hole: Rect? = when {
            measured != null && measured.right > 0f && measured.left < w &&
                measured.bottom > 0f && measured.top < h -> {
                val l = (measured.left - padPx).coerceIn(minEdge, safeLeftMax)
                val tp = (measured.top - padPx).coerceIn(minEdge, safeTopMax)
                val r = (measured.right + padPx).coerceIn(l + 1f, safeRightMax.coerceAtLeast(l + 1f))
                val b = (measured.bottom + padPx).coerceIn(tp + 1f, safeBottomMax.coerceAtLeast(tp + 1f))
                Rect(l, tp, r, b)
            }
            t != null -> {
                val l = (t.left * w).coerceIn(minEdge, safeLeftMax)
                val tp = (t.top * h).coerceIn(minEdge, safeTopMax)
                val r = (t.right * w).coerceIn(l + 1f, safeRightMax.coerceAtLeast(l + 1f))
                val b = (t.bottom * h).coerceIn(tp + 1f, safeBottomMax.coerceAtLeast(tp + 1f))
                Rect(l, tp, r, b)
            }
            else -> null
        }
        val holeRadius = hole?.let {
            min(with(density) { 18.dp.toPx() }, min(it.width, it.height) / 2f)
        } ?: 0f

        // 遮罩 + 聚光灯描边，同时消费全部触摸（操作封锁）
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(stepIndex) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            if (hole == null) {
                drawRect(Color(0xB80A1220))
            } else {
                val path = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRoundRect(RoundRect(hole, CornerRadius(holeRadius, holeRadius)))
                }
                drawPath(path, Color(0xB80A1220))
                val glowPad = 4.dp.toPx()
                drawRoundRect(
                    color = palette.primary.copy(alpha = 0.22f),
                    topLeft = Offset(hole.left - glowPad, hole.top - glowPad),
                    size = Size(hole.width + glowPad * 2f, hole.height + glowPad * 2f),
                    cornerRadius = CornerRadius(holeRadius + glowPad, holeRadius + glowPad),
                    style = Stroke(width = 4.dp.toPx()),
                )
                drawRoundRect(
                    color = palette.primary,
                    topLeft = Offset(hole.left, hole.top),
                    size = Size(hole.width, hole.height),
                    cornerRadius = CornerRadius(holeRadius, holeRadius),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // 卡片位置：按高亮框与卡片实测高度选择上方/下方，保证不遮挡高亮控件
        val margin = with(density) { 16.dp.toPx() }
        val gap = with(density) { 12.dp.toPx() }
        val cardWidth = minOf(340.dp, maxWidth - 32.dp)
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val estimatedH = with(density) { 212.dp.toPx() }
        val cardH = if (cardHeightPx > 1f) cardHeightPx else estimatedH
        val topLimit = statusTop + margin
        val bottomLimit = h - navBottom - margin
        val skipAtBottom: Boolean = hole != null &&
            hole.top < (statusTop + with(density) { 64.dp.toPx() }) &&
            hole.right > w * 0.62f
        val skipReserve = with(density) { 52.dp.toPx() }
        val areaTop = topLimit + if (!skipAtBottom) skipReserve else 0f
        val areaBottom = bottomLimit - if (skipAtBottom) skipReserve else 0f

        val xPx = ((w - cardWidthPx) / 2f).coerceIn(margin, max(margin, w - cardWidthPx - margin))
        val yPx = if (hole == null) {
            ((areaTop + areaBottom - cardH) / 2f).coerceIn(topLimit, max(topLimit, bottomLimit - cardH))
        } else {
            val spaceBelow = areaBottom - (hole.bottom + gap)
            val spaceAbove = (hole.top - gap) - areaTop
            when {
                spaceBelow >= cardH -> hole.bottom + gap
                spaceAbove >= cardH -> hole.top - gap - cardH
                spaceBelow >= spaceAbove -> (areaBottom - cardH).coerceAtLeast(areaTop)
                else -> areaTop
            }.coerceIn(min(topLimit, max(topLimit, areaBottom - cardH)), max(topLimit, areaBottom - cardH))
        }
        val cardShape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                .width(cardWidth)
                .onGloballyPositioned { coords ->
                    val measuredH = coords.size.height.toFloat()
                    if (measuredH > 1f && kotlin.math.abs(measuredH - cardHeightPx) > 0.5f) {
                        cardHeightPx = measuredH
                    }
                }
                .shadow(
                    elevation = 18.dp,
                    shape = cardShape,
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.28f),
                    spotColor = palette.primary.copy(alpha = 0.20f),
                )
                .clip(cardShape)
                .background(palette.surface.copy(alpha = 0.985f))
                .border(1.dp, palette.primary.copy(alpha = 0.28f), cardShape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = "功能引导 · 第 ${stepIndex + 1} / ${SpotlightTour.steps.size} 步",
                color = palette.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = step.title,
                color = palette.text,
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = step.desc,
                color = palette.textSub,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stepIndex > 0) {
                    Box(
                        modifier = Modifier
                            .pressable(onClick = onPrev, shape = RoundedCornerShape(999.dp), scaleDown = 0.94f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.text.copy(alpha = 0.06f))
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("上一步", color = palette.textSub, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.weight(1f))
                val last = stepIndex >= SpotlightTour.steps.lastIndex
                val nextShape = RoundedCornerShape(999.dp)
                Box(
                    modifier = Modifier
                        .pressable(
                            onClick = { if (last) onSkip() else onNext() },
                            shape = nextShape,
                            scaleDown = 0.94f,
                        )
                        .clip(nextShape)
                        .background(palette.primaryBrush(), nextShape)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (last) "完成" else "下一步",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // 「跳过」按钮与进度：始终绘制在最上层，可点；若与右上角高亮区冲突则自动下移到右下角，避免遮挡
        Row(
            modifier = Modifier
                .align(if (skipAtBottom) Alignment.BottomEnd else Alignment.TopEnd)
                .then(
                    if (skipAtBottom) {
                        Modifier.padding(bottom = 14.dp, end = 16.dp)
                    } else {
                        Modifier.statusBarsPadding().padding(top = 10.dp, end = 16.dp)
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${stepIndex + 1}/${SpotlightTour.steps.size}",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            val skipShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .pressable(onClick = onSkip, shape = skipShape, scaleDown = 0.94f)
                    .clip(skipShape)
                    .background(Color(0xCC182233))
                    .border(1.dp, Color.White.copy(alpha = 0.32f), skipShape)
                    .padding(horizontal = 13.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("跳过", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
