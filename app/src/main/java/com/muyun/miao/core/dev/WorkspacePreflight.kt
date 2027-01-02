package com.muyun.miao.core.dev

import java.io.File

/**
 * v0.5.1：容器命令执行前的「工作区/项目目录」预检与自动映射（纯逻辑可单测 + 文件探测）。
 *
 * 背景：截图报错 `ls: /root/workspace/projects: No such file or directory` 等 ——
 * 宿主机工作区根与容器 `/root/workspace` 绑定不一致（如权限变化后回退到应用专属目录、项目在公共
 * Mychangwu 下创建），导致容器内 `projects/` 不存在，shell 对空路径 `ls/wc/cd` 直接报原始错误。
 *
 * 规则：
 * 1. 命令里引用 `/root/workspace/projects` 或 `/root/workspace/projects/<slug>` 时，先探测宿主
 *    工作区与候选根（公共 Mychangwu / 应用专属 Mychangwu）是否存在；
 * 2. 工作区缺 `projects` 而候选根有 → 在容器内把候选根 `projects` 绑定到 `/root/workspace/projects`；
 *    缺具体 `<slug>` 而候选根有 → 仅绑定该 `<slug>`；都没有 → 创建空 `projects` 占位并返回结构化错误；
 * 3. 错误带「缺失路径 / 已探测路径 / 可用项目 / 处理建议」，不再把原始 shell 报错堆给模型；
 * 4. 命令中的宿主路径先经 [SandboxPathMap] 统一改写为 `/root/workspace`（兼容 `/` 与 `\`）。
 */
object WorkspacePreflight {

    data class Outcome(
        val ok: Boolean,
        val command: String,
        /** 额外绑定：hostPath -> guestPath（追加到 PRoot `-b`）。 */
        val binds: List<Pair<String, String>> = emptyList(),
        val error: String = "",
        /** 简短提示（仅自动映射时一行，不重复注入上下文）。 */
        val note: String = "",
        val missing: List<String> = emptyList(),
        val probed: List<String> = emptyList(),
    )

