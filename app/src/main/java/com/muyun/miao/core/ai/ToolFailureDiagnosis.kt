package com.muyun.miao.core.ai

/**
 * v0.5.5：工具/对话失败自检诊断。
 * 目的：让 AI（以及界面）对失败原因给出结构化结论（类别 / 原因 / 建议 / 依据），
 * 用户在反馈时「复制诊断」即可带上完整上下文，无需手工翻长日志。
 */
data class FailureDiagnosis(
    val category: String,
    val reason: String,
    val suggestion: String,
    val evidence: String = "",
) {
    /** 追加到工具输出末尾（模型可见，也会随报错日志一起复制反馈）。 */
    fun block(): String = buildString {
        append("【AI 自检 · 失败原因】\n")
        append("类别：").append(category).append('\n')
        append("原因：").append(reason).append('\n')
        append("建议：").append(suggestion)
        if (evidence.isNotBlank()) append('\n').append("依据：").append(evidence.take(180))
    }

    /** 一行摘要（界面折叠态 / 小字号提示）。 */
    fun oneLine(): String = "$category：$reason"
}

object ToolFailureDiagnosis {

    /**
     * 根据工具名与报错输出推断失败原因；输出为空返回 null。
     * 规则按「越具体越靠前」匹配，纯字符串逻辑便于单测。
     */
    fun diagnose(tool: String, output: String): FailureDiagnosis? {
        val text = output.trim()
        if (text.isEmpty()) return null
        // 已有自检块（日志里含上一轮追加的诊断）时直接解析复用，避免重复匹配
        existingBlock(text)?.let { return it }
        val low = text.lowercase()

        fun evidenceOf(pred: (String) -> Boolean): String =
            text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && pred(it.lowercase()) }.orEmpty().take(200)

        // 1) 路径不存在（最常见：容器/项目目录未创建或未挂载）
        if (low.contains("no such file or directory") || low.contains("[path_not_found]") ||
            low.contains("找不到要安装的文件") || low.contains("找不到 mcp 配置文件")
        ) {
            val pathLine = Regex("""([/\w.\-:]+)[^\n]*?:\s*no such file or directory""", RegexOption.IGNORE_CASE)
                .find(text)?.value?.take(160).orEmpty()
            return FailureDiagnosis(
                category = "路径不存在",
                reason = "命令或工具引用的路径在工作区/沙盒内不存在（项目目录未创建或未映射、路径拼写/大小写不符、或工作区根切换后目录不在当前根下）。",
                suggestion = "先用 list_files / ls 确认目录；命令使用相对路径或容器内 /root/workspace/projects/<项目>；目录缺失时先创建项目或由系统自动映射后再执行。",
                evidence = pathLine.ifBlank { evidenceOf { it.contains("no such file or directory") || it.contains("path_not_found") } },
            )
        }

        // 2) 架构不匹配（x86_64 二进制在 arm64 手机上执行）
        if (low.contains("exec format error") || low.contains("cannot execute binary file") ||
            low.contains("wrong architecture") || low.contains("not executable: 32-bit")
        ) {
            return FailureDiagnosis(
                category = "CPU 架构不匹配",
                reason = "执行的二进制/工具是 x86_64（或其它架构）版本，无法在当前手机（多为 arm64）上运行。",
                suggestion = "改用 ARM 版工具（android 环境会安装 ARM 版 aapt2/zipalign 等），或通过 env_install 重新安装适配当前架构的环境。",
                evidence = evidenceOf { it.contains("exec format error") || it.contains("binary file") },
            )
        }

        // 3) 权限不足
        if (low.contains("permission denied") || low.contains("eacces") || low.contains("operation not permitted") ||
            low.contains("read-only file system")
        ) {
            return FailureDiagnosis(
                category = "权限不足",
                reason = "当前沙盒/进程无权访问目标文件或目录（未授予所有文件访问权限、访问了应用私有目录，或目标是只读挂载）。",
                suggestion = "在设置授予文件访问权限；私有目录（/data/app 等）需要 Shizuku/Root 或先用工具暂存到工作区；避免写入只读挂载目录。",
                evidence = evidenceOf { it.contains("permission denied") || it.contains("operation not permitted") || it.contains("read-only") },
            )
        }

        // 4) 命令/依赖缺失
        if (low.contains("command not found") || Regex("""line \d+: [\w.\-]+: not found""").containsMatchIn(low) ||
            low.contains(": not found") || low.contains("is not recognized as an internal")
        ) {
            val cmd = Regex("""([\w.\-]+): (command )?not found""").find(low)?.groupValues?.getOrNull(1).orEmpty()
            return FailureDiagnosis(
                category = "缺少命令或依赖",
                reason = "运行环境里没有安装该命令/依赖${if (cmd.isNotBlank()) "（$cmd）" else ""}，或 PATH 未包含其目录。",
                suggestion = "用 env_list / env_check 查看已安装环境；用 env_install 安装对应环境（quick/compile/reverse/android），或改用内置工具完成同一操作。",
                evidence = evidenceOf { it.contains("not found") || it.contains("not recognized") },
            )
        }

