# 代码地图

## 目录职责

| 目录 | 放什么 |
|---|---|
| `app/src/main/java/com/muyun/miao/` | 全部 Kotlin 源码（单模块） |
| `app/src/main/res/` | strings.xml、themes.xml |
| `gradle/libs.versions.toml` | 依赖版本目录 |
| `docs/` | 开发/功能/恢复日志 + UI 设计规范 |
| `FUSION/` | 来源与许可说明 |
| `e开发产物/测试版/` | 测试版 APK 归档 |
| `.handoff/` | AI 交接记忆层 |
| `build/`、`.gradle/`、`.kotlin/` | 构建产物，勿手改 |

## 入口

- 应用入口：`app/src/main/java/com/muyun/miao/MainActivity.kt` ✅
- 状态与业务：`app/src/main/java/com/muyun/miao/MiaoViewModel.kt` ✅

## 任务 → 文件

| 我要做什么 | 改这些文件 | 注意 |
|---|---|---|
| 改常规首页（Hero/快捷入口 + 内联待办/笔记快速记录） | `ui/HomeScreen.kt` | 文案已恢复笔记；`HeroCard`/`QuickAction`；`vm.quickAddNote` |
| 改知识库列表/搜索/筛选 | `ui/NotesScreen.kt` | 带 `onBack` 返回键；文案已改知识库 |
| 改笔记编辑 | `ui/EditorScreen.kt` | 返回时自动保存 |
| 改待办 | `ui/TodosScreen.kt` | 进度环 `TodoProgressRing` |
| 改聊天页/输入条 | `ui/ChatScreen.kt` | 几何/动效口径见 `docs/UI设计规范.md` |
| 改设置中心入口 | `ui/settings/SettingsCenterScreen.kt` | 只放入口卡片；AI 入口已改名「AI 设置」 |
| 改外观主题子页 | `ui/settings/SettingsAppearanceScreen.kt` | `vm.setTheme` |
| 改对话与记忆子页 | `ui/settings/SettingsConversationScreen.kt` | 记忆/思考过程开关 |
| 改 AI 设置供应商列表 | `ui/settings/SettingsAiScreen.kt` | 卡片列表 + 当前使用行 + 生成参数入口；顶栏 ＋ 添加 |
| 改添加/编辑供应商页与拉取模型弹层 | `ui/settings/SettingsProviderEditScreen.kt` | 表单 `AiProvider`；保存 `vm.saveProvider(form, activate)`；拉取 `CloudChatService.fetchModels(cfg)`；无自定义面板 |
| 改生成参数子页 | `ui/settings/SettingsGenerationScreen.kt` | `vm.setAiParams`；引擎模式 `vm.setEngineMode` |
| 改多供应商模型/存储/迁移 | `core/model/Models.kt` `AiProvider`、`core/data/MiaoStore.kt` `saveProviders/saveAiParams`、`MiaoViewModel` `saveProvider/deleteProvider/selectProviderModel/setActiveProvider` | 旧 `config_json` 自动迁移；`MiaoUiState.config` 派生 |
| 改协议高级能力（完整URL/Responses API/缓存键/多Key/自定义头/代理） | `core/ai/CloudProtocols.kt`、`CloudChatService.kt`、`Models.kt` `AiConfig` | 多 Key 在 401/402/403/429 时静默切换重发 |
| 改用量/余额子页 | `ui/settings/SettingsUsageScreen.kt` | `vm.refreshBalance` |
| 改数据管理子页 | `ui/settings/SettingsDataScreen.kt` | `vm.clearChat/clearAllConversations` |
| 改关于子页 | `ui/settings/SettingsAboutScreen.kt` | 版本文案 |
| 改记忆库页 | `ui/MemoryScreen.kt` | 页面标题「记忆库」；`vm.updateUserMemory/regenerateUserMemory/setMemoryEnabled` |
| 改 AI 状态胶囊（模型/余额） | `MainActivity.kt` `AiStatusPill`、`MiaoViewModel.refreshBalance/saveConfig` | 模型显示 3s 后切余额 |
| 改费用估算/计价表 | `core/ai/CostEstimator.kt` | 每百万 tokens 标价；`ChatScreen.kt` 红字横幅 |
| 改 AI 生成参数/存储 | `core/model/Models.kt` `AiConfig`、`core/data/MiaoStore.kt`、`core/ai/CloudProtocols.kt` | temperature/maxTokens/customPrompt |
| 改顶部导航（响应式 / 云端本地切换 / ＋）/侧边抽屉/转场/Toast | `MainActivity.kt` | `AppTopBar`、`ModeSwitch`、`CloudLocalSwitch`（点击配置/长按切换）、`DrawerPanel`（胶囊 知识库/记忆库/待办）、`ApplySystemBars` |
| 改余额鲸娘/本轮消耗 | `ui/WhaleBalance.kt`、`ui/ChatScreen.kt` | Canvas 自绘 `drawWhaleGirl`、互动气泡、9–16s 定时走动；`WhaleBalanceBar` |
| 改渠道详情/模型编辑 | `ui/settings/SettingsProviderDetailScreen.kt`、`SettingsModelEditScreen.kt`、`Models.kt` `AiModelConfig`、`MiaoViewModel.saveModelConfig` | 渠道详情点击模型进入编辑；Token 解析 `formatTokensShort/parseTokensShort` |
| 改外观主题（明暗/配色/自定义） | `core/ui/Theme.kt`、`ui/settings/SettingsAppearanceScreen.kt`、`MiaoStore` theme_mode/custom_theme_color | 6 预设 + custom；`MiaoPalettes.resolve`；深色由 `darkOf` 派生 |
| 改自定义背景图（配置/导入/渲染/设置卡） | `core/ui/Wallpaper.kt`、`Theme.kt` `LocalWallpaper`、`Components.kt` `MiaoBackground`、`SettingsAppearanceScreen.kt` `WallpaperSettingsCard`、`Models.kt` `WallpaperConfig`、`MiaoViewModel.importWallpaper/setWallpaper*`、`MiaoStore.saveWallpaper` | 图片存 `filesDir/wallpaper/`；窗口算法同 dsh-Go windowIn |
| 改余额气泡/大肥鱼桌宠 | `ui/WhaleBalance.kt`、`res/drawable-nodpi/pet_whale_*.png` | 三态素材；消耗并入同一胶囊 |
| 改聊天输入框展开动画 | `ui/ChatScreen.kt` `Composer`、`core/ui/Motion.kt` `Collapse/COLLAPSE_MS` | 单进度 `open` + 自定义 `Layout` |
| 改会话长按菜单/重命名/置顶/复制 | `MainActivity.kt` `ConversationItem`/`ConversationActionSheet`/`RenameConversationDialog`/`DeleteConversationDialog`、`MiaoViewModel.renameConversation/togglePinConversation/copyConversationText`、`Conversation.pinned` | 长按用 `pressableLong`（`Components.kt`） |
| 改抽屉会话排序/更多功能入口 | `MainActivity.kt` `DrawerPanel` | 扁平列表置顶优先；层叠键展开更多功能 |
| 改技能 Skills（列表/编辑/提示注入） | `ui/settings/SettingsSkillsScreen.kt`、`Models.kt` `SkillItem`、`MiaoViewModel.saveSkill/toggleSkill/deleteSkill/restoreBuiltinSkills/buildSystemPrompt`、`MiaoStore.saveSkills` | DataStore `skills_json`；默认 4 内置 |
| 改 MCP 服务（配置/测试/工具/对话调用） | `ui/settings/SettingsMcpScreen.kt`、`core/ai/McpService.kt`、`Models.kt` `McpServer/McpToolInfo`、`MiaoViewModel.saveMcpServer/testMcpServer/sendMessage`、`ChatScreen.kt` `ToolResultBubble` | Streamable HTTP；标记块 `<<<MCP_CALL>>>`；无 OAuth/stdio |
| 改本地模型参数页 | `ui/settings/SettingsLocalModelScreen.kt`、`Models.kt` `LocalModelConfig`、`MiaoViewModel.setLocalModel/setLocalModelPath`、`MiaoStore.saveLocalModel` | SAF `OpenDocument`；`local_model_json`；引擎预留 |
| 改矢量桌宠/余额气泡 | `ui/WhaleBalance.kt` `drawBigFishMaid`/puffs/bubble | 无位图资源；气泡宽度自适应；`¥` 符号 |
| 改顶栏/聊天输入框 | `MainActivity.kt` `AppTopBar`、`ui/ChatScreen.kt` `Composer` | 单行；收起 footer 为 0 尺寸占位 |
| 改插件导入（文件/ZIP/文件夹） | `core/skill/SkillImport.kt`、`ui/settings/SettingsSkillsScreen.kt`、`MiaoViewModel.importSkills` | SAF；SKILL.md/CLAUDE.md frontmatter |
| 改 MCP 作用域/工具开关 | `ui/settings/SettingsMcpScreen.kt`、`SettingsMcpEditScreen.kt`、`McpServer.scope`、`McpToolInfo.enabled`、`MiaoViewModel.toggleMcpTool` | 停用工具过滤提示与调用 |
| 改原图桌宠/余额对齐 | `ui/WhaleBalance.kt`、`res/drawable-nodpi/pet_whale_{idle,happy}.png`、`ChatScreen.kt` 余额条 padding | 原图透明底精灵 |
| 改输入框底栏/tray | `ui/ChatScreen.kt` `Composer`/`ComposerIconButton`/`ComposerTrayAction` | dsh-Go 模型胶囊 + Aiqyll 圆按钮 |
| 改启动恢复上次页面 | `MainActivity.kt` `routeKey/buildInitialStack/LaunchedEffect(current)`、`MiaoViewModel.rememberMode/rememberScreen` | 键 `last_mode`/`last_screen` |
| 改会话历史模型/持久化 | `core/model/Models.kt` `Conversation`、`core/data/MiaoStore.kt`、`MiaoViewModel` 会话方法 | 旧 `chat_json` 自动迁移 |
| 改 AI 欢迎页/输入条/费用红字 | `ChatScreen.kt` `WelcomePane`/`Composer`/费用横幅 | 输入条含 ＋ 菜单与展开胶囊；费用横幅点击 `vm.dismissTurnCost` |
| 改状态/持久化逻辑 | `MiaoViewModel.kt`、`core/data/MiaoStore.kt` | 字段修改要同步 encode/decode |
| 改主题配色 | `core/ui/Theme.kt` | 新增主题加入 `MiaoPalettes.all` |
| 改动效时长/曲线 | `core/ui/Motion.kt` | 四档 90/160/240/280ms |
| 改云端协议 | `core/ai/CloudProtocols.kt`、`CloudChatService.kt` | 三家请求/SSE/模型清单 |
| 改通用组件 | `core/ui/Components.kt` | 玻璃顺序：shadow→clip→background→border |
| 增删图标 | `core/ui/MiaoIcons.kt` | 仅使用 core 已有图标或自绘（已有 Spark/Mic/Stop/ArrowUp/CircleOutline/Layers/Grid） |
| 改版本号 | `app/build.gradle.kts` | versionCode 每次构建 +1 |

