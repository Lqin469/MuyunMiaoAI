#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
pc_scan.py — 项目指纹扫描器

用途：在把整个仓库塞进上下文之前，先用结构化摘要建立认知。
      输出人类可读摘要（stdout）与机器可读 JSON（--json 指定路径）。

用法：
    python3 pc_scan.py <项目目录>
    python3 pc_scan.py <项目目录> --json /tmp/scan.json
    python3 pc_scan.py <项目目录> --quiet        # 只写 JSON
"""

import argparse
import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

# Windows 控制台默认 GBK，中文输出会直接抛 UnicodeEncodeError
for _s in (sys.stdout, sys.stderr):
    try:
        _s.reconfigure(encoding="utf-8")
    except Exception:
        pass

SKIP_DIRS = {
    ".git", ".hg", ".svn", "node_modules", "bower_components", ".pnpm-store",
    ".venv", "venv", "env", "__pycache__", ".mypy_cache", ".pytest_cache", ".ruff_cache",
    "dist", "build", "out", "target", "bin", "obj", ".next", ".nuxt", ".svelte-kit",
    ".output", ".vercel", ".netlify", "coverage", ".nyc_output", ".turbo", ".parcel-cache",
    ".idea", ".vscode", ".history", ".cache", "tmp", "temp", "logs",
    "Pods", "Carthage", ".dart_tool", ".gradle", ".terraform",
    ".handoff", "vendor", "third_party", "third-party",
}

LANG_BY_EXT = {
    ".js": "JavaScript", ".jsx": "JavaScript", ".mjs": "JavaScript", ".cjs": "JavaScript",
    ".ts": "TypeScript", ".tsx": "TypeScript", ".mts": "TypeScript", ".cts": "TypeScript",
    ".vue": "Vue", ".svelte": "Svelte", ".astro": "Astro",
    ".py": "Python", ".pyi": "Python",
    ".go": "Go", ".rs": "Rust", ".java": "Java", ".kt": "Kotlin", ".kts": "Kotlin",
    ".scala": "Scala", ".cs": "C#", ".fs": "F#", ".vb": "VB.NET",
    ".c": "C", ".h": "C/C++ Header", ".cc": "C++", ".cpp": "C++", ".cxx": "C++", ".hpp": "C++",
    ".m": "Objective-C", ".mm": "Objective-C++", ".swift": "Swift", ".dart": "Dart",
    ".php": "PHP", ".rb": "Ruby", ".ex": "Elixir", ".exs": "Elixir", ".erl": "Erlang",
    ".lua": "Lua", ".r": "R", ".jl": "Julia", ".pl": "Perl", ".sh": "Shell", ".bash": "Shell",
    ".zsh": "Shell", ".ps1": "PowerShell", ".sql": "SQL", ".graphql": "GraphQL", ".gql": "GraphQL",
    ".css": "CSS", ".scss": "SCSS", ".sass": "Sass", ".less": "Less",
    ".html": "HTML", ".htm": "HTML", ".md": "Markdown", ".mdx": "MDX",
    ".json": "JSON", ".yaml": "YAML", ".yml": "YAML", ".toml": "TOML", ".xml": "XML",
    ".proto": "Protobuf", ".sol": "Solidity", ".tf": "Terraform",
}

CODE_LANGS = {
    "JavaScript", "TypeScript", "Vue", "Svelte", "Astro", "Python", "Go", "Rust",
    "Java", "Kotlin", "Scala", "C#", "F#", "C", "C++", "C/C++ Header", "Swift",
    "Dart", "PHP", "Ruby", "Elixir", "Erlang", "Lua", "R", "Objective-C",
}

MARKER_FILES = [
    ("package.json", "Node.js"), ("pnpm-lock.yaml", "pnpm"), ("yarn.lock", "yarn"),
    ("package-lock.json", "npm"), ("bun.lockb", "bun"),
    ("pyproject.toml", "Python"), ("setup.py", "Python"), ("requirements.txt", "pip"),
    ("Pipfile", "pipenv"), ("poetry.lock", "poetry"), ("uv.lock", "uv"),
    ("go.mod", "Go"), ("Cargo.toml", "Rust"), ("pom.xml", "Maven"),
    ("build.gradle", "Gradle"), ("build.gradle.kts", "Gradle"),
    ("composer.json", "PHP"), ("Gemfile", "Ruby"),
    ("pubspec.yaml", "Flutter"), ("CMakeLists.txt", "CMake"), ("Makefile", "Make"),
    ("Dockerfile", "Docker"), ("docker-compose.yml", "Docker Compose"),
    ("docker-compose.yaml", "Docker Compose"), (".csproj", "C#"), (".sln", "C#"),
    ("tsconfig.json", "TypeScript"), ("vite.config.ts", "Vite"), ("vite.config.js", "Vite"),
    ("next.config.js", "Next.js"), ("next.config.mjs", "Next.js"), ("next.config.ts", "Next.js"),
    ("nuxt.config.ts", "Nuxt"), ("angular.json", "Angular"), ("svelte.config.js", "SvelteKit"),
    ("tailwind.config.js", "Tailwind"), ("tailwind.config.ts", "Tailwind"),
    ("webpack.config.js", "Webpack"), ("rollup.config.js", "Rollup"), ("esbuild.config.js", "esbuild"),
    ("turbo.json", "Turborepo"), ("nx.json", "Nx"), ("lerna.json", "Lerna"),
    ("pnpm-workspace.yaml", "pnpm workspace"),
    ("jest.config.js", "Jest"), ("vitest.config.ts", "Vitest"), ("playwright.config.ts", "Playwright"),
    ("pytest.ini", "pytest"), ("tox.ini", "tox"), ("phpunit.xml", "PHPUnit"),
    ("AGENTS.md", "已有 AI 约定"), ("CLAUDE.md", "已有 AI 约定"), ("CONTRIBUTING.md", "贡献指南"),
]

FRAMEWORK_DEPS = {
    "react": "React", "react-dom": "React", "vue": "Vue", "svelte": "Svelte",
    "solid-js": "Solid", "preact": "Preact", "next": "Next.js", "nuxt": "Nuxt",
    "gatsby": "Gatsby", "astro": "Astro", "remix": "Remix", "@angular/core": "Angular",
    "express": "Express", "koa": "Koa", "fastify": "Fastify", "nest": "NestJS",
    "@nestjs/core": "NestJS", "hapi": "hapi", "electron": "Electron",
    "react-native": "React Native", "expo": "Expo", "taro": "Taro", "uni-app": "uni-app",
    "vite": "Vite", "webpack": "Webpack", "rollup": "Rollup", "esbuild": "esbuild",
    "tailwindcss": "Tailwind CSS", "styled-components": "styled-components",
    "@emotion/react": "Emotion", "sass": "Sass", "less": "Less",
    "redux": "Redux", "@reduxjs/toolkit": "Redux Toolkit", "zustand": "Zustand",
    "mobx": "MobX", "pinia": "Pinia", "vuex": "Vuex", "jotai": "Jotai", "recoil": "Recoil",
    "react-router": "React Router", "react-router-dom": "React Router", "vue-router": "Vue Router",
    "axios": "Axios", "graphql": "GraphQL", "apollo-server": "Apollo", "@apollo/client": "Apollo",
    "prisma": "Prisma", "@prisma/client": "Prisma", "typeorm": "TypeORM", "sequelize": "Sequelize",
    "mongoose": "Mongoose", "drizzle-orm": "Drizzle", "knex": "Knex",
    "jest": "Jest", "vitest": "Vitest", "mocha": "Mocha", "playwright": "Playwright",
    "@playwright/test": "Playwright", "cypress": "Cypress", "storybook": "Storybook",
    "framer-motion": "Framer Motion", "gsap": "GSAP", "three": "Three.js",
}

TEST_HINTS = {
    "jest": "Jest", "vitest": "Vitest", "mocha": "Mocha", "ava": "AVA",
    "pytest": "pytest", "phpunit": "PHPUnit", "playwright": "Playwright",
    "cypress": "Cypress", "@playwright/test": "Playwright", "testing-library": "Testing Library",
}

ENTRY_CANDIDATES = [
    "src/main.ts", "src/main.js", "src/main.tsx", "src/main.jsx", "src/index.ts",
    "src/index.js", "src/index.tsx", "src/index.jsx", "src/app.ts", "src/app.js",
    "index.ts", "index.js", "main.ts", "main.js", "main.py", "app.py", "manage.py",
    "app/page.tsx", "app/layout.tsx", "pages/index.tsx", "pages/index.vue",
    "src/App.vue", "src/App.svelte", "src/lib.rs", "src/main.rs",
    "cmd/server/main.go", "main.go", "program.cs", "Program.cs", "lib/main.dart",
    "index.php", "public/index.php", "config.ru",
]

MAX_FILES = 25000
MAX_LINE_FILES = 3000
MAX_FILE_BYTES = 1024 * 1024


def run(cmd, cwd, timeout=8):
    try:
        p = subprocess.run(cmd, cwd=str(cwd), capture_output=True, text=True,
                           timeout=timeout, encoding="utf-8", errors="replace")
        if p.returncode == 0:
            return p.stdout.rstrip()
        return ""
    except Exception:
        return ""


def find_root(start: Path) -> Path:
    p = start.resolve()
    if p.is_file():
        p = p.parent
    for cand in [p] + list(p.parents):
        if (cand / ".git").exists():
            return cand
    # 无 git 时：向上找最近的包管理标记
    for cand in [p] + list(p.parents):
        for m in ("package.json", "pyproject.toml", "go.mod", "Cargo.toml", "pom.xml", "pubspec.yaml"):
            if (cand / m).exists():
                return cand
    return p


def read_text(path: Path, limit=200_000) -> str:
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            return f.read(limit)
    except Exception:
        return ""


def count_lines(path: Path) -> int:
    try:
        if path.stat().st_size > MAX_FILE_BYTES:
            return 0
        n = 0
        with open(path, "rb") as f:
            for _ in f:
                n += 1
                if n > 200_000:
                    break
        return n
    except Exception:
        return 0


def walk_project(root: Path):
    """返回 (语言统计, 顶层结构, 关键文件, 总文件数, 警告)"""
    langs = {}
    notable = []
    warnings = []
    top_dirs = {}
    total = 0
    line_budget = MAX_LINE_FILES
    started = time.monotonic()

    for dirpath, dirnames, filenames in os.walk(root, followlinks=False):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS and not d.startswith(".")]
        depth = len(Path(dirpath).relative_to(root).parts)
        if depth > 8:
            dirnames[:] = []

        for fn in filenames:
            total += 1
            if total > MAX_FILES:
                warnings.append(f"文件数超过 {MAX_FILES}，已截断统计")
                return langs, top_dirs, notable, total, warnings
            if time.monotonic() - started > 25:
                warnings.append("扫描超过 25 秒，已截断统计")
                return langs, top_dirs, notable, total, warnings

            fp = Path(dirpath) / fn
            ext = fp.suffix.lower()

            if depth == 0:
                for marker, label in MARKER_FILES:
                    if fn == marker or (marker.startswith(".") and fn.endswith(marker)):
                        notable.append(str(fp.relative_to(root)))
            if depth == 1 and fp.parent.name in ("docs", "doc", "scripts", "tests", "test", ".github"):
                if ext in (".md", ".yml", ".yaml"):
                    pass

            lang = LANG_BY_EXT.get(ext)
            if not lang:
                continue
            rec = langs.setdefault(lang, {"files": 0, "lines": 0})
            rec["files"] += 1
            if lang in CODE_LANGS and line_budget > 0:
                rec["lines"] += count_lines(fp)
                line_budget -= 1

        if depth <= 1:
            for d in dirnames:
                if depth == 0:
                    try:
                        n = len(os.listdir(os.path.join(dirpath, d)))
                    except Exception:
                        n = 0
                    top_dirs[d] = n

    return langs, top_dirs, notable, total, warnings


def read_package_json(root: Path):
    p = root / "package.json"
    if not p.exists():
        return None, {}
    try:
        data = json.loads(read_text(p))
    except Exception:
        return None, {}
    return data, (data.get("scripts") or {})


def detect_monorepo(root: Path, pkg: dict):
    info = {}
    if (root / "pnpm-workspace.yaml").exists():
        info["tool"] = "pnpm workspace"
        txt = read_text(root / "pnpm-workspace.yaml")
        info["patterns"] = re.findall(r"-\s*['\"]?([^'\"\n]+)['\"]?", txt)[:20]
    elif (root / "turbo.json").exists():
        info["tool"] = "Turborepo"
    elif (root / "nx.json").exists():
        info["tool"] = "Nx"
    elif (root / "lerna.json").exists():
        info["tool"] = "Lerna"
    elif pkg and pkg.get("workspaces"):
        info["tool"] = "npm/yarn workspaces"
        ws = pkg["workspaces"]
        info["patterns"] = ws.get("packages", ws) if isinstance(ws, dict) else ws

    if info:
        pkgs = []
        for base in ("packages", "apps", "libs", "modules"):
            d = root / base
            if d.is_dir():
                for sub in sorted(d.iterdir()):
                    if sub.is_dir() and (sub / "package.json").exists():
                        pkgs.append(f"{base}/{sub.name}")
        info["packages"] = pkgs[:40]
    return info


def detect_python(root: Path):
    out = {}
    py = root / "pyproject.toml"
    if py.exists():
        txt = read_text(py)
        out["build_backend"] = (re.search(r'build-backend\s*=\s*"([^"]+)"', txt) or [None, ""])[1]
        out["deps"] = re.findall(r'^\s*"?([A-Za-z0-9_.\-]+)\s*[><=~!\[]', txt, re.M)[:40]
        scripts = re.findall(r"^\[project\.scripts\]\s*\n((?:[^\[]*\n)*)", txt, re.M)
        if scripts:
            out["scripts"] = dict(re.findall(r"^([A-Za-z0-9_\-]+)\s*=", scripts[0], re.M))
    req = root / "requirements.txt"
    if req.exists():
        out["requirements"] = [
            l.strip() for l in read_text(req).splitlines()
            if l.strip() and not l.strip().startswith("#")
        ][:40]
    return out


def detect_go(root: Path):
    g = root / "go.mod"
    if not g.exists():
        return {}
    txt = read_text(g)
    return {
        "module": (re.search(r"^module\s+(\S+)", txt, re.M) or [None, ""])[1],
        "go": (re.search(r"^go\s+(\S+)", txt, re.M) or [None, ""])[1],
        "deps": re.findall(r"^\t(\S+)\s+v", txt, re.M)[:40],
    }


def detect_rust(root: Path):
    c = root / "Cargo.toml"
    if not c.exists():
        return {}
    txt = read_text(c)
    return {
        "name": (re.search(r'^name\s*=\s*"([^"]+)"', txt, re.M) or [None, ""])[1],
        "edition": (re.search(r'^edition\s*=\s*"([^"]+)"', txt, re.M) or [None, ""])[1],
    }


def detect_make(root: Path):
    mk = root / "Makefile"
    if not mk.exists():
        return []
    txt = read_text(mk)
    return [t for t in re.findall(r"^([A-Za-z0-9_.\-]+):(?!=)", txt, re.M)
            if t not in ("PHONY", ".PHONY")][:25]


def git_info(root: Path):
    if not (root / ".git").exists():
        return {"is_repo": False}
    info = {"is_repo": True}
    info["branch"] = run(["git", "rev-parse", "--abbrev-ref", "HEAD"], root)
    info["commit"] = run(["git", "rev-parse", "--short", "HEAD"], root)
    info["commit_date"] = run(["git", "log", "-1", "--format=%ci"], root)
    info["remote"] = run(["git", "remote", "get-url", "origin"], root)
    dirty = run(["git", "-c", "core.quotepath=false",
                 "status", "--porcelain", "-uall"], root)
    info["dirty_files"] = len([l for l in dirty.splitlines() if l.strip()])
    log = run(["git", "log", "--oneline", "-15"], root)
    info["recent_commits"] = [l for l in log.splitlines() if l.strip()]
    contrib = run(["git", "shortlog", "-sn", "--no-merges", "HEAD"], root)
    info["contributors"] = [l.strip() for l in contrib.splitlines()[:5]]
    tag = run(["git", "describe", "--tags", "--abbrev=0"], root)
    info["latest_tag"] = tag
    return info


def build_commands(root, pkg_scripts, make_targets, py, go):
    cmds = {}
    pm = "npm"
    if (root / "pnpm-lock.yaml").exists() or (root / "pnpm-workspace.yaml").exists():
        pm = "pnpm"
    elif (root / "yarn.lock").exists():
        pm = "yarn"
    elif (root / "bun.lockb").exists():
        pm = "bun"

    if pkg_scripts:
        cmds["install"] = f"{pm} install"
        for key in ("dev", "start", "serve"):
            if key in pkg_scripts:
                cmds["dev"] = f"{pm} run {key}"
                break
        for key in ("build", "compile"):
            if key in pkg_scripts:
                cmds["build"] = f"{pm} run {key}"
                break
        for key in ("test", "test:unit"):
            if key in pkg_scripts:
                cmds["test"] = f"{pm} run {key}"
                break
        for key in ("lint", "eslint"):
            if key in pkg_scripts:
                cmds["lint"] = f"{pm} run {key}"
                break
        cmds["all_scripts"] = list(pkg_scripts.keys())

    if py:
        if (root / "uv.lock").exists():
            cmds.setdefault("install", "uv sync")
        elif (root / "poetry.lock").exists():
            cmds.setdefault("install", "poetry install")
        elif (root / "requirements.txt").exists():
            cmds.setdefault("install", "pip install -r requirements.txt")
        if (root / "manage.py").exists():
            cmds.setdefault("dev", "python manage.py runserver")
            cmds.setdefault("test", "python manage.py test")
        elif (root / "pytest.ini").exists() or (root / "tests").is_dir() or (root / "test").is_dir():
            cmds.setdefault("test", "pytest")

    if go:
        cmds.setdefault("install", "go mod download")
        cmds.setdefault("build", "go build ./...")
        cmds.setdefault("test", "go test ./...")
        if (root / "cmd").is_dir():
            subs = [d.name for d in (root / "cmd").iterdir() if d.is_dir()]
            if subs:
                cmds.setdefault("dev", f"go run ./cmd/{subs[0]}")

    if (root / "Cargo.toml").exists():
        cmds.setdefault("build", "cargo build")
        cmds.setdefault("test", "cargo test")
        cmds.setdefault("dev", "cargo run")

    if make_targets:
        for t in ("install", "build", "test", "run", "dev"):
            if t in make_targets:
                cmds.setdefault(t if t != "run" else "dev", f"make {t}")

    if (root / "docker-compose.yml").exists() or (root / "docker-compose.yaml").exists():
        cmds["docker"] = "docker compose up -d"
    return cmds



def scan_workspaces(root: Path, mono: dict) -> list:
    """读取 monorepo 子包的 package.json，拿到各子包的技术栈。"""
    out = []
    for rel in (mono.get("packages") or [])[:30]:
        pj = root / rel / "package.json"
        if not pj.exists():
            continue
        try:
            data = json.loads(read_text(pj))
        except Exception:
            continue
        deps = {}
        deps.update(data.get("dependencies") or {})
        deps.update(data.get("devDependencies") or {})
        fw = sorted({v for k, v in FRAMEWORK_DEPS.items() if k in deps})
        out.append({"path": rel, "name": data.get("name") or Path(rel).name,
                    "frameworks": fw, "deps": len(deps)})
    return out


def scan(root: Path) -> dict:
    pkg, pkg_scripts = read_package_json(root)
    py = detect_python(root)
    go = detect_go(root)
    rust = detect_rust(root)
    make_targets = detect_make(root)
    langs, top_dirs, notable, total, warnings = walk_project(root)

    mono = detect_monorepo(root, pkg or {})
    ws = scan_workspaces(root, mono) if mono else []

    deps_all = {}
    if pkg:
        deps_all.update(pkg.get("dependencies") or {})
        deps_all.update(pkg.get("devDependencies") or {})
    py_deps_join = " ".join(py.get("deps", []))
    tests = sorted({v for k, v in TEST_HINTS.items()
                    if k in deps_all or k in py_deps_join})
    frameworks = sorted({v for k, v in FRAMEWORK_DEPS.items()
                         if (k in deps_all or k in py_deps_join) and v not in tests}
                        | {f for w in ws for f in w["frameworks"]})

    # 包管理器：只认 lock 文件，别把 package.json 当成 npm 的证据
    pms = []
    for lock, label in (("pnpm-lock.yaml", "pnpm"), ("pnpm-workspace.yaml", "pnpm"),
                        ("yarn.lock", "yarn"), ("bun.lockb", "bun"),
                        ("package-lock.json", "npm")):
        if (root / lock).exists():
            pms.append(label)
    if pkg and not pms:
        pms = ["npm（未提交 lock 文件）"]

    entries = [e for e in ENTRY_CANDIDATES if (root / e).exists()]

    lang_list = sorted(
        ({"language": k, "code": k in CODE_LANGS, **v} for k, v in langs.items()),
        key=lambda x: -x["files"]
    )
    code_files = sum(v["files"] for k, v in langs.items() if k in CODE_LANGS)
    code_lines = sum(v["lines"] for k, v in langs.items() if k in CODE_LANGS)

    return {
        "schema": 1,
        "generated_at": datetime.now().astimezone().isoformat(timespec="seconds"),
        "root": str(root),
        "name": (pkg or {}).get("name") or go.get("module") or rust.get("name") or root.name,
        "description": (pkg or {}).get("description") or _readme_summary(root),
        "git": git_info(root),
        "stats": {"total_files": total, "code_files": code_files, "code_lines": code_lines},
        "languages": lang_list[:12],
        "package_managers": sorted(set(pms)),
        "engines": (pkg or {}).get("engines", {}),
        "frameworks": frameworks,
        "test_frameworks": tests,
        "monorepo": mono,
        "workspaces": ws,
        "commands": build_commands(root, pkg_scripts, make_targets, py, go),
        "entrypoints": entries,
        "deps": {
            "runtime": sorted((pkg or {}).get("dependencies", {}).keys())[:40],
            "dev": sorted((pkg or {}).get("devDependencies", {}).keys())[:40],
            "python": py.get("deps", [])[:30],
            "go": go.get("deps", [])[:30],
        },
        "notable_files": notable,
        "top_dirs": top_dirs,
        "warnings": warnings,
    }


def _readme_summary(root: Path) -> str:
    for n in ("README.md", "README.MD", "readme.md", "README.rst", "README.txt", "README"):
        p = root / n
        if p.exists():
            txt = read_text(p, 4000)
            for line in txt.splitlines():
                t = line.strip()
                if not t or t.startswith(("#", "![", "[!", "---", "===", "<", "|", "[![")):
                    continue
                return t[:160]
    return ""


def render_md(d: dict) -> str:
    L = []
    a = L.append
    a(f"# 项目指纹：{d['name']}")
    a("")
    if d.get("description"):
        a(f"> {d['description']}")
        a("")
    a(f"根目录：`{d['root']}`")
    a(f"生成时间：{d['generated_at']}")
    a("")

    g = d["git"]
    a("## 版本控制")
    if g.get("is_repo"):
        a(f"- 分支 `{g.get('branch')}` ｜ HEAD `{g.get('commit')}` ｜ 最后提交 {g.get('commit_date')}")
        a(f"- 远端：{g.get('remote') or '❓ 未配置 origin'}")
        a(f"- 未提交改动：{g.get('dirty_files')} 个文件")
        if g.get("latest_tag"):
            a(f"- 最近标签：{g['latest_tag']}")
        if g.get("recent_commits"):
            a("- 最近提交：")
            for c in g["recent_commits"][:10]:
                a(f"  - `{c}`")
        if g.get("contributors"):
            a(f"- 主要贡献者：{'、'.join(g['contributors'])}")
    else:
        a("- ❓ 不是 git 仓库（接手前建议先 `git init` 建立基线）")
    a("")

    s = d["stats"]
    a("## 规模")
    a(f"- 文件 {s['total_files']} ｜ 代码文件 {s['code_files']} ｜ 代码行 {s['code_lines']:,}")
    a("")
    if d["languages"]:
        a("| 语言 | 文件数 | 行数 |")
        a("|---|---|---|")
        for l in d["languages"]:
            lines_cell = f"{l['lines']:,}" if l.get("code") else "—"
            a(f"| {l['language']} | {l['files']} | {lines_cell} |")
        a("")

    a("## 技术栈")
    a(f"- 框架/库：{'、'.join(d['frameworks']) or '❓ 未识别（可能是自研或非主流栈）'}")
    a(f"- 测试：{'、'.join(d['test_frameworks']) or '❓ 未发现测试框架'}")
    if d.get("engines"):
        a(f"- 运行时要求：{d['engines']}")
    if d["monorepo"]:
        m = d["monorepo"]
        a(f"- Monorepo：{m.get('tool')}，子包 {len(m.get('packages', []))} 个")
        for w in d.get("workspaces", []):
            fw2 = "、".join(w["frameworks"]) or "—"
            a(f"  - `{w['path']}`（{w['name']}｜{fw2}｜{w['deps']} 个依赖）")
        if not d.get("workspaces"):
            for p in m.get("packages", [])[:15]:
                a(f"  - `{p}`")
    a("")

    c = d["commands"]
    a("## 可运行命令（已从配置推断，需实跑验证）")
    for k in ("install", "dev", "build", "test", "lint"):
        if c.get(k):
            a(f"- {k}：`{c[k]}`")
    if c.get("docker"):
        a(f"- docker：`{c['docker']}`")
    if c.get("all_scripts"):
        a(f"- 全部脚本：{', '.join(c['all_scripts'][:25])}")
    a("")

    if d["entrypoints"]:
        a("## 入口候选")
        for e in d["entrypoints"]:
            a(f"- `{e}`")
        a("")

    if d["deps"]["runtime"] or d["deps"]["python"]:
        a("## 主要依赖")
        a(f"- Node runtime：{', '.join(d['deps']['runtime'][:25]) or '—'}")
        if d["deps"]["python"]:
            a(f"- Python：{', '.join(d['deps']['python'][:25])}")
        if d["deps"]["go"]:
            a(f"- Go：{', '.join(d['deps']['go'][:20])}")
        a("")

    if d["top_dirs"]:
        a("## 顶层目录（文件数）")
        for k, v in sorted(d["top_dirs"].items(), key=lambda x: -x[1])[:20]:
            a(f"- `{k}/` ({v})")
        a("")

    if d["notable_files"]:
        a("## 关键文件")
        for f in d["notable_files"]:
            a(f"- `{f}`")
        a("")

    if d["warnings"]:
        a("## 扫描警告")
        for w in d["warnings"]:
            a(f"- ⚠️ {w}")
    return "\n".join(L)


def main():
    ap = argparse.ArgumentParser(description="项目指纹扫描")
    ap.add_argument("path", nargs="?", default=".", help="项目目录")
    ap.add_argument("--json", help="JSON 输出路径")
    ap.add_argument("--quiet", action="store_true", help="不打印摘要")
    args = ap.parse_args()

    start = Path(args.path).expanduser()
    if not start.exists():
        print(f"路径不存在：{start}", file=sys.stderr)
        sys.exit(2)

    root = find_root(start)
    data = scan(root)

    if args.json:
        out = Path(args.json).expanduser()
        out.parent.mkdir(parents=True, exist_ok=True)
        with open(out, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
        if not args.quiet:
            print(f"[已写入] {out}")

    if not args.quiet:
        print(render_md(data))


if __name__ == "__main__":
    main()
