# 变更日志

格式参照 Keep a Changelog，版本号语义化。

## [1.1.0] — 2026-12-12

更名：`project-continuity` → **`muyun-handoff`（沐云开发交接）**。功能不变，改动集中在标识与兼容。

### 变更

- **skill 标识**：`name: muyun-handoff`、`display_name: 沐云开发交接`、`display_name_en: Muyun Dev Handoff`。`name` 仍保持 kebab-case 英文——skill 规范要求它匹配 `^[a-z0-9-]+$`，中文只能出现在 `display_name`，写进 `name` 会导致部分平台加载失败。
- **安装路径**：`~/.codebuddy/skills/muyun-handoff/`，压缩包 `muyun-handoff.zip`。
- **Cursor 桥接文件名**：`.cursor/rules/muyun-handoff.mdc`。

### 兼容（老项目不用动）

- `.cursor/rules/project-continuity.mdc` 仍在 `pc_status.py` 的白名单里。老项目已生成的旧桥接文件继续被识别为元数据，不会突然冒出一条「1 个文件未提交」的假告警。A1 用例同时覆盖新旧两个文件名。
- 项目登记表新路径 `~/.muyun-handoff/registry.json`；首次读取时若新位置为空而旧位置 `~/.project-continuity/registry.json` 存在，自动迁移并打印提示。改名不会丢掉已登记的项目。
- 记忆层目录仍是 `.handoff/`，未改名——它属于项目资产，改它等于让所有已接管的项目同时断片。

### 升级

直接覆盖安装目录即可，项目侧零改动。已初始化的项目可选择性重跑 `pc_init.py --bridge all` 以生成新名字的 Cursor 规则文件（旧的不会自动删除，也不影响使用）。

## [1.0.5] — 2026-12-12

把上一版遗留的「静默失效」类问题一次清完，并补上长周期验证能力。

### 修复

- **`git status` 执行失败被当成「工作区干净」**：`run()` 把非零返回统一成空串，于是 git 不可用 / 仓库损坏 / 超时三者都表现为「没有任何未提交改动」——体检报「干净」，实际什么都没查到。改用 `run_rc()` 取退出码，`.git` 存在但命令失败时报 `MED git status 执行失败`。这类静默比误报危险得多。
- **中文与空格路径被 `core.quotepath` 转义**：`git status` 和 `git diff` 默认把非 ASCII 路径输出成 `"\344\270\255"`。计数方向是安全的（只会少豁免、不会多豁免），但漂移提示里列出的文件名会变成乱码，等于告诉用户「`src/\344\270\255.js` 有改动」。两条命令都加 `-c core.quotepath=false`，`pc_scan.py` 同步。
- **记忆层记录 dirty=true 而工作区实际干净**：原来这种情况一个字都不说，导致 STATE.json 的 `dirty` 长期失真，下次真出现改动时无法分辨新旧。补一条 LOW 提示，要求把 `dirty` 改回 false。

### 新增

- **A13** 中文 + 空格路径：计数必须为 1，且漂移提示里的文件名必须是 `中文 模块.js` 而不是八进制转义。
- **A14** `PATH` 清空模拟 git 不可用：必须报 `git status 执行失败`，不许静默。
- **`--soak N`**：连续 N 轮「改代码 → commit → 写 STATE → 再 commit」，逐轮统计 MED/HIGH。这是「收尾协议能不能长期用」的可验证证据——不是单轮不报就算数，要看第 10 轮是否和第 1 轮一样干净。
- **A15**（仅 `--soak` 时）：最后一轮 MED 不得多于第一轮，且全程无 HIGH。
- 自检 21 → 24 条（`--soak 10` 时 26 条）。

### 验证

`--soak 10` 实测：10 轮收尾，每轮 MED 0 / HIGH 0，锚点始终 `🟢 已提交代码未变，锚点滞后`。这回答了上一轮报告提的验收标准（「每轮收尾 MED 稳定在 0–1 条」）。

反向验证新增两组：去掉 `core.quotepath=false` → A13 红；关掉退出码判断 → A14 红。

## [1.0.4] — 2026-12-12

复检报告（96/100）三条，全部处理。第一条是我上一版重构时**误删的回归**，不是遗漏——必须记下来。

### 修复

