package com.muyun.miao.core.dev

import android.content.Context
import com.muyun.miao.core.device.PhoneAgent
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.ShizukuSupport
import org.json.JSONObject
import java.io.File

/**
 * 内置开发沙盒的 AI 工具调用解析与执行器。
 * AI 在回复中输出 <<<DEV_CALL>>>{json}<<<END_DEV_CALL>>> 标记块，系统解析后在 Mychangwu 内执行，
 * 结果作为工具消息回填给模型继续开发（完全本地执行，不依赖外部服务）。
 */
data class DevCall(val tool: String, val args: JSONObject)

data class DevToolResult(
    val ok: Boolean,
    val tool: String,
    /** 中文动作名（写入文件 / 运行 / 读取文件 …）。 */
    val title: String,
    /** 一行摘要（路径 / 命令），展示在 dsh-Go 风格工具行。 */
    val detail: String,
    /** 结果详情（展开查看）。 */
    val output: String,
    /** 本次写入 / 交付的文件（相对 Mychangwu 路径）。 */
    val files: List<String> = emptyList(),
    /** 可直接预览运行的文件（HTML / 图片 / SVG 等）。 */
    val previewFile: String = "",
    /** 完整输出 / 报错日志（工具失败时供「报错日志详情」一键复制排查）。 */
    val log: String = "",
    /** v0.1.54：文件写入/删除本次新增的字数（折叠工具行仍展示变更量）。 */
    val addedChars: Int = 0,
    /** v0.1.54：文件写入/删除本次删减的字数。 */
    val removedChars: Int = 0,
)

object DevSandbox {
    const val START_MARKER = "<<<DEV_CALL>>>"
    const val END_MARKER = "<<<END_DEV_CALL>>>"

    // 兼容模型偶尔只写单/双尖括号的调用标签（如 <DEV_CALL>...</DEV_CALL>），避免调用内容直接漏进正文
    private val DEV_OPEN_REGEX = Regex("<{1,3}DEV_CALL>{1,3}")
    private val DEV_CLOSE_REGEX = Regex("<{1,3}END_DEV_CALL>{1,3}")
    private val MCP_OPEN_REGEX = Regex("<{1,3}MCP_CALL>{1,3}")
    private val MCP_CLOSE_REGEX = Regex("<{1,3}END_MCP_CALL>{1,3}")

    /** 内置沙盒工具白名单（同时写入系统提示；解析器/执行器只认这里的真实工具名）。 */
    val tools: List<Pair<String, String>> = listOf(
        "write_file" to "在沙盒中写入/创建文件（按类型自动分类到 Mychangwu，可带 project 项目名；同名覆盖）",
        "append_file" to "向已有文件追加内容（不存在则新建），适合大文件分段写入/从截断处续写",
        "read_file" to "读取沙盒中已有文件的内容（可选 offset 起始行 / limit 读取字符数，分段读取大文件）",
        "list_files" to "列出沙盒中已有产物文件（可带 category 过滤）",
        "make_dir" to "在沙盒中创建目录",
        "run" to "运行沙盒能力：command 执行 mkdir/ls/cat/echo/pwd 等基础命令，或 path 运行/预览已有 HTML 应用",
        "preview" to "标记一个 HTML/图片文件为可预览产物",
        "delete_file" to "删除沙盒中的文件",
        "browse" to "内置浏览器：action=open 在应用内浏览器打开网址/搜索；action=read 读取网页正文",
        "subagent" to "子代理：role（researcher/coder/reviewer/writer）+ task，独立完成后交回结果",
        "env_list" to "列出真实内置 Linux 开发环境（Alpine PRoot）与已安装的环境/工具记录（统一目录 MuyunData/环境，manifest.json + 工具清单.md）",
        "env_check" to "检测真实 Linux 沙箱环境：容器系统信息、是否挂载安卓目录（/sdcard 共享存储、/root/workspace 工作区、/root/env 工具目录）以及各目录文件读写测试结果；排查环境/权限/挂载问题时使用",
        "env_install" to "在真实 Alpine Linux 容器内安装内置环境（env=android 应用开发/quick 快速开发/reverse 逆向/compile 编译 APK）或下载/登记工具到统一目录并记录：name、url 或 path、env、note；已存在自动复用不重复下载",
        "env_call" to "直接在真实 Linux 容器内调用已安装环境/工具（无需重新下载/安装）：name（环境 key / 工具名/ID）+ command（可选命令，在容器内真实执行）",
        "env_remove" to "移除已安装环境标记或删除工具文件及记录，释放空间：name 或 id",
        "data_list" to "查看统一开发数据目录（MuyunData：环境/软件/数据/模型/配置）清单与占用",
        "app_send_message" to "打开应用并按联系人发送消息（原生无障碍自动化，无需 Root）：app（QQ/微信/包名，默认 QQ）、contact（联系人备注或昵称）、message（消息内容），可选 send=false 仅输入不发送",
        "device_ui" to "原生设备界面操作（无障碍）：action=screen/dump/texts/click(text)/long_press(text)/type(text)/tap(x,y)/swipe/scroll/back/home/recents/notifications/open(app)/wait(ms)/screenshot/apps/app_info/clear/send/send_message",
        "device_shell" to "以 Root 或 Shizuku 授权执行系统 shell 命令（command 参数）；未授权时返回明确授权引导",
    )

    /** 从模型回复中解析全部工具调用块（支持一次回复多个 DEV_CALL）；格式不合法跳过。 */
    fun parseCalls(content: String): List<DevCall> {
        val out = mutableListOf<DevCall>()
        var from = 0
        while (true) {
            val start = DEV_OPEN_REGEX.find(content, from) ?: break
            val after = start.range.last + 1
            val end = DEV_CLOSE_REGEX.find(content, after)
            val raw = (if (end != null) content.substring(after, end.range.first) else content.substring(after)).trim()
            parseCallJson(raw)?.let { out += it }
            if (end == null) break
            from = end.range.last + 1
        }
        out += parseDsmlCalls(content)
        return out
    }

    /** 去掉回复中的全部工具调用标记块（DEV_CALL / MCP_CALL / DSML invoke），保留其它正文；未闭合的调用块从标记处截断。 */
    fun stripCalls(content: String): String {
        var s = content
        while (true) {
            val start = DEV_OPEN_REGEX.find(s) ?: break
            val after = start.range.last + 1
            val end = DEV_CLOSE_REGEX.find(s, after)
            s = if (end != null) s.removeRange(start.range.first, end.range.last + 1) else s.substring(0, start.range.first)
        }
        while (true) {
            val start = MCP_OPEN_REGEX.find(s) ?: break
            val after = start.range.last + 1
            val end = MCP_CLOSE_REGEX.find(s, after)
            s = if (end != null) s.removeRange(start.range.first, end.range.last + 1) else s.substring(0, start.range.first)
        }
        if (s.contains("DSML", ignoreCase = true)) {
            val unclosed = findUnclosedDsml(s)
            if (unclosed >= 0) s = s.substring(0, unclosed)
            s = removeClosedDsmlInvokes(s)
            s = DSML_TAG.replace(s, "")
        }
        return s.trim()
    }

    /**
     * 流式输出期间隐藏工具调用标记块（DEV_CALL / MCP_CALL / DSML）：
     * 包含调用块只输出一半、或 DSML 标签正逐字吐出（如起始标签还没拼完）的半截文本，
     * 避免原始标签、JSON 与参数里的整份代码刷在气泡里。
     */
    private val CALL_MARKERS = arrayOf(
        START_MARKER, END_MARKER, MCP_START_MARKER, MCP_END_MARKER,
        "<DEV_CALL>", "<END_DEV_CALL>", "<MCP_CALL>", "<END_MCP_CALL>",
    )

