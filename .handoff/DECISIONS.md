# 决策记录（ADR 精简版）

## 索引

| 编号 | 决策 | 状态 | 日期 |
|---|---|---|---|
| D-001 | 新工程独立重写，不引用旧工程源码 | accepted | 2026-12-15 |
| D-002 | dsh-Go 只借设计/数值，不复制代码 | accepted | 2026-12-15 |
| D-003 | Aiqyll 仅移植多供应商协议层 | accepted | 2026-12-15 |
| D-004 | 单模块 + ViewModel/StateFlow + DataStore，不引 Hilt/Room | accepted | 2026-12-15 |
| D-005 | 自绘 5 个缺失图标 + material-icons-core | accepted | 2026-12-15 |
| D-006 | 首期本地引擎只留接口，先云端 | accepted（用户拍板） | 2026-12-15 |
| D-007 | 顶部 [常规|AI] 双按钮 + 侧边抽屉替代底部 Tab，默认进 AI | accepted（用户指令 + 参考图） | 2026-12-15 |
| D-008 | 启动恢复上次页面；会话拆为多会话历史；抽屉与设置对齐 Aiqyll/dsh-Go | accepted（用户指令 + 截图） | 2026-12-15 |
| D-009 | 侧边抽屉按 5 张参考图重做（搜索/时间分组/快捷胶囊/底部更多功能卡） | accepted（用户指令 + 参考图） | 2026-12-15 |
| D-010 | 抽屉遮罩改独立全屏层；知识库改名；记忆改用户记忆页；顶栏 AI 胶囊（模型→余额）；费用红字；设置中心拆独立子页 | accepted（用户指令 + 截图） | 2026-12-15 |
| D-011 | 恢复被移除功能；AI 设置改多供应商管理（列表/添加编辑/拉取模型弹层/生成参数） | accepted（用户指令 + 4 张截图） | 2026-12-15 |
| D-012 | 抽屉去云端API与记忆库改名；常规页恢复笔记；供应商页去自定义面板；顶栏响应式间距 | accepted（用户指令 + 3 张截图） | 2026-12-15 |
| D-013 | 顶栏云端/本地切换（点击配置/长按切换）；余额鲸娘 Canvas 自绘；渠道详情+模型编辑；dsh-Go 风格外观（明暗/配色/自定义） | accepted（用户指令 + 5 张截图） | 2026-12-15 |

---

## D-001 新工程独立重写

- **背景**：用户要求 `F:\AIzyqu\沐云杪AI` 完全重新开发，不复用原沐云杪AI 代码，只保留 UI 设计与功能。
- **决定**：新目录新包名 `com.muyun.miao`，全部 Kotlin 重新编写；旧工程仅读设计文档。
- **代价**：旧工程的 RAG/文件索引/MNN/局域网等成熟实现不会自动继承。
- **替代方案**：复制旧工程改造 —— 被用户否决。
- **证据**：`docs/开发日志.md`、`FUSION/PROVENANCE.md`

## D-002 dsh-Go 只借设计/数值

- **背景**：dsh-Go 为 AGPL-3.0，复制代码会让整体义务升级。
- **决定**：只参考 36 键、48/86 开合、90/160/240/280ms、`cubic-bezier(.65,0,.35,1)` 等公开数值与交互，Compose 代码独立实现。
- **代价**：精度靠人工对照，无法同步上游。
- **替代方案**：整体改 AGPL 搬码 —— 否。
- **证据**：`core/ui/Motion.kt`、`ui/ChatScreen.kt`、`FUSION/PROVENANCE.md`

## D-003 Aiqyll 仅移植协议层

- **背景**：Aiqyll（GPL-3.0）体量大，MVP 先让对话闭环成立。
- **决定**：只参考并改写 CloudProvider/CloudProtocols/CloudChatService 的请求构造与 SSE 解析；工具总线、MCP、检查点、技能记忆等留待后续。
- **代价**：Agent 能力（工具调用/规划）暂缺。
- **证据**：`core/ai/` 三个文件头注释、`FUSION/PROVENANCE.md`

## D-004 不引 Hilt/Room

- **背景**：MVP 状态模型简单，离线构建依赖越少越稳。
- **决定**：Application + AndroidViewModel + MutableStateFlow；DataStore 存 JSON。
- **代价**：数据量大时需自行分页/迁移；后续可评估引入 Room。
- **证据**：`MiaoViewModel.kt`、`core/data/MiaoStore.kt`

## D-005 自绘图标

- **背景**：离线缓存无法解析 material-icons-extended。
- **决定**：使用已缓存的 material-icons-core，缺失的 5 个图标用 ImageVector 自绘。
- **代价**：图标样式需自己维护。
- **证据**：`core/ui/MiaoIcons.kt`、`gradle/libs.versions.toml`

## D-006 首期先云端

- **背景**：用户拍板先云端 + 预留本地接口。
- **决定**：`LocalChatEngine` 接口 + `PendingLocalEngine` 占位提示；设置页保留「本地引擎 · 预留」。
- **代价**：离线不可用。
- **证据**：`core/ai/LocalEngine.kt`、`SettingsScreen.kt`

## D-007 顶部双按钮导航 + 侧边抽屉

- **状态**：accepted（用户 2026-12-15 17:26 指令 + 参考图）
- **背景**：原底部 4 Tab（首页/笔记/对话/设置）占用底部空间且与参考图不符；用户要求顶部只保留「常规」「AI」两个按钮，默认进 AI，其他功能收进侧边菜单（参考 Aiqyll 分组行 / dsh-Go 玻璃抽屉）。
- **决定**：移除 `BottomBar`；顶部 `AppTopBar` = 44dp 菜单键 + [常规|AI] 分段胶囊 + ＋ + 云端状态胶囊；默认页面栈 `[Screen.Chat]`；笔记/待办/设置/清空对话/主题/记忆收进左侧抽屉；笔记、设置页用 `ScreenTitle(onBack)` 返回。
- **代价**：笔记/待办多一步（开抽屉）；没有底部 Tab 的直达性；未做抽屉边缘滑动手势。
- **替代方案**：保留底部 Tab 只加顶部按钮 —— 与用户「精简成两个按钮」冲突，否。
- **证据**：`MainActivity.kt`（AppTopBar/DrawerPanel）、`docs/UI设计规范.md` 第六节、Release v0.1.1

## D-008 入口记忆 + 多会话历史 + 设置对齐

- **状态**：accepted（用户 2026-12-15 18:24 指令）
- **背景**：固定默认 AI 对话页不满足“上次在哪下次就在哪”；单会话无法保留历史记录；抽屉缺少会话历史与 Aiqyll 式设置分组。
- **决定**：
  - DataStore 记 `last_mode` + `last_screen`，每次页面变化写入；编辑页记父级；首次无记录默认 AI。
  - 新增 `Conversation` 多会话模型（migrate 旧 `chat_json`），`MiaoUiState.messages` 派生保持旧 UI 兼容；抽屉列会话并可切换/删除。
  - 常规页去除时段问候；抽屉加「显示思考过程」等开关；设置页加对话与记忆、用量统计、清空当前/全部会话。
- **代价**：状态模型从单列表改为会话列表；停止/删除/切换需处理流式收尾（已处理）；草稿仍未跨页保留。
- **替代方案**：仅恢复顶部常规/AI 模式不恢复子页 —— 不满足“上次是什么页面”；保留单会话 —— 无法提供会话历史，否。
- **证据**：`MiaoViewModel.kt`、`MiaoStore.kt`、`MainActivity.kt`（buildInitialStack / DrawerPanel / ConversationRow）、`docs/UI设计规范.md` 第七节