| 改笔记/知识库分离 | `Models.kt` `Note`、`core/data/MiaoStore.kt` `saveKnowledge`/`knowledge_json`、`MiaoViewModel.saveKnowledge/deleteKnowledge/togglePinKnowledge`、`ui/Navigation.kt` `Screen.Knowledge`、`ui/NotesScreen.kt`/`EditorScreen.kt` `knowledge`、`MainActivity.kt` 路由 `knowledge` | 两套独立列表；系统提示只注入 knowledge |
| 改会话多选/文件夹/绑定目录 | `MainActivity.kt` `DrawerPanel`/`ConversationItem`/`ConversationActionSheet`/`MoveFolderDialog`/`BindDirectoryDialog`、`Models.kt` `ChatFolder`、`MiaoStore.kt` `saveChatFolders`、`MiaoViewModel` `createChatFolder/moveConversations/bindConversationDir/deleteConversations` | 长按菜单进入；SAF tree uri 持久授权 |
| 改输入框/加号附件/提示词优化/全屏输入 | `ui/ChatScreen.kt` `ComposerTopRow`/`Composer`/`AttachmentBottomSheet`/`FullScreenInputDialog`/`SendKey`、`MiaoViewModel.optimizePrompt/consumeOptimizedPrompt`、`CloudChatService.stream` | 透明描边；≥150 字显示展开；附件写入输入框文本标记 |
| 改当前会话模型/思考强度弹层 | `ui/ConversationModelSheet.kt`、`MainActivity.kt` `CloudLocalSwitch`/`modelSheetOpen`、`Conversation.providerId/model/reasoningEffort`、`MiaoViewModel.setConversationModel/setConversationReasoningEffort`、`MiaoUiState.effectiveProvider/config`、`CloudProtocols.kt` | 点击云端胶囊打开；长按仍切云端/本地 |
| 改 MCP 配置/工具页 | `ui/settings/SettingsMcpScreen.kt` `SettingsMcpEditScreen`/`McpToolsTab`、`SettingsMcpScreen` 列表卡片 | 工具清单与开关在编辑页「工具」标签，带搜索 |
| 改插件/skills 页与导入合并 | `ui/settings/SettingsSkillsScreen.kt` `PluginAddBottomSheet`、`core/skill/SkillImport.kt` `mergePlugins`、`SkillItem.kind`、`MiaoViewModel.importSkills`、`MiaoStore.kt` skills kind | 标题「插件/skills」；ZIP/文件夹多技能合并为一个插件 |

| 改内置开发沙盒 / Mychangwu | `core/dev/DevWorkspace.kt`（根目录解析/分类/安全路径/扫描/删除）、`core/dev/DevSandbox.kt`（`<<<DEV_CALL>>>` 解析与工具执行）、`MiaoViewModel.buildSystemPrompt/sendMessage`、`ui/WorkspaceScreen.kt`、`ui/dev/DevPreview.kt`、`Navigation.kt Screen.Workspace` | AI 工具调用写文件/运行 HTML；Workspace 页预览与删除 |
| 改每日应用使用时间 | `MainActivity.kt` onResume/onPause/`flushAppUsage`、`MiaoViewModel.addAppUsage`、`MiaoStore.kt` `app_usage_json`、`SettingsUsageScreen.kt` `rangeDayKeys/dayKeyLabel` | 前台每 20 秒 + 退后台累计到当天 |
| 改聊天消息样式（dsh-Go） | `ChatScreen.kt` `MessageBubble`/`ReasoningRow`/`SkillUsedRow`/`DevToolMessage`/`DeliveredFilesCard`/`ToolResultBubble`、`Models.kt ChatMessage`、`MiaoStore.kt` 消息编解码、`MiaoViewModel.matchSkill` | 工具行/思考行可展开，交付卡片点击预览 |
| 改顶部透明模糊 | `MainActivity.kt` `TopBarFrostedBackdrop`/MiaoRoot `rememberGraphicsLayer`、`HomeScreen.kt`/`ChatScreen.kt` 顶部留白 | API 31+ BlurEffect，低版本磨砂薄纱 |

