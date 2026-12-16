# 项目长期记忆（沐云杪AI）

## 协作硬规则

- **每次开发完成都必须上传 GitHub**（用户 2026-12-16 要求）：完成代码与文档后执行 `git push origin main`，并在 `Lqin469/MuyunMiaoAI` 发布/更新测试版 Release：仅保留单个 APK 资产 `MuyunMiaoAI-v<版本>-test.apk`（来源 `e开发产物/测试版/a沐云杪AI-v<版本>-<日期>测试版.apk`），同时删除上一测试版 Release 与 tag；Release 用 Pre-release，标题「沐云杪AI v<版本>（测试版）」。
- 版本号：小更新 +0.01、大版本 +0.1、重大 +1；versionCode 每次构建 +1。
- 收尾必做：compileDebugKotlin → assembleDebug → 归档测试 APK（替换旧测试包）→ 更新 `.handoff/` 与 `docs/` → git commit → push + GitHub Release。
- 长期事实与交接以 `.handoff/STATE.md` / `STATE.json` / `FEATURES.md` / `MAP.md` 为准。
