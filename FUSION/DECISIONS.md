# 融合理念与决策（2026-12-15）

## 用户拍板（本次会话）

| 问题 | 选择 |
|---|---|
| 全新工程目录 | `F:\AIzyqu\沐云杪AI` |
| 技术栈 | Kotlin + Compose（全新单模块 Android 工程） |
| 首期范围 | 核心闭环 MVP（骨架 + 首页/笔记/待办/对话/设置 + 主题 + 动效） |
| Aiqyll 代码 | 移植能力模块（GPL-3.0，文件头标注来源） |
| 本地大模型 | 先云端 + 预留接口 |

## 决策记录

- **D-001 新工程不引用旧源码**：旧工程 `F:\AIzyqu\沐云杪重构版` 只读设计文档，不复制任何 `.kt`。原因：用户明确要求完全重新开发、不复用原沐云杪AI 代码。
- **D-002 dsh-Go 只借数值/曲线**：AGPL-3.0 不直接搬码；在其公开动效参数基础上独立编写 Compose 动效。
- **D-003 Aiqyll 仅移植协议层**：先满足「AI 能对话」的核心闭环，工具总线 / 检查点 / 记忆体系 / MCP 留待后续批次。
- **D-004 不引入 Hilt / Room**：MVP 用单 ViewModel + StateFlow + DataStore JSON，减少构建复杂度与注解处理器；后续需要再评估。
- **D-005 自绘缺失图标**：离线环境无法解析 material-icons-extended，改用 material-icons-core + `MiaoIcons.kt` 5 个自绘矢量图标，APK 更小。

## v0.1.57 GitHub 高星项目检索与融合决策（2026-12-19）

用户要求：从 GitHub 寻找收藏（star）高的可用项目融合开发，不介意安装包大小。

| 仓库 | Star（检索时） | 许可 | 评估 | 决策 |
|---|---|---|---|---|
| wangzan101/Mika | 11,748 | Apache-2.0 | Android 端 AI Agent，无障碍界面树+截图 OCR+滚动/等待/查找设计成熟，与设备自动化高度契合 | **本轮融合**：参考设计重写 `device_ui` observe/find/wait(text)/scroll 策略并自写实现 |
| mozilla/rhino | —（Maven 依赖） | MPL-2.0 | 成熟 JVM JS 引擎，可在 APK 内离线执行 JS，体积可接受 | **本轮融合**：`js_run` 工具 + `JsRuntime.kt`，作为 lite 简易开发环境脚本引擎 |
| termux/termux-app | 67,389 | GPL-3.0-or-later | 终端模拟器 + 包管理；本项目已有 PRoot+Alpine 容器，直接合入终端 View 需引入 GPL 源码且工程量大 | 仅参考离线 bootstrap 思路，不复制源码；后续可评估终端增强 |
| skylot/jadx | 52,389 | Apache-2.0 | Java/DEX 反编译器；当前作为 reverse 环境下载工具使用 | 保留为按需工具，不内置（离线环境先解决零下载可用） |
| Cateners/tiny_container | 4,510 | — | Termux 上的 Debian 桌面容器方案，体积/资源重 | 暂不适合手机内轻量场景，跳过 |
| Xed-Editor / Rosemoe/sora-editor / Acode | 2,509 / 1,479 / 8,251 | 各异 | 代码编辑器；当前沙盒以预览/交付为主 | 暂列候选，后续评估代码编辑页融合 |
| firedroid / LibChecker 等 APK 分析工具 | — | — | 已有自研原生 `ApkInspector`（包信息/DEX/AXML/签名） | 保持自研，后续按需对照补充分析维度 |
