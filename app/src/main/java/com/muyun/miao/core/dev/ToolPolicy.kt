package com.muyun.miao.core.dev

import org.json.JSONObject

/**
 * 工具风险分级（v0.1.60，依据 2026-12-19 安全审计问题 1）：
 * - SAFE：只读/本地文件/预览等，直接执行；
 * - CONFIRM：可能修改系统、删除数据、对外发消息、联网安装并执行程序、执行脚本或外部 MCP，执行前必须由用户逐次确认。
 */
object ToolPolicy {
    enum class Risk { SAFE, CONFIRM }

    /** 高危工具：无论参数如何都需要用户确认。 */
    private val ALWAYS_CONFIRM = setOf(
        "device_shell", "app_send_message", "delete_file", "env_install", "env_remove",
        "js_run", "env_call", "run", "subagent",
    )

    /** 设备界面操作里会改变设备状态或代用户对外发送的动作，需要确认；type/open 可能只做界面导航，仍按高危处理避免注入代操作。 */
    private val DEVICE_UI_CONFIRM = setOf("intent", "clipboard_set", "send_message", "type", "open", "long_press", "clear", "key")

    fun riskOf(tool: String, args: JSONObject): Risk = when (tool) {
        in ALWAYS_CONFIRM -> Risk.CONFIRM
        "device_ui" -> if (args.optString("action").trim().lowercase() in DEVICE_UI_CONFIRM) Risk.CONFIRM else Risk.SAFE
        else -> Risk.SAFE
    }

    /** 确认框标题：高危工具用中文名称，未知/外部 MCP 用工具原名。 */
    fun titleOf(tool: String): String = when {
        tool.startsWith("mcp:") -> "外部 MCP 工具「${tool.removePrefix("mcp:")}」"
        else -> ToolRegistry.titleOf(tool).let { if (it.isBlank() || it == "工具") tool else it }
    }
}
