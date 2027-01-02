# 功能台账

> 状态：`todo` / `doing` / `done` / `broken` / `deferred`

## 总览

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 全新工程骨架与构建配置 | build | done | `app/build.gradle.kts`、`gradle/libs.versions.toml` | 离线构建通过 |
| 四套主题与切换 | core/ui, settings | done | `core/ui/Theme.kt`、`SettingsScreen.kt` | 实时切换并持久化 |
| 玻璃组件与背景 | core/ui | done | `core/ui/Components.kt` | MiaoBackground / GlassCard / MiaoInput |
| 自绘图标补充 | core/ui | done | `core/ui/MiaoIcons.kt` | Spark/Mic/Stop/ArrowUp/CircleOutline |
| 页面转场 | app | done | `MainActivity.kt` | AnimatedContent 双向转场 + Toast；v0.1.4 新增设置子路由 |
| 顶部双按钮导航（常规/AI，默认 AI） | app | done | `MainActivity.kt` `AppTopBar`/`ModeSwitch` | v0.1.1（未实机） |
| 侧边抽屉（主导航/主题/记忆/设置） | app | done | `MainActivity.kt` `DrawerPanel` | v0.1.1（未实机） |
| 欢迎页参考图样式 | app, ui | done | `ChatScreen.kt` `WelcomePane` | v0.1.1（未实机） |
| 常规首页去时段问候 | ui | done | `HomeScreen.kt` | v0.1.2（未实机） |
| 启动恢复上次退出页面（默认仍 AI） | app, data | done | `MainActivity.kt` `buildInitialStack`、`MiaoViewModel.rememberMode/rememberScreen`、`MiaoStore.kt` | v0.1.2（未实机） |
| 多会话历史（新建/切换/删除/持久化/旧数据迁移） | data, vm, ui | done | `Models.kt` `Conversation`、`MiaoStore.saveConversations`、`MiaoViewModel`、`MainActivity.kt` `ConversationRow` | v0.1.2（未实机） |
| 抽屉旧版设置分组 | app, vm | done | `SettingsScreen.kt`、`MiaoViewModel.setShowReasoning` | v0.1.2 建立；v0.1.3 抽屉改为参考图分组 |
| 抽屉重做：头部来过天数/新对话胶囊/搜索/快捷胶囊 | app, data | done | `MainActivity.kt` `DrawerPanel`/`SoftChip`、`MiaoStore.saveFirstUse`、`MiaoViewModel.daysUsed` | v0.1.3（未实机） |
| 会话时间分组（今天/昨天/7天/30天/更早按月）+ 筛选 | app | done | `MainActivity.kt` `sessionGroupKey`/`buildSessionGroups`/`sessionGroupLabel`（参考 Aiqyll ChatDrawer） | v0.1.3（未实机） |
| 跨会话搜索 + 命中片段高亮 | app | done | `MainActivity.kt` `conversationMatches`/`findSnippet`/`highlightKeyword`/`ConversationItem` | v0.1.3（未实机） |
| 抽屉底部固定卡（更多功能/云端 API/设置） | app | done | `MainActivity.kt` `DrawerPanel` | v0.1.3 建立；v0.1.4 精简为仅设置入口 |
| 抽屉遮罩点击收回修复 | app | done | `MainActivity.kt` 全屏遮罩 `fillMaxSize().clickable` | v0.1.4（未实机） |
| 知识库改名（原笔记） | ui, vm | done | `HomeScreen.kt`、`NotesScreen.kt`、`EditorScreen.kt`、`MainActivity.kt`、`MiaoViewModel.buildSystemPrompt` | v0.1.4（未实机） |
| 常规页直接操作（内联待办/知识快速记录/点开编辑） | ui, vm | done | `HomeScreen.kt`、`MiaoViewModel.quickAddNote` | v0.1.4（未实机） |
| 用户记忆（按使用习惯生成 + 微调 + 重新生成） | vm, data, ui | done | `MemoryScreen.kt`、`MiaoViewModel.generateMemory/updateUserMemory/regenerateUserMemory`、`MiaoStore.saveUserMemory` | v0.1.4（未实机） |
| 顶栏 AI 状态胶囊（配置入口 / 模型 3 秒 / 余额） | app, vm, ai | done | `MainActivity.kt` `AiStatusPill`、`CloudChatService.fetchBalance`、`MiaoViewModel.refreshBalance` | v0.1.4（未实机） |
| AI 具体参数（温度 / 最大 tokens / 自定义指令） | core/model, ai, ui | done | `Models.kt`、`CloudProtocols.kt`、`SettingsAiScreen.kt` | v0.1.4（未实机） |
| 本轮对话费用红字（点击/新会话消失） | vm, ai, ui | done | `CostEstimator.kt`、`ChatScreen.kt` 费用横幅、`MiaoViewModel.dismissTurnCost` | v0.1.4（未实机） |
| 设置中心入口页 + 6 个独立子页（语义化路由/返回键） | ui, app | done | `ui/settings/*`、`Navigation.kt`、`MainActivity.kt` `settingsChildFor` | v0.1.4（未实机） |
| 去重复功能按钮（顶栏＋/Hero/QuickAction/输入条重复胶囊） | ui, app | done | `MainActivity.kt`、`HomeScreen.kt`、`ChatScreen.kt` | v0.1.4（未实机） |
| 恢复被移除功能（顶栏＋/Hero/快捷入口/输入条菜单与胶囊/抽屉更多功能+云端API/引擎模式） | ui, app | done | `MainActivity.kt`、`HomeScreen.kt`、`ChatScreen.kt`、`SettingsGenerationScreen.kt` | v0.1.5（未实机） |
| AI 设置多供应商列表（图标/名称/协议+模型数/启用状态/箭头） | ui, vm, data | done | `SettingsAiScreen.kt`、`Models.kt` `AiProvider`、`MiaoStore.saveProviders`、`MiaoViewModel.saveProvider/deleteProvider/selectProviderModel/setActiveProvider` | v0.1.5（未实机） |
| 添加/编辑供应商页（DeepSeek 预设、基本信息、请求头、上游格式、选项、面板、模型列表） | ui, data, ai | done | `SettingsProviderEditScreen.kt` | v0.1.5（未实机） |
| 拉取模型底部弹层（搜索/加载/错误/添加/全部添加） | ui, ai | done | `SettingsProviderEditScreen.kt`、`CloudChatService.fetchModels` | v0.1.5（未实机） |
| 协议高级能力（完整 URL / Responses API / 缓存键 / 多 Key 切换 / 自定义头 / 代理） | core/ai | done | `CloudProtocols.kt`、`CloudChatService.kt`、`Models.kt` `AiConfig` | v0.1.5（未实机；无真实 Key 验证） |
| 旧单一 config_json 迁移为默认供应商 | data, vm | done | `MiaoStore.load` 迁移、`MiaoViewModel` 回写 | v0.1.5（未实机） |
| 生成参数独立子页（温度/最大 tokens/自定义指令/引擎模式） | ui, vm | done | `SettingsGenerationScreen.kt`、`MiaoViewModel.setAiParams` | v0.1.5（未实机） |
| 抽屉去云端API + 记忆库胶囊（记忆库/知识库从侧边栏打开） | app, ui | done | `MainActivity.kt` `DrawerPanel`、`MemoryScreen.kt` 标题记忆库 | v0.1.6（未实机） |
| 常规页恢复笔记功能（文案与入口恢复笔记） | ui | done | `HomeScreen.kt`、`EditorScreen.kt` | v0.1.6（未实机） |
| API 配置去除自定义面板 | ui | done | `SettingsProviderEditScreen.kt` | v0.1.6（未实机） |
| 顶栏响应式间距布局（宽屏单行/窄屏两行/按钮 42dp） | app, ui | done | `MainActivity.kt` `AppTopBar`/`ModeSwitch`/`AiStatusPill`、`HomeScreen.kt` 间距 | v0.1.6（未实机） |
| 顶栏云端/本地切换（点击配置/长按切换，持久化引擎模式） | app, vm, data | done | `MainActivity.kt` `CloudLocalSwitch`、`MiaoViewModel.setEngineMode`、`MiaoStore.saveEngineMode` | v0.1.7（未实机；本地为预留） |
| 余额缩小到输入框右上 + 每轮消耗红字 | ui, ai | done | `WhaleBalance.kt`、`ChatScreen.kt` | v0.1.7（未实机） |
| 小鲸娘自绘 + 点击互动 + 定时爬上余额来回走动 | ui | done | `WhaleBalance.kt` `drawWhaleGirl`/帧时钟/互动气泡 | v0.1.7（未实机） |
| 输入框上移（导航栏∪输入法留白 + 14dp） | ui | done | `ChatScreen.kt` `WindowInsets.navigationBars.union(ime)` | v0.1.7（未实机） |
| 抽屉快捷胶囊 知识库/记忆库/待办 顺序 | app | done | `MainActivity.kt` `DrawerPanel` | v0.1.7（未实机） |
| 去除默认供应商白条（统一玻璃底） | ui | done | `SettingsAiScreen.kt` `ProviderCard` | v0.1.7（未实机） |
| 渠道详情页（测试连接/API Key/模型列表/删除确认） | ui, ai | done | `SettingsProviderDetailScreen.kt`、`CloudChatService.fetchModels` | v0.1.7（未实机） |
| 模型编辑页（名称/上下文/最大输出/输入类型/思考档位） | ui, vm, data | done | `SettingsModelEditScreen.kt`、`AiModelConfig`、`MiaoViewModel.saveModelConfig`、`MiaoStore` modelConfigs | v0.1.7（未实机） |
| 供应商编辑页模型行点击编辑 + 使用/当前切换 | ui | done | `SettingsProviderEditScreen.kt` | v0.1.7（未实机） |
| dsh-Go 风格外观主题（浅/深/跟随系统、6 配色+自定义色环、色相条/推荐色、深色全页） | core/ui, ui, data | done | `Theme.kt`、`SettingsAppearanceScreen.kt`、`MiaoStore` theme_mode/custom_theme_color、`ApplySystemBars` | v0.1.7（未实机） |
| 顶栏单胶囊 `● 云端/● 本地`（点击配置/长按切换；AI·N 计数） | app | done | `MainActivity.kt` `CloudLocalSwitch`/`ModeSwitch` | v0.1.8（未实机） |
| 余额气泡放大 + 本轮消耗合并同胶囊（红字两行/点击收起） | ui | done | `WhaleBalance.kt` | v0.1.8（未实机） |
| 大肥鱼桌宠三态素材（趴/定时来回走动/点击开心互动） | ui | done | `WhaleBalance.kt`、`res/drawable-nodpi/pet_whale_{happy,idle,lie}.png` | v0.1.8（未实机） |
| 聊天输入框点击展开动画（单进度 280ms / 圆角宽高底行淡入 / 换行探测） | ui | done | `ChatScreen.kt` `Composer`、`Motion.kt` | v0.1.8（未实机） |
| 自定义背景图（选图/启停/更换/移除；模糊/缩放/取景/提亮压暗/文字清晰；全应用铺底+预览） | core/ui, ui, vm, data | done | `Wallpaper.kt`、`Theme.kt`、`Components.kt`、`SettingsAppearanceScreen.kt`、`WallpaperConfig`、`MiaoStore`/`MiaoViewModel` | v0.1.8（未实机） |
| 抽屉去筛选/时间分组，扁平会话列表（置顶优先） | app | done | `MainActivity.kt` `DrawerPanel` | v0.1.8（未实机） |
| 会话长按选择菜单（置顶/重命名/复制全文/删除确认） | app, vm, data | done | `MainActivity.kt`、`Conversation.pinned`、`MiaoViewModel`、`MiaoStore` | v0.1.8（未实机） |
| 更多功能移入新对话左侧层叠键（底部仅设置） | app | done | `MainActivity.kt` `DrawerPanel` | v0.1.8（未实机） |
| 顶栏引擎胶囊移到右上角并移除新增会话按钮 | app | done | `MainActivity.kt` `AppTopBar` | v0.1.9（未实机） |
| 修复点击聊天输入框无反应（收起态 footer 0 尺寸不遮挡） | ui | done | `ChatScreen.kt` `Composer` | v0.1.9（未实机） |
| 余额气泡宽度随文字自适应、`¥` 符号替代「余额」 | ui | done | `WhaleBalance.kt` | v0.1.9（未实机） |
| Canvas 矢量重绘大肥鱼桌宠（趴/走/说话 + 嘴部气泡小泡泡） | ui | done | `WhaleBalance.kt` `drawBigFishMaid` | v0.1.9（未实机；位图切图已删） |
| 本地模型参数页（模型文件/后端/线程/上下文/输出/温度/Top-P） | ui, vm, data | done | `SettingsLocalModelScreen.kt`、`LocalModelConfig`、`local_model_json` | v0.1.9（未实机；引擎预留） |
| 技能 Skills（4 内置 + 自定义 CRUD/启停/恢复 + 系统提示注入） | ui, vm, data | done | `SettingsSkillsScreen.kt`、`SkillItem`、`skills_json`、`MiaoViewModel.buildSystemPrompt` | v0.1.9（未实机） |
| MCP 服务管理（Streamable HTTP 测试连接/工具缓存/启停） | ui, vm, data, ai | done | `SettingsMcpScreen.kt`、`McpServer`、`McpService.kt`、`mcp_servers_json` | v0.1.9（未实机） |
| 对话内 MCP 工具调用（标记块 → tools/call → 结果卡片 → 自动续写） | ai, vm, ui | done | `MiaoViewModel.sendMessage`、`McpService.callTool`、`ChatScreen.kt` `ToolResultBubble` | v0.1.9（未实机；未用真实服务验证） |
| 设置中心分组重排与冗余说明精简 | ui | done | `SettingsCenterScreen.kt`、`SettingsAppearanceScreen.kt`、`SettingsConversationScreen.kt` | v0.1.9（未实机） |
| 余额气泡右移对齐聊天输入框 | ui | done | `ChatScreen.kt`、`WhaleBalance.kt` | v0.1.10（未实机） |
| 原图透明底大肥鱼桌宠（休息/走动/说话，画风一致） | ui | done | `WhaleBalance.kt`、`pet_whale_{idle,happy}.png` | v0.1.10（未实机） |
| 技能改名插件 + Markdown/ZIP/文件夹导入 | ui, vm, core | done | `SettingsSkillsScreen.kt`、`core/skill/SkillImport.kt`、`MiaoViewModel.importSkills` | v0.1.10（未实机） |
| MCP 全局/项目作用域与工具逐个开关 | ui, vm, data | done | `SettingsMcpScreen.kt`、`SettingsMcpEditScreen.kt`、`McpServer.scope`、`McpToolInfo.enabled`、`toggleMcpTool` | v0.1.10（未实机） |
| 输入框一体化：dsh-Go 模型胶囊 + Aiqyll 圆形按钮 + tray | ui | done | `ChatScreen.kt` `Composer`/`ComposerIconButton`/`ComposerTrayAction` | v0.1.10（未实机） |
| 设置页对话与记忆 / 用量统计 / 数据清理 | ui, vm | done | `SettingsScreen.kt`、`MiaoViewModel.clearAllConversations` | v0.1.2（未实机） |
| 首页 | ui | done | `ui/HomeScreen.kt` | 统计/待办预览/最近笔记 |
| 笔记 CRUD + 搜索/标签/置顶 | ui, data | done | `NotesScreen.kt`、`EditorScreen.kt`、`MiaoStore.kt` | DataStore 持久化 |
| 待办清单 + 进度环 + 筛选 | ui, data | done | `TodosScreen.kt`、`MiaoStore.kt` | — |
| 云端流式对话（OpenAI/Anthropic/Gemini） | core/ai, ui | done | `CloudProtocols.kt`、`CloudChatService.kt`、`ChatScreen.kt` | 未用真实 Key 实测 |
| 模型列表拉取 | core/ai, settings | done | `CloudChatService.fetchModels`、`SettingsScreen.kt` | 三家协议解析 |
| dsh-Go 风格输入条与动效 | ui | done | `ChatScreen.kt` Composer / SendKey / ContextRing | 90/160/240/280ms |
| 思考过程折叠 | ui | done | `ChatScreen.kt` ReasoningBlock | — |
| 停止生成 / 新对话 / 用量环 | ui, vm | done | `ChatScreen.kt`、`MiaoViewModel.kt` | — |
| 笔记记忆开关（最近 5 条摘要进系统提示） | vm | done | `MiaoViewModel.buildSystemPrompt` | — |
| 本地引擎接口预留 | core/ai | done | `core/ai/LocalEngine.kt` | 未接入 MNN |
| 语音输入 / 语音播报 | chat, core, device | done | `ChatScreen.kt`（`startVoiceInput`、`AssistantCard` 语音播报）、`core/device/MiaoVoice.kt`、`core/ai/VoiceTextPreparer.kt` | v0.1.91；系统语音识别写入输入框 + 系统 TTS 朗读正文（跳过代码块/限长）；未真机 |
| 图片/文件附件与多模态 | chat | todo | — | 后续批次 |
| RAG / 文档入库 / 文件索引 | — | todo | — | 后续批次 |
| 局域网传输 / 设备自检 / 模型管理 | — | deferred | — | 旧工程功能，MVP 外 |
| 本地 MNN 推理 | — | deferred | — | 用户选择先云端 + 预留接口 |
| 对话草稿跨 Tab 保留 | chat | todo | — | 当前 remember 会随页面销毁 |

| 笔记与知识库彻底分离（独立存储/路由/编辑/提示注入） | ui, vm, data | done | `Models.kt` `Note`、`MiaoStore.kt` `knowledge_json`、`MiaoViewModel.saveKnowledge/deleteKnowledge/togglePinKnowledge`、`MainActivity.kt` `Screen.Knowledge`、`NotesScreen.kt`/`EditorScreen.kt` `knowledge` | v0.1.11（未实机） |
| 抽屉长按会话多选 + 批量删除 + 文件夹筛选 | app, vm, data | done | `MainActivity.kt` `DrawerPanel`/`ConversationItem`、`MiaoViewModel.deleteConversations/moveConversations` | v0.1.11（未实机） |
| 会话移动文件夹（新建/移入/移出） | app, vm, data | done | `ChatFolder`、`MoveFolderDialog`、`MiaoViewModel.createChatFolder`、`MiaoStore.saveChatFolders` | v0.1.11（未实机） |
| 会话绑定本地目录（SAF tree + 持久授权 + 解除） | app, vm, data | done | `Conversation.boundDir/boundDirName`、`BindDirectoryDialog`、`MiaoViewModel.bindConversationDir` | v0.1.11（未实机） |
| 聊天输入框透明背景 + 去除语音/爱心/笔/模型胶囊 | ui | done | `ChatScreen.kt` `Composer`/`SendKey` | v0.1.11（未实机） |
| 加号与提示词优化移至余额同行 + 加号附件底部弹层（拍照/相册/文件） | ui, vm | done | `ChatScreen.kt` `ComposerTopRow`/`AttachmentBottomSheet`、`MiaoViewModel.optimizePrompt`、`CloudChatService.stream` | v0.1.11（未实机；附件仅写入输入框文本/标记） |
| 150 字及以上显示全屏输入展开按钮 + 全屏输入弹窗 | ui | done | `ChatScreen.kt` `Composer`/`FullScreenInputDialog` | v0.1.11（未实机） |
| 点击云端胶囊选择当前会话模型/思考强度/供应商配置 API | app, ui, vm, data, ai | done | `ui/ConversationModelSheet.kt`、`MainActivity.kt` `CloudLocalSwitch`、`Conversation.providerId/model/reasoningEffort`、`MiaoViewModel.setConversationModel/setConversationReasoningEffort`、`CloudProtocols.kt` | v0.1.11（未实机；无真实 Key 验证） |
| MCP 工具清单迁至编辑页「配置/工具」双标签 + 搜索 + 单独开关 | ui | done | `SettingsMcpScreen.kt` `SettingsMcpEditScreen`/`McpToolsTab` | v0.1.11（未实机） |
| 插件改名「插件/skills」+ 插件/Skills 双切换 + 底部弹层添加 | ui, vm, data | done | `SettingsSkillsScreen.kt`、`SkillItem.kind`、`MiaoStore.kt`、`PluginAddBottomSheet` | v0.1.11（未实机） |
| 导入 skills 合并为一个插件（ZIP/文件夹/多文件） | core, vm | done | `core/skill/SkillImport.kt` `mergePlugins`、`MiaoViewModel.importSkills` | v0.1.11（未实机；无真实文件验证） |

| 输入框布局回正：＋/提示词移回输入框内、玻璃底非透明、背后容器透明改矮 90dp | ui | done | `ChatScreen.kt` `Composer`/`ComposerTopRow`、`WhaleBalance.kt` 常量 | v0.1.12（未实机） |
| 聊天输入框 dsh-Go 单进度开合动效（圆角/宽度/高度/底行排布） | ui | done | `ChatScreen.kt` `Composer` `Layout`、`Motion.kt` `COLLAPSE_MS/Collapse` | v0.1.12（未实机） |
| ≥150 字全屏展开按钮与发送键同尺寸 36dp 且右缘对齐 | ui | done | `ChatScreen.kt` `Composer`/`ComposerRoundButton` | v0.1.12（未实机） |

| 输入框背后透明容器改矮到余额气泡位置，桌宠向上溢出绘制 | ui | done | `ChatScreen.kt` `ComposerTopRow`、`WhaleBalance.kt` `requiredHeight`/`BottomEnd` | v0.1.13（未实机） |

| 修复余额气泡被输入框遮盖（余额行 44dp 自定义 Layout 底边对齐、桌宠溢出） | ui | done | `ChatScreen.kt` `ComposerTopRow`、`WhaleBalance.kt` | v0.1.14（未实机） |
| 输入框 Aiqyll 外观（14dp 圆角/surface98%/1dp 描边/无投影/文本内边距16dp） | ui | done | `ChatScreen.kt` `Composer` | v0.1.14（未实机） |
| 背后容器 Aiqyll 竖向渐变蒙版（上透明→下98%，只到余额位置） | ui | done | `ChatScreen.kt` 底部 Box 渐变 | v0.1.14（未实机） |
| 输入框按钮布局 Aiqyll（左灯泡/＋平铺36dp，右发送圆键+用量弧） | ui | done | `ChatScreen.kt` `ComposerRoundButton`/`SendButton` | v0.1.14（未实机） |

| 输入框改 Aiqyll 视频同款通透悬浮卡片（surface 76%、20dp 圆角、1dp 描边、无投影） | ui | done | `ChatScreen.kt` `Composer` | v0.1.15（未实机） |
| 消息层铺满全屏、输入框悬浮其上可透出背后内容；移除渐变蒙版/多余容器 | ui | done | `ChatScreen.kt` 根布局 | v0.1.15（未实机） |
| 输入框按钮布局对齐视频（右侧 灯泡优化/＋/发送素圆键；全屏键上方对齐） | ui | done | `ChatScreen.kt` `ComposerRoundButton`/`SendButton` | v0.1.15（未实机） |

| 对话气泡统一 14dp 圆角方形 + 去除 AI 方头像 | ui | done | `ChatScreen.kt` `MessageBubble` | v0.1.16（未实机） |
| 图片附件直接显示缩略图（无文字）；文件显示格式徽标+文件名，可移除 | ui | done | `ChatScreen.kt` `PendingAttachment`/`AttachmentChip` | v0.1.16（未实机） |
| 使用统计（原用量统计）：Token/金额/使用时间 + 今天/昨天/本月/上月/全部 + 每日使用时间 | ui, vm, data | done | `SettingsUsageScreen.kt`、`UsageRecord`、`usage_records_json`、`MiaoViewModel.recordUsage` | v0.1.16（未实机） |
| 抽屉移除设置下方声明；AI 设置移除本地模型入口 | ui | done | `MainActivity.kt` `DrawerPanel`、`SettingsAiScreen.kt` | v0.1.16（未实机） |
| 插件/Skills 分类修复（新建→插件，导入合并→Skills，旧数据迁移） | vm, data, core | done | `MiaoViewModel.importSkills`、`SkillImport.kt`、`MiaoStore.kt` `decodeSkills` | v0.1.16（未实机） |

| 内置开发沙盒 Mychangwu：自动创建 /storage/emulated/0/Mychangwu 与 6 类目录，无权限回退+引导授权 | core, app | done | `core/dev/DevWorkspace.kt`、`MiaoApp.kt`、`MainActivity.kt` 首次授权弹窗、`AndroidManifest.xml` | v0.1.17（未实机；Android 11+ 需所有文件访问权限） |
| AI 内置开发工具调用（write_file/read_file/list_files/make_dir/run/preview/delete_file） | vm, core, ai | done | `core/dev/DevSandbox.kt`、`MiaoViewModel.buildSystemPrompt/sendMessage`、`ChatMessage.toolName/toolDetail/toolOutput/files` | v0.1.17（未实机；依赖模型 JSON 转义） |
| 开发沙盒页面：环境状态、分类筛选、产物列表、点击预览（HTML WebView 运行/图片/文本）、删除 | ui | done | `ui/WorkspaceScreen.kt`、`ui/dev/DevPreview.kt`、`Navigation.kt Screen.Workspace`、`HomeScreen`/`DrawerPanel` 入口 | v0.1.17（未实机） |
| 使用统计「每日使用应用时间」：前台计时按天落盘、范围筛选、占比条 | app, ui, data, vm | done | `MainActivity.kt` onResume/onPause+20s ticker `flushAppUsage`、`MiaoViewModel.addAppUsage`、`MiaoStore.kt app_usage_json`、`SettingsUsageScreen.kt` | v0.1.17（未实机） |
| 对话气泡缩小更紧凑（14sp / 13dp 圆角 / 最大宽 78%） | ui | done | `ChatScreen.kt` `MessageBubble`、`BoxWithConstraintsCompat` | v0.1.17（未实机） |
| 消息 dsh-Go 风格：思考摘要行、使用技能行、可展开工具行、交付文件卡片 | ui, vm, data | done | `ChatScreen.kt` `ReasoningRow`/`SkillUsedRow`/`DevToolMessage`/`DeliveredFilesCard`、`MiaoStore.kt` 消息字段、`MiaoViewModel.matchSkill` | v0.1.17（未实机） |
| 顶部容器透明模糊化：页面层 GraphicsLayer + BlurEffect 实时模糊 + 渐隐磨砂薄纱 + 胶囊半透明 | ui | done | `MainActivity.kt` `TopBarFrostedBackdrop`、MiaoRoot 重构、`HomeScreen`/`ChatScreen` 顶部留白 | v0.1.17（未实机；API 31+ 真实模糊，低版本半透明薄纱） |

