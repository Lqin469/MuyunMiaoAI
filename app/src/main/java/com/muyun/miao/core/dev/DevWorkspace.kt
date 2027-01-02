package com.muyun.miao.core.dev

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import com.muyun.miao.core.model.SandboxProjects
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 内置开发沙盒工作区（Mychangwu）：
 * - 安装后首次启动自动在 /storage/emulated/0/Mychangwu 创建根目录与分类子目录；
 * - 没有「所有文件访问权限」时回退到应用专属外部目录，保证沙盒功能始终可用；
 * - AI 在沙盒里写入 / 运行的文件按扩展名自动归类存放（应用/代码/文档/图片/数据/其他）。
 */
data class DevCategory(
    val key: String,
    val dir: String,
    val label: String,
    val desc: String,
)

val DevCategories: List<DevCategory> = listOf(
    DevCategory("app", "应用", "应用", "可直接运行的 HTML/JS 应用与安装包"),
    DevCategory("code", "代码", "代码", "源码、脚本与工程文件"),
    DevCategory("doc", "文档", "文档", "Markdown、文本与说明文档"),
    DevCategory("image", "图片", "图片", "图片、图表与矢量图"),
    DevCategory("data", "数据", "数据", "JSON、CSV 等数据文件"),
    DevCategory("other", "其他", "其他", "其他交付文件"),
)

/** 工作区内的一个文件（用于「开发沙盒」页面展示与聊天交付卡片）。 */
data class DevFile(
    val filePath: String,
    val name: String,
    val relPath: String,
    val category: String,
    val size: Long,
    val lastModified: Long,
) {
    val ext: String get() = name.substringAfterLast('.', "").lowercase()
    val categoryLabel: String get() = DevCategories.firstOrNull { it.key == category }?.label ?: "其他"
}

/** 开发项目：Mychangwu 各分类目录下的同名项目子目录（如 应用/待办、代码/待办 合并为一个项目）。 */
data class DevProject(
    val name: String,
    /** 该项目在各类目下的相对目录（如 应用/待办、代码/待办）。 */
    val relPaths: List<String>,
    val sizeBytes: Long,
    val lastModified: Long,
)

enum class DevStorageAccess { PUBLIC_OK, NEED_PERMISSION, FALLBACK }

object DevWorkspace {
    const val ROOT_NAME = "Mychangwu"
    private const val MAX_SCAN_DEPTH = 12
    /** 根目录写权限探测结果短缓存（默认每轮工具调用都会 resolveRoot，避免每次写探针文件拖慢读写）。 */
    private const val ROOT_CACHE_MS = 3000L
    private val CATEGORY_DIRS: Set<String> = DevCategories.map { it.dir }.toSet()

    @Volatile
    private var cachedRoot: Pair<Long, Pair<File, DevStorageAccess>>? = null

    @Volatile
    private var categoriesReadyFor: String = ""

    fun invalidateRootCache() {
        cachedRoot = null
        categoriesReadyFor = ""
    }

    /** 公共目录：/storage/emulated/0/Mychangwu */
    fun publicRoot(): File = File(Environment.getExternalStorageDirectory(), ROOT_NAME)

    /** 回退目录（应用专属外部存储，无需权限）。 */
    fun fallbackRoot(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, ROOT_NAME)

    fun needsAllFilesAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()

    private fun canWrite(dir: File): Boolean = runCatching {
        if (!dir.exists() && !dir.mkdirs()) return@runCatching false
        if (!dir.isDirectory) return@runCatching false
        val probe = File(dir, ".miao_write_probe")
        probe.writeText("ok")
        probe.delete()
        true
    }.getOrDefault(false)

    /** 解析工作区根目录：优先公共目录，不能写时回退应用专属目录（写权限探测短缓存，权限变化 3 秒内自动重探）。 */
    fun resolveRoot(context: Context): Pair<File, DevStorageAccess> {
        val now = System.currentTimeMillis()
        cachedRoot?.let { (at, value) ->
            if (now - at in 0..ROOT_CACHE_MS) return value
        }
        val pub = publicRoot()
        val result = if (canWrite(pub)) {
            ensureCategories(pub)
            pub to DevStorageAccess.PUBLIC_OK
        } else {
            val fb = fallbackRoot(context)
            if (canWrite(fb)) ensureCategories(fb)
            fb to if (needsAllFilesAccess(context)) DevStorageAccess.NEED_PERMISSION else DevStorageAccess.FALLBACK
        }
        cachedRoot = now to result
        return result
    }

