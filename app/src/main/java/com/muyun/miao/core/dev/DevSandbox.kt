package com.muyun.miao.core.dev

import com.muyun.miao.core.util.UserPath
import android.content.Context
import android.os.Build
import android.os.Environment
import com.muyun.miao.BuildConfig
import com.muyun.miao.core.model.DevToolResult
import com.muyun.miao.core.device.PhoneAgent
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.PhoneFileScanner
import com.muyun.miao.core.device.PrivilegedShell
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

/**
 * 内置开发沙盒的 AI 工具调用解析与执行器。
 * AI 在回复中输出 <<<DEV_CALL>>>{json}<<<END_DEV_CALL>>> 标记块，系统解析后在 Mychangwu 内执行，
 * 结果作为工具消息回填给模型继续开发（完全本地执行，不依赖外部服务）。
 */
data class DevCall(val tool: String, val args: JSONObject)

object DevSandbox {
    const val START_MARKER = "<<<DEV_CALL>>>"
    const val END_MARKER = "<<<END_DEV_CALL>>>"

    // v0.1.57：容错解析调用标记——模型常写出 <<</DEV_CALL>>>、</DEV_CALL>>>、<<< DEV_CALL >>>、</END_DEV_CALL>>> 等变体，
    // 统一允许 1-4 个尖括号、可选斜杠与空白、大小写不敏感，避免调用未执行且原始标记漏进正文。
    private val DEV_OPEN_REGEX = Regex("<{1,4}\\s*/?\\s*DEV_CALL\\s*/?\\s*>{1,4}", RegexOption.IGNORE_CASE)
    private val DEV_CLOSE_REGEX = Regex("<{1,4}\\s*/?\\s*END_DEV_CALL\\s*/?\\s*>{1,4}", RegexOption.IGNORE_CASE)
    private val MCP_OPEN_REGEX = Regex("<{1,4}\\s*/?\\s*MCP_CALL\\s*/?\\s*>{1,4}", RegexOption.IGNORE_CASE)
    private val MCP_CLOSE_REGEX = Regex("<{1,4}\\s*/?\\s*END_MCP_CALL\\s*/?\\s*>{1,4}", RegexOption.IGNORE_CASE)
    // v0.1.58：兼容部分模型的原生风格工具标签 <tool_call>{json}</tool_call> / <function_call>…</function_call>
    private val TC_OPEN_REGEX = Regex("<\\s*(?:tool_call|function_call)\\s*>", RegexOption.IGNORE_CASE)
    private val TC_CLOSE_REGEX = Regex("<\\s*/\\s*(?:tool_call|function_call)\\s*>", RegexOption.IGNORE_CASE)

    /** 内置沙盒工具白名单（同时写入系统提示；解析器/执行器只认这里的真实工具名）。 */
    val tools: List<Pair<String, String>> = listOf(
        "write_file" to "在沙盒中写入/创建文件（按类型自动分类到 Mychangwu，可带 project 项目名；同名覆盖）",
        "append_file" to "向已有文件追加内容（不存在则新建），适合大文件分段写入/从截断处续写",
        "read_file" to "读取沙盒中已有文件的内容（可选 offset 起始行 / limit 读取字符数，分段读取大文件）",
        "list_files" to "列出沙盒中已有产物文件（可带 category 过滤）",
        "make_dir" to "在沙盒中创建目录",
        "run" to "运行沙盒能力：command 执行 mkdir/ls/cat/echo/pwd 等基础命令，或 path 运行/预览已有 HTML 应用",
        "preview" to "标记一个 HTML/图片文件为可预览产物",
        "delete_file" to "删除沙盒中的文件或目录（目录会递归删除，谨慎使用）",
        "browse" to "内置浏览器：action=open 在应用内浏览器打开网址/搜索；action=read 读取网页正文",
        "subagent" to "子代理：role（researcher/coder/reviewer/writer）+ task，独立完成后交回结果",
        "env_list" to "列出真实内置 Linux 开发环境（Alpine PRoot）与已安装的环境/工具记录（统一目录 MuyunData/环境，manifest.json + 工具清单.md）",
        "env_check" to "检测真实 Linux 沙箱环境：容器系统信息、是否挂载安卓目录（/sdcard 共享存储、/root/workspace 工作区、/root/env 工具目录）以及各目录文件读写测试结果；排查环境/权限/挂载问题时使用",
        "env_install" to "在真实 Alpine Linux 容器内安装可选内置环境（env=quick 快速开发/reverse 逆向/compile 编译 APK/android 应用开发）或下载/登记工具到统一目录并记录：name、url+sha256（仅 https，必须提供校验哈希）或 path、env、note；已存在自动复用不重复下载。开发环境 lite（BusyBox + js_run）默认已自动就绪，无需安装，直接 env_call name=lite 使用",
        "env_call" to "直接在真实 Linux 容器内调用已安装环境/工具：name（环境 key / 工具名/ID；默认就绪的 lite 可直接用）+ command（可选命令，在容器内真实执行）+ 可选 timeout_sec（秒，30~1800；默认 android 1800 / reverse 1200 / compile·quick 900 / lite 1200）。PRoot 下 JVM/反编译较慢：jadx/apktool 输出先写容器 /tmp 再 cp 到工作区，大 APK 优先 apktool d -s；超时不要原样重试，按提示调 timeout_sec 或换省时写法",
        "env_remove" to "移除已安装环境标记或删除工具文件及记录，释放空间：name 或 id",
        "data_list" to "查看统一开发数据目录（MuyunData：环境/软件/数据/模型/配置）清单与占用",
        "phone_files" to "查询全盘文件扫描索引（知识库摘要）：action=search（query 关键词空格分词 / ext 扩展名 / limit）搜索手机文件；action=stats 查看扫描统计与目录分布",
        "app_send_message" to "打开应用并按联系人发送消息（原生无障碍自动化，无需 Root）：app（QQ/微信/包名，默认 QQ）、contact（联系人备注或昵称，或「第一个/列表第一个/第N个」选择会话列表第 N 个）、message（消息内容），可选 send=false 仅输入不发送、index=N 按序号选人",
        "device_ui" to "原生设备界面操作（无障碍）：action=screen/dump/texts/observe/ocr（截图 OCR 识别文字与坐标）/click(text)/long_press(text)/type(text)/tap(x,y)/swipe/scroll（优先滚动节点，失败手势滑动）/find（滚动查找文字）/back/home/recents/notifications/key/open(app)/wait（可传 text+present 等待界面文字出现/消失）/screenshot/apps/app_info/clear/send/send_message/intent/clipboard_get/clipboard_set",
        "edit_file" to "编辑已有文件：path + old_string（要替换的原文本）+ new_string（新文本），可选 replace_all=true；返回 +N 字/-N 字",
        "search_files" to "在工作区或共享目录搜索文本：query（或 pattern），可选 path、limit",
        "system_info" to "读取本机系统信息（型号/Android 版本/ABI/内存/存储/Root·Shizuku·无障碍真实状态）",
        "apk_build" to "一次性把项目目录编译成已签名 APK 并交付（离线 aapt2+javac+d8+zipalign+apksigner，不下载 Gradle 依赖）：project（项目名，默认当前会话项目）+ 可选 app_name（应用名）/package（包名，默认 com.muyun.webapp）/output（APK 文件名，默认 app-debug.apk）。支持：①目录里只有 index.html（HTML/CSS/JS 应用，建议单文件内联）→ 自动套 WebView 壳生成 APK；②已有 AndroidManifest.xml + src/**.java + res/ → 按原生项目编译；③为空 → 生成最小可运行示例 APK。成功后在交付卡片返回 app-debug.apk 可直接安装",
        "apk_info" to "解析 APK 基本信息（包名/版本/SDK/权限/组件/启动入口/签名证书 SHA-256）",
        "apk_analyze" to "一键深度分析 APK（包信息 + ZIP 结构 + DEX 类/方法统计 + v1/v2/v3 签名）",
        "apk_verify" to "校验 APK 签名（v1/v2/v3）与证书 SHA-256",
        "axml_dump" to "原生解析 APK 的二进制 AndroidManifest.xml",
        "dex_info" to "解析 APK 内 classes*.dex 的统计信息与类清单",
        "dex_strings" to "列出 APK DEX 字符串表（可带 query 筛选）",
        "dex_search" to "在 DEX 类名与字符串中搜索关键字",
        "device_shell" to "执行系统 shell 命令（command 参数）：自动模式有 Root 先用 Root，否则用 Shizuku；未授权时返回明确授权引导",
        "js_run" to "运行 JavaScript 代码（内置 Rhino 引擎，离线零下载）：code（JS 源码，支持 console.log / print 输出与表达式返回值）或 path（运行工作区内的 .js 文件），可选 timeout_ms",
        "skill_install" to "安装 Skills / 插件 / 模块工具包：path 指向聊天附件（自动保存到工作区 附件/ 下）或工作区里的 .zip / .md / .txt / 文件夹；也可直接传入 content（SKILL.md 文本）与 name。安装后自动解析并启用（模块工具包会安装后提示手动确认启用），无需用 read_file 读取压缩包内容",
        // v0.5.0：内置交付功能（AI 交付成品清单）：任务收尾时调用，声明最终交付文件 + 说明 + 形态
        "deliver" to "交付成品（内置交付功能）：任务完成后由 AI 主动调用，声明最终交付文件清单 files（只列用户要的成品：APP→.apk、网页→.html、文档→最终文档）+ 交付说明 summary + 成果形态 kind（apk/web/doc/code/auto）。系统按清单生成交付卡片并校验形态（要 APP 必须含 .apk），只在正文罗列文件不算交付",
        // v0.5.5：AI 配对 MCP 后必须注册到应用设置，否则「设置 → MCP 服务」看不到
        "mcp_register" to "注册 MCP 服务到应用设置（配对 MCP 后必须调用）：传 name + url（http/https 的 Streamable HTTP 地址，如 http://127.0.0.1:8788/mcp）或 path（工作区里的 mcp.json，如 projects/xie-mcp-bridge/mcp.json），需要鉴权时传 token（作为 Authorization: Bearer 发送）或 headers 每行 Key: Value，scope=global/project。调用后自动连接并拉取工具清单，服务立即出现在「设置 → MCP 服务」",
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
        // 原生风格 <tool_call>{json}</tool_call>
        var f = 0
        while (true) {
            val start = TC_OPEN_REGEX.find(content, f) ?: break
            val end = TC_CLOSE_REGEX.find(content, start.range.last + 1)
            val raw = (if (end != null) content.substring(start.range.last + 1, end.range.first) else content.substring(start.range.last + 1)).trim()
            parseCallJson(raw)?.let { out += it }
            if (end == null) break
            f = end.range.last + 1
        }
        out += parseDsmlCalls(content)
        // v0.2.02：兼容模型输出的 <BUILTIN_ENV_CALL name="..." command="..." /> 标签（等价 env_call）
        out += findBuiltinEnvCalls(content).map { it.call }
        if (out.isEmpty()) out += parseBareJsonCalls(content)
        return out
    }

    /** 单个 BUILTIN_ENV_CALL 标签及其在原文的位置（用于解析与从正文剥离）。 */
    private data class BuiltinEnvCall(val call: DevCall, val range: IntRange)

    /**
     * 解析 `<BUILTIN_ENV_CALL name="lite" command="..." />` 或
     * `<BUILTIN_ENV_CALL name="lite" command="..."></BUILTIN_ENV_CALL>` 形式；
     * 属性值允许跨行、双/单引号与引号内的 `>`（命令里常见重定向/管道），因此按引号状态扫描标签结束位置。
     */
    private fun findBuiltinEnvCalls(content: String): List<BuiltinEnvCall> {
        val out = mutableListOf<BuiltinEnvCall>()
        val needle = "<BUILTIN_ENV_CALL"
        var from = 0
        while (from < content.length) {
            val idx = content.indexOf(needle, from, ignoreCase = true)
            if (idx < 0) break
            var afterName = idx + needle.length
            if (afterName < content.length && (content[afterName].isLetterOrDigit() || content[afterName] == '_')) {
                from = afterName
                continue
            }
            var k = afterName
            var quote: Char? = null
            var tagEnd = -1
            var selfClosed = false
            while (k < content.length) {
                val ch = content[k]
                if (quote != null) {
                    if (ch == quote && content.getOrNull(k - 1) != '\\') quote = null
                } else if (ch == '"' || ch == '\'') {
                    quote = ch
                } else if (ch == '>') {
                    tagEnd = k
                    selfClosed = k > idx && content[k - 1] == '/'
                    break
                }
                k++
            }
            if (tagEnd < 0) break
            val attrText = content.substring(afterName, if (selfClosed) tagEnd - 1 else tagEnd)
            var endPos = tagEnd
            var body = ""
            if (!selfClosed) {
                val closeStart = content.indexOf("</BUILTIN_ENV_CALL", tagEnd + 1, ignoreCase = true)
                if (closeStart >= 0) {
                    val closeGt = content.indexOf('>', closeStart)
                    if (closeGt >= 0) {
                        body = content.substring(tagEnd + 1, closeStart)
                        endPos = closeGt
                    }
                }
            }
            val args = parseTagAttributes(attrText)
            if (body.isNotBlank()) {
                DSML_PARAM.findAll(body).forEach { m ->
                    val key = m.groupValues[1].trim()
                    if (key.isNotBlank() && !args.has(key)) args.put(key, unescapeTagText(m.groupValues[2]))
                }
            }
            val cmd = firstStringRaw(args, "command", "cmd", "script")
            val target = firstString(args, "name", "env", "environment", "tool", "id")
            if (target.isNotBlank() || cmd.isNotBlank()) {
                out += BuiltinEnvCall(DevCall("env_call", args), idx..endPos)
            }
            from = endPos + 1
        }
        return out
    }

