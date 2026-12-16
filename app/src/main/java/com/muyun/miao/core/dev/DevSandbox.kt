package com.muyun.miao.core.dev

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * 内置开发沙盒的 AI 工具调用解析与执行器。
 * AI 在回复中输出 <<<DEV_CALL>>>{json}<<<END_DEV_CALL>>> 标记块，系统解析后在 Mychangwu 内执行，
 * 结果作为工具消息回填给模型继续开发（完全本地执行，不依赖外部服务）。
 */
data class DevCall(val tool: String, val args: JSONObject)

data class DevToolResult(
    val ok: Boolean,
    val tool: String,
    /** 中文动作名（写入文件 / 运行 / 读取文件 …）。 */
    val title: String,
    /** 一行摘要（路径 / 命令），展示在 dsh-Go 风格工具行。 */
    val detail: String,
    /** 结果详情（展开查看）。 */
    val output: String,
    /** 本次写入 / 交付的文件（相对 Mychangwu 路径）。 */
    val files: List<String> = emptyList(),
    /** 可直接预览运行的文件（HTML / 图片 / SVG 等）。 */
    val previewFile: String = "",
)

object DevSandbox {
    const val START_MARKER = "<<<DEV_CALL>>>"
    const val END_MARKER = "<<<END_DEV_CALL>>>"

    /** 内置沙盒工具清单（同时写入系统提示）。 */
    val tools: List<Pair<String, String>> = listOf(
        "write_file" to "在沙盒中写入/创建文件（按类型自动分类到 Mychangwu，可带 project 项目名）",
        "read_file" to "读取沙盒中已有文件的内容",
        "list_files" to "列出沙盒中已有产物文件（可带 category 过滤）",
        "make_dir" to "在沙盒中创建目录",
        "run" to "运行沙盒能力：command 执行 mkdir/ls/cat/echo/pwd 等基础命令，或 path 运行/预览已有 HTML 应用",
        "preview" to "标记一个 HTML/图片文件为可预览产物",
        "delete_file" to "删除沙盒中的文件",
        "browse" to "内置浏览器：action=open 在应用内浏览器打开网址/搜索；action=read 读取网页正文",
        "subagent" to "子代理：role（researcher/coder/reviewer/writer）+ task，独立完成后交回结果",
        "phone_list_files" to "列出手机共享存储目录（需所有文件访问权限）",
        "phone_read_file" to "读取手机共享存储文本文件（需所有文件访问权限）",
        "phone_open_app" to "按应用名或包名打开手机上的应用",
        "phone_open_url" to "在内置浏览器中打开网址/搜索",
        "phone_action" to "手机全局动作：back/home/recents/notifications（需无障碍或 Root）",
        "phone_shell" to "以 Root/Shizuku（降级 shell）执行手机 Shell 命令",
        "phone_status" to "查看手机控制权限与能力状态",
        "env_list" to "列出真实内置 Linux 开发环境（Alpine PRoot）与已安装的环境/工具记录（统一目录 Mychangwu/环境，manifest.json + 工具清单.md）",
        "env_install" to "在真实 Alpine Linux 容器内安装内置环境（env=android 应用开发/quick 快速开发/reverse 逆向/compile 编译 APK）或下载/登记工具到统一目录并记录：name、url 或 path、env、note；已存在自动复用不重复下载",
        "env_call" to "直接在真实 Linux 容器内调用已安装环境/工具（无需重新下载/安装）：name（环境 key / 工具名/ID）+ command（可选命令，在容器内真实执行）",
        "env_remove" to "移除已安装环境标记或删除工具文件及记录，释放空间：name 或 id",
    )

    /** 从模型回复中解析第一处工具调用标记；格式不合法返回 null。 */
    fun parseCall(content: String): DevCall? {
        val start = content.indexOf(START_MARKER)
        if (start < 0) return null
        val after = start + START_MARKER.length
        val end = content.indexOf(END_MARKER, after)
        val raw = (if (end > after) content.substring(after, end) else content.substring(after)).trim()
        val jsonText = raw
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        return runCatching {
            val obj = JSONObject(jsonText)
            val rawTool = obj.optString("tool").ifBlank { obj.optString("name") }.trim()
            if (rawTool.isBlank()) return@runCatching null
            DevCall(normalizeTool(rawTool), obj)
        }.getOrNull()
    }