| 改手机控制（权限与 AI 工具） | `core/device/PhoneControl.kt`、`MiaoAccessibilityService.kt`、`SettingsPhoneControlScreen.kt`、`MiaoViewModel.executeDevCall`、`MiaoViewModel.buildSystemPrompt` | 权限模式 auto/accessibility/shizuku/root；phone_* 工具 |
| 改内置浏览器 / 终端 | `core/dev/WebBrowser.kt`、`ui/BrowserScreen.kt`、`ui/TerminalScreen.kt`、`MiaoViewModel.executeDevCall`、`MainActivity` pendingBrowserUrl、`DevSandbox.runCommand` | browse open/read；pendingBrowserUrl 自动跳转；终端沙盒/Root |
| 改通知 / 灵动岛 / 后台运行 | `core/device/MiaoBackgroundServices.kt`（`MiaoNotificationCenter`/`MiaoKeepAliveService`/`FeatureServices`）、`SettingsNotificationsScreen.kt`、`MainActivity.kt` `DynamicIsland`/onResume sync、`Models.kt FeatureSettings`、`MiaoViewModel.maybeNotifyTask/updateFeatures` | 前台不通知；后台发送；v0.1.19 起悬浮球/防烧屏改由 Aiqyll 移植模块承担 |
| 改防烧屏（Aiqyll 移植） | `core/device/antburnin/{AntiBurnInService,AntiBurnInBlackActivity,AntiBurnInSettingsRepository,AntiBurnInBlackState,TaskRuntimeState}.kt`、`ui/settings/AntiBurnInSection.kt`、`SettingsAntiBurnScreen.kt`、`MainActivity.applyAntiBurnMode`、`AndroidManifest.xml`、`MiaoNotificationCenter.ensureChannels`（`anti_burn_in_service`） | 4 档模式；DataStore `anti_burn_in_prefs`；`MiaoServices` 单例；需悬浮窗权限；dataSync FGS |
| 改系统实时活动（灵动岛消息显示） | `core/device/MiaoLiveActivity.kt`（`miao_live` 渠道/提升字段/ProgressStyle/shortCriticalText）、`MiaoViewModel.kt`（sendMessage/optimizePrompt/finishAssistant/stopGeneration 发布与停止）、`MiaoNotificationCenter.ensureChannels`、`AndroidManifest.xml` `POST_PROMOTED_NOTIFICATIONS` | 参考 dsh-Go 设计独立实现（未复制其代码）；点击通知带 `EXTRA_OPEN_SESSION_ID` 跳会话 |
| 改聊天输入框/余额/思考一体化/交付文件位置 | `ui/ChatScreen.kt` `Composer`/`ComposerTopRow`/`MessageBubble`/`AssistantCard`/`ReasoningStrip`/`DeliveredFilesCard`/`attachDeliveredFilesToReply`、`ui/WhaleBalance.kt`（v0.1.21 已恢复旧版 90dp 排列）、`MiaoViewModel.kt`（交付 files 挂到 assistant 消息） | 输入框 42dp 文本区；余额恢复经典气泡+桌宠；思考默认收起只一行；交付卡片在回复下方 |
| 改使用手册 | `ui/manual/ManualCatalog.kt`（分组/搜索/资产路径）、`ManualScreen.kt`（目录↔正文 + 轻量 Markdown 渲染）、`assets/docs/guide/*.md`（13 篇）、`ui/Navigation.kt` `Screen.Manual`、`MainActivity.kt` 路由、`SettingsCenterScreen.kt`/`AllFeaturesScreen.kt` 入口 | 离线读取 assets；参考 Aiqyll 结构自有实现；未涉及 GPL 代码复制 |
| 改内置环境 / AI 统一工具目录 | `core/dev/DevEnvironment.kt`（统一目录 `Mychangwu/环境/`、manifest.json、工具清单.md、builtin android/quick/reverse/compile、installBuiltin/installFromUrl/registerLocal/call/remove）、`core/dev/DevSandbox.kt`（env_list/env_install/env_call/env_remove）、`ui/settings/SettingsEnvScreen.kt`、`Screen.SettingsEnv`、`MiaoViewModel.kt` 系统提示/前缀、`SettingsDataScreen.kt` 逐项删除、`SettingsCenterScreen.kt`/`AllFeaturesScreen.kt` 入口 | 已存在同来源/同名工具直接复用；下载上限 150MB；env_call 30s 超时；删除同步清单 |
| 改 AI 开发流式/工具调用/产物 | `core/dev/DevSandbox.kt`（`parseCalls`/`stripStreamingCalls`/`hasUnfinishedCall`/`parseFieldsLoose`）、`MiaoViewModel.kt`（`sendMessage` 主循环、`turnFiles`、`finishAssistant`、`executeDevCall`、`setPlanMode`）、`ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt`（`AssistantCard`/`StreamingStatusPill`/`Composer`/`hideImeForSheet`） | maxTokens 下限 8192；多调用；截断自动续写≤2；最终回复汇总交付文件；纯思考步骤一行条 |
| 改顶部毛玻璃 / 侧边栏会话项 | `MainActivity.kt`（页面层 Box 录制全屏、`AnimatedContent` 加 `statusBarsPadding`；`ConversationItem` 字号/内边距/文件夹标签去重） | 录制层坐标必须与根坐标一致，否则模糊采样错位重影 |
| 改内置环境安装与校验 | `core/dev/LinuxEnv.kt`（`isEnvInstalled`/`verifyInstalledFiles` rootfs 符号链接解析）、`core/dev/DevEnvironment.kt`（`BuiltinEnv.verifyCommand`、`installBuiltin(force)`、`refreshSizes` 过滤/共享大小 0）、`SettingsEnvScreen.kt` | 安装后容器内 verify 通过才写标记与记录；`env_call` 依赖同一校验 |
| 改直显点选多选/键盘/回对话 | `ui/workbench/WorkbenchPanel.kt`（`PICKER_INSTALL_JS`/`PICKER_UNINSTALL_JS`、`PickedDraft`、`WorkbenchLiveTab(onBackToChat)`、`MiaoLocalWebPreview` 焦点屏蔽、`WorkbenchPanel` 透传 `onOpenChat`） | 点选模式 pointer/touch/mouse/focus 全拦 + WebView 失焦；完成时汇总 picks 发送并回聊天 |
| 改技能引用搜索/置顶 / 弹层随键盘 | `core/data/MiaoStore.kt`（`pinned_skills`）、`MiaoViewModel.kt`（`pinnedSkills`/`togglePinnedSkill`）、`ui/ChatScreen.kt`（`SkillPickerSheet`/`ProjectPickerSheet`/`AssistantCard`） | 置顶按名称持久化；两份弹层均 `imePadding` |
| 改 AI 输出字号 / 流式滚动防抽搐 / 思考窗口 | `ui/AssistantMarkdown.kt`（正文 16/26.4sp、标题 20/18/16.5sp、代码 14/21.7sp、`MdInlineText` remember）、`ui/ChatScreen.kt`（`AssistantCard`、`ReasoningStrip(active)`、`ReasoningTickerWindow`、`reasoningTickerTail`、`followBottom` 逐帧校准、`streamTick`、`bottomAnchorIndex` 锚点、`BoxWithConstraintsCompat` 全宽、`MessageBubble` bubbleMax） | v0.1.25 起思考流式 = 固定三行窗口 + 逐帧贴底（Aiqyll 思路/dsh-Go ThinkingTicker 思路）；AI 卡片全宽 |
| 改开发直显 | `ui/workbench/WorkbenchPanel.kt`（`WorkbenchLiveTab` 扫描/错误态、`MiaoLocalWebPreview`、`localAssetResponse` 虚拟源 `https://muyun.local/`、`previewUrlFor`、`previewMimeOf`）、`res/xml/network_security_config.xml`（明文仅白名单放行，清单无 `usesCleartextTraffic`） | v0.1.25 起绕开 file://，拦截请求从 Mychangwu 读本地资源；改 MIME/路径逻辑看这两个函数 |
| 改开发工作台右侧栏 | `ui/workbench/WorkbenchPanel.kt`、`MainActivity.kt`（`workbenchOpen`/`AppTopBar` 网格钮/右侧滑入/状态栏统一 backdrop）、`ui/ManualCatalog.kt`+`assets/docs/guide/workbench.md` | 信息 Tab 统计与设置/计划模式；直显 Tab WebView/JS 桥点选/涂画/自动刷新/发 AI |
| 改顶部栏 / 桌宠余额 / 输入框项目与 Skills | `MainActivity.kt` `TopBarFrostedBackdrop`/`ModeSwitch`/`CloudLocalSwitch`、`ui/WhaleBalance.kt`、`ui/ChatScreen.kt`（`Composer`/`ComposerProjectChip`/`ProjectPickerSheet`/`SkillPickerSheet`/`SkillRefChip`/`ComposerTopRow`）、`MiaoViewModel.kt`（`bindConversationProject`/`unbindConversationProject`/`sendMessage(raw, forcedSkillName)`/`buildSystemPrompt`） | 顶部 bgTop 渐变 + palette.glass；桌宠 30×36/36×44dp；项目绑定自动建/归入会话文件夹；强制技能注入提示 |
| 改真实内置环境 / 终端 | `core/dev/LinuxEnv.kt`（rootfs 解压/PRoot 运行）、`core/dev/DevEnvironment.kt`（真实 apk 安装四套环境）、`DevSandbox.kt` env_*、`SettingsEnvScreen.kt`、`TerminalScreen.kt`、`SettingsDataScreen.kt`（存储空间）、`jniLibs/{arm64-v8a,x86_64}/*`、`assets/container/alpine-rootfs-*.bin`、`app/build.gradle.kts` useLegacyPackaging | PRoot 资产来自 Aiqyll（GPL-3.0，登记 PROVENANCE）；manifest 记录在 Mychangwu/环境；终端优先真实 Linux |
| 改全部功能 / 导出源码 | `ui/AllFeaturesScreen.kt`（搜索框 + 常用/更多分组）、`ui/ExportSourceDialog.kt`、`core/dev/DevWorkspace.kt` `listProjects`/`exportSourceZip(root, project)`、`MiaoViewModel.kt` `exportProjectSource(project)`、`ui/WorkspaceScreen.kt` 导出按钮 | v0.1.22 起可按项目选择导出；zip 输出 `Mychangwu/导出/`，排除 `环境/` 与 `导出/` |
| 改悬浮窗助手 / 悬浮球（Aiqyll 移植） | `core/device/overlay/{OverlayFeed,OverlayWindowGeometry,OverlaySettingsRepository,OverlayController,AgentOverlayService,OverlayBubble,OverlayAgentModels,OverlayMiaoTheme}.kt`、`ui/settings/{OverlaySettingsSection,OverlaySettingsViewModel,OverlayWidgets,SettingsOverlayScreen}.kt`、`MiaoViewModel.sendMessage/stopGeneration/refreshBalance` 上报、`MainActivity` `EXTRA_OPEN_SESSION_ID`/`MiaoOverlayNav`、`MiaoServices.kt`、`assets/overlay/whale_girl.webp` | 双窗口球+气泡；DataStore `overlay_prefs`；`agent_overlay` 通知渠道；问题/授权卡待工具编排接入 |
| 改工具确认内联卡 / 询问模式（v0.1.62） | `ui/ChatScreen.kt` `InlineToolApprovalHost`/`InlineApprovalCard`/`InlineMeteredEnvPrompt`/`AskModeChip`/`Composer`、`core/dev/ToolPolicy.kt` `AskMode`/`needsApproval`、`MiaoViewModel.kt` `setAskMode`/`awaitApproval`/`resolveApproval`、`core/model/Models.kt` `FeatureSettings.askMode`、`core/data/MiaoStore.kt` `saveFeatures`/`decodeFeatures`、`MainActivity.kt`（已移除确认 AlertDialog） | 确认卡在聊天输入框顶部内联展示；左下角按钮切换 `risk`（默认）/ `all`（调用和执行都需要询问）/ `none`（全部无需询问），切换后清空本轮记忆并即时影响后续 DEV_CALL 与外部 MCP 调用 |
| 改子代理 / 酒馆 / 引用 | `core/dev/SubAgents.kt`、`MiaoViewModel.runSubAgentTask/saveTavernCard/startTavernChat`、`SubAgentScreen.kt`、`TavernScreen.kt`、`ChatScreen.kt ReferencePickerSheet`、`MiaoStore` tavern/subagent 存储 | subagent 工具；酒馆角色注入；@ 引用上下文 |
| 改全部功能页 / 设置搜索 / 存储分析 | `ui/AllFeaturesScreen.kt`、`SettingsCenterScreen.kt`、`SettingsDataScreen.kt`、`Navigation.kt`、`MainActivity.kt` 路由/抽屉入口 | 网格入口；搜索过滤；8 类占用与单项清理 |
| 改无效模型自动移除 | `SettingsProviderEditScreen.kt`、`SettingsProviderDetailScreen.kt`、`MiaoViewModel.pruneProviderModels` | autoPruneModels 开关 |

## 数据流

Compose 页面 → `MiaoViewModel`（`MutableStateFlow<MiaoUiState>`）→ `CloudChatService.stream`（OkHttp SSE，IO 调度）→ 逐片回写消息；笔记/待办/配置/对话经 `MiaoStore` 写 DataStore（JSON 字符串）。

## 状态管理 / 缓存

