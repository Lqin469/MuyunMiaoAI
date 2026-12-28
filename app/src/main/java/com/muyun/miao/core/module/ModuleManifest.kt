package com.muyun.miao.core.module

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.floor

/**
 * 契约 #2：manifest v1 数据结构、解析器与确定性 canonical JSON 序列化。
 * 对应设计文档 §7.2 / §9.1 / §9.2 / §9.3 / §15.2 #2。
 *
 * 【设计矛盾消解（P2 记录并交主理人/架构师裁决）】：
 * 设计 §7.2 要求 manifest.checksums 覆盖「除 SHA256SUMS、signature.sig 外全部文件」，
 * 而 checksums 字段本身内嵌于 manifest.json，导致 manifest.json 无法包含自身的 SHA-256。
 * 本实现采用数学自洽口径：manifest.checksums 覆盖除 manifest.json / SHA256SUMS / signature.sig
 * 之外的全部包内文件；manifest.json 的 SHA-256 由外部 SHA256SUMS 覆盖；
 * signature.sig 同时签署 canonical(manifest.json) + "\n" + SHA256SUMS 字节，
 * 因此可以防「只签 manifest、替换脚本」与「只换 manifest、不换 SHA256SUMS」两类攻击。
 */

const val CURRENT_SCHEMA_VERSION = 1
const val CURRENT_APP_VERSION_CODE_PLACEHOLDER = 104

enum class ModuleTrustLevel { OFFICIAL_BUILTIN, LOCAL_DEV, THIRD_PARTY }

enum class ModuleState {
    VERIFYING, INSTALLED_DISABLED, ENABLING, HEALTHY, DEGRADED, DISABLING, UNINSTALL_PENDING,
}

enum class SharedStorageMode { NONE, READ_ONLY, LEGACY_RW }

enum class RuntimeKind { BUILTIN_HANDLER, CONTAINER_SCRIPT }

data class StoredModules(
    val schemaVersion: Int = 1,
    val modules: List<ModuleInstallRecord> = emptyList(),
    val developerMode: Boolean = false,
    val maxEnabledModules: Int = 3,
    val maxModuleTools: Int = 16,
    val trustedKeyIds: List<String> = emptyList(),
    val sdcardMountMode: SharedStorageMode = SharedStorageMode.NONE,
)

data class ModuleInstallRecord(
    val pkg: String,
    val version: String,
    val versionCode: Int,
    val minAppVersionCode: Int,
    val maxAppVersionCode: Int?,
    val trustLevel: ModuleTrustLevel,
    val manifestSha256: String,
    val checksums: Map<String, String>,
    val signatureKeyId: String?,
    val license: String,
    val state: ModuleState,
    val installedAt: Long,
    val updatedAt: Long,
    val consecutiveFailures: Int = 0,
    val verifiedAppVersionCode: Int,
    val undoDeadlineAt: Long = 0L,
    val lastProbeError: String = "",
    val preUndoState: ModuleState? = null,
    val operationId: String = "",
)

data class ModuleSignature(
    val algorithm: String,
    val keyId: String,
    val sigBase64: String,
)

data class ModuleManifest(
    val schemaVersion: Int,
    val pkg: String,
    val version: String,
    val versionCode: Int,
    val minAppVersionCode: Int,
    val maxAppVersionCode: Int?,
    val trustLevel: ModuleTrustLevel,
    val displayName: String,
    val description: String,
    val author: String,
    val license: String,
    val licenseFile: String?,
    val capabilities: Set<String>,
    val runtime: ModuleRuntime,
    val tools: List<ToolDescriptor>,
    val healthProbe: HealthProbe?,
    val checksums: Map<String, String>,
    val signature: ModuleSignature?,
)

data class ModuleRuntime(
    val kind: RuntimeKind,
    val containerEnv: String,
    val entry: String?,
    val dependencies: List<String>,
    val timeoutSec: Int,
    val requiredChargingWifi: Boolean = true,
)

data class HealthProbe(
    val command: String,
    val timeoutSec: Int,
    val expectedExitCode: Int = 0,
)

data class ModuleBind(val hostDir: java.io.File, val guestPath: String)

