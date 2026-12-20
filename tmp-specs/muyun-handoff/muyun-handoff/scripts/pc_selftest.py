#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
pc_selftest.py — 冒烟自检

改完任何脚本先跑这个，再打包发版。它不做"完整测试"，
只钉住那些已经踩过的坑：

  1. init 后体检不能误报「有未提交改动」（桥接文件不是代码改动）
  2. 占位符多不能判 HIGH，--strict 不能因此退出 1
  3. 改 CI 配置必须计入脏文件（.github/ 不能整包豁免）
  4. 改业务代码计数必须准确（porcelain 首行的前导空格不能丢）
  5. 只改记忆层/桥接文件 → 不算脏，但要有 OK 提示
  6. 二次 init 不能覆盖 STATE/DECISIONS/FEATURES
  7. 四个脚本必须能编译、能导出自检函数

用法：
    python3 pc_selftest.py            # 静默跑，只输出结果
    python3 pc_selftest.py -v         # 打印每条断言的细节
退出码：0 全通过，1 有失败。
"""

import argparse
import json
import os
import py_compile
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8")
    except Exception:
        pass

HERE = Path(__file__).resolve().parent
PY = sys.executable or "python3"
VERBOSE = False
RESULTS = []


def check(name, ok, detail="", evidence=""):
    """detail 是失败原因（只失败时打印）；evidence 是实测数值（-v 时打印）。"""
    RESULTS.append((name, bool(ok), detail))
    line = f"  {'✅' if ok else '❌'} {name}"
    if not ok and detail:
        line += f"\n       {detail}"
    elif ok and evidence and VERBOSE:
        line += f"\n       {evidence}"
    print(line)
    return ok


def sh(cmd, cwd=None, env=None):
    return subprocess.run(cmd, cwd=str(cwd) if cwd else None,
                          capture_output=True, text=True,
                          encoding="utf-8", errors="replace", env=env)


def git(repo, *args):
    return sh(["git", "-c", "user.email=selftest@local",
               "-c", "user.name=selftest", *args], repo)


def script(name, *args, cwd=None):
    return sh([PY, str(HERE / name), *args], cwd)


def dirty_count(out: str):
    """从体检输出里抠出「N 个文件未提交」。"""
    m = re.search(r"(\d+)\s*个文件未提交", out)
    return int(m.group(1)) if m else 0


def build_fixture(base: Path) -> Path:
    repo = base / "fixture"
    (repo / "src").mkdir(parents=True)
    (repo / ".github" / "workflows").mkdir(parents=True)
    (repo / "package.json").write_text(json.dumps({
        "name": "fixture", "private": True,
        "scripts": {"dev": "vite", "build": "vite build", "test": "vitest run"},
        "dependencies": {"vue": "^3.4.0"},
        "devDependencies": {"vite": "^5.0.0", "vitest": "^1.0.0"},
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    (repo / "src" / "main.js").write_text("export default 1\n", encoding="utf-8")
    (repo / "README.md").write_text("# fixture\n\n冒烟测试用仓库。\n", encoding="utf-8")
    # 字母序排在 .github 之前，用来把 porcelain 第一行占住
    (repo / ".editorconfig").write_text("root = true\n", encoding="utf-8")
    (repo / ".github" / "workflows" / "ci.yml").write_text(
        "name: ci\non: [push]\njobs:\n  t:\n    runs-on: ubuntu-latest\n"
        "    steps:\n      - run: echo ok\n", encoding="utf-8")
    git(repo, "init", "-q")
    git(repo, "add", "-A")
    git(repo, "commit", "-qm", "init")
    return repo


def sync_anchor(repo: Path):
    """把 HEAD 写回 STATE.json，模拟用户照 init 提示做的动作。"""
    sj = repo / ".handoff" / "STATE.json"
    if not sj.exists():
        return
    head = git(repo, "rev-parse", "--short", "HEAD").stdout.strip()
    try:
        data = json.loads(sj.read_text(encoding="utf-8"))
    except Exception:
        return
    data.setdefault("git", {})
    data["git"]["commit"] = head
    data["git"]["dirty"] = False
    sj.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    git(repo, "add", "-A")
    git(repo, "commit", "-qm", "chore: sync anchor")


def soak(repo: Path, rounds: int):
    """连续 rounds 轮「改代码 → commit → 写 STATE → 再 commit」，看 MED 会不会越积越多。

    这是「收尾协议长期可持续」的唯一可验证证据：单轮不报不算数，
    要看第 10 轮是否和第 1 轮一样干净。
    """
    rows = []
    for i in range(1, rounds + 1):
        (repo / "src" / "main.js").write_text(f"export default {i}\n", encoding="utf-8")
        git(repo, "add", "-A")
        git(repo, "commit", "-qm", f"feat: iter{i}")
        pre = git(repo, "rev-parse", "--short", "HEAD").stdout.strip()
        sj = repo / ".handoff" / "STATE.json"
        d = json.loads(sj.read_text(encoding="utf-8"))
        d.setdefault("git", {})
        d["git"]["commit"] = pre
        d["git"]["dirty"] = False
        sj.write_text(json.dumps(d, ensure_ascii=False, indent=2), encoding="utf-8")
        git(repo, "add", "-A")
        git(repo, "commit", "-qm", f"chore: 收尾{i}")
        out = script("pc_status.py", str(repo)).stdout
        rows.append((i, out.count("[MED]"), out.count("[HIGH]")))
    return rows


def main():
    global VERBOSE
    ap = argparse.ArgumentParser(description="muyun-handoff 冒烟自检")
    ap.add_argument("-v", "--verbose", action="store_true")
    ap.add_argument("--keep", action="store_true", help="保留临时目录便于排查")
    ap.add_argument("--soak", type=int, default=0, metavar="N",
                    help="额外跑 N 轮收尾循环，验证 MED 不随轮次累积（建议 10）")
    args = ap.parse_args()
    VERBOSE = args.verbose

    print("muyun-handoff selftest")
    print("-" * 46)

    # A0 脚本可编译
    ok_all = True
    for f in sorted(HERE.glob("*.py")):
        try:
            py_compile.compile(str(f), doraise=True, cfile=str(f) + ".tmpc")
            os.remove(str(f) + ".tmpc")
        except Exception as e:
            ok_all = False
            check(f"A0 编译 {f.name}", False, str(e)[:160])
    if ok_all:
        check(f"A0 四个脚本可编译", True)

    # A0b 静态哨兵：重构时最容易整块删掉某个检查，这里按名字兜底。
    # 逐条造场景成本高，字符串级检查便宜，能挡住整类「顺手删」。
    src = (HERE / "pc_status.py").read_text(encoding="utf-8")
    must = ["无基线提交", "有未提交改动", "提交不一致", "分支已切换",
            "记忆层结构完整", "STATE.json 损坏", "验证状态未知",
            "记忆层有未填内容", "没有会话日志", "历史被改写",
            "已提交代码未变"]
    missing = [m for m in must if m not in src]
    check("A0b 关键检查项未被误删", not missing,
          f"这些检查项在 pc_status.py 里消失了：{missing}")

    # A1 单元：porcelain 行解析
    sys.path.insert(0, str(HERE))
    try:
        import pc_status
        cases = [
            (" M .github/workflows/ci.yml", False, "改 CI 不是元数据"),
            (" M .github/copilot-instructions.md", True, "copilot 桥接是元数据"),
            ("?? .cursor/rules/muyun-handoff.mdc", True, "新 cursor 桥接名算元数据"),
            ("?? .cursor/rules/project-continuity.mdc", True, "旧桥接名仍算元数据（改名兼容）"),
            ("?? .cursor/rules/mine.mdc", False, "cursor 里别的东西不算"),
            (" M .handoff/STATE.md", True, "记忆层整目录豁免"),
            ("?? src/new.js", False, "新业务文件算脏"),
            ("R  .handoff/OLD.md -> .handoff/NEW.md", True, "rename 取新路径"),
        ]
        bad = [(line, want, pc_status.is_meta_path(line))
               for line, want, _ in cases if pc_status.is_meta_path(line) != want]
        check("A1 porcelain 路径判定", not bad,
              "；".join(f"{l!r} 期望 {w} 实际 {g}" for l, w, g in bad))
    except Exception as e:
        check("A1 porcelain 路径判定", False, f"导入 pc_status 失败：{e}")

    base = Path(tempfile.mkdtemp(prefix="pc-selftest-"))
    try:
        repo = build_fixture(base)

        # A2 init 产出
        r = script("pc_init.py", str(repo), "--bridge", "all")
        hd = repo / ".handoff"
        nine = hd.exists() and len(list(hd.glob("*.md"))) >= 7
        bridges = [repo / "AGENTS.md", repo / "CLAUDE.md", repo / "GEMINI.md",
                   repo / ".windsurfrules", repo / ".aider.conf.yml",
                   repo / ".github/copilot-instructions.md",
                   repo / ".cursor/rules/muyun-handoff.mdc"]
        miss = [str(b.relative_to(repo)) for b in bridges if not b.exists()]
        check("A2 init 生成记忆层与 7 个桥接", hd.exists() and nine and not miss,
              f"缺失：{miss}" if miss else (r.stderr or r.stdout)[-300:])

        # A13 中文 + 空格路径：计数要对，输出里的文件名不能是八进制转义
        weird = repo / "src" / "中文 模块.js"
        weird.write_text("export default 1\n", encoding="utf-8")
        git(repo, "add", "-A")
        git(repo, "commit", "-qm", "chore: 中文文件")
        sync_anchor(repo)
        weird.write_text("export default 2\n", encoding="utf-8")
        out = script("pc_status.py", str(repo)).stdout
        check("A13 中文/空格路径计入脏文件", dirty_count(out) == 1,
              f"实际 {dirty_count(out)}；输出：{out[-400:]}",
              evidence=f"dirty={dirty_count(out)}")
        # 再提交一次但不更新锚点 → 会走「提交不一致」，那里才会打印文件名
        git(repo, "add", "-A")
        git(repo, "commit", "-qm", "feat: 中文改动")
        out = script("pc_status.py", str(repo)).stdout
        check("A13 漂移提示里中文文件名可读",
              "中文 模块.js" in out and "\\344" not in out,
              f"文件名被转义或丢失；输出：{out[-400:]}")
        sync_anchor(repo)

        # A14 git 不可用时不许静默（git status 失败曾被当成「工作区干净」）
        env = dict(os.environ)
        env["PATH"] = ""
        r = subprocess.run([PY, str(HERE / "pc_status.py"), str(repo)],
                           capture_output=True, text=True, encoding="utf-8",
                           errors="replace", env=env)
        check("A14 git 不可用时报错不静默", "git status 执行失败" in (r.stdout + r.stderr),
              f"输出：{(r.stdout + r.stderr)[-300:]}")

        # A10 未跟踪状态的桥接目录不得误报
        # 此时 .cursor/ 在 git 眼里还是「未跟踪目录」，默认会折叠成 "?? .cursor/"，
        # 精确白名单匹配不到 → 误报 2 个未提交。这是 -uall 存在的唯一理由，
        # 必须在 commit 之前测，否则桥接文件变成已跟踪就再也测不到。
        out = script("pc_status.py", str(repo)).stdout
        check("A10 init 未提交时也不误报", dirty_count(out) == 0,
              f"实际 {dirty_count(out)} 个（>0 = 未跟踪目录折叠没处理）；输出：{out[-400:]}",
              evidence=f"dirty={dirty_count(out)}")

        git(repo, "add", "-A")
        git(repo, "commit", "-qm", "chore: handoff")
        sync_anchor(repo)

        # A3 init 后体检不得误报未提交
        out = script("pc_status.py", str(repo)).stdout
        check("A3 init 后不误报「有未提交改动」", dirty_count(out) == 0,
              f"误报 {dirty_count(out)} 个；输出片段：{out[-400:]}",
              evidence=f"dirty={dirty_count(out)}")
        check("A3 init 后无 HIGH", "[HIGH]" not in out,
              "；".join(l for l in out.splitlines() if "[HIGH]" in l))
        # 收尾把 STATE.json 提交上去，HEAD 必然比记录的多一个提交。
        # 若这唯一提交只动了记忆层，必须降为 OK，否则每次收尾都留一条 MED。
        check("A3 锚点自指不报「提交不一致」", "提交不一致" not in out,
              "；".join(l for l in out.splitlines() if "提交不一致" in l)
              or "每次收尾都会留一条无法消除的 MED",
              evidence="已提交代码未变，锚点滞后" if "已提交代码未变，锚点滞后" in out else "")
        strict = script("pc_status.py", str(repo), "--strict")
        check("A3 模板未填时 --strict 退出 0", strict.returncode == 0,
              f"退出码 {strict.returncode}")

        # A3b 连续几轮「只改记忆层并提交」仍不该报漂移
        # 锚点滞后是收尾的必然结果，不是错。按提交数判断会一路累加成 MED 噪音。
        for i in (1, 2):
            sj = hd / "STATE.json"
            data = json.loads(sj.read_text(encoding="utf-8"))
            data.setdefault("notes", []).append(f"round{i}")
            sj.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
            git(repo, "add", "-A")
            git(repo, "commit", "-qm", f"chore: round{i}")
        out = script("pc_status.py", str(repo)).stdout
        check("A3b 连续两轮记忆层提交不报漂移", "提交不一致" not in out,
              "；".join(l for l in out.splitlines() if "提交不一致" in l)
              or "锚点按提交数判定，收尾次数越多漂移越重",
              evidence="已提交代码未变，锚点滞后" if "已提交代码未变，锚点滞后" in out else "")

        # A4 改业务代码 → 计数准确
        (repo / "src" / "main.js").write_text("export default 2\n", encoding="utf-8")
        out = script("pc_status.py", str(repo)).stdout
        check("A4 改 1 个业务文件 → 计 1", dirty_count(out) == 1,
              f"实际 {dirty_count(out)}；输出：{out[-400:]}",
              evidence=f"dirty={dirty_count(out)}")
        git(repo, "checkout", "--", "src/main.js")

        # A5 改 CI 配置 → 必须计入（回归：.github/ 曾整包豁免）
        # .editorconfig 字母序在 .github 之前，占住 porcelain 首行，
        # 这样 CI 那行不会因 strip 意外「获救」，能单独暴露整包豁免问题。
        ci = repo / ".github" / "workflows" / "ci.yml"
        ec = repo / ".editorconfig"
        ci.write_text(ci.read_text(encoding="utf-8") + "  # tweak\n", encoding="utf-8")
        ec.write_text(ec.read_text(encoding="utf-8") + "# tweak\n", encoding="utf-8")
        out = script("pc_status.py", str(repo)).stdout
        check("A5 改 CI 配置 + 普通配置 → 计 2（CI 不被豁免）",
              dirty_count(out) == 2,
              f"实际 {dirty_count(out)}（1 = 白名单把 CI 吞了）；输出：{out[-500:]}",
              evidence=f"dirty={dirty_count(out)}")
        git(repo, "checkout", "--", ".github/workflows/ci.yml")
        ec.write_text("root = true\n", encoding="utf-8")

        # A6 只改桥接文件 → 不算脏，但有 OK 提示
        f = repo / ".cursor/rules/muyun-handoff.mdc"
        f.write_text(f.read_text(encoding="utf-8") + "\n<!-- touch -->\n", encoding="utf-8")
        out = script("pc_status.py", str(repo)).stdout
        check("A6 只改桥接文件 → 不计脏", dirty_count(out) == 0,
              f"实际 {dirty_count(out)}；输出：{out[-400:]}",
              evidence=f"dirty={dirty_count(out)}")
        check("A6 桥接变更给出 OK 提示", "记忆层/桥接文件有更新" in out,
              "体检没有说明这处改动是什么")
        git(repo, "checkout", "--", ".cursor/rules/muyun-handoff.mdc")

        # A7 二次 init 不覆盖决策类文件
        dec = hd / "DECISIONS.md"
        marker = "\n<!-- selftest-marker -->\n"
        dec.write_text(dec.read_text(encoding="utf-8") + marker, encoding="utf-8")
        r = script("pc_init.py", str(repo), "--force")
        check("A7 --force 不覆盖 DECISIONS", marker in dec.read_text(encoding="utf-8"),
              "--force 冲掉了决策记录，用户会丢历史")
        check("A7 受保护文件有提示", "🔒" in r.stdout or "受保护" in r.stdout,
              "静默跳过，用户不知道发生了什么")

        # A8 进度报告可跑
        r = script("pc_status.py", str(repo), "--report")
        check("A8 --report 正常输出", r.returncode == 0 and "## 进度" in r.stdout,
              f"退出码 {r.returncode}；{(r.stderr or '')[-300:]}")

        # A9 路径不存在时明确报错
        r = script("pc_status.py", str(base / "nope"))
        check("A9 不存在路径 exit 2", r.returncode == 2 and "不存在" in (r.stdout + r.stderr),
              f"退出码 {r.returncode}")

        # A11 锚点为空必须明说（回归：重构时整块删掉过这条分支）
        # 真实路径：git init 后还没提交就跑了 init，STATE.json.git.commit 落空成 ""。
        r2 = base / "no_anchor"
        (r2 / "src").mkdir(parents=True)
        (r2 / "package.json").write_text('{"name":"no-anchor"}', encoding="utf-8")
        (r2 / "src" / "a.js").write_text("1\n", encoding="utf-8")
        git(r2, "init", "-q")
        script("pc_init.py", str(r2), "--bridge", "all")
        anchor = ""
        try:
            anchor = (json.loads((r2 / ".handoff" / "STATE.json")
                                 .read_text(encoding="utf-8"))
                      .get("git", {}).get("commit") or "")
        except Exception:
            pass
        git(r2, "add", "-A")
        git(r2, "commit", "-qm", "init")
        out = script("pc_status.py", str(r2)).stdout
        check("A11 锚点为空必须报「无基线提交」", "无基线提交" in out,
              f"锚点={anchor!r} 时漂移检测全线失效却无提示；输出：{out[-400:]}")
        check("A11 且给出可填的 HEAD", "填入当前 HEAD" in out,
              "报了问题但没告诉用户填什么")

        # A12 历史被改写（squash/orphan）必须单独归类
        # 不能靠 rev-list --count：改写后它照样返回数字，会误报成「只提交了 1 次」。
        r3 = base / "rewrite"
        (r3 / "src").mkdir(parents=True)
        (r3 / "package.json").write_text('{"name":"rewrite"}', encoding="utf-8")
        (r3 / "src" / "a.js").write_text("1\n", encoding="utf-8")
        git(r3, "init", "-q")
        git(r3, "add", "-A")
        git(r3, "commit", "-qm", "init")
        script("pc_init.py", str(r3), "--bridge", "all")
        h3 = git(r3, "rev-parse", "--short", "HEAD").stdout.strip()
        sj3 = r3 / ".handoff" / "STATE.json"
        d3 = json.loads(sj3.read_text(encoding="utf-8"))
        d3["git"]["commit"] = h3
        sj3.write_text(json.dumps(d3, ensure_ascii=False, indent=2), encoding="utf-8")
        git(r3, "add", "-A")
        git(r3, "commit", "-qm", "chore: handoff")
        git(r3, "checkout", "-q", "--orphan", "fresh")
        git(r3, "add", "-A")
        git(r3, "commit", "-qm", "rewrite history")
        out = script("pc_status.py", str(r3)).stdout
        check("A12 历史被改写单独归类", "历史被改写" in out and "提交不一致" not in out,
              f"输出：{out[-400:]}")

        if args.soak:
            sr = base / "soak"
            (sr / "src").mkdir(parents=True)
            (sr / "package.json").write_text(json.dumps({
                "name": "soak", "scripts": {"dev": "vite", "build": "vite build"},
            }), encoding="utf-8")
            (sr / "src" / "main.js").write_text("export default 1\n", encoding="utf-8")
            git(sr, "init", "-q")
            git(sr, "add", "-A")
            git(sr, "commit", "-qm", "init")
            script("pc_init.py", str(sr), "--bridge", "all")
            # 模拟接手后把模板填完：占位符与 health 是两条常驻 MED，不清掉测不出噪音
            for f in (sr / ".handoff").glob("*.md"):
                f.write_text(f.read_text(encoding="utf-8").replace("❓", "✅"),
                             encoding="utf-8")
            sj = sr / ".handoff" / "STATE.json"
            d = json.loads(sj.read_text(encoding="utf-8"))
            d["health"] = {k: "ok" for k in ("install", "build", "test", "run")}
            d.setdefault("git", {})["dirty"] = False
            sj.write_text(json.dumps(d, ensure_ascii=False, indent=2), encoding="utf-8")
            git(sr, "add", "-A")
            git(sr, "commit", "-qm", "chore: handoff")
            rows = soak(sr, args.soak)
            print("\n## soak：每轮收尾后的告警数")
            print("  轮次  MED  HIGH")
            for i, med, high in rows:
                print(f"  {i:>4}  {med:>3}  {high:>4}")
            first, last = rows[0][1], rows[-1][1]
            check(f"A15 连续 {args.soak} 轮收尾 MED 不累积", last <= first,
                  f"第 1 轮 {first} 条 → 第 {args.soak} 轮 {last} 条，收尾在制造噪音")
            check(f"A15 {args.soak} 轮内无 HIGH", all(h == 0 for _, _, h in rows),
                  "；".join(f"第 {i} 轮 {h} 条" for i, _, h in rows if h))

    finally:
        if args.keep:
            print(f"\n临时目录保留：{base}")
        else:
            shutil.rmtree(base, ignore_errors=True)
            for junk in HERE.glob("__pycache__"):
                shutil.rmtree(junk, ignore_errors=True)

    failed = [n for n, ok, _ in RESULTS if not ok]
    print("-" * 46)
    print(f"通过 {len(RESULTS) - len(failed)}/{len(RESULTS)}"
          + ("" if not failed else f"｜失败：{'、'.join(failed)}"))
    if failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
