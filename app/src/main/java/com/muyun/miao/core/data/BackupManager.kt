package com.muyun.miao.core.data

import android.content.Context
import android.net.Uri
import android.os.Build
import com.muyun.miao.BuildConfig
import com.muyun.miao.core.dev.DevWorkspace
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupFile(
    val file: File,
    val name: String,
    val size: Long,
    val modifiedAt: Long,
)

/**
 * v0.1.70 本地备份与恢复：
 * - 备份内容：DataStore（miao_store：对话/笔记/知识库/待办/设置/供应商/技能/MCP/记忆/酒馆/主题等）+ SharedPreferences（界面、悬浮窗、云控本地统计等）；
 * - 备份文件存放在 Mychangwu/备份/muyun_backup_<时间>.zip，可随时恢复或删除；从外部 zip 导入也可恢复；
 * - 恢复后自动重启应用使 DataStore 重新加载。不包含开发环境/模型/附件等大文件。
 */
object BackupManager {
    private const val PREFIX = "muyun_backup_"

    fun backupDir(context: Context): File {
        val (root, _) = DevWorkspace.resolveRoot(context)
        return File(root, "备份").apply { mkdirs() }
    }

    fun list(context: Context): List<BackupFile> {
        val dir = backupDir(context)
        val files = runCatching { dir.listFiles() }.getOrNull().orEmpty()
        return files.filter { it.isFile && it.name.endsWith(".zip") }
            .map { BackupFile(it, it.name, it.length(), it.lastModified()) }
            .sortedByDescending { it.modifiedAt }
    }

    fun create(context: Context): Result<BackupFile> = runCatching {
        val app = context.applicationContext
        val dir = backupDir(app)
        val name = PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".zip"
        val out = File(dir, name)
        val tmp = File(dir, "$name.part")
        val datastore = File(app.filesDir, "datastore")
        val prefs = File(app.applicationInfo.dataDir, "shared_prefs")
        ZipOutputStream(FileOutputStream(tmp).buffered()).use { zip ->
            putDir(zip, datastore, "datastore")
            putDir(zip, prefs, "shared_prefs")
            val meta = JSONObject()
                .put("versionCode", BuildConfig.VERSION_CODE)
                .put("versionName", BuildConfig.VERSION_NAME)
                .put("createdAt", System.currentTimeMillis())
                .put("hasDataStore", datastore.isDirectory)
                .put("hasPrefs", prefs.isDirectory)
            zip.putNextEntry(ZipEntry("backup_meta.json"))
            zip.write(meta.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        if (tmp.length() <= 0L) {
            tmp.delete()
            error("备份文件为空")
        }
        if (out.exists()) out.delete()
        tmp.renameTo(out)
        BackupFile(out, out.name, out.length(), out.lastModified())
    }

    private fun putDir(zip: ZipOutputStream, dir: File, prefix: String) {
        if (!dir.isDirectory) return
        dir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(dir).path.replace('\\', '/')
            zip.putNextEntry(ZipEntry("$prefix/$rel"))
            FileInputStream(f).use { it.copyTo(zip, 64 * 1024) }
            zip.closeEntry()
        }
    }

    /** 恢复备份（覆盖当前 DataStore 与 SharedPreferences）；成功返回后调用方重启应用生效。 */
    fun restore(context: Context, zipFile: File): Result<Unit> = runCatching {
        require(zipFile.isFile && zipFile.length() > 0) { "备份文件不存在或为空" }
        val app = context.applicationContext
        val datastore = File(app.filesDir, "datastore")
        val prefs = File(app.applicationInfo.dataDir, "shared_prefs")
        var restored = 0
        // 先校验并解压到临时目录，避免半途失败破坏现有数据
        val tmpRoot = File(app.cacheDir, "backup_restore_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            ZipInputStream(FileInputStream(zipFile).buffered()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (entry.isDirectory) continue
                    val allowed = name.startsWith("datastore/") || name.startsWith("shared_prefs/") || name == "backup_meta.json"
                    if (!allowed || name.contains("..")) continue
                    val dest = File(tmpRoot, name)
                    dest.parentFile?.mkdirs()
                    FileOutputStream(dest).use { input.copyTo(it, 64 * 1024) }
                    restored++
                }
            }
            if (restored == 0) error("不是有效的沐云杪AI备份文件（未找到 datastore / shared_prefs）")
            // 覆盖目标目录（保留目录本身）
            val tmpData = File(tmpRoot, "datastore")
            val tmpPrefs = File(tmpRoot, "shared_prefs")
            if (tmpData.isDirectory) {
                datastore.mkdirs()
                tmpData.listFiles()?.forEach { f -> f.copyTo(File(datastore, f.name), overwrite = true) }
            }
            if (tmpPrefs.isDirectory) {
                prefs.mkdirs()
                tmpPrefs.listFiles()?.forEach { f -> f.copyTo(File(prefs, f.name), overwrite = true) }
            }
        } finally {
            runCatching { tmpRoot.deleteRecursively() }
        }
    }

    /** 把外部 zip 导入备份目录（之后可恢复）。 */
    fun importFromUri(context: Context, uri: Uri): Result<BackupFile> = runCatching {
        val app = context.applicationContext
        val dir = backupDir(app)
        val name = "import_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".zip"
        val out = File(dir, name)
        app.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(out).use { output -> input.copyTo(output, 64 * 1024) }
        } ?: error("无法读取所选文件")
        if (out.length() <= 0L) {
            out.delete()
            error("所选文件为空")
        }
        BackupFile(out, out.name, out.length(), out.lastModified())
    }

    fun delete(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    /**
     * 恢复后重启应用使 DataStore 重新加载：拉起主界面并结束当前进程。
     * 由调用方在主线程延迟执行（给出 Toast 提示时间）。
     */
    fun restartApp(context: Context) {
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: return@runCatching
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
}
