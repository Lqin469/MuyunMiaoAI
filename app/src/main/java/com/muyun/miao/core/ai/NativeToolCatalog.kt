// SPDX-License-Identifier: GPL-3.0
// Source reference: Aiqyll V2.22 feature/agent/domain/tool/{AgentTool,ModelProjection,ToolOutputStore}.kt (GPL-3.0)
// Modified by MuyunMiaoAI 2026-12-25: 独立实现原生 function-calling 工具目录/JSON Schema、Aiqyll 风格 ToolResult 传输 JSON 与模型投影，
//     适配本项目现有 DevSandbox 工具与 MCP 配置，未包含 Aiqyll 工具执行实现。
package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.DevSandbox
import com.muyun.miao.core.dev.DevToolResult
import com.muyun.miao.core.dev.ToolRegistry
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.model.McpToolInfo
import com.muyun.miao.core.module.BuiltinDescriptors
import com.muyun.miao.core.module.ModuleToolRegistry
import org.json.JSONArray
import org.json.JSONObject

/** 外部 MCP 工具在原生工具表里的映射（调用名 → 所属服务器与工具）。 */
data class McpToolRoute(
    val server: McpServer,
    val tool: McpToolInfo,
    val toolName: String,
)

/**
 * v0.2.03：原生工具目录（参考 Aiqyll ToolRegistry / AgentTool）：
 * - 为现有内置开发沙盒工具生成 JSON Schema，随三家协议以原生 tools 字段下发；
 * - 外部 MCP 工具也注册为原生工具（名称 mcp__<server>__<tool>），保持顺序稳定以命中 Prompt Cache；
 * - 工具执行仍复用现有 DevSandbox / ToolPolicy / 交付校验，不改变现有交付流程与 UI。
 */
object NativeToolCatalog {

    /** 内置工具一行说明（喂给原生 tools 的 description；保持精简，细节在 schema 参数描述里）。 */
    private val builtinDescriptions: Map<String, String> = mapOf(
        "write_file" to "在沙盒/工作区写入或覆盖文件（content 必须完整，不要省略）。",
        "append_file" to "向已有文件追加内容，不存在则新建；适合大文件分段写入/续写。",
        "read_file" to "读取工作区已有文件内容，可按 offset 起始行 / limit 字符数分段读取。",
        "list_files" to "列出工作区已有文件（可按 category 过滤，默认返回分类概览）。",
        "search_files" to "在工作区/共享目录按 query 搜索文本，返回 路径:行号。",
        "edit_file" to "替换已有文件中的 old_string 为 new_string（先 read_file 确认原文）。",
        "make_dir" to "在工作区创建目录。",
        "delete_file" to "删除工作区文件或目录（目录递归删除，谨慎使用）。",
        "preview" to "将 HTML/图片等文件标记为可预览产物。",
        "run" to "运行工作区文件（path 预览）或执行基础命令（command：mkdir/ls/cat/echo/pwd 等；管道自动转 lite 容器）。",
        "browse" to "内置浏览器：action=open 打开网址/搜索，action=read 读取网页正文；仅用户要求上网时使用。",
        "subagent" to "子代理：按角色（researcher/coder/reviewer/writer）独立完成子任务并返回结果。",
        "env_list" to "列出内置 Linux 开发环境（Alpine PRoot）与已安装环境/工具记录。",
        "env_check" to "检测真实 Linux 沙箱环境：容器信息、目录挂载与读写测试。",
        "env_install" to "安装可选内置环境（quick/reverse/compile/android）或下载/登记工具（url+sha256 或 path）。lite 默认就绪无需安装。",
        "env_call" to "在真实 Linux 容器内调用已安装环境/工具；name 为环境 key（lite/android/reverse/compile/quick）或已登记工具名，command 为容器内命令。",
        "env_remove" to "移除已安装环境标记或删除工具文件及记录。",
        "data_list" to "查看统一开发数据目录（环境/软件/数据/模型/配置）清单与占用。",
        "phone_files" to "查询全盘文件扫描索引：action=search 搜索手机文件，action=stats 查看统计。",
        "system_info" to "读取本机系统信息（型号/Android 版本/ABI/内存/存储/权限状态）。",
        "app_send_message" to "打开应用并按联系人发送消息（无障碍自动化）。",
        "device_ui" to "原生设备界面操作（无障碍）：屏幕/截图/点击/输入/滑动/查找文字/打开应用等。",
        "device_shell" to "执行系统 shell 命令（Root 优先，否则 Shizuku；未授权会提示）。",
        "js_run" to "用内置 Rhino 引擎运行 JavaScript（code 或 path），离线零下载。",
        "apk_build" to "将项目编译为已签名 APK（HTML→WebView 壳 / 原生 Java 项目 / 最小示例），产出可安装 app-debug.apk。",
        "apk_info" to "解析 APK 基本信息（包名/版本/权限/组件/签名摘要）。",
        "apk_analyze" to "一键深度分析 APK（包信息+ZIP 结构+DEX 统计+签名）。",
        "apk_verify" to "校验 APK 签名（v1/v2/v3）与证书 SHA-256。",
        "axml_dump" to "解析 APK 的二进制 AndroidManifest.xml。",
        "dex_info" to "解析 APK 内 classes*.dex 统计与类清单。",
        "dex_strings" to "列出 APK DEX 字符串表（可按 query 过滤）。",
        "dex_search" to "在 DEX 类名与字符串中搜索关键字。",
    )

