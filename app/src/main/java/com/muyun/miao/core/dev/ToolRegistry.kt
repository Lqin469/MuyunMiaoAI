package com.muyun.miao.core.dev

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 统一工具封装与调用入口（v0.1.50）：
 * - 单一职责：别名归一 → 可用性/环境缺失前置检测 → 统一执行与错误兜底 → 清晰降级提示；
 * - 别名只在这里维护（write/edit/read/shell_exec/apk_shell 等），避免多处识别规则不一致；
 * - 环境缺失（PRoot / rootfs / 内置环境未安装）在执行前直接返回可操作提示，不再让模型盲目重试。
 */
object ToolRegistry {
    private val titles: Map<String, String> = mapOf(
        "write_file" to "写入文件",
        "append_file" to "追加写入文件",
        "read_file" to "读取文件",
        "list_files" to "列出文件",
        "make_dir" to "创建目录",
        "run" to "运行",
        "preview" to "预览",
        "delete_file" to "删除文件",
        "browse" to "内置浏览器",
        "subagent" to "子代理",
        "env_list" to "环境与工具清单",
        "env_check" to "沙箱挂载与读写检测",
        "env_install" to "安装环境/工具",
        "env_call" to "调用环境工具",
        "env_remove" to "移除环境/工具",
        "data_list" to "统一数据清单",
        "app_send_message" to "应用发消息",
        "device_ui" to "设备界面操作",
    )

    /** 兼容模型常见别名 → 规范工具名。 */
    private val aliases: Map<String, String> = mapOf(
        "write" to "write_file", "writefile" to "write_file", "create_file" to "write_file",
        "createfile" to "write_file", "save_file" to "write_file", "savefile" to "write_file",
        "写入" to "write_file", "写文件" to "write_file",
        "append" to "append_file", "appendfile" to "append_file", "append_text" to "append_file",
        "add_file" to "append_file", "追加" to "append_file", "追加写入" to "append_file",
        "read" to "read_file", "readfile" to "read_file", "读取" to "read_file",
        "list" to "list_files", "ls" to "list_files", "listfiles" to "list_files", "列出" to "list_files",
        "mkdir" to "make_dir", "makedir" to "make_dir", "mkdir_p" to "make_dir",
        "run" to "run", "exec" to "run", "execute" to "run", "shell" to "run", "运行" to "run",
        "shell_exec" to "run", "shell-exec" to "run", "shell_execute" to "run",
        "bash" to "run", "sh" to "run", "cmd" to "run", "command" to "run",
        "preview" to "preview", "open_preview" to "preview", "openpreview" to "preview", "预览" to "preview",
        "delete" to "delete_file", "deletefile" to "delete_file", "rm" to "delete_file", "删除" to "delete_file",
        "browser" to "browse", "web_browse" to "browse", "open_url" to "browse",
        "agent" to "subagent", "task" to "subagent",
        "environment_list" to "env_list", "envlist" to "env_list",
        "environment_check" to "env_check", "check_env" to "env_check", "sandbox_check" to "env_check",
        "env_status" to "env_check", "env_diagnose" to "env_check", "sandbox" to "env_check",
        "environment_install" to "env_install", "install_env" to "env_install",
        "environment_call" to "env_call", "call_env" to "env_call",
        "environment_remove" to "env_remove", "uninstall_env" to "env_remove",
        // v0.1.53 原生设备工具（替代旧 LOCAmcp 屏幕/输入工具的不可用路径）
        "send_message" to "app_send_message", "send_app_message" to "app_send_message",
        "app_message" to "app_send_message", "send_qq" to "app_send_message", "qq_send" to "app_send_message",
        "send_wechat" to "app_send_message", "wechat_send" to "app_send_message",
        "send_sms" to "app_send_message", "发送消息" to "app_send_message", "发消息" to "app_send_message",
        "device_action" to "device_ui", "ui_action" to "device_ui", "screen_action" to "device_ui",
        "phone_ui" to "device_ui", "phone_action" to "device_ui", "ui_click" to "device_ui",
        "screen_tap" to "device_ui", "screen_click" to "device_ui", "click_text" to "device_ui",
        "屏幕操作" to "device_ui", "界面操作" to "device_ui",
    )

    /** 懒加载避免与 DevSandbox.tools 初始化形成环。 */
    private val knownTools: Set<String> by lazy {
        DevSandbox.tools.map { it.first }.toSet() + titles.keys
    }

    val knownToolNames: Set<String> get() = knownTools

    fun canonical(raw: String): String {
        val key = raw.trim().lowercase().substringAfterLast('.').substringAfterLast('/')
        if (key.isEmpty()) return ""
        return aliases[key] ?: key
    }

    fun titleOf(tool: String): String = titles[canonical(tool)] ?: "工具"

    fun isKnown(raw: String): Boolean = canonical(raw) in knownTools

    /** 近似工具名建议（基于前缀/包含/字符重叠，避免返回大段白名单刷屏）。 */
    fun suggest(raw: String): String? {
        val q = canonical(raw)
        if (q.isBlank()) return null
        val pool = knownTools
        pool.firstOrNull { it == q }?.let { return it }
        pool.firstOrNull { it.startsWith(q.take(4)) && q.length >= 3 }?.let { return it }
        pool.firstOrNull { q.length >= 3 && (it.contains(q.take(3)) || q.contains(it.take(3))) }?.let { return it }
        return pool.maxByOrNull { score(q, it) }?.takeIf { score(q, it) >= 0.45 }
    }

