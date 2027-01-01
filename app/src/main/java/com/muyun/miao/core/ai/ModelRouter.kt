package com.muyun.miao.core.ai

/**
 * v0.1.93：按任务类型分层的模型路由（保留手动开关）。
 *
 * 设计：
 * - 简单任务（短问答、翻译、摘要/改写、日志分诊、错误归类、标题/命名）优先路由到用户配置的轻量小模型（1–7B / mini / flash 等）；
 * - 复杂推理/开发/调试/多步工具任务始终走当前会话的云端大模型；
 * - 路由只改变本次请求的 model，不修改用户保存的模型配置；关闭开关或不匹配时使用原模型；
 * - 纯函数、可单测，确保同一输入命中相同模型（不破坏 Prompt Cache）。
 */
object ModelRouter {
    private val COMPLEX_HINTS = listOf(
        "开发", "实现", "重构", "调试", "修复", "排查", "分析", "设计", "架构", "部署",
        "编译", "构建", "打包", "apk", "代码", "项目", "文件", "终端", "环境", "工具", "脚本",
        "数据库", "接口", "算法", "性能", "优化方案", "测试", "验证", "审查", "排查问题",
        "build", "debug", "refactor", "implement", "architect", "deploy", "compile",
    )
    private val SIMPLE_HINTS = listOf(
        "翻译", "总结", "概括", "摘要", "分类", "归类", "分诊", "提取", "改写", "润色",
        "命名", "标题", "纠错", "格式化", "关键词", "什么意思", "怎么说", "解释一下",
    )

    /** 仅用于测试/诊断的说明。 */
    const val RULE_NOTE = "简单任务→所选云端小模型；复杂推理/开发→当前会话云端模型；手动开关可关闭"

    /** 是否应路由到轻量模型（纯规则，不消耗 Token）。 */
    fun shouldRouteSimple(text: String, hasDevContext: Boolean): Boolean {
        if (hasDevContext) return false
        val t = text.trim().lowercase()
        if (t.isEmpty() || t.length > 180) return false
        if (COMPLEX_HINTS.any { t.contains(it) }) return false
        if (SIMPLE_HINTS.any { t.contains(it) }) return true
        // 极短单句访客问答/寒暄/单点知识查询视为简单任务
        return t.length <= 40 && !t.contains("\n") && !t.contains("帮我") && !t.contains("请")
    }

    /**
     * 解析本次请求实际使用的模型。
     * @param currentModel 当前会话/供应商模型
     * @param simpleModel 用户为简单任务配置的轻量模型 ID（空 = 不路由）
     */
    fun resolveModel(
        currentModel: String,
        simpleModel: String,
        enabled: Boolean,
        text: String,
        hasDevContext: Boolean,
    ): String {
        if (!enabled) return currentModel
        val simple = simpleModel.trim()
        if (simple.isBlank()) return currentModel
        if (!shouldRouteSimple(text, hasDevContext)) return currentModel
        return simple
    }

    /** v0.4.2：本轮实际使用模型的界面标签（会话模型 / 轻量模型 / 已回退）。 */
    fun decisionLabel(usedModel: String, baseModel: String, fallback: Boolean = false): String = when {
        fallback -> "已回退会话模型 · $usedModel"
        usedModel == baseModel -> "会话模型 · $usedModel"
        else -> "轻量模型 · $usedModel"
    }

    /** 路由说明（显示在 UI）。 */
    fun describe(enabled: Boolean, simpleModel: String): String = when {
        !enabled -> "已关闭：全部请求使用当前大模型"
        simpleModel.isBlank() -> "已开启但未选择云端小模型：暂不路由"
        else -> "已开启：简单任务/日志分诊 → ${simpleModel.trim()}；复杂任务 → 当前会话云端模型"
    }
}