    /** 末尾片段是否是某个调用标记的前缀，或正在逐字吐出的 DSML 标签片段。 */
    private fun isPotentialMarkerTail(tail: String): Boolean {
        if (tail.isEmpty()) return false
        val upper = tail.uppercase()
        for (m in CALL_MARKERS) if (m.startsWith(upper)) return true
        val lower = tail.lowercase()
        return lower.contains("dsml") ||
            PARTIAL_DSML_1.matches(tail) ||
            PARTIAL_DSML_2.containsMatchIn(lower) ||
            PARTIAL_DSML_3.containsMatchIn(lower)
    }

    fun stripStreamingCalls(content: String): String {
        // 快速路径：绝大多数流式正文不含完整标记/DSML/半截标记尾巴，直接返回避免多次全量扫描与复制
        if (content.isEmpty()) return content
        var hasMarker = false
        for (m in CALL_MARKERS) if (content.contains(m)) { hasMarker = true; break }
        val hasDsml = !hasMarker && content.contains("DSML", ignoreCase = true)
        var tailRisk = false
        if (!hasMarker && !hasDsml) {
            val lt = content.lastIndexOf('<')
            if (lt >= 0 && content.length - lt <= 96 && content.indexOf('>', lt) < 0) {
                tailRisk = isPotentialMarkerTail(content.substring(lt))
            }
            if (!tailRisk) return content.trimEnd()
        }
        var s = stripCalls(content)
        // 末尾可能是刚吐到一半的 DSML 起始标签（DSML 字样还没齐）
        s = trimPartialDsmlTail(s)
        val markers = CALL_MARKERS.toList()
        var changed = true
        while (changed) {
            changed = false
            for (m in markers) {
                for (len in minOf(m.length - 1, s.length) downTo 3) {
                    if (s.endsWith(m.substring(0, len))) {
                        s = s.dropLast(len).trimEnd()
                        changed = true
                        break
                    }
                }
                if (changed) break
            }
        }
        return s.trimEnd()
    }

    /** 是否存在被截断/无法解析的调用（DEV_CALL 不完整、DSML invoke 未闭合、标签半截），用于识别未执行调用并避免把半截代码当正文。 */
    fun hasUnfinishedCall(content: String): Boolean {
        val open = DEV_OPEN_REGEX.find(content)
        if (open != null) {
            val after = open.range.last + 1
            val end = DEV_CLOSE_REGEX.find(content, after)
            if (end == null) return true
            // 已闭合但 JSON 全解析失败，也按未完成处理，让模型重发
            return parseCalls(content.substring(open.range.first, end.range.last + 1)).isEmpty()
        }
        if (content.contains("DSML", ignoreCase = true) && findUnclosedDsml(content) >= 0) return true
        return trimPartialDsmlTail(content).length < content.trimEnd().length
    }

    // ---------------- DeepSeek DSML 工具调用（模型偶尔把工具标签直接作为正文输出） ----------------
    // 标签内带 DSML 记号与 invoke / parameter 子标签，标签名前后可能有竖线或空格。
    private val DSML_INVOKE_OPEN = Regex(
        "<[^<>]{0,48}?invoke\\s+name\\s*=\\s*[\"']([^\"']+)[\"'][^<>]{0,24}>",
        RegexOption.IGNORE_CASE,
    )
    private val DSML_INVOKE_CLOSE = Regex("</[^<>]{0,48}?invoke\\s*>", RegexOption.IGNORE_CASE)
    private val DSML_PARAM = Regex(
        "<[^<>]{0,48}?parameter\\s+name\\s*=\\s*[\"']([^\"']+)[\"'][^<>]*>(.*?)</[^<>]{0,48}?parameter\\s*>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val DSML_TAG = Regex("</?[^<>]{0,48}DSML[^<>]{0,48}>", RegexOption.IGNORE_CASE)
    private val DSML_ENTITY = Regex("&(lt|gt|amp|quot|apos|#39|#x27);", RegexOption.IGNORE_CASE)
    private val DSML_PARTIAL_TAIL = Regex("^<[A-Za-z0-9_=\\\\\"'\\s｜|/\\-\\.,\\[\\]{}:]*$")

    private fun parseDsmlCalls(content: String): List<DevCall> {
        if (!content.contains("DSML", ignoreCase = true)) return emptyList()
        val out = mutableListOf<DevCall>()
        var from = 0
        while (from < content.length) {
            val open = DSML_INVOKE_OPEN.find(content, from) ?: break
            if (!open.value.contains("DSML", ignoreCase = true)) {
                from = open.range.last + 1
                continue
            }
            val close = DSML_INVOKE_CLOSE.find(content, open.range.last + 1) ?: break
            val rawTool = open.groupValues[1].trim()
            if (rawTool.isNotBlank()) {
                val args = JSONObject()
                val body = content.substring(open.range.last + 1, close.range.first)
                DSML_PARAM.findAll(body).forEach { m ->
                    val key = m.groupValues[1].trim()
                    if (key.isNotBlank()) args.put(key, unescapeDsml(m.groupValues[2]))
                }
                val normalized = normalizeTool(rawTool)
                val resolved = if (isPlaceholderTool(normalized)) resolvePlaceholderCall(normalized, args, 0) else null
                out += resolved ?: DevCall(normalized, args)
            }
            from = close.range.last + 1
        }
        return out
    }

    /** DSML 参数值可能是 XML 转义文本（&lt;div&gt;）；还原后去掉首尾单个换行，保留代码缩进。 */
    private fun unescapeDsml(raw: String): String {
        val trimmed = raw.removePrefix("\r\n").removePrefix("\n").removeSuffix("\r\n").removeSuffix("\n")
        return DSML_ENTITY.replace(trimmed) { m ->
            when (m.groupValues[1].lowercase()) {
                "lt" -> "<"
                "gt" -> ">"
                "amp" -> "&"
                "quot" -> "\""
                "apos", "#39", "#x27" -> "'"
                else -> m.value
            }
        }
    }

    /** 移除成对的 DSML invoke 块（含参数里的整份代码），未闭合的留给 findUnclosedDsml 截断。 */
    private fun removeClosedDsmlInvokes(input: String): String {
        if (!input.contains("DSML", ignoreCase = true)) return input
        val out = StringBuilder()
        var cursor = 0
        var from = 0
        while (from < input.length) {
            val open = DSML_INVOKE_OPEN.find(input, from) ?: break
            if (!open.value.contains("DSML", ignoreCase = true)) {
                from = open.range.last + 1
                continue
            }
            val close = DSML_INVOKE_CLOSE.find(input, open.range.last + 1) ?: break
            out.append(input, cursor, open.range.first)
            cursor = close.range.last + 1
            from = cursor
        }
        out.append(input, cursor, input.length)
        return out.toString()
    }

    /** 返回第一个未闭合/半截 DSML 标记在原文中的起点；全部成对闭合则返回 -1。 */
    private fun findUnclosedDsml(input: String): Int {
        if (!input.contains("DSML", ignoreCase = true)) return -1
        var from = 0
        var last = 0
        while (from < input.length) {
            val open = DSML_INVOKE_OPEN.find(input, from) ?: break
            if (!open.value.contains("DSML", ignoreCase = true)) {
                from = open.range.last + 1
                continue
            }
            val before = dsmlMarkerInSegment(input, last, open.range.first)
            if (before >= 0) return before
            val close = DSML_INVOKE_CLOSE.find(input, open.range.last + 1)
            if (close == null) return open.range.first
            last = close.range.last + 1
            from = last
        }
        return dsmlMarkerInSegment(input, last, input.length)
    }

    /** 在一段区间内找残留的 DSML 标记（跳过形如完整标签的包装标签），返回原文下标或 -1。 */
    private fun dsmlMarkerInSegment(s: String, start: Int, end: Int): Int {
        if (start >= end) return -1
        var i = start
        while (i < end) {
            val idx = s.indexOf("DSML", i, ignoreCase = true)
            if (idx < 0 || idx >= end) return -1
            val lt = s.lastIndexOf('<', idx)
            val gtBefore = s.lastIndexOf('>', idx)
            if (lt in start..idx && lt > gtBefore) {
                val gt = s.indexOf('>', idx)
                if (gt in idx until end && gt - lt <= 96) {
                    // 完整的 DSML 包装/标签（如 function_calls 外壳），跳过
                    i = gt + 1
                    continue
                }
            }
            if (lt in start..idx && idx - lt <= 24) return lt
            i = idx + 4
        }
        return -1
    }

    /** 去掉末尾正在逐字输出、尚未形成完整标签的 DSML 起始片段，防止流式期间闪出原始标签。 */
    private fun trimPartialDsmlTail(s: String): String {
        val lt = s.lastIndexOf('<')
        if (lt < 0 || s.length - lt > 96) return s
        val tail = s.substring(lt)
        if (tail.contains('>')) return s
        val lower = tail.lowercase()
        val dsmlish = lower.contains("dsml") ||
            PARTIAL_DSML_1.matches(tail) ||
            PARTIAL_DSML_2.containsMatchIn(lower) ||
            PARTIAL_DSML_3.containsMatchIn(lower)
        if (!dsmlish) return s
        if (!DSML_PARTIAL_TAIL.matches(tail)) return s
        return s.substring(0, lt).trimEnd()
    }

    /** 修复模型常见非法 JSON：字符串内未转义的换行/制表符/控制字符，以及尾部多余逗号。 */
    private fun repairJson(raw: String): String {
        val sb = StringBuilder(raw.length + 32)
        var inString = false
        var escaped = false
        for (c in raw) {
            if (inString) {
                when {
                    escaped -> {
                        sb.append(c)
                        escaped = false
                    }
                    c == '\\' -> {
                        sb.append(c)
                        escaped = true
                    }
                    c == '"' -> {
                        sb.append(c)
                        inString = false
                    }
                    c == '\n' -> sb.append("\\n")
                    c == '\r' -> Unit
                    c == '\t' -> sb.append("\\t")
                    c.code < 0x20 -> sb.append("\\u%04x".format(c.code))
                    else -> sb.append(c)
                }
            } else {
                if (c == '"') inString = true
                sb.append(c)
            }
        }
        return sb.toString().replace(TRAILING_COMMA, "$1")
    }

    /**
     * 宽松字段提取：即使模型写出未转义引号/换行等非法 JSON，也尽量恢复出工具名与各字段
     * （尤其 write_file 的 content 取内容字段首引号到最后一个引号之间的全部文本）。
     */
    private fun parseFieldsLoose(raw: String): JSONObject? {
        val toolIdx = raw.indexOf("\"tool\"")
        val nameIdx = if (toolIdx < 0) raw.indexOf("\"name\"") else -1

        fun readStringField(key: String): String? {
            val idx = raw.indexOf("\"$key\"")
            if (idx < 0) return null
            val colon = raw.indexOf(':', idx + key.length + 2)
            if (colon < 0) return null
            var i = colon + 1
            while (i < raw.length && raw[i].isWhitespace()) i++
            if (i >= raw.length || raw[i] != '"') return null
            i++
            val sb = StringBuilder()
            var escaped = false
            while (i < raw.length) {
                val c = raw[i]
                if (escaped) {
                    when (c) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'u' -> {
                            if (i + 4 < raw.length) {
                                val code = raw.substring(i + 1, i + 5).toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    i += 4
                                } else sb.append("\\u")
                            }
                        }
                        else -> sb.append(c)
                    }
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    // 判断是否为字段结尾：下一个非空白字符是 , } ] 或结束；否则视为内容中的引号
                    var j = i + 1
                    while (j < raw.length && raw[j].isWhitespace()) j++
                    if (j >= raw.length || raw[j] == ',' || raw[j] == '}' || raw[j] == ']') {
                        i++
                        break
                    }
                    sb.append('"')
                } else {
                    sb.append(c)
                }
                i++
            }
            return sb.toString()
        }

