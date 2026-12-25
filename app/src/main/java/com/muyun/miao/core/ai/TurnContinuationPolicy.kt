package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.ToolRegistry

/**
 * v0.1.86：从 MiaoViewModel 抽出的「模型停在半途是否需要继续驱动」纯函数策略（便于单测与回归）。
 *
 * 覆盖两类线上缺陷：
 * 1) v0.1.85：延续指令（「再次全面自检排查…」）被当成普通聊天，模型只回一句「开始第 N 轮自检…」就结束；
 * 2) v0.1.86：「执行思考几轮后没解决就结束会话」——已调用过若干工具，最后一段只是行动预告
 *    （如「继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。」），
 *    其中「是否已修复」被旧的子串匹配误判为完成声明（命中「已修复」），且行动预告分支此前只在未用过工具时生效，
 *    导致自动续跑被跳过、会话直接结束。
 */
object TurnContinuationPolicy {
    /** 模型明确声明任务完成的词（v0.1.45）。 */
    val DONE_MARKERS = listOf(
        "全部完成", "已完成", "已交付", "任务完成", "完成全部", "全部写完", "已经完成", "构建完成",
        "APK 已生成", "APK已生成", "已生成 APK", "已生成APK", "搞定", "可以运行", "可以预览",
    )
    /** 声明任务尚未完成的词。 */
    val PENDING_MARKERS = listOf(
        "未完成", "尚未完成", "还没完成", "待完成", "未全部", "部分完成", "未写完", "剩余", "还差", "稍后", "下次",
    )

    /** 续跑判定里视为「已做完一段」的措辞（含局部完成，如已写入/已修复）。 */
    private val TURN_DONE_WORDS = listOf(
        "已完成", "全部完成", "任务完成", "已经完成", "已交付", "已生成", "已发送", "发送成功",
        "已经发送", "搞定", "结果如下", "总结如下", "处理完毕", "修改完成", "已修复", "已写入",
        "发送了", "已通过", "已启动", "已完成分析",
    )
    /** 需要用户介入 / 失败类措辞：命中则不再自动续跑（除非同时有明确的待续动作预告）。 */
    private val BLOCKED_WORDS = listOf(
        "请提供", "请确认", "需要你", "请你", "权限不足", "未授权", "无法执行", "无法打开", "无法连接",
        "请求失败", "缺少参数", "未找到应用", "请您", "需要确认", "回退", "失败：",
    )
    /** 模型打算继续做事的提示词。 */
    private val PENDING_WORDS = listOf(
        "接下来", "下一步", "下面我", "然后我", "随后", "稍等", "正在", "我先", "先看", "先确认",
        "先检查", "先读取", "先分析", "将继续", "我会继续", "即将", "待续", "TODO", "尚未完成",
        "还没完成", "继续完成", "再继续", "再检查", "马上", "我先看", "先获取", "接下来做", "接下来我",
        // v0.1.58：动作预告（模型说「我来调用/继续检索」却没有发起工具调用）
        "我直接", "我将", "我来", "我现在", "我继续", "继续用", "继续检索", "继续查找", "继续查",
        "让我", "开始调用", "直接调用", "调用工具", "用工具", "执行命令", "运行命令", "先调用",
        // v0.1.86：重新运行 / 继续第 N 轮 / 回归验证 等延续动作
        "重新运行", "重新执行", "重新检查", "重新验证", "重新排查", "重新编译", "重新构建", "重新测试",
        "再运行", "再执行", "再验证", "重跑", "先运行", "先执行", "先排查", "先验证",
        "开始自检", "开始排查", "开始检查", "开始验证", "继续第", "继续排查", "继续检查", "继续验证",
        "继续修复", "继续开发", "继续执行", "继续自检", "回归验证", "接着运行", "接着检查",
    )
    /** 行动预告的引导词（出现在开头附近才算模型自己的下一步动作，避免把解释句当预告）。 */
    private val ACTION_PREVIEW_LEADS = listOf(
        "开始", "首先", "先", "接下来", "下一步", "下面", "让我", "我来", "我将", "我会", "我先", "我直接",
        "我现在", "正在", "即将", "准备", "马上", "现在", "继续", "进入", "着手", "重新", "重跑",
        "再运行", "再执行", "再检查", "再验证",
    )
    /** 行动预告的动作词。 */
    private val ACTION_PREVIEW_WORDS = listOf(
        "检查", "排查", "确认", "验证", "读取", "查看", "分析", "运行", "执行", "调用", "搜索", "查找", "定位",
        "回归", "清理", "修复", "扫描", "列出", "生成", "构建", "编译", "写入", "自检", "测试", "核对", "评估",
        "诊断", "巡检", "重跑", "补齐", "输出", "梳理", "整理",
    )
    /** 把决定权交回用户的表述（「接下来你可以…」「如需继续…」），不是模型自己的行动预告。 */
    private val HANDOFF_TO_USER = listOf(
        "你可以", "您可以", "建议你", "建议您", "如需", "如果需要", "你可", "由你", "供你", "请你", "请您",
        "你可以继续", "你可继续",
    )
    /** 解释性回答特征：出现时不是行动预告（避免普通问答被强行续跑）。 */
    private val EXPLAIN_WORDS = listOf(
        "这是", "指的是", "作用是", "意思是", "原因是", "因为", "负责", "用于解释", "举个例子", "比如说",
    )