    private class SchemaBuilder {
        private val properties = JSONObject()
        private val required = JSONArray()

        private fun add(name: String, type: String, desc: String, req: Boolean, enum: List<String>? = null, itemsType: String? = null) {
            val prop = JSONObject().put("type", type).put("description", desc)
            if (!enum.isNullOrEmpty()) prop.put("enum", JSONArray(enum))
            if (itemsType != null) prop.put("items", JSONObject().put("type", itemsType))
            properties.put(name, prop)
            if (req) required.put(name)
        }

        fun str(name: String, desc: String, req: Boolean = false, enum: List<String>? = null) = add(name, "string", desc, req, enum)
        fun int(name: String, desc: String, req: Boolean = false) = add(name, "integer", desc, req)
        fun bool(name: String, desc: String, req: Boolean = false) = add(name, "boolean", desc, req)
        fun arr(name: String, desc: String, req: Boolean = false, itemsType: String = "string") = add(name, "array", desc, req, null, itemsType)

        fun build(): JSONObject = JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("required", required)
    }

    internal fun builtinDescriptionOf(name: String): String =
        builtinDescriptions[name] ?: ToolRegistry.titleOf(name)

    internal fun builtinSchemaOf(name: String): JSONObject = schemaOf(name)

    private fun schemaOf(name: String): JSONObject {
        val b = SchemaBuilder()
        when (name) {
            "write_file" -> {
                b.str("path", "目标文件路径（项目内相对路径，如 index.html / src/Main.java）", true)
                b.str("content", "要写入的完整文件内容（不得省略）", true)
                b.str("project", "项目名（未绑定项目时可传）")
            }
            "append_file" -> {
                b.str("path", "目标文件路径", true)
                b.str("content", "要追加的完整内容", true)
                b.str("project", "项目名（可选）")
            }
            "read_file" -> {
                b.str("path", "要读取的文件路径", true)
                b.int("offset", "起始行号（可选，从 1 开始）")
                b.int("limit", "最多读取字符数（可选）")
            }
            "list_files" -> {
                b.str("category", "分类过滤（可选）")
                b.str("path", "目录路径（可选）")
            }
            "search_files" -> {
                b.str("query", "要搜索的文本（关键字/正则）", true)
                b.str("path", "搜索起始路径（可选）")
                b.int("limit", "最多返回条数（可选）")
            }
            "edit_file" -> {
                b.str("path", "要编辑的文件路径", true)
                b.str("old_string", "被替换的原文（必须与文件内容一致）", true)
                b.str("new_string", "替换后的新文本", true)
                b.bool("replace_all", "是否替换全部匹配（默认只替换首个）")
            }
            "make_dir" -> {
                b.str("path", "要创建的目录路径", true)
                b.str("project", "项目名（可选）")
            }
            "delete_file" -> b.str("path", "要删除的文件或目录路径", true)
            "preview" -> b.str("path", "要标记为可预览的文件路径", true)
            "run" -> {
                b.str("path", "要预览/运行的文件路径（可选）")
                b.str("command", "要执行的基础命令（可选，与 path 二选一）")
                b.int("timeout_ms", "超时毫秒（可选）")
            }
            "browse" -> {
                b.str("action", "open=打开浏览器 / read=读取网页正文 / search=搜索", enum = listOf("open", "read", "search"))
                b.str("url", "目标网址（action=open/read）")
                b.str("query", "搜索关键词或网址（action=search/read）")
            }
            "subagent" -> {
                b.str("role", "子代理角色", enum = listOf("researcher", "coder", "reviewer", "writer"))
                b.str("task", "交给子代理的完整任务描述", true)
            }
            "js_run" -> {
                b.str("code", "要执行的 JavaScript 代码（与 path 二选一）")
                b.str("path", "工作区内 .js 文件路径（与 code 二选一）")
                b.int("timeout_ms", "超时毫秒（可选）")
            }
            "env_list", "env_check", "data_list", "system_info" -> Unit
            "env_install" -> {
                b.str("env", "内置环境 key", enum = listOf("quick", "reverse", "compile", "android", "lite"))
                b.str("name", "工具名/环境名（登记工具时必填）")
                b.str("url", "工具下载地址（https，需配合 sha256）")
                b.str("sha256", "下载文件校验哈希")
                b.str("path", "已有本地工具的路径")
                b.str("note", "备注")
            }
            "env_call" -> {
                b.str("name", "环境 key（lite/android/reverse/compile/quick）或已登记工具名", true)
                b.str("command", "在容器内执行的命令（可选，默认执行环境默认命令）")
                b.int("timeout_sec", "超时秒数（30–1800，可选）")
            }
            "env_remove" -> {
                b.str("name", "环境或工具名")
                b.str("id", "工具记录 id")
            }
            "phone_files" -> {
                b.str("action", "search=搜索 / stats=统计", enum = listOf("search", "stats"))
                b.str("query", "搜索关键词（空格分词）")
                b.str("ext", "按扩展名过滤（如 apk/pdf）")
                b.int("limit", "最多返回条数")
            }
            "app_send_message" -> {
                b.str("app", "应用名或包名（QQ/微信/包名，默认 QQ）")
                b.str("contact", "联系人备注/昵称或「第一个/第N个」")
                b.str("message", "消息内容", true)
                b.bool("send", "是否直接发送（false 仅输入）")
                b.int("index", "按序号选择联系人")
            }
            "device_ui" -> {
                b.str("action", "操作：screen/dump/texts/observe/ocr/click/long_press/type/tap/swipe/scroll/find/back/home/recents/notifications/key/open/wait/screenshot/apps/app_info/clear/send/intent/clipboard_get/clipboard_set", true)
                b.str("text", "目标文字或输入内容")
                b.str("desc", "控件描述")
                b.int("x", "点击/滑动起点 x")
                b.int("y", "点击/滑动起点 y")
                b.int("x2", "滑动终点 x")
                b.int("y2", "滑动终点 y")
                b.str("direction", "滚动方向 up/down/left/right")
                b.str("app", "应用名")
                b.str("package", "应用包名")
                b.bool("present", "wait 时等待文字出现(true)或消失(false)")
                b.int("timeout_ms", "等待/操作超时毫秒")
            }
            "device_shell" -> {
                b.str("command", "要执行的系统 shell 命令", true)
                b.str("mode", "auto/root/shizuku", enum = listOf("auto", "root", "shizuku"))
                b.int("timeout_ms", "超时毫秒")
            }
            "apk_build" -> {
                b.str("project", "项目名（默认当前会话绑定项目）")
                b.str("app_name", "应用显示名")
                b.str("package", "应用包名（默认 com.muyun.webapp）")
                b.str("output", "APK 输出文件名（默认 app-debug.apk）")
            }
            "apk_info", "apk_analyze", "apk_verify", "axml_dump", "dex_info" ->
                b.str("path", "目标 APK 路径", true)
            "dex_strings", "dex_search" -> {
                b.str("path", "目标 APK 路径", true)
                b.str("query", "搜索关键字")
            }
            else -> Unit
        }
        return b.build()
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_')
        return cleaned.take(32)
    }

