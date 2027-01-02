package com.muyun.miao.core.ai

/**
 * v0.6.0：工具/对话失败自检诊断（结构化归因 + 严格自检块 + 重试/终止决策）。
 *
 * 设计目标（用户 2027-01-02 反馈）：
 * - 工具调用失败不得静默包装，也不得输出「未归类失败」；错误必须命中四类之一：
 *   SECTION_OR_SUBSECTION_NOT_FOUND / DICT_KEY_OR_INDEX_MISSING / TOOL_RUNTIME_EXCEPTION / STATE_DESYNC_OR_ABORTED；
 * - 明确区分「软件自身」与「外部工具/环境」问题，并给出类别说明；
 * - 自检块严格包含六项：错误分类 / 根因定位 / 关键上下文 / 建议修复动作 / 状态决策 / UI 状态同步；
 * - 连续失败达上限须终止并输出「当前状态 / 失败次数 / 最后一次根因 / 下一步可执行建议」。
 */
data class FailureDiagnosis(
    val category: String,
    val reason: String,
    val suggestion: String,
    val evidence: String = "",
    val errorClass: String = ToolFailureDiagnosis.CLASS_RUNTIME,
    val origin: String = ToolFailureDiagnosis.ORIGIN_EXTERNAL,
    val keyContext: String = evidence,
    val decision: String = ToolFailureDiagnosis.DECISION_CONTINUE,
    val uiState: String = ToolFailureDiagnosis.UI_RUNNING,
) {
    /** 明确区分软件自身问题 / 外部工具或环境问题。 */
    fun originLabel(): String = origin

    /** 类别中文说明（用于界面与自检摘要）。 */
    fun classExplanation(): String = ToolFailureDiagnosis.explain(errorClass)

    /** 追加到工具输出末尾（模型可见，也会随报错日志一起复制反馈）。严格六字段。 */
    fun block(): String = buildString {
        append("【AI 自检 · 失败原因】\n")
        append("错误分类：").append(errorClass).append('\n')
        append("根因定位：[").append(origin).append("] ").append(reason).append('\n')
        append("关键上下文：").append(keyContext.ifBlank { evidence.ifBlank { "（无附加上下文）" } }).append('\n')
        append("建议修复动作：").append(suggestion).append('\n')
        append("状态决策：").append(decision).append('\n')
        append("UI 状态同步：").append(uiState)
    }

    /** 一行摘要（界面折叠态 / 小字号提示）。 */
    fun oneLine(): String = "$errorClass · $origin：$reason"

    fun withDecision(decision: String, uiState: String): FailureDiagnosis =
        copy(decision = decision, uiState = uiState)

    fun isTerminal(): Boolean = decision == ToolFailureDiagnosis.DECISION_STOP
}

object ToolFailureDiagnosis {

    const val CLASS_SECTION = "SECTION_OR_SUBSECTION_NOT_FOUND"
    const val CLASS_DICT = "DICT_KEY_OR_INDEX_MISSING"
    const val CLASS_RUNTIME = "TOOL_RUNTIME_EXCEPTION"
    const val CLASS_DESYNC = "STATE_DESYNC_OR_ABORTED"

    val ALL_CLASSES: Set<String> = setOf(CLASS_SECTION, CLASS_DICT, CLASS_RUNTIME, CLASS_DESYNC)

    const val ORIGIN_SOFTWARE = "软件自身"
    const val ORIGIN_EXTERNAL = "外部工具/环境"

    const val DECISION_CONTINUE = "继续修复"
    const val DECISION_STOP = "终止并返回错误"
    const val DECISION_WAIT_RETRY = "等待用户重试"

    const val UI_RUNNING = "运行中"
    const val UI_FAILED = "已失败"
    const val UI_INTERRUPTED = "已中断"

    private const val BLOCK_MARKER = "【AI 自检 · 失败原因】"
    /** 同一工具/参数失败 2 次后禁止原样重试；该阈值用于「第 N 次失败」自动终止决策。 */
    const val MAX_IDENTICAL_ATTEMPTS = 2
    /** 连续工具失败上限（含修正后的再次失败）：达到即终止工具循环并返回失败摘要。 */
    const val MAX_CONSECUTIVE_FAILURES = 3

    /** 同一工具+参数签名（重试计数键）：工具名归一化 + 参数文本去首尾空白。 */
    fun toolSignature(tool: String, args: Any?): String =
        tool.trim().lowercase() + "|" + (args?.toString() ?: "").trim()

