package com.muyun.miao.core.dev

import com.muyun.miao.core.model.Conversation

/**
 * v0.5.5：产出文件按「用户需求形态」过滤。
 * 用户要的是 APK，就只展示 APK，不把 Java/说明等过程文件混在产出文件列表里；
 * 需求形态从会话最后一条用户消息推断，并按会话绑定的沙盒项目（projectSlug / projectDir）归属到对应项目。
 * 纯逻辑，便于单测。
 */
object OutputDemand {

    private val APK_RE = Regex("""(\.apk\b|\bapk\b|安装包|安卓应用|安卓软件|安卓\s*app|android\s*app|打包成\s*apk)""")
    private val HTML_RE = Regex("""(\.html?\b|\bhtml\b|网页|网站|web\s*页面|web\s*app|h5|前端页面|落地页|landing\s*page)""")
    private val DOC_RE = Regex("""(\.md\b|\.docx?\b|\.pdf\b|文档|报告|方案书|方案|论文|说明书|markdown|word\s*文档)""")
    private val IMAGE_RE = Regex("""(\.png\b|\.jpe?g\b|\.webp\b|图片|海报|logo|插画|壁纸|图标)""")
    private val DATA_RE = Regex("""(\.xlsx?\b|\.csv\b|表格|数据表|统计表|excel)""")
    private val CODE_RE = Regex("""(源码|源代码|源码包|脚本|\.java\b|\.kt\b|\.py\b|\bpython\b代码|\bjava\b代码)""")

    /**
     * 推断用户需求的目标成果类型，返回 WorkspaceGrouping 的类型 key；无法判断返回 null。
     * 优先级：APK（提安装包/安卓应用直接视为要成品）→ 网页 → 文档 → 图片 → 数据 → 源码。
     */
    fun requestedKind(text: String): String? {
        val low = text.lowercase()
        if (low.isBlank()) return null
        return when {
            APK_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_APK
            HTML_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_HTML
            DOC_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_DOC
            IMAGE_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_IMAGE
            DATA_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_DATA
            CODE_RE.containsMatchIn(low) -> WorkspaceGrouping.KEY_CODE
            else -> null
        }
    }

    /** 会话绑定的沙盒项目 slug（优先 projectSlug，回退从 projectDir 解析 projects/<slug>）。 */
    fun projectSlugOf(conv: Conversation): String {
        val direct = conv.projectSlug?.trim().orEmpty()
        if (direct.isNotEmpty()) return direct
        val dir = conv.projectDir.replace('\\', '/')
        return Regex("""(?:^|/)projects/([^/]+)""").find(dir)?.groupValues?.getOrNull(1).orEmpty()
    }

    /**
     * 从会话列表推导「项目 slug → 需求类型」。
     * 同一项目多个会话时，最新会话优先；最新会话推断不出类型则继续看更早的会话。
     */
    fun wantedKindByProject(conversations: List<Conversation>): Map<String, String> {
        val out = HashMap<String, String>()
        val sorted = conversations.sortedByDescending { it.updatedAt }
        for (c in sorted) {
            val slug = projectSlugOf(c).takeIf { it.isNotBlank() } ?: continue
            if (out.containsKey(slug)) continue
            val lastUser = c.messages.lastOrNull { it.role == "user" }?.content.orEmpty()
            val kind = requestedKind(lastUser) ?: continue
            out[slug] = kind
        }
        return out
    }

    /**
     * 按需求过滤产出文件：
     * - 文件属于某项目且该项目有明确需求类型 → 只保留该类型文件；
     * - 需求类型未知或文件不在 projects/<slug> 下 → 全部保留（不误删历史散文件）。
     */
    fun filterForDemand(files: List<DevFile>, wantedByProject: Map<String, String>): List<DevFile> {
        if (wantedByProject.isEmpty()) return files
        return files.filter { f ->
            val slug = WorkspaceGrouping.projectSlugOf(f.relPath)
            val want = if (slug.isNotEmpty()) wantedByProject[slug] else null
            want == null || WorkspaceGrouping.typeKeyOf(f) == want
        }
    }

    /** 被需求过滤隐藏的文件数（用于界面提示「已隐藏 N 个非交付文件」）。 */
    fun hiddenCount(files: List<DevFile>, wantedByProject: Map<String, String>): Int =
        files.size - filterForDemand(files, wantedByProject).size
}
