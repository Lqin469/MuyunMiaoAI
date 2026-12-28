package com.muyun.miao.core.dev

import com.muyun.miao.core.module.BuiltinDescriptors
import com.muyun.miao.core.module.ToolRisk
import org.json.JSONObject

/**
 * 工具风险分级与询问模式（v0.1.60 安全审计；v0.1.62 新增可切换询问模式）：
 * - SAFE：只读/本地文件/预览等，直接执行；
 * - CONFIRM：可能修改系统、删除数据、对外发消息、联网安装并执行程序、执行脚本或外部 MCP，执行前必须由用户确认。
 *
 * 询问模式决定「工具调用 / 执行」前是否先征求用户同意（v0.1.64 按钮短标签）：
 * - RISK（默认，绿色 / 按需询问风险）：仅高风险工具与外部 MCP 询问；
 * - ALL（询问，淡蓝色 / 调用和执行都询问）：每次工具调用和执行前都询问；
 * - NONE（危险，红色 / 全部无需询问）：全部自动放行（用户显式选择高风险模式）。
 */
object ToolPolicy {
    enum class Risk { SAFE, CONFIRM }

    /** 输入框左下角询问模式按钮：所有对外文案均为中文，key 用于持久化。 */
    enum class AskMode(
        val key: String,
        val label: String,
        val description: String,
    ) {
        RISK(
            key = "risk",
            label = "默认",
            description = "按需询问风险：只读、预览等安全操作自动执行；高危工具与外部 MCP 调用/执行前询问",
        ),
        ALL(
            key = "all",
            label = "询问",
            description = "调用和执行都询问：每次工具调用和执行前都先询问你，确认后才继续",
        ),
        NONE(
            key = "none",
            label = "危险",
            description = "全部无需询问：工具调用和执行全部自动放行，不再询问（请谨慎使用）",
        );

        companion object {
            fun fromKey(key: String?): AskMode =
                entries.firstOrNull { it.key == key } ?: RISK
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
     * 当前询问模式下，本次工具调用/执行前是否需要弹确认卡片。
     * force=true 用于外部 MCP（RISK 模式下也一律确认），但 NONE 模式下所有确认都被用户显式关闭。
     */
    fun needsApproval(
        tool: String, args: JSONObject, mode: AskMode,
        force: Boolean = false, hardGate: Boolean = false,
    ): Boolean {
        // 硬闸门在 AskMode.NONE 判断之前生效：模块工具/高危动作/敏感操作不可一键放行
        if (hardGate) return true
        return when (mode) {
            AskMode.NONE -> force
            AskMode.ALL -> true
            AskMode.RISK -> force || riskOf(tool, args) == Risk.CONFIRM
        }
    }

    /** 高危硬闸门名单：这些工具即使 AskMode.NONE 也要确认（A2/A6 结构兜底）。 */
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
