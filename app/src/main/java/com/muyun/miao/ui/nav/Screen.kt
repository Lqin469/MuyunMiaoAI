package com.muyun.miao.ui.nav

/** 页面路由（轻量自管栈，无需 Navigation 依赖；设置分区使用语义化子路由）。 */
sealed interface Screen {
    data object Home : Screen
    data object Notes : Screen
    data object Knowledge : Screen
    data object Todos : Screen
    data object Chat : Screen
    data object Memory : Screen
    /** 开发沙盒（内置开发环境 + Mychangwu 产物浏览/预览）。 */
    data object Workspace : Screen
    /** 更多功能（原全部功能；设置之外的功能网格入口页）。 */
    data object AllFeatures : Screen
    /** 使用手册（参考 Aiqyll 离线手册：分组目录 + 搜索 + 正文阅读）。 */
    data object Manual : Screen
    /** 容器终端（Alpine Linux PRoot 容器）。 */
    data object Terminal : Screen
    /** 酒馆（角色卡扮演）。 */
    data object Tavern : Screen
    /** 子代理（角色与执行记录）。 */
    data object SubAgent : Screen
    /** 后台任务（执行状态、子代理、停止）。 */
    data object BackgroundTasks : Screen
    /** 内置浏览器（AI 可直接调用，WebView 打开网页）。 */
    data class Browser(val url: String = "") : Screen
    data object Settings : Screen
    data object SettingsAppearance : Screen
    /** 个性：自定义 AI 回复对用户的称呼（留空不添加固定称呼）。 */
    data object SettingsPersona : Screen
    data object SettingsConversation : Screen
    data object SettingsAi : Screen
    /** 设备控制与权限（缺少权限检测 / 直连内置工具与权限状态）。 */
    data object SettingsPhoneControl : Screen
    /** 通知（完成 / 出错 / 确认 / 提问 / 实时活动）。 */
    data object SettingsNotifications : Screen
    /** 防烧屏（Aiqyll 移植：扫描线 / 任务运行时黑屏）。 */
    data object SettingsAntiBurn : Screen
    /** 悬浮窗助手（Aiqyll 移植：小鲸鱼状态气泡与悬浮球）。 */
    data object SettingsOverlay : Screen
    /** 内置环境与 AI 统一工具目录（Android / 快速开发 / 逆向 / 编译 APK）。 */
    data object SettingsEnv : Screen
    /** v0.3.00：AI 功能模块（安装/启用/停用/卸载撤销/开发者模式）。 */
    data object SettingsModules : Screen
    /** v0.3.00：设备连接与本地文件（总开关/授权单/后台读屏）。 */
    data object SettingsDeviceLink : Screen
    data object SettingsLocalModel : Screen
    data object SettingsSkills : Screen
    data class SettingsSkillEdit(val skillId: Long?) : Screen
    data object SettingsMcp : Screen
    data class SettingsMcpEdit(val serverId: Long?) : Screen
    data class SettingsProvider(val providerId: Long?) : Screen
    data class SettingsProviderDetail(val providerId: Long) : Screen
    data class SettingsModelEdit(val providerId: Long, val modelId: String) : Screen
    data object SettingsUsage : Screen
    data object SettingsData : Screen
    data object SettingsAbout : Screen
    /** 备份与恢复（DataStore + SharedPreferences 本地备份）。 */
    data object SettingsBackup : Screen
    /** 文件扫描（全盘文件索引、分类统计与压缩包列表）。 */
    data object FileScan : Screen
    /** 运行日志（实时运行 / 报错 / 崩溃堆栈，可一键复制定位）。 */
    data object RunLog : Screen
    data class Editor(val noteId: Long?, val knowledge: Boolean = false) : Screen
}
