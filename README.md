# 沐云杪AI · MuyunMiaoAI（全新重写版）

一个安静、克制的 Android 个人 AI 笔记应用：**笔记 + 待办 + 多供应商云端对话 + 主题外观**。
本工程位于 `F:\AIzyqu\沐云杪AI`，是 2026-12-15 从零开始的全新实现：**不包含原沐云杪AI 的任何代码**，仅沿用其界面设计语言与功能定位；动效与页面转场参考 dsh-Go 与 Aiqyll；多供应商协议实现参考 Aiqyll（GPL-3.0，文件头已标注来源）。

> 当前版本：**v0.3.02（测试版，versionCode 107）** — Release：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.3.02 （单 APK 资产 `MuyunMiaoAI-v0.3.02-test.apk`）
未经用户明确“更新成正式版”前一律按测试版归档发布。

## 功能

- **顶部导航**：汉堡菜单 + [常规 | AI·N] 页面分段 + 最右侧单胶囊「● 云端 / ● 本地」（点击打开当前会话模型弹层：模型/思考强度/供应商配置 API；长按切换引擎）；启动恢复上次退出页面（首次默认 AI）
- **侧边抽屉**：来过 N 天、新对话左侧层叠键（展开更多功能：常规首页/知识库/待办/清空全部会话）、搜索对话、快捷胶囊（知识库/记忆库/待办）、文件夹筛选胶囊、扁平会话列表（置顶优先，长按弹出置顶/多选/移动文件夹/绑定目录/重命名/复制全文/删除菜单；多选支持全选/移动/批量删除）、底部仅设置入口；点击遮罩任意处关闭
- **常规首页**：Hero 卡（新建笔记/问 AI）、统计卡片、快捷入口（待办清单/问 AI/全部笔记）；待办与笔记也可直接内联添加/勾选/点开编辑
- **笔记与知识库**：两套完全独立的数据（`notes_json` / `knowledge_json`）；笔记供常规页快速记录，知识库单独入口并注入对话系统提示；新建 / 编辑 / 删除 / 置顶，标签分组、搜索、相对时间
- **使用统计**（原用量统计）：Token、金额、AI 使用时间与应用使用时间按 今天 / 昨天 / 本月 / 上月 / 全部 筛选，含每日 AI 使用时间与「每日使用应用时间」（应用前台实际时长 + 占比条）
- **待办**：添加 / 勾选 / 删除、筛选、进度环、清理已完成
- **内置开发沙盒（Mychangwu）**：启动自动创建 `/storage/emulated/0/Mychangwu`（应用/代码/文档/图片/数据/其他，无权限时引导授权并暂存应用目录）；AI 在对话中调用内置沙盒工具写文件/建目录/运行 HTML 应用，成品自动分类保存在 Mychangwu，可在「开发沙盒」页与对话交付卡片中直接预览（HTML 在 WebView 运行）
- **手机控制**：支持无障碍 / Shizuku / Root 权限检测与模式切换；AI 可直接调用 phone_* 工具读取手机共享存储文件、打开应用、执行返回/主页/最近任务/通知栏与 Shell（设置 → 手机控制）
- **内置浏览器 / 终端 / 酒馆 / 子代理**：WebView 内置浏览器（AI browse 可打开网页、读取正文）；Alpine 容器终端（PRoot 真实 Linux，工作区 /root/workspace）；酒馆角色卡扮演；子代理 researcher/coder/reviewer/writer 独立完成任务并交回结果
- **通知与灵动岛 / 后台运行 / 悬浮球 / 防烧屏**：通知设置页（允许通知、完成/出错/确认/提问提醒、实时活动）；执行时顶部灵动岛显示字数与耗时；后台运行前台保活服务、可拖动悬浮球、防烧屏移动像素；输入框 @ 或 @ 按钮可引用 Mychangwu 文件与历史对话；「全部功能」网格页汇总所有入口；数据管理升级为「存储空间分析与清理」
- **对话**：多会话历史、流式回复、思考/使用技能/工具调用/交付文件 dsh-Go 风格行与卡片、更紧凑的圆角方形气泡、停止生成；右上方自适应宽度余额气泡（只显示 ¥ 符号，本轮消耗红字并入）+ 原图透明底大肥鱼桌宠（背后透明容器改矮 90dp）；**输入框与 Aiqyll 视频同款通透悬浮卡片**（20dp 圆角、76% 半透明 surface、1dp 描边、无投影，消息从背后直接透出；无渐变蒙版/多余容器）；右侧按钮 [灯泡优化][＋附件][发送素圆键]；输入满 150 字在发送键正上方出现同尺寸对齐的全屏输入按钮；点击云端胶囊可为当前会话选择模型、思考强度与供应商配置/API；顶部栏为透明磨砂 + 实时模糊背景
- **云端协议**：OpenAI 兼容 / Anthropic Claude / Google Gemini，支持拉取模型列表
- **外观**：浅色 / 深色 / 跟随系统 + 6 套配色与自定义主色；**自定义背景图**（选图、启用/更换/移除、模糊、缩放、水平/垂直取景、提亮/压暗、自动保证文字清晰，全应用铺底 + 实时预览，参考 dsh-Go 壁纸）
- **本地模型参数**：模型文件、CPU/GPU、线程数、上下文长度、最大输出、温度、Top-P（本地引擎接入前仅保存配置）
- **插件/skills**：插件与 Skills 严格分开——手动新建归「插件」，导入的 SKILL/文件/ZIP/文件夹合并为一个归「Skills」；添加从底部弹出；启用后注入对话系统提示
- **MCP 服务**：全局/项目两种作用域；连接测试、工具清单缓存；编辑页「配置 / 工具」双标签，工具页带搜索与单个工具独立开关；对话内支持工具调用标记执行与自动续写
- **数据**：DataStore 本地持久化（JSON），无数据库、无 DI 框架

