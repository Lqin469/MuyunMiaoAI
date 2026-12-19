package com.muyun.miao.core.device

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.muyun.miao.core.dev.DevWorkspace
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 原生设备自动化引擎（v0.1.53 全新替代方案）：
 * - 基于应用自身无障碍服务（MiaoAccessibilityService）读取 UI 树、点击、输入、手势与截图，不依赖 Root / Shizuku / LOCAmcp 屏幕工具；
 * - 对 AI 暴露两个新的沙盒工具：app_send_message（打开应用并按联系人发送消息）与 device_ui（通用界面操作）；
 * - 同时为旧内置工具名（app_info / app_launch / app_stop 之外的 screen_*、input_*）提供原生实现，修复旧工具失效问题。
 */
object PhoneAgent {
    data class AgentResult(val ok: Boolean, val title: String, val detail: String, val output: String)

    private const val ACCESSIBILITY_HINT =
        "无法执行界面自动化：沐云杪AI 的无障碍服务未开启或未连接。请到「设置 → 设备控制与权限 → 屏幕输入」开启沐云杪AI 的无障碍服务后重试（无需 Root）。"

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
    )

    private fun labelOf(pm: PackageManager, pkg: String): String =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    /** 按应用名 / 别名 / 包名解析目标应用；找不到返回 null。 */
    fun resolveApp(context: Context, raw: String): Pair<String, String>? {
        val pm = context.packageManager
        val q = raw.trim()
        if (q.isBlank()) return null
        val lower = q.lowercase(Locale.ROOT).replace(" ", "")
        val alias = APP_ALIASES[lower]
        if (alias != null && runCatching { pm.getPackageInfo(alias, 0) }.isSuccess) {
            return alias to labelOf(pm, alias)
        }
        if (runCatching { pm.getPackageInfo(q, 0) }.isSuccess) return q to labelOf(pm, q)
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val acts = runCatching { pm.queryIntentActivities(main, 0) }.getOrDefault(emptyList())
        val hit = acts.firstOrNull { it.activityInfo.packageName.equals(q, true) } ?: acts.firstOrNull {
            val lbl = runCatching { it.loadLabel(pm).toString() }.getOrDefault("").lowercase(Locale.ROOT).replace(" ", "")
            lbl == lower || lbl.contains(lower) || it.activityInfo.packageName.lowercase(Locale.ROOT).contains(lower)
        }
        return hit?.let {
            val pkg = it.activityInfo.packageName
            pkg to runCatching { it.loadLabel(pm).toString() }.getOrDefault(pkg)
        }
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
        if (runCatching { svc.setText(node, text) }.getOrDefault(false)) return true
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("miao", text))
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            return@runCatching node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }.getOrDefault(false)
    }

    private fun findEditable(svc: MiaoAccessibilityService): AccessibilityNodeInfo? {
        val nodes = svc.collectNodes(260).filter { svc.isVisible(it) && svc.isEditable(it) }
        return nodes.maxByOrNull { svc.boundsOf(it).bottom }
    }

    private fun findSendButton(svc: MiaoAccessibilityService): AccessibilityNodeInfo? {
        val nodes = svc.collectNodes(260)
        // 1) 文本或描述为「发送」的按钮；2) 常见发送按钮 id
        return nodes.firstOrNull { n ->
            if (!svc.isVisible(n) || svc.isEditable(n)) return@firstOrNull false
            val t = svc.textOf(n)
            val d = svc.descOf(n)
            (t == "发送" || d == "发送") || ((t.contains("发送") || d.contains("发送")) && svc.boundsOf(n).bottom > svc.boundsOf(n).top + 20)
        } ?: nodes.firstOrNull { n ->
            if (!svc.isVisible(n) || svc.isEditable(n)) return@firstOrNull false
            val id = svc.idOf(n).lowercase(Locale.ROOT)
            (id.endsWith("send_btn") || id.endsWith("/send") || id.contains("btn_send") || id.contains("send_button")) &&
                runCatching { n.isClickable }.getOrDefault(false)
        }
    }

    /**
     * 打开应用并按联系人发送消息（全新替代旧屏幕工具的一步到位工具）：
     * 步骤：启动应用 → 点击搜索入口 → 输入联系人 → 点击匹配联系人 → 底部输入框输入消息 → 点击发送并校验。
     */
    fun sendMessage(
        context: Context,
        appQuery: String,
        contact: String,
        message: String,
        autoSend: Boolean = true,
    ): AgentResult {
        val title = "应用发消息"
        val who = contact.trim()
        val text = message.trim()
        val detail = "${appQuery.ifBlank { "应用" }} → $who"
        if (who.isBlank()) return AgentResult(false, title, detail, "缺少 contact 参数（要发送给谁，例如联系人备注/昵称）")
        if (text.isBlank()) return AgentResult(false, title, detail, "缺少 message 参数（要发送的消息内容）")
        val app = resolveApp(context, appQuery.ifBlank { "QQ" })
            ?: return AgentResult(
                false, title, detail,
                "未找到应用「$appQuery」。请使用应用名称或包名（QQ = com.tencent.mobileqq，微信 = com.tencent.mm）；可先用 device_ui action=open 或 app_list 确认已安装应用。",
            )
        val svc = MiaoAccessibilityService.instance()
            ?: return AgentResult(false, title, detail, ACCESSIBILITY_HINT)
        val log = StringBuilder()
        // 1. 启动应用
        val opened = PhoneControl.openApp(context, app.first)
        opened.onFailure { return AgentResult(false, title, detail, "启动应用「${app.second}」失败：${it.message ?: "未知错误"}") }
        log.appendLine("1. 已启动应用：${app.second}（${app.first}）")
        waitFind(svc, 5000) { s -> s.collectNodes(120).firstOrNull { s.packageOf(it) == app.first } }
        Thread.sleep(750)

        // 2. 点击搜索入口（不同应用名称可能不同：搜索 / 搜索... / search 控件）
        val searchEntry = waitFind(svc, 2200) { s ->
            s.collectNodes(240).firstOrNull { n ->
                if (!s.isVisible(n) || s.isEditable(n)) return@firstOrNull false
                val t = s.textOf(n)
                val d = s.descOf(n)
                val id = s.idOf(n).lowercase(Locale.ROOT)
                t == "搜索" || d == "搜索" || t.startsWith("搜索") && t.length <= 6 ||
                    d.contains("搜索") || (id.contains("search") && (t.isNotBlank() || d.isNotBlank() || runCatching { n.isClickable }.getOrDefault(false)))
            }
        }
        if (searchEntry != null) {
            val clicked = svc.clickNode(searchEntry)
            log.appendLine("2. 点击搜索入口：${svc.textOf(searchEntry).ifBlank { svc.descOf(searchEntry).ifBlank { "搜索" } }} → ${if (clicked) "成功" else "未响应"}")
            if (clicked) Thread.sleep(700)
        } else {
            log.appendLine("2. 未发现独立搜索入口，尝试直接定位输入框")
        }

        // 3. 在搜索框输入联系人
        val searchBox = waitFind(svc, 2800) { s -> findEditable(s) }
            ?: return AgentResult(
                false, title, detail,
                log.toString() + "3. 未找到搜索输入框，界面可能已更新或当前应用不支持搜索。当前界面：\n" + svc.dumpNodes(20),
            )
        if (!setTextWithFallback(context, svc, searchBox, who)) {
            return AgentResult(false, title, detail, log.toString() + "3. 无法向搜索框输入联系人「$who」。当前界面：\n" + svc.dumpNodes(20))
        }
        log.appendLine("3. 已在搜索框输入联系人：$who")
        Thread.sleep(1400)

        // 4. 点击匹配的联系人
        fun matches(n: AccessibilityNodeInfo): Boolean {
            if (svc.isEditable(n) || !svc.isVisible(n)) return false
            val t = svc.textOf(n)
            val d = svc.descOf(n)
            return t == who || d == who || (t.isNotBlank() && t.contains(who)) || (d.isNotBlank() && d.contains(who))
        }
        val exact = waitFind(svc, 1500) { s -> s.collectNodes(260).firstOrNull { matches(it) && (s.textOf(it) == who || s.descOf(it) == who) } }
        val fuzzy = exact ?: waitFind(svc, 1500) { s -> s.collectNodes(260).firstOrNull { matches(it) } }
        if (fuzzy == null) {
            return AgentResult(
                false, title, detail,
                log.toString() + "4. 未找到联系人「$who」的搜索结果。当前界面文本：\n" + visibleTexts(svc),
            )
        }
        val clickedContact = svc.clickNode(fuzzy)
        log.appendLine("4. 点击联系人「$who」：${if (clickedContact) "成功" else "未响应"}")
        if (!clickedContact) {
            return AgentResult(false, title, detail, log.toString() + "4. 联系人条目无法点击。当前界面：\n" + svc.dumpNodes(20))
        }
        Thread.sleep(1500)

        // 5. 在会话底部输入框输入消息
        val inputBox = waitFind(svc, 3000) { s -> findEditable(s) }
            ?: return AgentResult(
                false, title, detail,
                log.toString() + "5. 未找到消息输入框（可能未进入会话）。当前界面：\n" + svc.dumpNodes(22),
            )
        if (!setTextWithFallback(context, svc, inputBox, text)) {
            return AgentResult(false, title, detail, log.toString() + "5. 无法向消息输入框输入内容。当前界面：\n" + svc.dumpNodes(20))
        }
        log.appendLine("5. 已输入消息：${text.replace("\n", " ").take(40)}${if (text.length > 40) "…" else ""}")
        Thread.sleep(500)
        if (!autoSend) {
            return AgentResult(true, title, detail, log.toString() + "已输入消息，按要求未点击发送（autoSend=false）。")
        }

        // 6. 点击发送并校验输入框是否被清空
        val sendNode = waitFind(svc, 1800) { s -> findSendButton(s) }
        if (sendNode == null) {
            return AgentResult(false, title, detail, log.toString() + "6. 未找到发送按钮，消息已填入输入框，请手动点击发送。")
        }
        val sent = svc.clickNode(sendNode)
        Thread.sleep(800)
        return finishSend(svc, log, sent, text, title, detail)
    }

    /** 发送后校验：输入框不再保留刚输入的内容，视为发送成功。 */
    private fun finishSend(
        svc: MiaoAccessibilityService,
        log: StringBuilder,
        sent: Boolean,
        text: String,
        title: String,
        detail: String,
    ): AgentResult {
        val probe = text.replace("\n", "").take(10)
        val stillThere = svc.collectNodes(240).any { n ->
            svc.isVisible(n) && svc.isEditable(n) && svc.textOf(n).contains(probe)
        }
        val ok = sent && !stillThere
        log.appendLine("6. 点击发送：${if (ok) "成功" else if (sent) "已点击（输入框仍有内容，请确认）" else "失败"}")
        return if (ok) {
            AgentResult(true, title, detail, log.toString() + "消息已发送给「${detail.substringAfter("→ ")}」。")
        } else {
            AgentResult(false, title, detail, log.toString() + "发送未能确认，请检查当前界面：\n" + svc.dumpNodes(18))
        }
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
        if (action == "wait" || action == "sleep") {
            val ms = args.optInt("ms", args.optInt("duration", 500)).coerceIn(50, 5000)
            Thread.sleep(ms.toLong())
            return AgentResult(true, "等待", "${ms}ms", "已等待 ${ms}ms")
        }
        if (action == "send_message" || action == "send") {
            return sendMessage(
                context = context,
                appQuery = args.optString("app").ifBlank { args.optString("package") }.ifBlank { "QQ" },
                contact = args.optString("contact").ifBlank { args.optString("to") }.ifBlank { args.optString("receiver") },
                message = args.optString("message").ifBlank { args.optString("content") }.ifBlank { args.optString("text") },
                autoSend = args.optBoolean("send", args.optBoolean("autoSend", true)),
            )
        }
        val svc = MiaoAccessibilityService.instance() ?: return AgentResult(false, "设备界面", action, ACCESSIBILITY_HINT)
        return when (action) {
            "screen", "foreground", "current", "status" -> {
                val root = svc.rootNode()
                val pkg = svc.packageOf(root)
                AgentResult(true, "当前界面", pkg, "前台应用：$pkg\n当前界面节点：\n${svc.dumpNodes(24)}")
            }
            "dump", "tree", "nodes" -> {
                val limit = args.optInt("limit", args.optInt("max", 60)).coerceIn(5, 200)
                val dump = svc.dumpNodes(limit)
                AgentResult(true, "界面结构", "$limit 节点内", dump.ifBlank { "（当前界面无可读节点）" })
            }
            "texts", "read" -> AgentResult(true, "界面文本", "可见文本", visibleTexts(svc, 30))
            "click", "tap_text" -> {
                val target = args.optString("text").ifBlank { args.optString("desc") }.ifBlank { args.optString("id") }.trim()
                if (target.isBlank()) return AgentResult(false, "点击", "", "click 需要 text / desc / id 参数")
                val exact = args.optBoolean("exact", false)
                val node = waitFind(svc, 2000) { s ->
                    s.collectNodes(260).firstOrNull { n ->
                        if (!s.isVisible(n)) return@firstOrNull false
                        val t = s.textOf(n)
                        val d = s.descOf(n)
                        val id = s.idOf(n)
                        if (exact) t == target || d == target || id == target || id.endsWith("/$target")
                        else t.contains(target, true) || d.contains(target, true) || id.contains(target, true)
                    }
                }
                if (node == null) {
                    AgentResult(false, "点击", target, "未找到「$target」。当前界面文本：${visibleTexts(svc)}")
                } else {
                    val ok = svc.clickNode(node)
                    Thread.sleep(400)
                    AgentResult(ok, "点击", target, if (ok) "已点击「$target」" else "已找到「$target」但无法点击（不可点击）")
                }
            }
            "type", "input", "set_text" -> {
                val text = args.optString("text").ifBlank { args.optString("content") }.ifBlank { args.optString("message") }
                if (text.isBlank()) return AgentResult(false, "输入文本", "", "type 需要 text 参数")
                val node = findEditable(svc)
                if (node == null) {
                    AgentResult(false, "输入文本", text.take(20), "当前界面未找到可编辑输入框。可见文本：${visibleTexts(svc)}")
                } else {
                    val ok = setTextWithFallback(context, svc, node, text)
                    Thread.sleep(250)
                    AgentResult(ok, "输入文本", text.replace("\n", " ").take(24), if (ok) "已输入文本" else "输入失败（输入框可能禁止程序写入）")
                }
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
            "back" -> AgentResult(svc.globalBack(), "返回", "返回键", "已执行返回")
            "home" -> AgentResult(svc.globalHome(), "回到桌面", "Home", "已回到桌面")
            "recents" -> AgentResult(svc.globalRecents(), "最近任务", "Recents", "已打开最近任务")
            "notifications", "notification" -> {
                val ok = runCatching { svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
                AgentResult(ok, "通知栏", "下拉通知栏", if (ok) "已展开通知栏" else "无法展开通知栏")
            }
            "screenshot", "screen_shot", "capture" -> screenshotToFile(context, svc, args.optString("name"))
            else -> AgentResult(
                false, "设备界面", action,
                "不支持的 action「$action」。可用：screen / dump / texts / click / type / tap / swipe / back / home / recents / notifications / open / wait / screenshot / send_message。",
            )
        }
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
            AgentResult(true, "截图", file.name, "已截图并保存：${file.absolutePath}（${w}×${h}）")
        } else {
            AgentResult(false, "截图", file.name, "截图保存失败：${file.absolutePath}")
        }
    }

    // ---------------- 旧内置工具名原生适配（修复旧 screen_*/input_* 工具失效） ----------------

    /** 这些旧内置 LOCAmcp 工具名由原生实现接管，不再依赖 Root/Shizuku 与 LOCAmcp 屏幕能力。 */
    private val NATIVE_LEGACY = setOf(
        "app_info", "app_list", "app_launch",
        "screen_foreground", "screen_screenshot", "screen_read",
        "input_tap", "input_swipe", "input_text", "input_key",
    )

    fun handlesLegacy(tool: String): Boolean = tool in NATIVE_LEGACY

    /** 原生执行旧内置工具名；未接管返回 null。 */
    fun nativeForLegacy(context: Context, tool: String, args: JSONObject): AgentResult? = when (tool) {
        "app_info" -> appInfo(context, args)
        "app_list" -> appList(context)
        "app_launch" -> {
            val q = args.optString("package").ifBlank { args.optString("app") }.ifBlank { args.optString("query") }
            val app = resolveApp(context, q)
            if (app == null) AgentResult(false, "打开应用", q, "未找到应用「$q」")
            else PhoneControl.openApp(context, app.first).fold(
                onSuccess = { AgentResult(true, "打开应用", app.second, "已启动应用：$it") },
                onFailure = { AgentResult(false, "打开应用", app.second, "启动应用失败：${it.message ?: "未知错误"}") },
            )
        }
        "screen_foreground" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "前台界面", "screen_foreground", ACCESSIBILITY_HINT)
            val pkg = svc.packageOf(svc.rootNode())
            AgentResult(true, "前台界面", pkg, "前台应用：$pkg\n可见文本：${visibleTexts(svc, 24)}")
        }
        "screen_read" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "界面文本", "screen_read", ACCESSIBILITY_HINT)
            AgentResult(true, "界面文本", "当前界面", visibleTexts(svc, 40))
        }
        "screen_screenshot" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "截图", "screen_screenshot", ACCESSIBILITY_HINT)
            screenshotToFile(context, svc)
        }
        "input_tap" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "点击坐标", "input_tap", ACCESSIBILITY_HINT)
            val x = args.optDouble("x", -1.0).toFloat()
            val y = args.optDouble("y", -1.0).toFloat()
            if (x < 0 || y < 0) AgentResult(false, "点击坐标", "input_tap", "input_tap 需要 x、y 参数")
            else {
                val ok = svc.tap(x, y)
                AgentResult(ok, "点击坐标", "(${x.toInt()},${y.toInt()})", if (ok) "已点击 ($x, $y)" else "手势派发失败")
            }
        }
        "input_swipe" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "滑动", "input_swipe", ACCESSIBILITY_HINT)
            val x1 = args.optDouble("x1", args.optDouble("fromX", -1.0)).toFloat()
            val y1 = args.optDouble("y1", args.optDouble("fromY", -1.0)).toFloat()
            val x2 = args.optDouble("x2", args.optDouble("toX", -1.0)).toFloat()
            val y2 = args.optDouble("y2", args.optDouble("toY", -1.0)).toFloat()
            if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0) AgentResult(false, "滑动", "input_swipe", "input_swipe 需要 x1、y1、x2、y2 参数")
            else {
                val ok = svc.swipe(x1, y1, x2, y2, args.optLong("duration", 300L))
                AgentResult(ok, "滑动", "(${x1.toInt()},${y1.toInt()})→(${x2.toInt()},${y2.toInt()})", if (ok) "已滑动" else "滑动手势派发失败")
            }
        }
        "input_text" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "输入文本", "input_text", ACCESSIBILITY_HINT)
            val text = args.optString("text").ifBlank { args.optString("content") }
            if (text.isBlank()) AgentResult(false, "输入文本", "input_text", "input_text 需要 text 参数")
            else {
                val node = findEditable(svc)
                if (node == null) AgentResult(false, "输入文本", text.take(20), "未找到可编辑输入框。可见文本：${visibleTexts(svc)}")
                else {
                    val ok = setTextWithFallback(context, svc, node, text)
                    AgentResult(ok, "输入文本", text.take(20), if (ok) "已输入文本" else "输入失败")
                }
            }
        }
        "input_key" -> {
            val svc = MiaoAccessibilityService.instance()
                ?: return AgentResult(false, "按键", "input_key", ACCESSIBILITY_HINT)
            when (val key = args.optString("key").ifBlank { args.optString("keycode") }.ifBlank { args.optString("name") }.trim().lowercase(Locale.ROOT)) {
                "back", "返回" -> AgentResult(svc.globalBack(), "按键", "BACK", "已执行返回")
                "home", "主页" -> AgentResult(svc.globalHome(), "按键", "HOME", "已回到桌面")
                "recents", "recent", "最近任务" -> AgentResult(svc.globalRecents(), "按键", "RECENTS", "已打开最近任务")
                "notifications", "通知栏" -> {
                    val ok = runCatching { svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }.getOrDefault(false)
                    AgentResult(ok, "按键", "NOTIFICATIONS", if (ok) "已展开通知栏" else "无法展开通知栏")
                }
                else -> AgentResult(false, "按键", key, "不支持的按键「$key」；可用：back / home / recents / notifications。需要点击界面文字请用 device_ui action=click。")
            }
        }
        else -> null
    }

    private fun appInfo(context: Context, args: JSONObject): AgentResult {
        val q = args.optString("package").ifBlank { args.optString("app") }.ifBlank { args.optString("query") }.ifBlank { args.optString("name") }.trim()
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

    private fun appList(context: Context): AgentResult {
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