| 方案 | 用在哪 | 约定 |
|---|---|---|
| StateFlow | 全应用页面 | 单状态对象 `MiaoUiState` |
| DataStore Preferences | notes/todos/chat/config/theme/memory | 键为 JSON 字符串，解码失败回落默认值 |
| remember 本地状态 | 搜索词、草稿、表单 | 不跨页面共享 |

## 不能碰的地方

| 路径 | 原因 |
|---|---|
| `build/`、`app/build/` | 构建产物 |
| `local.properties` | 本机 SDK 路径，禁止提交 |
| `LICENSE` | GPL-3.0 法律文本 |
| 改询问按钮文案 / 环境进度折叠 / 重新对话缩小 / 交付文件点击预览（v0.1.63） | `ui/ChatScreen.kt` `AskModeChip`/`EnvAutoInstallBanner`/`AssistantCard`/`DeliveredFilesCard` | 「询问」两字按钮；进度卡 158dp 折叠胶囊；删除行内重复 clickable 改 `pressableLong` |
| 改 XML / Markdown / Java / py / C / C++ / C# 实时预览 | `core/dev/DevWorkspace.kt` `previewKind`、`core/dev/JavaUiPreview.kt` `renderXml`、`ui/dev/DevPreview.kt` `XmlPreview`/`MarkdownPreview`、`core/dev/DevSandbox.kt` `previewFile` | 弹窗 500ms 轮询文件时间刷新；md 走 `AssistantMarkdownText`，xml 走 Android 布局/标签结构 HTML |
| 改 AI 环境自动补齐 / 失败自愈 / 快捷脚本工具（v0.1.63） | `core/dev/DevEnvironment.kt` `TARGET_ENV_ALIASES`/`call`/`ensureQuickFallbackTool`/`inferEnvKeys`/`autoRepair`、`core/dev/ToolRegistry.kt` `preflight`、`MiaoViewModel.kt` `maybeAutoRepairToolFailure`/`buildSystemPrompt` | env_call 缺失环境自动安装；失败 4 次触发自愈（每轮≤3 次）；兜底工具 `环境/auto/quick-*.sh` |
| 改询问按钮三色标签 / 环境下载横条 / 预览与原 v0.1.63 交互 | `ui/ChatScreen.kt` `AskModeChip`/`EnvAutoInstallBanner`、`core/dev/ToolPolicy.kt` `AskMode` | 默认绿/询问淡蓝/危险红；横条 30dp 仅名称+进度条 |
| 改开发沙盒页精简 / 存储空间细粒度清理 / 环境页折叠 | `ui/WorkspaceScreen.kt`、`ui/settings/SettingsDataScreen.kt`、`ui/settings/SettingsEnvScreen.kt`、`MiaoViewModel.kt` `clearNotes/clearKnowledge/clearCustomSkills/clearMcpServers/clearTavernCards` | 详情默认折叠；清理前二次确认 |
| 改灵动岛/实时活动展示内容 | `core/device/MiaoLiveActivity.kt` `Content`/`postNotification`、`MiaoViewModel.kt` `publishLive` | 阶段/详情/模型/供应商/步数/排队；API36 shortCriticalText 使用阶段 |
| 改开发环境超时 / 更名「开发环境」 | `core/dev/LinuxEnv.kt` `run`、`core/dev/DevEnvironment.kt` `call`/`installBuiltin`、`ui/TerminalScreen.kt`、`core/dev/DevSandbox.kt`、`js`/环境页/手册 | stdin→/dev/null；lite 300s；用户可见不再出现「简易环境」 |
| 改输入框底排按钮尺寸 / 任务中回显 / 发送方式上移（v0.1.65） | `ui/ChatScreen.kt` `Composer`/`ComposerRoundButton`/`ComposerGlyphButton`/`SendButton`/`AskModeChip`/`ComposerProjectChip`/`StreamingStatusPill`/`PendingSendsStrip`、`MiaoViewModel.kt` `sendMessage`/`pendingSends`、`Models.kt` `PendingSend` | 30dp 圆键；回显显示在输入框上方；立即读/排队读取与已用时同排 |
| 改后台保活 / 开发环境速度与超时（v0.1.65） | `core/device/MiaoBackgroundServices.kt` `ACTION_TASK`/`startTaskService`/`stopTaskService`、`LinuxEnv.kt` `CACHE_MS`/`killProcessTree`、`DevEnvironment.kt` `call`/`installBuiltin` | 任务临时前台服务；缓存 30s；lite 600s、其他 300s |
| 改完成态判定 / 字体 / 报错复制 / 顶栏小时数（v0.1.65） | `MiaoViewModel.kt` `looksLikeFinalAnswer`/`needsAutoContinue`/耗尽分支、`ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt` `splitAssistantError`/`extractErrorOnly`/`AssistantCard`、`MainActivity.kt` `ModeSwitch` | 完整结论直接收尾无报错；完成状态粗黑、报错红；复制仅错误；对话中显示 `AI·x.xh` |
| 改输入框原大小 / 顶栏小时数延迟收缩（v0.1.66） | `ui/ChatScreen.kt` `Composer`、`MainActivity.kt` `ModeSwitch` | 只缩小底排按钮，输入区恢复 42dp/9-6dp；小时数结束后 3s 收缩 |
| 改开发直显布局 / 去除转语言 / 全屏顶层（v0.1.66） | `ui/workbench/WorkbenchPanel.kt` `WorkbenchPanel`/`WorkbenchLiveTab`/`WorkbenchFloatingButton`/`WorkbenchMiniButton`、`MainActivity.kt` BackHandler | 顶部单行工具条；全屏隐藏顶栏与信息区，退出全屏悬浮右上角 |
| 改全屏退出键位置 / 直显模式行右侧（v0.1.67） | `ui/workbench/WorkbenchPanel.kt` `WorkbenchPanel`/`WorkbenchLiveTab`/`WorkbenchMiniButton` | 移除 `WorkbenchFloatingButton` 悬浮右上角 |
| 改底排对齐 / 左下按钮尺寸 / 发送箭头居中（v0.1.67） | `ui/ChatScreen.kt` `Composer`/`AskModeChip`/`ComposerProjectChip`/`SendButton`、`core/ui/MiaoIcons.kt` `ArrowUp` | 底部对齐+30dp 行；5×3dp/9.5sp；箭头 y5..19 |
| 改浮层顺序 / 环境进度与余额同行（v0.1.67） | `ui/ChatScreen.kt` 悬浮输入层、`ComposerTopRow`/`EnvProgressInline` | 思考条固定贴输入框；进度左余额右同一 40dp 行 |
| 改全屏按钮位置 / 模式行统一切换（v0.1.68） | `ui/workbench/WorkbenchPanel.kt` `WorkbenchLiveTab` | 移除顶栏全屏键，模式行右侧固定「全屏/退出全屏」 |
| 改侧栏手势 / 左右边缘滑动拉出（v0.1.68） | `MainActivity.kt` 根布局边缘热区 | 左缘右滑开抽屉、右缘左滑开工作台；14dp 热区 44dp 阈值 |
| 改悬浮球图标/吉祥物/应用图标（v0.1.68） | `assets/overlay/whale_girl.webp`、`res/drawable-nodpi/miao_mascot.png`、`res/mipmap-*/ic_launcher[_round].png`、`AndroidManifest.xml`、`SettingsAboutScreen.kt` | 蓝发鲸鱼少女风格；关于页展示吉祥物；五档密度图标 |
| 改侧栏滑动范围（v0.1.69） | `MainActivity.kt` `MiaoRoot` 根容器 `pointerInput` | 任意位置横滑 ≥48dp：右滑抽屉、左滑工作台；移除边缘热区 |
| 改应用图标 / 几何风（v0.1.69） | `scripts/gen_geometric_icon.py`、`res/mipmap-*/ic_launcher[_round].png` | 运行脚本重新生成五档方形/圆形图标 |
| 改 webcat 云控 / 使用统计（v0.1.69） | `core/net/WebcatConfig.kt`、`WebcatClient.kt`、`WebcatStore.kt`、`WebcatManager.kt`、`ui/WebcatDialogs.kt`、`ui/settings/SettingsStatsScreen.kt`、`MainActivity.kt`、`AndroidManifest.xml`、`res/xml/network_security_config.xml`、`res/xml/file_paths.xml` | APP_ID 仅在 `WebcatConfig`；冷启动 `WebcatManager.coldStart`；弹窗串行；设置顶栏「统计」 |
| 改使用统计 / 统计融合 / 超级详情（v0.1.70） | `ui/settings/SettingsUsageScreen.kt`、`SettingsCenterScreen.kt` | 顶栏统计按钮与独立 Stats 页已删除；不再显示 App ID |
| 改备份恢复 / 关于检测更新 / 存储清理 / 设置搜索（v0.1.70） | `core/data/BackupManager.kt`、`ui/settings/SettingsBackupScreen.kt`、`SettingsAboutScreen.kt`、`SettingsDataScreen.kt`、`SettingsCenterScreen.kt`、`AllFeaturesScreen.kt` | 路由 `settings_backup`；搜索模糊子序列 |
| 改全盘文件扫描 / 知识库 / AI 文件查找（v0.1.70） | `core/device/PhoneFileScanner.kt`、`ui/workbench/WorkbenchPanel.kt` `WorkbenchScanBar`、`MiaoViewModel.applyPhoneScanResult`/init 观察者、`DevSandbox.phone_files`、`ToolRegistry` | 工作台底部扫描；缺权限拒绝；索引自动刷新 |
| 改环境导出 / 会话导出 / 双击返回（v0.1.70） | `DevEnvironment.exportRecord`、`SettingsEnvScreen.kt`、`MainActivity.kt`、`MiaoViewModel.exportConversation` | 双击返回 2 秒 |
| 改应用图标更简洁（v0.1.70） | `scripts/gen_geometric_icon.py` | 运行脚本重新生成五档 mipmap |
| 改顶栏布局（v0.1.71） | `MainActivity.kt` `AppTopBar`/`TopRightCluster`/`TopModeSegment`/`CloudLocalInline` | 左侧会话名；右侧 常规/AI ┃ 云端 单一胶囊 |
| 改设置入口 / 移除快捷入口（v0.1.71） | `SettingsCenterScreen.kt` | 删除更多功能快捷入口；使用手册右侧 `ScanFileSideButton` |
| 改扫描入口与扫描页（v0.1.71） | `ui/settings/FileScanScreen.kt`、`core/device/PhoneFileScanner.kt`、`WorkbenchPanel.kt` | 路由 `FileScan`；进度回调、分类统计、压缩包样本 |
| 改顶栏恢复上一版（v0.1.72） | `MainActivity.kt` `AppTopBar`/`ModeSwitch`/`CloudLocalSwitch` | 仍无工作台按钮 |
| 改扫描入口到工作台底部（v0.1.72） | `WorkbenchPanel.kt` `WorkbenchBottomLinks`、`MainActivity.kt` `onOpenScan`、`SettingsCenterScreen.kt` | 使用手册 + 右侧扫描文件 |
| 改扫描递归与文件夹分布（v0.1.72） | `PhoneFileScanner.kt`、`FileScanScreen.kt` | 含隐藏目录/文件；跳过 Android/data、Android/obb |
| 加聚光灯教学引导（v0.1.72） | `ui/manual/SpotlightTour.kt`、`ManualScreen.kt`、`MainActivity.kt` `MiaoRoot` | 24 步；遮罩消费触摸 + 禁横滑 + 拦截返回；右上角跳过 |


