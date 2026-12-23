package com.muyun.miao.ui.manual

/**
 * 内置使用手册目录（参考 Aiqyll ManualCatalog 的「分组 + 搜索 + 离线正文」结构，文案与实现为自有内容）。
 * 正文来自 APK 内 assets/docs/guide/<slug>.md，离线可读，随版本更新。
 */
data class ManualEntry(
    val slug: String,
    val title: String,
    val keywords: String = "",
) {
    val assetPath: String get() = "docs/guide/$slug.md"
}

data class ManualGroup(
    val title: String,
    val entries: List<ManualEntry>,
)

object ManualCatalog {
    val groups: List<ManualGroup> = listOf(
        ManualGroup(
            title = "入门",
            entries = listOf(
                ManualEntry("quick-start", "快速上手", "第一次 开始 配置 模型 入口 三步"),
                ManualEntry("overview", "功能总览", "索引 更多功能 地图 能力"),
                ManualEntry("chat", "聊天与输入", "输入框 附件 引用 余额 桌面宠物 消息 气泡 对话 项目 开发主项目 长按选择复制 一次性开发APP 编译APK skills 技能"),
                ManualEntry("thinking-delivery", "思考过程与交付文件", "思考链 折叠 默认 收起 交付 文件 位置 回复下方 翻译"),
                ManualEntry("export-source", "导出项目源码", "导出 源码 zip 打包 项目 备份"),
            ),
        ),
        ManualGroup(
            title = "环境与开发",
            entries = listOf(
                ManualEntry("dev-sandbox", "开发沙盒与终端", "Mychangwu 沙盒 产物 Alpine Linux 容器 终端 shell 权限"),
                ManualEntry("builtin-env", "内置环境与统一工具目录", "Alpine Linux PRoot 真实环境 Android 开发 快速开发 逆向 编译 apk 环境 工具 统一目录 下载 记录 manifest env_list env_install env_call env_remove"),
                ManualEntry("workbench", "开发工作台与开发直显", "工作台 信息 直显 预览 WebView 点选 涂画 自动刷新 计划模式 上下文 步骤 tokens 用时 改动文件"),
                ManualEntry("extension", "扩展玩法：浏览器 · 酒馆 · 子代理", "浏览器 酒馆 角色卡 子代理 手机控制 shizuku root"),
                ManualEntry("reverse-control", "设备控制与权限（逆向与系统控制）", "设备控制 权限 检测 缺少 手机控制 逆向 分析 apk dex elf arsc axml 反编译 签名 系统控制 shell 网络 部署 站点 无障碍 root shizuku"),
            ),
        ),
        ManualGroup(
            title = "助手扩展",
            entries = listOf(
                ManualEntry("overlay", "悬浮球与气泡", "悬浮球 悬浮窗 小鲸鱼 气泡 拖拽 贴边 自动收起 形象"),
                ManualEntry("anti-burn-in", "防烧屏", "防烧屏 扫描线 黑屏 烧屏 amoled 屏幕保护 模式"),
                ManualEntry("notifications", "通知与实时活动", "通知 完成 出错 确认 提问 灵动岛 实时活动 进度"),
            ),
        ),
        ManualGroup(
            title = "设置与维护",
            entries = listOf(
                ManualEntry("storage", "存储空间", "存储 空间 清理 缓存 删除 环境 统一目录 linux rootfs"),
                ManualEntry("faq", "常见问题", "faq 问题 帮助 排查 错误 解决"),
            ),
        ),
    )

    val all: List<ManualEntry> = groups.flatMap { it.entries }

    private val bySlug: Map<String, ManualEntry> = all.associateBy { it.slug }

    fun entry(slug: String): ManualEntry? = bySlug[slug]

    fun search(query: String): List<ManualEntry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return all.filter { entry ->
            entry.title.contains(q, ignoreCase = true) ||
                entry.keywords.contains(q, ignoreCase = true) ||
                entry.slug.contains(q, ignoreCase = true)
        }
    }
}
