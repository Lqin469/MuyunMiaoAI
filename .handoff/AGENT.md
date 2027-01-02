# 给 AI 的入口（先读这里，30 秒）

> 本项目由 `muyun-handoff` 维护。**改完代码必须回来更新 STATE.md 与 FEATURES.md**，否则下一个 AI 会断片。

## 1. 这是什么

✅ 沐云杪AI（全新重写版）：Android Kotlin + Compose 个人 AI 笔记应用，含首页 / 笔记 / 待办 / 云端多供应商对话 / 主题外观。2026-12-15 在 `F:\AIzyqu\沐云杪AI` 从零创建，**不含原沐云杪AI 任何代码**。

## 2. 现在在哪

读 [STATE.md](STATE.md) 第 1 节「当前」。

## 3. 怎么跑

快速初始化（先跑这个，缺什么会明确提示并可 `--download` 从镜像补齐）：

```bash
bash scripts/bootstrap.sh --check --skip-build   # 检查资源/JDK/Gradle/SDK/模型目录
bash scripts/bootstrap.sh                        # 检查并编译验证（详见 docs/DEV_SETUP.md）
```

手动构建：

```bash
cd "F:/AIzyqu/沐云杪AI"
JAVA_HOME="C:/Users/admin/.jdks/jbr-17.0.14" \
  "C:/Users/admin/.gradle/wrapper/dists/gradle-8.14-all/8mguqc37c200i71ledpgw8n5m/gradle-8.14/bin/gradle" \
  :app:assembleDebug --offline -Pandroid.overridePathCheck=true --console=plain
```

- 只验编译：把 `:app:assembleDebug` 换成 `:app:compileDebugKotlin`
- 产物：`app/build/outputs/apk/debug/app-debug.apk`；归档 `e开发产物/测试版/a沐云杪AI-v<版本>-<日期>测试版.apk`

## 4. 改代码前必读

| 文件 | 什么时候读 |
|---|---|
| [CONVENTIONS.md](CONVENTIONS.md) | 每次动手前，尤其末尾「禁止事项」 |
| `../docs/Bug记录与修复.md` | 每次动手前：只含待修复/待复验 Bug；修复验证后删除条目 |
| `../docs/待开发功能清单.md` | 每次动手前：领取功能开发并先搜最新技术 |
| [MAP.md](MAP.md) | 不知道改哪个文件时 |
| [DECISIONS.md](DECISIONS.md) | 想推翻既有设计前 |
| [FEATURES.md](FEATURES.md) | 想知道做到哪了 |
| `../docs/UI设计规范.md` | 改 UI / 动效时 |
| `../FUSION/PROVENANCE.md` | 引入外部代码前 |

## 5. 事实可信度标记

`✅` 已核实 ｜ `待确认` 待确认 ｜ `⚠️` 与代码冲突

## 6. 收尾（强制）

1. 更新 `STATE.json`：git、now、next、blockers、health、updated_by
2. 更新 `STATE.md`：这轮做了什么、为什么、怎么验证的
3. **文档瘦身**：`docs/Bug记录与修复.md` 删除已修复且验证通过的条目、`docs/待开发功能清单.md` 删除已完成条目（没把握/未真机验证的保留并标复验方式）
3. 更新 `FEATURES.md`：状态迁移带证据路径
4. 更新 `docs/开发日志.md`、`docs/功能日志.md`、`docs/开发过程恢复.md`
5. `git commit`
6. **上传 GitHub（每次开发完成必做）**：`git push origin main` + 发布测试版 Release（单 APK 资产 `MuyunMiaoAI-v<版本>-test.apk`，清理上一测试版 Release/tag）