    /** 去掉回复中的工具调用标记，保留其它正文。 */
    fun stripCall(content: String): String {
        val start = content.indexOf(START_MARKER)
        if (start < 0) return content
        val after = start + START_MARKER.length
        val end = content.indexOf(END_MARKER, after)
        val tail = if (end >= 0) content.substring(end + END_MARKER.length) else ""
        return (content.substring(0, start) + tail).trim()
    }

    private fun normalizeTool(raw: String): String = when (raw.lowercase()) {
        "write", "write_file", "create_file", "save_file", "写入", "写文件" -> "write_file"
        "read", "read_file", "读取" -> "read_file"
        "list", "ls", "list_files", "列出" -> "list_files"
        "mkdir", "make_dir", "mkdir_p" -> "make_dir"
        "run", "exec", "execute", "shell", "运行" -> "run"
        "preview", "open_preview", "预览" -> "preview"
        "delete", "delete_file", "rm", "删除" -> "delete_file"
        else -> raw.lowercase()
    }

    private fun titleOf(tool: String): String = when (tool) {
        "write_file" -> "写入文件"
        "read_file" -> "读取文件"
        "list_files" -> "列出文件"
        "make_dir" -> "创建目录"
        "run" -> "运行"
        "preview" -> "预览"
        "delete_file" -> "删除文件"
        "browse" -> "内置浏览器"
        "subagent" -> "子代理"
        "phone_list_files" -> "手机文件列表"
        "phone_read_file" -> "读取手机文件"
        "phone_open_app" -> "打开应用"
        "phone_open_url" -> "打开网页"
        "phone_action" -> "手机操作"
        "phone_shell" -> "Shell"
        "phone_status" -> "手机控制状态"
        "env_list" -> "环境与工具清单"
        "env_install" -> "安装环境/工具"
        "env_call" -> "调用环境工具"
        "env_remove" -> "移除环境/工具"
        else -> "工具"
    }