## v0.1.73 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改工作台底部功能栏（使用手册/扫描文件/产物/设置） | `ui/workbench/WorkbenchPanel.kt` `WorkbenchActionBar`/`WorkbenchActionItem` | v0.1.73；原 `WorkbenchBottomLinks`/`WorkbenchBottomChip` 与 `WorkbenchInfoTab` 内快捷图标行已删除 |
| 改聚光灯高亮/步骤/文案 | `ui/manual/SpotlightTour.kt` `SpotlightTour.steps`/`TourAnchors`/`Modifier.tourAnchor`/`SpotlightTourOverlay` | v0.1.73；每步 `anchor` 实测坐标 + `target` 兜底 + `openDrawer/openWorkbench` |
| 给新功能/按钮加聚光灯 | 控件 Modifier 加 `.tourAnchor("唯一id")`，`steps` 中登记 | 抽屉/工作台内功能用 `openDrawer/openWorkbench = true` |
| 引导状态与页面/面板切换 | `MainActivity.kt` `MiaoRoot` `LaunchedEffect(tourStep)` | 自动展开/收起抽屉与工作台，结束恢复栈与面板 |


## v0.1.74 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改运行日志/崩溃捕获 | `core/util/FileLogger.kt`（recent/copySnapshot/CrashLoggingHandler）、`ui/settings/RunLogScreen.kt` | v0.1.74；每条日志含堆栈，闪退前同步落盘 |
| 修聚光灯高亮/步骤/文案 | `ui/manual/SpotlightTour.kt` | v0.1.74；安全夹取防止第 12 步闪退；第 9 步已删除 |
| 改输入框项目绑定 | `ui/ChatScreen.kt`（已移除；@ 引用项目仅引用） | v0.1.74 |
| 改记忆/知识直连 AI | `MiaoViewModel.kt` `buildSystemPrompt`/`selectKnowledgeForPrompt`/`autoCaptureMemory`/`distillMemoryFromConversations` | v0.1.74 |
| 改环境导出/导入与目录 | `core/dev/DevEnvironment.kt` `exportRecord`/`importExportedArchive`、`ui/settings/SettingsEnvScreen.kt` | v0.1.74；真实 rootfs v2 包 |


## v0.1.75 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改环境多选导出/导入 | `ui/settings/SettingsEnvScreen.kt`（selectMode/selectedKeys/startBatchExport/importArchivesFromDir/SelectCheck） | v0.1.75；批量导出真实包、批量还原安装 |
| 改 AI 开发输出规范 | `MiaoViewModel.kt` `buildSystemPrompt`「开发输出规范（Qyguifan + 沐云交接）」 | v0.1.75；普通对话不落盘、开发任务建独立文件夹、文档写清多选导出/导入 |
| 规范来源 | `qyguifan.zip`（Qyguifan 开发产出规范）、`muyun-handoff.zip`（沐云开发交接规范） | 两份规范融合进 AI 开发输出规则 |


## v0.1.76 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 维护开发进展、完成度、后续计划与真机验证清单 | `docs/开发进展与计划.md` | 单一事实来源；旧分版本计划/清单/待开发文档已删除 |
| 裁剪旧版本详情 | `docs/开发日志.md`/`docs/功能日志.md`/`docs/开发过程恢复.md` | 只保留最近 10 版详情，更早压缩为历史索引 |


## v0.1.77 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改工具实时输出 | `core/dev/DevEnvironment.kt`/`DevSandbox.kt`/`ToolRegistry.kt`、`core/device/PhoneControl.kt`/`ShizukuSupport.kt`/`PrivilegedShell.kt`（onOutput 链）、`MiaoViewModel.kt` 进度协程 | v0.1.77 |
| 改状态条/待发送条交互 | `ui/ChatScreen.kt` `StreamingStatusPill`/`PendingSendsStrip`/`PendingActionButton` | v0.1.77；右侧三按钮 |
| 改引导步骤 | `ui/manual/SpotlightTour.kt` `steps` | v0.1.77；api 步 |

## v0.1.78 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改环境调用 prelude/命令拼接（env_call syntax error / 编译 APK） | `core/dev/DevEnvironment.kt` `joinPrelude`、`call`（android 超时 1800s）；`DevSandboxTest` | v0.1.78；prelude 与命令之间必须换行 |
| 改对话后台回收保留与恢复重试 | `core/data/MiaoStore.kt` `encodeMessages/decodeMessages`（pending）、`MiaoViewModel.kt` `persistStreamingSoon`/`flushStreamingConversations`/`recoverInterruptedConversations`、`MainActivity.onPause` | v0.1.78；0.7s 节流落盘 + onPause flush + 启动转中断态 |
| 改多模态/排队发送 | `MiaoViewModel.kt` `QueuedSend.images`/`sendMessage` 新回合初始化/`promotePendingSend`/队列弹出 `steer=false`、`ui/ChatScreen.kt` `sendCurrent`/`DevToolMessage` | v0.1.78 |
| 改内置浏览器 / 云控更新校验 | `core/dev/WebBrowser.kt` `validatePublicUrl`/`fetchText`、`core/net/WebcatManager.kt` `verifyDownloadedApk`/`openUrl`/`enqueueDialogs`、`WebcatConfig.kt`/`WebcatClient.kt` `sha256` | v0.1.78 |
| 改单测运行（中文路径） | `gradle.properties`（不要设 `-Dfile.encoding=UTF-8`）、`app/build.gradle.kts` `testOptions.unitTests.all` | v0.1.78；`:app:testDebugUnitTest` 直接通过 8/8 |

## v0.1.79 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改 env_call 超时/取消进程回收 | `core/dev/LinuxEnv.kt` `run` 内 `killProcessTree`/`collectTree`/`signalPid`、`processPidOf` | v0.1.79；B1 PRoot 孤儿进程修复 |
| 改 env_call 超时与省时提示 | `core/dev/DevEnvironment.kt` `call(timeoutSec)`/`timeoutAdvice`、`core/dev/DevSandbox.kt` `env_call` 参数 `timeout_sec` | v0.1.79；B2 |
| 改自动兜底 quick-* 生成/清理 | `DevEnvironment.ensureQuickFallbackTool`/`autoRepair`/`removeQuickFallback`、`DevSandbox.env_list` | v0.1.79；B3 |
| 改上下文裁剪/流式落盘/自动续跑 | `MiaoViewModel.kt` `buildTurns`/`foldOldToolContent`、`persistStreamingSoon`（2.5s）、`wantContinue`/`repeatedAutoCount`、`core/ai/CloudChatService.kt` 空闲/读取超时 | v0.1.79；B4/B5/B6/B7 |

## v0.1.80 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 一次对话开发 APP 并编译交付 APK | `core/dev/DevSandbox.kt` `runApkBuildTool`（WebView/原生/最小示例、离线 aapt2+javac+d8+zipalign+apksigner）、`ToolRegistry.kt`/`ToolPolicy.kt`、`MiaoViewModel.buildSystemPrompt`/`DEV_PROJECT_TOOLS` | v0.1.80；输出 `应用/<项目>/app-debug.apk` 并进入交付卡片 |
| 长按 AI 输出自由选择复制 | `ui/ChatScreen.kt` `AssistantCard`（`SelectionContainer`）、`MessageBubble` 时间戳长按操作菜单 | v0.1.80；消息操作改为长按时间 |
| 去会话文件夹 | `MainActivity.kt` `DrawerPanel`/`ConversationActionSheet`/`ConversationItem`；`MiaoViewModel.kt` `projectOf`/`ensureDevProject`/`bindConversation*` | v0.1.80；抽屉扁平列表，保留项目/目录绑定 |
| 改 read_file/run/phone_files/私有 APK/失败文案 | `DevSandbox.kt` `looksBinaryFile`/`runInSandbox`/`stagePrivateAppFile`/`phone_files`；`PhoneFileScanner.kt`；`DevEnvironment.purgeLegacyQuickFallbacks`；`MiaoViewModel` 扫描应用/失败文案 | v0.1.80；自检报告 P1/P2/P3 |
| 改输出截断续写 | `MiaoViewModel.kt` `continuedByTruncation`/截断续写分支、`silentAfterTools`、长内容分段落盘提示 | v0.1.80；会话中断防护 |

