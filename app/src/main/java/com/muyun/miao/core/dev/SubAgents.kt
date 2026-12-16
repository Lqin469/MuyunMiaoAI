package com.muyun.miao.core.dev

/**
 * 子代理预设（参考 dsh-Go 子代理与 Aiqyll 多智能体分工）：
 * 主对话通过内置工具 subagent 调用，子代理独立完成一项任务后把结果交回主对话。
 */
object SubAgents {
    data class Role(val id: String, val name: String, val desc: String, val system: String)

    val roles: List<Role> = listOf(
        Role(
            id = "researcher",
            name = "调研员",
            desc = "拆解问题、检索信息、归纳要点与结论",
            system = "你是一个调研子代理。请围绕主对话给出的任务进行拆解、检索与归纳，输出结构化中文结果：先给结论，再列关键要点与依据，最后给出可执行建议。不要寒暄，不要编造事实。",
        ),
        Role(
            id = "coder",
            name = "编码员",
            desc = "编写、审查与解释代码，给出完整实现",
            system = "你是一个编码子代理。请完成主对话给出的开发任务：输出完整可用的代码或修改方案，说明关键设计、依赖与运行方式，指出潜在风险。代码需完整，不要省略关键部分。",
        ),
        Role(
            id = "reviewer",
            name = "校对员",
            desc = "检查错误、风险、逻辑与表达问题",
            system = "你是一个校对与审查子代理。请逐项检查主对话给出的内容或代码：找出错误、遗漏、风险点、逻辑不一致与表达问题，并给出具体修改建议，按严重程度排序。",
        ),
        Role(
            id = "writer",
            name = "写作员",
            desc = "整理文档、文案、总结与提纲",
            system = "你是一个写作子代理。请根据主对话的任务产出简洁清晰的中文文档/文案/总结，结构分明、重点突出、可直接使用，不要添加无意义的套话。",
        ),
    )

    fun find(id: String?): Role {
        val key = id?.trim()?.lowercase().orEmpty()
        return roles.firstOrNull { it.id == key || it.name == key } ?: roles.first()
    }
}
