package com.muyun.miao.core.dev

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * APK 逆向分析（v0.1.55 原生重写，参考 Aiqyll reverse-engineering 技能的工作流与输出口径）：
 * - apk_info：包名 / 版本 / minSdk / targetSdk / 权限 / 组件 / 启动入口 / 文件指纹 / 签名证书；
 * - apk_analyze：一键深度分析（包信息 + ZIP 结构 + DEX 统计/类清单 + 签名方案）；
 * - apk_verify：v1（META-INF）与 v2/v3 APK Signing Block 检测 + 证书 SHA-256；
 * - axml_dump：直接解析二进制 AndroidManifest.xml（无需 apktool / aapt2）；
 * - dex_info / dex_strings / dex_search：原生解析 DEX 头、类描述符与字符串表。
 * 需要反编译为 Java / Smali 时再走容器：env_install env=reverse + env_call name=reverse command="jadx ..."。
 */
object ApkInspector {
    private val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val SCHEME_V2 = 0x7109871a
    private val SCHEME_V3 = 0xf05368c0.toInt()

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    private fun sha256(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        hex(md.digest())
    }.getOrDefault("")

    private fun sizeLabel(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.2f MB".format(bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    // ---------------- APK 基本信息 ----------------

    fun apkInfo(context: Context, file: File): String {
        if (!file.exists() || !file.isFile) return "文件不存在：${file.absolutePath}"
        val pm = context.packageManager
        var flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or
            PackageManager.GET_PERMISSIONS or PackageManager.GET_META_DATA
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) flags = flags or PackageManager.GET_SIGNING_CERTIFICATES
        @Suppress("DEPRECATION")
        val info = runCatching { pm.getPackageArchiveInfo(file.absolutePath, flags) }.getOrNull()
        if (info == null) {
            // v0.1.88：系统解析失败时用原生 AXML 兜底，明确告知是「文件损坏/Manifest 不符合规范」还是可修复问题
            val fallback = runCatching { parseAxmlManifestOnly(file) }.getOrNull()
            return buildString {
                appendLine("APK：${file.name}（${sizeLabel(file.length())}）")
                appendLine("SHA-256：${sha256(file)}")
                appendLine("解析失败：系统 PackageManager 无法解析该 APK（Manifest 结构不符合 Android 规范或文件损坏，安装时会提示「安装包已损坏」）。")
                if (fallback != null) {
                    appendLine()
                    appendLine("原生 AXML 兜底解析（仅供排查，不代表可安装）：")
                    append(fallback)
                } else {
                    append("原生 AXML 也未读到 manifest 元素（AndroidManifest.xml 缺失或严重损坏）。请重新用 apk_build 构建，不要手工拼二进制 Manifest。")
                }
            }
        }
        val app = info.applicationInfo
        if (app != null) {
            app.sourceDir = file.absolutePath
            app.publicSourceDir = file.absolutePath
        }
        val label = runCatching { pm.getApplicationLabel(app!!).toString() }.getOrDefault("")
        val perms = info.requestedPermissions.orEmpty().toList()
        val activities = info.activities?.map { it.name }.orEmpty()
        val services = info.services?.map { it.name }.orEmpty()
        val receivers = info.receivers?.map { it.name }.orEmpty()
        val providers = info.providers?.map { it.name }.orEmpty()
        val launch = activities.firstOrNull {
            val n = it.lowercase()
            n.contains("launcher") || n.endsWith(".mainactivity") || n.endsWith(".main") || n.contains("splash")
        } ?: activities.firstOrNull()
        val sb = StringBuilder()
        sb.appendLine("APK：${file.name}（${sizeLabel(file.length())}）")
        sb.appendLine("SHA-256：${sha256(file)}")
        sb.appendLine("应用名称：${label.ifBlank { "（未知）" }}")
        sb.appendLine("包名：${info.packageName}")
        @Suppress("DEPRECATION")
        val vc = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        sb.appendLine("版本：${info.versionName ?: "?"}（versionCode $vc）")
        if (app != null) {
            val minSdk = if (Build.VERSION.SDK_INT >= 24) app.minSdkVersion else 0
            sb.appendLine("SDK：minSdk $minSdk · targetSdk ${app.targetSdkVersion}")
        }
        sb.appendLine("权限（${perms.size} 个）：")
        if (perms.isEmpty()) sb.appendLine("  （无）") else perms.forEach { sb.appendLine("  · $it") }
        sb.appendLine("组件：Activity ${activities.size} / Service ${services.size} / Receiver ${receivers.size} / Provider ${providers.size}")
        sb.appendLine("启动入口（推测）：${launch ?: "（未找到）"}")
        sb.appendLine("Activity 列表：")
        activities.take(40).forEach { sb.appendLine("  · $it") }
        if (activities.size > 40) sb.appendLine("  … 其余 ${activities.size - 40} 个")
        if (services.isNotEmpty()) {
            sb.appendLine("Service 列表：")
            services.take(20).forEach { sb.appendLine("  · $it") }
        }
        sb.append("签名证书：")
        val certs = certFingerprints(info)
        if (certs.isEmpty()) sb.append("（未读取到签名）") else {
            sb.appendLine()
            certs.forEachIndexed { i, c -> sb.appendLine("  #${i + 1} SHA-256：$c") }
        }
        return sb.toString().trim()
    }