## D-009 侧边抽屉按参考图重做

- **状态**：accepted（用户 2026-12-15 18:51 指令 + 5 张参考截图）
- **背景**：v0.1.2 抽屉为简单列表+开关，与参考图（Aiqyll/dsh-Go 会话历史抽屉、底部更多功能卡、设置分组）差距较大。
- **决定**：抽屉改为固定头部（来过 N 天 + Layers 键 + 新对话胶囊）、搜索胶囊、快捷胶囊（笔记/待办/记忆）；列表区「全部对话」+ 4 档筛选 + 时间分组（今天/昨天/7天/30天/更早按月，口径参考 Aiqyll ChatDrawer GPL-3.0）；会话行带云端标签与删除，搜索时显示命中片段高亮；底部固定玻璃卡（更多功能展开/云端 API/设置）；新增 `first_use_at` 与自绘 `Layers`/`Grid` 图标。
- **代价**：抽屉信息密度升高，筛选/搜索与日期分组需维护；搜索仅定位会话不定位消息；主题/记忆/思考过程开关收进设置页（快捷记忆胶囊保留）。
- **替代方案**：保持 v0.1.2 简版抽屉 —— 不满足参考图；直接复制 Aiqyll ChatDrawer.kt 整套（含多选/文件夹/归档等）—— 体量大且依赖其会话层级，否。
- **证据**：`MainActivity.kt` `DrawerPanel`/`ConversationItem`/`sessionGroupKey`、`docs/UI设计规范.md` 第八节、Release v0.1.3


## D-010 抽屉修复 + 知识库/用户记忆 + 顶栏模型/余额/费用 + 设置拆分

- **状态**：accepted（用户 2026-12-15 19:16 指令 + 两张截图）
- **背景**：抽屉展开后点击遮罩点不动；笔记/记忆命名与功能定位需调整；用户要在顶栏直接配置 AI 参数并看到模型/余额与单轮花费；多页面按钮重复；设置页单页过长需按分区拆分。
- **决定**：
  - 遮罩改为抽屉浮层内独立的 `fillMaxSize()` 点击层，面板与遮罩同级且面板在遮罩之上。
  - Note 模型保留，所有文案改「知识库/知识」；常规页内联输入直接添加待办、快速记录知识，条目可点按勾选/点开编辑。
  - `UserMemory`（称呼/身份/偏好/习惯/备注）首次与手动重新生成时按使用习惯统计自动填充，MemoryScreen 可微调；开启记忆时与知识库摘要一起进入系统提示。
  - 顶栏右侧胶囊点击进 `SettingsAi`；`AiConfig` 增 temperature/maxTokens/customPrompt；配置保存后模型名展示 3 秒再切余额；余额通过 `CloudChatService.fetchBalance` 查询，失败显示「余额 —」。
  - SSE 解析 `ChatChunk.Usage`，无 usage 按 1.6 字符/token 兜底；`CostEstimator` 按模型公开标价估算费用，红字横幅展示至点击/新会话/切会话/清空/保存配置。
  - 设置拆为 `SettingsCenterScreen`（入口页）+ 外观/对话与记忆/AI/用量/数据/关于 6 个独立子页与语义化路由键；旧 `SettingsScreen.kt` 删除。
- **代价**：新增余额/费用估算需随服务商定价表维护；不支持余额接口的服务商只显示占位；设置子页数量增加但保留原校验与状态。
- **替代方案**：仅保留单页设置 —— 与用户「设置中心入口页 + 分区独立子页」要求冲突；余额手动输入 —— 用户未要求且自动查询更贴近需求，失败时占位。
- **证据**：`MainActivity.kt` `AiStatusPill`/抽屉遮罩、`MiaoViewModel.kt`、`CostEstimator.kt`、`CloudChatService.kt`、`ui/settings/*`、`docs/UI设计规范.md` 第九节、Release v0.1.4

## D-011 恢复移除功能 + AI 设置多供应商管理

- **状态**：accepted（用户 2026-12-15 19:34 指令 + 4 张 Aiqyll 风格截图）
- **背景**：v0.1.4 为去重移除的入口用户要求恢复；「AI 引擎与参数」单表单形态不符合参考图的多供应商管理体验。
- **决定**：
  - 恢复顶栏 ＋、Home Hero/快捷三宫格、Chat 输入条 ＋ 菜单与展开胶囊、抽屉 Layers/更多功能/云端 API 行、生成参数页引擎模式。
  - 引入 `AiProvider` 多供应商模型与 `ai_providers_json` 持久化，旧 `config_json` 自动迁移为「默认供应商」；`MiaoUiState.config` 由当前生效供应商 + 全局参数派生，所有既有页面零改动复用。
  - AI 设置页 = 供应商列表 + 生成参数入口；新增编辑页实现 DeepSeek 预设、基本信息、自定义请求头、上游格式、选项（已启用/完整 URL/Response API/OpenAI 缓存键/多 Key/网络代理）、自定义面板、模型列表与拉取模型底部弹层（搜索/加载/错误/添加/全部添加）。
  - 协议层支持完整 URL、OpenAI Responses API 流式、prompt_cache_key、多 Key 失败切换重发、自定义请求头、单供应商 HTTP 代理。
- **代价**：多供应商状态与迁移复杂度增加；自定义面板仅保存字段、运行测试占位；Gemini Response API 未开启（未实现）；余额只覆盖公开接口服务商。
- **替代方案**：仅把所有设置堆回单页表单 —— 与截图多供应商列表/添加页/弹层不符；引入 Aiqyll 整套 Room/MCP/脚本体系 —— 超出单模块离线约束，否。
- **证据**：`ui/settings/SettingsAiScreen.kt`、`SettingsProviderEditScreen.kt`、`SettingsGenerationScreen.kt`、`Models.kt` `AiProvider`、`MiaoViewModel.saveProvider/selectProviderModel`、`CloudProtocols.kt`、`docs/UI设计规范.md` 第十节、Release v0.1.5

## D-012 抽屉精简 + 常规页笔记 + 去自定义面板 + 顶栏响应式

- **状态**：accepted（用户 2026-12-15 20:01 指令 + 3 张截图）
- **决定**：
  - 抽屉底部固定卡移除「云端 API」行；快捷胶囊「记忆 · 开/关」→「记忆库」，知识库与记忆库入口都保留在抽屉。
  - 常规页恢复笔记文案（Hero/统计/快捷入口/区块/快速记录/编辑器）；知识库页与记忆库页仍从抽屉进入，共用同一份本地笔记数据（未拆分数据表）。
  - 添加/编辑供应商页移除「自定义面板」整卡；`AiProvider` 仍保留 panelScript/scriptParams 字段兼容持久化。
  - 顶栏 `AppTopBar` 使用 `BoxWithConstraints`：≥380dp 单行（18dp 留白、42dp 按钮、12dp/10dp 间距）；<380dp 两行（导航行 + 状态胶囊行）。`ModeSwitch`/`AiStatusPill` 高度与文字宽度收紧。
- **代价**：窄屏顶栏高度增加；常规页「全部笔记」与抽屉「知识库」进入同一页面，文案入口不同但数据未拆分。
- **证据**：`MainActivity.kt` `AppTopBar`/`DrawerPanel`、`HomeScreen.kt`、`SettingsProviderEditScreen.kt`、`docs/UI设计规范.md` 第十一节、Release v0.1.6

## D-013 云端/本地切换 + 余额鲸娘 + 渠道/模型编辑 + dsh-Go 风格外观

