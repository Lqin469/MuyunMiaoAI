package com.muyun.miao.core.model

import java.security.MessageDigest
import java.util.Locale

/**
 * v0.1.96：沙盒项目与项目绑定的纯逻辑（无 Android 依赖，便于单测）。
 * - 项目类型只认 local / sandbox；
 * - 名称非空且不重名（忽略大小写）；slug 只做 ASCII 安全化，仅 slug 冲突时追加 -2/-3；
 * - 快选排序：有 lastUsedAt 的最近使用置顶，其余按 createdAt 倒序；
 * - 新建会话继承仅针对 sandbox 项目，且只复制字段不创建目录。
 */
object SandboxProjects {
    const val TYPE_LOCAL = "local"
    const val TYPE_SANDBOX = "sandbox"
    const val PROJECTS_SEGMENT = "projects"
    private const val MAX_SLUG_BASE = 40

    /** 沙盒项目相对 Mychangwu 的固定目录形式 projects/<slug>/。 */
    fun dirOf(slug: String): String = "$PROJECTS_SEGMENT/$slug/"

    /** 校验项目名；返回错误提示，合法返回 null。 */
    fun validateName(rawName: String, existing: List<SandboxProject>): String? {
        val name = rawName.trim()
        if (name.isEmpty()) return "项目名称不能为空"
        if (existing.any { it.name.trim().equals(name, ignoreCase = true) }) {
            return "已存在同名项目「$name」，请换一个名称"
        }
        return null
    }

    /** 由项目名生成 slug 基名（不含冲突序号）：ASCII 安全化；非 ASCII 名称使用稳定短哈希。 */
    fun slugBase(rawName: String): String {
        val name = rawName.trim()
        val ascii = name.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(MAX_SLUG_BASE)
            .trim('-')
        if (ascii.isNotBlank()) return ascii
        // 中文等非 ASCII 名称：用名称的稳定短哈希，避免回退成「默认目录名」或空 slug
        val digest = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8))
        val hex = digest.take(5).joinToString("") { "%02x".format(it) }
        return "project-$hex"
    }

    /**
     * 生成唯一 slug：只在生成的 slug 已被占用（列表或磁盘已有目录）时追加 -2、-3…。
     * @param existingSlugs 列表中已有 slug
     * @param existingDirs 磁盘 Mychangwu/projects 下已有目录名
     */
    fun uniqueSlug(
        rawName: String,
        existingSlugs: Collection<String>,
        existingDirs: Collection<String> = emptyList(),
    ): String {
        val base = slugBase(rawName)
        val taken = (existingSlugs + existingDirs).map { it.trim().lowercase(Locale.ROOT) }.toSet()
        if (base.lowercase(Locale.ROOT) !in taken) return base
        var n = 2
        while (true) {
            val candidate = "$base-$n"
            if (candidate.lowercase(Locale.ROOT) !in taken) return candidate
            n++
        }
    }

    /** 快选列表排序：有 lastUsedAt 的置顶（最近使用在前），其余按 createdAt 倒序。 */
    fun sortedForPicker(projects: List<SandboxProject>): List<SandboxProject> =
        projects.sortedWith(
            compareByDescending<SandboxProject> { it.lastUsedAt != null }
                .thenByDescending { it.lastUsedAt ?: Long.MIN_VALUE }
                .thenByDescending { it.createdAt },
        )

    /** 会话是否处于可用的沙盒项目绑定。 */
    fun isSandboxBound(conv: Conversation?): Boolean =
        conv != null &&
            conv.projectType == TYPE_SANDBOX &&
            !conv.projectDir.isNullOrBlank() &&
            !conv.projectSlug.isNullOrBlank()

    /**
     * 新建会话继承：当前会话为沙盒项目时，复制 projectType/projectSlug/projectDir/projectName
     * （同时镜像旧 boundDir/boundDirName），不创建目录；否则返回空白新会话。
     */
    fun newConversationInheriting(current: Conversation?, id: Long, now: Long): Conversation {
        val base = Conversation(id = id, title = "新对话", messages = emptyList(), updatedAt = now)
        if (!isSandboxBound(current) || current == null) return base
        val projectDir = current.projectDir.trim()
        val projectName = current.projectName.trim().ifBlank { current.boundDirName.trim() }.ifBlank { current.projectSlug.orEmpty() }
        return base.copy(
            projectType = TYPE_SANDBOX,
            projectName = projectName,
            projectDir = projectDir,
            projectSlug = current.projectSlug,
            boundDir = projectDir,
            boundDirName = projectName,
            projectAuto = false,
            folderId = 0L,
        )
    }
}
