package com.muyun.miao.core.module

import java.io.File
import java.util.Locale

/**
 * 契约 #8a：命令级权限引擎（DENY/ASK/ALLOW）与命令分段解析。
 * 对应设计文档 §4.5 / §11.2 / §12.1 A2 / §15.2 #8。
 *
 * 评估顺序（严格按 §11.2，任一 DENY 优先）：
 * ① 任一命令段命中 DENY（硬禁能力、灾难性 rm、BuildScriptGuard、计划模式、模块预算）→ DENY；
 * ② 含命令替换/子 shell/绝对路径重定向且疑似破坏性，或 device_shell/Root/Shizuku，或 HIGH/hardGate → ASK 不可记忆；
 * ③ 所有段命中内置安全命令白名单 → ALLOW；
 * ④ 所有段命中已记忆前缀 → ALLOW；
 * ⑤ 否则 ASK，可记忆前缀为「程序名 + 子命令」（仅非模块、非高危、非硬闸门）。
 *
 * 借鉴 13-Qyaill ToolPermissionPolicyEngine 的评估顺序思想，纯 Kotlin 独立实现，不复制 AGPL 代码。
 */

object PolicyCodes {
    const val MODULE_CAPABILITY_DENIED = "MODULE_CAPABILITY_DENIED"
    const val DANGEROUS_RM = "DANGEROUS_RM"
    const val DIRECT_GRADLE_BUILD = "DIRECT_GRADLE_BUILD"
    const val PLAN_MODE_REJECTED = "PLAN_MODE_REJECTED"
    const val MODULE_TURN_BUDGET_EXCEEDED = "MODULE_TURN_BUDGET_EXCEEDED"
    const val UNSAFE_COMMAND_SUBSTITUTION = "UNSAFE_COMMAND_SUBSTITUTION"
    const val PRIVILEGED_SHELL_ASK = "PRIVILEGED_SHELL_ASK"
    const val HARD_GATE_REQUIRED = "HARD_GATE_REQUIRED"
    const val HIGH_RISK_NON_MEMORABLE = "HIGH_RISK_NON_MEMORABLE"
    const val OUTSIDE_WORKSPACE = "OUTSIDE_WORKSPACE"
    const val ASK_MODE_ALL = "ASK_MODE_ALL"
    const val COMMAND_NOT_WHITELISTED = "COMMAND_NOT_WHITELISTED"
    const val ALLOW_WHITELIST = "ALLOW_WHITELIST"
    const val ALLOW_REMEMBERED_PREFIX = "ALLOW_REMEMBERED_PREFIX"
    const val ALLOW_SAFE_TOOL = "ALLOW_SAFE_TOOL"
}

/** 有界命令分段解析器：拆 shell 分隔符并保留段文本、程序名、子命令与参数。 */
object ShellCommandParser {
    data class Segment(
        val raw: String,
        val program: String,
        val subcommand: String,
        val tokens: List<String>,
        val hasSubstitution: Boolean,
        val hasAbsoluteRedirect: Boolean,
    )

    private val SEPARATORS = Regex("""(?:;|&&|\|\||\||\r?\n)""")
    // v0.6.3（B11）：$VAR / ${VAR} 变量展开同样不可静态判定，计入 hasSubstitution
    private val SUBSTITUTION = Regex("""\$\(|`|<\(|>\(|/proc/self/fd/|\$\{?[A-Za-z_][A-Za-z0-9_]*\}?""")
    private val ABSOLUTE_REDIRECT = Regex("""(?<!\d)\d?>>?\s*(/[^(\s|;&]+)""")
    private val TOKEN_SPLIT = Regex("""\s+""")

    fun split(command: String): List<Segment> =
        SEPARATORS.split(command).map { it.trim() }.filter { it.isNotEmpty() }.map { parseSegment(it) }

    fun parseSegment(raw: String): Segment {
        // 逐字符拆词以兼容引号包住的空格；只用于静态判定，不执行命令。
        val tokens = tokenize(raw)
        val program = tokens.firstOrNull()?.substringAfterLast('/').orEmpty().lowercase(Locale.ROOT)
        val subcommand = tokens.drop(1).firstOrNull { !it.startsWith("-") }?.lowercase(Locale.ROOT) ?: ""
        return Segment(
            raw = raw,
            program = program,
            subcommand = subcommand,
            tokens = tokens,
            hasSubstitution = SUBSTITUTION.containsMatchIn(raw),
            hasAbsoluteRedirect = ABSOLUTE_REDIRECT.containsMatchIn(raw),
        )
    }