- **状态**：accepted（用户 2026-12-15 21:52 指令 + 5 张截图）
- **背景**：用户要求顶栏改回云端/本地切换、余额移到聊天输入框右上方并展示每轮消耗、加小鲸娘互动；模型要可点击编辑（参考图 2/3 与 dsh-Go）；外观主题使用 dsh-Go 风格；并去除默认供应商白条。
- **决定**：
  - 顶栏右上 `AiStatusPill` 改为 `CloudLocalSwitch`：点击进 AI 设置，长按切换引擎模式；`engine_mode` 持久化，本地模式发消息走预留契约并明确提示。
  - 新增 `WhaleBalance.kt`：余额胶囊缩小至 108×28dp 置于输入框右上，下方红色本轮消耗；Canvas 自绘小鲸娘，点击互动（台词/弯眼/水泡爱心），每 9–16 秒爬上余额来回走动 5.2 秒；输入框 `navigationBars.union(ime)` + 14dp 上移。
  - 抽屉胶囊顺序 知识库/记忆库/待办；供应商卡片统一 `palette.glass` 去白条。
  - 新增渠道详情页（参考 dsh-Go provider_detail_page）与模型编辑页（参考图 2/3 与 provider_model_page）：`AiModelConfig` 持久化（名称/上下文/输出上限/输入类型/思考档位）；模型行点击编辑、右侧切换当前。
  - 外观主题重写：6 预设（新增暮霞/石墨）+ 自定义色环槽、浅/深/跟随系统预览卡、色相条+推荐色；`MiaoTheme` 支持 `themeMode/customColor`，`darkOf` 派生深色并在状态栏/导航栏同步图标明暗。dsh-Go 为 AGPL-3.0，仅参考视觉与交互口径，Compose 代码独立重写未复制 Dart。
- **代价**：鲸娘为简化三态 Canvas 绘制，无骨骼/导入宠物包；深色模式部分自绘色仍沿用主题色；本地引擎仍无法真正推理；图 4 的官方/订阅账号登录页未实现（当前 API Key 体系）。
- **证据**：`WhaleBalance.kt`、`MainActivity.kt` `CloudLocalSwitch`/`ApplySystemBars`、`SettingsProviderDetailScreen.kt`、`SettingsModelEditScreen.kt`、`Theme.kt`、`SettingsAppearanceScreen.kt`、`docs/UI设计规范.md` 第十二节、Release v0.1.7

## D-014 云端单胶囊 + 大肥鱼桌宠 + 输入框开合 + 自定义背景图 + 抽屉长按菜单

- **状态**：accepted（用户 2026-12-15 22:30 指令 + 4 张图）
- **背景**：顶栏 [云端|本地] 分段与参考图 1 的单胶囊不一致；余额与消耗分离且字小；桌宠需换成用户提供的鲸娘素材；输入框展开动画要参考 dsh-Go composer；需自定义背景图（参考 dsh-Go 壁纸）；抽屉会话需长按菜单（参考 Aiqyll）、去除筛选与时间分组、更多功能换入口。
- **决定**：
  - `CloudLocalSwitch` 改为单个白玻璃胶囊（7dp 圆点 + 云端/本地，42dp 高，点击配置/长按切换）。
  - 余额气泡 134dp 宽，消耗红字并入同一胶囊（有消耗时 46dp 两行，高度动画）；桌宠用三张透明底 PNG 素材实现趴/走/开心三态，保持 9–16s 定时走动与点击互动。
  - 输入框按 dsh-Go composer 的「单一 open 进度驱动一切」重写为 Compose 自定义 `Layout` + `TextMeasurer` 换行探测，280ms easeInOutCubic。
  - 新增 `WallpaperConfig` + `Wallpaper.kt`（cover/zoom/align 源窗口裁切、可选模糊、页面色薄纱与 guard 顶底加强），图片复制到应用私有目录，设置入口放外观主题页底部；未实现动图/视频。
  - 会话 `pinned` 持久化；长按底部菜单提供置顶/重命名/复制全文/删除确认（Aiqyll 的工作区绑定/子会话/批量选择未移植）；抽屉移除筛选与时间分组；更多功能改由头部层叠键展开，底部只留设置。
- **代价**：背景图仅静态图，缩放/取景用滑杆而非手势；模糊在 Android 12 以下无效（仅薄纱保护）；桌宠为静态三态切图；`pin/copy` 为简化功能，不涉及工作区。
- **替代方案**：用 Canvas 重画新桌宠 —— 与用户「参考素材图片」差距大且耗时，改切图；引入 dsh-Go 壁纸视频/GIF 渲染 —— 超出本轮，后续按需补。
- **证据**：`MainActivity.kt`、`WhaleBalance.kt`、`ChatScreen.kt` `Composer`、`core/ui/Wallpaper.kt`、`SettingsAppearanceScreen.kt`、`docs/UI设计规范.md` 第十三节

## D-015 顶栏修正 + 输入框修复 + 矢量桌宠 + 本地模型参数 + 技能/MCP + 设置精简

- **状态**：accepted（用户 2026-12-16 00:05 指令）
- **决定**：
  - 顶栏改为单行：菜单 + [常规|AI·N] + 弹性空白 + 引擎胶囊（最右）；移除顶栏 ＋ 按钮。
  - 输入框点击修复：根因是收起态 footer 胶囊以单行高度覆盖输入区并拦截/抢占触摸；改为 `open ≤ 0.005` 时 footer 只渲染 0 尺寸占位，并移除父级 clickable/focusRequester，由 `BasicTextField` 自己处理聚焦。
  - 余额气泡改为 wrap-content（`animateContentSize`）并按实测尺寸定位桌宠；文案只显示货币符号 `¥`（`¥12.34`/`¥ …`/`¥ —`）与「本地 · 免消耗」，不显示「余额」。
  - 桌宠改用 Compose Canvas 矢量重绘 `drawBigFishMaid`（不随包携带位图），三态 Lie/Walk/Talk；说话时嘴巴开合、主气泡带尾巴指向嘴巴、嘴周扇形冒出小气泡/爱心。
  - 原「生成参数」入口替换为「本地模型参数」页（SAF 选模型文件、CPU/GPU、线程、上下文、最大输出、温度、Top-P），持久化 `local_model_json`；本地推理引擎仍为预留。
  - 新增技能 Skills（参考 Aiqyll 模型与设置页；4 内置 + 自定义 CRUD/启停/恢复；启用后注入系统提示）与 MCP 服务（Streamable HTTP JSON-RPC 2.0，参考 Aiqyll McpClient/StreamableHttpTransport 重写；列表/编辑/测试/工具缓存；对话内用 `<<<MCP_CALL>>>` 标记块执行 tools/call 并自动续写最多 2 轮）。
  - 设置中心重排为三组，精简外观/对话页说明卡。
- **代价**：MCP 工具调用依赖模型遵循提示词标记而非原生 function calling；不支持 OAuth/stdio；技能暂不支持 SKILL.md 导入；本地模型参数仅保存不推理；矢量桌宠为程序化绘制，细节受 Canvas 简化所限。
- **证据**：`MainActivity.kt` `AppTopBar`、`ChatScreen.kt` `Composer`/`ToolResultBubble`、`WhaleBalance.kt`、`core/ai/McpService.kt`、`SettingsLocalModelScreen.kt`、`SettingsSkillsScreen.kt`、`SettingsMcpScreen.kt`、`SettingsCenterScreen.kt`、`docs/UI设计规范.md` 第十四节

