package com.muyun.miao.core.dev

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream

/**
 * 手机文件夹内容读取（SAF 授权目录 → 供 AI 阅读）。
 * 通过系统文件夹选择器（OpenDocumentTree）获得授权树 URI 后，递归列出目录并提取文本文件节选，
 * 拼成一份上下文摘要随消息发送，不依赖「所有文件访问权限」。
 */
object PhoneFolderReader {
    private const val MAX_DEPTH = 3
    private const val MAX_ENTRIES = 80
    private const val MAX_FILE_CHARS = 1500
    private const val MAX_TOTAL_CHARS = 12_000

    data class FolderSnapshot(val name: String, val path: String, val summary: String)

    private data class FolderEntry(val docId: String, val name: String, val mime: String, val size: Long)

    fun read(context: Context, treeUri: Uri): FolderSnapshot {
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return FolderSnapshot("手机文件夹", "", "（无法解析所选文件夹）")
        val rootName = queryName(context, treeUri, rootDocId) ?: "手机文件夹"
        val sb = StringBuilder()
        val budget = intArrayOf(MAX_TOTAL_CHARS)
        val entries = intArrayOf(0)
        val path = treeUri.toString()
        sb.append("文件夹：").append(rootName).append('\n')
        walk(context, treeUri, rootDocId, "", 0, sb, budget, entries)
        if (entries[0] == 0) sb.append("（空文件夹）\n")
        return FolderSnapshot(rootName, path, sb.toString().trim())
    }

    private fun queryName(context: Context, treeUri: Uri, docId: String): String? = runCatching {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private fun walk(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        prefix: String,
        depth: Int,
        sb: StringBuilder,
        budget: IntArray,
        entries: IntArray,
    ) {
        if (depth > MAX_DEPTH || entries[0] >= MAX_ENTRIES || budget[0] <= 0) return
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        }.getOrNull() ?: return
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val rows = runCatching {
            context.contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
                buildList<FolderEntry> {
                    while (c.moveToNext() && size < MAX_ENTRIES) {
                        val id = c.getString(0) ?: continue
                        val nm = c.getString(1) ?: continue
                        add(
                            FolderEntry(
                                docId = id,
                                name = nm,
                                mime = c.getString(2).orEmpty(),
                                size = if (c.isNull(3)) -1L else c.getLong(3),
                            ),
                        )
                    }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())
        val sorted = rows.sortedWith(
            compareByDescending<FolderEntry> { it.mime == DocumentsContract.Document.MIME_TYPE_DIR }
                .thenBy { it.name.lowercase() },
        )
        for (row in sorted) {
            if (entries[0] >= MAX_ENTRIES || budget[0] <= 0) break
            val docId = row.docId
            val name = row.name
            val mime = row.mime
            val size = row.size
            entries[0]++
            val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
            if (isDir) {
                sb.append(prefix).append("📁 ").append(name).append("/\n")
                walk(context, treeUri, docId, "$prefix  ", depth + 1, sb, budget, entries)
            } else {
                val sizeLabel = if (size >= 0) " · ${DevWorkspace.sizeLabel(size)}" else ""
                sb.append(prefix).append("📄 ").append(name).append(sizeLabel).append('\n')
                if (isTextCandidate(name, mime, size)) {
                    val excerpt = readExcerpt(context, treeUri, docId, minOf(MAX_FILE_CHARS, budget[0]))
                    if (!excerpt.isNullOrBlank()) {
                        budget[0] -= excerpt.length
                        sb.append(prefix).append("  ┌ 内容节选：\n")
                        excerpt.trim().lines().take(40).forEach { line ->
                            sb.append(prefix).append("  │ ").append(line.take(200)).append('\n')
                        }
                        sb.append(prefix).append("  └\n")
                    }
                }
            }
        }
    }

    private fun isTextCandidate(name: String, mime: String, size: Long): Boolean {
        if (size > 2L * 1024 * 1024) return false
        if (mime.startsWith("text/")) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf(
            "txt", "md", "markdown", "json", "xml", "csv", "log", "ini", "conf", "yml", "yaml",
            "kt", "java", "js", "ts", "html", "htm", "css", "py", "sh", "c", "cpp", "h", "gradle", "properties",
        )
    }

    private fun readExcerpt(context: Context, treeUri: Uri, docId: String, maxChars: Int): String? = runCatching {
        if (maxChars <= 0) return@runCatching null
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            // 最多读 maxChars*3 字节（UTF-8 中文约 3 字节/字）+ 少量余量
            var remaining = maxChars * 3 + 64
            while (remaining > 0) {
                val n = input.read(buf, 0, minOf(buf.size, remaining))
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
            out.toByteArray()
        } ?: return@runCatching null
        if (bytes.take(1024).any { it == 0.toByte() }) return@runCatching null
        val text = String(bytes, Charsets.UTF_8)
        if (text.length > maxChars) text.take(maxChars) + "\n…（已截断）" else text
    }.getOrNull()
}