    /** 解析工作区内的已有文件（允许「分类/子目录/文件名」相对路径）。 */
    private fun findExisting(root: File, rawPath: String): File? {
        val raw = rawPath.trim().replace('\\', '/').trimStart('/').removePrefix("${DevWorkspace.ROOT_NAME}/")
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

    /** 在沙盒工作区内执行一次工具调用。所有读写都限制在 root 内；env_* 需要 context 调用内置 Linux 环境。 */
    fun execute(root: File, call: DevCall, context: Context? = null): DevToolResult {
        val args = call.args
        val tool = call.tool
        val title = titleOf(tool)
        val rawPath = args.optString("path").ifBlank { args.optString("file") }.ifBlank { args.optString("name") }.trim()
        val project = args.optString("project").trim()
        return when (tool) {
            "write_file", "create_file" -> {
                val content = args.optString("content")
                if (rawPath.isBlank()) {
                    return DevToolResult(false, tool, title, "（缺少 path）", "write_file 需要 path 与 content 参数")
                }
                if (!args.has("content")) {
                    return DevToolResult(false, tool, title, rawPath, "write_file 缺少 content 内容字段")
                }
                val target = DevWorkspace.writeText(root, rawPath, content, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "路径不合法或超出工作区：$rawPath")
                val rel = DevWorkspace.relPathOf(root, target)
                val cat = DevCategories.firstOrNull { rel.startsWith(it.dir + "/") }?.label ?: "其他"
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = rel,
                    output = "已写入 $rel\n分类：$cat · 大小：${DevWorkspace.sizeLabel(target.length())} · ${content.length} 字符\n位置：${target.absolutePath}",
                    files = listOf(rel),
                    previewFile = rel.takeIf { DevWorkspace.previewKind(target.name) == "web" || DevWorkspace.previewKind(target.name) == "image" || DevWorkspace.previewKind(target.name) == "svg" }.orEmpty(),
                )
            }
            "read_file" -> {
                val file = findExisting(root, rawPath) ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val text = DevWorkspace.readText(file, 12_000)
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = DevWorkspace.relPathOf(root, file),
                    output = text.ifBlank { "（空文件）" },
                )
            }
            "list_files" -> {
                val filterLabel = args.optString("category").trim()
                val catKey = when {
                    filterLabel.isBlank() -> null
                    else -> DevCategories.firstOrNull { it.key == filterLabel || it.label == filterLabel || it.dir == filterLabel }?.key
                        ?: when (filterLabel.lowercase()) {
                            "app", "apps" -> "app"
                            "code" -> "code"
                            "doc", "docs" -> "doc"
                            "image", "images" -> "image"
                            "data" -> "data"
                            else -> null
                        }
                }
                val files = DevWorkspace.listFiles(root, catKey).take(80)
                val out = if (files.isEmpty()) {
                    "工作区为空（根目录：${root.absolutePath}）"
                } else {
                    files.joinToString("\n") { f ->
                        "${f.relPath} · ${DevWorkspace.sizeLabel(f.size)} · ${DevWorkspace.timeLabel(f.lastModified)}"
                    }
                }
                DevToolResult(
                    ok = true,
                    tool = tool,
                    title = title,
                    detail = if (filterLabel.isBlank()) root.absolutePath else filterLabel,
                    output = out,
                )
            }
            "make_dir" -> {
                if (rawPath.isBlank()) return DevToolResult(false, tool, title, "（缺少 path）", "make_dir 需要 path 参数")
                val dir = DevWorkspace.mkdir(root, rawPath, project)
                    ?: return DevToolResult(false, tool, title, rawPath, "目录路径不合法：$rawPath")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, rel, "已创建目录 $rel\n位置：${dir.absolutePath}")
            }
            "preview" -> {
                val file = findExisting(root, rawPath) ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val rel = DevWorkspace.relPathOf(root, file)
                val kind = DevWorkspace.previewKind(file.name)
                if (kind == "binary") {
                    return DevToolResult(false, tool, title, rel, "该文件类型不支持直接预览：$rel")
                }
                DevToolResult(true, tool, title, rel, "已准备预览 $rel（${DevWorkspace.sizeLabel(file.length())}）", files = listOf(rel), previewFile = rel)
            }
            "delete_file" -> {
                val file = findExisting(root, rawPath) ?: return DevToolResult(false, tool, title, rawPath, "文件不存在：$rawPath")
                val rel = DevWorkspace.relPathOf(root, file)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(ok, tool, title, rel, if (ok) "已删除 $rel" else "删除失败：$rel")
            }
            "run" -> runInSandbox(root, tool, title, rawPath, project, args)
            "env_list" -> {
                val installed = DevEnvironment.refreshSizes(context, root)
                val sb = StringBuilder()
                if (context != null) {
                    sb.appendLine("真实 Linux 基础环境：${if (LinuxEnv.isInstalled(context)) "已就绪（Alpine Linux 3.21 / PRoot，rootfs=${LinuxEnv.rootfsDir(context).absolutePath}）" else "未初始化（首次 env_install 会自动从 APK 内置资产释放，无需联网）"}")
                }
                sb.appendLine("统一目录：${DevEnvironment.envRoot(root).absolutePath}（记录：${DevEnvironment.MANIFEST_NAME} / ${DevEnvironment.INDEX_NAME}）")
                sb.appendLine("内置环境（在真实 Alpine Linux 容器内安装；未安装可直接 env_install env=<key>）：")
                DevEnvironment.builtinEnvs.forEach { env ->
                    val ready = context != null && DevEnvironment.isBuiltinReady(context, env.key)
                    sb.appendLine("- ${env.key}｜${env.name}｜${env.subtitle}｜${if (ready) "已安装（可直接 env_call name=${env.key}）" else "未安装"}｜${env.approxSize}")
                }
                sb.appendLine("已安装/登记记录（共 ${installed.size} 项）：")
                if (installed.isEmpty()) {
                    sb.appendLine("（暂无，可先用 env_install 安装内置环境）")
                } else {
                    installed.forEach { r ->
                        sb.appendLine("- ${r.id}｜${r.name}｜${r.kindLabel}｜envKey=${r.envKey}｜入口=${r.entry}｜来源=${r.source}｜${DevWorkspace.sizeLabel(r.sizeBytes)}")
                    }
                }
                DevToolResult(
                    ok = true, tool = tool, title = title,
                    detail = "已记录 ${installed.size} 项 · Linux ${if (context != null && LinuxEnv.isInstalled(context)) "就绪" else "未初始化"}",
                    output = sb.toString().trimEnd(),
                )
            }
            "env_install" -> {
                val envKey = args.optString("env").ifBlank { args.optString("environment") }.trim()
                val toolName = args.optString("name").ifBlank { args.optString("tool_name") }.trim()
                val url = args.optString("url").trim()
                val path = args.optString("path").ifBlank { args.optString("file") }.trim()
                val note = args.optString("note").trim()
                val result = when {
                    toolName.isNotBlank() && url.isNotBlank() ->
                        DevEnvironment.installFromUrl(context, root, toolName, url, envKey.ifBlank { "custom" }, note)
                    toolName.isNotBlank() && path.isNotBlank() ->
                        DevEnvironment.registerLocal(context, root, toolName, path, envKey.ifBlank { "custom" }, note)
                    path.isNotBlank() ->
                        DevEnvironment.registerLocal(context, root, envKey.ifBlank { "custom" }, path, envKey.ifBlank { "custom" }, note)
                    envKey.isNotBlank() -> {
                        if (context == null) {
                            EnvOpResult(false, "当前环境无法调用内置 Linux 容器（缺少 context）")
                        } else {
                            val keys = if (envKey == "all") DevEnvironment.builtinEnvs.map { it.key } else listOf(envKey)
                            var okAll = true
                            val msgs = mutableListOf<String>()
                            var lastRecord: EnvRecord? = null
                            keys.forEach { k ->
                                val r = DevEnvironment.installBuiltin(context, root, k)
                                if (!r.ok) okAll = false
                                msgs += r.message
                                lastRecord = r.record ?: lastRecord
                            }
                            EnvOpResult(okAll, msgs.joinToString("\n"), lastRecord)
                        }
                    }
                    else -> EnvOpResult(
                        false,
                        "env_install 参数不足：安装内置环境用 env=android/quick/reverse/compile/all；下载工具用 name + url；登记已有文件用 name + path。",
                    )
                }
                DevToolResult(
                    ok = result.ok, tool = tool, title = title,
                    detail = listOf(toolName, envKey, url, path).firstOrNull { it.isNotBlank() }.orEmpty(),
                    output = result.message,
                    previewFile = "",
                )
            }
            "env_call" -> {
                val target = args.optString("name").ifBlank { args.optString("tool") }.ifBlank { args.optString("env") }.ifBlank { args.optString("id") }.trim()
                val command = args.optString("command").ifBlank { args.optString("args") }.ifBlank { args.optString("arg") }.trim()
                if (context == null) {
                    DevToolResult(false, tool, title, target, "当前环境无法调用内置 Linux 容器（缺少 context）")
                } else {
                    val result = DevEnvironment.call(context, root, target, command)
                    DevToolResult(
                        ok = result.ok, tool = tool, title = title,
                        detail = result.record?.let { "${it.name}（${it.entry}）" } ?: target,
                        output = result.message,
                    )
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
            else -> DevToolResult(
                false, tool, title, call.tool,
                "未知沙盒工具「${call.tool}」。可用工具：" + tools.joinToString("、") { it.first },
            )
        }
    }