## D-016 余额对齐 + 原图桌宠 + 插件导入/改名 + MCP 作用域/工具开关 + 输入框一体化

- **状态**：accepted（用户 2026-12-16 00:45 指令 + 2 张原图）
- **决定**：
  - 余额悬浮条右边距 16dp，与输入框玻璃右缘对齐。
  - 桌宠放弃手绘 Canvas，改用用户两张原图裁切的透明底精灵（idle/happy），确保画风与参考图一致；保留休息/走动/说话与嘴部小气泡。
  - 「技能」更名「插件」，新增 SAF 文件 / ZIP / 文件夹（SKILL.md/CLAUDE.md）三种导入，解析 frontmatter（参考 Aiqyll SkillParser）。
  - MCP 增 `scope`（global/project）与 `McpToolInfo.enabled`，列表分组、编辑页选作用域、卡片内逐工具开关；停用工具不注入提示也不可调用。
  - 输入框收起/展开几何沿用 dsh-Go composer；展开尾行改为 dsh-Go 模型胶囊 + Aiqyll 36dp 圆形图标按钮（记忆/新对话）；＋ 菜单改为 dsh-Go tray 风格玻璃胶囊，无额外覆盖层。
- **代价**：原图精灵无逐帧动画/眨眼（靠整体弹跳、摇摆、翻转表现）；ZIP 导入会忽略目录内脚本/资源文件；MCP 仍无 OAuth/stdio；输入框按钮较图标化，需靠语义与激活色辨识。
- **证据**：`WhaleBalance.kt`、`ChatScreen.kt` `Composer`、`core/skill/SkillImport.kt`、`SettingsSkillsScreen.kt`、`SettingsMcpScreen.kt`、`docs/UI设计规范.md` 第十五节

## D-017 工具确认改为输入框顶部内联卡 + 询问模式按钮（v0.1.62）

- **状态**：accepted（用户 2026-12-19 23:56 指令；参考 dsh-Go 审批卡 / Aiqyll ToolPermissionPanel）
- **背景**：v0.1.60 高危工具确认与 v0.1.59 移动数据安装确认使用 `MainActivity` 的 AlertDialog，打断对话；确认策略固定为「按风险」，用户无法在聊天输入框切换「全部询问 / 全部免询问」。
- **决定**：
  - 两处确认改为 `ChatScreen` 在 `Composer` 上方内联展示：`InlineToolApprovalHost`/`InlineApprovalCard` 与 `InlineMeteredEnvPrompt`；无请求时不占高度，不改变输入框平时位置与聊天体验。
  - `ToolPolicy.AskMode` 三档：`RISK` 按风险询问（默认，保持原行为）、`ALL` 调用和执行都需要询问（每次工具调用/执行确认）、`NONE` 全部无需询问（全部自动放行）；`FeatureSettings.askMode` 持久化，`MiaoViewModel.setAskMode` 清空本轮记忆、切到 NONE 时立即放行挂起的确认，`awaitApproval` 每次实时读取模式。
  - 输入框底排左下角新增 `AskModeChip`（盾牌+中文当前模式+下拉三档菜单），样式沿用项目胶囊/主题色/按压动效。
  - 不复制 dsh-Go（AGPL-3.0）Dart 代码，也不复制 Aiqyll（GPL-3.0）Compose 源码；按本工程主题与动效令牌独立实现。
- **代价**：工具确认卡不再能按系统返回键取消（需明确点拒绝/允许）；移动数据安装确认只在聊天页输入框顶部展示（离开聊天页时保留状态，进入聊天页可见）；`ALL` 模式下每次只读工具也会确认，交互更繁琐但更保守。
- **证据**：`core/dev/ToolPolicy.kt`、`ui/ChatScreen.kt`、`MiaoViewModel.kt`、`core/model/Models.kt`、`core/data/MiaoStore.kt`、`MainActivity.kt`、`docs/UI设计规范.md` 第三十一节

## D-018 询问按钮精简 + 环境进度可折叠 + 预览修复/扩展 + 环境自动补齐与失败自愈（v0.1.63）

- **状态**：accepted（用户 2026-12-20 00:47 指令）
- **背景**：左下角询问按钮显示策略全称偏宽；环境安装进度卡占满全宽且不可收起；重新对话按钮偏大；交付文件行因 `pressable` + `combinedClickable(onClick={})` 叠加导致点击预览失效；md/xml 仅当纯文本显示；AI 缺少环境时只提示手动 `env_install`，反复失败无自动补齐。
- **决定**：
  - `AskModeChip` 按钮文案固定「询问」，策略全称/说明保留在三档下拉菜单与语义；环境进度卡点击折叠为 158dp 胶囊（`animateDpAsState` 240ms）；重新对话按钮缩至 9×4dp / 12dp 图标 / 10.5sp；交付文件行统一 `pressableLong` 单手势（单击预览、长按分享）。
  - `previewKind` 新增 `xml`/`markdown`：Android 布局 XML 渲染手机界面、普通 XML 显示标签结构；md 用 `AssistantMarkdownText` 排版；弹窗保持 500ms 轮询并在文件变化后按版本重建/重载画面。
  - `DevEnvironment.call` 支持程序名别名并自动安装缺失内置环境，失败创建 `环境/auto/quick-<slug>.sh`；`MiaoViewModel` 在本轮工具/环境失败达 4 次（3–6 区间）时调用 `DevEnvironment.autoRepair` 补齐环境或创建快捷工具（每轮最多 3 次，用户拒绝/计划模式不计），提示词新增低依赖自愈策略。
- **代价**：环境自动补齐可能触发较大下载并占用当前工具等待时间（有进度卡与停止取消）；快捷脚本工具仅提供 lite 兼容 sh 转发，不替代完整 Python/Node/Java 运行时；XML 普通文件仅结构视图，非 Android 布局不做浏览器渲染；Markdown 预览复用对话排版，不支持 HTML 内嵌。
- **证据**：`ui/ChatScreen.kt`、`ui/dev/DevPreview.kt`、`core/dev/DevEnvironment.kt`、`core/dev/JavaUiPreview.kt`、`core/dev/ToolRegistry.kt`、`core/dev/DevSandbox.kt`、`MiaoViewModel.kt`、`docs/UI设计规范.md` 第三十二节

## D-019 询问按钮三色短标签 + 环境横条 + 沙盒/存储/环境页精简 + 灵动岛扩展 + 开发环境超时修复与统一更名（v0.1.64）

- **状态**：accepted（用户 2026-12-20 01:20 指令，附 ui-ux-pro-max / karpathy-guidelines）
- **决定**：
  - `AskMode` 对外短标签：RISK「默认」绿色实底白字、ALL「询问」淡蓝底主色字、NONE「危险」红色实底白字；说明保留完整含义，内部 key 不变兼容持久化。
  - `EnvAutoInstallBanner` 改为与输入框同宽（左右 16dp）的 30dp 横条，仅环境名称（42%）+ 进度条（58%），移除折叠与阶段/字节/百分比。
  - 开发沙盒页顶部大卡改紧凑状态条并移除长说明；存储页图例仅前 6 大占用，拆分 13 类占用并新增笔记/知识库/自定义插件技能/MCP/酒馆/子代理/开发产物/环境残留清理动作（均二次确认），环境工具列表与内置环境页详情默认折叠。
  - 实时活动 `Content` 增 phase/detail/model/provider/queued，通知正文/副标题/短关键文字与旧版 BigText 展示更多状态；VM `publishLive` 各阶段上报。
  - 超时修复：所有非交互 `sh`（PRoot 与宿主回退）stdin 指向 `/dev/null`，防止等待输入命令卡到超时；开发环境（lite）超时 300s、校验 180s、终端 180s。
  - 用户可见「简易环境/简易开发环境」统一更名「开发环境」；内部 key `lite` 与旧别名匹配保留。
