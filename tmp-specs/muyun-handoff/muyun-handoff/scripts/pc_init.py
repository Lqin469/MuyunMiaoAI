#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
pc_init.py — 初始化项目记忆层（.handoff/）与跨平台桥接文件

用法：
    python3 pc_init.py <项目目录> [--name 项目名] [--force] [--bridge none|agents|all]

设计原则：
  - 幂等：已存在的文件不覆盖（除非 --force），避免冲掉人工/AI 已积累的知识
  - 只填能确定的内容，其余一律写 ❓，绝不编造
"""

import argparse
import json
import os
import sys
from datetime import datetime
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pc_scan  # noqa: E402

# Windows 控制台默认 GBK，中文输出会直接抛 UnicodeEncodeError
for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8")
    except Exception:
        pass

HANDOFF = ".handoff"

# --force 也不该冲掉的知识资产：决策、功能台账、状态。
# 重扫模板时这几个文件只能靠 --force-all 显式覆盖。
PROTECTED = {"STATE.json", "STATE.md", "DECISIONS.md", "FEATURES.md"}

BRIDGE_BODY = """## 项目记忆（必读）

本项目使用 `muyun-handoff` 交接协议，所有项目上下文在 `.handoff/` 目录。

动手前按顺序读：
1. `.handoff/AGENT.md` —— 30 秒入口
2. `.handoff/STATE.md` —— 上次干到哪、下一步
3. `.handoff/CONVENTIONS.md` —— 尤其「禁止事项」
4. `.handoff/MAP.md` —— 按「任务→文件」表定位，不要全局漫游

改完代码后**必须**更新 `.handoff/STATE.json`、`STATE.md`、`FEATURES.md`，否则下一个人会断片。
"""


def w(path: Path, content: str, force: bool) -> bool:
    if path.exists() and not force:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    return True


def now_iso() -> str:
    return datetime.now().astimezone().isoformat(timespec="seconds")


def t_agent(name: str, d: dict) -> str:
    cmds = d["commands"]
    install = cmds.get("install", "❓ 待确认安装命令")
    dev = cmds.get("dev", "❓ 待确认启动命令")
    return f"""# 给 AI 的入口（先读这里，30 秒）

> 本项目由 `muyun-handoff` 维护。**改完代码必须回来更新 STATE.md 与 FEATURES.md**，
> 否则下一个人（或 AI）会断片，一切从零开始。

## 1. 这是什么

❓ 一句话说明（填完删掉本行）：{name} 是给谁用的什么软件，解决什么问题。

## 2. 现在在哪

读 [STATE.md](STATE.md) 第 1 节「当前」。里面写了：正在做什么、下一步 3 条、卡在哪。

## 3. 怎么跑

```bash
{install}
{dev}
```

## 4. 改代码前必读

| 文件 | 什么时候读 |
|---|---|
| [CONVENTIONS.md](CONVENTIONS.md) | 每次动手前，尤其末尾「禁止事项」 |
| [MAP.md](MAP.md) | 不知道改哪个文件时，查「任务→文件」表 |
| [DECISIONS.md](DECISIONS.md) | 想推翻既有设计前，先看有没有记过原因 |
| [FEATURES.md](FEATURES.md) | 想知道做到哪了、哪些是坏的 |

## 5. 事实可信度标记

`✅` 已核实 ｜ `❓` 待确认 ｜ `⚠️` 与代码冲突（发现冲突先修记忆层，再改代码）

## 6. 收尾（强制，不可跳过）

1. 更新 `STATE.json`：git、now、next、blockers、health、updated_by
2. 更新 `STATE.md`：这轮做了什么、为什么、怎么验证的
3. 更新 `FEATURES.md`：状态迁移要带证据路径
4. `git commit`（`feat|fix|refactor|docs|chore(scope): 说明`）
"""


def t_project(name: str) -> str:
    return f"""# 项目定位：{name}

## 一句话

❓ 是什么，给谁用，解决什么问题（不超过 50 字）。

## 目标用户与核心场景

| 用户 | 场景 | 现在怎么解决的 | 我们如何更好 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |

## 范围内（本期做）

- ❓

## 范围外（明确不做）

> 这一节比「做什么」更重要，能挡掉 80% 的需求漂移。

- ❓

## 关键约束（不可违反）

