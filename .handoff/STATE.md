# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

## 1. 当前

- **阶段**：v0.1.64 界面与体验优化（versionCode 65）：询问按钮改为三色短标签（默认绿 / 询问淡蓝 / 危险红）；环境下载提示改为与输入框同宽 30dp 横条（仅名称+进度条）；开发沙盒页精简；存储空间新增细粒度清理项并优化图例；内置环境页/环境工具详情默认折叠；灵动岛/实时活动扩展阶段、详情、模型/供应商、步数与排队数；PRoot stdin 接 `/dev/null` + lite 超时 300s 修复超时；「简易环境」统一更名「开发环境」；**离线 compileDebugKotlin / assembleDebug 通过，APK 48,647,072 字节；未跑单元测试、未实机**
- **正在做**：已提交、推送 main 并发布 v0.1.64 测试版 Release（旧 v0.1.63 Release 已清理）；待实机验收 v0.1.64 及历史项
- **v0.1.63（已发布）**：左下角「询问」按钮、环境进度卡点击折叠 158dp、重新对话缩小、交付文件恢复单击预览、XML/Markdown 实时预览与刷新；env_call 程序名别名自动下载、quick-* 快捷脚本兜底、失败 4 次自动补齐；APK 48,636,336 字节
- **v0.1.62（已发布）**：工具调用/执行确认与移动数据安装确认改为聊天输入框顶部内联卡片；输入框左下角询问模式按钮；APK 48,617,044 字节
- **待实机验收（历史）**：v0.1.64（三色询问按钮、30dp 环境下载横条、沙盒精简、存储新增清理项、环境/工具详情默认折叠、灵动岛更多信息、开发环境超时修复、更名生效）及 v0.1.63/v0.1.62/v0.1.61 项
- **GitHub**：业务提交 `8bbbdc9` 已推送 main；已发布 Release v0.1.64（https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.64 ，单 APK 资产 `MuyunMiaoAI-v0.1.64-test.apk`，48,647,072 字节，sha256 `743e2629…05d94f`，Pre-release 标题「沐云杪AI v0.1.64（测试版）」）；旧 v0.1.63 Release 已清理（清理 tag 时提示远端无 v0.1.63 tag，422 Reference does not exist）；**每次开发完成必须上传 GitHub**（见 CONVENTIONS 发布）
- **做到哪了**：
  - v0.1.64（最新）：`ToolPolicy.AskMode` 标签改为 默认/询问/危险，`ChatScreen.AskModeChip` 改为绿/淡蓝/红三色与短标签；`EnvAutoInstallBanner` 改为 30dp 同宽横条（名称+进度条）；`WorkspaceScreen` 顶部大卡改紧凑条、文案精简；`SettingsDataScreen` 图例前 6、拆分细粒度项、新增清理动作（笔记/知识库/自定义插件技能/MCP/酒馆/子代理/开发产物/环境残留）与环境工具列表折叠；`SettingsEnvScreen` 精简基础卡与本地导入卡、`BuiltinEnvCard`/`EnvRecordRow` 详情默认折叠；`MiaoLiveActivity` 扩展 phase/detail/model/provider/queued 展示，`MiaoViewModel.publishLive` 各阶段上报；`LinuxEnv.run` 与宿主 sh stdin 重定向 `/dev/null`、lite 超时 300s/校验 180s、终端 180s；全项目用户可见「简易环境/简易开发环境」改为「开发环境」；版本 0.1.64/code 65；APK 48,647,072 字节 sha256 `743e262952725ec57f6394e0090f86a7fa40ec8321b808c4f7f31354bc05d94f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.64-20261220测试版.apk`（旧 v0.1.63 本地测试包已删）；未实机、未跑单测
  - v0.1.63：`ChatScreen.kt` `AskModeChip` 文案曾缩短为「询问」；`EnvAutoInstallBanner` 曾支持折叠 158dp；`AssistantCard` 重新对话缩小；`DeliveredFilesCard` 改 `pressableLong` 修复点击预览；`DevWorkspace.previewKind` 新增 `xml`/`markdown`，`JavaUiPreview.renderXml` + `DevPreview` `XmlPreview`/`MarkdownPreview` 500ms 轮询刷新；`DevEnvironment` 别名映射、缺失自动安装、`ensureQuickFallbackTool`、`inferEnvKeys`/`autoRepair`；`MiaoViewModel` 失败 4 次自动自愈；APK 48,636,336 字节；归档已清理
  - v0.1.59：`WebBrowser.kt` 搜索页前 5 条解析/反爬提示/URL 识别；`MiaoViewModel.kt` browse 单轮 3 次上限+长度裁剪+提示词禁本地任务联网；`DevEnvironment.kt` 网络检测（hasActiveNetwork/isOnUnmeteredWifi/isMeteredNetwork/hasPendingBuiltinInstalls）、autoInstallDefaults(allowMetered)、断点保留（取消/失败不清理）、clearIncompleteDownloads/incompleteDownloadsSize、脚本 curl -C - 续传与 apk 缓存；`MainActivity.kt` 流量询问 AlertDialog；`ChatScreen.kt` EnvAutoInstallBanner 输入框上方进度条；`MiaoBackgroundServices.kt` runningNotification 标题大字「沐云杪正在运行中...」、KeepAliveService 45s 心跳续锁、流式唤醒锁 6h + WiFi 锁；`BuiltinShell.kt` 内置即时终端/沙箱 + `TerminalScreen.kt` 重写（默认内置沙箱，可切 Linux 容器/Root）；`SettingsEnvScreen.kt` 清理未完成下载按钮；`turnFiles` 仅 write/append/edit 产物；版本 0.1.59 / code 60；APK 48,547,492 字节（sha256 4f58d0f1…f641）；未实机
  - v0.1.58：
  - v0.1.57：
  - v0.1.56：
  - v0.1.55：
  - v0.1.54：
  - v0.1.53：
  - v0.1.52：
  - v0.1.51：`ChatScreen` `AssistantCard` 移除长正文折叠（只保留思考链 `ReasoningStrip` 可收起，正文始终完整展示）；`LinuxEnv.run` PRoot 参数加 `--link2symlink` 并挂载 `/sdcard`←`/storage/emulated/0`，新增 `mountSummary()`/`checkSandbox()`；`DevEnvironment.apkInstallScript` 改为清残留→apk update→apk fix→apk add --no-cache（失败才 df/free + apk fix + -v）、6 镜像候选、`netFail` 精确匹配；`DevSandbox` 新增 `env_check`（env_list 带挂载摘要）+ `ToolRegistry` 别名 + `MiaoViewModel` 提示词 + `SettingsEnvScreen`「检测沙箱挂载与读写」；版本 0.1.51 code 52；未实机
  - v0.1.50：`dev-env.json` + `scripts/bootstrap.sh/.ps1` + `docs/DEV_SETUP.md` + settings.gradle 镜像优先/官方兜底；`ModelMetadataCatalog`（assets/models.json 46 模型 + model_sources.json 多源重试/TTL/磁盘缓存 + Aiqyll 匹配规则）；`ModelCatalog` 接入元数据优先级；`CloudChatService.fetchModelInfosWithDebug` + 调试弹窗/重试/复制；`ToolRegistry` 统一别名/环境检测/降级/建议 + 同轮失败调用缓存跳过；`LinuxEnv.diagnose*`；`installFromUrl` 3 次重试 + Range 续传 + 取消清理；`installBuiltin` 失败备用镜像重试；`finishAssistant` 持久化成功才允许完成 + Done 结束原因截断检测 + 未完整提示；`buildSystemPrompt` 重写为 dsh-Go/Aiqyll 单一路线；版本 0.1.50 code 51
  - v0.1.49（最新）：`DevEnvironment` 新增 `apkInstallScript`（df -h/free -m 资源检查 → apk fix → apk update --no-check-certificate → apk add --no-check-certificate，失败自动 apk add -v 重试抓详细错误）用于 quick/compile/reverse/android；`extractErrorSummary` 提取 ERROR/No space 等关键行；`EnvOpResult.log` 完整日志；失败消息带摘要 + 日志尾部 4000 字；`LinuxEnv` 输出裁剪 16k→40k；`DevSandbox` `DevToolResult.log` 透传、`shell_exec/shell-exec/shell_execute/bash/sh` 映射 `run`、run 提示改用 `env_call`、`<DEV_CALL>`/`<<DEV_CALL>>`/`<<<DEV_CALL>>>` 正则解析与剥离；`MiaoViewModel` 失败工具保留完整报错日志（30k）供复制、系统提示禁 shell_exec 并指引容器内命令；`ChatScreen` 工具失败默认展开 + `ErrorLogCopyPill`「报错日志详情 · 点击复制」（工具行与 AI 回复错误处）+ 移除输入框 `ContextUsageChip` 上下文使用量；`SettingsEnvScreen` 报错日志详情卡 + 点击复制报错原因；手册与版本 0.1.49 code 50
  - v0.1.48（最新）：`DevEnvironment` Alpine 四镜像并行测速写最快源 + `installFromLocalFile`（zip/tar.gz/单文件本地一键导入/识别启动脚本/取消清理）；`LinuxEnv` `/root/env` 绑定、20ms 轮询、`updateApkRepositories`/`extractTarGz`；`SettingsEnvScreen` 本地一键添加卡片/确认弹窗/重复任务阻断；`AiModelConfig/AiConfig` 增 `inputTokens`（总窗口/输入/输出三项独立、0=跟随自动）与 `ModelCatalog.normalizeSaved` 保留 0 语义、`contextBudgetChars` 按输入上限计算；`CloudChatService` 拉取候选 URL/404-405 切换/fullUrl/limit.context/input/output 解析；`ChatScreen` TextFieldValue 光标保持、长按灯泡优化要求弹窗、上下文占用小条；`PetActions` + 30 个 `pet_action_01..30.png`（3 张原图 k-means 分列抠图透明化）点击循环切换+空闲随机日常动作+动效；版本 0.1.48 code 49
  - v0.1.47（最新）：移除与内置逆向/系统能力重复的 7 个 `phone_*` 工具与「启用手机控制」独立开关/`phoneControlEnabled` 字段（旧 phone_* 调用返回迁移引导，`app_launch`/终端保留 PhoneControl 共用实现）；`read_file` 小文件 ≤24KB 从 offset 起完整返回、大文件 limit 下限 2000/上限 60000、宽松 JSON 保留 offset/limit 等数值字段、截断提示不再建议对已有文件 append_file；工具调用先插入「执行中」工具行并每 500ms 刷新阶段/百分比/字节/日志尾/已用时，`runDevIoBlocking` 监听取消调用 `DevEnvironment.cancelActiveTask()`；`CloudChatService` 增加 90 秒流式空闲超时；文档/手册/版本 0.1.47 code 48 同步
  - v0.1.46（详见本节下方 2026-12-19 03:45 记录；compileDebugKotlin/assembleDebug 通过，APK 33,727,214 字节 sha256 `9c817a687e31bceb0a7b90155304b26063ebb576f2a85adb54f5ee5b4dd4e6c8`，归档 `a沐云杪AI-v0.1.46-20261219测试版.apk`）：`DevWorkspace` 根探测/目录状态缓存、`inside`/`relPathOf` 快速路径、`writeResolved` 单次解析写入；`DevSandbox` 写文件不回读计行、`read_file` 单遍流式窗口读取、`stripStreamingCalls` 无标记快路径+预编译正则、删除重复别名；`DevEnvironment/LinuxEnv` 进度流 `EnvInstallProgress`+`EnvCancelToken`+`cancelActiveTask`+`ensureLinuxBase`，安装/下载串行锁、流式行进度/真实字节进度、取消终止进程/断开连接、清理 `.part`/半成品目录/标记、`manifest` 缓存、`lastUsedAt` 60s 节流、状态查询短缓存、`cleanupTemp`；`SettingsEnvScreen` 进度卡+取消按钮+finally 状态恢复；`McpService` 会话复用/失效重建/invalidateAll；`LocAmcpCatalog` 缓存；`PhoneControl` Root 缓存；`DataWorkspace` 根缓存+`dirSize` 复用；`MiaoViewModel` 流式增量省复制/跳过未变写入、`updateMessage` 单遍、`mergeLocAmcpTools` 去重、引擎重启清会话、`web_preview` 工作区校验、启动后台预释放 Alpine；`ChatScreen` 输入 `State<String>` 缩小重组范围；移除废弃 `Screen.SettingsLocAmcp` 与重复别名；版本 0.1.46/code47
  - v0.1.45：新增 `core/dev/CodeUiPreview.kt`（Python Tkinter/ttk·PyQt·PySide·Kivy、C/C++ GTK·Win32·Qt·ImGui、C# WinForms/WPF/MAUI、Kotlin Compose → HTML 界面渲染，无界面回退类/函数结构）；`DevWorkspace.previewKind` 增 `codeui`（py/c/h/cpp/cc/cxx/hpp/hh/cs/kt）、`DevSandbox` 预览/运行分支与 `ui/dev/DevPreview.kt` `CodeUiPreviewView`（500ms 轮询文件改动自动刷新）；`ConversationModelSheet.kt`/`SettingsProviderEditScreen.kt` 模型行文本区改 `horizontalScroll`+`softWrap=false`（不再省略号截断）、`SettingsModelEditScreen.kt` 档位/默认强度行横向滚动；`MiaoViewModel.kt` 新增 `isExplicitlyDone`（仅状态标记，不续跑）、`finishAssistant`/`stopGeneration` 不再伪造「已完成，共交付 N 个文件」、开发轮次未声明完成时走 `OverlayPhase.DELIVERED`（新增，strings `overlay_state_delivered`=已交付文件）、通知标题改「本轮结束」、未配置云端早退不再报已完成；`MiaoLiveActivity.kt` 通知权限校验 + 发送后 `activeNotifications` 校验 + 被移除/超时后补发 + IMPORTANCE_MIN 渠道删除重建 + 锁屏 PUBLIC + `status()`/`openPromotionSettings()`，`SettingsNotificationsScreen.kt` 实时活动卡片显示状态与授权入口；guides `dev-sandbox.md`/`thinking-delivery.md`/`notifications.md` 同步。
  - v0.1.44：`ModelCatalog.kt` deepseek-flash→上下文 1M/输出 384K（393,216）支持思考；`CloudChatService.kt` `parseTokenNumber`（数字/字符串/K·M）、`findIntDeep` 深层元数据解析与缺 ctx 用自动识别（不再 128K 压回）；`SettingsModelEditScreen.kt` 输出预设加 262K/384K；`DevSandbox.kt` 删除旧单参 `parseCallJson` 重载、占位名/嵌套参数/缺 tool/字段别名/驼峰别名纠偏、env_install name 兼容、tools 加 data_list；`MiaoViewModel.kt` 删除自动续跑守卫/nudge 与相关常量正则、工具输出头尾截取、Android 构建命令提示；`ChatScreen.kt` 移除 nudge 标签/图标、加 data_list 标签；`CloudChatService.kt`/`CloudProtocols.kt` 流式完整性（[DONE]/finish_reason 必须、单行解析容错、delta/message 回退、异常 finish 不被覆盖、reasoning 算有效输出）；`DevEnvironment.kt`/`LinuxEnv.kt` android 环境改 openjdk17-jdk、Google 源回退、build-tools 36/35/34、ARM 全目录替换、JAVA_HOME/GRADLE_OPTS、15 分钟超时、输出保留头尾；guides `builtin-env.md`/`dev-sandbox.md`/`chat.md` 同步。
  - v0.1.43：`DevSandbox.kt` 协议纠偏（`PLACEHOLDER_TOOL_NAMES`/`KNOWN_TOOL_NAMES`；`parseCallJson` 解嵌套 arguments 并按 path/content/command 等推断真实工具；未知/占位工具统一返回白名单+合法 `<<<DEV_CALL>>>` 模板；DSML 占位名同纠偏；`tools` 增 append_file；`read_file` 支持 offset/limit 与截断提示；`write_file/append_file` 写入后内容完整性校验 `contentWarnings`）；`DevWorkspace.kt` 新增 `appendText`；`MiaoViewModel.kt` 计划句正则扩展（先…并/再写…、重写…并补齐…）、`unfinishedCall` 守卫与协议要求提示、系统提示新增【协议纠偏 · 强制真实工具执行】与 append_file/read_file 说明、计划模式/项目工具集加 append_file；`ChatScreen.kt`/`BackgroundTasksScreen.kt` 加 append_file 标签图标；`guide/dev-sandbox.md` 同步。
  - v0.1.42：`MiaoBackgroundServices.kt` 保活增强（`KeepAliveHelper` 开关持久化/15 分钟看门狗 Alarm/电池优化白名单/应用设置/流式唤醒锁；`MiaoKeepAliveService` WakeLock+WifiLock、`stopWithTask=false`、`onTaskRemoved` 1.2s 拉起、START_STICKY；`MiaoKeepAliveReceiver` 看门狗广播；Manifest 加 WAKE_LOCK/ACCESS_WIFI_STATE/CHANGE_WIFI_STATE/REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 与 receiver；`BackgroundTasksScreen` 保活增强卡与状态/按钮）；`MiaoViewModel.retryInterruptedTurn` + `ChatScreen` 失败消息下「重新对话」按钮；`MiaoViewModel` 自动续跑（`DEV_MAX_CALLS=120`、`MAX_DEV_AUTO_CONTINUES=8`、`isDevDoneText(body, heavy)` 强完成标记、`partialDelivered`/`apkUnfinished`/`progressOnly`/`remainingTodo`/`emptyInvalid` 判定、APK 工具输出 `.apk` 检测、提示词禁止分段交付与 APK 构建指引）；新增 `core/dev/JavaUiPreview.kt`（Android XML 布局/程序化控件、Swing、类结构 → HTML）+ `DevWorkspace.previewKind` 增 `java` + `DevSandbox` java 预览 + `DevPreview` 500ms 轮询实时刷新与 `JavaPreview` WebView；guides `keepalive` 相关 `chat.md`/`dev-sandbox.md`/`thinking-delivery.md` 同步。
  - v0.1.41：`MiaoViewModel.kt` 假性停止守卫（开发上下文无工具调用且正文命中进度汇报意图/未勾选 `- [ ]`/≤48 字冒号结尾，或仅思考/空正文且未交付文件 → 追加 `nudge`「自动续跑」tool 消息并继续，最多 2 次；明确完成/交付不触发；普通对话不触发）、系统提示【禁止只说不做·必须闭环】+ Markdown 任务清单 + 禁止 `dev_call_placeholder`、`DevSandbox.kt` 占位工具错误附可用工具与正确格式示例、`ChatScreen.kt` 加「自动续跑」工具行；`DevEnvironment.kt` compile 加 kotlinc 2.0.21、android 加 Gradle 8.11.1 + platforms 35/34 + build-tools 34.0.0、超时 1800s、`LinuxEnv.kt` verify 同步；`ChatScreen.kt` `ReasoningTickerWindow` 50ms 节流 + 640 字尾窗 + 180ms 线性动画、移除每 token 滚动协程、`labelPulse` 改 graphicsLayer 延迟读取、思考中跳过摘要计算；`guide/builtin-env.md`/`dev-sandbox.md` 同步。
  - v0.1.40：`MiaoViewModel.kt` `DEV_MAX_CALLS=72`（原 12）、移除 `calls.take(4)` 限制全部顺序执行、系统提示新增【项目路径规范】与「一次开发完」指引（相对项目根路径/不加分类前缀/可多调用块），`deriveProjectName` 宽泛词黑名单（应用/安卓应用/网页/继续…）+ 取英文项目标识（GHInstaller）、`executeDevCall` 强制以绑定项目名覆盖模型传入 project；`DevWorkspace.kt` `sanitizeSegment` 替换 `/`、`resolveTarget` 项目模式统一规范化 `<分类>/<项目名>/<相对路径>`（去首段分类与项目名、按扩展名归类）；`DevSandbox.kt` 移除 `pathWithProject`、新增 `resolveExisting` 读写同规则（读取/运行/预览/删除/cat/rm 全部接入）；`guide/dev-sandbox.md` 同步。
  - v0.1.39：`MiaoViewModel.kt` 删除 `emptyBodyRetries`/`continuations` 与全部「系统提示：继续输出…」重发（空正文补全 3 次、正文截断续写、开发工具截断续写全删），保留 DEV_CALL/MCP 工具执行循环；`finishAssistant`/`stopGeneration` 在仅有思考无正文时正文留空（沿用 `AssistantCard` 纯思考行展示），完全无内容回退「（模型没有返回内容）」；`CloudProtocols.kt` OpenAI 请求对齐 Aiqyll（o 系/gpt-5 → `developer` 角色 + `max_completion_tokens`；o 系/gpt-5/kimi-k3/deepseek-reasoner 不发送 `temperature`；Responses API 同步）；`ChatScreen.kt` 清理 `continue`「自动续写」标签/图标；`ModelCatalog.kt` 移除不再使用的 `MAX_OUTPUT_CEILING`；`guide/chat.md` 同步原样输出说明。
  - v0.1.38：`core/ai/ModelCatalog.kt`（模型上限自动识别 + 合并规则）；`CloudProtocols.kt`（`reasoning_details`、按 `contextTokens` 裁剪历史、Gemini 截断上报）；`CloudChatService.kt`（流读到 `[DONE]`/EOF 再结束保留尾包与 usage、`fetchModelInfos` 解析 `/models` 元数据）；`MiaoViewModel.kt`（请求输出上限取模型配置/识别值、空正文补全 3 次+末次停思考、正文截断续写、开发/MCP 上限与未启用工具明确提示、按轮即时结算 token+取消估算+插话带入、发新消息清旧成本、背景图开关 `setWallpaperExtractTheme`、移除 `applyThemeFromImage/applyThemeFromWallpaper`）；`CostEstimator.kt`（去 0 价行 + 默认价兜底）；`Models.kt`/`MiaoStore.kt`（`AiConfig.contextTokens`、`AiModelConfig.defaultEffort`、`WallpaperConfig.extractTheme` 持久化）；`ChatScreen.kt`（发送/插话 `palette.primary`、停止 `palette.danger`）；`SettingsAppearanceScreen.kt`（背景图与主题色单卡+开关）；`SettingsModelEditScreen.kt`（`ModelParamsForm`/`ModelConfigSheet` 共用表单与内联参数弹层、自动识别预设、默认思考强度）；`SettingsProviderEditScreen.kt`（点模型行开弹层、添加/拉取自动预填参数、模型行显示上限）；`SettingsProviderDetailScreen.kt`（列表显示识别值）；`MainActivity.kt`（移除 onEditModel 传参）。
  - 手机控制：`core/device/PhoneControl.kt` + `MiaoAccessibilityService`（无障碍全局动作）+ 所有文件访问/Shizuku 检测/Root 检测（`su` 多路径探测）；权限模式 自动/无障碍/Shizuku/Root；AI 工具 phone_list_files / phone_read_file / phone_open_app / phone_open_url / phone_action / phone_shell / phone_status（仅允许 /storage/emulated/0 范围路径，无权限返回明确引导）；系统提示注入手机控制工具说明。
  - 内置浏览器：`core/dev/WebBrowser.kt`（normalizeUrl/searchUrl/fetchText/stripHtml）+ `BrowserScreen`（WebView、地址栏、搜索、后退/前进/刷新/首页）；AI 工具 browse（open 打开网页跳转内置浏览器；read 抓取网页正文）与 phone_open_url；`MiaoViewModel.executeDevCall` 消费 pendingBrowserUrl → MainActivity 自动 push Screen.Browser(url)。
  - 终端 `TerminalScreen`：沙盒基础命令（mkdir/ls/cat/echo/pwd/rm，`DevSandbox.runCommand`）与 Root 模式 su shell（自动识别）。
  - 通知：`SettingsNotificationsScreen`（允许通知/一轮完成/出错或被停下/等你确认/向你提问/实时活动）；`MiaoNotificationCenter`（POST_NOTIFICATIONS、通知渠道、后台完成/错误/提问/确认通知；前台不打扰）；`MiaoApp.isForeground` 跟踪；`FeatureSettings` 持久化。
  - 灵动岛（v0.1.20 改版）：移除应用内黑色 `DynamicIsland` 胶囊；改为 `core/device/MiaoLiveActivity.kt` 系统实时活动通知（`miao_live` 渠道，静默常驻进度通知；API 36+ 附 `android.requestPromotedOngoing` + `ProgressStyle` + `shortCriticalText` 由系统提升为 Live Update 进灵动岛/锁屏/状态栏，低版本回退普通进度通知；点击跳会话）。
  - 聊天输入框改矮（文本区 42dp / 15sp）；余额紧凑单行胶囊（46dp 高，桌宠 32×42 不再遮挡消息）；助手消息一体化卡片（`AssistantCard`：顶部淡色思考区 `ReasoningStrip` + 发丝线 + 回复正文）；设置搜索框占位「搜索设置」。
  - 悬浮球优化：任务开始自动展开气泡、终态停留 2.6s 自动收起（用户点球后手动）；`OverlayPolicy` 120ms 流式合流；优化提示词也上报悬浮球/实时活动/TaskRuntimeState。
  - v0.1.21：余额显示恢复旧排列（`WhaleBalance.kt` 90dp 气泡 + 桌宠）；`ReasoningStrip` 默认收起仅显示「思考 · 摘要」一行；交付文件卡片移到 AI 回复正文下方（`MiaoViewModel` 把 files 挂到 assistant 消息，`attachDeliveredFilesToReply` 兼容旧会话）；全部功能加搜索框并去重（集中悬浮球/防烧屏/后台运行 + 内置环境/使用手册/导出项目源码）；使用手册 `ui/manual/` + 13 篇 `assets/docs/guide/*.md`（`Screen.Manual`）；内置环境 `core/dev/DevEnvironment.kt` 四套（android/quick/reverse/compile）+ AI 统一工具目录 `Mychangwu/环境/`（manifest.json/工具清单.md、`env_list/env_install/env_call/env_remove`、已存在复用不重复下载）+ `SettingsEnvScreen`/`Screen.SettingsEnv`；`SettingsDataScreen` 增占用项与逐项自定义删除；`DevWorkspace.exportSourceZip` + `exportProjectSource` 导出源码 zip 到 `Mychangwu/导出/`。
  - v0.1.22：顶部栏一体化渐隐（`TopBarFrostedBackdrop` `bgTop` 渐变 + `palette.glass` 胶囊）；桌宠缩小（30×36/36×44dp）长待余额左侧并沿输入框上沿全宽走动、余额气泡缩小；`DevWorkspace.listProjects/createProject/exportSourceZip(root, project)` + `MiaoViewModel.bindConversationProject/unbindConversationProject/exportProjectSource(project)` + ChatScreen「项目」胶囊与 `ProjectPickerSheet`（绑定后自动归入侧边栏同名会话文件夹）+ `ExportSourceDialog` 自定义选择导出项目；真实内置环境：`LinuxEnv.kt` + 内置 PRoot（`jniLibs/{arm64-v8a,x86_64}`）与 Alpine rootfs 资产（`assets/container/alpine-rootfs-*.bin`），`DevEnvironment` 四套环境改真实容器 `apk`/SDK 安装（不再脚本），`SettingsEnvScreen`/`TerminalScreen`/`DevSandbox` 接入；Skills 主动引用（ChatScreen 技能按钮/标签/`SkillPickerSheet` + `sendMessage(raw, forcedSkillName)`）；设置中心移除悬浮窗助手/防烧屏/内置环境/对话与记忆入口，存储空间改名「存储空间」，全部功能重排常用在前。
  - v0.1.23：`DevSandbox` 多调用/流式隐藏/宽松解析/未完成检测；`MiaoViewModel` 请求 maxTokens 下限 8192、多调用顺序执行、截断（缺 END/解析失败/finish_reason=length）自动续写最多 2 次、`turnFiles` 汇总挂到最终回复、空正文回退不再倾倒思考、`planMode/taskStartedAt/lastTaskDurationMs`；`AssistantMarkdown.kt` + `ChatScreen` 视频风格紧凑输出（纯思考中间步骤一行条、正文 13.5sp/20sp、代码块软底等宽、`StreamingStatusPill`）；`ui/workbench/WorkbenchPanel.kt` 右侧滑出「开发工作台」（信息 Tab 统计/设置/计划模式 + 直显 Tab 扫描 HTML/WebView 预览/自动刷新/点选 JS 桥/涂画 Canvas/发送 AI）；`MainActivity` 状态栏纳入顶部渐变模糊 backdrop、顶栏工作台圆钮、页面层 statusBarsPadding；输入框有内容时不透明、打开附件/引用/技能/项目层前隐藏输入法；AllFeatures 改名更多功能并移除使用手册/对话详情。
  - v0.1.24：`ChatScreen` 流式滚动改为底部锚点 + `stickBottom`（用户上滑暂停跟随/回底恢复）+ 增量无动画 `scrollToItem`（修复每 token 重启 `animateScrollToItem` 与长消息滚到消息顶部导致的抽搐）；移除 `animateItem()`；`ReasoningStrip` 摘要行 `weight(1f)` 固定箭头；`AssistantMarkdown.kt` 字号对齐 dsh-Go：正文 16sp/26.4sp、h1 20sp、h2 18sp、h3 16.5sp、代码/行内代码 14sp（0.875 倍）/21.7sp，新增 `MdInlineText` remember 缓存行内解析，已完成块不重复重排。
  - v0.1.25：`ChatScreen` 思考流式展开改固定三行实时窗口 `ReasoningTickerWindow`（`reasoningTickerTail` 尾部 1200 字、无界 Layout 测量、graphicsLayer 线性 160ms 上滑；`ReasoningStrip` 新增 `active`，摘要取首行；`AssistantCard` 有思考流式时不再显示占位行）；贴底跟随移植 Aiqyll 锚点式逐帧校准（`followBottom` + `LaunchedEffect(listState)` 每帧 `scrollToItem(lastIndex, Int.MAX_VALUE)` + `streamTick` 旁路，拖拽即暂停、回底恢复）；AI 输出全宽（`BoxWithConstraintsCompat` 回传完整宽度，助手 `bubbleMax = maxBubbleWidth`，用户气泡 82%）；开发直显重写为 `MiaoLocalWebPreview`：虚拟源 `https://muyun.local/` + `shouldInterceptRequest` 读取 Mychangwu 本地资源，加载/错误重试态、扫描错误提示、滚动位置保留、外链拦截；Manifest 增加 `usesCleartextTraffic=true`。
  - v0.1.26：顶部毛玻璃录制层恢复全屏坐标（`statusBarsPadding` 移到 `AnimatedContent`）修复错位重影；`LinuxEnv.isEnvInstalled` 增加 rootfs 符号链接安全工具校验，`DevEnvironment.installBuiltin(force)` 安装后容器内二次校验失败不写标记/记录、`refreshSizes` 过滤失效环境记录并共享大小记 0、reverse/android 脚本严格失败；`bindConversationDir/Project` 自动建/复用同名文件夹并收纳同名绑定会话，侧栏会话项缩小且同名目录标签不重复；直显 `PICKER_INSTALL_JS` 拦截 pointer/touch/mouse/focus 防输入框弹键盘、`pointerup` 选区，`PickedDraft` 多选逐项要求「完成（N）」汇总发送并 `onBackToChat` 回聊天；`ProjectPickerSheet`/`SkillPickerSheet` 加 `imePadding`，技能弹层加搜索与图钉置顶（`MiaoStore.pinned_skills`/`togglePinnedSkill`）；`AssistantCard` 去 GlassCard 边框无框铺排。
  - v0.1.29：`AssistantMarkdown.kt` 正文缩到 14sp/行高 21sp、标题 17/15.5/14.5sp、代码 12.25sp、块间距 4dp，超 12 行代码块折叠为前 8 行可展开；`ChatScreen.kt` `AssistantCard`/`ReasoningStrip`/`ReasoningTickerWindow`/`SkillUsedRow`/`DevToolMessage`/`ToolResultBubble` 同步缩小，`DeliveredFilesCard` 参考 dsh-Go ArtifactCard 超 4 个折叠并显示路径·大小；`buildSystemPrompt` 精简回复规则与开发流程；新增 `core/dev/ReplyArtifacts.kt` + `MiaoViewModel.autoDeliverReplyArtifacts` 把回复里完整 HTML/SVG 围栏块自动写入 Mychangwu（绑定项目时进项目子目录，已存在覆盖更新）并替换为一行产物提示。
  - v0.1.30：`DevSandbox.kt` 新增 DSML invoke/parameter 解析（`parseDsmlCalls`，容忍竖线/空格/换行、XML 实体还原）、`stripCalls`/`stripStreamingCalls`/`hasUnfinishedCall` 隐藏并续写半截标签；`MiaoViewModel` 提示词兼容 DSML 并把交付摘要改为清晰分点；`AssistantMarkdown.kt` >12 行代码块默认完全收起且新增 `secondary`；`ChatScreen.kt` 思考链（参考 dsh-Go/Aiqyll）：active 自动展开三行实时窗口，streaming 结束自动收回首行摘要（剥 Markdown 记号），手动展开用次级 Markdown。
  - v0.1.31：`ui/workbench/WorkbenchBrush.kt` 移植 Aiqyll `LiveDevBrush.kt`（四色墨水 RED/BLUE/GREEN/YELLOW、黄垫深色 keyline、笔宽 2/4/7dp 循环、BrushState 撤销/清空、单指画双指滚、光晕双层、composeAnnotatedBitmap 预留）；`WorkbenchPanel.kt` 点选 JS 改 `__muyunPickMarks` 持久高亮 + `__muyunSyncPicks(selectors)` 同步（刷新/移除还原），新增 `pickMulti` 单选/多选切换、重复项去重、涂画工具条（四色/笔宽/撤销/清空）、涂画可仅标注发送并带颜色笔数；`ChatScreen.kt` 附件补漏（文本文件读取内容发送、图片占位、仅附件可发、气泡标签）、草稿存 `MiaoViewModel.chatDraft` 跨页保留。
  - v0.1.32：`MiaoViewModel.sendMessage(steer)` 任务中插话取消当前生成保留上下文续写；`ChatScreen` 长按 AI 消息菜单（复制/引用/再次回答/补充）、引用条、插话发送键、@ 面板开发项目区；自动项目文件夹（`deriveProjectName`/`ensureDevProject`/`projectOf` + `DevWorkspace.resolveTarget`/`DevSandbox.pathWithProject` 项目子目录）；`ChatFolder.boundProject` + 抽屉默认折叠文件夹/编辑弹窗/绑定项目；新增 `DataWorkspace`（MuyunData 环境/软件/数据/模型/配置 + 清单 + 增删）、环境从 Mychangwu 迁出并自动迁移、`data_list` 工具、存储页统一数据管理区。
  - v0.1.33：内置 LOCAmcp MIT 二进制 `jniLibs/{arm64-v8a,x86_64}/liblocamcp.so` + `LocAmcpServer`（127.0.0.1:15399 随机 Token、MuyunData/软件/LOCAmcp 工作目录、日志/状态流）+ `LocAmcpCatalog`；`McpServer.builtin` + `ensureLocAmcpEntry/startLocAmcp/stopLocAmcp/refreshLocAmcpTools/setLocAmcpCategoryEnabled` + `adaptedLocAmcpCall`（web_preview→内置浏览器、app_list/app_launch→原生）；新增 `SettingsLocAmcpScreen`、路由/设置/更多功能入口与 `locamcp.md` 手册、许可证与 PROVENANCE；长按消息改底部 `MessageActionOverlay`（预览+图标+副标题，参考 dsh-Go/Aiqyll）；任务中发送新增 `queue` 模式（`queuedSends`/`pendingQueueCount`）与输入区「立即读/排队完成」切换。
  - v0.1.34：`MainActivity.kt` 会话文件夹行缩小（图标 13dp / 名称 11.5sp / 副标题 9sp / 徽标 8.5sp / 编辑按钮 24dp）；界面文案全面去内部名称（设置页、更多功能、设置中心、MCP 说明、关于页、手册 `reverse-control.md`），工作目录改 `MuyunData/软件/逆向工具`；`BuiltinPermissions.kt` 新增分组权限规则与缺权提示；`SettingsLocAmcpScreen.kt` 重写为内置能力页（总开关、权限授权状态区、分组所需权限/状态/去授权/禁用态）；`MiaoViewModel.kt` 自动就绪 `ensureLocAmcpReady`、默认启用策略按权限过滤、`setLocAmcpCategoryEnabled` 开启前校验、`syncBuiltinPermissions` 收回自动关闭、工具运行前 `denialForTool` 校验、提示词拆分「内置逆向与系统能力（直接调用）」、工具行「内置工具 · 工具名」。
  - v0.1.35：`SettingsPhoneControlScreen.kt` 重写为「设备控制与权限」并合并原逆向与系统控制页（缺少权限检测列表/去授权/重新检测、手机控制四项权限真实检测与模式、内置逆向总开关与分组权限开关、手机控制工具）；`MiaoIcons.Shield` 盾牌图标；设置中心/更多功能合并入口、旧 `SettingsLocAmcp` 路由重定向；`ChatScreen.kt` Skills 按钮改「@」`ComposerGlyphButton`；`WorkbenchPanel.kt` 删 Agent 预设、模型点击开 `ConversationModelSheet`、深度思考点击切换 `setConversationReasoningEffort`、权限行真实检测并进权限页、底部对话改使用手册；`ManualScreen.kt` 圈形「进入功能」/「打开功能页面」/相关章节跳转（参考 Aiqyll），`ManualCatalog` 与五篇 guide 同步。
  - v0.1.36：`ChatScreen.kt` 加号新增 `ApkPickerSheet` 提取已安装 APK 到 Mychangwu/应用+引用+预填逆向请求、`.apk` 引用按路径提示 AI；`SettingsSkillsScreen.kt` 长按多选卸载+底部栏+确认、`MiaoViewModel.deleteSkills/skillsTab`、详情正文折叠；`AssistantCard` 长回复折叠/点击内容收起、`ReasoningStrip` 点击内容收起；`WorkbenchPanel/WorkbenchBrush` 点选 JS 仅 click 选中允许滑动、涂画双指滚动、全屏查看、控件/涂画 AI 可读预填输入框、`HtmlUiConverter.kt` 转 Python(PyQt5)/C(GTK3)；`SettingsPhoneControlScreen.kt` 布局重构（总开关置顶、模式在授权状态上、缺权检测、分组工具合并），`syncBuiltinPermissions` 权限新满足自动开启默认分组。
  - v0.1.37：`WhaleBalance.kt` 余额气泡点击刷新+Animatable Q弹回弹（`onRefreshBalance`）；`ChatScreen.kt` 提示词优化完成按钮变「撤回原内容」/输入新内容恢复优化（`promptOriginal/optimizedInput/promptCanRevert`、全屏同步）、`Composer(showProject=state.messages.isEmpty())` 对话开始隐藏项目按钮、`requiredSize(36.dp)` 固定按钮防挤压；`CloudProtocols.kt` 解析 OpenAI `finish_reason` 与 Anthropic `stop_reason`；`MiaoViewModel.kt` 空正文补全最多 2 次且 `maxTokens` 翻倍。
  - 后台运行 `MiaoKeepAliveService`（前台保活 + specialUse FGS）。
  - 防烧屏（Aiqyll 完整移植，v0.1.19）：`core/device/antburnin/`（`AntiBurnInService` 扫描线 / 任务运行时黑屏、`AntiBurnInBlackActivity`、`AntiBurnInSettingsRepository` DataStore 模式与参数、`AntiBurnInBlackState`、`TaskRuntimeState`）+ `ui/settings/AntiBurnInSection.kt`、`SettingsAntiBurnScreen.kt`；4 档模式（关闭/始终防烧屏/仅任务运行时/任务运行时黑屏），线宽/间隔/速度实时生效、预览、恢复默认、悬浮窗权限引导。
  - 悬浮窗助手 / 悬浮球（Aiqyll 完整移植，v0.1.19）：`core/device/overlay/`（`OverlayFeed` 状态总线、`OverlayWindowGeometry`、`OverlaySettingsRepository`、`OverlayController`、`AgentOverlayService` 双窗口 ComposeView、`OverlayBubble`、`OverlayAgentModels`）+ `assets/overlay/whale_girl.webp` + `ui/settings/OverlaySettingsSection.kt`/`OverlaySettingsViewModel.kt`/`SettingsOverlayScreen.kt`/`OverlayWidgets.kt`；`MiaoViewModel` 上报任务开始/思考/回复/工具阶段/token/余额/结束/取消；notification 渠道 `anti_burn_in_service`/`agent_overlay`；Manifest 新增 dataSync 服务与黑屏 Activity。
  - 拉取模型后自动移除无效模型：`SettingsProviderEditScreen` 拉取成功按最新清单清理已保存模型/模型配置并修正当前模型；`SettingsProviderDetailScreen` 测试连接成功调用 `vm.pruneProviderModels`；总开关 `autoPruneModels`。
  - 子代理：`SubAgents` 4 个预设角色（researcher/coder/reviewer/writer）；AI 工具 subagent 独立调用云端模型并写入 `subAgentRuns`（持久化 subagent_runs_json）；`SubAgentScreen` 展示角色与执行记录；`BackgroundTasksScreen` 展示当前生成状态/最近工具调用/后台开关。
  - 引用文件和对话：ChatScreen 输入 @（或点输入框 @ 按钮）打开 `ReferencePickerSheet`（Mychangwu 文件 + 最近对话），引用以 chip 显示在输入区上方；发送时拼接 `[引用文件/对话：名称]` 上下文，用户气泡只显示正文 + 引用标签。
  - 酒馆：`TavernCard`（名称/人设/开场白/场景）+ 默认 2 张角色卡；`TavernScreen` 增删改与开始对话（开场白作为首条消息、会话 tavernCardId 持久化、系统提示注入角色设定）；`Models`/`MiaoStore` 已存储 tavern_cards_json。
  - 全部功能页 `AllFeaturesScreen`（参考 dsh-Go 网格：当前对话 / 扩展 / 自动化与开关）；设置搜索框 `SettingsCenterScreen`；数据管理重写为「存储空间分析与清理」（8 类占用占比条 + 单项清理确认：对话/附件/缓存/子代理记录）；思考过程翻译（`features.thinkingTranslate` + `vm.translateText` 在思考展开处点翻译）。
