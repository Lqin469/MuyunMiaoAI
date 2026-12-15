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
