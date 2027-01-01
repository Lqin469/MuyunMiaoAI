# 项目长期记忆（沐云杪AI）

## 协作硬规则

- **每次开发完成都必须上传 GitHub**（用户 2026-12-16 要求）：完成代码与文档后执行 `git push origin main`，并在 `Lqin469/MuyunMiaoAI` 发布/更新测试版 Release：仅保留单个 APK 资产 `MuyunMiaoAI-v<版本>-test.apk`（来源 `e开发产物/测试版/a沐云杪AI-v<版本>-<日期>测试版.apk`），同时删除上一测试版 Release 与 tag；Release 用 Pre-release，标题「沐云杪AI v<版本>（测试版）」。
- 版本号：小更新 +0.01、大版本 +0.1、重大 +1；versionCode 每次构建 +1。
- 收尾必做：compileDebugKotlin → assembleDebug → 归档测试 APK（替换旧测试包）→ 更新 `.handoff/` 与 `docs/` → git commit → push + GitHub Release。
- 长期事实与交接以 `.handoff/STATE.md` / `STATE.json` / `FEATURES.md` / `MAP.md` 为准。

## 每次开发会话固定流程（用户 2027-01-02 要求）

- **开发前必读** `docs/Bug记录与修复.md`（Bug 台账）+ `docs/待开发功能清单.md`（进度看板），按优先级领取 **1–3 项** Bug 修复或功能开发；**复杂任务只做 1 项**。
- 动手前**全网搜索最新最稳定的技术方案**（官方文档优先），选型写进对应条目「技术参考」。
- 完成后回写两个文档状态 + `.handoff/STATE.*`，再按上方硬规则 push + Release。
- Bug 台账现有 B1–B12（2027-01-02 全面分析发现，均待修复）；安全类 B10（执行闸门未接线）/B11（命令白名单含 rm/bash 需裁决）优先。