- **卡在哪**：未实机；Shizuku 已接入 binder 依赖与应用内授权弹窗，待实机确认 Shizuku 服务版本与授权弹窗（Shizuku 服务未运行且无 Root 时仍需用户先在 Shizuku 内启动服务）；通知/悬浮窗/无障碍/所有文件访问均需用户在系统设置授权；browse/subagent 依赖真实云端 Key 输出合法 JSON；待实机逐项验证

## 2. 下一步（按优先级）

1. 实机验收 v0.1.64：询问按钮 默认（绿）/询问（淡蓝）/危险（红）；环境下载 30dp 横条与输入框同宽仅名称+进度条；开发沙盒页精简布局；存储空间新增清理项（笔记/知识库/自定义插件/MCP/酒馆/子代理/开发产物/环境残留）与折叠详情；内置环境/工具详情默认折叠；灵动岛显示阶段/详情/模型/步数/排队；开发环境（lite）执行等待输入类命令不再超时与「开发环境」文案
2. 实机验收 v0.1.63（询问按钮旧版缩字、进度卡折叠、交付文件单击预览/长按菜单、md/xml/java/py/c/c++/cs 实时预览刷新、程序名 env_call 自动下载、失败 4 次自愈与 quick-* 快捷工具）
3. 实机验收 v0.1.62/v0.1.61/v0.1.60 历史项（内联确认卡、三档询问、图片多模态、产物分享、终端通配符、Gradle 镜像、高危确认闸门、Key 加密、协议修复）
4. 后续批次：真实云端 Key 验证 browse/subagent 长文本；本地 MNN/语音/RAG；MCP OAuth/stdio

