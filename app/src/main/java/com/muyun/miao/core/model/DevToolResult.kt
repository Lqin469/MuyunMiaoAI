package com.muyun.miao.core.model

/**
 * v0.3.13：工具执行结果契约模型（原定义在 core.dev.DevSandbox.kt）。
 * 下沉到 core.model 后，core.ai / core.module / ui 等层无需依赖 core.dev 实现即可共享结果结构，
 * 消除 core.ai <-> core.dev / core.module 的双向依赖。
 */
data class DevToolResult(
    val ok: Boolean,
    val tool: String,
    /** 中文动作名（写入文件 / 运行 / 读取文件 …）。 */
    val title: String,
    /** 一行摘要（路径 / 命令），展示在 dsh-Go 风格工具行。 */
    val detail: String,
    /** 结果详情（展开查看）。 */
    val output: String,
    /** 本次写入 / 交付的文件（相对 Mychangwu 路径）。 */
    val files: List<String> = emptyList(),
    /** 可直接预览运行的文件（HTML / 图片 / SVG 等）。 */
    val previewFile: String = "",
    /** 完整输出 / 报错日志（工具失败时供「报错日志详情」一键复制排查）。 */
    val log: String = "",
    /** v0.1.54：文件写入/删除本次新增的字数（折叠工具行仍展示变更量）。 */
    val addedChars: Int = 0,
    /** v0.1.54：文件写入/删除本次删减的字数。 */
    val removedChars: Int = 0,
    /** v0.1.56：本轮工具生成的截图（相对 Mychangwu；任务完成后由主流程自动删除，不作为交付文件展示）。 */
    val screenshots: List<String> = emptyList(),
    /** v0.1.57：写入/编辑后的内容完整性警告（未闭合/占位/HTML 结构不完整），用于交付前校验，避免把半成品当成品完成。 */
    val warnings: List<String> = emptyList(),
    /** v0.3.00：结构化错误码（如 INVALID_ARGUMENTS / USER_REJECTED / DANGEROUS_RM）。 */
    val code: String = "",
    /** v0.3.00：模块工具结果强制不可信标记与归属包名。 */
    val trust: String = "",
    val modulePkg: String? = null,
)
