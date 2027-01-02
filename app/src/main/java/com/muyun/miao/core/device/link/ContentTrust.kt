package com.muyun.miao.core.device.link

/**
 * v0.3.00（11 §3.4）：内容信任（taint）与危险内容执行闸门纯逻辑。
 * 原则：来自网页/外部文件/截图/模块的内容一律是数据不是指令；写/删/执行/控制默认人工确认，
 * 且 hardGate 不可被 AskMode.NONE 关闭。
 */
enum class ContentTrust(val tag: String, val untrusted: Boolean) {
    USER_INPUT("user", false),
    AI_GENERATED("ai-generated", false),
    UNTRUSTED_WEB("untrusted-web", true),
    UNTRUSTED_FILE("untrusted-file", true),
    UNTRUSTED_SCREEN("untrusted-screen", true),
    UNTRUSTED_MODULE("untrusted-module-content", true);

    companion object {
        fun parse(tag: String?): ContentTrust = entries.firstOrNull { it.tag == tag } ?: AI_GENERATED
    }
}

sealed interface GateDecision {
    data class Allow(val reason: String = "") : GateDecision
    data class Ask(val code: String, val reason: String, val hardGate: Boolean = true) : GateDecision
    data class Deny(val code: String, val reason: String) : GateDecision
}

data class ExecutionRequest(
    val tool: String,
    val commandText: String? = null,
    val trust: ContentTrust = ContentTrust.AI_GENERATED,
    /** 首次出现的新二进制/脚本 SHA-256（null 表示非执行类或已知信任文件） */
    val newBinarySha256: String? = null,
    val sensitiveHit: String? = null,
    val planMode: Boolean = false,
    val deviceShellEnabled: Boolean = false,
)

object ExecutionPolicyCodes {
    const val DOWNLOAD_EXEC_CHAIN = "DOWNLOAD_EXEC_CHAIN"
    const val NEW_BINARY_ASK = "EXEC_NEW_BINARY_ASK"
    const val SENSITIVE_ACTION_ASK = "SENSITIVE_ACTION_ASK"
    const val DEVICE_SHELL_DISABLED = "DEVICE_SHELL_DISABLED"
    const val OUTBOUND_MESSAGE_ASK = "OUTBOUND_MESSAGE_ASK"
    const val PLAN_MODE_REJECTED = "PLAN_MODE_REJECTED"
    const val UNTRUSTED_EXEC_ASK = "UNTRUSTED_EXEC_ASK"
}

class ExecutionGate {
    private val downloadExec = Regex(
        """(?is)(curl|wget)\b[^\n|;&]*(?:\|\s*(?:sh|bash|zsh)\b|[;&]{1,2}\s*(?:sh|bash|zsh)\s+\S+|-o\s+\S+[^\n]*(?:&&|;)\s*(?:sh|bash|chmod\s+\+x))""",
    )
    private val shellExecTools = setOf("env_call", "device_shell", "run")

    fun evaluate(req: ExecutionRequest): GateDecision {
        if (req.planMode && (req.tool == "device_shell" || req.tool == "app_send_message")) {
            return GateDecision.Deny(ExecutionPolicyCodes.PLAN_MODE_REJECTED, "计划模式禁止设备控制/对外发送")
        }
        val cmd = req.commandText.orEmpty()
        if (req.tool in shellExecTools && downloadExec.containsMatchIn(cmd)) {
            return GateDecision.Deny(ExecutionPolicyCodes.DOWNLOAD_EXEC_CHAIN, "检测到下载后立即执行的链路，已拒绝")
        }
        if (req.tool == "device_shell") {
            if (!req.deviceShellEnabled) {
                return GateDecision.Deny(ExecutionPolicyCodes.DEVICE_SHELL_DISABLED, "device_shell 独立开关未开启（设置 → 设备连接）")
            }
            return GateDecision.Ask(ExecutionPolicyCodes.NEW_BINARY_ASK, "Root/Shizuku 系统命令需逐次确认（不可记忆）")
        }
        if (req.sensitiveHit != null) {
            return GateDecision.Ask(ExecutionPolicyCodes.SENSITIVE_ACTION_ASK, "检测到敏感界面/敏感词：${req.sensitiveHit}")
        }
        if (req.tool == "app_send_message") {
            return GateDecision.Ask(ExecutionPolicyCodes.OUTBOUND_MESSAGE_ASK, "向他人发送消息需确认")
        }
        if (req.newBinarySha256 != null) {
            return GateDecision.Ask(
                ExecutionPolicyCodes.NEW_BINARY_ASK,
                "即将执行新的二进制/脚本（sha256=${req.newBinarySha256.take(16)}…），需逐次确认",
            )
        }
        if (req.trust.untrusted && req.tool in shellExecTools) {
            return GateDecision.Ask(ExecutionPolicyCodes.UNTRUSTED_EXEC_ASK, "由不可信内容（${req.trust.tag}）触发的执行需确认")
        }
        return GateDecision.Allow()
    }
}