    /** 只创建目录（不探测写权限）；应用启动时调用确保 Mychangwu 自动生成。 */
    fun ensureRoot(context: Context): Pair<File, DevStorageAccess> = resolveRoot(context)

    /**
     * v0.1.96：新建沙盒项目只允许写入公共 Mychangwu；不可写时直接报错，
     * 不静默回退应用专属目录（否则 projectDir=projects/<slug>/ 会与实际落盘位置不一致）。
     */
    fun requirePublicRoot(context: Context): Result<File> = runCatching {
        val (root, access) = resolveRoot(context)
        if (access != DevStorageAccess.PUBLIC_OK) {
            error("无法写入公共目录 Mychangwu（请先授予所有文件访问权限），项目未创建")
        }
        root
    }

    /** v0.1.96：列出 Mychangwu/projects 下已有目录名（生成唯一 slug 时用于规避磁盘冲突）。 */
    fun existingProjectDirs(root: File): List<String> = runCatching {
        File(root, SandboxProjects.PROJECTS_SEGMENT)
            .listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            .orEmpty()
    }.getOrDefault(emptyList())

    /** v0.1.96：在 Mychangwu/projects/<slug>/ 创建沙盒项目目录；已存在或创建失败明确返回错误，不覆盖。 */
    fun createSandboxProjectDir(root: File, slug: String): Result<File> = runCatching {
        val clean = slug.trim()
        if (clean.isBlank() || clean == "." || clean == ".." || clean.contains('/') || clean.contains('\\')) {
            error("项目 slug 不合法")
        }
        val projects = File(root, SandboxProjects.PROJECTS_SEGMENT)
        if (projects.exists() && !projects.isDirectory) error("Mychangwu/projects 不是目录，无法创建项目")
        if (!projects.exists() && !projects.mkdirs()) error("无法创建 Mychangwu/projects 目录")
        val dir = File(projects, clean)
        if (dir.exists()) error("项目目录已存在：projects/$clean/")
        if (!dir.mkdirs() || !dir.isDirectory) error("无法创建项目目录：projects/$clean/")
        // v0.5.1：新建沙盒项目自动铺设标准骨架（AGENTS.md / 开发文档 / 测试调试 / 参考 / .handoff）
        ensureProjectSkeleton(dir, clean)
        dir
    }

    /**
     * v0.1.96：把本地绑定的 projectDir（绝对路径 / SAF 外部存储树 URI / file URI）解析为可读写目录。
     * 仅支持能映射到本机文件系统的目录；云盘等无法映射的 URI 返回 null，由调用方明确报错。
     */
    fun resolveLocalProjectRoot(dir: String): File? {
        val raw = dir.trim()
        if (raw.isBlank()) return null
        val file = when {
            raw.startsWith("content://") -> {
                val uri = Uri.parse(raw)
                val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
                val sep = docId.indexOf(':')
                if (sep <= 0) return null
                val volume = docId.substring(0, sep)
                val relRaw = docId.substring(sep + 1)
                val rel = relRaw.trim('/')
                when {
                    volume.equals("primary", true) -> if (rel.isBlank()) Environment.getExternalStorageDirectory() else File(Environment.getExternalStorageDirectory(), rel)
                    // DownloadsProvider 等可能返回 raw:/storage/... 形式：直接使用其绝对路径
                    volume.equals("raw", true) && relRaw.startsWith("/") -> File(relRaw)
                    else -> if (rel.isBlank()) File("/storage", volume) else File("/storage/$volume", rel)
                }
            }
            raw.startsWith("file://") -> runCatching { Uri.parse(raw).path }.getOrNull()?.let { File(it) }
            raw.startsWith("/") -> File(raw)
            Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(raw) -> File(raw)
            else -> null
        } ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        return canonical.takeIf { it.isDirectory }
    }

    fun ensureCategories(root: File) {
        val key = root.absolutePath
        if (categoriesReadyFor == key && DevCategories.all { File(root, it.dir).isDirectory } &&
            File(root, "projects").isDirectory && File(root, "工具索引").isDirectory
        ) return
        DevCategories.forEach { cat ->
            runCatching { File(root, cat.dir).mkdirs() }
        }
        // v0.5.1（按 qyguifan / muyun-handoff 规范整理 Mychangwu 目录）：补齐标准目录与目录说明
        runCatching { ensureWorkspaceLayout(root) }
        categoriesReadyFor = key
    }

