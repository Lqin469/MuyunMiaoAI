# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

## 1. 当前

- **阶段**：v0.1.1 顶部双按钮导航 + 侧边抽屉改版完成
- **正在做**：待实机验收 v0.1.1
- **做到哪了**：底部 Tab 移除；顶部栏 = 菜单键 + [常规|AI] 分段（默认 AI）+ ＋ + 云端状态胶囊；左侧滑出抽屉（云端状态、开始新对话、常规/AI/笔记/待办、主题圆点、记忆开关、设置、清空对话）；AI 欢迎页与常规问候改居中渐变 + 竖排建议卡
- **卡在哪**：未实机；云端协议无真实测试 Key

## 2. 下一步（按优先级）

1. 实机验收 v0.1.1：默认进 AI、[常规|AI] 切换、汉堡键开抽屉、抽屉各入口与返回、主题/记忆开关、欢迎页建议卡
2. 按实机反馈修细节（左缘滑动手势、对话草稿跨页保留）；云端三家协议真实 Key 联调
3. 后续批次：图片/文件附件与多模态、语音入口、本地 MNN 引擎、RAG/文件索引

## 3. 最近一轮做了什么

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

- 抽屉左缘滑动手势、对话草稿跨页保留是否要做？
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。