        // 5) 网络 / 连接失败
        if (low.contains("connection refused") || low.contains("connectexception") || low.contains("failed to connect") ||
            low.contains("unknownhost") || low.contains("unable to resolve host") || low.contains("network is unreachable") ||
            low.contains("no route to host") || low.contains("socket") && low.contains("timeout") ||
            low.contains("timed out") || low.contains("timeout") || low.contains("econnrefused") ||
            low.contains("broken pipe") || low.contains("sslhandshake") || low.contains("handshake failed") ||
            low.contains("connection reset")
        ) {
            return FailureDiagnosis(
                category = "网络/连接失败",
                reason = "请求目标不可达或超时（服务未启动、地址/端口错误、127.0.0.1 实际指的是手机本机、代理或网络限制、或对端超时断开）。",
                suggestion = "确认目标服务已启动并监听正确端口（如本机 MCP 桥接需在手机上运行）；核对 URL/端口/代理；稍后重试或用 env_check 检查容器网络。",
                evidence = evidenceOf {
                    it.contains("connection") || it.contains("timeout") || it.contains("timed out") ||
                        it.contains("unknownhost") || it.contains("ssl") || it.contains("econnrefused")
                },
            )
        }

        // 6) API 鉴权 / 余额 / 限流 / 参数 / 服务端错误
        if (Regex("""(?<![0-9])(401|403)(?![0-9])""").containsMatchIn(low) || low.contains("unauthorized") ||
            low.contains("invalid api key") || low.contains("incorrect api key") || low.contains("鉴权失败") ||
            low.contains("authentication")
        ) {
            return FailureDiagnosis(
                category = "API 鉴权失败",
                reason = "API Key 缺失、错误或已过期/该 Key 无权访问所填模型（401/403）。",
                suggestion = "到「设置 → AI」重新填写正确的 API Key、Base URL 与模型名，保存后重新发送即可立即生效。",
                evidence = evidenceOf { it.contains("401") || it.contains("403") || it.contains("unauthorized") || it.contains("api key") || it.contains("鉴权") },
            )
        }
        if (Regex("""(?<![0-9])402(?![0-9])""").containsMatchIn(low) || low.contains("insufficient") ||
            low.contains("quota") || low.contains("余额不足") || low.contains("balance")
        ) {
            return FailureDiagnosis(
                category = "余额/额度不足",
                reason = "账户余额不足、额度用尽或触发服务商配额限制。",
                suggestion = "到服务商控制台充值或提高额度，或在设置里切换其它可用供应商/模型。",
                evidence = evidenceOf { it.contains("insufficient") || it.contains("quota") || it.contains("余额") || it.contains("402") },
            )
        }
        if (Regex("""(?<![0-9])429(?![0-9])""").containsMatchIn(low) || low.contains("rate limit") ||
            low.contains("too many requests")
        ) {
            return FailureDiagnosis(
                category = "请求被限流",
                reason = "短时间内请求过多，被服务商限流（429）。",
                suggestion = "等待片刻后重试；减少并发/自动续跑频率，或切换其它供应商/模型。",
                evidence = evidenceOf { it.contains("429") || it.contains("rate limit") || it.contains("too many") },
            )
        }
        if (Regex("""(?<![0-9])400(?![0-9])""").containsMatchIn(low) || low.contains("invalid_request") ||
            low.contains("模型不存在") || low.contains("model not found") || low.contains("reasoning_content") ||
            low.contains("参数错误") || low.contains("max_tokens")
        ) {
            return FailureDiagnosis(
                category = "请求参数/模型不被接受",
                reason = "请求格式、参数或模型名被服务端拒绝（400）：常见为模型名不存在、上下文超限、思考模式字段（reasoning_content）未回传。",
                suggestion = "核对模型名与参数；DeepSeek 思考模式带 tools 时需回传历史 reasoning_content；缩短上下文或开启压缩后重试。",
                evidence = evidenceOf { it.contains("400") || it.contains("invalid") || it.contains("模型") || it.contains("reasoning_content") || it.contains("参数") },
            )
        }
        if (Regex("""(?<![0-9])(500|502|503|504)(?![0-9])""").containsMatchIn(low) ||
            low.contains("internal server error") || low.contains("service unavailable") || low.contains("overloaded")
        ) {
            return FailureDiagnosis(
                category = "服务端临时故障",
                reason = "服务商接口返回 5xx / 过载，通常为临时故障。",
                suggestion = "稍后重试；若持续失败切换供应商/模型，或查看服务商状态页。",
                evidence = evidenceOf { it.contains("500") || it.contains("502") || it.contains("503") || it.contains("504") || it.contains("server error") || it.contains("unavailable") },
            )
        }