## 3. 最近一轮做了什么

### 2026-12-20 01:35 — v0.1.64：询问按钮三色短标签 / 环境下载横条 / 沙盒与存储精简 / 环境详情折叠 / 灵动岛扩展 / 开发环境超时修复与更名（versionCode 65）
- 7 项：`AskMode` 标签 默认(绿)/询问(淡蓝)/危险(红)；`EnvAutoInstallBanner` 30dp 同宽横条仅名称+进度条；`WorkspaceScreen` 顶部大卡改紧凑条并精简文案；存储页拆细粒度项+新增清理动作+图例前 6；`SettingsEnvScreen`/`SettingsDataScreen` 环境工具详情默认折叠并精简；`MiaoLiveActivity`+`publishLive` 扩展阶段/详情/模型/供应商/步数/排队，旧版 BigTextStyle；`LinuxEnv.run`/宿主 sh stdin `/dev/null` + lite 超时 300s/校验 180s/终端 180s；全部用户可见「简易环境」更名「开发环境」。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,647,072 字节 sha256 `743e262952725ec57f6394e0090f86a7fa40ec8321b808c4f7f31354bc05d94f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.64-20261220测试版.apk`（旧 v0.1.63 本地测试包已删）；**未实机、未跑单测**。

### 2026-12-20 01:05 — v0.1.63：询问按钮精简 / 环境进度可折叠 / 重新对话缩小 / 预览修复与 XML·Markdown 实时预览 / 环境自动补齐与失败自愈（versionCode 64）
- 需求：左下角按钮文案缩短为「询问」；安装环境进度条点击缩小/折叠宽度并可再次展开；「重新对话」按钮改小；恢复交付文件等点击直接预览，支持 Java/py/C/C++/C#/xml/md 实时预览且文件变化同步刷新；AI 调不到已有环境时自动下载或创建快捷脚本工具，失败 3–6 次自动补齐缺失环境。
- 实现：`ChatScreen` `AskModeChip` 文案「询问」；`EnvAutoInstallBanner` 支持折叠为 158dp 胶囊（宽度动画+语义+rememberSaveable）；`AssistantCard` 重新对话按钮缩小；`DeliveredFilesCard` 改用 `pressableLong` 单手势修复点击预览（长按分享保留）；`DevWorkspace.previewKind` 增 `xml`/`markdown`，`JavaUiPreview.renderXml` + `DevPreview` `XmlPreview`/`MarkdownPreview` + 500ms 轮询刷新，`DevSandbox` 预览文件类型补齐；`DevEnvironment` 增别名映射、`call` 缺失环境自动安装与兜底、`ensureQuickFallbackTool`（`环境/auto/quick-*.sh`）、`inferEnvKeys`、`autoRepair`，`ToolRegistry.preflight` 不再拦截未安装环境；`MiaoViewModel` 失败计数阈值 4 次自动自愈（每轮最多 3 次、拒绝/计划模式不计、新一轮重置）+ 提示词「环境自愈与低依赖策略」。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,636,336 字节 sha256 `3bd4c754db5c3b114a1a20c0e8f0b556f43f5aced469de253544e61d99a042c4`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.63-20261220测试版.apk`（旧 v0.1.62 本地包已删）；**未实机、未跑单测**。

### 2026-12-20 00:10 — v0.1.62：输入框顶部内联确认卡 + 左下角中文询问模式（versionCode 63）
- 需求：工具调用/执行等确认弹窗从系统弹窗改为聊天输入框顶部（参考 dsh-Go 审批卡与 Aiqyll 内联权限面板）；输入框左下角新增中文询问模式按钮，至少含「调用和执行都需要询问」「全部无需询问」，切换同步影响后续工具调用与执行；保持原聊天输入体验与样式。
- 实现：`ToolPolicy.kt` 新增 `AskMode`（RISK 按风险 / ALL 调用和执行都需要询问 / NONE 全部无需询问）与 `needsApproval`；`Models.kt` `FeatureSettings.askMode` + `MiaoStore` 持久化；`MiaoViewModel.setAskMode` + `awaitApproval` 实时按模式判定（ALL 每次工具都确认、NONE 全放行并立即放行挂起请求、RISK 保留高危/MCP 确认），切换清空本轮「不再询问」记忆；`ChatScreen` 新增 `InlineToolApprovalHost`/`InlineApprovalCard`/`InlineMeteredEnvPrompt`/`ConfirmActionButton` 放在 `Composer` 上方，新增 `AskModeChip` 放在底排左下角（下拉三档策略），`Composer` 增加 `askMode/onAskModeChange`；`MainActivity` 删除原 `pendingApproval` 与 `showMeteredEnvPrompt` 两个 `AlertDialog`。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,617,044 字节 sha256 `48e26b435c1e5d60fb295b421b2d77f9d1e2efc646b3826b0ffc66a6b9e35b00`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.62-20261220测试版.apk`（旧 v0.1.61 本地测试包已删）；**未实机、未跑单测**。

### 2026-12-19 23:40 — v0.1.61：工具确认记忆 / 图片多模态输入 / 产物分享 / 终端通配符 / Gradle 加速（versionCode 62）
- 工具确认记忆：`MiaoViewModel` 新增 `turnApprovedTools` / `approvalTools`，`resolveApproval(id, allow, remember)`；`awaitApproval` 对本轮已确认的同类工具直接放行；`sendMessage` 非插话时清空记忆。`MainActivity` 确认弹窗增加「本轮内不再询问「工具名」」复选框。
- 图片多模态输入：`ChatTurn` 增 `images`（data URL）；`CloudProtocols` 新增 `splitDataUrl` / `openAiTurnContent` / `anthropicTurnContent` / `geminiTurnParts`，OpenAI（chat 与 Responses）、Anthropic、Gemini 三协议带图发送。`MiaoViewModel.sendMessage(images=)` + `turnImages` + `MAX_TURN_IMAGES=6`，图片只挂在本轮最后一条用户消息上，下一轮用户消息开始时重置（历史消息不保存图片）。`ChatScreen` 拍照/相册附件压缩为长边 1280 的 JPEG data URL（`bitmapToDataUrl` / `uriToDataUrl`），仅当模型配置为「文本 + 图片」时发送，否则保留文字说明。
- 产物：`DeliveredFilesCard` 长按弹出「分享 / 用其他应用打开」，经 FileProvider（Manifest provider + `res/xml/file_paths.xml`）授权。
- 终端通配符：`BuiltinShell.State.expandGlob`，`ls/dir/cat/cp/mv/rm/head/tail/wc/tree/find` 的路径参数支持 `*` 与 `?`，无匹配保留原样；help 增加说明。
- 内置环境：`DevEnvironment.gradleAccelerateStep()`（幂等）写入容器 `~/.gradle/init.d/muyun-mirrors.gradle`（阿里云 google / central / gradle-plugin 镜像优先，官方源保留）与 `~/.gradle/gradle.properties`（daemon / vfs.watch / parallel 关闭）；android 安装脚本与 `env_call` 前置命令都会执行。
- 构建：仅离线 `compileDebugKotlin` 通过；未运行 assembleDebug 与单元测试；工作区未提交；未推送、未发布；**未实机**。

### 2026-12-19 23:05 — v0.1.60：按代码审计报告修复安全与稳定性（versionCode 61）
- 安全闸门：`ToolPolicy.kt` + `MiaoViewModel` `pendingApproval`/`awaitApproval`/`resolveApproval` + `MainActivity` 确认弹窗（高危工具与外部 MCP 逐次确认）；计划模式黑名单补齐；`buildTurns` 工具结果标注不可信；`JsRuntime` 安全标准对象+禁 Java 类；`SecretBox` Keystore 加密 API Key/多 Key/请求头，Manifest 禁备份+网络安全配置仅放行回环；`env_install` 仅 HTTPS+必填 sha256 校验；`WebBrowser` 2MB/类型/内网拦截；WebView 关文件访问；BootReceiver 校验 action；Shizuku 读 stderr；MCP 分页+取消；保活唤醒锁 10 分钟续期。
- 稳定性：`persist {}` 统一持久化异常兜底（替换全部 store.save*）；Responses `StreamState` 去重；Anthropic 裁剪去首 assistant；90 秒独立看门狗取消连接；`findBalance` 深度上限 6。
- 工程：`buildConfig=true` + 版本号收口 `BuildConfig.VERSION_NAME`；`FileLogger` 滚动落盘（512KB×2）；新增 `app/src/test` 7 项单测（JUnitCore 直接运行 7/7 通过；Gradle `testDebugUnitTest` 在中文工程路径下 classpath argfile 编码异常，待 ASCII 路径或修复后复测）。
- 版本 0.1.60 / code 61；离线 compileDebugKotlin/assembleDebug 通过；APK 48,569,080 字节 sha256 `36f8b09ddad1a156d1cb17f2df8950eb2b9ba9f612ef174ae7b7ba0851ae7147`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.60-20261219测试版.apk`（旧 v0.1.59 删除）；未实机。

### 2026-12-19 21:45 — v0.1.59：浏览器防乱搜 / WiFi-流量环境安装与进度条 / 通知标题与保活 / 断点续传清理 / 内置免加载终端（versionCode 60）
- 浏览器：`WebBrowser` 搜索页解析前 5 条（标题/链接/摘要），失败明确提示；VM browse 单轮 3 次上限 + 输出 1.8/3.5KB 裁剪 + 提示词禁止本地任务联网。
- 环境安装：`DevEnvironment` 增加网络检测（WiFi 自动 / 流量弹窗询问 `showMeteredEnvPrompt`，`MainActivity` AlertDialog 允许/暂不）；`ChatScreen` 输入框上方 `EnvAutoInstallBanner` 显示安装环境名/百分比/进度条/阶段。
- 通知与保活：`runningNotification` 只显示标题大字「沐云杪正在运行中...」；KeepAliveService 45s 心跳续持锁并刷通知；流式唤醒锁 6h + WiFi 高性能锁。
- 断点续传：取消/失败保留已下载内容（apk 缓存、kotlin/jadx/apktool/gradle/SDK、.part）；脚本改 `curl -C -` + `unzip -tq`；新增 `clearIncompleteDownloads` 与设置页「清理未完成下载」按钮。
- 内置终端：新增 `BuiltinShell.kt` 纯 Kotlin 即时沙箱终端（无需下载/加载），`TerminalScreen` 默认内置沙箱并保留 Linux 容器/Root 切换；支持文件/文本命令、管道、重定向、js（Rhino）。
- 交付过滤：`turnFiles` 只收集 write/append/edit 写入产物，避免无关文件挂为交付并干扰任务结束。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 48,547,492 字节 sha256 `4f58d0f1a82b917579788d6e467fb495e9f2dd84d7bff81f94efe7f68addf641`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.59-20261219测试版.apk`（旧 v0.1.58 删除）；已推送 `16ec763` 并发布 Release v0.1.59。**未实机**。