## v0.1.81 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改任务完成/交付判定（防未完成结束交付） | `core/ai/TaskDeliveryPolicy.kt`；`MiaoViewModel.kt` 收尾 `willComplete`/`finishAssistant`、工具循环 `lastToolFailure`/`repeatedToolFailures` | v0.1.81；APP/应用请求必须构建 APK，未通过交付校验标红不展示交付文件 |
| 改 AI 输出选择复制/长按菜单 | `ui/ChatScreen.kt` `selectingMessageId`/`SelectionModeHint`、`MessageAction.SELECT`、`MessageBubble` 双击 `onDoubleClick`、`AssistantCard` | v0.1.81；快速双击进入自由选择，长按菜单五项 |
| 改手机文件索引恢复/一致性 | `core/device/PhoneFileScanner.kt` `isIndexHealthy`/`snapshotFromMeta`/原子 rename；`DevSandbox` `phone_files`；`MiaoViewModel` 启动同步 | v0.1.81；索引缺失自动重扫，知识库摘要与 meta 一致 |
| 改 run 写文件路径 / list_files / search_files | `DevWorkspace.resolveTarget`/`listFilesInDir`/`listFiles`；`DevSandbox.kt` `list_files`/`search_files` | v0.1.81；显式分类保留、任意目录/深层、未知分类报错、排序稳定 |
| 跑单测 | `app/src/test/java/com/muyun/miao/core/ai/TaskDeliveryPolicyTest.kt`、`core/dev/DevSandboxTest.kt` | v0.1.81；共 19 项通过 |

## v0.1.82 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改交付文件展示形态/APK 安装 | `core/ai/TaskDeliveryPolicy.kt` `deliveryDisplayFiles`、`MiaoViewModel.kt` turnFiles 收尾过滤与补扫、`ui/ChatScreen.kt` `DeliveredFilesCard`/`installDeliveredFile` | v0.1.82；APP 只显示 APK、网页只显示 HTML、APK 点击安装 |
| 改 search_files 稳定/APK 版本提醒/临时副本清理 | `DevSandbox.kt` `searchFilesImpl`/apk-* 分支、`DevWorkspace.cleanupStaleStaging`、`MiaoViewModel` 启动清理 | v0.1.82；第四轮报告 P3-N1/P3-B/P3-7 |
| 跑单测 | `TaskDeliveryPolicyTest`（10 项）、`DevSandboxTest`（10 项） | v0.1.82；共 23 项通过 |

## v0.1.83 定位补充（已清理）

> v0.1.83 交付的 `scripts/termux/` 外部 Termux/proot-distro 部署套件已在 v0.1.84 按「只保留当前应用内沙箱容器」要求整体删除；不再维护。

## v0.1.84 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 容器沙箱唯一化 / 终端 | `ui/TerminalScreen.kt`（仅 Alpine 容器终端、自动离线初始化）、`core/dev/LinuxEnv.kt`、`core/dev/DevEnvironment.kt`、`core/dev/DevSandbox.kt` | v0.1.84；旧 BuiltinShell/scripts/termux 已删除 |
| 容器输出限幅/低功耗 | `core/dev/BoundedStream.kt`（BoundedLineReader/BoundedOutput/posixTimeZoneFor）、`LinuxEnv.run`（有界队列/Os.kill/100ms 轮询/TZ/git/bash）、`DevEnvironment.isCharging`/`autoInstallDefaults` | v0.1.84；单测 `BoundedStreamTest` |
| 依赖完整性 / 对标分析 | `dev-env.json` `requiredAssets`、`scripts/bootstrap.sh --verify-assets`、`docs/Aiqyll沙箱对比与优化.md`、`FUSION/PROVENANCE.md` | v0.1.84；14/14 资产 OK |

## v0.1.85 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改自动续跑/只回一段就结束 | `MiaoViewModel.kt` `devContextBefore`/`looksLikeActionRequest`/`looksLikeActionPreview`/`needsAutoContinue`（循环内 `taskLike`/`pendingStop`） | v0.1.85；会话开发上下文/行动预告/空回复/反问继续均续跑 |
| 改 md 等文档交付 | `core/ai/TaskDeliveryPolicy.kt`（`requiresDocumentProduct`/`isDocFile`/`deliveryDisplayFiles`）、`DevSandbox.contentWarningItems`（`PROSE_DOC_EXTS`）、`MiaoViewModel.collectTurnDeliverables` | v0.1.85；文档不误报省略告警、只展示文档成品、补扫 run/env_call 写出的交付文件 |
| 跑单测 | `TaskDeliveryPolicyTest`（13）、`DevSandboxTest`（11）、`BoundedStreamTest`（5）、`CloudProtocolsTest`（3） | v0.1.85；共 32 项通过 |

## v0.1.86 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改续跑判定（只回一段/多轮工具后仍预告就结束） | `core/ai/TurnContinuationPolicy.kt`（`needsAutoContinue`/`containsCompletionClaim`/`looksLikeActionPreview`/`isExplicitlyDone`）、`MiaoViewModel.kt` 循环内 `pendingStop` 与 nudge | v0.1.86；疑问/否定不算完成声明；行动预告不再限制未用工具；handoff 不续跑 |
| 跑单测 | `TurnContinuationPolicyTest`（9）、`TaskDeliveryPolicyTest`（13）、`DevSandboxTest`（11）、`BoundedStreamTest`（5）、`CloudProtocolsTest`（3） | v0.1.86；共 41 项通过 |

## v0.1.96 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改项目绑定字段/沙盒项目快选模型 | `core/model/Models.kt`（`Conversation.projectDir/projectType/projectName/projectSlug`、`SandboxProject`）、`core/model/SandboxProjects.kt`、`core/data/MiaoStore.kt`（`sandbox_projects_json`） | v0.1.96；旧 `boundDir/boundDirName` 镜像兼容；重启恢复 |
| 改输入框绑定按钮/选择面板/快选列表 | `ui/ChatScreen.kt` `Composer`、`ui/ProjectBindSheet.kt` `ProjectBindOverlay`、`MainActivity.kt` 侧栏长按绑定、`MiaoViewModel.bindConversationDir/bindSandboxProject/createSandboxProject/unbindConversationProject` | v0.1.96；按钮在输入框内右上角、首次对话后显示；沙盒新建失败红字报错 |
| 改工具层当前工作目录/outside_workspace | `core/dev/ProjectWorkspace.kt`（`ProjectScope`/`resolve`）、`core/dev/DevWorkspace.kt`（`createSandboxProjectDir`/`resolveLocalProjectRoot`）、`core/dev/DevSandbox.kt`（scoped 分支、`runScopedSandbox`/`listScopedFiles`）、`core/dev/ToolRegistry.kt`、`MiaoViewModel.executeDevCall/buildSystemPrompt` | v0.1.96；只认 projectType + projectDir；sandbox 基准根 `Mychangwu/projects/<slug>/`；根外绝对路径返回 `outside_workspace` |
| 改侧栏新建会话继承 | `MiaoViewModel.newConversation`、`SandboxProjects.newConversationInheriting` | v0.1.96；沙盒项目下新建会话继承字段且不建目录 |
| 跑项目绑定单测 | `app/src/test/java/com/muyun/miao/core/model/SandboxProjectsTest.kt`、`core/dev/ProjectWorkspaceTest.kt`、`core/dev/ProjectScopedSandboxTest.kt` | v0.1.96；总 115/115 |

## v0.1.97 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改语音长按说话/松手结束 | `ui/ChatScreen.kt`（`startVoiceInput`/`finishVoiceInput`、Composer EditText 长按+`setOnTouchListener`）、`core/device/MiaoSpeech.kt`（持续录音仅松手或 60s 结束） | v0.1.97；长按阈值后开始，ACTION_UP/CANCEL 收尾；权限授予后不自动开录 |
| 改项目绑定按钮显示/防重叠 | `ui/ChatScreen.kt` `showProjectBind = state.messages.isEmpty()` + Composer 独立一行 chip、`ProjectBindOverlay` 占位 `Conversation(0L)`、`MiaoViewModel.bindConversationDir/bindSandboxProject/createSandboxProject` | v0.1.97；新会话显示、已有对话隐藏（侧栏长按绑定） |
| 改沙盒项目 apk_build/收尾交付 | `core/dev/DevSandbox.kt` `apk_build` + `runApkBuildTool(..., scopedBase, scopedProjectName)`、`MiaoViewModel.collectTurnDeliverables(scope)`/`findProjectApk` | v0.1.97；沙盒项目根源码与 APK 输出，本地目录项目暂不支持 |

## v0.1.98 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改项目绑定面板返回键 | `ui/ChatScreen.kt`（`projectSheetOpen` 的 `BackHandler`）、`MainActivity.kt`（`bindConv` 的 `BackHandler`） | v0.1.98；面板打开时返回键先关闭，不再触发双击退出提示 |
| 改侧栏长按绑定层级 | `MainActivity.kt` `ConversationActionSheet.onBindDir`（`drawerOpen = false`） | v0.1.98；先收侧栏再展示 `ProjectBindOverlay`，关闭/绑定后回到当前会话 |

