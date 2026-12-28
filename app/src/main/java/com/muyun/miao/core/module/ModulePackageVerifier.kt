package com.muyun.miao.core.module

import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * 契约 #3：ZIP 安全解压 + SHA256SUMS + SHA256withRSA 验签 + 静态预检。
 * 对应设计文档 §7.1 / §7.2 / §7.7 / §15.2 #3。
 *
 * 宿主集成点（Android）：
 * - 公钥来源由宿主注入（应用内置官方公钥 + 用户显式导入并经确认的开发者公钥，Android KeyStore/SecretBox）。
 * - stagingRoot 由 ModuleStore.stagingRoot(opId) 提供，位于 context.filesDir/modules/.staging/<opId>。
 * - 失败清理用 NOFOLLOW_LINKS 等价实现（见 ModuleRepository.deleteManagedDirectory）。
 */

object VerifyCodes {
    const val ZIP_EXTENSION_INVALID = "ZIP_EXTENSION_INVALID"
    const val ZIP_TOO_LARGE = "ZIP_TOO_LARGE"
    const val ZIP_ENTRY_LIMIT = "ZIP_ENTRY_LIMIT"
    const val ZIP_ENTRY_TOO_LARGE = "ZIP_ENTRY_TOO_LARGE"
    const val ZIP_SLIP = "ZIP_SLIP"
    const val ZIP_SYMLINK = "ZIP_SYMLINK"
    const val ZIP_DUPLICATE_ENTRY = "ZIP_DUPLICATE_ENTRY"
    const val ZIP_CORRUPT = "ZIP_CORRUPT"
    const val MISSING_MANIFEST = "MISSING_MANIFEST"
    const val MISSING_SHA256SUMS = "MISSING_SHA256SUMS"
    const val MISSING_LICENSE = "MISSING_LICENSE"
    const val LICENSE_TOO_LARGE = "LICENSE_TOO_LARGE"
    const val SHA256SUMS_FORMAT = "SHA256SUMS_FORMAT"
    const val SHA256SUMS_INCOMPLETE = "SHA256SUMS_INCOMPLETE"
    const val HASH_MISMATCH = "HASH_MISMATCH"
    const val MANIFEST_CHECKSUM_MISMATCH = "MANIFEST_CHECKSUM_MISMATCH"
    const val SIGNATURE_KEY_UNKNOWN = "SIGNATURE_KEY_UNKNOWN"
    const val SIGNATURE_INVALID = "SIGNATURE_INVALID"
    const val SIGNATURE_REQUIRED = "SIGNATURE_REQUIRED"
    const val STATIC_PRECHECK_FAILED = "STATIC_PRECHECK_FAILED"
    const val DIRECTORY_TRAVERSAL = "DIRECTORY_TRAVERSAL"
}

/** 静态预检规则表（纵深第一层，明确声明可被绕过，非完备安全边界）。 */
object StaticPrecheckRules {
    data class Rule(val code: String, val regex: Regex, val description: String)

    val RULES: List<Rule> = listOf(
        Rule("STATIC_SU", Regex("""(?<![A-Za-z0-9_])su\s+"""), "禁止调用 su"),
        Rule("STATIC_AM", Regex("""(?<![A-Za-z0-9_])am\s+"""), "禁止调用 am"),
        Rule("STATIC_PM", Regex("""(?<![A-Za-z0-9_])pm\s+"""), "禁止调用 pm"),
        Rule("STATIC_SETTINGS_PUT", Regex("""settings\s+put\b"""), "禁止修改系统设置"),
        Rule("STATIC_CURL_PIPE_SH", Regex("""(?i)(curl|wget)[^\n|]*\|\s*(sh|bash|zsh)\b"""), "禁止下载即执行"),
        Rule("STATIC_APP_PRIVATE", Regex("""/data/data/com\.muyun\.miao"""), "禁止访问宿主私有目录"),
        Rule("STATIC_SECRET_ENV", Regex("""\b(SECRET_BOX|API_KEY|OPENAI_API_KEY|MOD_ARGS_SECRET)\b"""), "禁止引用宿主凭据"),
    )

    fun scan(text: String): List<String> =
        RULES.filter { it.regex.containsMatchIn(text) }.map { "${VerifyCodes.STATIC_PRECHECK_FAILED}:${it.code}:${it.description}" }
}

