// 插件（原 Skills）导入：支持 Markdown 文件、ZIP 压缩包（可含多个插件目录）与文件夹（读取 SKILL.md/CLAUDE.md）。
// 解析口径参考 Aiqyll SkillParser（--- frontmatter: name / description / --- + 正文 instructions），
// 使用 Android SAF（ContentResolver / DocumentsContract）实现，无额外依赖。
package com.muyun.miao.core.skill

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.muyun.miao.core.model.SkillItem
import java.io.BufferedInputStream
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

object SkillImport {

    private const val MAX_FILE_BYTES = 512 * 1024
    private const val MAX_ZIP_ENTRIES = 80
    private const val MAX_FOLDER_DIRS = 48

    data class Parsed(val name: String, val description: String, val instructions: String)

    /** 解析 Markdown 插件文本：frontmatter 取 name/description，其余为指令正文。 */
    fun parseMarkdown(raw: String, fallbackName: String): Parsed? {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').trimStart('\uFEFF')
        var body = text
        val meta = mutableMapOf<String, String>()
        if (text.startsWith("---\n")) {
            val end = text.indexOf("\n---", startIndex = 3)
            if (end > 0) {
                val block = text.substring(4, end)
                block.lineSequence().forEach { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val key = line.substring(0, idx).trim().lowercase()
                        val value = line.substring(idx + 1).trim().trim('"', '\'')
                        if (key.isNotEmpty()) meta[key] = value
                    }
                }
                val after = end + 4
                body = if (after <= text.length) text.substring(after) else ""
            }
        }
        var instructions = body.trim()
        if (instructions.isBlank()) return null
        // 无 frontmatter 时：若正文以 "# 标题" 开头可用作名称兜底之外的补充
        val name = meta["name"].orEmpty().trim().take(24).ifBlank { fallbackName.trim().take(24).ifBlank { "导入插件" } }
        val desc = meta["description"].orEmpty().trim().take(120)
        if (instructions.length > 8000) instructions = instructions.take(8000)
        return Parsed(name, desc, instructions)
    }

    /** 从单文件（.md / .txt / .zip）导入。 */
    fun fromFile(context: Context, uri: Uri): Result<List<SkillItem>> = runCatching {
        val display = queryDisplayName(context, uri).orEmpty()
        if (display.endsWith(".zip", ignoreCase = true)) {
            return@runCatching fromZipUri(context, uri)
        }
        val text = context.contentResolver.openInputStream(uri)?.use { readTextLimited(it, MAX_FILE_BYTES) }
            ?: throw IllegalStateException("无法读取文件或文件超过 512KB")
        val fallback = display.substringBeforeLast('.').ifBlank { "导入插件" }
        val parsed = parseMarkdown(text, fallback) ?: throw IllegalStateException("文件内容为空，无法识别为插件")
        listOf(parsed.toSkill())
    }.mapFailureFriendly()

    /** 从 ZIP 导入（支持每个子目录下的 SKILL.md / CLAUDE.md，也支持普通 .md）。 */
    fun fromZip(context: Context, uri: Uri): Result<List<SkillItem>> = runCatching {
        fromZipUri(context, uri)
    }.mapFailureFriendly()

    private fun fromZipUri(context: Context, uri: Uri): List<SkillItem> {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法读取 ZIP 文件")
        return parseZipStream(stream, queryDisplayName(context, uri).orEmpty())
    }

    /** v0.3.14：解析 ZIP 流（Uri 与本地文件共用）。不管压缩包里分了多少个技能文件，都合并归为同一个插件。 */
    private fun parseZipStream(stream: InputStream, archiveNameHint: String): List<SkillItem> {
        val out = mutableListOf<SkillItem>()
        ZipInputStream(BufferedInputStream(stream)).use { zip ->
            var seen = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val path = entry.name.replace('\\', '/')
                if (path.startsWith("__MACOSX/") || path.contains("/._") || path.startsWith("._")) continue
                val base = path.substringAfterLast('/')
                if (!base.endsWith(".md", ignoreCase = true)) continue
                if (seen++ > MAX_ZIP_ENTRIES) break
                val text = readTextLimited(zip, MAX_FILE_BYTES) ?: continue
                if (text.isBlank()) continue
                val parentDir = path.substringBeforeLast('/', "").substringAfterLast('/')
                val isSkillDoc = base.equals("SKILL.md", true) || base.equals("CLAUDE.md", true)
                val fallback = if (isSkillDoc && parentDir.isNotBlank()) parentDir else base.substringBeforeLast('.')
                parseMarkdown(text, fallback)?.let { out.add(it.toSkill()) }
            }
        }
        if (out.isEmpty()) throw IllegalStateException("ZIP 内未找到可导入的 Markdown / SKILL.md")
        val archiveName = archiveNameHint.trim().substringAfterLast('/').substringAfterLast('\\')
            .removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { out.first().name }
        return listOf(mergePlugins(archiveName, out))
    }

    /** v0.3.14：从本地路径安装 Skills / 插件（供 AI 工具 skill_install 使用，不依赖 SAF Uri）。 */
    fun fromPath(file: File): Result<List<SkillItem>> = runCatching {
        if (!file.exists()) throw IllegalStateException("文件不存在：${file.path}")
        when {
            file.isDirectory -> fromLocalFolder(file)
            file.name.endsWith(".zip", true) -> parseZipStream(file.inputStream(), file.name)
            file.name.endsWith(".md", true) || file.name.endsWith(".txt", true) || file.name.endsWith(".markdown", true) -> {
                val text = file.inputStream().use { readTextLimited(it, MAX_FILE_BYTES) }
                    ?: throw IllegalStateException("文件过大或为空（上限 512KB）")
                val parsed = parseMarkdown(text, file.name.substringBeforeLast('.'))
                    ?: throw IllegalStateException("文件内容为空，无法识别为插件")
                listOf(parsed.toSkill())
            }
            else -> throw IllegalStateException("不支持的文件类型：${file.name}（支持 .zip / .md / .txt / 文件夹）")
        }
    }.mapFailureFriendly()

    /** v0.3.14：从文本内容解析并安装单个 Skills / 插件（供 AI 工具 skill_install(content=...) 使用）。 */
    fun fromText(raw: String, name: String): Result<List<SkillItem>> = runCatching {
        val parsed = parseMarkdown(raw, name.ifBlank { "导入插件" })
            ?: throw IllegalStateException("插件内容为空")
        listOf(parsed.toSkill())
    }.mapFailureFriendly()

    /** v0.3.14：本地文件夹（最多两层：根目录 + 下一层子目录的 SKILL.md/CLAUDE.md 与顶层 .md）。 */
    private fun fromLocalFolder(dir: File): List<SkillItem> {
        val out = mutableListOf<SkillItem>()
        val used = mutableSetOf<String>()
        fun tryAdd(text: String, fallback: String) {
            val parsed = parseMarkdown(text, fallback) ?: return
            if (!used.add(parsed.name.lowercase())) return
            out.add(parsed.toSkill())
        }
        val rootName = dir.name.ifBlank { "导入插件" }
        val kids = dir.listFiles().orEmpty()
        (kids.firstOrNull { it.isFile && (it.name.equals("SKILL.md", true) || it.name.equals("CLAUDE.md", true)) })?.let { doc ->
            doc.inputStream().use { readTextLimited(it, MAX_FILE_BYTES) }?.let { tryAdd(it, rootName) }
        }
        kids.filter { it.isDirectory }.take(MAX_FOLDER_DIRS).forEach { sub ->
            val doc = sub.listFiles().orEmpty().firstOrNull {
                it.isFile && (it.name.equals("SKILL.md", true) || it.name.equals("CLAUDE.md", true))
            }
            if (doc != null) {
                doc.inputStream().use { readTextLimited(it, MAX_FILE_BYTES) }?.let { tryAdd(it, sub.name.ifBlank { "导入插件" }) }
            }
        }
        kids.filter { it.isFile && it.name.endsWith(".md", true) && !it.name.equals("SKILL.md", true) && !it.name.equals("CLAUDE.md", true) }
            .take(MAX_ZIP_ENTRIES).forEach { file ->
                file.inputStream().use { readTextLimited(it, MAX_FILE_BYTES) }?.let { tryAdd(it, file.nameWithoutExtension) }
            }
        if (out.isEmpty()) throw IllegalStateException("目录内未找到 SKILL.md / CLAUDE.md / .md")
        return listOf(mergePlugins(rootName, out))
    }

    /** 从文件夹导入：读取所选目录本身的 SKILL.md/CLAUDE.md，以及下一层子目录中的 SKILL.md/CLAUDE.md。 */
    fun fromFolder(context: Context, treeUri: Uri): Result<List<SkillItem>> = runCatching {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val out = mutableListOf<SkillItem>()
        val usedNames = mutableSetOf<String>()

        fun children(parentId: String): List<Triple<String, String, String>> {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            val list = mutableListOf<Triple<String, String, String>>()
            resolver.query(
                uri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    list.add(
                        Triple(
                            c.getString(1).orEmpty(),
                            c.getString(0).orEmpty(),
                            c.getString(2).orEmpty(),
                        ),
                    )
                }
            }
            return list
        }

        fun readDoc(docId: String): String? {
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            return resolver.openInputStream(uri)?.use { readTextLimited(it, MAX_FILE_BYTES) }
        }

        fun tryAdd(text: String, fallback: String) {
            val parsed = parseMarkdown(text, fallback) ?: return
            if (!usedNames.add(parsed.name.lowercase())) return
            out.add(parsed.toSkill())
        }

        val rootName = treeUri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.ifBlank { "导入插件" } ?: "导入插件"
        val rootKids = children(rootId)

        // 所选目录本身就是一个插件目录
        (rootKids.firstOrNull { it.first.equals("SKILL.md", true) }
            ?: rootKids.firstOrNull { it.first.equals("CLAUDE.md", true) })?.let { doc ->
            readDoc(doc.second)?.let { tryAdd(it, rootName) }
        }
        // 下一层子目录中的插件（Aiqyll 技能目录口径：<技能名>/SKILL.md）
        rootKids.filter { it.third == DocumentsContract.Document.MIME_TYPE_DIR }
            .take(MAX_FOLDER_DIRS)
            .forEach { dir ->
                val kids = children(dir.second)
                val doc = kids.firstOrNull { it.first.equals("SKILL.md", true) }
                    ?: kids.firstOrNull { it.first.equals("CLAUDE.md", true) }
                if (doc != null) {
                    readDoc(doc.second)?.let { tryAdd(it, dir.first.ifBlank { "导入插件" }) }
                }
            }
        // 顶层散放的 .md 也允许作为单个插件导入
        rootKids.filter {
            it.first.endsWith(".md", ignoreCase = true) &&
                it.third != DocumentsContract.Document.MIME_TYPE_DIR
        }.take(MAX_ZIP_ENTRIES).forEach { file ->
            if (file.first.equals("SKILL.md", true) || file.first.equals("CLAUDE.md", true)) return@forEach
            readDoc(file.second)?.let { tryAdd(it, file.first.substringBeforeLast('.')) }
        }
        if (out.isEmpty()) throw IllegalStateException("所选文件夹内未找到 SKILL.md / CLAUDE.md")
        // 不管文件夹里分了多少个子技能，都合并归为同一个插件（插件就是插件）
        listOf(mergePlugins(rootName, out))
    }.mapFailureFriendly()

    /**
     * 把一次导入解析出的多个技能合并为一个插件条目：
     * 名称用压缩包/文件夹名（空则第一个技能名），描述说明包含几个技能，指令正文按「## 技能名」分段拼接。
     */
    private fun mergePlugins(name: String, items: List<SkillItem>): SkillItem {
        if (items.size == 1) {
            val only = items.first()
            return only.copy(name = name.trim().take(24).ifBlank { only.name })
        }
        val mergedInstructions = items.joinToString("\n\n") { k ->
            "## ${k.name.ifBlank { "未命名技能" }}\n${k.instructions.trim()}"
        }.take(8000)
        val desc = "导入技能包 · 含 ${items.size} 个技能（${items.take(3).joinToString("、") { it.name }}${if (items.size > 3) " 等" else ""}）"
        return SkillItem(
            id = 0L,
            name = name.trim().take(24).ifBlank { "导入插件" },
            description = desc.take(120),
            instructions = mergedInstructions,
            enabled = true,
            builtin = false,
            updatedAt = System.currentTimeMillis(),
            kind = "skill",
        )
    }

    private fun Parsed.toSkill(): SkillItem = SkillItem(
        id = 0L,
        name = name,
        description = description,
        instructions = instructions,
        enabled = true,
        builtin = false,
        updatedAt = System.currentTimeMillis(),
        kind = "skill",
    )

    private fun readTextLimited(input: InputStream, maxBytes: Int): String? {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            bos.write(buf, 0, n)
        }
        return bos.toString("UTF-8")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun <T> Result<T>.mapFailureFriendly(): Result<T> = recoverCatching { e ->
        throw when (e) {
            is SecurityException -> IllegalStateException("没有读取权限，请重新选择文件")
            is IllegalStateException -> e
            else -> IllegalStateException(e.message ?: "导入失败")
        }
    }
}