| 约束 | 原因 | 来源 |
|---|---|---|
| ❓ | ❓ | ❓ |

## 领域术语表

| 术语 | 含义 | 别称/易混淆 |
|---|---|---|
| ❓ | ❓ | ❓ |

## 外部依赖与账号

| 依赖 | 用途 | 配置在哪 | 谁有权限 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |
"""


def t_stack(d: dict) -> str:
    c = d["commands"]
    lines = []
    for k, label in (("install", "安装"), ("dev", "本地启动"), ("build", "构建"),
                     ("test", "测试"), ("lint", "检查")):
        if c.get(k):
            lines.append(f"| {label} | `{c[k]}` | ❓ 未实测 |")
        else:
            lines.append(f"| {label} | ❓ 未找到 | ❓ |")

    langs = "、".join(f"{l['language']} {l['lines']:,} 行" for l in d["languages"][:5]) or "❓"
    fw = "、".join(d["frameworks"]) or "❓ 未识别"
    git = d["git"]
    head = f"`{git.get('commit')}`（{git.get('branch')}）" if git.get("is_repo") else "❓ 非 git 仓库"

    return f"""# 技术栈与运行方式

> 表中每条命令都必须**实际跑过**并在「验证结果」里留痕。没跑过的写 ❓，不要抄 package.json 就算完。

## 技术栈

| 项 | 值 | 证据 |
|---|---|---|
| 语言构成 | {langs} | 扫描统计 |
| 框架/库 | {fw} | 依赖清单 |
| 包管理器 | {"、".join(d["package_managers"]) or "❓"} | lock 文件 |
| 测试框架 | {"、".join(d["test_frameworks"]) or "❓ 未发现"} | 依赖清单 |
| 基线提交 | {head} | git |

## 运行

| 动作 | 命令 | 验证结果 |
|---|---|---|
{chr(10).join(lines)}

## 环境要求

| 项 | 版本 | 依据 |
|---|---|---|
| 运行时 | ❓ | `engines` / `.nvmrc` / `go.mod` / `pyproject` |
| 包管理器 | ❓ | lockfile 版本 |
| 系统依赖 | ❓ | Dockerfile / 文档 |

## 环境变量

> 只记录 key 与用途，**绝不写真实值**。

| Key | 用途 | 必填 | 默认 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |

## 已知问题（跑不通时先看这里）

| 现象 | 原因 | 绕过方式 | 记录时间 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |

## 部署 / 发布

| 环境 | 方式 | 命令 | 产物位置 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |
"""


def t_map(d: dict) -> str:
    dirs = sorted(d["top_dirs"].items(), key=lambda x: -x[1])[:15]
    dir_rows = "\n".join(f"| `{k}/` | {v} | ❓ |" for k, v in dirs) or "| ❓ | ❓ | ❓ |"
    ws_section = ""
    if d.get("workspaces"):
        rows = "\n".join(
            f"| `{w['path']}` | {w['name']} | {'、'.join(w['frameworks']) or '❓ 待确认'} | {w['deps']} |"
            for w in d["workspaces"]
        )
        ws_section = (
            "\n## 子包（monorepo）\n\n"
            "> 改代码前先确认在哪个包里。跑单个包用 `--filter`，只跑单包会漏掉共享包的影响。\n\n"
            "| 路径 | 包名 | 技术栈 | 依赖数 |\n|---|---|---|---|\n"
            f"{rows}\n"
        )
    entries = "\n".join(f"- `{e}`" for e in d["entrypoints"]) or "- ❓ 未找到明显入口"

    return f"""# 代码地图

> 目标：让 AI 用最少的读取次数定位到该改的文件。**「任务→文件」表比目录树值钱**。

## 目录职责

| 目录 | 文件数 | 放什么 / 不放什么 |
|---|---|---|
{dir_rows}
{ws_section}
## 入口

{entries}

## 任务 → 文件（最常用，持续补充）

| 我要做什么 | 改这些文件 | 注意 |
|---|---|---|
| 改首页/首屏 | ❓ | ❓ |
| 改导航/路由 | ❓ | ❓ |
| 改接口请求 | ❓ | ❓ |
| 改数据结构/schema | ❓ | 需同步迁移脚本 |
| 改全局样式/主题 | ❓ | 注意 CSS 变量命名 |
| 改构建/打包 | ❓ | 改完必须跑 build |
| 加一个新页面 | ❓ | 三处：路由、页面、导航 |

