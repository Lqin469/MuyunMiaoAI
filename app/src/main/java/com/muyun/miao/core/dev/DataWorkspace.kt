package com.muyun.miao.core.dev

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 统一开发数据管理位置（v0.1.32）：
 * Mychangwu 只存放开发产物；开发环境、默认软件数据、模型与配置统一放在 MuyunData：
 * - 环境/（内置 Alpine 环境与 AI 工具清单 manifest.json + 工具清单.md）
 * - 软件/ 数据/ 模型/ 配置/（AI 可直接读取的统一默认软件数据）
 * 用户可在「设置 → 存储空间 → 统一开发数据」自由添加/删除自定义数据项（清单存 统一数据清单.json + 数据清单.md）。
 */
data class DataEntry(
    val id: String,
    val name: String,
    val kind: String,
    val relPath: String,
    val builtin: Boolean,
    val sizeBytes: Long,
)

object DataWorkspace {
    const val ROOT_NAME = "MuyunData"
    const val ENV_DIR = "环境"
    const val SOFTWARE_DIR = "软件"
    const val DATA_DIR = "数据"
    const val MODEL_DIR = "模型"
    const val CONFIG_DIR = "配置"
    const val MANIFEST_NAME = "统一数据清单.json"
    const val INDEX_NAME = "数据清单.md"
    val KINDS = listOf(SOFTWARE_DIR, DATA_DIR, MODEL_DIR, CONFIG_DIR)
    private val BUILTIN_DIRS = listOf(ENV_DIR, SOFTWARE_DIR, DATA_DIR, MODEL_DIR, CONFIG_DIR)

    @Volatile
    private var cachedRoot: File? = null

    @Volatile
    private var rootProbe: Pair<Long, Pair<File, DevStorageAccess>>? = null
    private const val ROOT_CACHE_MS = 3000L

    fun invalidateRootCache() {
        rootProbe = null
        cachedRoot = null
    }

    fun publicRoot(): File = File(Environment.getExternalStorageDirectory(), ROOT_NAME)

    fun fallbackRoot(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, ROOT_NAME)

    /** 不依赖 context 的根推导：已初始化用缓存，否则取工作区同级的 MuyunData（兼容老调用点）。 */
    fun rootNear(workspaceRoot: File): File =
        cachedRoot ?: File(workspaceRoot.parentFile ?: workspaceRoot, ROOT_NAME)

    /** 环境统一目录（从 Mychangwu 迁出到 MuyunData/环境）。 */
    fun envRootFor(workspaceRoot: File): File = File(rootNear(workspaceRoot), ENV_DIR)

    private fun canWrite(dir: File): Boolean = runCatching {
        if (!dir.exists() && !dir.mkdirs()) return@runCatching false
        if (!dir.isDirectory) return@runCatching false
        val probe = File(dir, ".miao_write_probe")
        probe.writeText("ok")
        probe.delete()
        true
    }.getOrDefault(false)

    fun resolveRoot(context: Context): Pair<File, DevStorageAccess> {
        val now = System.currentTimeMillis()
        rootProbe?.let { (at, value) ->
            if (now - at in 0..ROOT_CACHE_MS) return value
        }
        val pub = publicRoot()
        val result = if (canWrite(pub)) {
            cachedRoot = pub
            ensureLayout(pub)
            pub to DevStorageAccess.PUBLIC_OK
        } else {
            val fb = fallbackRoot(context)
            cachedRoot = fb
            ensureLayout(fb)
            fb to if (DevWorkspace.needsAllFilesAccess(context)) DevStorageAccess.NEED_PERMISSION else DevStorageAccess.FALLBACK
        }
        rootProbe = now to result
        return result
    }

    fun ensureRoot(context: Context): Pair<File, DevStorageAccess> = resolveRoot(context)

    fun ensureLayout(root: File) {
        BUILTIN_DIRS.forEach { runCatching { File(root, it).mkdirs() } }
        if (!File(root, MANIFEST_NAME).exists()) writeManifest(root, emptyList())
        runCatching { if (!File(root, INDEX_NAME).exists()) writeIndex(root) }
    }

    private fun sanitize(raw: String): String = raw.trim()
        .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        .trim('_', '.')
        .take(24)
        .ifBlank { "未命名" }