        fun unescapeLoose(text: String): String {
            val sb = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    when (val n = text[i + 1]) {
                        'n' -> { sb.append('\n'); i += 2 }
                        'r' -> { sb.append('\r'); i += 2 }
                        't' -> { sb.append('\t'); i += 2 }
                        '"' -> { sb.append('"'); i += 2 }
                        '\\' -> { sb.append('\\'); i += 2 }
                        '/' -> { sb.append('/'); i += 2 }
                        'u' -> {
                            val hex = if (i + 5 < text.length) text.substring(i + 2, i + 6) else ""
                            val code = hex.toIntOrNull(16)
                            if (code != null) { sb.append(code.toChar()); i += 6 } else { sb.append(n); i += 2 }
                        }
                        else -> { sb.append(n); i += 2 }
                    }
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }

        val toolRaw = readStringField(if (toolIdx >= 0) "tool" else "name").orEmpty()
        val obj = JSONObject()
        obj.put("tool", normalizeTool(toolRaw))
        // content 特殊处理：首引号到最后一个引号，容纳内部未转义引号（HTML/CSS 常见）
        val contentKey = raw.indexOf("\"content\"")
        if (contentKey >= 0) {
            val colon = raw.indexOf(':', contentKey + 9)
            if (colon > 0) {
                var startQ = colon + 1
                while (startQ < raw.length && raw[startQ].isWhitespace()) startQ++
                if (startQ < raw.length && raw[startQ] == '"') {
                    val endQ = raw.lastIndexOf('"')
                    if (endQ > startQ) {
                        obj.put("content", unescapeLoose(raw.substring(startQ + 1, endQ)))
                    }
                }
            }
        }
        listOf(
            "path", "file", "file_path", "filePath", "filename", "target", "project", "command", "cmd",
            "category", "role", "task", "prompt", "url", "action", "query", "env", "environment",
            "note", "args", "arg", "id", "name", "text", "code", "tool_name", "append", "mode",
        ).forEach { key ->
            if (key == "name" && toolIdx >= 0) {
                readStringField("name")?.takeIf { it.isNotBlank() }?.let { obj.put(key, it) }
                return@forEach
            }
            if (key == "file" && obj.has("path")) return@forEach
            readStringField(key)?.let { v ->
                if (!obj.has(key) || key == "path") obj.put(key, v)
            }
        }
        // 分页/读取参数（模型常写成未加引号的数字，宽松解析时也必须保留，避免 offset/limit 丢失导致重复从第 1 行读）
        fun readScalarField(key: String): String? {
            if (obj.has(key)) return null
            val idx = raw.indexOf("\"$key\"")
            if (idx < 0) return null
            val colon = raw.indexOf(':', idx + key.length + 2)
            if (colon < 0) return null
            var i = colon + 1
            while (i < raw.length && raw[i].isWhitespace()) i++
            if (i >= raw.length) return null
            if (raw[i] == '"') return readStringField(key)
            var j = i
            while (j < raw.length && raw[j] != ',' && raw[j] != '}' && raw[j] != ']' && !raw[j].isWhitespace()) j++
            return raw.substring(i, j).trim().takeIf { it.isNotEmpty() }
        }
        listOf("offset", "start_line", "start", "limit", "max_chars", "maxChars", "max_lines", "end_line").forEach { key ->
            readScalarField(key)?.let { obj.put(key, it) }
        }
        // 若通过 name 识别为工具，name 字段可能是工具名本身；保留 path/file 等即可
        return obj
    }

    private val TRAILING_COMMA = Regex(",\\s*([}\\]])")
    private val PARTIAL_DSML_1 = Regex("^<[｜|\\s]*$")
    private val PARTIAL_DSML_2 = Regex("^<[｜|\\s]*d[｜|\\s]*s?")
    private val PARTIAL_DSML_3 = Regex("^<[｜|\\s]*(dsml)?[｜|\\s]*inv")
    private val CONTENT_OMIT_MARKER = Regex("(?m)(//|#|<!--|/\\*)\\s*(?:\\.\\.\\.|…|省略|其余|略|TODO[:：]?\\s*补全|此处省略)")

    /** ≤ 此字节数的文件 read_file 一次返回从 offset 起的完整剩余内容，避免小文件被误截断。 */
    private const val SMALL_FILE_FULL_READ_BYTES = 24 * 1024L

    private const val MCP_START_MARKER = "<<<MCP_CALL>>>"
    private const val MCP_END_MARKER = "<<<END_MCP_CALL>>>"

    /** 模型偶发幻觉出的占位工具名（外层调用标识当成了工具名）。 */
    private val PLACEHOLDER_TOOL_NAMES = setOf(
        "dev_call", "dev_call_placeholder", "devcall", "dev_tool", "tool_call", "tool", "call_tool",
        "function_call", "function", "invoke", "call", "device_call",
    )

    private val KNOWN_TOOL_NAMES: Set<String> by lazy { tools.map { it.first }.toSet() }

    private fun isPlaceholderTool(name: String): Boolean {
        val n = name.trim().lowercase()
        if (n.isBlank()) return false
        return n in PLACEHOLDER_TOOL_NAMES || n.startsWith("dev_call") || n.startsWith("devcall") ||
            n.contains("placeholder") || n.startsWith("tool_call") || n.startsWith("function_call") ||
            n == "call_tool" || n == "calltool"
    }

    private fun normalizeTool(raw: String): String = ToolRegistry.canonical(raw)

    private fun firstString(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = obj.optString(k).trim()
            if (v.isNotBlank()) return v
        }
        return ""
    }

    /** 取原始文本字段（保留首尾换行/空白，用于 content 等代码正文）。 */
    private fun firstStringRaw(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (obj.has(k) && !obj.isNull(k)) {
                val v = obj.optString(k)
                if (v.isNotEmpty()) return v
            }
        }
        return ""
    }

    /** 从字段推断真实工具（占位工具名 + 参数里已是 write_file 字段时自动纠正）。 */
    private fun inferToolFromArgs(obj: JSONObject): String? {
        val hasContent = obj.has("content") || obj.has("text") || obj.has("code") || obj.has("body")
        val path = firstString(obj, "path", "file", "file_path", "filePath", "filename", "file_name", "target")
        val cmd = firstString(obj, "command", "cmd", "shell")
        val append = obj.optBoolean("append", false) ||
            obj.optString("mode").equals("append", true) ||
            obj.optString("action").equals("append", true)
        val task = firstString(obj, "task", "prompt", "instruction")
        val url = firstString(obj, "url", "uri", "href")
        val query = firstString(obj, "query", "q", "keyword")
        val category = firstString(obj, "category", "dir")
        return when {
            hasContent && path.isNotBlank() -> if (append) "append_file" else "write_file"
            cmd.isNotBlank() -> "run"
            task.isNotBlank() -> "subagent"
            url.isNotBlank() || query.isNotBlank() -> "browse"
            path.isNotBlank() -> "read_file"
            category.isNotBlank() -> "list_files"
            else -> null
        }
    }

    /** 占位工具名纠偏：从同层真实工具字段 / 嵌套 arguments 参数 / 参数推断出真实调用。 */
    private fun resolvePlaceholderCall(rawTool: String, obj: JSONObject, depth: Int): DevCall? {
        if (depth > 2) return null
        // 1) 同层携带真实工具名：{"tool":"dev_call_placeholder","name":"write_file",...}
        listOf("name", "tool_name", "toolName", "function", "method").forEach { key ->
            val alt = normalizeTool(obj.optString(key))
            if (alt.isNotBlank() && !isPlaceholderTool(alt) && alt in KNOWN_TOOL_NAMES) {
                return DevCall(alt, obj)
            }
        }
        // 2) 嵌套 arguments/args/params 里的完整调用或参数
        val nestedKeys = listOf("arguments", "args", "params", "parameters", "payload", "input", "data")
        for (key in nestedKeys) {
            val nestedRaw = when (val v = obj.opt(key)) {
                is JSONObject -> v.toString()
                is String -> v.takeIf { it.contains('{') && it.contains('}') }
                else -> null
            } ?: continue
            val nested = parseCallJson(nestedRaw, depth + 1)
            if (nested != null && !isPlaceholderTool(nested.tool)) {
                val merged = JSONObject(nested.args.toString())
                // 外层 project/path 等补充进内层（内层优先）
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    if (k !in nestedKeys && k != "tool" && k != "name" && !merged.has(k)) merged.put(k, obj.opt(k))
                }
                return DevCall(normalizeTool(nested.tool), merged)
            }
            // 嵌套 JSON 里只有参数没有工具名：合并外层后按字段推断
            val nestedObj = runCatching { JSONObject(nestedRaw) }.getOrNull()
            if (nestedObj != null) {
                val mergedArgs = JSONObject(nestedObj.toString())
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    if (k !in nestedKeys && k != "tool" && k != "name" && !mergedArgs.has(k)) mergedArgs.put(k, obj.opt(k))
                }
                inferToolFromArgs(mergedArgs)?.let { return DevCall(it, mergedArgs) }
            }
        }
        // 3) 直接按当前层参数推断
        val inferred = inferToolFromArgs(obj) ?: return null
        return DevCall(inferred, obj)
    }

    private fun parseCallJson(raw: String, depth: Int = 0): DevCall? {
        val cleaned = raw
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        val candidate = if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleaned.substring(firstBrace, lastBrace + 1)
        } else cleaned
        val obj = runCatching { JSONObject(candidate) }.getOrNull()
            ?: runCatching { JSONObject(repairJson(candidate)) }.getOrNull()
            ?: parseFieldsLoose(candidate)
            ?: return null
        val rawTool = obj.optString("tool").ifBlank { obj.optString("name") }.trim()
        val normalized = if (rawTool.isBlank()) "" else normalizeTool(rawTool)
        if (rawTool.isBlank() || isPlaceholderTool(normalized)) {
            if (isPlaceholderTool(normalized)) {
                resolvePlaceholderCall(normalized, obj, depth)?.let { return it }
            } else {
                inferToolFromArgs(obj)?.let { return DevCall(it, obj) }
            }
            if (rawTool.isBlank()) return null
        }
        // 未知工具名也先按参数推断一次（例如 tool 写错成 dev_call_x / 拼写错误但参数完整）
        if (!isPlaceholderTool(normalized) && normalized !in KNOWN_TOOL_NAMES) {
            inferToolFromArgs(obj)?.let { inferred ->
                if (normalized.startsWith("dev") || normalized.contains("call") || normalized.contains("placeholder") || normalized.contains("tool")) {
                    return DevCall(inferred, obj)
                }
            }
        }
        return DevCall(normalized, obj)
    }

    private fun titleOf(tool: String): String = ToolRegistry.titleOf(tool)

    /**
     * 解析已有文件（v0.1.40）：优先按与写入一致的规范化路径（分类/项目/相对路径）查找；
     * 兼容模型直接给出分类路径、项目内相对路径或旧路径的情况，保证「写完再读」一定对得上。
     */
    private fun resolveExisting(root: File, rawPath: String, project: String): File? {
        val raw = rawPath.trim()
        if (raw.isBlank()) return null
        DevWorkspace.resolveTarget(root, raw, project)?.takeIf { it.exists() }?.let { return it }
        if (project.isNotBlank()) {
            DevWorkspace.resolveTarget(root, raw, "")?.takeIf { it.exists() }?.let { return it }
        }
        return findExisting(root, raw)?.takeIf { it.exists() }
    }

    /** 解析工作区内的已有文件（允许「分类/子目录/文件名」相对路径）。 */
    private fun findExisting(root: File, rawPath: String): File? {
        val raw = rawPath.trim().replace('\\', '/').trimStart('/').removePrefix("${DevWorkspace.ROOT_NAME}/")
        if (raw.isBlank() || raw.split('/').any { it == ".." || it == "." }) return null
        val direct = File(root, raw)
        val canonical = runCatching { direct.canonicalFile }.getOrNull() ?: return null
        val rootPath = runCatching { root.canonicalFile.path }.getOrNull() ?: return null
        if (!canonical.path.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)) return null
        return canonical.takeIf { it.exists() }
    }

    /** 终端用：执行一条沙盒基础命令并返回结果（mkdir/ls/cat/echo/pwd/rm 等）。 */
    fun runCommand(root: File, command: String): DevToolResult =
        execute(root, DevCall("run", JSONObject().put("command", command)))

    /** 在沙盒工作区内执行一次工具调用。所有读写都限制在 root 内；env_* 需要 context 调用内置 Linux 环境。 */
    fun execute(root: File, call: DevCall, context: Context? = null): DevToolResult {
        val args = call.args
        val tool = normalizeTool(call.tool)
        val title = titleOf(tool)
        val rawPath = firstString(args, "path", "file", "file_path", "filePath", "filename", "file_name", "target")
        val project = args.optString("project").trim()
        return when (tool) {
            "write_file", "create_file", "append_file" -> {
                val content = firstStringRaw(args, "content", "text", "code", "body")
                if (rawPath.isBlank()) {
                    return DevToolResult(false, tool, title, "（缺少 path）", "write_file/append_file 需要 path 与 content 参数")
                }
                if (!listOf("content", "text", "code", "body").any { args.has(it) }) {
                    return DevToolResult(false, tool, title, rawPath, "write_file/append_file 缺少 content 内容字段")
                }
                val append = tool == "append_file" ||
                    args.optBoolean("append", false) ||
                    args.optString("mode").equals("append", true) ||
                    args.optString("action").equals("append", true) ||
                    args.optString("append").equals("true", true)
                // 只解析一次安全目标路径；行数由本次写入内容直接统计，不再回读整份文件
                val target = DevWorkspace.resolveTarget(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "路径不合法或超出工作区：$rawPath")
                val existedBefore = target.exists()
                // v0.1.54：写入前读取原内容（≤2MB）用于统计本次新增/删减字数，折叠工具行也能看到变更量
                val oldText = if (existedBefore) runCatching {
                    if (target.length() <= 2_000_000L) target.readText() else null
                }.getOrNull() else null
                if (!DevWorkspace.writeResolved(target, content, append)) {
                    return DevToolResult(false, tool, title, rawPath, "写入失败（磁盘空间或权限不足）：$rawPath")
                }
                val rel = DevWorkspace.relPathOf(root, target)
                val cat = DevCategories.firstOrNull { rel.startsWith(it.dir + "/") }?.label ?: "其他"
                val action = if (append) {
                    if (existedBefore) "已追加 $rel" else "已新建并写入 $rel"
                } else {
                    "已写入 $rel"
                }
                val warn = contentWarnings(target.name, content)
                val lineCount = if (content.isEmpty()) 0 else content.count { it == '\n' } + if (content.endsWith('\n')) 0 else 1
                val (addedChars, removedChars) = when {
                    append -> content.length to 0
                    oldText != null -> DiffStats.between(oldText, content)
                    else -> content.length to 0
                }
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = rel,
                    output = "$action\n变更：新增 $addedChars 字 · 删减 $removedChars 字\n分类：$cat · 大小：${DevWorkspace.sizeLabel(target.length())} · 本次 ${content.length} 字符 · 共 $lineCount 行\n位置：${target.absolutePath}$warn",
                    files = listOf(rel),
                    previewFile = rel.takeIf {
                        DevWorkspace.previewKind(target.name) in setOf("web", "image", "svg", "java", "codeui")
                    }.orEmpty(),
                    addedChars = addedChars,
                    removedChars = removedChars,
                )
            }
            "read_file" -> {
                val file = resolveExisting(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val rel = DevWorkspace.relPathOf(root, file)
                val startLine = args.optInt("offset", args.optInt("start_line", args.optInt("start", 1))).let { if (it <= 0) 1 else it }
                // 小文件（≤ 24KB）直接从 offset 返回剩余全文，不受模型误传的小 limit 影响，避免无故「内容已截断」；
                // 大文件按 limit 分段（下限 2000 / 上限 60000，缺省 12000 字符），并提示下一段 offset。
                val smallFile = runCatching { file.length() <= SMALL_FILE_FULL_READ_BYTES }.getOrDefault(false)
                val requestedLimit = args.optInt("limit", args.optInt("max_chars", args.optInt("maxChars", 12_000))).let {
                    if (it <= 0) 12_000 else it
                }
                val limit: Long = if (smallFile) Long.MAX_VALUE else requestedLimit.coerceIn(2_000, 60_000).toLong()
                // 单遍流式读取：只收集窗口行并同时统计总行数/总字符数
                val sb = StringBuilder(if (smallFile) 4096 else minOf(limit + 128L, 8192L).toInt())
                var totalLines = 0
                var totalChars = 0L
                var endLine = 0
                var cutMidLine = false
                var exceeded = false
                runCatching {
                    file.bufferedReader(Charsets.UTF_8).use { br ->
                        var cur = br.readLine()
                        while (cur != null) {
                            val next = br.readLine()
                            totalLines++
                            val lineLen = cur.length + if (next != null) 1 else 0
                            totalChars += lineLen
                            if (!exceeded && totalLines >= startLine) {
                                val lineText = if (next != null) "$cur\n" else cur
                                if (sb.isNotEmpty() && sb.length.toLong() + lineText.length > limit) {
                                    exceeded = true
                                } else if (sb.isEmpty() && lineText.length.toLong() > limit) {
                                    sb.append(lineText, 0, minOf(limit, lineText.length.toLong()).toInt())
                                    endLine = totalLines
                                    cutMidLine = lineText.length.toLong() > limit
                                    exceeded = true
                                } else {
                                    sb.append(lineText)
                                    endLine = totalLines
                                }
                            }
                            cur = next
                        }
                    }
                }
                val text = sb.toString()
                val remainingLines = (totalLines - endLine).coerceAtLeast(0)
                val truncated = endLine > 0 && !smallFile && (cutMidLine || endLine < totalLines || exceeded)
                val shownStart = if (totalLines == 0) 0 else startLine.coerceAtMost(totalLines)
                val shownEnd = if (endLine > 0) endLine else shownStart
                val header = "文件 $rel · 共 $totalLines 行 / $totalChars 字符 · 显示第 $shownStart-$shownEnd 行\n"
                val bodyText = when {
                    totalLines == 0 -> "（空文件）"
                    endLine == 0 -> "（offset=$startLine 超出文件总行数 $totalLines，未读取到内容）"
                    else -> text.ifBlank { "（空文件）" }
                }
                val footer = if (truncated) {
                    "\n…（内容已截断：第 $shownEnd 行之后还有 $remainingLines 行；请继续调用 read_file 并传 offset=${shownEnd + 1} 读取剩余内容，不要用 append_file 改写已有文件）"
                } else if (!smallFile && cutMidLine) {
                    "\n…（本行过长已按 $limit 字符截断；可用 read_file 传 offset=${shownEnd + 1} 继续读取）"
                } else ""
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = rel,
                    output = header + bodyText + footer,
                    files = emptyList(),
                )
            }
            "list_files" -> {
                val filterLabel = args.optString("category").trim()
                val catKey = when {
                    filterLabel.isBlank() -> null
                    else -> DevCategories.firstOrNull { it.key == filterLabel || it.label == filterLabel || it.dir == filterLabel }?.key
                        ?: when (filterLabel.lowercase()) {
                            "app", "apps" -> "app"
                            "code" -> "code"
                            "doc", "docs" -> "doc"
                            "image", "images" -> "image"
                            "data" -> "data"
                            else -> null
                        }
                }
                val files = DevWorkspace.listFiles(root, catKey).take(80)
                val out = if (files.isEmpty()) {
                    "工作区为空（根目录：${root.absolutePath}）"
                } else {
                    files.joinToString("\n") { f ->
                        "${f.relPath} · ${DevWorkspace.sizeLabel(f.size)} · ${DevWorkspace.timeLabel(f.lastModified)}"
                    }
                }
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = if (filterLabel.isBlank()) root.absolutePath else filterLabel,
                    output = out,
                )
            }
            "make_dir" -> {
                if (rawPath.isBlank()) return DevToolResult(false, tool, title, "（缺少 path）", "make_dir 需要 path 参数")
                val dir = DevWorkspace.mkdir(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "目录路径不合法：$rawPath")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, rel, "已创建目录 $rel\n位置：${dir.absolutePath}")
            }
            "preview" -> {
                val file = resolveExisting(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val rel = DevWorkspace.relPathOf(root, file)
                val kind = DevWorkspace.previewKind(file.name)
                if (kind == "binary") {
                    return DevToolResult(false, tool, title, rel, "该文件类型不支持直接预览：$rel")
                }
                DevToolResult(true, tool, title, rel, "已准备预览 $rel（${DevWorkspace.sizeLabel(file.length())}）", files = listOf(rel), previewFile = rel)
            }
            "delete_file" -> {
                val file = resolveExisting(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val rel = DevWorkspace.relPathOf(root, file)
                val removedChars = runCatching { file.length().coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }.getOrDefault(0)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(
                    ok, tool, title, rel,
                    if (ok) "已删除 $rel\n变更：删减 $removedChars 字" else "删除失败：$rel",
                    removedChars = if (ok) removedChars else 0,
                )
            }
            "run" -> runInSandbox(root, tool, title, rawPath, project, args)
            "data_list" -> {
                val dataRoot = if (context != null) DataWorkspace.resolveRoot(context).first else DataWorkspace.rootNear(root)
                val entries = DataWorkspace.listItems(dataRoot)
                val out = buildString {
                    appendLine("统一开发数据根：${dataRoot.absolutePath}（Mychangwu 仅存放开发产物）")
                    appendLine("数据清单：${java.io.File(dataRoot, DataWorkspace.INDEX_NAME).absolutePath}")
                    entries.forEach { e ->
                        appendLine("- ${e.name} [${e.kind}] ${e.relPath} · ${DevWorkspace.sizeLabel(e.sizeBytes)} · ${if (e.builtin) "内置" else "自定义"}")
                    }
                }.trim()
                DevToolResult(true, tool, title, dataRoot.absolutePath, out)
            }
            "env_list" -> {
                val installed = DevEnvironment.refreshSizes(context, root)
                val sb = StringBuilder()
                if (context != null) {
                    sb.appendLine("真实 Linux 基础环境：${if (LinuxEnv.isInstalled(context)) "已就绪（Alpine Linux 3.21 / PRoot，rootfs=${LinuxEnv.rootfsDir(context).absolutePath}）" else "未初始化（首次 env_install 会自动从 APK 内置资产释放，无需联网）"}")
                    sb.appendLine("沙箱挂载：${LinuxEnv.mountSummary(root)}（读写自检请调用 env_check）")
                }
                sb.appendLine("统一目录：${DevEnvironment.envRoot(root).absolutePath}（记录：${DevEnvironment.MANIFEST_NAME} / ${DevEnvironment.INDEX_NAME}）")
                sb.appendLine("内置环境（在真实 Alpine Linux 容器内安装；未安装可直接 env_install env=<key>）：")
                DevEnvironment.builtinEnvs.forEach { env ->
                    val ready = context != null && DevEnvironment.isBuiltinReady(context, env.key)
                    sb.appendLine("- ${env.key}｜${env.name}｜${env.subtitle}｜${if (ready) "已安装（可直接 env_call name=${env.key}）" else "未安装"}｜${env.approxSize}")
                }
                sb.appendLine("已安装/登记记录（共 ${installed.size} 项）：")
                if (installed.isEmpty()) {
                    sb.appendLine("（暂无，可先用 env_install 安装内置环境）")
                } else {
                    installed.forEach { r ->
                        sb.appendLine("- ${r.id}｜${r.name}｜${r.kindLabel}｜envKey=${r.envKey}｜入口=${r.entry}｜来源=${r.source}｜${DevWorkspace.sizeLabel(r.sizeBytes)}")
                    }
                }
                DevToolResult(
                    ok = true, tool = tool, title = title,
                    detail = "已记录 ${installed.size} 项 · Linux ${if (context != null && LinuxEnv.isInstalled(context)) "就绪" else "未初始化"}",
                    output = sb.toString().trimEnd(),
                )
            }
            "env_check" -> {
                if (context == null) {
                    DevToolResult(false, tool, title, "沙箱环境检测", "当前环境无法检测 Linux 沙箱（缺少 context）")
                } else {
                    val r = LinuxEnv.checkSandbox(context, root)
                    DevToolResult(
                        ok = r.ok, tool = tool, title = title,
                        detail = "安卓目录挂载与文件读写检测",
                        output = r.output,
                        log = r.output,
                    )
                }
            }
            "env_install" -> {
                val rawEnv = args.optString("env").ifBlank { args.optString("environment") }
                    .ifBlank { args.optString("envKey") }.ifBlank { args.optString("target") }.trim()
                val toolName = args.optString("name").ifBlank { args.optString("tool_name") }.ifBlank { args.optString("toolName") }.trim()
                val url = args.optString("url").trim()
                val path = args.optString("path").ifBlank { args.optString("file") }.trim()
                val note = args.optString("note").trim()
                // 兼容 {"tool":"env_install","name":"android"} 写法：name 恰好是内置环境 key 时按 env 安装
                val envKey = rawEnv.ifBlank {
                    if (url.isBlank() && path.isBlank() && DevEnvironment.builtinEnvs.any { it.key.equals(toolName, true) }) toolName else ""
                }
                val downloadName = if (url.isNotBlank() || path.isNotBlank()) toolName else ""
                val result = when {
                    downloadName.isNotBlank() && url.isNotBlank() ->
                        DevEnvironment.installFromUrl(context, root, downloadName, url, envKey.ifBlank { "custom" }, note)
                    downloadName.isNotBlank() && path.isNotBlank() ->
                        DevEnvironment.registerLocal(context, root, downloadName, path, envKey.ifBlank { "custom" }, note)
                    path.isNotBlank() ->
                        DevEnvironment.registerLocal(context, root, envKey.ifBlank { "custom" }, path, envKey.ifBlank { "custom" }, note)
                    envKey.isNotBlank() -> {
                        if (context == null) {
                            EnvOpResult(false, "当前环境无法调用内置 Linux 容器（缺少 context）")
                        } else {
                            val keys = if (envKey == "all") DevEnvironment.builtinEnvs.map { it.key } else listOf(envKey)
                            var okAll = true
                            val msgs = mutableListOf<String>()
                            val logs = mutableListOf<String>()
                            var lastRecord: EnvRecord? = null
                            keys.forEach { k ->
                                val r = DevEnvironment.installBuiltin(context, root, k)
                                if (!r.ok) okAll = false
                                msgs += r.message
                                logs += r.log.ifBlank { r.message }
                                lastRecord = r.record ?: lastRecord
                            }
                            EnvOpResult(okAll, msgs.joinToString("\n"), lastRecord, log = logs.joinToString("\n\n"))
                        }
                    }
                    else -> EnvOpResult(
                        false,
                        "env_install 参数不足：安装内置环境用 env=android/quick/reverse/compile/all；下载工具用 name + url；登记已有文件用 name + path。",
                    )
                }
                DevToolResult(
                    ok = result.ok, tool = tool, title = title,
                    detail = listOf(toolName, envKey, url, path).firstOrNull { it.isNotBlank() }.orEmpty(),
                    output = result.message,
                    previewFile = "",
                    log = result.log,
                )
            }
            "env_call" -> {
                val target = firstString(args, "name", "tool", "tool_name", "env", "environment", "id")
                val command = firstString(args, "command", "cmd", "args", "arg", "script")
                if (context == null) {
                    DevToolResult(false, tool, title, target, "当前环境无法调用内置 Linux 容器（缺少 context）")
                } else {
                    val result = DevEnvironment.call(context, root, target, command)
                    DevToolResult(
                        ok = result.ok, tool = tool, title = title,
                        detail = result.record?.let { "${it.name}（${it.entry}）" } ?: target,
                        output = result.message,
                    )
                }
            }
            // v0.1.53：全新原生设备工具（无障碍自动化，无需 Root / Shizuku）
            "app_send_message" -> {
                val ctx = context ?: return DevToolResult(false, tool, title, "", "app_send_message 需要 Android Context")
                val res = PhoneAgent.sendMessage(
                    context = ctx,
                    appQuery = args.optString("app").ifBlank { args.optString("package") }.ifBlank { "QQ" },
                    contact = args.optString("contact").ifBlank { args.optString("to") }
                        .ifBlank { args.optString("receiver") }.ifBlank { args.optString("name") }
                        .ifBlank { args.optString("target") },
                    message = args.optString("message").ifBlank { args.optString("content") }
                        .ifBlank { args.optString("text") }.ifBlank { args.optString("msg") },
                    autoSend = args.optBoolean("send", args.optBoolean("autoSend", true)),
                )
                DevToolResult(res.ok, tool, res.title, res.detail, res.output)
            }
            "device_ui" -> {
                val ctx = context ?: return DevToolResult(false, tool, title, "", "device_ui 需要 Android Context")
                val res = PhoneAgent.deviceUi(ctx, args)
                DevToolResult(res.ok, tool, res.title, res.detail, res.output)
            }
            // v0.1.54：系统命令直连工具（替代旧内置 MCP 的 shell_exec；需 Root 或 Shizuku 授权）
            "device_shell" -> {
                val command = args.optString("command").ifBlank { args.optString("cmd") }
                    .ifBlank { args.optString("script") }.trim()
                if (command.isBlank()) {
                    return DevToolResult(false, tool, title, "", "device_shell 需要 command 参数（要执行的 shell 命令）")
                }
                val preferRoot = !args.optString("mode").equals("shizuku", true) && PhoneControl.hasRoot()
                val result = when {
                    preferRoot -> PhoneControl.runRootShell(command, 25_000L)
                    ShizukuSupport.hasPermission() -> ShizukuSupport.runShell(command, 25_000L)
                    else -> null
                }
                if (result == null) {
                    val reason = if (PhoneControl.hasRoot()) {
                        "Shizuku 未授权（Root 可用但执行失败）"
                    } else {
                        "未获得 Root 或 Shizuku 授权"
                    }
                    DevToolResult(
                        false, tool, title, command.replace("\n", " ").take(60),
                        "$reason：device_shell 需要 Root（su 已授权）或 Shizuku 授权。请到「设置 → 设备控制与权限」完成授权后重试；容器内命令请改用 env_call。",
                    )
                } else {
                    val clipped = if (result.output.length <= 6000) result.output else
                        result.output.take(1500) + "\n…（中间省略）…\n" + result.output.takeLast(4000)
                    DevToolResult(
                        ok = result.ok, tool = tool, title = title,
                        detail = command.replace("\n", " ").take(80),
                        output = if (clipped.isBlank()) "（无输出）" else clipped,
                        log = result.output,
                    )
                }
            }
            "env_remove" -> {
                val target = args.optString("name").ifBlank { args.optString("id") }.ifBlank { args.optString("env") }.trim()
                val result = DevEnvironment.remove(context, root, target)
                DevToolResult(
                    ok = result.ok, tool = tool, title = title,
                    detail = target,
                    output = result.message,
                )
            }
            else -> {
                val msg = if (isPlaceholderTool(call.tool)) {
                    "工具名无效：不存在占位工具「${call.tool}」，本次调用未执行。请直接用规范真实工具名重新调用同一操作（write_file / append_file / read_file / list_files / make_dir / run / preview / delete_file / env_call 等）。"
                } else {
                    ToolRegistry.unknownMessage(call.tool)
                }
                DevToolResult(false, tool, title, call.tool, msg)
            }
        }
    }

    /**
     * v0.1.54：文本变更统计（按行 LCS 统计新增/删减的字符数，超大数据自动降级为公共前后缀估算）。
     * 用于写文件/覆盖/追加后展示「+N 字 / -N 字」，AI 输出折叠时仍能一眼看到改动规模。
     */
    private object DiffStats {
        fun between(oldText: String, newText: String): Pair<Int, Int> {
            if (oldText == newText) return 0 to 0
            val oldLines = oldText.split('\n')
            val newLines = newText.split('\n')
            val n = oldLines.size
            val m = newLines.size
            if (n.toLong() * m.toLong() > 4_000_000L || n > 4000 || m > 4000) {
                return prefixSuffix(oldText, newText)
            }
            // LCS 表（(n+1)*(m+1) Int），回溯统计新增行/删减行的字符数
            val dp = Array(n + 1) { IntArray(m + 1) }
            for (i in n - 1 downTo 0) {
                for (j in m - 1 downTo 0) {
                    dp[i][j] = if (oldLines[i] == newLines[j]) dp[i + 1][j + 1] + 1
                    else maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
            var i = 0
            var j = 0
            var added = 0
            var removed = 0
            while (i < n && j < m) {
                when {
                    oldLines[i] == newLines[j] -> { i++; j++ }
                    dp[i + 1][j] >= dp[i][j + 1] -> { removed += oldLines[i].length; i++ }
                    else -> { added += newLines[j].length; j++ }
                }
            }
            while (i < n) { removed += oldLines[i].length; i++ }
            while (j < m) { added += newLines[j].length; j++ }
            return added to removed
        }

        private fun prefixSuffix(oldText: String, newText: String): Pair<Int, Int> {
            val maxCommon = minOf(oldText.length, newText.length)
            var prefix = 0
            while (prefix < maxCommon && oldText[prefix] == newText[prefix]) prefix++
            var suffix = 0
            while (suffix < maxCommon - prefix &&
                oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
            ) suffix++
            return (newText.length - prefix - suffix).coerceAtLeast(0) to
                (oldText.length - prefix - suffix).coerceAtLeast(0)
        }
    }

    /** 写入内容完整性校验（v0.1.43）：识别未闭合括号/省略占位/截断尾巴，返回校验警告。 */
    private fun contentWarnings(name: String, content: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        val trimmed = content.trimEnd()
        val warnings = mutableListOf<String>()
        if (trimmed.endsWith("...") || trimmed.endsWith("…") || trimmed.endsWith("//...") || trimmed.endsWith("/* ...")) {
            warnings += "内容末尾含省略标记"
        }
        if (CONTENT_OMIT_MARKER.containsMatchIn(content)) {
            warnings += "含省略/待补全占位"
        }
        if (ext in setOf("java", "kt", "kts", "json", "gradle", "groovy", "js", "ts", "jsx", "tsx", "css", "scss", "c", "cpp", "h", "hpp", "go", "rs", "swift", "dart", "vue", "svelte")) {
            var open = 0; var close = 0; var parOpen = 0; var parClose = 0
            for (c in content) {
                when (c) {
                    '{' -> open++
                    '}' -> close++
                    '(' -> parOpen++
                    ')' -> parClose++
                }
            }
            if (open > close + 1) warnings += "大括号未闭合（{ 比 } 多 ${open - close} 个）"
            if (parOpen > parClose + 2) warnings += "小括号未闭合（( 比 ) 多 ${parOpen - parClose} 个）"
        }
        if (ext in setOf("html", "htm") && trimmed.length > 40 && !trimmed.endsWith(">")) {
            warnings += "HTML 末尾不是闭合标签"
        }
        if (warnings.isEmpty()) return ""
        return "\n内容校验：⚠ ${warnings.joinToString("；")} —— 文件可能未写完或被截断，请立即用 append_file 追加剩余完整内容（或重新 write_file 完整内容），并用 read_file 校验；校验通过前不要输出完成总结。"
    }

    private fun runInSandbox(
        root: File,
        tool: String,
        title: String,
        rawPath: String,
        project: String,
        args: JSONObject,
    ): DevToolResult {
        // 1) run path：运行/预览已有文件
        if (rawPath.isNotBlank()) {
            val file = resolveExisting(root, rawPath, project)
                ?: return DevToolResult(false, tool, title, rawPath, "要运行的文件不存在：$rawPath")
            val rel = DevWorkspace.relPathOf(root, file)
            val kind = DevWorkspace.previewKind(file.name)
            return when (kind) {
                "web" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "沙盒已载入 $rel（HTML/CSS/JS 在 WebView 中运行）\n大小：${DevWorkspace.sizeLabel(file.length())}\n点击「交付文件」卡片即可打开预览。",
                    files = listOf(rel), previewFile = rel,
                )
                "image", "svg" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已打开图片预览 $rel\n大小：${DevWorkspace.sizeLabel(file.length())}",
                    files = listOf(rel), previewFile = rel,
                )
                "java" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 Java 实时预览 $rel（解析界面布局/控件并在内置 WebView 渲染；无界面类显示类结构）。\n大小：${DevWorkspace.sizeLabel(file.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(rel), previewFile = rel,
                )
                "codeui" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入多语言实时 UI 预览 $rel（支持 Python / C / C++ / C# / Kotlin 常见 GUI 框架解析并渲染界面；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(file.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(rel), previewFile = rel,
                )
                "text" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已读取 $rel（${DevWorkspace.sizeLabel(file.length())}）：\n" + DevWorkspace.readText(file, 1500),
                )
                else -> DevToolResult(false, tool, title, rel, "该文件类型不支持在沙盒中运行：$rel")
            }
        }
        // 2) run command：极简内置命令解释器
        val command = args.optString("command").ifBlank { args.optString("cmd") }.trim()
        if (command.isBlank()) {
            return DevToolResult(false, tool, title, "（缺少 path / command）", "run 需要 path（运行已有文件）或 command（mkdir/ls/cat/echo/pwd/rm）")
        }
        val detail = command.replace("\n", " ").take(120)
        val parts = command.split(Regex("\\s+")).filter { it.isNotBlank() }
        val head = parts.firstOrNull()?.lowercase().orEmpty()
        val rest = parts.drop(1)
        return when (head) {
            "pwd" -> DevToolResult(true, tool, title, detail, root.absolutePath)
            "ls", "dir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                val files = if (target != null) {
                    val cat = DevCategories.firstOrNull { it.key == target || it.dir == target || it.label == target }
                    if (cat != null) DevWorkspace.listFiles(root, cat.key)
                    else (runCatching { File(root, target).listFiles()?.toList() }.getOrNull() ?: emptyList())
                        .filter { it.isFile }
                        .map { f ->
                            DevFile(f.absolutePath, f.name, DevWorkspace.relPathOf(root, f), "other", f.length(), f.lastModified())
                        }
                } else {
                    DevWorkspace.listFiles(root)
                }
                DevToolResult(
                    true, tool, title, detail,
                    if (files.isEmpty()) "（空）" else files.joinToString("\n") { "${it.relPath} · ${DevWorkspace.sizeLabel(it.size)}" },
                )
            }
            "mkdir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                    ?: return DevToolResult(false, tool, title, detail, "mkdir 需要目录路径")
                val dir = DevWorkspace.mkdir(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "目录路径不合法：$target")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, detail, "已创建目录 $rel")
            }
            "cat", "type" -> {
                val target = rest.lastOrNull() ?: return DevToolResult(false, tool, title, detail, "cat 需要文件路径")
                val file = resolveExisting(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                DevToolResult(true, tool, title, detail, DevWorkspace.readText(file, 6000).ifBlank { "（空文件）" })
            }
            "echo" -> {
                val gt = command.indexOf('>')
                if (gt < 0) {
                    DevToolResult(true, tool, title, detail, command.removePrefix("echo").trim().trim('"'))
                } else {
                    val text = command.substringAfter("echo").substringBefore('>').trim().trim('"').trim('\'')
                    val target = command.substring(gt + 1).trim().trim('"')
                    val file = DevWorkspace.writeText(root, target, text + "\n", project)
                        ?: return DevToolResult(false, tool, title, detail, "目标路径不合法：$target")
                    val rel = DevWorkspace.relPathOf(root, file)
                    DevToolResult(true, tool, title, detail, "已写入 $rel", files = listOf(rel))
                }
            }
            "rm", "del" -> {
                val target = rest.lastOrNull { !it.startsWith("-") } ?: return DevToolResult(false, tool, title, detail, "rm 需要文件路径")
                val file = resolveExisting(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                val rel = DevWorkspace.relPathOf(root, file)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(ok, tool, title, detail, if (ok) "已删除 $rel" else "删除失败：$rel")
            }
            else -> DevToolResult(
                ok = false, tool = tool, title = title, detail = detail,
                output = "沙盒内置运行器仅支持：mkdir / cat / echo / ls / pwd / rm 与 HTML/JS/CSS 的 WebView 预览运行；" +
                    "当前命令「$head」无法在手机端执行。要在 Alpine 容器内执行 apk/shell 命令，请先 env_install env=<环境>，再用 " +
                    "env_call name=<环境> command=\"...\"；不要调用 shell_exec。",
            )
        }
    }
}