data class ToolInvocation(
    val callId: String,
    val convId: Long,
    val tool: String,
    val args: JSONObject,
    val risk: ToolRisk,
    val capabilities: Set<String>,
    val pathArgs: List<String>,
    val modulePkg: String?,
    val hardGate: Boolean,
    val memorable: Boolean,
    val commandText: String?,
)

data class PolicyContext(
    val askMode: ToolPolicyAskMode,
    val planMode: Boolean,
    val projectRoot: java.io.File?,
    val approvedPrefixes: Set<String>,
    val turnModuleCalls: Int,
    val trustedKeyIds: Set<String>,
)

/** 与现有 core/dev/ToolPolicy.AskMode 键一致，参考实现去掉 Android 依赖。 */
enum class ToolPolicyAskMode(val key: String) {
    RISK("risk"), ALL("all"), NONE("none");

    companion object {
        fun fromKey(key: String?): ToolPolicyAskMode =
            entries.firstOrNull { it.key == key } ?: RISK
    }
}

enum class PolicyVerdict { ALLOW, DENY, ASK }

data class PolicyDecision(
    val verdict: PolicyVerdict,
    val reason: String,
    val code: String,
    val memorable: Boolean,
    val rememberPattern: String?,
)

data class ExecutionContext(
    val convId: Long,
    val callId: String,
    val projectRoot: java.io.File?,
    val moduleBinds: List<ModuleBind>,
    val timeoutSec: Int,
    val outputLimitChars: Int,
)

data class VerifyReport(val ok: Boolean, val errors: List<String>, val manifestSha256: String)
data class VerifiedPackage(val dir: java.io.File, val manifest: ModuleManifest, val manifestSha256: String)
data class UninstallTicket(val pkg: String, val deadlineAt: Long)

data class ModuleAuditEntry(
    val ts: Long,
    val callId: String,
    val convId: Long,
    val pkg: String,
    val fullName: String,
    val risk: ToolRisk,
    val verdict: PolicyVerdict,
    val durationMs: Long,
    val exitCode: Int,
    val outputChars: Int,
    val timeout: Boolean,
    val sha256OfArgs: String,
)

/** manifest 解析结果与全部错误码（错误码以大写常量形式公开，便于单测精确断言）。 */
object ManifestCodes {
    const val JSON_INVALID = "MODULE_JSON_INVALID"
    const val SCHEMA_INCOMPATIBLE = "MODULE_SCHEMA_INCOMPATIBLE"
    const val PKG_INVALID = "MODULE_PKG_INVALID"
    const val PKG_RESERVED_PREFIX = "MODULE_PKG_RESERVED_PREFIX"
    const val VERSION_INVALID = "MODULE_VERSION_INVALID"
    const val VERSION_CODE_INVALID = "MODULE_VERSION_CODE_INVALID"
    const val APP_VERSION_INCOMPATIBLE = "MODULE_APP_VERSION_INCOMPATIBLE"
    const val TRUST_LEVEL_INVALID = "MODULE_TRUST_LEVEL_INVALID"
    const val TEXT_FIELD_INVALID = "MODULE_TEXT_FIELD_INVALID"
    const val LICENSE_INVALID = "MODULE_LICENSE_INVALID"
    const val LICENSE_FILE_INVALID = "MODULE_LICENSE_FILE_INVALID"
    const val CAPABILITY_FORBIDDEN = "MODULE_CAPABILITY_FORBIDDEN"
    const val CAPABILITY_UNKNOWN = "MODULE_CAPABILITY_UNKNOWN"
    const val RUNTIME_INVALID = "MODULE_RUNTIME_INVALID"
    const val RUNTIME_UNSUPPORTED = "MODULE_RUNTIME_UNSUPPORTED"
    const val ENTRY_INVALID = "MODULE_ENTRY_INVALID"
    const val DEPENDENCY_INVALID = "MODULE_DEPENDENCY_INVALID"
    const val TIMEOUT_INVALID = "MODULE_TIMEOUT_INVALID"
    const val TOOL_COUNT_INVALID = "MODULE_TOOL_COUNT_INVALID"
    const val TOOL_DUPLICATE = "MODULE_TOOL_DUPLICATE"
    const val TOOL_NAME_TOO_LONG = "MODULE_TOOL_NAME_TOO_LONG"
    const val HEALTH_PROBE_INVALID = "MODULE_HEALTH_PROBE_INVALID"
    const val CHECKSUMS_INVALID = "MODULE_CHECKSUMS_INVALID"
    const val SIGNATURE_INVALID = "MODULE_SIGNATURE_INVALID"
    const val SIGNATURE_REQUIRED = "MODULE_SIGNATURE_REQUIRED"
}

