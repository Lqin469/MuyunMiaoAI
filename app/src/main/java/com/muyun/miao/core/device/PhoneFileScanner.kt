package com.muyun.miao.core.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.muyun.miao.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class PhoneCategoryStat(
    val name: String,
    val files: Int,
    val bytes: Long,
)

data class PhoneArchiveSample(
    val path: String,
    val size: Long,
)

/** 顶层文件夹统计（该文件夹及其所有子文件夹内文件数量与占用）。 */
data class PhoneTopDir(
    val name: String,
    val files: Int,
    val bytes: Long,
)

data class PhoneScanResult(
    val ok: Boolean,
    val message: String,
    val totalFiles: Int = 0,
    val totalDirs: Int = 0,
    val totalBytes: Long = 0L,
    /** v0.1.80：本次扫描完成时间戳，供知识库按新到旧去重应用（P1-3 一致性）。 */
    val scannedAt: Long = 0L,
    val truncated: Boolean = false,
    val elapsedMs: Long = 0L,
    /** 文件分类统计（压缩包 / 安装包 / 文档 / 图片 / 视频 / 音频 / 代码 / 其他）。 */
    val categories: List<PhoneCategoryStat> = emptyList(),
    /** 压缩包样本（按体积排序的前 40 个）。 */
    val archives: List<PhoneArchiveSample> = emptyList(),
    /** 顶层文件夹分布（递归统计其内全部文件）。 */
    val topDirs: List<PhoneTopDir> = emptyList(),
    /** 知识库摘要（含目录分布与调用方式提示）。 */
    val knowledgeSummary: String = "",
) {
    companion object {
        fun fail(msg: String) = PhoneScanResult(false, msg)
    }
}

data class PhoneScanMeta(
    val scannedAt: Long = 0L,
    val versionCode: Int = 0,
    val totalFiles: Int = 0,
    val totalDirs: Int = 0,
    val totalBytes: Long = 0L,
    val truncated: Boolean = false,
    val categories: List<PhoneCategoryStat> = emptyList(),
    val archives: List<PhoneArchiveSample> = emptyList(),
    val topDirs: List<PhoneTopDir> = emptyList(),
)

/**
 * v0.1.72 全盘文件扫描：
 * - 需要「所有文件访问权限」（Android 11+）/ 读取存储权限（低版本），缺少权限直接拒绝扫描；
 * - 扫描 /storage/emulated/0 写入压缩索引（应用私有 filesDir/phone_index/files.tsv.gz），
 *   同时生成分类统计（含压缩包）与摘要写回知识库（由 MiaoViewModel.applyPhoneScanResult 调用持久化）；
 * - 扫描过程通过 onProgress(进度 0..1, 已发现文件数, 当前扫描项) 回调，供扫描页进度条展示；
 * - AI 可通过 phone_files 工具快速搜索 / 统计索引，识别文件位置；
 * - 注册 MediaStore 文件变化监听（由 MiaoViewModel 防抖后重扫），并支持应用升级后自动刷新。
 */
object PhoneFileScanner {
    const val KNOWLEDGE_TITLE = "手机文件索引（全盘扫描）"
    private const val INDEX_DIR = "phone_index"
    private const val INDEX_FILE = "files.tsv.gz"
    private const val META_FILE = "meta.json"
    private const val MAX_FILES = 120_000
    private const val MAX_DEPTH = 14
    private const val MAX_ARCHIVE_SAMPLES = 40

    val CATEGORY_ORDER = listOf("压缩包", "安装包", "文档", "图片", "视频", "音频", "代码", "其他")