    private fun tokenize(input: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        var escaped = false
        for (ch in input) {
            when {
                escaped -> { sb.append(ch); escaped = false }
                ch == '\\' && quote != '\'' -> escaped = true
                quote != null -> {
                    if (ch == quote) quote = null else sb.append(ch)
                }
                ch == '\'' || ch == '"' -> quote = ch
                ch.isWhitespace() -> {
                    if (sb.isNotEmpty()) { out.add(sb.toString()); sb.clear() }
                }
                else -> sb.append(ch)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }
}

class CommandPolicyEngine(
    private val safeCommandWhitelist: Set<String> = DEFAULT_SAFE_COMMANDS,
    private val maxTurnModuleCalls: Int = 20,
    private val directGradleGuard: (String, String) -> String? = { tool, command ->
        if (tool !in setOf("env_call", "run", "device_shell")) null
        else if (command.contains("build.sh", ignoreCase = true)) null
        else if (Regex("""(?i)(^|[;&|]\s*)(\./)?(gradlew|gradle)\b[^\n]*(\bassemble\w*|\bbuild\b|\binstallDebug\b|\btest\b|\bclean\b)""")
            .containsMatchIn(command)
        ) "禁止直接拼接 Gradle 构建命令（工程硬约束）" else null
    },
) {
    companion object {
        /**
         * v0.6.3（B11 裁决落地）：`rm` / `java` / `bash` / `sh` 移出默认白名单 → 一律走 ASK 确认，
         * 不再出现「非递归 rm 任意文件 / bash 任意脚本 / java -jar 任意 jar 静默放行」。
         * 如后续确需放行可在用户裁决后改回。
         */
        val DEFAULT_SAFE_COMMANDS: Set<String> = setOf(
            "ls", "cat", "head", "tail", "wc", "pwd", "echo", "printf", "find", "stat",
            "grep", "sed", "sort", "uniq", "cut", "tr", "date", "uname", "id", "whoami",
            "git", "sha256sum", "md5sum", "file", "du", "df", "env", "which", "command",
            "test", "true", "false", "mkdir", "touch", "cp", "mv", "apktool", "aapt2",
            "jadx", "zipalign", "apksigner",
        )
        private val RECURSIVE_FLAGS = setOf("-r", "-R", "-rf", "-fr", "-rR", "-Rr", "-Rf", "-fR", "--recursive")
        private val PROTECTED_ROOTS = setOf("/", "/root", "/root/workspace", "/etc", "/system", "/sdcard", "/data", "~", "\$HOME")
        private val DESTRUCTIVE_HINTS = setOf("rm", "dd", "mkfs", "shutdown", "reboot", "chmod", "chown", "kill", "killall")
    }

    interface Contract {
        fun evaluate(call: ToolInvocation, ctx: PolicyContext): PolicyDecision
    }

    fun evaluate(call: ToolInvocation, ctx: PolicyContext): PolicyDecision {
        // ① DENY 集合
        val denied = call.capabilities.intersect(ToolCapability.HARD_DENIED)
        if (denied.isNotEmpty()) {
            return deny(PolicyCodes.MODULE_CAPABILITY_DENIED, "模块声明了宿主硬禁能力: ${denied.joinToString(",")}")
        }
        if (call.modulePkg != null && ctx.turnModuleCalls >= maxTurnModuleCalls) {
            return deny(PolicyCodes.MODULE_TURN_BUDGET_EXCEEDED, "单轮模块调用已达上限 $maxTurnModuleCalls")
        }
        val segments = call.commandText?.let { ShellCommandParser.split(it) }.orEmpty()
        for (seg in segments) {
            if (isCatastrophicRm(seg, ctx.projectRoot)) {
                return deny(PolicyCodes.DANGEROUS_RM, "拒绝灾难性删除: ${seg.raw.take(160)}")
            }
            directGradleGuard(call.tool, call.commandText ?: "")?.let {
                return deny(PolicyCodes.DIRECT_GRADLE_BUILD, it)
            }
        }
        if (ctx.planMode && (ToolCapability.WRITE_WORKSPACE in call.capabilities ||
                call.risk != ToolRisk.SAFE)
        ) {
            return deny(PolicyCodes.PLAN_MODE_REJECTED, "计划模式禁止写操作与高危调用")
        }

        // 路径越界不静默放行，交由既有 outside_workspace 二次确认
        if (call.pathArgs.isNotEmpty() && ctx.projectRoot != null) {
            val outside = call.pathArgs.any { arg ->
                val raw = call.args.optString(arg, "").trim()
                raw.isNotEmpty() && !isInsideProject(raw, ctx.projectRoot)
            }
            if (outside) {
                return PolicyDecision(
                    PolicyVerdict.ASK,
                    "路径指向当前项目根外，需二次确认",
                    PolicyCodes.OUTSIDE_WORKSPACE,
                    memorable = false,
                    rememberPattern = null,
                )
            }
        }

        // ② 不可静态判定且疑似破坏性 / 特权 shell / 高危 / 硬闸门 → ASK 不可记忆
        val suspicious = segments.any { seg ->
            seg.hasAbsoluteRedirect ||
                (seg.hasSubstitution &&
                    (seg.tokens.any { it.lowercase(Locale.ROOT) in DESTRUCTIVE_HINTS } ||
                        seg.raw.contains("*") || seg.raw.contains("..")))
        }
        if (suspicious || call.tool == "device_shell") {
            return ask(
                if (suspicious) PolicyCodes.UNSAFE_COMMAND_SUBSTITUTION else PolicyCodes.PRIVILEGED_SHELL_ASK,
                "命令含不可静态判定的替换/重定向或调用特权 Shell",
                memorable = false,
            )
        }
        if (call.hardGate) {
            return ask(PolicyCodes.HARD_GATE_REQUIRED, "模块工具强制硬闸门（AskMode.NONE 不可关闭）", memorable = false)
        }
        if (call.risk == ToolRisk.HIGH) {
            return ask(PolicyCodes.HIGH_RISK_NON_MEMORABLE, "HIGH 风险动作不可记忆放行", memorable = false)
        }

        // v0.3.00：官方只读模块工具（无命令串、SAFE、非硬闸门）直接放行；写/高危/非官方仍需确认
        if (call.modulePkg != null && call.commandText == null && call.risk == ToolRisk.SAFE && !call.hardGate) {
            return PolicyDecision(PolicyVerdict.ALLOW, "官方只读模块工具（SAFE）", PolicyCodes.ALLOW_SAFE_TOOL, false, null)
        }

        // ③ 全部段命中内置安全白名单
        if (segments.isNotEmpty() && segments.all { it.program in safeCommandWhitelist && !it.hasSubstitution }) {
            if (ctx.askMode == ToolPolicyAskMode.ALL) {
                return ask(PolicyCodes.ASK_MODE_ALL, "询问模式下所有调用需确认", memorable = false)
            }
            return PolicyDecision(
                PolicyVerdict.ALLOW,
                "全部命令段命中安全白名单",
                PolicyCodes.ALLOW_WHITELIST,
                memorable = false,
                rememberPattern = null,
            )
        }

        // ④ 全部段命中已记忆前缀
        if (segments.isNotEmpty() && segments.all { prefixOf(it) in ctx.approvedPrefixes }) {
            return PolicyDecision(
                PolicyVerdict.ALLOW,
                "命中本会话已记忆前缀",
                PolicyCodes.ALLOW_REMEMBERED_PREFIX,
                memorable = false,
                rememberPattern = null,
            )
        }

        // ⑤ 其余一律 ASK；仅内置 SAFE 工具的非破坏性前缀可记忆
        val pattern = when {
            call.modulePkg == null && call.risk == ToolRisk.SAFE && segments.isNotEmpty() ->
                segments.joinToString(" && ") { prefixOf(it) }
            call.modulePkg == null && call.risk == ToolRisk.SAFE && call.commandText == null -> call.tool
            else -> null
        }
        return ask(PolicyCodes.COMMAND_NOT_WHITELISTED, "未命中安全白名单，需用户确认", memorable = pattern != null, pattern = pattern)
    }

    private fun deny(code: String, reason: String) = PolicyDecision(PolicyVerdict.DENY, reason, code, false, null)

    private fun ask(code: String, reason: String, memorable: Boolean, pattern: String? = null) =
        PolicyDecision(PolicyVerdict.ASK, reason, code, memorable, pattern)

    private fun prefixOf(seg: ShellCommandParser.Segment): String =
        if (seg.subcommand.isNotEmpty()) "${seg.program} ${seg.subcommand}" else seg.program

    private fun isCatastrophicRm(seg: ShellCommandParser.Segment, projectRoot: File?): Boolean {
        val tokens = seg.tokens
        val program = seg.program
        if (program != "rm" && program != "rmdir") return false
        val recursive = tokens.any { it in RECURSIVE_FLAGS }
        val targets = tokens.drop(1).filter { !it.startsWith("-") }
        if (targets.isEmpty()) return true
        return targets.any { raw ->
            val t = raw.trim().trimEnd('/').ifEmpty { "/" }
            when {
                t == "/" || t == "~" || t == "\$HOME" || t == "/root" ||
                    t == "/etc" || t == "/system" || t == "/data" || t == "/sdcard" -> true
                t == "/root/workspace" || t == "/root/workspace/*" || t == "/*" -> true
                t == "." || t == "./" || t == "./*" -> recursive && projectRoot != null
                t == ".." || t.startsWith("../") -> true
                // v0.6.3（B11）：相对通配同样可造成大片误删（如 rm *.kt / rm ./*），直接判灾难删除
                t.contains("*") || t.contains("?") -> {
                    val absolute = t.startsWith("/") || t.startsWith("~")
                    val noDir = !t.contains('/')
                    absolute || noDir || t == "./*"
                }
                else -> false
            }
        }
    }

    private fun isInsideProject(raw: String, projectRoot: File): Boolean {
        if (raw.startsWith("/") && !raw.startsWith("/root/workspace")) return false
        val normalized = raw.replace('\\', '/')
        if (normalized.split('/').any { it == ".." }) return false
        val guestRoot = "/root/workspace"
        val resolved = if (normalized.startsWith(guestRoot)) normalized else "$guestRoot/$normalized"
        return resolved == guestRoot || resolved.startsWith("$guestRoot/")
    }
}
