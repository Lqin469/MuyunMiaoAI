# 融合来源与许可（全新重写版）

> 本工程 2026-12-15 在 `F:\AIzyqu\沐云杪AI` 从零创建；**不包含原沐云杪AI（MuyunMiaoAI 旧仓库）的任何代码**。

## 源 A：沐云杪AI（原工程）

| 项 | 值 |
|---|---|
| 使用方式 | **仅沿用界面设计与功能定位**（晨雾浅色、白玻璃、圆角/间距口径、笔记/待办/对话/设置功能闭环） |
| 代码使用 | **无**。所有 Kotlin 代码独立编写，无文件复制 |
| 参考文档 | `F:\AIzyqu\沐云杪重构版\d开发文档\UI设计规范.md`、`F:\AIzyqu\AIgzqu\6-沐云杪AI\d开发文档\`、界面原型功能清单 |

## 源 B：dsh-Go（DeepSeek Harness 手机端）

| 项 | 值 |
|---|---|
| 本地路径 | `F:\AIzyqu\github项目源码\dsh-Go` |
| 基线提交 | `e81528355` |
| 许可证 | **AGPL-3.0** |
| 使用方式 | **只参考设计/数值/曲线**（输入条几何 36 键、玻璃材质降级参数、按压 0.9 缩放 90ms、160/240/280ms 节奏、缓动 `cubic-bezier(.65,0,.35,1)`），自行重写 |
| 代码使用 | **无**（未复制任何 `.dart` 代码） |

## 源 C：Aiqyll / AiCode

| 项 | 值 |
|---|---|
| 本地路径 | `F:\AIzyqu\AIgzqu\13-Qyaill`（完整源码工作树：`F:\AIzyqu\AIgzqu\13-Qyaill\f源码\13-Qyaill源码工作树`） |
| 版本 | V2.22（非 git 工作树） |
| 许可证 | **GPL-3.0** |
| 使用方式 | 参考多供应商协议层与模型清单拉取设计，移植为精简实现（OpenAI 兼容 / Anthropic `/v1/messages` / Gemini `:streamGenerateContent?alt=sse`） |

### 移植文件（GPL-3.0，文件头已标来源）

| 目标文件 | 来源（参考） | 说明 |
|---|---|---|
| `core/ai/CloudProvider.kt` | `feature/agent/domain/provider/ProviderType` | 收敛为三协议枚举 + 预设参数 |
| `core/ai/CloudProtocols.kt` | `provider/{OpenAIAdapter,AnthropicAdapter,GeminiAdapter}.kt` | 请求路径/鉴权头/请求体/SSE 事件/模型清单解析；未搬工具循环、多 Key 轮换、重试阶梯 |
| `core/ai/CloudChatService.kt` | `provider/` 流式交互 + `settings/.../ModelApiService` | 精简为 MVP 所需的流式客户端与模型拉取 |

## 组合结论

- 本工程整体按 **GPL-3.0** 发布（见 `LICENSE`）；与 Aiqyll（GPL-3.0）兼容。
- 未引入 dsh-Go 代码，不触发 AGPL 网络分发义务；若未来复制其代码，须整体按 AGPL-3.0 调整。

## v0.1.8 补充（2026-12-15）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 自定义背景图 | dsh-Go `state/wallpaper_state.dart`、`wallpaper/custom_wallpaper.dart`、`wallpaper/wallpaper_look.dart` | 仅参考字段与取景窗口（cover/zoom/alignX/alignY）、模糊/提亮压暗/文字清晰保护的设计口径；Compose 实现 `core/ui/Wallpaper.kt` 独立编写，未复制 Dart 代码 |
| 输入框点击展开动效 | dsh-Go `ui/chat/composer.dart`、`ui/theme/motion.dart` | 仅参考单进度驱动与 280ms easeInOutCubic 数值/排布逻辑；`ui/ChatScreen.kt` 用 Compose `Layout` + `TextMeasurer` 独立重写 |
| 会话长按选择菜单 | Aiqyll `ChatDrawer.kt` `SessionActionSheet`（GPL-3.0） | 参考菜单项与弹层交互（置顶/重命名/复制全文/删除确认），Compose 自写；复制全文等价其导出会话的精简实现 |
| 大肥鱼桌宠素材 | 用户提供 3 张鲸娘角色参考图 | 本地去白底/去边线/裁剪为透明底 PNG，存放 `app/src/main/res/drawable-nodpi/pet_whale_{happy,idle,lie}.png` |

## v0.1.9 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 大肥鱼桌宠 | 用户上传的 3 张鲸娘女仆参考图 | 不再随包携带位图；按参考形象在 `ui/WhaleBalance.kt` 用 Compose Canvas 重新绘制矢量角色（`drawBigFishMaid`），含趴/走/说话三态；v0.1.8 的 `pet_whale_*.png` 已删除 |
| 技能 Skills | Aiqyll `feature/agent/domain/skill/*`（GPL-3.0） | 参考技能模型（name/description/instructions）、内置技能与设置页管理模式；精简为单模块 DataStore 持久化 + 系统提示注入，未移植目录扫描/SKILL.md 导入 |
| MCP 客户端/配置 | Aiqyll `feature/agent/domain/mcp/{McpServerConfig,McpJsonRpc,StreamableHttpTransport,McpClient}.kt`（GPL-3.0） | `core/ai/McpService.kt` 以 OkHttp + org.json 重写 Streamable HTTP JSON-RPC 2.0（initialize/initialized/tools/list/tools/call，SSE/JSON 解析、Session Id、自定义头）；未移植 OAuth/stdio/权限引擎；对话侧使用应用自有 ReAct 标记调用循环 |
| 划分与精简 | dsh-Go / Aiqyll 设计参考 | 顶栏布局与设置分组为自有实现 |

## v0.1.10 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 大肥鱼桌宠 | 用户上传的 2 张原图（开心张嘴 / 静态） | 去白底、去边线、最大连通域、440px 高裁切为透明底 PNG：`res/drawable-nodpi/pet_whale_happy.png`、`pet_whale_idle.png`，画风与原图完全一致；v0.1.9 的 Canvas 手绘已删除 |
| 插件导入 | Aiqyll `SkillParser`（frontmatter 口径） | 用 Android SAF 自行实现 Markdown / ZIP / 文件夹（SKILL.md、CLAUDE.md）导入，未复制源码 |
| MCP 作用域/工具开关 | Aiqyll `McpScope`、`McpServerConfig.disabledTools` 设计 | 以 `McpServer.scope`（global/project）与 `McpToolInfo.enabled` 实现分组与逐工具开关 |
| 输入框底栏/快捷条 | dsh-Go `ComposerModelPill`、`ComposerTray`；Aiqyll `UploadIconButton` | 仅参考尺寸与交互（36dp、onSurface 6%、12.5sp、20dp 图标），Compose 独立实现 |


## v0.1.19 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 防烧屏（扫描线 / 仅任务运行时 / 任务运行时黑屏） | Aiqyll V2.22 `feature/settings/domain/service/AntiBurnInService.kt`、`AntiBurnInBlackState.kt`、`feature/settings/data/repository/AntiBurnInSettingsRepository.kt`、`feature/settings/presentation/AntiBurnInBlackActivity.kt`、`feature/settings/presentation/component/AntiBurnInSection.kt`、`core/state/TaskRuntimeState.kt`（GPL-3.0） | **完整移植**：文件头保留 SPDX / Source / Modified；去掉 Hilt 注入改由 `core/device/MiaoServices.kt` 单例提供；DataStore 损坏处理改为 `ReplaceFileCorruptionHandler`；去掉 `@Serializable`；UI 图标/颜色/卡片按沐云杪AI 主题适配；模式/参数/预览/扫描线/黑屏与悬浮窗逻辑照搬 |
| 悬浮窗助手（悬浮球 + 任务状态气泡） | Aiqyll V2.22 `feature/overlay/**`（`OverlayFeed.kt`、`OverlayWindowGeometry.kt`、`OverlaySettingsRepository.kt`、`OverlayController.kt`、`service/AgentOverlayService.kt`、`presentation/OverlayBubble.kt`、`OverlaySettingsViewModel.kt`、`OverlaySettingsSection.kt`）、`feature/agent/domain/tool/question/*`、`ToolPermissionManager`、`PermissionChoice`（GPL-3.0） | **完整移植**：去 Hilt 改为 `MiaoServices` 单例；`LifecycleService` 改普通 `Service`（不新增未缓存依赖）；主题/图标/颜色适配（`OverlayMiaoTheme` 跟随 `MiaoThemeState`）；`collectAsStateWithLifecycle` → `collectAsState`、`LifecycleResumeEffect` → `OnAppResume`；`OverlayFeed` 上报接入 `MiaoViewModel.sendMessage/stopGeneration/refreshBalance`；提问/授权管理器保留供后续编排层接入 |
| 悬浮球默认形象素材 | Aiqyll `app/src/main/assets/overlay/whale_girl.webp` | 原样复制为 `app/src/main/assets/overlay/whale_girl.webp` |


## v0.1.20 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 系统实时活动（灵动岛消息显示） | dsh-Go `app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/notify/{LiveActivity,LiveContent,XiaomiFocus}.kt`、`app/lib/notify/live_activity.dart`（AGPL-3.0） | **仅参考交互设计与字段口径**（静默常驻进度通知、Android 16 promoted ongoing + 短关键文字 + 计时、同内容去重与最小间隔节流、点击跳会话），`core/device/MiaoLiveActivity.kt` 为沐云杪AI 自有 Kotlin 独立实现，**未复制 dsh-Go 任何代码**，不触发 AGPL 网络分发义务 |
| 聊天输入框改矮 / 余额紧凑单行 / 思考与回复一体化卡片 / 设置搜索文案精简 / 悬浮球自动展开与上报合流 | 自有实现 | 见 `docs/UI设计规范.md` 第二十五节 |


## v0.1.21 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 使用手册（分组目录 + 搜索 + 离线正文阅读） | Aiqyll `feature/manual/presentation/{ManualCatalog,ManualScreen,ManualMarkdown}.kt`（GPL-3.0） | **仅参考「目录 / 搜索 / 离线阅读 / 返回层级」产品结构与交互设计**；`ui/manual/ManualCatalog.kt`、`ManualScreen.kt`、轻量 Markdown 渲染与 `assets/docs/guide/*.md` 全部为沐云杪AI 自有实现与原创文案，未复制 Aiqyll 代码或其文档站点文案 |
| 内置环境与 AI 统一工具目录（Android / 快速开发 / 逆向 / 编译 APK） | 自有实现（设计参考本地开发流程，未使用 Aiqyll 脚本） | `core/dev/DevEnvironment.kt`：统一目录 `Mychangwu/环境/`、`manifest.json` 与 `工具清单.md` 记录、`env_list`/`env_install`/`env_call`/`env_remove` 沙盒工具、`SettingsEnvScreen` 与空间管理逐项删除；内置环境脚本为自有 shell 自检脚本 |
| 导出项目源码 ZIP / 全部功能搜索与去重 / 交付文件移至回复下方 / 余额恢复旧布局 | 自有实现 | 见 `docs/UI设计规范.md` 第二十六节 |


## v0.1.22 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 真实内置 Linux 环境（PRoot + Alpine rootfs 资产） | Aiqyll `app/src/_armJniLibs/arm64-v8a/{libproot.so,libproot-loader.so,libproot-loader32.so,libtalloc.so,libandroid-shmem.so}`、`app/src/_x86JniLibs/x86_64/*`、`app/src/_armAssets/container/arm/alpine-rootfs.bin`、`app/src/_x86Assets/container/x86/alpine-rootfs.bin`（GPL-3.0；本项目同为 GPL-3.0） | **二进制资产原样移植**到 `app/src/main/jniLibs/{arm64-v8a,x86_64}/` 与 `app/src/main/assets/container/alpine-rootfs-{arm64,x86_64}.bin`；启动参数/环境变量思路参考 Aiqyll `LinuxContainerEngine.buildProotInvocation`，`core/dev/LinuxEnv.kt`（rootfs 解压、PRoot 调用、命令执行）为自有 Kotlin 实现；四套环境安装脚本与统一目录记录为自有实现 |
| 顶部栏一体化渐隐、桌宠缩小/余额缩小、项目绑定与会话文件夹、按项目导出源码、Skills 主动引用、设置精简/全部功能排序 | 自有实现 | 见 `docs/UI设计规范.md` 第二十七节 |


## v0.1.23 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 右侧「开发工作台」信息页 + 开发直显 | Aiqyll `feature/livedev/**`（`LiveDevWebView.kt`、`LiveDevModels.kt`、`LiveDevScreen.kt`、`LiveDevViewModel.kt`，GPL-3.0）；截图 2 信息页排版为参考 | **参考交互与思路、自有实现**：`ui/workbench/WorkbenchPanel.kt` 自行实现信息统计/设置行、HTML 文件扫描、WebView 本地预览、文件变化自动刷新、点选元素 JS 桥（CSS 选择器生成逻辑自行编写）、涂画标注 Canvas 与发送给 AI；未直接复制 Aiqyll 源码；新增 `assets/docs/guide/workbench.md` 为自有文案 |
| 聊天输出视频风格（紧凑步骤行 / 字号 / 底部生成状态条）、开发流式隐藏调用块、多调用/容错解析/自动续写、交付文件汇总 | 自有实现（参考视频交互效果） | `ui/AssistantMarkdown.kt`、`ui/ChatScreen.kt`、`core/dev/DevSandbox.kt`、`MiaoViewModel.kt`；详见 `docs/UI设计规范.md` 第二十八节 |
| 更多功能改名/去重、状态栏顶栏统一、输入不透明、底部弹层收键盘 | 自有实现 | 见 `docs/UI设计规范.md` 第二十八节 |

## v0.1.24 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| AI 输出正文字号对齐 dsh-Go | dsh-Go `app/lib/ui/theme/typography.dart`（`chatBody` 16sp）、`app/lib/ui/chat/render/markdown_body.dart`（正文 16×1.65、标题 20/18/16.5、代码 0.875 倍 12–14sp、行高 1.55） | **仅参考其字号/行高比例**，`ui/AssistantMarkdown.kt` 为自有 Kotlin 实现，未复制 dsh-Go 代码 |
| 修复流式输出「抽搐」 | 自有实现 | 流式滚动改为贴底锚点 + 暂停跟随用户上滑 + 增量无动画 `scrollToItem`；Markdown 子块 remember 复用、移除逐条目 `animateItem()` |

## v0.1.25 补充（2026-12-16）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 思考流式固定三行实时窗口（ThinkingTicker） | dsh-Go `app/lib/ui/chat/widgets/thinking_pill.dart`（`ThinkingPill` / `ThinkingTicker` / `thinkingTickerText`） | **参考交互与防抖设计、自有 Compose 实现**：`ui/ChatScreen.kt` `ReasoningTickerWindow`、`reasoningTickerTail`（窗口恒高三行、尾部 1200 字、平移用 graphicsLayer 线性 160ms，不复制 Dart 代码） |
| 贴底跟随逐帧校准（锚点式） | Aiqyll `feature/agent/presentation/component/AIChatPanel.kt`（`calibrateToAnchor` 逐帧校准循环、`scrollToItem(lastIndex, Int.MAX_VALUE)`、用户拖拽暂停跟随） | **参考算法思路、自有 Kotlin/Compose 实现**：`ui/ChatScreen.kt` `followBottom` / `LaunchedEffect(listState)` 逐帧校准与 streamTick 旁路 |
| 开发直显本地预览 | Aiqyll `feature/livedev/presentation/LiveDevWebView.kt`（WebView 生命周期、导航拦截、刷新前保留滚动位置）、dsh-Go 助手消息全宽排版思路（`assistant_message.dart` 无框全宽） | **参考设计、自有实现**：`ui/workbench/WorkbenchPanel.kt` 改用虚拟 https 源 `https://muyun.local/` + `shouldInterceptRequest` 从 Mychangwu 读取文件（绕开 Android 11+ file:// 白屏/中文路径问题），加加载中/错误重试态与页面扫描修复；聊天 AI 卡片改为全宽（用户气泡仍限宽靠右） |

## v0.1.26 补充（2026-12-17）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 直播直选多选 / 点选防弹键盘 / 完成回对话 | 自有实现（延续 Aiqyll 点选交互） | `ui/workbench/WorkbenchPanel.kt`：`PICKER_INSTALL_JS` 增加 pointer/touch/mousedown/focusin 捕获拦截 + pointerup 选区、`MiaoLocalWebPreview` 点选态屏蔽 WebView 焦点并收键盘；`PickedDraft` 多选列表逐项要求，「完成（N）」汇总发给 AI 并回到聊天页 |
| AI 输出无框裸排 | dsh-Go `assistant_message.dart` 思路（无框全宽正文） | `ui/ChatScreen.kt` `AssistantCard` 去掉 GlassCard 外框/边框，直接铺排正文与思考条 |
| 贴底校准 / 三行思考窗口 | Aiqyll `AIChatPanel.kt`、dsh-Go `thinking_pill.dart`（v0.1.25 已登记） | v0.1.26 行为不变 |


## v0.1.31 补充（2026-12-17）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 涂画画笔（四色墨水 / 笔宽 / 光晕 / 单指画双指滚动 / 撤销清空 / 合成位图预留） | Aiqyll V2.22 `feature/livedev/presentation/LiveDevBrush.kt`（GPL-3.0） | **代码移植**：`ui/workbench/WorkbenchBrush.kt`（文件头保留 SPDX + Source + Modified；适配包名、宽度/颜色文案改为本地常量、去 `@StringRes` 依赖） |
| 点选持久高亮思路（outline 画在元素自身，规避祖先 transform/zoom 偏移） | Aiqyll V2.22 `feature/livedev/presentation/LiveDevWebView.kt`（GPL-3.0） | 参考其 highlight 方案，JS 为自有实现并扩展为多选持久标记 + 宿主 `__muyunSyncPicks` 同步与刷新恢复 |


## v0.1.33 补充（2026-12-18）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 内置 LOCAmcp（逆向分析/系统控制/网络与部署 215+ 工具） | `F:\AIzyqu\github项目源码\LOCAmcp`（社区开源版 2.0.61，MIT，Copyright (c) 2026 小鳄鱼） | **二进制原样随包**：`build/locamcp-{arm64,x86_64}` → `app/src/main/jniLibs/{arm64-v8a,x86_64}/liblocamcp.so`；许可全文 `assets/licenses/LOCAmcp-LICENSE.txt`、关于页与手册均标注；`core/dev/LocAmcpServer.kt`/`LocAmcpCatalog.kt` 与 `MiaoViewModel` 适配层为本项目自有 Kotlin 实现（本机 127.0.0.1 + 随机 Token、工作目录迁入 MuyunData/软件/LOCAmcp、MCP 接入、分类开关、web_preview/app_list/app_launch 原生替代） |
| 长按消息菜单样式（消息预览 + 图标动作 + 副标题说明） | dsh-Go `app/lib/ui/chat/widgets/message_menu.dart`（AGPL-3.0）设计参考 | 仅参考菜单结构与交互思路，`ui/ChatScreen.kt` `MessageActionOverlay` 为自有 Compose 实现，未复制 Dart 代码 |
| 底部操作面板交互 | Aiqyll `MessageActionsBottomSheet.kt`（GPL-3.0）设计参考 | 参考底部面板 + 图标行交互形态，自有 Compose 实现 |
| 任务中发送策略（steer / queue） | dsh-Go `lib/ui/chat/chat_screen.dart` `SendMode` 设计参考 | 自有 `sendMessage(queue)` + `queuedSends` 队列实现 |

## v0.1.52 补充（2026-12-19）

| 项 | 来源 | 使用方式 |
|---|---|---|
| Shizuku 接入（应用内直接授权、ShizukuProvider、shell 执行） | `RikkaApps/Shizuku-API`（MIT，13.1.5 版本：`dev.rikka.shizuku:api/provider/aidl/shared`） | 按官方开发指南接入：Manifest 声明 `rikka.shizuku.ShizukuProvider`（authorities `${applicationId}.shizuku`、exported、`INTERACT_ACROSS_USERS_FULL`）与 `<queries>`；`core/device/ShizukuSupport.kt` 为自有 Kotlin 桥接（`Shizuku.requestPermission` 应用内弹窗、`IShizukuService.newProcess` 执行 shell）；依赖均来自本机离线 Gradle 缓存 |

> **v0.1.54 移除说明**：内置 LOCAmcp 引擎（`core/dev/LocAmcpServer.kt`、`LocAmcpCatalog.kt`、`jniLibs/{arm64-v8a,x86_64}/liblocamcp.so`）已于 v0.1.54 移除，内置能力改为 AI 直接通过 `<<<DEV_CALL>>>` 调用的工具，不再使用 MCP。许可文件 `assets/licenses/LOCAmcp-LICENSE.txt` 保留以供查阅。

## v0.1.55 参考登记（2026-12-19）

| 本工程文件 | 参考来源（GPL-3.0 / AGPL-3.0） | 使用方式 |
|---|---|---|
| `core/device/PrivilegedShell.kt` | Aiqyll `tool/root/RootTool.kt`、`tool/shizuku/ShizukuTool.kt`、`domain/root/RootManager.kt`（GPL-3.0）；dsh-Go `PhoneToolCatalog` AndroidShell 设计（AGPL-3.0，仅参考） | 参考「按身份分派命令 + 真实状态校验 + 错误可操作」思路，独立实现统一执行器 |
| `core/dev/DevSandbox.kt` `edit_file`/`search_files` | Aiqyll `tool/editor/EditFileTool.kt`、`tool/file/FileTools.kt`、`tool/explorer/SearchCodeTool.kt`（GPL-3.0） | 参考 old/new 精确替换与结果汇报口径，独立实现 |
| `core/device/PhoneAgent.kt` `intent`/`clipboard_*` | dsh-Go `PhoneToolCatalog.kt` intents/clipboard 设计（AGPL-3.0，仅参考工具枚举与语义） | 自写 Android Intent / ClipboardManager 实现，未复制代码 |
| `core/dev/ApkInspector.kt` | Aiqyll `assets/skills/reverse-engineering/SKILL.md` 工作流与汇报口径（GPL-3.0） | 参考分析维度（包信息/Manifest/DEX/签名证据），以 PackageManager + Zip + 自写 DEX/AXML 解析原生实现；未复制脚本或源码 |

## v0.1.56 第三方依赖与参考（2026-12-19）

| 项 | 说明 |
|---|---|
| `com.google.mlkit:text-recognition-chinese:16.0.1` | Google ML Kit 中文离线文字识别（随 APK 打包模型，本地推理不上传），用于控件树不可读时的截图 OCR 与坐标点击；依赖经 Google Maven 获取并已缓存。 |
| `core/device/ScreenshotOcr.kt` | 参考 dsh-Go `MlKitLocalOcr.kt` / `MlKitSession.kt`（AGPL-3.0，仅参考「ML Kit 初始化 → 截图 OCR → 坐标点击」策略），独立实现，未复制其代码。 |
| `core/device/MiaoLiveActivity.kt` 步数进度 | 参考 dsh-Go `notify/LiveContent.kt`（AGPL-3.0）的 kind/title/text/chip 状态设计，独立实现 Android 16 ProgressStyle 分段步数进度条。 |

## v0.1.57 GitHub 高星融合与第三方依赖（2026-12-19）

检索时 star 数（GitHub Search API）：termux/termux-app 67,389；skylot/jadx 52,389；wangzan101/Mika 11,748；droidrun/mobilerun 10,406；firerpa/lamda 8,835；Acode-Foundation/Acode 8,251；jindrapetrik/jpexs-decompiler 6,124；Cateners/tiny_container 4,510；vaibhavpandeyvpz/apkstudio 4,773；Xed-Editor 2,509；Rosemoe/sora-editor 1,479 等。

| 本工程文件/依赖 | 来源 | 许可 | 使用方式 |
|---|---|---|---|
| `org.mozilla:rhino:1.7.14`（Maven） | Mozilla Rhino — https://github.com/mozilla/rhino | MPL-2.0 | 作为库直接依赖（Maven Central 拉取并缓存），在 APK 内离线执行 JavaScript；未修改源码 |
| `core/dev/JsRuntime.kt`（新增） | 基于 Rhino 公共 API 自写封装 | — | ContextFactory 指令计数超时、print/console 收集、表达式结果输出 |
| `core/device/PhoneAgent.kt` `observe` / `find` / `wait(text)` / `scroll` / 自动 OCR 补充 | 参考 `wangzan101/Mika`（Apache-2.0）的 `phone_observe` / `phone_find` / `phone_wait` / `phone_scroll` 提示词与 `a11y` 交互设计（`ScreenAccessibility.kt`、`prompts/tools/phone_*.md`） | Apache-2.0（仅参考设计思路） | 独立实现：控件树+OCR 双视图、滚动节点优先再手势回退并检测文本变化、文字出现/消失等待、滚动查找不点击；未复制其源码 |

## v0.1.84 补充（2026-12-23）

| 项 | 来源（参考） | 使用方式 |
|---|---|---|
| 容器低功耗/健壮性优化（有界行读取/头尾限幅输出/TZ 与 git safe.directory 环境/直接信号回收/终端单一初始化入口/充电门控思路） | Aiqyll V2.22 `feature/agent/domain/container/{LinuxContainerEngine,ContainerInstaller,BoundedOutput}.kt`、`core/util/BoundedLineReader.kt`、`assets/aiqyll/{provision.sh,lib/env-common.sh}`（GPL-3.0） | 仅参考设计思路与参数口径；`BoundedStream.kt`、`LinuxEnv.kt`、`DevEnvironment.kt`、`TerminalScreen.kt` 均为自有 Kotlin 实现，未复制 Aiqyll 源码；项目整体同为 GPL-3.0 |

## v0.2.03 补充（2026-12-25）

| 项 | 来源 | 使用方式 |
|---|---|---|
| 原生 function calling 工具调用环境（对齐 Aiqyll） | Aiqyll V2.22 `feature/agent/domain/provider/{AIProvider,OpenAIAdapter,AnthropicAdapter,GeminiAdapter,ResponsesPayload}.kt`、`feature/agent/domain/tool/{AgentTool,ModelProjection}.kt`、`domain/workflow/{AgentWorkflow,StatefulAgentWorkflow}.kt`（GPL-3.0） | 参考工具调用触发/参数组织/回放配对/流式聚合/ToolResult 传输格式；`cloud/ai/CloudProtocols.kt` 用 org.json 独立实现三家原生 tools/tool_calls/tool_use/functionCall 请求与 SSE 解析；`core/ai/NativeToolCatalog.kt` 独立生成本项目工具 Schema 与 Aiqyll 风格结果 JSON/模型投影；`MiaoViewModel.kt` 复用现有 DevSandbox/ToolPolicy/交付校验执行工具，保留文本协议回退；未复制 Aiqyll 源码或 Hilt/SQLDelight 组件 |


## v0.3.00 模块化 Harness 参考实现与官方逆向模块

| 项 | 值 |
|---|---|
| 来源 | `D://Qyl//2026-12-27-15-59-42//03-code//reference//`（本项目开发文档配套参考实现，15 个 `.kt` + 2 组 fixture） |
| 使用方式 | 合入 `app/src/main/java/com/muyun/miao/core/module/`，按本工程编译/接口修复（重复 companion、注释嵌套、`DevToolResult` 复用与字段扩展、`ToolSchemaValidator` 常量、模块调用计数累计、Shell 语法等）；注册表/状态机/校验/策略为参考实现适配 |
| 许可 | 宿主 GPL-3.0；`official_reverse/scripts/re.sh` 适配自 13-Qyaill（GPL-3.0-only），随包附 GPL-3.0 全文 `LICENSE`；`developer_template` 为 MIT |
| 资产 | `app/src/main/assets/modules/official_reverse/`、`app/src/main/assets/developer-module-template/` |