- **代价**：环境下载横条不再显示阶段/字节/百分比或折叠；存储页项目更多需滚动；详情折叠需多点一次展开；关闭 stdin 后交互式命令不再可用（env_call 本就非交互）；旧版通知 BigText 与进度条可能受厂商 ROM 样式影响。
- **证据**：`ToolPolicy.kt`、`ChatScreen.kt`、`WorkspaceScreen.kt`、`SettingsDataScreen.kt`、`SettingsEnvScreen.kt`、`MiaoLiveActivity.kt`、`MiaoViewModel.kt`、`LinuxEnv.kt`、`DevEnvironment.kt`、`docs/UI设计规范.md` 第三十三节

## D-020 输入框收紧 + 任务中消息回显/发送方式上移 + 后台保活与调用优化 + 完成态/复制/顶栏小时数（v0.1.65）

- **状态**：accepted（用户 2026-12-20 09:54 指令，附 ui-ux-pro-max、Qyguifan规范）
- **决定**：
  - 输入框底排圆键 36→30dp、图标 22→18dp，发送键 30dp，询问/项目胶囊 7×4dp，间距收紧；发送方式行从 Composer 移除，并入 `StreamingStatusPill` 与「已用时」并排，第二档文案改「排队读取」。
  - `MiaoUiState.pendingSends` 回显任务中发送的文本（立即读/排队读取），写入会话/停止时移除；`queuedSends` 携带回显 id。
  - 任务期间通过 `KeepAliveHelper.startTaskService` 拉起临时前台保活服务（`ACTION_TASK`，不改用户常驻开关），状态流 `collectLatest` 在任务结束后延迟 1.5s 确认停止；任务开始同时持有 CPU/WiFi 锁。
  - `LinuxEnv` 就绪缓存 1.5s→30s；超时/取消时强制关闭进程及输入输出流；lite 超时 600s、其他 300s、校验 300/150s。
  - 新增 `looksLikeFinalAnswer`（≥120 字且含结论/总结/报告等且无未完成词）：`needsAutoContinue` 直接返回 false；续跑耗尽时若正文为完整答复且交付校验通过则正常收尾，不追加报错、不标记 error。
  - `AssistantMarkdownText` 标题统一 Bold；短状态行「结论/任务完成/总结」等粗黑；`splitAssistantError` 拆分正文与报错段，正文非错误时保持黑色，仅报错段红色；`extractErrorOnly` 仅复制报错段/错误关键字行（≤4000 字符）。
  - 顶栏 `ModeSwitch` 移除消息计数「AI·N」，改为对话进行中显示 `AI·x.xh`（累计应用使用时长 + 当前任务实时时长），空闲仅显示「AI」。
- **代价**：任务运行期间会显示临时前台运行通知（系统要求）；后台运行开关关闭时任务结束通知自动消失；顶栏小时数按应用使用时长估算（含对话与其他前台使用）；完成态判定放宽后个别含糊结尾可能不再自动续跑，可手动继续；报错复制为关键字/末尾行摘录，超长堆栈可能截断（≤4000 字）。
- **证据**：`MiaoViewModel.kt`、`core/device/MiaoBackgroundServices.kt`、`core/dev/LinuxEnv.kt`、`core/dev/DevEnvironment.kt`、`ui/ChatScreen.kt`、`ui/AssistantMarkdown.kt`、`MainActivity.kt`、`core/model/Models.kt`、`docs/UI设计规范.md` 第三十四节

## D-021 输入框恢复原大小 + 顶栏小时数延迟收缩 + 开发直显精简重排与全屏顶层（v0.1.66）

- **状态**：accepted（用户 2026-12-20 11:18 指令，附 ui-ux-pro-max）
- **决定**：
  - 输入框外内边距恢复 9/6dp、输入区 42dp + top 4dp、底排行 36dp 居中、按钮间距恢复 6dp；仅底排按钮保持 30dp 缩小尺寸。
  - 顶栏 `AI·x.xh` 在 streaming 结束后保留 3 秒再切回「AI」，宽度用 `animateContentSize` 平滑收缩；期间新任务开始立即恢复。
  - 开发直显移除「转 Python」「转 C」按钮（及对应 `converting`/`scope`/转换器调用）；非全屏顶部合并为单行（项目/页面 + 自动刷新小胶囊 + 刷新图标），多页面才显示文件胶囊；移除第二行操作区。
  - 「全屏」入口移到工作台顶栏（仅直显页签）；全屏时隐藏工作台标题/关闭/页签与直显顶部工具条，面板取消圆角满屏，预览占满剩余高度，退出全屏改为顶层悬浮按钮叠在右上角；返回键先退全屏再关闭工作台。
- **代价**：全屏状态下不显示项目名/自动刷新/刷新按钮与页面切换，需退出全屏使用；顶栏小时数结束后 3 秒内仍为展开宽度；直显不再提供 HTML 一键转 Python/C 入口（能力代码 `HtmlUiConverter` 保留未删除）。
- **证据**：`ChatScreen.kt`、`MainActivity.kt`、`WorkbenchPanel.kt`、`docs/UI设计规范.md` 第三十五节

## D-022 全屏退出键下移 + 底排对齐与左下按钮缩小 + 发送箭头居中 + 思考框固定贴底 + 进度条与余额同行（v0.1.67）

- **状态**：accepted（用户 2026-12-20 12:14 指令，附 ui-ux-pro-max）
- **决定**：
  - 全屏退出按钮从预览右上角悬浮改为直显底部模式行右侧（交互/点选/涂画同一行末端），删除 `WorkbenchFloatingButton`；返回键仍先退全屏。
  - Composer 底排外层改为 `Alignment.Bottom`，左下按钮行 `heightIn(min=30dp)` 垂直居中与右侧发送行对齐，解决多行输入出现全屏展开键时左下按钮悬空/不齐；询问与项目胶囊再缩小一号（5×3dp、9.5sp、9–10dp 图标）。
  - `MiaoIcons.ArrowUp` 路径整体上移 1 个逻辑单位至 y 5..19 居中；`SendButton` `AnimatedContent` 设 `contentAlignment = Center`。
  - 悬浮输入层顺序：最上余额+环境进度行 → 工具确认卡 → 移动数据确认 → 任务中发送回显 → 思考状态条（紧贴输入框固定第一位）→ Composer。
  - `ComposerTopRow` 接收 `envProgress`；下载中同一 40dp 行左侧 `EnvProgressInline`（0.52 权重，28dp 胶囊：名称+进度条+百分比）、右侧 `WhaleBalanceBar`（0.48 权重，桌宠/余额限右半区）；无下载时保持原全宽余额行为；移除独立 `EnvAutoInstallBanner` 行。
- **代价**：下载时桌宠活动范围限制在右半区；进度条名称/百分比字号较小（9–9.5sp）；模式行右侧有退出全屏时不再显示已选数量统计（全屏中）；
- **证据**：`WorkbenchPanel.kt`、`ChatScreen.kt`、`MiaoIcons.kt`、`docs/UI设计规范.md` 第三十六节

## D-023 全屏键归位模式行 + 左右边缘滑动侧栏 + 悬浮球/吉祥物/应用图标重设计（v0.1.68）