    /** 工作区标准目录名（v0.5.1）：项目目录 / 附件 / 工具索引（其余 应用·代码·文档·图片·数据·其他 为散文件分类）。 */
    val WORKSPACE_STANDARD_DIRS: List<String> = listOf("projects", "附件", "工具索引")

    /** 项目标准骨架子目录（对齐 qyguifan 源码根与 muyun-handoff 记忆层）。 */
    val PROJECT_STANDARD_DIRS: List<String> = listOf("开发文档", "测试调试", "参考", ".handoff")

    /**
     * v0.5.1：Mychangwu 根目录标准结构（幂等，纯文件操作可单测）：
     * - 保留既有 6 个散文件分类目录，新增 projects（项目）、附件、工具索引；
     * - 写入 `目录说明.md`（给用户与 AI 的目录约定；已存在不覆盖）。
     */
    fun ensureWorkspaceLayout(root: File) {
        runCatching { root.mkdirs() }
        WORKSPACE_STANDARD_DIRS.forEach { runCatching { File(root, it).mkdirs() } }
        writeIfMissing(File(root, "目录说明.md"), WORKSPACE_LAYOUT_DOC)
    }

    /**
     * v0.5.1：单个沙盒项目的标准骨架（幂等，不覆盖已有文件）：
     * ```
     * projects/<slug>/
     * ├── AGENTS.md
     * ├── 开发文档/ (开发日志.md · 功能日志.md · 开发过程恢复.md)
     * ├── 测试调试/
     * ├── 参考/
     * └── .handoff/ (AGENT.md · STATE.md · STATE.json · FEATURES.md · MAP.md · CONVENTIONS.md)
     * ```
     */
    fun ensureProjectSkeleton(projectDir: File, projectName: String = "") {
        runCatching {
            projectDir.mkdirs()
            PROJECT_STANDARD_DIRS.forEach { File(projectDir, it).mkdirs() }
            val name = projectName.trim().ifBlank { projectDir.name }
            writeIfMissing(File(projectDir, "AGENTS.md"), projectAgentsDoc(name))
            writeIfMissing(File(projectDir, "开发文档/开发日志.md"), "# 开发日志 · $name\n\n> 按版本记录改动、验证与遗留，最新在上。\n")
            writeIfMissing(File(projectDir, "开发文档/功能日志.md"), "# 功能日志 · $name\n\n> 按版本记录新增/变更功能，最新在上。\n")
            writeIfMissing(File(projectDir, "开发文档/开发过程恢复.md"), "# 开发过程恢复 · $name\n\n> 交接摘要：当前进度、下一步、验证方式。\n")
            writeIfMissing(File(projectDir, ".handoff/AGENT.md"), "# 项目入口 · $name\n\n动手前读 `STATE.md`（进度/下一步）与 `CONVENTIONS.md`（约定）；改完代码同步 STATE / FEATURES。\n")
            writeIfMissing(File(projectDir, ".handoff/STATE.md"), "# 状态 · $name\n\n- 当前：项目初始化完成\n- 下一步：按需求开始开发\n")
            writeIfMissing(File(projectDir, ".handoff/STATE.json"), "{\n  \"schema\": 1,\n  \"project\": \"$name\",\n  \"phase\": \"初始化\",\n  \"next\": []\n}\n")
            writeIfMissing(File(projectDir, ".handoff/FEATURES.md"), "# 功能台账 · $name\n\n| 功能 | 状态 | 证据 |\n|---|---|---|\n")
            writeIfMissing(File(projectDir, ".handoff/MAP.md"), "# 任务→文件 · $name\n\n| 我要做什么 | 改这些文件 | 注意 |\n|---|---|---|\n")
            writeIfMissing(File(projectDir, ".handoff/CONVENTIONS.md"), "# 约定 · $name\n\n- 命名/目录/接口保持一致；改动不破坏既有路径、权限声明与工具参数\n- 文档写进 `开发文档/`，过程文件与临时产物不散落根目录\n")
        }
    }

    /** v0.5.1：候选工作区根（公共 Mychangwu + 应用专属 Mychangwu），用于项目目录缺失时的自动回退探测。 */
    fun workspaceCandidates(context: Context? = null): List<File> {
        val out = ArrayList<File>(3)
        runCatching { out += publicRoot() }
        runCatching { context?.getExternalFilesDir(null)?.let { out += File(it, ROOT_NAME) } }
        return out.distinctBy { it.absolutePath }
    }

