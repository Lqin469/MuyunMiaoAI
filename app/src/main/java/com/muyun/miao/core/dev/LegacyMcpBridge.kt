package com.muyun.miao.core.dev

import org.json.JSONObject

/**
 * 旧版 MCP_CALL 兼容桥（v0.1.55）：
 * 旧版本提示词把内置逆向/系统能力包装成 <<<MCP_CALL>>>（server=内置工具 / 内置逆向与系统能力 / 设备界面 …），
 * 模型在历史对话里仍可能沿用该写法。这里把可识别的内置能力调用直接翻译成直连 DEV_CALL：
 * - send_message / ui_dump / screen_foreground / app_launch / apk_analyze / axml_dump / dex_* / shell_exec 等；
 * - 参数键名归一（recipient/contact_name → contact、content/msg → message、package → app 等）；
 * - 外部 MCP 工具不在映射表内时返回 null，交由外部 MCP 流程处理。
 */
object LegacyMcpBridge {
    data class Block(val server: String, val tool: String, val args: JSONObject)

    private val OPEN = Regex("<{1,3}MCP_CALL>{1,3}")
    private val CLOSE = Regex("<{1,3}END_MCP_CALL>{1,3}")

    private val DIRECT_TOOLS = setOf(
        "write_file", "append_file", "edit_file", "read_file", "list_files", "make_dir", "run", "preview",
        "delete_file", "search_files", "browse", "subagent",
        "env_list", "env_check", "env_install", "env_call", "env_remove", "data_list",
        "app_send_message", "device_ui", "device_shell", "system_info",
        "apk_info", "apk_analyze", "apk_verify", "axml_dump", "dex_info", "dex_strings", "dex_search",
    )

    fun containsMarker(content: String): Boolean = OPEN.containsMatchIn(content)

    /** 解析回复中的全部 MCP_CALL 块（容错尖括号数量、嵌套 arguments、代码围栏）。 */
    fun parseAll(content: String): List<Block> {
        val out = mutableListOf<Block>()
        var from = 0
        while (true) {
            val start = OPEN.find(content, from) ?: break
            val after = start.range.last + 1
            val end = CLOSE.find(content, after)
            val raw = (if (end != null) content.substring(after, end.range.first) else content.substring(after)).trim()
            parseBlock(raw)?.let { out += it }
            if (end == null) break
            from = end.range.last + 1
        }
        return out
    }

    private fun parseBlock(raw: String): Block? {
        val jsonText = raw.removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        val first = jsonText.indexOf('{')
        val last = jsonText.lastIndexOf('}')
        val candidate = if (first >= 0 && last > first) jsonText.substring(first, last + 1) else jsonText
        val obj = runCatching { JSONObject(candidate) }.getOrNull() ?: return null
        val server = obj.optString("server").ifBlank { obj.optString("server_name") }.trim()
        val tool = obj.optString("tool").ifBlank { obj.optString("name") }.trim()
        if (tool.isBlank()) return null
        fun objOf(key: String): JSONObject? = when (val v = obj.opt(key)) {
            is JSONObject -> v
            is String -> v.trim().takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
            else -> null
        }
        val nested = objOf("arguments") ?: objOf("args") ?: objOf("params") ?: objOf("parameters") ?: objOf("input")
        val args = JSONObject()
        if (nested != null) {
            val it = nested.keys()
            while (it.hasNext()) { val k = it.next(); args.put(k, nested.opt(k)) }
        }
        // 同层参数（当没有嵌套 arguments 或嵌套里缺少时补充）
        val outer = obj.keys()
        while (outer.hasNext()) {
            val k = outer.next()
            if (k in setOf("server", "server_name", "tool", "name", "arguments", "args", "params", "parameters", "input")) continue
            if (!args.has(k)) args.put(k, obj.opt(k))
        }
        return Block(server, tool, args)
    }

