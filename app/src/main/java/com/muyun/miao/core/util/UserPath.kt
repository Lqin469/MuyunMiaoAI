package com.muyun.miao.core.util

/**
 * v0.4.0：用户/AI 传入文件路径统一规范化（纯逻辑可单测）。
 * - 统一 `/` 与 `\`、清理转义/引号、折叠重复斜杠；
 * - 识别 Mychangwu 相对路径与 /storage/emulated/0/... 绝对路径；
 * - 提供 projects/project-xxx 映射候选与私有 APK 复制命令模板。
 */
object UserPath {
    fun normalize(raw: String): String {
        var s = raw.trim().trim('"', '\'', '`', '“', '”', '‘', '’')
        if (s.startsWith("file://")) s = s.removePrefix("file://")
        // 处理转义残留（\/、\\）后再统一反斜杠
        s = s.replace("\\\\/", "/").replace("\\/", "/").replace('\\', '/')
        s = s.replace(Regex("/{2,}"), "/")
        if (s.length > 1) s = s.trimEnd('/')
        return s
    }

    fun isAbsoluteLike(raw: String): Boolean {
        val p = normalize(raw)
        return p.startsWith("/") || p.startsWith("sdcard/", true) ||
            p.startsWith("storage/", true) || p.startsWith("mnt/sdcard", true)
    }

    /** 项目根目录映射：projects/project-xxx/... ↔ project-xxx/... 互相补全候选。 */
    fun projectCandidates(raw: String): List<String> {
        val p = normalize(raw).trimStart('/')
        if (p.isBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        out += p
        if (p.startsWith("projects/", true)) {
            val rest = p.substringAfter('/')
            if (rest.isNotBlank()) out += rest
        }
        if (p.startsWith("project-", true) || p.startsWith("project_", true)) {
            out += "projects/$p"
        }
        val idx = p.indexOf("/projects/")
        if (idx >= 0) out += p.substring(idx + 1)
        return out.toList()
    }

    /** 应用私有目录 APK 无法直读时给用户的可执行复制命令（随后传 /storage/emulated/0/Mychangwu/其他/<文件名>）。 */
    fun copyToWorkspaceCommand(rawAbsPath: String): String {
        val norm = normalize(rawAbsPath)
        return "device_shell command=\"mkdir -p /storage/emulated/0/Mychangwu/其他 && cp $norm /storage/emulated/0/Mychangwu/其他/\""
    }

    fun fileName(raw: String): String = normalize(raw).substringAfterLast('/').ifBlank { "app.apk" }
}
