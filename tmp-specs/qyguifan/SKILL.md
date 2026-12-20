---
name: qyguifan
version: "1.0.2"
display_name: Qyguifan规范
display_name_en: Qyguifan-Spec
description: "Qyguifan dev and doc workflow spec: anti-hallucination, pre-delivery self-check, test authorization, execute and review modes, project library, source docs, tool index, versioning and backup, UI consistency, long-term memory, closing checklist. Use when starting, resuming or taking over a project, developing, fixing bugs, writing docs, adjusting UI, bumping versions, packaging, backing up or closing out, or when the user says to follow Qyguifan."
description_zh: "Qyguifan 开发文档产出规范：防幻觉、交付前自检、测试授权三条硬规则，执行与评审双模式，项目库与源码文档、工具索引、版本归档备份、UI 统一、长期记忆、收尾清单。开工、继续、接手、恢复、交接、开发、改代码、修 bug、收尾、升版本、打包、备份、写文档、UI 调整、重做界面、统一视觉时自动遵守；用户说按 Qyguifan 来时触发。"
description_en: "Qyguifan spec for development and documentation: three hard rules, execute and review modes, project library, source docs, tool index, versioning and backup, UI consistency, long-term memory, closing checklist. Use when starting, resuming or taking over a project, writing code or docs, adjusting UI, bumping versions, packaging or closing out."
agent_created: true
user-invocable: true
argument-hint: "说「按 Qyguifan 来」，或直接下达开工/开发/收尾/归档指令"
---

# Qyguifan 开发产出规范

开发、文档、产出规范。加载本规范即视为接受规则，但不自动进入执行模式；有业务指令才执行。细则原文在 references，到达环节再读，规则不变。

## 模式
- 执行模式（默认）：按规范写入、归档、备份、更新文档。
- 评审模式：用户说「评审 / 只讨论 / 先别动」时，只分析、只给建议，不建目录、不写文件、不归档、不备份；用户确认后再切执行模式。

## 三条硬规则（不可豁免）
1. 防幻觉：API、命令、路径、权限必须真实，不编造；不确定标【待确认】，无资料标【暂无资料】，冲突标「⚠ 冲突（以……为准）」。
2. 交付前自检：命名、依赖、语法、逻辑、崩溃点。
3. 测试授权：用户不说「测试」就不做功能测试——不安装、不启动、不模拟点击、不截图、不实机跑。编译可做，构建产物不算测试；静态检查随时可做。

## 行为边界（用户可豁免）
- 破坏性操作先说明再执行。
- 只做基础优化，不改核心逻辑。
- 输出无废话，代码完整可复制。

## 开工顺序
0. `项目路径.md` 不存在（首次接手、换机器、新项目）：先问用户要源码真实路径，按项目库细则建档，再进第 1 步；不猜路径、不跳过。
1. 读 `Qyguifan/<项目名>/项目路径.md` 拿源码真实路径。
2. 读源码根 `AGENTS.md` 拿长期事实。
3. 需要工具或环境：读 `Qyguifan/工具/<工具名>.md`，按记录位置直接用，不二次下载、不搬动。
4. 涉及写文档、归档、备份、UI、收尾时，按下方环节路由读对应细则再执行。

产出库根目录：手机 `/storage/emulated/0/Qyguifan/`；电脑 `D:\Qyguifan\`；其他平台首次确认后写入 `项目路径.md`，后续不再问；不存在时创建，写不进如实说明，不换目录。

## 环节路由（到达即读，不凭记忆跳过）
- 建目录、项目库文档（项目路径、使用教程、更新内容、测试日志）：读 references/project-lib.md。
- 源码文档、测试调试（开发日志、功能日志、开发过程恢复、截图）：读 references/source-docs.md。
- 工具索引：读 references/tools.md。
- 版本、归档、备份：读 references/release.md。
- UI 调整、重做界面、统一视觉：读 references/ui.md。
- 长期记忆、AGENTS.md：读 references/memory.md。
- 收尾：读 references/closing.md，逐项过清单。

读不到先排查、如实说明，不硬续。技能不可用时按全局兜底红线执行，细则从简。

## 收尾
按 references/closing.md 逐项核对：项目库四件、源码三件、测试调试、产物归位、工具索引、备份滚动、版本四处同步。