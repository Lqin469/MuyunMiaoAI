package com.muyun.miao.core.device

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.app.ActivityManager
import android.os.Process
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.device.link.BackgroundExecutionPolicy
import com.muyun.miao.core.device.screen.ScreenNode
import com.muyun.miao.core.device.screen.ScreenReadPolicy
import com.muyun.miao.core.device.screen.ScreenSnapshot
import com.muyun.miao.core.module.RuntimePolicy
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 原生设备自动化引擎（v0.1.54 重写）：
 * - 基于应用自身无障碍服务（MiaoAccessibilityService）读取 UI 树、点击、输入、手势与截图，不依赖 Root / Shizuku / 外部 MCP；
 * - 对 AI 只暴露三个直连 DEV_CALL 工具：app_send_message（一步发消息）、device_ui（通用界面操作）、device_shell（系统命令）；
 * - v0.1.54 修复：应用名精确匹配（QQ 不再误开 QQ 邮箱）、点击联系人后若停在资料页自动点「发消息」进入聊天、
 *   发送按钮只在底部对话区匹配并排除表情面板、「发送」失败时退回输入法回车、表情面板自动收起后重试。
 */
object PhoneAgent {
    data class AgentResult(val ok: Boolean, val title: String, val detail: String, val output: String, val screenshots: List<String> = emptyList())

    private const val ACCESSIBILITY_HINT =
        "无法执行界面自动化：沐云杪AI 的无障碍服务未开启或未连接。请到「设置 → 设备控制与权限 → 查找权限」开启沐云杪AI 的无障碍服务后重试（无需 Root）。"

    private val APP_ALIASES = mapOf(
        "qq" to "com.tencent.mobileqq",
        "腾讯qq" to "com.tencent.mobileqq",
        "手机qq" to "com.tencent.mobileqq",
        "tim" to "com.tencent.tim",
        "微信" to "com.tencent.mm",
        "wechat" to "com.tencent.mm",
        "weixin" to "com.tencent.mm",
        "支付宝" to "com.eg.android.AlipayGphone",
        "短信" to "com.android.mms",
        "信息" to "com.android.mms",
        "qq邮箱" to "com.tencent.androidqqmail",
    )