### 2026-12-19 21:10 — v0.1.58：通知权限真实弹窗 / 默认环境自动加载（lite 即时+四环境后台安装）/ 检测信息折叠 / 持续工具循环修复（versionCode 59）
- 通知（`SettingsNotificationsScreen.kt`）：开关=notifyEnabled&&systemAllowed；点击开启按真实权限弹 POST_NOTIFICATIONS 授权框/跳系统通知设置；ON_RESUME 刷新；实时活动同步检查权限。
- 默认环境自动加载（`DevEnvironment.kt`、`DevSandbox.kt`、`MiaoViewModel.kt`、`ToolRegistry.kt`、`SettingsEnvScreen.kt`）：lite 拆为 liteEnv/defaultEnvs 并从 builtinEnvs 与设置页安装/登记列表移除，启动 `autoInstallDefaults` 离线确保 lite 就绪后后台顺序自动安装 reverse/compile/quick/android（已就绪跳过，进度卡显示）；`isAutoInstalling` 供 env_list/preflight/页面状态；installBuiltin 锁冲突提示自动安装中。
- 检测信息折叠（`SettingsEnvScreen.kt`）：`outputExpanded` 默认收起显示首行摘要与「展开 ▾」，点击展开/收起完整日志与报错复制。
- 工具循环（`MiaoViewModel.kt`、`DevSandbox.kt`）：`AUTO_CONTINUE_MAX` 4→12；`looksLikeToolIntent` 识别「我直接调用 dex_search 检索…」式预告并继续驱动；续跑提示附完整 DEV_CALL 模板与工具提示；`skippedTurnIds` 不让只说不做的文本回灌模型；`<tool_call>`/`function` 对象/裸 JSON 解析与剥离；JSON 解析失败给出格式纠正提示（最多 20 轮）。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 49,394,476 字节 sha256 `e763ec178bee28c5566fa4ad4f6a32ab3b7488c9117bf076619731b072bb28a7`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.58-20261219测试版.apk`（旧 v0.1.57 删除）；已推送 `83f098d` 并发布 Release v0.1.58（`MuyunMiaoAI-v0.1.58-test.apk`），旧 v0.1.57 Release/tag 清理。**未实机**。

### 2026-12-19 19:50 — v0.1.57：交付前成品校验防半成品完成 / 容错 DEV_CALL 与移除失败跳过 / 环境脚本修复+离线 lite+Rhino JS / 融合 Mika 界面观察与滚动查找（versionCode 58）
- 交付校验：`DevToolResult.warnings` + `contentWarningItems`；`MiaoViewModel.deliveryProblems` 检查文件完整性警告、APK 真实构建（BUILD SUCCESSFUL / outputs/apk/*.apk）、网页 .html 交付、开发成品文件；未通过自动续跑补齐≤4次，用尽 `outputIncomplete` + 明确「交付校验未通过，本轮任务未完成」；`finishAssistant(outputComplete=contentReady&&deliveryOk)`、`completionOk` 需 `deliveryOk`。
- 工具失败修复：`DEV_OPEN/CLOSE_REGEX` 容错 `<<</DEV_CALL>>>`、`</DEV_CALL>>>`、空白/大小写/1-4 尖括号；`stripCalls` 清孤立标记；`parseBareJsonCalls` 裸 JSON 兜底；删除 `failedCallCache` 同参数失败跳过，瞬时失败后重试真实执行。
- 环境：Android 安装脚本 `JAVA_HOME` 嵌套引号在 BusyBox ash 报语法错误 → 改为 `JAVA_BIN`/`JAVA_REAL`/`JAVA_HOME` 分步（五套脚本渲染 `sh -n` 全部通过）；新增 `lite` 离线零下载简易环境（跳过测速/联网，释放 rootfs 即可用 BusyBox sh/awk/sed/grep/tar/gzip）；新增 `js_run` + `core/dev/JsRuntime.kt`（Mozilla Rhino 1.7.14，离线 JS、指令计数超时中断、print/console 与返回值、code/path/timeout_ms）。
- GitHub 高星融合：检索 Mika(11.7k★/Apache-2.0)、termux(67.4k)、jadx(52.4k)、Acode(8.3k)、Xed-Editor(2.5k)、sora-editor(1.5k)、tiny_container(4.5k) 等；本轮融合 Mika 设计到 `PhoneAgent.deviceUi`：`observe`（控件树+OCR 文字坐标）、`find`（滚动查找不点击）、`wait` 支持 text/present/timeout、`scroll` 节点优先→手势回退+内容变化检测、screen/dump/texts 树文本<3 自动 OCR 且 OCR 失败不误判失败；Rhino 作为离线 JS 引擎。
- 构建：联网 compileDebugKotlin（拉取 Rhino 1.7.14）与离线 assembleDebug 通过；APK 48,488,216 字节 sha256 `72e338d4fc755217fd71bb77fe070112e4e3b196e9f77f7567374872124e725a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.57-20261219测试版.apk`（旧 v0.1.56 删除）；已推送 `f73103a` 并发布 Release v0.1.57（`MuyunMiaoAI-v0.1.57-test.apk`），旧 v0.1.56 Release/tag 清理。**未实机**。

### 2026-12-19 19:05 — v0.1.56：智能序号选人 + 自动续跑单次完成 / 微信 OCR 截图识别点击 / 截图自动清理 / 灵动岛步数进度条（versionCode 57）
- 智能操作：`app_send_message` 支持 contact=「第一个/列表第一个/第N个」或 index；`sendToOrdinal` 控件树按纵向分组取第 N 个会话行点击，不可读时 OCR 行分组坐标点击；资料页自动发消息；提示词明确不反问联系人、补充信息按上一轮问题理解。
- 自动续跑：`needsAutoContinue` 识别「接下来/下一步/稍等/我先看」等未完信号或已用工具无完成声明且未受阻/提问 → 隐藏续跑提示最多 4 次；耗尽不判定完成并提示；提问/受阻不续跑。
- OCR：新增 `ScreenshotOcr.kt` + ML Kit 中文 16.0.1（离线模型随包）；device_ui 新增 ocr；screen/dump/texts/click 与 app_send_message 搜索控件树不可读自动截图 OCR + 坐标点击。
- 截图清理：DevToolResult/AgentResult.screenshots 追踪 `截图/`；任务结束自动删除且不进交付列表；OCR 内存图不落盘。
- 灵动岛：MiaoLiveActivity.Content step/totalSteps/kind，ProgressStyle 分段进度条+setProgress+第 N/M 步 subText；publishLive 发布具体步骤/工具/详情/状态；基准 8 步、多调用扩展。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 47,764,385 字节 sha256 `f39c1082979b46f1728df6149d2bb00d3a54cd512c0e9dcdc827c0a864f26bf3`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.56-20261219测试版.apk`（旧 v0.1.55 删除）；已推送 GitHub 并发布 Release v0.1.56（`MuyunMiaoAI-v0.1.56-test.apk`），旧 v0.1.55 Release/tag 清理。**未实机**。

### 2026-12-19 18:45 — v0.1.55：旧 MCP 自动翻译 / 系统控制·文件·逆向直连重建 / 真实权限与首次启动权限页 / 模型拉取前隐藏（versionCode 56）
- 旧调用兼容：`LegacyMcpBridge.parseAll/toDirect/normalizeArgs` 把 MCP_CALL 全部翻译为直连 DEV_CALL，参数支持嵌套对象/JSON 字符串与 recipient/content/package/apk 等别名；`DevSandbox.stripCalls` 剥离全部标记；`ToolRegistry.execute` 对旧工具名同样可直连执行。
- 设备自动化：搜索入口多候选 + 顶部宽栏兜底 + `clickOrTap` 坐标手势兜底；`device_ui` 新增 `intent`（闹钟/计时器/日历/拨号/短信/分享/导航/设置页）与剪贴板读写；资料页自动点「发消息」与发送校验保留。
- 文件/系统/逆向：`edit_file`（精确替换 + 变更字数）、`search_files`、共享存储绝对路径支持；`PrivilegedShell` 统一 auto=Root 优先→Shizuku；`ApkInspector` 原生 apk_info/apk_analyze/apk_verify/axml_dump/dex_info/dex_strings/dex_search。
- 权限：无障碍=已开启且服务已连接；Shizuku=binder+授权；Root=su id uid=0；刷新清缓存；新用户首次启动 `PermissionOnboardingScreen`（右上角跳过、页内授权、实时探测），`onboarding_done` 持久化。
- 模型配置：新建供应商点击「拉取模型」前只显示「模型配置 · 尚未拉取模型」，DeepSeek 预设不预填模型。
- 构建：compileDebugKotlin、assembleDebug 离线通过；APK 25,430,023 字节 sha256 `235748f9fad8fc58330e6d7e7bc89466777ca9d0549073e03491b048f77e8aa2`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.55-20261219测试版.apk`（旧 v0.1.54 删除）；已推送 GitHub 并发布 Release v0.1.55（`MuyunMiaoAI-v0.1.55-test.apk`），旧 v0.1.54 Release/tag 清理。**未实机**。

### 2026-12-19 18:15 — v0.1.54：AI 输出默认折叠+变更字数 / 思考链平滑上移 / 内置工具去 MCP 直连 / 设备自动化修复（versionCode 55）
- 折叠与字数：`AssistantMarkdownText` 所有代码块默认收起（`语言 · N 行 · M 字 · 查看代码`）；`DevToolMessage` 默认折叠，`write_file/append_file/delete_file` 显示「+N 字 / -N 字」（`DevSandbox.DiffStats` 行 LCS 统计，>4M 行降级前后缀）；错误折叠态仅两行摘要，展开后可复制完整报错日志；`ChatMessage.toolAddedChars/toolRemovedChars` 持久化。
- 思考链上移：`ReasoningTickerWindow` 改渲染完整思考文本（不截断前缀，只底部追加），固定三行裁剪窗口 + 180ms LinearEasing translationY + 上下 16%/14% DstIn 渐隐遮罩 + 48ms 节流；消除 tail 替换重排跳动。
- 去 MCP 直连：删除 `LocAmcpServer.kt`/`LocAmcpCatalog.kt`/`liblocamcp.so`（APK 35,523,238 → 25,337,983 字节）；`MiaoViewModel` 清除 locamcp 启动/提示词/执行/runBuiltinTool/adaptedLocAmcpCall，旧存档自动过滤；所有内置工具经 `ToolRegistry → DevSandbox` 用 `<<<DEV_CALL>>>` 直接执行（新增 `device_shell`），误用 `MCP_CALL` 生成纠偏 tool 消息并继续重试；外部 MCP 仅在用户配置外部服务器时提示；设置页重写为直连工具分组与权限状态。
- 设备自动化：`PhoneControl.openApp` 走精确 `PhoneAgent.resolveApp`（QQ 不再误开 QQ 邮箱）；`PhoneAgent.sendMessage` 资料页自动点「发消息」、发送按钮仅底部对话区匹配、表情面板自动收起重试、输入法回车兜底、发送后校验输入框清空；`device_ui` 新增长按/滚动/清空/发送/应用列表/应用信息/按键。
- 构建：compileDebugKotlin（53s）、assembleDebug（42s）离线通过；APK 25,337,983 字节 sha256 `74ec31cc5328f19df28fd756fa1342de93b468d28cf0063fb30861af3204d1c9`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.54-20261219测试版.apk`（旧 v0.1.53 删除）；已推送 GitHub 并发布 Release v0.1.54（`MuyunMiaoAI-v0.1.54-test.apk`），旧 v0.1.53 Release/tag 清理。**未实机**。

### 2026-12-19 16:30 — v0.1.52：修复请求 400 模型名 / 模型上下文 128K·8K / 拉取模型 URL 异常 / Shizuku 应用内直接授权（versionCode 53）
- 请求失败：模型 ID 统一 `normalizeModelId`（去空白/零宽/尾逗号句号）；`describeHttpError` 解析服务商 error.message，400 模型不支持时输出「模型 X 不被支持（可用模型：deepseek-flash,deepseek-v4-pro），请拉取模型重新选择」。
- 上下文 128K/8K：`ModelCatalog.detect` 去空白标点匹配；DeepSeek `flash`/`v4`/裸 `deepseek` 内置 1M / 393,216 / 支持思考（v4 文本+图片）；`ModelMetadataCatalog.specFor` 清理尾标点/空格；`MiaoApp` 启动同步加载 models.json。
- 拉取模型：`ensureUrlScheme`/`normalizeBaseUrl` 补 https 并剥离误粘贴端点后缀，修复 `Expected URL scheme ... for 1/v1/models`；构造请求捕获 IllegalArgumentException；`/models` 加 Accept/UA 并兼容根数组、字符串条目、`data.models`、`result`。
- Shizuku：接入 Shizuku-API 13.1.5（api/provider/aidl/shared，MIT，离线缓存）；Manifest 声明 `<queries>` 与 `ShizukuProvider`（`com.muyun.miao.shizuku`）；新增 `ShizukuSupport.kt`（binder 存活 + checkSelfPermission 真实授权、应用内 `requestPermission`、授权结果监听、`IShizukuService.newProcess` 执行 shell）；`BuiltinPermissions.snapshot.shizuku` 改真实授权；设备权限页点「授权」直接应用内弹窗（无 Root 且服务未运行时先尝试 Root 后台启动），不再跳转 Shizuku 应用；终端 Shizuku 模式经 Shizuku 执行命令。
- 版本 0.1.52 / code 53；compileDebugKotlin（43s）、assembleDebug（8s）离线通过；APK 36,319,014 字节 sha256 `e76bec758ab547d5fa11c0da8e63d3dd207dcb94ba903bcbfdb19e2e1689c794`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.52-20261219测试版.apk`（旧 v0.1.51 删除）；业务提交 `2e4f057` 已推送 `origin/main`，发布 Release v0.1.52（`MuyunMiaoAI-v0.1.52-test.apk`），旧 v0.1.51 Release/tag 已清理。**未实机**。

### 2026-12-19 14:20 — v0.1.51：仅思考链折叠/正文完整展示 + apk 硬链接安装修复（link2symlink）+ 沙箱安卓目录挂载与读写自检（versionCode 52）
- 聊天：`AssistantCard` 删除 `isLongContent/bodyExpanded/collapsedMarkdownPreview` 与「展开全文/点击内容可收起」，正文始终完整渲染；仅 `ReasoningStrip` 保留默认收起/展开/点击内容收回与翻译；长按菜单仍由外层处理。
- 环境安装：根因 Android targetSdk 36 SELinux 禁止硬链接（Aiqyll 为 targetSdk 28），`unzip` 的 `usr/bin/zipinfo` 硬链接条目在 apk 解包时报 `Failed to create usr/bin/zipinfo: Permission denied` / `failed to rename usr/bin/.apk.*`；`LinuxEnv.run` 启用 PRoot `--link2symlink`；`apkInstallScript` 清理 `/usr/bin/.apk.*` → `apk update --no-check-certificate` → `apk fix` → `apk add --no-cache --no-check-certificate`，失败才 `df -h/free -m` + `apk fix` + `apk add -v` 重试；镜像扩为华为云/清华/中科大/腾讯云/阿里云/官方；`netFail` 不再匹配 `fetch` 误触发整轮重装。
- 沙箱：`LinuxEnv.run` 将 `/storage/emulated/0` 绑定 `/sdcard`，确保 `/sdcard`、`/root/env`、`/root/workspace` 挂载点存在；新增 `mountSummary()` 与 `checkSandbox()`（宿主+容器、目录可见性、4 目录写入→读回→删除实测、`ls /sdcard` 与工作区）；`DevSandbox` 新增 `env_check`、`env_list` 显示挂载映射；`ToolRegistry` 别名；`MiaoViewModel` 提示词；`SettingsEnvScreen` 按钮改为「检测沙箱挂载与读写」；guides `chat.md`/`builtin-env.md`/`dev-sandbox.md` 同步。
- 版本 0.1.51 / code 52；compileDebugKotlin（13s）、assembleDebug（6s）离线通过；APK 35,412,750 字节 sha256 `ce9a7ad97b4f185e947db8ff020d01233fb2b4be514de7ce9a0f622c2acd2d5a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.51-20261219测试版.apk`（旧 v0.1.50 删除）。**未实机**。


### 2026-12-19 13:40 — v0.1.50：AI 快速初始化与资源/镜像入库 / Aiqyll 模型拉取与上下文迁移 / 工具链重构与下载恢复 / 完整输出完成判定 / 提示词统一（versionCode 51）
- 初始化：dev-env.json（JDK/Gradle/SDK 镜像与依赖/资源/模型源配置）、bootstrap.sh/.ps1（校验→探测→镜像重试续传下载→local.properties→离线编译）、settings.gradle 阿里云镜像回退、DEV_SETUP.md、README/.gitignore。
- 模型：ModelMetadataCatalog（models.dev 目录 46 模型 + 多源刷新重试/TTL/缓存/回退 + 匹配规则）；ModelCatalog 用户>接口>元数据>内置；fetchModelInfosWithDebug 调试信息；弹层调试弹窗/复制/重试；原 UI 不变。
- 工具/下载：ToolRegistry 统一封装（别名/前置检测/降级/建议）+ LinuxEnv.diagnose* + 同轮失败调用缓存跳过；installFromUrl 3 次重试+Range 续传；installBuiltin 备用镜像重试。
- 完成判定：Done 结束原因完整性检查；截断/中断/空正文不完成；finishAssistant 先持久化成功再更新并返回结果。
- 提示词：重写为 身份/协议/工具/流程/数据/扩展 单一结构，只推荐 DEV_CALL 与 MCP_CALL。
- 版本 0.1.50 / code 51；bootstrap 检查+compileDebugKotlin、assembleDebug 离线通过（6s）；APK 36,014,478 字节 sha256 `a29fd77dc6f4efa4915622b7f5d644e06f570513cca18a7da05907e27d3c6e0f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.50-20261219测试版.apk`（旧 v0.1.49 删除）。**未实机**。


### 2026-12-19 13:05 — v0.1.49：报错日志详情一键复制 / 环境 apk 安装加固与 -v 抓错 / shell_exec 与裸 DEV_CALL 兼容 / 移除上下文使用量（versionCode 50）
- 报错详情：工具失败默认展开，新增「报错日志详情 · 点击复制」按钮（复制完整日志 30k + 已复制反馈）；AI 回复错误可复制；环境页失败卡显示日志尾部并可点击复制报错原因。
- 环境安装：df -h/free -m 资源检查 + apk fix + apk update --no-check-certificate + apk add --no-check-certificate，失败自动 apk add -v 抓详细错误；失败消息含 ERROR 摘要与尾部日志。
- 兼容：shell_exec 等映射 run；支持 <DEV_CALL>/<<DEV_CALL>>/<<<DEV_CALL>>> 及结束标签解析与流式剥离。
- 移除主页聊天输入框上下文使用量（ContextUsageChip）。
- 版本 0.1.49 / code 50；compileDebugKotlin、assembleDebug 离线通过（10s）；APK 35,358,588 字节 sha256 `6c658510bd8118ceb6d17673fa085625484ab851a62030e2c22077def178b908`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.49-20261219测试版.apk`（旧 v0.1.48 删除）。**未实机**。


### 2026-12-19 12:10 — v0.1.48：环境加速与本地一键安装 / 沙盒提速 / Aiqyll 模型上下文与拉取 / 对话输入输出优化 / 30 动作桌宠（versionCode 49）
- 环境：Alpine 镜像测速写最快源；本地 zip/tar.gz/脚本一键导入到 环境/local/ 并识别入口；`/root/env` 挂载；PRoot 轮询 20ms。
- 模型：总窗口/输入上限/输出上限三项独立 + 跟随自动（0/留空）；拉取候选 URL/完整 URL/自定义头与 limit.context/input/output 解析。
- 对话：TextFieldValue 光标保持；长按灯泡优化要求弹窗；上下文占用小条。
- 桌宠：用户 3 张图重新抠图生成 30 个透明底精灵（日常/交互/状态各 10），点击循环切换并显示动作气泡，空闲随机日常动作+动效。
- 版本 0.1.48 / code 49；compileDebugKotlin、assembleDebug 离线通过（17s）；APK 35,352,284 字节 sha256 `1fe690d0909e057f00ec12d26211171290304653afc048843ba72f4d4aab9450`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.48-20261219测试版.apk`（旧 v0.1.47 删除）。**未实机**。


### 2026-12-19 11:40 — v0.1.47：去重手机控制与内置能力 / 修复 read_file 误截断 / 解决一段话后长时间卡住（versionCode 48）
- 去重：移除重叠的 `phone_list_files/read_file/open_app/open_url/action/shell/status` 工具与独立手机控制开关；设置页仅保留统一内置能力分组与权限模式；旧调用返回迁移引导。
- 读取截断：≤24KB 文件 read_file 从 offset 起完整返回；parseFieldsLoose 保留 offset/limit 数值参数；大文件截断提示改为继续 read_file 下一段。
- 长时间卡住：工具先插入执行中工具行并实时刷新进度/已用时；停止/插话取消安装下载；SSE 增加 90 秒无内容空闲超时。
- 版本 0.1.47 / code 48；compileDebugKotlin、assembleDebug 离线通过（19s）；APK 33,719,154 字节 sha256 `c984bc52d9f1cd4e1b206140a307e5de71d43b003e20272b033cdc6ff46cbee4`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.47-20261219测试版.apk`（旧 v0.1.46 删除）。**未实机**。


