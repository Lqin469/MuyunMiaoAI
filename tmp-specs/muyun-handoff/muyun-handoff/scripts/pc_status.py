#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
pc_status.py — 记忆层体检 / 漂移检测 / 进度报告

漂移（drift）= 记忆层写的状态 与 代码实际状态 不一致。
漂移是接力失败的头号原因，必须在动手前发现。

用法：
    python3 pc_status.py <项目目录>
    python3 pc_status.py <项目目录> --report   # 进度报告模式
    python3 pc_status.py <项目目录> --strict   # 有 HIGH 漂移时退出码 1
"""

import argparse
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pc_scan  # noqa: E402

# Windows 控制台默认 GBK，中文输出会直接抛 UnicodeEncodeError
for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8")
    except Exception:
        pass

REQUIRED = ["AGENT.md", "PROJECT.md", "STACK.md", "MAP.md", "STATE.json",
            "STATE.md", "FEATURES.md", "DECISIONS.md", "CONVENTIONS.md"]

STATUSES = ["done", "doing", "todo", "broken", "deferred"]
LEVEL_ORDER = {"HIGH": 0, "MED": 1, "LOW": 2, "OK": 3}


def run(cmd, cwd):
    try:
        p = subprocess.run(cmd, cwd=str(cwd), capture_output=True, text=True,
                           timeout=8, encoding="utf-8", errors="replace")
        # 不能用 .strip()：git status --porcelain 的首行形如 " M file"，
        # 前导空格是 XY 状态列的一部分，strip 后 [3:] 会切错，整个白名单对首行失效。
        return p.stdout.rstrip() if p.returncode == 0 else ""
    except Exception:
        return ""


def run_rc(cmd, cwd):
    """同 run()，但返回 (returncode, stdout)，用于需要区分退出码的判断。"""
    try:
        p = subprocess.run(cmd, cwd=str(cwd), capture_output=True, text=True,
                           timeout=8, encoding="utf-8", errors="replace")
        return p.returncode, (p.stdout or "").rstrip()
    except Exception:
        return -1, ""


def parse_features(hd: Path):
    f = hd / "FEATURES.md"
    if not f.exists():
        return {}, []
    rows = []
    for line in f.read_text(encoding="utf-8", errors="replace").splitlines():
        if not line.strip().startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 4:
            continue
        if set(cells[0]) <= set("-: ") or cells[0] in ("功能", "Feature"):
            continue
        status = cells[2].lower()
        status = next((s for s in STATUSES if s in status), "")
        if not status:
            continue
        rows.append({"feature": cells[0], "module": cells[1], "status": status,
                     "evidence": cells[3] if len(cells) > 3 else ""})
    counts = {s: sum(1 for r in rows if r["status"] == s) for s in STATUSES}
    return counts, rows


# 只列本 skill 真正生成的文件。按目录整包豁免（如 .github/）会吞掉
# CI 配置的真实改动，导致体检报「工作区干净」——那是更危险的误判。
BRIDGE_FILES = {
    "AGENTS.md", "CLAUDE.md", "GEMINI.md", ".windsurfrules",
    ".aider.conf.yml", ".github/copilot-instructions.md",
    ".cursor/rules/muyun-handoff.mdc",
    # v1.1.0 前的旧桥接名。老项目里已经生成了这个文件，改名后必须继续认它，
    # 否则那些项目会突然多出一条「1 个文件未提交」的假告警。
    ".cursor/rules/project-continuity.mdc",
}
# 整个 .handoff/ 都归本 skill 管，可以整目录豁免
BRIDGE_DIRS = (".handoff/",)


def is_meta_relpath(path: str) -> bool:
    """一个仓库相对路径是否属于记忆层/桥接文件。"""
    p = path.strip().strip('"').replace("\\", "/")
    if p in BRIDGE_FILES:
        return True
    return any(p.startswith(d) for d in BRIDGE_DIRS)


def is_meta_path(porcelain_line: str) -> bool:
    """git status --porcelain 的一行是否属于记忆层/桥接文件。"""
    if len(porcelain_line) < 4:
        return False
    # 前两位是 XY 状态列，第三位固定空格，路径从第 4 个字符开始
    p = porcelain_line[3:].rstrip("\n")
    if " -> " in p:                       # rename: "old -> new"，看新路径
        p = p.split(" -> ")[-1]
    return is_meta_relpath(p)


def count_placeholders(hd: Path):
    out = {}
    for f in sorted(hd.rglob("*.md")):
        try:
            n = f.read_text(encoding="utf-8", errors="replace").count("❓")
        except Exception:
            n = 0
        if n:
            out[str(f.relative_to(hd))] = n
    return out


def main():
    ap = argparse.ArgumentParser(description="记忆层体检")
    ap.add_argument("path", nargs="?", default=".")
    ap.add_argument("--report", action="store_true", help="输出进度报告")
    ap.add_argument("--strict", action="store_true")
    args = ap.parse_args()

    start = Path(args.path).expanduser()
    if not start.exists():
        print(f"路径不存在：{start}", file=sys.stderr)
        sys.exit(2)

    root = pc_scan.find_root(start)
    hd = root / ".handoff"
    findings = []  # (level, title, detail, action)

    def add(level, title, detail, action=""):
        findings.append((level, title, detail, action))

    # 1. 结构完整性
    if not hd.exists():
        add("HIGH", "缺少记忆层", f"{hd} 不存在",
            "先跑 pc_init.py 初始化，再按首次接手流程补齐内容")
    else:
        missing = [f for f in REQUIRED if not (hd / f).exists()]
        if missing:
            add("HIGH", "记忆层文件缺失", "、".join(missing),
                "重跑 pc_init.py（不会覆盖已有文件）补全")
        else:
            add("OK", "记忆层结构完整", f"{len(REQUIRED)} 个文件齐全")

    state = {}
    sj = hd / "STATE.json"
    if sj.exists():
        try:
            state = json.loads(sj.read_text(encoding="utf-8"))
            add("OK", "STATE.json 可解析", "")
        except Exception as e:
            add("HIGH", "STATE.json 损坏", str(e)[:120], "手工修复 JSON 或重跑 init")

    # 2. git 漂移
    head = run(["git", "rev-parse", "--short", "HEAD"], root)
    branch = run(["git", "rev-parse", "--abbrev-ref", "HEAD"], root)
    # -uall 展开未跟踪目录，否则 .cursor/ 会折叠成一行 "?? .cursor/"，
    # 精确白名单匹配不到，又会退回误报。
    # core.quotepath=false 让中文/空格路径原样输出，否则是 "\344\270\255" 八进制转义，
    # 白名单虽然只会「少豁免」（安全方向），但计数与提示里的文件名会变成乱码。
    rc_st, dirty_out = run_rc(["git", "-c", "core.quotepath=false",
                               "status", "--porcelain", "-uall"], root)
    if rc_st != 0 and (root / ".git").exists():
        add("MED", "git status 执行失败", f"退出码 {rc_st}",
            "git 不可用、仓库损坏或超时 → 漂移检测当前不生效，先修 git 再开工")
    dirty_lines = [l for l in dirty_out.splitlines() if l.strip()]
    # 记忆层与桥接文件属于「项目元数据」，它们的改动不算代码漂移：
    # init 一次就会新增 9+7 个文件，若计入会稳定误报「有未提交改动」。
    noise = [l for l in dirty_lines if is_meta_path(l)]
    code_lines = [l for l in dirty_lines if not is_meta_path(l)]
    dirty = len(code_lines)

    if not (root / ".git").exists():
        add("MED", "项目未纳入版本控制", "没有 .git 目录",
            "记忆层无法随代码一起版本化，换机器就丢 → 先 git init 并提交一次基线")

    rg = state.get("git", {}) or {}
    rec_commit = (rg.get("commit") or "").strip()
    if head and rec_commit:
        if head == rec_commit:
            add("OK", "提交一致", f"HEAD {head}")
        else:
            # 祖先关系才是「历史是否被改写」的判据。rev-list --count 在
            # squash/orphan 之后依然返回数字，会把改写误报成「只提交了 1 次」。
            rc, _ = run_rc(["git", "merge-base", "--is-ancestor",
                            rec_commit, "HEAD"], root)
            if rc != 0:
                add("MED", "历史被改写",
                    f"记忆层记录 {rec_commit}，不在 HEAD({head}) 的祖先链上",
                    "被 rebase / squash / 强推过 → 把当前 HEAD 写回 STATE.json，并说明哪次历史被改")
            else:
                changed = [f for f in run(["git", "-c", "core.quotepath=false",
                                           "diff", "--name-only",
                                           rec_commit, "HEAD"], root).splitlines()
                           if f.strip()]
                biz = [f for f in changed if not is_meta_relpath(f)]
                ahead = run(["git", "rev-list", "--count", f"{rec_commit}..HEAD"], root)
                n = int(ahead) if ahead.isdigit() else 0
                if changed and not biz:
                    # 锚点自指的根源：写完 STATE.json 再 commit，HEAD 一定比记录新。
                    # 只要期间没有业务文件变动，代码就没漂移，这是正常收尾。
                    add("OK", "已提交代码未变，锚点滞后",
                        f"记录 {rec_commit} → HEAD {head}（{n} 个提交、"
                        f"{len(changed)} 个文件全是记忆层/桥接；工作区改动另计）")
                elif not changed:
                    add("LOW", "锚点与 HEAD 不一致但无文件差异",
                        f"{rec_commit} → {head}",
                        "可能是空提交或 amend；确认后把 HEAD 写回 STATE.json")
                else:
                    level = "HIGH" if len(biz) > 20 or n > 20 else "MED"
                    sample = "、".join(biz[:5]) + ("…" if len(biz) > 5 else "")
                    add(level, "提交不一致",
                        f"记忆层记录 {rec_commit}，实际 HEAD {head}，"
                        f"期间 {n} 个提交、{len(biz)} 个业务文件变动（{sample}）",
                        "先读 git log 补齐 STATE.md 的「最近一轮做了什么」，再看是否推翻了 DECISIONS")
    elif head and not rec_commit:
        # STATE.json 落盘时还没有首次提交（git init 后立刻 init），锚点为空。
        # 此时漂移检测完全不生效，必须明说——静默失效比误报更危险。
        add("MED", "记忆层无基线提交", "STATE.json.git.commit 为空",
            f"填入当前 HEAD（{head}）作为锚点，否则漂移检测完全不生效")
    if branch and rg.get("branch") and branch != rg["branch"]:
        add("MED", "分支已切换", f"记忆层 {rg['branch']} → 实际 {branch}",
            "确认是否在另一个分支上开发，是则更新 STATE.json")

    if dirty and not rg.get("dirty"):
        add("MED", "有未提交改动", f"{dirty} 个文件未提交，但记忆层记录为干净",
            "先确认这些改动是谁的、做了什么，再决定提交还是回滚；不要直接 checkout")
    elif dirty:
        add("LOW", "工作区不干净", f"{dirty} 个文件未提交")
    elif not dirty and rg.get("dirty"):
        add("LOW", "记忆层记录有未提交改动，实际已干净",
            "STATE.json.git.dirty = true",
            "把 dirty 改为 false，否则下次真出现改动时你无法分辨是新是旧")
    if noise and not dirty:
        add("OK", "记忆层/桥接文件有更新", f"{len(noise)} 个（属正常，提交即可）")

    # 3. 文件存在性
    now = state.get("now", {}) or {}
    gone = [f for f in (now.get("files_touched") or [])
            if f and not (root / f).exists()]
    if gone:
        add("MED", "记录的文件已不存在", "、".join(gone[:5]),
            "文件被移动/删除/重命名了 → 更新 STATE.json 与 MAP.md")

    # 4. 命令有效性
    cmds = state.get("commands", {}) or {}
    pkg = root / "package.json"
    scripts = {}
    if pkg.exists():
        try:
            scripts = json.loads(pkg.read_text(encoding="utf-8")).get("scripts", {})
        except Exception:
            pass
    bad = []
    for k, v in cmds.items():
        if not v:
            continue
        m = re.search(r"run\s+([\w:\-]+)", v)
        if m and scripts and m.group(1) not in scripts:
            bad.append(f"{k}: {v}")
    if bad:
        add("MED", "记忆层的命令已失效", "；".join(bad),
            "package.json 里对应脚本被改名/删除 → 更新 STACK.md 与 STATE.json")

    # 5. 健康状态
    health = state.get("health", {}) or {}
    unknown = [k for k, v in health.items() if v == "unknown"]
    failed = [k for k, v in health.items() if v == "fail"]
    if failed:
        add("HIGH", "构建/测试处于失败状态", "、".join(failed),
            "先修环境再改业务代码，否则无法判断改动是否引入新问题")
    if unknown:
        add("MED", "验证状态未知", "、".join(unknown),
            "实跑安装/构建/测试，把结果写回 health")

    # 6. 占位符残留
    ph = count_placeholders(hd) if hd.exists() else {}
    total_ph = sum(ph.values())
    if total_ph:
        top = sorted(ph.items(), key=lambda x: -x[1])[:4]
        detail = "、".join(f"{k}({v})" for k, v in top)
        # 占位符多说明「模板还没填」，是待办不是高危；封顶 MED，
        # 否则每次刚 init 完 --strict 都会误判失败。
        level = "MED" if total_ph > 8 else "LOW"
        add(level, "记忆层有未填内容", f"共 {total_ph} 处 ❓：{detail}",
            "这些是接手时最容易踩空的地方，按重要性逐条填成 ✅ 或标 ❓待用户确认")

    # 7. 阻塞项
    blockers = state.get("blockers") or []
    stale = []
    for b in blockers:
        if isinstance(b, dict) and b.get("since"):
            try:
                d = datetime.fromisoformat(b["since"].replace("Z", "+00:00"))
                if d.tzinfo is None:
                    d = d.replace(tzinfo=timezone.utc)
                days = (datetime.now(timezone.utc) - d).days
                if days >= 7:
                    stale.append(f"{b.get('issue', '')[:40]}（{days} 天）")
            except Exception:
                pass
    if stale:
        add("MED", "阻塞项长期未解", "；".join(stale),
            "要么给个绕过方案，要么明确降级，不要一直挂着")

    # 8. 会话新鲜度
    sessions = sorted(p for p in (hd / "SESSIONS").glob("*.md")
                      if p.stem.lower() != "readme") if (hd / "SESSIONS").exists() else []
    if not sessions:
        add("LOW", "没有会话日志", "SESSIONS/ 为空",
            "从本次开始每次收尾写一条")
    else:
        last = sessions[-1].name
        add("OK", "最近会话", last.replace(".md", ""))

    # 9. 功能台账
    counts, rows = parse_features(hd) if hd.exists() else ({}, [])
    no_evidence = [r for r in rows if r["status"] in ("done", "doing")
                   and r["evidence"] in ("", "—", "-")]
    if no_evidence:
        add("LOW", "已完成功能缺证据", f"{len(no_evidence)} 项没有文件路径",
            "补上路径，否则无法判断是真做完还是假做完")

    # 输出
    findings.sort(key=lambda x: LEVEL_ORDER[x[0]])
    worst = findings[0][0] if findings else "OK"

    print(f"# 体检报告：{root.name}")
    print(f"生成时间：{datetime.now().astimezone().isoformat(timespec='seconds')}")
    print(f"总体：{worst}" + ("（可安全开工）" if worst in ("OK", "LOW") else "（开工前先处理）"))
    print()

    for level, title, detail, action in findings:
        mark = {"HIGH": "🔴", "MED": "🟠", "LOW": "🟡", "OK": "🟢"}[level]
        print(f"{mark} [{level}] {title}")
        if detail:
            print(f"    {detail}")
        if action:
            print(f"    → {action}")
    print()

    if args.report:
        print("## 进度")
        if rows:
            total = len(rows)
            done = counts.get("done", 0)
            pct = round(done * 100 / total) if total else 0
            print(f"- 功能 {total} 项｜done {done}｜doing {counts.get('doing',0)}｜"
                  f"todo {counts.get('todo',0)}｜broken {counts.get('broken',0)}｜"
                  f"deferred {counts.get('deferred',0)}｜完成度 {pct}%")
            doing = [r for r in rows if r["status"] == "doing"]
            if doing:
                print("\n### 进行中（最可能烂尾）")
                for r in doing[:8]:
                    print(f"- {r['feature']}（{r['module']}）证据：{r['evidence'] or '无'}")
            broken = [r for r in rows if r["status"] == "broken"]
            if broken:
                print("\n### 坏掉的（优先级最高）")
                for r in broken[:8]:
                    print(f"- {r['feature']}（{r['module']}）")
        else:
            print("- ❓ FEATURES.md 里没有可解析的功能行")

        snext = state.get("next") or []
        snext = [n for n in snext if n and "❓" not in n]
        if snext:
            print("\n### 记忆层记录的下一步")
            for i, n in enumerate(snext[:5], 1):
                print(f"{i}. {n}")

    if args.strict and worst == "HIGH":
        sys.exit(1)


if __name__ == "__main__":
    main()
