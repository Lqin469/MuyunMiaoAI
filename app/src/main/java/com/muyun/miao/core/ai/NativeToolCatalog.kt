// SPDX-License-Identifier: GPL-3.0
// Source reference: Aiqyll V2.22 feature/agent/domain/tool/{AgentTool,ModelProjection,ToolOutputStore}.kt (GPL-3.0)
// Modified by MuyunMiaoAI 2026-12-25: 独立实现原生 function-calling 工具目录/JSON Schema、Aiqyll 风格 ToolResult 传输 JSON 与模型投影，
//     适配本项目现有 DevSandbox 工具与 MCP 配置，未包含 Aiqyll 工具执行实现。
package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.BuiltinToolSchemas
import com.muyun.miao.core.dev.DevSandbox
import com.muyun.miao.core.model.DevToolResult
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
                    ?: BuiltinToolSchemas.emptySchema()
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