    /**
     * 文本里是否真的包含「完成声明」：排除「是否已修复 / 有没有完成 / 检查是否已生成 / 尚未完成 / 未完成」
     * 等疑问与否定语境（v0.1.86 修复：旧实现 `t.contains("已修复")` 会把「检查…是否已修复」误判为已完成）。
     */
    fun containsCompletionClaim(text: String, words: List<String>): Boolean {
        for (w in words) {
            var from = 0
            while (true) {
                val idx = text.indexOf(w, from)
                if (idx < 0) break
                val prefix = text.substring(maxOf(0, idx - 6), idx)
                val questioned = listOf("是否", "有没有", "有无", "能否", "能不能", "不确定", "还不知道").any { prefix.contains(it) }
                val negated = listOf("未", "没", "不", "尚未", "还不").any { prefix.endsWith(it) }
                if (!questioned && !negated) return true
                from = idx + w.length
            }
        }
        return false
    }

    /** 模型正文是否明确声明本轮任务已完成（排除疑问/否定语境）。 */
    fun isExplicitlyDone(body: String): Boolean {
        val t = body.trim()
        if (t.isEmpty()) return false
        if (PENDING_MARKERS.any { t.contains(it) }) return false
        return containsCompletionClaim(t, DONE_MARKERS)
    }

    /** v0.1.65：正文是否是完整交付的最终答复（结论 / 总结 / 分析报告等）。 */
    fun looksLikeFinalAnswer(body: String): Boolean {
        val t = body.trim()
        if (t.length < 120) return false
        val unfinished = listOf(
            "尚未完成", "还没完成", "未全部完成", "待完成", "稍等", "马上继续", "稍后继续",
            "接下来我将", "接下来我", "下一步我将", "下一步我", "继续调用", "我将继续", "正在执行",
        )
        if (unfinished.any { t.contains(it) }) return false
        val markers = listOf(
            "结论", "总结", "综上", "分析结果", "分析报告", "报告如下", "分析完成", "处理完毕",
            "修复完成", "实现完成", "开发完成", "构建成功", "交付清单", "可以安装", "可正常使用",
            "关键发现", "最终结果", "交付如下",
            // v0.2.03：开发输出规范固定结构（结果摘要 / 关键变更 / 必要提示）属于最终答复，不再误触发续跑
            "结果摘要", "关键变更", "必要提示",
        )
        return markers.any { t.contains(it) } || isExplicitlyDone(t)
    }