    /** 把一条旧内置 MCP 调用翻译为直连 DEV_CALL；外部 / 未知工具返回 null。 */
    fun toDirect(block: Block): DevCall? {
        val rawName = block.tool.trim().lowercase().substringAfterLast('.').ifBlank { return null }
        val name = rawName.removeSuffix("_tool")
        val a = normalizeArgs(block.args)
        // 直接同名工具（先于别名，避免旧 screen_* 别名被归一成 device_ui 却缺 action）
        if (name in DIRECT_TOOLS) return DevCall(name, a)
        // 设备界面类旧工具 → device_ui 对应 action
        fun ui(action: String, extra: JSONObject.() -> Unit = {}): DevCall {
            val args = JSONObject(a.toString())
            args.put("action", action)
            if (!args.has("text") && args.has("content")) args.put("text", args.optString("content"))
            args.extra()
            return DevCall("device_ui", args)
        }
        return when (name) {
            "ui_dump", "dump", "ui_tree", "ui_nodes", "uiautomator_dump" -> ui("dump") {
                if (!has("limit")) put("limit", optInt("max", optInt("max_nodes", 60)))
            }
            "ui_screen", "screen_foreground", "foreground", "screen_info", "ui_info" -> ui("screen")
            "screen_read", "screen_texts", "ui_texts", "read_screen" -> ui("texts")
            "screen_screenshot", "screenshot", "screen_shot", "capture" -> ui("screenshot") {
                if (!has("name") && has("path")) put("name", optString("path"))
            }
            "ui_click", "screen_click", "click_text", "click_node", "tap_text" -> ui("click") {
                if (!has("text") && has("desc")) put("text", optString("desc"))
            }
            "screen_tap", "input_tap", "tap_xy", "ui_tap" -> if (a.has("text") || a.has("desc")) ui("click") else ui("tap")
            "screen_swipe", "input_swipe", "ui_swipe" -> ui("swipe") {
                if (!has("x1")) put("x1", optDouble("fromX", optDouble("x1", 0.0)))
                if (!has("y1")) put("y1", optDouble("fromY", optDouble("y1", 0.0)))
                if (!has("x2")) put("x2", optDouble("toX", optDouble("x2", 0.0)))
                if (!has("y2")) put("y2", optDouble("toY", optDouble("y2", 0.0)))
            }
            "input_text", "type_text", "ui_type", "set_input_text", "text_input" -> ui("type") {
                if (!has("text")) put("text", optString("content").ifBlank { optString("message") })
            }
            "input_key", "press_key", "ui_key", "key_event" -> ui("key") {
                if (!has("key")) put("key", optString("keycode").ifBlank { optString("name") })
            }
            "input_long_press", "ui_long_press", "long_click" -> ui("long_press")
            "ui_wait", "wait_ui", "wait", "sleep", "ui_sleep" -> ui("wait") {
                if (!has("ms")) put("ms", optInt("duration", optInt("timeout", 500)))
            }
            "app_launch", "launch_app", "open_app" -> ui("open") {
                if (!has("app") && !has("package")) put("app", optString("query").ifBlank { optString("name") })
                if (has("package") && !has("app")) put("app", optString("package"))
            }
            "app_list", "list_apps", "apps_list" -> ui("apps")
            "app_info", "get_app_info" -> ui("app_info")
            "app_stop", "stop_app", "force_stop" -> DevCall("device_shell", JSONObject().put("command", "am force-stop ${a.optString("package").ifBlank { a.optString("app") }}"))
            "shell", "shell_exec", "exec", "run_shell", "system_shell", "android_shell" -> DevCall(
                "device_shell",
                JSONObject().apply {
                    put("command", a.optString("command").ifBlank { a.optString("cmd") }.ifBlank { a.optString("script") })
                    if (a.has("timeout")) put("timeout_ms", a.optLong("timeout") * 1000L)
                    if (a.has("timeout_ms")) put("timeout_ms", a.optLong("timeout_ms"))
                    if (a.has("mode")) put("mode", a.optString("mode"))
                },
            )
            "system_info", "sys_info", "device_info" -> DevCall("system_info", a)
            "fs_list" -> DevCall("list_files", JSONObject().apply {
                put("category", a.optString("category").ifBlank { a.optString("path") })
            })
            "fs_read" -> DevCall("read_file", a)
            "fs_write" -> DevCall("write_file", a)
            "fs_append" -> DevCall("append_file", a)
            "fs_delete", "fs_rm" -> DevCall("delete_file", a)
            "fs_edit", "file_edit", "edit_file" -> DevCall("edit_file", a)
            "file_search", "search_code", "grep" -> DevCall("search_files", JSONObject().apply {
                put("query", a.optString("query").ifBlank { a.optString("pattern") })
                if (a.has("path")) put("path", a.optString("path"))
            })
            "web_preview", "open_preview" -> if (a.has("path")) DevCall("preview", a) else DevCall("browse", JSONObject().apply {
                put("action", "open"); put("url", a.optString("url"))
            })
            "http_request", "web_fetch", "fetch_url" -> DevCall("browse", JSONObject().apply {
                put("action", "read"); put("url", a.optString("url"))
            })
            "download", "download_file" -> DevCall("browse", JSONObject().apply {
                put("action", "open"); put("url", a.optString("url"))
            })
            else -> {
                // 最后尝试 ToolRegistry 别名（send_message → app_send_message、shell_exec → device_shell 等）；
                // 归一成 device_ui 且没有 action 的调用不在这里处理，避免生成缺参调用
                val canonical = ToolRegistry.canonical(name)
                if (canonical in DIRECT_TOOLS && canonical != "device_ui") DevCall(canonical, a)
                else if (canonical == "apk_verify" || canonical == "apk_verify_v2") DevCall("apk_verify", a)
                else if (canonical == "device_ui" && a.optString("action").isNotBlank()) DevCall("device_ui", a)
                else null
            }
        }
    }

