# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

## 1. 当前

- **阶段**：v0.1.6 抽屉精简（去云端API/记忆库）+ 常规页恢复笔记 + 去自定义面板 + 顶栏响应式间距完成
- **正在做**：待实机验收 v0.1.6
- **做到哪了**：抽屉底部仅更多功能+设置（无云端 API），胶囊知识库/待办/记忆库；常规页恢复笔记（Hero 新建笔记/统计/快捷/区块/输入/编辑器）；记忆库与知识库从侧边抽屉进入；供应商编辑页移除自定义面板；顶栏 ≥380dp 单行留足间距、<380dp 两行（导航行+状态胶囊行），按钮 42dp、胶囊/卡片间距加宽
- **卡在哪**：未实机；供应商/模型拉取/余额无真实测试 Key

## 2. 下一步（按优先级）

1. 实机验收 v0.1.6：抽屉无云端 API 与记忆库/知识库入口、常规页笔记与间距、供应商编辑页无自定义面板、顶栏宽/窄屏布局
2. 真实 Key 验证 Responses API、多 Key 切换、自定义头、代理与旧配置迁移；按反馈修细节
3. 后续批次：附件多模态、语音、本地 MNN、RAG

## 3. 最近一轮做了什么

### 2026-12-15 20:10 — 抽屉精简 + 常规页恢复笔记 + 去自定义面板 + 顶栏响应式间距（v0.1.6 / versionCode 7）
- `MainActivity.kt`：`AppTopBar` 改为 `BoxWithConstraints` 响应式（≥380dp 单行 18dp 留白/42dp 按钮/12dp+10dp 弹性间隔；<380dp 两行：导航行 + 右对齐 AI 状态胶囊行）；`ModeSwitch`/`AiStatusPill` 尺寸收紧；抽屉去除云端 API 行，快捷胶囊「记忆 · 开/关」改「记忆库」，胶囊间距 10dp；版本脚注 v0.1.6。
- `HomeScreen.kt`/`EditorScreen.kt`：常规页恢复笔记文案（Hero 新建笔记、统计/快捷/区块/快速记录笔记、编辑器新建/编辑笔记）；列表间距 18dp、横排间距 12dp。
- `MemoryScreen.kt`/`SettingsCenterScreen.kt`/`SettingsConversationScreen.kt`/`ChatScreen.kt`：标题与文案改「记忆库」。
- `SettingsProviderEditScreen.kt`：移除「自定义面板」整卡（面板脚本/运行测试/脚本参数）及展开状态。
- 验证：compileDebugKotlin 8s、assembleDebug 7s 通过；APK 13,349,115 字节 sha256 `717b6213…0515`；归档 v0.1.6；Release v0.1.6（旧 v0.1.5 清理）。**未实机**。

### 2026-12-15 19:50 — 恢复移除功能 + AI 设置多供应商管理（v0.1.5 / versionCode 6）
- 恢复：顶栏 ＋（新建知识/新对话）；Home Hero 卡与 QuickAction（待办清单/问 AI/全部知识库）；Chat 输入条 ＋ 菜单（新对话/模型与 API 设置）与展开态胶囊（记忆/模型/新对话）；抽屉 Layers/更多功能（常规首页/知识库/待办/清空全部会话）/云端 API 行；生成参数页引擎模式。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：新增 `AiProvider` 多供应商模型与 `ai_providers_json/active_provider_id/ai_temperature/ai_max_tokens/ai_custom_prompt`，旧 `config_json` 迁移为「默认供应商」；`config` 由 activeProvider + 全局参数派生；新增 saveProvider/deleteProvider/selectProviderModel/setActiveProvider/setAiParams。
- `CloudProtocols.kt`/`CloudChatService.kt`：支持完整 URL、OpenAI Responses API（/responses 流式）、prompt_cache_key、多 Key 失败切换重发（401/402/403/429）、自定义请求头、单供应商 HTTP 代理。
- `ui/settings/SettingsAiScreen.kt` 重写为「AI 设置」供应商列表；新增 `SettingsProviderEditScreen.kt`（DeepSeek 预设、基本信息、自定义请求头、上游格式、选项开关、自定义面板、模型列表、拉取模型底部弹层）与 `SettingsGenerationScreen.kt`；`Navigation.kt`/`MainActivity.kt` 新增路由与恢复逻辑。
- 验证：compileDebugKotlin 5s、assembleDebug 8s 通过；APK 13,349,115 字节 sha256 `3cacd33c…906f`；归档 v0.1.5；Release v0.1.5（旧 v0.1.4 清理）。**未实机**。

