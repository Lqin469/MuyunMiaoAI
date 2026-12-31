#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""架构分层依赖检查（v0.3.13）。

分层（依赖只能向下，禁止反向）：
    app root (MainActivity / MiaoViewModel)
        ↓
    ui.* (presentation)
        ↓
    core.ai / core.dev / core.module / core.device / core.net / core.data / core.skill
        ↓
    core.ui (design system) / core.model / core.util

规则：
1. core.model / core.util 是基础层：不得依赖项目内任何其它包；
2. core.data 不得依赖 core.ai / core.dev / core.device / core.module / core.ui / ui.* / app；
3. 所有 core.* 不得依赖 ui.*（core.device.overlay 为悬浮窗 Compose UI，允许依赖 core.ui）；
4. core.* 不得依赖 MiaoViewModel / MiaoUiState（Android 入口入口服务引用 MainActivity 启动 Intent 的少量文件除外）；
5. ui 根包不得依赖 ui.settings；ui.settings / ui.manual 不得反依赖 ui 根包（共享件下沉 ui.common / ui.nav / core.ui）；
6. 输出包级依赖图汇总，便于人工复核。
用法：python scripts/check_architecture.py [--graph]
"""
import os, re, sys, collections

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app", "src", "main", "java", "com", "muyun", "miao")
BASE = "com.muyun.miao"

# 允许的例外（文件相对路径 -> 原因）
ALLOW_FILE_IMPORTS = {
    # Android 通知/前台服务/悬浮窗/防烧屏入口需要通过 Intent 启动 MainActivity
    "core/device/MiaoBackgroundServices.kt": {"com.muyun.miao.MainActivity"},
    "core/device/MiaoLiveActivity.kt": {"com.muyun.miao.MainActivity"},
    "core/device/antburnin/AntiBurnInService.kt": {"com.muyun.miao.MainActivity"},
    "core/device/overlay/AgentOverlayService.kt": {"com.muyun.miao.MainActivity"},
    # 数据层备份功能需要解析工作区根目录（Mychangwu 备份落盘路径），记录为受控例外
    "core/data/BackupManager.kt": {"com.muyun.miao.core.dev.DevWorkspace"},
}
# 悬浮窗包含 Compose UI，允许依赖 core.ui 设计系统
ALLOW_PACKAGE_PREFIX = {
    "core.device.overlay": {"core.ui"},
}

def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()

def target_package(fq):
    parts = fq.split(".")
    if parts[:3] != ["com", "muyun", "miao"]:
        return None, None
    rest = parts[3:]
    pkg_parts = []
    for x in rest:
        if x[:1].isupper():
            break
        pkg_parts.append(x)
    return ".".join(pkg_parts) if pkg_parts else "<root>", fq

def collect():
    files = []
    edges = collections.defaultdict(collections.Counter)
    for dp, _, fs in os.walk(SRC):
        for f in fs:
            if not f.endswith(".kt"):
                continue
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, SRC).replace("\\", "/")
            pkg = os.path.dirname(rel).replace("/", ".") or "<root>"
            s = read(p)
            imports = []
            for m in re.finditer(r"^import\s+(com\.muyun\.miao\.[A-Za-z0-9_.]+)", s, re.M):
                t_pkg, fq = target_package(m.group(1))
                if t_pkg is not None and t_pkg != pkg:
                    imports.append((t_pkg, fq))
                    edges[pkg][t_pkg] += 1
            files.append((rel, pkg, imports))
    return files, edges

def check(files):
    errs = []
    for rel, pkg, imports in files:
        for t_pkg, fq in imports:
            allow_files = ALLOW_FILE_IMPORTS.get(rel, set())
            if fq in allow_files or fq == "com.muyun.miao.BuildConfig":
                continue
            # 1. 基础层
            if pkg in ("core.model", "core.util") and t_pkg != pkg:
                errs.append(f"{rel}: {pkg} 不应依赖 {fq}（基础层保持零项目依赖）")
            # 2. core.data 不依赖 AI/开发/模块/设备/UI/应用层
            if pkg == "core.data" and t_pkg in (
                "core.ai", "core.dev", "core.device", "core.module", "core.net",
                "core.ui", "ui", "ui.settings", "ui.common", "ui.nav", "ui.manual",
                "ui.exec", "ui.dev", "ui.workbench", "<root>",
            ):
                errs.append(f"{rel}: core.data 不应依赖 {fq}（数据层只能向下依赖 model/util）")
            # 3. core.* 不得依赖 ui.*
            if pkg.startswith("core") and not pkg.startswith("core.ui"):
                prefix = pkg.split(".")[0] + "." + pkg.split(".")[1] if "." in pkg else pkg
                allowed_prefixes = set()
                for key, vals in ALLOW_PACKAGE_PREFIX.items():
                    if pkg == key or pkg.startswith(key + "."):
                        allowed_prefixes |= vals
                if (t_pkg == "ui" or t_pkg.startswith("ui.") or t_pkg.startswith("core.ui")):
                    if not any(t_pkg == a or t_pkg.startswith(a + ".") for a in allowed_prefixes):
                        errs.append(f"{rel}: {pkg} 不应依赖展示层 {fq}")
            # 4. core.* 不得依赖应用状态/ViewModel
            if pkg.startswith("core") and t_pkg == "<root>" and fq in (
                "com.muyun.miao.MiaoViewModel",
                "com.muyun.miao.MiaoUiState",
            ):
                errs.append(f"{rel}: {pkg} 不应依赖应用层 {fq}")
            # 5. UI 子包边界
            if pkg == "ui" and t_pkg == "ui.settings":
                errs.append(f"{rel}: ui 根包不应直接依赖 ui.settings（共享件请下沉 core.ui / ui.common）")
            if pkg in ("ui.settings", "ui.manual", "ui.nav") and t_pkg == "ui":
                errs.append(f"{rel}: {pkg} 不应反向依赖 ui 根包（共享件请使用 ui.common / ui.nav / core.ui）")
    return errs

def main():
    files, edges = collect()
    errs = check(files)
    if "--graph" in sys.argv:
        print("== 包级依赖边（源 -> 目标 : 引用数）==")
        for a in sorted(edges):
            for b, c in edges[a].most_common():
                print(f"{a:22} -> {b:22} {c}")
        print()
    if errs:
        print(f"架构检查失败：{len(errs)} 条违规")
        for e in errs:
            print(" -", e)
        sys.exit(1)
    print(f"架构检查通过：{len(files)} 个 Kotlin 文件，{sum(sum(c.values()) for c in edges.values())} 条跨包引用，0 条违规")

if __name__ == "__main__":
    main()
