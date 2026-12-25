package com.muyun.miao.core.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.86：自动续跑判定策略单测（修复「执行思考几轮没解决就结束会话」与只回一段就结束）。 */
class TurnContinuationPolicyTest {
    @Test
    fun screenshotPreviewAfterTools_continues() {
        // 线上截图：已调用 system_info / env_check / list_files 后，模型只输出一句行动预告就结束本轮。
        // 其中「是否已修复」包含「已修复」，旧实现按子串匹配误判为完成声明并跳过续跑。
        val body = "继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。"
        assertFalse(TurnContinuationPolicy.isExplicitlyDone(body))
        assertFalse(TurnContinuationPolicy.containsCompletionClaim(body, TurnContinuationPolicy.DONE_MARKERS))
        assertTrue(TurnContinuationPolicy.looksLikeActionPreview(body))
        assertTrue(TurnContinuationPolicy.needsAutoContinue(body, usedTools = true, taskLike = true))
    }

    @Test
    fun firstPreviewWithoutTools_continues() {
        // 上一轮 v0.1.85 截图：刚发送对话后只回一句计划
        val body = "开始第六轮自检：先确认环境状态，并回归第五轮遗留的关键缺陷。"
        assertTrue(TurnContinuationPolicy.looksLikeActionPreview(body))
        assertTrue(TurnContinuationPolicy.needsAutoContinue(body, usedTools = false, taskLike = true))
    }

    @Test
    fun laterPreviewAfterPartialProgress_continues() {
        // 已写入部分产物后，模型只说要继续跑构建/检查验证，同样要续跑
        assertTrue(TurnContinuationPolicy.needsAutoContinue("已写入 index.html，现在运行 apk_build 检查是否编译通过。", true, true))
        assertTrue(TurnContinuationPolicy.needsAutoContinue("环境检查完成，接着重新运行 apk_build 验证 P1 是否通过。", true, true))
        assertTrue(TurnContinuationPolicy.needsAutoContinue("我直接重新运行 apk_build 看构建结果。", true, true))
    }

    @Test
    fun questionPhrases_areNotCompletionClaims() {
        // 「是否已修复 / 是否已完成 / 有没有完成」是疑问，不是完成声明
        assertFalse(TurnContinuationPolicy.isExplicitlyDone("检查第五轮的 P1 是否已修复"))
        assertFalse(TurnContinuationPolicy.isExplicitlyDone("确认 APK 是否已生成、网页是否已交付"))
        assertFalse(TurnContinuationPolicy.isExplicitlyDone("看看有没有完成任务"))
        assertFalse(TurnContinuationPolicy.isExplicitlyDone("尚未完成，继续修复"))
        // 真实完成声明仍能识别
        assertTrue(TurnContinuationPolicy.isExplicitlyDone("已完成全部修复，APK 已生成，可直接安装。"))
        assertTrue(TurnContinuationPolicy.containsCompletionClaim("修复完成，已修复 3 个问题", listOf("已修复")))
    }

    @Test
    fun realFinalAnswers_doNotContinue() {
        assertFalse(TurnContinuationPolicy.needsAutoContinue("已完成全部修复，APK 已生成，可直接安装。", true, true))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("已完成全部修复。接下来你可以继续测试其他功能。", true, true))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("接下来你可以打开浏览器访问 http://localhost:8080 测试页面。", true, true))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("已全部完成。需要我继续帮你优化吗？", true, true))
        // 长总结型最终答复
        val longSummary = "第六轮自检结论：共验证 5 项，全部通过。" +
            "修复内容包括 Android 环境 prelude 换行、后台回收保留思考正文、md 文档省略告警误判与交付形态展示。" +
            "详细报告已写入 文档/自检报告_第六轮.md，后续可以继续回归历史版本项目，交付清单与验证结果见报告。"
        assertFalse(TurnContinuationPolicy.needsAutoContinue(longSummary, true, true))
    }

    @Test
    fun askContinueBackToUser_continuesOnlyWhenNotDone() {
        assertTrue(TurnContinuationPolicy.needsAutoContinue("需要我继续吗？", false, true))
        assertTrue(TurnContinuationPolicy.needsAutoContinue("是否继续执行第六轮自检？", false, true))
        // 已声明完成时反问继续不强行续跑
        assertFalse(TurnContinuationPolicy.needsAutoContinue("已全部完成。需要我继续帮你优化吗？", true, true))
    }

    @Test
    fun realQuestionsAndBlockedStops_doNotContinue() {
        assertFalse(TurnContinuationPolicy.needsAutoContinue("你希望我先检查哪个文件？", false, true))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("apk_build 构建失败，原因是缺少 ARM 版 build-tools，请提供构建日志。", true, true))
        // 普通问答（解释型）不误续跑（未调用工具时）
        assertFalse(TurnContinuationPolicy.needsAutoContinue("这个函数的作用是读取配置并写入缓存。", false, true))
    }

    @Test
    fun emptyReplyAndNonTaskTurns() {
        // 任务型指令下空回复不算完成，需要继续驱动；非任务型对话不续跑
        assertTrue(TurnContinuationPolicy.needsAutoContinue("", false, true))
        assertTrue(TurnContinuationPolicy.needsAutoContinue("   ", true, true))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("", false, false))
        assertFalse(TurnContinuationPolicy.needsAutoContinue("继续第六轮自检：重新运行 apk_build。", true, false))
    }

    @Test
    fun failedBuildFollowUp_continues() {
        // 工具失败后模型只说失败原因（未声明完成、未要求用户介入）→ 继续驱动修复
        assertTrue(TurnContinuationPolicy.needsAutoContinue("apk_build 返回失败：需要先补齐 ARM 版 aapt2，我继续排查。", true, true))
        assertTrue(TurnContinuationPolicy.needsAutoContinue("已调用 apk_build，构建返回错误，正在分析日志。", true, true))
    }
    @Test
    fun rawBuiltinEnvCallTag_neverEndsTurn() {
        // v0.2.02 回归：模型输出裸 <BUILTIN_ENV_CALL ... /> 未被解析时，曾导致任务几秒内就结束
        val body = "<" + "BUILTIN_ENV_CALL name=\"lite\" command=\"pwd\" />"
        assertTrue(TurnContinuationPolicy.needsAutoContinue(body, usedTools = false, taskLike = true))
        // 普通最终答复不受影响
        assertFalse(TurnContinuationPolicy.needsAutoContinue("已经全部完成，结果见上方摘要。", true, true))
    }

    @Test
    fun outputSpecSummaryIsFinalAnswer() {
        val body = "结果摘要：已完成原生工具调用改造。\n关键变更：CloudProtocols.kt → 支持 tools/tool_calls 解析；MiaoViewModel.kt → 执行原生工具并回填结果。\n必要提示：旧的历史对话无需迁移，文本协议仍可回退。" + "补充说明".repeat(25)
        assertTrue(TurnContinuationPolicy.looksLikeFinalAnswer(body))
        assertFalse(TurnContinuationPolicy.needsAutoContinue(body, usedTools = true, taskLike = true))
    }
}