### 2026-12-15 19:30 — 抽屉修复 + 知识库/用户记忆 + 顶栏模型/余额 + 费用红字 + 设置中心拆分（v0.1.4 / versionCode 5）
- `MainActivity.kt`：抽屉遮罩改独立 `fillMaxSize()` 层修复点击无法收回；顶栏移除 ＋，`CloudStatusPill` 改 `AiStatusPill`（配置后模型 3s → 余额，点击进 `SettingsAi`）；抽屉去 Layers/更多功能/云端 API 行，快捷胶囊改知识库/待办/记忆（打开 `MemoryScreen`）；新增 7 条路由与恢复逻辑。
- `MiaoViewModel.kt` / `Models.kt` / `MiaoStore.kt`：AI 参数（temperature/maxTokens/customPrompt）与 `UserMemory` 持久化；首次生成与重新生成记忆；`refreshBalance`；`sendMessage` 汇总 `ChatChunk.Usage` 计算 `lastTurnCost` 并刷新余额；新会话/切换/清空/保存配置清理红字提示；`quickAddNote`；系统提示合并自定义指令 + 用户记忆 + 知识库摘要。
- `CloudProtocols.kt` / `CloudChatService.kt` / `CostEstimator.kt`：三协议携带参数并解析 usage（OpenAI include_usage / Anthropic message_start+message_delta / Gemini usageMetadata）；新增余额查询（DeepSeek/Moonshot/SiliconFlow/OpenRouter）与计价估算。
- `HomeScreen.kt` 重写为常规页直接操作（内联待办/知识库快速记录、点按勾选、点开编辑）；`ChatScreen.kt` 输入条去 ＋ 菜单与重复胶囊、加红字本轮消耗；`MemoryScreen.kt` 新增；`ui/settings/` 8 个文件拆分设置中心与 6 子页，删除旧 `SettingsScreen.kt`。
- 验证：compileDebugKotlin 6s、assembleDebug 8s 通过；APK 13,201,659 字节 sha256 `312a534f…e9a9`；归档 v0.1.4；Release v0.1.4（旧 v0.1.3 清理）。**未实机**。

### 2026-12-15 19:00 — 侧边抽屉按参考图重做（v0.1.3 / versionCode 4）
- `MainActivity.kt` 重写 `DrawerPanel`：头部渐变圆标 +「来过 N 天」+ Layers 圆键（切换更多功能）+ 主色「新对话」胶囊；搜索胶囊（`MiaoInput`）+ 清除键；快捷 `SoftChip`（笔记/待办/记忆开/关）。
- 会话历史：全部对话标题 + 筛选（全部/今天/近7天/更早）+ 时间分组（`sessionGroupKey`/`buildSessionGroups`/`sessionGroupLabel`：今天/昨天/7天内/30天内/更早按月，参考 Aiqyll ChatDrawer GPL-3.0 口径）；`ConversationItem` 标题 + 云端 + 删除 + 搜索命中 `findSnippet`/`highlightKeyword` 高亮。
- 底部固定 `GlassCard`：更多功能（`MenuRow` 展开：常规首页/笔记/待办/清空全部会话）、云端 API 状态行、设置行；`MiaoIcons` 新增自绘 `Layers`/`Grid`。
- `MiaoStore` 新增 `first_use_at`/`saveFirstUse`；`MiaoViewModel` 计算 `daysUsed`。
- 验证：compileDebugKotlin 16s、assembleDebug 8s 通过；APK 13,136,123 字节 sha256 `c37f19c2…2844`；归档 v0.1.3；Release v0.1.3（旧 v0.1.2 清理）。**未实机**。

### 2026-12-15 18:35 — 入口记忆 + 会话历史抽屉 + 设置对齐 Aiqyll（v0.1.2 / versionCode 3）
- 新增 `Conversation` 模型与 DataStore 键 `conversations_json/current_conversation_id/last_mode/last_screen/show_reasoning`；旧 `chat_json` 自动迁移为单会话。
- `MiaoUiState` 改持 `conversations + currentConversationId`（`messages` 为派生属性）；新增会话新建/切换/删除/清空全部、思考过程开关、`rememberMode/rememberScreen`。
- `MainActivity`：`buildInitialStack` 按 `lastScreen/lastMode` 恢复上次页面（首次默认 AI）；`LaunchedEffect(current)` 写记忆；抽屉新增会话历史（`ConversationRow`）与设置分组；`MiaoSwitch` 迁到 `Components.kt` 共用。
- 常规首页移除时段问候；AI 欢迎页保留；`MessageBubble` 受 `showReasoning` 控制；设置页加对话与记忆、用量统计、清空当前/全部会话。
- 验证：compileDebugKotlin 51s、assembleDebug 11s 通过；APK 13,119,739 字节 sha256 `2fda89f6…b6ef`；归档 v0.1.2；Release v0.1.2（旧 v0.1.1 清理）。**未实机**。