    /** 解析 XML 风格标签属性（name="v" / name='v' / bare flag），值还原常见转义实体。 */
    private fun parseTagAttributes(text: String): JSONObject {
        val obj = JSONObject()
        var i = 0
        while (i < text.length) {
            while (i < text.length && (text[i].isWhitespace() || text[i] == '/')) i++
            if (i >= text.length) break
            val keyStart = i
            while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '-' || text[i] == ':' || text[i] == '.')) i++
            if (i <= keyStart) {
                i++
                continue
            }
            val key = text.substring(keyStart, i)
            while (i < text.length && text[i].isWhitespace()) i++
            if (i >= text.length || text[i] != '=') {
                obj.put(key, true)
                continue
            }
            i++
            while (i < text.length && text[i].isWhitespace()) i++
            val value: String = if (i < text.length && (text[i] == '"' || text[i] == '\'')) {
                val q = text[i]
                i++
                val sb = StringBuilder()
                while (i < text.length && text[i] != q) {
                    if (text[i] == '\\' && i + 1 < text.length) {
                        val next = text[i + 1]
                        if (next == '"' || next == '\'' || next == '\\') {
                            sb.append(next)
                            i += 2
                            continue
                        }
                    }
                    sb.append(text[i])
                    i++
                }
                if (i < text.length) i++
                sb.toString()
            } else {
                val vs = i
                while (i < text.length && !text[i].isWhitespace() && text[i] != '/') i++
                text.substring(vs, i)
            }
            obj.put(key, unescapeTagText(value))
        }
        return obj
    }

    private fun unescapeTagText(raw: String): String {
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

    /** 移除正文中的 BUILTIN_ENV_CALL 标签（含未闭合/流式半截标签）。 */
    private fun stripBuiltinEnvCalls(input: String): String {
        if (!input.contains("<BUILTIN_ENV_CALL", ignoreCase = true)) return input
        val found = findBuiltinEnvCalls(input)
        var s = input
        if (found.isNotEmpty()) {
            val sb = StringBuilder()
            var cursor = 0
            for (item in found) {
                if (item.range.first > cursor) sb.append(s, cursor, item.range.first)
                cursor = item.range.last + 1
            }
            if (cursor < s.length) sb.append(s, cursor, s.length)
            s = sb.toString()
        }
        // 未闭合或流式半截标签：从起始标记处截断
        val open = s.indexOf("<BUILTIN_ENV_CALL", ignoreCase = true)
        if (open >= 0) s = s.substring(0, open)
        return s
    }

    /** 去掉末尾正在逐字输出、尚未完整的 `<BUILTIN_ENV_CALL` 片段。 */
    private fun trimPartialBuiltinTail(s: String): String {
        val lt = s.lastIndexOf('<')
        if (lt < 0 || s.length - lt > 96) return s
        val tail = s.substring(lt)
        if (tail.contains('>')) return s
        if ("<BUILTIN_ENV_CALL".startsWith(tail, ignoreCase = true)) return s.substring(0, lt).trimEnd()
        return s
    }

    /**
     * 裸 JSON 调用兜底（v0.1.57）：模型偶尔只输出 {"tool":"device_ui",...} 而漏掉/写坏起始标记。
     * 仅在整段以 {"tool" 开头，或正文残留 DEV_CALL 标记时才尝试，避免把讲解用 JSON 示例误当工具调用。
     */
    private fun parseBareJsonCalls(content: String): List<DevCall> {
        val trimmed = content.trim()
        val leak = Regex("(?i)(END_)?DEV_CALL|<{1,4}\\s*/?\\s*DEV_CALL").containsMatchIn(trimmed)
        val looksJson = trimmed.startsWith("{")
        if (!leak && !looksJson) return emptyList()
        val out = mutableListOf<DevCall>()
        var i = 0
        while (i < content.length) {
            val start = listOf("{\"tool\"", "{ \"tool\"", "{\"name\"", "{ \"name\"")
                .map { content.indexOf(it, i) }
                .filter { it >= 0 }
                .minOrNull() ?: break
            var depth = 0
            var inStr = false
            var esc = false
            var end = -1
            var k = start
            while (k < content.length) {
                val c = content[k]
                if (inStr) {
                    when {
                        esc -> esc = false
                        c == '\\' -> esc = true
                        c == '"' -> inStr = false
                    }
                } else {
                    when (c) {
                        '"' -> inStr = true
                        '{' -> depth++
                        '}' -> { depth--; if (depth == 0) { end = k; break } }
                    }
                }
                k++
            }
            if (end < 0) break
            // 裸 JSON 只有在能解析成已知真实工具时才执行，避免把普通 JSON 示例误当工具调用
            parseCallJson(content.substring(start, end + 1))?.takeIf { it.tool in KNOWN_TOOL_NAMES }?.let { out += it }
            i = end + 1
        }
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
        while (true) {
            val start = TC_OPEN_REGEX.find(s) ?: break
            val end = TC_CLOSE_REGEX.find(s, start.range.last + 1)
            s = if (end != null) s.removeRange(start.range.first, end.range.last + 1) else s.substring(0, start.range.first)
        }
        s = TC_OPEN_REGEX.replace(s, "")
        s = TC_CLOSE_REGEX.replace(s, "")
        // 清理孤立/写坏的标记（如单独出现的 <<<END_DEV_CALL>>> 或 </DEV_CALL>>>）
        s = DEV_OPEN_REGEX.replace(s, "")
        s = DEV_CLOSE_REGEX.replace(s, "")
        s = MCP_OPEN_REGEX.replace(s, "")
        s = MCP_CLOSE_REGEX.replace(s, "")
        if (looksLikeToolInvoke(s)) {
            val unclosed = findUnclosedDsml(s)
            if (unclosed >= 0) s = s.substring(0, unclosed)
            s = removeClosedDsmlInvokes(s)
            s = DSML_TAG.replace(s, "")
        }
        s = stripBuiltinEnvCalls(s)
        s = stripBareToolJsonBlocks(s)
        return s.trim()
    }

    /** 移除没有标记包裹、但确实是已知工具调用的裸 JSON 块（与 parseBareJsonCalls 判定一致）。 */
    private fun stripBareToolJsonBlocks(input: String): String {
        val trimmed = input.trim()
        val leak = Regex("(?i)(END_)?DEV_CALL").containsMatchIn(input)
        if (!leak && !trimmed.startsWith("{")) return input
        val cut = ArrayList<IntRange>()
        var i = 0
        while (i < input.length) {
            val start = listOf("{\"tool\"", "{ \"tool\"", "{\"name\"", "{ \"name\"")
                .map { input.indexOf(it, i) }
                .filter { it >= 0 }
                .minOrNull() ?: break
            var depth = 0
            var inStr = false
            var esc = false
            var end = -1
            var k = start
            while (k < input.length) {
                val c = input[k]
                if (inStr) {
                    when {
                        esc -> esc = false
                        c == '\\' -> esc = true
                        c == '"' -> inStr = false
                    }
                } else {
                    when (c) {
                        '"' -> inStr = true
                        '{' -> depth++
                        '}' -> { depth--; if (depth == 0) { end = k; break } }
                    }
                }
                k++
            }
            if (end < 0) break
            val call = parseCallJson(input.substring(start, end + 1))
            if (call != null && call.tool in KNOWN_TOOL_NAMES) cut += start..end
            i = end + 1
        }
        if (cut.isEmpty()) return input
        val sb = StringBuilder()
        var cursor = 0
        for (r in cut) {
            if (r.first > cursor) sb.append(input, cursor, r.first)
            cursor = r.last + 1
        }
        sb.append(input, cursor, input.length)
        return sb.toString()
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
            lower.contains("builtin_env") ||
            PARTIAL_DSML_1.matches(tail) ||
            PARTIAL_DSML_2.containsMatchIn(lower) ||
            PARTIAL_DSML_3.containsMatchIn(lower)
    }

    fun stripStreamingCalls(content: String): String {
        // 快速路径：绝大多数流式正文不含完整标记/DSML/半截标记尾巴，直接返回避免多次全量扫描与复制
        if (content.isEmpty()) return content
        var hasMarker = false
        for (m in CALL_MARKERS) if (content.contains(m)) { hasMarker = true; break }
        // v0.1.57：模型可能写出 <<</DEV_CALL>>> 等容错变体，含关键字一律走完整剥离路径
        if (content.contains("DEV_CALL", ignoreCase = true) || content.contains("MCP_CALL", ignoreCase = true) || content.contains("tool_call", ignoreCase = true) || content.contains("function_call", ignoreCase = true) || content.contains("BUILTIN_ENV_CALL", ignoreCase = true)) hasMarker = true
        val hasDsml = !hasMarker && looksLikeToolInvoke(content)
        var tailRisk = false
        if (!hasMarker && !hasDsml) {
            val lt = content.lastIndexOf('<')
            if (lt >= 0 && content.length - lt <= 96 && content.indexOf('>', lt) < 0) {
                tailRisk = isPotentialMarkerTail(content.substring(lt))
            }
            if (!tailRisk) return content.trimEnd()
        }
        var s = stripCalls(content)
        // 末尾可能是刚吐到一半的 DSML / BUILTIN_ENV_CALL 起始标签（关键字还没齐）
        s = trimPartialDsmlTail(s)
        s = trimPartialBuiltinTail(s)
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
        if (looksLikeToolInvoke(content) && findUnclosedDsml(content) >= 0) return true
        if (content.contains("<BUILTIN_ENV_CALL", ignoreCase = true)) {
            // 未闭合 / 属性里缺少可执行参数都按「调用未完成」处理，让模型重发而不是当正文结束
            val found = findBuiltinEnvCalls(content)
            val leftover = stripBuiltinEnvCalls(content)
            if (found.isEmpty() || leftover.contains("<BUILTIN_ENV_CALL", ignoreCase = true)) return true
        }
        if (trimPartialBuiltinTail(content).length < content.trimEnd().length) return true
        val tcOpen = TC_OPEN_REGEX.find(content)
        if (tcOpen != null) {
            val tcClose = TC_CLOSE_REGEX.find(content, tcOpen.range.last + 1)
            if (tcClose == null) return true
            val raw = content.substring(tcOpen.range.last + 1, tcClose.range.first).trim()
            if (parseCallJson(raw) == null) return true
        }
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

    /**
     * v0.2.01：兼容模型直接输出裸 `<invoke name="..."><parameter ...>`（无 DSML 包装/前缀）——
     * 实际线上多次出现该写法导致调用不执行、原始标签刷屏并被判「只复述不调用」。
     */
    private fun looksLikeToolInvoke(content: String): Boolean =
        content.contains("DSML", ignoreCase = true) || content.contains("<invoke", ignoreCase = true)

    private fun isToolInvokeOpen(tag: String): Boolean =
        tag.contains("DSML", ignoreCase = true) ||
            Regex("^<\\s*invoke\\s+name\\s*=", RegexOption.IGNORE_CASE).containsMatchIn(tag)

    private fun parseDsmlCalls(content: String): List<DevCall> {
        if (!looksLikeToolInvoke(content)) return emptyList()
        val out = mutableListOf<DevCall>()
        var from = 0
        while (from < content.length) {
            val open = DSML_INVOKE_OPEN.find(content, from) ?: break
            if (!isToolInvokeOpen(open.value)) {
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
        if (!looksLikeToolInvoke(input)) return input
        val out = StringBuilder()
        var cursor = 0
        var from = 0
        while (from < input.length) {
            val open = DSML_INVOKE_OPEN.find(input, from) ?: break
            if (!isToolInvokeOpen(open.value)) {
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
        if (!looksLikeToolInvoke(input)) return -1
        var from = 0
        var last = 0
        while (from < input.length) {
            val open = DSML_INVOKE_OPEN.find(input, from) ?: break
            if (!isToolInvokeOpen(open.value)) {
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
        // v0.2.02：env_call 形态（command + 环境名/env 字段/timeout_sec）先于普通 run 识别，避免占位调用纠正成 run
        val envName = firstString(obj, "env", "environment", "env_key", "envKey", "tool_name")
        val envTarget = firstString(obj, "name", "id")
        val knownEnvKeys = setOf("lite", "compile", "android", "quick", "reverse", "linux", "js", "python", "node", "java")
        val looksEnvCall = cmd.isNotBlank() && (
            envName.isNotBlank() || obj.has("timeout_sec") || obj.has("timeoutSeconds") ||
                envTarget.lowercase() in knownEnvKeys
            )
        return when {
            hasContent && path.isNotBlank() -> if (append) "append_file" else "write_file"
            looksEnvCall -> "env_call"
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
        listOf(
            "tool_name", "toolName", "toolname", "tool_id", "toolId", "function", "function_name", "functionName",
            "method", "action", "kind", "type", "name", "real_tool", "actual_tool",
        ).forEach { key ->
            val rawAlt = obj.optString(key).trim()
            if (rawAlt.isBlank()) return@forEach
            val alt = normalizeTool(rawAlt)
            if (alt.isNotBlank() && !isPlaceholderTool(alt) && alt in KNOWN_TOOL_NAMES) {
                val copyArgs = JSONObject(obj.toString())
                copyArgs.remove("tool")
                // 若外层用 name 承载了工具名，把真实参数名（env/环境 key）保留下来；env_call 的 name 需要是环境名
                if (key == "name" && alt == "env_call") copyArgs.remove("name")
                return DevCall(alt, copyArgs)
            }
            // action/type 等字段可能承载子工具名但值并非工具名，继续找下一个候选键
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
        // OpenAI 风格 {"function":{"name":"...","arguments":{...}}} → 归一成 tool + arguments
        obj.optJSONObject("function")?.let { fn ->
            val fnName = fn.optString("name").trim()
            if (fnName.isNotBlank() && obj.optString("tool").isBlank() && obj.optString("name").isBlank()) obj.put("tool", fnName)
            if (!obj.has("arguments") && fn.has("arguments")) obj.put("arguments", fn.opt("arguments"))
        }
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
    internal fun resolveExisting(root: File, rawPath: String, project: String): File? {
        val raw = UserPath.normalize(rawPath)
        if (raw.isBlank()) return null
        val candidates = LinkedHashSet<String>()
        candidates += raw
        candidates += UserPath.projectCandidates(raw)
        for (c in candidates) {
            DevWorkspace.resolveTarget(root, c, project)?.takeIf { it.exists() && it.canRead() }?.let { return it }
            if (project.isNotBlank()) {
                DevWorkspace.resolveTarget(root, c, "")?.takeIf { it.exists() && it.canRead() }?.let { return it }
            }
            findExisting(root, c)?.takeIf { it.exists() && it.canRead() }?.let { return it }
        }
        return null
    }

    /** 解析工作区内的已有文件（允许「分类/子目录/文件名」相对路径）。 */
    private fun findExisting(root: File, rawPath: String): File? {
        val raw = UserPath.normalize(rawPath).trimStart('/').removePrefix("${DevWorkspace.ROOT_NAME}/")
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

    /** v0.1.96：绑定会话项目后，按当前工作目录解析的基础文件/目录工具。 */
    private val SCOPED_FILE_TOOLS = setOf(
        "write_file", "create_file", "append_file", "read_file", "list_files", "make_dir", "preview",
        "delete_file", "run", "edit_file", "search_files",
        "apk_info", "apk_analyze", "apk_verify", "apk_verify_v2", "axml_dump", "dex_info", "dex_strings", "dex_search",
        "js_run", "run_js", "eval_js",
    )

    /** 解析 scoped 路径；失败时返回可直接回填的 DevToolResult（outside_workspace 不写入）。 */
    private fun resolveScopedOrFail(
        tool: String,
        title: String,
        base: File,
        rawPath: String,
        allowBlank: Boolean = false,
        allowOutside: Boolean = false,
    ): Pair<File?, DevToolResult?> {
        return when (val r = ProjectWorkspace.resolve(base, rawPath, allowBlank, allowOutside)) {
            is ScopedPathResult.Ok -> r.file to null
            is ScopedPathResult.Outside -> null to DevToolResult(
                false, tool, title, rawPath,
                ProjectWorkspace.outsideMessage(rawPath, base),
            )
            is ScopedPathResult.Invalid -> null to DevToolResult(
                false, tool, title, rawPath,
                "${r.message}：$rawPath",
            )
        }
    }

    /** scoped 文件在文件列表/预览中的路径：工作区内用 Mychangwu 相对路径（兼容预览/交付），本地目录用绝对路径。 */
    private fun scopedFileRef(root: File, base: File, file: File): String =
        if (isUnderRoot(root, file)) DevWorkspace.relPathOf(root, file) else file.absolutePath

    /**
     * 在沙盒工作区内执行一次工具调用。所有读写都限制在 root 内；env_* 需要 context 调用内置 Linux 环境。
     * v0.1.96：传入 [scope] 时，基础文件/目录工具只按 projectDir + projectType 解析当前工作目录：
     * sandbox 基准根 Mychangwu/projects/<slug>/，local 为本地目录；根外绝对路径返回 outside_workspace。
     */
    fun execute(
        root: File,
        call: DevCall,
        context: Context? = null,
        onOutput: (String) -> Unit = {},
        scope: ProjectScope? = null,
        allowOutside: Boolean = false,
    ): DevToolResult {
        // v0.1.55：统一展开嵌套 arguments 并归一字段别名（recipient→contact、content→message 等）
        val args = LegacyMcpBridge.normalizeArgs(call.args)
        val tool = normalizeTool(call.tool)
        val title = titleOf(tool)
        val rawPath = firstString(args, "path", "file", "file_path", "filePath", "filename", "file_name", "target")
        val project = args.optString("project").trim()
        val activeScope = scope?.takeIf { it.isActive }
        val scopedBase: File? = when (activeScope?.type) {
            // v0.5.1：项目目录在当前工作区根缺失时，回退探测公共/回退 Mychangwu 下的同名 projects/<slug>
            ProjectScope.TYPE_SANDBOX -> DevWorkspace.resolveSandboxProjectDir(root, activeScope.dir, context)
                ?: ProjectWorkspace.sandboxBase(root, activeScope)
            ProjectScope.TYPE_LOCAL -> DevWorkspace.resolveLocalProjectRoot(activeScope.dir)
            else -> null
        }
        if (activeScope != null && scopedBase == null && tool in SCOPED_FILE_TOOLS) {
            return DevToolResult(
                false, tool, title, rawPath.ifBlank { activeScope.dir },
                "当前工作目录不可用（${activeScope.type}）：${activeScope.dir}。请重新绑定项目目录（本地目录需为可访问的本机目录）后再试。",
            )
        }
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
                writeFileImpl(root, tool, title, rawPath, project, context, content, append, scopedBase, allowOutside)
            }
            "read_file" -> {
                val file: File
                val rel: String
                if (scopedBase != null) {
                    val (resolved, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
                    if (err != null) return err
                    file = resolved!!
                    rel = scopedFileRef(root, scopedBase, file)
                } else {
                    file = resolveAnyFile(root, rawPath, project)
                        ?: return DevToolResult(false, tool, title, rawPath, "文件不存在或不可读：$rawPath")
                    rel = displayPath(root, file)
                }
                // v0.1.80（自检报告 P1-1）：二进制文件禁止按文本读，避免 APK 乱码撑爆上下文
                if (looksBinaryFile(file)) {
                    return DevToolResult(
                        false, tool, title, rel,
                        "read_file 不能按文本读取二进制文件：$rel（${DevWorkspace.sizeLabel(file.length())}）。\n" +
                            "· APK 请用 apk_info / apk_analyze / apk_verify / axml_dump / dex_info / dex_search / dex_strings；\n" +
                            "· 压缩包/APK 文件清单用 env_call name=lite command=\"unzip -l /root/workspace/$rel | head -n 60\"；\n" +
                            "请勿用 read_file 读 APK 等二进制文件（会产生乱码并撑爆上下文）。",
                    )
                }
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
                if (scopedBase != null) {
                    return listScopedFiles(scopedBase, tool, title, args, allowOutside)
                }
                val sharedDir = firstString(args, "path", "dir", "directory", "folder").trim()
                if (sharedDir.isNotBlank() && isAbsoluteLike(sharedDir)) {
                    val dir = resolveSharedFile(root, sharedDir)
                        ?: return DevToolResult(false, tool, title, sharedDir, "路径不合法或超出可访问范围：$sharedDir")
                    if (!dir.exists()) return DevToolResult(false, tool, title, sharedDir, "目录不存在：$sharedDir")
                    val children = runCatching { dir.listFiles()?.sortedBy { it.name } }.getOrNull().orEmpty()
                    val out = if (children.isEmpty()) "（空目录）" else children.take(120).joinToString("\n") { c ->
                        val kind = if (c.isDirectory) "目录" else DevWorkspace.sizeLabel(c.length())
                        "${c.name} · $kind"
                    }
                    return DevToolResult(true, tool, title, dir.absolutePath, "目录 ${dir.absolutePath}（${children.size} 项）：\n$out")
                }
                // v0.1.81（自检第三轮 P2-B）：支持相对目录 path（如 其他/项目 或 代码/项目）直接查看
                if (sharedDir.isNotBlank()) {
                    val relDir = sharedDir.trimStart('/').removePrefix("${DevWorkspace.ROOT_NAME}/")
                    val candidate = File(root, relDir)
                    val dir = when {
                        candidate.isDirectory -> candidate
                        else -> DevWorkspace.resolveTarget(root, sharedDir, project)?.takeIf { it.isDirectory }
                    }
                    if (dir == null) {
                        return DevToolResult(
                            false, tool, title, sharedDir,
                            "目录不存在：$sharedDir（工作区根：${root.absolutePath}；请用本工具不带 path 或 category 查看现有分类/目录）",
                        )
                    }
                    val under = DevWorkspace.relPathOf(root, dir).trim('/')
                    val top = under.substringBefore('/')
                    if (under.isNotBlank() && !under.contains('/')) {
                        val files = DevWorkspace.listFilesInDir(root, top).orEmpty().take(80)
                        val out = if (files.isEmpty()) "「$under」目录为空（根目录：${root.absolutePath}）" else files.joinToString("\n") { f ->
                            "${f.relPath} · ${DevWorkspace.sizeLabel(f.size)} · ${DevWorkspace.timeLabel(f.lastModified)}"
                        }
                        return DevToolResult(true, tool, title, under, out, files = files.map { it.relPath })
                    }
                    val children = runCatching { dir.listFiles()?.sortedBy { it.name } }.getOrNull().orEmpty()
                    val out = if (children.isEmpty()) "（空目录）" else children.take(120).joinToString("\n") { c ->
                        val rel = DevWorkspace.relPathOf(root, c)
                        if (c.isDirectory) "$rel/ · 目录" else "$rel · ${DevWorkspace.sizeLabel(c.length())}"
                    }
                    return DevToolResult(true, tool, title, under.ifBlank { dir.absolutePath }, out)
                }
                val filterLabel = firstString(args, "category", "cat", "dir_name", "分类").trim()
                if (filterLabel.isBlank()) {
                    val files = DevWorkspace.listFiles(root, null).take(80)
                    val out = if (files.isEmpty()) {
                        "工作区为空（根目录：${root.absolutePath}）"
                    } else {
                        files.joinToString("\n") { f ->
                            "${f.relPath} · ${DevWorkspace.sizeLabel(f.size)} · ${DevWorkspace.timeLabel(f.lastModified)}"
                        }
                    }
                    return DevToolResult(true, tool, title, root.absolutePath, out)
                }
                val cat = DevCategories.firstOrNull {
                    it.key == filterLabel || it.label == filterLabel || it.dir == filterLabel ||
                        it.key == filterLabel.lowercase()
                } ?: when (filterLabel.lowercase()) {
                    "app", "apps" -> DevCategories.firstOrNull { it.key == "app" }
                    "code" -> DevCategories.firstOrNull { it.key == "code" }
                    "doc", "docs" -> DevCategories.firstOrNull { it.key == "doc" }
                    "image", "images" -> DevCategories.firstOrNull { it.key == "image" }
                    "data" -> DevCategories.firstOrNull { it.key == "data" }
                    else -> null
                }
                val files = if (cat != null) {
                    DevWorkspace.listFiles(root, cat.key)
                } else {
                    // 非标准分类（如 截图/导出 等顶层目录）按真实目录列出；不存在则明确报错，不再静默回退成全部文件
                    DevWorkspace.listFilesInDir(root, filterLabel)
                }
                if (files == null) {
                    val topDirs = runCatching { root.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.joinToString("、") { it.name } }.getOrNull().orEmpty()
                    return DevToolResult(
                        false, tool, title, filterLabel,
                        "未知分类或目录：$filterLabel。可用分类：${DevCategories.joinToString("、") { "${it.label}(${it.key})" }}" +
                            (if (topDirs.isNotBlank()) "；工作区现有顶层目录：$topDirs" else "") + "。",
                    )
                }
                val shown = files.take(80)
                val out = if (shown.isEmpty()) {
                    "「${cat?.label ?: filterLabel}」目录为空（根目录：${root.absolutePath}）"
                } else {
                    shown.joinToString("\n") { f ->
                        "${f.relPath} · ${DevWorkspace.sizeLabel(f.size)} · ${DevWorkspace.timeLabel(f.lastModified)}"
                    } + if (files.size > shown.size) "\n…（共 ${files.size} 个，已显示前 ${shown.size} 个）" else ""
                }
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = filterLabel,
                    output = out,
                    files = shown.map { it.relPath },
                )
            }
            "make_dir" -> {
                if (rawPath.isBlank()) return DevToolResult(false, tool, title, "（缺少 path）", "make_dir 需要 path 参数")
                if (scopedBase != null) {
                    val (dir, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
                    if (err != null) return err
                    if (dir!!.exists() && !dir.isDirectory) {
                        return DevToolResult(false, tool, title, rawPath, "目标已存在且不是目录：$rawPath")
                    }
                    if (!dir.exists() && !dir.mkdirs()) {
                        return DevToolResult(false, tool, title, rawPath, "无法创建目录：$rawPath")
                    }
                    val rel = ProjectWorkspace.displayRel(scopedBase, dir)
                    return DevToolResult(true, tool, title, rel, "已创建目录 $rel\n位置：${dir.absolutePath}")
                }
                val dir = DevWorkspace.mkdir(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "目录路径不合法：$rawPath")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, rel, "已创建目录 $rel\n位置：${dir.absolutePath}")
            }
            "preview" -> {
                val file: File
                val rel: String
                if (scopedBase != null) {
                    val (resolved, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
                    if (err != null) return err
                    file = resolved!!
                    if (!file.exists()) return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                    rel = ProjectWorkspace.displayRel(scopedBase, file)
                } else {
                    file = resolveAnyFile(root, rawPath, project)
                        ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                    rel = DevWorkspace.relPathOf(root, file)
                }
                if (!isUnderRoot(root, file)) {
                    return DevToolResult(false, tool, title, rawPath, "当前本地目录不在 Mychangwu 工作区，暂不支持直接预览；可复制到工作区后再 preview：$rawPath")
                }
                val fileRef = if (scopedBase != null) DevWorkspace.relPathOf(root, file) else rel
                val kind = DevWorkspace.previewKind(file.name)
                if (kind == "binary") {
                    return DevToolResult(false, tool, title, rel, "该文件类型不支持直接预览：$rel")
                }
                DevToolResult(true, tool, title, rel, "已准备预览 $rel（${DevWorkspace.sizeLabel(file.length())}）", files = listOf(fileRef), previewFile = fileRef)
            }
            "delete_file" -> {
                if (scopedBase != null) {
                    val (file, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
                    if (err != null) return err
                    if (!file!!.exists()) return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                    val baseCanon = runCatching { scopedBase.canonicalFile }.getOrNull()
                    val fileCanon = runCatching { file.canonicalFile }.getOrNull()
                    if (baseCanon != null && fileCanon == baseCanon) {
                        return DevToolResult(false, tool, title, rawPath, "不能删除当前工作目录根：$rawPath")
                    }
                    val rel = ProjectWorkspace.displayRel(scopedBase, file)
                    val removedChars = runCatching { file.length().coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }.getOrDefault(0)
                    val ok = runCatching {
                        if (file.isDirectory) file.deleteRecursively() else file.delete()
                    }.getOrDefault(false)
                    return DevToolResult(
                        ok, tool, title, rel,
                        if (ok) "已删除 $rel\n变更：删减 $removedChars 字" else "删除失败：$rel",
                        removedChars = if (ok) removedChars else 0,
                    )
                }
                val file = resolveAnyFile(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                if (isAbsoluteLike(rawPath)) {
                    sharedWriteDenied(context)?.let { return DevToolResult(false, tool, title, rawPath, it) }
                }
                val rel = displayPath(root, file)
                val removedChars = runCatching { file.length().coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }.getOrDefault(0)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(
                    ok, tool, title, rel,
                    if (ok) "已删除 $rel\n变更：删减 $removedChars 字" else "删除失败：$rel",
                    removedChars = if (ok) removedChars else 0,
                )
            }
            "run" -> {
                if (scopedBase != null) {
                    runScopedSandbox(root, scopedBase, tool, title, rawPath, args, context, onOutput, allowOutside)
                } else {
                    runInSandbox(root, tool, title, rawPath, project, args, context, onOutput)
                }
            }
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
            "phone_files" -> {
                if (context == null) {
                    return DevToolResult(false, tool, title, "phone_files", "缺少 Context，无法读取手机文件索引")
                }
                val action = args.optString("action").ifBlank { args.optString("mode").ifBlank { "search" } }.trim().lowercase()
                if (action == "stats" || action == "summary" || action == "status") {
                    return DevToolResult(true, tool, title, "stats", PhoneFileScanner.statsText(context))
                }
                if (!PhoneFileScanner.hasPermission(context)) {
                    return DevToolResult(
                        false, tool, title, args.optString("query"),
                        "缺少「所有文件访问权限」，无法扫描/查询手机文件。请让用户到 开发工作台底部点击「扫描手机文件」并授权后再试。",
                    )
                }
                var autoRescanNote = ""
                if (!PhoneFileScanner.indexExists(context)) {
                    // v0.1.81（自检第三轮 P1-A）：索引缺失时自动重扫恢复（无需用户手动去设置页），失败再给出手动入口
                    val meta = PhoneFileScanner.loadMeta(context)
                    val rescan = runCatching { PhoneFileScanner.scan(context) }.getOrNull()
                    if (rescan?.ok == true && PhoneFileScanner.indexExists(context)) {
                        autoRescanNote = "（检测到索引文件缺失，已自动重新扫描恢复：${rescan.message}）\n"
                    } else {
                        val reason = rescan?.message?.takeIf { it.isNotBlank() }
                        return if (meta != null && meta.totalFiles > 0) {
                            DevToolResult(
                                false, tool, title, "索引缺失",
                                "扫描索引文件缺失（元数据记录：${meta.totalFiles} 文件 · ${meta.totalDirs} 目录 · ${DevWorkspace.sizeLabel(meta.totalBytes)}，" +
                                    "但 files.tsv.gz 不存在或已损坏）。已尝试自动重扫但未成功${if (reason != null) "：$reason" else ""}。" +
                                    "请让用户到 开发工作台底部「扫描手机文件」手动重新扫描一次恢复检索。",
                            )
                        } else {
                            DevToolResult(
                                false, tool, title, args.optString("query"),
                                "尚未扫描手机文件（自动重扫未成功${if (reason != null) "：$reason" else ""}）：请让用户到 开发工作台底部点击「扫描手机文件」完成一次扫描，知识库会同步写入索引摘要。",
                            )
                        }
                    }
                }
                val query = args.optString("query").ifBlank { args.optString("q") }.trim()
                val ext = args.optString("ext").ifBlank { args.optString("extension") }.trim()
                if (query.isBlank() && ext.isBlank()) {
                    return DevToolResult(true, tool, title, "stats", autoRescanNote + PhoneFileScanner.statsText(context) + "\n\n请提供 query 或 ext 进行搜索。")
                }
                val limit = args.optInt("limit", 30)
                val hits = PhoneFileScanner.search(context, query, ext, limit)
                val text = autoRescanNote + if (hits.isEmpty()) {
                    "未找到匹配的文件（query=$query，ext=$ext）。可尝试更短关键词或 action=stats 查看目录分布。"
                } else {
                    "找到 ${hits.size} 个匹配文件（最多显示 $limit 条）：\n" + hits.joinToString("\n")
                }
                DevToolResult(true, tool, title, listOf(query, ext).filter { it.isNotBlank() }.joinToString(" · "), text)
            }
            "env_list" -> {
                // v0.1.80（自检报告 P3-5）：自动清理已就绪环境的遗留 quick-* 兜底脚本，且不再每次展示「已弃用」提示
                runCatching { DevEnvironment.purgeLegacyQuickFallbacks(context, root) }
                val installed = DevEnvironment.refreshSizes(context, root)
                val sb = StringBuilder()
                if (context != null) {
                    sb.appendLine("真实 Linux 基础环境：${if (LinuxEnv.isInstalled(context)) "已就绪（Alpine Linux 3.21 / PRoot，rootfs=${LinuxEnv.rootfsDir(context).absolutePath}）" else "未初始化（首次 env_install 会自动从 APK 内置资产释放，无需联网）"}")
                    sb.appendLine("沙箱挂载：${LinuxEnv.mountSummary(root)}（读写自检请调用 env_check）")
                }
                sb.appendLine("统一目录：${DevEnvironment.envRoot(root).absolutePath}（记录：${DevEnvironment.MANIFEST_NAME} / ${DevEnvironment.INDEX_NAME}）")
                DevEnvironment.defaultEnvs.forEach { env ->
                    sb.appendLine("- ${env.key}｜${env.name}｜默认随应用自动就绪（无需安装），可直接 env_call name=${env.key}｜${env.subtitle}")
                }
                sb.appendLine("可选内置环境（在真实 Alpine Linux 容器内按需安装；未安装可直接 env_install env=<key>）：")
                DevEnvironment.builtinEnvs.forEach { env ->
                    val ready = context != null && DevEnvironment.isBuiltinReady(context, env.key)
                    val auto = DevEnvironment.isAutoInstalling(env.key)
                    sb.appendLine("- ${env.key}｜${env.name}｜${env.subtitle}｜${if (ready) "已安装（可直接 env_call name=${env.key}）" else if (auto) "后台默认自动安装中，无需手动安装" else "未安装（启动后会自动后台安装）"}｜${env.approxSize}")
                }
                // v0.1.79（报告 B3）：自动兜底 quick-* 不再混进正式已安装记录，避免模型把它们当可用环境反复调用
                val normal = installed.filter { it.source != "quick-generated" }
                val quickLegacy = installed.filter { it.source == "quick-generated" }
                sb.appendLine("已安装/登记记录（共 ${normal.size} 项）：")
                if (normal.isEmpty()) {
                    sb.appendLine("（暂无，可先用 env_install 安装内置环境）")
                } else {
                    normal.forEach { r ->
                        sb.appendLine("- ${r.id}｜${r.name}｜${r.kindLabel}｜envKey=${r.envKey}｜入口=${r.entry}｜来源=${r.source}｜${DevWorkspace.sizeLabel(r.sizeBytes)}")
                    }
                }
                if (quickLegacy.isNotEmpty()) {
                    // v0.1.80：自动清理后仍残留的兜底脚本静默略过，不再每次 env_list 重复输出「已弃用」噪音
                }
                DevToolResult(
                    ok = true, tool = tool, title = title,
                    detail = "已记录 ${normal.size} 项 · Linux ${if (context != null && LinuxEnv.isInstalled(context)) "就绪" else "未初始化"}",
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
                        output = r.output + "\n\n说明：PRoot 下 `df /root/workspace` 可能报 can't find mount point 属正常现象（FUSE 挂载点不暴露），挂载与读写请以本检测结果为准。",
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
                val expectedSha256 = args.optString("sha256").ifBlank { args.optString("checksum") }.ifBlank { args.optString("hash") }.trim()
                // 兼容 {"tool":"env_install","name":"android"} 写法：name 恰好是内置环境 key 时按 env 安装
                val envKey = rawEnv.ifBlank {
                    if (url.isBlank() && path.isBlank() && DevEnvironment.builtinEnvs.any { it.key.equals(toolName, true) }) toolName else ""
                }
                val downloadName = if (url.isNotBlank() || path.isNotBlank()) toolName else ""
                val result = when {
                    downloadName.isNotBlank() && url.isNotBlank() ->
                        DevEnvironment.installFromUrl(context, root, downloadName, url, envKey.ifBlank { "custom" }, note, expectedSha256)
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
                        "env_install 参数不足：安装可选内置环境用 env=android/quick/reverse/compile/all（开发环境 lite 默认已就绪，无需安装）；下载工具用 name + url；登记已有文件用 name + path。",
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
                val rawTarget = firstString(args, "name", "tool", "tool_name", "env", "environment", "id")
                val command = firstString(args, "command", "cmd", "args", "arg", "script")
                // v0.2.01：模型漏写 name 时不再直接报错停下——带 command 默认走 lite（默认就绪，支持 sh/管道），
                // 返回结果里注明默认行为，避免整轮任务因缺参数中断。
                val target = rawTarget.ifBlank { if (command.isNotBlank()) "lite" else "" }
                // v0.1.79：支持 AI 显式指定超时（秒），clamp 30..1800；缺省走 DevEnvironment 按环境默认
                val timeoutSec = args.optLong("timeout_sec", 0L).takeIf { it > 0L }
                    ?: args.optLong("timeoutSeconds", 0L).takeIf { it > 0L }
                    ?: args.optLong("timeout", 0L).takeIf { it > 0L }
                    ?: 0L
                if (context == null) {
                    DevToolResult(false, tool, title, target, "当前环境无法调用内置 Linux 容器（缺少 context）")
                } else {
                    val result = DevEnvironment.call(context, root, target, command, onOutput = onOutput, timeoutSec = timeoutSec)
                    val notePrefix = if (rawTarget.isBlank() && target == "lite") "（未指定 name，已默认使用 lite 环境）\n" else ""
                    DevToolResult(
                        ok = result.ok, tool = tool, title = title,
                        detail = result.record?.let { "${it.name}（${it.entry}）" } ?: target,
                        output = notePrefix + result.message,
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
                    ordinal = args.optInt("index", args.optInt("ordinal", 0)),
                )
                DevToolResult(res.ok, tool, res.title, res.detail, res.output)
            }
            "device_ui" -> {
                val ctx = context ?: return DevToolResult(false, tool, title, "", "device_ui 需要 Android Context")
                val res = PhoneAgent.deviceUi(ctx, args)
                DevToolResult(res.ok, tool, res.title, res.detail, res.output, screenshots = res.screenshots)
            }
            // v0.1.55：系统命令直连（自动模式 Root 优先，其次 Shizuku；真实权限校验）
            "device_shell" -> {
                val command = args.optString("command").ifBlank { args.optString("cmd") }
                    .ifBlank { args.optString("script") }.trim()
                if (command.isBlank()) {
                    return DevToolResult(false, tool, title, "", "device_shell 需要 command 参数（要执行的 shell 命令）")
                }
                val ctx = context ?: return DevToolResult(false, tool, title, command.take(60), "device_shell 需要 Android Context")
                val mode = args.optString("mode").trim().ifBlank { "auto" }
                val timeout = args.optLong("timeout_ms", 25_000L).coerceIn(1_000L, 120_000L)
                val r = PrivilegedShell.run(ctx, command, mode, timeout, onOutput)
                val out = r.output.ifBlank { if (r.ok) "（无输出）" else "命令执行失败（无输出）" }
                val outClipped = if (out.length <= 8_000) out else out.take(2_000) + "\n…（中间省略）…\n" + out.takeLast(5_000)
                DevToolResult(
                    ok = r.ok, tool = tool, title = title,
                    detail = "${PrivilegedShell.backendLabel(r.backend)} · ${command.replace("\n", " ").take(60)}",
                    output = "$outClipped\n执行身份：${PrivilegedShell.backendLabel(r.backend)}（模式 $mode）",
                    log = out,
                )
            }
            // v0.1.55：编辑文件（Aiqyll EditFileTool 思路：old_string → new_string 精确替换 + 变更字数）
            "edit_file" -> editFileImpl(root, tool, title, rawPath, project, context, args, scopedBase, allowOutside)
            "search_files" -> searchFilesImpl(root, tool, title, args, scopedBase, allowOutside)
            "system_info" -> {
                val ctx = context ?: return DevToolResult(false, tool, title, "", "system_info 需要 Android Context")
                DevToolResult(true, tool, title, "本机系统与权限", systemInfoImpl(ctx, root))
            }
            // v0.1.55：逆向分析直连工具（原生解析 APK / DEX / AXML，无需 MCP）
            "apk_info", "apk_analyze", "apk_verify", "apk_verify_v2", "axml_dump", "dex_info", "dex_strings", "dex_search" -> {
                // v0.1.80（自检报告 P2-2）：/data/app 私有目录 APK 先用 Shizuku/Root 临时复制到工作区再分析，用完删除
                // v0.5.1：绑定项目目录（scopedBase 非空）时也保留私有目录 APK 的 Shizuku/Root 暂存兜底：
                // 原先 scoped 模式直接跳过暂存，/data/app 私有目录 APK 在绑定项目后无法分析。暂存文件直接使用。
                val (stagePath, stagedCopy) = stagePrivateAppFile(context, root, rawPath)
                val file: File? = when {
                    stagedCopy != null -> stagedCopy
                    scopedBase != null -> {
                        val (resolved, err) = resolveScopedOrFail(tool, title, scopedBase, stagePath, allowOutside = allowOutside)
                        if (err != null) return err
                        resolved?.takeIf { it.exists() && it.isFile }
                    }
                    else -> resolveAnyFile(root, stagePath, project)
                }
                if (file == null) {
                    runCatching { stagedCopy?.delete() }
                    val normPath = UserPath.normalize(rawPath)
                    val privateApk = normPath.startsWith("/data/") || normPath.startsWith("/apex/") ||
                        normPath.startsWith("/system/") || normPath.startsWith("/vendor/")
                    val hint = if (privateApk) {
                        "私有目录 APK 未能自动复制，请先执行：${UserPath.copyToWorkspaceCommand(normPath)}，再传 /storage/emulated/0/Mychangwu/其他/${UserPath.fileName(normPath)}"
                    } else if (UserPath.isAbsoluteLike(normPath)) {
                        "请确认已授权「所有文件访问权限」，或改传工作区相对路径（如 应用/app-debug.apk）"
                    } else {
                        "请用 list_files 确认路径（支持 Mychangwu 相对路径、projects/project-xxx 与 附件/ 下文件）"
                    }
                    return DevToolResult(
                        false, tool, title, rawPath.ifBlank { "（缺少 path）" },
                        "APK 不存在或不可读：${rawPath.ifBlank { "path 参数为空" }}。$hint",
                    )
                }
                val ctx = context
                try {
                    val out = when (tool) {
                        "apk_info" -> if (ctx == null) "apk_info 需要 Android Context" else ApkInspector.apkInfo(ctx, file)
                        "apk_analyze" -> if (ctx == null) "apk_analyze 需要 Android Context" else ApkInspector.apkAnalyze(ctx, file)
                        "apk_verify", "apk_verify_v2" -> if (ctx == null) "apk_verify 需要 Android Context" else ApkInspector.apkVerify(ctx, file)
                        "axml_dump" -> ApkInspector.axmlDump(file)
                        "dex_info" -> ApkInspector.dexInfo(file)
                        "dex_strings" -> ApkInspector.dexStrings(file, args.optString("query").ifBlank { args.optString("filter") }, args.optInt("limit", 80))
                        "dex_search" -> ApkInspector.dexSearch(file, args.optString("query"), args.optInt("limit", 60))
                        else -> ""
                    }
                    val detailText = when {
                        stagedCopy != null -> "$rawPath（已自动复制分析）"
                        scopedBase != null -> ProjectWorkspace.displayRel(scopedBase, file)
                        else -> displayPath(root, file)
                    }
                    // v0.1.82（第四轮 P3-B/P3-7）：分析到本应用旧版本副本时明确提醒，避免用旧包得出过时结论并提示清理
                    var outWithNotice = out
                    if (ctx != null && (tool.startsWith("apk_") || tool.startsWith("dex_") || tool == "axml_dump")) {
                        val archive = runCatching { ctx.packageManager.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
                        if (archive != null && archive.packageName == ctx.packageName) {
                            val archiveCode = if (Build.VERSION.SDK_INT >= 28) {
                                archive.longVersionCode
                            } else {
                                @Suppress("DEPRECATION")
                                archive.versionCode.toLong()
                            }
                            if (archiveCode != BuildConfig.VERSION_CODE.toLong()) {
                                outWithNotice = out + "\n\n【版本提醒】被分析的 APK 是本应用旧版本副本 ${archive.versionName}（versionCode $archiveCode），" +
                                    "当前运行版本为 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}），分析结论不代表当前版本。" +
                                    "如需分析当前版本请从 /data/app 重新中转当前安装包；确认无用后可 delete_file path=$detailText 删除旧副本释放空间（约 ${DevWorkspace.sizeLabel(file.length())}）。"
                            }
                        }
                    }
                    DevToolResult(true, tool, title, detailText, outWithNotice)
                } finally {
                    // 临时中转副本用完即删，避免 47MB 副本长期占用工作区（自检报告 P3-7）
                    runCatching { stagedCopy?.delete() }
                }
            }
            "js_run", "run_js", "eval_js" -> {
                val code = firstStringRaw(args, "code", "script", "source", "js").ifBlank {
                    val p = args.optString("path").trim()
                    if (p.isNotBlank()) {
                        val f = if (scopedBase != null) {
                            when (val r = ProjectWorkspace.resolve(scopedBase, p, allowOutside = allowOutside)) {
                                is ScopedPathResult.Ok -> r.file
                                is ScopedPathResult.Outside -> return DevToolResult(
                                    false, tool, title, p, ProjectWorkspace.outsideMessage(p, scopedBase),
                                )
                                is ScopedPathResult.Invalid -> null
                            }
                        } else {
                            resolveAnyFile(root, p, project)
                        }
                        if (f != null) runCatching { f.readText() }.getOrNull().orEmpty() else ""
                    } else ""
                }
                if (code.isBlank()) {
                    return DevToolResult(false, tool, title, "（缺少 code）", "js_run 需要 code 参数（JavaScript 源码）或 path（工作区 .js 文件路径）")
                }
                val timeoutMs = args.optLong("timeout_ms", args.optLong("timeout", 8000L)).coerceIn(500L, 30_000L)
                val r = JsRuntime.run(code, timeoutMs)
                DevToolResult(
                    ok = r.ok, tool = tool, title = title,
                    detail = if (args.optString("path").isNotBlank()) args.optString("path") else code.lineSequence().firstOrNull().orEmpty().take(48),
                    output = r.output.ifBlank { if (r.ok) "（无输出；脚本已成功执行）" else "脚本执行失败（无输出）" },
                    log = r.output,
                )
            }
            // v0.1.97：绑定项目后 apk_build 统一走当前工作目录（仅沙盒项目根可映射到容器 /root/workspace；本地目录明确提示）
            "apk_build" -> {
                if (activeScope != null) {
                    when {
                        activeScope.type == ProjectScope.TYPE_LOCAL -> DevToolResult(
                            false, tool, title, activeScope.dir,
                            "apk_build 暂不支持本地目录项目（Linux 容器只挂载 Mychangwu 工作区）；请在沙盒项目中构建，或改用 env_call name=android / build.sh 自行编译。",
                        )
                        scopedBase == null -> DevToolResult(
                            false, tool, title, activeScope.dir,
                            "当前工作目录不可用（${activeScope.type}）：${activeScope.dir}。请重新绑定项目目录后再试。",
                        )
                        else -> runApkBuildTool(root, tool, title, args, context, project, onOutput, scopedBase, activeScope.name, allowOutside)
                    }
                } else {
                    runApkBuildTool(root, tool, title, args, context, project, onOutput)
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

    // ---------------- v0.1.55 共享存储 / 编辑 / 搜索 / 系统信息辅助 ----------------

    private fun isAbsoluteLike(raw: String): Boolean = UserPath.isAbsoluteLike(raw)

    private fun canonicalSharedPath(raw: String): String {
        val p = UserPath.normalize(raw)
        return when {
            p == "/sdcard" || p.startsWith("/sdcard/") -> "/storage/emulated/0" + p.removePrefix("/sdcard")
            p.startsWith("sdcard/", true) -> "/storage/emulated/0/" + p.substringAfter('/')
            p.startsWith("mnt/sdcard", true) -> "/storage/emulated/0" + p.removePrefix("mnt/sdcard").removePrefix("/sdcard")
            p.startsWith("storage/", true) -> "/$p"
            else -> p
        }
    }

    private fun resolveSharedFile(root: File, raw: String): File? {
        val f = runCatching { File(canonicalSharedPath(raw)).canonicalFile }.getOrNull() ?: return null
        val publicRoot = runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrDefault("/storage/emulated/0")
        val rootPath = runCatching { root.canonicalPath }.getOrNull().orEmpty()
        val path = f.path
        val allowed = path == publicRoot || path.startsWith("$publicRoot/") ||
            (rootPath.isNotBlank() && (path == rootPath || path.startsWith("$rootPath/")))
        if (!allowed) return null
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return null
        return f
    }

    private fun isUnderRoot(root: File, file: File): Boolean = runCatching {
        val r = root.canonicalPath.trimEnd(File.separatorChar) + File.separator
        file.canonicalPath.startsWith(r)
    }.getOrDefault(false)

    private fun displayPath(root: File, file: File): String = runCatching {
        val r = root.canonicalPath.trimEnd(File.separatorChar) + File.separator
        val c = file.canonicalPath
        if (c.startsWith(r)) c.removePrefix(r) else c
    }.getOrDefault(file.absolutePath)

    // ============================================================
    // v0.1.80：一次性 APP → APK 编译交付（apk_build）
    // ============================================================

    private fun xmlAttr(s: String): String = s
        .replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")

    private fun validPackageName(raw: String, fallback: String): String {
        val p = raw.trim()
        return if (p.matches(Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$"))) p else fallback
    }

    private fun webViewManifest(pkg: String, label: String): String = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33" />
    <uses-permission android:name="android.permission.INTERNET" />
    <application android:label="${xmlAttr(label)}" android:allowBackup="false" android:usesCleartextTraffic="true" android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""

    private fun webViewActivityJava(pkg: String): String = """package $pkg;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        web.setWebViewClient(new WebViewClient());
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
"""

    private fun helloManifest(pkg: String, label: String): String = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33" />
    <application android:label="${xmlAttr(label)}" android:allowBackup="false" android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""

    private fun helloActivityJava(pkg: String, label: String): String = """package $pkg;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("${label.replace("\"", "'")}\n\n由沐云杪AI 一次性生成并编译");
        tv.setTextSize(22f);
        tv.setGravity(Gravity.CENTER);
        setContentView(tv);
    }
}
"""

    /**
     * 一次性把项目编译为已签名 APK：合并项目在各分类目录下的文件 → 按模式补全脚手架 →
     * 调 android 环境离线 aapt2/javac/d8/zipalign/apksigner（不下载 Gradle 依赖）→ 把 APK 放入项目分类目录并作为交付文件返回。
     */
    private fun runApkBuildTool(
        root: File,
        tool: String,
        title: String,
        args: JSONObject,
        context: Context?,
        projectInjected: String,
        onOutput: (String) -> Unit,
        scopedBase: File? = null,
        scopedProjectName: String = "",
        allowOutside: Boolean = false,
    ): DevToolResult {
        if (context == null) return DevToolResult(false, tool, title, "（缺少 context）", "apk_build 需要 Android Context")
        val explicitDirRaw = args.optString("dir").ifBlank { args.optString("path") }.trim()
        val rawProject = args.optString("project").ifBlank { scopedProjectName }.ifBlank { projectInjected }.ifBlank { "MyApp" }.trim()
        val projectName = DevWorkspace.sanitizeSegment(
            rawProject.removePrefix("代码/").removePrefix("应用/").removePrefix("文档/").substringAfterLast('/'),
        ).ifBlank { "MyApp" }
        val appName = args.optString("app_name").ifBlank { args.optString("name") }.trim().ifBlank { projectName }.take(32)
        val apkName = DevWorkspace.sanitizeSegment(args.optString("output").ifBlank { "app-debug.apk" })
            .let { if (it.endsWith(".apk", true)) it else "$it.apk" }
        val ts = System.currentTimeMillis()
        val stageRoot = File(root, "其他/.tmp_apkbuild_$ts")
        val projStage = File(stageRoot, "proj")
        var outFile: File? = null
        return try {
            projStage.mkdirs()
            // 1) 收集项目源码：显式目录优先；否则合并各分类目录下的同名项目文件夹（write_file project= 模式）
            // v0.1.97：scoped 项目只认当前工作目录（默认项目根；显式 dir/path 也必须在项目根内）
            val sources = mutableListOf<File>()
            if (scopedBase != null) {
                if (explicitDirRaw.isNotBlank()) {
                    when (val r = ProjectWorkspace.resolve(scopedBase, explicitDirRaw, allowOutside = allowOutside)) {
                        is ScopedPathResult.Ok -> {
                            if (r.file.isDirectory) {
                                sources += r.file
                            } else {
                                return DevToolResult(false, tool, title, explicitDirRaw, "源码目录不存在或不是目录：$explicitDirRaw（当前工作目录：${scopedBase.absolutePath}）")
                            }
                        }
                        is ScopedPathResult.Outside -> return DevToolResult(
                            false, tool, title, explicitDirRaw,
                            ProjectWorkspace.outsideMessage(explicitDirRaw, scopedBase).replace("本次未执行", "apk_build 未执行"),
                        )
                        is ScopedPathResult.Invalid -> return DevToolResult(false, tool, title, explicitDirRaw, "${r.message}：$explicitDirRaw")
                    }
                } else if (scopedBase.isDirectory) {
                    sources += scopedBase
                } else {
                    return DevToolResult(false, tool, title, scopedBase.absolutePath, "当前项目目录不存在：${scopedBase.absolutePath}")
                }
            } else {
                if (explicitDirRaw.isNotBlank()) {
                    val rel = explicitDirRaw.trim('/').replace('\\', '/')
                        .removePrefix("/root/workspace/").removePrefix("Mychangwu/").removePrefix("storage/emulated/0/Mychangwu/")
                    File(root, rel).takeIf { it.isDirectory }?.let { sources += it }
                }
                if (sources.isEmpty()) {
                    DevCategories.forEach { cat ->
                        File(File(root, cat.dir), projectName).takeIf { it.isDirectory }?.let { sources += it }
                    }
                    File(root, projectName).takeIf { it.isDirectory }?.let { sources += it }
                }
            }
            fun copyProject(src: File) {
                src.walkTopDown().maxDepth(12).filter { f ->
                    val rel = f.relativeTo(src).path.replace('\\', '/')
                    f.isFile && !f.name.endsWith(".apk", true) && !f.name.startsWith(".") &&
                        !rel.startsWith("build/") && !rel.contains("/build/") && !rel.startsWith(".gradle")
                }.forEach { f ->
                    val rel = f.relativeTo(src).path.replace('\\', '/')
                    val out = File(projStage, rel)
                    runCatching {
                        out.parentFile?.mkdirs()
                        f.copyTo(out, overwrite = true)
                        out.setLastModified(f.lastModified())
                    }
                }
            }
            sources.forEach { copyProject(it) }
            val sourceCount = sources.sumOf { s -> s.walkTopDown().count { it.isFile } }

            // 2) 判定模式并补全脚手架（web: index.html → WebView 壳；native: 有 Manifest；scaffold: 最小 Hello）
            val manifestFile = File(projStage, "AndroidManifest.xml")
            val rootIndex = listOf("index.html", "Index.html", "index.htm").map { File(projStage, it) }.firstOrNull { it.isFile }
            val assetsDir = File(projStage, "assets").apply { mkdirs() }
            var htmlSource = File(assetsDir, "index.html").takeIf { it.isFile }
                ?: File(projStage, "www/index.html").takeIf { it.isFile }
                ?: rootIndex
            var mode = "native"
            var pkg = validPackageName(args.optString("package"), "com.muyun.webapp")
            if (!manifestFile.isFile) {
                if (htmlSource != null) {
                    mode = "web"
                    // 根目录下的 Web 资源（html/js/css/图片等）一并放入 assets，避免引用路径失效
                    val webExts = setOf("html", "htm", "css", "js", "mjs", "json", "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "woff", "woff2", "ttf", "mp3", "mp4", "wav")
                    projStage.listFiles()?.filter { it.isFile && it.extension.lowercase() in webExts }?.forEach { f ->
                        val dst = File(assetsDir, f.name)
                        if (!dst.exists()) runCatching { f.copyTo(dst, overwrite = false) }
                    }
                    val idx = File(assetsDir, "index.html")
                    if (!idx.isFile) runCatching { htmlSource.copyTo(idx, overwrite = true) }
                    manifestFile.writeText(webViewManifest(pkg, appName), Charsets.UTF_8)
                    val activity = File(projStage, "src/${pkg.replace('.', '/')}/MainActivity.java")
                    activity.parentFile?.mkdirs()
                    activity.writeText(webViewActivityJava(pkg), Charsets.UTF_8)
                } else {
                    val hasJava = File(projStage, "src").walkTopDown().any { it.isFile && it.name.endsWith(".java") }
                    mode = if (hasJava) "native-manifest" else "scaffold"
                    if (hasJava) {
                        pkg = validPackageName(args.optString("package"), "com.muyun.app")
                        manifestFile.writeText(helloManifest(pkg, appName), Charsets.UTF_8)
                    } else {
                        pkg = validPackageName(args.optString("package"), "com.muyun.oneapp")
                        manifestFile.writeText(helloManifest(pkg, appName), Charsets.UTF_8)
                        val activity = File(projStage, "src/${pkg.replace('.', '/')}/MainActivity.java")
                        activity.parentFile?.mkdirs()
                        activity.writeText(helloActivityJava(pkg, appName), Charsets.UTF_8)
                    }
                }
            } else if (htmlSource != null && !File(assetsDir, "index.html").isFile) {
                // 原生项目自带 WebView 资源但只放了根 index.html：补到 assets/index.html
                mode = "native+web"
                runCatching { htmlSource.copyTo(File(assetsDir, "index.html"), overwrite = true) }
            }

            // 3) 输出目录：默认 应用/<项目名>/（APK 分类），显式目录则放该目录；scoped 沙盒项目输出到当前项目根
            val outDir = when {
                scopedBase != null -> scopedBase
                else -> sources.firstOrNull()?.takeIf { DevWorkspace.relPathOf(root, it).startsWith("应用/") || explicitDirRaw.isNotBlank() }
                    ?: File(root, "应用/$projectName")
            }
            outDir.mkdirs()
            val apkOut = File(outDir, apkName)
            outFile = apkOut
            val stageRel = DevWorkspace.relPathOf(root, projStage)
            val outRel = DevWorkspace.relPathOf(root, apkOut)
            val shEscape: (String) -> String = { it.replace("'", "'\\''") }
            val script = """
                set -e
                SDK=/root/android/sdk
                BT=${'§'}(ls -d ${'§'}SDK/build-tools/* 2>/dev/null | sort -V | tail -n 1)
                PLATJAR=${'§'}(ls -d ${'§'}SDK/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1)
                [ -x "${'§'}BT/aapt2" ] || { echo "APK_BUILD_ERROR: 未找到 android build-tools/aapt2（请确认 android 环境已安装：env_install env=android）"; exit 2; }
                [ -f "${'§'}PLATJAR" ] || { echo "APK_BUILD_ERROR: 未找到 android.jar（platforms/android-*）"; exit 2; }
                # v0.1.87：当前 build-tools 的 aapt2/zipalign 若与手机 CPU 架构不匹配（Exec format error），自动回退到 /opt/android-arm-tools 的 ARM 静态工具
                AAPT2="${'§'}BT/aapt2"
                if ! "${'§'}AAPT2" version >/dev/null 2>&1; then
                  ALT_AAPT2=${'§'}(find /opt/android-arm-tools -type f -name aapt2 2>/dev/null | head -n 1)
                  if [ -n "${'§'}ALT_AAPT2" ] && "${'§'}ALT_AAPT2" version >/dev/null 2>&1; then AAPT2="${'§'}ALT_AAPT2"; fi
                fi
                "${'§'}AAPT2" version >/dev/null 2>&1 || { echo "APK_BUILD_ERROR: aapt2 无法执行（当前 build-tools 与手机 CPU 架构不匹配）。请重试 env_install env=android 安装 ARM 版 build-tools 后再调用 apk_build"; exit 3; }
                ZIPALIGN="${'§'}BT/zipalign"
                if ! "${'§'}ZIPALIGN" 2>&1 | grep -qi "zipalign\\|Zip alignment"; then
                  ALT_ZIP=${'§'}(find /opt/android-arm-tools -type f -name zipalign 2>/dev/null | head -n 1)
                  if [ -n "${'§'}ALT_ZIP" ]; then ZIPALIGN="${'§'}ALT_ZIP"; fi
                fi
                echo "aapt2: ${'§'}AAPT2 (${'§'}("${'§'}AAPT2" version 2>&1 | head -n 1))"
                echo "zipalign: ${'§'}ZIPALIGN"
                PROJ='/root/workspace/${shEscape(stageRel)}'
                OUT_APK='/root/workspace/${shEscape(outRel)}'
                BUILD="/tmp/muyun_apk_build_${'§'}${'§'}"
                rm -rf "${'§'}BUILD"; mkdir -p "${'§'}BUILD/gen" "${'§'}BUILD/classes" "${'§'}BUILD/dex"
                echo "== [1/5] 编译资源 aapt2 compile =="
                HAS_RES=0
                if [ -d "${'§'}PROJ/res" ] && find "${'§'}PROJ/res" -type f 2>/dev/null | grep -q .; then
                  "${'§'}AAPT2" compile --dir "${'§'}PROJ/res" -o "${'§'}BUILD/res.zip"
                  HAS_RES=1
                fi
                echo "== [2/5] 链接资源与 Manifest aapt2 link =="
                ASSET_OPT=""
                [ -d "${'§'}PROJ/assets" ] && ASSET_OPT="-A ${'§'}PROJ/assets"
                if [ "${'§'}HAS_RES" = "1" ]; then
                  "${'§'}AAPT2" link -I "${'§'}PLATJAR" --manifest "${'§'}PROJ/AndroidManifest.xml" -o "${'§'}BUILD/base.apk" --java "${'§'}BUILD/gen" --min-sdk-version 26 --target-sdk-version 33 --auto-add-overlay ${'§'}ASSET_OPT "${'§'}BUILD/res.zip"
                else
                  "${'§'}AAPT2" link -I "${'§'}PLATJAR" --manifest "${'§'}PROJ/AndroidManifest.xml" -o "${'§'}BUILD/base.apk" --java "${'§'}BUILD/gen" --min-sdk-version 26 --target-sdk-version 33 --auto-add-overlay ${'§'}ASSET_OPT
                fi
                echo "== [3/5] 编译 Java javac =="
                find "${'§'}BUILD/gen" "${'§'}PROJ/src" -name "*.java" 2>/dev/null > "${'§'}BUILD/sources.txt" || true
                if [ -s "${'§'}BUILD/sources.txt" ]; then
                  javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath "${'§'}PLATJAR" -d "${'§'}BUILD/classes" @"${'§'}BUILD/sources.txt"
                  find "${'§'}BUILD/classes" -name "*.class" > "${'§'}BUILD/classes.txt"
                  echo "== [4/5] 转换 DEX d8 =="
                  "${'§'}BT/d8" --release --lib "${'§'}PLATJAR" --min-api 26 --output "${'§'}BUILD/dex" @"${'§'}BUILD/classes.txt"
                  if command -v zip >/dev/null 2>&1; then
                    (cd "${'§'}BUILD/dex" && zip -q "${'§'}BUILD/base.apk" classes.dex)
                  else
                    jar -uf "${'§'}BUILD/base.apk" -C "${'§'}BUILD/dex" classes.dex
                  fi
                else
                  echo "（无 Java 源码，生成纯资源 APK）"
                fi
                echo "== [5/5] 对齐并签名 zipalign / apksigner =="
                "${'§'}ZIPALIGN" -f 4 "${'§'}BUILD/base.apk" "${'§'}BUILD/aligned.apk"
                KS=/root/.android/debug.keystore
                if [ ! -f "${'§'}KS" ]; then
                  mkdir -p /root/.android
                  keytool -genkeypair -keystore "${'§'}KS" -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1 || true
                fi
                "${'§'}BT/apksigner" sign --ks "${'§'}KS" --ks-pass pass:android --key-pass pass:android --out "${'§'}BUILD/signed.apk" "${'§'}BUILD/aligned.apk"
                mkdir -p "$(dirname "${'§'}OUT_APK")"
                cp -f "${'§'}BUILD/signed.apk" "${'§'}OUT_APK"
                # v0.1.88：交付前校验签名与 Manifest/资源可被 aapt2 解析，杜绝交付「签名成功但系统无法解析」的坏 APK
                if ! "${'§'}BT/apksigner" verify --min-sdk-version 26 "${'§'}OUT_APK" >/dev/null 2>&1; then
                  echo "APK_BUILD_ERROR: 签名校验失败（apksigner verify）"; rm -f "${'§'}OUT_APK"; exit 4
                fi
                if ! "${'§'}AAPT2" dump badging "${'§'}OUT_APK" > "${'§'}BUILD/badging.txt" 2>&1; then
                  echo "APK_BUILD_ERROR: aapt2 无法解析生成的 APK（Manifest/资源异常）"; cat "${'§'}BUILD/badging.txt"; rm -f "${'§'}OUT_APK"; exit 4
                fi
                if ! grep -q "^package: name=" "${'§'}BUILD/badging.txt"; then
                  echo "APK_BUILD_ERROR: APK 缺少有效 Manifest（package 信息）"; cat "${'§'}BUILD/badging.txt"; rm -f "${'§'}OUT_APK"; exit 4
                fi
                echo "APK_BUILD_SUCCESS ${'§'}OUT_APK"
                ls -l "${'§'}OUT_APK"
            """.trimIndent().replace('§', '$')
            val scriptFile = File(stageRoot, "build.sh")
            scriptFile.writeText(script, Charsets.UTF_8)
            val cmd = "sh \"/root/workspace/${DevWorkspace.relPathOf(root, scriptFile)}\""
            var res = DevEnvironment.call(context, root, "android", cmd, onOutput = onOutput, timeoutSec = 600L)
            // v0.1.93（修复截图 aapt2 架构不匹配反复失败）：首次失败且命中 Exec format/架构错误时，
            // 自动在容器内修复 ARM build-tools 并重跑一次（不要求模型再手动 env_install）
            val archBroken = !res.ok && (res.message.contains("aapt2 无法执行") ||
                res.message.contains("Exec format error") || res.message.contains("cannot execute binary file"))
            if (archBroken) {
                runCatching { onOutput("检测到 aapt2 架构不匹配，自动修复 ARM build-tools 后重试…") }
                val repaired = DevEnvironment.repairAndroidArmTools(context, root)
                if (repaired.ok) {
                    runCatching { apkOut.delete() }
                    res = DevEnvironment.call(context, root, "android", cmd, onOutput = onOutput, timeoutSec = 600L)
                }
            }
            val built = apkOut.isFile && apkOut.length() > 0L
            if (res.ok && built) {
                val rel = DevWorkspace.relPathOf(root, apkOut)
                val tail = res.message.takeLast(2600)
                val whereHint = if (scopedBase != null) {
                    "当前项目目录（Mychangwu/$rel）"
                } else {
                    "开发沙盒 → 应用"
                }
                DevToolResult(
                    ok = true, tool = tool, title = title,
                    detail = "$projectName · $apkName（${DevWorkspace.sizeLabel(apkOut.length())}）",
                    output = "APK 构建成功（模式：$mode，合并源码文件 $sourceCount 个，包名 $pkg）\n" +
                        "交付 APK：$rel（已用调试密钥签名，可直接安装运行）\n" +
                        "安装：点击下方交付文件卡片，或到 $whereHint 查看；需要重新构建可修改源码后再次调用 apk_build。\n\n" +
                        "构建日志（尾部）：\n$tail",
                    files = listOf(rel),
                    log = res.message,
                )
            } else {
                if (apkOut.exists()) runCatching { apkOut.delete() }
                DevToolResult(
                    ok = false, tool = tool, title = title,
                    detail = "$projectName · 构建失败",
                    output = "APK 构建失败（模式：$mode，包名 $pkg）：\n" + res.message.takeLast(4200) +
                        "\n\n请根据报错修正源码/Manifest（package、Java 语法、资源 XML）后重新调用 apk_build；常见原因：aapt2 资源/Manifest 错误、javac 编译错误。" +
                        "\n若日志出现 Exec format error / cannot execute binary file，说明容器内 build-tools 二进制与当前设备 CPU 架构不匹配（arm64 需 ARM 版 aapt2/zipalign）：请重试 env_install env=android 补齐 ARM 工具，或改用 env_call name=android 的 gradle 构建。",
                    log = res.message,
                )
            }
        } catch (e: Exception) {
            runCatching { outFile?.delete() }
            DevToolResult(false, tool, title, projectName, "APK 构建异常：${e.message ?: "未知错误"}")
        } finally {
            runCatching { stageRoot.deleteRecursively() }
        }
    }

    private fun resolveAnyFile(root: File, raw: String, project: String): File? {
        val p = UserPath.normalize(raw)
        if (p.isBlank()) return null
        if (UserPath.isAbsoluteLike(p)) {
            val shared = resolveSharedFile(root, p)
            if (shared != null && shared.exists() && shared.canRead()) return shared
            // 绝对路径可能直接落在 Mychangwu 子目录但 canonical 校验失败时，回退按工作区相对路径探测
            val rel = p.substringAfter("/${DevWorkspace.ROOT_NAME}/", "").ifBlank { p.trimStart('/') }
            return resolveExisting(root, rel, project)
                ?: shared?.takeIf { it.exists() }
        }
        return resolveExisting(root, p, project)
    }

    /**
     * v0.1.80（自检报告 P2-2）：分析 /data/app 等应用私有目录 APK 时，先经 Shizuku/Root 复制一份到工作区临时目录，
     * 返回（可读取路径, 需清理的临时文件）；已可直读或复制失败则原样返回。
     */
    private fun stagePrivateAppFile(context: Context?, root: File, rawPath: String): Pair<String, File?> {
        val raw = UserPath.normalize(rawPath)
        if (raw.isEmpty()) return rawPath to null
        val privatePath = raw.startsWith("/data/") || raw.startsWith("/apex/") || raw.startsWith("/system/") || raw.startsWith("/vendor/")
        if (!privatePath) return rawPath to null
        val src = File(raw)
        if (src.isFile && src.canRead()) return rawPath to null
        if (context == null) return rawPath to null
        return runCatching {
            val safe = DevWorkspace.sanitizeSegment(raw.substringAfterLast('/').ifBlank { "private_apk" }).take(48)
            val dir = File(root, "其他/临时分析").apply { mkdirs() }
            val dst = File(dir, "auto_${System.currentTimeMillis()}_$safe")
            val r = PrivilegedShell.run(context, "cp \"$raw\" \"${dst.absolutePath}\"", "auto", 20_000L)
            if (r.ok && dst.isFile && dst.length() > 0) dst.absolutePath to dst else rawPath to null
        }.getOrDefault(rawPath to null)
    }

    private fun sharedWriteDenied(context: Context?): String? =
        if (context != null && runCatching { PhoneControl.hasAllFilesAccess(context) }.getOrDefault(false)) null
        else "写入共享存储需要「所有文件访问权限」：请到 设置 → 设备控制与权限 授权后重试（或写入 Mychangwu 相对路径）"

    private fun writeFileImpl(
        root: File,
        tool: String,
        title: String,
        rawPath: String,
        project: String,
        context: Context?,
        content: String,
        append: Boolean,
        scopedBase: File? = null,
        allowOutside: Boolean = false,
    ): DevToolResult {
        val abs = scopedBase == null && isAbsoluteLike(rawPath)
        val target: File
        val rel: String
        val shownRel: String
        if (scopedBase != null) {
            val (resolved, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
            if (err != null) return err
            target = resolved!!
            rel = scopedFileRef(root, scopedBase, target)
            shownRel = ProjectWorkspace.displayRel(scopedBase, target)
        } else if (abs) {
            sharedWriteDenied(context)?.let { return DevToolResult(false, tool, title, rawPath, it) }
            target = resolveSharedFile(root, rawPath)
                ?: return DevToolResult(false, tool, title, rawPath, "路径不合法或超出可访问范围（禁止 Android/data、Android/obb）：$rawPath")
            rel = target.absolutePath
            shownRel = rel
        } else {
            target = DevWorkspace.resolveTarget(root, rawPath, project)
                ?: return DevToolResult(false, tool, title, rawPath, "路径不合法或超出工作区：$rawPath")
            rel = DevWorkspace.relPathOf(root, target)
            shownRel = rel
        }
        val existedBefore = target.exists()
        val oldText = if (existedBefore) runCatching {
            if (target.length() <= 2_000_000L) target.readText() else null
        }.getOrNull() else null
        val writeOk = if (scopedBase != null) runCatching {
            target.parentFile?.mkdirs()
            if (append) target.appendText(content, Charsets.UTF_8) else target.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false) else if (abs) runCatching {
            target.parentFile?.mkdirs()
            if (append) target.appendText(content, Charsets.UTF_8) else target.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false) else DevWorkspace.writeResolved(target, content, append)
        if (!writeOk) {
            return DevToolResult(false, tool, title, rawPath, "写入失败（磁盘空间或权限不足）：$rawPath")
        }
        val cat = when {
            scopedBase != null -> "当前工作目录"
            abs -> "共享存储"
            else -> DevCategories.firstOrNull { rel.startsWith(it.dir + "/") }?.label ?: "其他"
        }
        val action = if (append) {
            if (existedBefore) "已追加 $shownRel" else "已新建并写入 $shownRel"
        } else {
            "已写入 $shownRel"
        }
        val combinedForCheck = if (append) ((oldText ?: "") + content) else content
        val warnItems = if (combinedForCheck.length <= 600_000) contentWarningItems(target.name, combinedForCheck) else emptyList()
        val warn = contentWarningText(warnItems)
        val lineCount = if (content.isEmpty()) 0 else content.count { it == '\n' } + if (content.endsWith('\n')) 0 else 1
        val (addedChars, removedChars) = when {
            append -> content.length to 0
            oldText != null -> DiffStats.between(oldText, content)
            else -> content.length to 0
        }
        val previewRef = if (abs || rel.startsWith("/")) "" else rel.takeIf {
            DevWorkspace.previewKind(target.name) in setOf("web", "image", "svg", "java", "codeui", "xml", "markdown")
        }.orEmpty()
        return DevToolResult(
            ok = true, tool = tool, title = title, detail = shownRel,
            output = "$action\n变更：新增 $addedChars 字 · 删减 $removedChars 字\n分类：$cat · 大小：${DevWorkspace.sizeLabel(target.length())} · 本次 ${content.length} 字符 · 共 $lineCount 行\n位置：${target.absolutePath}$warn",
            files = listOf(rel),
            previewFile = previewRef,
            addedChars = addedChars,
            removedChars = removedChars,
            warnings = warnItems,
        )
    }

    private fun editFileImpl(
        root: File,
        tool: String,
        title: String,
        rawPath: String,
        project: String,
        context: Context?,
        args: JSONObject,
        scopedBase: File? = null,
        allowOutside: Boolean = false,
    ): DevToolResult {
        if (rawPath.isBlank()) return DevToolResult(false, tool, title, "", "edit_file 需要 path 参数")
        // v0.1.93：兼容模型常见驼峰/别名参数，避免报「edit_file 需要 old_string」（截图报错）
        val oldS = listOf("old_string", "oldString", "old_text", "oldText", "old", "find", "search", "from")
            .asSequence().map { args.optString(it) }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val newS = listOf("new_string", "newString", "new_text", "newText", "new", "replace", "replacement", "to", "content")
            .asSequence().map { args.optString(it) }.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (oldS.isEmpty()) {
            return DevToolResult(false, tool, title, rawPath, "edit_file 需要 old_string（要替换的原文本）与 new_string（新文本；可为空表示删除）")
        }
        val abs = scopedBase == null && isAbsoluteLike(rawPath)
        val file: File
        val shownRel: String
        if (scopedBase != null) {
            val (resolved, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowOutside = allowOutside)
            if (err != null) return err
            file = resolved!!
            if (!file.isFile) return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
            shownRel = ProjectWorkspace.displayRel(scopedBase, file)
        } else {
            file = resolveAnyFile(root, rawPath, project)
                ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
            shownRel = displayPath(root, file)
        }
        if (abs) sharedWriteDenied(context)?.let { return DevToolResult(false, tool, title, rawPath, it) }
        val oldText = runCatching { file.readText() }.getOrNull()
            ?: return DevToolResult(false, tool, title, rawPath, "读取失败（文件过大或无权限）：$rawPath")
        val occurrences = Regex(Regex.escape(oldS)).findAll(oldText).count()
        if (occurrences == 0) {
            return DevToolResult(false, tool, title, shownRel, "未找到要替换的 old_string（请先 read_file 确认原文、缩进与换行完全一致）")
        }
        val replaceAll = args.optBoolean("replace_all", false) || args.optBoolean("replaceAll", false)
        if (occurrences > 1 && !replaceAll) {
            return DevToolResult(false, tool, title, shownRel, "old_string 匹配到 $occurrences 处，请提供更长的唯一片段或传 replace_all=true")
        }
        val newText = if (replaceAll) oldText.replace(oldS, newS) else oldText.replaceFirst(oldS, newS)
        val ok = runCatching {
            if (scopedBase != null || abs) {
                file.writeText(newText)
                true
            } else {
                DevWorkspace.writeResolved(file, newText, false)
            }
        }.getOrDefault(false)
        if (!ok) return DevToolResult(false, tool, title, rawPath, "写入失败（磁盘空间或权限不足）：$rawPath")
        val (added, removed) = DiffStats.between(oldText, newText)
        val rel = shownRel
        val fileRef = if (scopedBase != null) scopedFileRef(root, scopedBase, file) else rel
        val warnItems = contentWarningItems(file.name, newText)
        return DevToolResult(
            true, tool, title, rel,
            "已编辑 $rel（替换 $occurrences 处）\n变更：新增 $added 字 · 删减 $removed 字" + contentWarningText(warnItems),
            files = listOf(fileRef), addedChars = added, removedChars = removed,
            warnings = warnItems,
        )
    }

    /**
     * v0.1.80（自检报告 P1-1）：判定二进制文件（危险扩展名或前 4KB 含 NUL/大量控制字符），
     * read_file 遇到二进制直接拒绝并给出对应分析工具，避免整份 APK 乱码进入上下文。
     */
    private val BINARY_EXTS = setOf(
        "apk", "aab", "apks", "xapk", "dex", "so", "zip", "jar", "7z", "rar", "gz", "tgz", "tar", "bz2", "xz",
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "mp3", "mp4", "mkv", "mov", "avi", "wav", "ogg",
        "pdf", "ttf", "otf", "woff", "woff2", "class", "bin", "exe", "dll", "db", "sqlite", "wasm", "o", "a",
    )

    private fun looksBinaryFile(file: File): Boolean {
        if (file.name.substringAfterLast('.', "").lowercase() in BINARY_EXTS) return true
        return runCatching {
            FileInputStream(file).use { input ->
                val buf = ByteArray(4096)
                val n = input.read(buf)
                if (n <= 0) return@use false
                var ctrl = 0
                for (i in 0 until n) {
                    val b = buf[i].toInt() and 0xFF
                    if (b == 0) return@use true
                    if (b < 0x09 || (b in 0x0E..0x1F)) ctrl++
                }
                ctrl * 10 > n
            }
        }.getOrDefault(false)
    }

    private fun isTextFile(f: File): Boolean {
        val ext = f.name.substringAfterLast('.', "").lowercase()
        if (ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "mp3", "mp4", "apk", "so", "dex", "zip", "jar", "7z", "rar", "ttf", "woff", "bin", "class", "o", "a", "pdf")) return false
        return f.length() <= 800_000L
    }

    /** v0.1.96：scoped list_files——相对/空白路径基于当前工作目录，根外绝对路径返回 outside_workspace。 */
    private fun listScopedFiles(base: File, tool: String, title: String, args: JSONObject, allowOutside: Boolean = false): DevToolResult {
        val rawDir = firstString(args, "path", "dir", "directory", "folder").trim()
        val (dir, err) = resolveScopedOrFail(tool, title, base, rawDir, allowBlank = true, allowOutside = allowOutside)
        if (err != null) return err
        if (!dir!!.exists()) {
            return DevToolResult(false, tool, title, rawDir, "目录不存在：$rawDir（当前工作目录：${base.absolutePath}）")
        }
        if (dir.isFile) {
            val rel = ProjectWorkspace.displayRel(base, dir)
            return DevToolResult(true, tool, title, rel, "${dir.name} · ${DevWorkspace.sizeLabel(dir.length())}")
        }
        val children = runCatching { dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) }.getOrNull().orEmpty()
        val shownDir = ProjectWorkspace.displayRel(base, dir)
        val out = if (children.isEmpty()) {
            "（空目录：${shownDir.ifBlank { "." }}）"
        } else {
            children.take(200).joinToString("\n") { c ->
                val rel = ProjectWorkspace.displayRel(base, c)
                if (c.isDirectory) "$rel/ · 目录" else "$rel · ${DevWorkspace.sizeLabel(c.length())}"
            } + if (children.size > 200) "\n…（共 ${children.size} 项，已显示前 200 项）" else ""
        }
        return DevToolResult(
            true, tool, title, shownDir.ifBlank { base.absolutePath },
            "当前工作目录 ${base.absolutePath}${if (shownDir.isNotBlank()) " / $shownDir" else ""}（${children.size} 项）：\n$out",
        )
    }

    private fun searchFilesImpl(root: File, tool: String, title: String, args: JSONObject, scopedBase: File? = null, allowOutside: Boolean = false): DevToolResult {
        val query = args.optString("query").ifBlank { args.optString("pattern") }.trim()
        if (query.isBlank()) return DevToolResult(false, tool, title, "", "search_files 需要 query 参数")
        val rawPath = args.optString("path").trim()
        val max = args.optInt("limit", args.optInt("max_results", 40)).coerceIn(1, 120)
        val baseDir: File = if (scopedBase != null) {
            val (dir, err) = resolveScopedOrFail(tool, title, scopedBase, rawPath, allowBlank = true, allowOutside = allowOutside)
            if (err != null) return err
            dir!!
        } else when {
            rawPath.isNotBlank() && isAbsoluteLike(rawPath) ->
                resolveSharedFile(root, rawPath) ?: return DevToolResult(false, tool, title, rawPath, "路径不合法或超出可访问范围：$rawPath")
            rawPath.isNotBlank() -> {
                val project = args.optString("project").trim()
                DevWorkspace.resolveTarget(root, rawPath, project)?.takeIf { it.exists() }
                    ?: File(root, rawPath).takeIf { it.exists() }
                    ?: return DevToolResult(false, tool, title, rawPath, "路径不存在：$rawPath")
            }
            else -> root
        }
        if (!baseDir.exists()) return DevToolResult(false, tool, title, rawPath, "路径不存在：$rawPath")
        val files = ArrayList<File>()
        val skipDirs = setOf(".git", "build", "node_modules", "环境", "导出")
        fun walk(f: File, depth: Int) {
            if (files.size >= 1500 || depth > 12) return
            if (f.isFile) { if (isTextFile(f)) files += f; return }
            val children = runCatching { f.listFiles() }.getOrNull() ?: return
            // v0.1.81（自检第三轮 P3-A）：固定按路径排序遍历，多次搜索结果与「扫描文件数」不再随机漂移
            for (c in children.sortedBy { it.name.lowercase() }) {
                val n = c.name
                if (c.isDirectory && (n in skipDirs || n.startsWith("."))) continue
                walk(c, depth + 1)
            }
        }
        if (baseDir.isFile) { if (isTextFile(baseDir)) files += baseDir } else walk(baseDir, 0)
        fun shownPath(f: File): String =
            if (scopedBase != null) ProjectWorkspace.displayRel(scopedBase, f) else displayPath(root, f)
        files.sortBy { shownPath(it) }
        val hits = ArrayList<String>()
        var totalHits = 0
        var scanned = 0
        // v0.1.82（第四轮 P3-N1）：始终遍历全部候选文件并统计总命中数（limit 只控制展示条数），
        // 同一次搜索无论 limit 多少/第几次调用，总命中数与扫描文件数完全一致，不再出现 5 处 vs 41 处的漂移。
        for (f in files) {
            scanned++
            val lines = runCatching { f.readLines() }.getOrNull() ?: continue
            lines.forEachIndexed { idx, line ->
                if (line.contains(query, ignoreCase = true)) {
                    totalHits++
                    if (hits.size < max) {
                        hits += "${shownPath(f)}:${idx + 1}: ${line.trim().take(180)}"
                    }
                }
            }
        }
        return if (totalHits == 0) {
            DevToolResult(true, tool, title, query, "未找到包含「$query」的文本（共命中 0 处；扫描 $scanned 个文本文件，共 ${files.size} 个候选）")
        } else {
            DevToolResult(
                true, tool, title, query,
                "搜索「$query」共命中 $totalHits 处（显示前 ${hits.size} 条，limit=$max；扫描 $scanned 个文本文件，共 ${files.size} 个候选）：\n" +
                    hits.joinToString("\n"),
            )
        }
    }

    private fun systemInfoImpl(context: Context, root: File): String {
        val dm = context.resources.displayMetrics
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mem = am?.let { mi ->
            val info = android.app.ActivityManager.MemoryInfo()
            mi.getMemoryInfo(info)
            val totalMb = info.totalMem / 1024 / 1024
            val availMb = info.availMem / 1024 / 1024
            "总计 ${totalMb}MB · 可用 ${availMb}MB · 低内存=${info.lowMemory}"
        } ?: "（不可用）"
        val stat = runCatching { android.os.StatFs(root.absolutePath) }.getOrNull()
        val storage = if (stat != null) {
            val total = stat.blockCountLong * stat.blockSizeLong / 1024 / 1024
            val avail = stat.availableBlocksLong * stat.blockSizeLong / 1024 / 1024
            "工作区所在存储 总计 ${total}MB · 可用 ${avail}MB"
        } else "（不可用）"
        val rootReady = runCatching { PhoneControl.hasRoot() }.getOrDefault(false) ||
            runCatching { com.muyun.miao.core.device.ShizukuSupport.hasPermission() }.getOrDefault(false)
        val pkg = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        return buildString {
            appendLine("机型：${Build.MANUFACTURER} ${Build.MODEL}（${Build.DEVICE}）")
            appendLine("Android：${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
            appendLine("ABI：${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine("屏幕：${dm.widthPixels}×${dm.heightPixels} @ ${dm.densityDpi}dpi")
            appendLine("内存：$mem")
            appendLine("存储：$storage")
            appendLine("应用：${context.packageName} · ${pkg?.versionName ?: "?"}（${if (Build.VERSION.SDK_INT >= 28) pkg?.longVersionCode else @Suppress("DEPRECATION") pkg?.versionCode?.toLong()}）")
            appendLine("权限：所有文件访问=${runCatching { PhoneControl.hasAllFilesAccess(context) }.getOrDefault(false)} · 无障碍已授权并连接=${runCatching { PhoneControl.accessibilityEnabled(context) }.getOrDefault(false) && com.muyun.miao.core.device.MiaoAccessibilityService.instance() != null}")
            appendLine("Root=${runCatching { PhoneControl.hasRoot() }.getOrDefault(false)} · Shizuku 已授权=${runCatching { com.muyun.miao.core.device.ShizukuSupport.hasPermission() }.getOrDefault(false)}")
            appendLine("默认 Shell 可用=${rootReady}（自动模式：有 Root 先用 Root，否则 Shizuku）")
        }.trim()
    }

    /** v0.1.85：文档/散文类扩展名——Markdown 标题 `# 其余…`、代码块里的 `// ...`、结尾省略号都是正常写法。 */
    private val PROSE_DOC_EXTS = setOf("md", "markdown", "txt", "rst", "adoc", "log", "csv", "tsv")

    /** 写入内容完整性校验（v0.1.43，v0.1.57 拆成条目供交付前校验）：识别未闭合括号/省略占位/截断尾巴/HTML 不完整。 */
    private fun contentWarningItems(name: String, content: String): List<String> {
        val ext = name.substringAfterLast('.', "").lowercase()
        val trimmed = content.trimEnd()
        val warnings = mutableListOf<String>()
        // v0.1.85（修复「md 等文档无法交付」）：省略占位/截断尾巴检查只针对代码/配置/页面类文件；
        // md/txt 等文档正文里的「…」「其余/省略」以及代码块中的 `// ...` 属于正常内容，
        // 此前被误判为「未写完」→ 交付校验拦截 → 文档文件无法挂到交付卡片。
        if (ext !in PROSE_DOC_EXTS) {
            if (trimmed.endsWith("...") || trimmed.endsWith("…") || trimmed.endsWith("//...") || trimmed.endsWith("/* ...")) {
                warnings += "内容末尾含省略标记"
            }
            if (CONTENT_OMIT_MARKER.containsMatchIn(content)) {
                warnings += "含省略/待补全占位"
            }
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
        if (ext in setOf("html", "htm") && trimmed.isNotEmpty()) {
            val low = trimmed.lowercase()
            if (trimmed.length > 40 && (!low.contains("<html") || !low.contains("</html>"))) {
                warnings += "HTML 文档结构不完整（缺少 <html>…</html> 闭合）"
            } else if (trimmed.length > 40 && !trimmed.endsWith(">")) {
                warnings += "HTML 末尾不是闭合标签"
            }
        }
        return warnings
    }

    private fun contentWarningText(items: List<String>): String {
        if (items.isEmpty()) return ""
        return "\n内容校验：⚠ ${items.joinToString("；")} —— 文件可能未写完或被截断，请立即用 append_file 追加剩余完整内容（或重新 write_file 完整内容），并用 read_file 校验；校验通过前不要输出完成总结。"
    }

    /** v0.1.96：scoped run——pwd/ls/cat/echo/mkdir/rm 与文件预览全部以当前工作目录为基准，根外绝对路径返回 outside_workspace。 */
    private fun runScopedSandbox(
        root: File,
        base: File,
        tool: String,
        title: String,
        rawPath: String,
        args: JSONObject,
        context: Context? = null,
        onOutput: (String) -> Unit = {},
        allowOutside: Boolean = false,
    ): DevToolResult {
        if (rawPath.isNotBlank()) {
            val (file, err) = resolveScopedOrFail(tool, title, base, rawPath, allowOutside = allowOutside)
            if (err != null) return err
            val runFile = file ?: return DevToolResult(false, tool, title, rawPath, "要运行的文件不存在：$rawPath")
            if (!runFile.exists()) {
                return DevToolResult(false, tool, title, rawPath, "要运行的文件不存在：$rawPath（当前工作目录：${base.absolutePath}）")
            }
            val rel = ProjectWorkspace.displayRel(base, runFile)
            val ref = scopedFileRef(root, base, runFile)
            val previewRef = if (ref.startsWith("/")) "" else ref
            val kind = DevWorkspace.previewKind(runFile.name)
            return when (kind) {
                "web" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "沙盒已载入 $rel（HTML/CSS/JS 在 WebView 中运行）\n大小：${DevWorkspace.sizeLabel(runFile.length())}\n点击「交付文件」卡片即可打开预览。",
                    files = listOf(ref), previewFile = previewRef,
                )
                "image", "svg" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已打开图片预览 $rel\n大小：${DevWorkspace.sizeLabel(runFile.length())}",
                    files = listOf(ref), previewFile = previewRef,
                )
                "java" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 Java 实时预览 $rel（解析界面布局/控件并在内置 WebView 渲染；无界面类显示类结构）。\n大小：${DevWorkspace.sizeLabel(runFile.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(ref), previewFile = previewRef,
                )
                "codeui" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入多语言实时 UI 预览 $rel（支持 Python / C / C++ / C# / Kotlin 常见 GUI 框架解析并渲染界面；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(runFile.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(ref), previewFile = previewRef,
                )
                "xml" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 XML 实时预览 $rel（Android 布局渲染手机界面，普通 XML 显示标签结构；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(runFile.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(ref), previewFile = previewRef,
                )
                "markdown" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 Markdown 实时预览 $rel（标题/列表/表格/代码排版；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(runFile.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(ref), previewFile = previewRef,
                )
                "text" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已读取 $rel（${DevWorkspace.sizeLabel(runFile.length())}）：\n" + DevWorkspace.readText(runFile, 1500),
                )
                else -> DevToolResult(false, tool, title, rel, "该文件类型不支持在沙盒中运行：$rel")
            }
        }
        val command = args.optString("command").ifBlank { args.optString("cmd") }.trim()
        if (command.isBlank()) {
            return DevToolResult(false, tool, title, "（缺少 path / command）", "run 需要 path（运行已有文件）或 command（mkdir/ls/cat/echo/pwd/rm）")
        }
        val detail = command.replace("\n", " ").take(120)
        val cmdOne = command.trim()
        val anyHead = cmdOne.split(Regex("\\s+")).firstOrNull()?.lowercase().orEmpty()
        val hasShellSyntax = Regex("[|;&`]|\\$\\(").containsMatchIn(cmdOne) ||
            (anyHead != "echo" && Regex("[<>]").containsMatchIn(cmdOne))
        fun runViaLite(): DevToolResult? {
            val ctx = context ?: return null
            val baseCanon = runCatching { base.canonicalFile }.getOrNull()
            val rootCanon = runCatching { root.canonicalFile }.getOrNull()
            val containerDir = if (baseCanon != null && rootCanon != null && baseCanon.path.startsWith(rootCanon.path.trimEnd(File.separatorChar) + File.separator)) {
                val rel = baseCanon.path.removePrefix(rootCanon.path.trimEnd(File.separatorChar)).trim('/')
                if (rel.isBlank()) "/root/workspace" else "/root/workspace/$rel"
            } else {
                "/root/workspace"
            }
            val wrapped = if (containerDir == "/root/workspace") cmdOne else "cd \"$containerDir\" && ($cmdOne)"
            val res = runCatching {
                DevEnvironment.call(ctx, root, "lite", wrapped, onOutput = onOutput, timeoutSec = 120L)
            }.getOrNull() ?: return null
            val rawOut = res.message.trim().ifBlank { if (res.ok) "（命令执行完成，无输出）" else "命令执行失败" }
            val out = if (rawOut.length > 12000) rawOut.takeLast(12000) + "\n…（输出过长已截断）" else rawOut
            return DevToolResult(res.ok, tool, title, detail, out, log = rawOut.takeLast(6000))
        }
        if (hasShellSyntax) {
            runViaLite()?.let { return it }
            val escaped = cmdOne.replace("\\", "\\\\").replace("\"", "\\\"")
            return DevToolResult(
                false, tool, title, detail,
                "内置 run 仅支持单条基础命令（ls/cat/echo/mkdir/rm/pwd），当前环境无法转交容器执行。\n" +
                    "请改用 env_call name=lite command=\"$escaped\"（支持管道/重定向/多命令）；或拆成多条单条内置命令。",
            )
        }
        val parts = cmdOne.split(Regex("\\s+")).filter { it.isNotBlank() }
        val head = parts.firstOrNull()?.lowercase().orEmpty()
        val rest = parts.drop(1)
        fun lastArg(): String? = rest.lastOrNull { !it.startsWith("-") }?.trim()?.trim('"')?.trim('\'')
        fun lsLine(f: File): String {
            val rel = ProjectWorkspace.displayRel(base, f)
            return if (f.isDirectory) "$rel/ · 目录" else "$rel · ${DevWorkspace.sizeLabel(f.length())}"
        }
        return when (head) {
            "pwd" -> DevToolResult(true, tool, title, detail, base.absolutePath)
            "ls", "dir" -> {
                val target = lastArg()
                if (target.isNullOrBlank()) {
                    val children = runCatching { base.listFiles()?.toList() }.getOrNull().orEmpty()
                        .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                    val out = if (children.isEmpty()) "（工作目录为空：${base.absolutePath}）" else "工作目录 ${base.absolutePath}：\n" + children.joinToString("\n") { lsLine(it) }
                    DevToolResult(true, tool, title, detail, out)
                } else {
                    val (dir, err) = resolveScopedOrFail(tool, title, base, target, allowOutside = allowOutside)
                    if (err != null) return err
                    val dirFile = dir ?: return DevToolResult(false, tool, title, detail, "目录不存在：$target")
                    when {
                        !dirFile.exists() -> DevToolResult(false, tool, title, detail, "目录不存在：$target（当前工作目录：${base.absolutePath}）")
                        dirFile.isFile -> DevToolResult(true, tool, title, detail, "${dirFile.name} · ${DevWorkspace.sizeLabel(dirFile.length())}")
                        else -> {
                            val children = runCatching { dirFile.listFiles()?.toList() }.getOrNull().orEmpty()
                                .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
                            DevToolResult(
                                true, tool, title, detail,
                                if (children.isEmpty()) "（目录为空：${ProjectWorkspace.displayRel(base, dirFile)}）"
                                else children.joinToString("\n") { lsLine(it) },
                            )
                        }
                    }
                }
            }
            "mkdir" -> {
                val target = lastArg() ?: return DevToolResult(false, tool, title, detail, "mkdir 需要目录路径")
                val (dir, err) = resolveScopedOrFail(tool, title, base, target, allowOutside = allowOutside)
                if (err != null) return err
                val dirFile = dir ?: return DevToolResult(false, tool, title, detail, "目录路径不合法：$target")
                if (dirFile.exists() && !dirFile.isDirectory) return DevToolResult(false, tool, title, detail, "目标已存在且不是目录：$target")
                if (!dirFile.exists() && !dirFile.mkdirs()) return DevToolResult(false, tool, title, detail, "目录路径不合法或无法创建：$target")
                DevToolResult(true, tool, title, detail, "已创建目录 ${ProjectWorkspace.displayRel(base, dirFile)}")
            }
            "cat", "type" -> {
                val target = lastArg() ?: return DevToolResult(false, tool, title, detail, "cat 需要文件路径")
                val (file, err) = resolveScopedOrFail(tool, title, base, target, allowOutside = allowOutside)
                if (err != null) return err
                val catFile = file ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                if (!catFile.isFile) return DevToolResult(false, tool, title, detail, "文件不存在：$target（当前工作目录：${base.absolutePath}）")
                if (looksBinaryFile(catFile)) {
                    return DevToolResult(false, tool, title, detail, "不能按文本读取二进制文件：$target（${DevWorkspace.sizeLabel(catFile.length())}）。APK 请用 apk_info/apk_analyze。")
                }
                DevToolResult(true, tool, title, detail, DevWorkspace.readText(catFile, 6000).ifBlank { "（空文件）" })
            }
            "echo" -> {
                val gt = command.indexOf('>')
                if (gt < 0) {
                    DevToolResult(true, tool, title, detail, command.removePrefix("echo").trim().trim('"'))
                } else {
                    val text = command.substringAfter("echo").substringBefore('>').trim().trim('"').trim('\'')
                    val target = command.substring(gt + 1).trim().trim('"').trim('\'')
                    val (file, err) = resolveScopedOrFail(tool, title, base, target, allowOutside = allowOutside)
                    if (err != null) return err
                    val outFile = file ?: return DevToolResult(false, tool, title, detail, "目标路径不合法：$target")
                    val ok = runCatching {
                        outFile.parentFile?.mkdirs()
                        outFile.writeText(text + "\n", Charsets.UTF_8)
                        true
                    }.getOrDefault(false)
                    if (!ok) return DevToolResult(false, tool, title, detail, "目标路径不合法或无法写入：$target")
                    val rel = ProjectWorkspace.displayRel(base, outFile)
                    DevToolResult(true, tool, title, detail, "已写入 $rel", files = listOf(scopedFileRef(root, base, outFile)))
                }
            }
            "rm", "del" -> {
                val target = lastArg() ?: return DevToolResult(false, tool, title, detail, "rm 需要文件路径")
                val (file, err) = resolveScopedOrFail(tool, title, base, target, allowOutside = allowOutside)
                if (err != null) return err
                val rmFile = file ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                if (!rmFile.exists()) return DevToolResult(false, tool, title, detail, "文件不存在：$target（当前工作目录：${base.absolutePath}）")
                val baseCanon = runCatching { base.canonicalFile }.getOrNull()
                val fileCanon = runCatching { rmFile.canonicalFile }.getOrNull()
                if (baseCanon != null && fileCanon == baseCanon) {
                    return DevToolResult(false, tool, title, detail, "rm 不能删除当前工作目录根：$target")
                }
                val rel = ProjectWorkspace.displayRel(base, rmFile)
                val ok = runCatching { if (rmFile.isDirectory) rmFile.deleteRecursively() else rmFile.delete() }.getOrDefault(false)
                DevToolResult(ok, tool, title, detail, if (ok) "已删除 $rel" else "删除失败：$rel")
            }
            else -> {
                runViaLite()?.let { return it }
                DevToolResult(
                    ok = false, tool = tool, title = title, detail = detail,
                    output = "内置运行器（run）仅支持单条基础命令：pwd / ls / cat / echo（> 写入）/ mkdir / rm 与 HTML/JS/CSS 预览；当前命令「$head」不支持。\n" +
                        "请在真实 Alpine 容器内执行：env_call name=lite command=\"$cmdOne\"（lite 默认就绪，支持管道/重定向/多命令）。",
                )
            }
        }
    }

    private fun runInSandbox(
        root: File,
        tool: String,
        title: String,
        rawPath: String,
        project: String,
        args: JSONObject,
        context: Context? = null,
        onOutput: (String) -> Unit = {},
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
                "xml" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 XML 实时预览 $rel（Android 布局渲染手机界面，普通 XML 显示标签结构；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(file.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(rel), previewFile = rel,
                )
                "markdown" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已载入 Markdown 实时预览 $rel（标题/列表/表格/代码排版；文件改动自动刷新）。\n大小：${DevWorkspace.sizeLabel(file.length())}\n点击「交付文件」卡片可打开预览。",
                    files = listOf(rel), previewFile = rel,
                )
                "text" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已读取 $rel（${DevWorkspace.sizeLabel(file.length())}）：\n" + DevWorkspace.readText(file, 1500),
                )
                else -> DevToolResult(false, tool, title, rel, "该文件类型不支持在沙盒中运行：$rel")
            }
        }
        // 2) run command：极简内置命令解释器（v0.1.80：路径归一、管道/多命令明确提示、不再静默返回空）
        val command = args.optString("command").ifBlank { args.optString("cmd") }.trim()
        if (command.isBlank()) {
            return DevToolResult(false, tool, title, "（缺少 path / command）", "run 需要 path（运行已有文件）或 command（mkdir/ls/cat/echo/pwd/rm）")
        }
        val detail = command.replace("\n", " ").take(120)
        val cmdOne = command.trim()
        val anyHead = cmdOne.split(Regex("\\s+")).firstOrNull()?.lowercase().orEmpty()
        // v0.1.80（自检报告 P2-1/P3-2）：管道/分号/&&/重定向（echo > 除外）直接说明不支持，并引导 env_call lite；不再提 shell_exec 内部词
        val hasShellSyntax = Regex("[|;&`]|\\$\\(").containsMatchIn(cmdOne) ||
            (anyHead != "echo" && Regex("[<>]").containsMatchIn(cmdOne))
        // v0.1.92（修复截图报错）：带管道/重定向/多命令或 sed/head/grep 等容器命令直接转交已就绪的 lite 容器执行，
        // 不再先报「不支持」再让模型重试（既减少报错卡也省 Token）；无 Context 时保留原提示。
        fun runViaLite(): DevToolResult? {
            val ctx = context ?: return null
            val res = runCatching {
                DevEnvironment.call(ctx, root, "lite", cmdOne, onOutput = onOutput, timeoutSec = 120L)
            }.getOrNull() ?: return null
            val rawOut = res.message.trim().ifBlank { if (res.ok) "（命令执行完成，无输出）" else "命令执行失败" }
            val out = if (rawOut.length > 12000) rawOut.takeLast(12000) + "\n…（输出过长已截断）" else rawOut
            return DevToolResult(
                res.ok, tool, title, detail, out,
                log = rawOut.takeLast(6000),
            )
        }
        if (hasShellSyntax) {
            runViaLite()?.let { return it }
            val escaped = cmdOne.replace("\\", "\\\\").replace("\"", "\\\"")
            return DevToolResult(
                false, tool, title, detail,
                "内置 run 仅支持单条基础命令（ls/cat/echo/mkdir/rm/pwd），当前环境无法转交容器执行。\n" +
                    "请改用 env_call name=lite command=\"$escaped\"（支持管道/重定向/多命令）；或拆成多条单条内置命令。",
            )
        }
        val parts = cmdOne.split(Regex("\\s+")).filter { it.isNotBlank() }
        val head = parts.firstOrNull()?.lowercase().orEmpty()
        val rest = parts.drop(1)
        // /root/workspace、/sdcard/Mychangwu 等常见容器/共享路径映射回工作区根；其他绝对路径明确报错而非静默空
        fun mapBuiltinPath(raw: String): Pair<String?, String?> {
            val p = raw.trim().trim('"').trim('\'')
            val rel = when {
                p == "/root/workspace" || p == "/sdcard" || p == "/sdcard/Mychangwu" || p == "/storage/emulated/0/Mychangwu" -> ""
                p.startsWith("/root/workspace/") -> p.removePrefix("/root/workspace/")
                p.startsWith("/sdcard/Mychangwu/") -> p.removePrefix("/sdcard/Mychangwu/")
                p.startsWith("/storage/emulated/0/Mychangwu/") -> p.removePrefix("/storage/emulated/0/Mychangwu/")
                p.startsWith("/") -> return null to
                    "路径「$p」不在沙盒工作区（$root），内置 run 只操作工作区（/root/workspace 等价于工作区根）。\n" +
                        "· 容器内路径请用 env_call name=lite command=\"ls $p\"；\n" +
                        "· 共享存储其他目录请用 list_files/read_file（支持 /storage/emulated/0/... 绝对路径）。"
                else -> p
            }
            return rel.trimStart('/') to null
        }
        fun listChildren(dir: File, baseRel: String): List<String> = runCatching { dir.listFiles()?.toList() }.getOrNull().orEmpty()
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name })
            .map { f ->
                val r = if (baseRel.isBlank()) f.name else "$baseRel/${f.name}"
                if (f.isDirectory) "$r/ · 目录" else "$r · ${DevWorkspace.sizeLabel(f.length())}"
            }
        return when (head) {
            "pwd" -> DevToolResult(true, tool, title, detail, root.absolutePath)
            "ls", "dir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                if (target.isNullOrBlank()) {
                    val items = listChildren(root, "")
                    DevToolResult(true, tool, title, detail, if (items.isEmpty()) "（工作区为空：${root.absolutePath}）" else "工作区 ${root.absolutePath}：\n" + items.joinToString("\n"))
                } else {
                    val (rel0, err) = mapBuiltinPath(target)
                    if (err != null) return DevToolResult(false, tool, title, detail, err)
                    val rel = rel0.orEmpty()
                    val cat = DevCategories.firstOrNull { it.key == target || it.dir == target || it.label == target }
                    if (cat != null) {
                        val files = DevWorkspace.listFiles(root, cat.key)
                        DevToolResult(true, tool, title, detail, if (files.isEmpty()) "（「${cat.label}」目录为空）" else files.joinToString("\n") { "${it.relPath} · ${DevWorkspace.sizeLabel(it.size)}" })
                    } else {
                        val dir = if (rel.isBlank()) root else File(root, rel)
                        if (!dir.exists()) {
                            DevToolResult(false, tool, title, detail, "目录不存在：$target（工作区根：${root.absolutePath}；当前顶层：${listChildren(root, "").joinToString("、") { it.substringBefore(" ·") }}）")
                        } else if (dir.isFile) {
                            DevToolResult(true, tool, title, detail, "${dir.name} · ${DevWorkspace.sizeLabel(dir.length())}")
                        } else {
                            val items = listChildren(dir, rel)
                            DevToolResult(true, tool, title, detail, if (items.isEmpty()) "（目录为空：$rel）" else items.joinToString("\n"))
                        }
                    }
                }
            }
            "mkdir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                    ?: return DevToolResult(false, tool, title, detail, "mkdir 需要目录路径")
                val (rel0, err) = mapBuiltinPath(target)
                if (err != null) return DevToolResult(false, tool, title, detail, err)
                val relArg = rel0.orEmpty().ifBlank { return DevToolResult(false, tool, title, detail, "mkdir 不能直接操作工作区根：$target") }
                val dir = DevWorkspace.mkdir(root, relArg, project)
                    ?: return DevToolResult(false, tool, title, detail, "目录路径不合法：$target")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, detail, "已创建目录 $rel")
            }
            "cat", "type" -> {
                val target = rest.lastOrNull() ?: return DevToolResult(false, tool, title, detail, "cat 需要文件路径")
                val (rel0, err) = mapBuiltinPath(target)
                if (err != null) return DevToolResult(false, tool, title, detail, err)
                val rel = rel0.orEmpty()
                if (rel.isBlank()) return DevToolResult(false, tool, title, detail, "cat 需要具体文件路径，不能是目录：$target")
                val file = File(root, rel).takeIf { it.isFile } ?: resolveExisting(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target（工作区根：${root.absolutePath}；请用 ls 查看现有文件）")
                if (looksBinaryFile(file)) {
                    return DevToolResult(false, tool, title, detail, "不能按文本读取二进制文件：$target（${DevWorkspace.sizeLabel(file.length())}）。APK 请用 apk_info/apk_analyze；压缩包清单用 env_call name=lite command=\"unzip -l /root/workspace/$rel\"。")
                }
                DevToolResult(true, tool, title, detail, DevWorkspace.readText(file, 6000).ifBlank { "（空文件）" })
            }
            "echo" -> {
                val gt = command.indexOf('>')
                if (gt < 0) {
                    DevToolResult(true, tool, title, detail, command.removePrefix("echo").trim().trim('"'))
                } else {
                    val text = command.substringAfter("echo").substringBefore('>').trim().trim('"').trim('\'')
                    val target = command.substring(gt + 1).trim().trim('"')
                    val (rel0, err) = mapBuiltinPath(target)
                    if (err != null) return DevToolResult(false, tool, title, detail, err)
                    val file = DevWorkspace.writeText(root, rel0.orEmpty().ifBlank { target }, text + "\n", project)
                        ?: return DevToolResult(false, tool, title, detail, "目标路径不合法：$target")
                    val rel = DevWorkspace.relPathOf(root, file)
                    DevToolResult(true, tool, title, detail, "已写入 $rel", files = listOf(rel))
                }
            }
            "rm", "del" -> {
                val target = rest.lastOrNull { !it.startsWith("-") } ?: return DevToolResult(false, tool, title, detail, "rm 需要文件路径")
                val (rel0, err) = mapBuiltinPath(target)
                if (err != null) return DevToolResult(false, tool, title, detail, err)
                val rel = rel0.orEmpty()
                if (rel.isBlank()) return DevToolResult(false, tool, title, detail, "rm 不能删除工作区根：$target")
                val file = File(root, rel).takeIf { it.exists() } ?: resolveExisting(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target（可先用 ls 查看；要删除整个文件请用 delete_file 或指定完整相对路径）")
                val relOut = DevWorkspace.relPathOf(root, file)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(ok, tool, title, detail, if (ok) "已删除 $relOut" else "删除失败（不能删除目录或越界路径）：$relOut")
            }
            else -> {
                // v0.1.92：sed/awk/grep/head 等容器命令自动用 lite 执行（修复截图「当前命令 sed 不支持」反复失败）
                runViaLite()?.let { return it }
                DevToolResult(
                    ok = false, tool = tool, title = title, detail = detail,
                    output = "内置运行器（run）仅支持单条基础命令：pwd / ls / cat / echo（> 写入）/ mkdir / rm 与 HTML/JS/CSS 预览；当前命令「$head」不支持。\n" +
                        "请在真实 Alpine 容器内执行：env_call name=lite command=\"$cmdOne\"（lite 默认就绪，支持管道/重定向/多命令）；" +
                        "需要 java/node/python/gradle 等请用 env_call name=compile/quick/android 等对应环境。",
                )
            }
        }
    }
}
