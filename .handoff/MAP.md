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
| 改首页 | `ui/HomeScreen.kt` | 卡片复用 `ui/UiBits.kt` |
| 改笔记列表/搜索/筛选 | `ui/NotesScreen.kt` | 带 `onBack` 返回键 |
| 改笔记编辑 | `ui/EditorScreen.kt` | 返回时自动保存 |
| 改待办 | `ui/TodosScreen.kt` | 进度环 `TodoProgressRing` |
| 改聊天页/输入条 | `ui/ChatScreen.kt` | 几何/动效口径见 `docs/UI设计规范.md` |
| 改设置/主题/API 表单 | `ui/SettingsScreen.kt` | 保存调 `vm.saveConfig`；`onBack` 返回 |
| 改顶部导航（常规/AI/＋/云端）/侧边抽屉/转场/Toast | `MainActivity.kt` | `AppTopBar`、`ModeSwitch`、`DrawerPanel`、`ConversationItem`、`SoftChip`、`MenuRow`、`sessionGroupKey`；`MiaoSwitch` 在 `core/ui/Components.kt` |
| 改启动恢复上次页面 | `MainActivity.kt` `routeKey/buildInitialStack/LaunchedEffect(current)`、`MiaoViewModel.rememberMode/rememberScreen` | 键 `last_mode`/`last_screen` |
| 改会话历史模型/持久化 | `core/model/Models.kt` `Conversation`、`core/data/MiaoStore.kt`、`MiaoViewModel` 会话方法 | 旧 `chat_json` 自动迁移 |
| 改 AI 欢迎页与建议卡 | `ChatScreen.kt` `WelcomePane` | 文案在 `suggestions` |
| 改状态/持久化逻辑 | `MiaoViewModel.kt`、`core/data/MiaoStore.kt` | 字段修改要同步 encode/decode |
| 改主题配色 | `core/ui/Theme.kt` | 新增主题加入 `MiaoPalettes.all` |
| 改动效时长/曲线 | `core/ui/Motion.kt` | 四档 90/160/240/280ms |
| 改云端协议 | `core/ai/CloudProtocols.kt`、`CloudChatService.kt` | 三家请求/SSE/模型清单 |
| 改通用组件 | `core/ui/Components.kt` | 玻璃顺序：shadow→clip→background→border |
| 增删图标 | `core/ui/MiaoIcons.kt` | 仅使用 core 已有图标或自绘（已有 Spark/Mic/Stop/ArrowUp/CircleOutline/Layers/Grid） |
| 改版本号 | `app/build.gradle.kts` | versionCode 每次构建 +1 |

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