/**
 * 包校验器：安装前与启用前共用同一套确定性读路径，不信任模块自述。
 * @param trustedPublicKeys keyId -> 应用信任的 RSA 公钥（D1 裁决后决定是否开放 THIRD_PARTY）
 */
class ModulePackageVerifier(
    private val trustedPublicKeys: Map<String, PublicKey> = emptyMap(),
    private val requireSignatureForThirdParty: Boolean = true,
) {
    companion object {
        const val MAX_ZIP_BYTES = 8L * 1024 * 1024
        const val MAX_UNCOMPRESSED_BYTES = 24L * 1024 * 1024
        const val MAX_ENTRIES = 128
        const val MAX_SINGLE_ENTRY_BYTES = 2L * 1024 * 1024
        const val MAX_LICENSE_BYTES = 64L * 1024

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(file: File): String = sha256Hex(file.readBytes())

        /**
         * 解析 SHA256SUMS：每行 "<64位小写十六进制>  <包内相对路径>"。
         * 不含自身与 signature.sig。
         */
        fun parseSums(raw: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for (line in raw.replace(Regex("\\r\\n"), "\n").split('\n')) {
                if (line.isBlank()) continue
                if (!Regex("^([0-9a-f]{64})  (.+)$").matches(line)) continue
                val parts = line.split("  ", limit = 2)
                val path = parts[1]
                if (ModuleManifestParser.isSafeRelativePath(path) && path != "SHA256SUMS" && path != "signature.sig") {
                    out[path] = parts[0]
                }
            }
            return out
        }

        fun renderSums(files: Map<String, ByteArray>): String =
            files.entries
                .filter { it.key != "SHA256SUMS" && it.key != "signature.sig" }
                .sortedBy { it.key }
                .joinToString("\n") { "${sha256Hex(it.value)}  ${it.key}" } + "\n"
    }

    interface Contract {
        fun verifyZip(bytes: ByteArray): Result<VerifiedPackage>
        fun verifyDirectory(dir: File, manifest: ModuleManifest): Result<VerifyReport>
        fun verifySignature(manifestBytes: ByteArray, sumsBytes: ByteArray, sig: ModuleSignature): Result<Unit>
    }

    fun verifyZip(bytes: ByteArray, stagingRoot: File): Result<VerifiedPackage> {
        val errors = mutableListOf<String>()
        if (bytes.size > MAX_ZIP_BYTES) {
            return Result.failure(VerifyException(VerifyCodes.ZIP_TOO_LARGE, "zip 超过 ${MAX_ZIP_BYTES} 字节"))
        }
        val root = stagingRoot.canonicalFile
        if (root.exists() && !root.isDirectory) {
            return Result.failure(VerifyException(VerifyCodes.DIRECTORY_TRAVERSAL, "stagingRoot 不是目录"))
        }
        if (!root.exists() && !root.mkdirs()) {
            return Result.failure(VerifyException(VerifyCodes.DIRECTORY_TRAVERSAL, "无法创建 stagingRoot"))
        }
        val seen = mutableSetOf<String>()
        var totalUncompressed = 0L
        val written = mutableListOf<File>()

        try {
            ZipInputStream(bytes.inputStream()).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val e = entry!!
                    if (seen.size >= MAX_ENTRIES) {
                        errors.add("${VerifyCodes.ZIP_ENTRY_LIMIT}:超过 $MAX_ENTRIES 个条目")
                        break
                    }
                    val name = e.name.replace('\\', '/')
                    if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                        errors.add("${VerifyCodes.ZIP_SLIP}:$name")
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    // ZIP Unix 外部属性高 16 位的文件类型 0xA000 = 符号链接（不同 JDK 实现通过反射读取，读不到时按 0 处理）
                    val unixMode = runCatching {
                        val raw = e.javaClass.getMethod("getExternalAttributes").invoke(e) as? Long ?: 0L
                        ((raw ushr 16) and 0xF000L)
                    }.getOrDefault(0L)
                    if (unixMode == 0xA000L) {
                        errors.add("${VerifyCodes.ZIP_SYMLINK}:$name")
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    val target = File(root, name).canonicalFile
                    if (!target.path.startsWith(root.path + File.separator)) {
                        errors.add("${VerifyCodes.ZIP_SLIP}:$name 逃逸 stagingRoot")
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    if (!seen.add(name)) {
                        errors.add("${VerifyCodes.ZIP_DUPLICATE_ENTRY}:$name")
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    val buf = ByteArrayOutputStream()
                    val tmp = ByteArray(8192)
                    var n = zis.read(tmp)
                    while (n > 0) {
                        totalUncompressed += n
                        if (totalUncompressed > MAX_UNCOMPRESSED_BYTES ||
                            buf.size().toLong() > MAX_SINGLE_ENTRY_BYTES
                        ) {
                            errors.add("${VerifyCodes.ZIP_TOO_LARGE}:解压总量或单文件超限")
                            break
                        }
                        buf.write(tmp, 0, n)
                        n = zis.read(tmp)
                    }
                    zis.closeEntry()
                    if (errors.isNotEmpty()) break
                    if (e.isDirectory) {
                        if (!target.mkdirs()) errors.add("${VerifyCodes.ZIP_CORRUPT}:无法创建目录 $name")
                    } else {
                        target.parentFile?.mkdirs()
                        target.writeBytes(buf.toByteArray())
                        written.add(target)
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            errors.add("${VerifyCodes.ZIP_CORRUPT}:${e.message ?: "读取 zip 失败"}")
        }

        if (errors.isNotEmpty()) {
            written.forEach { runCatching { it.delete() } }
            return Result.failure(VerifyException.from(errors))
        }
        return verifyStagedDirectory(root)
    }

    /** 对已解压到 staging 的目录执行完整校验；安装前与启用前共用。 */
    fun verifyStagedDirectory(dir: File): Result<VerifiedPackage> {
        val manifestFile = File(dir, "manifest.json")
        val sumsFile = File(dir, "SHA256SUMS")
        val licenseFile = File(dir, "LICENSE")
        if (!manifestFile.isFile) {
            return Result.failure(VerifyException(VerifyCodes.MISSING_MANIFEST, "缺少 manifest.json"))
        }
        if (!sumsFile.isFile) {
            return Result.failure(VerifyException(VerifyCodes.MISSING_SHA256SUMS, "缺少 SHA256SUMS"))
        }
        if (!licenseFile.isFile) {
            return Result.failure(VerifyException(VerifyCodes.MISSING_LICENSE, "缺少 LICENSE"))
        }
        if (licenseFile.length() > MAX_LICENSE_BYTES) {
            return Result.failure(VerifyException(VerifyCodes.LICENSE_TOO_LARGE, "LICENSE 超过 64KB"))
        }
        val manifestBytes = manifestFile.readBytes()
        val manifest = ModuleManifestParser().parse(manifestBytes.toString(Charsets.UTF_8))
            .getOrElse { return Result.failure(it) }
        val report = verifyDirectory(dir, manifest).getOrElse { return Result.failure(it) }
        if (!report.ok) return Result.failure(VerifyException.from(report.errors))
        return Result.success(VerifiedPackage(dir, manifest, report.manifestSha256))
    }

    fun verifyDirectory(dir: File, manifest: ModuleManifest): Result<VerifyReport> {
        val errors = mutableListOf<String>()
        val root = dir.canonicalFile
        val manifestFile = File(root, "manifest.json")
        val sumsFile = File(root, "SHA256SUMS")
        val licenseFile = File(root, "LICENSE")
        if (!manifestFile.isFile) errors.add("${VerifyCodes.MISSING_MANIFEST}")
        if (!sumsFile.isFile) errors.add("${VerifyCodes.MISSING_SHA256SUMS}")
        if (!licenseFile.isFile) errors.add("${VerifyCodes.MISSING_LICENSE}")
        else if (licenseFile.length() > MAX_LICENSE_BYTES) errors.add("${VerifyCodes.LICENSE_TOO_LARGE}")
        if (errors.isNotEmpty()) {
            return Result.success(VerifyReport(false, errors, ""))
        }
        val manifestBytes = manifestFile.readBytes()
        val manifestSha = sha256Hex(manifestBytes)
        val sumsBytes = sumsFile.readBytes()
        val sumsText = sumsBytes.toString(Charsets.UTF_8)
        val sums = parseSums(sumsText)

        // 收集包内全部普通文件（相对路径，跳过自身/SHA256SUMS/signature.sig）
        val actual = mutableMapOf<String, String>()
        listFilesSafe(root, root, actual, errors)
        val expectedNames = sums.keys.toSet()
        if (actual.keys != expectedNames) {
            errors.add("${VerifyCodes.SHA256SUMS_INCOMPLETE}:SHA256SUMS 与实际文件集合不一致")
        }
        for ((path, expected) in sums) {
            val real = actual[path]
            if (real == null) errors.add("${VerifyCodes.HASH_MISMATCH}:缺少 $path")
            else if (real != expected) errors.add("${VerifyCodes.HASH_MISMATCH}:$path")
        }
        // manifest.checksums 覆盖除 manifest.json / SHA256SUMS / signature.sig 外的全部文件
        val manifestCovered = manifest.checksums.keys.toSet()
        val expectedCovered = actual.keys.filter { it != "manifest.json" }.toSet()
        if (manifestCovered != expectedCovered) {
            errors.add("${VerifyCodes.MANIFEST_CHECKSUM_MISMATCH}:checksums 覆盖集合不完整")
        }
        for ((path, expected) in manifest.checksums) {
            if (actual[path] != expected) errors.add("${VerifyCodes.MANIFEST_CHECKSUM_MISMATCH}:$path")
        }

        // 静态预检：脚本与 healthProbe.command
        val scriptFiles = actual.keys.filter { it.startsWith("scripts/") && it.endsWith(".sh") }
        for (rel in scriptFiles) {
            val text = File(root, rel).readText(Charsets.UTF_8)
            errors.addAll(StaticPrecheckRules.scan(text))
        }
        manifest.healthProbe?.let { errors.addAll(StaticPrecheckRules.scan(it.command)) }

        // 签名：THIRD_PARTY 必签（D1 待裁决），其余档位若声明签名则必须验签通过
        val sig = manifest.signature
        if (sig != null) {
            verifySignature(manifestBytes, sumsBytes, sig).onFailure { errors.add(it.message ?: VerifyCodes.SIGNATURE_INVALID) }
        } else if (manifest.trustLevel == ModuleTrustLevel.THIRD_PARTY && requireSignatureForThirdParty) {
            errors.add(VerifyCodes.SIGNATURE_REQUIRED)
        }

        return Result.success(VerifyReport(errors.isEmpty(), errors.distinct(), manifestSha))
    }

    /** SHA256withRSA 验签：签署 canonical(manifest.json) + "\n" + SHA256SUMS。 */
    fun verifySignature(manifestBytes: ByteArray, sumsBytes: ByteArray, sig: ModuleSignature): Result<Unit> {
        if (sig.algorithm != "SHA256withRSA") {
            return Result.failure(VerifyException(VerifyCodes.SIGNATURE_INVALID, "仅支持 SHA256withRSA"))
        }
        val publicKey = trustedPublicKeys[sig.keyId]
            ?: return Result.failure(VerifyException(VerifyCodes.SIGNATURE_KEY_UNKNOWN, "未信任 keyId=${sig.keyId}"))
        return runCatching {
            val decoded = Base64.getDecoder().decode(sig.sigBase64)
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey)
            verifier.update(ModuleManifestParser.signaturePayload(manifestBytes, sumsBytes))
            if (!verifier.verify(decoded)) {
                throw VerifyException(VerifyCodes.SIGNATURE_INVALID, "RSA 签名校验失败")
            }
        }
    }

    private fun listFilesSafe(root: File, dir: File, out: MutableMap<String, String>, errors: MutableList<String>) {
        val entries = dir.listFiles() ?: return
        for (f in entries) {
            if (java.nio.file.Files.isSymbolicLink(f.toPath())) {
                errors.add("${VerifyCodes.DIRECTORY_TRAVERSAL}:符号链接 ${f.name}")
                continue
            }
            if (f.isDirectory) {
                if (!f.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
                    errors.add("${VerifyCodes.DIRECTORY_TRAVERSAL}:${f.path}")
                    continue
                }
                listFilesSafe(root, f, out, errors)
            } else if (f.isFile) {
                val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                if (rel == "SHA256SUMS" || rel == "signature.sig") continue
                out[rel] = sha256Hex(f)
            }
        }
    }
}

class VerifyException(val code: String, message: String) : Exception("$code: $message") {
    companion object {
        fun from(errors: List<String>): VerifyException = VerifyException(errors.first().substringBefore(':'), errors.joinToString("; "))
    }
}