- **P1 放回「记忆层无基线提交」分支**：v1.0.3 重写锚点判定时把 `elif head and not rec_commit:` 整块切掉了。后果是静默失效：`git init` 后尚未提交就跑 init，`STATE.json.git.commit` 落空成 `""`；由于 `STATE.json` 在 `PROTECTED` 里，重跑 init 也不补写，该项目从此永久失去漂移检测，且用户看不到任何异常。已放回，并补上「填入当前 HEAD（`sha`）」的具体引导——只报问题不给出可执行动作，等于半个提示。
- **历史改写改用祖先关系判定**：`rev-list --count 记录..HEAD` 在 squash / orphan 之后依然返回数字，会把「历史被改写」误报成「只提交了 1 次」。改用 `git merge-base --is-ancestor`；因 `run()` 把非零返回当空串、判断不了，新增 `run_rc()` 返回 `(returncode, stdout)`。
- **文案消歧**：「代码未变，锚点滞后」改为「已提交代码未变，锚点滞后」，并追加「工作区改动另计」。原来与「有未提交改动」并排时，一个说有改动一个说没变，读起来像脚本自相矛盾。

### 新增

- **A0b 静态哨兵**：字符串级检查 11 个关键检查项名称仍在 `pc_status.py` 的 `add(` 里（`无基线提交`、`有未提交改动`、`提交不一致`、`分支已切换`、`历史被改写` …）。这轮和上轮的 `-uall` 是同一模式的第二次发作——**断言只写「这次改了什么」，没写「原来有的还在不在」**。逐条造场景太贵，字符串检查能挡住整类「重构顺手删」。
- **A11**：锚点为空必须报「无基线提交」，且必须给出可填的 HEAD。
- **A12**：squash / orphan 重建历史必须单独归类为「历史被改写」，不能混进「提交不一致」。
- 自检 17 → 21 条。

### 验证

| 回退的修复 | 失败断言 |
|---|---|
| 删掉「无基线提交」分支 | A0b、A11 两条 |
| 祖先判定改回 `rev-list --count` | A12 |

真实场景复验：`git init` → init → 首次 commit → status 输出 `🟠 记忆层无基线提交 / → 填入当前 HEAD（63d5de8）`；orphan 重建历史后输出 `🟠 历史被改写`；锚点滞后 + 工作区有未提交改动并排时，两条各自表述清楚、不再冲突。

## [1.0.3] — 2026-12-12

复检报告（94/100）的三条，全部处理；其中锚点自指是设计级缺陷。

### 修复

- **锚点自指（设计缺陷）**：漂移判定从「HEAD 是否等于记录 commit」改为「期间是否有非记忆层文件变动」。原逻辑下，写完 `STATE.json` 再提交必然让 HEAD 前移一格，于是每轮收尾都留一条无法消除的 MED；用户对 MED 脱敏后，真正的漂移会被忽略。现在纯记忆层提交判为 `OK 代码未变，锚点滞后`，连续多轮收尾也不累积。有真实业务提交时仍报 MED，并列出具体业务文件与前 5 个样例。
- **收尾口径**：SKILL.md 收尾协议与 `pc_init` 提示改为「`git.commit` 填提交前的 HEAD」；v1.0.1 那句「提交后再把新 HEAD 写回」是自指死循环——写回本身又产生新 HEAD，改不掉。
- **锚点失效单独归类**：记录 commit 不在当前历史里（rebase / squash / 强推）报 MED 并给出确认路径；锚点与 HEAD 不一致但无文件差异报 LOW，不再混在「提交不一致」里。

### 新增

- **A10**：init 后尚未提交（`.cursor/` 还是未跟踪目录）不得误报未提交 —— 锁住 `-uall`。这条修复此前完全裸奔：夹具在 init 后立刻 commit，桥接文件变成已跟踪，折叠场景永远测不到。
- **A3b**：连续两轮「只改记忆层并提交」仍不得报漂移 —— 锁住锚点修复。只测单次收尾是测不出累积的。
- 自检从 14 条增到 17 条。

### 改进

- `check()` 的 `detail` 改为只在失败时打印（失败原因），成功证据走新增的 `evidence` 参数（`-v` 时打印）。原写法在 `-v` 下把「--force 冲掉了决策记录」这类失败文案打给通过项，看日志的人会误判。

### 验证

反向验证 4 组，每处修复单独回退，确认只有对应断言失败、其余全过：