    /** 外部 MCP 工具的原生调用名（稳定：server 名 + 工具名）。 */
    fun mcpToolName(server: McpServer, toolName: String): String {
        val s = sanitizeName(server.name).ifBlank { "srv${server.id}" }
        val t = sanitizeName(toolName).ifBlank { "tool" }
        return "mcp__${s}__${t}".take(64)
    }

    /** 当前可用工具清单（内置固定顺序 + 外部 MCP 按配置顺序，尽量稳定以命中 Prompt Cache）。 */
    fun buildDefinitions(
        servers: List<McpServer> = emptyList(),
        moduleRegistry: ModuleToolRegistry? = null,
    ): List<ToolDefinition> {
        val out = ArrayList<ToolDefinition>(BuiltinDescriptors.ORDERED.size + 16)
        for (d in BuiltinDescriptors.ORDERED) {
            out += ToolDefinition(d.name, d.description, d.inputSchema)
        }
        val external = servers.filter { srv ->
            srv.builtin != "locamcp" && srv.enabled && srv.url.isNotBlank()
        }.sortedBy { it.id }
        for (srv in external) {
            val enabledTools = srv.tools.filter { it.enabled && it.name.isNotBlank() }
            for (tool in enabledTools) {
                val schema = runCatching { JSONObject(tool.inputSchema) }.getOrNull()
                    ?: SchemaBuilder().build()
                val desc = buildString {
                    append("外部 MCP 服务器「").append(srv.name.ifBlank { srv.id.toString() }).append("」：")
                    append(tool.description.ifBlank { tool.name }.replace(Regex("\\s+"), " ").take(240))
                }
                out += ToolDefinition(mcpToolName(srv, tool.name), desc, schema)
            }
        }
        // v0.3.00：模块工具按 pkg 字典序稳定追加（Prompt Cache 前缀稳定），结果统一带不可信标记
        moduleRegistry?.snapshot()?.forEach { b ->
            out += ToolDefinition(
                b.fullName,
                b.descriptor.description.replace(Regex("\\s+"), " ").trim(),
                b.descriptor.inputSchema,
            )
        }
        return out
    }