    private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "jar", "iso", "lz4")
    private val APP_EXT = setOf("apk", "apks", "xapk", "aab", "apkm")
    private val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "rtf", "epub", "mobi")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "tif", "tiff", "raw", "dng")
    private val VIDEO_EXT = setOf("mp4", "mkv", "mov", "avi", "wmv", "flv", "3gp", "webm", "m4v", "ts", "rmvb")
    private val AUDIO_EXT = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "amr", "wma", "ape", "opus")
    private val CODE_EXT = setOf(
        "java", "kt", "kts", "py", "js", "ts", "tsx", "jsx", "c", "h", "cpp", "cc", "cxx", "hpp", "cs",
        "html", "htm", "css", "scss", "json", "xml", "yml", "yaml", "sh", "bat", "smali", "go", "rs", "php", "rb", "swift", "sql",
    )

    @Volatile
    private var changeListener: (() -> Unit)? = null

    private var observer: ContentObserver? = null
    private val scanLock = Any()

    private fun indexDir(context: Context) = File(context.filesDir, INDEX_DIR)
    private fun indexFile(context: Context) = File(indexDir(context), INDEX_FILE)
    private fun metaFile(context: Context) = File(indexDir(context), META_FILE)

    /** v0.1.81（自检第三轮 P1-A）：索引必须存在、非空且具备 GZIP 头才算可用（避免损坏/半截文件被误判正常）。 */
    fun isIndexHealthy(context: Context): Boolean = runCatching {
        val f = indexFile(context)
        if (!f.isFile || f.length() < 16L) return@runCatching false
        val head = ByteArray(2)
        FileInputStream(f).use { ins -> if (ins.read(head) != 2) return@runCatching false }
        head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte()
    }.getOrDefault(false)

    fun indexExists(context: Context): Boolean = isIndexHealthy(context) && metaFile(context).isFile

    /** 缺少权限就无法扫描（Android 11+ 需要所有文件访问权限；低版本读存储权限）。 */
    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun classify(ext: String): String = when (ext) {
        in ARCHIVE_EXT -> "压缩包"
        in APP_EXT -> "安装包"
        in DOC_EXT -> "文档"
        in IMAGE_EXT -> "图片"
        in VIDEO_EXT -> "视频"
        in AUDIO_EXT -> "音频"
        in CODE_EXT -> "代码"
        else -> "其他"
    }

    fun loadMeta(context: Context): PhoneScanMeta? = runCatching {
        val f = metaFile(context)
        if (!f.isFile) return null
        val o = JSONObject(f.readText(Charsets.UTF_8))
        val cats = ArrayList<PhoneCategoryStat>()
        o.optJSONArray("categories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                cats += PhoneCategoryStat(
                    name = item.optString("name"),
                    files = item.optInt("files", 0),
                    bytes = item.optLong("bytes", 0L),
                )
            }
        }
        val archives = ArrayList<PhoneArchiveSample>()
        o.optJSONArray("archives")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                archives += PhoneArchiveSample(item.optString("path"), item.optLong("size", 0L))
            }
        }
        val topDirs = ArrayList<PhoneTopDir>()
        o.optJSONArray("topDirs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                topDirs += PhoneTopDir(item.optString("name"), item.optInt("files", 0), item.optLong("bytes", 0L))
            }
        }
        PhoneScanMeta(
            scannedAt = o.optLong("scannedAt", 0L),
            versionCode = o.optInt("versionCode", 0),
            totalFiles = o.optInt("totalFiles", 0),
            totalDirs = o.optInt("totalDirs", 0),
            totalBytes = o.optLong("totalBytes", 0L),
            truncated = o.optBoolean("truncated", false),
            categories = cats,
            archives = archives,
            topDirs = topDirs,
        )
    }.getOrNull()

    fun needsRefreshForUpdate(context: Context): Boolean {
        val meta = loadMeta(context) ?: return false
        return meta.versionCode != BuildConfig.VERSION_CODE
    }

    /**
     * 扫描整机外置共享存储（/storage/emulated/0），生成压缩索引、分类统计与知识库摘要。
     * onProgress 在后台线程调用：(进度 0..1, 已发现文件数, 当前扫描项名称)。
     * v0.1.80（自检报告 P1-2/P1-3）：串行化扫描，避免并发扫描互相覆盖索引/元数据造成
     * 「stats 有统计却 indexExists=false」「知识库与 stats 时间数字对不上」。
     */
    fun scan(context: Context, onProgress: ((Float, Int, String) -> Unit)? = null): PhoneScanResult =
        synchronized(scanLock) { scanOnce(context, onProgress) }

    private fun scanOnce(context: Context, onProgress: ((Float, Int, String) -> Unit)?): PhoneScanResult {
        val start = System.currentTimeMillis()
        if (!hasPermission(context)) {
            return PhoneScanResult.fail("缺少「所有文件访问权限」，无法扫描手机文件。请到 扫描文件页 点击「去授权」，授权后重试。")
        }
        val root = Environment.getExternalStorageDirectory()
        if (root == null || !root.exists() || !root.canRead()) {
            return PhoneScanResult.fail("无法读取共享存储目录（${root?.absolutePath ?: "未知路径"}）")
        }
        val dir = indexDir(context)
        dir.mkdirs()
        val tmp = File(dir, "$INDEX_FILE.tmp")
        val topDirs = LinkedHashMap<String, LongArray>()
        val catMap = LinkedHashMap<String, LongArray>()
        val archivesRaw = ArrayList<Pair<String, Long>>()
        var totalFiles = 0
        var totalDirs = 0
        var totalBytes = 0L
        var truncated = false
        val rootPath = root.absolutePath
        // v0.1.72：不跳过隐藏目录/文件，完整扫描所有文件夹及其内部全部文件（仅跳过受保护的 Android/data 与 Android/obb）
        val topChildren = runCatching { root.listFiles() }.getOrNull().orEmpty()
            .sortedBy { it.name.lowercase() }
        val totalTop = topChildren.size.coerceAtLeast(1)
        onProgress?.invoke(0f, 0, "准备扫描…")
        runCatching {
            GZIPOutputStream(FileOutputStream(tmp).buffered(256 * 1024)).buffered().use { gz ->
                val buf = StringBuilder(256)

                fun processFile(file: File, topName: String) {
                    if (truncated) return
                    if (totalFiles >= MAX_FILES) {
                        truncated = true
                        return
                    }
                    val size = runCatching { file.length() }.getOrDefault(0L)
                    val mtime = runCatching { file.lastModified() }.getOrDefault(0L)
                    totalFiles++
                    totalBytes += size
                    val topAcc = topDirs.getOrPut(topName) { LongArray(2) }
                    topAcc[0] += 1
                    topAcc[1] += size
                    val ext = file.extension.lowercase(Locale.US)
                    val catName = classify(ext)
                    val catAcc = catMap.getOrPut(catName) { LongArray(2) }
                    catAcc[0] += 1
                    catAcc[1] += size
                    if (ext in ARCHIVE_EXT && archivesRaw.size < 400) {
                        archivesRaw += file.absolutePath to size
                    }
                    buf.setLength(0)
                    buf.append(file.absolutePath).append('\t').append(size).append('\t').append(mtime).append('\n')
                    gz.write(buf.toString().toByteArray(Charsets.UTF_8))
                    if (totalFiles % 2000 == 0) runCatching { gz.flush() }
                }

                fun scanDir(dirFile: File, depth: Int, topName: String) {
                    if (depth > MAX_DEPTH || truncated) return
                    val children = runCatching { dirFile.listFiles() }.getOrNull() ?: return
                    for (child in children) {
                        if (truncated) return
                        val name = child.name
                        val abs = child.absolutePath
                        if (!abs.startsWith(rootPath)) continue
                        val rel = abs.removePrefix(rootPath).removePrefix("/")
                        if (rel == "Android/data" || rel == "Android/obb" || rel.startsWith("Android/data/") || rel.startsWith("Android/obb/")) continue
                        if (child.isDirectory) {
                            totalDirs++
                            scanDir(child, depth + 1, topName)
                        } else if (child.isFile) {
                            processFile(child, topName)
                        }
                    }
                }

                for ((index, topChild) in topChildren.withIndex()) {
                    if (truncated) break
                    onProgress?.invoke(index.toFloat() / totalTop, totalFiles, topChild.name)
                    if (topChild.isDirectory) {
                        totalDirs++
                        topDirs.getOrPut(topChild.name) { LongArray(2) }
                        scanDir(topChild, 1, topChild.name)
                    } else if (topChild.isFile) {
                        processFile(topChild, "(根目录)")
                    }
                    onProgress?.invoke((index + 1).toFloat() / totalTop, totalFiles, topChild.name)
                }
                onProgress?.invoke(1f, totalFiles, "写入索引…")
            }
        }.onFailure { e ->
            runCatching { tmp.delete() }
            return PhoneScanResult.fail("扫描失败：${e.message ?: "读取存储异常"}")
        }
        val indexOk = runCatching {
            if (tmp.length() <= 0L) return@runCatching false
            val target = indexFile(context)
            // v0.1.81（P1-A）：不要先 delete 旧索引再 rename（进程在窗口期被杀会只剩 meta、搜索永久失效）；
            // 同目录 rename 原子覆盖，失败再退回复制覆盖并校验索引头。
            val moved = tmp.renameTo(target)
            if (!moved) {
                tmp.copyTo(target, overwrite = true)
                runCatching { tmp.delete() }
            }
            isIndexHealthy(context)
        }.getOrDefault(false)
        if (!indexOk) {
            runCatching { tmp.delete() }
            return PhoneScanResult.fail("扫描索引写入失败（磁盘空间或权限不足），请重试扫描")
        }
        val elapsed = System.currentTimeMillis() - start
        val now = System.currentTimeMillis()
        val topSorted = topDirs.entries.sortedByDescending { it.value[1] }
        val categories = CATEGORY_ORDER.map { name ->
            val acc = catMap[name]
            PhoneCategoryStat(name, acc?.get(0)?.toInt() ?: 0, acc?.get(1) ?: 0L)
        }
        val archives = archivesRaw.sortedByDescending { it.second }.take(MAX_ARCHIVE_SAMPLES)
            .map { PhoneArchiveSample(it.first, it.second) }
        val meta = PhoneScanMeta(
            scannedAt = now,
            versionCode = BuildConfig.VERSION_CODE,
            totalFiles = totalFiles,
            totalDirs = totalDirs,
            totalBytes = totalBytes,
            truncated = truncated,
            categories = categories,
            archives = archives,
            topDirs = topSorted.take(24).map { PhoneTopDir(it.key, it.value[0].toInt(), it.value[1]) },
        )
        val metaWrote = runCatching {
            val o = JSONObject()
                .put("scannedAt", meta.scannedAt)
                .put("versionCode", meta.versionCode)
                .put("totalFiles", meta.totalFiles)
                .put("totalDirs", meta.totalDirs)
                .put("totalBytes", meta.totalBytes)
                .put("truncated", meta.truncated)
                .put("topDirs", JSONArray().apply {
                    topSorted.take(24).forEach { e ->
                        put(
                            JSONObject()
                                .put("name", e.key)
                                .put("files", e.value[0])
                                .put("bytes", e.value[1]),
                        )
                    }
                })
                .put("categories", JSONArray().apply {
                    categories.forEach { c ->
                        put(JSONObject().put("name", c.name).put("files", c.files).put("bytes", c.bytes))
                    }
                })
                .put("archives", JSONArray().apply {
                    archives.forEach { a ->
                        put(JSONObject().put("path", a.path).put("size", a.size))
                    }
                })
            // 原子替换元数据（不先删旧 meta：rename 覆盖；仅当索引健康时才提交 meta）
            if (!isIndexHealthy(context)) return@runCatching false
            val mf = metaFile(context)
            val mt = File(mf.parentFile, "$META_FILE.tmp")
            mt.writeText(o.toString(), Charsets.UTF_8)
            if (!mt.renameTo(mf)) {
                mt.copyTo(mf, overwrite = true)
                runCatching { mt.delete() }
            }
            mf.isFile && isIndexHealthy(context)
        }.getOrDefault(false)
        if (!metaWrote) return PhoneScanResult.fail("扫描元数据写入失败，已保留索引文件，请重试扫描")
        val summary = buildKnowledgeSummary(meta)
        return PhoneScanResult(
            ok = true,
            message = "扫描完成：$totalFiles 个文件 · $totalDirs 个目录 · ${sizeLabel(totalBytes)}（用时 ${elapsed / 1000.0} 秒）" + if (truncated) "（已达 $MAX_FILES 条上限）" else "",
            totalFiles = totalFiles,
            totalDirs = totalDirs,
            totalBytes = totalBytes,
            scannedAt = meta.scannedAt,
            truncated = truncated,
            elapsedMs = elapsed,
            categories = categories,
            archives = archives,
            topDirs = topSorted.take(24).map { PhoneTopDir(it.key, it.value[0].toInt(), it.value[1]) },
            knowledgeSummary = summary,
        )
    }

    /** 从已落盘的 meta 还原一份扫描结果（v0.1.81：启动时同步知识库摘要，保证与 phone_files stats 数字完全一致）。 */
    fun snapshotFromMeta(context: Context): PhoneScanResult? {
        val meta = loadMeta(context) ?: return null
        if (meta.scannedAt <= 0L) return null
        return PhoneScanResult(
            ok = true,
            message = "已按上次扫描元数据同步摘要",
            totalFiles = meta.totalFiles,
            totalDirs = meta.totalDirs,
            totalBytes = meta.totalBytes,
            scannedAt = meta.scannedAt,
            truncated = meta.truncated,
            categories = meta.categories,
            archives = meta.archives,
            topDirs = meta.topDirs,
            knowledgeSummary = buildKnowledgeSummary(meta),
        )
    }

    private fun buildKnowledgeSummary(meta: PhoneScanMeta): String {
        val topDirs = meta.topDirs.map { java.util.AbstractMap.SimpleImmutableEntry(it.name, longArrayOf(it.files.toLong(), it.bytes)) }
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(meta.scannedAt))
        val sb = StringBuilder()
        sb.appendLine("本机文件索引摘要（供 AI 快速识别文件位置；完整索引由 phone_files 工具查询）")
        sb.appendLine("最近扫描：$time")
        sb.appendLine("共享存储根目录：${Environment.getExternalStorageDirectory().absolutePath}")
        sb.appendLine("文件总数：${meta.totalFiles} · 目录总数：${meta.totalDirs} · 总占用：${sizeLabel(meta.totalBytes)}" + if (meta.truncated) " · 超出 12 万条上限，已截断" else "")
        sb.appendLine()
        val catLine = meta.categories.filter { it.files > 0 }.joinToString(" · ") { "${it.name} ${it.files} 个(${sizeLabel(it.bytes)})" }
        if (catLine.isNotBlank()) {
            sb.appendLine("文件分类：$catLine")
            sb.appendLine()
        }
        sb.appendLine("目录分布（按占用排序，前 ${minOf(16, topDirs.size)} 项）：")
        topDirs.take(16).forEach { e ->
            sb.appendLine("- ${e.key}/：${e.value[0]} 个文件 · ${sizeLabel(e.value[1])}")
        }
        sb.appendLine()
        sb.appendLine("AI 快速调用：")
        sb.appendLine("- 搜索文件：phone_files action=search query=关键词 [ext=apk|jpg|md|zip] [limit=20]")
        sb.appendLine("- 查看统计：phone_files action=stats")
        sb.appendLine("- 索引会在文件更新/移动/应用升级后自动刷新；也可在「设置 → 扫描文件」手动扫描。")
        return sb.toString().trim()
    }

    /** 读取元数据摘要文本（AI phone_files stats 用）。 */
    fun statsText(context: Context): String {
        val meta = loadMeta(context) ?: return "尚未扫描手机文件。请让用户到「设置 → 扫描文件」点击扫描并授予所有文件访问权限。"
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(meta.scannedAt))
        val sb = StringBuilder()
        val hasIndex = indexExists(context)
        sb.appendLine("手机文件扫描索引：${if (hasIndex) "正常（可搜索）" else "索引文件缺失（以下统计来自上次扫描元数据，搜索暂不可用，请重新扫描）"}")
        sb.appendLine("最近扫描：$time · 应用版本 ${meta.versionCode}")
        sb.appendLine("文件 ${meta.totalFiles} 个 · 目录 ${meta.totalDirs} 个 · 占用 ${sizeLabel(meta.totalBytes)}" + if (meta.truncated) "（已截断）" else "")
        if (meta.categories.isNotEmpty()) {
            sb.appendLine("文件分类：")
            meta.categories.forEach { c ->
                sb.appendLine("- ${c.name}：${c.files} 个 · ${sizeLabel(c.bytes)}")
            }
        }
        runCatching {
            val o = JSONObject(metaFile(context).readText(Charsets.UTF_8))
            val arr = o.optJSONArray("topDirs")
            if (arr != null && arr.length() > 0) {
                sb.appendLine("目录分布：")
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    sb.appendLine("- ${item.optString("name")}/：${item.optLong("files")} 个文件 · ${sizeLabel(item.optLong("bytes"))}")
                }
            }
        }
        return sb.toString().trim()
    }

    /** 搜索索引：按空格分词（全部命中）、可选扩展名过滤，返回最多 limit 条。 */
    fun search(context: Context, query: String, ext: String = "", limit: Int = 30): List<String> {
        val f = indexFile(context)
        if (!isIndexHealthy(context)) return emptyList()
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val extClean = ext.trim().lowercase().trimStart('.')
        val max = limit.coerceIn(1, 100)
        val out = ArrayList<String>()
        runCatching {
            BufferedReader(InputStreamReader(GZIPInputStream(FileInputStream(f)), Charsets.UTF_8)).use { br ->
                var line = br.readLine()
                while (line != null && out.size < max) {
                    val firstTab = line.indexOf('\t')
                    if (firstTab > 0) {
                        val path = line.substring(0, firstTab)
                        val low = path.lowercase()
                        val matchTokens = tokens.all { low.contains(it) }
                        val matchExt = extClean.isBlank() || low.substringAfterLast('.', "") == extClean
                        if (matchTokens && matchExt) {
                            val rest = line.substring(firstTab + 1)
                            val size = rest.substringBefore('\t').toLongOrNull() ?: 0L
                            out += "$path · ${sizeLabel(size)}"
                        }
                    }
                    line = br.readLine()
                }
            }
        }
        return out
    }

    /** 注册 MediaStore 文件变化监听（文件新增/移动/更新/删除后触发；调用方负责防抖与重扫）。 */
    fun registerObserver(context: Context, onChange: () -> Unit): ContentObserver? {
        changeListener = onChange
        val app = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                changeListener?.invoke()
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                changeListener?.invoke()
            }
        }
        return runCatching {
            app.contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, obs)
            observer = obs
            obs
        }.getOrNull()
    }

    /** 应用内文件操作（写/改/删）后主动通知刷新索引与知识库。 */
    fun notifyLocalChange() {
        changeListener?.invoke()
    }

    fun sizeLabel(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
