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

data class PhoneScanResult(
    val ok: Boolean,
    val message: String,
    val totalFiles: Int = 0,
    val totalDirs: Int = 0,
    val totalBytes: Long = 0L,
    val truncated: Boolean = false,
    val elapsedMs: Long = 0L,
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
)

/**
 * v0.1.70 全盘文件扫描：
 * - 需要「所有文件访问权限」（Android 11+）/ 读取存储权限（低版本），缺少权限直接拒绝扫描；
 * - 扫描 /storage/emulated/0 写入压缩索引（应用私有 filesDir/phone_index/files.tsv.gz），
 *   同时生成摘要写回知识库（由 MiaoViewModel.applyPhoneScanResult 调用持久化）；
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

    @Volatile
    private var changeListener: (() -> Unit)? = null

    private var observer: ContentObserver? = null

    private fun indexDir(context: Context) = File(context.filesDir, INDEX_DIR)
    private fun indexFile(context: Context) = File(indexDir(context), INDEX_FILE)
    private fun metaFile(context: Context) = File(indexDir(context), META_FILE)

    fun indexExists(context: Context): Boolean = indexFile(context).isFile && metaFile(context).isFile

    /** 缺少权限就无法扫描（Android 11+ 需要所有文件访问权限；低版本读存储权限）。 */
    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun loadMeta(context: Context): PhoneScanMeta? = runCatching {
        val f = metaFile(context)
        if (!f.isFile) return null
        val o = JSONObject(f.readText(Charsets.UTF_8))
        PhoneScanMeta(
            scannedAt = o.optLong("scannedAt", 0L),
            versionCode = o.optInt("versionCode", 0),
            totalFiles = o.optInt("totalFiles", 0),
            totalDirs = o.optInt("totalDirs", 0),
            totalBytes = o.optLong("totalBytes", 0L),
            truncated = o.optBoolean("truncated", false),
        )
    }.getOrNull()

    fun needsRefreshForUpdate(context: Context): Boolean {
        val meta = loadMeta(context) ?: return false
        return meta.versionCode != BuildConfig.VERSION_CODE
    }

    /** 扫描整机外置共享存储（/storage/emulated/0），生成压缩索引与知识库摘要。 */
    fun scan(context: Context): PhoneScanResult {
        val start = System.currentTimeMillis()
        if (!hasPermission(context)) {
            return PhoneScanResult.fail("缺少「所有文件访问权限」，无法扫描手机文件。请到 开发工作台底部 → 扫描手机文件 → 去授权，授权后重试。")
        }
        val root = Environment.getExternalStorageDirectory()
        if (root == null || !root.exists() || !root.canRead()) {
            return PhoneScanResult.fail("无法读取共享存储目录（${root?.absolutePath ?: "未知路径"}）")
        }
        val dir = indexDir(context)
        dir.mkdirs()
        val tmp = File(dir, "$INDEX_FILE.tmp")
        val topDirs = LinkedHashMap<String, LongArray>() // name -> [files, bytes]
        var totalFiles = 0
        var totalDirs = 0
        var totalBytes = 0L
        var truncated = false
        val rootPath = root.absolutePath
        runCatching {
            GZIPOutputStream(FileOutputStream(tmp).buffered(256 * 1024)).buffered().use { gz ->
                val queue = ArrayDeque<Triple<File, Int, String>>()
                queue.add(Triple(root, 0, "(根目录)"))
                val buf = StringBuilder(256)
                while (queue.isNotEmpty()) {
                    val (cur, depth, top) = queue.removeFirst()
                    if (depth > MAX_DEPTH) continue
                    val children = runCatching { cur.listFiles() }.getOrNull() ?: continue
                    for (child in children) {
                        val name = child.name
                        if (name.startsWith(".")) continue
                        val abs = child.absolutePath
                        if (!abs.startsWith(rootPath)) continue
                        val rel = abs.removePrefix(rootPath).removePrefix("/")
                        // 跳过受保护的 Android/data、Android/obb
                        if (rel == "Android/data" || rel == "Android/obb" || rel.startsWith("Android/data/") || rel.startsWith("Android/obb/")) continue
                        if (child.isDirectory) {
                            totalDirs++
                            // 顶层目录：路径第一段；更深层不再单独归类
                            val topName = if (depth == 0) name else top
                            val acc = topDirs.getOrPut(topName) { LongArray(2) }
                            queue.addLast(Triple(child, depth + 1, topName))
                        } else if (child.isFile) {
                            if (totalFiles >= MAX_FILES) {
                                truncated = true
                                break
                            }
                            val size = runCatching { child.length() }.getOrDefault(0L)
                            val mtime = runCatching { child.lastModified() }.getOrDefault(0L)
                            totalFiles++
                            totalBytes += size
                            val topName = if (depth == 0) "(根目录)" else top
                            val acc = topDirs.getOrPut(topName) { LongArray(2) }
                            acc[0] += 1
                            acc[1] += size
                            buf.setLength(0)
                            buf.append(abs).append('\t').append(size).append('\t').append(mtime).append('\n')
                            gz.write(buf.toString().toByteArray(Charsets.UTF_8))
                            if (totalFiles % 2000 == 0) runCatching { gz.flush() }
                        }
                    }
                    if (truncated) break
                }
            }
        }.onFailure { e ->
            runCatching { tmp.delete() }
            return PhoneScanResult.fail("扫描失败：${e.message ?: "读取存储异常"}")
        }
        runCatching {
            if (indexFile(context).exists()) indexFile(context).delete()
            tmp.renameTo(indexFile(context))
        }
        val elapsed = System.currentTimeMillis() - start
        val now = System.currentTimeMillis()
        val topSorted = topDirs.entries.sortedByDescending { it.value[1] }
        val meta = PhoneScanMeta(
            scannedAt = now,
            versionCode = BuildConfig.VERSION_CODE,
            totalFiles = totalFiles,
            totalDirs = totalDirs,
            totalBytes = totalBytes,
            truncated = truncated,
        )
        runCatching {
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
            metaFile(context).writeText(o.toString(), Charsets.UTF_8)
        }
        val summary = buildKnowledgeSummary(meta, topSorted)
        return PhoneScanResult(
            ok = true,
            message = "扫描完成：$totalFiles 个文件 · $totalDirs 个目录 · ${sizeLabel(totalBytes)}（用时 ${elapsed / 1000.0} 秒）" + if (truncated) "（已达 $MAX_FILES 条上限）" else "",
            totalFiles = totalFiles,
            totalDirs = totalDirs,
            totalBytes = totalBytes,
            truncated = truncated,
            elapsedMs = elapsed,
            knowledgeSummary = summary,
        )
    }

    private fun buildKnowledgeSummary(meta: PhoneScanMeta, topDirs: List<Map.Entry<String, LongArray>>): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(meta.scannedAt))
        val sb = StringBuilder()
        sb.appendLine("本机文件索引摘要（供 AI 快速识别文件位置；完整索引由 phone_files 工具查询）")
        sb.appendLine("最近扫描：$time")
        sb.appendLine("共享存储根目录：${Environment.getExternalStorageDirectory().absolutePath}")
        sb.appendLine("文件总数：${meta.totalFiles} · 目录总数：${meta.totalDirs} · 总占用：${sizeLabel(meta.totalBytes)}" + if (meta.truncated) " · 超出 12 万条上限，已截断" else "")
        sb.appendLine()
        sb.appendLine("目录分布（按占用排序，前 ${minOf(16, topDirs.size)} 项）：")
        topDirs.take(16).forEach { e ->
            sb.appendLine("- ${e.key}/：${e.value[0]} 个文件 · ${sizeLabel(e.value[1])}")
        }
        sb.appendLine()
        sb.appendLine("AI 快速调用：")
        sb.appendLine("- 搜索文件：phone_files action=search query=关键词 [ext=apk|jpg|md] [limit=20]")
        sb.appendLine("- 查看统计：phone_files action=stats")
        sb.appendLine("- 索引会在文件更新/移动/应用升级后自动刷新；也可在开发工作台底部手动「扫描手机文件」。")
        return sb.toString().trim()
    }

    /** 读取元数据摘要文本（AI phone_files stats 用）。 */
    fun statsText(context: Context): String {
        val meta = loadMeta(context) ?: return "尚未扫描手机文件。请让用户在开发工作台底部点击「扫描手机文件」并授予所有文件访问权限。"
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(meta.scannedAt))
        val sb = StringBuilder()
        sb.appendLine("手机文件扫描索引：${indexExists(context)}")
        sb.appendLine("最近扫描：$time · 应用版本 ${meta.versionCode}")
        sb.appendLine("文件 ${meta.totalFiles} 个 · 目录 ${meta.totalDirs} 个 · 占用 ${sizeLabel(meta.totalBytes)}" + if (meta.truncated) "（已截断）" else "")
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
        if (!f.isFile) return emptyList()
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
