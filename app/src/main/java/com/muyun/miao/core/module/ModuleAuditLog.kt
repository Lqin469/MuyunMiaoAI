package com.muyun.miao.core.module

import org.json.JSONObject
import java.io.File

/**
 * 契约 #14b：结构化模块审计 JSONL（512KB×2 轮转）+ 命令脱敏。
 * 对应设计文档 §3.1 / §4.4 / §7.5 / §8.3 / §15.2 #14。
 * 轮转策略与现有 FileLogger.kt:20-24,65-94 保持一致。
 */

interface ModuleAuditLog {
    fun append(entry: ModuleAuditEntry)
    fun readLast(limit: Int): List<ModuleAuditEntry>
}

class FileModuleAuditLog(
    private val logFile: File,
    private val maxBytes: Long = 512L * 1024L,
    private val maxBackups: Int = 2,
) : ModuleAuditLog {
    private val guard = Any()

    init {
        logFile.parentFile?.mkdirs()
    }

    override fun append(entry: ModuleAuditEntry) {
        synchronized(guard) {
            val json = JSONObject()
                .put("ts", entry.ts)
                .put("callId", entry.callId)
                .put("convId", entry.convId)
                .put("pkg", entry.pkg)
                .put("fullName", entry.fullName)
                .put("risk", entry.risk.name)
                .put("verdict", entry.verdict.name)
                .put("durationMs", entry.durationMs)
                .put("exitCode", entry.exitCode)
                .put("outputChars", entry.outputChars)
                .put("timeout", entry.timeout)
                .put("sha256OfArgs", entry.sha256OfArgs)
            val line = ModuleManifestParser.canonicalJson(json) + "\n"
            if (logFile.exists() && logFile.length() + line.toByteArray(Charsets.UTF_8).size > maxBytes) {
                rotate()
            }
            logFile.appendText(line, Charsets.UTF_8)
        }
    }

    override fun readLast(limit: Int): List<ModuleAuditEntry> {
        if (limit <= 0 || !logFile.isFile) return emptyList()
        synchronized(guard) {
            val files = listOf(logFile) + (1..maxBackups).map { File(logFile.path + ".$it") }
            val lines = mutableListOf<String>()
            for (f in files) {
                if (f.isFile) lines.addAll(f.readLines(Charsets.UTF_8))
            }
            return lines.takeLast(limit).mapNotNull { line ->
                runCatching {
                    val j = JSONObject(line)
                    ModuleAuditEntry(
                        ts = j.optLong("ts"),
                        callId = j.optString("callId"),
                        convId = j.optLong("convId"),
                        pkg = j.optString("pkg"),
                        fullName = j.optString("fullName"),
                        risk = ToolRisk.valueOf(j.optString("risk")),
                        verdict = PolicyVerdict.valueOf(j.optString("verdict")),
                        durationMs = j.optLong("durationMs"),
                        exitCode = j.optInt("exitCode"),
                        outputChars = j.optInt("outputChars"),
                        timeout = j.optBoolean("timeout"),
                        sha256OfArgs = j.optString("sha256OfArgs"),
                    )
                }.getOrNull()
            }
        }
    }

    private fun rotate() {
        for (i in maxBackups downTo 1) {
            val src = if (i == 1) logFile else File(logFile.path + "." + (i - 1))
            val dst = File(logFile.path + ".$i")
            if (src.exists()) {
                dst.delete()
                src.renameTo(dst)
            }
        }
    }
}

/** 命令脱敏：参照 13-Qyaill CommandEngine.sanitizeCommandForLog 的思想，纯 Kotlin 实现。 */
object AuditSanitizer {
    private val SECRET_ASSIGN = Regex("""(?i)(?<=^|[;&|\s])([A-Z0-9_]*(?:KEY|TOKEN|SECRET|PASSWORD)[A-Z0-9_]*)=[^\s;&|]+""")
    private val BEARER = Regex("""(?i)Bearer\s+[A-Za-z0-9._\-]+""")
    private val HOME_PATH = Regex("""/Users/[A-Za-z0-9_.\-]+|/home/[A-Za-z0-9_.\-]+""")

    fun sanitize(raw: String, maxChars: Int = 400): String {
        var s = SECRET_ASSIGN.replace(raw, "\$1=***")
        s = BEARER.replace(s, "Bearer ***")
        s = HOME_PATH.replace(s, "/<HOME>")
        return s.replace(Regex("\\s+"), " ").trim().take(maxChars)
    }

    fun sha256OfArgs(args: JSONObject): String =
        ModulePackageVerifier.sha256Hex(
            ModuleManifestParser.canonicalJson(JSONObject(args.toString())).toByteArray(Charsets.UTF_8),
        )
}
