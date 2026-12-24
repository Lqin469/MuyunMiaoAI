package com.muyun.miao.core.ai

/**
 * v0.1.99：任务完成驱动的工具循环策略（参考 Aiqyll StatefulAgentWorkflow 与 dsh-Go Agent 循环）。
 *
 * 设计要点：
 * - 不设「单轮最多 12 次工具调用」硬上限：模型每次发起工具调用就执行并把结果回填，直到模型给出最终答复或用户停止；
 * - 不设单轮墙钟强制截断：长任务（环境安装/编译/多轮自检）由模型自然收尾或用户点停止；
 * - 仅保留异常兜底：截断自动续写有独立上限、协议纠正/外部 MCP 轮次有高上限、连续复述相同说明停止续跑；
 * - 上下文增长交由 ContextWindowPolicy 滑动窗口 + 摘要控制。
 */
object AgentLoopPolicy {
    /** 单次输出被长度上限截断时的最大自动续写次数（与工具步数无关）。 */
    const val MAX_TRUNCATION_CONTINUES = 12
    /** 外部 MCP / 工具调用格式纠正等协议轮次的安全上限（常规任务远达不到）。 */
    const val MAX_PROTOCOL_ROUNDS = 120

    /** 只要模型还在发起工具调用且用户未停止，就继续执行：不设步数硬上限（保留参数便于调用处表达意图与单测）。 */
    fun canExecuteToolCall(devRounds: Int): Boolean = devRounds >= 0

    /** 任务未完成（只说不做/交付未通过）时持续自动续跑；仅连续复述相同说明（无进展）时停止。 */
    fun shouldAutoContinue(autoContinues: Int, pendingStop: Boolean, deliveryBlocked: Boolean, repeatBlocked: Boolean): Boolean =
        autoContinues >= 0 && (pendingStop || deliveryBlocked) && !repeatBlocked

    /** 截断续写是否还可继续。 */
    fun canContinueTruncated(truncationContinues: Int): Boolean =
        truncationContinues >= 0 && truncationContinues < MAX_TRUNCATION_CONTINUES

    /** 协议轮次（外部 MCP / 格式纠正）是否还可继续。 */
    fun canRunProtocolRound(rounds: Int): Boolean = rounds in 0 until MAX_PROTOCOL_ROUNDS
}