    /** 统一重试闸门：同一工具+参数连续失败 2 次后禁止原样重试。 */
    fun shouldBlockOriginalRetry(priorSameFailures: Int): Boolean =
        priorSameFailures >= MAX_IDENTICAL_ATTEMPTS

    /** 统一终止判定：原样重试被阻止，或连续失败（含修正后再次失败）达到上限。 */
    fun shouldTerminateToolLoop(consecutiveFailures: Int, blockedOriginalRetry: Boolean): Boolean =
        blockedOriginalRetry || consecutiveFailures >= MAX_CONSECUTIVE_FAILURES

    /** 错误分类中文说明（界面需清晰展示「错误类别说明」）。 */
    fun explain(errorClass: String): String = when (errorClass) {
        CLASS_SECTION -> "二进制/固件节表解析失败：文件截断、节表或子节偏移越界、非标准或加密固件、文件大小与头信息不一致"
        CLASS_DICT -> "动态段/节索引缺失或字典键/下标不存在（KeyError/IndexError）"
        CLASS_RUNTIME -> "工具运行时出现未预期异常（保留原始首行报错与关键上下文）"
        CLASS_DESYNC -> "会话/界面状态不同步：显示运行中但任务已中断/待重试，且无新增有效工具输出"
        else -> "工具运行时异常"
    }

    fun classLabel(errorClass: String): String = when (errorClass) {
        CLASS_SECTION -> "二进制节/子节解析越界"
        CLASS_DICT -> "字典/索引缺失"
        CLASS_RUNTIME -> "工具运行时异常"
        CLASS_DESYNC -> "会话/界面状态不同步"
        else -> "工具运行时异常"
    }

    /**
     * 根据工具名与报错输出推断失败原因；输出为空返回 null。
     * @param attempt 同一工具+参数连续失败次数（1 起）；>= [MAX_IDENTICAL_ATTEMPTS] 时输出必须提示禁止原样重试。
     * @param forceTerminal 已达终止条件（禁止原样重试 / 连续失败上限 / 会话中断），状态决策改为终止。
     * @param finalized UI 侧对历史报错做兜底诊断时为 true（任务已结束，状态为已失败）。
     */
    fun diagnose(
        tool: String,
        output: String,
        attempt: Int = 1,
        forceTerminal: Boolean = false,
        finalized: Boolean = false,
    ): FailureDiagnosis? {
        val text = output.trim()
        if (text.isEmpty()) return null
        // 已有自检块（日志里含上一轮追加的诊断）时直接解析复用，避免重复匹配
        existingBlock(text)?.let { return it }

        val low = text.lowercase()
        val context = extractContext(text)
        val firstLine = firstNonBlankLine(text)
        val pythonFirstError = Regex("""(?i)\b([A-Za-z_][A-Za-z0-9_.]*(?:Error|Exception))\s*:\s*([^\n\r]+)""")
            .find(text)?.value?.trim().orEmpty()
        val hasTraceback = low.contains("traceback (most recent call last)") || pythonFirstError.isNotBlank()

        fun evidenceOf(pred: (String) -> Boolean): String =
            text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && pred(it.lowercase()) }.orEmpty().take(220)

        fun build(
            category: String,
            reason: String,
            suggestion: String,
            evidence: String,
            errorClass: String,
            origin: String,
            keyContext: String = context,
        ): FailureDiagnosis {
            var d = FailureDiagnosis(
                category = category,
                reason = reason,
                suggestion = suggestion,
                evidence = evidence,
                errorClass = errorClass,
                origin = origin,
                keyContext = keyContext,
                decision = DECISION_CONTINUE,
                uiState = UI_RUNNING,
            )
            if (forceTerminal || finalized || attempt >= MAX_CONSECUTIVE_FAILURES) {
                d = d.withDecision(DECISION_STOP, UI_FAILED)
            } else if (attempt >= MAX_IDENTICAL_ATTEMPTS) {
                // 第 2 次相同失败：允许继续修复，但必须禁止原样重试并修改解析逻辑
                d = d.copy(
                    suggestion = "禁止原样重试同一工具+参数。$suggestion",
                    decision = DECISION_CONTINUE,
                    uiState = UI_RUNNING,
                )
            }
            return d
        }