    /** v0.1.58：回复是否像「打算调用工具」的预告（第一人称 + 工具名/动作词）。 */
    fun looksLikeToolIntent(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 260) return false
        val firstPerson = listOf(
            "我直接", "我将", "我来", "我先", "我现在", "我正在", "接下来我", "下一步我", "接下来", "下一步",
            "我继续", "继续用", "让我", "下面我", "我马上", "我会先", "我会继续", "我要", "现在调用", "开始调用",
        )
        if (firstPerson.none { t.contains(it) }) return false
        if (ToolRegistry.knownToolNames.any { t.contains(it, ignoreCase = true) }) return true
        val action = listOf("调用", "执行", "运行", "检索", "查找", "搜索", "读取", "写入", "分析", "处理", "使用", "检查", "查看", "获取")
        return t.length <= 120 && action.any { t.contains(it) }
    }

    /**
     * v0.1.85/v0.1.86：回复是否只是「打算开始做 / 接着做」的行动预告（不是解释、不是提问、不是完成总结、
     * 不是把下一步交给用户）。例：
     * - 「开始第六轮自检：先确认环境状态，并回归第五轮遗留的关键缺陷。」
     * - 「继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。」
     */
    fun looksLikeActionPreview(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 240) return false
        if (t.endsWith("?") || t.endsWith("？")) return false
        if (BLOCKED_WORDS.any { t.contains(it) }) return false
        if (HANDOFF_TO_USER.any { t.contains(it) }) return false
        if (EXPLAIN_WORDS.any { t.contains(it) }) return false
        val head = t.take(48)
        if (ACTION_PREVIEW_LEADS.none { head.contains(it) }) return false
        return ACTION_PREVIEW_WORDS.any { t.contains(it) } || looksLikeToolIntent(t)
    }

    /**
     * 判断模型停在半途是否需要自动续跑（v0.1.56 起，v0.1.85/86 强化）：
     * - taskLike=false 不续跑；空正文在 taskLike=true 时视为未完成，继续驱动；
     * - 明确提问（？）、需要用户确认/提供信息、权限/网络失败 → 不续跑（「要我继续吗？」式反问除外）；
     * - 待续措辞且没有完成声明 → 续跑；
     * - 行动预告（「继续第 N 轮：重新运行 apk_build，检查…」）无论此前是否用过工具都续跑（只要不是最终答复）；
     * - 已经用过工具但既没有完成声明也没有受阻 → 续跑，避免用户反复发「继续」。
     */
    fun needsAutoContinue(text: String, usedTools: Boolean, taskLike: Boolean): Boolean {
        val t = text.trim()
        if (!taskLike) return false
        // 空回复（只有思考或连正文都没有、也没有工具调用）：任务型指令下不算完成
        if (t.isEmpty()) return true
        // v0.2.02：正文里残留未解析的工具调用标签（BUILTIN_ENV_CALL / DEV_CALL / invoke 等）时绝不能当最终答复结束，
        // 必须继续驱动让模型重新发起可执行调用（线上出现模型输出 <BUILTIN_ENV_CALL .../> 后几秒就结束的问题）。
        if (Regex("(?i)<\\s*/?\\s*(?:BUILTIN_ENV_CALL|BUILTIN_\\w*_CALL|DEV_CALL|TOOL_CALL|INVOKE)\\b").containsMatchIn(t)) return true
        // v0.1.85：模型用「要我继续吗？」「是否继续？」这类反问把下一步推回用户时，任务型场景不结束本轮而直接继续驱动
        val askContinue = Regex("(需要|要不要|是否|可以|要|需不需要)?我?(继续|接着|开始|执行|帮你|来做)[^？?]{0,12}[？?]$").containsMatchIn(t)
        if ((t.endsWith("?") || t.endsWith("？")) && !askContinue) return false
        // v0.1.86：把下一步/选择权交给用户的答复（「接下来你可以…」「如需继续…」）不是模型待续，不再触发续跑
        val handoff = HANDOFF_TO_USER.any { t.contains(it) }
        val selfAction = listOf(
            "我继续", "我将", "我来", "让我", "我直接", "我现在", "我先", "下一步我", "接下来我", "我马上", "我会",
        ).any { t.contains(it) }
        if (handoff && !selfAction) return false
        val hasPending = PENDING_WORDS.any { t.contains(it) }
        val hasBlocked = BLOCKED_WORDS.any { t.contains(it) }
        // v0.1.86：「是否已修复 / 检查…是否已完成」是疑问，不是完成声明
        val hasDone = containsCompletionClaim(t, TURN_DONE_WORDS)
        val actionPreview = looksLikeActionPreview(t)
        val finalAnswer = looksLikeFinalAnswer(t)
        if (hasBlocked && !hasPending && !actionPreview) return false
        if (askContinue && !hasDone && !hasBlocked) return true
        if (hasPending && !hasDone) return true
        // v0.1.86（修复「执行思考几轮问题没解决就结束会话」）：
        // 行动预告不再要求「未用过工具」——用过若干工具后停在「继续…：重新运行 apk_build，检查…」同样续跑；
        // 判断是否收尾看 looksLikeFinalAnswer（含疑问排除后的真实完成声明 + 总结类标记）。
        if (actionPreview && !hasBlocked && !finalAnswer) return true
        // v0.1.65：已经是完整最终答复（含结论/总结/分析报告等）时不再无限自动续跑
        if (!hasPending && finalAnswer) return false
        if (usedTools && !hasDone && !hasBlocked) return true
        // v0.1.58：还没用过工具，但回复是一句「我直接调用 dex_search 检索…」式的动作预告 → 继续驱动
        if (!usedTools && !hasDone && !hasBlocked && looksLikeToolIntent(t)) return true
        return false
    }
}
