package com.muyun.miao.core.module

import com.muyun.miao.core.model.DevToolResult
import org.json.JSONObject

/**
 * 契约 #6b：模块工具执行边界与前置拦截链。
 * 对应设计文档 §4.2 / §4.5 / §7.5 / §8.2 / §15.2 #6。
 *
 * 宿主集成点（Android）：
 * - DevToolResult 与现有 core/dev/DevSandbox.kt 的 DevToolResult 字段保持一致；接入时删除本文件中的
 *   重复定义，直接 import com.muyun.miao.core.model.DevToolResult。
 * - ContainerScriptExecutor 由宿主实现：将 buildModuleEnv 返回的 Map 传给
 *   LinuxEnv.run(context, workspaceRoot, command, extraEnv = env, moduleBinds = binds,
 *   sharedStorageMode = SharedStorageMode.NONE, cancel = cancel, onOutput = onOutput)，
 *   命令只引用 runtime.entry 与 descriptor.handler，绝不把 MOD_ARGS_JSON 拼进 sh -c 命令串。
 * - MOD_OUT_DIR = /root/workspace/.module_tmp/<pkg>/<callId>，宿主在结果回收后清理。
 */

object ExecutorCodes {
    const val INVALID_ARGUMENTS = "INVALID_ARGUMENTS"
    const val MODULE_CAPABILITY_DENIED = "MODULE_CAPABILITY_DENIED"
    const val POLICY_DENIED = "POLICY_DENIED"
    const val USER_REJECTED = "USER_REJECTED"
    const val MODULE_NOT_ENABLED = "MODULE_NOT_ENABLED"
    const val TIMEOUT = "TOOL_EXECUTION_TIMEOUT"
    const val EXECUTION_FAILED = "TOOL_EXECUTION_FAILED"
}

/** 模块工具输出强制标记，不可由模块覆写。 */
const val UNTRUSTED_MODULE_CONTENT = "untrusted-module-content"

