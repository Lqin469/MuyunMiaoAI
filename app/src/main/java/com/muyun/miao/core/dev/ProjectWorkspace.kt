package com.muyun.miao.core.dev

import java.io.File

/**
 * v0.1.96：会话当前工作目录（只认 projectDir + projectType）。
 * - sandbox：基准根 = Mychangwu/projects/<slug>/（projectDir 固定为 projects/<slug>/）；
 * - local：基准根 = 本地绝对路径（Android 层负责把 SAF URI 解析为路径）；
 * - 空类型 / 空目录 = 未启用 scoped 模式，回退旧工作区逻辑（保持历史会话与本地行为不变）。
 */
data class ProjectScope(
    val type: String,
    val dir: String,
    val slug: String? = null,
    val name: String = "",
) {
    val isActive: Boolean get() = (type == TYPE_SANDBOX || type == TYPE_LOCAL) && dir.isNotBlank()

    companion object {
        const val TYPE_LOCAL = "local"
        const val TYPE_SANDBOX = "sandbox"

        fun of(projectType: String, projectDir: String, projectSlug: String?, projectName: String): ProjectScope? {
            val t = projectType.trim().lowercase()
            val d = projectDir.trim()
            if ((t != TYPE_SANDBOX && t != TYPE_LOCAL) || d.isBlank()) return null
            return ProjectScope(t, d, projectSlug?.trim()?.takeIf { it.isNotBlank() }, projectName.trim())
        }
    }
}

sealed class ScopedPathResult {
    data class Ok(val file: File) : ScopedPathResult()
    data class Outside(val rawPath: String) : ScopedPathResult()
    data class Invalid(val message: String) : ScopedPathResult()
}

/**
 * 当前工作目录路径解析（纯 Kotlin，无 Android 依赖，可直接单测）：
 * - 相对路径、未指定路径（allowBlank=true）落在基准根；
 * - 项目根内绝对路径允许；项目根外绝对路径返回 outside_workspace（等待用户确认，调用方不得写入）。
 */
object ProjectWorkspace {
    const val OUTSIDE_WORKSPACE = "outside_workspace"
    const val PROJECTS_SEGMENT = "projects"

    /** 由 projectDir 解析沙盒项目基准根；只接受 projects/<slug>/ 形式，防止越出 projects 目录。 */
    fun sandboxBase(workspaceRoot: File, scope: ProjectScope): File? {
        if (scope.type != ProjectScope.TYPE_SANDBOX) return null
        val rel = scope.dir.trim().replace('\\', '/').trim('/')
        val segs = rel.split('/').filter { it.isNotBlank() }
        if (segs.size != 2 || segs[0] != PROJECTS_SEGMENT) return null
        val slug = segs[1]
        if (slug.isBlank() || slug == "." || slug == ".." || slug.contains("..")) return null
        return runCatching { File(File(workspaceRoot, PROJECTS_SEGMENT), slug).canonicalFile }.getOrNull()
    }

    /** 解析本地绝对路径基准根；URI（content/file）由 Android 层先行解析。 */
    fun localBase(scope: ProjectScope): File? {
        if (scope.type != ProjectScope.TYPE_LOCAL) return null
        val d = scope.dir.trim()
        val isAbs = d.startsWith("/") || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(d)
        if (!isAbs) return null
        return runCatching { File(d).canonicalFile }.getOrNull()
    }

    /**
     * 解析 scoped 路径。
     * @param allowBlank true 时空白路径解析为基准根（list_files / search_files / run pwd 等）。
     * @param allowOutside v0.1.99：仅当用户已在确认卡片中明确允许本次访问项目根外路径时传 true；
     *   根内/根外均返回 Ok，content:// 仍返回 Outside（无法映射为文件）。
     */
    fun resolve(base: File, rawPath: String, allowBlank: Boolean = false, allowOutside: Boolean = false): ScopedPathResult {
        val raw = rawPath.trim()
        if (raw.isBlank()) {
            return if (allowBlank) {
                ScopedPathResult.Ok(base)
            } else {
                ScopedPathResult.Invalid("缺少路径")
            }
        }
        if (raw.startsWith("content://")) return ScopedPathResult.Outside(raw)
        val baseCanon = runCatching { base.canonicalFile }.getOrNull()
            ?: return ScopedPathResult.Invalid("当前工作目录不可用")
        val normalized = raw.replace('\\', '/')
        val isAbs = normalized.startsWith("/") || Regex("^[A-Za-z]:/").containsMatchIn(normalized)
        val target = if (isAbs) File(normalized) else File(baseCanon, normalized)
        val canon = runCatching { target.canonicalFile }.getOrNull()
            ?: return ScopedPathResult.Invalid("路径不合法：$raw")
        val basePath = baseCanon.path.trimEnd(File.separatorChar)
        val inside = canon.path == basePath || canon.path.startsWith(basePath + File.separator)
        return when {
            inside -> ScopedPathResult.Ok(canon)
            allowOutside -> ScopedPathResult.Ok(canon)
            else -> ScopedPathResult.Outside(raw)
        }
    }

    /** 路径相对基准根显示（不在根内返回原文件名）。 */
    fun displayRel(base: File, file: File): String = runCatching {
        val basePath = base.canonicalFile.path.trimEnd(File.separatorChar)
        val path = file.canonicalFile.path
        if (path == basePath) "" else path.removePrefix(basePath + File.separator).replace('\\', '/')
    }.getOrDefault(file.name)

    /** 统一 outside_workspace 提示：明确未执行、等待用户确认，禁止静默写入根外路径。 */
    fun outsideMessage(rawPath: String, base: File): String =
        "$OUTSIDE_WORKSPACE：路径「$rawPath」在当前工作目录（${base.absolutePath}）之外，本次未执行；" +
            "访问项目根外路径需要等待用户确认。"
}