| 回退 | 失败断言 |
|---|---|
| `rstrip()` → `strip()` | A6 两条 |
| 白名单加回 `.github/` `.cursor/` | A1、A5 |
| 去掉 `-uall` | A10 |
| 漂移改回按提交数判定 | A3、A3b |

另在 express 真实仓库验证：连续 3 轮只改 STATE 并提交，体检稳定输出 `🟢 代码未变，锚点滞后`；插入一次业务提交后立刻恢复 `🟠 提交不一致` 并列出文件。

## [1.0.2] — 2026-12-12

复检报告（92/100）提出的两个解析缺陷修复，并补上报告点名的自检脚本。

### 修复

- **N1 `strip()` 吃掉 porcelain 首行状态列**：`run()` 由 `p.stdout.strip()` 改为 `rstrip()`。`git status --porcelain` 首行形如 ` M file`，前导空格属于 XY 状态列，strip 后 `[3:]` 会切错，导致首行永远被算作代码改动、白名单对首行永久失效。`pc_scan.py` 同步修正。
- **N2 `.github/` `.cursor/` 整目录豁免**：`BRIDGE_DIRS` 收缩为仅 `.handoff/`，其余改为精确文件（`.github/copilot-instructions.md`、`.cursor/rules/project-continuity.mdc`）。原写法会把 CI workflow 的真实改动判为元数据，体检报「工作区干净」——比误报更危险。
- **未跟踪目录折叠**：`git status` 加 `-uall`，否则 `.cursor/` 折叠成一行 `?? .cursor/`，精确白名单匹配不到又退回误报。
- **rename 行**：`is_meta_path` 对 `old -> new` 取新路径，避免整行误判。

### 新增

- **`scripts/pc_selftest.py`**：14 条断言的冒烟自检，造临时 git 仓库跑 init → status → 断言，覆盖：init 后不误报未提交、占位符不判 HIGH、改 CI 必须计入、只改桥接不计脏、`--force` 不覆盖决策、路径不存在 exit 2。已做反向验证：把两处缺陷回退后自检确实失败（A1/A5/A6），证明断言有效而非摆设。
- SKILL.md 新增「改脚本之后必跑自检」：退出码非 0 不许打包。

## [1.0.1] — 2026-12-12

评审报告（84/100）逐条修复，重点在「文档与实现同步」。

### 修复

- **P0 脚本调用路径**：SKILL.md 与三篇 reference 里的 `python3 scripts/xxx.py` 全部改为 `python3 "<skill-dir>/scripts/xxx.py" "<项目根>"`，并在 SKILL.md 顶部新增「路径约定」节，给出 bash / PowerShell 两种变量写法。原写法假设 cwd = skill 目录，与「命令在项目根执行」矛盾，照抄必失败。
- **P1 桥接文件误报**：`pc_status.py` 增加 `is_meta_path()` 白名单（`.handoff/`、`.cursor/`、7 个桥接文件）。init 后不再报「有未提交改动」；只有元数据变更时输出一条 OK 说明。
- **P1 占位符定级**：`❓` 数量不再判 HIGH（原 >30 即 HIGH 且 `--strict` 退出 1），封顶 MED —— 「模板还没填」是待办，不是工程风险。
- **P1 孤儿 reference**：`references/scenarios.md` 接入 SKILL.md 路由表（症状不明确 / 断在半路 / 屎山 / 只读问答）。
- **P2 git 命令**：`git pull --rebase --allow-unrelated-histories` 组合非法，改为 `git fetch` + `git merge --allow-unrelated-histories`。
- **P2 .gitignore 模板**：Rust 产物目录由 `.target/` 修正为 `target/`。
- **P2 桥接清单**：SKILL.md A4 由 6 个更正为 7 个（补 `GEMINI.md`）。
- **P2 registry scan**：补上清单输出，消除悬空冒号。
- **P3 工具耦合**：新增「工具降级」说明 —— 无 `AskUserQuestion` 时用编号列表提问，无 `present_files` 时输出路径，不因工具缺失而跳过提问。

### 新增

- `VERSION`、`CHANGELOG.md`、`LICENSE`（MIT）。

## [1.0.0] — 2026-12-12

首个版本：`.handoff/` 九件套记忆层、7 个跨平台桥接文件、接手/继续/发布/融合/盘点五条路径、四个零依赖脚本、9 篇 reference。