    private fun score(a: String, b: String): Double {
        val sa = a.replace("_", "").replace("-", "")
        val sb = b.replace("_", "").replace("-", "")
        val common = sa.toSet().intersect(sb.toSet()).size
        val union = sa.toSet().union(sb.toSet()).size.coerceAtLeast(1)
        return common.toDouble() / union
    }

    fun unknownMessage(raw: String): String {
        val q = raw.trim().ifBlank { "（空）" }
        val s = suggest(raw)
        return buildString {
            append("未知工具「").append(q).append("」：本次调用未执行。")
            if (s != null) append("是否想用「").append(s).append("」？")
            append("请直接使用规范工具名（write_file / append_file / read_file / list_files / make_dir / run / preview / delete_file / browse / subagent / env_list / env_check / env_install / env_call / env_remove / data_list / app_send_message / device_ui）；")
            append("打开应用发消息用 app_send_message（app/contact/message），界面操作用 device_ui；若想调用内置工具请用 <<<MCP_CALL>>> 标记块而不是把 mcp_call 写进 DEV_CALL。")
        }
    }

    fun missingContextMessage(tool: String, detail: String): String =
        "工具「${titleOf(tool)}」当前不可用${if (detail.isNotBlank()) "：$detail" else ""}；请检查内置环境与权限设置后重试。"

    /** 执行前检测：环境缺失 / 工具当前不可用时提前给出清晰、可操作的提示与降级建议。 */
    private fun preflight(root: File, call: DevCall, context: Context?): DevToolResult? {
        val tool = canonical(call.tool)
        val args = call.args
        return when (tool) {
            "env_install" -> {
                if (context == null) {
                    DevToolResult(false, tool, titleOf(tool), detailOf(args), missingContextMessage(tool, "缺少 Android Context"))
                } else {
                    // 仅当确实需要内置 Alpine 容器（不是纯 URL 下载/登记已有文件）时检测基础环境
                    val envKey = args.optString("env").ifBlank { args.optString("environment") }
                        .ifBlank { args.optString("envKey") }.ifBlank { args.optString("target") }.trim()
                    val name = args.optString("name").ifBlank { args.optString("tool_name") }.trim()
                    val url = args.optString("url").trim()
                    val path = args.optString("path").ifBlank { args.optString("file") }.trim()
                    val isBuiltinEnv = envKey.isNotBlank() || (url.isBlank() && path.isBlank() &&
                        DevEnvironment.builtinEnvs.any { it.key.equals(name, ignoreCase = true) })
                    if (!isBuiltinEnv) null else {
                        val diag = LinuxEnv.diagnosePrereqs(context)
                        if (diag == null) null else DevToolResult(
                            false, tool, titleOf(tool), detailOf(args),
                            "无法安装内置环境：$diag；修复后可重试 env_install（中断不会破坏已有数据）。",
                        )
                    }
                }
            }
            "env_call" -> {
                if (context == null) {
                    DevToolResult(false, tool, titleOf(tool), detailOf(args), missingContextMessage(tool, "缺少 Android Context"))
                } else {
                    val target = args.optString("name").ifBlank { args.optString("env") }.ifBlank { args.optString("tool") }.trim()
                    val q = target.lowercase()
                    val builtin = DevEnvironment.builtinEnvs.firstOrNull {
                        it.key.equals(q, true) || it.name.lowercase() == q || (q.isNotBlank() && (it.key.contains(q) || it.name.lowercase().contains(q)))
                    }
                    when {
                        builtin != null && LinuxEnv.diagnose(context) != null ->
                            DevToolResult(false, tool, titleOf(tool), detailOf(args), LinuxEnv.diagnose(context).orEmpty())
                        builtin != null && !LinuxEnv.isEnvInstalled(context, builtin.key) ->
                            DevToolResult(
                                false, tool, titleOf(tool), detailOf(args),
                                "内置环境「${builtin.name}」（${builtin.key}）尚未安装（环境缺失检测）。请先调用 env_install env=${builtin.key}；安装失败时可按报错日志提示先执行 df -h / free -m 检查资源，再重试。",
                            )
                        else -> null
                    }
                }
            }
            else -> null
        }
    }

    /** 统一执行入口：别名归一 → 环境/可用性前置检查 → 沙盒执行 → 异常降级为可读错误。 */
    fun execute(root: File, call: DevCall, context: Context? = null): DevToolResult {
        val canonical = canonical(call.tool)
        val normalized = if (canonical.isBlank() || canonical == call.tool) call else DevCall(canonical, call.args)
        val tool = canonical.ifBlank { call.tool }
        preflight(root, normalized, context)?.let { return it }
        return try {
            DevSandbox.execute(root, normalized, context)
        } catch (e: Exception) {
            DevToolResult(
                ok = false,
                tool = tool,
                title = titleOf(tool),
                detail = detailOf(call.args),
                output = "工具「${titleOf(tool)}」执行异常，已安全降级：${e.message ?: "未知错误"}。请检查参数、环境状态（env_list）后重试；不要重复原样调用。",
            )
        }
    }

    fun detailOf(args: JSONObject): String =
        args.optString("path")
            .ifBlank { args.optString("command") }
            .ifBlank { args.optString("env") }
            .ifBlank { args.optString("name") }
            .ifBlank { args.optString("url") }
            .ifBlank { args.optString("action") }
            .ifBlank { args.optString("query") }
            .ifBlank { args.optString("task") }
            .trim()
}
