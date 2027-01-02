package com.muyun.miao.core.dev

import org.json.JSONArray
import org.json.JSONObject

/**
 * v0.3.13：内置工具描述与 JSON Schema 元数据（原内嵌于 core.ai.NativeToolCatalog）。
 * 下沉到 core.dev 与 DevSandbox / ToolRegistry 同层，供 core.module.BuiltinDescriptors 与 core.ai 共同引用，
 * 消除 core.module -> core.ai 反向依赖与 ai/module 循环依赖。
 */
object BuiltinToolSchemas {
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
        "skill_install" to "安装 Skills/插件/模块工具包：path 指向聊天附件（已自动保存到工作区 附件/）或工作区里的 .zip/.md/目录，或直接传 content 文本；装好后自动启用。",
        "deliver" to "交付成品（内置交付功能）：调用并列出最终交付文件 files（要 APP 必须 .apk、网页 .html、文档最终文档）+ summary 交付说明 + kind 形态；系统据此生成交付卡片。",
        "mcp_register" to "注册 MCP 服务到应用设置：传 url 或工作区 mcp.json 的 path（需要鉴权时传 token 或 headers 每行 Key: Value）；自动连接拉取工具，立即出现在「设置 → MCP 服务」。",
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

    /** 内置工具描述（未知工具回退 ToolRegistry.titleOf）。 */
    fun descriptionOf(name: String): String =
        builtinDescriptions[name] ?: ToolRegistry.titleOf(name)

    /** 内置工具 JSON Schema。 */
    fun schemaOf(name: String): JSONObject = schemaOfInternal(name)

    /** 空参数对象 Schema（MCP 工具缺省 schema 兜底）。 */
    fun emptySchema(): JSONObject = SchemaBuilder().build()

    private fun schemaOfInternal(name: String): JSONObject {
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
            "skill_install" -> {
                b.str("path", "附件或工作区内的 .zip / .md / .txt / 文件夹路径（如 附件/xxx.zip）")
                b.str("content", "直接要安装的 Skills/插件正文（SKILL.md 内容，与 path 二选一）")
                b.str("name", "插件名（使用 content 安装时可选）")
            }
            "deliver" -> {
                b.arr("files", "交付文件路径列表（工作区相对路径、项目相对路径或 /storage/emulated/0/Mychangwu/... 均可）；只列最终成品", req = true)
                b.str("summary", "交付说明：产物是什么、如何安装/打开、已知限制（1-3 句）")
                b.str("kind", "成果形态：auto/apk/web/doc/code", enum = listOf("auto", "apk", "web", "doc", "code"))
            }
            "mcp_register" -> {
                b.str("name", "服务器名称（如 xie-mcp）")
                b.str("url", "Streamable HTTP 地址（http:// 或 https:// 开头，如 http://127.0.0.1:8788/mcp）；与 path 二选一")
                b.str("path", "工作区里的 mcp.json 路径（如 projects/xie-mcp-bridge/mcp.json）；与 url 二选一")
                b.str("headers", "自定义请求头，每行 Key: Value（可选）")
                b.str("token", "访问令牌（可选）：非空且 headers 未显式含 Authorization 时，作为 Authorization: Bearer <token> 发送；HTTP 401 时填写")
                b.str("scope", "作用域 global/project（默认 global）", enum = listOf("global", "project"))
            }
            else -> Unit
        }
        return b.build()
    }
}