| 手机控制：无障碍/Shizuku/Root 权限与 AI 手机工具（读取手机文件/打开应用/全局动作/Shell） | core, vm, ai, ui | done | `core/device/PhoneControl.kt`、`MiaoAccessibilityService.kt`、`SettingsPhoneControlScreen.kt`、`MiaoViewModel.executeDevCall` 系统提示 | v0.1.18（未实机；Shizuku 仅检测+降级 shell） |
| 内置浏览器（WebView 页面 + AI browse/phone_open_url 打开或读取正文，自动跳转） | ui, core, vm, app | done | `core/dev/WebBrowser.kt`、`ui/BrowserScreen.kt`、`MiaoViewModel.executeDevCall/pendingBrowserUrl`、`MainActivity` LaunchedEffect | v0.1.18（未实机） |
| 容器终端（Alpine Linux PRoot 单一执行环境） | ui, core | done | `ui/TerminalScreen.kt`、`core/dev/LinuxEnv.kt` | v0.1.18 建立；v0.1.84 重写为仅 Alpine 容器（旧内置伪 shell/Root 终端已清理；未实机） |
| 后台运行保活服务 | core, app | done | `core/device/MiaoBackgroundServices.kt` `MiaoKeepAliveService`、`AllFeaturesScreen` 开关、Manifest 服务 | v0.1.18（未实机）；v0.1.19 起旧简化悬浮球/防烧屏已移除，改由 Aiqyll 移植实现 |
| 完成通知与通知设置页（允许通知/一轮完成/出错或被停下/等你确认/向你提问/实时活动） | ui, vm, core | done | `SettingsNotificationsScreen.kt`、`MiaoNotificationCenter`、`MiaoViewModel.maybeNotifyTask`、`FeatureSettings` | v0.1.18（未实机） |
| 执行时系统实时活动（灵动岛消息显示，v0.1.20 替代应用内黑色胶囊） | core, vm, app | done | `core/device/MiaoLiveActivity.kt`、`MiaoViewModel.kt`、`MiaoNotificationCenter`、`AndroidManifest.xml`、`MainActivity.kt`（`DynamicIsland` 已移除） | v0.1.20（未实机；API 36+ Live Update + 低版本常驻进度通知） |
| 拉取模型后自动移除无效模型（可开关） | ui, vm, ai | done | `SettingsProviderEditScreen.kt`、`SettingsProviderDetailScreen.kt`、`MiaoViewModel.pruneProviderModels`、`FeatureSettings.autoPruneModels` | v0.1.18（未实机） |
| 子代理：4 预设角色 + subagent 工具独立调用云端模型 + 记录与页面 | vm, core, ui | done | `core/dev/SubAgents.kt`、`MiaoViewModel.runSubAgentTask`、`SubAgentScreen.kt`、`SubAgentRun`/`subagent_runs_json`、`BackgroundTasksScreen.kt` | v0.1.18（未实机） |
| 引用文件和对话（输入框 @ / @ 按钮选择 Mychangwu 文件与历史对话，发送拼接上下文） | ui, vm | done | `ChatScreen.kt` `ChatReference`/`ReferencePickerSheet`/`ReferenceChip`/`sendCurrent` | v0.1.18（未实机） |
| 酒馆：角色卡（人设/开场白/场景）管理与角色扮演对话 | ui, vm, data, ai | done | `Models.kt` `TavernCard`/`Conversation.tavernCardId`、`MiaoStore` tavern_cards_json、`MiaoViewModel` 酒馆方法、`TavernScreen.kt`、`buildSystemPrompt` | v0.1.18（未实机） |
| 全部功能网格页（参考 dsh-Go：当前对话/扩展/自动化与开关） | ui, app | done | `AllFeaturesScreen.kt`、`Navigation.kt Screen.AllFeatures`、抽屉/首页入口 | v0.1.18（未实机） |
| 设置搜索框 + 新入口（手机控制/通知/全部功能/存储分析/版本 0.1.18） | ui | done | `SettingsCenterScreen.kt` | v0.1.18（未实机） |
| 数据管理改为「细粒度存储空间分析与清理」（8 类占用占比条 + 单项清理确认） | ui | done | `SettingsDataScreen.kt`、`MiaoViewModel.clearSubAgentRuns` | v0.1.18（未实机） |
| 思考过程翻译（展开思考后点翻译，云端翻译结果展示） | ui, vm | done | `ChatScreen.kt` `ReasoningStrip`（v0.1.20 起并入 `AssistantCard`）、`MiaoViewModel.translateText`、`FeatureSettings.thinkingTranslate` | v0.1.18（未实机） |
| 防烧屏（Aiqyll 完整移植）：4 档模式 + 线宽/间隔/速度 + 预览 + 任务运行时黑屏页 | core, app, ui | done | `core/device/antburnin/{AntiBurnInService,AntiBurnInBlackActivity,AntiBurnInSettingsRepository,AntiBurnInBlackState,TaskRuntimeState}.kt`、`ui/settings/AntiBurnInSection.kt`、`SettingsAntiBurnScreen.kt`、`MiaoServices.kt` | v0.1.19（未实机；需悬浮窗权限；dataSync FGS） |
| 悬浮窗助手 / 悬浮球（Aiqyll 完整移植）：小鲸鱼球 + 任务状态气泡 + 双窗口服务 | core, ui, app | done | `core/device/overlay/{AgentOverlayService,OverlayBubble,OverlayFeed,OverlayWindowGeometry,OverlaySettingsRepository,OverlayController,OverlayAgentModels,OverlayMiaoTheme}.kt`、`assets/overlay/whale_girl.webp` | v0.1.19（未实机；拖动无吸附、底部锚点、贴合角、淡入淡出） |
| 悬浮窗助手设置页：总开关 / 显示内容 7 项 / 形象 / 自动收起 / 气泡·球大小 / 透明度 | ui, core | done | `ui/settings/OverlaySettingsSection.kt`、`OverlaySettingsViewModel.kt`、`OverlayWidgets.kt`、`SettingsOverlayScreen.kt` | v0.1.19（未实机；需悬浮窗权限并返回自动补启） |
| 任务状态上报与入口：OverlayFeed（开始/思考/回复/工具阶段/token/余额/结束/取消）、TaskRuntimeState、打开会话 extra、设置/全部功能/后台任务入口 | vm, app, ui | done | `MiaoViewModel.kt`、`MainActivity.kt`（`MiaoOverlayNav`/`consumeOverlayIntent`/`applyAntiBurnMode`）、`SettingsCenterScreen.kt`、`AllFeaturesScreen.kt`、`BackgroundTasksScreen.kt`、`Navigation.kt` | v0.1.19（未实机；旧 `MiaoFloatingBallService`/`BurnInProtectionOverlay` 已清理） |
| 聊天输入框改矮 + 余额单行紧凑胶囊（46dp，桌宠不遮挡消息） + 助手思考/回复一体化卡片 | ui | done | `ChatScreen.kt`（`Composer`/`AssistantCard`/`ReasoningStrip`）、`WhaleBalance.kt` | v0.1.20（未实机） |
| 设置搜索框文案精简 | ui | done | `SettingsCenterScreen.kt` | v0.1.20 |
| 系统实时活动（灵动岛消息显示，参考 dsh-Go 设计独立实现） | core, vm, app | done | `core/device/MiaoLiveActivity.kt`、`MiaoViewModel.kt`、`MiaoNotificationCenter`、`AndroidManifest.xml`、`MainActivity.kt` | v0.1.20（未实机；`POST_PROMOTED_NOTIFICATIONS`；点击跳会话） |
| 悬浮球优化：任务开始自动展开气泡 / 结束 2.6s 后自动收起 / 120ms 流式合流 / 优化提示词上报 | core, vm | done | `core/device/overlay/AgentOverlayService.kt`、`MiaoViewModel.kt` | v0.1.20（未实机） |

## 完成度