## v0.1.99 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改沙盒新建「去授权」入口/返回刷新 | `ui/ProjectBindSheet.kt`（`isAllFilesPermissionError`、`openAllFilesAccessSettings`、`OnAppResume`、`showGrantEntry`、`grantHint`/`grantFallback`）；权限判断复用 `core/dev/DevWorkspace.needsAllFilesAccess` | v0.1.99；仅未授权创建失败显示；已授权/空名/重名不显示；跳转失败降级文案 |
| 改 AI 工具循环步数/持续执行 | `core/ai/AgentLoopPolicy.kt`、`MiaoViewModel.kt`（`sendMessage` 工具循环：截断 `truncationContinues`、`devRounds` 无上限、`rounds` 用 `canRunProtocolRound`、`wantContinue` 用 `shouldAutoContinue`、系统提示「持续执行」） | v0.1.99；已无 12 步/600 秒/自动续跑 12 次提示 |
| 改 outside_workspace 审批后继续执行 | `core/dev/ProjectWorkspace.kt` `resolve(..., allowOutside)`、`core/dev/DevSandbox.kt` `execute(..., allowOutside)`、`core/dev/ToolRegistry.kt`、`core/dev/ToolPolicy.kt`、`MiaoViewModel.kt` `executeDevCall`/`awaitApproval` | v0.1.99；确认卡片允许后仅本次调用重跑；NONE 询问模式自动放行 |

## v0.2.00 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改会话执行中切换/新建/排队 | `MiaoViewModel.kt`（`streamingConversationId`、`newConversation`/`switchConversation`/`deleteConversation(s)`/`clearChat`、`sendMessage(targetConvId)`、`promotePendingSend`、`finishAssistant`/`stopGeneration`）、`ChatScreen.kt`（`isCurrentConversationStreaming`、`PendingSendsStrip(allowReadNow)`、`Composer`/`SendButton`）、`MainActivity.kt` `CloudLocalSwitch`、`WhaleBalance.kt` | v0.2.00；切换/新建不打断；其他会话执行中发送排到目标会话队列（「等待发送」）完成后自动续发 |
| 改新对话目录绑定继承 | `core/model/SandboxProjects.kt` `newConversation`、`MiaoViewModel.newConversation` | v0.2.00；新会话默认无任何绑定（不继承 projectDir/projectType/projectName/projectSlug/boundDir） |
| 改悬浮球气泡样式 | `core/device/overlay/OverlayBubble.kt`（`OverlayBall`/`OverlayAvatar`/`BubbleCard`/`StatusBubble`） | v0.2.00；球光环/气泡微渐变/状态点/链接卡/自绘进度条/排版 |
| 改余额与桌宠样式 | `ui/WhaleBalance.kt`（`WhaleBalanceBar`/`WhaleBalancePet`/`BalanceStatusDot`） | v0.2.00；余额胶囊语义色/等宽数字；桌宠投影/淡入/呼吸/气泡 |

## v0.2.01 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改顶栏运行中缓存文案 | `MainActivity.kt` `CloudLocalSwitch`；`MiaoViewModel` `MiaoUiState.cacheHitRateByConv`/`isStreamingConversation` | v0.2.01；运行中拿到 usage 整体显示「缓存命中率 N%」，否则「云端」 |
| 改思考链 Token 成本控制 | `core/ai/CloudProtocols.kt`（`sanitizeTurnsForRequest`/`stripThinkingBlocks`/`extractInlineThinking`/`parseThinkingTokens`、`StreamState.reasoningField`+`acceptReasoning`、`Usage.thinkingTokens`、Anthropic budget 上限）；`MiaoViewModel` `buildTurns`/`lastThinkingTokens`/`lastRoundOutputTokens`；`SettingsUsageScreen.kt` 思考占比磁贴 | v0.2.01；历史思考不重发、流式推理去重、reasoning_effort/budget_tokens、thinking_tokens 解析 |
| 改多会话并发开发 | `MiaoViewModel.kt`（`chatJobs`、`streamingConversationIds`、`steerAbortConvIds`、`turnApprovedToolsByConv`/`turnBrowseReadsByConv`/`turnFailuresByConv`/`steerCarryByConv`、`sendMessage` 目标会话忙碌判断、`stopGeneration(convId)`、`buildSystemPrompt(convId)`）；`ChatScreen.kt`/`WhaleBalance.kt`/`MainActivity.kt` | v0.2.01；同会话才排队/插话，不同会话并行 |
| 改 AI 输出结构 / 裸 invoke / env_call | `MiaoViewModel.buildSystemPrompt`「输出规范」；`core/dev/DevSandbox.kt`（`looksLikeToolInvoke`/`isToolInvokeOpen`/`parseDsmlCalls` 支持裸 `<invoke>`；env_call 缺 name 默认 lite） | v0.2.01；代码块折叠仍在 `AssistantMarkdown.kt` |

## v0.2.02 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改裸 BUILTIN_ENV_CALL / 几秒结束 | `core/dev/DevSandbox.kt`（`findBuiltinEnvCalls`/`parseTagAttributes`/`stripBuiltinEnvCalls`/`trimPartialBuiltinTail`、`hasUnfinishedCall`、`stripStreamingCalls`）；`core/ai/TurnContinuationPolicy.kt` 残留标签安全网 | v0.2.02；兼容自闭合/成对/跨行/引号内 `>` |
| 改 dev_call 占位纠偏 | `DevSandbox.resolvePlaceholderCall`/`inferToolFromArgs` | v0.2.02；action/type/function_name 同层键 + env_call 形态 |
| 改抽屉侧滑范围 | `MainActivity.kt` MiaoRoot `.pointerInput(current, ...)`（`drawerSwipeAllowed = current is Screen.Chat`） | v0.2.02；仅主页 AI 页右滑开抽屉 |
| 改余额显示（Aiqyll 同款） | `ui/WhaleBalance.kt`（`WhaleBalanceBar`/`WhaleBalancePet`/`BalanceFactRow`）、`ui/ChatScreen.kt` `ComposerTopRow`、`Models.kt` `Balance`、`CloudChatService.kt` DeepSeek 余额解析 | v0.2.02；收起单行 + 展开明细卡 + 桌宠头部 + 余额构成 |

## v0.2.03 定位补充

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改原生工具声明 / 三家协议工具调用 | `core/ai/NativeToolCatalog.kt`（Schema/结果格式化）、`core/ai/CloudProtocols.kt`（`ToolDefinition`/`ToolCallAcc`/`ChatChunk.ToolCall`、`chatRequest(...,tools)`、三家 `decodeFrame` 工具聚合、`sanitizeTurnsForRequest` 配对清理）、`CloudChatService.kt`（tools 透传/ToolCall/[DONE] flush） | v0.2.03；OpenAI Chat+Responses / Anthropic / Gemini |
| 改聊天工具执行/回放/结果 | `MiaoViewModel.kt`（`nativeTools`、`pendingNativeCalls`、工具循环 `nativeCalls + textCalls`、`executeDevCall` MCP 原生分支、`toolResultJson/toolModelResult` 写回）、`code/model/Models.kt`（`ToolCallRecord`、`ChatMessage.toolCalls/toolCallId/toolResultJson/toolModelResult`）、`MiaoStore.kt` 消息编解码、`buildTurns` | v0.2.03；顺序执行并保留现有审批/工具行 UI |
| 改工具提示/最终答复判定 | `MiaoViewModel.buildSystemPrompt`（原生协议说明/移除重复工具文本清单）、`TurnContinuationPolicy.looksLikeFinalAnswer`（结果摘要/关键变更/必要提示） | v0.2.03 |

## v0.3.00 定位补充（模块化 Agent Harness）

| 任务 | 看哪里 | 说明 |
|---|---|---|
| 改内置工具元数据（32 工具单源） | `core/module/BuiltinDescriptors.kt`、`core/ai/NativeToolCatalog.kt`、`core/dev/ToolPolicy.kt` | v0.3.00；`BuiltinDescriptors.ORDERED` 派生定义/Schema/风险；`ToolPolicy.HARD_GATE_TOOLS` |
| 改模块 manifest/校验/状态机/注册表/执行/健康/审计 | `core/module/{ModuleManifest,ModulePackageVerifier,ModuleStore,ModuleRepository,ModuleToolRegistry,ModuleToolExecutor,ModuleHealthChecker,ModuleAuditLog,HostModuleRuntime,CommandPolicyEngine,ModuleApprovalGate}.kt` | v0.3.00；资产 `assets/modules/official_reverse`、`assets/developer-module-template`；设置页 `ui/settings/SettingsModulesScreen.kt` |
| 改模块调用/硬闸门/审批 | `MiaoViewModel.kt`（`executeModuleTool`、`awaitApproval`、`resolveApproval`、`executeDevCall` 起始路由）、`ui/ChatScreen.kt` `InlineApprovalCard` | 硬闸门隐藏「不再询问」；`setAskMode(NONE)` 不放行硬闸门 |
| 改容器挂载 / `/sdcard` / 模块绑定 | `core/dev/LinuxEnv.kt` `buildProotArgv`、`core/module/RuntimePolicy.kt` | v0.3.00；默认 NONE；`hostModuleRuntime` 传 moduleBinds |
| 改设备直连/路径闸门/执行闸门/读屏策略 | `core/device/link/{DevicePathGate,ContentTrust}.kt`、`core/device/screen/ScreenPolicy.kt`、`ui/settings/SettingsDeviceLinkScreen.kt` | v0.3.00；`executeDevCall` 绝对路径闸门；功能开关在 `FeatureSettings` |
| 改执行展示 / 全自动 | `core/ai/exec/{ExecutionUiState,DiffSummarizer}.kt`、`core/ai/autorun/AutoRun.kt` | v0.3.00 纯逻辑+单测；Compose/真实会话接线未做 |