### 2026-12-19 03:45 — v0.1.46：开发读写/流式性能优化 / 逆向工具会话复用与适配 / 冗余清理 / 内置环境实时进度条与取消（versionCode 47）
- 性能：根目录/数据目录写探测 3s 缓存、路径解析与 `relPathOf` 快速路径、`write_file` 单次解析写入且不再回读整行数、`read_file` 单遍流式窗口、流式工具标记剥离快速路径+预编译正则、状态未变跳过回写、`updateMessage` 单遍重建、聊天输入状态下放仅重组输入区、MCP 会话复用与 Root/分类缓存。
- 逆向工具：`McpService` 按 URL+请求头缓存会话（首次握手后复用 Mcp-Session-Id，失效重建重试，重启 `invalidateAll`）；`mergeLocAmcpTools` 合并权限与开关；`web_preview` 仅工作区内文件；`LocAmcpServer` 日志时机修正。
- 清理：删除 `DevSandbox.parseCall`/`stripCall`、废弃 `Screen.SettingsLocAmcp` 路由分支（旧持久化键仍重定向）、统一 `dirSize` 实现。
- 内置环境：启动后台预释放 Alpine；安装/下载进度 StateFlow 实时进度条（阶段/百分比/字节/日志尾）+「取消下载」；取消终止进程/断开连接、清理 `.part`/半成品目录/标记、恢复未安装并解锁；`env_call` 最近调用 60s 节流写盘。
- 版本 0.1.46 / code 47；`compileDebugKotlin`、`assembleDebug` 离线通过（36s）；APK 33,727,214 字节 sha256 `9c817a687e31bceb0a7b90155304b26063ebb576f2a85adb54f5ee5b4dd4e6c8`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.46-20261219测试版.apk`（旧 v0.1.45 删除）。**未实机**。


### 2026-12-19 03:05 — v0.1.45：多语言实时预览 / 模型与思考强度横向滑动 / 任务状态判定 / 灵动岛修复（versionCode 46）
- 多语言预览：新增 `CodeUiPreview.kt`；`previewKind` 增 `codeui`；预览弹窗 500ms 自动刷新。
- 模型/思考强度：长模型名可左右滑动看全，档位与默认强度行横向滚动。
- 任务状态：`isExplicitlyDone` 仅做标记；交付文件不再等于完成，新增 `OverlayPhase.DELIVERED`「已交付文件」，通知改「本轮结束」。
- 灵动岛：权限校验、发送后校验、被移除补发、MIN 渠道自愈、设置页状态与授权入口。
- 版本 0.1.45 / code 46；编译打包通过；APK 33,691,546 字节 sha256 `e405ade4dbcce8f84d276dc2626c53b4f692195b7830f19bd50361f5cf57e65d`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.45-20261219测试版.apk`（旧 v0.1.44 删除）。**未实机**。


### 2026-12-19 01:20 — v0.1.44：deepseek-flash 输出 384K 识别 / 工具解析纠错 / 去除自动续跑与未输出修复 / 内置 Android 构建环境（versionCode 45）
- 模型上限：deepseek-flash 393,216（384K）/1M，支持思考；/models 深度解析与 K/M 单位；预设加 262K/384K。
- 工具：删除旧重复 `parseCallJson` 使占位名纠偏真正生效；嵌套 arguments/缺 tool/字段别名自动纠正；工具输出头尾保留。
- 输出：移除自动续跑守卫与 nudge 行；对齐 Aiqyll/dsh-Go 的 SSE 完整性校验与思考/正文流式展示。
- 环境：Android 环境 JDK/SDK 36·35·34/build-tools 36·35·34/Gradle 8.11.1、ARM 替换、15 分钟超时、尾部报错保留。
- 版本 0.1.44 / code 45；编译打包通过；APK 33,750,454 字节 sha256 `bbbfe7603f47a604d0f087a99de8b26171b75d365e5239a918f103f09c51cd20`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.44-20261219测试版.apk`（旧 v0.1.43 删除）。**未实机**。


### 2026-12-19 01:04 — v0.1.43：协议纠偏强制真实工具执行 / 占位工具名纠偏 / 大文件分片追加与校验 / 计划句强制续跑（versionCode 44）
- 占位工具 `dev_call*` 自动解嵌套/按字段推断纠正，失败返回白名单+模板并立即重试；计划句扩展匹配与未闭合调用追问；系统提示新增强制协议与防截断分片规则；append_file + read_file offset/limit + 写入完整性校验。
- 版本 0.1.43 / code 44；编译打包通过；APK 33,651,474 字节 sha256 `8d1b1111650ad96d60c3cd39c7504b9aeef9601897973b2861d57785f93f0e1f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.43-20261219测试版.apk`（旧 v0.1.42 删除）。**未实机**。


### 2026-12-19 00:50 — v0.1.42：加强保活 / 被迫中断重新对话 / 分段开发自动续跑 / Java 实时 UI 预览（versionCode 43）
- 保活：前台服务 + WakeLock/WifiLock + stopWithTask=false + onTaskRemoved/看门狗拉起 + 电池优化白名单/应用设置入口；流式期间临时唤醒锁。
- 重新对话：网络异常等错误消息下新增按钮，回滚失败轮次并按原消息重发。
- 一次开发完：工具调用上限 120、自动续跑最多 8 次；强完成标记与 APK 未交付检测；提示词禁止分段交付。
- Java 实时预览：Android XML/程序化控件、Swing、类结构三种 HTML 渲染；500ms 自动刷新。
- 版本 0.1.42 / code 43；编译打包通过；APK 33,642,250 字节 sha256 `0a37c2853a7540a0e4957279692d60066933984c72e14eb22d0670b0ab435a46`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.42-20261219测试版.apk`（旧 v0.1.41 删除）。**未实机**。


### 2026-12-19 00:12 — v0.1.41：假性停止检测与自动催促 / 占位工具容错 / 补全内置开发环境 / 思考链滚动平滑（versionCode 42）
- 核查结论：截图确为「汇报式假性停止」——Agent 循环在无 DEV_CALL 时直接结束，模型只输出「继续补齐服务、下载、Root 安装、通知与保活相关类。」即被当成完工；`dev_call_placeholder` 为模型幻觉工具名，错误已作为 tool 消息回传（非直接死因）。
- 假性停止守卫：`MiaoViewModel.kt` 在开发上下文无工具调用且 progressOnly（`FALSE_STOP_INTENT`/未勾选任务清单/短冒号结尾）或空正文仅思考（未交付文件）时，追加 `nudge`（ChatScreen「自动续跑」）催促消息并继续同一任务循环，最多 2 次；提示词新增禁止只说不做/任务清单/完成标准/禁止占位名；DevSandbox 未知工具错误附可用工具+格式示例。
- 补全内置环境：compile + kotlinc 2.0.21；android + Gradle 8.11.1（镜像→官方回退）+ platforms 35/34 + build-tools 34.0.0；verify 与超时（1800s）同步。
- 思考链平滑：Ticker 50ms 节流、640 字尾窗、180ms 线性；去每 token 滚动协程；脉冲 alpha 绘制阶段读取；仅思考无正文沿用原样展示。
- 版本 0.1.41 / code 42；编译打包通过；APK 33,593,310 字节 sha256 `ac65db8bc0fce3411ea9e70921f70822c4abe12f259d2ce4c200b5d278d884ef`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.41-20261219测试版.apk`（旧 v0.1.40 删除）。**未实机**。


### 2026-12-18 23:45 — v0.1.40：解决不能一次性开发完（开发工具调用 12→72 / 批量调用 / 项目名与路径规范化 / 读写同规则）（versionCode 41）
- 根因：① 开发工具累计调用硬上限 12 次，多文件项目（GHInstaller 等）写 8 个文件+读取即触顶被强制停止；② 自动项目名把「开发一个应用：GHInstaller」截成「应用」，模型按提示写 `应用/GHInstaller/...` 被再次套项目/分类 → 文件分散在 `代码/应用/GHInstaller`、`其他/应用/GHInstaller`，读取被拼成 `应用/应用/GHInstaller/...` 报文件不存在。
- `MiaoViewModel.kt`：`DEV_MAX_CALLS = 72`；单回复所有 DEV_CALL 顺序执行（无 take(4)）；prompt 增加项目路径规范与一次开发完指引；`deriveProjectName` 宽泛词黑名单 + 英文标识提取；项目名以会话绑定项目强制覆盖模型 project。
- `DevWorkspace.kt`：`sanitizeSegment` 同时替换 `/`；项目模式 `resolveTarget` 去首段分类目录与项目名后按扩展名归类，统一 `<分类>/<项目名>/<相对路径>`。
- `DevSandbox.kt`：移除 `pathWithProject`；`resolveExisting` 用与写入一致的规范化路径查找并兼容旧路径，读取/运行/预览/删除/cat/rm 全部接入。
- 版本 0.1.40 / code 41；编译打包通过；APK 33,585,825 字节 sha256 `47144b8103291007e8bec94083cd23674cae387c14b6fd1b5594a0e54eb30eb3`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.40-20261218测试版.apk`（旧 v0.1.39 删除）。**未实机**。


### 2026-12-18 23:12 — v0.1.39：去除自动续写/空正文补全（原样输出）· OpenAI 兼容口径对齐 Aiqyll/dsh-Go（versionCode 40）
- `MiaoViewModel.kt`：删除空正文补全 3 次（`emptyBodyRetries`）、正文截断自动续写（`continuations`）、开发工具截断/未完成调用续写分支及全部「系统提示：…继续输出」tool 消息；保留 DEV_CALL/MCP 工具执行循环（执行结果回填后续轮思考，不属续写）。输出多少展示多少。
- 原样展示：`finishAssistant`/`stopGeneration` 仅有思考无正文时不再写入「（已思考完成，未返回正文）」，正文保持空，由 `AssistantCard` 既有「纯思考行」样式展示；完全空响应回退「（模型没有返回内容）」。
- `CloudProtocols.kt`：OpenAI 兼容请求按 Aiqyll 口径——o 系（`^o\d`）/gpt-5 系 system 改 `developer`、改发 `max_completion_tokens`；o 系/gpt-5/kimi-k3/deepseek-reasoner 不发送 `temperature`（Responses API 同样跳过）；保留 v0.1.38 的 `reasoning_details` 解析与流尾 usage 保留。
- 清理：`ChatScreen.kt` 移除 `continue` 工具标签/图标；`ModelCatalog.kt` 移除 `MAX_OUTPUT_CEILING`；`DevSandbox.kt` 注释更新；`guide/chat.md` 同步。
- 版本 0.1.39 / code 40；编译打包通过；APK 33,584,186 字节 sha256 `1c0ed60dbe5e7a4e713d75f11d268b5a33366ff6cbbcc0af153e04530808f409`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.39-20261218测试版.apk`（旧 v0.1.38 删除）。**未实机**。


### 2026-12-18 22:50 — v0.1.38：修复思考完成未返回正文 / 本轮费用显示 / 背景图与取色一体化开关 / 发送键随主题 / 模型上限自动识别与初次配置内联参数（versionCode 39）
- 思考未返回正文：`CloudProtocols.kt` 解析 `reasoning_details`、按上下文裁剪历史、Gemini 截断上报；`CloudChatService.kt` 不在 `Done` 提前 break，读到 `[DONE]`/EOF 后统一结束帧保留尾包与 usage；`MiaoViewModel.kt` 请求输出上限取模型配置/识别值（不再硬抬 8192）、空正文补全最多 3 次（翻倍至模型上限、末次 `reasoningEffort=none`）、正文截断自动续写最多 2 次、开发工具/MCP 达到上限或 MCP 未启用时明确说明（不再剥空成空正文）。
- 本轮消耗：`MiaoViewModel.kt` 每轮结束即时结算 token（usage 缺失按字符估算），取消/插话在 `finally` 估算在途轮次，插话 token 带入下一条合并计费，发新消息清空上轮成本；`CostEstimator.kt` 移除 0 价 `glm-4-flash` 行并在有 token 却为 0 元时回退默认价。
- 背景图一体化：`SettingsAppearanceScreen.kt` 合并为「背景图与主题色」单卡；`WallpaperConfig.extractTheme` + `MiaoStore` 持久化；开/关「使用背景图提取主题色」控制选图/换图是否自动取色并应用图片主题；手动选预设/自定义色自动关开关；移除旧取色入口及 `applyThemeFromImage`/`applyThemeFromWallpaper`。
- 发送键：`SendButton` 发送/插话用 `palette.primary`，停止保持 `palette.danger`。
- 模型参数：新增 `ModelCatalog.kt` 自动识别 + 合并；`CloudChatService.fetchModelInfos` 解析 `/models` 附带上下限/识图/思考；`ModelParamsForm`/`ModelConfigSheet` 复用表单，供应商编辑页（含新建）点模型行直接配置上下文/输出/识图/思考档位/默认思考强度；保存规范化 `normalizeSaved`；`MiaoUiState.config` 实际使用模型输出上限与上下文窗口；`AiModelConfig.defaultEffort` 会话未指定时生效。
- 版本 0.1.38 / code 39；编译打包通过；APK 33,589,238 字节 sha256 `9e0d8684824f4f654cb41ae1c099cf6792a52405021ce72af8b3899bc673c541`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.38-20261218测试版.apk`（旧 v0.1.37 删除）。**未实机**。


### 2026-12-18 21:59 — v0.1.37：余额点击刷新+Q弹 / 提示词优化撤回 / 隐藏项目按钮与发送键防挤压 / 修复思考完成未返回正文（versionCode 38）
- 余额：点击气泡调用 `refreshBalance`，`Animatable` 0.84→1 弹簧回弹 Q 弹；刷新中 `↻`。
- 提示词：记录原文与优化结果，优化后按钮变「撤回原内容」，输入新内容/修改后恢复优化；全屏输入同步。
- 输入框：对话开始隐藏项目按钮；按钮 `requiredSize(36.dp)` 固定、流式间距 4dp 防挤压。
- 思考未返回正文根因与修复：补 OpenAI `finish_reason` / Anthropic `stop_reason` 解析；空正文补全 2 次并使输出上限翻倍（≤65536），要求直接输出正文。
- 版本 0.1.37 / code 38；编译打包通过；APK 33,550,814 字节 sha256 `3b7d59100b860bb6db9b07bc7b0c263614a4a986e223c298156a1582d88bab6f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.37-20261218测试版.apk`；推送 + Release v0.1.37，旧 v0.1.36 清理。**未实机**。


### 2026-12-18 21:38 — v0.1.36：APK 提取送逆向 / 技能多选卸载·折叠·分类记忆 / 聊天长回复与思考点击收起 / 直显滑动·全屏·AI 可读控件涂画·HTML 转 Python/C / 权限页重构与自动开启（versionCode 37）
- 聊天：加号提取APK安装包（已安装应用列表/搜索/流式复制到 Mychangwu/应用/引用/预填逆向请求）；长回复折叠预览+展开全文+点击内容收起；思考链展开点击内容收起。
- 技能：长按多选卸载、全选、批量删除、确认；详情指令正文折叠可点击展开/收起；`skillsTab` 记忆分类返回不退回插件页。
- 直显：点选 JS 允许滑动、涂画双指滚动、全屏查看、点选控件与涂画自动以 AI 可识别格式填入输入框；新增 `HtmlUiConverter` 转 PyQt5 Python / GTK3 C。
- 设备控制与权限：总开关置顶、权限模式与授权状态融合、模式按钮在授权状态上方、缺权检测、手机控制工具并入统一分组；权限满足自动开启默认分组。
- 版本 0.1.36 / code 37；编译打包通过；APK 33,542,254 字节 sha256 `026d87724ffb8f14c9968c22b2728ebfd2b472136522f82b4bef21a5596f7232`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.36-20261218测试版.apk`；推送 + Release v0.1.36，旧 v0.1.35 清理。**未实机**。


### 2026-12-18 21:17 — v0.1.35：设备控制与权限合并 / Skills 改 @ / 工作台删 Agent 预设·打通模型深度思考权限·底部改手册 / 手册圈形跳功能页（versionCode 36）
- 合并：`SettingsPhoneControlScreen.kt` 改名「设备控制与权限」并加入「缺少权限检测」（缺什么权限→哪些功能不可调用→去授权/重新检测）与原内置逆向能力全部区块；删除 `SettingsLocAmcpScreen.kt`；`MiaoIcons.Shield` 新图标；设置中心/更多功能单入口；路由重定向；引导文案统一。
- 聊天：Skills 入口改「@」文字圆钮（`ComposerGlyphButton`）。
- 工作台：删 Agent 预设；模型行→`ConversationModelSheet`；深度思考行循环切换 `ReasoningEffortOptions` 并调用 `setConversationReasoningEffort`；权限行 `produceState` 真实检测 `BuiltinPermissions` 显示能力/缺失项并跳权限页；底部「对话」→「使用手册」。
- 手册：`ManualScreen` 增加 `onNavigate`，目录行圈形「进入功能」、正文底部圈形主操作 + 相关章节，参考 Aiqyll 相关章节跳转；指南同步（workbench/chat/extension/reverse-control/overview）。
- 版本 0.1.35 / code 36；编译打包通过；APK 33,458,234 字节 sha256 `a7e39b68e4351a9806d49fbc25014c17827dfd9feb02a41c211ac76798645bb5`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.35-20261218测试版.apk`；推送 + Release v0.1.35，旧 v0.1.34 清理。**未实机**。


### 2026-12-18 19:45 — v0.1.34：抽屉会话文件夹缩小 / 界面去内部名称 / 内置能力免启动直调 / 权限说明与校验（versionCode 35）
- 抽屉：`MainActivity.kt` 会话文件夹 Row 缩小（外 padding 2dp、内 8/2/4/4、图标 13dp、名称 11.5sp、副标题 9sp、项目徽标 8.5sp、箭头 14dp、编辑按钮 24dp/图标 11dp），空文件夹提示 9.5sp。
- 去内部名称：界面与手册（设置页、更多功能、SettingsCenter、SettingsMcp、SettingsAbout、ManualCatalog、reverse-control.md）不再显示内部组件名；内部标识/许可文件/代码标识保留，功能逻辑不变；工作目录改 `MuyunData/软件/逆向工具`，日志中性化。
- 内置化：条目名「内置工具」默认启用；`ensureLocAmcpReady` 自动启动引擎并拉取清单；设置页只保留总开关/权限授权/能力分组，移除服务地址与启停按钮；AI 直接调用并自动就绪；工具消息前缀改「内置工具 · 工具名」；提示词分内置能力与外部 MCP 两段。
- 权限：新增 `core/dev/BuiltinPermissions.kt`（所有文件访问→逆向分析/文件系统；Root 或 Shizuku→系统控制；无障碍或 Root→屏幕输入；网络部署/其他无需额外权限）；设置页实时显示四项权限状态（去授权/检测/打开）与分组「权限已满足/权限不足」、所需权限、禁用态开关、去授权按钮；VM 开启前校验、默认启用/刷新按权限过滤、`syncBuiltinPermissions` 收回权限自动关闭、工具运行前 `denialForTool` 再次校验并返回明确说明。
- 版本 0.1.34 / versionCode 35；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 33,445,146 字节 sha256 `03154bc6a4257a23d1b0c2e2b258e4b28e9d3e61172ab592ee319c1b8eb57e3b`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.34-20261218测试版.apk`（旧 v0.1.33 删除）；推送 GitHub + Release v0.1.34（`MuyunMiaoAI-v0.1.34-test.apk`），旧 v0.1.33 Release/tag 清理。**未实机**。


### 2026-12-18 17:50 — v0.1.33：内置 LOCAmcp + 长按弹层改版 + 任务中发送双策略（versionCode 34）
- 读取 LOCAmcp 社区开源版（MIT）源码与预编译二进制，将 arm64/x86_64 `liblocamcp.so` 内置并随包携带许可；`LocAmcpServer` 本机启动（127.0.0.1:15399 + Bearer Token + 工作目录 MuyunData/软件/LOCAmcp）、`LocAmcpCatalog` 分类/优先级、MCP 全量拉取工具、默认启用逆向/文件/系统/网络部署、系统提示 52 个常用工具 Schema + 其余工具名、`adaptedLocAmcpCall` 原生替代 web_preview/app_list/app_launch；`SettingsLocAmcpScreen` 启停/重启/刷新/分类开关/日志 + 设置中心/更多功能/手册/关于页许可。
- 长按弹层：`MessageActionOverlay` 底部面板（顶部消息预览、图标动作行+说明、取消），顶栏联动变暗，用户消息仅复制/引用。
- 任务中发送：回答「直接读还是等完成」——实现两种可切换模式：立即读（默认插话打断当前生成带上下文继续）与排队完成（不打断，队列在任务结束后自动继续）；状态条显示排队数量，停止清队列。
- 版本 0.1.33 / code 34；编译打包通过；APK 34,181,825 字节 sha256 `6bfd7dc32175b98966aceb3146c17b07f7a678317b9836c199983e2093879aa9`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.33-20261218测试版.apk`；推送 + Release v0.1.33，旧 v0.1.32 清理。**未实机**。


