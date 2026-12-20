# 沐云开发交接 Muyun Dev Handoff

让**任何 AI、任何 IDE、任何人**都能零上下文接手一个项目并继续开发；把多个开源项目融合成一个新产品；把项目发布到 GitHub。

## 它解决什么问题

换一个 AI 或换一个 IDE，就要把项目重新解释一遍——因为上下文活在上一个工具的聊天记录里，带不走。

这个 skill 把上下文搬进仓库：`.handoff/` 目录 + 跨平台入口文件。新 AI 打开项目读 4 个文件，就能接着上一个 AI 的进度干，连约定和踩过的坑都在。

## 四个入口

| 你说 | 它做什么 |
|---|---|
| `接手 D:\myproject` | 扫描 → 定点读 → 建 `.handoff/` → 验证环境 → 出接手简报 |
| `继续开发` | 读记忆层 → 查漂移 → 状态复述对齐 → 开工 → 收尾落账 |
| `融合这几个仓库` | 源登记 → 功能矩阵 → **逐个功能问你要谁的** → 适配接入 → 视觉/动效比对 |
| `上传到 GitHub` | 密钥扫描 → .gitignore → LICENSE → 建仓 → push → 分支保护/Release |

## 安装

把整个 `muyun-handoff/` 目录放到 skill 目录下：

- CodeBuddy / Claude Code：`~/.codebuddy/skills/muyun-handoff/`
- 其他支持 Skill 的平台：放到该平台的 skills 目录，保持目录名与 `name` 一致

或打包成 zip（保持顶层目录为 `muyun-handoff/`）在平台的 Skill 管理页上传。

不需要任何第三方依赖，`python3` 即可运行（脚本均为标准库）。

## 脚本

脚本位于 `<skill-dir>/scripts/`，在**项目根**下执行，例如：

```bash
python3 "<skill-dir>/scripts/pc_scan.py" "<项目根>"
```

| 脚本 | 用途 |
|---|---|
| `pc_scan.py <目录>` | 项目指纹：语言、栈、命令、入口、monorepo 子包、git 状态 |
| `pc_init.py <目录> --bridge all` | 生成 `.handoff/` 九件套 + 各平台入口文件（幂等，不覆盖已有知识） |
| `pc_status.py <目录> [--report]` | 漂移检测：记忆层说的和代码实际的是否一致 |
| `pc_registry.py add/list/use` | 本机项目登记表，多项目时让用户点选而不是猜路径 |
| `pc_selftest.py` | 冒烟自检（24 条断言 + `--soak` 长循环），改完脚本先跑它再发版 |

## 目录

```
muyun-handoff/
├── SKILL.md                        执行规程（AI 读这个）
├── VERSION / CHANGELOG.md / LICENSE
├── references/
│   ├── handoff-spec.md             交接文件规范 + 写作质量判据
│   ├── onboarding-protocol.md      接手协议：阅读预算、环境修复、变更门禁
│   ├── session-protocol.md         会话开闭、交接卡、并发协作
│   ├── fusion-protocol.md          融合五阶段 + 逐项提问协议
│   ├── fusion-conflicts.md         冲突处置 + 动效/视觉复刻方法
│   ├── license-matrix.md           许可证兼容矩阵与 NOTICE 产物
│   ├── git-publish.md              GitHub 发布全流程与救火
│   ├── output-templates.md         T1–T5 输出模板
│   └── scenarios.md                14 个典型场景的处置
└── scripts/                        五个零依赖脚本（含自检）
```

## 设计原则

1. **记忆在仓库，不在对话** —— 聊天记录带不走，git 仓库能带走
2. **先读后动，改后落账** —— 不落账等于下一个 AI 从零开始
3. **断言必带证据** —— 每条事实标 ✅/❓/⚠️，禁止"看起来是 React 项目"这类废话
4. **决策必须留痕** —— 融合时每个功能的选择、来源 commit、许可证、代价都要可追溯
