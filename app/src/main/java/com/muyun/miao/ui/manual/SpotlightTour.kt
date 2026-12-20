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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.Screen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/** 聚光灯高亮区域（按屏幕宽高比例 0..1 定义）。 */
data class TourTarget(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** 单个功能教学步骤：可带目标页面（切换页面后在该页面展示聚光灯）。 */
data class TourStep(
    val id: String,
    val title: String,
    val desc: String,
    val screen: Screen?,
    val target: TourTarget,
)

/**
 * 功能教学引导（v0.1.72）：
 * - 聚光灯（spotlight）高亮各功能区域 + 深色遮罩 + 右上角「跳过」按钮 + 上一步/下一步；
 * - 操作封锁：遮罩层消费全部触摸事件，引导期间底层页面不可点击/滑动；
 * - 每个功能都有对应步骤，切步骤时自动打开对应页面演示（结束后恢复进入引导前的页面栈）。
 */
object SpotlightTour {
    val steps: List<TourStep> = listOf(
        TourStep(
            id = "topbar",
            title = "顶部栏与常规 / AI 切换",
            desc = "左上角菜单键可拉出会话抽屉；「常规 | AI」在常规首页与 AI 对话之间切换，对话进行中 AI 按钮会显示已用小时数，结束后 3 秒收缩。",
            screen = Screen.Chat,
            target = TourTarget(0f, 0.0f, 0.72f, 0.10f),
        ),
        TourStep(
            id = "engine",
            title = "云端 / 本地引擎胶囊",
            desc = "右上角胶囊显示当前引擎（云端 / 本地）。点击打开当前会话模型与供应商配置；长按在云端与本地之间切换。",
            screen = Screen.Chat,
            target = TourTarget(0.68f, 0.0f, 1f, 0.10f),
        ),
        TourStep(
            id = "drawer",
            title = "侧栏抽屉与会话管理",
            desc = "主页任意位置向右滑可拉出左侧抽屉：搜索/筛选会话、置顶、多选、移动文件夹、绑定目录；长按会话可导出 Markdown、复制全文、重命名或删除。",
            screen = Screen.Chat,
            target = TourTarget(0f, 0.08f, 0.55f, 0.78f),
        ),
        TourStep(
            id = "composer",
            title = "聊天输入框",
            desc = "输入框支持文字、图片多模态、技能（Skills）、@ 引用文件与会话、提示词优化、附件；输入满 150 字出现全屏展开；右侧按钮发送/停止。",
            screen = Screen.Chat,
            target = TourTarget(0.02f, 0.80f, 0.98f, 0.985f),
        ),
        TourStep(
            id = "askmode",
            title = "左下角询问模式",
            desc = "「默认 / 询问 / 危险」三档确认策略：默认仅高危工具与外部 MCP 询问；询问为每次调用都确认；危险全部放行。再次点击可切换。",
            screen = Screen.Chat,
            target = TourTarget(0f, 0.80f, 0.34f, 0.95f),
        ),
        TourStep(
            id = "streaming",
            title = "思考状态条与立即读 / 排队读取",
            desc = "任务执行时输入框上方固定显示思考状态条：「立即读」打断当前生成并读取新内容继续；「排队读取」等当前任务完成后再读取；旁边显示已用时。",
            screen = Screen.Chat,
            target = TourTarget(0f, 0.60f, 1f, 0.78f),
        ),
        TourStep(
            id = "balance",
            title = "余额与桌宠",
            desc = "余额气泡只显示符号，点击查看/刷新；环境下载时进度条在左、余额在右同一行；透明桌宠可切换动作，长按拖动。",
            screen = Screen.Chat,
            target = TourTarget(0.30f, 0.68f, 1f, 0.82f),
        ),
        TourStep(
            id = "message",
            title = "回复、思考链与交付文件",
            desc = "思考链默认收起可展开；完成状态粗黑显示，仅报错标红；交付文件单击直接预览、长按分享/用其他应用打开；「重新对话」可重试失败任务。",
            screen = Screen.Chat,
            target = TourTarget(0.05f, 0.22f, 0.95f, 0.62f),
        ),
        TourStep(
            id = "home",
            title = "常规首页与笔记 / 待办",
            desc = "常规页提供新建笔记、问 AI、待办与快捷入口；知识库与笔记独立管理，支持标签分组、置顶与搜索。",
            screen = Screen.Home,
            target = TourTarget(0.05f, 0.14f, 0.95f, 0.72f),
        ),
        TourStep(
            id = "workspace",
            title = "开发沙盒 Mychangwu",
            desc = "AI 写的文件与产物按类型分类存放于 Mychangwu；支持多格式实时预览、交付文件点击预览、存储占用统计与逐项删除。",
            screen = Screen.Workspace,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.62f),
        ),
        TourStep(
            id = "env",
            title = "内置真实开发环境",
            desc = "基于 Alpine Linux（PRoot）的真实容器环境：可按需安装 Android 开发 / 快速开发 / 逆向 / 编译 APK；每项支持调用、导出 zip 与删除，环境清单同步写入 MuyunData。",
            screen = Screen.SettingsEnv,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.60f),
        ),
        TourStep(
            id = "workbench",
            title = "开发工作台与开发直显",
            desc = "主页任意位置向左滑可拉出右侧开发工作台：信息页显示用时/步骤/上下文/权限/计划模式；直显页实时预览 HTML 并支持点选、涂画与自动刷新，可全屏。底部提供使用手册与扫描文件入口。",
            screen = Screen.Chat,
            target = TourTarget(0.55f, 0.12f, 1f, 0.80f),
        ),
        TourStep(
            id = "filescan",
            title = "扫描文件（全盘索引入知识库）",
            desc = "点击开发工作台底部「扫描文件」（使用手册右侧）进入：先授权所有文件访问权限，扫描整个手机（含所有子文件夹内的文件），显示进度条、文件分类统计与压缩包列表；结果写入知识库，AI 可用 phone_files 快速搜索，文件变更自动刷新。",
            screen = Screen.FileScan,
            target = TourTarget(0.03f, 0.14f, 0.97f, 0.52f),
        ),
        TourStep(
            id = "manual",
            title = "使用手册与功能引导",
            desc = "使用手册离线可读、支持搜索与直达功能页；右上角「功能引导」或首页「开始引导」可随时重新播放本聚光灯引导。",
            screen = Screen.Manual,
            target = TourTarget(0f, 0.05f, 1f, 0.26f),
        ),
        TourStep(
            id = "allfeatures",
            title = "更多功能",
            desc = "终端、产出的文件、内置环境、浏览器、悬浮球、防烧屏、酒馆、子代理、后台任务、导出项目源码/对话日志等入口集中在此。",
            screen = Screen.AllFeatures,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.78f),
        ),
        TourStep(
            id = "terminal",
            title = "内置终端",
            desc = "在真实 Linux 沙盒或 Root shell 中执行命令；支持路径通配符与开发环境调用。",
            screen = Screen.Terminal,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.82f),
        ),
        TourStep(
            id = "permissions",
            title = "设备控制与权限",
            desc = "检测并授权无障碍 / Shizuku / Root / 通知 / 悬浮窗 / 所有文件访问权限；权限不足时 AI 会明确提示，不会盲目重试。",
            screen = Screen.SettingsPhoneControl,
            target = TourTarget(0.03f, 0.10f, 0.97f, 0.58f),
        ),
        TourStep(
            id = "notifications",
            title = "通知、灵动岛与实时活动",
            desc = "配置完成/出错/确认/提问通知与实时活动；执行时顶部灵动岛展示阶段、进度、模型与步骤；Android 16 支持系统提升通知。",
            screen = Screen.SettingsNotifications,
            target = TourTarget(0.03f, 0.10f, 0.97f, 0.68f),
        ),
        TourStep(
            id = "usage",
            title = "使用统计与超级详情",
            desc = "按今天/昨天/本月/上月/全部统计 Token、金额、AI 与应用使用时长；超级详情展示余额消耗对照、按模型拆分与逐轮明细；融合了本机启动与使用统计。",
            screen = Screen.SettingsUsage,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.66f),
        ),
        TourStep(
            id = "storage",
            title = "存储空间与细粒度清理",
            desc = "分别统计对话、笔记、知识库、待办、插件、MCP、记忆、酒馆、子代理、附件、缓存、产物、环境与日志；每一项都可单独清理并二次确认。",
            screen = Screen.SettingsData,
            target = TourTarget(0.03f, 0.10f, 0.97f, 0.66f),
        ),
        TourStep(
            id = "backup",
            title = "备份与恢复",
            desc = "一键把对话、知识库、待办、设置、技能/MCP、记忆与云控统计打包为 zip 存入 Mychangwu/备份；支持恢复（自动重启）、删除与外部导入。",
            screen = Screen.SettingsBackup,
            target = TourTarget(0.03f, 0.12f, 0.97f, 0.62f),
        ),
        TourStep(
            id = "about",
            title = "关于、检测更新与免责声明",
            desc = "关于页可查看版本与吉祥物、联网检测新版本、查看许可来源与免责声明。",
            screen = Screen.SettingsAbout,
            target = TourTarget(0.03f, 0.10f, 0.97f, 0.58f),
        ),
        TourStep(
            id = "settings",
            title = "设置搜索与个性化",
            desc = "设置页搜索支持关键词与模糊匹配（含漏字/错序）并直达对应功能；外观主题、壁纸、记忆库、字体配色均可自定义。",
            screen = Screen.Settings,
            target = TourTarget(0.03f, 0.08f, 0.97f, 0.34f),
        ),
        TourStep(
            id = "done",
            title = "引导完成",
            desc = "在开发工作台、使用手册中都可以随时重新打开本引导；按右上角「跳过」或下方「完成」返回。祝你使用愉快！",
            screen = Screen.Chat,
            target = TourTarget(0.12f, 0.32f, 0.88f, 0.62f),
        ),
    )

    private val _step = MutableStateFlow<Int?>(null)
    val step: StateFlow<Int?> = _step.asStateFlow()

    val isActive: Boolean get() = _step.value != null

    fun start(from: Int = 0) {
        _step.value = from.coerceIn(0, steps.lastIndex)
    }

    fun next() {
        val cur = _step.value ?: return
        if (cur >= steps.lastIndex) finish() else _step.value = cur + 1
    }

    fun prev() {
        val cur = _step.value ?: return
        if (cur > 0) _step.value = cur - 1
    }

    fun finish() {
        _step.value = null
    }
}