    /** 命令中引用的 `/root/workspace/...` 相对路径（去重、保序；只取 workspace 前缀，忽略 glob 尾巴）。 */
    fun referencedRelPaths(command: String): List<String> {
        if (command.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        val needle = "/root/workspace"
        var from = 0
        while (from < command.length) {
            val idx = command.indexOf(needle, from)
            if (idx < 0) break
            from = idx + needle.length
            // 前边界：避免匹配 /x/root/workspace 或 foo/root/workspace
            if (idx > 0 && isPathChar(command[idx - 1])) continue
            // 后边界：路径字符继续，否则不是工作区引用
            if (from < command.length && command[from] != '/' && isPathChar(command[from])) continue
            var end = from
            while (end < command.length && command[end] != '\n' && command[end] != ' ' && command[end] != '\t' &&
                command[end] != '"' && command[end] != '\'' && command[end] != ';' && command[end] != '&' &&
                command[end] != '|' && command[end] != ')' && command[end] != '(' && command[end] != '`' &&
                command[end] != '$' && command[end] != '>' && command[end] != '<'
            ) end++
            var rel = command.substring(from, end).replace('\\', '/').trim('/')
            rel = rel.trimEnd(':', ',', '.', ';')
            if (rel.isNotEmpty()) out += rel
        }
        return out.toList()
    }

    private fun isPathChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '-' || c == '.'

    /** 从 rel 路径中提取 `projects/<slug>` 的 slug（仅当第 1 段是 projects 且存在第 2 段时）。 */
    private fun projectSlugOf(rel: String): String? {
        if (!rel.startsWith("projects/")) return null
        val slug = rel.removePrefix("projects/").substringBefore('/')
        if (slug.isBlank() || slug == "." || slug == ".." || slug.contains("*") || slug.startsWith("-")) return null
        return slug
    }

    /** 结构化缺失错误（精简 4 行内，可操作）。 */
    fun formatMissingError(
        slugs: List<String>,
        workspaceRoot: String,
        probed: List<String>,
        available: List<String>,
    ): String = buildString {
        append("[PATH_NOT_FOUND] 工作区缺少项目目录：")
        append(slugs.joinToString("、") { "/root/workspace/projects/$it" })
        append("\n已探测：")
        append(probed.joinToString("；"))
        append("\n可用项目：")
        append(if (available.isEmpty()) "无（projects 目录为空）" else available.joinToString("、"))
        append("\n处理：先 ls /root/workspace/projects 或 list_files 确认真实项目目录名；项目未创建请先创建/绑定，不要对不存在目录执行 ls/wc/cd。")
        append("\n当前工作区根：").append(workspaceRoot)
    }

    /**
     * 预检并生成改写后的命令 + 额外绑定。
     * @param workspaceRoot 传给 PRoot 的宿主工作区根（会绑定到 /root/workspace）
     * @param candidateRoots 候选工作区根（公共 Mychangwu、应用专属 Mychangwu 等）
     */
    fun prepare(workspaceRoot: File?, rawCommand: String, candidateRoots: List<File> = emptyList()): Outcome {
        val cmd0 = SandboxPathMap.rewriteCommand(rawCommand, workspaceRoot)
        if (workspaceRoot == null || cmd0.isEmpty()) return Outcome(true, cmd0)
        val rels = referencedRelPaths(cmd0)
        val projectRels = rels.filter { it == "projects" || it.startsWith("projects/") }
        if (projectRels.isEmpty()) return Outcome(true, cmd0)

        val slugs = projectRels.mapNotNull { projectSlugOf(it) }.distinct()
        val projectsDir = File(workspaceRoot, "projects")
        val binds = ArrayList<Pair<String, String>>()
        val notes = ArrayList<String>()
        val missing = ArrayList<String>()

        val candRoots = candidateRoots
            .map { it.absolutePath }
            .filter { runCatching { File(it).canonicalPath != workspaceRoot.canonicalPath }.getOrDefault(it != workspaceRoot.absolutePath) }
            .distinct()
            .map { File(it) }
        val candProjectsDirs = candRoots.map { File(it, "projects") }.filter { it.isDirectory }

        if (!projectsDir.isDirectory) {
            // 候选根里找包含最多目标 slug 的 projects 目录
            val best = candProjectsDirs.maxByOrNull { d -> slugs.count { File(d, it).isDirectory } }
            if (best != null) {
                projectsDir.mkdirs()
                binds += best.absolutePath to "/root/workspace/projects"
                notes += "已自动映射项目目录：${best.absolutePath} → /root/workspace/projects"
                // 若目标 slug 在另一个候选根里，单独绑定该 slug
                for (slug in slugs) {
                    if (File(best, slug).isDirectory) continue
                    val alt = candProjectsDirs.firstOrNull { it != best && File(it, slug).isDirectory }
                    if (alt != null) {
                        File(projectsDir, slug).mkdirs()
                        binds += File(alt, slug).absolutePath to "/root/workspace/projects/$slug"
                    } else {
                        missing += slug
                    }
                }
            } else {
                // 所有候选根都没有 projects：创建空占位，避免 ls 报 ENOENT；若引用具体项目则报结构化缺失
                projectsDir.mkdirs()
                missing += slugs
            }
        } else {
            for (slug in slugs) {
                if (File(projectsDir, slug).exists()) continue
                val hit = candProjectsDirs.firstOrNull { File(it, slug).isDirectory }
                if (hit != null) {
                    File(projectsDir, slug).mkdirs()
                    binds += File(hit, slug).absolutePath to "/root/workspace/projects/$slug"
                    notes += "已自动映射项目目录：${File(hit, slug).absolutePath} → /root/workspace/projects/$slug"
                } else {
                    missing += slug
                }
            }
        }

        if (missing.isNotEmpty()) {
            val probed = (listOf("${workspaceRoot.absolutePath}/projects") + candRoots.map { "${it.absolutePath}/projects" })
                .distinct()
                .flatMap { base ->
                    missing.map { slug ->
                        val f = File(base, slug)
                        "$base/$slug" + if (f.isDirectory) "（存在）" else "（不存在）"
                    }
                } + "${projectsDir.absolutePath}（${if (projectsDir.isDirectory) "存在" else "不存在"}）"
            val available = (listOf(projectsDir) + candProjectsDirs)
                .filter { it.isDirectory }
                .flatMap { d -> d.listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty() }
                .distinct()
                .sorted()
            return Outcome(
                ok = false,
                command = cmd0,
                binds = emptyList(),
                error = formatMissingError(missing, workspaceRoot.absolutePath, probed.distinct(), available),
                missing = missing,
                probed = probed,
            )
        }
        return Outcome(
            ok = true,
            command = cmd0,
            binds = binds,
            note = notes.joinToString("\n"),
        )
    }
}