        // 0) 会话/界面状态不同步（无新增有效工具输出但 UI 仍显示运行中）
        if (low.contains("state_desync") || low.contains("ui 状态不同步") || low.contains("会话显示运行中") ||
            low.contains("界面显示运行中但已中断") || low.contains("state desync") || low.contains("会话状态不同步")
        ) {
            return diagnoseStateDesync(tool, text)
        }

        // 1) SECTION_OR_SUBSECTION_NOT_FOUND：ValueError: subsection not found / section not found
        if (Regex("""(?i)\b(?:sub\s*section|section)\s+not\s+found\b""").containsMatchIn(text) ||
            low.contains("subsection not found") || low.contains("section not found")
        ) {
            val fs = contextValue(context, "filesize")
            val fsText = if (fs.isNotBlank()) "（filesize $fs）" else ""
            val kind = if (low.contains("subsection")) "子节（subsection）" else "节（section）"
            return build(
                category = "二进制节/子节解析越界",
                reason = "二进制/固件文件解析时${kind}查找失败$fsText：文件可能被截断、节表/子节偏移越界、为非标准或加密固件，或文件实际大小与头信息声明不一致，解析脚本按固定偏移硬解析导致越界。",
                suggestion = "先校验文件大小与 ELF/固件头、节表（e_shoff/e_shnum/e_shstrndx 或固件头长度）是否一致；检查节表/子节偏移是否越界，禁止固定偏移硬解析；改用安全探测（readelf -h/-S、边界检查、缺失节安全跳过）后再重试。",
                evidence = context.ifBlank { firstLine.take(200) },
                errorClass = CLASS_SECTION,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 2) DICT_KEY_OR_INDEX_MISSING：KeyError: 5 / IndexError: ...
        val keyMatch = Regex("""(?i)\b(KeyError|IndexError)\s*:\s*([^\n\r]+)""").find(text)
        if (keyMatch != null) {
            val key = keyMatch.groupValues[2].trim()
            val dyn = contextValue(context, "dyn")
            val dynText = if (dyn.isNotBlank()) "（$dyn）" else ""
            return build(
                category = "字典/索引缺失",
                reason = "字典/索引访问缺失键或下标越界（${keyMatch.value.trim().take(80)}）$dynText：动态段/节索引缺失、字典映射未初始化，或 dyn 地址/大小对应表项不存在（索引超出表长）。",
                suggestion = "先判断索引是否在表长范围内（0 <= index < len(table)），用 .get()/默认分支替代直接下标并打印缺失键与可用键集合（或表长范围）；核对动态段 dyn 地址/大小与表项映射，无法映射时安全跳过，再重试。",
                evidence = context.ifBlank { keyMatch.value.trim() },
                errorClass = CLASS_DICT,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 3) 路径不存在（最常见：容器/项目目录未创建或未挂载）
        if (low.contains("no such file or directory") || low.contains("[path_not_found]") ||
            low.contains("找不到要安装的文件") || low.contains("找不到 mcp 配置文件")
        ) {
            val pathLine = Regex("""([/\w.\-:]+)[^\n]*?:\s*no such file or directory""", RegexOption.IGNORE_CASE)
                .find(text)?.value?.take(160).orEmpty()
            val ev = pathLine.ifBlank { evidenceOf { it.contains("no such file or directory") || it.contains("path_not_found") } }
            return build(
                category = "路径不存在",
                reason = "命令或工具引用的路径在工作区/沙盒内不存在（项目目录未创建或未映射、路径拼写/大小写不符、或工作区根切换后目录不在当前根下）。",
                suggestion = "先用 list_files / ls 确认目录；命令使用相对路径或容器内 /root/workspace/projects/<项目>；目录缺失时先创建项目或由系统自动映射后再执行。",
                evidence = ev,
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 4) 架构不匹配（x86_64 二进制在 arm64 手机上执行）
        if (low.contains("exec format error") || low.contains("cannot execute binary file") ||
            low.contains("wrong architecture") || low.contains("not executable: 32-bit")
        ) {
            return build(
                category = "CPU 架构不匹配",
                reason = "执行的二进制/工具是 x86_64（或其它架构）版本，无法在当前手机（多为 arm64）上运行。",
                suggestion = "改用 ARM 版工具（android 环境会安装 ARM 版 aapt2/zipalign 等），或通过 env_install 重新安装适配当前架构的环境。",
                evidence = evidenceOf { it.contains("exec format error") || it.contains("binary file") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 5) 权限不足
        if (low.contains("permission denied") || low.contains("eacces") || low.contains("operation not permitted") ||
            low.contains("read-only file system")
        ) {
            return build(
                category = "权限不足",
                reason = "当前沙盒/进程无权访问目标文件或目录（未授予所有文件访问权限、访问了应用私有目录，或目标是只读挂载）。",
                suggestion = "在设置授予文件访问权限；私有目录（/data/app 等）需要 Shizuku/Root 或先用工具暂存到工作区；避免写入只读挂载目录。",
                evidence = evidenceOf { it.contains("permission denied") || it.contains("operation not permitted") || it.contains("read-only") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 6) 命令/依赖缺失
        if (low.contains("command not found") || Regex("""line \d+: [\w.\-]+: not found""").containsMatchIn(low) ||
            low.contains(": not found") || low.contains("is not recognized as an internal")
        ) {
            val cmd = Regex("""([\w.\-]+): (command )?not found""").find(low)?.groupValues?.getOrNull(1).orEmpty()
            return build(
                category = "缺少命令或依赖",
                reason = "运行环境里没有安装该命令/依赖${if (cmd.isNotBlank()) "（$cmd）" else ""}，或 PATH 未包含其目录。",
                suggestion = "用 env_list / env_check 查看已安装环境；用 env_install 安装对应环境（quick/compile/reverse/android），或改用内置工具完成同一操作。",
                evidence = evidenceOf { it.contains("not found") || it.contains("not recognized") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 6.5) MCP 注册/连接/鉴权失败（v0.6.6）：优先于通用网络与 401 规则，避免误判成「AI API Key 问题」
        if (low.contains("已注册但连接失败") || low.contains("连接失败排查") ||
            (low.contains("mcp") && (low.contains("http 401") || low.contains("cleartext") || low.contains("tls")))
        ) {
            val failLine = text.lineSequence().map { it.trim() }.firstOrNull {
                it.contains("已注册但连接失败") || it.contains("连接失败：") || it.contains("HTTP 401")
            }.orEmpty().take(240)
            val ev = failLine.ifBlank { evidenceOf { it.contains("失败") || it.contains("401") } }
            val (category, reason, suggestion) = when {
                low.contains("cleartext") -> Triple(
                    "MCP 连接失败（明文 HTTP 被系统拦截）",
                    "MCP 地址是明文 http://，但被 Android 网络策略禁止明文流量（CLEARTEXT ... not permitted by network security policy），请求在发出前即被拦截。",
                    "安装 v0.6.6 及以上版本（已允许局域网明文 MCP）；确认地址以 http:// 开头且手机能访问该 IP:端口；保存后在「设置 → MCP 服务」点「测试连接」验证。",
                )
                low.contains("tls") || low.contains("ssl") || low.contains("handshake") -> Triple(
                    "MCP 连接失败（TLS 与协议不匹配）",
                    "MCP 地址写的是 https://，但目标端口实际是纯 HTTP 服务（TLS 握手失败：Unable to parse TLS packet header）。",
                    "在「设置 → MCP 服务」把该服务地址的 https:// 改为 http://（如 http://192.168.1.11:9945/mcp）；局域网地址新版会自动尝试 http 回退，公网地址不会降级。",
                )
                low.contains("401") || low.contains("鉴权") || low.contains("unauthorized") -> Triple(
                    "MCP 鉴权失败（HTTP 401）",
                    "MCP 服务要求鉴权，但当前没有携带有效的 Authorization 令牌（或令牌错误/已过期）。",
                    "在「设置 → MCP 服务」编辑该服务填写访问令牌（Token，自动作为 Authorization: Bearer 发送）或请求头 Authorization: Bearer <令牌>，保存后点「测试连接」；AI 重新注册时传 token 参数。",
                )
                low.contains("无法连接") || low.contains("连接超时") || low.contains("refused") ||
                    low.contains("timeout") || low.contains("connect") -> Triple(
                    "MCP 连接失败（服务不可达）",
                    "无法连接到 MCP 服务地址（服务未启动、IP/端口不对、手机与电脑不在同一局域网或被防火墙拦截）。",
                    "确认 MCP 服务已启动并监听 0.0.0.0（而非仅 127.0.0.1）且端口可达；手机与电脑处于同一局域网；用 http:// 地址并在设置页点「测试连接」验证后再重试。",
                )
                else -> Triple(
                    "MCP 连接失败",
                    "MCP 服务注册/连接失败：${ev.take(160).ifBlank { "未知原因" }}。",
                    "核对地址是否为 Streamable HTTP 端点（通常以 /mcp 结尾）、是否需要令牌；在「设置 → MCP 服务」点「测试连接」查看具体报错。",
                )
            }
            return build(
                category = category,
                reason = reason,
                suggestion = suggestion,
                evidence = ev,
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
                keyContext = ev,
            )
        }

        // 6.6) 设备控制独立开关未开启（device_shell）
        if (low.contains("[device_shell_disabled]") || low.contains("device_shell 独立开关未开启")) {
            return build(
                category = "设备控制权限未开启",
                reason = "调用了 device_shell，但「设置 → 设备连接」里的 device_shell（root/Shizuku）独立开关处于关闭状态，工具被硬闸门直接拒绝。",
                suggestion = "不要继续重复调用 device_shell；改用 env_call/env_list 等沙盒内工具完成任务，或提示用户到「设置 → 设备连接」开启 device_shell 开关后再试。",
                evidence = evidenceOf { it.contains("device_shell", ignoreCase = true) },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 6.7) 交付校验未通过（deliver）
        if (low.contains("交付校验未通过")) {
            return build(
                category = "交付校验未通过",
                reason = "deliver 的交付清单没有包含用户要求的成品类型（例如用户要文档成品，但清单里没有 .md/.txt/.docx 等完整文档文件），或成品尚未真正生成。",
                suggestion = "先在工作区生成并确认成品文件存在（用户要文档就产出完整文档文件，要 APK 就构建 APK），再把成品文件路径放入 deliver 的交付清单重新交付；不要重复提交同一清单。",
                evidence = evidenceOf { it.contains("交付校验未通过") || it.contains("交付清单") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 7) 网络 / 连接失败
        if (low.contains("connection refused") || low.contains("connectexception") || low.contains("failed to connect") ||
            low.contains("unknownhost") || low.contains("unable to resolve host") || low.contains("network is unreachable") ||
            low.contains("no route to host") || low.contains("socket") && low.contains("timeout") ||
            low.contains("timed out") || low.contains("timeout") || low.contains("econnrefused") ||
            low.contains("broken pipe") || low.contains("sslhandshake") || low.contains("handshake failed") ||
            low.contains("connection reset")
        ) {
            return build(
                category = "网络/连接失败",
                reason = "请求目标不可达或超时（服务未启动、地址/端口错误、127.0.0.1 实际指的是手机本机、代理或网络限制、或对端超时断开）。",
                suggestion = "确认目标服务已启动并监听正确端口（如本机 MCP 桥接需在手机上运行）；核对 URL/端口/代理；稍后重试或用 env_check 检查容器网络。",
                evidence = evidenceOf {
                    it.contains("connection") || it.contains("timeout") || it.contains("timed out") ||
                        it.contains("unknownhost") || it.contains("ssl") || it.contains("econnrefused")
                },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 8) API 鉴权 / 余额 / 限流 / 参数 / 服务端错误
        if (Regex("""(?<![0-9])(401|403)(?![0-9])""").containsMatchIn(low) || low.contains("unauthorized") ||
            low.contains("invalid api key") || low.contains("incorrect api key") || low.contains("鉴权失败") ||
            low.contains("authentication")
        ) {
            return build(
                category = "API 鉴权失败",
                reason = "API Key 缺失、错误或已过期/该 Key 无权访问所填模型（401/403）。",
                suggestion = "到「设置 → AI」重新填写正确的 API Key、Base URL 与模型名，保存后重新发送即可立即生效。",
                evidence = evidenceOf { it.contains("401") || it.contains("403") || it.contains("unauthorized") || it.contains("api key") || it.contains("鉴权") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }
        if (Regex("""(?<![0-9])402(?![0-9])""").containsMatchIn(low) || low.contains("insufficient") ||
            low.contains("quota") || low.contains("余额不足") || low.contains("balance")
        ) {
            return build(
                category = "余额/额度不足",
                reason = "账户余额不足、额度用尽或触发服务商配额限制。",
                suggestion = "到服务商控制台充值或提高额度，或在设置里切换其它可用供应商/模型。",
                evidence = evidenceOf { it.contains("insufficient") || it.contains("quota") || it.contains("余额") || it.contains("402") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }
        if (Regex("""(?<![0-9])429(?![0-9])""").containsMatchIn(low) || low.contains("rate limit") ||
            low.contains("too many requests")
        ) {
            return build(
                category = "请求被限流",
                reason = "短时间内请求过多，被服务商限流（429）。",
                suggestion = "等待片刻后重试；减少并发/自动续跑频率，或切换其它供应商/模型。",
                evidence = evidenceOf { it.contains("429") || it.contains("rate limit") || it.contains("too many") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }
        if (Regex("""(?<![0-9])400(?![0-9])""").containsMatchIn(low) || low.contains("invalid_request") ||
            low.contains("模型不存在") || low.contains("model not found") || low.contains("reasoning_content") ||
            low.contains("参数错误") || low.contains("max_tokens")
        ) {
            return build(
                category = "请求参数/模型不被接受",
                reason = "请求格式、参数或模型名被服务端拒绝（400）：常见为模型名不存在、上下文超限、思考模式字段（reasoning_content）未回传。",
                suggestion = "核对模型名与参数；DeepSeek 思考模式带 tools 时需回传历史 reasoning_content；缩短上下文或开启压缩后重试。",
                evidence = evidenceOf { it.contains("400") || it.contains("invalid") || it.contains("模型") || it.contains("reasoning_content") || it.contains("参数") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }
        if (Regex("""(?<![0-9])(500|502|503|504)(?![0-9])""").containsMatchIn(low) ||
            low.contains("internal server error") || low.contains("service unavailable") || low.contains("overloaded")
        ) {
            return build(
                category = "服务端临时故障",
                reason = "服务商接口返回 5xx / 过载，通常为临时故障。",
                suggestion = "稍后重试；若持续失败切换供应商/模型，或查看服务商状态页。",
                evidence = evidenceOf { it.contains("500") || it.contains("502") || it.contains("503") || it.contains("504") || it.contains("server error") || it.contains("unavailable") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 9) 编译 / 构建失败
        if (low.contains("build failed") || low.contains("compilation failed") || low.contains("compile error") ||
            low.contains("compilation error") || low.contains("unresolved reference") ||
            low.contains("execution failed for task") || low.contains("syntax error") || low.contains("javac:")
        ) {
            return build(
                category = "编译/构建失败",
                reason = "代码编译或构建工具报错（缺少依赖、API/语法不匹配、SDK/构建工具版本问题或资源缺失）。",
                suggestion = "查看首个 error 的文件与行号并修复；确认依赖与 compileSdk/buildTools 版本可用；修复后重新运行构建命令。",
                evidence = evidenceOf { it.contains("error") || it.contains("failed") || it.contains("unresolved") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 10) 内存不足
        if (low.contains("outofmemory") || low.contains("cannot allocate memory") || low.contains("killed process") ||
            low.contains("oom") || low.contains("memory limit")
        ) {
            return build(
                category = "内存不足",
                reason = "进程申请内存失败或被系统回收（手机可用内存有限，JVM/Gradle/编译器堆过大）。",
                suggestion = "限制 JVM 堆（如 JAVA_OPTS=-Xmx512m）、减少并发任务、关闭后台应用后重试。",
                evidence = evidenceOf { it.contains("memory") || it.contains("outofmemory") || it.contains("killed") || it.contains("oom") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 11) 超时 / 取消
        if (low.contains("已取消执行") || low.contains("已停止执行") || low.contains("命令执行超时") ||
            low.contains("aborted") || low.contains("cancelled") || low.contains("canceled")
        ) {
            return build(
                category = "执行超时或已取消",
                reason = "命令/请求超过时限被终止，或执行过程中被用户停止。",
                suggestion = "拆分任务减少单次耗时；确认是否点了停止；确需长时间执行可改用后台续接或减少输出量。",
                evidence = evidenceOf { it.contains("超时") || it.contains("取消") || it.contains("停止") || it.contains("aborted") || it.contains("cancel") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 12) 参数 JSON 格式错误
        if (low.contains("jsonexception") || low.contains("not a json") || low.contains("unexpected token") ||
            low.contains("json 解析") || low.contains("json格式")
        ) {
            return build(
                category = "参数格式错误",
                reason = "工具入参不是合法 JSON（引号、转义、逗号或内容被截断）。",
                suggestion = "重新生成完整且合法的 JSON 参数后重试；长内容写入文件时使用 write_file 分次写入，避免单次参数过长。",
                evidence = evidenceOf { it.contains("json") || it.contains("unexpected token") },
                errorClass = CLASS_RUNTIME,
                origin = ORIGIN_EXTERNAL,
            )
        }

        // 13) 其他 Python Traceback / 运行时异常 → TOOL_RUNTIME_EXCEPTION（保留原始首行报错与关键上下文）
        if (hasTraceback) {
            val shown = pythonFirstError.ifBlank { firstLine }
            return build(
                category = "Python 运行时异常",
                reason = "工具脚本执行时抛出异常（${shown.take(120)}）：${if (shown.isNotBlank()) "首行报错已保留" else "无明确异常类型"}；需结合堆栈行号定位代码/数据层原因。",
                suggestion = "保留原始首行报错与 Traceback 关键行；检查输入文件、参数与依赖是否完整，修复异常分支并补充边界判断（存在性校验/字典 .get/下标范围）后重试；仍失败请复制反馈给开发者。",
                evidence = context.ifBlank { shown.take(220) },
                errorClass = CLASS_RUNTIME,
                origin = originOf(tool, text),
            )
        }

        // 兜底：禁止「未归类失败」；统一归为 TOOL_RUNTIME_EXCEPTION 并保留原始首行
        val first = firstLine.take(220)
        return build(
            category = "工具运行时异常",
            reason = "工具返回失败并抛出未预期异常：${first.ifBlank { "（无输出）" }}。",
            suggestion = "保留原始首行报错与关键上下文；检查输入参数/文件是否完整并补充异常兜底后重试；仍失败请点击「复制诊断」反馈给开发者。",
            evidence = context.ifBlank { first },
            errorClass = CLASS_RUNTIME,
            origin = originOf(tool, text),
        )
    }

    /** UI/会话显示运行中但已中断/待重试且无新增有效工具输出（状态不同步）专用的结构化自检。 */
    fun diagnoseStateDesync(tool: String = "app", detail: String = ""): FailureDiagnosis {
        val ctx = detail.trim().ifBlank { "无新增有效工具输出；UI 显示运行中但任务已中断/待重试" }
        return FailureDiagnosis(
            category = "会话/界面状态不同步",
            reason = "会话/界面仍显示「运行中」，但任务已中断/待重试且没有新的有效工具输出（流式结束事件丢失/延迟，或异常退出后状态机未收尾）。",
            suggestion = "立即结束「运行中」状态并标记为「已中断/失败可重试」；向执行状态机补发 TurnFinished(cancelled/failed)、清理 streaming 与 pending 工具，禁止继续空转工具调用；等待用户点「重试」或发新消息恢复。",
            evidence = ctx.take(240),
            errorClass = CLASS_DESYNC,
            origin = ORIGIN_SOFTWARE,
            keyContext = ctx.take(240),
            decision = DECISION_WAIT_RETRY,
            uiState = UI_INTERRUPTED,
        )
    }

    /** 终止时的最终回复摘要（用户要求必须包含：当前状态、失败次数、最后一次根因、下一步可执行建议）。 */
    fun finalSummary(
        status: String,
        failureCount: Int,
        diagnosis: FailureDiagnosis?,
        nextStep: String = "",
    ): String {
        val d = diagnosis ?: diagnoseStateDesync("tool_loop", "达到失败上限，终止工具循环")
        return buildString {
            append("【任务终止摘要】\n")
            append("当前状态：").append(status).append('\n')
            append("失败次数：").append(failureCount).append('\n')
            append("最后一次根因：").append(d.errorClass).append(" · ").append(d.reason).append('\n')
            append("下一步可执行建议：").append(nextStep.ifBlank { d.suggestion })
        }
    }

    private fun originOf(tool: String, text: String): String {
        val low = text.lowercase()
        val t = tool.trim().lowercase()
        if (low.contains("com.muyun.miao") || low.contains("muyun.miao") ||
            t in setOf("app", "state", "ui", "ui_state", "local_engine")
        ) {
            return ORIGIN_SOFTWARE
        }
        return ORIGIN_EXTERNAL
    }

    /** 从报错文本提取关键上下文（filesize / dyn / 缺失索引或键 / 行号 / 首行报错）。 */
    private fun extractContext(text: String): String {
        val parts = ArrayList<String>()
        Regex("""(?i)filesize\s*[:=]?\s*(0x[0-9a-f]+|\d+)""").find(text)?.groupValues?.getOrNull(1)?.let {
            parts += "filesize=$it"
        }
        Regex("""(?i)\bdyn\s+(0x[0-9a-f]+)(?:\s+(0x[0-9a-f]+|\d+))?""").find(text)?.let { m ->
            val addr = m.groupValues.getOrNull(1).orEmpty()
            val size = m.groupValues.getOrNull(2).orEmpty()
            if (addr.isNotBlank()) parts += if (size.isNotBlank()) "dyn=$addr size=$size" else "dyn=$addr"
        }
        Regex("""(?i)\b(?:KeyError|IndexError)\s*:\s*([^\n\r]+)""").find(text)?.let { m ->
            parts += "索引/键=${m.groupValues[1].trim().take(40)}"
        }
        val lines = Regex("""(?i)\bline\s+(\d+)""").findAll(text).map { it.groupValues[1] }.distinct().take(4).toList()
        if (lines.isNotEmpty()) parts += "行号=${lines.joinToString(",")}"
        Regex("""File "[^"]+",\s*line\s+\d+""").find(text)?.value?.let { loc ->
            val file = Regex("""File "([^"]+)"""").find(loc)?.groupValues?.getOrNull(1).orEmpty()
            if (file.isNotBlank()) parts += "文件=${file.takeLast(80)}"
        }
        if (parts.isEmpty()) {
            val errLine = text.lineSequence().map { it.trim() }.firstOrNull {
                it.isNotEmpty() && (it.contains("Error", true) || it.contains("Exception", true) || it.contains("失败") || it.contains("错误"))
            } ?: firstNonBlankLine(text)
            if (errLine.isNotBlank()) parts += "首行=${errLine.take(180)}"
        }
        return parts.joinToString("; ")
    }

    private fun contextValue(context: String, key: String): String {
        return context.split(';').map { it.trim() }.firstOrNull { it.startsWith("$key=") }
            ?.substringAfter("=")?.trim().orEmpty()
    }

    private fun firstNonBlankLine(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty().take(220)

    /** 从已含自检块的文本里解析出诊断（避免重复追加与重复分析）；兼容旧六行块。 */
    private fun existingBlock(text: String): FailureDiagnosis? {
        if (!text.contains(BLOCK_MARKER)) return null
        val tail = text.substringAfterLast(BLOCK_MARKER)
        fun pick(vararg prefixes: String): String {
            for (line in tail.lineSequence()) {
                val l = line.trim()
                for (p in prefixes) {
                    if (l.startsWith(p)) return l.removePrefix(p).trim()
                }
            }
            return ""
        }
        val errClass = pick("错误分类：")
        val legacyCat = pick("类别：")
        val reasonRaw = pick("根因定位：", "原因：")
        val suggestion = pick("建议修复动作：", "建议：")
        val context = pick("关键上下文：", "依据：")
        val decision = pick("状态决策：")
        val ui = pick("UI 状态同步：")
        if (reasonRaw.isBlank()) return null
        val origin = when {
            reasonRaw.startsWith("[${ORIGIN_SOFTWARE}]") -> ORIGIN_SOFTWARE
            reasonRaw.startsWith("[${ORIGIN_EXTERNAL}]") -> ORIGIN_EXTERNAL
            errClass == CLASS_DESYNC -> ORIGIN_SOFTWARE
            else -> ORIGIN_EXTERNAL
        }
        val reason = reasonRaw
            .removePrefix("[${ORIGIN_SOFTWARE}]")
            .removePrefix("[${ORIGIN_EXTERNAL}]")
            .trim()
        val cls = errClass.ifBlank { CLASS_RUNTIME }
        return FailureDiagnosis(
            category = legacyCat.ifBlank { classLabel(cls) },
            reason = reason,
            suggestion = suggestion,
            evidence = context,
            errorClass = cls,
            origin = origin,
            keyContext = context,
            decision = decision.ifBlank { DECISION_STOP },
            uiState = ui.ifBlank { UI_FAILED },
        )
    }

    /** 供「复制诊断」的反馈文本：含工具名 + 自检块 + 报错首尾，方便直接粘贴反馈。 */
    fun feedbackText(tool: String, output: String): String {
        val d = diagnose(tool, output, finalized = true)
        return buildString {
            append("【反馈信息 · 沐云杪AI】\n")
            append("工具：").append(tool.ifBlank { "chat" }).append('\n')
            if (d != null) {
                append(d.block()).append('\n')
            } else {
                append("【AI 自检】未识别到报错输出\n")
            }
            append("【原始报错（节选）】\n")
            // 去掉输出里已附加的自检块，避免反馈文本里自检内容重复
            val raw = output.trim().substringBefore(BLOCK_MARKER).trim()
            append(raw.take(1200))
        }
    }
}
