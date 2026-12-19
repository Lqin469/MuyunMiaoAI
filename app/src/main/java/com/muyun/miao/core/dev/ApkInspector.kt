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
            ?: return "无法解析 APK（不是合法 APK 或已损坏）：${file.absolutePath}"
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

    fun axmlDump(file: File): String {
        if (!file.exists()) return "文件不存在：${file.absolutePath}"
        val bytes = runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml") ?: return@runCatching null
                zip.getInputStream(entry).use { it.readBytes() }
            }
        }.getOrNull() ?: return "未找到 AndroidManifest.xml（不是 APK 或文件损坏）"
        return runCatching { parseAxml(bytes) }.getOrElse { e ->
            "解析 AndroidManifest.xml 失败：${e.message ?: "未知错误"}；可改用 env_call name=reverse command=\"aapt2 dump xmltree <apk> --file AndroidManifest.xml\""
        }
    }

    private fun parseAxml(b: ByteArray): String {
        if (b.size < 8) return "AndroidManifest.xml 内容为空"
        val sb = StringBuilder()
        val stringPool = mutableListOf<String>()
        var resourceMap = IntArray(0)
        var indent = 0
        var lines = 0
        var off = 8
        fun nameOf(idx: Int): String = stringPool.getOrNull(idx).orEmpty()
        fun attrValue(type: Int, data: Int, rawIdx: Int, attrName: String): String {
            if (rawIdx >= 0 && rawIdx < stringPool.size) return stringPool[rawIdx]
            return when (type) {
                0x03 -> stringPool.getOrNull(data).orEmpty()
                0x01 -> "@0x%08x".format(data)
                0x02 -> "?0x%08x".format(data)
                0x04 -> java.lang.Float.intBitsToFloat(data).toString()
                0x10 -> data.toString()
                0x11 -> "0x%08x".format(data)
                0x12 -> if (data != 0) "true" else "false"
                0x05 -> "dimension(0x%08x)".format(data)
                0x06 -> "fraction(0x%08x)".format(data)
                else -> "0x%08x".format(data)
            }.let { v -> if (attrName == "value" && type == 0x03) "\"$v\"" else v }
        }
        while (off + 8 <= b.size && lines < 220) {
            val type = le16(b, off)
            val headerSize = le16(b, off + 2)
            val chunkSize = le32(b, off + 4)
            if (chunkSize <= 0 || off + chunkSize > b.size) break
            when (type) {
                0x0001 -> { // string pool
                    val chunk = off
                    val count = le32(b, chunk + 8).coerceIn(0, 200_000)
                    val flags = le32(b, chunk + 16)
                    val stringsStart = le32(b, chunk + 20)
                    val isUtf8 = (flags and 0x100) != 0
                    val offsetsBase = chunk + 28
                    stringPool.clear()
                    val base = chunk + stringsStart
                    for (i in 0 until count) {
                        val strOff = le32(b, offsetsBase + i * 4)
                        var pos = base + strOff
                        if (pos < 0 || pos >= b.size) { stringPool += ""; continue }
                        if (isUtf8) {
                            // u8 utf16len（高位置位时为两个字节）
                            if (pos + 1 < b.size && (b[pos].toInt() and 0x80) != 0) pos += 2 else pos += 1
                            val (byteLen, afterLen) = uleb128(b, pos)
                            pos = afterLen
                            val end = (pos + byteLen).coerceAtMost(b.size)
                            stringPool += String(b, pos, (end - pos).coerceAtLeast(0), Charsets.UTF_8)
                        } else {
                            val charLen = le16(b, pos)
                            pos += 2
                            val end = (pos + charLen * 2).coerceAtMost(b.size)
                            val chars = CharArray((end - pos) / 2) { i -> ((b[pos + i * 2].toInt() and 0xFF) or ((b[pos + i * 2 + 1].toInt() and 0xFF) shl 8)).toChar() }
                            stringPool += String(chars)
                        }
                    }
                }
                0x0180 -> { // resource map
                    val count = ((chunkSize - headerSize) / 4).coerceAtLeast(0)
                    val ids = IntArray(count) { i -> le32(b, off + headerSize + i * 4) }
                    resourceMap = ids
                }
                0x0102 -> { // start element
                    val ext = off + headerSize
                    val nsIdx = le32(b, ext)
                    val nameIdx = le32(b, ext + 4)
                    val attrStart = le16(b, ext + 8)
                    val attrSize = le16(b, ext + 10).coerceAtLeast(20)
                    val attrCount = le16(b, ext + 12).coerceIn(0, 400)
                    val attrBase = ext + attrStart
                    val tag = nameOf(nameIdx).ifBlank { "node" }
                    val attrs = ArrayList<String>(attrCount)
                    for (i in 0 until attrCount) {
                        val a = attrBase + i * attrSize
                        if (a + 20 > b.size) break
                        val aNs = le32(b, a)
                        val aNameIdx = le32(b, a + 4)
                        val aRaw = le32(b, a + 8)
                        val dataType = b[a + 14].toInt() and 0xFF
                        val data = le32(b, a + 15)
                        var an = nameOf(aNameIdx)
                        if (an.isBlank()) an = "attr_%08x".format(resourceMap.getOrNull(aNameIdx) ?: 0)
                        val nsName = nameOf(aNs)
                        val prefix = when {
                            nsName == ANDROID_NS || (aNs >= 0 && nsName.contains("android")) -> "android:"
                            nsName.isNotBlank() -> "ns:"
                            else -> ""
                        }
                        attrs += "$prefix$an=\"${attrValue(dataType, data, aRaw, an).replace("\"", "\\\"")}\""
                    }
                    if (lines < 220) {
                        sb.append("  ".repeat(indent)).append("<").append(tag)
                        if (attrs.isNotEmpty()) sb.append(" ").append(attrs.joinToString(" "))
                        sb.appendLine(">")
                        lines++
                    }
                    indent++
                }
                0x0103 -> { // end element
                    indent = (indent - 1).coerceAtLeast(0)
                    val ext = off + headerSize
                    val nameIdx = le32(b, ext + 4)
                    if (lines < 220) {
                        sb.append("  ".repeat(indent)).appendLine("</${nameOf(nameIdx).ifBlank { "node" }}>")
                        lines++
                    }
                }
                0x0104 -> { // CDATA text
                    val ext = off + headerSize
                    val dataIdx = le32(b, ext + 4)
                    val text = nameOf(dataIdx).trim()
                    if (text.isNotBlank() && lines < 220) {
                        sb.append("  ".repeat(indent)).appendLine(text.take(200))
                        lines++
                    }
                }
            }
            off += chunkSize
        }
        if (lines >= 220) sb.appendLine("…（输出已截断，完整 Manifest 可用 aapt2/apktool 在 reverse 环境查看）")
        return sb.toString().trim()
    }
}