### 2026-12-18 10:18 — v0.1.32：任务中插话 / 长按复制引用再次回答补充 / 自动项目文件夹 / 可折叠文件夹绑定项目 / 统一数据 MuyunData（versionCode 33）
- 插话：`sendMessage` 流式时取消旧任务并 join，`steerAbortPending` 让 `finishAssistant(interrupted)` 保留上下文不写占位，再带完整会话上下文续写；提示加「任务中插话」；Composer 生成中有输入时显示主色插话发送 + 独立停止键。
- 长按消息：`MessageBubble` 助手区域 `combinedClickable` + `DropdownMenu`（复制/引用/再次回答/补充内容）；引用条 `QuotedChip`，发送附 `[消息引用：AI 回复]`，气泡只显示标签；空正文回退思考。
- 项目：`deriveProjectName`/`ensureDevProject`/`projectOf` 自动建项目文件夹与绑定会话；`resolveTarget` 项目子目录、`pathWithProject` 补项目段；@ 面板项目区引用并绑定。
- 文件夹：`ChatFolder.boundProject` 持久化；`createChatFolder(name, project)` 留空自动命名、`updateChatFolder`、`deleteChatFolder`、`moveConversations` 带项目绑定；`DrawerPanel` 分组默认收起、点击展开、铅笔编辑。
- 数据：`DataWorkspace`（MuyunData + 清单）、`DevEnvironment.envRoot` 指向 MuyunData/环境 + 启动迁移旧目录、`data_list`、系统提示、`SettingsDataScreen` 统一数据管理区添加/删除自定义项。
- 版本 0.1.32 / code 33；编译打包通过；APK 23,196,904 字节 sha256 `8b8f53fb820ed979cac3183c040b7e94012429e9b390becd5567ab24278d5c15`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.32-20261218测试版.apk`；推送 + Release v0.1.32，旧 v0.1.31 Release/tag 清理。**未实机**。


### 2026-12-17 15:52 — v0.1.31：直显选择框持久/单选多选/涂画 Aiqyll 画笔移植 / 全功能审计补漏（versionCode 32）
- 选择框消失：原 `PICKER_INSTALL_JS` 点选后 650ms 恢复 outline。改为 `__muyunPickMarks` 持久高亮（outline 画元素自身，参考 Aiqyll LiveDevWebView highlight），`__muyunSyncPicks` 按已选集合同步；`MiaoLocalWebPreview` 接收 `pickedSelectors`，`onPageFinished` 与 `LaunchedEffect(pickMode, pickedSelectors)` 同步（刷新恢复、单选仅 1 框、多选全保留、移除/离开还原）。
- 单选/多选：`pickMulti` 默认多选；单选替换并保留同元素要求；多选重复元素定位已有项不重复；提示横幅/计数/完成（N）适配。
- 涂画：移植 Aiqyll `LiveDevBrush.kt` 为 `WorkbenchBrush.kt`（GPL 头 + FUSION 登记）；四色圆点 + 笔宽循环 + 撤销/清空；`brushPromptLine()` 发各颜色笔数；涂画无文字按默认要求发送；修掉原「无 picks 强制要求文字」与占位提示矛盾。
- 全功能审计补漏：`ChatScreen.sendCurrent` 补漏文件/图片附件（原来被静默丢弃），文件附件选时 `readTextFile` 读取≤64KB 文本发送，图片占位提示暂不支持理解，气泡隐藏附件正文；`MiaoViewModel.chatDraft` 草稿跨页保留；手册 `workbench.md` 更新。未打通项已记入 STATE next（本地 MNN/语音/图片多模态/MCP OAuth/Shizuku binder 等）。
- 版本 0.1.31 / code 32；编译打包通过；APK 23,115,164 字节 sha256 `9c04643b622b3aadd842961d86d8a7dc0e663e68994fec0c3505ec8af23c792f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.31-20261217测试版.apk`（旧 v0.1.30 删除）；推送 + Release v0.1.31，旧 v0.1.30 Release/tag 清理。**未实机**。


### 2026-12-17 11:42 — v0.1.30：修复 DSML 工具调用不出产物 / 隐藏 AI 代码 / 思考链自动窗口与次级 Markdown（versionCode 31）
- 用户 11:34 附两图：修复不生成产物；不显示 AI 生成代码；输出接近示例图（思考行→工具行→分点摘要→交付产物卡）；思考链参考 Aiqyll 与 dsh-Go。
- 根因：DeepSeek 模型把原生 DSML 工具调用标签直接输出在 content 中（`<...DSML...invoke name="write_file">` + `parameter name=...`），只识别 `<<<DEV_CALL>>>` 导致标签/整份 HTML 泄漏在气泡且 write_file 未执行。
- `DevSandbox.kt`：DSML 泛化解析（invoke/parameter 正则可容忍竖线/空格/换行）、XML 实体还原、normalizeTool；`parseCalls` 合并调用；`stripCalls`/`stripStreamingCalls` 去除完整/未闭合/半截 DSML（`findUnclosedDsml`/`trimPartialDsmlTail`）；`hasUnfinishedCall` 未闭合触发续写；普通正文 DSML 字样不误伤。
- `MiaoViewModel.kt`：提示词说明两种调用格式均可并勿重复；截断续写改写中性沿用原格式；交付摘要改清晰分点（文件/位置与打开方式/功能要点，几行到十来行）。
- `AssistantMarkdown.kt`：长代码块（>12 行）默认完全收起只显示「语言 · N 行 · 查看代码」，点击才展示源码；`secondary` 次级色。
- `ChatScreen.kt`：`ReasoningStrip` 传 `streaming = message.pending`；进行中自动展开三行实时窗口 + 标签呼吸；streaming 结束自动收回；折叠预览 `reasoningPreviewLine`（进行中取末行/结束取首行并剥 Markdown 记号）；展开用 `AssistantMarkdownText(secondary=true, 12sp/18sp)`。
- 版本 0.1.30 / code 31；compileDebugKotlin、assembleDebug 离线通过；APK 23,088,008 字节 sha256 `6a698e12a628ab90fdfe2c1ef2dfb023afccfc88e5c2f28e4b9f390ffd8a680b`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.30-20261217测试版.apk`（旧 v0.1.29 删除）；推送 GitHub + Release v0.1.30（`MuyunMiaoAI-v0.1.30-test.apk`），旧 v0.1.29 Release/tag 清理。**未实机**。


### 2026-12-17 10:25 — v0.1.29：AI 输出字号调小/排版紧凑、长代码块折叠、精简回复与 HTML 自动落盘产物、产物卡参考 dsh-Go（versionCode 30）
- 用户 10:10 指令：精简回复、开发产物展示参考 dsh-Go，不输出冗长说明；HTML 等内容直接生成或更新为可使用的开发产物；AI 输出对话区字体调小保持排版紧凑。
- `AssistantMarkdown.kt`：默认 16sp/26.4sp → 14sp/21sp；标题由正文派生（+3/+1.5/+0.5sp，行高 1.35–1.4）；代码 0.875 倍（12.25sp）行高 1.5；表格 13sp；引用块/代码块/表格内边距收紧；块间距 4dp；围栏代码块 >12 行默认显示前 8 行 + 「N 行 · 展开 / 收起」。
- `ChatScreen.kt`：`AssistantCard` 间距 4dp、正文 14/21sp；`ReasoningStrip` 摘要 11.5sp、展开思考 11sp/16sp、流式三行窗口 11sp/16sp；`SkillUsedRow`/`DevToolMessage`/`ToolResultBubble` 11–12sp 紧凑行距；`DeliveredFilesCard` 超 4 项折叠「全部 N 个文件 ⌄ / 收起」，26dp 徽标 + 12sp 文件名 + 10sp 路径·大小。
- `MiaoViewModel.kt`：`buildSystemPrompt` 全局精简回复 + 开发流程强调直接 write_file 生成/覆盖更新、回复仅 1–3 行、禁止正文粘贴整份代码；新增 `autoDeliverReplyArtifacts` 回合结束自动落盘回复中的完整 HTML/SVG 代码块并替换为产物提示（挂入 files）。
- 新增 `core/dev/ReplyArtifacts.kt`：围栏扫描（保留原下标可替换、兼容 CRLF）、HTML 闭合校验、title/h1/时间戳命名、同名序号去重。
- 版本 0.1.29 / versionCode 30；compileDebugKotlin、assembleDebug 离线通过；APK 23,082,444 字节 sha256 `3c772baff9781260697688a805e78bde3b1c0d749b636c7f8ef5a981d501286e`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.29-20261217测试版.apk`（旧 v0.1.28 删除）；推送 GitHub + Release v0.1.29（`MuyunMiaoAI-v0.1.29-test.apk`），旧 v0.1.28 Release/tag 清理。**未实机**。


### 2026-12-17 07:45 — v0.1.26：毛玻璃错位/环境校验/目录收纳/直显多选防键盘/skills搜索置顶/AI去边框/侧栏缩小（versionCode 27）
- 用户 07:32 指令（附 3 张截图，调用 code-surgeon/ui-ux-pro-max/karpathy）：顶部毛玻璃镜像重影；内置环境未装完显示已安装；绑定目录后会话出现绑定文件夹名并收纳；直显点选点击输入框弹键盘；点选新增多选可逐项提要求点完成回主对话并显示在对话框；开发主项目输入名字不随键盘上移；引用 skills 加搜索与置顶；取消 AI 输出边框；左侧栏会话按钮缩小。
- `MainActivity`：毛玻璃坐标修复（页面层 Box 去 `statusBarsPadding`，`AnimatedContent` 加全屏+状态栏内边距）；`ConversationItem` 整体缩小并去重同名目录标签；`WorkbenchLiveTab` 回调传 `onOpenChat`。
- `LinuxEnv/DevEnvironment/SettingsEnvScreen`：rootfs 内符号链接安全校验、`verifyCommand` 二次校验、`force` 复用、过滤失效环境记录、共享大小 0、脚本严格化。
- `MiaoViewModel/MiaoStore/ChatScreen`：文件夹自动收纳、`pinned_skills` 持久化与置顶、技能搜索、弹层 `imePadding`、`AssistantCard` 无框。
- `WorkbenchPanel`：点选 JS 拦截 + 原生失焦 + `PickedDraft` 多选列表与完成回对话。
- 版本 0.1.26 / versionCode 27；compileDebugKotlin、assembleDebug 通过；APK 23,038,880 字节 sha256 `adf4cc52781a5a91cb2433400ce1ffcc9372c4f1a55d79ad5bfa712584695bdb`；归档 `a沐云杪AI-v0.1.26-20261217测试版.apk`（旧 v0.1.25 删除）；业务提交 `b788b8a`；推送 GitHub + Release v0.1.26（`MuyunMiaoAI-v0.1.26-test.apk`），旧 v0.1.25 Release/tag 清理。**未实机**。

### 2026-12-16 22:35 — v0.1.25：思考防抽搐（三行窗口+逐帧贴底）/ AI 输出铺满 / 开发直显修复（versionCode 26）
- 用户 22:20 指令（附视频与截图，调用 ui-ux-pro-max/karpathy/沐云开发交接/code-surgeon）：修复视频中思考抽搐；AI 输出左右铺满；修复开发直显不显示；多用 Aiqyll 与 dsh-Go 源码。
- `ChatScreen.kt`：`ReasoningStrip(active)`、`ReasoningTickerWindow`（恒高 3×17sp，尾部 1200 字、无界高度 Layout 测量 + graphicsLayer 80 线性 160ms 上滑）、`reasoningTickerTail`；折叠摘要取首行前 40 字并显示「思考中」；`AssistantCard` thinkingActive/showTyping（思考流式时隐藏 TypingDots 占位行）。滚动改 Aiqyll 式逐帧贴底校准：`followBottom`、拖拽立即暂停、`snapshotFlow { !isScrollInProgress && !canScrollForward }` 恢复、帧循环 + `streamTick` 同帧 `scrollToItem(lastIndex, Int.MAX_VALUE)`。`BoxWithConstraintsCompat` 回传全宽，助手 `bubbleMax = maxBubbleWidth`、用户 `*0.82f`。
- `WorkbenchPanel.kt`：`WorkbenchLiveTab` 重写——扫描过滤 html/htm、index.html 优先、优先绑定项目、记录 `scanError` + 空态显示工作区路径；`MiaoLocalWebPreview`（remember WebView + DisposableEffect 销毁 + shouldInterceptRequest 虚拟源 `https://muyun.local/` 经 `localAssetResponse` 读文件并设 MIME、防穿越；外链拦截；加载中/404/错误态；刷新保留 scrollY）；`AndroidManifest.xml` 增 `usesCleartextTraffic=true`。
- 参考来源：dsh-Go `thinking_pill.dart`（ThinkingTicker 思路）、Aiqyll `AIChatPanel.kt`（逐帧贴底校准）、Aiqyll `LiveDevWebView.kt`（WebView 生命周期/导航/滚动保留思路），均已登记 PROVENANCE。
- 版本 0.1.25 / versionCode 26；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 23,016,672 字节 sha256 `76dc4bc0c50bf5ecd681b0c149167fce55302733598f360ac01b20cd2b6e03b7`；归档 `a沐云杪AI-v0.1.25-20261216测试版.apk`（旧 v0.1.24 删除）；业务提交 `d3b3d5c`；推送 GitHub + Release v0.1.25（`MuyunMiaoAI-v0.1.25-test.apk`），旧 v0.1.24 Release/tag 清理。**未实机**。

### 2026-12-16 21:54 — v0.1.24：修复 AI 流式输出抽搐 + 输出字号对齐 dsh-Go（versionCode 25）
- 用户 21:47 指令（调用 code-bug-analyzer）：修复 AI 输出内容抽搐；AI 输出改为 dsh-Go 同款大小。
- `ChatScreen.kt`：移除每 token 触发的 `animateScrollToItem`；`LazyColumn` 末尾加底部锚点；新增 `stickBottom` 贴底跟随（`collectIsDraggedAsState` 上滑暂停跟随、回底恢复；增量无动画 `scrollToItem`，仅新消息且非流式平滑滚动）；切换会话贴底；移除 `Modifier.animateItem()`；`ReasoningStrip` 摘要行 `weight(1f)` 防止箭头左右滑动。
- `AssistantMarkdown.kt` 重写：正文 16sp/26.4sp（dsh-Go `chatBody` 16sp × 1.65）；标题 20/18/16.5sp（行高 1.4/1.4/1.45）；行内代码/代码块 14sp（0.875 倍）、代码块行高 21.7sp（1.55）；表格 14.5sp/21sp；引用 15.5sp；新增 `MdInlineText` 用 `remember` 缓存 AnnotatedString，减少逐 token 整段重排。
- 版本 0.1.24 / versionCode 25；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,998,036 字节 sha256 `06f9c2358a6eb899ffac99f3d3d49fa0631698648682386aeaff3c12f63342ac`；归档 `a沐云杪AI-v0.1.24-20261216测试版.apk`（旧 v0.1.23 删除）；业务提交 `f888e62`；推送 GitHub + Release v0.1.24（`MuyunMiaoAI-v0.1.24-test.apk`），旧 v0.1.23 Release/tag 清理。**未实机**。

### 2026-12-16 19:45 — v0.1.23：开发对话修复 / 视频风格输出 / 右侧开发工作台 / 状态栏统一 / 输入体验 / 更多功能（versionCode 24）
- `DevSandbox`：`parseCalls/stripCalls/stripStreamingCalls/hasUnfinishedCall/repairJson/parseFieldsLoose`，恢复 `normalizeTool`。
- `MiaoViewModel`：默认 maxTokens 8192（Models/MiaoStore/UI state）+ requestCfg 下限；流式 rawResponse 与可见内容分离；多调用（每轮≤4、总≤12）；自动续写（`continue` 工具行）≤2；`turnFiles` 在 finally 挂到当前 assistant 并 `finishAssistant`；修复空正文回退；计划模式提示与工具拦截；任务计时字段。
- `AssistantMarkdown.kt` + `ChatScreen`：`AssistantCard` 纯思考中间消息一行条；正文 Markdown；`StreamingStatusPill`；紧凑字号；`hideImeForSheet` 接入 @/附件/引用/技能/项目；`Composer` 有草稿不透明 alpha 1f。
- `ui/workbench/WorkbenchPanel.kt` + `MainActivity`：右侧滑出工作台（信息/直显）；WebView 预览、JS 点选桥、Canvas 涂画、自动刷新、发送 AI；顶栏网格按钮；状态栏与顶栏共用 `bgTop` 0.99→0.94→0.46→0 渐变 + 模糊，页面层 statusBarsPadding；更多功能改名与去重；手册新增 workbench.md（14 篇）并同步更多功能字样。
- 版本 0.1.23 / versionCode 24；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,990,716 字节 sha256 `9838792f03505710805db36c8616d2b6c789c7fc1794d9ef8c244b5695a1880f`；归档 `a沐云杪AI-v0.1.23-20261216测试版.apk`（旧 v0.1.22 删除）；业务提交 `a067f99`；推送 GitHub + Release v0.1.23（`MuyunMiaoAI-v0.1.23-test.apk`），旧 v0.1.22 Release/tag 清理。**未实机**。

