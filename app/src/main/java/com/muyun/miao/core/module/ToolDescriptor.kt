package com.muyun.miao.core.module

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.floor

/**
 * 契约 #1：单一工具事实源与 JSON Schema 子集校验器。
 * 对应设计文档 §7.2 / §9.2 / §15.2 #1。
 *
 * 宿主集成点（Android，参考实现中不依赖）：
 * - org.json.JSONObject 在运行时由 Android framework 提供，单元测试由 app/testLibs/json-20240303.jar 提供
 *   （app/build.gradle.kts:83）。
 * - BuiltinDescriptors 从本文件的 ToolDescriptor 派生 DevSandbox.tools / ToolRegistry.titles /
 *   NativeToolCatalog.builtinDescriptions / schemaOf / ToolPolicy.riskOf，消除四处漂移。
 */

object ToolCapability {
    /** 允许模块声明的能力（宿主按 trustLevel 求交）。 */
    const val READ_WORKSPACE = "READ_WORKSPACE"
    const val WRITE_WORKSPACE = "WRITE_WORKSPACE"
    const val READ_SHARED_STORAGE = "READ_SHARED_STORAGE"
    const val EXECUTE_CONTAINER_COMMAND = "EXECUTE_CONTAINER_COMMAND"
    const val NETWORK_DOWNLOAD = "NETWORK_DOWNLOAD"
    const val READ_MODULE_OWN_DIR = "READ_MODULE_OWN_DIR"

    val ALLOWED: Set<String> = setOf(
        READ_WORKSPACE,
        WRITE_WORKSPACE,
        READ_SHARED_STORAGE,
        EXECUTE_CONTAINER_COMMAND,
        NETWORK_DOWNLOAD,
        READ_MODULE_OWN_DIR,
    )

    /** 所有信任等级一律硬禁；出现在模块 capabilities 中即拒绝安装/注册。 */
    const val APPROVE_TOOL_CALL = "APPROVE_TOOL_CALL"
    const val MODIFY_PERMISSION_POLICY = "MODIFY_PERMISSION_POLICY"
    const val INSTALL_UNINSTALL_MODULE = "INSTALL_UNINSTALL_MODULE"
    const val READ_SECRET_BOX = "READ_SECRET_BOX"
    const val MODIFY_APP_STORAGE = "MODIFY_APP_STORAGE"
    const val CONTROL_DEVICE_UI = "CONTROL_DEVICE_UI"
    const val DEVICE_SHELL = "DEVICE_SHELL"
    const val PRIVILEGED_SHELL = "PRIVILEGED_SHELL"
    const val SPAWN_EXTERNAL_MCP = "SPAWN_EXTERNAL_MCP"
    const val MODIFY_AGENT_CONFIG = "MODIFY_AGENT_CONFIG"

    val HARD_DENIED: Set<String> = setOf(
        APPROVE_TOOL_CALL,
        MODIFY_PERMISSION_POLICY,
        INSTALL_UNINSTALL_MODULE,
        READ_SECRET_BOX,
        MODIFY_APP_STORAGE,
        CONTROL_DEVICE_UI,
        DEVICE_SHELL,
        PRIVILEGED_SHELL,
        SPAWN_EXTERNAL_MCP,
        MODIFY_AGENT_CONFIG,
    )
}

enum class ToolRisk { SAFE, CONFIRM, HIGH }

/** 与现有 NativeToolCatalog.ToolDefinition 结构完全一致，四套协议序列化器零改动。 */
data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: JSONObject,
)