    private fun runInSandbox(
        root: File,
        tool: String,
        title: String,
        rawPath: String,
        project: String,
        args: JSONObject,
    ): DevToolResult {
        // 1) run path：运行/预览已有文件
        if (rawPath.isNotBlank()) {
            val file = findExisting(root, rawPath) ?: DevWorkspace.resolveTarget(root, rawPath, project)?.takeIf { it.exists() }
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
                "text" -> DevToolResult(
                    ok = true, tool = tool, title = title, detail = rel,
                    output = "已读取 $rel（${DevWorkspace.sizeLabel(file.length())}）：\n" + DevWorkspace.readText(file, 1500),
                )
                else -> DevToolResult(false, tool, title, rel, "该文件类型不支持在沙盒中运行：$rel")
            }
        }
        // 2) run command：极简内置命令解释器
        val command = args.optString("command").ifBlank { args.optString("cmd") }.trim()
        if (command.isBlank()) {
            return DevToolResult(false, tool, title, "（缺少 path / command）", "run 需要 path（运行已有文件）或 command（mkdir/ls/cat/echo/pwd/rm）")
        }
        val detail = command.replace("\n", " ").take(120)
        val parts = command.split(Regex("\\s+")).filter { it.isNotBlank() }
        val head = parts.firstOrNull()?.lowercase().orEmpty()
        val rest = parts.drop(1)
        return when (head) {
            "pwd" -> DevToolResult(true, tool, title, detail, root.absolutePath)
            "ls", "dir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                val files = if (target != null) {
                    val cat = DevCategories.firstOrNull { it.key == target || it.dir == target || it.label == target }
                    if (cat != null) DevWorkspace.listFiles(root, cat.key)
                    else (runCatching { File(root, target).listFiles()?.toList() }.getOrNull() ?: emptyList())
                        .filter { it.isFile }
                        .map { f ->
                            DevFile(f.absolutePath, f.name, DevWorkspace.relPathOf(root, f), "other", f.length(), f.lastModified())
                        }
                } else {
                    DevWorkspace.listFiles(root)
                }
                DevToolResult(
                    true, tool, title, detail,
                    if (files.isEmpty()) "（空）" else files.joinToString("\n") { "${it.relPath} · ${DevWorkspace.sizeLabel(it.size)}" },
                )
            }
            "mkdir" -> {
                val target = rest.lastOrNull { !it.startsWith("-") }
                    ?: return DevToolResult(false, tool, title, detail, "mkdir 需要目录路径")
                val dir = DevWorkspace.mkdir(root, target, project)
                    ?: return DevToolResult(false, tool, title, detail, "目录路径不合法：$target")
                val rel = DevWorkspace.relPathOf(root, dir)
                DevToolResult(true, tool, title, detail, "已创建目录 $rel")
            }
            "cat", "type" -> {
                val target = rest.lastOrNull() ?: return DevToolResult(false, tool, title, detail, "cat 需要文件路径")
                val file = findExisting(root, target) ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                DevToolResult(true, tool, title, detail, DevWorkspace.readText(file, 6000).ifBlank { "（空文件）" })
            }
            "echo" -> {
                val gt = command.indexOf('>')
                if (gt < 0) {
                    DevToolResult(true, tool, title, detail, command.removePrefix("echo").trim().trim('"'))
                } else {
                    val text = command.substringAfter("echo").substringBefore('>').trim().trim('"').trim('\'')
                    val target = command.substring(gt + 1).trim().trim('"')
                    val file = DevWorkspace.writeText(root, target, text + "\n", project)
                        ?: return DevToolResult(false, tool, title, detail, "目标路径不合法：$target")
                    val rel = DevWorkspace.relPathOf(root, file)
                    DevToolResult(true, tool, title, detail, "已写入 $rel", files = listOf(rel))
                }
            }
            "rm", "del" -> {
                val target = rest.lastOrNull { !it.startsWith("-") } ?: return DevToolResult(false, tool, title, detail, "rm 需要文件路径")
                val file = findExisting(root, target) ?: return DevToolResult(false, tool, title, detail, "文件不存在：$target")
                val rel = DevWorkspace.relPathOf(root, file)
                val ok = DevWorkspace.delete(root, file)
                DevToolResult(ok, tool, title, detail, if (ok) "已删除 $rel" else "删除失败：$rel")
            }
            else -> DevToolResult(
                ok = false, tool = tool, title = title, detail = detail,
                output = "沙盒内置运行器仅支持：mkdir / ls / cat / echo / pwd / rm 与 HTML/JS/CSS 的 WebView 预览运行；" +
                    "当前命令「$head」无法在手机端执行。请改用 write_file 生成文件后用 run path 预览。",
            )
        }
    }
}