### 2026-12-16 19:10 — v0.1.22：顶部一体化 / 桌宠缩小 / 项目与会话文件夹 / 按项目导出 / 真实 Alpine Linux 环境 / Skills 主动引用 / 设置精简（versionCode 23）
- `MainActivity` 顶部栏 `TopBarFrostedBackdrop` 改 `bgTop` 渐变 0.98→0.92→0.46→0 + 模糊；`ModeSwitch`/`CloudLocalSwitch` 用 `palette.glass` 统一。
- `WhaleBalance.kt` 重写动态全宽：桌宠 30×36/36×44dp 休息在余额左侧、每 14–26s 沿输入框上沿全宽走 3.6s；余额缩小 11.5/9sp；`ComposerTopRow` rowHeight 40dp，消息底部留白 184dp、欢迎页 150dp。
- 项目/文件夹：`DevProject/listProjects/createProject`、`bindConversationProject/unbindConversationProject`（自动建/复用 ChatFolder，会话 folderId 自动归类）、系统提示注入项目上下文、`ComposerProjectChip` + `ProjectPickerSheet`（新建并绑定/项目列表/解除绑定）。
- 导出源码：`exportSourceZip(root, project)` 筛选项目；`ExportSourceDialog` 共用；全部功能与开发沙盒顶部按钮打开选择弹窗。
- 真实环境：复制 Aiqyll PRoot 5 个 .so 到 jniLibs（arm64-v8a/x86_64）与 Alpine rootfs 到 assets/container；`packaging.jniLibs.useLegacyPackaging=true`；新增 `LinuxEnv.kt`（Kotlin tar.gz 解压 + DNS/阿里云源 + PRoot 运行 + /root/workspace 挂载）；`DevEnvironment.kt` 重写为真实 apk 安装四套环境（quick/compile/reverse/android），manifest/工具清单；`DevSandbox` env_* 传 context；`SettingsEnvScreen` 重写为真实 Linux 卡（初始化/测试 uname -a）+ 内置环境安装 + 调用/删除；`SettingsDataScreen` 计 Linux rootfs；`TerminalScreen` 优先真实 Linux（输入「模式」切换）。
- Skills：`sendMessage(raw, forcedSkillName)`、`buildSystemPrompt(forcedSkill)` 注入强制要求；ChatScreen 星芒技能按钮、`SkillRefChip`、`SkillPickerSheet`，发送后清除。
- 设置精简：移除 悬浮窗助手/防烧屏/内置环境/对话与记忆 入口；存储空间标题简化；`AllFeaturesScreen` 常用组在前（终端/产出的文件/内置环境/导出项目源码/使用手册/浏览器/悬浮球/防烧屏/后台运行），更多组在后。
- 手册更新 chat/builtin-env/storage/faq/overview 与 Catalog 关键词。版本 0.1.22 / versionCode 23；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,874,244 字节 sha256 `8be6c39837801c78d1a9445955e7bce7173af5e4068ec4998c45c774065ad0d9`；归档 `a沐云杪AI-v0.1.22-20261216测试版.apk`（旧 v0.1.21 删除）；业务提交 `c8b2bb6`；推送 GitHub + Release v0.1.22（`MuyunMiaoAI-v0.1.22-test.apk`），旧 v0.1.21 Release/tag 清理。**未实机**。

### 2026-12-16 18:30 — v0.1.21：余额回旧 / 思考折叠 / 交付文件下置 / 全部功能搜索去重 / 使用手册 / 内置环境与统一目录 / 源码导出（versionCode 22）
- `WhaleBalance.kt` 恢复 v0.1.20 之前版本（余额 + 本轮消耗气泡、90dp 桌宠）；`ChatScreen` `ComposerTopRow` 恢复 44dp 旧布局，消息底部留白 192dp、欢迎页 160dp；`ReasoningStrip` 默认收起只在思考行显示摘要；`AssistantCard` 改为回复正文 + 下方 `DeliveredFilesCard`；`MiaoViewModel` 把 `result.files` 挂到新 assistant 消息、工具消息不再带 files；`attachDeliveredFilesToReply` 迁移旧会话。
- `AllFeaturesScreen.kt` 重写：搜索框 + 去重后的三组卡片（当前对话/扩展功能/自动化与开关），集中悬浮球、防烧屏、后台运行，新增内置环境、使用手册、导出项目源码。
- 新增 `ui/manual/ManualCatalog.kt`/`ManualScreen.kt` + `assets/docs/guide/` 13 篇 md；`Screen.Manual` 路由；设置中心/全部功能入口。
- 新增 `core/dev/DevEnvironment.kt`：统一目录 `Mychangwu/环境/`、manifest.json/工具清单.md、四套内置环境（android/quick/reverse/compile）、installBuiltin/installFromUrl/registerLocal/call/remove；`DevSandbox` 增 `env_list/env_install/env_call/env_remove` 与系统提示；`SettingsEnvScreen` + `Screen.SettingsEnv`；`SettingsDataScreen` 增环境占用与逐项删除（`EnvRecord`）。
- 新增 `DevWorkspace.exportSourceZip()`、`MiaoViewModel.exportProjectSource()`、`WorkspaceScreen` 顶部导出按钮与全部功能入口。
- 版本 0.1.21 / versionCode 22；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 15,264,294 字节 sha256 `c12936d437dd1c9d4276cfe18e5e0e28eda518fe9edb5852221ca245436cfc4a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.21-20261216测试版.apk`（旧 v0.1.20 测试包删除）；业务提交 `059d533`；推送 GitHub + Release v0.1.21（`MuyunMiaoAI-v0.1.21-test.apk`），旧 v0.1.20 Release/tag 清理。**未实机**。

### 2026-12-16 17:00 — v0.1.20：输入框改矮 / 余额优化 / 思考一体化 / 去黑色灵动岛改系统实时活动 / 悬浮球优化（versionCode 21）
- `ChatScreen.kt`：输入框改矮（文本区最小高 74→42dp、15sp/21sp、内边距 9/6dp），底部留白 224→178dp、欢迎页 190→150dp；新增 `AssistantCard` + `ReasoningStrip`（思考区淡主色 5% 底 + 分隔线 + 正文同卡）；移除旧 `ReasoningRow`。
- `WhaleBalance.kt`：90→46dp 单行紧凑；桌宠 32×42 / 40×44 贴底左侧/沿底部走动；胶囊单行「余额 │ -本轮消耗」（去掉「本轮消耗」长文案）。
- 灵动岛：`MainActivity.kt` 移除 `DynamicIsland`；新增 `core/device/MiaoLiveActivity.kt`（系统实时活动：静默常驻进度通知、API 36+ Live Update 提升字段与 ProgressStyle/shortCriticalText、chronometer、点击带会话 id 跳转）；`MiaoNotificationCenter.ensureChannels` 注册 `miao_live` 渠道；`AndroidManifest.xml` 增 `POST_PROMOTED_NOTIFICATIONS`；`MiaoViewModel` 任务开始/阶段切换/结束发布/停止实时活动，`optimizePrompt` 同步；`SettingsNotificationsScreen` 文案更新。
- 悬浮球优化：`AgentOverlayService.kt` 任务开始自动展开气泡、终态 2.6s 后自动收起（点球后取消自动）；`MiaoViewModel` 上报按 `OverlayPolicy.shouldFlushDelta`（120ms）合流思考/回复、阶段切换与结束强制 flush；`TaskRuntimeState` 计入 `promptOptimizing`；`optimizePrompt` 上报 OverlayFeed。
- `SettingsCenterScreen.kt` 搜索占位「搜索设置」、无结果提示精简；版本 0.1.20 / versionCode 21；`SettingsAboutScreen`/`SettingsCenterScreen` 版本文案 0.1.20。
- 构建：`compileDebugKotlin`、`assembleDebug` 通过；APK 15,103,150 字节 sha256 `d89d2f062b46b7d4d05d49392508504ab7a5857e5aa2a53f8232f629a06bae76`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.20-20261216测试版.apk`（旧 v0.1.19 测试包删除）；业务提交 `60df761`；推送 GitHub + Release v0.1.20。**未实机**。

### 2026-12-16 16:30 — v0.1.19：防烧屏与悬浮窗助手（悬浮球）完全照搬 Aiqyll 源码（versionCode 20）
- 新增 `core/device/antburnin/`：`AntiBurnInService.kt`（照搬 Aiqyll 扫描线/黑屏悬浮窗服务，去 Hilt 改 `MiaoServices` 单例）、`AntiBurnInBlackActivity.kt`、`AntiBurnInSettingsRepository.kt`（DataStore `anti_burn_in_prefs`：mode 0–3、线宽/间隔/速度、snapshot/restore）、`AntiBurnInBlackState.kt`、`TaskRuntimeState.kt`、`applyAntiBurnMode(context, mode)`。
- 新增 `core/device/overlay/`：`OverlayFeed.kt`（OverlayPhase/OverlayUiState/OverlayFeed/OverlayPolicy）、`OverlayWindowGeometry.kt`（placeBubble/BubbleAnchor）、`OverlaySettingsRepository.kt`（DataStore `overlay_prefs`）、`OverlayController.kt`、`AgentOverlayService.kt`（双窗口 ComposeView，自备 Lifecycle/SavedState/ViewModelStore 宿主）、`OverlayBubble.kt`（球+气泡+问题卡+授权卡）、`OverlayAgentModels.kt`（AskUserQuestionManager/ToolPermissionManager/PendingUserQuestion/PendingToolPermission/PermissionChoice）、`OverlayMiaoTheme.kt`；素材 `app/src/main/assets/overlay/whale_girl.webp`。
- 新增 `core/device/MiaoServices.kt`（手动单例容器，承接 Hilt @Singleton）、`core/ui/MiaoTokens.kt`（Spacing/Radius/OVERLAY_ENTER_MS/OVERLAY_EXIT_MS）、`core/util/FileLogger.kt`（轻量 logcat 版本）；`core/ui/Theme.kt` 增 `MiaoThemeState`；`MiaoBackgroundServices.kt` 删除旧 `MiaoFloatingBallService` 与 `FeatureServices.setFloatingBall`，`MiaoNotificationCenter.ensureChannels` 增 `anti_burn_in_service`/`agent_overlay` 渠道。
- 新增 `ui/settings/AntiBurnInSection.kt`、`SettingsAntiBurnScreen.kt`、`OverlaySettingsSection.kt`、`OverlaySettingsViewModel.kt`、`OverlayWidgets.kt`（AppSwitch/SingleChoiceDialog/SettingsGroup/SettingsRow/OverlaySettingsDivider/OpenAppResume/openAppDetails 适配）、`SettingsOverlayScreen.kt`。
- 接入与清理：`MiaoViewModel.kt` 上报 OverlayFeed（`onTaskStarted/onThinking/onReply/onPhase/onTokens/onBalance/onTaskFinished/onTaskCancelled`）、`ui.streaming` → `TaskRuntimeState.setRunning` + 任务开始 `applyAntiBurnMode`、主题切同步 `MiaoThemeState`；`MainActivity.kt` 移除 `BurnInProtectionOverlay`；`MiaoApp` 初始化 `MiaoServices`；`MainActivity` 增 `MiaoOverlayNav`/`consumeOverlayIntent`/`onNewIntent`、防烧屏 modeFlow 收集与 `onResume` 补启、`Screen.SettingsAntiBurn`/`Screen.SettingsOverlay` 路由与恢复；`SettingsCenterScreen`/`AllFeaturesScreen`/`BackgroundTasksScreen` 入口；`Navigation.kt` 新路由；`AndroidManifest.xml` 增 `FOREGROUND_SERVICE_DATA_SYNC`、两服务（dataSync）与黑屏 Activity，删旧悬浮球服务；`strings.xml` 增 Aiqyll 文案（"Aiqyll" → "沐云杪AI"）；版本 0.1.19 / versionCode 20；`SettingsAboutScreen`/`SettingsCenterScreen` 版本文案更新。
- 构建：`compileDebugKotlin` 通过、`assembleDebug` 通过；APK 15,103,122 字节 sha256 `445fdb67cffa395a097a283aca0fecd4a9fc328787a516eea6abe694d902cee0`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.19-20261216测试版.apk`（旧 v0.1.18 测试包删除）；业务提交 `48fb822`；推送 GitHub + Release v0.1.19。**未实机**。

### 2026-12-16 14:42 — 手机控制 + 内置浏览器/终端/酒馆/子代理 + 通知/灵动岛/悬浮球/防烧屏/后台运行 + @引用 + 全部功能页 + 设置搜索 + 存储空间分析清理（v0.1.18 / versionCode 19）
- `core/device/` 新增：`PhoneControl.kt`（权限检测/root-shell/app-shell/共享存储安全路径读写/打开应用/全局动作/手机工具执行）、`MiaoAccessibilityService.kt`（无障碍全局动作与开关检测）、`MiaoBackgroundServices.kt`（通知中心、后台运行服务、悬浮球服务、FeatureServices）。
- 新增 `core/dev/WebBrowser.kt`（网页抓取/HTML 转纯文本/URL 归一化/搜索）与 `SubAgents.kt`（4 角色）。
- `Models.kt`：`FeatureSettings` / `TavernCard` / `SubAgentRun` / `Conversation.tavernCardId`；`MiaoStore.kt`：features_json / tavern_cards_json / subagent_runs_json 持久化与编解码；`MiaoViewModel.kt`：features/tavernCards/subAgentRuns/pendingBrowserUrl 状态、updateFeatures、酒馆 CRUD/startTavernChat、exportCurrentConversationLog、pruneProviderModels、clearSubAgentRuns、translateText、executeDevCall（browse/subagent/phone_*/sandbox 分流）、runSubAgentTask、系统提示新增酒馆人设/手机控制/浏览器/子代理说明、finishAssistant/stopGeneration 后台通知。
- 新增页面：`AllFeaturesScreen.kt`、`TerminalScreen.kt`、`BrowserScreen.kt`、`TavernScreen.kt`、`SubAgentScreen.kt`、`BackgroundTasksScreen.kt`、`SettingsPhoneControlScreen.kt`、`SettingsNotificationsScreen.kt`；重写 `SettingsDataScreen.kt`（存储空间分析与清理 + 占比条 + 单项清理确认）；`SettingsCenterScreen.kt`（搜索框 + 新入口 + 版本 0.1.18）；`SettingsProviderEditScreen`/`SettingsProviderDetailScreen` 自动移除无效模型；`ChatScreen.kt` @ 引用文件和对话（选择层/引用 chip/发送拼接/气泡引用标签）、新工具行映射、思考翻译、Composer @ 按钮；`Navigation.kt`/`MainActivity.kt` 新路由（AllFeatures/Terminal/Tavern/SubAgent/BackgroundTasks/Browser/SettingsPhoneControl/SettingsNotifications）、pendingBrowserUrl 自动跳转、DynamicIsland 灵动岛、BurnInProtectionOverlay 防烧屏、onResume/onPause 前台标志与服务同步、抽屉新增全部功能入口、系统提示/权限（POST_NOTIFICATIONS / FOREGROUND_SERVICE(_SPECIAL_USE) / SYSTEM_ALERT_WINDOW / QUERY_ALL_PACKAGES）+ 无障碍服务声明 + 资源 ic_stat_miao / miao_accessibility_config。
- 版本 0.1.18 / versionCode 19；`compileDebugKotlin`、`assembleDebug` 通过；APK 15,335,249 字节 sha256 `4a6045a478bd38f961f46d81b9fb8b90878ca0b9fc4c48c1eb7172fa59235c92`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.18-20261216测试版.apk`（旧 v0.1.17 测试包删除）；推送 `origin/main`（e391da6）并发布 Release `v0.1.18`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.18 （单 APK 资产 `MuyunMiaoAI-v0.1.18-test.apk`）。**未实机**。

### 2026-12-16 14:25 — 内置开发沙盒 Mychangwu + 每日应用使用时间 + 气泡缩小 + dsh-Go 风格消息 + 顶部透明模糊（v0.1.17 / versionCode 18）
- 新增 `core/dev/DevWorkspace.kt`（Mychangwu 根目录解析/权限回退/分类规则/路径安全解析/扫描/删除/大小与时间标签）与 `core/dev/DevSandbox.kt`（`<<<DEV_CALL>>>` 解析与 strip、7 个工具 write_file/read_file/list_files/make_dir/run/preview/delete_file、基础 shell mkdir/ls/cat/echo/pwd/rm、HTML/图片预览标记）。
- 新增 `ui/dev/DevPreview.kt`（`DevFilePreviewDialog`：HTML WebView 沙盒运行、图片、文本/代码、其它信息；`DevFileBadge`）与 `ui/WorkspaceScreen.kt`（环境状态卡、权限引导按钮、分类胶囊、产物列表、点击预览、删除确认）。
- `Models.kt` ChatMessage 增 `toolName/toolDetail/toolOutput/files/skillName`；`MiaoStore.kt` 消息编解码扩展 + `app_usage_json` 存储；`MiaoViewModel.kt` `appUsage` 状态与 `addAppUsage`、启动后台创建 Mychangwu、系统提示加入沙盒工具说明与插件/Skills 分开注入、发送时匹配技能名、工具调用循环（最多 8 次，Dispatchers.IO 执行）、`matchSkill`、`buildTurns` 工具结果前缀。
- 使用统计：`SettingsUsageScreen.kt` 增加「每日使用应用时间」卡（应用时长合计、每天时长/占比条、AI 对话时长）、统计块改 2×2（Tokens/金额/AI 使用时间/应用使用时间）、`rangeDayKeys/dayKeyLabel`；`MainActivity.kt` 前台计时（onResume/onPause + 20 秒 ticker，`flushAppUsage`）；`SettingsCenterScreen` 副标题更新。
- 消息与聊天：`ChatScreen.kt` 气泡 14sp/13dp/12×8 内边距/最大宽 78%；助手消息独立 `SkillUsedRow` + `ReasoningRow`（思考 · 摘要可展开）+ 紧凑气泡；`DevToolMessage`（可展开工具行 + `DeliveredFilesCard` 交付文件卡片点击预览）；`ToolResultBubble` 改为可展开工具行；顶部/底部留白适配悬浮顶栏；`previewPath` 预览弹窗。
- 顶部容器透明模糊：`MainActivity.kt` MiaoRoot 重构为 `Box(statusBarsPadding)`，页面内容层用 `rememberGraphicsLayer` 录制，`TopBarFrostedBackdrop` 在 API 31+ 用 `BlurEffect(46f)` + `clipRect` + `drawLayer` 实时模糊背后内容，叠加竖向渐隐 `glassSoft` 薄纱；胶囊背景改 `surface 62%`；`HomeScreen`/`ChatScreen` 顶部内容留白 64/68dp 使内容可滚到顶栏下方；`HomeScreen` 新增「开发沙盒 · Mychangwu」入口；`DrawerPanel` 快捷胶囊与更多功能新增开发沙盒入口。
- 权限：`AndroidManifest.xml` 增加 MANAGE_EXTERNAL_STORAGE / READ_EXTERNAL_STORAGE(≤32) / WRITE_EXTERNAL_STORAGE(≤29) + requestLegacyExternalStorage；`MiaoApp.onCreate` 后台创建 Mychangwu；首次启动弹窗引导授权。
- 版本 0.1.17 / versionCode 18；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,751,505 字节 sha256 `ccfd62e52211d0778311e0ca5480cb9090cae0220790b79975b4650b46273f62`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.17-20261216测试版.apk`（旧 v0.1.16 测试包删除）；推送 `origin/main`（`cd14bd3`）并发布 Release `v0.1.17`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.17 （单 APK 资产 `MuyunMiaoAI-v0.1.17-test.apk`）。**未实机**。

