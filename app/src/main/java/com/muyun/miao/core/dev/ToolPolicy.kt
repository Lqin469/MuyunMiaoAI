package com.muyun.miao.core.dev

import com.muyun.miao.core.module.BuiltinDescriptors
import com.muyun.miao.core.module.ToolRisk
import org.json.JSONObject

/**
 * 工具风险分级与询问模式（v0.3.07：三档模式 —— 默认 / 计划 / 危险）：
 * - SAFE：只读/本地文件/预览等，直接执行；
 * - CONFIRM：可能修改系统、删除数据、对外发消息、联网安装并执行程序、执行脚本或外部 MCP，执行前需要用户确认。
 *
 * 模式决定「工具调用 / 执行」前是否先弹确认卡片：
 * - RISK（默认，绿色）：按需询问 —— 安全操作自动执行；高危工具、删除/执行/对外发送等硬闸门与外部 MCP 调用前弹窗确认；
 * - PLAN（计划，蓝色，key="plan"，兼容旧 "all"）：先计划再输出 —— 确认规则同「默认」（工具调用仍弹窗），
 *   但要求 AI 先在回复开头给出计划，再继续输出内容/执行；
 * - NONE（危险，红色）：全部默认同意 —— 全部工具调用（含硬闸门/模块/外部 MCP）自动放行、不再询问；
 *   结构性 DENY（灾难性 rm、计划模式只读、路径闸门拒绝等）仍生效。
 * （v0.3.07 起移除独立「硬闸门默认同意」开关，由「危险」模式统一承担全部自动同意。）
 */
object ToolPolicy {
    enum class Risk { SAFE, CONFIRM }

    /** 输入框左下角模式按钮：所有对外文案均为中文，key 用于持久化（兼容旧 "all" = 计划）。 */
    enum class AskMode(
        val key: String,
        val label: String,
        val description: String,
    ) {
        RISK(
            key = "risk",
            label = "默认",
            description = "默认询问：只读等安全操作自动执行；高危工具、删除/执行/对外发送等硬闸门与外部 MCP 调用前弹窗确认",
        ),
        PLAN(
            key = "plan",
            label = "计划",
            description = "先计划再输出：AI 先在开头列出本次计划，再继续输出内容/执行；工具调用仍会弹窗确认（与「默认」相同）",
        ),
        NONE(
            key = "none",
            label = "危险",
            description = "全部默认同意：所有工具调用（含硬闸门/模块/外部 MCP）自动放行、不再询问（请谨慎使用）",
        );

        companion object {
            fun fromKey(key: String?): AskMode = when (key?.trim()?.lowercase()) {
                "plan", "all" -> PLAN
                "none" -> NONE
                "risk", "", null -> RISK
                else -> RISK
            }
        }
    }

    /** 高危工具：无论参数如何都需要用户确认。 */
    private val ALWAYS_CONFIRM = setOf(
        "device_shell", "app_send_message", "delete_file", "env_install", "env_remove",
        "js_run", "env_call", "run", "subagent", "apk_build",
    )

    /** 设备界面操作里会改变设备状态或代用户对外发送的动作，需要确认；type/open 可能只做界面导航，仍按高危处理避免注入代操作。 */
    private val DEVICE_UI_CONFIRM = setOf("intent", "clipboard_set", "send_message", "type", "open", "long_press", "clear", "key")

    fun askModeOf(key: String?): AskMode = AskMode.fromKey(key)

    /** A1：风险从单一 ToolDescriptor 派生（device_ui 按 action 细分），不再维护第二份工具名表。 */
    fun riskOf(tool: String, args: JSONObject): Risk = when (BuiltinDescriptors.riskOf(tool, args)) {
        ToolRisk.CONFIRM, ToolRisk.HIGH -> Risk.CONFIRM
        ToolRisk.SAFE -> Risk.SAFE
    }

    /**
     * 当前模式下，本次工具调用/执行前是否需要弹确认卡片。
     * - 危险（NONE）：全部默认同意，任何工具调用（含硬闸门/模块/外部 MCP/force）都不再询问；
     * - 默认（RISK）与计划（PLAN）：硬闸门、外部 MCP（force=true）、高危工具（CONFIRM）弹窗确认，其余自动执行。
     */
    fun needsApproval(
        tool: String, args: JSONObject, mode: AskMode,
        force: Boolean = false, hardGate: Boolean = false,
    ): Boolean = when (mode) {
        AskMode.NONE -> false
        AskMode.PLAN, AskMode.RISK -> hardGate || force || riskOf(tool, args) == Risk.CONFIRM
    }

    /** 高危硬闸门名单：默认/计划模式下逐次确认，危险模式下统一自动同意。 */
    val HARD_GATE_TOOLS: Set<String> = setOf(
        "device_shell", "app_send_message", "delete_file", "env_install", "env_remove",
        "js_run", "env_call", "run", "subagent", "apk_build",
    )

    /** 确认框标题：高危工具用中文名称，未知/外部 MCP 用工具原名。 */
    fun titleOf(tool: String): String = when {
        tool == "outside_workspace" -> "访问项目根外路径"
        tool.startsWith("mcp:") -> "外部 MCP 工具「${tool.removePrefix("mcp:")}」"
        else -> ToolRegistry.titleOf(tool).let { if (it.isBlank() || it == "工具") tool else it }
    }
}