- **状态**：accepted（用户 2026-12-20 12:46 指令，附 ui-ux-pro-max）
- **决定**：
  - 直显「全屏/退出全屏」统一放到底部模式行右侧，顶栏不再放全屏按钮；已选/笔迹统计在非全屏时展示于其左（≤90dp）。
  - 根布局左右各 14dp 全高热区用 `detectHorizontalDragGestures`：左滑右≥44dp 打开抽屉，右滑左≥44dp 打开开发工作台（自动退出全屏）；打开时热区不参与，避免遮挡/冲突；顶部菜单仍从 16dp 起排不被遮盖。
  - 用图像生成（2K，消耗 3 次额度）参考图 2/3 画风重设计：512 WebP 悬浮球头像；透明底 446×1024 吉祥物「沐沐」；1024 应用图标并切五档方形/圆形 mipmap，清单声明 icon/roundIcon；关于页头部展示吉祥物。
  - 原 30 帧桌宠 `pet_action_*` 未替换（避免破坏编号动作与体积）；旧 `pet_whale_*` 未引用保持不动。
- **代价**：悬浮球默认形象与旧版不同，用户已自定义形象不受影响；14dp 边缘热区可能与系统返回手势竞争；应用图标为位图 mipmap（未做自适应分层 XML）；新吉祥物仅在关于页头部静态展示，桌宠仍为旧 30 帧。
- **证据**：`MainActivity.kt`、`WorkbenchPanel.kt`、`SettingsAboutScreen.kt`、`AndroidManifest.xml`、`assets/overlay/whale_girl.webp`、`res/drawable-nodpi/miao_mascot.png`、`res/mipmap-*`、`docs/UI设计规范.md` 第三十七节

## D-024 任意位置横滑侧栏 + 几何风应用图标 + webcat 云控接入（v0.1.69）

- **状态**：accepted（用户 2026-12-20 13:22 指令，附 ui-ux-pro-max 与 webcat 云控对接文档）
- **决定**：
  - 侧栏手势从左右 14dp 边缘热区改为根容器 `pointerInput` 的 `detectHorizontalDragGestures`，任意位置横滑累计 ≥48dp 触发（右滑抽屉 / 左滑开发工作台）；子组件消费事件时自动取消，不拦截点击与滚动。
  - 应用图标改用脚本程序化绘制纯几何风：对角切面钴蓝/宝蓝底、右下深蓝三角、右上圆环光晕、圆形拼合白云（含钴蓝几何 M/V 负形）、两道折线几何浪、菱形星芒与青色圆点；五档密度方形/圆形 mipmap。
  - 新增 `core/net` 包完整接入 webcat：`WebcatConfig.APP_ID` 单点定义；OkHttp 8s 超时 + 256KB 限读；`success && code 200..299` 判定；`stat.enabled` 才上报；弹窗严格串行（更新→公告→时间通知）且后台挂起、回前台展示；公告入队即标记已读（`ann_shown_<appId>_<version>`）；`apkDirect` 下载到外部私有 Download 后 Root 静默安装或系统安装器；`network_security_config` 仅放行 `source.webcat.top` 明文。
  - 使用统计页 `SettingsStatsScreen`：设置页顶栏右上角「统计」ghost 按钮进入；2×2 数据卡（今日启动/累计启动/累计使用分钟/最近使用日期）、统计 ID 与版本 + 刷新（轻提示）、说明行；本地 `stat_*` 存 SharedPreferences，冷启动每进程计一次，前台时长 `onPause` 结算。
  - `startupScript` 远程脚本不执行（文档标注可选）：避免执行网络下发 JS 的安全风险。
- **代价**：任意位置横滑与横向滚动条/横向手势组件可能竞争（子组件优先，消费后父级取消）；侧栏手势在垂直滚动起始后不会触发；几何图标为位图 mipmap（未做自适应分层 XML）；apkDirect 安装需用户允许未知应用来源（或 Root）；`stat.enabled=false` 时统计页仍可本地查看但刷新不会上报；统计 ID 仅在页面底部/服务信息行展示。
- **证据**：`MainActivity.kt`、`core/net/*`、`ui/WebcatDialogs.kt`、`ui/settings/SettingsStatsScreen.kt`、`scripts/gen_geometric_icon.py`、`docs/UI设计规范.md` 第三十八节

## D-025 统计融合与超级详情 + 备份恢复 + 全盘扫描入库 + 搜索增强 + 更新/免责声明 + 简洁图标（v0.1.70）

- **状态**：accepted（用户 2026-12-20 13:58 指令，附 ui-ux-pro-max）
- **决定**：
  - 移除设置页顶栏「统计」按钮与独立 `SettingsStatsScreen`，把启动/使用统计卡与刷新并入 `SettingsUsageScreen`（不显示 App ID）；新增超级详情卡（余额、区间消耗、输入/输出/平均、按模型、逐轮明细）。
  - 根层级返回键改为 2 秒内双击退出，首次 Toast 提示；界面有抽屉/弹层时仍优先关闭。
  - 新增 `DevEnvironment.exportRecord` 与 `SettingsEnvScreen` 导出按钮；会话长按菜单新增导出 Markdown。
  - 新增 `BackupManager` + `SettingsBackupScreen`：备份 zip（DataStore + SharedPreferences）到 Mychangwu/备份；恢复覆盖后自动重启；支持导入外部 zip。
  - 关于页检测更新复用 webcat config；新增免责声明；存储页新增待办/用户记忆/日志清理。
  - `PhoneFileScanner` 全盘扫描 `/storage/emulated/0`，权限前置；索引压缩存储 + 知识库置顶摘要；`phone_files` 工具供 AI 搜索/统计；MediaStore 监听 4 秒防抖重扫、文件工具写入触发刷新、应用升级自动重扫。扫描按钮位于开发工作台底部。
  - 设置搜索索引覆盖更多功能入口，模糊子序列 + 多关键词；更多功能页去除「后台运行」。
  - 图标脚本简化为纯色亮蓝底 + 白色云朵（V 负形）+ 单道青色折浪。
- **代价**：备份含 API Key 与设置；恢复后自动重启；全盘扫描 12 万文件上限，跳过隐藏目录与 Android/data/obb；AI 工具只读索引；设置搜索模糊匹配可能返回略多结果；图标更极简（无渐变/星芒）。
- **证据**：`SettingsUsageScreen.kt`、`SettingsBackupScreen.kt`、`BackupManager.kt`、`PhoneFileScanner.kt`、`WorkbenchPanel.kt`、`MiaoViewModel.kt`、`SettingsAboutScreen.kt`、`SettingsCenterScreen.kt`、`scripts/gen_geometric_icon.py`、`docs/UI设计规范.md` 第三十九节

## D-026 顶栏会话名 + 常规/AI 与云端融合胶囊 + 清理设置快捷入口 + 文件扫描独立页（v0.1.71）

- **状态**：accepted（用户 2026-12-20 14:31 指令，附 ui-ux-pro-max）
- **决定**：
  - `AppTopBar` 左侧改为当前会话标题（16sp SemiBold 单行省略；streaming 时前置呼吸小圆点）；原 `ModeSwitch` 移除；右上角移除工作台按钮，改为单一玻璃胶囊：`常规 | AI` 分段 + 1×16dp 细线 + `● 云端/本地` 内联状态（点击配置、长按切换），共用 42dp 高/999 圆角/单层阴影。
  - 设置页删除 v0.1.70 新增的「更多功能快捷入口」条目（只保留设置自身功能与模糊搜索）；使用手册关键词补充扫描相关词。
  - 文件扫描入口由工作台底部改为使用手册卡片右侧的 84×78dp 紧凑卡片，进入 `FileScanScreen`：权限卡（缺权限仅去授权）、进度条（百分比/已发现数/当前项/三格统计）、8 类分类统计与压缩包列表。
  - `PhoneFileScanner.scan` 增加 `onProgress` 回调（按顶层目录推进）；`PhoneScanMeta` 增加 `categories`、`archives`；知识库摘要与 `phone_files stats` 同步分类。