## v0.3.01 定位补充（接线）
- AutoRun 控制器/状态机：`core/ai/autorun/{AutoRun,AutoRunController}.kt`；宿主接入：`MiaoViewModel.kt` 的 `activeAutoRunOf`/`onSegmentReached`/`onModelDone`/`recoverAutoRunsOnStart`/`resolveAutoBudget`/`resumeAutoRun` 与主循环 `runExec`、`loopState` 段。
- 并行调度：`MiaoViewModel.kt` 主循环 `precomputed`/`parallelSafeTools`；`core/ai/ToolBatchScheduler.kt`。
- 执行展示：`core/ai/exec/ExecListBuilder.kt`、`ui/exec/ExecUi.kt`；`ChatScreen.kt` 的 `execItems`/`items(execItems)`；ViewModel 的 `emitExec`/`toggleExec*`/`persistExecOverrides`。
- 读屏：`core/device/MiaoAccessibilityService.kt`（`captureGate`/`screenshot`/`dumpNodes` 掩码）、`core/device/PhoneAgent.kt`（`backgroundReadDenied`/`snapshotOf`）。


## v0.3.02 定位补充（执行体验与审批）
- 瞬时状态/重试：`CloudChatService.kt` 的 `stream`（外层重试/Key 回调）与 `streamOnce`；`ExecutionUiState.kt` 的 `ReasoningTimer/TransientStatus/TransientAdded`；`MiaoViewModel.kt` 主循环 `CloudChatService.stream(...){ emitExec(TransientAdded) }` 与 `buildTurns(onCompacted=...)`；UI `ui/exec/ExecUi.kt` `TransientStatusRow`。
- 审批前缀记忆：`core/ai/ApprovalMemory.kt`；`MiaoViewModel.kt` 的 `approvalPatterns`/`awaitApproval`/`resolveApproval`；`ChatScreen.kt` `InlineApprovalCard` 三键 + `InlineToolApprovalHost(dimmed)`。
- 思考耗时与工具展开态：`ChatScreen.kt` `ReasoningStrip(elapsedMs)`、`DevToolMessage(expanded/onToggleExpand)`；ViewModel `execState.reasoningElapsedMs`/`toggleExecTool`。


## v0.3.03 定位补充（硬闸门默认同意）
- 会话级授权状态/判定：`core/dev/HardGateConsentRegistry.kt`；ViewModel `hardGateConsent`/`isHardGateAutoApproved`/`setHardGateAutoApprove`/`toggleHardGateAutoApprove`/`allowHardGateForSession`；自动放行在 `awaitApproval`（`shouldAutoAllow(effectiveHardGate, convId)`）。
- 清理点：`deleteConversations`/`deleteConversation`/`clearChat`/`clearAllConversations` 清理授权。
- UI：`ChatScreen.kt` 的 `HardGateConsentChip`（输入栏左下角）、`InlineApprovalCard` 硬闸门「本会话始终允许」按钮。


## v0.3.04 定位补充
- 合并审批：`core/module/ModuleToolExecutor.kt` 的 `dispatch(preApproval)`；`MiaoViewModel.kt` 主循环 `modulePreApprovals`（按 `resolveModuleBinding` 归组）+ `executeModuleTool/executeDevCall(modulePreApproval)`。
- 执行投影：`core/ai/exec/ExecutionProjection.kt`；ViewModel `syncLiveFromExec`/`emitExec`/`publishLive`（只写阶段文案提示）；MCP 分支补 `ToolStarted/ToolFinished`。
- 思考展开持久化：`ChatScreen.kt` `ReasoningStrip(expandedOverride/onToggleExpanded)`、`MessageBubble`/`AssistantCard` 透传 `execState.overrides.reasoning` 与 `vm.toggleExecReasoning`。


## v0.3.05 定位补充（对话界面交互）
- 硬闸门菜单开关：`ChatScreen.kt` `AskModeChip`（`hardGateAutoApprove/hardGateToggleEnabled/onToggleHardGateAutoApprove`，DropdownMenu 底部开关项）；已移除独立 `HardGateConsentChip`。
- 工具行/报错：`ChatScreen.kt` `DevToolMessage`（`rowTitle` 通用文案、`errorPreview` 红色报错卡、展开区报错置顶、`ErrorLogCopyPill`）。
- 时间/间距：`MessageBubble` `showTimeMeta = isUser || message.content.isNotBlank()`；LazyColumn `spacedBy(6.dp)`。
- 余额：`WhaleBalance.kt` `BalanceCapsule`/`BalanceDetailPanel`/`balanceUiModel`；`ChatScreen` 输入列 `balancePanelOpen` + `BalanceCapsule` 行 + `BalanceDetailPanel` AnimatedVisibility；`StreamingStatusPill` 右侧余额行。


## v0.3.06 定位补充（余额形态融合与过渡动画）
- 余额形态融合卡片：`ui/WhaleBalance.kt` 的 `BalanceMorphCard`（单个容器：`animateDpAsState` 圆角/内边距、`animateColorAsState` 描边、`animateContentSize`、头部 `Crossfade`、详情 `AnimatedVisibility`）；`ChatScreen.kt` 输入列 `balancePanelOpen` + `balanceAbsorbed` + `AnimatedVisibility(BalanceMorphCard)`。
- 水滴余额按钮：`ui/WhaleBalance.kt` 的 `DropletBalanceButton`（`spentText` 取 `BalanceUiModel`）；`ChatScreen.kt` `StreamingStatusPill` 右侧调用、左侧阶段+`liveSummary`+`已思考 mm:ss`。
- 执行过渡动画：`ChatScreen.kt` `ExecItemEnter`（上浮淡入）、LazyColumn 条目 `.animateItem(...)` + `.animateContentSize(...)`、`AssistantCard` 根容器与正文 `AnimatedVisibility`、`DevToolMessage`/`ReasoningStrip`/`StreamingStatusPill` 的 `animateContentSize`、思考框外层 `AnimatedVisibility`。


## v0.3.07 定位补充（三档模式与流水动画）
- 模式与审批：`core/dev/ToolPolicy.kt` `AskMode`（RISK/PLAN/NONE）与 `needsApproval`；`core/module/ModuleApprovalGate.kt` `HardGatePolicy`；`MiaoViewModel.setAskMode`/`awaitApproval`；`MiaoStore` askMode 解码（all→plan）；`ChatScreen.kt` `AskModeChip`（三档，无硬闸门开关）、`InlineApprovalCard`（无本会话始终允许）；计划提示词在 `MiaoViewModel.buildSystemPrompt`（`## 计划模式（先计划再输出）`）。
- 流水动画：`ui/WhaleBalance.kt` `BalanceMorphCard`（flow/AnimatedContentSize/drawWithContent 水带）；`ChatScreen.kt` 思考框 `AnimatedVisibility` 的 `expandHorizontally/shrinkHorizontally`。
- D19 预算：`core/ai/autorun/AutoRun.kt` `AutoRunConfig`（0=不限）；`AutoRunController.onSegmentReached`。


## v0.3.08 定位补充（水球收起与执行态动画）
- 余额收起水球：`ui/BalanceCollapseBurst.kt`（`BalanceCollapseSpec`、`BalanceCollapseBurst`，三阶段 Canvas 绘制）；`ChatScreen.kt` 状态 `balanceCollapseSpec/balanceCollapseSeed/balanceCapsuleRevealed/rootOrigin/balanceCardOrigin/balanceCardSize/balanceRevealAlpha` 与 `startBalanceCollapse()`；余额槽 `onGloballyPositioned` 采集坐标；root Box 末尾挂载 overlay。
- 思考框动画/淡胶囊：`ChatScreen.kt` 思考框 `AnimatedVisibility`（expand 560ms / exit 420ms）；`ui/WhaleBalance.kt` `DropletBalanceButton`（淡胶囊样式）。
- 执行态动画条件：`ChatScreen.kt` items 的 `animModifier`/`ExecItemEnter(animate = convStreaming)`、`MessageBubble(animateTransitions = convStreaming)` → `AssistantCard`/`DevToolMessage`/`ReasoningStrip(animateTransitions)`。


## v0.3.09 定位补充
- 水球动画：`ui/BalanceCollapseBurst.kt`（四阶段 1250ms：收球 275ms / 下落 450ms / Q 弹 350ms / 变胶囊 175ms；落点输入框上方）。
- 思考与代码样式：`ui/AssistantMarkdown.kt`（`MdBlock.Code` 深色代码卡片、`MdInlineText` 行内代码药丸、块间距 2dp）；`ui/ChatScreen.kt` `ReasoningStrip` 思考面板（浅主题色底 + 左竖条 + 推理标签）。
- 壁纸可读性：`core/ui/Wallpaper.kt` `WallpaperVeil`；`ui/ChatScreen.kt` root 内壁纸页面色薄纱。
- 回到最新消息：`ui/ChatScreen.kt` root Box 末尾 `AnimatedVisibility(showJumpToLatest, Modifier.align(Alignment.TopCenter))`；旧输入列内按钮已移除；间距常量见 LazyColumn `spacedBy(2.dp)` 与各卡片 `Arrangement.spacedBy(2.dp)`。