### 2026-12-16 13:32 — 气泡/头像/附件预览/使用统计/清理入口/修复插件与 Skills 分类（v0.1.16 / versionCode 17）
- `ChatScreen.kt`：用户与 AI 气泡改四角统一 14dp 圆角；删除 AI 头像；新增 `PendingAttachment` 预览（相册/拍照显示图片缩略图无任何文字，文件显示格式徽标（扩展名/MIME）+ 文件名 + 移除键）；输入不再插入文字标记；发送清空附件。
- `Models.kt` / `MiaoStore.kt` / `MiaoViewModel.kt`：新增 `UsageRecord` 与 `usage_records_json`（id/ts/model/inputTokens/outputTokens/cost/currency/durationMs），每次云端轮次记录 `recordUsage`（失败计 0 金额保留时长，最多 2000 条）；初始化 id 防撞。
- `SettingsUsageScreen.kt` 重写：标题改「使用统计」，时间范围 今天/昨天/本月/上月/全部；汇总 Tokens、金额（按币种合并）、使用时间；每日使用时间按天分组列出时长/Token/金额/轮次；无记录时用历史对话兜底估算；保留云端余额卡。`SettingsCenterScreen` 入口改名并更新副标题。
- `SettingsAiScreen.kt` 移除「本地模型」分组与入口（参数 `onOpenLocalModel` 删除）；`MainActivity` 抽屉移除版本声明。
- 插件/Skills 分类：`importSkills`/`SkillImport` 导入归类 `kind="skill"`（合并为一个），手动新建保持 `plugin`；`MiaoStore.decodeSkills` 对旧版误存的导入 Skills 按特征迁移回 `skill`；文案同步。
- 版本 0.1.16 / versionCode 17；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,323,628 字节 sha256 `e9a4a2003af9d66838ef4b2cc154e2c76e45cca13e8c83d5ef2555ca17f4a440`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.16-20261216测试版.apk`（旧 v0.1.15 删除）；推送 `origin/main`（`2ac4572`）并发布 Release `v0.1.16`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.16 （单 APK 资产 `MuyunMiaoAI-v0.1.16-test.apk`，旧 v0.1.15 Release/tag 已清理）。**未实机**。

### 2026-12-16 12:10 — 输入框按 Aiqyll 视频重做：通透悬浮卡片 + 消息穿透 + 无多余容器（v0.1.15 / versionCode 16）
- `ChatScreen.kt`：消息/欢迎页铺满整屏（`fillMaxSize` + 键盘/导航 inset；LazyColumn bottom padding 224dp 保证最后一条可滚到输入框上方），输入层 `align(BottomCenter)` 悬浮于消息层之上；删除底部透明容器中的 Aiqyll 竖向渐变蒙版（避免遮挡/白雾），背后消息直接透过半透明输入框可见。
- `Composer` 重写为视频同款两排卡片：`RoundedCornerShape(20.dp)`、`palette.surface.copy(alpha=0.76f)` 半透明底、1dp `hairline` 描边、无投影；padding 水平16dp / 上14dp / 下10dp；上排 `BasicTextField` 文本区 min 74dp、占位「输入消息，与 AI 对话…」16sp；下排右对齐：灯泡优化 → ＋附件 → `SendButton` 36dp 素圆键（发=success 绿 / 停=danger 红 / 空闲 8% 文字底）；全屏展开键保留 36dp 位于发送键正上方且右缘对齐；高度过渡使用 `animateContentSize` + dsh-Go 动效令牌。
- 移除旧 dsh-Go 折叠 `open` 布局与 `SendKey`/`ContextRing` 残留，移除 `usageSummary`；`ComposerTopRow` 44dp 自定义 Layout 继续保证余额气泡位于输入框上方不被遮盖。
- 版本 0.1.15 / versionCode 16；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `9c62cc36cf68da62d44968f4e6d50adb1c276c42e05477cacb61717163c58cfa`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.15-20261216测试版.apk`（旧 v0.1.14 测试包删除）；推送 `origin/main`（`f9b6db0`）并发布 Release `v0.1.15`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.15 （单 APK 资产 `MuyunMiaoAI-v0.1.15-test.apk`，旧 v0.1.14 Release/tag 已清理）。**未实机**。

### 2026-12-16 11:12 — 修复余额遮盖 + 输入框 Aiqyll 外观/蒙版/按钮布局 + dsh-Go 动效（v0.1.14 / versionCode 15）
- `ChatScreen.kt`：`ComposerTopRow` 改 `Layout` 自定义测量：44dp 容器、子项解除高度限制完整测量 90dp 并底边对齐（`place(0, heightPx - placeable.height)`），余额气泡不再被输入框覆盖、桌宠向上溢出；底部区域包 `Box` 绘制 Aiqyll 竖向渐变蒙版（surface 0→0.98，只到余额位置）；`Composer` 按 Aiqyll 重做外观与按钮（14dp→展开，16dp→14dp 收起；无阴影；surface 98%；1dp border；padding 8/4；文本 padding 16/10 min 44dp max 140dp；左侧优化/＋平铺 36dp 20dp icon；右侧 `SendButton` 36dp 圆键 + 44dp 进度弧，发=success 绿、停=danger 红、空闲 8% 文字底；全屏展开 36dp 对齐发送圆右缘）；移除 `ContextRing`/`SendKey`/`usageSummary`。
- `WhaleBalance.kt`：取消 `requiredHeight`，恢复 `height(90dp)`（外层 Layout 已允许自然高度），`WhaleBalanceBar` 保持 `BottomEnd`。
- 版本 0.1.14 / versionCode 15；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `b98de36a58a9d6f57c661b65c2c385422d7ffd44097b24688057de5fdd7f0e15`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.14-20261216测试版.apk`（旧 v0.1.13 测试包删除）；推送 `origin/main`（`6871e01`）并发布 Release `v0.1.14`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.14 （单 APK 资产 `MuyunMiaoAI-v0.1.14-test.apk`，旧 v0.1.13 Release/tag 已清理）。**未实机**。

### 2026-12-16 10:26 — 输入框背后透明容器改矮到余额气泡位置，桌宠向上溢出（v0.1.13 / versionCode 14）
- `ChatScreen.kt` `ComposerTopRow`：高度 90→42dp（`height(42.dp).padding(bottom=4.dp)`），仅覆盖余额气泡行；容器保持完全透明（无背景/描边），输入框上移。
- `WhaleBalance.kt`：`WhaleBalanceBar` 内容对齐改 `BottomEnd`；`WhaleBalancePet` 根 Box 改 `requiredHeight(WhaleBarHeight)`，在 38dp 容器内保持 90dp 内部坐标系，桌宠向上溢出绘制到消息区上方，余额气泡贴容器底边不再错位。
- 版本 0.1.13 / versionCode 14；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `8cb20450845f73ff764e6ca739693a7caa9be337fe29f5aa08dda194bbe37a41`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.13-20261216测试版.apk`（旧 v0.1.12 测试包删除）；推送 `origin/main`（`2b84b9e`）并发布 Release `v0.1.13`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.13 （单 APK 资产 `MuyunMiaoAI-v0.1.13-test.apk`，旧 v0.1.12 Release/tag 已清理）。**未实机**。

### 2026-12-16 09:30 — 输入框布局回正 + dsh-Go 开合动效 + 全屏按钮对齐 + 背后容器改矮（v0.1.12 / versionCode 13）
- `ChatScreen.kt`：`ComposerTopRow` 仅保留 `WhaleBalanceBar`，高度 112→90dp（透明容器）；底部 Spacer 14→8dp；`Composer` 重写为 dsh-Go 式单进度开合布局（`BoxWithConstraints` + `TextMeasurer` 换行探测 + `Layout` 3 子项：前导 ＋/提示词、文本框、尾部展开+用量环+发送），打开进度 `MiaoMotion.COLLAPSE_MS` + `MiaoMotion.Collapse`；输入框本体 `.background(palette.surface.copy(alpha=0.92f))` + 阴影 + 细描边（非透明）；＋ 与提示词优化进入输入框内部左侧 36dp 圆形按钮；≥150 字全屏展开按钮改为 36dp、在尾部列右缘对齐发送键（同尺寸同右缘）；移除旧 `TopActionButton`。
- `WhaleBalance.kt`：桌宠常量等比缩小（`WhaleBarHeight` 112→90dp、idle 52×64→44×54、happy 67×70→57×60）。
- 版本 0.1.12 / versionCode 13；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `8218307170140ff5bc390c1353e20bf33a55d4c49dc661c91794713d8ed34b48`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.12-20261216测试版.apk`（旧 v0.1.11 测试包删除）；**未推送、未发布 Release**；未实机。

### 2026-12-16 07:20 — 笔记/知识库分离 + 会话多选/文件夹/绑定目录 + 输入框重构/附件/优化/全屏 + 云端胶囊会话模型 + MCP 双标签 + 插件/skills（v0.1.11 / versionCode 12）
- `Models.kt`/`MiaoStore.kt`：`Note` 两套存储键 `notes_json`/`knowledge_json`；`ChatFolder` + `chat_folders_json`；`Conversation` 新增 `folderId/boundDir/boundDirName/providerId/model/reasoningEffort`；`SkillItem.kind`（plugin/skill）；`AiConfig.reasoningEffort`；`ReasoningEffortOptions`。
- `MiaoViewModel.kt`：笔记与知识库 CRUD 分离；`createChatFolder/moveConversations/bindConversationDir/deleteConversations`；`effectiveProvider` 与按会话覆盖的 `config`；`setConversationModel/setConversationReasoningEffort`；`optimizePrompt/consumeOptimizedPrompt`；`importSkills` 合并为单个插件。
- `CloudProtocols.kt`：OpenAI Chat/Responses、Anthropic、Gemini 接入思考强度参数（归一化/预算/thinkingConfig）。
- `MainActivity.kt` + `ui/ConversationModelSheet.kt`（新）：笔记/知识库路由、`Screen.Knowledge`、编辑器 knowledge 参数；抽屉多选条/文件夹筛选/长按菜单（多选/移动文件夹/绑定目录）；云端胶囊点击打开会话模型底部弹层（配置/模型/思考强度/管理 API），长按仍切云端本地；绑定目录持久授权。
- `ChatScreen.kt` 重构：输入框透明描边；＋ 与提示词优化位于余额同行左侧；＋ 底部弹层「拍照/相册/文件」（TakePicturePreview/GetContent/OpenDocument）；移除语音键、爱心、笔、模型胶囊；发送键闲置态显示淡色上箭；≥150 字发送键上方显示全屏展开按钮 + 全屏输入 Dialog（可优化/发送）。
- `SettingsMcpScreen.kt`：列表卡片仅保留工具计数；编辑页「配置/工具」双切换，工具页搜索框 + 刷新工具 + 逐个开关。
- `SettingsSkillsScreen.kt`：标题/入口改「插件/skills」，插件/Skills 双切换，添加插件改底部弹层（遮罩+把手+四入口），编辑保留 kind；`SkillImport.kt` ZIP/文件夹多技能合并为一个插件。
- 验证：compileDebugKotlin、assembleDebug 通过；APK 14,547,704 字节 sha256 `89c0bb5a97516426511d23462b48a571e3cb52dfcbf8b595e3a39a029b28be97`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.11-20261216测试版.apk`（旧 v0.1.10 测试包删除）；Git 提交 `a4574d8` + `1c44c57`。**未实机**。

### 2026-12-16 00:45 — 余额对齐 + 原图桌宠 + 插件导入/改名 + MCP 作用域/工具开关 + 输入框一体化（v0.1.10 / versionCode 11）
- `WhaleBalance.kt`：改用上传原图透明底精灵（`pet_whale_idle/happy.png`），三态休息/走动/说话，嘴部气泡与小泡泡，删除 Canvas 手绘；`ChatScreen` 余额条右边距 16dp 对齐输入框。
- `core/skill/SkillImport.kt`（新）+ `SettingsSkillsScreen.kt` 重写：插件改名、＋ 菜单（新建/文件/ZIP/文件夹导入）、SAF 解析；`MiaoViewModel.importSkills`。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`McpServer.scope`、`McpToolInfo.enabled`、`toggleMcpTool`、测试保留启停、提示/调用过滤启用工具。
- `SettingsMcpScreen.kt`/`SettingsMcpEditScreen.kt`：全局/项目分组、作用域选择、工具行内开关与计数。
- `ChatScreen.kt` `Composer`：dsh-Go 模型胶囊 + Aiqyll 圆形按钮（记忆/新对话）+ dsh-Go tray 玻璃胶囊菜单。
- 验证：compileDebugKotlin、assembleDebug 通过；APK {size} 字节 sha256 `{sha}`。**未实机**。

### 2026-12-16 00:25 — 顶栏/输入框/矢量桌宠 + 本地模型参数 + 技能与 MCP + 设置精简（v0.1.9 / versionCode 10）
- `MainActivity.kt`：`AppTopBar` 单行化去掉 ＋；新增本地模型/技能/MCP 路由与分支（兼容旧 `settings_generation` 恢复）。
- `ChatScreen.kt`：Composer 收起态 footer 改 0 尺寸占位修复点击无反应，移除父级 clickable/FocusRequester；新增 `ToolResultBubble`。
- `WhaleBalance.kt`：重写为 Canvas 矢量桌宠 `drawBigFishMaid`（Lie/Walk/Talk）+ 自适应宽度余额气泡（`¥` 符号）+ 嘴部气泡/小泡泡；删除 3 张 PNG。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`SkillItem`/`McpServer`/`McpToolInfo`/`LocalModelConfig` + DataStore + 内置技能/CRUD/MCP 测试/本地模型保存/提示注入/MCP 工具调用循环。
- `core/ai/McpService.kt`（新）：Streamable HTTP MCP 客户端。
- 新设置页：`SettingsLocalModelScreen`、`SettingsSkillsScreen`（含 `SettingsSkillEditScreen`）、`SettingsMcpScreen`（含 `SettingsMcpEditScreen`）；删除 `SettingsGenerationScreen`；精简 `SettingsCenterScreen`/`SettingsAppearanceScreen`/`SettingsConversationScreen`。
- 验证：compileDebugKotlin、assembleDebug 通过；APK {size} 字节 sha256 `{sha[:8]}…{sha[-4:]}`。**未实机**。

### 2026-12-15 22:55 — 云端胶囊 + 大肥鱼桌宠 + 输入框开合 + 自定义背景图 + 抽屉长按菜单（v0.1.8 / versionCode 9）
- `MainActivity.kt`：`CloudLocalSwitch` 改单胶囊 `● 云端/● 本地`；`ModeSwitch` 计数 `AI·N`；`DrawerPanel` 去筛选/分组、扁平列表、层叠键展开更多功能、底部只留设置；`ConversationActionSheet` + `RenameConversationDialog` + `DeleteConversationDialog`；根层接入长按菜单状态。
- `WhaleBalance.kt` 重写：余额 134×34dp + 本轮消耗红字同胶囊（46dp，动画高度）；三态素材桌宠（lie/idle/happy PNG）定时走动与点击互动。
- `ChatScreen.kt` `Composer`：dsh-Go 风格单进度开合 `Layout`；`Motion.kt` 加 `COLLAPSE_MS/Collapse`。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`WallpaperConfig` + `wallpaper_*` 持久化 + 导入/移除/参数方法；`Conversation.pinned` + 重命名/置顶/复制全文。
- `core/ui/Wallpaper.kt`（新）+ `Theme.kt`/`Components.kt`：`LocalWallpaper`、`WallpaperBackdrop`（cover/zoom/align 窗口 + 模糊 + 薄纱 guard）；`SettingsAppearanceScreen.kt` 新增背景图设置卡；`MiaoIcons.kt` 新增 Pin/Copy/Image。
- 验证：compileDebugKotlin、assembleDebug 通过；APK 14,090,097 字节 sha256 `e6d17728…1c67`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.8-20261215测试版.apk`（旧 v0.1.7 测试包删除）；Git 提交 `e76c7f4` 推送 main，tag/Release `v0.1.8`（prerelease，资产 `MuyunMiaoAI-v0.1.8-test.apk`），旧 v0.1.7 release 与 v0.1.7/v0.1.4 tag 清理。**未实机**。

### 2026-12-15 22:10 — 云端/本地切换 + 余额鲸娘 + 模型编辑/渠道详情 + dsh-Go 风格外观（v0.1.7 / versionCode 8）
- `MainActivity.kt`：`AiStatusPill` 替换为 `CloudLocalSwitch`（点击进 AI 设置、长按切换云端/本地，`pointerInput detectTapGestures`）；抽屉胶囊顺序 知识库/记忆库/待办；新增渠道详情/模型编辑路由与分支；`MiaoTheme` 传 `themeMode/customThemeColor`；`ApplySystemBars` 深色同步系统栏图标。
- `WhaleBalance.kt`（新）+ `ChatScreen.kt`：输入框右上余额胶囊（108×28dp）+ 本轮消耗红字（点击收起）；Canvas 自绘小鲸娘（鲸鱼兜帽/蓝发/肚兜/尾巴/眨眼/开心表情/水泡爱心），点击余额互动，9–16 秒定时爬上余额来回走动 5.2 秒；本地模式免消耗；输入框 `navigationBars.union(ime)` + 14dp 上移。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`AiModelConfig` + `modelConfigs` 持久化；`engine_mode/theme_mode/custom_theme_color` 持久化；`setEngineMode` 允许本地（预留提示）；`saveModelConfig`。
- `SettingsProviderDetailScreen.kt`（新，参考 dsh-Go 渠道详情）：Hero 状态、模型数/协议、连接卡（Base URL/API Key/测试连接）、模型列表点击编辑、删除渠道确认。
- `SettingsModelEditScreen.kt`（新，参考图 2/3）：名称、上下文/最大输出（输入+预设胶囊）、输入类型分段、思考开关与五档位多选、保存校验。
- `SettingsAiScreen.kt` 去白条统一玻璃底并跳详情；`SettingsProviderEditScreen.kt` 模型行点击进编辑、右侧「使用/当前」切换当前模型。
- `Theme.kt` + `SettingsAppearanceScreen.kt`：6 套配色（新增暮霞/石墨）、深色派生、`customOf` 自定义主色；dsh-Go 风格外观页（浅/深/跟随系统预览卡、色环色卡、自定义色环槽、色相条+推荐色）；全页硬编码白色表面改 `palette.surface`。
- 验证：compileDebugKotlin 9s、assembleDebug 9s 通过；APK 13,480,187 字节 sha256 `ec1065a1…d018`；归档 v0.1.7；Release v0.1.7（旧 v0.1.6 清理）。**未实机**。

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
| 构建 | ✅ 通过（v0.1.37 compileDebugKotlin / assembleDebug 通过） | 2026-12-18 21:59 |
| 测试 | 未授权 N/A | — |
| 本地运行 | 未做（无设备授权） | — |

## 5. 待用户拍板

- 鲸娘 Canvas 三态（趴/走/互动）是否需更多动作或宠物包导入？外观壁纸/图标/启动页是否补齐？图4 账号登录是否要做？
- 常规页笔记与知识库仍共用同一数据；多供应商切换在编辑页点选
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。

（v0.1.2 业务提交 `c1b58d1`，交接文档随后提交并推送。）

（v0.1.3 业务提交 `dd95cdb`；v0.1.4 业务提交 `9cfedf0`，交接文档随后提交并推送。）