data class ToolDescriptor(
    val name: String,
    val title: String,
    val description: String,
    val inputSchema: JSONObject,
    val risk: ToolRisk,
    val capabilities: Set<String>,
    val confirmable: Boolean = true,
    val memorable: Boolean = false,
    val parallelSafe: Boolean = false,
    val pathArgs: List<String> = emptyList(),
    val handler: String,
    val outputLimitChars: Int = 4000,
) {
    /**
     * 依据信任等级收紧闸门与记忆能力；模块工具默认 hardGate=true。
     * confirmable=false（免硬闸门）仅当 OFFICIAL_BUILTIN 且 risk=SAFE 时生效；
     * memorable=true 仅当 OFFICIAL_BUILTIN 且 risk=SAFE 时生效。
     */
    fun normalizedFor(trustLevel: ModuleTrustLevel): ToolDescriptor {
        val mayWaiveHardGate = trustLevel == ModuleTrustLevel.OFFICIAL_BUILTIN && risk == ToolRisk.SAFE
        val canRemember = memorable && trustLevel == ModuleTrustLevel.OFFICIAL_BUILTIN && risk == ToolRisk.SAFE
        return copy(
            confirmable = !mayWaiveHardGate || confirmable,
            memorable = canRemember,
            outputLimitChars = outputLimitChars.coerceIn(100, 16000),
        )
    }

    /** 是否对 AskMode.NONE 保持不可关闭的硬闸门。 */
    fun requiresHardGate(trustLevel: ModuleTrustLevel): Boolean =
        !(trustLevel == ModuleTrustLevel.OFFICIAL_BUILTIN && risk == ToolRisk.SAFE && !confirmable)

    /** 命名空间全名：mod__<pkg>__<tool>，清洗口径沿用 NativeToolCatalog.sanitizeName:214-224。 */
    fun fullNameOf(pkg: String): String {
        val p = sanitizeToolSegment(pkg)
        val t = sanitizeToolSegment(name)
        return "mod__${p}__${t}".take(64)
    }

    companion object {
        private val NAME_REGEX = Regex("^[a-z][a-z0-9_]{1,31}$")

        fun isValidName(name: String): Boolean = NAME_REGEX.matches(name)

        fun sanitizeToolSegment(raw: String): String =
            raw.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_").trim('_').take(32)

        fun parse(json: JSONObject, moduleCapabilities: Set<String>, trustLevel: ModuleTrustLevel): ParsedDescriptor {
            val errors = mutableListOf<String>()
            val name = json.optString("name", "")
            if (!isValidName(name)) errors.add("INVALID_TOOL_NAME:$name")

            val title = json.optString("title", "")
            if (title.isEmpty() || title.length > 40) errors.add("INVALID_TOOL_TITLE:$name")

            val description = json.optString("description", "")
            if (description.isEmpty() || description.length > 600) errors.add("INVALID_TOOL_DESCRIPTION:$name")

            val schema = json.optJSONObject("inputSchema")
            if (schema == null) {
                errors.add("MISSING_INPUT_SCHEMA:$name")
            } else {
                errors.addAll(ToolSchemaValidator.DEFAULT_VALIDATOR.validateSchema(schema).map { "INVALID_INPUT_SCHEMA:$name:$it" })
            }

            val riskText = json.optString("risk", "CONFIRM")
            val risk = runCatching { ToolRisk.valueOf(riskText) }.getOrNull()
            if (risk == null) errors.add("INVALID_TOOL_RISK:$name:$riskText")

            val caps = json.optJSONArray("capabilities")
            val capSet = mutableSetOf<String>()
            if (caps == null) {
                errors.add("MISSING_TOOL_CAPABILITIES:$name")
            } else {
                for (i in 0 until caps.length()) {
                    val c = caps.optString(i, "")
                    if (c !in ToolCapability.ALLOWED) {
                        errors.add("TOOL_CAPABILITY_NOT_ALLOWED:$name:$c")
                    } else if (c !in moduleCapabilities) {
                        errors.add("TOOL_CAPABILITY_NOT_IN_MODULE:$name:$c")
                    } else {
                        capSet.add(c)
                    }
                }
            }

            val handler = json.optString("handler", "")
            if (handler.isEmpty() || handler.length > 128 ||
                Regex("""[;&|`\$<>\\\r\n\s]""").containsMatchIn(handler)
            ) {
                errors.add("INVALID_TOOL_HANDLER:$name")
            }

            val pathArgs = json.optJSONArray("pathArgs")
            val pathArgList = mutableListOf<String>()
            if (pathArgs != null) {
                for (i in 0 until pathArgs.length()) {
                    val a = pathArgs.optString(i, "")
                    if (a.isEmpty() || a.length > 64) errors.add("INVALID_PATH_ARG:$name:$a")
                    else pathArgList.add(a)
                }
            }

            val outputLimit = if (json.has("outputLimitChars") && !json.isNull("outputLimitChars")) {
                json.optInt("outputLimitChars", 4000)
            } else 4000
            if (outputLimit !in 100..16000) errors.add("INVALID_OUTPUT_LIMIT:$name:$outputLimit")

            val descriptor = ToolDescriptor(
                name = name,
                title = title,
                description = description.replace(Regex("\\s+"), " ").trim(),
                inputSchema = schema ?: JSONObject().put("type", "object").put("properties", JSONObject())
                    .put("additionalProperties", false),
                risk = risk ?: ToolRisk.CONFIRM,
                capabilities = capSet,
                confirmable = if (json.has("confirmable")) json.optBoolean("confirmable", true) else true,
                memorable = if (json.has("memorable")) json.optBoolean("memorable", false) else false,
                parallelSafe = if (json.has("parallelSafe")) json.optBoolean("parallelSafe", false) else false,
                pathArgs = pathArgList,
                handler = handler,
                outputLimitChars = outputLimit,
            ).normalizedFor(trustLevel)

            // 不可记忆是结构层强制：非 OFFICIAL_BUILTIN 或风险非 SAFE 一律不可记忆。
            return if (errors.isEmpty()) ParsedDescriptor(descriptor, emptyList())
            else ParsedDescriptor(descriptor, errors)
        }
    }
}