## 数据流

❓ 请求从哪进来 → 经过什么 → 落到哪。三句话，不要画大图。

## 状态管理 / 数据缓存

| 方案 | 用在哪 | 约定 |
|---|---|---|
| ❓ | ❓ | ❓ |

## 不能碰的地方

| 路径/模块 | 原因 |
|---|---|
| ❓ | 生成的 / 第三方 vendored / 有历史坑 |
"""


def t_state_json(name: str, d: dict) -> dict:
    g = d["git"]
    c = d["commands"]
    return {
        "schema": 1,
        "project": name,
        "updated_at": now_iso(),
        "updated_by": "muyun-handoff/bash init",
        "git": {
            "branch": g.get("branch") or "",
            "commit": g.get("commit") or "",
            "dirty": bool(g.get("dirty_files")),
            "remote": g.get("remote") or "",
        },
        "phase": "❓ 当前阶段（如：需求梳理 / 骨架搭建 / 功能开发 / 联调 / 上线前）",
        "now": {
            "task": "❓ 正在做的具体任务",
            "started_at": "",
            "files_touched": [],
            "note": "",
        },
        "next": [
            "❓ 下一步 1（最优先）",
            "❓ 下一步 2",
            "❓ 下一步 3",
        ],
        "blockers": [
            {"issue": "❓ 阻塞项，没有就删掉这条", "since": "", "owner": "user"}
        ],
        "health": {
            "install": "unknown",
            "build": "unknown",
            "test": "unknown",
            "run": "unknown",
            "last_checked": "",
        },
        "commands": {k: c.get(k, "") for k in ("install", "dev", "build", "test")},
        "open_questions": ["❓ 需要用户拍板的问题，没有就清空"],
    }


def t_state_md(name: str, d: dict) -> str:
    c = d["commands"]
    return f"""# 当前状态：{name}

> 机器可读版在 [STATE.json](STATE.json)。两处必须同时更新，内容一致。

## 1. 当前（这一节最重要，下次会话只看这里也能接上）

- **阶段**：❓
- **正在做**：❓
- **做到哪了**：❓（说人话，3 行以内）
- **卡在哪**：❓ 无则写「无」

## 2. 下一步（按优先级，最多 3 条）

1. ❓
2. ❓
3. ❓

## 3. 最近一轮做了什么（新的写最上面，保留最近 10 条）

### {datetime.now().strftime('%Y-%m-%d %H:%M')}
- 初始化项目记忆层，扫描技术栈。
- 待办：补齐 PROJECT.md / MAP.md 中的 ❓。

## 4. 验证状态

| 项 | 状态 | 最后验证 |
|---|---|---|
| 安装 | ❓ | |
| 构建 | ❓ | |
| 测试 | ❓ | |
| 本地运行 | ❓ | |

## 5. 待用户拍板

- ❓

## 6. 已知坑（踩过一次就别再踩）

- ❓
"""


def t_features() -> str:
    return """# 功能台账

> 状态定义：`todo` 未开始 ｜ `doing` 进行中 ｜ `done` 已完成 ｜ `broken` 曾经好现在坏 ｜ `deferred` 主动推迟
> 每行必须有「证据」（文件路径或测试名），否则视为无效记录。

## 总览

| 功能 | 模块 | 状态 | 证据 | 备注 |
|---|---|---|---|---|
| ❓ 示例：用户登录 | auth | todo | — | 依赖第三方 OAuth |

## 完成度

- 总计 ❓ 项：done ❓ / doing ❓ / todo ❓ / broken ❓

## 坏掉的功能（优先修）

| 功能 | 症状 | 怀疑原因 | 从哪天开始坏 |
|---|---|---|---|
| ❓ | ❓ | ❓ | ❓ |

## 主动推迟（写清为什么，防止反复被提）

| 功能 | 推迟原因 | 什么条件下重启 |
|---|---|---|
| ❓ | ❓ | ❓ |
"""


def t_decisions() -> str:
    return """# 决策记录（ADR 精简版）

> 规则：**推翻旧决策必须先新增一条，不得直接删除旧条目**。
> 一条决策包含：背景、决定、代价、被否掉的替代方案。缺「代价」的决策等于没做。

## 索引

| 编号 | 决策 | 状态 | 日期 |
|---|---|---|---|
| D-001 | ❓ | accepted | ❓ |