| 余额恢复旧排列 + 思考链默认收起 + 交付文件移到 AI 回复下方 | ui, vm | done | `ui/WhaleBalance.kt`（恢复旧版）、`ui/ChatScreen.kt`（`ComposerTopRow`/`AssistantCard`/`ReasoningStrip`/`attachDeliveredFilesToReply`）、`MiaoViewModel.kt` | v0.1.21（未实机） |
| 全部功能搜索框 + 去除重叠入口 + 集中悬浮球/防烧屏/后台运行 | ui | done | `ui/AllFeaturesScreen.kt` | v0.1.21（未实机） |
| 使用手册（离线 13 篇 + 分组目录 + 搜索 + 轻量 Markdown） | ui | done | `ui/manual/ManualCatalog.kt`、`ManualScreen.kt`、`assets/docs/guide/*.md`、`Screen.Manual`、`MainActivity.kt` | v0.1.21（参考 Aiqyll 结构，自有实现与文案） |
| 内置环境四套（android/quick/reverse/compile）+ AI 统一工具目录与记录 | core, ui, vm | done | `core/dev/DevEnvironment.kt`、`core/dev/DevSandbox.kt`（env_list/env_install/env_call/env_remove）、`ui/settings/SettingsEnvScreen.kt`、`Screen.SettingsEnv`、`MiaoViewModel.kt` | v0.1.21（未实机；统一目录 `Mychangwu/环境/`，manifest.json + 工具清单.md；已存在不重复下载） |
| 空间管理自定义删除环境/工具 | ui | done | `ui/settings/SettingsDataScreen.kt` | v0.1.21（未实机；逐项确认删除并更新清单） |
| 导出开发项目源码 zip | core, vm, ui | done | `core/dev/DevWorkspace.kt` `exportSourceZip`、`MiaoViewModel.kt` `exportProjectSource`、`ui/WorkspaceScreen.kt`、`ui/AllFeaturesScreen.kt` | v0.1.21（未实机；输出 `Mychangwu/导出/项目源码_*.zip`） |
| 顶部栏一体化颜色渐隐到透明模糊背景 | ui | done | `MainActivity.kt` `TopBarFrostedBackdrop`/`ModeSwitch`/`CloudLocalSwitch` | v0.1.22（未实机） |
| 桌宠缩小长待余额左侧并沿输入框上沿全宽走动、余额缩小 | ui | done | `ui/WhaleBalance.kt`、`ui/ChatScreen.kt` `ComposerTopRow` | v0.1.22（未实机） |
| 输入框左下角项目功能（开发主项目绑定 → 自动归入侧边栏会话文件夹） | core, vm, ui | done | `core/dev/DevWorkspace.kt`（`DevProject/listProjects/createProject`）、`MiaoViewModel.kt`（`bindConversationProject/unbindConversationProject`/系统提示）、`ui/ChatScreen.kt`（`ComposerProjectChip`/`ProjectPickerSheet`） | v0.1.22（未实机；新会话选同目录自动归同一文件夹） |
| 项目源码自定义选择导出 | core, vm, ui | done | `DevWorkspace.exportSourceZip(root, project)`、`MiaoViewModel.exportProjectSource(project)`、`ui/ExportSourceDialog.kt`、`AllFeaturesScreen.kt`、`WorkspaceScreen.kt` | v0.1.22（未实机；按项目/全部导出到 Mychangwu/导出） |
| 真实内置环境（Alpine Linux PRoot）与四套环境真实安装 | core, ui, app | done | `core/dev/LinuxEnv.kt`、`core/dev/DevEnvironment.kt`、`DevSandbox.kt`、`SettingsEnvScreen.kt`、`TerminalScreen.kt`、`jniLibs/*`、`assets/container/*`、`app/build.gradle.kts` | v0.1.22（未实机；内置 arm64/x86_64 PRoot 与 rootfs，apk 真实安装） |
| Skills 主动引用（输入框技能按钮 + 选择层 + 强制技能） | vm, ui | done | `MiaoViewModel.sendMessage(raw, forcedSkillName)`/`buildSystemPrompt`、`ui/ChatScreen.kt` `SkillPickerSheet`/`SkillRefChip` | v0.1.22（未实机；发送后清除引用） |
| 设置精简（移除防烧屏/悬浮球/内置环境/对话与记忆入口）+ 存储空间改名 + 全部功能常用排前 | ui | done | `ui/settings/SettingsCenterScreen.kt`、`SettingsDataScreen.kt`、`ui/AllFeaturesScreen.kt` | v0.1.22（未实机） |
| 修复 AI 开发对话截断/产物不显示（流式隐藏调用块、多调用、宽松解析、自动续写、交付文件汇总） | core, vm | done | `core/dev/DevSandbox.kt`、`MiaoViewModel.kt`、`Models.kt`、`MiaoStore.kt` | v0.1.23（未实机） |
| 视频风格 AI 输出（紧凑步骤行/字号/代码块/流式状态条） | ui | done | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt` | v0.1.23（未实机） |
| 右侧「开发工作台」信息 Tab + 开发直显 Tab（移植优化 Aiqyll 开发直显） | ui, app, vm | done | `ui/workbench/WorkbenchPanel.kt`、`MainActivity.kt`、`assets/docs/guide/workbench.md` | v0.1.23（未实机；WebView/点选/涂画/自动刷新） |
| 状态栏与顶部导航统一背景 | ui, app | done | `MainActivity.kt` `TopBarFrostedBackdrop`/`AppTopBar`/MiaoRoot | v0.1.23（未实机） |
| 输入内容时不透明 + 底部弹层出现前收键盘 | ui | done | `ui/ChatScreen.kt` `Composer`/`hideImeForSheet` | v0.1.23（未实机） |
| 全部功能改名更多功能、去除设置重复项与对话详情 | ui | done | `ui/AllFeaturesScreen.kt`、`MainActivity.kt`、`SettingsCenterScreen.kt`、手册资源 | v0.1.23（未实机） |
| 修复 AI 流式输出抽搐（贴底锚点/暂停跟随/增量无动画滚动/移除 animateItem/箭头固定） | ui | done | `ui/ChatScreen.kt`、`ui/AssistantMarkdown.kt` | v0.1.24（未实机） |
| AI 输出正文字号对齐 dsh-Go（16sp/26.4sp，标题 20/18/16.5sp，代码 14sp/21.7sp） | ui | done | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt` | v0.1.24（仅参考 dsh-Go 字号比例，自有实现） |
| 修复思考流式抽搐（固定三行实时窗口 + 首行摘要 + 去占位行） | ui | done | `ui/ChatScreen.kt`（`ReasoningStrip` active、`ReasoningTickerWindow`、`reasoningTickerTail`、`AssistantCard`） | v0.1.25（参考 dsh-Go ThinkingTicker 思路，未实机） |
| 贴底跟随逐帧校准（拖拽暂停/回底恢复） | ui | done | `ui/ChatScreen.kt`（`followBottom`、`streamTick`、帧循环） | v0.1.25（参考 Aiqyll AIChatPanel 算法，未实机） |
| AI 输出左右铺满（用户气泡 82% 靠右） | ui | done | `ui/ChatScreen.kt`（`BoxWithConstraintsCompat`、`MessageBubble`） | v0.1.25（未实机） |
| 修复开发直显不显示（虚拟 https 本地资源源 WebView + 扫描/加载/错误重试态） | ui, core | done | `ui/workbench/WorkbenchPanel.kt`（`WorkbenchLiveTab`、`MiaoLocalWebPreview`、`localAssetResponse`）、`AndroidManifest.xml` | v0.1.25（参考 Aiqyll LiveDevWebView 思路，未实机） |
| 修复顶部毛玻璃错位重影（录制层与根坐标对齐） | ui | done | `MainActivity.kt`（`AnimatedContent` 承担 `statusBarsPadding`） | v0.1.26（未实机） |
| 修复内置环境未完成即显示已安装（rootfs 工具校验 + 二次校验 + 过滤失效记录） | core, ui | done | `LinuxEnv.kt`、`DevEnvironment.kt`、`SettingsEnvScreen.kt` | v0.1.26（未实机） |
| 绑定目录/项目自动创建同名文件夹并收纳会话；同名标签去重；侧栏会话项缩小 | vm, ui | done | `MiaoViewModel.kt`、`MainActivity.kt` `ConversationItem` | v0.1.26（未实机） |
| 直显点选防弹键盘 + 多选逐项要求「完成（N）」回主对话并显示在对话框 | ui | done | `WorkbenchPanel.kt`（`PICKER_INSTALL_JS`、`PickedDraft`、`MiaoLocalWebPreview`、`WorkbenchLiveTab`） | v0.1.26（未实机） |
| 开发主项目输入框随键盘上移 + 技能弹层 `imePadding` | ui | done | `ChatScreen.kt` `ProjectPickerSheet`/`SkillPickerSheet` | v0.1.26（未实机） |
| 引用 Skills 搜索 + 置顶（持久化） | core, vm, ui | done | `MiaoStore.kt`、`MiaoViewModel.kt`、`ChatScreen.kt` `SkillPickerSheet` | v0.1.26（未实机） |
| AI 输出取消边框（无框铺排） | ui | done | `ChatScreen.kt` `AssistantCard` | v0.1.26（未实机） |
| AI 输出区字体调小与紧凑排版（正文 14sp/21sp，标题 17/15.5/14.5sp，代码 12.25sp，块间距 4dp） | ui | done | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt`（`AssistantCard`/`ReasoningStrip`/工具行） | v0.1.29（未实机） |
| 长代码块默认折叠 8 行可展开/收起 | ui | done | `ui/AssistantMarkdown.kt`（`CODE_COLLAPSE_LINES`/`CODE_PREVIEW_LINES`） | v0.1.29（未实机） |
| 精简回复提示词（结论优先/不冗长/开发任务 1–3 行交付说明） | vm | done | `MiaoViewModel.kt` `buildSystemPrompt` | v0.1.29（未实机） |
| 回复内 HTML/SVG 代码块自动落盘为可预览产物并替换为一行提示 | core, vm | done | `core/dev/ReplyArtifacts.kt`、`MiaoViewModel.kt` `autoDeliverReplyArtifacts` | v0.1.29（未实机） |
| 交付产物卡参考 dsh-Go（超 4 个折叠/类型徽标/路径·大小） | ui | done | `ui/ChatScreen.kt` `DeliveredFilesCard` | v0.1.29（未实机） |
| DSML 工具调用解析执行（DeepSeek 原生 invoke/parameter 标签）与流式/完成态隐藏 | core, vm | done | `core/dev/DevSandbox.kt`（`parseDsmlCalls`/`stripCalls`/`stripStreamingCalls`/`hasUnfinishedCall`）、`MiaoViewModel.kt` | v0.1.30（未实机） |
| 长代码块默认完全隐藏（语言 · N 行 · 查看代码） | ui | done | `ui/AssistantMarkdown.kt` | v0.1.30（未实机） |
| 思考链显示参考 dsh-Go/Aiqyll（进行中自动展开三行实时窗口/结束自动收起首行摘要/次级 Markdown 全文） | ui | done | `ui/ChatScreen.kt` `ReasoningStrip`/`reasoningPreviewLine`/`ReasoningTickerWindow` | v0.1.30（未实机） |
| 交付回复分点摘要提示与 DSML 兼容说明 | vm | done | `MiaoViewModel.kt` `buildSystemPrompt` | v0.1.30（未实机） |
| 开发直显点选选择框持久显示（不再 650ms 消失，刷新后恢复高亮，退出还原） | ui | done | `ui/workbench/WorkbenchPanel.kt`（`__muyunPickMarks`/`__muyunSyncPicks`/`syncPicksJs`、`MiaoLocalWebPreview`） | v0.1.31（未实机） |
| 点选单选 / 多选切换（单选替换/保留同元素要求，多选累计去重） | ui | done | `ui/workbench/WorkbenchPanel.kt`（`pickMulti`、点选桥接逻辑） | v0.1.31（未实机） |
| 涂画四色 / 笔宽循环 / 撤销 / 清空（移植 Aiqyll LiveDevBrush）+ 涂画可仅标注发送 | ui | done | `ui/workbench/WorkbenchBrush.kt`、`ui/workbench/WorkbenchPanel.kt`、`FUSION/PROVENANCE.md` | v0.1.31（未实机） |
| 修复附件附件被静默丢弃：文本文件随消息附带内容、图片占位说明、仅附件可发、气泡隐藏附件正文 | ui, vm | done | `ui/ChatScreen.kt`（`fileLauncher`、`sendCurrent`、`MessageBubble`）、`readTextFile` | v0.1.31（未实机） |
| 聊天输入草稿跨 Tab/页面保留 | ui, vm | done | `MiaoViewModel.kt` `chatDraft`、`ChatScreen.kt` | v0.1.31（未实机；不持久化重启后清空） |
| 任务进行中插话（保留已完成上下文继续执行，生成中可输入并插话发送/独立停止键） | vm, ui | done | `MiaoViewModel.kt` `sendMessage(steer)`、`finishAssistant(interrupted)`、`ChatScreen.kt` `SendButton`/`sendCurrent` | v0.1.32（未实机） |
| AI 消息长按菜单：复制 / 引用 / 再次回答 / 补充内容 | ui, vm | done | `ChatScreen.kt` `MessageBubble`/`MessageActionMenu`/`QuotedChip`、`MiaoViewModel.kt` sendMessage | v0.1.32（未实机） |
| 开发任务自动生成项目文件夹并绑定会话（首次写入兜底），产物落项目目录 | vm, core | done | `MiaoViewModel.kt` `deriveProjectName`/`ensureDevProject`/`projectOf`、`DevWorkspace.resolveTarget`、`DevSandbox.pathWithProject` | v0.1.32（未实机） |
| @ 引用开发项目继续开发（选中即绑定） | ui, vm | done | `ChatScreen.kt` `SkillPickerSheet` 项目区、`bindConversationProject` | v0.1.32（未实机） |
| 会话收纳文件夹（自定义/默认标题、默认收起展开、绑定项目、改名/删除） | ui, vm, data | done | `MainActivity.kt` `DrawerPanel`/`FolderEditorDialog`、`MiaoViewModel.kt` 文件夹 API、`Models.kt` `ChatFolder.boundProject`、`MiaoStore.kt` | v0.1.32（未实机） |
| 统一开发数据位置 MuyunData（环境迁出/自动迁移/数据清单/data_list/设置添加删除） | core, ui, vm | done | `core/dev/DataWorkspace.kt`、`DevEnvironment.kt`、`DevSandbox.kt`、`SettingsDataScreen.kt`、`MainActivity.kt` MiaoApp | v0.1.32（未实机） |
| 内置 LOCAmcp 服务（逆向分析/文件/系统控制/屏幕输入/网络与部署 215+ 工具，本机127.0.0.1+Token+MuyunData工作目录） | core, data | done | `core/dev/LocAmcpServer.kt`、`LocAmcpCatalog.kt`、`jniLibs/{arm64-v8a,x86_64}/liblocamcp.so`、`assets/licenses/LOCAmcp-LICENSE.txt` | v0.1.33（未实机；x86_64 为非 PIE 静态二进制，主要支持 arm64） |
| LOCAmcp MCP 接入与分类开关/原生适配（web_preview→内置浏览器，app_list/app_launch→原生） | vm, ai, ui | done | `MiaoViewModel.kt`（`ensureLocAmcpEntry`/`startLocAmcp`/`setLocAmcpCategoryEnabled`/`adaptedLocAmcpCall`）、`McpServer.builtin`、`MiaoStore.kt` | v0.1.33（未实机） |
| 逆向与系统控制设置页 + 入口 + 手册 | ui, app | done | `ui/settings/SettingsLocAmcpScreen.kt`、`Navigation.kt`、`MainActivity.kt`、`SettingsCenterScreen.kt`、`AllFeaturesScreen.kt`、`assets/docs/guide/locamcp.md`、`ManualCatalog.kt` | v0.1.33（未实机） |
| 长按消息操作弹层改版（参考 dsh-Go/Aiqyll：预览+图标行+副标题+底部面板+顶栏联动变暗） | ui | done | `ui/ChatScreen.kt` `MessageActionOverlay`/`messageMenuPreview`/`messageActionHint` | v0.1.33（未实机） |
| 任务中发送新内容双策略：立即读（插话）/ 排队完成（结束后自动继续） | vm, ui | done | `MiaoViewModel.kt` `sendMessage(queue)`/`queuedSends`/`pendingQueueCount`、`ChatScreen.kt` `queueSendMode`/`SendModeChip`/`StreamingStatusPill` | v0.1.33（未实机） |
| 抽屉会话文件夹显示尺寸缩小（图标 13dp / 标题 11.5sp / 副标题 9sp / 编辑 24dp） | ui | done | `MainActivity.kt` 会话文件夹 Row | v0.1.34（未实机） |
| 界面移除内部组件名称（仅文案与手册，功能不变） | ui, docs | done | `SettingsLocAmcpScreen.kt`、`SettingsCenterScreen.kt`、`AllFeaturesScreen.kt`、`SettingsMcpScreen.kt`、`SettingsAboutScreen.kt`、`ManualCatalog.kt`、`assets/docs/guide/reverse-control.md` | v0.1.34（未实机） |
| 内置逆向与系统能力免启动直接调用（自动就绪、工具行「内置工具」、独立提示词） | vm, core | done | `MiaoViewModel.kt`（`ensureLocAmcpReady`/`startLocAmcp`/内置提示词/工具标签）、`LocAmcpServer.kt` | v0.1.34（未实机） |
| 各能力分组所需权限说明 + 开启校验 + 运行时校验 + 权限不足提示 | core, vm, ui | done | `core/dev/BuiltinPermissions.kt`、`MiaoViewModel.kt`（`setLocAmcpCategoryEnabled`/`syncBuiltinPermissions`/工具校验）、`SettingsLocAmcpScreen.kt` | v0.1.34（未实机） |
| 设备控制与权限：合并手机控制+逆向与系统控制，新增「缺少权限检测」（缺失权限→不可调用功能）、新图标 Shield、新命名 | ui, app | done | `SettingsPhoneControlScreen.kt`、`MiaoIcons.kt`、`SettingsCenterScreen.kt`、`AllFeaturesScreen.kt`、`MainActivity.kt` | v0.1.35（未实机） |
| 聊天输入框 Skills 按钮图标改为「@」 | ui | done | `ChatScreen.kt`（`ComposerGlyphButton`） | v0.1.35（未实机） |
| 工作台删除 Agent 预设；模型/深度思考/真实权限打通；底部对话改为使用手册 | ui, vm | done | `WorkbenchPanel.kt`、`MainActivity.kt` | v0.1.35（未实机） |
| 使用手册圈形功能页跳转 + 相关章节（参考 Aiqyll 跳转） | ui, docs | done | `ManualScreen.kt`、`ManualCatalog.kt`、`assets/docs/guide/*.md` | v0.1.35（未实机） |
| 聊天输入框加号「安装包」：列出已安装应用、流式提取到 Mychangwu/应用、引用+预填逆向请求 | ui | done | `ChatScreen.kt`（`ApkPickerSheet`/`loadInstalledApks`、`AttachmentBottomSheet` 标题「安装包」） | v0.1.36 建立；v0.1.91 由「提取APK安装包」更名为「安装包」并同步提示语/手册（未实机） |
| 插件/skills 长按多选卸载（全选/批量删除/确认） | ui, vm | done | `SettingsSkillsScreen.kt`、`MiaoViewModel.deleteSkills` | v0.1.36（未实机） |
| 技能详情正文折叠展开 + 返回保留原分类 | ui, vm | done | `SettingsSkillsScreen.kt`（`contentExpanded`）、`MiaoViewModel.skillsTab` | v0.1.36（未实机） |
| 长 AI 回复折叠/点击内容收起 + 思考链展开点击内容收起 | ui | done | `ChatScreen.kt`（`AssistantCard`/`ReasoningStrip`/`collapsedMarkdownPreview`） | v0.1.36（未实机） |
| 直显点选/涂画可滑动查看、双指滚动、全屏查看 | ui | done | `WorkbenchPanel.kt`（JS/全屏）、`WorkbenchBrush.kt`（`onScrollBy`/`cancelLive`） | v0.1.36（未实机） |
| 点选控件/涂画以 AI 可识别格式直接显示在输入框 | ui | done | `WorkbenchPanel.kt`（`【AI 可识别控件】`/`【AI 可识别涂画标注】`） | v0.1.36（未实机） |
| HTML UI 转 Python(PyQt5)/C(GTK3) 代码（结构/样式/动效映射） | core, ui | done | `core/dev/HtmlUiConverter.kt`、`WorkbenchPanel.kt` | v0.1.36（未实机） |
| 设备控制与权限页布局重构（顶部总开关/模式融合授权/缺权检测/分组合并）+ 权限满足自动开启 | ui, vm | done | `SettingsPhoneControlScreen.kt`、`MiaoViewModel.syncBuiltinPermissions` | v0.1.36（未实机） |
| 余额气泡点击立即刷新余额 + Q 弹回弹动效 | ui | done | `WhaleBalance.kt`、`ChatScreen.kt` | v0.1.37（未实机） |
| 提示词优化后按钮变「撤回原内容」，输入新内容恢复优化 | ui | done | `ChatScreen.kt`（`promptCanRevert`/`revertPrompt`/`FullScreenInputDialog`） | v0.1.37（未实机） |
| 对话开始后隐藏绑定文件夹按钮；发送键固定尺寸防挤压 | ui | done | `ChatScreen.kt`（`Composer(showProject)`、`requiredSize(36.dp)`） | v0.1.37（未实机） |
| 修复 AI 思考完成未返回正文（finish_reason 解析 + 空正文多次翻倍上限补全） | ai, vm | done | `CloudProtocols.kt`、`MiaoViewModel.kt` | v0.1.37（未实机） |
| 思考空正文补全 3 次+末次停思考、正文截断续写、流尾保留 usage、工具/MCP 上限明确提示、`reasoning_details` 解析 | ai, vm | done | `CloudProtocols.kt`、`CloudChatService.kt`、`MiaoViewModel.kt` | v0.1.38（未实机） |
| 本轮费用按轮即时结算 + 取消/插话估算与带入 + 0 价兜底（不再显示本轮无消耗） | ai, vm | done | `MiaoViewModel.kt`、`CostEstimator.kt` | v0.1.38（未实机） |
| 背景图与主题色一体化：单卡 + 「使用背景图提取主题色」持久化开关 | ui, vm | done | `SettingsAppearanceScreen.kt`、`WallpaperConfig.extractTheme`、`MiaoStore.kt`、`MiaoViewModel.kt` | v0.1.38（未实机） |
| 发送/插话按钮跟随主题主色，停止按钮固定红色 | ui | done | `ChatScreen.kt`（`SendButton`） | v0.1.38（未实机） |
| 模型上限自动识别（模型名 + /models 元数据）并按上限给出可选预设 | ai, ui | done | `core/ai/ModelCatalog.kt`、`CloudChatService.kt`、`SettingsModelEditScreen.kt` | v0.1.38（未实机） |
| 初次配置供应商即可内联配置模型参数/默认思考强度，请求实际使用模型输出上限与上下文裁剪 | ui, ai, vm | done | `SettingsProviderEditScreen.kt`、`SettingsModelEditScreen.kt`（`ModelConfigSheet`/`ModelParamsForm`）、`MiaoUiState.config`、`CloudProtocols.kt` | v0.1.38（未实机） |
| 去除自动续写/空正文补全：模型输出原样展示（删除全部继续输出提示与重试；保留工具执行循环） | ai, vm | done | `MiaoViewModel.kt`、`ChatScreen.kt`（移除 `continue` 标签） | v0.1.39（未实机） |
| 仅思考无正文时只展示思考行、不伪造「已思考完成未返回正文」；完全空回复提示「模型没有返回内容」 | ui, vm | done | `MiaoViewModel.kt`（`finishAssistant`/`stopGeneration`） | v0.1.39（未实机） |
| OpenAI 兼容请求口径对齐 Aiqyll：o 系/gpt-5 用 developer 角色与 max_completion_tokens、固定温度模型不传 temperature | ai | done | `core/ai/CloudProtocols.kt` | v0.1.39（未实机） |
| 一次性开发完：单次任务开发工具调用上限 12→72、单回复多调用全部执行、系统提示要求写完整个项目 | ai, vm | done | `MiaoViewModel.kt`（`DEV_MAX_CALLS=72`、移除 `take(4)`、prompt） | v0.1.40（未实机） |
| 项目名不再误取「应用」等宽泛词（改取英文项目标识如 GHInstaller）+ 项目名始终以绑定项目为准 | vm | done | `MiaoViewModel.kt`（`deriveProjectName`/`GENERIC_PROJECT_NAMES`/`executeDevCall`） | v0.1.40（未实机） |
| 项目路径规范化：写读运行删除统一 `<分类>/<项目名>/<相对路径>`，修复写完读取「文件不存在」与文件分散 | core, vm | done | `DevWorkspace.kt`（`resolveTarget`/`sanitizeSegment`）、`DevSandbox.kt`（`resolveExisting`） | v0.1.40（未实机） |
| 修复汇报式假性停止：开发任务只输出进度汇报/仅思考或空正文且未调用工具时自动催促继续（最多 2 次），提示词禁止只说不做 + `- [ ]` 任务清单 | ai, vm, ui | done | `MiaoViewModel.kt`（`isFalseStopText`/`isDevAgentContext`/`MAX_FALSE_STOP_NUDGES`、nudge tool、prompt）、`ChatScreen.kt`（自动续跑标签） | v0.1.41（未实机） |
| 占位/未知工具调用容错：`dev_call_placeholder` 等返回可用工具清单与正确格式示例要求重试，提示词禁止占位工具名 | dev, ai | done | `core/dev/DevSandbox.kt`、`MiaoViewModel.kt` prompt | v0.1.41（未实机） |
| 补全内置开发环境：compile 加 Kotlin 2.0.21（kotlinc）；android 加 Gradle 8.11.1 + platforms 35/34 + build-tools 34.0.0，安装超时 30 分钟 | core, docs | done | `core/dev/DevEnvironment.kt`、`core/dev/LinuxEnv.kt`、`guide/builtin-env.md` | v0.1.41（未实机） |
| 思考链滚动平滑：实时窗口 50ms 节流 + 640 字尾窗 + 180ms 线性上滑、移除每 token 滚动协程、脉冲透明度绘制阶段读取 | ui | done | `ui/ChatScreen.kt`（`ReasoningTickerWindow`/`ReasoningStrip`/贴底跟随） | v0.1.41（未实机） |
| 协议纠偏：占位工具名自动纠正/白名单模板、禁止计划句停止、未闭合调用强制续跑 | dev, vm | done | `core/dev/DevSandbox.kt`、`MiaoViewModel.kt` | v0.1.43（未实机） |
| 大文件分片与防截断：append_file 追加、read_file offset/limit、写入内容完整性校验 | dev, ui | done | `DevWorkspace.kt`、`DevSandbox.kt`、`ChatScreen.kt` | v0.1.43（未实机） |
| 模型最大输出识别修复：deepseek-flash 384K/1M、/models 元数据深度与 K/M 解析、输出预设 262K/384K | ai, ui | done | `ModelCatalog.kt`、`CloudChatService.kt`、`SettingsModelEditScreen.kt` | v0.1.44（未实机） |
| 工具占位名/嵌套参数/字段别名纠偏（删除旧重复解析器） | dev, ui | done | `DevSandbox.kt`、`ChatScreen.kt` | v0.1.44（未实机） |
| 去除自动续跑 + 参考 Aiqyll/dsh-Go 的流式完整性/未输出修复 | ai, vm, ui | done | `MiaoViewModel.kt`、`CloudChatService.kt`、`CloudProtocols.kt`、`ChatScreen.kt` | v0.1.44（未实机） |
| 内置 Android 构建环境完善（JDK/SDK 36·35·34/build-tools/Gradle/超时/尾部输出/ARM） | dev, vm | done | `DevEnvironment.kt`、`LinuxEnv.kt`、`MiaoViewModel.kt` | v0.1.44（未实机） |
| 多语言实时 UI 预览：Python / C / C++ / C# / Kotlin 界面解析渲染 + 结构兜底 + 500ms 自动刷新 | dev, ui | done | `core/dev/CodeUiPreview.kt`、`DevWorkspace.kt`、`DevSandbox.kt`、`ui/dev/DevPreview.kt` | v0.1.45（未实机） |
| 模型选择与思考强度控件横向滑动（长模型名不再截断） | ui | done | `ui/ConversationModelSheet.kt`、`ui/settings/SettingsProviderEditScreen.kt`、`ui/settings/SettingsModelEditScreen.kt` | v0.1.45（未实机） |
| 任务状态判定：交付文件不再等于任务完成（`isExplicitlyDone` + `OverlayPhase.DELIVERED`） | vm, ui | done | `MiaoViewModel.kt`、`core/device/overlay/OverlayFeed.kt`、`OverlayBubble.kt`、`strings.xml` | v0.1.45（未实机） |
| 灵动岛实时活动修复：权限校验 / 发送后校验 / 被移除补发 / 渠道自愈 / 设置页状态与授权入口 | device, ui | done | `core/device/MiaoLiveActivity.kt`、`ui/settings/SettingsNotificationsScreen.kt` | v0.1.45（未实机） |
| 开发读写/流式性能优化（路径缓存、单次写入、流式读取、标记剥离快路径、输入重组范围缩小） | dev, vm, ui | done | `DevWorkspace.kt`、`DevSandbox.kt`、`MiaoViewModel.kt`、`ChatScreen.kt` | v0.1.46（未实机） |
| 逆向工具会话复用与适配（McpService 会话缓存/失效重建、分类与 Root 缓存、web_preview 工作区校验、合并权限开关逻辑） | ai, dev, device | done | `McpService.kt`、`LocAmcpCatalog.kt`、`PhoneControl.kt`、`MiaoViewModel.kt` | v0.1.46（未实机） |
| 冗余工具清理（删除 parseCall/stripCall 别名、废弃 SettingsLocAmcp 路由、统一 dirSize） | dev, app | done | `DevSandbox.kt`、`Navigation.kt`、`MainActivity.kt`、`DevWorkspace.kt` | v0.1.46（未实机） |
| 内置环境实时进度条与取消（进度 StateFlow、取消终止/断连、临时文件与半成品清理、状态恢复、后台预释放、lastUsedAt 节流） | dev, ui, vm | done | `DevEnvironment.kt`、`LinuxEnv.kt`、`SettingsEnvScreen.kt`、`MiaoViewModel.kt` | v0.1.46（未实机） |

| 去重手机控制与内置逆向/系统能力（移除 7 个重复 phone_* 工具与独立开关，保留统一分组/权限检测/共用实现） | dev, device, ui, vm | done | `DevSandbox.kt`、`PhoneControl.kt`、`SettingsPhoneControlScreen.kt`、`MiaoViewModel.kt` | v0.1.47（未实机） |
| 修复 read_file 误截断（小文件完整返回、宽松 JSON 保留 offset/limit、截断提示不再误导 append_file） | dev | done | `DevSandbox.kt` | v0.1.47（未实机） |
| 修复一段话后长时间卡住（工具行即时占位+实时进度/已用时、停止/插话中断安装、SSE 90 秒空闲超时） | vm, ui, ai, dev | done | `MiaoViewModel.kt`、`CloudChatService.kt`、`DevEnvironment.kt` | v0.1.47（未实机） |

| 环境下载加速与本地一键添加（镜像并行测速写最快源、本地 zip/tar.gz/脚本一键导入识别入口、/root/env 挂载、PRoot 轮询 20ms） | dev, ui | done | `DevEnvironment.kt`、`LinuxEnv.kt`、`SettingsEnvScreen.kt` | v0.1.48（未实机） |
| 模型上下文三项与拉取优化（总窗口/输入上限/输出上限、跟随自动 0 语义、上下文预算裁剪、候选 URL/fullUrl/limit 元数据解析） | ai, model, ui | done | `Models.kt`、`ModelCatalog.kt`、`CloudProtocols.kt`、`CloudChatService.kt`、`SettingsModelEditScreen.kt` | v0.1.48（未实机） |
| 对话输入输出优化（TextFieldValue 光标保持、长按灯泡优化要求弹窗、上下文占用小条） | ui, vm | done | `ChatScreen.kt`、`MiaoViewModel.kt` | v0.1.48（未实机） |
| 30 动作抠图桌宠（三张原图 k-means 分列透明化 30 精灵、点击切换动作气泡、空闲随机日常动作与动效） | ui, res | done | `PetActions.kt`、`WhaleBalance.kt`、`res/drawable-nodpi/pet_action_01..30.png` | v0.1.48（未实机） |

| 报错日志详情一键复制（工具失败默认展开 + 复制完整日志、AI 回复错误可复制、环境页报错卡复制） | ui, dev, vm | done | `ChatScreen.kt`、`DevSandbox.kt`、`MiaoViewModel.kt`、`SettingsEnvScreen.kt` | v0.1.49（未实机） |
| 环境 apk 安装加固（df/free 资源检查 + apk fix/update --no-check-certificate/add --no-check-certificate + -v 抓错 + 报错摘要/日志尾部） | dev | done | `DevEnvironment.kt`、`LinuxEnv.kt` | v0.1.49（未实机） |
| 调用兼容修复（shell_exec 映射 run + 引导 env_call；<DEV_CALL>/<<DEV_CALL>>/<<<DEV_CALL>>> 解析剥离） | dev | done | `DevSandbox.kt` | v0.1.49（未实机） |
| 移除主页输入框上下文使用量显示 | ui | done | `ChatScreen.kt` | v0.1.49（未实机） |

| AI 快速初始化配置与脚本（dev-env.json、bootstrap.sh/.ps1、Gradle 镜像回退、DEV_SETUP） | repo, build | done | `dev-env.json`、`scripts/`、`settings.gradle.kts`、`docs/DEV_SETUP.md` | v0.1.50（脚本已验证，未实机） |
| 模型元数据目录与上下文自动获取（models.dev 目录、多源重试/TTL/缓存/回退、Aiqyll 匹配规则） | ai, model | done | `ModelMetadataCatalog.kt`、`assets/models.json`、`model_sources.json`、`ModelCatalog.kt` | v0.1.50（未实机） |
| 拉取模型调试与重试（调试信息、脱敏头、状态/耗时/响应预览、弹窗复制/重试、原 UI 不变） | ai, ui | done | `ModelFetch.kt`、`CloudChatService.kt`、`SettingsProviderEditScreen.kt` | v0.1.50（未实机） |
| 工具调用链路重构与降级（ToolRegistry 统一入口/别名/环境检测/近似建议、LinuxEnv.diagnose、同轮失败调用跳过） | dev, vm | done | `ToolRegistry.kt`、`LinuxEnv.kt`、`DevSandbox.kt`、`MiaoViewModel.kt` | v0.1.50（未实机） |
| 下载重试/断点续传/镜像回退（installFromUrl 3 次重试+Range 续传；内置环境备用镜像重试） | dev | done | `DevEnvironment.kt` | v0.1.50（未实机） |
| 任务完成判定（完整生成+非截断+持久化成功；截断/中断/空正文不完成；finishAssistant 返回持久化结果） | vm, data | done | `MiaoViewModel.kt` | v0.1.50（未实机） |
| 系统提示词格式统一（dsh-Go/Aiqyll 风格单一路线，仅推荐 DEV_CALL/MCP_CALL） | vm | done | `MiaoViewModel.kt` | v0.1.50（未实机） |
| 仅思考链折叠、正文完整展示（移除「展开全文」长文折叠预览，仅长代码块可展开） | ui | done | `ChatScreen.kt`（`AssistantCard`/`ReasoningStrip`） | v0.1.51（未实机） |
| apk 硬链接安装修复（PRoot `--link2symlink` + 清理残留/apk fix/apk add 流程 + 6 镜像 + 精确网络失败判定） | dev | done | `LinuxEnv.kt`、`DevEnvironment.kt` | v0.1.51（未实机） |
| 沙箱安卓目录挂载（`/sdcard`←共享存储）与读写自检（`env_check` + 内置环境页检测按钮 + env_list 挂载摘要） | dev, ui, vm | done | `LinuxEnv.kt`、`DevSandbox.kt`、`ToolRegistry.kt`、`MiaoViewModel.kt`、`SettingsEnvScreen.kt` | v0.1.51（未实机） |

- 总计 270 项：done 264 / doing 0 / todo 4 / deferred 2 / broken 0

## 坏掉的功能

| 功能 | 症状 | 怀疑原因 | 开始时间 |
|---|---|---|---|
| — | 暂未发现（未实机） | — | — |

## 主动推迟

| 功能 | 原因 | 重启条件 |
|---|---|---|
| 本地 MNN 推理 | 用户拍板首期先云端 | 需要离线对话时独立接入 MNN 模块 |
| RAG / 文档入库 / 文件索引 | MVP 范围外 | 第二轮功能扩展 |
| 局域网 / 设备自检 / 模型管理 | MVP 范围外 | 用户要求对齐旧工程完整功能时 |

## v0.1.52 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 请求 400 模型不支持的提示与模型 ID 清理 | ai | done | `core/ai/ModelFetch.kt` `normalizeModelId`、`CloudChatService.kt` `describeHttpError`、`CloudProtocols.kt` `requestModelId` | v0.1.52（未实机） |
| 模型上下文 128K/8K 修复（DeepSeek v4/flash 1M/384K） | ai | done | `ModelCatalog.kt` `detect`、`ModelMetadataCatalog.kt` `specFor`、`MainActivity.kt` `MiaoApp` | v0.1.52（未实机） |
| 拉取模型 URL 规范化与响应兼容 | ai | done | `ModelFetch.kt` `ensureUrlScheme`/`normalizeBaseUrl`、`CloudChatService.kt` `doFetchModelOutcome`/`parseModelInfos` | v0.1.52（未实机） |
| Shizuku 应用内直接授权与执行（ShizukuProvider + 13.1.5 API） | device, settings | done | `core/device/ShizukuSupport.kt`、`AndroidManifest.xml`、`SettingsPhoneControlScreen.kt`、`BuiltinPermissions.kt`、`TerminalScreen.kt` | v0.1.52（未实机） |

## v0.1.53 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 后台「完全允许后台操作」模式（三态选择/3 分钟看门狗/WIFI 高性能锁/通知文案/电池优化引导/设置中心入口） | device, ui, vm | done | `core/device/MiaoBackgroundServices.kt`、`ui/BackgroundTasksScreen.kt`、`ui/settings/SettingsCenterScreen.kt`、`core/model/Models.kt` | v0.1.53（未实机） |
| 开机/更新自恢复保活（`MiaoBootReceiver` + `RECEIVE_BOOT_COMPLETED`） | device | done | `MiaoBackgroundServices.kt`、`AndroidManifest.xml` | v0.1.53（未实机） |
| API 与模型配置防呆（Key 清洗/URL 校验预览/模型 ID 校验/Token 边界/401 中文原因/`mcp_call` 兜底） | ai, ui, vm | done | `core/ai/ProviderGuard.kt`、`SettingsProviderEditScreen.kt`、`SettingsModelEditScreen.kt`、`MiaoViewModel.kt` | v0.1.53（未实机） |
| 自定义主题四槽位取色器（主题色/强调色/背景顶/背景底 + HSV 滑条 + hex + 图片主题色块） | ui, theme | done | `core/model/Models.kt` `CustomThemeColors`、`core/ui/Theme.kt`、`SettingsAppearanceScreen.kt`、`MiaoViewModel.kt` | v0.1.53（未实机） |
| 主页发送/插话按钮鲜艳绿 `#12C46A` | ui | done | `ui/ChatScreen.kt` `SendVividGreen` | v0.1.53（未实机） |
| 全新原生设备自动化（`app_send_message` / `device_ui`，无障碍 UI 树/点击/输入/手势/截图；旧 `screen_*`/`input_*`/`app_*` 原生接管） | device, dev, ui, vm | done | `core/device/MiaoAccessibilityService.kt`、`core/device/PhoneAgent.kt`、`core/dev/ToolRegistry.kt`、`DevSandbox.kt`、`BuiltinPermissions.kt`、`MiaoViewModel.kt` | v0.1.53（未实机） |


## v0.1.54 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| AI 输出代码默认折叠 + 文件工具「+N 字 / -N 字」变更量 + 错误折叠摘要 | ui, dev, model | done | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt` `DevToolMessage`、`core/dev/DevSandbox.kt` `DiffStats`、`core/model/Models.kt`、`core/data/MiaoStore.kt` | v0.1.54（未实机） |
| 思考链平滑上移窗口（只追加不截断 + 渐隐遮罩） | ui | done | `ui/ChatScreen.kt` `ReasoningTickerWindow` | v0.1.54（未实机） |
| 内置工具去 MCP 直连（移除 LOCAmcp 引擎/二进制、device_shell、MCP_CALL 纠偏、设置页直连分组） | dev, vm, ui, settings | done | `MiaoViewModel.kt`、`core/dev/ToolRegistry.kt`、`core/dev/DevSandbox.kt`、`ui/settings/SettingsPhoneControlScreen.kt`、`core/dev/BuiltinPermissions.kt` | v0.1.54（未实机） |
| 应用自动化修复（精确应用解析、资料页点发消息、发送按钮/表情面板/回车兜底、device_ui 新动作） | device | done | `core/device/PhoneAgent.kt`、`core/device/PhoneControl.kt` | v0.1.54（未实机） |

## v0.1.55 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 旧 MCP_CALL → 直连 DEV_CALL 自动翻译 + 参数归一（嵌套 arguments/别名字段） | dev, vm | done | `core/dev/LegacyMcpBridge.kt`、`MiaoViewModel.kt`、`ToolRegistry.kt`、`DevSandbox.kt` | v0.1.55（未实机） |
| 应用自动化修复（微信搜索兜底/坐标点击/资料页发消息/意图与剪贴板） | device | done | `core/device/PhoneAgent.kt` | v0.1.55（未实机） |
| 文件编辑/搜索共享存储（Aiqyll 思路） | dev | done | `core/dev/DevSandbox.kt` `editFileImpl`/`searchFilesImpl`/`writeFileImpl` | v0.1.55（未实机） |
| 系统控制统一执行（auto Root→Shizuku） | device, ui, vm | done | `core/device/PrivilegedShell.kt`、`TerminalScreen.kt`、`DevSandbox.kt` | v0.1.55（未实机） |
| 逆向分析原生重开发（APK/DEX/AXML/签名） | dev | done | `core/dev/ApkInspector.kt`、`DevSandbox.kt`、`ToolRegistry.kt` | v0.1.55（未实机） |
| 真实权限检测 + 首次启动权限申请页（右上角跳过） | device, ui, data, settings | done | `BuiltinPermissions.kt`、`PermissionOnboardingScreen.kt`、`MiaoAccessibilityService.kt`、`MiaoStore.kt`、`MainActivity.kt`、`SettingsPhoneControlScreen.kt` | v0.1.55（未实机） |
| 模型配置拉取前不显示模型 | ui, settings | done | `SettingsProviderEditScreen.kt` | v0.1.55（未实机） |

## v0.1.56 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 会话列表序号发消息（第一个/第N个/index） | device, dev, vm | done | `PhoneAgent.kt` `sendToOrdinal`/`parseOrdinal`、`DevSandbox.kt`、`LegacyMcpBridge.kt`、`MiaoViewModel.kt` | v0.1.56（未实机） |
| 任务未完成自动续跑（单次消息完成） | vm | done | `MiaoViewModel.kt` `needsAutoContinue`/`looksLikeActionRequest`/`AUTO_CONTINUE_MAX` | v0.1.56（未实机） |
| 截图 OCR 识别并点击（本地 ML Kit 中文） | device | done | `core/device/ScreenshotOcr.kt`、`PhoneAgent.kt`、`gradle/libs.versions.toml` | v0.1.56（未实机） |
| 截图任务完成后自动删除 | device, vm | done | `DevToolResult.screenshots`、`turnScreenshots` 清理 | v0.1.56（未实机） |
| 灵动岛具体进度+操作步数进度条 | device, vm | done | `MiaoLiveActivity.kt` ProgressStyle 分段/setProgress、`MiaoViewModel.kt` publishLive 步数 | v0.1.56（未实机） |

## v0.1.57 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 交付前成品校验（完整性警告/APK/HTML/成品文件）与未达标自动补齐/不标完成 | vm, dev | done | `MiaoViewModel.kt` `deliveryProblems`/`requiresApkProduct`/`requiresProductDelivery`；`DevSandbox.kt` `contentWarningItems`/`DevToolResult.warnings` | v0.1.57（未实机） |
| 容错 DEV_CALL 标记（`<<</DEV_CALL>>>`/`</DEV_CALL>>>`/裸 JSON）与移除失败跳过 | dev, vm | done | `DevSandbox.kt` 正则/`parseBareJsonCalls`/`stripCalls`；`MiaoViewModel.kt` 删除 `failedCallCache` | v0.1.57（未实机） |
| 修复 Android 环境 ash 语法错误 + lite 离线简易环境 + js_run（Rhino） | dev, vm, ui | done | `DevEnvironment.kt` `JAVA_BIN/JAVA_REAL/JAVA_HOME`、lite BuiltinEnv；`JsRuntime.kt`、`DevSandbox.kt` `js_run`、`ToolRegistry.kt` | v0.1.57（未实机） |
| 融合 Mika：observe/find/wait 文字/节点优先滚动/自动 OCR 补充 | device | done | `PhoneAgent.kt` `deviceUi`；`FUSION/PROVENANCE.md` | v0.1.57（未实机） |

## v0.1.58 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 开启通知真实弹出系统授权框 | ui/settings | done | `SettingsNotificationsScreen.kt` requestNotificationPermission/ON_RESUME 刷新 | v0.1.58（未实机） |
| 默认环境自动加载（lite 离线即时 + 逆向/编译/快速/Android 后台自动安装）并移出 lite 安装列表 | dev, vm, ui | done | `DevEnvironment.kt` `liteEnv`/`defaultEnvs`/`ensureLiteInstalled`/`autoInstallDefaults`/`isAutoInstalling`、`ToolRegistry.kt`、`MiaoViewModel.kt` init、`SettingsEnvScreen.kt` | v0.1.58（未实机） |
| 内置环境检测信息收缩展开 | ui/settings | done | `SettingsEnvScreen.kt` `outputExpanded` | v0.1.58（未实机） |
| 持续工具循环修复（动作预告续跑/防复读/多格式解析/格式纠正） | vm, dev | done | `MiaoViewModel.kt` `looksLikeToolIntent`/`AUTO_CONTINUE_MAX`/`skippedTurnIds`；`DevSandbox.kt` `<tool_call>`/裸 JSON 解析 | v0.1.58（未实机） |

## v0.1.59 追加（2026-12-19）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 内置浏览器搜索精简与单轮读取上限 | dev, vm | done | `WebBrowser.kt` `extractSearchResults`、`MiaoViewModel.kt` browse 分支/提示词 | v0.1.59（未实机） |
| WiFi 自动 / 流量询问安装与聊天页进度条 | dev, vm, ui | done | `DevEnvironment.kt` 网络检测、`MiaoViewModel.kt` 弹窗状态、`MainActivity.kt` 对话框、`ChatScreen.kt` `EnvAutoInstallBanner` | v0.1.59（未实机） |
| 常驻通知标题大字与保活加强 | device, vm | done | `MiaoBackgroundServices.kt` `runningNotification`/心跳/流式 WiFi 锁 | v0.1.59（未实机） |
| 断点续传与清理未完成下载按钮 | dev, ui | done | `DevEnvironment.kt` 取消/失败保留 + `clearIncompleteDownloads`；`SettingsEnvScreen.kt` 按钮 | v0.1.59（未实机） |
| 旧内置免下载伪 shell 沙箱（BuiltinShell） | dev, ui | deferred | 已删除 `BuiltinShell.kt` | v0.1.59 引入；v0.1.84 清理（仅保留 Alpine PRoot 容器） |
| 交付文件仅限本轮写入产物 | vm | done | `MiaoViewModel.kt` turnFiles 过滤 | v0.1.59（未实机） |
| 高危工具逐次确认闸门 + 工具结果不可信标注 | dev, vm, app | done | `ToolPolicy.kt`、`MiaoViewModel.kt` `pendingApproval`/`awaitApproval`/`buildTurns`、`MainActivity.kt` AlertDialog | v0.1.60（未实机；审计问题 1） |
| JS 运行时关闭 Java 桥 | dev | done | `JsRuntime.kt` `initSafeStandardObjects` + `setClassShutter` | v0.1.60（未实机；审计问题 3） |
| 密钥 Keystore 加密 + 备份/明文流量收紧 | data, app | done | `SecretBox.kt`、`MiaoStore.kt`、`AndroidManifest.xml`、`res/xml/network_security_config.xml`、`data_extraction_rules.xml` | v0.1.60（未实机；审计问题 4） |
| env_install 仅 HTTPS + 强制 SHA-256 | dev | done | `DevEnvironment.kt` `installFromUrl`、`DevSandbox.kt` | v0.1.60（未实机；审计问题 6） |
| 统一持久化异常兜底 | vm | done | `MiaoViewModel.kt` `persist {}`（替换全部 store.save*） | v0.1.60（未实机；审计问题 2） |
| 协议修复（Responses 去重/Anthropic 首条/90s 看门狗） | ai | done | `CloudProtocols.kt` `StreamState`、`CloudChatService.kt` | v0.1.60（未实机；审计问题 5/7/8/15） |
| 网页抓取限制与内网拦截 / Shizuku stderr / MCP 分页取消 | dev, ai, device | done | `WebBrowser.kt`、`ShizukuSupport.kt`、`McpService.kt` | v0.1.60（未实机；审计问题 9/10/14） |
| 版本号收口 BuildConfig + 日志滚动落盘 + 单元测试 7 项 | build, util, test | done | `app/build.gradle.kts`、`FileLogger.kt`、`app/src/test/**`、`app/testLibs/json-20240303.jar` | v0.1.60（单测 7/7 通过；审计问题 12/13） |
| BootReceiver action 校验 / WebView 禁文件访问 / 保活唤醒锁 10 分钟续期 | device, ui | done | `MiaoBackgroundServices.kt`、`DevPreview.kt`、`BrowserScreen.kt` | v0.1.60（未实机；审计问题 16/17/18） |


## v0.1.61 追加（2026-12-19）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 高危工具确认「本轮内不再询问」 | ai | done | `MiaoViewModel.kt` `turnApprovedTools`/`resolveApproval(id, allow, remember)`、`MainActivity.kt` 确认弹窗复选框 | v0.1.61（未实机）；发新消息后恢复询问 |
| 图片附件多模态输入（OpenAI / Responses / Anthropic / Gemini） | ai, chat | done | `CloudProtocols.kt` `ChatTurn.images`/`openAiTurnContent`/`anthropicTurnContent`/`geminiTurnParts`、`MiaoViewModel.sendMessage(images=)`/`turnImages`、`ChatScreen.kt` `bitmapToDataUrl`/`uriToDataUrl` | v0.1.61（未实机）；仅当模型配置为「文本 + 图片」时发送；图片只在本轮有效，不写入历史 |
| 交付文件长按分享 / 用其他应用打开 | chat | done | `ChatScreen.kt` `DeliveredFilesCard`、`AndroidManifest.xml` FileProvider、`res/xml/file_paths.xml` | v0.1.61（未实机） |
| 内置终端路径通配符（旧伪 shell） | dev | deferred | 随 `BuiltinShell.kt` 删除 | v0.1.61 引入；v0.1.84 清理；真实容器自带 shell 通配符 |
| android 环境 Gradle 加速（阿里云镜像优先、关闭守护进程与文件监听） | dev | done | `DevEnvironment.kt` `gradleAccelerateStep()` | v0.1.61（未实机）；删除容器内 `~/.gradle/init.d/muyun-mirrors.gradle` 可恢复 |

## v0.1.62 追加（2026-12-20，versionCode 63）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 工具调用/执行确认改为输入框顶部内联卡片（移除系统 AlertDialog） | chat, ai, ui | done | `ui/ChatScreen.kt` `InlineToolApprovalHost`/`InlineApprovalCard`/`ConfirmActionButton`、`MainActivity.kt` 移除 AlertDialog、`MiaoViewModel.kt` `pendingApproval`/`resolveApproval` | v0.1.62（未实机）；含工具名徽标、可滚动参数区、本轮不再询问复选框、拒绝/允许执行（MCP 为允许调用） |
| 移动数据安装确认改为输入框顶部内联卡片 | chat, dev, ui | done | `ui/ChatScreen.kt` `InlineMeteredEnvPrompt`、`MiaoUiState.showMeteredEnvPrompt`、`MiaoViewModel.allowMeteredEnvInstall/dismissMeteredEnvInstall` | v0.1.62（未实机）；暂不安装 / 允许安装；进入聊天页时展示 |
| 输入框左下角中文询问模式按钮（三档确认策略）与持久化 | chat, dev, data, vm | done | `core/dev/ToolPolicy.kt` `AskMode`/`askModeOf`/`needsApproval`、`ui/ChatScreen.kt` `AskModeChip`/`Composer`、`Models.kt` `FeatureSettings.askMode`、`MiaoStore.kt` `saveFeatures`/`decodeFeatures`、`MiaoViewModel.kt` `setAskMode` | v0.1.62（未实机）；按风险询问（默认）/ 调用和执行都需要询问 / 全部无需询问 |
| 询问模式即时影响后续工具调用与执行流程 | vm, dev | done | `MiaoViewModel.kt` `awaitApproval`（实时读模式）、`setAskMode`（清空本轮记忆、NONE 立即放行挂起请求）、`executeDevCall`/外部 MCP 调用路径复用 | v0.1.62（未实机）；ALL 每次工具都确认，NONE 全部自动放行，RISK 保留高危与外部 MCP 确认 |

## v0.1.63 追加（2026-12-20，versionCode 64）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 左下角询问模式按钮文案缩短为「询问」 | chat, ui | done | `ui/ChatScreen.kt` `AskModeChip` | v0.1.63（未实机）；三档策略下拉菜单与状态语义保留 |
| 环境安装进度卡点击折叠为窄胶囊并可再次展开 | dev, ui | done | `ui/ChatScreen.kt` `EnvAutoInstallBanner`（`BoxWithConstraints`/`animateDpAsState`/`rememberSaveable`） | v0.1.63（未实机）；158dp 宽、3dp 细进度条、圆角 999，点击切换 |
| 失败态「重新对话」按钮缩小 | chat, ui | done | `ui/ChatScreen.kt` `AssistantCard` | v0.1.63（未实机）；padding 9×4dp / 图标 12dp / 10.5sp |
| 交付文件恢复点击直接预览（修复被 combinedClickable 空回调吞点击）、长按分享保留 | chat, ui | done | `ui/ChatScreen.kt` `DeliveredFilesCard`（`pressableLong` 单手势） | v0.1.63（未实机） |
| XML / Markdown 实时预览与所有文本/代码预览改动自动刷新 | dev, ui | done | `core/dev/DevWorkspace.kt` `previewKind`、`core/dev/JavaUiPreview.kt` `renderXml`、`ui/dev/DevPreview.kt` `XmlPreview`/`MarkdownPreview`、`DevSandbox.kt` `previewFile` | v0.1.63（未实机）；覆盖 Java/py/C/C++/C#/Kotlin/xml/md；500ms 轮询 |
| env_call 程序名别名映射与缺失环境自动下载后执行 | dev, vm | done | `core/dev/DevEnvironment.kt` `TARGET_ENV_ALIASES`/`aliasEnvKey`/`aliasDefaultCommand`/`call`、`core/dev/ToolRegistry.kt` `preflight` | v0.1.63（未实机）；python/node/git→quick、java/javac/kotlinc→compile、gradle/adb→android、jadx/apktool→reverse |
| 环境/基础容器不可用时自动创建离线快捷脚本工具兜底 | dev | done | `core/dev/DevEnvironment.kt` `ensureQuickFallbackTool`（`环境/auto/quick-<slug>.sh`，source `quick-generated`） | v0.1.63（未实机）；经 lite sh 转发，提示改用 lite/js_run |
| 工具/环境失败达阈值（3–6 次取 4）自动补齐缺失环境/创建快捷脚本工具 + 提示词降依赖 | vm, dev | done | `MiaoViewModel.kt` `turnFailureCounts`/`turnFailureTotal`/`turnAutoRepairAttempts`/`maybeAutoRepairToolFailure`/`buildSystemPrompt`、`DevEnvironment.kt` `inferEnvKeys`/`autoRepair` | v0.1.63（未实机）；每轮最多 3 次，拒绝/计划模式不计，新一轮重置 |

## v0.1.64 追加（2026-12-20，versionCode 65）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 询问按钮三色短标签（默认绿 / 询问淡蓝 / 危险红） | chat, ui | done | `core/dev/ToolPolicy.kt` `AskMode`、`ui/ChatScreen.kt` `AskModeChip` | v0.1.64（未实机）；菜单项同步短标签与语义色 |
| 环境下载提示改为输入框同宽 30dp 横条（仅名称+进度条） | dev, ui | done | `ui/ChatScreen.kt` `EnvAutoInstallBanner` | v0.1.64（未实机）；移除阶段/字节/折叠 |
| 开发沙盒页精简 | ui | done | `ui/WorkspaceScreen.kt` | v0.1.64（未实机）；紧凑状态条 + 精简文案 |
| 存储空间展示优化与更细粒度删除 | ui, vm | done | `ui/settings/SettingsDataScreen.kt`、`MiaoViewModel.kt` `clearNotes/clearKnowledge/clearCustomSkills/clearMcpServers/clearTavernCards` | v0.1.64（未实机）；新增清空产物/环境残留等，均二次确认 |
| 环境与工具使用详情默认折叠、内置环境页精简 | ui | done | `ui/settings/SettingsEnvScreen.kt`、`SettingsDataScreen.kt` | v0.1.64（未实机）；默认仅展示摘要+详情箭头 |
| 灵动岛/实时活动扩展关键信息 | device, vm | done | `core/device/MiaoLiveActivity.kt`、`MiaoViewModel.kt` `publishLive` | v0.1.64（未实机）；阶段/详情/模型/供应商/步数/排队/大文本 |
| 开发环境（原简易环境）超时修复与统一更名 | dev, ui | done | `core/dev/LinuxEnv.kt`、`DevEnvironment.kt`、`TerminalScreen.kt`、多个页面/手册 | v0.1.64（未实机）；stdin `/dev/null` + lite 300s；用户可见「开发环境」 |

## v0.1.65 追加（2026-12-20，versionCode 66）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 聊天输入框底排按钮整体缩小、布局整齐 | chat, ui | done | `ui/ChatScreen.kt` `Composer`/`ComposerRoundButton`/`ComposerGlyphButton`/`SendButton`/`AskModeChip`/`ComposerProjectChip` | v0.1.65（未实机）；30dp 圆键/18dp 图标/胶囊 7×4 |
| 任务执行中发送内容即时显示在输入框上方 | chat, ui, vm | done | `core/model/Models.kt` `PendingSend`、`MiaoViewModel.kt` `pendingSends`/`sendMessage`/`stopGeneration`、`ui/ChatScreen.kt` `PendingSendsStrip` | v0.1.65（未实机）；最多 3 条回显 + 剩余提示 |
| 「立即读」「排队读取」移到思考状态条、已用时旁 | chat, ui | done | `ui/ChatScreen.kt` `StreamingStatusPill`/`SendModeChip(compact)` | v0.1.65（未实机）；原名「排队完成」改为「排队读取」 |
| 后台保活：任务期间临时前台服务防止挂后台中断 | device, vm | done | `core/device/MiaoBackgroundServices.kt` `ACTION_TASK`/`startTaskService`/`stopTaskService`、`MiaoViewModel.kt` `sendMessage`/init `collectLatest` | v0.1.65（未实机）；不改变用户后台运行开关 |
| 开发环境调用缓存延长与超时放宽/终止流关闭 | dev | done | `core/dev/LinuxEnv.kt` `CACHE_MS`/`killProcessTree`、`core/dev/DevEnvironment.kt` `call`/`installBuiltin` | v0.1.65（未实机）；lite 600s、其他 300s、校验 300/150s |
| 任务完成不再追加「已自动续跑 12 次…」报错、不判 error | vm | done | `MiaoViewModel.kt` `looksLikeFinalAnswer`/`needsAutoContinue`/耗尽分支 | v0.1.65（未实机）；含结论/总结/报告的完整答复直接收尾 |
| 完成状态文字（结论/任务完成等）粗黑；仅报错显示红色 | chat, ui | done | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt` `splitAssistantError`/`AssistantCard` | v0.1.65（未实机）；正文与报错段拆分渲染 |
| 报错日志复制只复制错误信息（最多 4000 字） | chat, ui | done | `ui/ChatScreen.kt` `extractErrorOnly`/`ErrorLogCopyPill` | v0.1.65（未实机）；错误段/关键字行/末 12 行 |
| 顶部 AI 旁数字改为对话中显示已使用小时数 | ui | done | `MainActivity.kt` `AppTopBar`/`ModeSwitch` | v0.1.65（未实机）；`AI·x.xh` 仅 streaming 显示；空闲仅 AI |

## v0.1.66 追加（2026-12-20，versionCode 67）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 聊天输入框恢复原大小，仅底排按钮保持缩小 | chat, ui | done | `ui/ChatScreen.kt` `Composer` | v0.1.66（未实机）；9/6 内边距、42dp 输入区、36dp 底排行高、6dp 间距 |
| 顶栏已用小时数对话结束后 3 秒再收缩回「AI」 | ui | done | `MainActivity.kt` `ModeSwitch` | v0.1.66（未实机）；保留末次小时数 3s + `animateContentSize` 平滑收缩 |
| 开发直显去除「转 Python」「转 C」按钮并重排顶部布局 | dev, ui | done | `ui/workbench/WorkbenchPanel.kt` `WorkbenchLiveTab` | v0.1.66（未实机）；单行工具条 + 自动刷新 + 刷新，多页面才显示文件切换 |
| 开发直显全屏隐藏工作台顶栏/直显顶部信息与操作，满屏预览并用顶层悬浮「退出全屏」 | dev, ui | done | `ui/workbench/WorkbenchPanel.kt` `WorkbenchPanel`/`WorkbenchFloatingButton`/`WorkbenchMiniButton`、`MainActivity.kt` BackHandler | v0.1.66（未实机）；「全屏」入口移至工作台顶栏，返回键先退全屏 |

## v0.1.67 追加（2026-12-20，versionCode 68）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 全屏退出按钮放到直显底部模式行右侧 | dev, ui | done | `ui/workbench/WorkbenchPanel.kt` `WorkbenchLiveTab`/`WorkbenchMiniButton` | v0.1.67（未实机）；移除预览右上角悬浮键 |
| 多行输入时左下按钮与右侧按钮对齐，左下按钮再缩小一号 | chat, ui | done | `ui/ChatScreen.kt` `Composer`/`AskModeChip`/`ComposerProjectChip` | v0.1.67（未实机）；底部对齐 + 30dp 占位；5×3dp/9.5sp/9dp 图标 |
| 发送按钮箭头视觉居中 | chat, ui | done | `core/ui/MiaoIcons.kt` `ArrowUp`、`ui/ChatScreen.kt` `SendButton` | v0.1.67（未实机）；路径上移 1 单位 + AnimatedContent 居中 |
| 思考状态条固定在输入框正上方第一位，其他确认卡/回显在其上 | chat, ui | done | `ui/ChatScreen.kt` 悬浮输入层顺序 | v0.1.67（未实机）；顺序：余额行→确认卡→流量提示→发送回显→思考条→输入框 |
| 环境下载进度条与余额同一行（进度左、余额右） | dev, ui | done | `ui/ChatScreen.kt` `ComposerTopRow`/`EnvProgressInline` | v0.1.67（未实机）；有下载时左进度 weight0.52 / 右余额 weight0.48，删除独立进度条行 |

## v0.1.68 追加（2026-12-20，versionCode 69）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 全屏/退出全屏按钮统一放到直显模式行右侧 | dev, ui | done | `ui/workbench/WorkbenchPanel.kt` `WorkbenchLiveTab` | v0.1.68（未实机）；移除工作台顶栏全屏键 |
| 左侧边缘右滑拉出抽屉、右侧边缘左滑拉出开发工作台 | ui | done | `MainActivity.kt` 根布局边缘热区 | v0.1.68（未实机）；14dp 热区、44dp 阈值，打开时互斥 |
| 悬浮球默认图标重设计（蓝发鲸鱼少女抱小鲸鱼） | overlay, ui | done | `assets/overlay/whale_girl.webp`、`OverlayBubble.kt`、`OverlaySettingsRepository.kt`、`guide/overlay.md` | v0.1.68（未实机）；512×512 WebP |
| 新吉祥物「沐沐」全身立绘 | ui, art | done | `res/drawable-nodpi/miao_mascot.png`、`ui/settings/SettingsAboutScreen.kt` | v0.1.68（未实机）；透明底 446×1024，关于页头部展示 |
| 应用图标（方形+圆形五档密度）与清单 icon/roundIcon | app, ui | done | `res/mipmap-*/ic_launcher[_round].png`、`AndroidManifest.xml` | v0.1.68（未实机）；天蓝渐变底+少女抱鲸鱼 |

## v0.1.69 追加（2026-12-20，versionCode 70）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 主页任意位置横滑拉出侧栏（右滑抽屉 / 左滑工作台，48dp） | ui | done | `MainActivity.kt` `MiaoRoot` 根容器 `pointerInput`（移除 14dp 边缘热区） | v0.1.69（未实机）；子组件消费事件后自动取消 |
| 几何风应用图标（五档方形/圆形 mipmap） | app, ui | done | `scripts/gen_geometric_icon.py`、`res/mipmap-*/ic_launcher[_round].png` | v0.1.69（未实机）；对角切面蓝底+云朵+几何浪+星芒 |
| webcat 云控拉配置 / 上报 / 本地统计 | net, data | done | `core/net/WebcatConfig.kt` `APP_ID`、`WebcatClient.kt`、`WebcatStore.kt` | v0.1.69（未实机）；接口 curl 实测成功；失败静默 |
| 云控弹窗：更新（jumpUrl/apkDirect/force）→ 公告（oneShot）→ 时间通知，串行 | net, ui | done | `core/net/WebcatManager.kt`、`ui/WebcatDialogs.kt`、`MainActivity.kt` `MiaoApp`/`onResume`/`onPause` | v0.1.69（未实机）；apkDirect 下载到外部私有 Download + Root 静默安装/系统安装器 |
| 设置顶栏「统计」入口 + 使用统计页（启动次数/使用分钟/最近使用/刷新） | ui, settings | done | `ui/settings/SettingsStatsScreen.kt`、`SettingsCenterScreen.kt`、`Navigation.kt` `Screen.SettingsStats` | v0.1.69（未实机）；键名 `stat_*` / `ann_*` |
| 明文白名单 / 安装权限 / FileProvider | security | done | `res/xml/network_security_config.xml`、`AndroidManifest.xml`、`res/xml/file_paths.xml` | v0.1.69；仅 `source.webcat.top` 放行明文 |

## v0.1.70 追加（2026-12-20，versionCode 71）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 统计融合进使用统计（移除设置顶栏统计按钮/独立统计页、不显示 App ID） | ui, settings | done | `ui/settings/SettingsUsageScreen.kt`、`SettingsCenterScreen.kt`（删除 `SettingsStatsScreen.kt`） | v0.1.70（未实机）；2×2 启动/使用卡 + 刷新 |
| 使用统计超级详情（余额 vs 消耗、按模型、逐轮明细） | ui, settings | done | `SettingsUsageScreen.kt` | v0.1.70（未实机） |
| 双击返回防误触退出桌面（2 秒窗口） | ui | done | `MainActivity.kt` `MiaoRoot` 根层级 BackHandler | v0.1.70（未实机） |
| 内置环境 / 工具导出 zip | dev, ui | done | `DevEnvironment.exportRecord`、`SettingsEnvScreen.kt` | v0.1.70（未实机）；导出到 Mychangwu/导出 |
| 会话长按导出 Markdown | chat, ui, vm | done | `ConversationActionSheet` `onExport`、`MiaoViewModel.exportConversation` | v0.1.70（未实机） |
| 备份与恢复（zip 含 DataStore + SharedPreferences；恢复自动重启/删除/导入） | data, ui | done | `core/data/BackupManager.kt`、`ui/settings/SettingsBackupScreen.kt`、`Screen.SettingsBackup` | v0.1.70（未实机）；备份位于 Mychangwu/备份 |
| 关于页检测更新 + 免责声明 | ui, net | done | `SettingsAboutScreen.kt`（`WebcatClient.fetchConfig`/`WebcatManager.performUpdate`） | v0.1.70（未实机） |
| 存储空间新增待办/用户记忆/日志清理 | ui, vm | done | `SettingsDataScreen.kt`、`MiaoViewModel.clearTodos/clearUserMemory` | v0.1.70（未实机） |
| 全盘文件扫描入库（权限前置、知识库摘要、phone_files AI 工具、变化自动重扫） | device, dev, vm, ui | done | `core/device/PhoneFileScanner.kt`、`WorkbenchPanel.kt` `WorkbenchScanBar`、`MiaoViewModel.applyPhoneScanResult`、`DevSandbox.phone_files`、`ToolRegistry` | v0.1.70（未实机）；索引在 filesDir/phone_index，知识库置顶摘要 |
| 设置模糊搜索覆盖更多功能入口并直达；更多功能去除后台运行 | ui | done | `SettingsCenterScreen.kt`、`AllFeaturesScreen.kt` | v0.1.70（未实机） |
| 更简洁几何应用图标 | app, ui | done | `scripts/gen_geometric_icon.py`、`res/mipmap-*` | v0.1.70（未实机）；亮蓝底+白云+青色折浪 |

## v0.1.71 追加（2026-12-20，versionCode 72）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 顶栏左侧显示当前会话名称（对话中带呼吸小圆点） | ui | done | `MainActivity.kt` `AppTopBar` | v0.1.71（未实机）；替代原常规/AI 切换 |
| 右上角常规/AI 切换与云端状态融合胶囊（细线分隔，移除工作台按钮） | ui | done | `MainActivity.kt` `TopRightCluster`/`TopModeSegment`/`CloudLocalInline` | v0.1.71（未实机）；工作台仍可横滑打开 |
| 设置页移除更多功能快捷入口 | ui | done | `SettingsCenterScreen.kt` | v0.1.71（未实机）；模糊搜索保留 |
| 扫描文件入口移到使用手册右侧并进入独立扫描页 | dev, ui | done | `SettingsCenterScreen.kt` `ScanFileSideButton`、`ui/settings/FileScanScreen.kt`、`Screen.FileScan` | v0.1.71（未实机）；工作台底部扫描条移除 |
| 扫描页进度条 + 8 类文件分类 + 压缩包列表 | dev, ui | done | `FileScanScreen.kt`、`PhoneFileScanner.scan(onProgress)`、`PhoneScanMeta.categories/archives` | v0.1.71（未实机）；知识库与 phone_files 同步分类 |

## v0.1.72 追加（2026-12-20，versionCode 73）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 顶栏恢复上一版样式（仍去除开发工作台按钮） | ui | done | `MainActivity.kt` `AppTopBar`/`ModeSwitch`/`CloudLocalSwitch` | v0.1.72（未实机）；AI 已用小时数与 3 秒收缩恢复；工作台仍横滑打开 |
| 扫描文件入口迁至开发工作台底部使用手册右方 | ui, dev | done | `WorkbenchPanel.kt` `WorkbenchBottomLinks`、`MainActivity.kt` `onOpenScan`、`SettingsCenterScreen.kt` 移除侧键 | v0.1.72（未实机）；全屏直显隐藏 |
| 扫描递归文件夹内全部文件（含隐藏项）+ 文件夹分布 | dev, ui | done | `PhoneFileScanner.kt`（不跳过隐藏、`topDirs`）、`FileScanScreen.kt` 文件夹分布卡 | v0.1.72（未实机）；跳过 Android/data、Android/obb |
| 使用手册聚光灯教学引导（24 步、操作封锁、右上角跳过） | ui, tutorial | done | `ui/manual/SpotlightTour.kt`、`ManualScreen.kt` 顶部「功能引导」+ 首页「开始引导」、`MainActivity.kt` `MiaoRoot` | v0.1.72（未实机）；自动切页、高亮 + 教学卡 + 上一步/下一步、返回键拦截、结束恢复页面栈 |


## v0.1.73 追加（2026-12-20，versionCode 74）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 工作台底部固定四格功能栏（使用手册 / 扫描文件 / 产物 / 设置） | ui | done | `WorkbenchPanel.kt` `WorkbenchActionBar`/`WorkbenchActionItem`（替代 `WorkbenchBottomLinks`/`WorkbenchBottomChip` 与信息页快捷图标行） | v0.1.73（未实机）；四等分、≥52dp 触控、整格可点；全屏隐藏 |
| 聚光灯按真实控件坐标对准（TourAnchors + tourAnchor） | ui, tutorial | done | `ui/manual/SpotlightTour.kt` `TourAnchors`/`Modifier.tourAnchor(id)`/`TourStep.anchor/openDrawer/openWorkbench`/`SpotlightTourOverlay` | v0.1.73（未实机）；`boundsInRoot` 实测、扩 8dp 夹安全边、卡片实测高度上下定位、跳过冲突下移、完成页无孔 |
| 26 步每功能独立引导 + 抽屉/工作台自动展开 | ui, tutorial | done | `SpotlightTour.steps`、`MainActivity.kt` `MiaoRoot`、`ChatScreen.kt`（思考条演示态） | v0.1.73（未实机）；结束恢复页面栈与面板状态 |
| 各页面锚点接入 | ui | done | `SettingsComponents.kt` `SettingsPage(tourAnchor)`、各设置子页/`FileScanScreen.kt`/`HomeScreen.kt`/`WorkspaceScreen.kt`/`AllFeaturesScreen.kt`/`TerminalScreen.kt`/`ManualScreen.kt`/`SettingsCenterScreen.kt`/`MainActivity.kt`/`ChatScreen.kt` | v0.1.73（未实机） |


## v0.1.74 追加（2026-12-20，versionCode 75）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 运行日志（实时记录 / 崩溃堆栈落盘 / 一键复制） | util, ui | done | `core/util/FileLogger.kt`（ring buffer + CrashLoggingHandler）、`ui/settings/RunLogScreen.kt`、`ui/Navigation.kt` `Screen.RunLog` | v0.1.74（未实机）；设置→数据 + 更多功能入口；筛选全部/错误/崩溃；清空需二次确认 |
| 聚光灯第 12 步闪退修复（安全夹取 + 屏幕外锚点回退） | tutorial | done | `ui/manual/SpotlightTour.kt` `SpotlightTourOverlay` | v0.1.74（未实机）；滑入动画期间不再生成非法高亮矩形 |
| 删除无用引导第 9 步 | tutorial | done | `SpotlightTour.steps`（移除 message 步，现 25 步） | v0.1.74（未实机） |
| 移除聊天输入框项目绑定 | ui | done | `ui/ChatScreen.kt`（删 `ComposerProjectChip`/`ProjectPickerSheet`/`projectSheetOpen`） | v0.1.74（未实机）；@ 引用项目仅引用不绑定 |
| 记忆库/知识库直连 AI（相关知识整段注入 + 自动提炼） | ai, data | done | `MiaoViewModel.kt` `selectKnowledgeForPrompt`/`autoCaptureMemory`/`distillMemoryFromConversations`、`ui/MemoryScreen.kt`/`NotesScreen.kt`/`EditorScreen.kt` | v0.1.74（未实机）；知识取 12 条 900 字全文，记忆自动记录 + 「从最近对话提炼」 |
| 内置环境真实导出/导入（可再次安装、自定义目录） | dev, ui | done | `core/dev/DevEnvironment.kt` `exportRecord(destTreeUri)`/`isMuyunEnvArchive`/`importExportedArchive`、`core/dev/LinuxEnv.kt` `markBaseInstalled`、`ui/settings/SettingsEnvScreen.kt` | v0.1.74（未实机）；rootfs+符号链接+标记 v2 包；SAF 自定义导出/导入目录 |


## v0.1.75 追加（2026-12-20，versionCode 76）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 内置环境多选导出（批量真实包到自定义目录） | ui, dev | done | `ui/settings/SettingsEnvScreen.kt`（selectMode/selectedKeys/startBatchExport/SelectCheck） | v0.1.75（未实机）；全选/清空/导出所选(n)；每项一个 环境_*.zip |
| 内置环境多选导入（导入目录批量还原安装） | ui, dev | done | `SettingsEnvScreen.kt`（importArchivesFromDir/doImportOne/importSelected） | v0.1.75（未实机）；弹窗勾选多包 + 全选/清空/导入所选(n) |
| AI 开发输出规范（Qyguifan + 沐云交接融合） | ai, docs | done | `MiaoViewModel.kt` `buildSystemPrompt`「开发输出规范」段 | v0.1.75（未实机）；普通对话不落盘、开发任务建独立文件夹、结构含开发文档/.handoff/、文档写清多选导出/导入 |


## v0.1.76 追加（2026-12-20，versionCode 77）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 待开发 / 未开发 / 未决清单文档 | docs | done | `docs/待开发.md` | v0.1.76（未实机）；完成项移入开发日志后删除 |
| 版本详情滚动裁剪（保留最近 10 版） | docs | done | `docs/开发日志.md`、`docs/功能日志.md`、`docs/开发过程恢复.md` | v0.1.76（未实机）；更早版本压缩为一行历史索引 |
| AI 开发输出规范补充（待开发.md + 裁剪规则） | ai | done | `MiaoViewModel.kt` `buildSystemPrompt` | v0.1.76（未实机） |


## v0.1.77 追加（2026-12-20，versionCode 78）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 工具实时输出（长执行可见动态） | dev, ui | done | `DevEnvironment/DevSandbox/ToolRegistry` + `PhoneControl/ShizukuSupport/PrivilegedShell` `onOutput`、`MiaoViewModel` 进度协程 | v0.1.77（未实机）；env_call/device_shell 逐行回传 |
| 工具行「正在调用工具」+ 执行中动态 | ui | done | `ui/ChatScreen.kt` `DevToolMessage` | v0.1.77（未实机） |
| 状态条去立即读/排队读取 | ui | done | `StreamingStatusPill`（只留阶段+用时） | v0.1.77（未实机） |
| 待发送条右侧立即读/重新编辑/取消 | ui | done | `PendingSendsStrip`/`PendingActionButton`、`MiaoViewModel.promotePendingSend/cancelPendingSend` | v0.1.77（未实机） |
| 引导新增配置 API 教学步 | tutorial | done | `SpotlightTour` `api` 步、`SettingsAiScreen` `settings.ai` 锚点 | v0.1.77（未实机）；共 26 步 |


## v0.1.78 追加（2026-12-20，versionCode 79）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复 Android 环境 env_call 语法错误（无法编译 APK） | dev | done | `core/dev/DevEnvironment.kt` `joinPrelude`、`call`；`DevSandboxTest.joinPrelude_separatesIfBlockFromCommandWithNewline` | v0.1.78（未实机）；prelude `fi` 后强制换行；android 超时 1800s |
| 后台回收保留思考/正文/工具行并可重试 | vm, data | done | `MiaoStore` `encode/decodeMessages(pending)`、`MiaoViewModel` `persistStreamingSoon`/`flushStreamingConversations`/`recoverInterruptedConversations`、`MainActivity.onPause` | v0.1.78（未实机）；0.7s 节流 + 退后台立即落盘 + 启动恢复中断态 |
| 多模态/排队交互修复 | vm, ui | done | `MiaoViewModel` `QueuedSend.images`/`sendMessage`/`promotePendingSend`/队列弹出 `steer=false`；`ChatScreen` 去重预览与 Toast | v0.1.78（未实机）；`turnImages` 每新回合重置 |
| 内置浏览器重定向 SSRF 防护 | dev | done | `core/dev/WebBrowser.kt` `validatePublicUrl`、手动最多 5 跳重定向、仅 http(s) | v0.1.78（未实机） |
| 云控更新包完整性与弹窗去重 | net | done | `WebcatManager.verifyDownloadedApk`/`openUrl`/`enqueueDialogs`、`WebcatConfig/Client` `sha256` | v0.1.78（未实机）；sha256（如下发）+包名+版本号校验 |
| 中文路径单测修复（Gradle test） | build, test | done | `gradle.properties`（移除 daemon `-Dfile.encoding=UTF-8`）、`app/build.gradle.kts` `testOptions` | v0.1.78；`:app:testDebugUnitTest` 8/8 通过 |
| 文档漂移修复 | docs | done | `.handoff/MAP.md` | v0.1.78；移除不存在的清单 `usesCleartextTraffic` 描述 |


## v0.1.79 追加（2026-12-20，versionCode 80）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 超时/取消回收 PRoot 后代进程树（B1） | dev | done | `core/dev/LinuxEnv.kt` `killProcessTree`/`processPidOf` | v0.1.79（未实机）；TERM 宽限 250ms + /proc children 递归 SIGKILL |
| env_call 超时覆盖与省时引导（B2） | dev, ai | done | `DevEnvironment.call(timeoutSec)`/`timeoutAdvice`、`DevSandbox.env_call`、`MiaoViewModel.buildSystemPrompt`、`DevSandboxTest.timeoutAdvice_givesActionableNextSteps` | v0.1.79（未实机）；30~1800s；android 1800/reverse 1200/compile·quick 900/lite 1200 |
| quick-* 兜底收紧与自动清理（B3） | dev | done | `DevEnvironment.ensureQuickFallbackTool`/`autoRepair`/`removeQuickFallback`、`DevSandbox.env_list` | v0.1.79（未实机）；环境就绪/安装中不创建；脚本带 PATH/JAVA_HOME/ANDROID_HOME |
| 旧工具输出折叠（B4） | ai | done | `MiaoViewModel.buildTurns`/`foldOldToolContent` | v0.1.79（未实机）；仅最近 4 条完整 |
| 流式落盘节流 2.5s（B5） | data | done | `MiaoViewModel.persistStreamingSoon` | v0.1.79（未实机）；onPause 仍立即 flush |
| 流式空闲 180s / read 210s（B6） | ai | done | `core/ai/CloudChatService.kt` | v0.1.79（未实机） |
| 重复说明提前停止自动续跑（B7） | ai | done | `MiaoViewModel` `lastAutoBody`/`repeatedAutoCount` | v0.1.79（未实机）；连续复述 2 次即停 |


## v0.1.80 追加（2026-12-21，versionCode 81）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 自检报告工具层修复（二进制读取/run/私有APK/phone_files/失败文案/quick清理） | dev, data | done | `DevSandbox.kt` `looksBinaryFile`/`runInSandbox`/`stagePrivateAppFile`/`phone_files`；`PhoneFileScanner.kt` `scanLock`/`scannedAt`；`DevEnvironment.purgeLegacyQuickFallbacks`；`MiaoViewModel.applyPhoneScanResult`/`maybeAutoRepairToolFailure` | v0.1.80（未实机） |
| AI 输出长按自由选择复制段落 | ui | done | `ChatScreen.kt` `AssistantCard`（`SelectionContainer`）、`MessageBubble` 时间戳长按操作菜单 | v0.1.80（未实机） |
| 去除会话文件夹功能 | ui, vm | done | `MainActivity.kt` `DrawerPanel`/`ConversationActionSheet`/`ConversationItem`；`MiaoViewModel` 删除文件夹方法、`projectOf`/`bind*` 无 ChatFolder | v0.1.80（未实机）；抽屉平整列表 |
| 一次性开发 APP 并交付 APK | dev, ai | done | `DevSandbox.runApkBuildTool`、`ToolRegistry`/`ToolPolicy` `apk_build`、`MiaoViewModel` 提示词与 `DEV_PROJECT_TOOLS` | v0.1.80（未实机）；web/native/scaffold + 离线 aapt2/javac/d8/zipalign/apksigner |
| 输出截断自动续写 / 空正文续跑 / 分段落盘规则 | ai | done | `MiaoViewModel.kt` `continuedByTruncation`/`autoNudge`/`silentAfterTools`（内置）、`buildSystemPrompt` | v0.1.80（未实机） |

## v0.1.81 追加（2026-12-21，versionCode 82）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 任务未完成不结束不交付文件 + 交付策略抽取 | ai, vm | done | `core/ai/TaskDeliveryPolicy.kt`、`MiaoViewModel.kt` 收尾 `willComplete`/`finishAssistant` | v0.1.81（未实机）；APP/应用请求必须构建 APK，未通过校验标红且不挂交付文件/不触发 onTaskDelivered |
| 自由选择复制改为快速双击 + 长按菜单五项 | ui | done | `ChatScreen.kt` `selectingMessageId`/`SelectionModeHint`/`MessageAction.SELECT`、`MessageBubble` `onDoubleClick`、`AssistantCard` 条件 `SelectionContainer` | v0.1.81（未实机）；长按显示复制全文/引用/重新回答/补充内容/选择复制 |
| 第三轮自检报告修复（索引原子/自动重扫/路径分类/列表/搜索） | data, dev, vm | done | `PhoneFileScanner.isIndexHealthy/snapshotFromMeta`、`DevWorkspace.resolveTarget/listFilesInDir`、`DevSandbox` `list_files`/`search_files`/`phone_files`、`MiaoViewModel` 启动重扫同步 | v0.1.81（未实机）；P1-A/P1-3/P2-A/P2-B/P3-A |
| 工具循环重复失败纠偏与完成铁律提示 | ai | done | `MiaoViewModel.kt` `repeatedToolFailures`/`lastToolFailure`、`buildSystemPrompt` | v0.1.81（未实机）；同调用连续失败≥2 提示换参/换工具 |

## v0.1.82 追加（2026-12-21，versionCode 83）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 交付文件严格按成果形态展示（APP 仅可安装 APK / 网页仅 HTML / APK 一键安装） | ai, ui, vm | done | `TaskDeliveryPolicy.deliveryDisplayFiles`、`MiaoViewModel` turnFiles 含 `apk_build` + 补扫 APK + 过滤挂载、`ChatScreen.DeliveredFilesCard`/`installDeliveredFile` | v0.1.82（未实机）；不再把 Java/XML/HTML 源码当应用交付 |
| 第四轮自检修复：search_files 总命中稳定 / 旧版本 APK 提醒 / 临时副本清理 | dev, ai | done | `DevSandbox.searchFilesImpl`（全量 totalHits，limit 仅控展示）、apk/dex 分支版本提醒、`DevWorkspace.cleanupStaleStaging`、`MiaoViewModel` 启动清理与提示词 | v0.1.82（未实机）；P3-N1/P3-B/P3-7 应用侧 |

## v0.1.83 追加（2026-12-23，versionCode 84）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 无 Root Android Termux + proot-distro 部署套件 | dev, deploy | deferred | `scripts/termux/` 已删除 | v0.1.83 引入；v0.1.84 清理（只保留应用内 PRoot 沙箱容器；历史见 git） |

## v0.1.84 追加（2026-12-23，versionCode 85）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 旧容器/沙箱清理：移除 BuiltinShell 与 scripts/termux，终端统一 Alpine 容器 | dev, ui | done | 删除 `core/dev/BuiltinShell.kt`、`scripts/termux/`；重写 `ui/TerminalScreen.kt`；清理 docs/maps | v0.1.84（未实机）；唯一执行链路 LinuxEnv + DevEnvironment + DevSandbox |
| 容器依赖完整性校验（14 项） | build, dev | done | `dev-env.json` `requiredAssets`、`scripts/bootstrap.sh` | v0.1.84；`--verify-assets` 14/14 OK |
| 低功耗/稳定性优化（限幅输出、有界队列、Os.kill、100ms 轮询、TZ/git、充电门控） | dev, build | done | `core/dev/BoundedStream.kt`、`LinuxEnv.kt`、`DevEnvironment.kt`、`BoundedStreamTest.kt` | v0.1.84（未实机）；28/28 单测通过 |

## v0.1.85 追加（2026-12-23，versionCode 86）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复只回一段/不输出就结束会话（任务型续跑） | ai, vm | done | `MiaoViewModel.kt` `devContextBefore`/`looksLikeActionRequest`/`looksLikeActionPreview`/`needsAutoContinue`/空回复与反问续跑 | v0.1.85（未实机）；延续指令/行动预告/空回复/「要我继续吗」均继续驱动工具调用 |
| 修复 md 等文档文件无法交付 | ai, dev, vm | done | `TaskDeliveryPolicy.requiresDocumentProduct`/`isDocFile`/`deliveryIssues` 告警范围/`deliveryDisplayFiles`；`DevSandbox.contentWarningItems`（PROSE_DOC_EXTS）；`MiaoViewModel.collectTurnDeliverables` | v0.1.85（未实机）；文档不误报省略告警，文档请求只展示文档成品，run/env_call 写出的 md/APK 补进交付 |

## v0.1.86 追加（2026-12-23，versionCode 87）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复多轮工具后行动预告被误判完成而结束会话 | ai, vm | done | `core/ai/TurnContinuationPolicy.kt`、`MiaoViewModel.kt`（`pendingStop`/nudge 点名工具） | v0.1.86（未实机）；疑问/否定语境不算完成声明；行动预告用过工具后同样续跑；交给用户建议不续跑 |

## v0.1.87 追加（2026-12-23，versionCode 88）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复手机端 Android 环境构建失败：腾讯云镜像 + ARM 静态 build-tools/platform-tools 替换 | dev, build | done | `DevEnvironment.kt` android 环境安装（`SDK_TEST_BASE_URL`、ARM 工具包 36.0.0/35.0.2/34.0.3 + gh-proxy 回退、覆盖各 build-tools 版本、platform-tools、`aapt2 version` 校验、`verifyCommand`）；`DevSandbox.runApkBuildTool` aapt2/zipalign 探测与 `/opt/android-arm-tools` 回退 | v0.1.87（未实机）；参考 Aiqyll `assets/aiqyll/lib/android-sdk.sh`；arm64 不再 Exec format error |
| 手机端 Gradle 构建 aapt2 覆盖 | dev, build | done | `DevEnvironment.gradleAccelerateStep()`（幂等写入 `android.aapt2FromMavenOverride=<最新 build-tools>/aapt2`） | v0.1.87（未实机）；本地模拟验证幂等 |
| 写入文件/工具条目展开显示实际内容 + 执行加载动画 + 当前工具/思考链 | ui, vm, data | done | `Models.ChatMessage.toolInput`、`MiaoStore` encode/decode、`MiaoViewModel.toolCallInputPreview`/工具消息 `reasoning` 快照、`ChatScreen.DevToolMessage`/`ToolDetailBlock` | v0.1.87（未实机）；写入内容优先于「已写入」状态；执行中 spinner +「写入中/执行中」脉冲；展开显示 AI 当前调用/调用参数/AI 思考链/输出 |
| 移除 @ 旁终止键，终止键统一到发送键位置 | ui | done | `ChatScreen.Composer`（删除独立停止键）、`SendButton`（无输入红色停止；有输入绿色插话，长按停止） | v0.1.87（未实机）；`onStop -> vm.stopGeneration()` |


## v0.1.88 追加（2026-12-23，versionCode 89）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复 APK 解析/安装：AXML 解析器重写 + apk_info 兜底 | dev | done | `ApkInspector.kt`（属性偏移 dataType@+15/data@+16、UTF-8/UTF-16 字符串池、resource map→android:* 属性名、CDATA、诊断；`parseAxmlManifestOnly`） | v0.1.88；单测 `ApkInspectorAxmlTest` 2 项 + 模拟器实测 |
| apk_build 交付前校验 + 禁止手工拼 Manifest 提示 | dev, ai | done | `DevSandbox.runApkBuildTool`（apksigner verify + aapt2 dump badging + package 校验）、`MiaoViewModel.buildSystemPrompt` | v0.1.88；坏包不交付并输出原因 |
| 交付 APK 预校验 + 静默安装 + PackageInstaller 会话安装 | device, ui | done | `ApkInstaller.kt`/`ApkInstallReceiver.kt`、`ChatScreen.installDeliveredFile`、Manifest receiver | v0.1.88；Root/Shizuku：复制 `/data/local/tmp` + `pm install -r -d`，回退 `-S` 流式；普通：PackageInstaller 会话 + 未知来源引导；模拟器验证普通安装成功，静默真机待验 |
| 通知/灵动岛开发进度总结与显示优化 | device, ui, vm | done | `MiaoLiveActivity.kt`（Content.summary、shortCriticalText/SubText/BigText/进度总结）、`MiaoNotificationCenter.notifyTask`（summary/sessionId/强调色）、`MiaoViewModel` live 统计 + `MiaoUiState.liveSummary`、`ChatScreen.StreamingStatusPill` | v0.1.88；模拟器通知内容验证通过 |
| 本地轻量 RAG（知识库检索） | ai | done | `core/ai/KnowledgeRetriever.kt`、`MiaoViewModel.selectKnowledgeForPrompt`、`KnowledgeRetrieverTest` 6 项 | v0.1.88；BM25 + 字符 2-gram 哈希向量余弦 + 时效；非神经网络语义向量 |


## v0.1.89 追加（2026-12-23，versionCode 90）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 消息通知/灵动岛进度游标改为水平向右箭头 | ui, device | done | `res/drawable/ic_notif_arrow_right.xml`、`MiaoLiveActivity` `ProgressStyle.setProgressTrackerIcon` | v0.1.89；Android 16+ 提升通知；替代系统默认斜向纸飞机游标 |
| APK 已生成但交付显示 py 脚本修复 | ai, vm | done | `TaskDeliveryPolicy.deliveryDisplayFiles`（含 apk 只展示 apk）、`MiaoViewModel.findProjectApk` 补进 turnFiles、系统提示禁止诊断脚本当交付 | v0.1.89；单测 `prefersApkOverDiagnosticScriptsOnContinuationTurn` |
| 安装失败原因弹窗（可滚动/可复制）与 APK 交付行一键安装 | ui, device | done | `ApkInstaller.InstallIssue/issue/reportIssue`、`ApkInstallReceiver` 失败上报、`ChatScreen.DeliveredFilesCard` AlertDialog+复制+去设置、APK 行主色安装按钮 | v0.1.89；取消系统安装不弹窗 |


## v0.1.90 追加（2026-12-23，versionCode 91）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 通知/灵动岛进度游标改为带发光效果的圆点 | ui, device | done | `res/drawable/ic_notif_glow_dot.xml`（径向渐变光晕+白芯）、`MiaoLiveActivity` `setProgressTrackerIcon`（删除 `ic_notif_arrow_right.xml`） | v0.1.90；模拟器验证 drawable 可加载；API36/真机灵动岛渲染待验 |
| 上滑离开最新消息显示「回到最新消息」按钮并平滑定位 | ui | done | `ChatScreen` `showJumpToLatest`/`jumpToLatest`、底部浮动 pill、`sendCurrent` 恢复 `followBottom` | v0.1.90；模拟器实测上滑出现、点击回到最新消息并隐藏 |
| 思考过程点击展开/收起并展示完整思考链 | ui | done | `ChatScreen.ReasoningStrip`（expanded/userToggled、active 可展开全文/收起、显式展开收起+字数、结束未手动操作才自动收）、`DevToolMessage` 思考链不截断 | v0.1.90；模拟器实测展开全文含 FULL_CHAIN_END_MARKER、再点收起 |
| 会话标题与项目名按对话内容自动生成/更新 | ai, vm, data | done | `core/ai/ConversationTitler.kt`、`Models.Conversation.titleAuto/projectAuto`、`MiaoStore` 持久化、`DevWorkspace.renameProjectIfEmpty`、`MiaoViewModel.sendMessage`/`renameConversation`/`bindConversationDir`/`ensureDevProject` | v0.1.90；单测 `ConversationTitlerTest`(11) + `DevWorkspaceRenameTest`(3)；示例「开发可以搜索桌面上应用的APP」→「搜索桌面应用APP开发」 |
| 界面状态与交互一致补齐 | ui, vm | done | 发送消息恢复贴底、手动重命名/绑定锁定自动标记、已绑定项目不随意切话题、空项目名自动迁移/有产物保持稳定、回底按钮随跟随状态显隐 | v0.1.90；单测 + 模拟器验证 |


## v0.1.91 追加（2026-12-23，versionCode 92）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 移除 AI 输出/展示/默认配置中的固定称呼前缀 | ai, data, ui | done | `core/ai/ReplyTextSanitizer.kt`（`stripLeadingFriendPrefix`/`sanitizeAssistantReply`/`sanitizeNickname`）、`MiaoViewModel`（流式/落盘/自动提取/系统提示清洗）、`MiaoStore`（旧消息与旧称呼迁移）、`ChatScreen`（显示/菜单预览清洗） | v0.1.91；单测 `ReplyTextSanitizerTest` 5 项；旧默认称呼按未设置处理 |
| 「回到最新消息」按钮默认主题色半透明并随主题切换 | ui | done | `ChatScreen.kt` 浮动按钮（`palette.primary.copy(alpha=0.78f)` + `onPrimary` 文案 + 主色阴影/描边） | v0.1.91；读取 `MiaoColors.current`，主题变化自动重组 |
| 加号附件「提取APK安装包」更名为「安装包」 | ui, docs | done | `ChatScreen.kt`（`AttachmentBottomSheet`/`ApkPickerSheet`/提取提示语）、`assets/docs/guide/chat.md` | v0.1.91；同步更新引用文案 |
| 设置新增「个性」自定义 AI 对用户的称呼 | ui, vm, data, ai | done | `ui/settings/SettingsPersonaScreen.kt`（新增）、`SettingsCenterScreen.kt`「个性」入口、`Screen.SettingsPersona`、`MainActivity` 路由、`MiaoViewModel.setPersonaAlias`/`buildSystemPrompt` 独立注入 | v0.1.91；独立于记忆开关；留空不添加固定称呼；输入框含清空/效果预览 |
| 补齐未完成功能：系统语音输入与回复语音播报 | chat, core, device | done | `ChatScreen.kt`（麦克风按钮 + 识别结果回填、回复下方「语音播报」）、`core/device/MiaoVoice.kt`、`core/ai/VoiceTextPreparer.kt` | v0.1.91；单测 `VoiceTextPreparerTest` 4 项；无可用引擎/识别服务给可读提示 |

## v0.1.92 追加（2026-12-23，versionCode 93）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 运行日志仅记录报错与异常 | tool, ui | done | `core/util/FileLogger.kt`（d/i 只写 Logcat，W/E/CRASH 落盘）、`RunLogScreen.kt` | v0.1.92；参考 Aiqyll 分级；正常发消息等不再记录 |
| 「后台运行与保活」迁入「设备控制与权限」 | ui | done | `ui/BackgroundKeepAliveSection.kt`（新增）、`SettingsPhoneControlScreen.kt`、`SettingsCenterScreen.kt`、`BackgroundTasksScreen.kt` | v0.1.92；保活状态卡与后台模式切换共享复用；设置中心独立入口移除 |
| 语音播报改时间旁小播放键 | ui | done | `ChatScreen.kt`（时间 Row 18dp 播放键，`MiaoVoice.speak`） | v0.1.92；移除回复下大胶囊，与时间垂直对齐 |
| 个性：语音播报声音 / 导入声音 / 默认提示词 | ui, vm, data, core | done | `SettingsPersonaScreen.kt`、`MiaoVoice.kt`（`queryVoices`/导入音频 MediaPlayer）、`Models.PersonaConfig`/`DEFAULT_PERSONA_PROMPT`、`MiaoStore.savePersona`、`MiaoViewModel.setPersonaVoice/importPersonaVoice/clearImportedPersonaVoice/setPersonaPrompt` | v0.1.92；`persona_json` 持久化；导入音频替换 TTS |
| 长按输入框语音输入（移除麦克风按钮） | ui | done | `ChatScreen.kt` `Composer`（`longPressVoice` 非消费监听）/`startVoiceInput` | v0.1.92；长按触发系统识别回填，不影响点击/选词 |
| 修复 run 不支持 sed/管道/多命令 | dev | done | `DevSandbox.kt` `runInSandbox`/`runViaLite` | v0.1.92；自动转交 lite 容器执行，输出限 12000 字 |
| 修复 APK 交付误判（提示词软件开发）自动续跑 12 次 | ai | done | `TaskDeliveryPolicy.kt` `requiresApkProduct` | v0.1.92；去掉软件/程序、收紧应用用法；新增 3 个反例单测 |
| 修复 aapt2 架构不匹配 env_install 不重装 | dev | done | `LinuxEnv.kt` `verifyInstalledFiles`（ELF 架构校验 `elfMachine`/`expectedElfMachine`） | v0.1.92；x86_64 残留时 android 环境判未就绪，env_install 重装 ARM build-tools |
| 运行中「思考中」状态框置顶与回底阈值 | ui | done | `ChatScreen.kt` `StreamingStatusPill`/`showJumpToLatest` | v0.1.92；状态框固定标题「思考中」并位于输入框正上方第一位，回底按钮 200dp 才显示且在其上方 |
| 余额点击显示已消耗、会话总消耗与 DeepSeek 预警充值 | ui, vm, data | done | `Models.Conversation.totalCost/costCurrency`、`FeatureSettings.balanceAlertLow`、`MiaoStore`、`MiaoViewModel.recordUsage/setBalanceAlertLow`、`WhaleBalance.kt`、`SettingsUsageScreen.kt` | v0.1.92；点击气泡切换已消耗；完成后显示本次 -¥x；DeepSeek 低于阈值点击跳 https://platform.deepseek.com/top_up |
| 省 Token | ai | done | `MiaoViewModel.buildSystemPrompt`（知识 6 条×420 字）、`buildTurns`/`foldOldToolContent`（完整最近 3 条，较早 480 字） | v0.1.92 |

## v0.1.93 追加（2026-12-23，versionCode 94）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 回底按钮上滑阈值改 1000dp | ui | done | `ChatScreen.kt` `jumpThresholdPx` | v0.1.93；避免轻微上移出现 |
| 长按余额气泡打开余额设置 | ui, vm | done | `WhaleBalance.kt` 长按 `AlertDialog`（修改预警阈值/关闭）；`SettingsUsageScreen.kt` 同步 | v0.1.93 |
| 语音服务兜底与录音权限 | ui, device | done | `ChatScreen.kt` `startVoiceInput/startSpeechRecognizerDirect`、`AndroidManifest.xml` RECORD_AUDIO | v0.1.93；系统界面→SpeechRecognizer→系统语音设置 |
| 顶栏固定「常规|AI」+ 云端缓存命中率 | ui, ai | done | `MainActivity.ModeSwitch/CloudLocalSwitch`、`CloudProtocols.ChatChunk.Usage.cachedTokens`、`MiaoUiState.cacheHitRate` | v0.1.93；移除 AI·时长变形；运行中显示 `云端 · 缓存 xx%` |
| Token 治理：工具输出压缩 + 上下文窗口 + Prompt Cache + 模型路由 + 工程约束 | ai, dev, vm, data | done | `ToolOutputCondenser.kt`、`ContextWindowPolicy.kt`、`ModelRouter.kt`、`BuildScriptGuard.kt`、`ToolRegistry`、`MiaoViewModel.buildSystemPrompt/buildTurns/sendMessage`、`SettingsAiScreen` | v0.1.93；阈值见开发日志；单测 87/87 |
| 全屏输入长文本滚动 | ui | done | `ChatScreen.kt` `FullScreenInputDialog`（verticalScroll + heightIn 240dp） | v0.1.93 |
| edit_file 别名与 aapt2 架构自动修复 | dev | done | `DevSandbox.editFileImpl/runApkBuildTool`、`DevEnvironment.repairAndroidArmTools` | v0.1.93；命中架构错误自动修 ARM build-tools 并重试一次 |

## v0.1.94 追加（2026-12-23，versionCode 95）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 内置语音识别（系统优先→应用内录音转写） | device, ui, data | done | `core/device/MiaoSpeech.kt`、`SpeechUtils.kt`（新增）、`ChatScreen.kt`、`SettingsPersonaScreen.kt`、`Models.FeatureSettings`、`MiaoStore`、`MiaoViewModel.setSpeechConfig` | v0.1.94；auto/builtin/system；SiliconFlow SenseVoice / OpenAI whisper / Groq；单测 SpeechUtilsTest(4) |
| 语音播报播放中显示停止并可点击停止 | ui, device | done | `MiaoVoice.kt` `playingKey/toggle/stop`、`ChatScreen.MessageBubble` | v0.1.94；时间旁按钮播放/停止切换 |
| 长按输入框不触发自动填充 | ui | done | `MainActivity.onCreate`（importantForAutofill=no）、`ChatScreen.longPressVoice` 消费事件 | v0.1.94 |
| 省 Token：工具输出投影 + 校准预算 + Prompt Cache | ai, dev, ui | done | `ToolOutputCondenser.project`、`ToolRegistry`、`ContextWindowPolicy`、`MiaoViewModel.tokenPerChar/折叠 240`、`CloudProtocols` Anthropic cache_control、`SettingsUsageScreen` 上下文卡片 | v0.1.94；参考 Aiqyll ModelProjection/ModelContextPolicy 与 dsh-Go compact history；单测新增 5 项 |
| 设置同类项归并 + 更多功能去重 | ui | done | `SettingsCenterScreen.kt`（四分区/新入口）、`AllFeaturesScreen.kt`、`MemoryScreen.kt`、`SettingsConversationScreen.kt` | v0.1.94 |

## v0.1.95 追加（2026-12-24，versionCode 96）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 内置本地语音识别（Vosk 离线，不接云端） | device, ui, data | done | `libs/vosk-android-0.3.47.aar`、`libs/jna-5.13.0.aar`、`assets/vosk-model-small-cn-0.22.zip`、`core/device/MiaoSpeech.kt`、`SpeechUtils.kt`、`ChatScreen.kt`、`SettingsPersonaScreen.kt` | v0.1.95；完全离线；首次解压约 68MB；静音断句；单测 SpeechUtilsTest(4) |
| OPPO/真我长按输入框不触发自动填充 | ui | done | `ChatScreen.Composer` 原生 EditText（importantForAutofill=NO + setOnLongClickListener）、`MainActivity` 兜底 | v0.1.95；长按直接本地语音识别 |
| 应用图标更换为 M 标志 | ui | done | `res/mipmap-*/ic_launcher.png`、`ic_launcher_round.png` | v0.1.95 |
| 更多功能与设置归位；移除后台任务入口 | ui | done | `SettingsCenterScreen.kt`、`AllFeaturesScreen.kt` | v0.1.95；内置环境/设备控制/悬浮球/防烧屏/备份恢复/运行日志在更多功能；设置不再重复 |
| 个性三分类（个性/记忆/语音） | ui | done | `SettingsPersonaScreen.kt`（重写）、`MemoryScreen.MemoryContent` | v0.1.95；记忆库与语音设置整合；语音页本地模型解压/清除与 TTS |
| 使用统计分页 | ui | done | `SettingsUsageScreen.kt`（重写） | v0.1.95；概览/用量明细/时长统计/上下文缓存/余额预警 |

## v0.1.96 追加（2026-12-24，versionCode 97）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 输入框首次绑定项目按钮 + 双来源绑定面板 | ui, vm | done | `ui/ChatScreen.kt` `Composer`（右上角按钮，首次对话后显示）、`ui/ProjectBindSheet.kt` `ProjectBindOverlay`、`MainActivity.kt` 侧栏长按入口 | v0.1.96；本地 SAF 沿用现有流程；沙盒新建 + 快选；未实机 |
| 会话项目字段 + 沙盒项目持久化 | data, model | done | `Models.kt` `Conversation.projectDir/projectType/projectName/projectSlug` + `SandboxProject`、`SandboxProjects.kt`、`MiaoStore.kt` `sandbox_projects_json`/`saveSandboxProjects`/会话编解码兼容 | v0.1.96；重启后列表与绑定恢复；单测 `SandboxProjectsTest` 6 项 |
| 沙盒项目新建与一键快选 | vm, ui | done | `MiaoViewModel.createSandboxProject/bindSandboxProject`、`DevWorkspace.requirePublicRoot/existingProjectDirs/createSandboxProjectDir`、`ProjectBindSheet.kt` | v0.1.96；非空/重名校验；slug 仅冲突追加 -2/-3；失败报错不回退；createdAt 倒序 + lastUsedAt 置顶 |
| 工具层当前工作目录（projectDir + projectType） | dev, vm | done | `core/dev/ProjectWorkspace.kt`、`DevWorkspace.resolveLocalProjectRoot`、`DevSandbox.execute(scope)`（write/read/list/make_dir/preview/delete/edit/search/run/apk_*/js_run）、`ToolRegistry.execute` scope、`MiaoViewModel.executeDevCall/buildSystemPrompt` | v0.1.96；sandbox 基准根 Mychangwu/projects/<slug>/；local 绝对路径/SAF；根外绝对路径 outside_workspace 不写入；单测 `ProjectScopedSandboxTest` 8 项 + `ProjectWorkspaceTest` 5 项 |
| 侧栏沙盒项目会话继承 | vm | done | `MiaoViewModel.newConversation` → `SandboxProjects.newConversationInheriting` | v0.1.96；仅 sandbox 继承 projectType/projectSlug/projectDir/projectName，不重复建目录 |

## v0.1.97 追加（2026-12-24，versionCode 98）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 语音输入长按说话松手结束 | ui, device | done | `ui/ChatScreen.kt` `startVoiceInput/finishVoiceInput`、Composer EditText 长按开始 + `setOnTouchListener` ACTION_UP/CANCEL 结束；`core/device/MiaoSpeech.kt` 移除静音/无语音自动结束 | v0.1.97；按住持续录音直到松手或 60s 上限；权限授予后提示重新长按；未实机 |
| 项目绑定按钮仅新会话显示且不与占位文字重叠 | ui, vm | done | `ui/ChatScreen.kt` `showProjectBind = state.messages.isEmpty()`、Composer 独立一行 chip、`ProjectBindOverlay` 占位 `Conversation(0L)`；`MiaoViewModel.bindConversationDir` 支持无会话先建档；侧栏长按入口保持 | v0.1.97；已有对话页面隐藏按钮，改侧栏长按；未实机 |
| 沙盒项目 apk_build 与交付补扫 | dev, vm | done | `core/dev/DevSandbox.kt` `apk_build` scoped 分支 + `runApkBuildTool(scopedBase, scopedProjectName)`、`MiaoViewModel.collectTurnDeliverables(scope)`、`findProjectApk` 沙盒项目根；`ProjectScopedSandboxTest` 新增本地目录拒绝断言 | v0.1.97；仅沙盒项目根可构建（本地目录明确提示暂不支持）；总单测 116/116 |

## v0.1.98 追加（2026-12-24，versionCode 99）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 项目绑定面板返回键收起 | ui | done | `ui/ChatScreen.kt` `BackHandler(enabled = projectSheetOpen)`；`MainActivity.kt` `BackHandler(enabled = bindConv != null)` | v0.1.98；修复输入框面板返回穿透「再按一次返回桌面」、侧栏面板返回无效；模拟器复测通过 |
| 侧栏绑定入口先收抽屉 | ui | done | `MainActivity.kt` `ConversationActionSheet.onBindDir`（`drawerOpen = false`） | v0.1.98；面板不再叠在侧栏之上、遮罩不再断层 |
| 模拟器功能回归（API34 qyra34） | qa | done | 测试项与结果见 `docs/开发日志.md` v0.1.98 | v0.1.98；项目按钮显示/隐藏与不遮挡、SAF 本地绑定/解除、沙盒新建报错与 slug 冲突、快选置顶、侧栏继承、重启/覆盖安装恢复、长按说话松手结束均实测通过，无崩溃；真机未做 |

## v0.1.99 追加（2026-12-24，versionCode 100）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 沙盒新建未授权「去授权」引导 | ui | done | `ui/ProjectBindSheet.kt`（`showGrantEntry`、`isAllFilesPermissionError`、`openAllFilesAccessSettings`、报错行「去授权」按钮） | v0.1.99；复用 `DevWorkspace.needsAllFilesAccess`；仅未授权导致的创建失败显示，空名/重名/已授权不显示；跳转失败显示降级文案不崩溃；模拟器 API34 实测通过 |
| 授权返回面板刷新 | ui | done | `ui/ProjectBindSheet.kt`（`OnAppResume` + `permissionEpoch`/`allFilesGranted`、`grantHint`） | v0.1.99；从系统授权页返回清除过期权限报错、提示「已获得所有文件访问权限，可以重新创建项目了」并隐藏按钮，可正常新建；模拟器实测通过 |
| AI 工具循环任务完成驱动 | ai, vm | done | `core/ai/AgentLoopPolicy.kt`（新增）、`MiaoViewModel.kt`（移除 `DEV_MAX_CALLS=12`/`AGENT_WALL_CLOCK_MS=600s`/`AUTO_CONTINUE_MAX=12` 与中断提示；`truncationContinues` 独立上限；MCP/格式纠正 120 高上限；系统提示改持续执行） | v0.1.99；参考 Aiqyll StatefulAgentWorkflow 与 dsh-Go Agent 循环；单测 `AgentLoopPolicyTest` 6 项；真实模型多步循环未在模拟器实测（无云端 Key） |
| outside_workspace 确认后继续执行 | dev, vm | done | `core/dev/ProjectWorkspace.kt`（`resolve(..., allowOutside)`）、`DevSandbox.kt`（`execute(..., allowOutside)` 全链路透传）、`ToolRegistry.kt`、`ToolPolicy.kt`（标题「访问项目根外路径」）、`MiaoViewModel.kt`（`awaitApproval(titleOverride/detailOverride)`、`executeDevCall` outside 确认后 `allowOutside=true` 重跑） | v0.1.99；拒绝保留失败并提示改用项目内路径；单测 `ProjectWorkspaceTest` +1、`ProjectScopedSandboxTest` +1；确认卡片点击链路未在模拟器实测 |

## v0.2.00 追加（2026-12-24，versionCode 101）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 会话执行中切换/新建对话不中断 | vm, ui | done | `MiaoViewModel.kt`（`MiaoUiState.streamingConversationId`、`newConversation`/`switchConversation`/`startTavernChat` 不再 stop、删除/清空仅影响执行中会话时停止、`sendMessage(targetConvId)` 跨会话排队）、`ChatScreen.kt`（`isCurrentConversationStreaming()` 状态条/留白/发送键/插话提示/待发送过滤）、`MainActivity.kt`、`WhaleBalance.kt`、`Models.kt`（`PendingSend.convId`） | v0.2.00；参考 dsh-Go/Aiqyll 多会话互不取消；模拟器 API34 + 本地流式模拟服务实测通过；未真机 |
| 新对话默认无绑定 | model, vm | done | `core/model/SandboxProjects.kt`（`newConversation`，删除继承与 `isSandboxBound`）、`MiaoViewModel.newConversation` | v0.2.00；不继承上个会话沙盒/本地绑定；模拟器实测新会话字段全空且旧会话绑定保留 |
| 悬浮球气泡美化 | overlay | done | `core/device/overlay/OverlayBubble.kt`（球展开光环/渐变底/拖动缩放；气泡微渐变+主色描边；状态圆点/阶段词/圆形收起键；标题链接卡；自绘圆角渐变进度条+百分比；排版层级/tnum） | v0.2.00；参考 Aiqyll OverlayBubble 结构与 dsh-Go 克制层级规范；未实机截图 |
| 余额显示美化 | ui | done | `ui/WhaleBalance.kt`（`BalanceStatusDot`、胶囊渐变/语义边框/等宽数字、修复消耗副行恒红为语义色、`loading` 呼吸点） | v0.2.00；模拟器截图核对通过 |
| 桌宠显示美化 | ui | done | `ui/WhaleBalance.kt`（地面椭圆投影 Canvas、Crossfade 150ms 动作切换、待机呼吸、y 不钳 0 可跳跃、2dp 间距、台词气泡 14dp 圆角+阴影） | v0.2.00；模拟器截图核对通过 |

## v0.2.01 追加（2026-12-24，versionCode 102）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 顶栏状态胶囊文案 | ui | done | `MainActivity.kt` `CloudLocalSwitch`（运行中拿到 usage 整体显示「缓存命中率 N%」，否则「云端」；按会话读取 `cacheHitRateByConv`） | v0.2.01；不再显示「云端 · 缓存 N%」 |
| AI 开发输出摘要化 | ai, vm | done | `MiaoViewModel.buildSystemPrompt`「输出规范」（结果摘要/关键变更/必要提示；禁止整段贴源码，必要时 ≤15 行）；`ui/AssistantMarkdown.kt` 代码块仍默认折叠 | v0.2.01；避免堆叠大量代码，未真机验收输出观感 |
| 历史 thinking 剔除 | ai | done | `CloudProtocols.kt` `sanitizeTurnsForRequest`/`stripThinkingBlocks`（三家协议请求前剥离思考标签块、丢弃空 assistant）；`MiaoViewModel.buildTurns` 只发 `content` 不发 `reasoning` | v0.2.01；单测 `sanitizeTurnsStripsThinkingBlocksAndDropsEmptyAssistant` |
| 流式推理去重 | ai | done | `CloudProtocols.kt` `StreamState.reasoningField`/`acceptReasoning`、OpenAI Responses 事件锁定、正文 think 块剥离 | v0.2.01；单测 `openAiReasoningDedupes...`、`openAiContentThinkBlock...` |
| 推理预算与思考占比监控 | ai, vm, ui | done | `CloudProtocols.kt`（Anthropic budget_tokens ≤ maxTokens/2；OpenAI reasoning_effort；Usage.thinkingTokens 解析）；`MiaoViewModel`（`lastThinkingTokens/lastRoundOutputTokens` + Cost 日志）；`SettingsUsageScreen.kt` 思考 Token 占比磁贴 | v0.2.01；单测 `usageParsesOutputTokensDetailsThinkingTokens`、`anthropicBudgetTokensCappedByMaxTokens`、`openAiRequestSendsReasoningEffort` |
| 多会话同模型并发开发 | vm, ui | done | `MiaoViewModel.kt`（`chatJobs` 按会话、`streamingConversationIds`、目标会话忙碌判断、per-conv turn 状态/队列/停止、`buildSystemPrompt(convId)`）；`ChatScreen.kt`/`WhaleBalance.kt`/`MainActivity.kt` 用 `isStreamingConversation` | v0.2.01；单 API/单模型可同时跑多个会话；并发行为需真机/模拟器实测 |
| 裸 invoke 工具标签兼容 | dev | done | `core/dev/DevSandbox.kt`（`looksLikeToolInvoke`/`isToolInvokeOpen` 识别无 DSML 包裹的 `<invoke name=...>`；解析执行 + 正文/流式剥离） | v0.2.01；单测 `parseCalls_acceptsPlainInvokeWithoutDsmlWrapper`、`parseCalls_plainInvokeMissingNameStillParsed` |
| env_call 缺 name 兜底 | dev | done | `core/dev/DevSandbox.kt` env_call：缺 name 且带 command 时默认 lite 并注明；系统提示强调必须带 name | v0.2.01；避免截图中的 envc_call 参数错误中断任务 |

## v0.2.02 追加（2026-12-25，versionCode 103）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 修复发消息几秒就结束（BUILTIN_ENV_CALL） | dev, ai | done | `core/dev/DevSandbox.kt`（`findBuiltinEnvCalls`/`parseTagAttributes`/`stripBuiltinEnvCalls`/`trimPartialBuiltinTail`，接入 parseCalls/stripCalls/stripStreamingCalls/hasUnfinishedCall）；`core/ai/TurnContinuationPolicy.kt` 残留标签安全网 | v0.2.02；模拟器 mock SSE 端到端实测解析→审批→执行→续跑 |
| dev_call 占位纠偏 | dev | done | `DevSandbox.resolvePlaceholderCall`（action/type/function_name/tool_id 等同层键）、`inferToolFromArgs`（env_call 形态优先） | v0.2.02；单测覆盖 dev_call + action=env_call |
| 侧滑抽屉仅主页 AI 页 | ui | done | `MainActivity.kt` MiaoRoot 横滑手势 `drawerSwipeAllowed = current is Screen.Chat` | v0.2.02；模拟器实测 AI 页可拉出、设置页不弹出 |
| 余额 Aiqyll 同款卡片 | ui, ai | done | `ui/WhaleBalance.kt`（ProviderBalanceBar 风格收起/展开卡，桌宠头部左侧）；`Models.kt` Balance 增 granted/toppedUp/available；`CloudChatService.kt` DeepSeek 构成解析；`ui/ChatScreen.kt` ComposerTopRow 自然高度 | v0.2.02；模拟器截图核对；真实 DeepSeek 数据待真机 |

## v0.2.03 追加（2026-12-25，versionCode 104）

| 功能 | 域 | 状态 | 位置 | 备注 |
|---|---|---|---|---|
| 原生 function calling 工具调用环境（对齐 Aiqyll） | ai, vm | done | `core/ai/CloudProtocols.kt`（ChatTurn/StreamState/ToolCallAcc/ChatChunk.ToolCall、tools 声明与三家消息/tool 结果回放、流式聚合、配对清理、endChunks）、`core/ai/NativeToolCatalog.kt`（32 工具 Schema、外部 MCP 原生工具、Aiqyll 风格 ToolResult/模型投影）、`CloudChatService.kt`、`Models.kt`+`MiaoStore.kt`、`MiaoViewModel.kt`（nativeTools、原生优先执行、MCP 原生分支、结果投影）、`TurnContinuationPolicy.kt` | v0.2.03；单测 147/147；模拟器 API34 mock SSE 端到端验证请求 tools/tool_choice、分片聚合、tool 结果回放；UI 与交付流程不变；文本 DEV_CALL 兼容回退；未真机 |


## v0.3.00 模块化 Agent Harness（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 单一 ToolDescriptor / BuiltinDescriptors | core/module, core/ai | done | `BuiltinDescriptors.kt`、`NativeToolCatalog.kt`、`ToolPolicy.kt`、`BuiltinDescriptorsTest` | 32 内置工具顺序/描述/Schema 基线一致 |
| 命令级权限 + 硬闸门 | core/module, ui | done | `CommandPolicyEngine.kt`、`ModuleApprovalGate.kt`、`ChatScreen.kt`、`ModulePlatformTest` | AskMode.NONE 不免模块/高危；审批卡隐藏不再询问 |
| /sdcard 默认不绑定 | core/dev, core/module | done | `LinuxEnv.buildProotArgv`、`RuntimePolicy.kt`、设置页挂载选择 | 默认 NONE；LEGACY_RW 二次确认 + 审计 |
| 模块生命周期/校验/持久化/审计/健康 | core/module | done | `ModuleManifest.kt`、`ModulePackageVerifier.kt`、`ModuleStore.kt`、`ModuleRepository.kt`、`ModuleHealthChecker.kt`、`ModuleAuditLog.kt` | 单测覆盖负例、撤销窗口、降级 |
| 模块运行时注册/执行/官方逆向/模板 | core/module, assets | done | `ModuleToolRegistry.kt`、`ModuleToolExecutor.kt`、`HostModuleRuntime.kt`、`assets/modules/official_reverse`、`assets/developer-module-template` | 16 工具自动安装；设置页可导入/启用/停用/卸载 |
| 设备直连路径闸门与执行闸门 | core/device/link, ui | done（核心+设置） | `DevicePathGate.kt`、`ContentTrust.kt`、`SettingsDeviceLinkScreen.kt`、`DeviceLinkAndExecTest` | 绝对路径接入 executeDevCall；授权单 JSON 持久化 |
| 读屏质量门/截图单飞/虚拟屏分档 | core/device/screen | done（纯逻辑） | `ScreenPolicy.kt`、`ScreenPolicyTest` | 尚未替换无障碍服务调用 |
| 执行展示 reducer/diff | core/ai/exec | done（纯逻辑） | `ExecutionUiState.kt`、`DiffSummarizer.kt`、`DeviceLinkAndExecTest` | 尚未接入 ChatScreen Compose |
| 全自动 Run/Segment 状态机 | core/ai/autorun | done（纯逻辑） | `AutoRun.kt`、`AutoRunTest` | 尚未接管真实会话循环 |
| A4 并行调度/循环状态机 | core/ai（文件位于 core/module） | done（纯逻辑+单测） | `AgentLoopRunner.kt`、`ToolBatchScheduler.kt`、`PathLockTable.kt` | ViewModel 主循环尚未替换 |


## v0.3.01 接线轮（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| AutoRun 接管主循环 | core/ai/autorun, MiaoViewModel | done（未真机） | `AutoRunController.kt`、`AutoRunControllerTest`、主循环 `activeAutoRunOf`/`onSegmentReached`/`onModelDone` | 段预算续接、验收门缺口回喂、3 次阻断、预算弹窗、停止继续、启动恢复、持久化 |
| AgentLoopRunner 接入 | MiaoViewModel | done（未真机） | 主循环 `loopState` 步数/墙钟/模块调用/打转；`AgentLoopRunnerTest` | 段界不杀任务 |
| ToolBatchScheduler 并行只读 | MiaoViewModel | done（未真机） | `precomputed` 批预执行 + `ToolBatchScheduler`/`PathLockTable` | 仅只读+无需审批+非模块 ≥2 个 |
| 执行展示 | core/ai/exec, ui/exec, ChatScreen | partial | `ExecListBuilder.kt`、`ExecUi.kt`、`ExecListBuilderTest`、`MiaoStore.EXEC_OVERRIDES` | 已完成整轮折叠/工具分组/差异卡/决策卡/展开覆盖持久化；未做瞬时状态行/思考耗时/审批前缀/Overlay 单一源 |
| 读屏闸门 | core/device | done（逻辑） | `MiaoAccessibilityService.screenshot/dumpNodes`、`PhoneAgent.backgroundReadDenied/snapshotOf` | 截图单飞、密码掩码、质量门提示、后台读屏默认关闭/敏感页暂停 |
| D16 历史轮默认折叠 | — | 按默认实现，待用户裁决 | `ExecutionUiState.isTurnExpanded` | 当前：运行轮展开、结束后收起 |
| L2 真虚拟屏 | — | 未实现/受阻 | — | 需 Android 14+ 真机 + Shizuku UserService/Root 探针 |


## v0.3.02 执行体验与审批补全（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 重试/换 Key/压缩瞬时状态行 | core/ai, core/ai/exec, ui/exec, ChatScreen | done（未真机） | `CloudChatService.stream/streamOnce`、`ExecutionUiState.TransientStatus/TransientAdded/TurnFinished 清空`、`ExecUi.kt TransientStatusRow`、`ApprovalAndExecStateTest` | 未产出内容前失败退避重试 ≤2；Key #N→#N+1；压缩每轮一次；不落库 |
| 思考耗时 | core/ai/exec, ViewModel, ChatScreen | done（未真机） | `ReasoningTimer/ReasoningStarted/ReasoningStopped`、`ReasoningStrip(elapsedMs)`、`ApprovalAndExecStateTest` | 正文开始或轮结束停表 |
| 审批面板三键与前缀记忆 | core/ai/ApprovalMemory, ViewModel, ChatScreen | done（未真机） | `ApprovalMemory.kt`、`PendingApproval.prefixPattern`、`InlineApprovalCard`、`ApprovalAndExecStateTest` | 仅会话内记忆；硬闸门无始终允许；滚动淡化 0.4 |
| 工具行展开态持久化 | ChatScreen, execution overrides | done | `DevToolMessage(expanded/onToggleExpand)`、`vm.toggleExecTool`、`exec_overrides_v1` | 思考展开态尚未接入 |
| OverlayFeed/LiveActivity 单一数据源 | — | 未完成 | — | 仍由 publishLive/onPhase 驱动 |


## v0.3.03 硬闸门默认同意（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 硬闸门默认同意（会话级开关） | core/dev, ViewModel, ChatScreen | done（未真机） | `HardGateConsentRegistry.kt`、`HardGateConsentRegistryTest`、`MiaoViewModel.setHardGateAutoApprove/allowHardGateForSession/awaitApproval`、`HardGateConsentChip` + 审批卡「本会话始终允许」 | 仅内存、按 conversationId 隔离；关闭/删除/清空/清空全部/重启恢复原拦截；仅 hardGate 自动放行；开启时联动放行本会话挂起审批 |
| 同批同模块合并确认卡片 | core/module（SessionApprovalGate.requestBatchApproval） | 未接线 | — | 主循环仍逐条确认 |


## v0.3.04 未完成功能补齐（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 同批同模块同风险合并确认卡片 | core/module, ViewModel | done（未真机） | `ModuleToolDispatch.dispatch(preApproval)`、主循环 `modulePreApprovals`、`ModulePlatformTest.dispatch_pre_approval_*` | 2..5 合并一次批准；>5/单条逐条；预审批只覆盖 ASK，DENY/路径守卫/审计逐条执行 |
| 执行投影单一数据源 | core/ai/exec, ViewModel | done（未真机） | `ExecutionProjection.kt`、`ExecutionProjectionTest`、`syncLiveFromExec`、`publishLive` 只留提示、MCP 补 Tool 事件 | `OverlayFeed.onPhase` 与 `MiaoLiveActivity.Content` 由 ExecutionUiState/TurnSummary 派生；终止态仍由 finally 收口 |
| 思考展开态持久化 | ChatScreen, execution overrides | done | `ReasoningStrip(expandedOverride/onToggleExpanded)`、`vm.toggleExecReasoning`、`exec_overrides_v1` | 有覆盖时流式结束不强制收起；无覆盖保持原行为 |
| 审批前缀/硬闸门默认同意跨会话落盘 | — | 待确认 | — | 当前会话内内存态 |


## v0.3.05 界面交互精简（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 硬闸门开关移入左下角菜单 | ChatScreen | done（未真机） | `AskModeChip` 菜单「硬闸门默认同意」开关项 + 模式胶囊状态点；移除 `HardGateConsentChip` | 无会话时禁用；逻辑沿用 ViewModel `setHardGateAutoApprove` |
| 思考链/工具行精简 | ChatScreen | done（未真机） | `MessageBubble` 正文为空隐藏时间；LazyColumn `spacedBy(6.dp)`；`DevToolMessage` 通用标题 | 具体工具/参数/差异仅在展开后显示 |
| 报错日志优先 | ChatScreen | done（未真机） | `DevToolMessage` 折叠态红色报错卡（`extractErrorOnly` 前 6 行 + 复制）+ 展开态报错置顶 | 报错时不再重复底部输出块 |
| 余额胶囊/详情面板/思考框余额 | WhaleBalance, ChatScreen | done（未真机） | `BalanceCapsule`、`BalanceDetailPanel`、`StreamingStatusPill` 余额行；移除 `ComposerTopRow` 使用 | 旧 `WhaleBalanceBar` 组件保留未引用 |


## v0.3.06 余额形态融合与执行过渡动画（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 余额胶囊→卡片形态融合 | WhaleBalance, ChatScreen | done（未真机） | `BalanceMorphCard`（圆角/阴影/描边/内边距动画 + animateContentSize + 头部 Crossfade + 状态点脉动连续） | 展开/收起为同一容器形变；旧 `BalanceCapsule`/`BalanceDetailPanel` 已移除 |
| 运行中余额融进思考框（水滴按钮） | WhaleBalance, ChatScreen | done（未真机） | `DropletBalanceButton`（水滴形/高光呼吸/spring 落入）、`balanceAbsorbed` 时胶囊 scaleOut 吸收、`StreamingStatusPill` 左右布局 | 左：阶段+工具进度+已思考时间；右：水滴余额；点击剩余↔已消耗切换，再点恢复 |
| 执行输出过渡动画 | ChatScreen | done（未真机） | `ExecItemEnter`、`animateItem`+`animateContentSize`、AssistantCard 正文 AnimatedVisibility、思考框 AnimatedVisibility、移除纯思考提前 return | 消除思考链/工具调用突然出现的割裂感 |


## v0.3.07 三档模式与流水动画（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 三档模式 默认/计划/危险 | core/dev, ViewModel, ChatScreen | done（未真机） | `ToolPolicy.AskMode`（RISK/PLAN/NONE）、`needsApproval`、`HardGatePolicy`、`AskModePolicyTest`、`MiaoStore` 旧 all→plan | 危险=全部工具调用默认同意无需询问；默认/计划=硬闸门/风险/外部 MCP 弹窗；计划模式提示词先计划再输出 |
| 移除硬闸门独立开关/注册表 | ViewModel, ChatScreen | done | 删除 `HardGateConsentRegistry.kt` 与测试；移除菜单开关、审批卡「本会话始终允许」 | 「危险」模式承接原默认同意语义（全局模式） |
| 余额卡片收起水流回胶囊 | WhaleBalance | done（未真机） | `BalanceMorphCard` flow 动画（右上角锚定压扁回弹 + 水带 drawWithContent + animateContentSize TopEnd + 详情 shrinkTowards Top） | 展开反向从胶囊向左铺开 |
| 思考框左右展开/收缩 | ChatScreen | done（未真机） | `expandHorizontally(expandFrom = End)` / `shrinkHorizontally(shrinkTowards = End)` | 运行中从余额位置向左展开，结束从左向右收缩 |
| D19 同款持续执行 | core/ai/autorun | done | `AutoRunConfig.MAX_SEGMENTS_PER_RUN=0`、`MAX_TASK_WALL_MS=0L`、`onSegmentReached` >0 才检查、`AutoRunControllerTest` 新增 30 段持续执行用例 | 与 Aiqyll/dsh-Go 同款：无任务级硬预算；段内软配额到顶仅检查点续接 |
| D16 保持现状 / L2 后期再做 | 文档 | 已裁决 | `开发文档/09` D16/D14/D19、`开发文档/15 §4/§9` | L2 暂缓立项 |


## v0.3.08 余额水球收起与执行态动画（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 余额收起水球掉落回胶囊 | ui/BalanceCollapseBurst, ChatScreen | done（未真机） | `BalanceCollapseBurst.kt`（1500ms 三阶段 + 随机参数 + 尾随水滴 + easeOutBack 弹回 + 末尾交叉淡入）、`startBalanceCollapse`/`balanceRevealAlpha`/坐标采集 | 点击收起整卡四周收缩成球 → 随机下落 → 弹回胶囊位 → 压扁成胶囊 |
| 思考框慢速连贯左向展开 | ChatScreen | done（未真机） | `expandHorizontally(560ms Standard, End)` + `fadeIn(420ms)`；退出 `shrinkHorizontally(420ms, End)`；胶囊吸收 `scaleOut(480ms)` | 从余额位置向左展开，结束从左向右收缩 |
| 思考框内淡化胶囊 | WhaleBalance | done（未真机） | `DropletBalanceButton` 重写为淡胶囊（状态点 + 胶囊文案；55% 背景、22% 描边、0.78 透明度、无阴影；点击切换剩余↔已消耗） | 沿用原胶囊样式 |
| 仅执行态动画 + 从右向左插入 | ChatScreen | done（未真机） | 列表项 `animateItem`/`animateContentSize`/`ExecItemEnter` 以 `convStreaming` 为条件；`ExecItemEnter` translationX 56dp→0 + 淡入 340ms；`animateTransitions` 透传 AssistantCard/DevToolMessage/ReasoningStrip（非执行态 Enter/ExitTransition.None + tween(0) + 关闭 animateContentSize） | 历史查看/切换会话无动画 |


## v0.3.09 水球/Q 弹、思考与代码分明、壁纸可读性（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 纯白 Q 弹水球收起 | ui/BalanceCollapseBurst | done（未真机） | `BalanceCollapseBurst.kt`（15dp 半径纯白球、无尾随小球、落点 `h - rBall - 2dp` 输入框上方、压扁→26dp 小跳→再压扁、压扁横向展开成 82×37dp 胶囊交叉淡入，1250ms） | 落点/弹跳/变胶囊连续 |
| 思考 vs 代码分明 | ui/ChatScreen, ui/AssistantMarkdown | done（未真机） | `ReasoningStrip` 浅主题色面板 + 左竖条 + 「思考过程 · 推理」标签；`AssistantMarkdown` 深色代码卡片（`</>` 徽标、代码·语言·行数·字数、等宽浅字、左侧强调条）；行内代码药丸底 | 视觉语言完全区分 |
| 壁纸下文字可读 | core/ui/Wallpaper, ChatScreen | done | `WallpaperVeil` guardMin 0.58/0.48 + 顶底渐强；`ChatScreen` 壁纸启用叠页面色薄纱（0.72/0.58/0.72） | 壁纸仍可见 |
| 间距收紧 | ChatScreen, AssistantMarkdown | done | LazyColumn 2dp、AssistantCard/DevToolMessage 2dp、ReasoningStrip 纵向 2dp、Markdown 块 2dp | 新旧输出衔接更紧凑 |
| 回到最新消息置顶缩小 | ChatScreen | done（未真机） | root 最上层 TopCenter + statusBarsPadding + top 66dp，10sp/12dp 图标，8×4 内边距 | 顶部居中 |


## v0.3.10 顶部半透明、卡顿修复、水球直落回弹、思考框流畅度（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 顶部栏半透明协调 | MainActivity | done（未真机） | 移除 `pageLayer` 整页录制与 `BlurEffect(46)`；`TopBarFrostedBackdrop` 改 bgTop 同色半透明竖向渐变（0.82/0.54/0.20/0，壁纸 0.78/0.48） | 透出下方内容且无隔离硬边 |
| 全局卡顿修复 | MiaoViewModel, MainActivity, WhaleBalance, ChatScreen | done（未真机） | `persist` 使用 `withContext(Dispatchers.IO)`；移除整页离屏录制/模糊；`BalanceMorphCard` 固定阴影 6dp + 仅外层 animateContentSize 驱动高度 + 详情仅淡入淡出；`DropletBalanceButton` 去独立缩放/透明度入场与 animateContentSize | 新建会话/余额弹窗/思考框/输入框 |
| 水球直落回弹 | ui/BalanceCollapseBurst | done（未真机） | 去随机摆动/漂移；卡片向余额位置收缩成 15dp 纯白球 → 沿竖线直直下落 → 压扁弹起 22dp 一次 → 落回压扁横向展开成胶囊交叉淡入（约 1220ms） | 直上直下后变回胶囊 |
| 思考框展开流畅度 | ChatScreen, WhaleBalance | done（未真机） | 思考框进入 `fadeIn(380)+expandHorizontally(500, End)`、退出 `fadeOut(240)+shrinkHorizontally(380, End)`；余额退场 `fadeOut(420)+scaleOut(0.34, 460)` | 与思考框展开同步衔接 |


## v0.3.11 动画恢复与卡顿治理、深色水球、顶栏磨砂、同步遮罩、工作台手势（2026-12-28）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 余额展开/入场动画恢复且不卡顿 | WhaleBalance, ChatScreen | done（未真机） | `BalanceMorphCard` flow 在 graphicsLayer/drawWithContent 读圆角/阴影/边框/水带；恢复详情 expandVertically、胶囊弹性入场、淡胶囊 460ms 入场；`BalanceStatusDot` 绘制阶段读 alpha；`ChatGeometry` + `TourAnchors` 不再每帧写 Snapshot；展开 520ms 后才刷新余额 | 消除每帧重组/逐帧阴影/重复状态写入 |
| 深色模式水球跟随主题 | BalanceCollapseBurst | done（未真机） | 球与胶囊填充 `palette.surface`（浅纯白/深色 surface），rimColor/shadowColor 随 isDark 调整 | 不再固定白色 |
| 顶部 dsh-Go 渐变磨砂 | MainActivity | done（未真机） | 顶部录制约 status+88dp 小条 GraphicsLayer，羽化带 30dp 局部 BlurEffect(9dp) + bgTop 0.94→透明渐变 | 非整页/全屏模糊 |
| 加号弹层整屏同步变暗 | SheetDimState, MainActivity, ChatScreen | done（未真机） | `SheetDimState.visible` Compose state；打开/关闭同步写入；附件遮罩去淡入即时出现；顶栏直接读取状态 | 同一帧整屏变暗无延迟 |
| 工作台手势仅聊天主页 | MainActivity | done | 右滑增加 `current is Screen.Chat` 判断（左滑抽屉同） | 其他页面不可滑出 |


## v0.3.12 遮罩衔接、空白会话、去长按语音、纯白外观、云端分层路由、余额修正（2026-12-31）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 加号弹层黑条带修复 | MainActivity | done（未真机） | 顶栏遮罩高度 `64.dp+statusTop`（去掉 +16dp），与页面遮罩 64dp 精确衔接 | 不再叠加变黑 |
| 空白会话新建 | MiaoViewModel | done | `newConversation` 移除早退；空白会话替换新建并 toast「已开始新对话」 | 不再提示已在新对话中 |
| 移除长按输入框语音 | ChatScreen | done | 删除 EditText 长按/触摸语音回调与 `onVoice/onVoiceEnd` 透传，hint 去除长按说话 | 长按恢复选词 |
| 纯白外观 | Theme, Components | done | `MiaoPalettes.white`（bgTop/bgBottom 纯白）；`MiaoBackground` 纯白预设纯色底不画光晕 | 外观 → 配色预设 → 纯白 |
| 分层路由选云端模型 | SettingsAiScreen, ViewModel, Models, Store, ModelRouter | done（未真机） | `modelRouteSimpleProvider` 持久化；路由卡列出已配置供应商子模型点选；`configForCloudModel` 构建目标请求配置；移除本地模型文案 | 可跨供应商/同配置多个子模型 |
| 同 API 多子模型添加 | SettingsProviderEditScreen | done（未真机） | 手动添加模型支持逗号/空格/换行批量解析加入同一供应商 | 配合拉取模型「全部添加」 |
| 余额显示修正 | CloudChatService, ViewModel, WhaleBalance | done（未真机） | `balanceOwnerKey` 归属校验+切换会话刷新；DeepSeek 优先 CNY；`spentText`/`totalSpentLabel` 按 usageRecords 汇总全部累计消耗 | 修复串显/币种/累计消耗 |


## v0.3.13 架构分层解耦与依赖守卫（2026-12-31）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 架构分层规范 | docs | done | `docs/架构分层与依赖规范.md` | App → Presentation → Platform/Domain → Foundation |
| 基础层解耦 | core.model / core.util | done | `CloudProvider`、`DevToolResult` → core.model；`ReplyTextSanitizer`、`ToolOutputCondenser` → core.util | core.model/util 零项目依赖 |
| 工具元数据下沉 | core.dev / core.ai / core.module | done | 新增 `core/dev/BuiltinToolSchemas.kt`；`NativeToolCatalog` 与 `BuiltinDescriptors` 改引用 | 消除 module→ai 与 ai↔module 环 |
| 展示层边界 | ui.nav / ui.common / core.ui | done | `Screen`→`ui/nav`，`OnAppResume`→`core.ui`，`MemoryScreen`/`BackgroundKeepAliveSection`→`ui.common` | 消除 ui↔ui.settings 等 |
| 依赖守卫 | scripts, test | done | `scripts/check_architecture.py`（0 违规）、`ArchitectureDependencyTest`（4 条，207/207 通过） | 183 文件 / 924 跨包引用 |


## v0.3.14 键盘返回守卫、AI 安装 Skills/工具、GitHub 完整上传、余额消耗口径（2027-01-01）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 键盘优先返回键 | ui/common/BackGuards | done（未真机） | `AppBackHandler`（IME 可见禁用）+ `ImeBackGuard`（唯一收键盘）；全部页面返回改 AppBackHandler | 键盘打开只收键盘，不清空/不退页 |
| 编辑草稿保护 | ViewModel, SettingsSkills, SettingsMcp, EditorScreen | done | 内存 `saveFormDraft/formDraft/clearFormDraft`；技能/插件与 MCP 编辑恢复草稿；笔记硬件返回先保存 | 见 `docs/键盘返回与草稿保护规范.md` |
| 聊天附件落盘 | ChatScreen | done | `saveAttachmentToWorkspace` → 工作区 `附件/<原名>`，`PendingAttachment.savedPath`，消息附路径与安装提示 | 修复 AI 找不到 zip 附件 |
| AI 安装 Skills/工具 | core.dev, core.skill, ViewModel | done（未真机） | 新增 `skill_install` 工具（zip/md/目录/content；模块 zip→moduleRepo.installFromZip）；`SkillImport.fromPath/fromText`；`SkillImportTest` 4 条 | 自动导入启用，无需读包内内容 |
| GitHub 完整上传 | scripts, .handoff | done | `scripts/push_github.sh`（add -A、push、HEAD 校验、洁净检查）；补传 开发文档/ 与 memory 日志 | 避免选择性 add 漏传 |
| 余额消耗口径 | WhaleBalance | done | 已耗/累计消耗取 usageRecords 汇总；剩余余额取官网；无官网余额也可切看软件累计消耗 | 软件消耗 vs 官网余额分离 |


## v0.3.15 返回键收键盘重写、结果摘要常显脱离步骤、Aiqyll 展示对齐（2027-01-01）

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| 返回键只收键盘/不退页/不丢草稿 | core.util, ui.common | done（未真机） | `BackRegistry`（LIFO 纯 Kotlin 栈）+ `ImeBackGuard`（Activity 唯一始终启用回调，动态 IME 检测 + IMM/WindowInsetsController 收起）+ `AppDialogBackGuard`（输入类 Dialog `dismissOnBackPress=false, decorFitsSystemWindows=false`） | `BackRegistryTest` 3 条 |
| 执行成功后结果摘要常显 | core.ai.exec, ui.exec, ui | done（未真机） | `ExecListBuilder` 结果候选忽略遗留 pending；`ExecItem.Message.part` FULL/REASONING_ONLY/CONTENT_ONLY；结果始终在 `TurnHeader` 之后常显 | 修复折叠隐藏最终答复 |
| 结果归属步骤之外 | core.ai.exec, ui | done（未真机） | 结果思考链/技能行抽为 REASONING_ONLY 过程项进步骤；正文/交付文件 CONTENT_ONLY 常显；纯问答无空步骤头 | 对齐 Aiqyll buildChatItems 规则 |
| 折叠头/分组头 Aiqyll 化 | ui.exec | done（未真机） | 去卡片底色改轻量单行 + 旋转箭头；运行中呼吸 | — |
| 技能/计划/Grill Me. 提问答复常显 | core.ai.exec | done | 结果=最后一条有可见正文助手消息，折叠步骤不再隐藏提问 | 保留提问式体验 |


## v0.4.0 余额/预警/附件多选/执行操作/断网续传/路径/文案（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 余额展示统一 | CostEstimator, WhaleBalance, Models, CloudChatService | done（未真机） | `formatCost` 两位小数；`todayCost`；`TurnCost.ts`；`Balance.totalSpent`；`BalanceMorphCard` 面板官方总消耗/今日累计/本次会话，胶囊 5s 会话提示 + 切换重置 |
| 余额预警重做 | WhaleBalance, SettingsUsageScreen | done（未真机） | 捷径档位 + 校验 + 450ms 防抖；轻量「预警」标；精简展示 |
| 执行 footer/失败操作 | ExecListBuilder, ExecUi, ChatScreen | done（未真机） | `ResultFooter` + `ResultFooterRow` 总耗时/复制；继续/重新对话/复制错误按钮；连续纯思考合并；间距收紧 |
| 附件多选与遮罩 | ChatScreen, MainActivity, Settings* | done（未真机） | PickMultipleVisualMedia / OpenMultipleDocuments / APK 多选；队列汇总/清空/限制；遮罩统一 0x52101420 + 160ms 同步渐变 |
| APK/路径修复 | UserPath, DevSandbox | done | 路径规范化 + projects 映射 + 精简报错 + 私有复制命令；`UserPathTest` |
| 断网续传与静默容忍 | NetworkStatus, StreamRecovery, CloudChatService | done（未真机） | 可重试分类 + 退避抖动 + 网络等待 + 流式续传前缀去重 + 600s idle；`CostAndRecoveryTest` |
| 路由失败回退 | MiaoViewModel, SettingsAiScreen | done（未真机） | 轻量模型失败回退当前模型 + 轻量提示；文案精简 |
| Grill Me. 内置技能 | MiaoViewModel | done | id=105 默认技能 + 老用户补齐；逐项提问/确认；结果常显 |
| 上下文摘要分层 | ContextWindowPolicy | done | 目标/决策/待完成/报错/文件去重摘要 |
| 文案规范 | ui, MainActivity, ViewModel | done | 用户可见 Skills→技能、Root→root；搜索关键词保留 |


## v0.4.1 上下文超限自愈、代际校验、重试操作、通知阶段（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 上下文超限自愈 | ContextWindowPolicy, StreamRecovery, ViewModel | done（未单测真机） | 字符估算含 toolModelResult/toolResultJson/toolOutput；aggressive 压缩；isContextOverflow 自动重发 ≤2 次；ContextWindowPolicyTest 2 条 + CostAndRecoveryTest 1 条 |
| 轮次代际校验 | ViewModel | done | activeTurnGen + chunks.collect 校验 + finally 清理 |
| 提示去重 | ViewModel | done | 未完整结束提示若已含不重复追加 |
| 重试手动操作 | StreamRecovery, CloudChatService, ExecUi, ChatScreen | done | StreamRetrySignal + 退避竞争等待；状态行「立即重试/取消」；断网文案 |
| 通知阶段 + 自启动 | MiaoBackgroundServices, ViewModel, BackgroundKeepAliveSection | done | updateRunningNotification/updateRunningPhase；openAutoStartSettings 厂商列表 |
| 今日累计消耗 | SettingsUsageScreen | done | 新增 UsageTile「今日累计消耗」 |
| 开发计划与验证清单 | docs | done | docs/开发计划-v0.4.1.md、docs/真机验证清单-v0.4.1.md |

| 文档单源化 | docs | done | `docs/开发进展与计划.md`（已完成内容+完成度+计划+验证清单）；删除 开发计划-v0.4.1 / 真机验证清单-v0.4.0 / 真机验证清单-v0.4.1 / 待开发 |
| 发布说明强制同步 | scripts, docs | done | `scripts/release_github.sh`（create/edit --notes-file + 单 APK + 清旧 tag）；`docs/发布说明.md`；v0.4.1 Release 已补写 |


## v0.4.2 报错一键修复、命中模型展示、瞬时状态去重（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 报错一键修复入口 | core.util, ui | done（未真机） | `FixCommand.extractShellCommand/needsPermissionAction`；报错卡「复制修复命令 / 去授权」；FixCommandTest 3 条 |
| 本轮命中模型展示 | core.ai, ViewModel, ui.exec | done（未真机） | `ModelRouter.decisionLabel`；`lastRouteLabel`；`ResultFooterRow(modelLabel)`；测试 1 条 |
| 瞬时状态去重 | core.ai.exec | done | `TransientAdded` 同类保留最新、上限 8；测试 1 条 |


## v0.4.3 独立重试、附件队列管理、拍照/文件夹统一上限（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 独立「重试」 | ViewModel, ui | done（未真机） | `retryFailedTurn` 走 `resumePrompt` 保留上下文；错误操作条「继续 / 重试 / 重新对话 / 复制错误」 |
| 附件队列管理 | ui | done（未真机） | `Composer` 管理模式全选/批量移除；`AttachmentChip` 选中态；`onRemoveAttachments` |
| 拍照/文件夹统一上限 | ui | done | 相机连拍与文件夹改走 `appendAttachments`（24 项 / 80MB），照片计字节 |


## v0.4.4 切换模型、检查设备、技能调用审计（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 失败/中断切换模型 | ui | done（未真机） | `modelSwitchOpen` 弹窗 + 错误操作条「切换模型」；复用 `selectProviderModel` |
| 报错检查设备 | core.util, ui | done（未真机） | `FixCommand.needsDeviceCheck`；「检查设备」显示无障碍/Shizuku/所有文件访问/root |
| 技能调用审计 | core.skill, ViewModel, settings | done | `SkillAuditLog` TSV 200 条；`finishAssistant` 记录；技能页最近 3 次；`SkillAuditLogTest` 3 条 |


## v0.4.5 轮次状态机、上下文增量摘要、附件读取进度（2027-01-01）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 轮次状态机 | core.ai, ViewModel | done（未真机） | `TurnPhaseMachine` 阶段/事件/原子转换/终态忽略；VM 接入通知阶段与主流程；`TurnPhaseMachineTest` 4 条 |
| 上下文增量摘要 | core.ai, ViewModel | done | `ContextWindowPolicy.SummaryCache` 复用前缀 + 增量合并；VM 按会话缓存；测试 +1 |
| 附件读取进度 | ui | done（未真机） | `attachmentBusy` + Composer 进度文案（相册/文件/文件夹/拍照） |


## v0.4.6 上下文压缩修复、占用真实化、思考链合并、卡顿修复、附件失败重试（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 单轮上下文压缩与硬裁剪 | core.ai | done | `ContextWindowPolicy.plan` 不再要求早期历史非空；`charBudgetTrim/clipMessage` 裁剪超长最新消息；`ContextWindowPolicyTest` +2 |
| 上下文占用真实化 | core.ai, ViewModel, ui | done（未真机） | `ContextUsage`/`MiaoUiState.contextUsage`；工作台与使用统计显示本轮实际发送占用 + 已压缩条数 |
| 压缩提示不并发操作 | core.ai.exec, ui | done（未真机） | `ExecutionEvent.CompactionCleared`；`ToolStarted`/首片输出清除 Compaction；`ApprovalAndExecStateTest` +1 |
| 同轮思考链合并 | core.ai.exec | done | `ExecListBuilder.mergeReasoning` 跨工具合并且含结果思考；`ExecListBuilderTest` +1 |
| 启动与运行时卡顿修复 | app, core.net, ViewModel | done（未真机） | `MiaoApp` 元数据解析移出主线程；`WebcatManager.coldStart` 统计入 IO；VM 启动任务延时 1500ms 错峰；`flushStreamUi` 70ms 节流 |
| 附件读取失败重试 | ui | done（未真机） | `AttachmentRetry` + `importAlbumUris/importDocumentUris/importFolderUri`；Composer「N 项读取失败 · 点击重试」 |

## v0.4.7 数据持久化防护、API 配置即时生效、工具记录持久化与收纳（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 数据丢失防护（损坏备份/容错/只读保护） | core.data, ViewModel | done（未真机） | `MiaoPrefsRecovery`+`ReplaceFileCorruptionHandler`；`decode*` 单条容错+原文备份；`storeLoadFailed` 只读保护与 loaded 门控 |
| 落盘字段封顶防 OOM | core.data | done | `capPersistText` 12 万字符上限（带标记） |
| API 配置保存即生效 | core.ai, ViewModel | done | `ProviderConfigSync.resolveActiveAfterSave/pruneStaleOverrides`；`ProviderConfigSyncTest` 3 条 |
| 工具记录立即落盘 | ViewModel | done | `persistConversationsNow`；`appendMessage/updateMessage` 工具状态跃迁触发；MCP 行 pending/error |
| 重启还原执行状态（工具收纳展示） | core.ai.exec | done | `ExecStateHydrator.hydrate`；`ExecStateHydratorTest` 3 条（轮次/分组/展开工具行/保留 live 状态） |

## v0.4.8 思考耗时聚合、APK 交付修复、动效优化、B1/B2/B5（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 思考总耗时聚合 | core.ai.exec, ui | done（未真机） | `ExecItem.Message.reasoningElapsedMs`；`ExecListBuilder` 累加；`ExecListBuilderTest` +1 |
| APK 交付修复 | ViewModel, core.ai | done（未真机） | 收尾补扫前置且不依赖旧标记；`isApkProductOutput` 中文/大小写兼容；`TaskDeliveryPolicyTest` +1 |
| 展开动效性能优化 | ui | done（未真机） | 去列表项 `animateContentSize`、去思考/工具行双层布局动画、补 `contentType` |
| Bug B1/B2/B5 | core.ai, ViewModel | done | 状态码词边界；零预算裁剪；重试校验；测试 +2 |

## v0.4.9 思考链分段、正文段常显、工具组预览、余额修复、B10 接线（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 思考链分段（≤4 段/条） | core.ai.exec | done（未真机） | `REASONING_CHAIN_MAX_SEGMENTS`；`ExecListBuilderTest.reasoning_chains_split_after_max_segments` |
| 中间重要正文段常显 | core.ai.exec | done（未真机） | `HIGHLIGHT_MIN_CHARS`/`highlightIds`；`substantive_intermediate_content_is_shown_even_when_collapsed` |
| 大工具组预览+收起操作条 | core.ai.exec, ui, ViewModel | done（未真机） | `GROUP_PREVIEW_LIMIT`、`ExecItem.GroupFooter`、`ExpansionOverrides.groupAll`、`ToolGroupFooterRow`；测试 1 条 |
| 思考展开流畅度 | ui | done（未真机） | 动画期间轻量文本、结束切 Markdown（`richBodyReady`） |
| 余额/消耗显示修复（B19） | ViewModel, ui | done（未真机） | 插话轮不再重复 `recordUsage`；胶囊闪现取会话累计；文案「本轮」 |
| 执行闸门接线（B10 部分） | ViewModel, core.ai | 部分完成 | `ExecutableTrust` + `sensitiveHit`/`newBinarySha256` 传入 `ExecutionGate`；`ExecutableTrustTest` 2 条；trust 污点待做 |

## v0.5.0 思考直接展开、工具失败路径与布局、最终输出时间语音、内置交付 deliver、B3/B8（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 思考过程直接展开（无动画） | ui | done（未真机） | ReasoningStrip 去掉 expandVertically/richBodyReady；AssistantCard 去根 animateContentSize |
| 工具失败路径改写 | core.dev | done | `SandboxPathMap` + `LinuxEnv.run` 接入；`SandboxPathMapTest` 4 条 |
| 工具失败错误布局 | ui | done（未真机） | 报错原因精简 + 完整输出字数；`CollapsibleToolDetail` 默认折叠参数/思考链 |
| 仅最终输出显示语音/时间 | core.ai.exec, ui | done | `MessagePart.INTERMEDIATE`；`showTimeMeta` 排除；ExecListBuilderTest 断言 |
| 内置交付工具 deliver + 提示词 | core.ai, core.dev, ViewModel | done（未真机） | `DeliveryManifest` + `deliver` 工具（34 内置）+ 系统提示词强制交付；`DeliveryManifestTest` 6 条 |
| Bug B3 / B8 | core.ai, overlay | done | clipMessage 严格预算 + 测试；`OverlayFeed.onReplySnapshot` 收缩回退 |

## v0.5.1 工具失败即显、容器项目路径预检与自动映射、布局优化、Mychangwu 目录规范（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 工具失败点击即刻展开 | ui | done（未真机） | DevToolMessage `if (open)` 直接渲染；折叠摘要 3 行/220 字 |
| 容器项目目录预检/自动绑定 | core.dev | done | `WorkspacePreflight` + `LinuxEnv.extraBinds`；`WorkspacePreflightTest` 8 条 |
| 路径规范化（反斜杠/宿主路径） | core.dev | done | `SandboxPathMap` 反斜杠变体；`WorkspacePreflightTest.rewrites_host_paths_and_backslash_before_checks` |
| 私有 APK 暂存覆盖 scoped 模式 | core.dev | done | `stagePrivateAppFile` 始终先尝试；失败回退原解析 |
| 布局紧凑 + 状态条阶段化 | ui / core.ai.exec | done（未真机） | `ExecUi` 收紧、`GROUP_PREVIEW_LIMIT=6`、`StreamingStatusPill(execState)` 阶段/已用时/最近动作 |
| Mychangwu 目录规范整理 | core.dev | done | `ensureWorkspaceLayout`/`ensureProjectSkeleton`/`resolveSandboxProjectDir`；`WorkspaceLayoutTest` 2 条 |


## v0.5.2 执行闸门容器路径映射、重试码词边界、哈希缓存（B27/B28/B29，2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 执行闸门容器路径映射（B27） | core.ai, ViewModel | done（未真机） | `ExecutableTrust.firstNewExecutable(containerWorkspaceHost)` 把 `/root/workspace/...` 映射回宿主工作区根；`ExecutableTrustTest.container_workspace_paths_map_to_host_root` |
| 重试状态码词边界（B28） | core.ai | done | `StreamRecovery.retryCodeRegex`（429/500/502/503/504）；`CostAndRecoveryTest.retryStatusCodesMatchAtWordBoundaryOnly` |
| 文件哈希指纹缓存（B29） | core.ai | done | `cachedSha256`（path→mtime+size→sha）；`ExecutableTrustTest.hash_cache_invalidates_when_file_changes` |

## v0.5.3 计费口径修正、思考模式 400 修复、产出文件卡片与思考布局、开发提速（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 今日消耗计费修正（缓存命中价+空闲半价） | core.ai | done | `CostEstimator` 分项计费 + `cachedTokens`；`CostAndRecoveryTest` +1 |
| DeepSeek reasoning_content 全量回传 | core.ai | done | `CloudProtocols`；`CloudProtocolsTest.deepseekThinkingMode_passesReasoningContentOnAllAssistantTurnsWhenToolsPresent` |
| 产出文件卡片重排 | ui | done（未真机） | `ChatScreen.DeliveredFilesCard` |
| 思考聚合收敛 + 运行中实时用时 | core.ai.exec / ui | done | `ExecListBuilder` 合并；`ExecUi` 计时；测试 +1 |
| 只读逆向分析工具并行 | ViewModel | done | `parallelSafeTools` 扩展 |

## v0.5.4 思考框余额、耗时同行与平滑计时、产出文件分组、内置环境手机适配（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| 思考框余额=本次会话消耗 | ui | done（未真机） | `DropletBalanceButton` 默认 `sessionShortLabel`，点击切剩余余额 |
| 总耗时/模型并入语音行 | ui | done（未真机） | `MessageBubble` 尾行合并；`ResultFooter` 列表过滤 |
| 0.1 秒平滑计时 | ui / ViewModel | done（未真机） | `rememberSmoothElapsed`；状态条 `mm:ss.d`；进度协程去秒跳 |
| 产出文件按项目+类型分组 | core.dev / ui | done | `WorkspaceGrouping`；`WorkspaceGroupingTest` 3 条 |
| 内置环境手机适配 | core.dev | done | ABI 镜像探测、gh-proxy 回退、去 adb、kotlinc -Xmx512m；`EnvMobileAdaptTest` 2 条 |

## v0.5.5 MCP 设置可见、失败标红常显、自检诊断、计时修复、产出文件需求过滤（2027-01-02）

| 功能 | 模块 | 状态 | 证据 |
|---|---|---|---|
| MCP 配对后设置可见 | core.ai / ViewModel / settings | done（未真机） | `McpWorkspaceSync`；内置工具 `mcp_register`（35 个）；启动/回合末/设置页自动同步 + 导入按钮；`McpWorkspaceSyncTest` 4 条 |
| 失败工具/报错会话标红常显 | core.ai.exec / ui | done（未真机） | `MessagePart.ERROR_VISIBLE`；失败工具不归组、折叠态常显；轮次头失败标红；测试 2 条 |
| 思考/工具计时平滑跳动修复 | ui / core.ai.exec | done（未真机） | `thinkingActive` 修复；合并链 `reasoningStartedAtMs`；工具 RUNNING 兜底与完成耗时；测试 1 条 |
| 失败自检诊断（可反馈） | core.ai / ui | done | `ToolFailureDiagnosis` 诊断块；界面展示 + 复制附带诊断；`ToolFailureDiagnosisTest` 4 条 |
| 产出文件按需求过滤与改名 | core.dev / ui | done（未真机） | `OutputDemand`；「产出文件」；项目→类型分组；隐藏提示；`OutputDemandTest` 3 条 |

## v0.5.6 批量修复 B4/B6/B7/B12/B30（2027-01-02）

| 修复 | 模块 | 状态 | 证据 |
|---|---|---|---|
| B4 增量摘要锚点位置 | core.ai | done | `ContextWindowPolicyTest.summaryCache_incremental_uses_position_anchor_for_non_monotonic_ids` |
| B6 真实路径按动作复评 + 删除只读保护 | core.device | done | `DevicePathGate.realPathOrDeny(action)`；`DeviceLinkAndExecTest.real_path_or_deny_rechecks_with_actual_action` |
| B7 历史快照 + 尾部增量窗口 | core.ai / ViewModel | done | `TurnRequestWindow` + `messageInTurn`；`TurnRequestWindowTest` 3 条 |
| B12 仅验证码语境掩码 6 位数字 | core.device | done | `ContentTrust.maskSecrets`；`mask_secrets_only_masks_six_digits_in_otp_context` |
| B30 回复增量/快照状态机 | core.ai / ViewModel | done | `StreamingReplyAccumulator`；`StreamingReplyAccumulatorTest` 4 条 |

## v0.5.7 后台误报中断与执行中 UI 状态错位修复（2027-01-02）

| 修复 | 模块 | 状态 | 证据 |
|---|---|---|---|
| B45 进程级共享 ViewModel（Activity 销毁不取消任务） | ViewModel / MainActivity | done（未真机） | `MiaoViewModel.shared(application)`；`MainActivity` 改用共享实例 |
| B45 取消轮按中断收尾（不误报未完整生成） | ViewModel | done（未真机） | `contentReady` 排除 cancelledRun；`finishAssistant(interrupted=cancelledRun)` |
| B45 AutoRun 取消暂停 + 恢复额度重置 | autorun / ViewModel | done | 取消→`PAUSED_BY_USER`；`onUserContinue` reset restartCount；`AutoRunControllerTest` +1 |
| B46 执行中不显示暂停/中断 | ViewModel / ui | done（未真机） | `finishAssistant` 按剩余会话重算 streaming；`ChatScreen` 流式隐藏 AutoRun 卡 |

## v0.6.0 输入框/无障碍/自检归因/状态同步/MCP 去重/玻璃液态（2027-01-02）

| 功能 / 修复 | 模块 | 状态 | 证据 |
|---|---|---|---|
| B47 输入框多行不遮挡发送/操作按钮 | ui | done（未真机） | `ChatScreen.Composer`：去 `animateContentSize`、输入区 `heightIn(max=6行)` + `clipToBounds`、EditText 内部纵向滚动 |
| B48 无障碍设置安全跳转 | core.util / ui / settings | done（未真机） | `AccessibilitySettingsNavigator` 逐级回退 + NEW_TASK；`PermissionOnboardingScreen`/`SettingsPhoneControlScreen` 接入；引导页按钮不依赖探测；`AgentStateSyncTest` 断言顺序 |
| B49 自检四类归因 + 归属 + 严格六字段 | core.ai / ui | done | `ToolFailureDiagnosis` 重写；`ToolFailureDiagnosisTest` 10 条（两报错样本/归属/六字段/终止摘要/重试闸门） |
| B50 同参失败 2 次禁止原样重试 + 上限终止摘要 | ViewModel / core.ai | done（未真机） | `toolSignature/shouldBlockOriginalRetry/shouldTerminateToolLoop/finalSummary`；循环执行前拦截；终止摘要四字段；其它 turnFailed 也补摘要 |
| B51 UI 执行状态同步 | ViewModel / core.ai.exec | done（未真机） | 主循环 catch + 外层 `CoroutineExceptionHandler` + `invokeOnCompletion` + `ensureTurnUiStopped`；`TurnFinished` 幂等收口工具/计时；`stopGeneration` 即时同步；`reconcileStaleTurns`；`AgentStateSyncTest` 覆盖 |
| B52 MCP 全入口去重 | core.ai / ViewModel | done | `McpWorkspaceSync.findDuplicate`（同 URL 或同名）；`saveMcpServer`/`merge`/`registerMcpFromArgs` 判重；`McpWorkspaceSyncTest` +1 |
| B53 出错默认折叠思考/工具过程 | core.ai.exec | done | `ExecutionUiState.isTurnExpanded`：RUNNING 且无失败才默认展开；失败工具/报错助手仍常显；`ExecListBuilderTest` 更新 + 新增 |
| 玻璃液态模式（外观主题） | core.ui / data / ViewModel / ui / settings | done（未真机） | `Theme.kt` `liquidOf`、`LiquidGlass.kt`、`Components.kt` 共享控件、ChatScreen 输入区/发送键/状态胶囊、`MiaoStore.glass_liquid`、`setGlassLiquid`、外观页开关、悬浮窗同步；`AgentStateSyncTest` 主题解析断言 |

| 台账瘦身规则 + 清理已修复条目 | docs / handoff | done | `docs/Bug记录与修复.md` 只留 B10/B11/B31 + 待真机复验 10 项；`docs/待开发功能清单.md` 只留 P0/P1/P2；规则写入 AGENTS/.handoff/CONVENTIONS/记忆 |
| B9 测试可空编译警告清除 | test | done | `ArchitectureDependencyTest.srcRoot` 显式可空遍历；B9 从台账删除 |
| React + WebGL2 Liquid Glass 组件与验证页 | web / ui | done（桌面无头 Chrome 验证） | `web/liquid-glass/`：GLSL SDF 折射/色散/菲涅尔/凸透镜/smin Metaball；三层防字糊；spring 0.42 Tabs；单文件 `dist-single/index.html`；`npm test` 4 单测+静态检查；无头 Chrome 0 报错 |
| 苹果风格玻璃液态材质（原生 Compose） | core.ui / theme / settings / ChatScreen | done（模拟器 API34 走查，真机未验） | `LiquidGlass.kt`：`glassSurface` 分层（主体渐变 + 斜向高光 + bevel + RGB 色散 + 菲涅尔 + 发丝线）、`glassAccent` 主色控件；`MiaoBackground` 流体色场；`Theme.liquidOf` 纯白特判；`MiaoPalettes.swatchColor` + 外观页纯白色环；单测 331/331；`.verify_android/` 截图 |
| AGSL 真实折射玻璃液态（API33+，v0.6.3） | core.ui | done（模拟器 API34 走查，真机未验） | `LiquidGlassEnv` 环境位图 + `LiquidGlassRenderer` RuntimeShader（SDF 偏移采样/色散/菲涅尔/中心薄色调）+ API<33 矢量回退；`glassSurface` @Composable + 窗口坐标；截图 `.verify_android/21–25、31` |
| B10 动态 trust 污点 | core.device.link / ViewModel | done（单测覆盖） | `TrustTaintTracker`：网页/附件/未知脚本 → trust → UNTRUSTED_EXEC_ASK；`TrustTaintAndPolicyTest` |
| B11 命令白名单裁决 | core.module | done（单测覆盖） | `CommandPolicyEngine`：rm/bash/sh/java 移除白名单 ASK、$VAR 计入替换、相对通配 rm DENY |
| B31 插话 token 兜底入账 | core.ai / data / ViewModel | done（单测覆盖编解码） | `SteerCarryCodec` + `MiaoStore.steer_carry` + `flushSteerCarry`（停止/新轮/新建/切换/删除/重启恢复）；`TrustTaintAndPolicyTest` |
| 液态玻璃对齐参考页 v0.6.4（clear 中心 / 液态 Tabs / Metaball / 全弹窗玻璃化） | core.ui / activity / chat / dialogs | done（模拟器 API34 截图，真机未验） | `LiquidGlassRenderer` uZoom/clear centerAlpha；`LiquidTabs.kt`（uZoom1.38 spring0.42）；`LiquidMetaballButton.kt`（smin 拉丝）；`MiaoAlertDialog.kt`（替换 20 文件 35 处 AlertDialog）；`PrimaryButton`/ModeSwitch/CloudLocalSwitch/InlineMeteredEnvPrompt 接入；截图 `.verify_android/40–49` |
| 无色透明玻璃液态 v0.6.5 | core.ui / chat / activity | done（模拟器 API34 截图，真机未验） | 中性背景灰阶 + 中性白/深灰玻璃；`LiquidGlassRenderer` 去色/去青粉彩边/色散 0.05；`LiquidGlass`/`LiquidMetaballButton`/`glassAccent`/`liquidPrimaryBrush`/`PrimaryButton`/`ConfirmActionButton`/`MiaoSwitch` 全去色；`shadowTint` 中性投影；截图 `.verify_android/53–58` |
| B54/B55 修复 | core.ui / core.device.link | done（单测覆盖 B55；B54 代码路径确定） | B54：`MiaoBackground` 统一 SideEffect 维护 `LiquidGlassEnv`（仅玻璃+非壁纸 update，否则 clear）；B55：工作区路径排除出外部附件判定 + `workspace_files_are_not_treated_as_external_attachments` 测试 |
| v0.6.6 MCP 连接修复 + 令牌 + 删除/长按多选 + 诊断增强 | core.ai / settings / ViewModel | done（单测 344/344，真机未验） | `network_security_config` 明文；`McpConnectionPolicy`/`withHttpsFallback`；`McpServer.token` 全链路；`McpWorkspaceSync.removeFromConfig/removeFromWorkspace`；`deleteMcpServers` 墓碑/清会话/清文件；`SettingsMcpScreen` 长按多选批量删除 + 令牌输入；`ToolFailureDiagnosis` MCP/device_shell/交付校验 |
| v0.6.7 修复发送即中断（B58） | core.ai / ViewModel | done（单测 346/346，真机未验） | `TurnGuard` 轮次归属；`ensureTurnUiStopped(turnGen,aiMsgId)` 只收口本轮；`activeTurnGen` 启动前登记；`finishAssistant` 过期合并；steer 串行排队；幽灵 streaming/pending 自愈；Chat 日志 |
| v0.6.8 B58/B51 残留加固 | core.ai / ViewModel | done（单测 349/349，真机未验） | `TurnGuard.decideIncoming/shouldContinueSteer`；插话等待可取消；`reconcileStaleExecTurns` 接线；LiveActivity 代际守卫；finalizePending 局部标记 |
