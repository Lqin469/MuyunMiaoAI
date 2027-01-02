# 编码约定

## 语言与风格

| 项 | 值 |
|---|---|
| 缩进 | 4 空格 |
| 注释 | 关键行中文注释，解释「为什么」 |
| 命名 | 文件 PascalCase；Composable PascalCase；函数 camelCase 动词开头；常量 UPPER_SNAKE_CASE |
| 包名 | `com.muyun.miao`，子包 `core.model / core.data / core.ai / core.ui / ui` |
| 主题取色 | 只能经 `MiaoColors.current`，不硬编码与主题冲突的色值（白字/白玻璃除外） |

## 技术栈约束

- 单模块 `:app`；Kotlin 2.1.20 + Compose BOM 2026.05.00 + Material3
- 无 Hilt / Room / 注解处理器；状态用 ViewModel + StateFlow
- 持久化只用 DataStore JSON（`MiaoStore`）
- 网络只用 OkHttp 5.1.0（`CloudChatService`）
- 图标只用 material-icons-core 或 `MiaoIcons.kt` 自绘
- 依赖版本以 `gradle/libs.versions.toml` 为准，新增依赖须确认离线缓存可用

## 融合约定

- 不复制原沐云杪AI 任何代码（只参考 `docs/` 设计文档）
- 参考源码位置（本工程之外，只读）：Aiqyll `F:\AIzyqu\AIgzqu\13-Qyaill`（源码在 `f源码\13-Qyaill源码工作树`）；dsh-Go `F:\AIzyqu\github项目源码\dsh-Go`
- dsh-Go（AGPL-3.0）只参考数值/曲线，不复制 `.dart` 代码
- Aiqyll（GPL-3.0）移植文件顶部保留 SPDX + Source + Modified 注释块，并登记 `FUSION/PROVENANCE.md`
- 动效时长/曲线统一走 `MiaoMotion`，不散落魔法数字

## 提交

- 提交格式：`feat|fix|refactor|docs|chore(scope): 说明`
- 提交前必跑 `:app:compileDebugKotlin --offline`；发版再跑 `:app:assembleDebug`
- 禁止提交 `local.properties`、`build/`、真实 API Key

## 发布（每次开发完成必做）

- **每次开发完成都必须上传 GitHub**：使用 `bash scripts/push_github.sh "说明"`（内部 `git add -A` 暂存全部非忽略变更 + push + 校验远端 main 与本地 HEAD 一致 + 检查工作区无遗留未提交内容），不要只选择性 add 少数文件导致开发文档/记忆日志等更新漏传；`git push origin main` 仅作为备用
- 发布测试版 Release：`gh release create v<版本> <APK> --target main --prerelease`，标题「沐云杪AI v<版本>（测试版）」，**仅单个 APK 资产** `MuyunMiaoAI-v<版本>-test.apk`
- 归档时测试版留 1 换新：删除上一测试版 Release 与 tag（`gh release delete <旧tag> --yes --cleanup-tag`），本地测试包同步替换
- 上传前先复制为纯 ASCII 文件名（如 `/tmp/MuyunMiaoAI-v<版本>-test.apk`），避免中文路径上传后资产名被截断
- **Release Notes 必须同步更新**（用户 2027-01-01 要求）：每次更新 APK 后必须一起写入/更新 Release Notes，写清本次更新内容（新增 / 修复 / 优化 / 已知问题）。统一用 `bash scripts/release_github.sh <版本> <APK路径> docs/发布说明.md <旧版本tag>`（内部 `gh release create/edit --notes-file`，禁止空发布说明）；发布前先更新 `docs/发布说明.md`
- 开发进展、完成度、后续计划、真机验证清单统一维护在 `docs/开发进展与计划.md`（旧的分版本计划/验证清单/待开发文档不再单独保留）
- **台账删除规则（用户 2027-01-02 要求）**：`docs/Bug记录与修复.md` 与 `docs/待开发功能清单.md` 只保留未解决/未完成内容——修复完成并验证通过后**删除对应条目**（过程记入 `docs/开发日志.md`）；没有十足把握、可能再次出现（未真机验证/根因未确认）的 Bug 保留在「待真机复验」区，写清复验方式；编号只增不复用

## 禁止事项

- [ ] 不要修改 `applicationId`（`com.muyun.miao`）与包名
- [ ] 不要引入原沐云杪AI 源码或 dsh-Go 代码
- [ ] 不要提交任何 API Key / 凭据
- [ ] 不要在 `GlassCard` 之外打乱 shadow→clip→background→border 顺序
- [ ] 不要用纯黑作为正文前景（最深 `#1E232E`）
- [ ] 不要在离线环境新增未缓存依赖（先确认 Gradle 缓存）
- [ ] 不要跳过构建直接把功能标 done
