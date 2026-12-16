package com.muyun.miao.ui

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
    data object Settings : Screen
    data object SettingsAppearance : Screen
    data object SettingsConversation : Screen
    data object SettingsAi : Screen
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
    data class Editor(val noteId: Long?, val knowledge: Boolean = false) : Screen
}
