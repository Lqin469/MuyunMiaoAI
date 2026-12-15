# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

## 1. 当前

- **阶段**：v0.1.4 抽屉修复 + 知识库/用户记忆 + 顶栏模型→余额 + 本轮费用红字 + 设置中心拆分完成
- **正在做**：待实机验收 v0.1.4
- **做到哪了**：抽屉全屏独立遮罩可点任意处关闭，去掉云端 API/更多功能只留设置；笔记全面改名知识库，常规页内联添加/勾选待办与快速记录知识；记忆功能按使用习惯生成用户记忆（MemoryScreen 可微调/重新生成）；顶栏右侧 AI 胶囊点击进 AI 参数页，配置后显示模型 3 秒再切余额（会话完成刷新）；对话下方红字显示本轮消耗（点击/新会话消失）；设置中心只放入口卡片，6 个独立子页带返回
- **卡在哪**：未实机；云端协议与余额接口无真实测试 Key

## 2. 下一步（按优先级）

1. 实机验收 v0.1.4：抽屉点遮罩收回、常规页内联待办/知识、用户记忆生成/微调、顶栏配置入口与模型 3 秒→余额、红字本轮消耗关闭逻辑、设置中心 6 子页与返回
2. 按实机反馈修细节（余额不可查占位、费用单价）；云端三家协议 + 余额接口真实 Key 联调
3. 后续批次：图片/文件附件与多模态、语音入口、本地 MNN 引擎、RAG/文件索引

## 3. 最近一轮做了什么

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

- 余额查询不支持的服务商显示「余额 —」是否可接受？费用单价是否需要可配置？
- 抽屉左缘滑动手势、对话草稿跨页保留是否要做？
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。

（v0.1.2 业务提交 `c1b58d1`，交接文档随后提交并推送。）

（v0.1.3 业务提交 `dd95cdb`；v0.1.4 业务提交 `9cfedf0`，交接文档随后提交并推送。）
