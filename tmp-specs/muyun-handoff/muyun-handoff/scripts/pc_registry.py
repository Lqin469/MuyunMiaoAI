#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
pc_registry.py — 本地项目登记表

作用：一台机器上有很多个项目时，让 AI 先「列出来让用户选」，而不是瞎猜路径。
      登记表放在用户主目录（不在项目内、不在 skill 内），换 skill 版本、换 IDE 都不丢。

用法：
    python3 pc_registry.py add <项目路径> [--name 别名] [--tag 标签]
    python3 pc_registry.py list [--json]
    python3 pc_registry.py use <名字>        # 只输出路径，便于脚本拼接
    python3 pc_registry.py remove <名字>
    python3 pc_registry.py scan <根目录>      # 批量发现子目录里的项目
"""

import argparse
import json
import os
import sys
from datetime import datetime
from pathlib import Path

# Windows 控制台默认 GBK，中文输出会直接抛 UnicodeEncodeError
for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8")
    except Exception:
        pass

REGISTRY = Path.home() / ".muyun-handoff" / "registry.json"
# v1.1.0 前的登记表位置。首次读取时若新位置没有、旧位置有，自动迁过来，
# 避免改名把用户已经登记的项目清单丢掉。
LEGACY_REGISTRY = Path.home() / ".project-continuity" / "registry.json"

MARKERS = [".git", "package.json", "pyproject.toml", "go.mod", "Cargo.toml",
           "pom.xml", "build.gradle", "pubspec.yaml", "CMakeLists.txt", "composer.json"]


def load() -> dict:
    for cand in (REGISTRY, LEGACY_REGISTRY):
        if cand.exists():
            try:
                data = json.loads(cand.read_text(encoding="utf-8"))
            except Exception:
                continue
            if cand is LEGACY_REGISTRY:
                try:
                    save(data)
                    print(f"已把旧登记表 {LEGACY_REGISTRY} 迁移到 {REGISTRY}")
                except Exception:
                    pass
            return data
    return {"schema": 1, "projects": []}


def save(data: dict):
    REGISTRY.parent.mkdir(parents=True, exist_ok=True)
    REGISTRY.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def find_project(p: Path) -> bool:
    return any((p / m).exists() for m in MARKERS)


def read_state(path: Path) -> dict:
    sj = path / ".handoff" / "STATE.json"
    if not sj.exists():
        return {}
    try:
        return json.loads(sj.read_text(encoding="utf-8"))
    except Exception:
        return {}


def fmt_time(s: str) -> str:
    if not s:
        return "—"
    return s.replace("T", " ")[:16]


def cmd_add(args):
    p = Path(args.path).expanduser().resolve()
    if not p.exists():
        print(f"路径不存在：{p}", file=sys.stderr)
        sys.exit(2)
    if not find_project(p):
        print(f"⚠️ {p} 没有项目标记（.git/package.json 等）。仍要登记请加 --force", file=sys.stderr)
        if not args.force:
            sys.exit(2)

    data = load()
    name = args.name or p.name
    for pr in data["projects"]:
        if Path(pr["path"]) == p:
            pr.update({"name": name, "tags": args.tag or pr.get("tags", []),
                       "last_opened": datetime.now().isoformat(timespec="seconds")})
            save(data)
            print(f"已更新：{name} → {p}")
            return

    if any(pr["name"] == name for pr in data["projects"]):
        print(f"名字冲突：已有项目叫 {name}，请用 --name 换一个", file=sys.stderr)
        sys.exit(2)

    data["projects"].append({
        "name": name,
        "path": str(p),
        "tags": args.tag or [],
        "added_at": datetime.now().isoformat(timespec="seconds"),
        "last_opened": datetime.now().isoformat(timespec="seconds"),
        "managed": (p / ".handoff").exists(),
    })
    save(data)
    print(f"已登记：{name} → {p}")
    if not (p / ".handoff").exists():
        print("提示：该项目还没有记忆层，接手时先跑 pc_init.py")


def cmd_list(args):
    data = load()
    rows = []
    for pr in data["projects"]:
        p = Path(pr["path"])
        exists = p.exists()
        st = read_state(p) if exists else {}
        rows.append({
            "name": pr["name"],
            "path": pr["path"],
            "exists": exists,
            "managed": (p / ".handoff").exists() if exists else False,
            "phase": st.get("phase", ""),
            "updated_at": st.get("updated_at", ""),
            "next": (st.get("next") or [""])[0],
            "tags": pr.get("tags", []),
        })
    rows.sort(key=lambda r: r["updated_at"] or "", reverse=True)

    if args.json:
        print(json.dumps(rows, ensure_ascii=False, indent=2))
        return

    if not rows:
        print("登记表为空。用 `pc_registry.py add <路径>` 登记第一个项目，或直接告诉我项目路径。")
        return

    print(f"# 已登记项目（{len(rows)}）\n")
    print("| # | 名称 | 状态 | 最近更新 | 下一步 | 路径 |")
    print("|---|---|---|---|---|---|")
    for i, r in enumerate(rows, 1):
        if not r["exists"]:
            state = "❌ 路径失效"
        elif r["managed"]:
            state = "✅ 可接力"
        else:
            state = "⚠️ 未初始化"
        nxt = r["next"] or "—"
        if len(nxt) > 24:
            nxt = nxt[:24] + "…"
        print(f"| {i} | {r['name']} | {state} | {fmt_time(r['updated_at'])} | {nxt} | `{r['path']}` |")


def cmd_use(args):
    data = load()
    for pr in data["projects"]:
        if pr["name"] == args.name:
            print(pr["path"])
            return
    print(f"未找到项目：{args.name}", file=sys.stderr)
    sys.exit(2)


def cmd_remove(args):
    data = load()
    before = len(data["projects"])
    data["projects"] = [pr for pr in data["projects"] if pr["name"] != args.name]
    if len(data["projects"]) == before:
        print(f"未找到项目：{args.name}", file=sys.stderr)
        sys.exit(2)
    save(data)
    print(f"已移除：{args.name}（未删除磁盘文件）")


def cmd_scan(args):
    root = Path(args.path).expanduser().resolve()
    found = []
    for d in sorted(root.iterdir()):
        if d.is_dir() and find_project(d):
            found.append(d)
    if not found:
        print(f"{root} 下没有发现项目")
        return
    data = load()
    known = {Path(p["path"]) for p in data["projects"]}
    added = 0
    for d in found:
        if d in known:
            continue
        data["projects"].append({
            "name": d.name, "path": str(d), "tags": [],
            "added_at": datetime.now().isoformat(timespec="seconds"),
            "last_opened": "", "managed": (d / ".handoff").exists(),
        })
        added += 1
    save(data)
    print(f"发现 {len(found)} 个项目，新登记 {added} 个：")
    for d in found:
        mark = "（新）" if d not in known else ""
        managed = "✅ 已接管" if (d / ".handoff").exists() else "⚠️ 未初始化"
        print(f"  - {d.name}  [{managed}]  {d}{mark}")


def main():
    ap = argparse.ArgumentParser(description="项目登记表")
    sub = ap.add_subparsers(dest="cmd", required=True)

    a = sub.add_parser("add")
    a.add_argument("path")
    a.add_argument("--name")
    a.add_argument("--tag", action="append")
    a.add_argument("--force", action="store_true")
    a.set_defaults(func=cmd_add)

    l = sub.add_parser("list")
    l.add_argument("--json", action="store_true")
    l.set_defaults(func=cmd_list)

    u = sub.add_parser("use")
    u.add_argument("name")
    u.set_defaults(func=cmd_use)

    r = sub.add_parser("remove")
    r.add_argument("name")
    r.set_defaults(func=cmd_remove)

    s = sub.add_parser("scan")
    s.add_argument("path")
    s.set_defaults(func=cmd_scan)

    args = ap.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