    /**
     * v0.5.1：解析沙盒项目目录 `projects/<slug>`；当前工作区根下不存在时自动回退探测候选根
     * （如公共 Mychangwu 与回退根切换后项目仍在另一处）。都不存在时返回 root 下预期路径。
     */
    fun resolveSandboxProjectDir(root: File, scopeDir: String, context: Context? = null): File? {
        val segs = scopeDir.trim().replace('\\', '/').trim('/').split('/').filter { it.isNotBlank() }
        if (segs.size != 2 || segs[0] != SandboxProjects.PROJECTS_SEGMENT) return null
        val slug = segs[1]
        if (slug.isBlank() || slug == "." || slug == ".." || slug.contains("..")) return null
        val direct = runCatching {
            File(File(root, SandboxProjects.PROJECTS_SEGMENT), slug).canonicalFile
        }.getOrNull() ?: return null
        if (direct.isDirectory) return direct
        for (cand in workspaceCandidates(context)) {
            val alt = runCatching {
                if (cand.canonicalPath == root.canonicalPath) return@runCatching null
                File(File(cand, SandboxProjects.PROJECTS_SEGMENT), slug).canonicalFile
            }.getOrNull()
            if (alt != null && alt.isDirectory) return alt
        }
        return direct
    }

    private fun writeIfMissing(file: File, text: String) {
        runCatching {
            if (!file.exists()) {
                file.parentFile?.mkdirs()
                file.writeText(text)
            }
        }
    }

    private val WORKSPACE_LAYOUT_DOC: String = """
# Mychangwu 工作区目录说明

> 参考 qyguifan 项目库规范与 muyun-handoff 交接规范整理；AI 与用户共用同一结构约定。

## 根目录
- `projects/`：沙盒项目目录（每个项目一个 `<slug>/`，标准骨架见下）。
- `应用/` `代码/` `文档/` `图片/` `数据/` `其他/`：未绑定项目的散文件按类型归档（保持兼容）。
- `附件/`：聊天附件保存目录。
- `工具索引/`：工具使用记录（`<工具名>.md`：用途、实际路径、备注）。
- `目录说明.md`：本文件。

## 沙盒项目标准骨架（projects/<slug>/）
- `AGENTS.md`：项目入口（30 秒了解先读什么、改完要回写什么）。
- `开发文档/`：`开发日志.md`、`功能日志.md`、`开发过程恢复.md`（涉及 UI 再加 `UI设计规范.md`）。
- `测试调试/`：测试日志与调试记录（未授权测试不补写）。
- `参考/`：参考代码、素材与外部资料。
- `.handoff/`：交接记忆（`AGENT.md`、`STATE.md`、`STATE.json`、`FEATURES.md`、`MAP.md`、`CONVENTIONS.md`）。
- 成品（如 `.apk`、`.html`、最终文档）放项目根或原有输出位置，交付用内置 `deliver` 工具声明。

## 约定
- 不破坏既有路径调用、权限声明、工具参数与已有功能；旧文件无需搬家，新文件按上述结构落位。
- 日志与说明写进 `开发文档/`，临时文件写 `其他/临时分析/` 或系统临时目录。
""".trimStart()

    private fun projectAgentsDoc(name: String): String = """
# $name · 项目入口

> 由沐云杪AI 按工作区规范自动生成（v0.5.1），可自由补充。

## 先读什么
1. `开发文档/开发过程恢复.md`：上次做到哪、下一步。
2. `.handoff/STATE.md`：当前阶段与待办。
3. `.handoff/CONVENTIONS.md`：命名、目录与禁止事项。

## 约定
- 新改动同步更新 `开发文档/开发日志.md` 与 `.handoff/STATE.md`。
- 成品放项目根（如 `app-debug.apk`、`index.html`），交付时调用 `deliver` 工具声明。
- 不删除/破坏既有路径与工具参数。
""".trimStart()