data class ParsedDescriptor(val descriptor: ToolDescriptor, val errors: List<String>)

data class ValidationResult(val ok: Boolean, val error: String = "", val code: String = "")

/**
 * JSON Schema 子集确定性校验器，无外部依赖。
 * 允许的 schema 关键字：type/properties/required/additionalProperties/enum/minimum/maximum/
 * minLength/maxLength/pattern/items/minItems/maxItems。
 * 禁止：$ref/oneOf/anyOf/allOf/not/if/then/else/const/format 与嵌套深度 >3。
 */
class ToolSchemaValidator {
    companion object {
        const val MAX_DEPTH = 3
        val DEFAULT_VALIDATOR = ToolSchemaValidator()

        private val ALLOWED_KEYWORDS = setOf(
            "type", "properties", "required", "additionalProperties", "enum",
            "minimum", "maximum", "minLength", "maxLength", "pattern",
            "items", "minItems", "maxItems",
        )
        private val FORBIDDEN_KEYWORDS = setOf(
            "\$ref", "oneOf", "anyOf", "allOf", "not", "if", "then", "else", "const", "format",
        )
        private val ALLOWED_TYPES = setOf("object", "array", "string", "integer", "number", "boolean", "null")

        const val SCHEMA_UNSUPPORTED_KEYWORD = "SCHEMA_UNSUPPORTED_KEYWORD"
        const val SCHEMA_FORBIDDEN_KEYWORD = "SCHEMA_FORBIDDEN_KEYWORD"
        const val SCHEMA_NESTING_TOO_DEEP = "SCHEMA_NESTING_TOO_DEEP"
        const val SCHEMA_INVALID_TYPE = "SCHEMA_INVALID_TYPE"
        const val SCHEMA_INVALID_ROOT = "SCHEMA_INVALID_ROOT"
        const val SCHEMA_INVALID_CONSTRAINT = "SCHEMA_INVALID_CONSTRAINT"
        const val SCHEMA_INVALID_PATTERN = "SCHEMA_INVALID_PATTERN"
        const val ARG_NOT_OBJECT = "ARG_NOT_OBJECT"
        const val ARG_TYPE_MISMATCH = "ARG_TYPE_MISMATCH"
        const val ARG_REQUIRED_MISSING = "ARG_REQUIRED_MISSING"
        const val ARG_ADDITIONAL_PROPERTY = "ARG_ADDITIONAL_PROPERTY"
        const val ARG_ENUM_MISMATCH = "ARG_ENUM_MISMATCH"
        const val ARG_OUT_OF_RANGE = "ARG_OUT_OF_RANGE"
        const val ARG_TOO_LONG = "ARG_TOO_LONG"
        const val ARG_TOO_SHORT = "ARG_TOO_SHORT"
        const val ARG_PATTERN_MISMATCH = "ARG_PATTERN_MISMATCH"
        const val ARG_ITEMS_INVALID = "ARG_ITEMS_INVALID"
        const val ARG_INVALID_PATTERN = "ARG_INVALID_PATTERN"
    }

    /** 校验 manifest 中声明的 schema 是否属于受支持的子集。 */
    fun validateSchema(schema: JSONObject): List<String> = validateSchemaNode(schema, 1, "$")