/**
 * manifest v1 解析器：纯确定性校验，不信任模块自述，所有约束在结构层强制。
 * @param raw manifest.json 原始 UTF-8 文本
 * @param hostAppVersionCode 宿主 BuildConfig.VERSION_CODE（当前 104）
 */
class ModuleManifestParser(
    private val hostAppVersionCode: Int = CURRENT_APP_VERSION_CODE_PLACEHOLDER,
) {
    companion object {
        private val PKG_REGEX = Regex("^[a-z][a-z0-9_]{2,31}$")
        private val VERSION_REGEX = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$")
        private val SPDX_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9.+\\-]{0,63}$")
        private val HEX64_REGEX = Regex("^[0-9a-f]{64}$")
        private val ENV_KEYS = setOf("lite", "reverse", "compile", "quick", "android")
        private val DEPENDENCY_REGEX = Regex("^[a-z0-9][a-z0-9_\\-]{0,63}$")
        private val PROBE_FORBIDDEN = listOf("su ", "am ", "pm ", "/data/data/com.muyun.miao")

        /** 确定性 canonical JSON：键按字典序排序、无空白、数值统一格式。 */
        fun canonicalJson(value: Any?): String = when (value) {
            null -> "null"
            is JSONObject -> buildString {
                append('{')
                value.keys().asSequence().sorted().forEachIndexed { idx, key ->
                    if (idx > 0) append(',')
                    append(JSONObject.quote(key)).append(':')
                    append(canonicalJson(value.opt(key)))
                }
                append('}')
            }
            is JSONArray -> buildString {
                append('[')
                for (i in 0 until value.length()) {
                    if (i > 0) append(',')
                    append(canonicalJson(value.opt(i)))
                }
                append(']')
            }
            is String -> JSONObject.quote(value)
            is Boolean -> if (value) "true" else "false"
            is Int, is Long, is Short, is Byte -> value.toString()
            is Double -> if (floor(value) == value && !value.isNaN() && !value.isInfinite()) {
                value.toLong().toString()
            } else value.toString()
            is Number -> value.toString()
            else -> JSONObject.quote(value.toString())
        }

        /** manifest.json 与 SHA256SUMS 的组合签名载荷字节（UTF-8）。 */
        fun signaturePayload(manifestBytes: ByteArray, sumsBytes: ByteArray): ByteArray =
            (canonicalJson(JSONObject(String(manifestBytes, Charsets.UTF_8))) + "\n" +
                String(sumsBytes, Charsets.UTF_8).replace(Regex("\\r\\n"), "\n").trimEnd('\n'))
                .toByteArray(Charsets.UTF_8)

        fun isSafeRelativePath(path: String): Boolean {
            if (path.isBlank() || path.length > 256 || path.startsWith("/") || path.contains("\\")) return false
            val parts = path.split('/')
            return parts.none { it.isEmpty() || it == "." || it == ".." || it.isBlank() }
        }
    }

    fun parse(raw: String): Result<ModuleManifest> {
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return Result.failure(ManifestException(ManifestCodes.JSON_INVALID, "manifest.json 不是合法 JSON 对象"))
        val errors = mutableListOf<Pair<String, String>>()
        fun err(code: String, detail: String) { errors.add(code to detail) }

        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            err(ManifestCodes.SCHEMA_INCOMPATIBLE, "schemaVersion=$schemaVersion，仅支持 $CURRENT_SCHEMA_VERSION")
        }

        val pkg = root.optString("pkg", "")
        if (!PKG_REGEX.matches(pkg)) err(ManifestCodes.PKG_INVALID, "pkg=$pkg")
        else if (listOf("mcp", "builtin", "mod").any { pkg.startsWith(it) }) {
            err(ManifestCodes.PKG_RESERVED_PREFIX, "pkg 保留前缀: $pkg")
        }

        val version = root.optString("version", "")
        if (!VERSION_REGEX.matches(version)) err(ManifestCodes.VERSION_INVALID, "version=$version")

        val versionCode = root.optInt("versionCode", 0)
        if (versionCode < 1) err(ManifestCodes.VERSION_CODE_INVALID, "versionCode=$versionCode")

        val minApp = root.optInt("minAppVersionCode", 0)
        val maxAppObj = if (root.has("maxAppVersionCode") && !root.isNull("maxAppVersionCode")) {
            root.opt("maxAppVersionCode")
        } else null
        val maxApp = when (maxAppObj) {
            null -> null
            is Int -> maxAppObj
            else -> {
                err(ManifestCodes.APP_VERSION_INCOMPATIBLE, "maxAppVersionCode 必须为整数")
                -1
            }
        }
        if (minApp < 1 || minApp > hostAppVersionCode) {
            err(ManifestCodes.APP_VERSION_INCOMPATIBLE, "宿主版本 $hostAppVersionCode < minAppVersionCode $minApp")
        }
        if (maxApp != null && maxApp >= 0 && (maxApp < minApp || hostAppVersionCode > maxApp)) {
            err(ManifestCodes.APP_VERSION_INCOMPATIBLE, "宿主版本 $hostAppVersionCode > maxAppVersionCode $maxApp")
        }

        val trustText = root.optString("trustLevel", "")
        val trustLevel = runCatching { ModuleTrustLevel.valueOf(trustText) }.getOrNull()
        if (trustLevel == null) err(ManifestCodes.TRUST_LEVEL_INVALID, "trustLevel=$trustText")

        val displayName = root.optString("displayName", "")
        val description = root.optString("description", "")
        val author = root.optString("author", "")
        if (displayName.isBlank() || displayName.length > 40) err(ManifestCodes.TEXT_FIELD_INVALID, "displayName")
        if (description.isBlank() || description.length > 240) err(ManifestCodes.TEXT_FIELD_INVALID, "description")
        if (author.isBlank() || author.length > 80) err(ManifestCodes.TEXT_FIELD_INVALID, "author")

        val license = root.optString("license", "")
        if (!SPDX_REGEX.matches(license)) err(ManifestCodes.LICENSE_INVALID, "license=$license")
        val licenseFileObj = if (root.has("licenseFile") && !root.isNull("licenseFile")) {
            root.optString("licenseFile")
        } else null
        if (licenseFileObj != null && licenseFileObj != "LICENSE") {
            err(ManifestCodes.LICENSE_FILE_INVALID, "licenseFile 必须指向包内 LICENSE")
        }

        val capsArray = root.optJSONArray("capabilities")
        val capabilities = mutableSetOf<String>()
        if (capsArray == null) {
            err(ManifestCodes.CAPABILITY_UNKNOWN, "缺少 capabilities 数组")
        } else {
            for (i in 0 until capsArray.length()) {
                val c = capsArray.optString(i, "")
                when {
                    c in ToolCapability.HARD_DENIED -> err(ManifestCodes.CAPABILITY_FORBIDDEN, c)
                    c !in ToolCapability.ALLOWED -> err(ManifestCodes.CAPABILITY_UNKNOWN, c)
                    else -> capabilities.add(c)
                }
            }
        }

        val runtimeObj = root.optJSONObject("runtime")
        val runtimeParsed = parseRuntime(runtimeObj, trustLevel) { code, detail -> err(code, detail) }

        val toolsArray = root.optJSONArray("tools")
        val toolList = mutableListOf<ToolDescriptor>()
        if (toolsArray == null || toolsArray.length() !in 1..16) {
            err(ManifestCodes.TOOL_COUNT_INVALID, "tools 数量必须在 1..16（与 32 内置 + 48 总上限对齐，见 P2 矛盾记录）")
        } else {
            val seenFullNames = mutableSetOf<String>()
            for (i in 0 until toolsArray.length()) {
                val tObj = toolsArray.optJSONObject(i)
                if (tObj == null) {
                    err(ManifestCodes.TOOL_COUNT_INVALID, "tools[$i] 不是对象")
                    continue
                }
                val effectiveTrust = trustLevel ?: ModuleTrustLevel.LOCAL_DEV
                val parsed = ToolDescriptor.parse(tObj, capabilities, effectiveTrust)
                parsed.errors.forEach { err(ManifestCodes.TOOL_COUNT_INVALID, it) }
                val fullName = parsed.descriptor.fullNameOf(pkg)
                if (fullName.length > 64) err(ManifestCodes.TOOL_NAME_TOO_LONG, fullName)
                if (!seenFullNames.add(fullName)) err(ManifestCodes.TOOL_DUPLICATE, fullName)
                toolList.add(parsed.descriptor)
            }
        }

        val probe = parseHealthProbe(root.optJSONObject("healthProbe")) { code, detail -> err(code, detail) }
        val checksums = parseChecksums(root.optJSONObject("checksums")) { code, detail -> err(code, detail) }
        val signature = parseSignature(root.optJSONObject("signature"), trustLevel) { code, detail -> err(code, detail) }

        if (errors.isNotEmpty()) {
            return Result.failure(ManifestException.from(errors))
        }
        return Result.success(
            ModuleManifest(
                schemaVersion = schemaVersion,
                pkg = pkg,
                version = version,
                versionCode = versionCode,
                minAppVersionCode = minApp,
                maxAppVersionCode = maxApp,
                trustLevel = trustLevel!!,
                displayName = displayName,
                description = description,
                author = author,
                license = license,
                licenseFile = licenseFileObj,
                capabilities = capabilities,
                runtime = runtimeParsed!!,
                tools = toolList,
                healthProbe = probe,
                checksums = checksums!!,
                signature = signature,
            ),
        )
    }

    private fun parseRuntime(
        obj: JSONObject?,
        trustLevel: ModuleTrustLevel?,
        err: (String, String) -> Unit,
    ): ModuleRuntime? {
        if (obj == null) {
            err(ManifestCodes.RUNTIME_INVALID, "缺少 runtime 对象")
            return null
        }
        val kindText = obj.optString("kind", "")
        val kind = when (kindText) {
            "BUILTIN_HANDLER", "CONTAINER_SCRIPT" -> RuntimeKind.valueOf(kindText)
            "MCP_ENDPOINT" -> {
                err(ManifestCodes.RUNTIME_UNSUPPORTED, "MCP_ENDPOINT 为 v2 保留，本期注册即拒绝")
                return null
            }
            else -> {
                err(ManifestCodes.RUNTIME_INVALID, "runtime.kind=$kindText")
                return null
            }
        }
        if (kind == RuntimeKind.BUILTIN_HANDLER && trustLevel != ModuleTrustLevel.OFFICIAL_BUILTIN) {
            err(ManifestCodes.RUNTIME_UNSUPPORTED, "BUILTIN_HANDLER 仅 OFFICIAL_BUILTIN 可用")
        }
        val env = obj.optString("containerEnv", "")
        if (env !in ENV_KEYS) err(ManifestCodes.RUNTIME_INVALID, "containerEnv=$env")

        val entryObj = if (obj.has("entry") && !obj.isNull("entry")) obj.optString("entry") else null
        if (kind == RuntimeKind.CONTAINER_SCRIPT) {
            if (entryObj == null || !entryObj.startsWith("scripts/") ||
                entryObj.contains("..") || entryObj.contains("\\") || entryObj.length > 256
            ) {
                err(ManifestCodes.ENTRY_INVALID, "CONTAINER_SCRIPT 的 entry 必须以 scripts/ 开头且不含 ..")
            }
        } else if (entryObj != null && (!entryObj.startsWith("scripts/") || entryObj.contains(".."))) {
            err(ManifestCodes.ENTRY_INVALID, "entry=$entryObj")
        }

        val deps = mutableListOf<String>()
        obj.optJSONArray("dependencies")?.let { arr ->
            for (i in 0 until arr.length()) {
                val d = arr.optString(i, "")
                if (!DEPENDENCY_REGEX.matches(d)) err(ManifestCodes.DEPENDENCY_INVALID, d)
                else deps.add(d)
            }
        }
        val timeout = obj.optInt("timeoutSec", 120)
        if (timeout !in 30..600) err(ManifestCodes.TIMEOUT_INVALID, "timeoutSec=$timeout")
        return ModuleRuntime(
            kind = kind,
            containerEnv = env,
            entry = entryObj,
            dependencies = deps,
            timeoutSec = timeout,
            requiredChargingWifi = if (obj.has("requiredChargingWifi")) {
                obj.optBoolean("requiredChargingWifi", true)
            } else true,
        )
    }

    private fun parseHealthProbe(
        obj: JSONObject?,
        err: (String, String) -> Unit,
    ): HealthProbe? {
        if (obj == null) return null
        val command = obj.optString("command", "")
        val timeout = obj.optInt("timeoutSec", 30)
        val expected = obj.optInt("expectedExitCode", 0)
        if (command.isBlank() || command.length > 512 ||
            PROBE_FORBIDDEN.any { command.contains(it, ignoreCase = true) }
        ) {
            err(ManifestCodes.HEALTH_PROBE_INVALID, "healthProbe.command 非法")
        }
        if (timeout < 1 || timeout > 30) err(ManifestCodes.HEALTH_PROBE_INVALID, "timeoutSec=$timeout")
        return HealthProbe(command, timeout, expected)
    }

    private fun parseChecksums(
        obj: JSONObject?,
        err: (String, String) -> Unit,
    ): Map<String, String>? {
        if (obj == null) {
            err(ManifestCodes.CHECKSUMS_INVALID, "缺少 checksums 对象")
            return null
        }
        val out = LinkedHashMap<String, String>()
        for (key in obj.keys()) {
            val value = obj.optString(key, "")
            if (!isSafeRelativePath(key) || !HEX64_REGEX.matches(value)) {
                err(ManifestCodes.CHECKSUMS_INVALID, "checksums[$key]=$value")
            } else {
                out[key] = value
            }
        }
        if (out.isEmpty()) err(ManifestCodes.CHECKSUMS_INVALID, "checksums 为空")
        return out
    }

    private fun parseSignature(
        obj: JSONObject?,
        trustLevel: ModuleTrustLevel?,
        err: (String, String) -> Unit,
    ): ModuleSignature? {
        if (obj == null) {
            if (trustLevel == ModuleTrustLevel.THIRD_PARTY) {
                err(ManifestCodes.SIGNATURE_REQUIRED, "THIRD_PARTY 档位必须提供 signature（D1 待裁决）")
            }
            return null
        }
        val algorithm = obj.optString("algorithm", "")
        val keyId = obj.optString("keyId", "")
        val sig = obj.optString("sigBase64", "")
        if (algorithm != "SHA256withRSA") err(ManifestCodes.SIGNATURE_INVALID, "algorithm=$algorithm")
        if (keyId.isBlank() || keyId.length > 64) err(ManifestCodes.SIGNATURE_INVALID, "keyId 非法")
        if (sig.isBlank() || sig.length > 1024 ||
            runCatching { java.util.Base64.getDecoder().decode(sig) }.isFailure
        ) {
            err(ManifestCodes.SIGNATURE_INVALID, "sigBase64 非法")
        }
        return ModuleSignature(algorithm, keyId, sig)
    }

}