- **代价**：顶栏不再直接显示已用小时数；工作台入口仅保留横滑（从右侧向左滑）；扫描进度按顶层目录分段（单个超大目录内进度推进较慢但显示已发现文件数）；移除设置中直达更多功能的搜索入口后，需进入更多功能页访问这些页面。
- **证据**：`MainActivity.kt`、`SettingsCenterScreen.kt`、`FileScanScreen.kt`、`PhoneFileScanner.kt`、`WorkbenchPanel.kt`、`docs/UI设计规范.md` 第四十节

## D-027 顶栏恢复上一版 + 扫描入口迁至工作台底部 + 递归扫描文件夹 + 使用手册聚光灯引导（v0.1.72）

- **状态**：accepted（用户 2026-12-20 15:10 指令，附 ui-ux-pro-max）
- **决定**：
  - 顶栏恢复 v0.1.70 样式：菜单 + 「常规 | AI」分段（保留 AI 已用小时数/3 秒收缩）+ 云端/本地胶囊，仍不显示工作台展开按钮；会话名称融合样式撤销。
  - 扫描入口从设置页使用手册右侧移到开发工作台底部快捷栏（使用手册 + 右侧扫描文件），设置页恢复普通手册卡片；全屏直显时隐藏该栏。
  - `PhoneFileScanner` 不再跳过隐藏目录/文件，顶层与递归子目录全部扫描（仍跳过 Android/data、Android/obb，深度上限 14）；meta 新增 `topDirs`，扫描页增加「文件夹分布」卡（含全部子文件夹）。
  - 新增 `SpotlightTour` 24 步功能介绍：手册顶部「功能引导」与首页卡片「开始引导」入口；每步自动切到对应功能页，Canvas EvenOdd 挖孔高亮 + 主色描边 + 卡片自动上/下定位 + 上一步/下一步/完成；右上角固定「跳过」及进度；遮罩消费所有触摸、根横滑手势禁用、返回键空拦截（操作封锁）；引导结束恢复进入前页面栈。
- **代价**：扫描包含隐藏文件（如 .thumbnails）可能更慢/更多条目（上限仍 12 万）；引导自动切换页面，无法在引导中操作原页面；高亮区域是按屏幕比例近似，不同分辨率/字体下位置可能略有偏差；未持久化「已看过引导」（可随时重播）。
- **证据**：`MainActivity.kt`、`WorkbenchPanel.kt`、`SettingsCenterScreen.kt`、`PhoneFileScanner.kt`、`FileScanScreen.kt`、`ui/manual/SpotlightTour.kt`、`ManualScreen.kt`、`docs/UI设计规范.md` 第四十一节

## D-028 项目绑定扩展为 local/sandbox 双来源 + 工具层统一当前工作目录（v0.1.96）

- **状态**：accepted（用户 2026-12-24 14:58 指令，当前专家：程枢）
- **决定**：
  - `Conversation` 新增 `projectDir`、`projectType`（local/sandbox）、`projectName`、`projectSlug?`；旧 `boundDir/boundDirName` 继续镜像持久化并用于旧数据回填，旧数据 `projectType` 为空时保持旧分类工作区逻辑，避免破坏历史会话。
  - 沙盒项目固定落 `Mychangwu/projects/<slug>/`，在 DataStore 同文件以 `sandbox_projects_json` 平级持久化 `SandboxProject`（name/slug/dir/createdAt/lastUsedAt?）；新建要求公共 `Mychangwu` 可写，失败报错不静默回退 fallback；slug 由名称 ASCII 安全化（非 ASCII 用稳定短哈希），仅 slug 冲突追加 `-2/-3`。
  - 工具层新增 `ProjectScope`（只认 projectType + projectDir）与 `ProjectWorkspace.resolve`：scoped 会话的相对路径/只给文件名路径直接落基准根（不按扩展名分类）；根外绝对路径、`..` 穿越、content URI 返回 `outside_workspace` 且不写入；未绑定会话保持旧逻辑。
  - 绑定面板 `ProjectBindOverlay` 由输入框内右上角按钮（首次对话后显示）与侧栏长按共用；沙盒列表按「有 lastUsedAt 最近使用置顶，其余 createdAt 倒序」；侧栏新建会话仅对 sandbox 继承字段，不创建目录。
- **代价**：`apk_build` 尚未改造为 scoped 项目根（仍走旧分类项目逻辑，后续补齐）；本地 SAF URI 仅支持可映射到本机外部存储的目录，云盘 provider 会明确提示工作目录不可用；`outside_workspace` 仅返回失败并提示等待用户确认，不自动继续写入。
- **证据**：`Models.kt`、`SandboxProjects.kt`、`MiaoStore.kt`、`ProjectWorkspace.kt`、`DevWorkspace.kt`、`DevSandbox.kt`、`ToolRegistry.kt`、`MiaoViewModel.kt`、`ProjectBindSheet.kt`、`ChatScreen.kt`、`MainActivity.kt`、单测 115/115

## D-029 语音改为长按说话松手结束 + 项目绑定按钮仅新会话显示 + apk_build 接入沙盒项目根（v0.1.97）

- **状态**：accepted（用户 2026-12-24 16:03 指令，附两张截图）
- **决定**：
  - 语音输入改为推按住说话：EditText 长按触发开始，`ACTION_UP/ACTION_CANCEL` 立即停止；`MiaoSpeech` 移除 1.5s 静音 / 12s 无语音自动结束，只由松手或 60s 安全上限结束；首次授权后不再自动开始录音。
  - 项目绑定按钮仅在全新/空会话（`state.messages.isEmpty()`）显示；已有对话页面隐藏，统一走侧栏长按会话修改。按钮移入输入框内独立一行（参与布局流），不再覆盖 EditText 占位/输入文字；无会话对象（id=0）时绑定后自动创建会话。
  - `apk_build` 接入当前工作目录：沙盒项目默认以项目根为源码目录、APK 输出回项目根，显式 `dir/path` 根外返回 outside_workspace；本地目录项目明确提示暂不支持（容器只挂载 Mychangwu）；收尾交付补扫与已有 APK 查找兼容沙盒项目根。
- **代价**：首次使用 Vosk 需要等待模型解压/加载，若松手过早会提示说话时间太短/模型未就绪需重试；长按 60s 上限仍会强制收尾；apk_build 本地目录项目仍不可直接构建；非当前会话绑定不再切换当前会话。
- **证据**：`ChatScreen.kt`、`MiaoSpeech.kt`、`MiaoViewModel.kt`、`DevSandbox.kt`、`ProjectScopedSandboxTest.kt`、单测 116/116

## D-030 模拟器测试发现的绑定面板返回键与侧栏层级问题修复（v0.1.98）

- **状态**：accepted（用户 2026-12-24 16:16 指令：模拟器测试功能操作 bug 并修复）
- **决定**：
  - 输入框项目按钮面板（`ChatScreen` 的 `projectSheetOpen`）与侧栏长按绑定面板（`MainActivity` 的 `bindConv`）各注册 `BackHandler`，打开时系统返回键只关闭面板；`projectSheetOpen` 关闭后不再落入主页「再按一次返回桌面」拦截。
  - 侧栏长按「更改项目绑定」时先 `drawerOpen = false` 再显示 `ProjectBindOverlay`，避免面板叠在未收起的抽屉上导致遮罩从 64dp 开始断层、层级混乱；关闭面板后停留在当前会话页面。
