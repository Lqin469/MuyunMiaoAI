package com.muyun.miao.core.dev

import com.muyun.miao.core.model.DevToolResult

import android.content.Context
import com.muyun.miao.core.util.ToolOutputCondenser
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
        "phone_files" to "查询手机文件索引",
        "edit_file" to "编辑文件",
        "search_files" to "搜索文件",
        "system_info" to "系统信息",
        "apk_build" to "编译打包 APK",
        "apk_info" to "APK 信息",
        "apk_analyze" to "APK 深度分析",
        "apk_verify" to "APK 签名校验",
        "axml_dump" to "Manifest 解析",
        "dex_info" to "DEX 信息",
        "dex_strings" to "DEX 字符串",
        "dex_search" to "DEX 搜索",
        "app_send_message" to "应用发消息",
        "device_ui" to "设备界面操作",
        "device_shell" to "系统命令",
        "js_run" to "运行 JavaScript",
        "skill_install" to "安装 Skills / 工具包",
        "deliver" to "交付成品",
        "mcp_register" to "注册 MCP 服务",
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
        "run" to "run", "running" to "run", "运行" to "run",
        "shell_exec" to "device_shell", "shell-exec" to "device_shell", "shell_execute" to "device_shell",
        "exec" to "device_shell", "execute" to "device_shell", "shell" to "device_shell",
        "bash" to "device_shell", "sh" to "device_shell", "root_shell" to "device_shell",
        "系统命令" to "device_shell", "shell命令" to "device_shell",
        "preview" to "preview", "open_preview" to "preview", "openpreview" to "preview", "预览" to "preview",
        "delete" to "delete_file", "deletefile" to "delete_file", "rm" to "delete_file", "删除" to "delete_file",
        "browser" to "browse", "web_browse" to "browse", "open_url" to "browse",
        "agent" to "subagent", "task" to "subagent",
        "environment_list" to "env_list", "envlist" to "env_list",
        "phone_search" to "phone_files", "file_search_phone" to "phone_files", "scan_files" to "phone_files", "phone_scan" to "phone_files", "手机文件" to "phone_files",
        "environment_check" to "env_check", "check_env" to "env_check", "sandbox_check" to "env_check",
        "env_status" to "env_check", "env_diagnose" to "env_check", "sandbox" to "env_check",
        "environment_install" to "env_install", "install_env" to "env_install",
        "environment_call" to "env_call", "call_env" to "env_call",
        "environment_remove" to "env_remove", "uninstall_env" to "env_remove",
        // 设备自动化：仅保留直连工具 app_send_message / device_ui / device_shell 的常见别名
        "send_message" to "app_send_message", "send_app_message" to "app_send_message",
        "app_message" to "app_send_message", "send_qq" to "app_send_message", "qq_send" to "app_send_message",
        "send_wechat" to "app_send_message", "wechat_send" to "app_send_message",
        "发送消息" to "app_send_message", "发消息" to "app_send_message",
        "device_action" to "device_ui", "ui_action" to "device_ui", "ui_click" to "device_ui",
        "click_text" to "device_ui", "屏幕操作" to "device_ui", "界面操作" to "device_ui",
        // v0.1.55：新增文件编辑/搜索、系统信息与逆向分析直连工具别名
        "edit" to "edit_file", "file_edit" to "edit_file", "replace" to "edit_file", "修改文件" to "edit_file",
        "grep" to "search_files", "search_code" to "search_files", "find_in_files" to "search_files",
        "搜索文件" to "search_files", "搜索" to "search_files",
        "sys_info" to "system_info", "device_info" to "system_info", "系统信息" to "system_info",
        // v0.1.80：一次性开发 APP 并编译交付 APK
        "build_apk" to "apk_build", "apk_compile" to "apk_build", "compile_apk" to "apk_build",
        "apk_package" to "apk_build", "package_apk" to "apk_build", "build_app" to "apk_build",
        "apk_builder" to "apk_build", "打包apk" to "apk_build", "编译apk" to "apk_build",
        "编成apk" to "apk_build", "编译成apk" to "apk_build", "构建apk" to "apk_build",
        "apk_analysis" to "apk_analyze", "analyze_apk" to "apk_analyze", "一键分析" to "apk_analyze",
        "apk_verify_v2" to "apk_verify", "apk_verify_v1" to "apk_verify", "apk_sign_verify" to "apk_verify",
        "verify_apk" to "apk_verify", "apk_sign" to "apk_verify",
        "manifest_dump" to "axml_dump", "dump_manifest" to "axml_dump", "manifest" to "axml_dump",
        "dex_analysis" to "dex_info", "dex_classes" to "dex_info",
        "dex_string" to "dex_strings", "dex_str" to "dex_strings",
        "dex_find" to "dex_search", "search_dex" to "dex_search",
        // v0.1.57：内置 Rhino JS 运行时（开发环境脚本引擎）
        "run_js" to "js_run", "eval_js" to "js_run", "node" to "js_run", "javascript" to "js_run", "js" to "js_run",
        "执行js" to "js_run", "运行javascript" to "js_run",
        // v0.3.14：AI 直接安装聊天附件/工作区内的 Skills、插件或模块工具包
        "install_skill" to "skill_install", "skill_add" to "skill_install", "install_skills" to "skill_install",
        "install_plugin" to "skill_install", "install_plugins" to "skill_install", "plugin_install" to "skill_install",
        "install_tool" to "skill_install", "tool_install" to "skill_install", "install_module" to "skill_install",
        "module_install" to "skill_install", "skill_installer" to "skill_install",
        "安装技能" to "skill_install", "安装插件" to "skill_install", "安装技能包" to "skill_install", "安装工具包" to "skill_install",
        // v0.5.5：MCP 注册/配对别名 → mcp_register
        "mcp_add" to "mcp_register", "add_mcp" to "mcp_register", "mcp_connect" to "mcp_register",
        "mcp_pair" to "mcp_register", "mcp_import" to "mcp_register", "register_mcp" to "mcp_register",
        "mcp安装" to "mcp_register", "注册mcp" to "mcp_register", "配对mcp" to "mcp_register",
    )

    /** 懒加载避免与 DevSandbox.tools 初始化形成环。 */
    private val knownTools: Set<String> by lazy {
        DevSandbox.tools.map { it.first }.toSet() + titles.keys
    }

    val knownToolNames: Set<String> get() = knownTools

    /**
     * v0.1.93：按需注入工具 schema（不再每轮携带全部工具说明）。
     * 依据用户请求关键词只返回本轮相关工具的一行说明，稳定顺序便于 Prompt Cache 命中。
     */
    private val toolDocs: Map<String, String> = mapOf(
        "write_file" to "write_file(path, content, project?) 写入/覆盖文件（内容完整，不省略）",
        "append_file" to "append_file(path, content, project?) 追加写入",
        "edit_file" to "edit_file(path, old_string, new_string, replace_all?) 替换原文（old_string 必填）",
        "read_file" to "read_file(path, offset?, limit?) 读文件，默认最多 12000 字",
        "list_files" to "list_files(category?) 列工作区文件（应用/代码/文档/图片/数据/其他）",
        "search_files" to "search_files(query, path?, limit?) 搜索文本返回路径:行号",
        "make_dir" to "make_dir(path) 建目录；delete_file(path) 删除文件/目录",
        "preview" to "preview(path) 标记可预览文件",
        "run" to "run(path|command) 预览文件或执行基础命令（管道/sed 等自动交 lite 容器）",
        "browse" to "browse(action=open|read, url) 内置浏览器（仅用户要求上网时用）",
        "subagent" to "subagent(role, task) 独立子任务（researcher/coder/reviewer/writer）",
        "js_run" to "js_run(code|path, timeout_ms?) 离线 Rhino JS 执行",
        "env_list" to "env_list / env_check 查看环境与检测挂载读写",
        "env_install" to "env_install(env=quick|compile|reverse|android, name?, url?, path?) 安装内置环境/登记工具",
        "env_call" to "env_call(name=lite|android|reverse|compile|quick, command, timeout_sec?) 在 Alpine 容器执行命令",
        "env_remove" to "env_remove(name) 移除环境/工具记录",
        "data_list" to "data_list 查看 MuyunData 清单与占用",
        "phone_files" to "phone_files(action=search|stats, query?, ext?, limit?) 手机文件索引",
        "system_info" to "system_info 读取机型/Android/ABI/权限状态",
        "app_send_message" to "app_send_message(app, contact, message, send?) 打开应用按联系人发消息",
        "device_ui" to "device_ui(action=screen|observe|dump|texts|click|type|scroll|find|open|wait|screenshot|intent..., text?, desc?, x?, y?) 设备界面操作",
        "device_shell" to "device_shell(command, mode?, timeout_ms?) 系统 shell（Root/Shizuku）",
        "apk_build" to "apk_build(project, app_name?, package?, output?) 连 aapt2/javac/d8/zipalign/apksigner 产出已签名 APK",
        "apk_info" to "apk_info(path) 包名/版本/权限/组件/签名摘要",
        "apk_analyze" to "apk_analyze(path) 一键深度分析；apk_verify(path) 签名校验",
        "axml_dump" to "axml_dump(path) 解析二进制 AndroidManifest.xml",
        "dex_info" to "dex_info(path)；dex_strings(path, query?)、dex_search(path, query?)",
        "skill_install" to "skill_install(path=\"附件/xxx.zip\" 或 content?/name?) 安装 Skills/插件/模块工具包（附件已保存到工作区，直接传路径即可，勿读取压缩包内容）",
        "deliver" to "deliver(files=[成品路径], kind=apk|web|doc|code|auto, summary?) 交付成品清单（要 APP 必须 .apk）",
        "mcp_register" to "mcp_register(name?, url?|path?, headers?, scope?) 配对/接入 MCP 后注册到应用设置（设置 → MCP 服务立即可见并加载工具）",
    )

    /** 稳定基础工具（固定在系统提示前缀中，跨轮次不变，便于命中 Prompt Cache）。 */
    private val coreToolNames = listOf(
        "write_file", "append_file", "edit_file", "read_file", "list_files", "search_files",
        "make_dir", "preview", "delete_file", "run",
    )

    fun corePromptGuide(): String =
        coreToolNames.mapNotNull { name -> toolDocs[name]?.let { "- $it" } }.joinToString("\n")

    /**
     * v0.1.93：按需工具说明（放入当前用户消息前的动态尾，不进稳定前缀，避免破坏 Prompt Cache）。
     * 只返回与任务相关且不在 core 中的额外工具。
     */
    fun promptGuide(taskText: String, devContext: Boolean = false): String {
        val t = taskText.lowercase()
        val picked = LinkedHashSet<String>()
        val devLike = devContext || Regex("(开发|代码|项目|文件|脚本|修复|编译|构建|运行|终端|命令|环境|html|网页|java|kotlin|python|node|js|gradle|apk|安卓|android|应用|app|测试|排查|继续|优化|文档|报告)").containsMatchIn(t)
        if (devLike) {
            picked += listOf("run", "env_list", "env_check", "env_install", "env_call", "env_remove", "js_run", "data_list")
        }
        if (devContext || Regex("(apk|安卓|android|应用|app|逆向|签名|反编译|dex|manifest|安装包|打包|编译|项目)").containsMatchIn(t)) {
            picked += listOf("apk_build", "apk_info", "apk_analyze", "apk_verify", "axml_dump", "dex_info", "dex_strings", "dex_search")
        }
        if (Regex("(手机|设备|界面|屏幕|截图|点击|滑动|输入|微信|qq|发消息|联系人|通知|剪贴板|打开应用|无障碍|shizuku|root|系统)").containsMatchIn(t)) {
            picked += listOf("app_send_message", "device_ui", "device_shell", "system_info")
        }
        if (Regex("(skill|skills|技能|插件|扩展包|工具包|压缩包|zip|安装.*(技能|插件|工具))", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
            picked += "skill_install"
        }
        if (Regex("(文件|搜索|扫描|索引)").containsMatchIn(t)) picked += "phone_files"
        if (Regex("(网页|网址|http|搜索|查资料|浏览器|最新|资料)").containsMatchIn(t)) {
            picked += listOf("browse", "subagent")
        }
        // v0.5.5：MCP 配对/接入/注册相关请求带上 mcp_register（以及交付工具）
        if (Regex("(mcp|配对|接入|服务器|server|工具列表|tools/list)", RegexOption.IGNORE_CASE).containsMatchIn(t)) {
            picked += listOf("mcp_register", "deliver")
        }
        picked.removeAll(coreToolNames.toSet())
        return picked.mapNotNull { name -> toolDocs[name]?.let { "- $it" } }.joinToString("\n")
    }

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
            append("可用工具（直接用 DEV_CALL 调用）：write_file / append_file / edit_file / read_file / list_files / search_files / make_dir / run / preview / delete_file / browse / subagent / env_list / env_check / env_install / env_call / env_remove / data_list / system_info / app_send_message / device_ui / device_shell / js_run / apk_build / apk_info / apk_analyze / apk_verify / axml_dump / dex_info / dex_strings / dex_search / skill_install / deliver / mcp_register。")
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
                        // v0.1.63：内置环境未就绪不再前置拦截——DevEnvironment.call 会自动下载补齐所需环境，失败时再创建快捷脚本工具兜底
                        else -> null
                    }
                    // 兼容程序名/别名（python3/node/java/gradle/jadx 等）也交由 DevEnvironment.call 映射到对应环境
                }
            }
            else -> null
        }
    }

    /** 统一执行入口：别名归一 → 旧工具名兼容直连翻译 → 环境/可用性前置检查 → 沙盒执行 → 异常降级为可读错误。 */
    fun execute(
        root: File,
        call: DevCall,
        context: Context? = null,
        onOutput: (String) -> Unit = {},
        scope: ProjectScope? = null,
        allowOutside: Boolean = false,
    ): DevToolResult {
        val canonical = canonical(call.tool)
        var normalized = if (canonical.isBlank() || canonical == call.tool) call else DevCall(canonical, call.args)
        var tool = canonical.ifBlank { call.tool }
        // v0.1.55：模型直接写旧工具名（ui_dump / screen_foreground / app_launch / send_message / apk_verify_v2 等）也能直连执行
        if (tool !in knownTools) {
            LegacyMcpBridge.toDirect(LegacyMcpBridge.Block("", call.tool, call.args))?.let { mapped ->
                normalized = mapped
                tool = ToolRegistry.canonical(mapped.tool).ifBlank { mapped.tool }
            }
        }
        // v0.1.93：Android/Gradle 构建必须走项目内 build.sh，禁止直接拼接 gradle 命令
        BuildScriptGuard.rejectDirectGradle(tool, normalized.args)?.let { msg ->
            return DevToolResult(false, tool, titleOf(tool), detailOf(normalized.args), msg)
        }
        preflight(root, normalized, context)?.let { return it }
        val rawResult = try {
            DevSandbox.execute(root, normalized, context, onOutput, scope, allowOutside)
        } catch (e: Exception) {
            DevToolResult(
                ok = false,
                tool = tool,
                title = titleOf(tool),
                detail = detailOf(call.args),
                output = "工具「${titleOf(tool)}」执行异常，已安全降级：${e.message ?: "未知错误"}。请检查参数、环境状态（env_list）后重试；不要重复原样调用。",
            )
        }
        // v0.1.93：确定性压缩工具输出（保留错误行/路径/关键标记，头尾各 2000 字上限）
        val condensed = ToolOutputCondenser.project(tool, rawResult.output, rawResult.ok)
        val withDigest = if (!rawResult.ok && rawResult.output.length > 500) {
            val digest = ToolOutputCondenser.failFastDigest(rawResult.output, 5)
            if (digest.isNotBlank()) "【失败摘要】\n$digest\n---\n$condensed" else condensed
        } else condensed
        return rawResult.copy(output = withDigest)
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