class ManifestException(val code: String, message: String) : Exception("$code: $message") {
    companion object {
        fun from(errors: List<Pair<String, String>>): ManifestException =
            ManifestException(errors.first().first, errors.joinToString("; ") { "${it.first}(${it.second})" })
    }
}

/** StoredModules 确定性 JSON 序列化/反序列化（DataStore modules_v1 键的纯逻辑实现）。 */
object StoredModulesCodec {
    fun encode(state: StoredModules): String {
        val root = JSONObject()
            .put("schemaVersion", state.schemaVersion)
            .put("developerMode", state.developerMode)
            .put("maxEnabledModules", state.maxEnabledModules)
            .put("maxModuleTools", state.maxModuleTools)
            .put("trustedKeyIds", JSONArray(state.trustedKeyIds))
            .put("sdcardMountMode", state.sdcardMountMode.name)
            .put("modules", JSONArray().apply {
                for (m in state.modules) {
                    put(JSONObject()
                        .put("pkg", m.pkg)
                        .put("version", m.version)
                        .put("versionCode", m.versionCode)
                        .put("minAppVersionCode", m.minAppVersionCode)
                        .put("maxAppVersionCode", m.maxAppVersionCode)
                        .put("trustLevel", m.trustLevel.name)
                        .put("manifestSha256", m.manifestSha256)
                        .put("checksums", JSONObject(m.checksums))
                        .put("signatureKeyId", m.signatureKeyId)
                        .put("license", m.license)
                        .put("state", m.state.name)
                        .put("installedAt", m.installedAt)
                        .put("updatedAt", m.updatedAt)
                        .put("consecutiveFailures", m.consecutiveFailures)
                        .put("verifiedAppVersionCode", m.verifiedAppVersionCode)
                        .put("undoDeadlineAt", m.undoDeadlineAt)
                        .put("lastProbeError", m.lastProbeError)
                        .put("preUndoState", m.preUndoState?.name)
                        .put("operationId", m.operationId))
                }
            })
        // 确定性键序：使用 canonicalJson 保证 DataStore 中同语义同字节。
        return ModuleManifestParser.canonicalJson(root)
    }