        // 7) 编译 / 构建失败
        if (low.contains("build failed") || low.contains("compilation failed") || low.contains("compile error") ||
            low.contains("compilation error") || low.contains("unresolved reference") ||
            low.contains("execution failed for task") || low.contains("syntax error") || low.contains("javac:")
        ) {
            return FailureDiagnosis(
                category = "编译/构建失败",
                reason = "代码编译或构建工具报错（缺少依赖、API/语法不匹配、SDK/构建工具版本问题或资源缺失）。",
                suggestion = "查看首个 error 的文件与行号并修复；确认依赖与 compileSdk/buildTools 版本可用；修复后重新运行构建命令。",
                evidence = evidenceOf { it.contains("error") || it.contains("failed") || it.contains("unresolved") },
            )
        }

        // 8) 内存不足
        if (low.contains("outofmemory") || low.contains("cannot allocate memory") || low.contains("killed process") ||
            low.contains("oom") || low.contains("memory limit")
        ) {
            return FailureDiagnosis(
                category = "内存不足",
                reason = "进程申请内存失败或被系统回收（手机可用内存有限，JVM/Gradle/编译器堆过大）。",
                suggestion = "限制 JVM 堆（如 JAVA_OPTS=-Xmx512m）、减少并发任务、关闭后台应用后重试。",
                evidence = evidenceOf { it.contains("memory") || it.contains("outofmemory") || it.contains("killed") || it.contains("oom") },
            )
        }

        // 9) 超时 / 取消
        if (low.contains("已取消执行") || low.contains("已停止执行") || low.contains("命令执行超时") ||
            low.contains("aborted") || low.contains("cancelled") || low.contains("canceled")
        ) {
            return FailureDiagnosis(
                category = "执行超时或已取消",
                reason = "命令/请求超过时限被终止，或执行过程中被用户停止。",
                suggestion = "拆分任务减少单次耗时；确认是否点了停止；确需长时间执行可改用后台续接或减少输出量。",
                evidence = evidenceOf { it.contains("超时") || it.contains("取消") || it.contains("停止") || it.contains("aborted") || it.contains("cancel") },
            )
        }

        // 10) 参数 JSON 格式错误
        if (low.contains("jsonexception") || low.contains("not a json") || low.contains("unexpected token") ||
            low.contains("json 解析") || low.contains("json格式")
        ) {
            return FailureDiagnosis(
                category = "参数格式错误",
                reason = "工具入参不是合法 JSON（引号、转义、逗号或内容被截断）。",
                suggestion = "重新生成完整且合法的 JSON 参数后重试；长内容写入文件时使用 write_file 分次写入，避免单次参数过长。",
                evidence = evidenceOf { it.contains("json") || it.contains("unexpected token") },
            )
        }

        // 兜底：不编造原因，给出可反馈的首行证据
        val firstLine = evidenceOf { true }.ifBlank { text.lineSequence().firstOrNull().orEmpty().take(120) }
        return FailureDiagnosis(
            category = "未归类失败",
            reason = "工具返回失败但未命中已知模式，首行报错：${firstLine.ifBlank { "（无输出）" }}",
            suggestion = "点击「复制诊断」把类别与报错首行反馈给开发者；也可让 AI 依据完整报错重试或更换工具/路径。",
            evidence = firstLine,
        )
    }

    /** 从已含自检块的文本里解析出诊断（避免重复追加与重复分析）。 */
    private fun existingBlock(text: String): FailureDiagnosis? {
        if (!text.contains("【AI 自检 · 失败原因】")) return null
        val tail = text.substringAfterLast("【AI 自检 · 失败原因】")
        fun pick(prefix: String): String = tail.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)?.trim().orEmpty()
        val cat = pick("类别：")
        val reason = pick("原因：")
        if (cat.isBlank() || reason.isBlank()) return null
        return FailureDiagnosis(
            category = cat,
            reason = reason,
            suggestion = pick("建议："),
            evidence = pick("依据："),
        )
    }

    /** 供「复制诊断」的反馈文本：含工具名 + 自检块 + 报错首尾，方便直接粘贴反馈。 */
    fun feedbackText(tool: String, output: String): String {
        val d = diagnose(tool, output)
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
            val raw = output.trim().substringBefore("【AI 自检 · 失败原因】").trim()
            append(raw.take(1200))
        }
    }
}