    /**
     * v0.1.82（第四轮 P3-N2）：清理应用自身产生的过期临时分析副本（其他/临时分析 下超过 24 小时的自动中转 APK），
     * 避免异常退出遗留几十 MB 旧包占用工作区；不触碰用户项目文件。
     */
    fun cleanupStaleStaging(root: File, maxAgeMs: Long = 24L * 60 * 60 * 1000): Int {
        val dir = File(root, "其他/临时分析")
        if (!dir.isDirectory) return 0
        val cutoff = System.currentTimeMillis() - maxAgeMs.coerceAtLeast(0L)
        var removed = 0
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.startsWith("auto_") && f.lastModified() < cutoff) {
                    if (f.delete()) removed++
                }
            }
            if ((dir.listFiles()?.isEmpty() == true)) dir.delete()
        }
        return removed
    }

    /** 按文件名 / 扩展名判定分类。 */
    fun categoryKeyFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm", "apk", "aab", "webmanifest" -> "app"
            "json", "csv", "tsv", "xls", "xlsx", "sqlite", "db" -> "data"
            "kt", "kts", "java", "py", "js", "mjs", "cjs", "ts", "jsx", "tsx", "css", "scss",
            "sh", "bash", "c", "cpp", "h", "hpp", "go", "rs", "rb", "php", "swift", "dart",
            "xml", "gradle", "yaml", "yml", "toml", "ini", "sql", "vue", "svelte" -> "code"
            "md", "markdown", "txt", "pdf", "doc", "docx", "rtf", "log", "epub" -> "doc"
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg", "ico", "avif" -> "image"
            else -> "other"
        }
    }

    fun categoryByKey(key: String): DevCategory =
        DevCategories.firstOrNull { it.key == key } ?: DevCategories.last()

    fun categoryDir(root: File, key: String): File = File(root, categoryByKey(key).dir)

    fun sanitizeSegment(raw: String): String =
        raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
            .trim('.', ' ')
            .ifBlank { "未命名" }
            .take(80)

    private fun inside(root: File, target: File): File? = runCatching {
        // 快速路径：resolveTarget 拼接出的路径不含 .. 且以 root 前缀开头时，只需校验父级真实路径仍在 root 内
        val rootPath = root.absolutePath.trimEnd(File.separatorChar)
        val targetPath = target.absolutePath
        if (targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)) {
            val rootCanonPath = root.canonicalFile.path.trimEnd(File.separatorChar)
            // 已存在的目标（可能是符号链接）必须校验真实路径，防止经由链接写出工作区
            if (target.exists()) {
                val fileCanon = target.canonicalFile
                return@runCatching if (fileCanon.path == rootCanonPath || fileCanon.path.startsWith(rootCanonPath + File.separator)) fileCanon else null
            }
            val parent = target.parentFile
            if (parent == null || !parent.exists()) return@runCatching target
            val parentCanon = parent.canonicalFile
            if (parentCanon.path == rootCanonPath || parentCanon.path.startsWith(rootCanonPath + File.separator)) target else null
        } else {
            val fileCanon = target.canonicalFile
            val rootCanonPath = root.canonicalFile.path.trimEnd(File.separatorChar)
            if (fileCanon.path == rootCanonPath || fileCanon.path.startsWith(rootCanonPath + File.separator)) fileCanon else null
        }
    }.getOrNull()

    /**
     * 解析 AI / 用户给出的文件路径为 Mychangwu 内的安全目标文件：
     * - 带 project（项目模式，v0.1.40 规范化）：去掉可能自带的首段分类目录（应用/代码/…）与首段项目名，
     *   剩余相对项目根的路径按扩展名归入分类目录，统一落为 `<分类>/<项目名>/<相对路径>`；
     *   写入、读取、运行、删除共用同一规则，避免同一项目文件分散或路径对不上；
     * - 无 project：path 以分类目录名开头则直接使用，否则按扩展名归类；
     * - 任何越界路径（.. / 绝对路径）都拒绝，返回 null。
     */
    fun resolveTarget(root: File, rawPath: String, project: String = ""): File? {
        val raw = rawPath.trim().replace('\\', '/').trimStart('/')
            .removePrefix("$ROOT_NAME/").removePrefix("storage/emulated/0/$ROOT_NAME/")
        if (raw.isBlank()) return null
        val segments = raw.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty() || segments.any { it == ".." || it == "." }) return null
        val catDirs = CATEGORY_DIRS
        val proj = sanitizeSegment(project).takeIf { project.isNotBlank() && it != "未命名" }.orEmpty()
        val rel: String = if (segments.first() in catDirs) {
            // v0.1.81（自检第三轮 P2-A）：显式写了分类目录（如 其他/项目/run_probe.txt）时必须保留该分类，
            // 不能因 project 模式再按扩展名改归到别的分类（原实现把 .txt 强制改到 文档/ 导致落盘路径与提示不一致）
            val catDir = segments.first()
            var rest = segments.drop(1)
            if (proj.isNotBlank() && rest.isNotEmpty() && rest.first().equals(proj, ignoreCase = true)) rest = rest.drop(1)
            if (rest.isEmpty()) return null
            val safe = rest.joinToString("/") { sanitizeSegment(it) }
            if (proj.isNotBlank()) "$catDir/$proj/$safe" else "$catDir/$safe"
        } else if (proj.isNotBlank()) {
            var rest = segments
            if (rest.size > 1 && rest.first().equals(proj, ignoreCase = true)) rest = rest.drop(1)
            if (rest.isEmpty()) return null
            val safe = rest.joinToString("/") { sanitizeSegment(it) }
            val category = categoryByKey(categoryKeyFor(rest.last()))
            "${category.dir}/$proj/$safe"
        } else {
            val category = categoryByKey(categoryKeyFor(segments.last()))
            val safeName = segments.joinToString("/") { sanitizeSegment(it) }
            "${category.dir}/$safeName"
        }
        return inside(root, File(root, rel))
    }

    fun relPathOf(root: File, file: File): String {
        // 快速路径：常见路径正文拼接，避免每次 canonicalFile 两次磁盘解析
        val rootPath = root.absolutePath.trimEnd(File.separatorChar)
        val filePath = file.absolutePath
        if (filePath.startsWith(rootPath + File.separator)) return filePath.substring(rootPath.length + 1).replace('\\', '/')
        return runCatching {
            file.canonicalFile.relativeTo(root.canonicalFile).path.replace('\\', '/')
        }.getOrDefault(file.name)
    }

    /** 写入文本文件（自动建目录、按分类归档），返回目标文件；失败返回 null。 */
    fun writeText(root: File, rawPath: String, content: String, project: String = ""): File? = runCatching {
        val target = resolveTarget(root, rawPath, project) ?: return@runCatching null
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
        target
    }.getOrNull()

    /** 追加写入文本（v0.1.43：大文件分片写入/续写；目标不存在时自动创建），返回目标文件。 */
    fun appendText(root: File, rawPath: String, content: String, project: String = ""): File? = runCatching {
        val target = resolveTarget(root, rawPath, project) ?: return@runCatching null
        target.parentFile?.mkdirs()
        target.appendText(content, Charsets.UTF_8)
        target
    }.getOrNull()

    /** 直接写入已解析的安全目标文件（避免写入前重复 resolve / exists 多次扫描）。 */
    fun writeResolved(target: File, content: String, append: Boolean = false): Boolean = runCatching {
        target.parentFile?.mkdirs()
        if (append) target.appendText(content, Charsets.UTF_8) else target.writeText(content, Charsets.UTF_8)
        true
    }.getOrDefault(false)

    fun writeBytes(root: File, rawPath: String, bytes: ByteArray, project: String = ""): File? = runCatching {
        val target = resolveTarget(root, rawPath, project) ?: return@runCatching null
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        target
    }.getOrNull()

    fun mkdir(root: File, rawPath: String, project: String = ""): File? = runCatching {
        val target = resolveTarget(root, rawPath, project) ?: return@runCatching null
        target.mkdirs()
        target
    }.getOrNull()

    /** 读取文本内容（超过 maxChars 截断）。 */
    fun readText(file: File, maxChars: Int = 200_000): String = runCatching {
        val text = file.readText(Charsets.UTF_8)
        if (text.length > maxChars) text.take(maxChars) + "\n…（已截断，共 ${text.length} 字符）" else text
    }.getOrDefault("")

    fun isTextLike(ext: String): Boolean = when (ext.lowercase()) {
        "html", "htm", "txt", "md", "markdown", "json", "csv", "tsv", "xml", "yaml", "yml",
        "js", "mjs", "cjs", "ts", "jsx", "tsx", "css", "scss", "kt", "kts", "java", "py", "sh",
        "c", "cpp", "h", "hpp", "go", "rs", "rb", "php", "swift", "dart", "svg", "log", "ini",
        "toml", "gradle", "sql", "vue", "svelte", "webmanifest" -> true
        else -> false
    }

    /** 列出工作区内所有产物文件（按修改时间倒序，最多 400 个；v0.1.81 深度放宽到 12 层，项目源码不再漏报为空）。 */
    fun listFiles(root: File, categoryKey: String? = null): List<DevFile> {
        val out = mutableListOf<DevFile>()
        val cats = if (categoryKey != null) listOf(categoryByKey(categoryKey)) else DevCategories
        cats.forEach { cat ->
            collectCategoryFiles(root, File(root, cat.dir), cat.key, out)
        }
        return out.sortedByDescending { it.lastModified }
    }

    /** 列出工作区根下任意顶层目录（如 截图、导出 等非标准分类目录）内的文件；目录不存在返回 null。 */
    fun listFilesInDir(root: File, dirName: String): List<DevFile>? {
        val clean = dirName.trim().trim('/')
        if (clean.isBlank() || clean.contains("..") || clean.contains('/')) return null
        val dir = File(root, clean)
        if (!dir.isDirectory) return null
        val catKey = DevCategories.firstOrNull { it.dir == clean || it.key == clean || it.label == clean }?.key ?: "other"
        val out = mutableListOf<DevFile>()
        collectCategoryFiles(root, dir, catKey, out)
        return out.sortedByDescending { it.lastModified }
    }

    private fun collectCategoryFiles(root: File, dir: File, category: String, out: MutableList<DevFile>) {
        if (!dir.isDirectory) return
        val dirPath = dir.absolutePath
        dir.walkTopDown()
            .maxDepth(MAX_SCAN_DEPTH)
            .onEnter { f -> f.absolutePath == dirPath || !f.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") }
            .forEach { f ->
                if (out.size < 400) {
                    out.add(
                        DevFile(
                            filePath = f.absolutePath,
                            name = f.name,
                            relPath = relPathOf(root, f),
                            category = category,
                            size = f.length(),
                            lastModified = f.lastModified(),
                        ),
                    )
                }
            }
    }

    /**
     * 列出开发项目（v0.1.22）：扫描各分类目录下第一层子目录，按项目名合并
     * （AI 用 project 参数写入时会在 应用/代码/文档 等分类下生成同名子目录）。
     */
    fun listProjects(root: File): List<DevProject> {
        val map = LinkedHashMap<String, MutableList<Pair<String, File>>>()
        DevCategories.forEach { cat ->
            val dir = File(root, cat.dir)
            if (!dir.isDirectory) return@forEach
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory && !child.name.startsWith(".")) {
                    map.getOrPut(child.name) { mutableListOf() } += "${cat.dir}/${child.name}" to child
                }
            }
        }
        return map.map { (name, entries) ->
            val size = entries.sumOf { (_, dir) -> dirSizeRecursive(dir) }
            val latest = entries.maxOfOrNull { (_, dir) -> lastModifiedRecursive(dir) } ?: 0L
            DevProject(name = name, relPaths = entries.map { it.first }, sizeBytes = size, lastModified = latest)
        }.sortedByDescending { it.lastModified }
    }

    /** 目录/文件占用统计（统一入口，DevEnvironment / DataWorkspace 共用）。 */
    fun dirSize(dir: File): Long = runCatching {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    private fun dirSizeRecursive(dir: File): Long = dirSize(dir)

    private fun lastModifiedRecursive(dir: File): Long = runCatching {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.lastModified()
        dir.walkTopDown().filter { it.isFile }.maxOfOrNull { it.lastModified() } ?: dir.lastModified()
    }.getOrDefault(0L)

    /** 新建项目目录（创建 代码/<name>/，后续 AI 以 project=name 写入各分类）：返回项目名或 null。 */
    fun createProject(root: File, rawName: String): String? = runCatching {
        val name = sanitizeSegment(rawName)
        if (name.isBlank() || name == "未命名") return@runCatching null
        val dir = File(root, "代码/$name")
        if (!dir.exists() && !dir.mkdirs()) return@runCatching null
        name
    }.getOrNull()

    /**
     * v0.1.90：项目名随会话标题自动更新时，安全迁移「空项目目录」。
     * 仅当旧项目在各分类下的同名目录都不含任何文件时才改名，避免破坏已生成的交付文件路径；
     * 任一分类目录已有文件则整体放弃并返回 false（项目名保持稳定）。
     */
    fun renameProjectIfEmpty(root: File, oldRawName: String, newRawName: String): Boolean = runCatching {
        val from = sanitizeSegment(oldRawName).trim()
        val to = sanitizeSegment(newRawName).trim()
        if (from.isBlank() || to.isBlank()) return@runCatching false
        if (from == "未命名" || to == "未命名") return@runCatching false
        if (from == to) return@runCatching true
        val existing = DevCategories.mapNotNull { cat ->
            val dir = File(root, "${cat.dir}/$from")
            if (dir.exists()) dir to File(root, "${cat.dir}/$to") else null
        }
        if (existing.isEmpty()) return@runCatching true
        // 先检查：旧目录含文件或目标已存在则不动
        if (existing.any { (src, dst) -> dst.exists() || (src.isDirectory && src.walkTopDown().any { it.isFile }) }) {
            return@runCatching false
        }
        val moved = ArrayList<Pair<File, File>>()
        for ((src, dst) in existing) {
            dst.parentFile?.mkdirs()
            if (src.renameTo(dst)) {
                moved += src to dst
            } else {
                // 回滚已改名的目录，保持原项目名可用
                moved.forEach { (s, d) -> runCatching { if (d.exists() && !s.exists()) d.renameTo(s) } }
                return@runCatching false
            }
        }
        true
    }.getOrDefault(false)

    /** 删除工作区内的文件/空目录（严格限制在 root 内）。 */
    fun delete(root: File, file: File): Boolean = runCatching {
        val safe = inside(root, file) ?: return@runCatching false
        if (safe == root.canonicalFile) return@runCatching false
        if (safe.isDirectory) safe.deleteRecursively() else safe.delete()
    }.getOrDefault(false)

    /** 预览能力的简单判定：HTML 用 WebView 运行、图片直接显示、Java 走实时 UI/类结构预览、文本显示源码。 */
    fun previewKind(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext == "html" || ext == "htm" -> "web"
            ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp") -> "image"
            ext == "svg" -> "svg"
            ext == "xml" -> "xml"
            ext == "md" || ext == "markdown" -> "markdown"
            ext == "java" -> "java"
            ext in setOf("py", "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "cs", "kt") -> "codeui"
            isTextLike(ext) -> "text"
            else -> "binary"
        }
    }

    /**
     * 导出开发项目源码（v0.1.22）：按项目名筛选（project = null 导出全部），
     * 打包到 Mychangwu/导出/项目源码_<项目>_yyyyMMdd_HHmmss.zip；不包含 环境/ 与 导出/ 自身。
     */
    fun exportSourceZip(root: File, project: String? = null): Pair<File, Int>? = runCatching {
        val allFiles = DevCategories.flatMap { cat ->
            val dir = File(root, cat.dir)
            if (!dir.isDirectory) emptyList()
            else dir.walkTopDown()
                .maxDepth(MAX_SCAN_DEPTH + 2)
                .onEnter { it.name == dir.name || (!it.name.startsWith(".") && it.name != "__MACOSX") }
                .filter { it.isFile && !it.name.startsWith(".") }
                .toList()
        }
        val wanted = project?.trim().orEmpty()
        val files = if (wanted.isEmpty()) allFiles else allFiles.filter { f ->
            val parts = relPathOf(root, f).split('/')
            parts.size >= 3 && parts[1] == wanted
        }
        if (files.isEmpty()) return@runCatching null
        val outDir = File(root, "导出").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (wanted.isEmpty()) "全部项目源码" else "项目源码_${sanitizeSegment(wanted)}"
        val zipFile = File(outDir, "${prefix}_$stamp.zip")
        var count = 0
        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            files.forEach { f ->
                val rel = relPathOf(root, f)
                val entryName = rel.takeIf { it.isNotBlank() } ?: f.name
                runCatching {
                    zos.putNextEntry(ZipEntry(entryName))
                    f.inputStream().use { input -> input.copyTo(zos) }
                    zos.closeEntry()
                    count++
                }
            }
        }
        if (count == 0) {
            zipFile.delete()
            null
        } else zipFile to count
    }.getOrNull()

    fun sizeLabel(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun timeLabel(ms: Long): String {
        if (ms <= 0L) return ""
        val now = System.currentTimeMillis()
        val delta = now - ms
        return when {
            delta < 60_000L -> "刚刚"
            delta < 3_600_000L -> "${delta / 60_000L} 分钟前"
            delta < 86_400_000L -> "${delta / 3_600_000L} 小时前"
            else -> SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(ms))
        }
    }

    /** 文件类型展示短标签（徽标文字）。 */
    fun badgeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm" -> "WEB"
            "apk" -> "APK"
            "png", "jpg", "jpeg", "webp", "gif", "bmp" -> "IMG"
            "svg" -> "SVG"
            "md", "markdown" -> "MD"
            "json" -> "JSON"
            "csv" -> "CSV"
            "js" -> "JS"
            "ts" -> "TS"
            "kt" -> "KT"
            "py" -> "PY"
            "css" -> "CSS"
            "txt" -> "TXT"
            "pdf" -> "PDF"
            "" -> "FILE"
            else -> ext.take(5).uppercase()
        }
    }
}
