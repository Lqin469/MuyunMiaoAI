package com.muyun.miao.core.module

import com.muyun.miao.core.ai.NativeToolCatalog
import com.muyun.miao.core.dev.DevSandbox
import org.json.JSONObject

/**
 * A1：32 个内置工具的唯一元数据事实源（名称/顺序/描述/Schema/风险/确认策略）。
 * 过渡期由现有 DevSandbox.tools 顺序与 NativeToolCatalog 的 schema 生成，确保与 0.2.03 基线逐字节一致；
 * 后续新增内置工具只需改本文件 + handler 映射，不再同步维护四处静态表。
 */
object BuiltinDescriptors {
    private val ALWAYS_CONFIRM_BUILTIN = setOf(
        "device_shell", "app_send_message", "delete_file", "env_install", "env_remove",
        "js_run", "env_call", "run", "subagent", "apk_build",
    )
    private val DEVICE_UI_CONFIRM = setOf("intent", "clipboard_set", "send_message", "type", "open", "long_press", "clear", "key")

    /** 变更类工具（用于差异卡/路径锁判定）。 */
    val WRITE_TOOLS: Set<String> = setOf("write_file", "append_file", "edit_file", "delete_file", "make_dir")

    /** 32 项按 DevSandbox.tools 原顺序声明；description 使用原生 function calling 精简描述。 */
    val ORDERED: List<ToolDescriptor> = DevSandbox.tools.map { (name, _) ->
        ToolDescriptor(
            name = name,
            title = name,
            description = NativeToolCatalog.builtinDescriptionOf(name),
            inputSchema = NativeToolCatalog.builtinSchemaOf(name),
            risk = if (name in ALWAYS_CONFIRM_BUILTIN) ToolRisk.CONFIRM else ToolRisk.SAFE,
            capabilities = emptySet(),
            confirmable = true,
            memorable = false,
            parallelSafe = false,
            pathArgs = emptyList(),
            handler = name,
        )
    }

    val BY_NAME: Map<String, ToolDescriptor> = ORDERED.associateBy { it.name }

    fun namesAndDescriptions(): List<Pair<String, String>> = ORDERED.map { it.name to it.description }

    fun definitionOf(name: String): ToolDefinition? =
        BY_NAME[name]?.let { ToolDefinition(it.name, it.description, it.inputSchema) }

    fun riskOf(name: String, args: JSONObject): ToolRisk {
        if (name == "device_ui") {
            return if (args.optString("action").trim().lowercase() in DEVICE_UI_CONFIRM) ToolRisk.CONFIRM else ToolRisk.SAFE
        }
        return BY_NAME[name]?.risk ?: ToolRisk.SAFE
    }

    fun alwaysConfirmNames(): Set<String> = ALWAYS_CONFIRM_BUILTIN
}