    private fun validateSchemaNode(node: JSONObject, depth: Int, path: String): List<String> {
        val errors = mutableListOf<String>()
        if (depth > MAX_DEPTH) {
            errors.add("$SCHEMA_NESTING_TOO_DEEP:$path")
            return errors
        }
        if (node.has("\$ref") || node.keys().asSequence().any { it in FORBIDDEN_KEYWORDS }) {
            errors.add("$SCHEMA_FORBIDDEN_KEYWORD:$path")
            return errors
        }
        val unknown = node.keys().asSequence().filter { it !in ALLOWED_KEYWORDS }.toList()
        if (unknown.isNotEmpty()) errors.add("$SCHEMA_UNSUPPORTED_KEYWORD:$path:${unknown.joinToString(",")}")

        val type = node.optString("type", "")
        if (type.isEmpty() || type !in ALLOWED_TYPES) errors.add("$SCHEMA_INVALID_TYPE:$path:$type")

        if (node.has("additionalProperties")) {
            val ap = node.opt("additionalProperties")
            if (ap != false) errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:additionalProperties.must.be.false")
        }
        if (node.has("minimum") || node.has("maximum")) {
            val lo = node.optDouble("minimum", Double.NEGATIVE_INFINITY)
            val hi = node.optDouble("maximum", Double.POSITIVE_INFINITY)
            if (lo > hi) errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:minimum>maximum")
            if (type != "integer" && type != "number") {
                errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:range.requires.numeric.type")
            }
        }
        if (node.has("minLength") || node.has("maxLength")) {
            val lo = node.optInt("minLength", 0)
            val hi = node.optInt("maxLength", Int.MAX_VALUE)
            if (lo < 0 || hi < lo || type != "string") {
                errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:invalid.length")
            }
        }
        if (node.has("minItems") || node.has("maxItems")) {
            val lo = node.optInt("minItems", 0)
            val hi = node.optInt("maxItems", Int.MAX_VALUE)
            if (lo < 0 || hi < lo || type != "array") {
                errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:invalid.items")
            }
        }
        if (node.has("pattern")) {
            val p = node.optString("pattern", "")
            if (type != "string") errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:pattern.requires.string")
            runCatching { Regex(p) }.onFailure { errors.add("${ToolSchemaValidator.SCHEMA_INVALID_PATTERN}:$path") }
        }
        if (node.has("enum")) {
            val arr = node.optJSONArray("enum")
            if (arr == null || arr.length() == 0) errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:enum.empty")
        }
        if (type == "object") {
            val props = node.optJSONObject("properties")
            if (props == null) {
                errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:properties.required.for.object")
            } else {
                for (key in props.keys()) {
                    val child = props.optJSONObject(key)
                    if (child == null) errors.add("$SCHEMA_INVALID_TYPE:$path.properties.$key")
                    else errors.addAll(validateSchemaNode(child, depth + 1, "$path.properties.$key"))
                }
            }
            val req = node.optJSONArray("required")
            if (req != null) {
                for (i in 0 until req.length()) {
                    val k = req.optString(i, "")
                    if (props == null || !props.has(k)) {
                        errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:required.$k.not.in.properties")
                    }
                }
            }
        }
        if (type == "array") {
            val items = node.optJSONObject("items")
            if (items == null) errors.add("$SCHEMA_INVALID_CONSTRAINT:$path:items.required.for.array")
            else errors.addAll(validateSchemaNode(items, depth + 1, "$path.items"))
        }
        return errors
    }

    /** 校验调用实参：任何失败均返回确定错误码，绝不抛异常到主循环。 */
    fun validate(schema: JSONObject, args: JSONObject): ValidationResult {
        val schemaErrors = validateSchema(schema)
        if (schemaErrors.isNotEmpty()) {
            return ValidationResult(false, "非法工具 schema: ${schemaErrors.first()}", SCHEMA_INVALID_ROOT)
        }
        return validateValue(schema, args, "$", isRoot = true)
    }

