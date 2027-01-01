package com.muyun.miao.core.skill

import java.io.File

/** v0.4.4：技能/插件调用审计条目（纯数据，可单测）。 */
data class SkillAuditEntry(
    val ts: Long,
    val ok: Boolean,
    val convId: Long,
    val skillName: String,
)

/**
 * v0.4.4：轻量技能调用审计（TSV 追加写入，最多保留最近 [MAX_LINES] 条）。
 * 记录每次带技能/插件完成的一轮调用（技能名、会话、时间、是否完整完成），供设置页查看最近调用。
 */
class SkillAuditLog(private val file: File) {
    fun append(entry: SkillAuditEntry) {
        runCatching {
            file.parentFile?.mkdirs()
            val existing = if (file.exists()) file.readLines() else emptyList()
            val lines = (existing + encode(entry)).takeLast(MAX_LINES)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(lines.joinToString("\n"))
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    /** 最近调用（新的在前）。 */
    fun readRecent(limit: Int): List<SkillAuditEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines().mapNotNull { decode(it) }.takeLast(limit.coerceAtLeast(1)).reversed()
        }.getOrDefault(emptyList())
    }

    companion object {
        const val MAX_LINES = 200

        fun encode(entry: SkillAuditEntry): String {
            val name = entry.skillName.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim().take(80)
            return "${entry.ts}\t${if (entry.ok) 1 else 0}\t${entry.convId}\t$name"
        }

        fun decode(line: String): SkillAuditEntry? {
            val parts = line.split('\t')
            if (parts.size < 4) return null
            val ts = parts[0].toLongOrNull() ?: return null
            val ok = parts[1] == "1"
            val convId = parts[2].toLongOrNull() ?: 0L
            val name = parts.subList(3, parts.size).joinToString("\t").trim()
            if (name.isBlank()) return null
            return SkillAuditEntry(ts, ok, convId, name)
        }
    }
}