/**
 * 聚光灯覆盖层（v0.1.72）：
 * - 深色遮罩 + 高亮圆角缺口（EvenOdd 挖孔）+ 主色描边；
 * - 遮罩 Canvas 消费全部触摸 → 操作封锁；仅右上角跳过与卡片按钮可用；
 * - 卡片按高亮位置自动放在上方/下方，显示步骤、标题、说明、上一步/下一步。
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
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val t = step.target
        val hole = Rect(t.left * w, t.top * h, t.right * w, t.bottom * h)
        val holeRadius = 18.dp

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
            val radiusPx = holeRadius.toPx()
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                addRoundRect(RoundRect(hole, CornerRadius(radiusPx, radiusPx)))
            }
            drawPath(path, Color(0xB80A1220))
            drawRoundRect(
                color = palette.primary.copy(alpha = 0.22f),
                topLeft = Offset(hole.left - 4.dp.toPx(), hole.top - 4.dp.toPx()),
                size = Size(hole.width + 8.dp.toPx(), hole.height + 8.dp.toPx()),
                cornerRadius = CornerRadius(radiusPx + 4.dp.toPx(), radiusPx + 4.dp.toPx()),
                style = Stroke(width = 4.dp.toPx()),
            )
            drawRoundRect(
                color = palette.primary,
                topLeft = Offset(hole.left, hole.top),
                size = Size(hole.width, hole.height),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        // 右上角「跳过」按钮（始终可见）
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 16.dp),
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

        // 教学卡片：按高亮区域位置自动放在上方或下方
        val cardWidth = minOf(340.dp, maxWidth - 32.dp)
        val holeCenterY = (hole.top + hole.bottom) / 2f
        val placeAbove = holeCenterY > h * 0.56f
        val cardHeightEstPx = with(density) { 206.dp.toPx() }
        val xPx = ((w - with(density) { cardWidth.toPx() }) / 2f).coerceAtLeast(with(density) { 16.dp.toPx() })
        val yPx = if (placeAbove) {
            (hole.top - cardHeightEstPx - with(density) { 12.dp.toPx() })
                .coerceAtLeast(with(density) { 62.dp.toPx() })
        } else {
            (hole.bottom + with(density) { 14.dp.toPx() })
                .coerceAtMost((h - cardHeightEstPx - with(density) { 24.dp.toPx() }).coerceAtLeast(with(density) { 62.dp.toPx() }))
        }
        val cardShape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                .width(cardWidth)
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
    }
}