---

## D-001 ❓ 决策标题

- **状态**：accepted ｜ superseded by D-xxx ｜ rejected
- **日期**：❓
- **背景**：❓ 遇到什么问题，约束是什么
- **决定**：❓ 选了什么
- **代价**：❓ 放弃了什么，以后会在哪里难受
- **替代方案**：❓ 考虑过但没选的，为什么不选
- **证据**：❓ 代码位置 / 文档 / 讨论链接
"""


def t_conventions(d: dict) -> str:
    fw = "、".join(d["frameworks"][:6]) or "❓"
    return f"""# 编码约定

> 目的：让新加入的 AI 写出的代码**看起来像同一个人写的**。
> 每条要么能从配置文件读出来（给路径），要么是团队明确约定（给人）。

## 语言与风格（以配置文件为准）

| 项 | 值 | 依据 |
|---|---|---|
| 缩进 | ❓ 2 空格 / 4 空格 / Tab | `.editorconfig` / `.prettierrc` |
| 引号 | ❓ 单 / 双 | 同上 |
| 分号 | ❓ 有 / 无 | 同上 |
| 行宽 | ❓ | 同上 |
| 格式化命令 | ❓ | `{d['commands'].get('lint', '❓')}` |
| Lint 命令 | ❓ | — |

## 命名

| 对象 | 规则 | 例子 |
|---|---|---|
| 文件 | ❓ | ❓ |
| 组件 | ❓ | ❓ |
| 函数 | ❓ | ❓ |
| 变量 | ❓ | ❓ |
| 常量 | ❓ | ❓ |
| 类型/接口 | ❓ | ❓ |
| CSS 类 / 变量 | ❓ | ❓ |
| 数据库表/字段 | ❓ | ❓ |

## 目录组织

- 新功能放哪：❓
- 公共组件放哪：❓
- 工具函数放哪：❓
- 类型定义放哪：❓
- 测试放哪、怎么命名：❓

## 技术栈约束

当前栈：{fw}

- 状态管理只用：❓
- 请求层只用：❓
- 样式方案只用：❓
- 不允许新增依赖的范围：❓（例外需走 DECISIONS）

## 提交与分支

- 提交格式：`type(scope): 说明`，type ∈ feat/fix/refactor/docs/test/chore/perf
- 分支：`main` 保持可运行 ｜ 功能分支 `feat/xxx` ｜ 修复 `fix/xxx`
- 一次提交只做一件事；不要让格式化改动淹没逻辑改动

## 禁止事项（违反即返工）

- [ ] ❓ 不要引入新的 UI 库 / 状态库 / 请求库
- [ ] ❓ 不要改 `vendor/` 或生成目录下的代码
- [ ] ❓ 不要绕过类型检查（`any`、`# type: ignore`、`@ts-ignore`）
- [ ] ❓ 不要提交 `.env` / 密钥 / 大文件
- [ ] ❓ 不要动公共接口签名而不改调用方
- [ ] ❓ 不要在业务代码里写死中文文案（走 i18n，若项目有 i18n）
"""


def t_sessions_index() -> str:
    return """# 会话日志

> 每次会话结束追加一个文件：`YYYY-MM-DD-HHMM.md`，只保留最近 20 个，旧的删掉。
> 作用：回答「三天前为什么这么改」。

## 模板