    private fun readManifest(root: File): MutableList<JSONObject> {
        val out = mutableListOf<JSONObject>()
        runCatching {
            val text = File(root, MANIFEST_NAME).takeIf { it.isFile }?.readText(Charsets.UTF_8).orEmpty()
            if (text.isNotBlank()) {
                val arr = JSONObject(text).optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out += it }
            }
        }
        return out
    }

    private fun writeManifest(root: File, custom: List<JSONObject>) {
        runCatching {
            root.mkdirs()
            val arr = JSONArray()
            custom.forEach { arr.put(it) }
            File(root, MANIFEST_NAME).writeText(
                JSONObject().put("root", root.absolutePath).put("items", arr).toString(2),
                Charsets.UTF_8,
            )
        }
    }

    private fun writeIndex(root: File) {
        val entries = listItems(root)
        val sb = StringBuilder()
        sb.appendLine("# 统一开发数据清单（AI 可快速调用）")
        sb.appendLine()
        sb.appendLine("- 统一数据根目录：`${root.absolutePath}`（Mychangwu 仅存放开发产物）")
        sb.appendLine("- 环境/工具：`${File(root, ENV_DIR).absolutePath}`（env_list / env_call 调用）")
        sb.appendLine("- 软件/ 数据/ 模型/ 配置/ 为默认软件数据；自定义项见下表")
        sb.appendLine("- AI 约定：调用环境/工具前先 `env_list`；读取数据可先 `data_list` 查看此清单")
        sb.appendLine()
        sb.appendLine("| 名称 | 类型 | 相对路径 | 大小 | 来源 |")
        sb.appendLine("|---|---|---|---|---|")
        entries.forEach { e ->
            sb.appendLine("| ${e.name} | ${e.kind} | `${e.relPath}` | ${DevWorkspace.sizeLabel(e.sizeBytes)} | ${if (e.builtin) "内置" else "自定义"} |")
        }
        File(root, INDEX_NAME).writeText(sb.toString(), Charsets.UTF_8)
    }

    fun listItems(root: File): List<DataEntry> {
        val out = mutableListOf<DataEntry>()
        BUILTIN_DIRS.forEach { dir ->
            val f = File(root, dir)
            out += DataEntry(
                id = "builtin:$dir",
                name = when (dir) {
                    ENV_DIR -> "内置环境与工具"
                    SOFTWARE_DIR -> "默认软件数据"
                    DATA_DIR -> "默认数据文件"
                    MODEL_DIR -> "模型数据"
                    else -> "默认配置"
                },
                kind = dir,
                relPath = dir,
                builtin = true,
                sizeBytes = dirSize(f),
            )
        }
        readManifest(root).forEachIndexed { index, o ->
            val rel = o.optString("path")
            if (rel.isNotBlank()) {
                out += DataEntry(
                    id = o.optString("id").ifBlank { "custom:$index:$rel" },
                    name = o.optString("name").ifBlank { rel.substringAfterLast('/') },
                    kind = o.optString("kind").ifBlank { DATA_DIR },
                    relPath = rel,
                    builtin = false,
                    sizeBytes = dirSize(File(root, rel)),
                )
            }
        }
        return out
    }

    /** 添加自定义数据项：在对应类型目录下创建同名文件夹并写入清单。 */
    fun addItem(root: File, rawName: String, kind: String = DATA_DIR): String? {
        val clean = sanitize(rawName)
        val dirKind = kind.takeIf { it in KINDS } ?: DATA_DIR
        val rel = "$dirKind/$clean"
        val target = File(root, rel)
        if (target.exists()) return null
        if (!target.mkdirs()) return null
        val custom = readManifest(root)
        custom += JSONObject()
            .put("id", "custom:${System.currentTimeMillis()}_${clean.hashCode()}")
            .put("name", clean)
            .put("kind", dirKind)
            .put("path", rel)
        writeManifest(root, custom)
        writeIndex(root)
        return rel
    }

    /** 删除自定义数据项（内置目录不可删除，由环境/存储页单独清理内容）。 */
    fun removeItem(root: File, entry: DataEntry): Boolean {
        if (entry.builtin) return false
        val custom = readManifest(root)
        val next = custom.filterNot { it.optString("id") == entry.id || it.optString("path") == entry.relPath }
        if (next.size == custom.size) return false
        val target = runCatching { File(root, entry.relPath).canonicalFile }.getOrNull() ?: return false
        val rootPath = runCatching { root.canonicalFile.path }.getOrNull() ?: return false
        if (!target.path.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)) return false
        runCatching { if (target.isDirectory) target.deleteRecursively() else target.delete() }
        writeManifest(root, next)
        writeIndex(root)
        return true
    }

    fun totalBytes(root: File): Long = dirSize(root)

    fun dirSize(dir: File): Long = DevWorkspace.dirSize(dir)
}
