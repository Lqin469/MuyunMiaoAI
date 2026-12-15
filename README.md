# 沐云杪AI · MuyunMiaoAI（全新重写版）

一个安静、克制的 Android 个人 AI 笔记应用：**笔记 + 待办 + 多供应商云端对话 + 主题外观**。
本工程位于 `F:\AIzyqu\沐云杪AI`，是 2026-12-15 从零开始的全新实现：**不包含原沐云杪AI 的任何代码**，仅沿用其界面设计语言与功能定位；动效与页面转场参考 dsh-Go 与 Aiqyll；多供应商协议实现参考 Aiqyll（GPL-3.0，文件头已标注来源）。

> 当前版本：**v0.1.5（MVP，versionCode 6）** — Release：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.5
未经用户明确“更新成正式版”前一律按测试版归档发布。

## 功能

- **顶部导航**：汉堡菜单 + [常规 | AI] 双按钮分段 + ＋（新建知识/新对话）+ 右侧 AI 状态胶囊（点击进入 AI 设置；配置后显示模型 3 秒后切余额）；启动恢复上次退出页面（首次默认 AI）
- **侧边抽屉**：来过 N 天、Layers（更多功能：常规首页/知识库/待办/清空全部会话）、搜索对话、快捷胶囊（知识库/待办/记忆）、时间分组会话历史、底部云端 API 状态行 + 设置入口；点击遮罩任意处关闭
- **常规首页**：Hero 卡（新建知识/问 AI）、统计卡片、快捷入口（待办清单/问 AI/全部知识库）；待办与知识库也可直接内联添加/勾选/点开编辑
- **笔记**：新建 / 编辑 / 删除 / 置顶，标签分组、搜索、相对时间
- **待办**：添加 / 勾选 / 删除、筛选、进度环、清理已完成
- **对话**：多会话历史、流式回复、思考过程折叠（可关闭）、停止生成、上下文用量；本轮消耗红字（点击/新会话消失）；记忆功能（按使用习惯生成可微调的用户记忆）
- **云端协议**：OpenAI 兼容 / Anthropic Claude / Google Gemini，支持拉取模型列表
- **外观**：晨雾 / 松绿 / 琥珀 / 莓红 四套主题，实时切换
- **本地引擎**：预留 `LocalChatEngine` 接口，本期不引入 MNN 二进制
- **数据**：DataStore 本地持久化（JSON），无数据库、无 DI 框架

## 动效与界面

- 界面口径：晨雾浅色底、白玻璃卡片、28 圆角、36 键、4 的倍数间距、主题渐变主色
- 动效令牌（`core/ui/Motion.kt`）：90 / 160 / 240 / 280ms 四档，`cubic-bezier(.65,0,.35,1)` 与强调缓动
- 页面转场：`AnimatedContent` 滑动 + 缩放 + 淡入淡出；底部导航胶囊指示；输入条开合 280ms、36dp 键、四态发送键、上下文环
- 数值参考 dsh-Go 公开动效常量与 Aiqyll 交互节奏，代码为独立实现（dsh-Go 为 AGPL-3.0，**未复制任何 Dart 代码**）

## 构建（本机已验证）

```bash
cd "F:/AIzyqu/沐云杪AI"
JAVA_HOME="C:/Users/admin/.jdks/jbr-17.0.14" \
"C:/Users/admin/.gradle/wrapper/dists/gradle-8.14-all/8mguqc37c200i71ledpgw8n5m/gradle-8.14/bin/gradle" \
  :app:assembleDebug --offline -Pandroid.overridePathCheck=true --console=plain
```

- JDK 17（`jbr-17.0.14`）+ Gradle 8.14 + AGP 8.9.2 + Kotlin 2.1.20 + Compose BOM 2026.05.00
- 临时使用 5.1.0 之外无额外网络依赖；APK 输出 `app/build/outputs/apk/debug/app-debug.apk`
- 归档：`e开发产物/测试版/a沐云杪AI-v0.1.5-20261215测试版.apk`

## 目录

| 路径 | 说明 |
|---|---|
| `app/src/main/java/com/muyun/miao/` | 全部 Kotlin 源码 |
| `docs/` | 开发日志、功能日志、UI 设计规范、开发过程恢复 |
| `.handoff/` | AI 交接记忆层（STATE / FEATURES / MAP / DECISIONS 等） |
| `FUSION/` | 融合来源与许可说明 |
| `e开发产物/测试版/` | 测试版 APK 归档 |

## 许可

GPL-3.0（见 `LICENSE`）。多供应商协议设计参考 Aiqyll（GPL-3.0）；dsh-Go（AGPL-3.0）仅作界面与动效数值参考，不含其代码。