## v0.3.02 执行体验与审批安全补全
- **重试与换 Key 瞬时状态**：云端流式在未产出内容前对 429/5xx/超时/网络中断/空响应按 0.5s→1s 退避重试最多 2 次；多 Key 切换与重试过程以瞬时状态行展示（仅内存，轮结束消失）。
- **思考耗时**：推理增量首/末时间戳计时，正文开始即停表，思考折叠行显示「思考 X.X 秒」。
- **审批面板升级**：三键「拒绝 / 始终允许（前缀）/ 允许一次」；非硬闸门按前缀记忆（命令=程序名+子命令、`device_ui:<action>`、MCP=工具名），硬闸门不提供始终允许；列表滚动时审批卡淡化至 0.4。
- **展开态持久化**：工具行展开状态接入 `exec_overrides_v1`，跨重组/旋转/重启保留。
- **上下文压缩提示**：`ContextWindowPolicy` 实际折叠早期历史时显示压缩瞬时行。

## v0.3.00 模块化 Agent Harness（按 `开发文档/` 实现）
- **AI 功能模块**：声明式 `manifest.json` + 容器脚本/官方 Handler + `SHA256SUMS` 校验 + 受管目录 + 安装/启用/停用/卸载（60 秒撤销窗口）/健康探测/审计；内置官方逆向分析模块 `official_reverse`（16 工具）与 `LOCAL_DEV` 模板。
- **运行时工具注册**：`mod__<pkg>__<tool>` 按 pkg 字典序稳定进入原生 function calling；内置 32 工具由 `BuiltinDescriptors` 单一事实源派生。
- **安全闸门**：模块工具与高危动作硬闸门（`AskMode.NONE` 不可关闭、不提供「不再询问」）；命令级 DENY/ASK/ALLOW；设备文件统一路径闸门与文件夹授权单；下载后执行链 DENY。
- **设置入口**：设置 →「AI 功能模块」「设备连接与本地文件」。
- **纯逻辑内核**：`AgentLoopRunner`（步数/墙钟/模块调用预算、打转检测）、`ToolBatchScheduler` + `PathLockTable`、执行展示 reducer/差异摘要、全自动 Run/Segment 状态机与验收门（单测覆盖）。