    private fun certFingerprints(info: android.content.pm.PackageInfo): List<String> = runCatching {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = info.signingInfo
            if (si != null && si.hasMultipleSigners()) si.apkContentsSigners else si?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }.orEmpty().filterNotNull()
        sigs.map { sig ->
            hex(MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()))
        }.distinct()
    }.getOrDefault(emptyList())

    // ---------------- 一键分析 ----------------

    fun apkAnalyze(context: Context, file: File): String {
        if (!file.exists() || !file.isFile) return "文件不存在：${file.absolutePath}"
        val sb = StringBuilder()
        sb.appendLine("===== APK 深度分析 =====")
        sb.appendLine(apkInfo(context, file))
        sb.appendLine()
        sb.appendLine("===== ZIP 结构 =====")
        val entries = runCatching { ZipFile(file).use { z -> z.entries().toList().map { it.name to it.size } } }.getOrDefault(emptyList())
        if (entries.isEmpty()) {
            sb.appendLine("无法读取 ZIP 目录（APK 可能损坏或加密）")
        } else {
            val dex = entries.filter { it.first.matches(Regex("classes\\d*\\.dex")) }
            val libs = entries.filter { it.first.startsWith("lib/") && it.first.endsWith(".so") }
            val abis = libs.map { it.first.split('/').getOrNull(1).orEmpty() }.filter { it.isNotBlank() }.distinct()
            val assets = entries.count { it.first.startsWith("assets/") }
            val res = entries.count { it.first.startsWith("res/") }
            val meta = entries.filter { it.first.startsWith("META-INF/") }.map { it.first }
            sb.appendLine("条目总数：${entries.size}")
            sb.appendLine("DEX：${dex.size} 个（${dex.joinToString("、") { "${it.first} ${sizeLabel(it.second.toLong())}" }}）")
            sb.appendLine("原生库：${libs.size} 个 · ABI：${if (abis.isEmpty()) "无（纯 Java/Kotlin）" else abis.joinToString(" / ")}")
            libs.take(24).forEach { sb.appendLine("  · ${it.first}（${sizeLabel(it.second.toLong())}）") }
            sb.appendLine("资源文件：$res 个 · assets：$assets 个")
            sb.appendLine("META-INF：${if (meta.isEmpty()) "（无）" else meta.take(12).joinToString("、")}")
        }
        sb.appendLine()
        sb.appendLine("===== DEX 统计 =====")
        val dexFiles = readDexFiles(file)
        if (dexFiles.isEmpty()) {
            sb.appendLine("未发现 classes*.dex")
        } else {
            dexFiles.forEach { (name, data) ->
                val d = parseDex(name, data)
                if (d == null) {
                    sb.appendLine("$name：解析失败")
                } else {
                    sb.appendLine("$name：${d.strings.size} 字符串 · ${d.classes.size} 类 · ${d.methodCount} 方法 · ${d.fieldCount} 字段 · ${d.protoCount} 原型")
                    d.classes.take(24).forEach { sb.appendLine("  · $it") }
                    if (d.classes.size > 24) sb.appendLine("  … 其余 ${d.classes.size - 24} 个类")
                }
            }
        }
        sb.appendLine()
        sb.appendLine("===== 签名校验 =====")
        sb.appendLine(apkVerify(context, file))
        sb.appendLine()
        sb.appendLine("提示：需要反编译 Java/Smali 时，先 env_install env=reverse，再 env_call name=reverse command=\"jadx -d /root/workspace/out <apk>\"。")
        return sb.toString().trim()
    }

    // ---------------- 签名校验 ----------------

    fun apkVerify(context: Context, file: File): String {
        if (!file.exists() || !file.isFile) return "文件不存在：${file.absolutePath}"
        val sb = StringBuilder()
        val zipEntries = runCatching { ZipFile(file).use { z -> z.entries().toList().map { it.name } } }.getOrDefault(emptyList())
        val v1Sf = zipEntries.filter { it.startsWith("META-INF/") && it.endsWith(".SF") }
        val v1Sig = zipEntries.filter {
            it.startsWith("META-INF/") && (it.endsWith(".RSA") || it.endsWith(".DSA") || it.endsWith(".EC"))
        }
        sb.appendLine("v1（JAR 签名，META-INF）：${if (v1Sf.isNotEmpty() && v1Sig.isNotEmpty()) "存在 ${v1Sig.joinToString("、")}" else "未发现"}")
        val schemes = signingBlockSchemes(file)
        sb.appendLine("v2（APK Signing Block ID 0x7109871a）：${if (schemes.contains(SCHEME_V2)) "存在" else "未发现"}")
        sb.appendLine("v3（APK Signing Block ID 0xf05368c0）：${if (schemes.contains(SCHEME_V3)) "存在" else "未发现"}")
        if (schemes.isNotEmpty()) {
            sb.appendLine("签名块 ID：${schemes.joinToString("、") { "0x%08x".format(it) }}")
        }
        val features = schemes.contains(SCHEME_V2) || schemes.contains(SCHEME_V3)
        sb.appendLine("结论：${if (features || (v1Sf.isNotEmpty() && v1Sig.isNotEmpty())) "已签名（${buildList { if (v1Sig.isNotEmpty()) add("v1"); if (schemes.contains(SCHEME_V2)) add("v2"); if (schemes.contains(SCHEME_V3)) add("v3") }.joinToString(" + ")}）" else "未检测到有效签名"}")
        val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0
        val info = runCatching { context.packageManager.getPackageArchiveInfo(file.absolutePath, signingFlags) }.getOrNull()
        val certs = info?.let { certFingerprints(it) }.orEmpty()
        if (certs.isNotEmpty()) {
            sb.append("证书 SHA-256：")
            certs.forEach { sb.appendLine(); sb.append("  $it") }
        }
        return sb.toString().trim()
    }

    /** 读取 APK Signing Block（位于 Central Directory 之前、以 "APK Sig Block 42" 结尾）中的 ID 列表。 */
    private fun signingBlockSchemes(file: File): Set<Int> = runCatching {
        val len = file.length()
        if (len < 32) return@runCatching emptySet()
        val tailSize = minOf(len, 1024L * 1024L).toInt()
        val tail = ByteArray(tailSize)
        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(len - tailSize)
            raf.readFully(tail)
        }
        val magic = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)
        val magicPos = indexOfBytes(tail, magic)
        if (magicPos < 8) return@runCatching emptySet()
        fun le64(off: Int): Long {
            var v = 0L
            for (i in 0 until 8) v = v or ((tail[off + i].toLong() and 0xFF) shl (8 * i))
            return v
        }
        val sizeFooter = le64(magicPos - 8)
        if (sizeFooter <= 24 || sizeFooter > tailSize.toLong()) return@runCatching emptySet()
        val blockStart = magicPos + 16 - 8 - sizeFooter.toInt()
        if (blockStart < 0) return@runCatching emptySet()
        val ids = mutableSetOf<Int>()
        var pos = blockStart + 8
        val pairsEnd = magicPos - 8
        while (pos + 12 <= pairsEnd) {
            val pairLen = le64(pos)
            if (pairLen < 4 || pos + 8 + pairLen > pairsEnd + 1) break
            var id = 0
            for (i in 0 until 4) id = id or ((tail[pos + 8 + i].toInt() and 0xFF) shl (8 * i))
            ids += id
            pos += 8 + pairLen.toInt()
            if (pairLen > Int.MAX_VALUE) break
        }
        ids
    }.getOrDefault(emptySet())

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    // ---------------- DEX 解析 ----------------

    private class DexData(
        val strings: List<String>,
        val classes: List<String>,
        val methodCount: Int,
        val fieldCount: Int,
        val protoCount: Int,
    )

    private fun readDexFiles(file: File): List<Pair<String, ByteArray>> = runCatching {
        ZipFile(file).use { zip ->
            val names = zip.entries().toList()
                .map { it.name }
                .filter { it.matches(Regex("classes\\d*\\.dex")) }
                .sortedWith(compareBy<String> { if (it == "classes.dex") 0 else 1 }.thenBy { it })
                .take(12)
            names.mapNotNull { name ->
                val entry = zip.getEntry(name) ?: return@mapNotNull null
                if (entry.size <= 0 || entry.size > 48L * 1024 * 1024) return@mapNotNull null
                val bytes = runCatching { zip.getInputStream(entry).use { it.readBytes() } }.getOrNull() ?: return@mapNotNull null
                name to bytes
            }
        }
    }.getOrDefault(emptyList())

    private fun le16(b: ByteArray, o: Int): Int =
        if (o < 0 || o + 2 > b.size) 0 else (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        if (o < 0 || o + 4 > b.size) 0 else (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun uleb128(b: ByteArray, start: Int): Pair<Int, Int> {
        var result = 0
        var shift = 0
        var i = start
        while (i < b.size && shift < 35) {
            val x = b[i++].toInt() and 0xFF
            result = result or ((x and 0x7F) shl shift)
            if (x and 0x80 == 0) break
            shift += 7
        }
        return result to i
    }

    /** 读取 DEX 字符串表里的 MUTF-8 字符串（支持 1/2/3 字节与代理对）。 */
    private fun readMutf8(b: ByteArray, start: Int): String {
        val sb = StringBuilder()
        var i = start
        while (i < b.size) {
            val a = b[i].toInt() and 0xFF
            if (a == 0) break
            when {
                a < 0x80 -> { sb.append(a.toChar()); i++ }
                a and 0xE0 == 0xC0 && i + 1 < b.size -> {
                    val c = b[i + 1].toInt() and 0xFF
                    sb.append((((a and 0x1F) shl 6) or (c and 0x3F)).toChar())
                    i += 2
                }
                a and 0xF0 == 0xE0 && i + 2 < b.size -> {
                    val c = b[i + 1].toInt() and 0xFF
                    val d = b[i + 2].toInt() and 0xFF
                    sb.append((((a and 0x0F) shl 12) or ((c and 0x3F) shl 6) or (d and 0x3F)).toChar())
                    i += 3
                }
                else -> { sb.append(a.toChar()); i++ }
            }
        }
        return sb.toString()
    }

    private fun parseDex(name: String, b: ByteArray): DexData? {
        if (b.size < 0x70) return null
        if (!(b[0] == 'd'.code.toByte() && b[1] == 'e'.code.toByte() && b[2] == 'x'.code.toByte() && b[3] == '\n'.code.toByte())) return null
        val stringIdsSize = le32(b, 0x38)
        val stringIdsOff = le32(b, 0x3C)
        val typeIdsSize = le32(b, 0x40)
        val typeIdsOff = le32(b, 0x44)
        val protoIdsSize = le32(b, 0x48)
        val fieldIdsSize = le32(b, 0x50)
        val methodIdsSize = le32(b, 0x58)
        val classDefsSize = le32(b, 0x60)
        val classDefsOff = le32(b, 0x64)
        val strings = ArrayList<String>(stringIdsSize.coerceAtMost(200_000))
        val count = stringIdsSize.coerceIn(0, minOf(300_000, (b.size - stringIdsOff) / 4))
        for (i in 0 until count) {
            val dataOff = le32(b, stringIdsOff + i * 4)
            if (dataOff <= 0 || dataOff >= b.size) continue
            val (_, afterLen) = uleb128(b, dataOff)
            strings += readMutf8(b, afterLen)
        }
        // type_ids：每项 4 字节 descriptor_idx
        val types = List(typeIdsSize.coerceIn(0, strings.size)) { i ->
            val idx = le32(b, typeIdsOff + i * 4)
            strings.getOrNull(idx).orEmpty()
        }
        val classes = ArrayList<String>()
        val classCount = classDefsSize.coerceIn(0, minOf(200_000, (b.size - classDefsOff) / 32))
        for (i in 0 until classCount) {
            val classIdx = le32(b, classDefsOff + i * 32)
            val desc = types.getOrNull(classIdx).orEmpty()
            if (desc.isNotBlank()) classes += desc.removePrefix("L").removeSuffix(";").replace('/', '.')
        }
        return DexData(
            strings = strings,
            classes = classes,
            methodCount = methodIdsSize.coerceAtLeast(0),
            fieldCount = fieldIdsSize.coerceAtLeast(0),
            protoCount = protoIdsSize.coerceAtLeast(0),
        )
    }

    fun dexInfo(file: File): String {
        if (!file.exists()) return "文件不存在：${file.absolutePath}"
        val dexFiles = readDexFiles(file)
        if (dexFiles.isEmpty()) return "未在 APK 中发现 classes*.dex：${file.absolutePath}"
        val sb = StringBuilder()
        dexFiles.forEach { (name, data) ->
            val d = parseDex(name, data)
            if (d == null) {
                sb.appendLine("$name：解析失败")
            } else {
                sb.appendLine("$name：${d.strings.size} 字符串 · ${d.classes.size} 类 · ${d.methodCount} 方法 · ${d.fieldCount} 字段 · ${d.protoCount} 原型")
                d.classes.take(120).forEach { sb.appendLine("  · $it") }
                if (d.classes.size > 120) sb.appendLine("  … 其余 ${d.classes.size - 120} 个类")
            }
        }
        return sb.toString().trim()
    }

    fun dexStrings(file: File, query: String = "", limit: Int = 80): String {
        if (!file.exists()) return "文件不存在：${file.absolutePath}"
        val dexFiles = readDexFiles(file)
        if (dexFiles.isEmpty()) return "未在 APK 中发现 classes*.dex"
        val q = query.trim()
        val max = limit.coerceIn(1, 400)
        val out = mutableListOf<String>()
        var total = 0
        for ((name, data) in dexFiles) {
            val d = parseDex(name, data) ?: continue
            total += d.strings.size
            for (s in d.strings) {
                if (out.size >= max) break
                if (s.isBlank() || s.length > 300) continue
                if (q.isBlank() || s.contains(q, ignoreCase = true)) out += s
            }
            if (out.size >= max) break
        }
        return buildString {
            appendLine("字符串总数：$total · 匹配显示 ${out.size} 条${if (q.isNotBlank()) "（筛选：$q）" else ""}")
            out.forEach { appendLine("  $it") }
        }.trim()
    }

    fun dexSearch(file: File, query: String, limit: Int = 60): String {
        val q = query.trim()
        if (q.isBlank()) return "dex_search 需要 query 参数"
        if (!file.exists()) return "文件不存在：${file.absolutePath}"
        val dexFiles = readDexFiles(file)
        if (dexFiles.isEmpty()) return "未在 APK 中发现 classes*.dex"
        val max = limit.coerceIn(1, 300)
        val hits = mutableListOf<String>()
        for ((name, data) in dexFiles) {
            val d = parseDex(name, data) ?: continue
            if (hits.size >= max) break
            d.classes.filter { it.contains(q, ignoreCase = true) }.forEach {
                if (hits.size < max) hits += "[类] $it（$name）"
            }
            d.strings.filter { it.contains(q, ignoreCase = true) && it.length <= 240 }.forEach {
                if (hits.size < max) hits += "[字符串] $it"
            }
        }
        return buildString {
            appendLine("搜索「$q」命中 ${if (hits.size >= max) "≥$max" else hits.size.toString()} 条：")
            if (hits.isEmpty()) append("  （无匹配）") else hits.forEach { appendLine("  $it") }
        }.trim()
    }

    // ---------------- 二进制 AndroidManifest.xml 解析（AXML） ----------------

    /**
     * v0.1.88：常见 android:* 属性资源 ID → 属性名。
     * aapt2 生成的二进制 Manifest 会把属性名字符串置空、仅保留 resource map 里的资源 ID，
     * 之前直接输出 attr_0x01010001；同时修正了属性 typedValue 的偏移（dataType@+15 / data@+16，
     * 原实现误读 res0@+14 与 +15，导致所有属性值错位）。
     */
    private val ANDROID_ATTR_NAMES: Map<Int, String> = mapOf(
        0x01010000 to "theme", 0x01010001 to "label", 0x01010002 to "icon", 0x01010003 to "name",
        0x01010006 to "permission", 0x01010009 to "protectionLevel", 0x0101000e to "enabled",
        0x0101000f to "debuggable", 0x01010010 to "exported", 0x01010011 to "process",
        0x01010012 to "taskAffinity", 0x01010013 to "multiprocess", 0x01010014 to "finishOnTaskLaunch",
        0x01010015 to "clearTaskOnLaunch", 0x01010016 to "stateNotNeeded", 0x01010017 to "excludeFromRecents",
        0x01010018 to "authorities", 0x0101001b to "grantUriPermissions", 0x0101001c to "priority",
        0x0101001d to "launchMode", 0x0101001e to "screenOrientation", 0x0101001f to "configChanges",
        0x01010024 to "value", 0x01010025 to "resource", 0x01010026 to "mimeType", 0x01010027 to "scheme",
        0x01010028 to "host", 0x0101002a to "path", 0x0101002b to "pathPrefix", 0x0101002c to "pathPattern",
        0x01010202 to "targetActivity", 0x01010203 to "alwaysRetainTaskState", 0x01010204 to "allowTaskReparenting",
        0x0101020c to "minSdkVersion", 0x0101021b to "versionCode", 0x0101021c to "versionName",
        0x0101022b to "windowSoftInputMode", 0x0101022d to "noHistory", 0x0101026c to "anyDensity",
        0x01010270 to "targetSdkVersion", 0x01010271 to "maxSdkVersion", 0x01010280 to "allowBackup",
        0x0101028d to "resizeable", 0x0101028e to "required", 0x010102b7 to "installLocation",
        0x010102c0 to "immersive", 0x010102ca to "screenSize", 0x010102d3 to "hardwareAccelerated",
        0x01010364 to "requiresSmallestWidthDp", 0x0101036a to "stopWithTask", 0x01010398 to "uiOptions",
        0x010103a7 to "parentActivityName", 0x010103af to "supportsRtl", 0x01010445 to "documentLaunchMode",
        0x010104ea to "extractNativeLibs", 0x010104eb to "fullBackupContent", 0x010104ec to "usesCleartextTraffic",
        0x010104ee to "autoVerify", 0x010104f6 to "resizeableActivity", 0x010104f7 to "supportsPictureInPicture",
        0x01010505 to "directBootAware", 0x01010527 to "networkSecurityConfig", 0x0101052c to "roundIcon",
        0x01010560 to "maxAspectRatio", 0x01010572 to "compileSdkVersion", 0x01010573 to "compileSdkVersionCodename",
        0x0101057a to "appComponentFactory", 0x01010599 to "foregroundServiceType",
        0x01010603 to "requestLegacyExternalStorage", 0x0101063e to "dataExtractionRules",
        0x01010644 to "usesPermissionFlags", 0x0101066c to "enableOnBackInvokedCallback",
    )

    private data class AxmlAttr(
        val name: String,
        val value: String,
    )

    private data class AxmlNode(
        val tag: String,
        val attrs: List<AxmlAttr>,
        val depth: Int,
        val text: String = "",
    ) {
        fun attr(name: String): String? = attrs.firstOrNull { it.name == name || it.name == "android:$name" }?.value
    }

    private data class AxmlParseResult(
        val nodes: List<AxmlNode>,
        val tree: String,
        val warnings: List<String>,
    )

    fun axmlDump(file: File): String {
        if (!file.exists()) return "文件不存在：${file.absolutePath}"
        val bytes = runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml") ?: return@runCatching null
                zip.getInputStream(entry).use { it.readBytes() }
            }
        }.getOrNull() ?: return "未找到 AndroidManifest.xml（不是 APK 或文件损坏）"
        return runCatching {
            val parsed = parseAxmlBytes(bytes)
            buildString {
                if (parsed.tree.isBlank()) appendLine("（未解析到任何元素节点）") else appendLine(parsed.tree)
                if (parsed.warnings.isNotEmpty()) {
                    appendLine()
                    appendLine("AXML 结构诊断（${parsed.warnings.size} 条）：")
                    parsed.warnings.take(8).forEach { appendLine("  · $it") }
                }
            }.trim()
        }.getOrElse { e ->
            "解析 AndroidManifest.xml 失败：${e.message ?: "未知错误"}；可改用 env_call name=reverse command=\"aapt2 dump xmltree <apk> --file AndroidManifest.xml\""
        }
    }

    /**
     * 基于原生 AXML 解析的清单摘要（PackageManager.getPackageArchiveInfo 失败时的兜底）。
     * 只依赖 ZIP + 字节解析，不调用系统安装器，用于告诉用户/模型 APK 里到底写了什么、哪里不合规。
     */
    private fun manifestFallbackSummary(file: File, bytes: ByteArray? = null): String? {
        val data = bytes ?: runCatching {
            ZipFile(file).use { zip ->
                zip.getEntry("AndroidManifest.xml")?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
            }
        }.getOrNull() ?: return null
        val parsed = runCatching { parseAxmlBytes(data) }.getOrNull() ?: return null
        if (parsed.nodes.isEmpty()) return null
        val manifest = parsed.nodes.firstOrNull { it.tag == "manifest" } ?: return null
        val usesSdk = parsed.nodes.firstOrNull { it.tag == "uses-sdk" }
        val app = parsed.nodes.firstOrNull { it.tag == "application" }
        val perms = parsed.nodes.filter { it.tag == "uses-permission" }.mapNotNull { it.attr("name") }.distinct()
        val acts = parsed.nodes.filter { it.tag == "activity" }.mapNotNull { it.attr("name") }
        return buildString {
            val pkg = manifest.attr("package").orEmpty().ifBlank { "（未声明 package）" }
            appendLine("包名：$pkg")
            appendLine("版本：${manifest.attr("versionName") ?: "?"}（versionCode ${manifest.attr("versionCode") ?: "?"}）")
            val minS = usesSdk?.attr("minSdkVersion") ?: manifest.attr("minSdkVersion") ?: "?"
            val tgtS = usesSdk?.attr("targetSdkVersion") ?: manifest.attr("targetSdkVersion") ?: "?"
            appendLine("SDK：minSdk $minS · targetSdk $tgtS")
            appendLine("应用名称：${app?.attr("label") ?: "（未知）"}")
            appendLine("权限（${perms.size} 个）：${if (perms.isEmpty()) "（无）" else perms.joinToString("、")}")
            appendLine("Activity（${acts.size} 个）：${if (acts.isEmpty()) "（无）" else acts.joinToString("、")}")
            if (parsed.warnings.isNotEmpty()) {
                appendLine("AXML 结构诊断：")
                parsed.warnings.take(8).forEach { appendLine("  · $it") }
            }
        }.trim()
    }

    /** 供 apkInfo 使用：系统解析失败时的兜底描述（含 AXML 结构诊断）。 */
    private fun parseAxmlManifestOnly(file: File): String? {
        val bytes = runCatching {
            ZipFile(file).use { zip ->
                zip.getEntry("AndroidManifest.xml")?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
            }
        }.getOrNull() ?: return null
        return manifestFallbackSummary(file, bytes)
    }

    private fun parseAxmlBytes(b: ByteArray): AxmlParseResult {
        val warnings = mutableListOf<String>()
        val nodes = ArrayList<AxmlNode>()
        val sb = StringBuilder()
        if (b.size < 8) return AxmlParseResult(emptyList(), "", listOf("文件过短（${b.size} 字节），不是二进制 AXML"))
        val rootType = le16(b, 0)
        val rootHeader = le16(b, 2)
        val rootSize = le32(b, 4)
        if (rootType != 0x0003) warnings += "根块类型 0x%04x 不是 XML(0x0003)".format(rootType)
        val limit = if (rootSize in 8..b.size) rootSize else b.size
        if (rootSize > b.size || rootSize < 8) warnings += "根块声明长度 $rootSize 与文件长度 ${b.size} 不一致"
        val stringPool = ArrayList<String>()
        var resourceMap = IntArray(0)
        var indent = 0
        var lines = 0
        val maxLines = 240
        var off = if (rootHeader in 8..b.size) rootHeader else 8

        fun strAt(idx: Int): String = if (idx in stringPool.indices) stringPool[idx] else ""

        fun readLen8(pos0: Int, end: Int): Pair<Int, Int> {
            if (pos0 >= end) return 0 to pos0
            val a = b[pos0].toInt() and 0xFF
            return if ((a and 0x80) != 0) {
                val c = if (pos0 + 1 < end) b[pos0 + 1].toInt() and 0xFF else 0
                (((a and 0x7F) shl 8) or c) to (pos0 + 2).coerceAtMost(end)
            } else {
                a to (pos0 + 1)
            }
        }

        fun formatValue(type: Int, data: Int, rawIdx: Int): String {
            val rawStr = strAt(rawIdx)
            return when (type) {
                0x03 -> strAt(data).ifBlank { rawStr }
                0x01 -> if (rawStr.isNotBlank()) rawStr else if (data == 0) "@null" else "@0x%08x".format(data)
                0x02 -> if (rawStr.isNotBlank()) rawStr else "?0x%08x".format(data)
                0x04 -> java.lang.Float.intBitsToFloat(data).toString()
                0x10 -> data.toString()
                0x11 -> "0x%08x".format(data)
                0x12 -> if (data != 0) "true" else "false"
                0x1c -> "#%08x".format(data)
                0x05 -> "dimension(0x%08x)".format(data)
                0x06 -> "fraction(0x%08x)".format(data)
                else -> if (rawStr.isNotBlank()) rawStr else "0x%08x".format(data)
            }
        }

        while (off + 8 <= limit && lines < maxLines) {
            val type = le16(b, off)
            val headerSize = le16(b, off + 2)
            val chunkSize = le32(b, off + 4)
            if (chunkSize < 8 || headerSize < 8 || off + chunkSize > limit) {
                warnings += "块 0x%04x@%d 尺寸异常（header=%d size=%d），停止解析".format(type, off, headerSize, chunkSize)
                break
            }
            val chunkEnd = off + chunkSize
            when (type) {
                0x0001 -> { // string pool
                    val count = le32(b, off + 8).coerceIn(0, 200_000)
                    val flags = le32(b, off + 16)
                    val stringsStart = le32(b, off + 20)
                    val isUtf8 = (flags and 0x100) != 0
                    val offsetsBase = off + headerSize
                    val strBase = off + stringsStart
                    stringPool.clear()
                    if (offsetsBase + count * 4 > chunkEnd) {
                        warnings += "字符串池偏移表越界（count=$count, header=$headerSize）"
                    }
                    for (i in 0 until count) {
                        if (offsetsBase + i * 4 + 4 > chunkEnd) { stringPool += ""; continue }
                        val strOff = le32(b, offsetsBase + i * 4)
                        var pos = strBase + strOff
                        if (pos < off || pos >= chunkEnd) { stringPool += ""; continue }
                        if (isUtf8) {
                            // UTF-8 池：先 UTF-16 字符数（1/2 字节），再字节数（1/2 字节，高位为 1 表示两字节大端）
                            val (_, p1) = readLen8(pos, chunkEnd)
                            val (byteLen, p2) = readLen8(p1, chunkEnd)
                            val start = p2.coerceAtMost(chunkEnd)
                            val end = (start + byteLen).coerceAtMost(chunkEnd)
                            stringPool += if (end > start) String(b, start, end - start, Charsets.UTF_8) else ""
                        } else {
                            val len0 = le16(b, pos)
                            var charLen = len0
                            pos += 2
                            if (len0 and 0x8000 != 0) {
                                val lo = if (pos + 2 <= chunkEnd) le16(b, pos) else 0
                                charLen = ((len0 and 0x7FFF) shl 16) or lo
                                pos += 2
                            }
                            val byteLen = (charLen.coerceAtLeast(0) * 2).coerceAtMost((chunkEnd - pos).coerceAtLeast(0))
                            val chars = CharArray(byteLen / 2) { i ->
                                ((b[pos + i * 2].toInt() and 0xFF) or ((b[pos + i * 2 + 1].toInt() and 0xFF) shl 8)).toChar()
                            }
                            stringPool += String(chars)
                        }
                    }
                }
                0x0180 -> { // resource map
                    val count = ((chunkSize - headerSize) / 4).coerceAtLeast(0)
                    resourceMap = IntArray(count) { i -> le32(b, off + headerSize + i * 4) }
                }
                0x0102 -> { // start element
                    val ext = off + headerSize
                    if (ext + 20 > chunkEnd) {
                        warnings += "起始元素块过短（@$off）"
                    } else {
                        val nsIdx = le32(b, ext)
                        val nameIdx = le32(b, ext + 4)
                        val attrStart = le16(b, ext + 8)
                        val attrSize = le16(b, ext + 10).coerceAtLeast(20)
                        val attrCount = le16(b, ext + 12).coerceIn(0, 400)
                        val attrBase = ext + attrStart
                        val tag = strAt(nameIdx).ifBlank { "node" }
                        val attrs = ArrayList<AxmlAttr>(attrCount)
                        val seen = HashSet<String>()
                        for (i in 0 until attrCount) {
                            val a = attrBase + i * attrSize
                            if (a + 20 > chunkEnd) {
                                warnings += "属性表越界：tag=$tag index=$i/$attrCount"
                                break
                            }
                            val aNs = le32(b, a)
                            val aNameIdx = le32(b, a + 4)
                            val aRaw = le32(b, a + 8)
                            // ResXMLTree_attribute: ns@0 name@4 rawValue@8 typedValue.size@12 res0@14 dataType@15 data@16
                            val dataType = b[a + 15].toInt() and 0xFF
                            val data = le32(b, a + 16)
                            val resId = resourceMap.getOrNull(aNameIdx) ?: 0
                            val rawName = strAt(aNameIdx)
                            val attrName = rawName.ifBlank {
                                ANDROID_ATTR_NAMES[resId] ?: "attr_%08x".format(resId)
                            }
                            val nsName = strAt(aNs)
                            val isAndroid = nsName == ANDROID_NS || nsName.contains("android") ||
                                (resId ushr 16) == 0x0101
                            val key = when {
                                isAndroid -> "android:$attrName"
                                nsName.isNotBlank() -> "ns:$attrName"
                                else -> attrName
                            }
                            if (!seen.add(key)) continue
                            attrs += AxmlAttr(key, formatValue(dataType, data, aRaw))
                        }
                        nodes += AxmlNode(tag, attrs, indent)
                        if (lines < maxLines) {
                            sb.append("  ".repeat(indent)).append("<").append(tag)
                            if (attrs.isNotEmpty()) {
                                sb.append(" ").append(attrs.joinToString(" ") { a ->
                                    val v = a.value.replace("\"", "\\\"")
                                    "${a.name}=\"$v\""
                                })
                            }
                            sb.appendLine(">")
                            lines++
                        }
                        indent++
                    }
                }
                0x0103 -> { // end element
                    indent = (indent - 1).coerceAtLeast(0)
                    val ext = off + headerSize
                    val nameIdx = if (ext + 8 <= chunkEnd) le32(b, ext + 4) else -1
                    if (lines < maxLines) {
                        sb.append("  ".repeat(indent)).appendLine("</${strAt(nameIdx).ifBlank { "node" }}>")
                        lines++
                    }
                }
                0x0104 -> { // CDATA text：data 是字符串池索引（ResXMLTree_cdataExt.data@ext+0）
                    val ext = off + headerSize
                    val dataIdx = if (ext + 4 <= chunkEnd) le32(b, ext) else -1
                    val text = strAt(dataIdx).trim()
                    if (text.isNotBlank()) {
                        nodes += AxmlNode("#text", emptyList(), indent, text)
                        if (lines < maxLines) {
                            sb.append("  ".repeat(indent)).appendLine(text.take(200))
                            lines++
                        }
                    }
                }
            }
            off += chunkSize
        }
        if (lines >= maxLines) sb.appendLine("…（输出已截断，完整 Manifest 可用 aapt2/apktool 在 reverse 环境查看）")
        if (nodes.isEmpty() && warnings.isEmpty()) warnings += "没有找到任何元素节点（AXML 可能不是标准二进制 XML）"
        return AxmlParseResult(nodes, sb.toString().trimEnd(), warnings)
    }
}