    fun decode(raw: String): StoredModules {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return StoredModules()
        if (root.optInt("schemaVersion", -1) != 1) return StoredModules()
        val arr = root.optJSONArray("modules") ?: JSONArray()
        val modules = mutableListOf<ModuleInstallRecord>()
        for (i in 0 until arr.length()) {
            val j = arr.optJSONObject(i) ?: continue
            modules.add(
                ModuleInstallRecord(
                    pkg = j.optString("pkg", ""),
                    version = j.optString("version", ""),
                    versionCode = j.optInt("versionCode", 0),
                    minAppVersionCode = j.optInt("minAppVersionCode", 104),
                    maxAppVersionCode = if (j.has("maxAppVersionCode") && !j.isNull("maxAppVersionCode")) {
                        j.optInt("maxAppVersionCode")
                    } else null,
                    trustLevel = runCatching { ModuleTrustLevel.valueOf(j.optString("trustLevel")) }
                        .getOrDefault(ModuleTrustLevel.LOCAL_DEV),
                    manifestSha256 = j.optString("manifestSha256", ""),
                    checksums = j.optJSONObject("checksums")?.let { c ->
                        c.keys().asSequence().associateWith { c.optString(it, "") }
                    } ?: emptyMap(),
                    signatureKeyId = if (j.has("signatureKeyId") && !j.isNull("signatureKeyId")) {
                        j.optString("signatureKeyId")
                    } else null,
                    license = j.optString("license", ""),
                    state = runCatching { ModuleState.valueOf(j.optString("state")) }
                        .getOrDefault(ModuleState.INSTALLED_DISABLED),
                    installedAt = j.optLong("installedAt", 0L),
                    updatedAt = j.optLong("updatedAt", 0L),
                    consecutiveFailures = j.optInt("consecutiveFailures", 0),
                    verifiedAppVersionCode = j.optInt("verifiedAppVersionCode", 0),
                    undoDeadlineAt = j.optLong("undoDeadlineAt", 0L),
                    lastProbeError = j.optString("lastProbeError", ""),
                    preUndoState = if (j.has("preUndoState") && !j.isNull("preUndoState")) {
                        runCatching { ModuleState.valueOf(j.optString("preUndoState")) }.getOrNull()
                    } else null,
                    operationId = j.optString("operationId", ""),
                ),
            )
        }
        val keys = root.optJSONArray("trustedKeyIds")
        return StoredModules(
            schemaVersion = 1,
            modules = modules.filter { it.pkg.isNotBlank() },
            developerMode = root.optBoolean("developerMode", false),
            maxEnabledModules = root.optInt("maxEnabledModules", 3),
            maxModuleTools = root.optInt("maxModuleTools", 16),
            trustedKeyIds = if (keys == null) emptyList() else (0 until keys.length()).map { keys.optString(it) },
            sdcardMountMode = runCatching { SharedStorageMode.valueOf(root.optString("sdcardMountMode", "NONE")) }
                .getOrDefault(SharedStorageMode.NONE),
        )
    }
}