    private fun validateValue(schema: JSONObject, value: Any?, path: String, isRoot: Boolean): ValidationResult {
        val expected = schema.optString("type", "")
        if (isRoot && (expected != "object" || value !is JSONObject)) {
            return ValidationResult(false, "$path 必须是对象", ARG_NOT_OBJECT)
        }
        val actual = jsonTypeName(value)
        if (expected == "integer" && value is Number && isIntegral(value)) {
            // integer 兼容 Int/Long/BigInteger 与整数值 Double
        } else if (expected == "number" && value is Number) {
            // number 接受所有数值
        } else if (actual != expected) {
            return ValidationResult(false, "$path 需要 $expected，实际 $actual", ARG_TYPE_MISMATCH)
        }

        if (schema.has("enum")) {
            val arr = schema.getJSONArray("enum")
            var matched = false
            for (i in 0 until arr.length()) {
                if (jsonValuesEqual(arr.get(i), value)) {
                    matched = true
                    break
                }
            }
            if (!matched) return ValidationResult(false, "$path 不在允许枚举中", ARG_ENUM_MISMATCH)
        }

        when (expected) {
            "integer", "number" -> {
                val num = (value as Number).toDouble()
                if (schema.has("minimum") && num < schema.getDouble("minimum")) {
                    return ValidationResult(false, "$path 小于最小值 ${schema.getDouble("minimum")}", ARG_OUT_OF_RANGE)
                }
                if (schema.has("maximum") && num > schema.getDouble("maximum")) {
                    return ValidationResult(false, "$path 大于最大值 ${schema.getDouble("maximum")}", ARG_OUT_OF_RANGE)
                }
            }
            "string" -> {
                val s = value as String
                if (schema.has("minLength") && s.length < schema.getInt("minLength")) {
                    return ValidationResult(false, "$path 长度不足 ${schema.getInt("minLength")}", ARG_TOO_SHORT)
                }
                if (schema.has("maxLength") && s.length > schema.getInt("maxLength")) {
                    return ValidationResult(false, "$path 超过最大长度 ${schema.getInt("maxLength")}", ARG_TOO_LONG)
                }
                if (schema.has("pattern") && !Regex(schema.getString("pattern")).containsMatchIn(s)) {
                    return ValidationResult(false, "$path 不匹配模式 ${schema.getString("pattern")}", ARG_PATTERN_MISMATCH)
                }
            }
            "array" -> {
                val arr = value as JSONArray
                if (schema.has("minItems") && arr.length() < schema.getInt("minItems")) {
                    return ValidationResult(false, "$path 元素不足 ${schema.getInt("minItems")}", ARG_TOO_SHORT)
                }
                if (schema.has("maxItems") && arr.length() > schema.getInt("maxItems")) {
                    return ValidationResult(false, "$path 元素超过 ${schema.getInt("maxItems")}", ARG_TOO_LONG)
                }
                schema.optJSONObject("items")?.let { itemSchema ->
                    for (i in 0 until arr.length()) {
                        val r = validateValue(itemSchema, arr.opt(i), "$path[$i]", isRoot = false)
                        if (!r.ok) return ValidationResult(false, r.error, ARG_ITEMS_INVALID)
                    }
                }
            }
            "object" -> {
                val obj = value as JSONObject
                val props = schema.optJSONObject("properties") ?: JSONObject()
                val required = schema.optJSONArray("required")
                if (required != null) {
                    for (i in 0 until required.length()) {
                        val k = required.getString(i)
                        if (!obj.has(k) || obj.isNull(k)) {
                            return ValidationResult(false, "$path.$k 为必填项", ARG_REQUIRED_MISSING)
                        }
                    }
                }
                if (schema.optBoolean("additionalProperties", true) == false) {
                    val extra = obj.keys().asSequence().filter { !props.has(it) }.toList()
                    if (extra.isNotEmpty()) {
                        return ValidationResult(false, "$path 含未声明字段: ${extra.joinToString(",")}", ARG_ADDITIONAL_PROPERTY)
                    }
                }
                for (key in obj.keys()) {
                    props.optJSONObject(key)?.let { child ->
                        val r = validateValue(child, obj.opt(key), "$path.$key", isRoot = false)
                        if (!r.ok) return r
                    }
                }
            }
        }
        return ValidationResult(true)
    }

    private fun jsonTypeName(v: Any?): String = when (v) {
        null -> "null"
        is JSONObject -> "object"
        is JSONArray -> "array"
        is String -> "string"
        is Boolean -> "boolean"
        is Number -> if (isIntegral(v)) "integer" else "number"
        else -> "unknown"
    }

    private fun isIntegral(v: Number): Boolean = when (v) {
        is Int, is Long, is Short, is Byte, is java.math.BigInteger -> true
        is Double -> !v.isNaN() && !v.isInfinite() && floor(v) == v
        is Float -> !v.isNaN() && !v.isInfinite() && floor(v.toDouble()) == v.toDouble()
        else -> false
    }

    private fun jsonValuesEqual(a: Any?, b: Any?): Boolean = when {
        a === b -> true
        a is Number && b is Number -> a.toDouble() == b.toDouble()
        else -> a == b
    }
}