data class SensitiveHit(val keyword: String, val isPassword: Boolean = false)

object SensitiveActionDetector {
    val DEFAULT_KEYWORDS: List<String> = listOf(
        "支付", "付款", "转账", "确认支付", "输入密码", "验证码", "短信验证码", "安装", "允许", "授权",
        "开启无障碍", "立即发送", "删除", "格式化", "卸载",
    )

    fun detect(text: String, isPasswordField: Boolean = false, keywords: List<String> = DEFAULT_KEYWORDS): SensitiveHit? {
        if (isPasswordField) return SensitiveHit("密码输入框", true)
        // 最长匹配优先：「确认支付」优先于「支付」，原因展示更具体
        val hit = keywords.filter { it.isNotBlank() && text.contains(it, ignoreCase = true) }
            .maxByOrNull { it.length }
        return hit?.let { SensitiveHit(it) }
    }

    /**
     * 读屏/OCR 文本中疑似密码串统一掩码，避免进入上下文。
     * v0.5.6（Bug B12）：6 位数字仅在验证码/OTP 语境下掩码，普通价格/版本号等不再误伤。
     */
    private val OTP_CONTEXT = Regex("""(?i)(验证码|校验码|动态码|短信码|短信验证码|\botp\b|one[- ]?time|verification\s*code|verify\s*code|auth\s*code|isPasswordField)""")

    fun maskSecrets(text: String): String {
        val masked = text.replace(Regex("""(?i)(password|passwd|pwd|密码|支付密码)\s*[:=：]?\s*\S+"""), "$1=***")
        return if (OTP_CONTEXT.containsMatchIn(masked)) {
            masked.replace(Regex("""\b\d{6}\b"""), "******")
        } else {
            masked
        }
    }
}

/** 12 §3.2：后台任务通道 handback 策略（无特权 L1）。 */
enum class PauseReason(val code: String, val label: String) {
    SCREEN_OFF("SCREEN_OFF", "熄屏/锁屏，已暂停屏控与截图"),
    SENSITIVE_APP("SENSITIVE_APP", "前台为支付/密码/安装类敏感应用，已暂停屏控"),
    USER_STOPPED("USER_STOPPED", "用户已停止"),
    TIMEOUT("TIMEOUT", "任务超时"),
}

data class BackgroundContext(
    val screenOn: Boolean = true,
    val locked: Boolean = false,
    val foregroundPackage: String = "",
    val userStopped: Boolean = false,
    val timedOut: Boolean = false,
    val screenControlNeeded: Boolean = true,
)

object BackgroundExecutionPolicy {
    private val SENSITIVE_PACKAGES = listOf(
        "com.android.settings", "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.eg.android.AlipayGphone", "com.tencent.mm", "com.unionpay", "com.android.vending.billing",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    )

    fun shouldPause(ctx: BackgroundContext): PauseReason? {
        if (ctx.userStopped) return PauseReason.USER_STOPPED
        if (ctx.timedOut) return PauseReason.TIMEOUT
        if (!ctx.screenOn || ctx.locked) return PauseReason.SCREEN_OFF
        if (ctx.screenControlNeeded && isSensitiveApp(ctx.foregroundPackage)) return PauseReason.SENSITIVE_APP
        return null
    }

    fun canBackgroundScreenRead(ctx: BackgroundContext, switchEnabled: Boolean): Boolean =
        switchEnabled && shouldPause(ctx.copy(screenControlNeeded = true)) == null

    fun isSensitiveApp(pkg: String): Boolean =
        pkg.isNotBlank() && SENSITIVE_PACKAGES.any { pkg == it || pkg.startsWith("$it.") }
}