- **代价**：从侧栏绑定非当前会话后抽屉已关闭，需要重新打开侧栏查看该会话；其余交互路径不变。
- **证据**：模拟器 qyra34（API34）实测修复前后对比：chat 面板返回键由出现「再按一次返回桌面」提示变为直接收起；侧栏绑定面板由抽屉+面板叠层变为仅面板、返回键可关闭；主页双击返回仍可退出；`ChatScreen.kt`、`MainActivity.kt`、单测 116/116

## D-031 沙盒新建未授权提供「去授权」直达入口与返回刷新（v0.1.99）

- **状态**：accepted（用户 2026-12-24 19:45 指令）
- **决定**：
  - `ProjectBindSheet` 复用现有 `DevWorkspace.needsAllFilesAccess(context)` 判断授权态，不新建权限判定逻辑、不新增权限声明、不改 `DevWorkspace.requirePublicRoot`/目录创建/报错文案。
  - 仅当报错匹配 `requirePublicRoot` 的权限类文案（「所有文件访问权限」/「无法写入公共目录」）且当前未授权时显示「去授权」按钮；空名、重名、已授权均不显示。
  - 点击跳 `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`（`package:包名`），失败回退 `ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION`，仍失败在面板显示手动授权路径文案，不崩溃。
  - 复用 `ui/settings/OverlayWidgets.kt` 的 `OnAppResume`：返回时重算授权态、清除过期权限报错并提示「已获得所有文件访问权限，可以重新创建项目了」、隐藏按钮。
- **代价**：仅在 Android 11+（`Build.VERSION.SDK_INT >= R`）需要该权限；低于 R 设备不显示该入口；跳转失败只给文案不自动跳应用详情页。
- **证据**：模拟器 qyra34（API34）实测未授权报错+按钮、跳转 `com.android.settings/.spa.SpaActivity`、系统页开关授权返回后刷新并成功创建 `projects/authtest/`、空名/重名无按钮、禁用 Settings 包时显示降级文案且无崩溃；`ProjectBindSheet.kt`

## D-032 工具循环改任务完成驱动 + outside_workspace 确认后继续执行（v0.1.99）

- **状态**：accepted（用户 2026-12-24 19:45 指令，参考 aiqyll 与 dshgo）
- **决定**：
  - 参考 Aiqyll `StatefulAgentWorkflow`（无迭代上限，模型返回 toolCalls 即执行批次并回填结果继续调用 LLM，无工具调用/中止才结束；截断续写；上下文压缩）与 dsh-Go（Agent 循环仅并行工具调用上限、长任务持续到完成或显式取消），移除 `DEV_MAX_CALLS=12`、`AGENT_WALL_CLOCK_MS=600s`、`AUTO_CONTINUE_MAX=12` 及对应「已达到本次最多连续 12 次工具调用…」「600 秒墙钟上限」「已自动续跑 12 次…」提示。
  - 新增 `AgentLoopPolicy`：工具调用不设步数上限；自动续跑不设次数上限（仅连续复述相同说明 `repeatBlocked` 停止）；截断自动续写独立上限 12；外部 MCP/格式纠正协议轮次安全上限 120；上下文增长由 `ContextWindowPolicy` 控制。
  - 系统提示同步改为「任务未完成前不要停…不会因工具调用步数中断，只有用户可停止」。
  - `ProjectWorkspace.resolve(..., allowOutside)` + `DevSandbox/ToolRegistry.execute(..., allowOutside)`：scoped 工具返回 `outside_workspace` 时由 `executeDevCall` 调用 `awaitApproval(tool="outside_workspace", force=true)` 弹「访问项目根外路径」确认卡片；允许后仅本次调用 `allowOutside=true` 重跑，拒绝保留失败并提示改用项目内路径；`content://` 即使批准仍不可映射；NONE 询问模式按用户设置自动放行。
- **代价**：单轮长任务可能持续较久并消耗更多 Token，由用户停止、复述停止、截断/协议上限与上下文窗口策略约束；真实模型多步循环与确认卡片点击重跑需真实云端 Key 真机复核（模拟器未配置 Key）。
- **证据**：`AgentLoopPolicy.kt`、`MiaoViewModel.kt`、`ProjectWorkspace.kt`、`DevSandbox.kt`、`ToolRegistry.kt`、`ToolPolicy.kt`；单测 `AgentLoopPolicyTest`(6)、`ProjectWorkspaceTest` +1、`ProjectScopedSandboxTest` +1，总 124/124

## D-033 新对话默认不继承任何目录绑定（v0.2.00，取代 D-028 的继承约定）

- **状态**：accepted（用户 2026-12-24 21:42 指令）
- **决定**：`SandboxProjects.newConversation(id, now)` 返回空白会话，删除 `newConversationInheriting` 与 `isSandboxBound`；`MiaoViewModel.newConversation()` 不再复制上个会话的 `projectType/projectDir/projectName/projectSlug` 及镜像 `boundDir/boundDirName`，统一提示「已开始新对话」。
- **代价**：在沙盒项目下连续开新会话需每次手动快选绑定（如需批量继续同项目，可在会话内一键快选）。
- **证据**：`SandboxProjectsTest.newConversation_startsWithoutAnyBinding`；模拟器 API34 实测旧会话绑定 Demo App 保留、新会话字段全空且项目按钮显示「项目」。

## D-034 多会话后台执行不中断 + 悬浮球气泡/余额/桌宠视觉优化（v0.2.00）

- **状态**：accepted（用户 2026-12-24 21:42 指令，参考 dsh-Go 与 Aiqyll）
- **决定**：
  - 会话执行归属 `streamingConversationId`；`newConversation`/`switchConversation`/`startTavernChat` 不再 `stopGeneration`；删除/清空仅影响正在执行的会话时停止。参考 dsh-Go 主机持有回合与 Aiqyll 每会话独立 workflow：视图切换不取消任务。
  - 其他会话执行中在别的会话发送不插话/不打断原任务：`sendMessage(targetConvId)` 将消息排入目标会话队列（`PendingSend/QueuedSend.convId`），当前任务完成后自动续发且不强制切换当前查看会话；UI 按当前会话显示执行态、发送键、待发送条（跨会话显示「等待发送」）。
  - 视觉按 dsh-Go polish-guide「克制、留白、层级清楚、不常驻循环动画」与 Aiqyll OverlayBubble 结构：悬浮球气泡加状态点/链接卡/自绘圆角进度条/微渐变表面；余额胶囊加状态圆点、等宽数字、语义色并修复副行恒红；桌宠加地面投影、Crossfade 动作过渡、待机呼吸、跳跃不再被 y=0 钳制、台词气泡圆角阴影。
- **代价**：长任务在后台运行时切换会话仍占用单任务全局资源（同一时刻仅一个会话执行，跨会话发送需排队等待）；悬浮球气泡未做悬浮窗实机截图；真机待复核。
- **证据**：模拟器 qyra34 API34 + 本地 OpenAI 兼容流式模拟服务实测（A 执行中新建 B 不中断且 B 无绑定；A 执行中 C 发送显示「等待发送」并在 A 完成后自动收到完整回复）；`WhaleBalance.kt`/`OverlayBubble.kt` 截图与编译；单测 124/124