class ModuleToolDispatch(
    private val registry: ModuleToolRegistry,
    private val policy: CommandPolicyEngine,
    private val gate: ModuleApprovalGate,
    private val audit: ModuleAuditLog,
    private val health: ModuleHealthChecker,
    private val schemaValidator: ToolSchemaValidator = ToolSchemaValidator.DEFAULT_VALIDATOR,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    /** 宿主侧固定拦截链：resolve → schema → policy → gate → guard → execute → 限幅/标记/审计/健康。 */
    suspend fun dispatch(
        call: ToolInvocation,
        ctx: ExecutionContext,
        executor: ModuleToolExecutor,
        commandText: String? = null,
        askMode: ToolPolicyAskMode = ToolPolicyAskMode.RISK,
        turnModuleCalls: Int = 0,
        approvedPrefixes: Set<String> = emptySet(),
        /** v0.3.04：同批同模块同风险合并确认卡片的预审批结果（null=逐条走审批闸门）。仅覆盖 ASK 放行，不绕过 DENY。 */
        preApproval: Boolean? = null,
    ): DevToolResult {
        val start = clock()
        val binding = registry.resolve(call.tool)
            ?: return fail(call, ExecutorCodes.MODULE_NOT_ENABLED, "模块工具未启用或已被回收: ${call.tool}")

        val schemaCheck = schemaValidator.validate(binding.descriptor.inputSchema, call.args)
        if (!schemaCheck.ok) {
            writeAudit(call, binding, PolicyDecision(PolicyVerdict.DENY, schemaCheck.error, ExecutorCodes.INVALID_ARGUMENTS, false, null), start, 0, "", false)
            return fail(call, ExecutorCodes.INVALID_ARGUMENTS, schemaCheck.error)
        }

        // 能力求交：模块自述能力不得超出宿主白名单，工具能力不得超出模块能力
        val illegal = call.capabilities.filter { it !in ToolCapability.ALLOWED }
        if (illegal.isNotEmpty()) {
            return fail(call, ExecutorCodes.MODULE_CAPABILITY_DENIED, "非法能力: ${illegal.joinToString(",")}")
        }

        val effectiveCall = call.copy(
            risk = binding.descriptor.risk,
            capabilities = call.capabilities,
            pathArgs = binding.descriptor.pathArgs,
            modulePkg = binding.pkg,
            hardGate = binding.descriptor.requiresHardGate(binding.trustLevel),
            memorable = binding.descriptor.memorable,
            commandText = commandText,
        )
        val policyContext = PolicyContext(
            askMode = askMode,
            planMode = false,
            projectRoot = ctx.projectRoot,
            approvedPrefixes = approvedPrefixes,
            turnModuleCalls = turnModuleCalls,
            trustedKeyIds = emptySet(),
        )
        val decision = policy.evaluate(effectiveCall, policyContext)
        if (decision.verdict == PolicyVerdict.DENY) {
            writeAudit(call, binding, decision, start, 0, "", false)
            return fail(call, decision.code, decision.reason)
        }
        val allowedByGate = when {
            decision.verdict == PolicyVerdict.ALLOW -> true
            preApproval != null -> preApproval
            else -> gate.requestApproval(effectiveCall, decision, ctx.convId)
        }
        if (!allowedByGate) {
            writeAudit(call, binding, PolicyDecision(PolicyVerdict.DENY, "user rejected", ExecutorCodes.USER_REJECTED, false, null), start, 0, "", false)
            return fail(call, ExecutorCodes.USER_REJECTED, "用户拒绝执行该工具，本次未执行。")
        }

        val pathError = guardPaths(binding.descriptor.pathArgs, call.args, ctx.projectRoot)
        if (pathError != null) return fail(call, PolicyCodes.OUTSIDE_WORKSPACE, pathError)

        val verdict = if (decision.verdict == PolicyVerdict.ALLOW) PolicyVerdict.ALLOW else PolicyVerdict.ASK
        return try {
            val raw = executor.execute(binding, call.args, ctx) { }
            val truncated = truncate(raw.output, binding.descriptor.outputLimitChars)
            val marked = raw.copy(
                tool = binding.fullName,
                output = truncated.first,
                warnings = raw.warnings + truncated.second,
                trust = UNTRUSTED_MODULE_CONTENT,
                modulePkg = binding.pkg,
                code = if (raw.ok) "" else raw.code.ifBlank { ExecutorCodes.EXECUTION_FAILED },
            )
            health.recordOutcomeSuspend(binding.pkg, raw.ok)
            writeAudit(call, binding, PolicyDecision(verdict, decision.reason, decision.code, false, null), start, 0, marked.output, false)
            marked
        } catch (e: Exception) {
            health.recordOutcomeSuspend(binding.pkg, false, e.message)
            writeAudit(call, binding, PolicyDecision(verdict, decision.reason, decision.code, false, null), start, -1, "", false)
            fail(call, ExecutorCodes.EXECUTION_FAILED, "模块执行异常，已安全降级：${e.message ?: "未知错误"}")
        }
    }

    private fun guardPaths(pathArgs: List<String>, args: JSONObject, projectRoot: java.io.File?): String? {
        if (projectRoot == null || pathArgs.isEmpty()) return null
        val root = "/root/workspace"
        for (key in pathArgs) {
            val raw = args.optString(key, "").trim()
            if (raw.isEmpty()) continue
            val normalized = raw.replace('\\', '/')
            if (normalized.startsWith("/") && !normalized.startsWith("$root/") && normalized != root) {
                return "路径 $key=$raw 越出项目根 $root"
            }
            if (normalized.split('/').any { it == ".." }) return "路径 $key=$raw 含 .. 逃逸"
        }
        return null
    }

    private fun truncate(text: String, limit: Int): Pair<String, List<String>> {
        if (text.length <= limit) return text to emptyList()
        val head = text.take(limit - 64)
        val tail = text.takeLast(48)
        return (head + "\n...[输出已截断，保留末尾]\n" + tail) to listOf("output_truncated:$limit")
    }

    private fun writeAudit(
        call: ToolInvocation,
        binding: ToolBinding,
        decision: PolicyDecision,
        startMs: Long,
        exitCode: Int,
        output: String,
        timeout: Boolean,
    ) {
        audit.append(
            ModuleAuditEntry(
                ts = startMs,
                callId = call.callId,
                convId = call.convId,
                pkg = binding.pkg,
                fullName = binding.fullName,
                risk = binding.descriptor.risk,
                verdict = decision.verdict,
                durationMs = (clock() - startMs).coerceAtLeast(0L),
                exitCode = exitCode,
                outputChars = output.length,
                timeout = timeout,
                sha256OfArgs = AuditSanitizer.sha256OfArgs(call.args),
            ),
        )
    }

    private fun fail(call: ToolInvocation, code: String, message: String): DevToolResult =
        DevToolResult(
            ok = false,
            tool = call.tool,
            title = call.tool,
            detail = "",
            output = message,
            code = code,
            trust = UNTRUSTED_MODULE_CONTENT,
        )
}

/** 与 NativeToolResults.toTransportJson/modelText 对齐的不可信结果序列化。 */
object ModuleToolResults {
    fun toTransportJson(result: DevToolResult): String {
        val base = JSONObject()
            .put("status", if (result.ok) "success" else "error")
            .put("tool", result.tool)
        if (result.ok) {
            base.put("data", JSONObject().put("output", result.output).apply {
                if (result.detail.isNotBlank()) put("detail", result.detail)
                if (result.files.isNotEmpty()) put("files", org.json.JSONArray(result.files))
                if (result.warnings.isNotEmpty()) put("warnings", org.json.JSONArray(result.warnings))
            })
        } else {
            base.put("message", result.output).put("code", result.code.ifBlank { ExecutorCodes.EXECUTION_FAILED })
        }
        if (result.modulePkg != null) {
            base.put("trust", UNTRUSTED_MODULE_CONTENT).put("module", result.modulePkg)
        }
        return base.toString()
    }

    fun modelText(result: DevToolResult): String {
        val prefix = if (result.modulePkg != null) "[不可信模块输出 · ${result.modulePkg}]\n" else ""
        return prefix + toTransportJson(result)
    }

    /** 构造注入容器环境的变量集合：仅含非敏感参数与调用元数据，凭证绝不入内。 */
    fun buildModuleEnv(
        binding: ToolBinding,
        args: JSONObject,
        ctx: ExecutionContext,
    ): Map<String, String> = mapOf(
        "MOD_ARGS_JSON" to args.toString(),
        "MOD_PKG" to binding.pkg,
        "MOD_TOOL" to binding.descriptor.handler,
        "MOD_CALL_ID" to ctx.callId,
        "MOD_OUT_DIR" to "/root/workspace/.module_tmp/${binding.pkg}/${ctx.callId}",
    )
}
