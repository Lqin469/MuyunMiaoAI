package com.muyun.miao.core.dev

/** 产出文件类型分组（用于开发沙盒/产出文件页按类型展示：APK 归 APK、HTML 归 HTML）。 */
data class FileTypeGroup(
    val key: String,
    val label: String,
    val files: List<DevFile>,
)

/** 产出文件项目分组：先按项目分（projects/<slug>），项目内再按类型分组。 */
data class ProjectFileGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val files: List<DevFile>,
    val typeGroups: List<FileTypeGroup>,
)

/**
 * v0.5.4：开发沙盒「产出文件」页分组逻辑（纯逻辑可单测）：
 * - 先按归属项目分组：`projects/<slug>/...` → 该项目；其余（应用/代码/文档/… 等散文件）→ 工作区散文件；
 * - 项目内再按文件类型分组：APK、网页 HTML、文档、图片、数据、源码、压缩包、其他，同类排在一起不混排；
 * - 组内按修改时间倒序，项目组按最近修改倒序，散文件组排最后。
 */
object WorkspaceGrouping {

    const val FILTER_ALL = "all"
    const val KEY_APK = "apk"
    const val KEY_HTML = "html"
    const val KEY_DOC = "doc"
    const val KEY_IMAGE = "image"
    const val KEY_DATA = "data"
    const val KEY_CODE = "code"
    const val KEY_ARCHIVE = "archive"
    const val KEY_OTHER = "other"

    /** 展示顺序与短标签（筛选胶囊用）。 */
    val TYPE_ORDER: List<Pair<String, String>> = listOf(
        KEY_APK to "APK",
        KEY_HTML to "网页",
        KEY_DOC to "文档",
        KEY_IMAGE to "图片",
        KEY_DATA to "数据",
        KEY_CODE to "源码",
        KEY_ARCHIVE to "压缩包",
        KEY_OTHER to "其他",
    )

    private val TYPE_LABELS: Map<String, String> = mapOf(
        KEY_APK to "APK 安装包",
        KEY_HTML to "网页 HTML",
        KEY_DOC to "文档",
        KEY_IMAGE to "图片",
        KEY_DATA to "数据",
        KEY_CODE to "源码 / 脚本",
        KEY_ARCHIVE to "压缩包",
        KEY_OTHER to "其他文件",
    )

    private val EXT_TO_TYPE: Map<String, String> = buildMap {
        listOf("apk", "aab").forEach { put(it, KEY_APK) }
        listOf("html", "htm").forEach { put(it, KEY_HTML) }
        listOf("md", "markdown", "txt", "rst", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "tsv", "log").forEach { put(it, KEY_DOC) }
        listOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg", "ico", "avif").forEach { put(it, KEY_IMAGE) }
        listOf("json", "xml", "yaml", "yml", "db", "sqlite", "toml", "ini").forEach { put(it, KEY_DATA) }
        listOf(
            "kt", "kts", "java", "py", "js", "mjs", "cjs", "ts", "jsx", "tsx", "css", "scss", "less",
            "sh", "bash", "c", "cpp", "cc", "h", "hpp", "go", "rs", "rb", "php", "swift", "dart",
            "gradle", "sql", "vue", "svelte",
        ).forEach { put(it, KEY_CODE) }
        listOf("zip", "tar", "gz", "tgz", "7z", "rar", "xz").forEach { put(it, KEY_ARCHIVE) }
    }

    fun typeKeyForName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return EXT_TO_TYPE[ext] ?: KEY_OTHER
    }

    fun typeKeyOf(file: DevFile): String = typeKeyForName(file.name)

    fun typeLabel(key: String): String = TYPE_LABELS[key] ?: TYPE_LABELS.getValue(KEY_OTHER)

    /** 解析文件归属项目：`projects/<slug>/...` → slug；其它返回空串。 */
    fun projectSlugOf(relPath: String): String {
        val rel = relPath.replace('\\', '/').trimStart('/')
        if (!rel.startsWith("projects/")) return ""
        val slug = rel.removePrefix("projects/").substringBefore('/')
        return if (slug.isBlank() || slug == "." || slug == "..") "" else slug
    }

    /** 各类型文件数量（不受项目筛选影响；typeFilter 为 all 时也用于胶囊计数）。 */
    fun typeCounts(files: List<DevFile>): Map<String, Int> {
        val out = HashMap<String, Int>()
        out[FILTER_ALL] = files.size
        files.forEach { f -> out[typeKeyOf(f)] = (out[typeKeyOf(f)] ?: 0) + 1 }
        return out
    }

    fun group(files: List<DevFile>, typeFilter: String = FILTER_ALL): List<ProjectFileGroup> {
        val filtered = if (typeFilter == FILTER_ALL) files else files.filter { typeKeyOf(it) == typeFilter }
        if (filtered.isEmpty()) return emptyList()
        val byProject = LinkedHashMap<String, MutableList<DevFile>>()
        filtered.forEach { f ->
            val slug = projectSlugOf(f.relPath)
            val key = if (slug.isEmpty()) "" else slug
            byProject.getOrPut(key) { ArrayList() } += f
        }
        val projectGroups = byProject.map { (slug, list) ->
            ProjectFileGroup(
                key = if (slug.isEmpty()) "other" else "project:$slug",
                title = if (slug.isEmpty()) "工作区散文件" else slug,
                subtitle = if (slug.isEmpty()) "未归属 projects/ 的产物（应用 / 代码 / 文档 等）" else "projects/$slug",
                files = list.sortedByDescending { it.lastModified },
                typeGroups = buildTypeGroups(list),
            )
        }.sortedWith(
            compareByDescending<ProjectFileGroup> { it.key != "other" }
                .thenByDescending { it.files.maxOfOrNull { f -> f.lastModified } ?: 0L },
        )
        return projectGroups
    }

    private fun buildTypeGroups(files: List<DevFile>): List<FileTypeGroup> {
        val byType = files.groupBy { typeKeyOf(it) }
        val out = ArrayList<FileTypeGroup>()
        TYPE_ORDER.forEach { (key, _) ->
            val list = byType[key] ?: return@forEach
            out += FileTypeGroup(key, typeLabel(key), list.sortedByDescending { it.lastModified })
        }
        return out
    }
}