```markdown
## 目标
本轮要解决什么（一句话）

## 做了什么
- 改了 A（路径），因为 B
- 删了 C，因为它和 D 重复

## 验证
- 跑了 `<命令>`，结果：通过 / 失败（附报错首行）

## 遗留
- ❓ 没做完的、下次要先看的
```
"""


def write_bridges(root: Path, mode: str, force: bool) -> list:
    written = []
    if mode == "none":
        return written

    agents = root / "AGENTS.md"
    if agents.exists():
        txt = agents.read_text(encoding="utf-8", errors="replace")
        if ".handoff/AGENT.md" not in txt:
            with open(agents, "a", encoding="utf-8") as f:
                f.write("\n\n" + BRIDGE_BODY)
            written.append("AGENTS.md（已追加）")
    else:
        agents.write_text("# AGENTS.md\n\n" + BRIDGE_BODY, encoding="utf-8")
        written.append("AGENTS.md")

    if mode != "all":
        return written

    targets = {
        "CLAUDE.md": "# CLAUDE.md\n\n" + BRIDGE_BODY,
        ".github/copilot-instructions.md": "# Copilot Instructions\n\n" + BRIDGE_BODY,
        ".windsurfrules": BRIDGE_BODY,
        "GEMINI.md": "# GEMINI.md\n\n" + BRIDGE_BODY,
        ".cursor/rules/muyun-handoff.mdc": (
            "---\ndescription: 项目记忆入口\nalwaysApply: true\n---\n\n" + BRIDGE_BODY
        ),
        ".aider.conf.yml": "read:\n  - .handoff/AGENT.md\n  - .handoff/CONVENTIONS.md\n",
    }
    for rel, content in targets.items():
        p = root / rel
        if w(p, content, force):
            written.append(rel)
    return written


def main():
    ap = argparse.ArgumentParser(description="初始化 .handoff 项目记忆层")
    ap.add_argument("path", nargs="?", default=".")
    ap.add_argument("--name", help="项目名，默认取包名或目录名")
    ap.add_argument("--force", action="store_true",
                    help="覆盖模板类文件（AGENT/PROJECT/STACK/MAP/CONVENTIONS），不覆盖状态与决策")
    ap.add_argument("--force-all", action="store_true",
                    help="连 STATE / DECISIONS / FEATURES 一起覆盖（会丢失进度记录，慎用）")
    ap.add_argument("--bridge", default="agents", choices=["none", "agents", "all"])
    args = ap.parse_args()

    start = Path(args.path).expanduser()
    if not start.exists():
        print(f"路径不存在：{start}", file=sys.stderr)
        sys.exit(2)

    root = pc_scan.find_root(start)
    d = pc_scan.scan(root)
    name = args.name or d["name"] or root.name

    hd = root / HANDOFF
    hd.mkdir(exist_ok=True)
    (hd / "SESSIONS").mkdir(exist_ok=True)

    files = {
        "AGENT.md": t_agent(name, d),
        "PROJECT.md": t_project(name),
        "STACK.md": t_stack(d),
        "MAP.md": t_map(d),
        "STATE.md": t_state_md(name, d),
        "FEATURES.md": t_features(),
        "DECISIONS.md": t_decisions(),
        "CONVENTIONS.md": t_conventions(d),
        "SESSIONS/README.md": t_sessions_index(),
    }

    created, skipped, guarded = [], [], []
    for rel, content in files.items():
        base = rel.split("/")[0]
        if base in PROTECTED and (hd / rel).exists() and not args.force_all:
            guarded.append(f".handoff/{rel}")
            continue
        if w(hd / rel, content, args.force):
            created.append(f".handoff/{rel}")
        else:
            skipped.append(f".handoff/{rel}")

    sj = hd / "STATE.json"
    if not sj.exists() or args.force_all:
        sj.write_text(json.dumps(t_state_json(name, d), ensure_ascii=False, indent=2),
                      encoding="utf-8")
        created.append(".handoff/STATE.json")
    else:
        skipped.append(".handoff/STATE.json")

    bridges = write_bridges(root, args.bridge, args.force)

    print(f"项目根：{root}")
    print(f"项目名：{name}")
    print("\n已创建：")
    for c in created:
        print(f"  + {c}")
    if bridges:
        print("\n桥接文件：")
        for b in bridges:
            print(f"  + {b}")
    if skipped:
        print("\n已存在（未覆盖）：")
        for s in skipped:
            print(f"  = {s}")
    if guarded:
        print("\n受保护（进度/决策类文件，--force 不会覆盖）：")
        for g in guarded:
            print(f"  🔒 {g}")

    print("\n下一步（必须做完，否则本文件等于没生成）：")
    print("  1. 把 AGENT.md / PROJECT.md / MAP.md / CONVENTIONS.md 里的 ❓ 改成 ✅ 并填实内容")
    print("  2. 实跑 STACK.md 的运行三连，把结果填进 STATE.json 的 health")
    print("  3. 收尾时 STATE.json.git.commit 填「提交前」的 HEAD（= 本轮最后一个业务提交）")
    print("     之后再提交记忆层，HEAD 会前移一格，体检显示「已提交代码未变，锚点滞后」——属正常，不要回填")
    print("  4. 建 FUSION/ 目录（仅融合项目需要）")


if __name__ == "__main__":
    main()