### 2026-12-15 17:35 — 顶部双按钮导航 + 侧边抽屉（v0.1.1 / versionCode 2）
- 移除底部 Tab（`BottomBar`）；`MainActivity.kt` 新增 `AppTopBar`（44dp 菜单键、[常规|AI] 分段胶囊选中主色渐变、＋、云端状态胶囊）与 `DrawerPanel`（右侧 28dp 圆角白玻璃、遮罩点击关闭、`MiaoSwitch`、主题圆点）。
- 页面栈默认 `[Screen.Chat]`；常规↔AI 淡入上移缩放 240/280ms，子页右滑入 320ms；抽屉滑入 320ms 强调缓动。
- `ChatScreen.kt` 删除页内标题栏，`WelcomePane` 改居中共 36sp 渐变问候 + 日期 + 3 张 72% 宽白卡建议；`HomeScreen.kt` 顶部同样式问候。
- `ScreenTitle` 加 `onBack`；笔记/设置页补返回键。
- 验证：compile 56s、assembleDebug 13s 通过；APK 13,086,971 字节 sha256 `bc2da47c…4f975`；归档 v0.1.1，旧本地 v0.1.0 测试包删除；Release v0.1.1（旧 v0.1.0 release/tag 清理）。**未实机**。

### 2026-12-15 17:15 — 推送全新仓库并替换旧内容
- 按用户指令 `git remote add origin https://github.com/Lqin469/MuyunMiaoAI.git`，force push 全新 `main`（根提交 `1e68ae4`）覆盖旧仓库内容，旧提交历史不再可达。
- 删除旧仓库全部 Releases（v0.1.0/v0.2.0/v0.2.2/v0.4.0/v0.9.13/v0.9.40）与旧 tags（v0.1.0…v0.9.40 共 12 个）。
- 新建 Release `v0.1.0`（prerelease，target main），上传 APK 资产 `MuyunMiaoAI-v0.1.0-test.apk`。
- 地址：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.0

### 2026-12-15 16:40
- 按用户四项拍板在 `F:\AIzyqu\沐云杪AI` 全新创建 Kotlin + Compose 单模块工程，不引用原沐云杪AI 任何代码；仅沿用其界面设计语言与功能定位。
- 动效/转场参考 dsh-Go 公开数值曲线（未复制 AGPL 代码）；多供应商协议参考 Aiqyll（GPL-3.0，文件头标注）。
- 实现页面：首页、笔记列表/编辑、待办、对话、设置；DataStore JSON 持久化；三协议云端流式 SSE + 模型拉取；思考过程折叠/停止生成/记忆开关；四套主题。
- 验证：compileDebugKotlin 25s、assembleDebug 48s 通过；APK 归档 `e开发产物/测试版/a沐云杪AI-v0.1.0-20261215测试版.apk`（sha256 `cf7e873b…0e53d`，13,054,203 字节）。**未实机**。
- 业务提交 `0d8326b`（v0.1.1 导航改版），交接文档随其后提交并推送 origin/main。

## 4. 验证状态

| 项 | 状态 | 最后验证 |
|---|---|---|
| 安装 | 未做 | — |
| 构建 | ✅ 通过（compile 25s / assemble 48s） | 2026-12-15 16:33 |
| 测试 | 未授权 N/A | — |
| 本地运行 | 未做（无设备授权） | — |

## 5. 待用户拍板

- 常规页「全部笔记」与侧边栏「知识库」指向同一页，是否需要拆分两份数据？
- 多启用供应商是否需要在列表页直接切换/排序？抽屉左缘滑动、草稿跨页保留是否要做？
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。

（v0.1.2 业务提交 `c1b58d1`，交接文档随后提交并推送。）

（v0.1.3 业务提交 `dd95cdb`；v0.1.4 业务提交 `9cfedf0`，交接文档随后提交并推送。）