    /** 参数键名归一：模型常见别名统一到直连工具使用的字段；并自动展开 arguments/args 嵌套层。 */
    fun normalizeArgs(src: JSONObject): JSONObject {
        val out = JSONObject()
        // 先展开嵌套参数（模型偶尔把真实参数包在 arguments / args / params / input 里，值可能是 JSON 对象或 JSON 字符串）
        fun objOf(key: String): JSONObject? = when (val v = src.opt(key)) {
            is JSONObject -> v
            is String -> v.trim().takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
            else -> null
        }
        val nested = objOf("arguments") ?: objOf("args") ?: objOf("params") ?: objOf("parameters") ?: objOf("input")
        if (nested != null) {
            val it = nested.keys()
            while (it.hasNext()) { val k = it.next(); out.put(k, nested.opt(k)) }
        }
        val outer = src.keys()
        while (outer.hasNext()) {
            val k = outer.next()
            if (k in setOf("arguments", "args", "params", "parameters", "input")) continue
            if (!out.has(k) || out.optString(k).isBlank()) out.put(k, src.opt(k))
        }
        fun alias(target: String, vararg keys: String) {
            if (out.optString(target).isNotBlank()) return
            for (k in keys) {
                val v = out.optString(k).trim()
                if (v.isNotBlank()) { out.put(target, v); return }
            }
        }
        alias("contact", "to", "receiver", "recipient", "contact_name", "contactName", "name", "friend", "who", "user", "target", "to_name")
        alias("message", "content", "text", "msg", "body", "message_content", "messageContent")
        alias("app", "package", "pkg", "app_name", "appName", "application")
        alias("path", "file", "file_path", "filePath", "filename", "file_name", "apk", "target")
        alias("command", "cmd", "script", "shell")
        alias("query", "keyword", "pattern", "q")
        alias("old_string", "old", "oldText", "old_text", "find", "search")
        alias("new_string", "new", "newText", "new_text", "replace", "replacement")
        alias("content", "text", "code", "body")
        alias("text", "content", "value")
        // 序号选人：序号键统一为 index（1 起始）
        if (out.optInt("index", 0) <= 0) {
            val ord = out.optInt("ordinal", 0).takeIf { it > 0 } ?: out.optInt("number", 0).takeIf { it > 0 && out.has("ordinal") }
            if (ord != null && ord > 0) out.put("index", ord)
        }
        // 兼容 action 写成 op/type/operation
        if (out.optString("action").isBlank()) {
            val alt = out.optString("op").ifBlank { out.optString("operation") }.trim()
            if (alt.isNotBlank()) out.put("action", alt)
        }
        return out
    }
}