## 动效与界面

- 界面口径：晨雾浅色底、白玻璃卡片、28 圆角、36 键、4 的倍数间距、主题渐变主色
- 动效令牌（`core/ui/Motion.kt`）：90 / 160 / 240 / 280ms 四档，`cubic-bezier(.65,0,.35,1)` 与强调缓动
- 页面转场：`AnimatedContent` 滑动 + 缩放 + 淡入淡出；底部导航胶囊指示；输入条开合 280ms、36dp 键、四态发送键、上下文环
- 数值参考 dsh-Go 公开动效常量与 Aiqyll 交互节奏，代码为独立实现（dsh-Go 为 AGPL-3.0，**未复制任何 Dart 代码**）

## AI / 开发者快速初始化（v0.1.50）

拉取仓库后无需手工回忆环境配置，直接运行：

```bash
bash scripts/bootstrap.sh            # 检查 + 自动编译验证；缺项会给出镜像/修复提示
bash scripts/bootstrap.sh --download # 缺失时从国内镜像自动下载（带重试/断点续传）
```

Windows 原生脚本见 `scripts/bootstrap.ps1`。所有环境配置、依赖清单、镜像、模型/资源下载配置已在仓库内统一维护：`dev-env.json`、`scripts/bootstrap.sh`、`scripts/bootstrap.ps1`、`app/src/main/assets/config/model_sources.json`、`app/src/main/assets/models.json`；详细说明见 [`docs/DEV_SETUP.md`](docs/DEV_SETUP.md)。模型元数据支持多源（models.dev → jsDelivr → GitHub Raw）重试刷新，失败自动回退磁盘缓存与 APK 内置目录；Gradle 仓库已配置阿里云镜像优先、官方源兜底。

## 构建（本机已验证）

```bash
cd "F:/AIzyqu/沐云杪AI"
JAVA_HOME="C:/Users/admin/.jdks/jbr-17.0.14" \
"C:/Users/admin/.gradle/wrapper/dists/gradle-8.14-all/8mguqc37c200i71ledpgw8n5m/gradle-8.14/bin/gradle" \
  :app:assembleDebug --offline -Pandroid.overridePathCheck=true --console=plain
```

- JDK 17（`jbr-17.0.14`）+ Gradle 8.14 + AGP 8.9.2 + Kotlin 2.1.20 + Compose BOM 2026.05.00
- 临时使用 5.1.0 之外无额外网络依赖；APK 输出 `app/build/outputs/apk/debug/app-debug.apk`
- 归档：`e开发产物/测试版/a沐云杪AI-v0.1.26-20261217测试版.apk`
- GitHub Release：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.26 （测试版预发布，资产 `MuyunMiaoAI-v0.1.26-test.apk`；每次开发完成都须上传 GitHub 并替换旧测试版）

## 目录

| 路径 | 说明 |
|---|---|
| `app/src/main/java/com/muyun/miao/` | 全部 Kotlin 源码 |
| `docs/` | 开发日志、功能日志、UI 设计规范、开发过程恢复 |
| `.handoff/` | AI 交接记忆层（STATE / FEATURES / MAP / DECISIONS 等） |
| `FUSION/` | 融合来源与许可说明 |
| `e开发产物/测试版/` | 测试版 APK 归档 |

## 许可

GPL-3.0（见 `LICENSE`）。多供应商协议设计参考 Aiqyll（GPL-3.0）；dsh-Go（AGPL-3.0）仅作界面、动效数值与壁纸/输入框交互设计参考，Compose 代码独立重写，不含其代码；桌宠位图素材来自用户提供图片。