    /** 解析原生工具名是否为外部 MCP 工具。 */
    fun resolveMcp(servers: List<McpServer>, name: String): McpToolRoute? {
        if (!name.startsWith("mcp__")) return null
        for (srv in servers) {
            if (srv.builtin == "locamcp" || !srv.enabled || srv.url.isBlank()) continue
            for (tool in srv.tools) {
                if (tool.enabled && mcpToolName(srv, tool.name) == name) return McpToolRoute(srv, tool, name)
            }
        }
        return null
    }

    /** 把 JSON 字符串解析为参数对象（非法/空回退空对象，对齐 Aiqyll parseArgs）。 */
    fun parseArguments(raw: String): JSONObject {
        val t = raw.trim()
        if (t.isEmpty()) return JSONObject()
        return runCatching { JSONObject(t) }.getOrNull()
            ?: runCatching { JSONObject(t.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()) }.getOrNull()
            ?: JSONObject()
    }
}

/**
 * v0.2.03：Aiqyll 风格工具结果（ToolResult.toTransportString）与喂模型投影：
 * 成功 `{"status":"success","data":{...}}`；失败 `{"status":"error","message":"...","code":"..."}`；
 * 文件写入/编辑类工具给模型发送单行确认 + 变更量（不回显整份内容），UI/持久化仍保留完整人类可读结果。
 */
object NativeToolResults {

    fun codeOf(tool: String, result: DevToolResult): String {
        val text = result.output
        return when {
            result.ok -> ""
            text.contains("用户拒绝") || text.contains("用户未允许") -> "USER_REJECTED"
            text.contains("计划模式") -> "PLAN_MODE_REJECTED"
            text.contains("未知工具") || text.contains("不存在占位工具") -> "TOOL_NOT_FOUND"
            text.contains("需要") && (text.contains("参数") || text.contains("name") || text.contains("path")) -> "INVALID_ARGUMENTS"
            text.contains("需要更多内容") || text.contains("token 上限") -> "OUTPUT_TRUNCATED"
            else -> "TOOL_EXECUTION_FAILED"
        }
    }

    fun toTransportJson(tool: String, result: DevToolResult): String {
        val canonical = ToolRegistry.canonical(tool).ifBlank { tool }
        return if (result.ok) {
            val data = JSONObject().put("output", result.output)
            if (result.detail.isNotBlank()) data.put("detail", result.detail)
            if (result.files.isNotEmpty()) data.put("files", JSONArray(result.files))
            if (result.previewFile.isNotBlank()) data.put("preview_file", result.previewFile)
            if (result.addedChars > 0) data.put("added_chars", result.addedChars)
            if (result.removedChars > 0) data.put("removed_chars", result.removedChars)
            if (result.warnings.isNotEmpty()) data.put("warnings", JSONArray(result.warnings))
            JSONObject().put("status", "success").put("tool", canonical).put("data", data).apply {
                if (result.modulePkg != null) put("trust", com.muyun.miao.core.module.UNTRUSTED_MODULE_CONTENT).put("module", result.modulePkg)
            }.toString()
        } else {
            JSONObject()
                .put("status", "error")
                .put("tool", canonical)
                .put("message", result.output)
                .put("code", result.code.ifBlank { codeOf(tool, result) }).apply {
                    if (result.modulePkg != null) put("trust", com.muyun.miao.core.module.UNTRUSTED_MODULE_CONTENT).put("module", result.modulePkg)
                }
                .toString()
        }
    }

    /** 喂给模型的精简文本：成功写入/编辑给确认行（对齐 Aiqyll modelToolResultText），其余发结构化结果 JSON。 */
    fun modelText(tool: String, result: DevToolResult): String {
        val canonical = ToolRegistry.canonical(tool).ifBlank { tool }
        if (result.modulePkg != null) {
            return "[不可信模块输出 · ${result.modulePkg}]\n" + toTransportJson(tool, result)
        }
        if (!result.ok) return toTransportJson(tool, result)
        val target = result.detail.ifBlank { canonical }
        val delta = "(chars: +${result.addedChars} -${result.removedChars})"
        val base = when (canonical) {
            "write_file", "append_file" -> "Wrote file successfully: $target $delta"
            "edit_file" -> "Edited file successfully: $target $delta"
            else -> null
        } ?: return toTransportJson(tool, result)
        if (result.warnings.isEmpty()) return base
        return base + "\nWarnings: " + result.warnings.joinToString("；")
    }
}
