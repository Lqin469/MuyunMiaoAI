package com.muyun.miao.core.ai

import com.muyun.miao.core.module.ShellCommandParser
import org.json.JSONObject

/**
 * v0.3.02（11 §3.4 / 13 EX-08）：非硬闸门审批的「始终允许（前缀）」记忆规则。
 * - 命令类工具：按每段「程序名 + 子命令」记忆（与 CommandPolicyEngine 的前缀口径一致），含替换/绝对重定向时退回工具名；
 * - device_ui：按 `device_ui:<action>` 记忆（只放行同类动作）；
 * - 外部 MCP / 其它工具：按工具名记忆（`mcp:<tool>` 或工具名）。
 * 硬闸门/模块工具/HIGH 风险动作永不走此记忆（由调用方判断）。
 */
object ApprovalMemory {
    fun patternFor(tool: String, args: JSONObject): String {
        val name = tool.trim()
        if (name.isBlank()) return ""
        if (name.startsWith("mcp:")) return name
        if (name == "device_ui") {
            val action = args.optString("action").trim().lowercase()
            return if (action.isBlank()) "device_ui" else "device_ui:$action"
        }
        val command = args.optString("command").trim()
        if (command.isNotEmpty()) {
            val segs = runCatching { ShellCommandParser.split(command) }.getOrDefault(emptyList())
            if (segs.isEmpty() || segs.any { it.hasSubstitution || it.hasAbsoluteRedirect }) return name
            return segs.joinToString(" && ") { seg ->
                val program = seg.program.trim().lowercase()
                val sub = seg.subcommand.trim().lowercase()
                if (sub.isNotEmpty()) "$program $sub" else program
            }
        }
        return name
    }

    /** 展示用短标签（不暴露完整命令/密钥）。 */
    fun labelOf(pattern: String): String = pattern.replace(Regex("\\s+"), " ").trim().take(24)

    fun matches(storedPatterns: Set<String>, tool: String, args: JSONObject): Boolean {
        if (storedPatterns.isEmpty()) return false
        val p = patternFor(tool, args)
        return p.isNotBlank() && p in storedPatterns
    }
}
