# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

## 1. 当前

- **阶段**：v0.1.0 MVP 已完成（从零重写）
- **正在做**：待实机验收与指定 GitHub 远端
- **做到哪了**：全新单模块 Compose 工程（包名 `com.muyun.miao`）；首页/笔记/待办/对话/设置页面 + 四套主题 + dsh/Aiqyll 风格转场与输入条；三协议云端流式对话与模型拉取；DataStore 持久化；本地引擎仅留接口
- **卡在哪**：未实机；未指定远端仓库

## 2. 下一步（按优先级）

1. 实机验收 v0.1.0：主题切换、页面转场、笔记/待办持久化、保存云端 API 后流式对话
2. 确定 GitHub 远端并推送本地 `main`（提交 `1e68ae4`）
3. 后续批次：图片/文件附件与多模态、语音入口、本地 MNN 引擎、RAG/文件索引

## 3. 最近一轮做了什么

### 2026-12-15 16:40
- 按用户四项拍板在 `F:\AIzyqu\沐云杪AI` 全新创建 Kotlin + Compose 单模块工程，不引用原沐云杪AI 任何代码；仅沿用其界面设计语言与功能定位。
- 动效/转场参考 dsh-Go 公开数值曲线（未复制 AGPL 代码）；多供应商协议参考 Aiqyll（GPL-3.0，文件头标注）。
- 实现页面：首页、笔记列表/编辑、待办、对话、设置；DataStore JSON 持久化；三协议云端流式 SSE + 模型拉取；思考过程折叠/停止生成/记忆开关；四套主题。
- 验证：compileDebugKotlin 25s、assembleDebug 48s 通过；APK 归档 `e开发产物/测试版/a沐云杪AI-v0.1.0-20261215测试版.apk`（sha256 `cf7e873b…0e53d`，13,054,203 字节）。**未实机**。
- 本地 git init + 提交 `1e68ae4`；远端未设置，未推送。

## 4. 验证状态

| 项 | 状态 | 最后验证 |
|---|---|---|
| 安装 | 未做 | — |
| 构建 | ✅ 通过（compile 25s / assemble 48s） | 2026-12-15 16:33 |
| 测试 | 未授权 N/A | — |
| 本地运行 | 未做（无设备授权） | — |

## 5. 待用户拍板

- GitHub 远端用哪个仓库？
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。
