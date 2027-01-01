package com.muyun.miao.core.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * v0.5.0：内置交付功能（`deliver` 工具）的清单解析与校验（纯逻辑，可单测）。
 *
 * 目标：「交付文件内容通过 AI 交付」——AI 在任务收尾时调用内置 deliver 工具声明最终交付物
 * （文件清单 + 交付说明 + 成果形态），软件据此生成交付卡片并做形态校验（要 APP 必须含 .apk 等），
 * 而不是只在正文里罗列文件名。
 */
object DeliveryManifest {

    data class Parsed(
        val files: List<String>,
        val summary: String,
        val kind: String,
    )

    val KINDS = listOf("auto", "apk", "web", "doc", "code")

    /** 从工具参数解析交付清单：files 支持数组或换行/逗号分隔字符串。 */
    fun parse(args: JSONObject): Parsed {
        val files = LinkedHashSet<String>()
        val arr = args.optJSONArray("files")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty()) files += v
            }
        } else {
            val raw = args.optString("files").trim()
            if (raw.isNotEmpty()) {
                raw.split('\n', ',', '，', ';', '；').map { it.trim() }.filter { it.isNotEmpty() }.forEach { files += it }
            }
        }
        // 兼容模型直接传单个 path/file 参数
        if (files.isEmpty()) {
            listOf("path", "file", "file_path").map { args.optString(it).trim() }.firstOrNull { it.isNotEmpty() }?.let { files += it }
        }
        val kind = args.optString("kind").trim().lowercase().takeIf { it in KINDS } ?: "auto"
        return Parsed(files.toList(), args.optString("summary").trim(), kind)
    }

    /**
     * 校验交付清单与用户诉求是否一致，返回问题列表（空 = 通过）。
     * 形态判定复用 [TaskDeliveryPolicy]（要 APP→必须 .apk；要网页→必须 .html；要文档→必须文档文件）。
     */
    fun validate(manifest: Parsed, userText: String): List<String> {
        val issues = ArrayList<String>()
        if (manifest.files.isEmpty()) {
            issues += "files 不能为空：必须列出最终交付文件路径（用户要 APP 时填 .apk 路径）"
            return issues
        }
        val exts = manifest.files.map { it.substringAfterLast('.', "").lowercase() }
        val requireApk = manifest.kind == "apk" || TaskDeliveryPolicy.requiresApkProduct(userText)
        val requireWeb = manifest.kind == "web" || TaskDeliveryPolicy.requiresWebProduct(userText)
        val requireDoc = manifest.kind == "doc" || TaskDeliveryPolicy.requiresDocumentProduct(userText)
        if (requireApk && exts.none { it == "apk" }) {
            issues += "用户要可安装 APP：交付清单必须包含 .apk 成品（先 apk_build 或构建脚本产出 APK，再 deliver 它）；不能只交付源码/说明文件"
        } else if (requireWeb && exts.none { it == "html" || it == "htm" }) {
            issues += "用户要网页成品：交付清单必须包含完整 .html 文件"
        } else if (requireDoc && exts.none { TaskDeliveryPolicy.isDocFile(it) }) {
            issues += "用户要文档成品：交付清单必须包含完整文档文件（.md/.txt/.docx 等）"
        }
        return issues
    }

    /**
     * 把 AI 给的交付路径规整为「工作区根相对路径」候选（按优先级），供调用方按存在性挑选。
     * 兼容 `/storage/emulated/0/Mychangwu/...`、`/sdcard/Mychangwu/...`、`/root/workspace/...`、
     * `Mychangwu/...` 以及相对当前项目根/工作区根的写法。
     */
    fun candidateRels(raw: String, rootPath: String, basePath: String? = null): List<String> {
        val p = raw.trim().replace('\\', '/').trimStart('/')
        if (p.isEmpty()) return emptyList()
        val candidates = LinkedHashSet<String>()
        // 1) 宿主/容器前缀剥离
        val prefixes = listOf(
            "storage/emulated/0/Mychangwu/", "sdcard/Mychangwu/", "mnt/sdcard/Mychangwu/",
            "root/workspace/", "Mychangwu/",
            "storage/emulated/0/Mychangwu", "sdcard/Mychangwu", "root/workspace", "Mychangwu",
        )
        var stripped = p
        for (pre in prefixes) {
            if (stripped == pre) {
                stripped = ""
                break
            }
            if (stripped.startsWith(pre)) {
                stripped = stripped.substring(pre.length).trimStart('/')
                break
            }
        }
        val rootNorm = rootPath.replace('\\', '/').trimEnd('/')
        // 2) 绝对路径以工作区根路径开头 → 相对 root
        val pAbs = "/$p"
        if (pAbs.startsWith("$rootNorm/")) candidates += pAbs.removePrefix("$rootNorm/")
        // 3) 相对项目根
        if (basePath != null && stripped.isNotEmpty()) {
            val baseNorm = basePath.replace('\\', '/').trimEnd('/')
            val baseRel = when {
                baseNorm.startsWith("$rootNorm/") -> baseNorm.removePrefix("$rootNorm/")
                baseNorm == rootNorm -> ""
                else -> baseNorm.trimStart('/')
            }
            if (baseRel.isNotEmpty()) candidates += "$baseRel/$stripped" else candidates += stripped
        }
        // 4) 相对工作区根
        if (stripped.isNotEmpty()) candidates += stripped
        return candidates.toList()
    }

    /** 交付结果卡片文案（纯函数，可单测）。 */
    fun successMessage(manifest: Parsed, deliveredRel: List<String>, wroteFiles: List<String>): String = buildString {
        append("已交付 ").append(deliveredRel.size).append(" 个文件：")
        append(deliveredRel.joinToString("、"))
        if (manifest.summary.isNotBlank()) append("\n交付说明：").append(manifest.summary.take(600))
        val others = wroteFiles.filter { it !in deliveredRel }
        if (others.isNotEmpty()) append("\n（本轮还写入 ").append(others.size).append(" 个过程文件，未作为交付物展示）")
        append("\n系统已按交付清单生成交付卡片。")
    }

    /** 解析 JSON 字符串数组（工具参数可能是字符串化 JSON 数组）。 */
    fun parseStringArray(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
    }.getOrDefault(emptyList())
}