    private fun labelOf(pm: PackageManager, pkg: String): String =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    /**
     * 按应用名 / 别名 / 包名解析目标应用。
     * 优先级：自带别名 → 包名精确 → 应用名精确 → 应用名前缀 → 包含匹配（按名称长度最短优先，避免 QQ 匹配到 QQ 邮箱）。
     */
    fun resolveApp(context: Context, raw: String): Pair<String, String>? {
        val pm = context.packageManager
        val q = raw.trim()
        if (q.isBlank()) return null
        val lower = q.lowercase(Locale.ROOT).replace(" ", "")
        if (runCatching { pm.getPackageInfo(q, 0) }.isSuccess) return q to labelOf(pm, q)
        APP_ALIASES[lower]?.let { pkg ->
            // 别名命中时只认该包名：未安装就明确失败，避免「QQ」被模糊匹配成「QQ邮箱」
            return if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) pkg to labelOf(pm, pkg) else null
        }
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val acts = runCatching { pm.queryIntentActivities(main, 0) }.getOrDefault(emptyList())
        data class Cand(val pkg: String, val label: String, val score: Int)
        val cands = acts.mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            val normLabel = label.lowercase(Locale.ROOT).replace(" ", "")
            val normPkg = pkg.lowercase(Locale.ROOT)
            val score = when {
                normLabel == lower -> 100
                normLabel.startsWith(lower) -> 80 - (normLabel.length - lower.length).coerceAtMost(20)
                normLabel.contains(lower) -> 60 - (normLabel.length - lower.length).coerceAtMost(20)
                normPkg == lower -> 90
                normPkg.contains(lower) -> 40
                else -> 0
            }
            if (score > 0) Cand(pkg, label, score) else null
        }
        val best = cands.maxByOrNull { it.score + if (it.label.length <= 6) 5 else 0 } ?: return null
        return best.pkg to best.label
    }

    private fun visibleTexts(svc: MiaoAccessibilityService, limit: Int = 18): String {
        val texts = ArrayList<String>(limit)
        for (n in svc.collectNodes(260)) {
            if (!svc.isVisible(n)) continue
            val t = svc.textOf(n).replace("\n", " ").take(40)
            val d = svc.descOf(n).replace("\n", " ").take(40)
            if (t.isNotBlank() && t !in texts) texts += t
            if (d.isNotBlank() && d !in texts) texts += d
            if (texts.size >= limit) break
        }
        return if (texts.isEmpty()) "（无）" else texts.joinToString(" | ")
    }

    private fun waitFind(
        svc: MiaoAccessibilityService,
        timeoutMs: Long,
        finder: (MiaoAccessibilityService) -> AccessibilityNodeInfo?,
    ): AccessibilityNodeInfo? {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            val found = runCatching { finder(svc) }.getOrNull()
            if (found != null) return found
            if (System.currentTimeMillis() >= end) return null
            Thread.sleep(120)
        }
    }

    /** 向输入框写入文本：优先无障碍 ACTION_SET_TEXT，失败时退回剪贴板粘贴。 */
    private fun setTextWithFallback(context: Context, svc: MiaoAccessibilityService, node: AccessibilityNodeInfo, text: String): Boolean {
        if (runCatching { svc.setText(node, text) }.getOrDefault(false)) {
            // 多数输入框设置成功后能读回内容；读回为空时再兜底尝试剪贴板粘贴一次
            val readBack = svc.textOf(node)
            if (readBack.isNotEmpty() || text.isEmpty()) return true
        }
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("miao", text))
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            if (pasted) return@runCatching true
            // 再试一次 SET_TEXT
            svc.setText(node, text)
        }.getOrDefault(false)
    }

    private fun findEditable(svc: MiaoAccessibilityService): AccessibilityNodeInfo? {
        val nodes = svc.collectNodes(320).filter { svc.isVisible(it) && svc.isEditable(it) }
        return nodes.maxByOrNull { svc.boundsOf(it).bottom }
    }

    /** 表情/贴纸面板是否展开（出现收藏、GIF、颜文字等特征文本或表情面板 id）。 */
    private fun emojiPanelOpen(svc: MiaoAccessibilityService): Boolean {
        val markers = setOf("收藏", "常用表情", "颜文字", "GIF", "动画表情", "我的表情", "表情商城")
        return svc.collectNodes(320).any { n ->
            if (!svc.isVisible(n)) return@any false
            val t = svc.textOf(n)
            val d = svc.descOf(n)
            val id = svc.idOf(n).lowercase(Locale.ROOT)
            t in markers || d in markers || id.contains("emoji_panel") || id.contains("sticker_panel") ||
                id.contains("emotion_panel")
        }
    }

    /**
     * 查找底部对话区的发送按钮：
     * 只接受屏幕下半区、可点击、文本/描述精确为「发送」或常见发送按钮 id；
     * 排除表情面板与键盘区域（要求位于底部一带且靠右），避免点到表情包/工具栏上的「发送」。
     */
    private fun findSendButton(context: Context, svc: MiaoAccessibilityService): AccessibilityNodeInfo? {
        val dm = context.resources.displayMetrics
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        data class Hit(val node: AccessibilityNodeInfo, val score: Int)
        val hits = svc.collectNodes(360).mapNotNull { n ->
            if (!svc.isVisible(n) || svc.isEditable(n)) return@mapNotNull null
            val b = svc.boundsOf(n)
            if (b.top < h * 0.45f || b.bottom > h + 4) return@mapNotNull null
            val t = svc.textOf(n)
            val d = svc.descOf(n)
            val id = svc.idOf(n).lowercase(Locale.ROOT)
            if (t.contains("表情") || d.contains("表情") || t.contains("取消") || d.contains("取消")) return@mapNotNull null
            val exactText = t == "发送" || d == "发送"
            val idHit = id.endsWith("send_btn") || id.endsWith("/send") || id.endsWith("_send") ||
                id.contains("btn_send") || id.contains("send_button") || id.contains("id_send")
            if (!exactText && !idHit) return@mapNotNull null
            val clickable = runCatching { n.isClickable }.getOrDefault(false)
            var score = 0
            if (exactText) score += 12
            if (idHit) score += 6
            if (clickable) score += 4
            if (b.left > w * 0.45f) score += 4
            if (b.width() in 1..((w * 0.45f).toInt())) score += 2
            Hit(n, score)
        }
        return hits.maxByOrNull { it.score }?.node
    }

    private fun clickableNode(svc: MiaoAccessibilityService, node: AccessibilityNodeInfo?): Boolean = svc.clickNode(node)

    /**
     * 点击节点：先 ACTION_CLICK；若节点不可点击或动作未生效，退回按节点中心坐标派发无障碍手势点击。
     * （部分应用自定义搜索栏/按钮不响应 ACTION_CLICK，只认触摸事件，如微信首页搜索栏。）
     */
    private fun clickOrTap(svc: MiaoAccessibilityService, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (svc.clickNode(node)) return true
        val b = svc.boundsOf(node)
        if (b.width() > 0 && b.height() > 0) {
            return svc.tap(b.exactCenterX(), b.exactCenterY())
        }
        return false
    }

    /** 点击发送按钮；按钮找不到时先收起表情面板再找，仍找不到则用输入框的输入法回车提交。 */
    private fun pressSend(
        context: Context,
        svc: MiaoAccessibilityService,
        input: AccessibilityNodeInfo?,
    ): Pair<Boolean, String> {
        var btn = findSendButton(context, svc)
        if (btn == null && emojiPanelOpen(svc)) {
            svc.globalBack()
            Thread.sleep(450)
            btn = findSendButton(context, svc)
        }
        if (btn != null) {
            val ok = clickOrTap(svc, btn)
            if (ok) return true to "点击发送按钮"
        }
        // 退回输入法回车 / 无障碍 ACTION_IME_ENTER（API 30+）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val box = input ?: findEditable(svc)
            if (box != null) {
                runCatching { box.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
                val enterId = runCatching { AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id }.getOrNull()
                if (enterId != null && runCatching { box.performAction(enterId) }.getOrDefault(false)) {
                    return true to "输入法回车"
                }
            }
        }
        return false to "未找到发送按钮"
    }

    /** 发送后校验：输入框不再保留刚输入的内容，视为发送成功。 */
    private fun finishSend(
        svc: MiaoAccessibilityService,
        log: StringBuilder,
        sent: Boolean,
        how: String,
        text: String,
        title: String,
        detail: String,
    ): AgentResult {
        Thread.sleep(700)
        val probe = text.replace("\n", "").take(10)
        val stillThere = svc.collectNodes(260).any { n ->
            svc.isVisible(n) && svc.isEditable(n) && svc.textOf(n).contains(probe)
        }
        val ok = sent && !stillThere
        log.appendLine("6. 发送方式：$how → ${if (ok) "成功" else if (sent) "已点击（输入框仍有内容，请确认）" else "失败"}")
        return if (ok) {
            AgentResult(true, title, detail, log.toString() + "消息已发送给「${detail.substringAfter("→ ", detail)}」。")
        } else {
            AgentResult(false, title, detail, log.toString() + "发送未能确认，请检查当前界面：\n" + svc.dumpNodes(18))
        }
    }

    /** 找到可点击的「发消息 / 发送消息」按钮（联系人资料页进入聊天用）。 */
    private fun findEnterChatButton(svc: MiaoAccessibilityService): AccessibilityNodeInfo? {
        val labels = setOf("发消息", "发送消息", "进入聊天", "和TA聊天", "聊天")
        return svc.collectNodes(320)
            .filter { n ->
                if (!svc.isVisible(n) || svc.isEditable(n)) return@filter false
                val t = svc.textOf(n)
                val d = svc.descOf(n)
                t in labels || d in labels
            }
            .sortedWith(compareByDescending<AccessibilityNodeInfo> { runCatching { it.isClickable }.getOrDefault(false) }
                .thenBy { svc.boundsOf(it).width().toLong() * svc.boundsOf(it).height() })
            .firstOrNull()
    }

    /**
     * 打开应用并按联系人发送消息（一步到位工具）：
     * 启动应用 → 搜索框输入联系人 → 点击匹配联系人 → 若停在资料页自动点「发消息」进入聊天 →
     * 底部输入框输入消息 → 点击发送并校验。
     */
    fun sendMessage(
        context: Context,
        appQuery: String,
        contact: String,
        message: String,
        autoSend: Boolean = true,
        ordinal: Int = 0,
    ): AgentResult {
        val title = "应用发消息"
        val who = contact.trim()
        val text = message.trim()
        // v0.1.56：支持「第一个/列表第一个/第N个」直接选择会话列表第 N 个联系人，不再要求必须提供联系人名字
        val ordinalIdx = ordinal.takeIf { it in 1..20 } ?: parseOrdinal(who)
        val detail = if (ordinalIdx != null) "${appQuery.ifBlank { "应用" }} → 列表第${ordinalIdx}个联系人" else "${appQuery.ifBlank { "应用" }} → $who"
        if (ordinalIdx == null && who.isBlank()) return AgentResult(false, title, detail, "缺少 contact 参数（要发送给谁，例如联系人备注/昵称，或「第一个/列表第一个」）")
        if (text.isBlank()) return AgentResult(false, title, detail, "缺少 message 参数（要发送的消息内容）")
        val app = resolveApp(context, appQuery.ifBlank { "QQ" })
            ?: return AgentResult(
                false, title, detail,
                "未找到应用「$appQuery」。请使用应用名称或包名（QQ = com.tencent.mobileqq，微信 = com.tencent.mm）；可先用 device_ui action=apps 确认已安装应用。",
            )
        val svc = MiaoAccessibilityService.instance()
            ?: return AgentResult(false, title, detail, ACCESSIBILITY_HINT)
        val log = StringBuilder()
        val dm = context.resources.displayMetrics
        // 1. 启动应用
        val opened = PhoneControl.openApp(context, app.first)
        opened.onFailure { return AgentResult(false, title, detail, "启动应用「${app.second}」失败：${it.message ?: "未知错误"}") }
        log.appendLine("1. 已启动应用：${app.second}（${app.first}）")
        waitFind(svc, 5000) { s -> s.collectNodes(140).firstOrNull { s.packageOf(it) == app.first } }
        Thread.sleep(800)
        if (ordinalIdx != null) {
            return sendToOrdinal(context, svc, index = ordinalIdx, message = text, autoSend = autoSend, title = title, detail = detail, log = log, app = app)
        }

        // 2. 搜索入口：若当前页顶部已有可编辑搜索框则直接用，否则点击「搜索」入口（排除「搜索表情」等干扰项）
        var searchBox = runCatching {
            svc.collectNodes(260).firstOrNull { n ->
                svc.isVisible(n) && svc.isEditable(n) && svc.boundsOf(n).top < dm.heightPixels * 0.45f
            }
        }.getOrNull()
        if (searchBox == null) {
            fun searchCandidates(s: MiaoAccessibilityService): List<AccessibilityNodeInfo> =
                s.collectNodes(340).filter { n ->
                    if (!s.isVisible(n) || s.isEditable(n)) return@filter false
                    val t = s.textOf(n)
                    val d = s.descOf(n)
                    val id = s.idOf(n).lowercase(Locale.ROOT)
                    val label = t.ifBlank { d }
                    (label == "搜索" || label.startsWith("搜索") || d.contains("搜索") || id.contains("search")) &&
                        !t.contains("表情") && !d.contains("表情") && !t.contains("聊天记录") && !d.contains("聊天记录")
                }.sortedWith(
                    compareBy<AccessibilityNodeInfo> { s.boundsOf(it).top }
                        .thenByDescending { runCatching { it.isClickable }.getOrDefault(false) },
                )
            val entries = waitFind(svc, 2200) { s -> searchCandidates(s).firstOrNull() }?.let { first ->
                val all = searchCandidates(svc)
                if (all.isEmpty()) listOf(first) else all.take(3)
            }.orEmpty()
            if (entries.isNotEmpty()) {
                for (entry in entries) {
                    val label = svc.textOf(entry).ifBlank { svc.descOf(entry).ifBlank { "搜索" } }
                    val clicked = clickOrTap(svc, entry)
                    log.appendLine("2. 点击搜索入口：$label → ${if (clicked) "成功" else "未响应"}")
                    if (!clicked) continue
                    Thread.sleep(700)
                    searchBox = waitFind(svc, 2200) { s -> findEditable(s) }
                    if (searchBox != null) break
                }
            } else {
                // 兜底：没有可读文本的搜索栏——点击屏幕顶部宽度最大的可点击控件（微信等首页搜索栏常见）
                val topBar = runCatching {
                    svc.collectNodes(320).filter { n ->
                        if (!svc.isVisible(n) || svc.isEditable(n)) return@filter false
                        val b = svc.boundsOf(n)
                        b.top < dm.heightPixels * 0.16f && b.width() > dm.widthPixels * 0.45f && b.height() in (dm.widthPixels / 20)..(dm.heightPixels / 5)
                    }.sortedWith(compareByDescending<AccessibilityNodeInfo> { svc.boundsOf(it).width() * svc.boundsOf(it).height() })
                        .firstOrNull()
                }.getOrNull()
                if (topBar != null) {
                    val label = svc.textOf(topBar).ifBlank { svc.descOf(topBar).ifBlank { "顶部搜索栏" } }
                    val clicked = clickOrTap(svc, topBar)
                    log.appendLine("2. 未发现文字搜索入口，点击顶部搜索栏：$label → ${if (clicked) "成功" else "未响应"}")
                    if (clicked) {
                        Thread.sleep(800)
                        searchBox = waitFind(svc, 2800) { s -> findEditable(s) }
                    }
                } else {
                    log.appendLine("2. 未发现独立搜索入口，尝试直接定位输入框")
                }
            }
            if (searchBox == null) searchBox = waitFind(svc, 1200) { s -> findEditable(s) }
            // v0.1.56：控件树完全读不到时，截图 OCR 定位「搜索」并点击（微信等自绘/无节点页面）
            if (searchBox == null) {
                val ocr = runBlocking { ScreenshotOcr.tapText(svc, "搜索", false, context) }
                if (ocr.tapped) {
                    log.appendLine("2. 控件树不可用，已通过截图识别点击「${ocr.matched?.text.orEmpty()}」(${ocr.matched?.centerX},${ocr.matched?.centerY})")
                    Thread.sleep(900)
                    searchBox = waitFind(svc, 2800) { s -> findEditable(s) }
                } else {
                    log.appendLine("2. 截图识别也未找到搜索入口：${ocr.message}")
                }
            }
        } else {
            log.appendLine("2. 当前页已有搜索输入框")
        }
        if (searchBox == null) {
            return AgentResult(
                false, title, detail,
                log.toString() + "2. 未找到搜索输入框，界面可能已更新或当前应用不支持搜索。当前界面：\n" + svc.dumpNodes(20),
            )
        }

        // 3. 输入联系人
        if (!setTextWithFallback(context, svc, searchBox, who)) {
            return AgentResult(false, title, detail, log.toString() + "3. 无法向搜索框输入联系人「$who」。当前界面：\n" + svc.dumpNodes(20))
        }
        log.appendLine("3. 已在搜索框输入联系人：$who")
        Thread.sleep(1300)

        // 4. 点击匹配的联系人（精确匹配优先，排除搜索/取消/添加等按钮，优先点可点击条目）
        val excluded = setOf("搜索", "取消", "添加", "删除", "清空", "更多")
        fun contactCandidates(s: MiaoAccessibilityService, exactOnly: Boolean): List<AccessibilityNodeInfo> =
            s.collectNodes(340).filter { n ->
                if (!s.isVisible(n) || s.isEditable(n)) return@filter false
                val t = s.textOf(n)
                val d = s.descOf(n)
                if (t in excluded || d in excluded) return@filter false
                if (t.contains("搜索") || d.contains("搜索")) return@filter false
                if (exactOnly) t == who || d == who
                else (t.isNotBlank() && t.contains(who)) || (d.isNotBlank() && d.contains(who))
            }.sortedWith(
                compareByDescending<AccessibilityNodeInfo> { runCatching { it.isClickable }.getOrDefault(false) }
                    .thenBy { s.boundsOf(it).height().toLong() * s.boundsOf(it).width() },
            )

        val exact = waitFind(svc, 1500) { s -> contactCandidates(s, true).firstOrNull() }
        val target = exact ?: waitFind(svc, 1500) { s -> contactCandidates(s, false).firstOrNull() }
        if (target == null) {
            return AgentResult(
                false, title, detail,
                log.toString() + "4. 未找到联系人「$who」的搜索结果。当前界面文本：\n" + visibleTexts(svc),
            )
        }
        val clickedContact = clickOrTap(svc, target)
        log.appendLine("4. 点击联系人「$who」：${if (clickedContact) "成功" else "未响应"}")
        if (!clickedContact) {
            return AgentResult(false, title, detail, log.toString() + "4. 联系人条目无法点击。当前界面：\n" + svc.dumpNodes(20))
        }
        Thread.sleep(1300)

        // 5. 进入聊天：点击联系人后可能停在资料页（有「发消息」按钮、无输入框），自动点「发消息」进入会话
        var inputBox = findEditable(svc)
        if (inputBox == null) {
            val enterBtn = waitFind(svc, 1600) { s -> findEnterChatButton(s) }
            if (enterBtn != null) {
                val label = svc.textOf(enterBtn).ifBlank { svc.descOf(enterBtn).ifBlank { "发消息" } }
                val clicked = clickOrTap(svc, enterBtn)
                log.appendLine("5. 检测到资料页，点击「$label」进入聊天：${if (clicked) "成功" else "未响应"}")
                if (clicked) Thread.sleep(1200)
                inputBox = waitFind(svc, 2600) { s -> findEditable(s) }
            }
        }
        if (inputBox == null) {
            return AgentResult(
                false, title, detail,
                log.toString() + "5. 未找到消息输入框（未能进入聊天页）。当前界面文本：${visibleTexts(svc, 24)}\n" + svc.dumpNodes(18),
            )
        }
        // 5.1 输入消息内容
        if (!setTextWithFallback(context, svc, inputBox, text)) {
            return AgentResult(false, title, detail, log.toString() + "5. 无法向消息输入框输入内容。当前界面：\n" + svc.dumpNodes(20))
        }
        log.appendLine("5. 已输入消息：${text.replace("\n", " ").take(40)}${if (text.length > 40) "…" else ""}")
        Thread.sleep(450)
        if (!autoSend) {
            return AgentResult(true, title, detail, log.toString() + "已输入消息，按要求未点击发送（send=false）。")
        }

        // 6. 点击发送并校验
        val (sent, how) = pressSend(context, svc, findEditable(svc) ?: inputBox)
        return finishSend(svc, log, sent, how, text, title, detail)
    }

    /** 通用设备界面操作（device_ui 工具）。 */
    fun deviceUi(context: Context, args: JSONObject): AgentResult {
        val action = args.optString("action").ifBlank { args.optString("op") }.ifBlank { "screen" }.trim().lowercase(Locale.ROOT)
        if (action == "open") {
            val q = args.optString("app").ifBlank { args.optString("package") }.ifBlank { args.optString("query") }
            val r = PhoneControl.openApp(context, q)
            return r.fold(
                onSuccess = { AgentResult(true, "打开应用", q, "已打开应用：$it") },
                onFailure = { AgentResult(false, "打开应用", q, "打开应用失败：${it.message ?: "未知错误"}") },
            )
        }
        if (action == "apps" || action == "app_list") return appList(context)
        if (action == "app_info") return appInfo(context, args)
        if (action == "wait" || action == "sleep") {
            // v0.1.57（参考 Mika phone_wait 设计）：wait 可等待界面文字出现/消失，无 text 时保持原毫秒等待
            val targetText = args.optString("text").ifBlank { args.optString("target") }.ifBlank { args.optString("for_text") }.trim()
            val present = args.optBoolean("present", true)
            if (targetText.isNotBlank()) {
                val svcWait = MiaoAccessibilityService.instance()
                    ?: return AgentResult(false, "等待界面文字", targetText, ACCESSIBILITY_HINT)
                val timeout = args.optInt("timeout_ms", args.optInt("timeout", 4000)).coerceIn(300, 15_000)
                val deadline = System.currentTimeMillis() + timeout
                var lastSeen = false
                while (System.currentTimeMillis() < deadline) {
                    lastSeen = svcWait.collectNodes(340).any { n ->
                        svcWait.isVisible(n) && (svcWait.textOf(n).contains(targetText, ignoreCase = true) || svcWait.descOf(n).contains(targetText, ignoreCase = true))
                    }
                    if (lastSeen == present) {
                        return AgentResult(
                            true, "等待界面文字", "${if (present) "出现" else "消失"}「$targetText」",
                            "已满足：${if (present) "出现" else "消失"}「$targetText」（用时 ${timeout - (deadline - System.currentTimeMillis()).coerceAtLeast(0)}ms）",
                        )
                    }
                    Thread.sleep(200)
                }
                return AgentResult(
                    false, "等待界面文字", "${timeout}ms 超时",
                    "等待超时：${timeout}ms 内未${if (present) "出现" else "消失"}「$targetText」。当前可见文本：${visibleTexts(svcWait, 20)}",
                )
            }
            val ms = args.optInt("ms", args.optInt("duration", 500)).coerceIn(50, 5000)
            Thread.sleep(ms.toLong())
            return AgentResult(true, "等待", "${ms}ms", "已等待 ${ms}ms")
        }
        if (action == "send_message" || action == "send") {
            if (action == "send_message") {
                return sendMessage(
                    context = context,
                    appQuery = args.optString("app").ifBlank { args.optString("package") }.ifBlank { "QQ" },
                    contact = args.optString("contact").ifBlank { args.optString("to") }.ifBlank { args.optString("receiver") },
                    message = args.optString("message").ifBlank { args.optString("content") }.ifBlank { args.optString("text") },
                    autoSend = args.optBoolean("send", args.optBoolean("autoSend", true)),
                )
            }
        }
        // v0.1.55：系统意图 / 剪贴板不需要无障碍服务，先于无障碍检测执行
        if (action == "intent") return performIntent(context, args)
        if (action == "clipboard_get" || action == "get_clipboard" || action == "paste") {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val text = runCatching { cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull().orEmpty()
            return AgentResult(true, "读取剪贴板", "${text.length} 字", text.ifBlank { "（剪贴板为空或不可读）" })
        }
        if (action == "clipboard_set" || action == "set_clipboard" || action == "copy") {
            val text = args.optString("text").ifBlank { args.optString("content") }
            if (text.isBlank()) return AgentResult(false, "写入剪贴板", "", "clipboard_set 需要 text 参数")
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val ok = runCatching { cm?.setPrimaryClip(ClipData.newPlainText("miao", text)); true }.getOrDefault(false)
            return AgentResult(ok, "写入剪贴板", text.replace("\n", " ").take(30), if (ok) "已复制到剪贴板（${text.length} 字）" else "写入剪贴板失败")
        }
        val svc = MiaoAccessibilityService.instance() ?: return AgentResult(false, "设备界面", action, ACCESSIBILITY_HINT)
        return when (action) {
            "screen", "foreground", "current", "status" -> {
                backgroundReadDenied(context, svc)?.let { return AgentResult(false, "当前界面", "后台读屏", it) }
                val root = svc.rootNode()
                val pkg = svc.packageOf(root)
                val dump = svc.dumpNodes(24)
                val count = treeTextCount(svc)
                // v0.3.01：读屏质量门（节点数/文本量/可操作控件/TTL），低质量快照显式提示但不丢可用内容
                val verdict = ScreenReadPolicy.accept(snapshotOf(svc, root), System.currentTimeMillis())
                val gateNote = if (!verdict.accepted) "\n[读屏质量门] ${verdict.code}：${verdict.reason}" else ""
                if (count < 3) {
                    // 参考 Mika phone_observe：树文本稀疏（<3 个）时补充截图 OCR 文字与点击中心，且不因 OCR 失败把读取界面判成失败
                    val snap = ocrSnap(context, svc)
                    val treeBlock = if (dump.isNotBlank()) "\n控件树：\n${dump.take(900)}" else ""
                    if (snap.ok) {
                        AgentResult(
                            true, "截图识别 · 当前界面", pkg,
                            "前台应用：$pkg\n控件树文字较少（$count 个），已自动截图识别（本地 OCR，不上传）：\n${snap.text}\n可直接用 click(text) 自动识别点击，或 tap(x,y)。$treeBlock",
                        )
                    } else {
                        AgentResult(true, "当前界面", pkg, "前台应用：$pkg\n控件树文字较少（$count 个）；截图识别不可用：${snap.text}$treeBlock")
                    }
                } else {
                    AgentResult(true, "当前界面", pkg, "前台应用：$pkg\n当前界面节点：\n$dump$gateNote")
                }
            }
            "observe", "look" -> {
                backgroundReadDenied(context, svc)?.let { return AgentResult(false, "观察当前界面", "后台读屏", it) }
                // 参考 Mika phone_observe（Apache-2.0 设计思路，独立实现）：同时返回控件树 + 本地 OCR 文字与中心坐标
                val root = svc.rootNode()
                val pkg = svc.packageOf(root)
                val dump = svc.dumpNodes(60)
                val count = treeTextCount(svc)
                val snap = ocrSnap(context, svc)
                val ocrText = if (snap.ok) snap.text else "（截图识别不可用：${snap.text}）"
                AgentResult(
                    true, "观察当前界面", "$pkg · 控件文本 $count · OCR ${snap.lines.size} 行",
                    "前台应用：$pkg\n== 控件树（可见文本节点 $count 个${if (count < 3) "，树可能不完整" else ""}）==\n${dump.ifBlank { "（控件树为空）" }.take(2400)}\n== 截图 OCR 文字与中心坐标（本地识别，不保存截图）==\n$ocrText",
                )
            }
            "dump", "tree", "nodes" -> {
                val limit = args.optInt("limit", args.optInt("max", 60)).coerceIn(5, 200)
                val dump = svc.dumpNodes(limit)
                val count = treeTextCount(svc)
                if (count < 3 || dump.isBlank()) {
                    val snap = ocrSnap(context, svc)
                    if (snap.ok) {
                        val treeBlock = if (dump.isNotBlank()) "\n控件树：\n${dump.take(900)}" else ""
                        AgentResult(true, "截图识别 · 界面文字", "控件树文字较少（$count 个）", "控件树文字较少，已自动截图识别（本地 OCR）：\n${snap.text}$treeBlock")
                    } else if (dump.isNotBlank()) {
                        AgentResult(true, "界面结构", "$limit 节点内", dump)
                    } else {
                        AgentResult(true, "界面结构", "控件树为空", "控件树为空且截图识别不可用：${snap.text}")
                    }
                } else {
                    AgentResult(true, "界面结构", "$limit 节点内", dump)
                }
            }
            "texts", "read" -> {
                val texts = visibleTexts(svc, 30)
                val count = treeTextCount(svc)
                if (texts == "（无）" || count < 3) {
                    val snap = ocrSnap(context, svc)
                    if (snap.ok) {
                        AgentResult(true, "截图识别 · 可见文字", "控件树文字较少（$count 个）", "控件树文字较少，已自动截图识别（本地 OCR）：\n${snap.text}\n控件树文本：\n$texts")
                    } else if (texts != "（无）") {
                        AgentResult(true, "界面文本", "可见文本", texts)
                    } else {
                        AgentResult(true, "界面文本", "不可用", "控件树与截图识别均未读到文字：${snap.text}")
                    }
                } else {
                    AgentResult(true, "界面文本", "可见文本", texts)
                }
            }
            "ocr", "screenshot_ocr", "read_screenshot" -> {
                val snap = ocrSnap(context, svc)
                AgentResult(
                    snap.ok, "截图文字识别", "${snap.lines.size} 行",
                    "本地截图识别结果（不保存截图）：\n${snap.text}\n可用 click(text) 自动识别点击，或 tap(x,y)。",
                )
            }
            "click", "tap_text" -> {
                val target = args.optString("text").ifBlank { args.optString("desc") }.ifBlank { args.optString("id") }.trim()
                if (target.isBlank()) return AgentResult(false, "点击", "", "click 需要 text / desc / id 参数")
                val exact = args.optBoolean("exact", false)
                val node = findClickNode(context, svc, target, exact)
                if (node == null) {
                    // v0.1.56：控件树找不到目标时自动截图 OCR + 坐标点击
                    val ocrTap = runBlocking { ScreenshotOcr.tapText(svc, target, exact, context) }
                    if (ocrTap.ok) {
                        Thread.sleep(450)
                        AgentResult(true, "截图识别点击", target, ocrTap.message)
                    } else {
                        AgentResult(false, "点击", target, "未找到「$target」（控件树与截图识别均未命中）。当前界面文本：${visibleTexts(svc)}；截图识别：\n${ScreenshotOcr.formatLines(ocrTap.lines, 16)}")
                    }
                } else {
                    val ok = clickOrTap(svc, node)
                    Thread.sleep(450)
                    AgentResult(ok, "点击", target, if (ok) "已点击「$target」" else "已找到「$target」但无法点击（不可点击）")
                }
            }
            "long_press", "long_click" -> {
                val target = args.optString("text").ifBlank { args.optString("desc") }.trim()
                if (target.isBlank()) return AgentResult(false, "长按", "", "long_press 需要 text / desc 参数")
                val node = findClickNode(context, svc, target, args.optBoolean("exact", false))
                    ?: return AgentResult(false, "长按", target, "未找到「$target」。当前界面文本：${visibleTexts(svc)}")
                val ok = longClickNode(svc, node)
                Thread.sleep(350)
                AgentResult(ok, "长按", target, if (ok) "已长按「$target」" else "长按失败（节点不可长按）")
            }
            "type", "input", "set_text" -> {
                val text = args.optString("text").ifBlank { args.optString("content") }.ifBlank { args.optString("message") }
                if (text.isBlank()) return AgentResult(false, "输入文本", "", "type 需要 text 参数")
                val node = findEditable(svc)
                if (node == null) {
                    AgentResult(false, "输入文本", text.take(20), "当前界面未找到可编辑输入框。可见文本：${visibleTexts(svc)}")
                } else {
                    val ok = setTextWithFallback(context, svc, node, text)
                    Thread.sleep(300)
                    if (ok && args.optBoolean("submit", args.optBoolean("send", false))) {
                        val (sent, how) = pressSend(context, svc, findEditable(svc) ?: node)
                        AgentResult(sent, "输入并发送", text.replace("\n", " ").take(24), if (sent) "已输入并提交（$how）" else "已输入，但提交失败（未找到发送按钮/输入法回车）")
                    } else {
                        AgentResult(ok, "输入文本", text.replace("\n", " ").take(24), if (ok) "已输入文本" else "输入失败（输入框可能禁止程序写入）")
                    }
                }
            }
            "clear", "clear_text" -> {
                val node = findEditable(svc) ?: return AgentResult(false, "清空输入框", "", "当前界面未找到可编辑输入框")
                val ok = runCatching { svc.setText(node, "") }.getOrDefault(false)
                AgentResult(ok, "清空输入框", "", if (ok) "已清空当前输入框" else "清空失败")
            }
            "send" -> {
                val box = findEditable(svc)
                val (sent, how) = pressSend(context, svc, box)
                AgentResult(sent, "发送", how, if (sent) "已执行发送（$how）" else "未找到发送按钮或输入法回车，请先确认输入框有内容")
            }
            "tap", "click_xy" -> {
                val x = args.optDouble("x", -1.0).toFloat()
                val y = args.optDouble("y", -1.0).toFloat()
                if (x < 0 || y < 0) return AgentResult(false, "点击坐标", "($x,$y)", "tap 需要 x、y 坐标（像素）")
                val ok = svc.tap(x, y)
                Thread.sleep(300)
                AgentResult(ok, "点击坐标", "(${x.toInt()},${y.toInt()})", if (ok) "已点击 ($x, $y)" else "手势派发失败（检查无障碍服务是否允许手势）")
            }
            "swipe" -> {
                val x1 = args.optDouble("x1", -1.0).toFloat()
                val y1 = args.optDouble("y1", -1.0).toFloat()
                val x2 = args.optDouble("x2", -1.0).toFloat()
                val y2 = args.optDouble("y2", -1.0).toFloat()
                if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0) {
                    return AgentResult(false, "滑动", "", "swipe 需要 x1、y1、x2、y2 坐标")
                }
                val ok = svc.swipe(x1, y1, x2, y2, args.optLong("duration", 300L))
                Thread.sleep(300)
                AgentResult(ok, "滑动", "(${x1.toInt()},${y1.toInt()})→(${x2.toInt()},${y2.toInt()})", if (ok) "已滑动" else "滑动手势派发失败")
            }
            "scroll" -> {
                // v0.1.57（参考 Mika phone_scroll 策略）：先请求可滚动节点 ACTION_SCROLL，无效果再回退手势滑动；
                // 对比滚动前后可见文本判断是否真的移动（到底/无变化也返回 ok=true 并说明，避免误判工具失败）。
                val dir = args.optString("direction").ifBlank { args.optString("dir") }.ifBlank { "down" }.lowercase(Locale.ROOT)
                val up = dir == "up" || dir == "上" || dir == "backward"
                val amount = args.optInt("amount", args.optInt("times", 1)).coerceIn(1, 5)
                val before = visibleTexts(svc, 80)
                var moved = false
                var how = ""
                val scrollable = runCatching {
                    svc.collectNodes(340).firstOrNull { n ->
                        svc.isVisible(n) && runCatching { n.isScrollable }.getOrDefault(false)
                    }
                }.getOrNull()
                if (scrollable != null) {
                    val act = if (up) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    repeat(amount) {
                        if (runCatching { scrollable.performAction(act) }.getOrDefault(false)) moved = true
                    }
                    if (moved) {
                        how = "滚动节点"
                        Thread.sleep(350)
                    }
                }
                if (!moved) {
                    val dm = context.resources.displayMetrics
                    val cx = dm.widthPixels * 0.5f
                    val y1 = dm.heightPixels * (if (up) 0.42f else 0.72f)
                    val y2 = dm.heightPixels * (if (up) 0.72f else 0.42f)
                    var gestureOk = false
                    repeat(amount) {
                        if (svc.swipe(cx, y1, cx, y2, 320L)) gestureOk = true
                        Thread.sleep(140)
                    }
                    Thread.sleep(260)
                    if (!gestureOk) {
                        return AgentResult(false, "滚动", if (up) "向上" else "向下", "滚动手势派发失败（检查无障碍服务是否允许手势）")
                    }
                    how = "手势滑动"
                }
                val after = visibleTexts(svc, 80)
                val changedText = after != before
                val ordered = if (up) "向上" else "向下"
                AgentResult(
                    true, "滚动", ordered,
                    if (changedText) "已${ordered}滚动（$how，界面内容已变化）"
                    else "已${ordered}滚动（$how），界面文本未变化，可能已到${if (up) "顶部" else "底部"}或当前页面不可滚动",
                )
            }
            "find", "scroll_find", "find_text" -> {
                // v0.1.57（参考 Mika phone_find 设计）：在当前界面/向下滚动中查找文字，不直接点击，返回中心坐标供 tap 或 click
                val target = args.optString("text").ifBlank { args.optString("target") }.ifBlank { args.optString("query") }.trim()
                if (target.isBlank()) return AgentResult(false, "查找文字", "", "find 需要 text 参数（要查找的文字）")
                val exact = args.optBoolean("exact", false)
                val maxScrolls = args.optInt("max_scrolls", args.optInt("maxScrolls", 5)).coerceIn(1, 15)
                fun nodeHit(): AccessibilityNodeInfo? = findClickNode(context, svc, target, exact)
                    ?: svc.collectNodes(340).firstOrNull { n ->
                        svc.isVisible(n) && (svc.textOf(n).contains(target, ignoreCase = true) || svc.descOf(n).contains(target, ignoreCase = true))
                    }
                fun describeHit(n: AccessibilityNodeInfo, prefix: String): AgentResult {
                    val b = svc.boundsOf(n)
                    return AgentResult(
                        true, "查找文字", target,
                        "${prefix}找到「$target」中心(${b.exactCenterX().toInt()},${b.exactCenterY().toInt()}) 边界(${b.left},${b.top},${b.right},${b.bottom})；可直接 click(text=\"$target\") 或 tap(x,y)。",
                    )
                }
                nodeHit()?.let { return describeHit(it, "当前屏") }
                ocrFind(context, svc, target, exact)?.let { line ->
                    return AgentResult(
                        true, "截图识别找到", target,
                        "当前屏截图识别找到「${line.text}」中心(${line.centerX},${line.centerY})；可直接 tap(${line.centerX},${line.centerY}) 或 click(text=\"$target\")。",
                    )
                }
                val dm = context.resources.displayMetrics
                var lastSig = visibleTexts(svc, 80)
                var scrolled = 0
                while (scrolled < maxScrolls) {
                    val okSwipe = svc.swipe(dm.widthPixels * 0.5f, dm.heightPixels * 0.72f, dm.widthPixels * 0.5f, dm.heightPixels * 0.42f, 320L)
                    if (!okSwipe) break
                    Thread.sleep(650)
                    scrolled++
                    nodeHit()?.let { return describeHit(it, "向下滚动 $scrolled 次后") }
                    ocrFind(context, svc, target, exact)?.let { line ->
                        return AgentResult(
                            true, "截图识别找到", target,
                            "向下滚动 $scrolled 次后截图识别找到「${line.text}」中心(${line.centerX},${line.centerY})；可直接 tap(${line.centerX},${line.centerY})。",
                        )
                    }
                    val sig = visibleTexts(svc, 80)
                    if (sig == lastSig) break
                    lastSig = sig
                }
                AgentResult(false, "查找文字", target, "滚动查找 $scrolled 次仍未找到「$target」。当前可见文本：${visibleTexts(svc, 20)}")
            }
            "back" -> AgentResult(svc.globalBack(), "返回", "返回键", "已执行返回")
            "home" -> AgentResult(svc.globalHome(), "回到桌面", "Home", "已回到桌面")
            "recents" -> AgentResult(svc.globalRecents(), "最近任务", "Recents", "已打开最近任务")
            "notifications", "notification" -> {
                val ok = runCatching { svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
                AgentResult(ok, "通知栏", "下拉通知栏", if (ok) "已展开通知栏" else "无法展开通知栏")
            }
            "key", "press_key" -> {
                val key = args.optString("key").ifBlank { args.optString("name") }.ifBlank { args.optString("keycode") }.trim().lowercase(Locale.ROOT)
                when (key) {
                    "back", "返回" -> AgentResult(svc.globalBack(), "按键", "BACK", "已执行返回")
                    "home", "主页" -> AgentResult(svc.globalHome(), "按键", "HOME", "已回到桌面")
                    "recents", "recent", "最近任务" -> AgentResult(svc.globalRecents(), "按键", "RECENTS", "已打开最近任务")
                    "notifications", "通知栏" -> {
                        val ok = runCatching { svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
                        AgentResult(ok, "按键", "NOTIFICATIONS", if (ok) "已展开通知栏" else "无法展开通知栏")
                    }
                    "enter", "回车", "send" -> {
                        val (sent, how) = pressSend(context, svc, findEditable(svc))
                        AgentResult(sent, "按键", "ENTER", if (sent) "已提交（$how）" else "提交失败")
                    }
                    else -> AgentResult(false, "按键", key, "不支持的按键「$key」；可用：back / home / recents / notifications / enter")
                }
            }
            "intent" -> performIntent(context, args)
            "clipboard_get", "get_clipboard", "paste" -> {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = runCatching { cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull().orEmpty()
                AgentResult(true, "读取剪贴板", "${text.length} 字", text.ifBlank { "（剪贴板为空或不可读）" })
            }
            "clipboard_set", "set_clipboard", "copy" -> {
                val text = args.optString("text").ifBlank { args.optString("content") }
                if (text.isBlank()) return AgentResult(false, "写入剪贴板", "", "clipboard_set 需要 text 参数")
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val ok = runCatching { cm?.setPrimaryClip(ClipData.newPlainText("miao", text)); true }.getOrDefault(false)
                AgentResult(ok, "写入剪贴板", text.replace("\n", " ").take(30), if (ok) "已复制到剪贴板（${text.length} 字）" else "写入剪贴板失败")
            }
            "screenshot", "screen_shot", "capture" -> screenshotToFile(context, svc, args.optString("name"))
            else -> AgentResult(
                false, "设备界面", action,
                "不支持的 action「$action」。可用：screen / dump / texts / click / long_press / type / clear / send / tap / swipe / scroll / back / home / recents / notifications / key / open / apps / app_info / wait / screenshot / send_message / intent / clipboard_get / clipboard_set。",
            )
        }
    }

    /** 找到最匹配的点击节点：精确文本/描述优先，其次包含匹配；可点击、面积更小（更具体）优先。 */
    private fun findClickNode(
        context: Context,
        svc: MiaoAccessibilityService,
        target: String,
        exact: Boolean,
    ): AccessibilityNodeInfo? {
        fun pick(s: MiaoAccessibilityService): AccessibilityNodeInfo? {
            data class Cand(val node: AccessibilityNodeInfo, val score: Int)
            return s.collectNodes(360).mapNotNull { n ->
                if (!s.isVisible(n) || s.isEditable(n)) return@mapNotNull null
                val t = s.textOf(n)
                val d = s.descOf(n)
                val id = s.idOf(n)
                val exactT = t == target
                val exactD = d == target
                val exactId = id == target || id.endsWith("/$target")
                val contains = t.contains(target, true) || d.contains(target, true) || id.contains(target, true)
                if (!exactT && !exactD && !exactId && (exact || !contains)) return@mapNotNull null
                var score = 0
                if (exactT) score += 14
                if (exactD) score += 12
                if (exactId) score += 10
                if (contains) score += 4
                if (runCatching { n.isClickable }.getOrDefault(false)) score += 6
                val b = s.boundsOf(n)
                val area = b.width().coerceAtLeast(0) * b.height().coerceAtLeast(0)
                if (area in 1..40_000) score += 2
                Cand(n, score)
            }.maxByOrNull { it.score }?.node
        }
        return waitFind(svc, 1800) { s -> pick(s) }
    }

    private fun longClickNode(svc: MiaoAccessibilityService, node: AccessibilityNodeInfo?): Boolean {
        var cur = node ?: return false
        repeat(7) {
            val clickable = runCatching { cur.isClickable }.getOrDefault(false)
            if (clickable) {
                val ok = runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) }.getOrDefault(false)
                if (ok) return true
            }
            cur = runCatching { cur.parent }.getOrNull() ?: return false
        }
        return false
    }

    /** 系统意图（参考 dsh-Go intent 工具）：闹钟/计时器/日历/拨号/短信草稿/分享/导航/系统设置页。 */
    private fun performIntent(context: Context, args: JSONObject): AgentResult {
        val kind = args.optString("kind").ifBlank { args.optString("type") }.trim().lowercase(Locale.ROOT)
        val message = args.optString("message").trim()
        val text = args.optString("text").trim()
        val intent: Intent? = when (kind) {
            "alarm" -> Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, args.optInt("hour", 7).coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, args.optInt("minute", 0).coerceIn(0, 59))
                if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
                if (args.optBoolean("skip_ui", false)) putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            "timer" -> Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, args.optInt("seconds", 60).coerceIn(1, 86400))
                if (message.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
                if (args.optBoolean("skip_ui", false)) putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            "calendar" -> Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).apply {
                putExtra(CalendarContract.Events.TITLE, args.optString("title").ifBlank { "日程" })
                if (args.optString("location").isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, args.optString("location"))
                if (args.optString("description").isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, args.optString("description"))
            }
            "dial" -> {
                val num = args.optString("number").ifBlank { args.optString("phone") }.trim()
                if (num.isBlank()) return AgentResult(false, "拨号", kind, "dial 需要 number 参数")
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num"))
            }
            "sms_draft", "sms" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${args.optString("number").trim()}")).apply {
                putExtra("sms_body", text.ifBlank { message })
            }
            "share" -> Intent(Intent.ACTION_SEND).setType("text/plain").apply { putExtra(Intent.EXTRA_TEXT, text.ifBlank { message }) }
            "navigate" -> {
                val dest = args.optString("destination").trim()
                if (dest.isBlank()) return AgentResult(false, "导航", kind, "navigate 需要 destination 参数")
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(dest)}"))
            }
            "settings" -> {
                val page = args.optString("page").ifBlank { args.optString("target") }.trim().lowercase(Locale.ROOT)
                val settingsAction = when (page) {
                    "home", "" -> Settings.ACTION_SETTINGS
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "mobile_network", "mobile", "network", "data" -> Settings.ACTION_WIRELESS_SETTINGS
                    "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
                    "display" -> Settings.ACTION_DISPLAY_SETTINGS
                    "sound" -> Settings.ACTION_SOUND_SETTINGS
                    "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                    "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                    "date" -> Settings.ACTION_DATE_SETTINGS
                    "language" -> Settings.ACTION_LOCALE_SETTINGS
                    "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
                    "nfc" -> Settings.ACTION_NFC_SETTINGS
                    "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                    "app_notifications", "app_info" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                if (page == "app_info" || page == "app_notifications") {
                    val pkg = args.optString("app").ifBlank { args.optString("package") }.trim()
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                } else {
                    Intent(settingsAction)
                }
            }
            else -> return AgentResult(false, "系统意图", kind, "不支持的 intent kind「$kind」。可用：alarm / timer / calendar / dial / sms_draft / share / navigate / settings")
        }
        val started = runCatching {
            intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent!!)
            true
        }.getOrDefault(false)
        val summary = when (kind) {
            "alarm" -> "${args.optInt("hour", 7)}:${"%02d".format(args.optInt("minute", 0))} $message".trim()
            "timer" -> "${args.optInt("seconds", 60)}秒 $message".trim()
            "calendar" -> args.optString("title")
            "dial" -> args.optString("number")
            "sms_draft", "sms" -> args.optString("number")
            "navigate" -> args.optString("destination")
            "settings" -> args.optString("page").ifBlank { "home" }
            else -> text.take(24)
        }
        return AgentResult(started, "系统意图 · $kind", summary, if (started) "已通过系统意图打开：$kind（$summary）" else "无法打开系统意图：$kind（设备可能没有对应处理应用）")
    }

    // ---------------- v0.1.56：列表序号选择 / 截图 OCR 兜底 ----------------

    private val LIST_EXCLUDE = setOf(
        "微信", "通讯录", "发现", "我", "QQ", "消息", "聊天", "联系人", "搜索", "置顶", "全部消息",
        "动态", "电话", "文件", "收藏", "设置", "小游戏", "公众号", "订阅号", "服务号", "频道",
        "朋友圈", "视频号", "扫一扫", "返回", "更多", "完成", "编辑", "取消",
    )

    private fun looksLikeTimeOrCount(s: String): Boolean {
        val t = s.trim()
        if (t.isEmpty()) return true
        if (Regex("^(\\d{1,2}:\\d{2}|昨天|前天|星期.|周.|\\d{1,2}月\\d{1,2}日|\\d{2}/\\d{2}|刚刚|上午|下午|晚上|\\d+分钟前|\\d+小时前|\\d+\\+?)$").matches(t)) return true
        return false
    }

    /** 解析「第一个 / 列表第一个 / 第 2 个 / 第二个联系人 / 第3位」为 1 起始序号；普通联系人名返回 null。 */
    private fun parseOrdinal(raw: String): Int? {
        val s = raw.trim().lowercase(Locale.ROOT).replace(" ", "")
        if (s.isBlank()) return null
        val cn = mapOf(
            "一" to 1, "二" to 2, "两" to 2, "三" to 3, "四" to 4, "五" to 5,
            "六" to 6, "七" to 7, "八" to 8, "九" to 9, "十" to 10,
        )
        val m = Regex("第([一二两三四五六七八九十\\d]+)[个位条]").find(s)
        if (m != null) {
            val v = m.groupValues[1]
            val n = v.toIntOrNull() ?: cn[v]
            if (n != null && n in 1..20) return n
        }
        if (s.contains("第一个") || s.contains("首位") || s.contains("最上面") || s.contains("最顶部") ||
            s.contains("列表第一") || s.contains("第一联系人") || s.contains("第一聊天") || s == "第一"
        ) return 1
        return null
    }

    private fun treeTextCount(svc: MiaoAccessibilityService, cap: Int = 4): Int {
        var n = 0
        for (node in svc.collectNodes(260)) {
            if (!svc.isVisible(node)) continue
            if (svc.textOf(node).isNotBlank() || svc.descOf(node).isNotBlank()) {
                n++
                if (n >= cap) break
            }
        }
        return n
    }

    private data class OcrSnap(val ok: Boolean, val lines: List<ScreenshotOcr.Line>, val text: String)

    /** v0.3.01：应用是否在前台（Importance 判定；后台读屏默认关闭，需显式开关 + 非敏感页）。 */
    private fun appInForeground(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching true
        val info = am.runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }
        info == null || info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }.getOrDefault(true)

    /** 后台读屏闸门：返回拒绝说明；null 表示允许读取。 */
    private fun backgroundReadDenied(context: Context, svc: MiaoAccessibilityService): String? {
        if (appInForeground(context)) return null
        val pkg = runCatching { svc.packageOf(svc.rootNode()) }.getOrDefault("")
        if (!RuntimePolicy.backgroundScreenRead) {
            return "[BACKGROUND_READ_DISABLED] 后台读取当前屏幕默认关闭：请先在 设置→设备连接与本地文件 打开「后台读取当前屏幕」，或回到应用前台再读取。"
        }
        if (BackgroundExecutionPolicy.isSensitiveApp(pkg)) {
            return "[BACKGROUND_SENSITIVE_PAUSE] 当前前台为支付/密码/安装/权限等敏感页面，后台读屏已暂停，请回到应用前台或切换页面后重试。"
        }
        return null
    }

    /** 当前界面快照（供读屏质量门 ScreenReadPolicy 校验；密码框掩码）。 */
    private fun snapshotOf(svc: MiaoAccessibilityService, root: AccessibilityNodeInfo?, maxNodes: Int = 200): ScreenSnapshot {
        val nodes = runCatching {
            svc.collectNodes(maxNodes, root).mapIndexed { idx, n ->
                ScreenNode(
                    id = "n${idx}:${svc.idOf(n).substringAfterLast('/')}:${svc.boundsOf(n).flattenToString().hashCode()}",
                    text = svc.textOf(n).take(120),
                    desc = svc.descOf(n).take(80),
                    clickable = runCatching { n.isClickable }.getOrDefault(false),
                    password = runCatching { n.isPassword }.getOrDefault(false),
                )
            }
        }.getOrDefault(emptyList())
        return ScreenSnapshot(nodes = nodes, capturedAt = System.currentTimeMillis(), packageName = runCatching { svc.packageOf(root) }.getOrDefault(""))
    }

    private fun ocrSnap(context: Context, svc: MiaoAccessibilityService): OcrSnap = runBlocking {
        val (bmp, out) = ScreenshotOcr.capture(svc, context)
        runCatching { bmp?.recycle() }
        if (!out.ok) OcrSnap(false, out.lines, out.error) else OcrSnap(true, out.lines, ScreenshotOcr.formatLines(out.lines, 28))
    }

    /** 截图 OCR 查找文字位置（不点击、不落盘；Mika find_visually 的轻量实现）。 */
    private fun ocrFind(context: Context, svc: MiaoAccessibilityService, target: String, exact: Boolean): ScreenshotOcr.Line? = runBlocking {
        val (bmp, out) = ScreenshotOcr.capture(svc, context)
        try {
            if (!out.ok) null else ScreenshotOcr.findLine(out.lines, target, exact)
        } finally {
            runCatching { bmp?.recycle() }
        }
    }

    /** 从 OCR 行中提取会话列表候选项（按纵向分组成行，过滤标题/时间/底部导航）。 */
    private fun ocrListRows(lines: List<ScreenshotOcr.Line>, dm: android.util.DisplayMetrics): List<ScreenshotOcr.Line> {
        val raw = lines.mapNotNull { l ->
            val t = l.text.trim()
            if (t.isBlank() || t.length > 80) return@mapNotNull null
            if (t in LIST_EXCLUDE) return@mapNotNull null
            if (looksLikeTimeOrCount(t)) return@mapNotNull null
            if (l.top < dm.heightPixels * 0.10f || l.bottom > dm.heightPixels * 0.88f) return@mapNotNull null
            if (l.bottom - l.top <= 0) return@mapNotNull null
            l
        }.sortedWith(compareBy({ it.top }, { it.left }))
        val band = (dm.heightPixels * 0.055f).coerceAtLeast(64f)
        val rows = ArrayList<ScreenshotOcr.Line>()
        var lastTop = -9999f
        for (l in raw) {
            if (rows.size >= 10) break
            if (rows.isNotEmpty() && l.top - lastTop < band) continue
            rows += l
            lastTop = l.top.toFloat()
        }
        return rows
    }

    /** 从控件树提取会话列表行（同一行只保留第一个文本节点）。 */
    private fun treeListRows(svc: MiaoAccessibilityService, dm: android.util.DisplayMetrics): List<Pair<AccessibilityNodeInfo, String>> {
        val raw = svc.collectNodes(380).mapNotNull { n ->
            if (!svc.isVisible(n) || svc.isEditable(n)) return@mapNotNull null
            val t = svc.textOf(n).replace("\n", " ").trim()
            val d = svc.descOf(n).replace("\n", " ").trim()
            val label = t.ifBlank { d }
            if (label.isBlank() || label.length > 80) return@mapNotNull null
            if (label in LIST_EXCLUDE || looksLikeTimeOrCount(label)) return@mapNotNull null
            val b = svc.boundsOf(n)
            if (b.top < dm.heightPixels * 0.10f || b.bottom > dm.heightPixels * 0.88f || b.height() <= 0) return@mapNotNull null
            Triple(n, label, b.top)
        }.sortedBy { it.third }
        val band = (dm.heightPixels * 0.055f).coerceAtLeast(64f)
        val rows = ArrayList<Pair<AccessibilityNodeInfo, String>>()
        var lastTop = -9999f
        for ((n, label, top) in raw) {
            if (rows.size >= 10) break
            if (rows.isNotEmpty() && top - lastTop < band) continue
            rows += n to label
            lastTop = top.toFloat()
        }
        return rows
    }

    /**
     * 按序号选择会话并发送消息（v0.1.56）：
     * 「打开QQ给第一个/第2个人发消息」不再反问联系人是谁：控件树可用时点会话列表第 N 个；
     * 控件树不可读（如微信）时自动截图 OCR 定位第 N 行并点击，再进入聊天输入发送。
     */
    private fun sendToOrdinal(
        context: Context,
        svc: MiaoAccessibilityService,
        index: Int,
        message: String,
        autoSend: Boolean,
        title: String,
        detail: String,
        log: StringBuilder,
        app: Pair<String, String>,
    ): AgentResult {
        val dm = context.resources.displayMetrics
        var treeRows = emptyList<Pair<AccessibilityNodeInfo, String>>()
        val deadline = System.currentTimeMillis() + 4800L
        while (System.currentTimeMillis() < deadline) {
            if (treeTextCount(svc) > 0) {
                treeRows = treeListRows(svc, dm)
                if (treeRows.size >= index) break
            }
            Thread.sleep(320)
        }
        val picked = treeRows.getOrNull(index - 1)
        if (picked != null) {
            log.appendLine("2. 会话列表第 $index 个：${picked.second}")
            val ok = clickOrTap(svc, picked.first)
            log.appendLine("   点击结果：${if (ok) "成功" else "未响应"}")
            if (!ok) return AgentResult(false, title, detail, log.toString() + "2. 无法点击第 $index 个会话。当前界面：\n" + svc.dumpNodes(18))
        } else {
            val snap = ocrSnap(context, svc)
            if (!snap.ok) {
                return AgentResult(false, title, detail, log.toString() + "2. 控件树读不到会话列表，截图识别也失败：${snap.text}")
            }
            val ocrRows = ocrListRows(snap.lines, dm)
            val hit = ocrRows.getOrNull(index - 1)
                ?: return AgentResult(
                    false, title, detail,
                    log.toString() + "2. 控件树读不到会话列表，截图识别只找到 ${ocrRows.size} 行（需要第 $index 个）。识别结果：\n${snap.text}",
                )
            log.appendLine("2. 控件树不可读，截图识别第 $index 个会话「${hit.text}」，点击 (${hit.centerX},${hit.centerY})")
            val tapped = svc.tap(hit.centerX.toFloat(), hit.centerY.toFloat())
            if (!tapped) return AgentResult(false, title, detail, log.toString() + "2. 已识别会话但坐标点击失败 (${hit.centerX},${hit.centerY})")
        }
        Thread.sleep(1300)
        var inputBox = findEditable(svc)
        if (inputBox == null) {
            val enter = waitFind(svc, 1600) { s -> findEnterChatButton(s) }
            if (enter != null) {
                val label = svc.textOf(enter).ifBlank { svc.descOf(enter).ifBlank { "发消息" } }
                val clicked = clickOrTap(svc, enter)
                log.appendLine("3. 检测到资料页，点击「$label」进入聊天：${if (clicked) "成功" else "未响应"}")
                if (clicked) Thread.sleep(1100)
                inputBox = waitFind(svc, 2600) { s -> findEditable(s) }
            }
        }
        if (inputBox == null) {
            val ocrTap = runBlocking { ScreenshotOcr.tapText(svc, "发消息", false, context) }
            if (ocrTap.tapped) {
                log.appendLine("3. 截图识别点击「发消息」进入聊天 (${ocrTap.matched?.centerX},${ocrTap.matched?.centerY})")
                Thread.sleep(1200)
                inputBox = waitFind(svc, 2600) { s -> findEditable(s) }
            }
        }
        if (inputBox == null) {
            return AgentResult(
                false, title, detail,
                log.toString() + "3. 已选择第 $index 个会话但未找到消息输入框。当前界面文本：${visibleTexts(svc, 24)}\n" + svc.dumpNodes(16),
            )
        }
        if (!setTextWithFallback(context, svc, inputBox, message)) {
            return AgentResult(false, title, detail, log.toString() + "3. 无法向消息输入框输入内容。当前界面：\n" + svc.dumpNodes(18))
        }
        log.appendLine("3. 已输入消息：${message.replace("\n", " ").take(40)}${if (message.length > 40) "…" else ""}")
        Thread.sleep(450)
        if (!autoSend) return AgentResult(true, title, detail, log.toString() + "已输入消息，按要求未点击发送（send=false）。")
        val (sent, how) = pressSend(context, svc, findEditable(svc) ?: inputBox)
        return finishSend(svc, log, sent, how, message, title, detail)
    }

    private fun screenshotToFile(context: Context, svc: MiaoAccessibilityService, rawName: String = ""): AgentResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return AgentResult(false, "截图", "屏幕截图", "系统截图需要 Android 11 及以上版本")
        }
        val bmp = svc.screenshot()
            ?: return AgentResult(false, "截图", "屏幕截图", "截图失败：无障碍服务未获得截图授权，或当前界面禁止截图（如支付/密码页面）")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val base = rawName.trim().takeIf { it.isNotBlank() }?.let { if (it.endsWith(".png", true)) it else "$it.png" } ?: "screenshot_$stamp.png"
        val root = runCatching { DevWorkspace.resolveRoot(context).first }.getOrElse { File(context.filesDir, "Mychangwu") }
        val dir = File(root, "截图").apply { runCatching { mkdirs() } }
        val file = File(dir, base)
        val w = bmp.width
        val h = bmp.height
        val ok = runCatching { FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        runCatching { bmp.recycle() }
        return if (ok) {
            AgentResult(true, "截图", file.name, "已截图并保存：${file.absolutePath}（${w}×${h}）；任务完成后自动删除此截图", screenshots = listOf("截图/$base"))
        } else {
            AgentResult(false, "截图", file.name, "截图保存失败：${file.absolutePath}")
        }
    }

    fun appInfo(context: Context, args: JSONObject): AgentResult {
        val q = args.optString("package").ifBlank { args.optString("app") }.ifBlank { args.optString("query") }
            .ifBlank { args.optString("name") }.trim()
        if (q.isBlank()) return AgentResult(false, "应用信息", "app_info", "app_info 需要 package 或应用名参数")
        val app = resolveApp(context, q) ?: return AgentResult(false, "应用信息", q, "未找到已安装应用「$q」")
        val pm = context.packageManager
        return runCatching {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(app.first, PackageManager.GET_PERMISSIONS)
            val ai = info.applicationInfo ?: pm.getApplicationInfo(app.first, 0)
            val apk = ai.sourceDir
            val size = runCatching { File(apk).length() }.getOrDefault(0L)
            val perms = info.requestedPermissions?.take(24)?.joinToString("\n  · ") ?: "（无）"
            val out = buildString {
                appendLine("应用名称：${ai.loadLabel(pm)}")
                appendLine("包名：${info.packageName}")
                appendLine("版本：${info.versionName ?: "?"}（versionCode ${if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()}）")
                appendLine("targetSdk：${ai.targetSdkVersion} · minSdk：${if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else 0}")
                appendLine("APK：$apk（${"%.1f".format(Locale.US, size / 1024.0 / 1024.0)} MB）")
                appendLine("启动入口：${if (pm.getLaunchIntentForPackage(app.first) != null) "有" else "无"}")
                append("权限（${info.requestedPermissions?.size ?: 0} 个）：\n  · $perms")
            }
            AgentResult(true, "应用信息", "${app.second} · ${app.first}", out)
        }.getOrElse { AgentResult(false, "应用信息", app.first, "读取应用信息失败：${it.message ?: "未知错误"}") }
    }

    fun appList(context: Context): AgentResult {
        val pm = context.packageManager
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val rows = pm.queryIntentActivities(intent, 0)
                .map { ri ->
                    val pkg = ri.activityInfo.packageName
                    pkg to runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                }
                .distinctBy { it.first }
                .sortedBy { it.second }
            val text = buildString {
                append("共 ${rows.size} 个可启动应用：\n")
                rows.forEach { (pkg, label) -> append("- $label · $pkg\n") }
            }.trim()
            AgentResult(true, "应用列表", "${rows.size} 个", text)
        }.getOrElse { AgentResult(false, "应用列表", "", "读取应用列表失败：${it.message ?: "未知错误"}") }
    }
}
