# 当前状态：沐云杪AI（全新重写版）

> 机器可读版在 [STATE.json](STATE.json)。

> **v0.6.8（2027-01-02，versionCode 147）**：补齐 B58/B51 残留——① 插话等待协程按 `TurnGuard.shouldContinueSteer(steerAbortConvIds.remove(...))` 决定是否续发，停止/删除会话后放弃并清回显（不再「点了停止又自己跑」）；② 新消息走向统一为 `TurnGuard.decideIncoming`（`SteerDecision.SEND_NEW/QUEUE/STEER`）：插话等待窗口内（streaming 可能已清但 abort 标记仍在）强制排队，杜绝并发两个同会话轮次，幽灵 streaming 仍自愈；③ `reconcileStaleExecTurns()` 接入 `sendMessage`/`stopGeneration`/`ensureTurnUiStopped`（`reconcileStaleTurns` 此前只存在于单测、生产从未调用），无活跃任务的 RUNNING 轮统一收口；④ 过期轮次收尾不再停新轮次 `MiaoLiveActivity`；`finalizePending` 改局部变更标记。单测 **349/349**（+3）、架构 213 文件/1008 引用/0 违规；APK 108,601,849 字节 sha256 `a074d17178d221ecc8dee2de0f60591fabca9ed868c402f6e5e5fe8bc4b58f29`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.8-20270102测试版.apk`；B51/B58 仍待真机复验；API34 模拟器 `adb install` 成功但模拟器进程随后退出，未完成 UI 走查。
> **v0.6.7（2027-01-02，versionCode 146）**：修复前台发消息 0.1~0.2 秒立即显示「本轮执行已中断」——根因是 `ensureTurnUiStopped` 收尾无轮次归属，旧轮次迟到收尾关闭本会话全部执行轮/改写全部 pending/清 streaming/暂停 AutoRun，误杀新轮次；新增 `TurnGuard`，`activeTurnGen` 启动前登记，收尾仅处理本 turnId 与本 `aiMsgId`（过期只落地自己消息）；`finishAssistant(turnGen)` 过期合并、`finally/invokeOnCompletion` owner 守卫、steer 串行排队、幽灵 streaming/pending 自愈与 Chat 诊断日志。单测 **346/346**（+2 `TurnGuardTest`）、架构 213 文件/1007 引用/0 违规；APK 108,597,061 字节 sha256 `877e9a44713f09e96d69d2a9df65d993eeee7e1f5afc29ae5761c2d968d3b0db`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.7-20270102测试版.apk`；未真机（B58 待复验）。
> **v0.6.6（2027-01-02，versionCode 145）**：修复 MCP 工具调用一直失败（`network_security_config` 允许局域网明文 HTTP；`McpConnectionPolicy` token→Bearer、TLS 错配私网 https→http 回退、friendly/401 指引；`mcp_register` 重复注册连接失败误报成功改 `ok=anyOk`）；新增 **MCP 令牌**（`McpServer.token` 持久化、设置页输入与「已配令牌」标记、`mcp_register token`、mcp.json token/accessToken/apiKey 解析、headers 显式 Authorization 优先）；修复 **AI 添加的 MCP 删不掉**（`McpWorkspaceSync.removeFromConfig/removeFromWorkspace` 清理工作区 mcp.json、`deleteMcpServers` 墓碑+清会话、sync 过滤墓碑）+ 设置页 **长按多选批量删除**；`ToolFailureDiagnosis` 增加 MCP/device_shell/交付校验针对性归因。单测 **344/344**（+7）、架构 212 文件/1006 引用/0 违规；APK 108,588,729 字节 sha256 `2b29d668cd4b16f4506daf9962c6148901b782d516ecbd4b485458e1efeec46b`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.6-20270102测试版.apk`；未真机（B56/B57 保留待复验）。
> **v0.6.5（2027-01-02，versionCode 144）**：玻璃液态改为**无色透明 clear 玻璃**——`Theme.liquidOf` 背景中性灰阶（浅 `#F6F6F6→#ECECEC`、深 `#121212→#090909`，纯白仍纯白）、玻璃表面中性白/深灰（alpha≤0.70 → 中心 alpha=0 全清透）；`MiaoBackground` 中性明暗光晕、`LiquidGlassEnv` 位图镜像背景；`LiquidGlassRenderer` 中性 tint/移除青粉彩边/uDispersion 0.05；矢量回退、Metaball、`glassAccent`、`liquidPrimaryBrush`、`PrimaryButton`/`ConfirmActionButton`/`MiaoSwitch` 全去色（主色字/白字）；`shadowTint` 中性黑投影；输入区/状态胶囊/弹窗底板中性化。**修复**：B54 环境位图在壁纸背景/关闭玻璃时 `clear()`（避免采样过期位图与 2.5MB 常驻）；B55 `TrustTaintTracker.isExternalAttachmentPath` 排除工作区路径（`/root/workspace/`、`/mychangwu/`），工作区文件不再误标 `UNTRUSTED_FILE`。模拟器 API34 截图 53–58（浅色/深色外观、首页、聊天、输入区、提示卡），`logcat` 无 `LiquidGlass` 回退/0 FATAL；单测 **337/337**（+1）、架构 212 文件/1005 引用/0 违规；APK 108,564,533 字节 sha256 `7324c9464034215c9bad355184a0b9ce58338186ee3e48508c23b4970279977a`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.5-20270102测试版.apk`；真机未验证。
> **v0.6.4（2027-01-02，versionCode 143）**：对齐参考页 `web/liquid-glass` —— clear 玻璃中心 alpha=0 完全清透（卡片/胶囊/常规输入框，背景 1:1），边缘 SDF 折射 + RGB 色散 + 菲涅尔（`liquidCenterAlpha`/`uZoom` 分支/`centerAlphaOverride`）；新增 **液态 Tabs**（`LiquidTabs.kt`：uZoom 1.38 凸透镜 + spring 0.42 回弹，顶层文字；接入顶栏常规/AI，普通模式保留旧样式）；新增 **Metaball 按钮**（`LiquidMetaballButton.kt`：图标水滴+本体+拉丝胶囊 smin 融合，悬停/聚焦/按下 spring 合并；带 icon 的 `PrimaryButton` 自动启用，低版本回退）；**全部弹窗玻璃化**（`MiaoAlertDialog.kt` 同名兼容 AlertDialog 替换 20 文件 35 处；非液态委托 Material3，液态用 Dialog+glassSurface centerAlpha 0.82；移动数据提示卡同步玻璃）；云端胶囊玻璃化。模拟器 API34 截图 40–49（clear 卡片 / 液态 Tabs 切换 / 切换模型玻璃弹窗 / Metaball 静止与按下融合），logcat 0 FATAL；单测 **336/336**（+1）；架构 212 文件/1003 引用/0 违规；APK 109,798,522 字节 sha256 `4c292544d1aaea7b7c3302825f26d5b91bbe6e6e1d05f95f6e17deb9184c977c`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.4-20270102测试版.apk`；真机未验证。
> **v0.6.3（2027-01-02，versionCode 142）**：玻璃液态模式改为 **AGSL 真实折射（API 33+）+ 矢量回退**——新增 `LiquidGlassEnv`（1/2 分辨率环境光场位图，同 MiaoBackground 渐变+3 光斑+2 斜向光带，仅主题/尺寸变化重建；纯白预设纯白位图）与 `LiquidGlassRenderer`（RuntimeShader：圆角矩形 SDF 解析法线 → 沿法线向内偏移采样 + RGB 色散 0.16 + 菲涅尔描边 + 斜向光泽；中心只留薄色调 → 清透透出背景；解析法线/中心跳过采样保性能）；`glassSurface` 改 `@Composable` + Renderer 记忆 + `positionInWindow`；`MiaoBackground` SideEffect 更新 env；输入区 fill alpha 固定 0.86/0.94。**Bug 收尾**：B10 新增 `TrustTaintTracker`（网页/外部附件/未知脚本 → trust 污点 → `UNTRUSTED_EXEC_ASK`）；B11 `rm/bash/sh/java` 移出白名单（ASK）、`$VAR` 计入替换、相对通配 rm DENY；B31 `SteerCarry` 持久化（`MiaoStore.steer_carry`）+ 停止/新轮/新建/切换/删除/重启恢复原子兜底入账；Bug 台账待修复清零。单测 **335/335**（+4）；架构 209 文件/980 引用/0 违规；`assembleDebug` 通过；APK 108,535,889 字节 sha256 `37288a9e6f17806b7e1b8fdb3841c7dbbd8a2d1449dfc4fdbc2305851be24bdd`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.3-20270102测试版.apk`；模拟器 API34 截图验证（`logcat` 0 FATAL）；真机未验证。
> **v0.6.2（2027-01-02，versionCode 141）**：玻璃液态模式升级为苹果风格原生 Compose 液态玻璃材质——`LiquidGlass.kt` 重写为 `drawWithCache` 分层矢量绘制（主体渐变 + 单一斜向高光/环境回光 + 10dp bevel 内壁发光 + RGB 色散细边 + 菲涅尔亮线 + 发丝线），新增 `glassAccent` 供主按钮/开关/发送键；`MiaoBackground` 改为主色/强调色流体色场（3 大光斑）；零实时模糊/逐帧动画/新依赖，不重组不重排。**修复纯白预设**：`MiaoPalettes.swatchColor` 纯白色环显示纯白（白点 + 主色选中环）；`liquidOf` 纯白特判保持 `#FFFFFF` 背景（不再被染成淡蓝）；`MiaoBackground` 纯白不叠光斑；模拟器实测纯白页纯白底。**模拟器走查（qyra34 API34）**：外观页浅/深/纯白、玻璃开/关回退、聊天输入区与发送键截图正常，`logcat` 0 FATAL；滚动帧耗时中位数软件渲染 89ms→61ms。单测 **331/331**、架构 205 文件/979 引用/0 违规、`assembleDebug` 通过；APK 108,517,785 字节 sha256 `7038b5b83e670fc8562ad27bec9acec6fc17624b33b2db966b068aad492e615e`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.2-20270102测试版.apk`；真机未验证。
> **v0.6.1（2027-01-02，versionCode 140）**：台账瘦身规则落地——`docs/Bug记录与修复.md` 删除全部已验证修复条目、只留待修复 B10/B11/B31 + 待真机复验 10 项（可能复现，写明复验方式）；`docs/待开发功能清单.md` 删除已完成表、只留 P0/P1/P2 未完成项；规则写入 AGENTS/.handoff/CONVENTIONS/记忆；清除 `ArchitectureDependencyTest` 可空类型编译警告（B9 解决并删条）；新增 React 19 + WebGL2 Liquid Glass 组件与高反差同屏验证页 `web/liquid-glass/`（SDF 圆角矩形曲率折射 clear/refraction 44、RGB 棱镜色散、菲涅尔描边、凸透镜 Tabs spring 0.42、smooth-min 水滴拉丝 Metaball 按钮、三层防字糊、CSS 毛玻璃对照；单文件 `dist-single/index.html` 244KB；npm test/tsc/vite/无头 Chrome 实测通过）；**Android 应用内玻璃液态模式未改**（接入方式登记 P2-6 待确认）；单测 **330/330**、架构 205 文件/978 引用/0 违规、`assembleDebug` 通过；APK 108,510,109 字节 sha256 `b6a1e93393fe0e2a0b147e49a3b35b05f4e411d4f702496a7d39eb81891527de`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.1-20270102测试版.apk`；Android 未真机。
> **v0.6.0（2027-01-02，versionCode 139）**：修复 B47–B53（输入框多行遮挡去高度动画+6行内部滚动；无障碍安全跳转逐级回退+引导页按钮不再依赖探测；自检四类归因/归属/严格六字段；同工具+参数失败2次禁止原样重试+失败上限终止四字段摘要；UI 状态同步 catch/外层兜底/finally 收口/TurnFinished 幂等/停止即时收口/reconcile；MCP 手动+导入+AI 同 URL/同名判重；出错默认折叠思考与工具过程）；新增外观「玻璃液态模式」（主题变体+共享控件+输入区/发送键/状态胶囊+外观页开关+持久化+悬浮窗同步）；单测 **330/330**、架构 205 文件/978 引用/0 违规、`assembleDebug` 通过；APK 108,509,977 字节 sha256 `2b21133585fcaac82acf1e13186bbd3179548a327a40ded7ca74721939ed3e6b`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.0-20270102测试版.apk`；未真机。
> **v0.5.7（2027-01-02，versionCode 138）**：修复三星 OneUI 后台销毁 Activity 导致长任务协程被取消、误报「本轮回复未完整生成」并卡「自动执行已暂停」——进程级共享 `MiaoViewModel.shared`（MainActivity 复用，Activity 销毁/重建不取消任务）、取消轮按中断收尾不标红、取消时 AutoRun→PAUSED_BY_USER、`onUserContinue` 重置 restartCount；修复 AI 执行中页面显示中断（finishAssistant 按剩余会话重算 streaming、流式中隐藏 AutoRun 暂停/阻断卡）；单测 **316/316**、架构 203 文件/974 引用/0 违规、`assembleDebug` 通过；APK 108,448,557 字节 sha256 `6fc9819b2f05c6abdc977bbae0bccc613cb7ec98fa908c6fdf3c826f3dbd4a24`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.7-20270102测试版.apk`；未真机。
> **v0.5.6（2027-01-02，versionCode 137）**：批量修复 5 个待修复 Bug——B4 增量摘要按锚点位置（兼容乱序 id）、B6 真实路径复评按动作+删除只读保护、B7 主循环历史快照+尾部增量窗口、B12 仅 OTP 语境掩码 6 位数字、B30 悬浮窗回复快照/增量状态机；单测 **315/315**、架构 203 文件/974 引用/0 违规、`assembleDebug` 通过；APK 108,447,621 字节 sha256 `e27cbd694206b10c6bfdddbe94525b4ee5e2e4d373edb30e9116dd3b874fd99f`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.6-20270102测试版.apk`；未真机。
> **v0.5.5（2027-01-02，versionCode 136）**：AI 配对 MCP 后设置可见（内置 `mcp_register` + 工作区 mcp.json 自动/手动导入）；失败工具与报错会话标红且不折叠（`ERROR_VISIBLE`、失败工具不归组常显、轮次头标红）；思考/工具计时不动修复；失败自检诊断（AI 自检原因+建议，复制报错附带）；产出文件改名并按需求只展示目标成品（要 APK 只显示 APK）；单测 **305/305**、架构 201 文件/970 引用/0 违规、`assembleDebug` 通过；APK 108,445,821 字节 sha256 `9c0300c34486dbe9d79d9afc403a49d9dffa93417984a4c8a9495aaffe6e1f02`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.5-20270102测试版.apk`；未真机。
> **v0.5.4（2027-01-02，versionCode 135）**：思考框余额改显「本次消耗」；总耗时/模型/复制并入语音播报同一行；思考/工具/状态条/轮次头全部 0.1 秒平滑计时；产出文件页按项目+类型分组（APK/HTML/文档/图片/数据/源码/压缩包/其他）；内置环境手机适配（镜像按 ABI、下载镜像回退、移除 adb/platform-tools、kotlinc 限堆）；单测 **292/292**、架构 198 文件/962 引用/0 违规、`assembleDebug` 通过；APK 108,408,477 字节 sha256 `96b0c0bbef445e27ea2802eb8d42e37a9e6baad8608eedc0aea2af8c2b55201f`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.4-20270102测试版.apk`；未真机。
> **v0.5.3（2027-01-02，versionCode 134）**：计费按缓存命中价+高峰/空闲分时（修「14 元用 7 元显示 28」）；DeepSeek 思考模式全量回传 `reasoning_content`（修运行日志 400 会话中毒）；运行中轮次头实时计时、中间正文思考并入链；产出文件卡片重排；只读分析工具并行；单测 **287/287**、架构 197 文件/957 引用/0 违规、`assembleDebug` 通过；APK 108,386,937 字节 sha256 `819ba5b89bbaaae33bad35f2d15cab46c8dc8f78d415d5889ed9f736553aef7b`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.3-20270102测试版.apk`；未真机。
> **v0.5.2（2027-01-02，versionCode 133）**：修复第三方检查发现的 B27/B28/B29——执行闸门容器路径漏报（`ExecutableTrust` 把 `/root/workspace/...` 映射回宿主工作区根，NEW_BINARY_ASK 不再漏报）、重试侧数字状态码词边界（429/500/502/503/504，含 15000 片段的消息不再误判可重试）、文件哈希指纹缓存（path→mtime+size→sha，大 jar 不再每次全量哈希）；单测 **284/284**、架构 197 文件/957 引用/0 违规、`assembleDebug` 通过；APK 108,374,829 字节 sha256 `9502b27512081552f4246f889468ea8ae554e08b894a09347019ed15a21e4596`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.2-20270102测试版.apk`；未真机。
> **v0.5.1（2027-01-02，versionCode 132）**：修复工具失败点击展开空白需等待（去展开动画直接渲染）；修复容器 `/root/workspace/projects` 缺失致 ls/wc/cd 报错（`WorkspacePreflight` 预检 + 候选根自动绑定 + 结构化错误）；路径兼容反斜杠、scoped 私有 APK 暂存兜底；思考/工具折叠头与行收紧、大工具组预览 6 条、状态条阶段化（思考中/工具调用中/等待结果/压缩上下文/网络重连/生成中 + 已用时 + 最近动作）；按 qyguifan v1.0.2 + muyun-handoff v1.1.0 整理 Mychangwu（projects/附件/工具索引 + 目录说明.md + 新项目标准骨架）；单测 **281/281**、架构 197 文件/957 引用/0 违规、`assembleDebug` 通过；APK 108,373,533 字节 sha256 `67793a57e5dc7455e3fcc8a760503cd243b3cec803616ffffe5d12c95913c51b`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.1-20270102测试版.apk`；未真机。
> **v0.5.0（2027-01-02，versionCode 131）**：思考过程直接展开（无动画、去根 animateContentSize）；修复工具调用失败（`SandboxPathMap` 宿主路径→容器 `/root/workspace`）并优化失败错误布局（精简报错原因 + 参数/思考链默认折叠）；仅最终输出显示语音播报与时间（`MessagePart.INTERMEDIATE`）；新增内置交付工具 `deliver` + 强制交付提示词（形态校验/交付卡片）；修复 B3/B8；单测 **271/271**、架构 196 文件/954 引用/0 违规、`assembleDebug` 通过；APK 108,359,789 字节 sha256 `51f3b829c565803936493bd3d2a029dc79dfd45c8ae4ac6f742c1d273d0dcc40`；归档 `e开发产物/测试版/a沐云杪AI-v0.5.0-20270102测试版.apk`；未真机。
> **v0.4.9（2027-01-02，versionCode 130）**：思考链分段（每条≤4段）、中间重要正文段常显、大工具组只预览最近12条+显示全部/收起页脚、思考展开轻量过渡降卡顿；修复插话轮次重复计费与余额文案口径（B19）；执行闸门接线 sensitiveHit/newBinarySha256（B10 部分）；单测 **260/260**、架构 194 文件/953 引用/0 违规；APK 108,344,353 字节 sha256 c70fcfc7280e1cf4103bc7a8e0082d0754c358100eda288925dfb53fae360a5c；归档 `e开发产物/测试版/a沐云杪AI-v0.4.9-20270102测试版.apk`；未真机。
> **v0.4.8（2027-01-02，versionCode 129）**：修复思考时间不变化（合并思考链累加各段耗时 `ExecItem.Message.reasoningElapsedMs`）；修复要 APK 却交付 Java（收尾 APK 补扫前置且不依赖 `turnApkBuilt`、`isApkProductOutput` 兼容中文/大小写）；展开动效优化（去列表项 `animateContentSize` 与双层布局动画、补 `contentType`）；修复 B1 状态码词边界、B2 零预算裁剪、B5 重试校验；单测 **255/255**、架构检查 193 文件/953 引用/0 违规、`assembleDebug` 通过；APK 108,333,629 字节 sha256 `51bfa01d3a7cf3195a271151b4e51b2bc43b07ba5901ccdaf40e42576c392b29`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.8-20270102测试版.apk`；未真机。
> **v0.4.7（2027-01-02，versionCode 128）**：修复用户反馈 4 项——闪退重启本地数据消失（DataStore 损坏备份重建 + 解析容错/原文备份 + 加载前禁写只读保护）、闪退加固（落盘单字段 12 万字符封顶防 OOM）、重配 API 即生效（`ProviderConfigSync` 清过期会话模型覆盖）、工具调用记录立即落盘 + 重启还原执行状态像思考链一样收纳（`ExecStateHydrator`）；单测 **251/251**、架构检查 193 文件/953 引用/0 违规、`assembleDebug` 通过；APK 108,333,933 字节 sha256 `d07a7426531ad12c2fdbd5d334b3b35b7d1f49eeb95a521547d596c6fdc055e8`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.7-20270102测试版.apk`；未真机。
> **v0.4.6（2027-01-02，versionCode 127）**：修复上下文已满却不压缩（单轮多工具也触发压缩 + 超长最新消息按预算裁剪 `clipMessage`）；工作台/使用统计上下文改用本轮实际发送占用（`ContextUsage`/`contextUsage`）并标注已压缩条数；压缩提示在模型输出/工具开始即收起（`CompactionCleared`）；同轮跨工具思考合并为一条思考链（`ExecListBuilder`）；启动卡顿（元数据解析/统计写盘移出主线程、重任务延时 1500ms 错峰）与运行时卡顿（流式正文/思考 70ms 节流 `flushStreamUi`）；附件读取失败可重试（`AttachmentRetry`）；单测 **245/245**、架构检查 191 文件/949 引用/0 违规、`assembleDebug` 通过；APK 108,323,901 字节 sha256 `cf92e0975d9b35fbacf44c762383235e3b2fca89c9daed9b680479c7b522f793`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.6-20270102测试版.apk`；未真机。
> **v0.4.5（2027-01-01，versionCode 126）**：轮次状态机 `TurnPhaseMachine` 落地并接入主流程/通知阶段；上下文滚动增量摘要 `SummaryCache`；附件读取进度提示（相册/文件/文件夹/拍照）；单测 **241/241**、架构检查 191 文件/948 引用/0 违规、`assembleDebug` 通过；APK 108,314,065 字节 sha256 `55cdb48ce6567cf505570a0f1af0c51f4e8e7011f106355d270b7720f4ad635e`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.5-20270101测试版.apk`；未真机。
> **v0.4.4（2027-01-01，versionCode 125）**：失败/中断操作新增「切换模型」弹窗（复用 `selectProviderModel`）与报错卡「检查设备」；技能调用审计 `SkillAuditLog`（TSV 最近 200 条，技能页显示最近 3 次）；单测 **236/236**、架构检查 190 文件/945 引用/0 违规、`assembleDebug` 通过；APK 108,302,773 字节 sha256 `887c86b82d511513c891693266eeee0ab850283209b6caa22e75d6e34a1fb65f`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.4-20270101测试版.apk`；未真机。
> **v0.4.3（2027-01-01，versionCode 124）**：独立「重试」（`retryFailedTurn` 保留上下文，走 `resumePrompt`；错误操作条加「重试」）；附件队列「管理」模式（全选/批量移除、`AttachmentChip` 选中态）；相机连拍与文件夹统一走 `appendAttachments`（24 项 / 80MB 上限）；单测 **232/232**、架构检查 189 文件/945 引用/0 违规、`assembleDebug` 通过；APK 108,286,461 字节 sha256 `54a730bb7338d24c36e78434d5848906e66bb15d73a5a56701e18a6b00918a7c`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.3-20270101测试版.apk`；未真机。
> **v0.4.2（2027-01-01，versionCode 123）**：报错一键修复入口（`FixCommand` + 报错卡「复制修复命令 / 去授权」）；本轮命中模型标签（`ModelRouter.decisionLabel` + `lastRouteLabel` + 结果 footer 展示）；瞬时状态同类去重（`ExecutionUiReducer.TransientAdded`）；单测 **232/232**、架构检查 189 文件/945 引用/0 违规、`assembleDebug` 通过；APK 108,274,881 字节 sha256 `d9e55cbbaa2a1a6f1b3e39b7f6371648d186d30601868c7027eb977b7c01fbbb`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.2-20270101测试版.apk`；未真机。
> **文档整理（2027-01-01）**：合并旧文档 `开发计划-v0.4.1.md` / `真机验证清单-v0.4.0.md` / `真机验证清单-v0.4.1.md` / `待开发.md` → `docs/开发进展与计划.md`（已完成内容 + 完成度总览 + 后续计划 P0/P1/P2 + 真机验证清单 23 项 + 发布规则）；新增 `docs/发布说明.md` 与 `scripts/release_github.sh`；每次更新 APK 必须同步更新 Release Notes（v0.4.1 Release 已补写）。
> **v0.4.1（2027-01-01，versionCode 122）**：修复长对话上下文超限导致「未完整生成」（字符估算计入 toolModelResult/toolResultJson、违规重试改激进压缩自动重发 ≤2 次）；轮次代际号 `activeTurnGen` 丢弃过期回调；未完整提示去重；重试状态行「立即重试/取消」+ `StreamRetrySignal`；断网文案「网络中断，重连中」；常驻通知随阶段更新；厂商自启动跳转；使用统计增「今日累计消耗」；新增 `docs/开发计划-v0.4.1.md`、`docs/真机验证清单-v0.4.1.md`（23 项）；单测 **227/227**、架构检查 188 文件/944 引用/0 违规、`assembleDebug` 通过；APK 108,266,633 字节 sha256 `e0998ca28c947e41ccdf09a7a13a4a07e34d564b4b42913fd428b6a763481929`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.1-20270101测试版.apk`；未真机。
> **v0.4.0（2027-01-01，versionCode 121）**：余额口径对齐 Aiqyll（¥ 两位小数、胶囊紧凑、展开面板官方总消耗小字/今日累计消耗/本次会话消耗、会话结束胶囊 5s 提示、预警弹窗快捷档位+校验+防抖+轻量标）；附件多选（相册/文件/安装包批量）、队列汇总/清空/限制、遮罩统一同步渐变；执行 footer 总耗时+复制、失败操作条（继续/重新对话/复制错误）、连续思考合并与间距收紧；UserPath 路径规范化+APK 报错精简+私有 APK 复制命令；NetworkStatus + StreamRecovery 断网重试/流式续传（前缀去重）/600s 静默容忍 + 轻量模型失败回退当前模型；Grill Me. 内置技能；上下文摘要分层；用户可见 Skills→技能、Root→root；单测 **224/224**、架构检查 188 文件/943 引用/0 违规；APK 108,253,009 字节 sha256 `991d96f5364c361c302b6824d676db63dda7d8cd7fe932e594666e8779fd3ff8`；归档 `e开发产物/测试版/a沐云杪AI-v0.4.0-20270101测试版.apk`；未真机（验证清单 docs/真机验证清单-v0.4.0.md）。
> **v0.3.15（2027-01-01，versionCode 120）**：返回键/键盘守卫重写（`BackRegistry` LIFO 栈 + 唯一始终启用的 `ImeBackGuard`：按返回动态检测 IME insets/高度差，可见只收键盘（IMM+WindowInsetsController），不可见才分发页面返回；输入类 Dialog 加 `AppDialogBackGuard` + `dismissOnBackPress=false, decorFitsSystemWindows=false`）；`ExecListBuilder` 按 Aiqyll 拆分过程/结果（`MessagePart` FULL/REASONING_ONLY/CONTENT_ONLY）：轮结果（最后一条有正文的助手消息）始终常显在折叠头之外（修复执行成功不显示结果摘要），结果思考链归入步骤，纯问答无空步骤头；折叠头/分组头改轻量单行+旋转箭头；保留技能/计划/“Grill Me.”提问式答复可见；单测 **216/216**、架构检查 185 文件/938 引用/0 违规；APK 108,205,789 字节 sha256 `459e3a4462883a9cd839c6b4f15a254ebc91e56afd8830409fb20ef50294321a`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.15-20270101测试版.apk`；未真机。
> **v0.3.14（2027-01-01，versionCode 119）**：键盘/返回键守卫（`AppBackHandler` 键盘可见时禁用页面返回 + 根级 `ImeBackGuard` 仅收键盘；技能/插件与 MCP 编辑内存草稿、笔记编辑返回先保存）；AI 直接安装 Skills/工具（聊天文件附件自动保存到工作区 `附件/` 并附路径；新增 `skill_install` 工具支持 zip/md/目录/content，模块 zip 自动走模块仓库校验安装；模块总工具上限 48→64）；GitHub 完整上传脚本 `scripts/push_github.sh` 并补传 `开发文档/` 与记忆日志；余额已耗/累计消耗统一为软件 `usageRecords` 统计；单测 **211/211**；APK 108,194,969 字节 sha256 `bd10022c04e6923b683a97396c8466f075630a09e68edcb0b4ee06493183289e`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.14-20270101测试版.apk`；未真机。
> **v0.3.13（2026-12-31，versionCode 118）**：架构分层解耦与依赖守卫 —— `CloudProvider`/`DevToolResult`→`core.model`，`ReplyTextSanitizer`/`ToolOutputCondenser`→`core.util`，内置工具描述/Schema 抽为 `core.dev.BuiltinToolSchemas`；`Screen`→`ui.nav`，`OnAppResume`→`core.ui`，`MemoryScreen`/`BackgroundKeepAliveSection`→`ui.common`；消除 core.model/data/dev/module→core.ai 与 ui↔ui.settings 等反向依赖；新增 `docs/架构分层与依赖规范.md`、`scripts/check_architecture.py`、`ArchitectureDependencyTest`（183 文件/924 跨包引用/0 违规）；单测 **207/207**、`assembleDebug` 通过；APK 108,174,729 字节 sha256 `b3881dba282c70c2f019d07ad99a43b82e57c8b63f0c50c34985225ca26fcc09`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.13-20261231测试版.apk`；未真机。
> **v0.3.12（2026-12-31，versionCode 117）**：修复加号弹层顶栏遮罩多盖 16dp 与页面遮罩叠加成黑带（高度精确 64dp+status）；空白会话点新对话始终新建切换；移除长按输入框语音；外观新增「纯白」预设（纯白底不叠光晕）；分层路由移除本地模型改为点选已配置云端模型（`modelRouteSimpleProvider` 持久化，`configForCloudModel` 构建目标供应商配置），供应商手动添加支持一次多个子模型；余额增加 `balanceOwnerKey` 防切换串显、DeepSeek 多币种优先 CNY、思考框已耗与详情卡累计消耗改为全部累计消耗；单测 **203/203**、`assembleDebug` 通过；APK 108,165,377 字节 sha256 `e92295cb8aef7bd9b22c82409a55ad9c323622f7a2da47ddd1ca945424a84d1b`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.12-20261231测试版.apk`；未真机。
> **v0.3.11（2026-12-28，versionCode 116）**：余额展开/入场动画恢复完整动效并把圆角/阴影/边框/水带/入场透明度全部移入绘制阶段读取（`graphicsLayer`/`drawWithContent`），消除每帧重组与逐帧 Snapshot 写入（`ChatGeometry` 普通持有、`TourAnchors` 非激活不写快照、状态点呼吸绘制阶段读取）；深色模式水球改用 `palette.surface` 跟随主题；顶部改为 dsh-Go 同款上色下透明磨砂（主题色渐变 + 顶部小条约 9dp 局部模糊羽化，非整页/全屏）；加号弹层 `SheetDimState` 改 Compose 状态且遮罩去淡入，整屏同帧变暗；右滑开发工作台仅 AI 聊天主页可用；单测 **203/203**、`assembleDebug` 通过；APK 108,152,989 字节 sha256 `1934ac8ce72ceb375a483282bd8e3607e7ed8b5f63f1b3ad7a395fa79183e208`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.11-20261228测试版.apk`；未真机。
> **v0.3.10（2026-12-28，versionCode 115）**：顶部栏改半透明同色竖向渐变（移除整页 GraphicsLayer 录制 + 46 半径实时模糊，透出下方内容且与背景协调无隔离硬边）；卡顿修复 —— `MiaoViewModel.persist` 移入 `Dispatchers.IO`（新建会话不卡）、`BalanceMorphCard` 固定阴影高度并移除嵌套高度动画、`DropletBalanceButton` 去掉重复入场动画；余额收起水球改为沿竖线直直下落（无随机摆动）→ 触底弹起一次 → 落回压扁展开成胶囊交叉淡入（约 1220ms）；思考框展开 500ms/淡入 380ms、退出 380ms/240ms、余额胶囊退场 scaleOut 0.34/460ms；单测 **203/203**、`assembleDebug` 通过；APK 108,145,769 字节 sha256 `798ce1d19927ea24a3590d6ba2130ec704b9a9cc20f7b6e4d048eb9090b0c960`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.10-20261228测试版.apk`；未真机。
> **v0.3.09（2026-12-28，versionCode 114）**：余额收起水球重做（去尾随小球、15dp 半径纯白、只落到输入框上方、Q 弹一次 1250ms、压扁成胶囊交叉淡入）；思考改为浅主题色面板+左竖条+推理标签，代码改为深色 `</>` 等宽代码卡片，行内代码药丸底；壁纸薄纱最低保护 0.58/0.48 + 聊天页壁纸页面色薄纱；间距收紧（列表/卡片/工具行/ Markdown 块→2dp）；「回到最新消息」移至顶部最上层并缩小（10sp/12dp）；单测 **203/203**、`assembleDebug` 通过；APK 108,149,945 字节 sha256 `e21e95701315d4d1cd37601d7b3f31ad7b32350e018c57a93ebb4d7fc214552b`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.09-20261228测试版.apk`；未真机。\n
> **v0.3.08（2026-12-28，versionCode 113）**：余额收起水球动画（`BalanceCollapseBurst`：1500ms 四周收球 → 随机下落带尾随水滴 → 弹回胶囊位置 → 压扁成胶囊交叉淡入）；思考框从余额位置向左展开放慢至 560ms、退出 420ms；思考框内余额改为淡化原胶囊样式（点击切换剩余/已消耗）；仅执行中播放思考链/工具动画（执行中从右向左插入 340ms；非执行态展开/高度变化无动画，`animateTransitions`/`convStreaming` 条件控制）；单测 **203/203**、`assembleDebug` 通过；APK 108,146,645 字节 sha256 `4b6e4a6beb40f4e551a3965bf6eb63fe9b9684a306486f8c89ee60909c93dacc`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.08-20261228测试版.apk`；未真机。\n
> **v0.3.07（2026-12-28，versionCode 112）**：三档模式（默认/计划/危险）与流水动画 —— `ToolPolicy.AskMode` 改 `RISK(默认)/PLAN(计划, key=plan 兼容旧 all)/NONE(危险)`；危险模式全部工具调用默认同意含硬闸门/模块/MCP 且不弹窗，默认/计划仍弹窗；移除硬闸门默认同意开关、`HardGateConsentRegistry` 及审批卡「本会话始终允许」；计划模式提示词先给计划再继续输出/执行（工作台严格计划开关保留）；`MiaoStore` 旧 `all`→`plan` 迁移；`BalanceMorphCard` 收起时右上角锚定压扁回弹 + 水带扫回 + 宽高收拢成胶囊；思考框 `expandHorizontally(End)` 从余额位置向左展开、`shrinkHorizontally(End)` 从左向右收缩；裁决落地：D16 保持现状、D19 与 Aiqyll/dsh-Go 同款（`MAX_SEGMENTS_PER_RUN=0`、`MAX_TASK_WALL_MS=0` 不限，段内仍自动续接）、L2 后期再做；单测 **203/203**、`assembleDebug` 通过；APK 108,126,765 字节 sha256 `732399209c15e22cd14bdc30ba7149abb89b89b2fc5cf7cb1fe045bfc533ef04`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.07-20261228测试版.apk`；未真机。\n
> **v0.3.06（2026-12-28，versionCode 111）**：余额形态融合与执行过渡动画 —— `BalanceMorphCard`（胶囊→卡片单容器形变：圆角/宽度/阴影/描边动画 + 状态点脉动连续 + 头部 Crossfade 融合）；运行中余额以水滴形态融进思考框（独立胶囊向右下吸收退场、`DropletBalanceButton` 回弹落入，点击剩余余额↔已消耗切换）；`StreamingStatusPill` 改左右布局（左：阶段+工具进度+已思考时间；右：水滴余额）；执行条目新增 `ExecItemEnter` 上浮淡入 + `animateItem` + `animateContentSize`，`AssistantCard` 移除纯思考提前 return 消除重建跳变、正文淡入展开，思考框上滑出现；单测 **201/201**、`assembleDebug` 通过；APK 108,134,041 字节 sha256 `6ab73e1d803fc8ff33d947fc31c2f9346295af1e21f502b3b97efe06447295db`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.06-20261228测试版.apk`；未真机。\n
> **v0.3.05（2026-12-28，versionCode 110）**：界面交互精简 —— 硬闸门默认同意开关移入左下角 `AskModeChip` 菜单并移除独立硬闸门按钮；思考链/工具调用中间消息隐藏时间戳、列表间距 12dp→6dp；工具行仅显示「正在调用工具/已调用工具/工具调用失败」，报错折叠态即显示红色「报错日志·优先定位修复」卡片（多行+复制）且展开态报错置顶；余额改为输入框右上角 `BalanceCapsule` 圆形胶囊 + 点击展开 `BalanceDetailPanel` 详情面板，执行思考框内同步显示余额；单测 **201/201**、`assembleDebug` 通过；APK 108,114,993 字节 sha256 `acb617c557ce5a6b37220abcc70e57ea34a617b78daa3444cdcad5434b461962`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.05-20261228测试版.apk`；未真机。

> **v0.3.04（2026-12-28，versionCode 109）**：补齐三项未完成功能 —— ① 同批同模块同风险 2–5 个模块工具合并硬闸门审批卡（`ModuleToolDispatch.dispatch(preApproval)` 仅覆盖 ASK，DENY/路径守卫/审计逐条执行，>5/单条逐条）；② 新增 `ExecutionProjection` 执行投影，悬浮窗阶段与 `MiaoLiveActivity` 改由 `ExecutionUiState`/`TurnSummary` 单一数据源派生（`syncLiveFromExec`，移除零散 `onPhase`，`publishLive` 只留阶段文案提示，MCP 调用纳入执行事件）；③ 思考折叠行展开态接入 `exec_overrides_v1` 持久化；单测 **201/201**、`assembleDebug` 通过；APK 108,087,177 字节 sha256 `7af76b5dd5491bbe24e4af40175eb579699c59193e9c1c7e44209e13e5d918f0`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.04-20261228测试版.apk`；未真机。剩余：审批前缀/默认同意跨会话落盘待确认、D16/D19、L2 虚拟屏、真机验收。

> **v0.3.03（2026-12-28，versionCode 108）**：硬闸门「默认同意（当前会话一直自动允许）」—— 新增 `HardGateConsentRegistry`（按 conversationId 隔离、内存态、并发安全）；`MiaoViewModel.awaitApproval` 仅对硬闸门且当前会话已同意时自动放行；`setHardGateAutoApprove`/`toggleHardGateAutoApprove`/`allowHardGateForSession` 管理开关并联动放行本会话挂起硬闸门；删除/清空/清空全部会话清理授权；输入栏 `HardGateConsentChip` + 硬闸门审批卡「本会话始终允许」；前置 DENY/计划模式/路径拒绝不受影响；单测 **196/196**、`assembleDebug` 通过；APK 108,072,765 字节 sha256 `89c6a9764cb04ac713d8e8958c2a3256dc8d5c851219f8d99e03bf3a6dddd694`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.03-20261228测试版.apk`；未真机。剩余：同批合并确认卡、OverlayFeed/LiveActivity 单一源、思考展开态持久化、D16/D19、L2 虚拟屏。

> **v0.3.02（2026-12-28，versionCode 107）**：执行体验与审批补全 —— `CloudChatService.stream` 外层包装（未产出内容前失败退避重试 ≤2 次 + 多 Key 切换瞬时事件）；`ExecutionUiState` 新增 `reasonings` 计时与轮结束清瞬时状态；`ApprovalMemory` 前缀规则 + 三键审批卡（拒绝/始终允许/允许一次）+ 滚动淡化 0.4；工具行展开态接入 `exec_overrides_v1`；`buildTurns` 压缩瞬时提示；单测 **192/192**、`assembleDebug` 通过；APK 108,063,433 字节 sha256 `9cd88612d23c6b05778ee8bca10a44fe06647d79260cf86d70306ef4c9474c23`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.02-20261228测试版.apk`；未真机。剩余：OverlayFeed/LiveActivity 单一数据源、思考展开态持久化、审批前缀落盘、D16/D19、L2 虚拟屏。

> **v0.3.01（2026-12-28，versionCode 106）**：接线轮 —— `AutoRunController` + `AgentLoopRunner` 接管主循环（段界检查点自动续接、CompletionGate 验收门/缺口回喂、3 次阻断、任务预算弹窗、停止继续、启动恢复、`auto_runs_v1` 持久化）；`ToolBatchScheduler` 同批只读工具并行；执行展示（`ExecListBuilder` + `TurnCollapseHeader`/`ToolCallGroupHeader`/`DiffCard`/`AutoBudgetPromptCard` + 展开覆盖持久化）；读屏质量门/截图单飞/密码掩码/后台读屏闸门接入 `PhoneAgent`；单测 **189/189**、`assembleDebug` 通过；APK 108,050,097 字节 sha256 `60407ef396f00bef2271db4267b2850c36a0429af542f24311834c2398e932fa`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.01-20261228测试版.apk`；未真机。剩余：瞬时状态行/思考耗时/审批前缀记忆/OverlayFeed 单一数据源/L2 虚拟屏/D16 待裁决。

> **v0.3.00（2026-12-28，versionCode 105）**：按 `开发文档/` 实现模块化 Agent Harness 核心：`core/module/`（ToolDescriptor/BuiltinDescriptors、manifest v1、ZIP/SHA256SUMS/验签/静态预检、FileModuleStore、ModuleRepository 七态+撤销窗口、ModuleToolRegistry、ModuleToolDispatch、HostModuleRuntime、健康/审计）、官方 `official_reverse` 16 工具资产与 `developer_template`、设置页「AI 功能模块」「设备连接与本地文件」；`CommandPolicyEngine` + 硬闸门（AskMode.NONE 不可绕过、审批卡隐藏不再询问、模块工具结果不可信标记）；`LinuxEnv.buildProotArgv` 默认不绑定 /sdcard；`DevicePathGate`/`ExecutionGate`/`ScreenPolicy`/`AutoRun`/`ExecutionUiState`/`DiffSummarizer` 纯逻辑；单测 **178/178**、compileDebugKotlin/assembleDebug 通过；APK 107,964,465 字节 sha256 `987d993312781536e73db9ee2c621315da3c0942d392cb9015947c32d832d791`；归档 `e开发产物/测试版/a沐云杪AI-v0.3.00-20261228测试版.apk`；未真机。已知未接线：主循环并行调度/段预算、执行展示 Compose、AutoRun 接管、L2 虚拟屏。

## 1. 当前

- **阶段**：v0.2.03：**AI 工具调用环境对齐 Aiqyll（原生 function calling）**（`CloudProtocols.kt` 三家 tools/tool_calls/tool_use/functionCall 请求+流式聚合+配对清理+ToolResult 回放；`NativeToolCatalog.kt` 32 内置工具 JSON Schema + 外部 MCP 原生工具 + Aiqyll 风格结果 JSON/模型投影；`MiaoViewModel.kt` 原生调用优先执行、复用现有 DevSandbox/ToolPolicy/交付校验/UI，文本 DEV_CALL 兼容回退；`ChatMessage`/`MiaoStore` 持久化 toolCalls/toolResultJson/toolModelResult；系统提示改原生协议；DeepSeek 工具轮回传 reasoning_content、Anthropic 后续工具轮关 thinking）；单测 **147/147**；模拟器 API34 mock SSE 端到端实测；未真机
- **阶段（v0.2.02）**：v0.2.02：**发消息几秒结束修复**（`DevSandbox` 识别裸 `<BUILTIN_ENV_CALL name command />` 并剥离/执行，`hasUnfinishedCall`/流式隐藏，`TurnContinuationPolicy` 残留标签安全网）；**dev_call 占位纠偏**（action/type 等键 + env_call 形态识别）；**侧滑抽屉仅主页 AI 页**（`drawerSwipeAllowed = current is Screen.Chat`）；**余额 Aiqyll 同款**（全宽可展开 ProviderBalanceBar 卡片 + 桌宠头部吉祥物 + DeepSeek 余额构成）；单测 **136/136**；模拟器 API34 实测解析续跑/余额卡/手势；未真机
- **阶段（v0.2.01）**：v0.2.01：**顶栏缓存文案**（运行中「云端」→「缓存命中率 N%」，按会话）；**开发输出摘要化**（系统提示要求结果摘要/关键变更/必要提示、禁止堆源码）；**思考链成本控制**（请求剔除历史 thinking/reasoning、流式 reasoning/reasoning_content 锁定单一来源并去重、Anthropic budget_tokens 上限、OpenAI reasoning_effort、Usage 解析 thinking_tokens 并展示占比）；**多会话同模型并发开发**（`chatJobs`+`streamingConversationIds`，不同会话并行、同会话才排队/插话，per-conv turn 状态隔离，`buildSystemPrompt(convId)`）；**截图报错修复**（裸 `<invoke name=...>` 解析/剥离、env_call 缺 name 默认 lite）；单测 **132/132**；未真机
- **阶段（v0.2.00）**：v0.2.00：**会话执行中切换/新建对话不中断**（`MiaoUiState.streamingConversationId` 按会话隔离执行态；`newConversation`/`switchConversation`/`startTavernChat` 不再 stop；删除/清空仅影响执行中会话时停止；`sendMessage(targetConvId)` + `PendingSend/QueuedSend.convId` 跨会话排队「等待发送」、原任务完成后自动续发；ChatScreen/MainActivity/WhaleBalance 按当前会话显示执行态）；**新对话默认无绑定**（`SandboxProjects.newConversation` 替代继承，字段全空）；**悬浮球气泡美化**（`OverlayBubble.kt` 球光环/渐变底/拖动缩放、气泡微渐变+主色描边、状态点/阶段词/圆形收起键、标题链接卡、自绘圆角进度条+百分比、排版层级/tnum）；**余额显示美化**（`WhaleBalance.kt` 渐变胶囊/语义边框/状态圆点呼吸/等宽数字、修复消耗副行恒红为语义色）；**桌宠美化**（地面投影、Crossfade 动作切换、待机呼吸、y 不钳 0 可跳跃、2dp 间距、台词气泡圆角阴影）；单测 **124/124**；模拟器 API34 + 本地流式模拟服务实测通过；未真机
- **正在做**：v0.2.03 待提交推送并发布测试版 Release（单 APK 资产 `MuyunMiaoAI-v0.2.03-test.apk`，清理旧 v0.2.02 Release/tag）；待真机验收 v0.2.03 / v0.2.02 / v0.2.01 / v0.2.00 / v0.1.99 / v0.1.98 / v0.1.97 / v0.1.96
- **v0.1.89（已发布）**：通知箭头改向右、交付优先展示 APK、安装失败可复制弹窗与 APK 行一键安装；单测 50/50；模拟器启动冒烟；APK 49,512,596 字节
- **v0.1.88（已发布）**：修复 APK 安装失败与 AXML 解析（属性偏移/属性名映射/apk_info 兜底/apk_build 交付校验）+ ApkInstaller（预校验、静默安装、PackageInstaller 会话）+ 通知/灵动岛进度总结 + 本地轻量 RAG；单测 49/49；模拟器 API34 验证通过；APK 49,499,393 字节
- **v0.1.87（已发布）**：修复手机端 Android 环境构建失败（腾讯云镜像 + ARM 静态 build-tools/platform-tools + aapt2FromMavenOverride）+ 写入内容展开/加载动画/思考链/终止键归位；APK 49,872,151 字节
- **v0.1.86（已发布）**：修复多轮工具后行动预告被误判完成而结束会话（`TurnContinuationPolicy`）；APK 49,452,513 字节
- **v0.1.85（已发布）**：修复只回一段/不输出就结束会话 + md 等文档无法交付；APK 49,450,353 字节
- **v0.1.83（已清理）**：Termux + proot-distro 部署套件（scripts/termux）按「只保留当前沙箱容器」要求已在 v0.1.84 删除（历史见 git）
- **v0.1.82（已发布）**：交付文件严格按成果形态展示（APP 仅可安装 APK+一键安装、网页仅 HTML）+ 第四轮自检修复（search_files 总命中稳定、旧版 APK 提醒、清理过期 auto_*）；APK 49,462,473 字节
- **v0.1.81（已发布）**：任务未完成不结束不交付（TaskDeliveryPolicy、APP 必须构建 APK）+ 双击自由选择复制/长按五项菜单 + 第三轮自检修复 + 工具循环重复失败纠偏；APK 49,458,125 字节
- **v0.1.80（已发布）**：自检报告工具层修复 + 长按自由选择复制 + 去除会话文件夹 + `apk_build` 一次对话开发 APP 交付 APK；APK 49,439,025 字节
- **v0.1.79（已发布）**：工具慢/环境报错 B1–B7 修复（PRoot 进程树回收、timeout_sec、前沿省时提示、兜底收紧、上下文折叠、2.5s 落盘、180s 空闲、重复说明提前停）；APK 49,466,093 字节
- **v0.1.78（已发布）**：修复 Android 环境 env_call 语法错误/编译 APK、后台回收保留思考正文、审计问题清零、中文路径单测修复；APK 49,453,213 字节
- **v0.1.77（已发布）**：工具实时输出、状态条精简、待发送条三按钮、引导配置 API 步；APK 49,446,213 字节
- **v0.1.75（已发布）**：内置环境多选导出/导入、AI 开发输出规范融合两份规范；APK 49,438,865 字节
- **v0.1.74（已发布）**：运行日志、聚光灯第 12 步闪退修复、移除项目绑定、记忆知识直连、真实环境导出/导入；APK 49,419,349 字节
- **v0.1.73（已发布）**：工作台底部四格功能栏、聚光灯真实控件坐标测量与 26 步每功能一步；APK 49,379,789 字节
- **v0.1.72（已发布）**：顶栏恢复上一版、工作台底部扫描入口、递归文件夹分布、24 步聚光灯初版；APK 49,369,213 字节
- **v0.1.71（已发布）**：顶栏会话名与常规/AI 融合胶囊、设置移除快捷入口、扫描独立页初版；APK 49,332,685 字节
- **v0.1.70（已发布）**：统计融合与超级详情、双击返回、环境/会话导出、备份恢复、更新检测与免责声明、存储清理扩展、全盘扫描入知识库、搜索增强、简洁图标；APK 49,297,081 字节
- **待实机验收（历史）**：v0.1.90（真机 Android 16/厂商灵动岛看发光圆点效果；上滑离开最新消息出现「回到最新消息」按钮并平滑定位到最新消息；思考过程点击展开/收起且展开展示完整思考链；发送「开发可以搜索桌面上应用的APP」会话标题与项目目录均为「搜索桌面应用APP开发」，泛化标题随对话细化、手动改名不被覆盖、已有文件项目名保持稳定）、v0.1.89（真机 HyperOS/ColorOS 实时活动进度游标显示为向右箭头；续修轮次交付卡显示 APK 而非 py 脚本；坏 APK/安装失败点击后弹窗可滚动并复制原因；APK 交付行点按直接安装）、v0.1.88（真机 arm64 完整验收：APK 交付点击可安装不再「安装包已损坏」；有 Root/Shizuku 时静默安装成功、失败回退系统安装；坏包点击有清晰解析失败提示；`axml_dump` 正常输出真实 Manifest、`apk_info` 可解析且坏包有兜底诊断；真机通知/灵动岛显示阶段+步数+进度总结；本地知识库检索相关性提升）、v0.1.87（Android 环境 arm64 用腾讯云镜像 + ARM 静态 build-tools/platform-tools 安装成功，`aapt2 version`/`zipalign` 在手机可执行；`env_call name=android` 与 `apk_build` 能在手机完成编译；Gradle 构建使用 `android.aapt2FromMavenOverride` 指向 ARM aapt2；写入文件条目展开显示实际待写入内容；执行中工具行有加载动画且展开可见当前工具/参数/AI 思考链；@ 旁无终止键，发送键位置红色停止键与绿色插话长按停止有效）、v0.1.86（执行几轮工具后输出「继续…重新运行 apk_build，检查…是否已修复」自动续跑并真正调用 apk_build；真实终答与「接下来你可以…」建议不被续跑）、v0.1.85（只回一句计划自动续跑；md 交付卡片显示/预览；文档请求无文件续跑）、v0.1.84（终端仅 Alpine 容器且自动离线初始化；长输出不 OOM；超时/取消无残留进程；TZ/git；充电门控）、v0.1.82（APP 交付卡片仅显示 APK 且点击唤起安装器、网页只显示 HTML、search_files 总命中稳定、旧版本 APK 分析版本提醒、启动清理过期 auto_*）、v0.1.81（双击自由选择复制/长按新菜单、任务未完成不结束交付、APP 请求必须 build APK、run 路径分类、list_files 分类/截图/深层、手机索引自动重扫）、v0.1.80（`apk_build` 真机生成可安装 APK、去除会话文件夹、read_file 拒读 APK、run 路径/管道提示、/data/app APK 自动中转、截断自动续写）、v0.1.79（超时/取消无孤儿进程、长任务 timeout_sec 与省时命令、quick-* 兜底不再误导并自动清理、长会话上下文折叠提速、流式 180s 空闲超时、重复说明提前停止续跑）、v0.1.78（Android 环境 env_call 不再 syntax error 并编译 APK、后台杀进程恢复思考/正文/重新对话）、v0.1.77（长命令实时输出、状态条无按钮、待发送条三按钮、引导配置 API）及 v0.1.76/v0.1.75/v0.1.74…历史项
- **GitHub**：业务提交 `3645fcc` 已推送 main；已发布 Release v0.2.00（https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.2.00 ，单 APK 资产 `MuyunMiaoAI-v0.2.00-test.apk`，107,535,871 字节，sha256 `cf6d15ec0ad89d9f35ce141e5ad9d329f0d5baa4f14c2d456cdbb34b2bd235a3`，Pre-release 标题「沐云杪AI v0.2.00（测试版）」）；旧 v0.1.99 Release/tag 已清理；**每次开发完成必须上传 GitHub**（见 CONVENTIONS 发布）
- **卡在哪**：真机未实机（本机 Windows + API34 模拟器）；模拟器 API34(qyra34) 临时 debug 种子页（已删，最终 APK 确认不含 DebugSeedActivity）验证：发光圆点 drawable 可加载、思考条默认收起→点击展开完整思考链（含 FULL_CHAIN_END_MARKER）→再点收起、上滑显示「回到最新消息」点击回到最新消息并隐藏按钮、最终 APK 版本 0.1.90/91 启动正常；Android 16/厂商灵动岛发光圆点渲染、真机自动标题与项目改名、平滑滚动触控手感待实机确认
- **做到哪了**：
  - v0.2.00（最新）：`MiaoViewModel.kt`（`MiaoUiState.streamingConversationId`；`newConversation`/`switchConversation`/`startTavernChat` 不再 stop；`deleteConversation(s)`/`clearChat` 仅影响执行中会话时 stop；`sendMessage(targetConvId)` 跨会话排队；`promotePendingSend` 跨会话拒绝；`QueuedSend.convId`；finishAssistant/stopGeneration 清 streamingConversationId）；`core/model/Models.kt`（`PendingSend.convId`）；`ui/ChatScreen.kt`（`isCurrentConversationStreaming()`、状态条/底部留白/发送键/插话提示/待发送条按会话过滤、「等待发送」）；`MainActivity.kt`（缓存率胶囊按会话）；`core/model/SandboxProjects.kt`（`newConversation`，删除继承/isSandboxBound）；`core/device/overlay/OverlayBubble.kt`（球展开光环/渐变底/拖动缩放；气泡微渐变+主色描边；状态圆点/阶段词/圆形收起键；标题链接卡；自绘圆角进度条+百分比；排版/tnum）；`ui/WhaleBalance.kt`（`BalanceStatusDot`；胶囊渐变/语义边框/等宽数字/消耗副行语义色修复；地面投影 Canvas、Crossfade 动作切换、待机呼吸、y 不钳 0、2dp 间距、台词气泡 14dp 圆角+阴影）；测试 `SandboxProjectsTest.newConversation_startsWithoutAnyBinding`（总 124/124）；模拟器 API34 + 本地 OpenAI 兼容流式模拟服务实测（A 流式中新建 B 不中断且 B 无绑定；A 执行中 C 发送显示「等待发送」并在 A 完成后自动收到完整回复；余额/桌宠/台词气泡截图核对）；版本 0.2.00/code 101；APK 107,535,871 字节 sha256 `cf6d15ec0ad89d9f35ce141e5ad9d329f0d5baa4f14c2d456cdbb34b2bd235a3`；归档 `e开发产物/测试版/a沐云杪AI-v0.2.00-20261224测试版.apk`（旧 v0.1.99 本地包已删）；未真机
  - v0.1.99：`ui/ProjectBindSheet.kt`（`isAllFilesPermissionError`、`openAllFilesAccessSettings`、`OnAppResume` + `permissionEpoch`/`allFilesGranted`、`showGrantEntry`、`grantHint`/`grantFallback`、报错行「去授权」按钮）；`core/ai/AgentLoopPolicy.kt`（新增：`canExecuteToolCall`/`shouldAutoContinue`/`canContinueTruncated`/`canRunProtocolRound`，`MAX_TRUNCATION_CONTINUES=12`、`MAX_PROTOCOL_ROUNDS=120`）；`MiaoViewModel.kt`（移除 `DEV_MAX_CALLS`/`AGENT_WALL_CLOCK_MS`/`AUTO_CONTINUE_MAX` 与 12 步/600 秒/自动续跑 12 次提示；`truncationContinues` 独立计数；协议轮次用 `canRunProtocolRound`；系统提示改持续执行；`awaitApproval(titleOverride/detailOverride)`；`executeDevCall` outside 确认后 `allowOutside=true` 重跑）；`core/dev/ProjectWorkspace.kt`（`resolve(..., allowOutside)`）；`core/dev/DevSandbox.kt`（`execute(..., allowOutside)` 透传至 write/read/list/make_dir/preview/delete/edit/search/run/apk_build/apk_*/js_run）；`core/dev/ToolRegistry.kt`（透传 allowOutside）；`core/dev/ToolPolicy.kt`（`outside_workspace` 标题「访问项目根外路径」）；测试新增 `AgentLoopPolicyTest`(6)、`ProjectWorkspaceTest` +1、`ProjectScopedSandboxTest` +1（总 124/124）；模拟器 API34 实测授权引导 4 条验收路径 + 禁用 Settings 跳转失败降级 + 最终包冒烟；版本 0.1.99/code 100；APK 107,521,471 字节 sha256 `28c4f71973a1ba3177c85e29d43eedc516f5a8ead4275f629a50f2ee8724a6de`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.99-20261224测试版.apk`（旧 v0.1.98 本地包已删）；未真机
  - v0.1.98：`ui/ChatScreen.kt`（引入 `BackHandler`，`BackHandler(enabled = projectSheetOpen) { projectSheetOpen = false }`）；`MainActivity.kt`（`BackHandler(enabled = bindConv != null) { bindConv = null }`；`ConversationActionSheet.onBindDir` 增加 `drawerOpen = false` 先收侧栏）；模拟器 qyra34（API34）实测：项目按钮显示/隐藏与键盘不遮挡、本地 SAF 绑定/解除、沙盒空名/重名报错与磁盘 slug 冲突 -2、快选置顶、侧栏继承、重启/覆盖安装恢复、长按说话松手结束与 Vosk 加载、面板返回键与双击返回均通过，全程无崩溃；单测 116/116（无新增）；版本 0.1.98/code 99；APK 107,514,807 字节 sha256 `31692eb1e7bf3ffac2269b193f3a7e39dd9cd559a8aa91a58a206cd0f81bce83`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.98-20261224测试版.apk`；未真机
  - v0.1.97：`ChatScreen.kt`（`startVoiceInput` 仅开始 / `finishVoiceInput` 松手结束 + 状态「正在结束识别…」；EditText 长按开始 + `setOnTouchListener` ACTION_UP/CANCEL 结束；提示「长按说话，松手结束」；项目绑定按钮 `showProjectBind = state.messages.isEmpty()` 并移至输入框容器内独立一行，EditText 全宽；欢迎页无会话用占位 `Conversation(0L)` 打开面板；侧栏状态条按钮「结束」）；`MiaoSpeech.kt`（移除静音/无语音自动停止与 RMS 计算，仅松手或 60s 上限结束；极短说话/模型未就绪提示）；`MiaoViewModel.kt`（`bindConversationDir` 支持无会话先建空会话；`bindSandboxProject`/`createSandboxProject` 非当前会话绑定不切换当前；`collectTurnDeliverables(scope)` 沙盒项目根补扫；`findProjectApk` 沙盒项目根 APK；`buildSystemPrompt` 补 apk_build 说明）；`DevSandbox.kt`（`apk_build` scoped 分支：沙盒项目根源码 + 输出回项目根，显式 dir/path 根外 outside_workspace，本地目录明确提示暂不支持；`runApkBuildTool(scopedBase, scopedProjectName)`）；`ProjectScopedSandboxTest` +1 项（总计 116/116）；`docs/待开发.md` 移除过期内置离线语音行、加 v0.1.96/v0.1.97 待真机项；版本 0.1.97/code 98；APK 107,514,219 字节 sha256 `0da492ccce8cc69daa6592ac2b6aaf96844fa0c993b30302e284d906918f47bc`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.97-20261224测试版.apk`；未实机
  - v0.1.96：`core/model/Models.kt` `Conversation` 新增 `projectDir/projectType/projectName/projectSlug` + `SandboxProject`；`core/model/SandboxProjects.kt`（新增：名称非空/重名校验、slugBase、uniqueSlug 仅冲突追加 -2/-3、sortedForPicker、dirOf、newConversationInheriting）；`core/data/MiaoStore.kt`（`sandbox_projects_json` 同文件平级读写 + 会话新字段编解码与旧 boundDir 回填）；`core/dev/ProjectWorkspace.kt`（新增：ProjectScope/ScopedPathResult/sandboxBase/localBase/resolve/displayRel/outsideMessage）；`core/dev/DevWorkspace.kt`（`requirePublicRoot`/`existingProjectDirs`/`createSandboxProjectDir`/`resolveLocalProjectRoot`）；`core/dev/DevSandbox.kt`（`execute(..., scope)`；write/read/list/make_dir/preview/delete/edit/search/run/apk_*/js_run scoped 解析 + `listScopedFiles`/`runScopedSandbox`，根外绝对路径返回 outside_workspace）；`core/dev/ToolRegistry.kt` 透传 scope；`MiaoViewModel.kt`（`MiaoUiState.sandboxProjects` + init 恢复、`bindConversationDir` 写 local 字段、`bindSandboxProject`、`createSandboxProject`、`unbindConversationProject`、`newConversation` 继承、`executeDevCall` 停止注入旧 project + 传 scope、`buildSystemPrompt` 工作目录说明）；`ui/ProjectBindSheet.kt`（新增 `ProjectBindOverlay` 双来源面板 + 新建 + 快选列表）；`ui/ChatScreen.kt` 输入框内右上角项目按钮（`state.messages.isNotEmpty()` 显示、EditText 右留 76dp）；`MainActivity.kt` 侧栏长按绑定复用面板、移除旧 BindDirectoryDialog；新增 `SandboxProjectsTest`(6)/`ProjectWorkspaceTest`(5)/`ProjectScopedSandboxTest`(8)；单测 115/115；版本 0.1.96/code 97；APK 107,509,131 字节 sha256 `aaf0b0e363896833bfc876990c978ef3eabcaf10ada2a048a32bb8fd28c9ba6d`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.96-20261224测试版.apk`（旧 v0.1.95 本地包已删）；未实机
  - v0.1.90（最新）：`core/ai/ConversationTitler.kt`（新增：`stripContext`/`isTrivial`/`generate`/`updatedTitle`/`isGenericTitle`/`refineGeneric`，动作词后置为后缀、去口语量词/客套/方位词/「的」、英文缩写规范化、泛化标题细化、新话题切换守卫）；`Models.Conversation` 新增 `titleAuto`/`projectAuto`，`MiaoStore` 编码解码（旧数据默认 false 防覆盖手动标题）；`DevWorkspace.renameProjectIfEmpty` 仅迁移空项目目录、已有文件/目标占用返回 false；`MiaoViewModel` 发送时先算自动标题（占位→生成、泛化→细化、短追问保持、已绑定项目禁止新话题替换）、首次开发请求按标题生成项目名（空格转下划线+重名 `_2`）、标题变化时自动改空项目名或锁定 `projectAuto=false`；手动 `renameConversation`/`bindConversationDir`/`bindConversationProject` 关闭自动标记；`ensureDevProject` 同步标题/项目；`res/drawable/ic_notif_glow_dot.xml`（径向渐变光晕+白芯，替代并删除向右箭头）与 `MiaoLiveActivity` `setProgressTrackerIcon`；`ChatScreen` 新增 `density`、`showJumpToLatest`、`jumpToLatest`（近底按剩余距离 `animateScrollBy` 280ms + `scrollToItem` 精确贴底）、底部银色主色「回到最新消息」浮动 pill；`sendCurrent` 发送恢复 `followBottom=true`；`ReasoningStrip` 重写展开/收起（`expanded`/`userToggled`、active 展开显示全文实时追加、结束仅未手动操作时自动收起、显式展开/收起与字数提示、正文点击收起）与 `DevToolMessage` 完整思考链（取消 6000 字截断）；新增 `ConversationTitlerTest`(11) + `DevWorkspaceRenameTest`(3)；单测 64/64；版本 0.1.90/code 91；APK 49,533,921 字节 sha256 `2dbed4bba2ed78baf24b291df86916238a132d6a3363975028b5dc519066ddf5`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.90-20261223测试版.apk`（旧 v0.1.89 本地包已删）；模拟器 API34 验证通过；真机未测
  - v0.1.89：`res/drawable/ic_notif_arrow_right.xml`（水平向右箭头）；`MiaoLiveActivity` ProgressStyle 调 `setProgressTrackerIcon(Icon.createWithResource(ctx, R.drawable.ic_notif_arrow_right))`；`TaskDeliveryPolicy.deliveryDisplayFiles` 在 web/doc 分支之后新增「files 含 apk 则只返回 apk」规则；`TaskDeliveryPolicyTest` 新增 `deliveryDisplayFiles_prefersApkOverDiagnosticScriptsOnContinuationTurn`；`MiaoViewModel.findProjectApk` + 收尾处把 `应用/<项目>/*.apk` 补进 turnFiles（非 doc/web 请求且 mentionsApk）；`buildSystemPrompt` 禁止把 mkmanifest.py 等诊断脚本当交付物、要求 APK 解析失败先修复再 apk_build；`ApkInstaller.InstallIssue`/`issue`/`reportIssue`/`clearIssue`/`pendingInstallName`；`ApkInstallReceiver` 失败写 issue（STATUS_FAILURE_ABORTED 忽略）；`ChatScreen.DeliveredFilesCard` 新增 `localIssue`/全局 issue 弹窗（AlertDialog + SelectionContainer 可滚动、复制内容、去设置）与 APK 行主色「安装」按钮；`installDeliveredFile` 改为 onIssue 回调，静默失败回退系统安装失败给弹窗；单测 50/50；版本 0.1.89/code 90；APK 49,512,596 字节 sha256 `dc60c4f2b474531acdc861f01d4ec892585aee95928aeb93c6130410ed19d0fe`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.89-20261223测试版.apk`（旧 v0.1.88 本地包已删）；真机未测
  - v0.1.88：`ApkInspector.kt` AXML 解析重写（属性 typedValue 偏移 dataType@+15/data@+16、UTF-8 双长度字段、字符串池 headerSize 与边界校验、CDATA data 索引、`ANDROID_ATTR_NAMES` 资源 ID 映射、坏包诊断警告；`apkInfo` PackageManager 失败时 `parseAxmlManifestOnly` 兜底）；`DevSandbox.runApkBuildTool` 末尾加 `apksigner verify --min-sdk-version 26` + `aapt2 dump badging` + `^package: name=` 校验，失败删除输出并 exit 4；系统提示禁止手工拼二进制 Manifest/APK；`ApkInstaller.kt`/`ApkInstallReceiver.kt`（validate、silentBackend、silentInstall 路径优先 `/data/local/tmp` 复制+pm install 再 `-S` 流式兜底、installWithSession、未知来源权限引导、安装结果友好错误）；`ChatScreen.installDeliveredFile` 改用 `ApkInstaller`；`MiaoLiveActivity.Content.summary`、`postNotification` 重排信息层级并写 shortCriticalText/SubText/BigText 进度总结；`MiaoNotificationCenter.notifyTask` 支持 summary/sessionId/强调色/BigText；`MiaoViewModel` 统计 liveFilesWritten/liveToolsDone/liveToolsFailed/liveApkReady → `liveProgressSummary`，`MiaoUiState.liveSummary` + `StreamingStatusPill` 两行显示；新增 `core/ai/KnowledgeRetriever.kt`（BM25+256 维字符 2-gram 哈希向量余弦+时效，置顶优先）替换 `selectKnowledgeForPrompt`；新增 `ApkInspectorAxmlTest`(2) + `KnowledgeRetrieverTest`(6)；单测 49/49；版本 0.1.88/code 89；APK 49,499,393 字节 sha256 `14c3dcc8479beee534d9c1bb5c4b5e639392a9829c19237bcfd05e4a2cdba150`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.88-20261223测试版.apk`（旧 v0.1.87 本地包已删）；模拟器验证通过；真机未测
  - v0.1.87：`DevEnvironment.kt` android 环境安装：sdkmanager 组件优先走腾讯云镜像 `SDK_TEST_BASE_URL=https://mirrors.cloud.tencent.com/AndroidSDK/`（失败回退官方源重试 3 次）；arm64 自动下载 lzhiyong/android-sdk-tools 静态 ARM 包（36.0.0 → 35.0.2 → 34.0.3，GitHub 失败走 `gh-proxy.com` 镜像，断点续传），提取 `build-tools/*` 原生工具（aapt2/zipalign/aapt/aidl/dexdump/split-select/etc1tool/applypatch）覆盖各 build-tools 版本目录，`platform-tools/*`（adb 等）覆盖 platform-tools（并把 ARM adb 一并缓存到 `/opt/android-arm-tools/<版本>/adb`，重装时校验 aapt2+adb 缓存），安装末尾及 verifyCommand 实测 `aapt2 version`，失败明确报错；`gradleAccelerateStep` 幂等写入 `android.aapt2FromMavenOverride=<最新 build-tools>/aapt2` 让手机端 Gradle 构建可用；`DevSandbox.runApkBuildTool` 构建前探测 aapt2/zipalign，若架构不匹配回退 `/opt/android-arm-tools` 并给出清晰报错；`Models.ChatMessage` 新增 `toolInput` 并由 `MiaoStore` 持久化，`MiaoViewModel.toolCallInputPreview` 记录 write_file/append_file 实际内容、edit_file 替换前后对照、其它工具参数 JSON，工具消息同时快照当轮 `reasoning`；`ChatScreen.DevToolMessage` 执行中显示 `CircularProgressIndicator` 加载动画 +「写入中/执行中」脉冲文字，展开显示「AI 当前调用 / 写入文件内容 / 调用参数 / AI 思考链 / 执行输出」（写入工具以实际内容为主，状态缩为一行）；移除 Composer 中 @ 旁独立停止键，`SendButton` 无输入为红色停止键、有输入时点击插话发送长按停止生成；单测 41/41；版本 0.1.87/code 88；APK 49,872,151 字节 sha256 `65e0bf39afc189947667e6ef9a2d037b88e499718df8d5c3468ac5c0f2a545ac`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.87-20261223测试版.apk`（旧 v0.1.86 本地包已删）；未实机
  - v0.1.86：新增 `core/ai/TurnContinuationPolicy.kt`（从 `MiaoViewModel` 抽出 `needsAutoContinue`/`looksLikeActionPreview`/`looksLikeToolIntent`/`isExplicitlyDone`/`looksLikeFinalAnswer`/`containsCompletionClaim`）；`containsCompletionClaim` 跳过「是否/有没有/有无/能否/未/没/不」前缀的疑问/否定命中（修复「是否已修复」→ 命中「已修复」误判完成）；`needsAutoContinue` 行动预告去掉 `!usedTools` 限制（用过工具后停在「继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。」继续驱动），扩充待续词（继续第/重新运行/重新检查/重新编译/重跑/回归验证等）与引导词（重新/重跑/再运行/再检查），「接下来你可以…/如需继续…」handoff 直接不续跑（除非有第一人称自我动作）；`MiaoViewModel` 接入策略并在 nudge 中点名上一段提到的工具要求真实调用块；新增 `TurnContinuationPolicyTest` 9 项；单测 41/41；版本 0.1.86/code 87；APK 49,452,513 字节 sha256 `ee6b6d0a2284e497ed7e9607a9bb741ea2460230c9f1946e3940634df62a6e65`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.86-20261223测试版.apk`（旧 v0.1.85 本地包已删）；未实机
  - v0.1.85：`MiaoViewModel` 新增 `devContextBefore`（历史工具消息/交付文件/绑定项目）纳入 `taskLike`；`looksLikeActionRequest` 扩充自检/排查/检查/验证/回归/清理/继续/输出/文档等词；新增 `looksLikeActionPreview`（「开始…/先…」+动作词且排除解释性回答）与「要我继续吗/是否继续」反问续跑；空回复 `bodyNow.isBlank() && taskLike` 同样续跑；自动续跑 nudge 与系统提示加入「禁止只回一句计划/预告/开场白就结束本轮」；新增 `collectTurnDeliverables`（本轮结束扫描项目目录 应用/代码/文档/图片/数据 中本轮修改的交付扩展名文件补进 turnFiles，跳过 build/.gradle 等）；`TaskDeliveryPolicy` 新增 `requiresDocumentProduct`/`isDocFile`（文档请求纳入 requiresProductDelivery 与 deliveryIssues、成品请求 devTurn=false 也校验、按成果形态过滤告警、deliveryDisplayFiles 文档只展示文档 md 优先）；`DevSandbox.contentWarningItems` 对 PROSE_DOC_EXTS 不做省略占位告警；单测 32/32；版本 0.1.85/code 86；APK 49,450,353 字节 sha256 `6427ac55c4389506c5efcb79d0eb6ec0209d0e65194ee4456784834ba095ab29`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.85-20261223测试版.apk`（旧 v0.1.84 本地包已删）；未实机
  - v0.1.84：清理 `scripts/termux/`（13 文件）与 `core/dev/BuiltinShell.kt`；`TerminalScreen.kt` 重写为仅 Alpine 容器终端（自动离线初始化+初始化按钮，保留 tourAnchor），`MainActivity` 同步；清理 Navigation/SpotlightTour/ManualCatalog/ChatScreen/MiaoViewModel/README/assets docs 旧引用；新增 `core/dev/BoundedStream.kt`（`BoundedLineReader` 16k/行、`BoundedOutput` 16k头+24k尾分块、`posixTimeZoneFor`）；`LinuxEnv.run` 有界队列(512)背压、Bounded 输出、`Os.kill` 直接信号、轮询 20→100ms、TZ/git safe.directory、bash 优先；`DevEnvironment.isCharging` + `autoInstallDefaults` 仅非计量 WiFi+充电自动装大环境（lite 即时/手动/env_call 不受限）；`dev-env.json`+`bootstrap.sh` 14 项资产校验；新增 `docs/Aiqyll沙箱对比与优化.md`、`BoundedStreamTest` 5 项；版本 0.1.84/code 85；APK 49,442,249 字节 sha256 `ddf8064e20e4379c0f80bb9c509454e38b8f071630c4c4046b2af6ddfce85419`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.84-20261223测试版.apk`（旧 v0.1.83 本地包已删）；未实机
  - v0.1.83：新增 `scripts/termux/` 部署套件：`agent-enter.sh`（`proot-distro login <distro> --bind <HOST_APP>:/workspace --termux-home -- "$@"`，交互/`--command`/`--`/`--probe`/`--print-host-app`，默认 `/storage/emulated/0/Mychangwu` 回退 `$HOME/storage/shared/Mychangwu`，拒绝 `~/projects/myapp`）；`sync-outputs.sh`（源 `$HOST_APP/output` → `$HOME/ai_outputs/latest` + `sync.log`，file `<safe_name>.<ts>` / tree `<dir_basename>.<ts>/` 同分组留 3，两次 size/mtime 稳定或 `.done`，cp -a 原子发布不删源，仅轮转 latest，`POLL_SEC=5` 轮询兜底 + inotify 失败退回，mkdir 实例锁 + state 持久化）；`mcp-exec-command.sh`；`agent_openai_tools.py`（4 工具、两种运行模式、max_steps/墙钟/API 重试 3 次/破坏性拦截/Key 文件 600/脱敏日志/会话 JSONL）；launchers `agent-container.sh`/`agent-host.sh`；boot `00-start-sync`（wake-lock+pid 幂等）；profile 备选；config 模板；`setup-termux.sh`；README；本地模拟验证 file/tree 轮转、轮询、锁、boot 幂等、入口透传、Agent 沙盒；版本 0.1.83/code 84；APK 49,462,465 字节 sha256 `d9e3c31335c82283582a10acc7274313ad178e691d687784e4208d797f1e235f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.83-20261223测试版.apk`（旧 v0.1.82 本地包已删）；Termux 真机未验收
  - v0.1.82：`TaskDeliveryPolicy.deliveryDisplayFiles`（APP 仅展示 .apk、网页仅展示 .html 且 index 优先、其他保留全部）；`MiaoViewModel` `turnFiles.addAll` 加入 `apk_build`（修复交付只显示源码）、`turnApkBuilt` 无 apk 时按本轮时间窗补扫最新 APK、收尾仅挂过滤后成果、启动 `cleanupStaleStaging`、系统提示交付形态与工作区整洁；`ChatScreen` DeliveredFilesCard 全 APK 标题「已交付可安装 APK」+ 点击 `installDeliveredFile` 唤起安装器 + 「安装 ›」；`DevSandbox.searchFilesImpl` 全量统计总命中（limit 仅控展示条数与 limit 无关）、apk/dex 旧版本副本追加版本提醒、delete_file 支持目录说明；`DevWorkspace.cleanupStaleStaging`（其他/临时分析/auto_* >24h）；单测 23/23；版本 0.1.82/code 83；APK 49,462,473 字节 sha256 `26b3c381cc7cac007a47841f6932cfc14241465ff0a43825d589a68058d86379`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.82-20261221测试版.apk`（旧 v0.1.81 本地包已删）；未实机
  - v0.1.81：**`core/ai/TaskDeliveryPolicy`**（交付/完成判定抽取；APP/应用请求即使未写 APK 也要求构建 APK，排除网页/脚本/小程序；`deliveryIssues` 含最后工具失败未修复）；`MiaoViewModel` 收尾 `willComplete = contentReady && deliveryOk`，未通过时追加「本轮任务未完成」说明标红/不挂 turnFiles/不调用 onTaskDelivered 改 onTaskFinished(false)，`finishAssistant` 未完整一律 error=true；工具循环 `lastToolFailure` + `repeatedToolFailures`（同调用连续失败≥2 追加纠偏）；系统提示加任务完成铁律；**`ChatScreen`** 默认不包 SelectionContainer，快速双击/菜单选择复制进入 `selectingMessageId` 模式显示 `SelectionModeHint`，长按菜单复制全文/引用/重新回答/补充内容/选择复制；`PhoneFileScanner.isIndexHealthy/snapshotFromMeta`、不先删旧索引改原子 rename、meta 前复核、启动与 phone_files 缺失自动重扫 + 知识库摘要一致去重；`DevWorkspace.resolveTarget` 显式分类保留、`listFiles` 深度 12/`listFilesInDir`；`DevSandbox` list_files 分类/任意目录/未知报错、search_files 排序稳定；版本 0.1.81/code 82；APK 49,458,125 字节 sha256 `dac857aa4a760072f7af322795db9f576418d760040167ea8aa8877fcb1a3d59`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.81-20261221测试版.apk`（旧 v0.1.80 本地包已删）；未实机
  - v0.1.80：`DevSandbox.looksBinaryFile`（read_file 拒读二进制）；`runInSandbox`（路径映射/子目录列表/管道提示/去 shell_exec）；`stagePrivateAppFile`（/data/app APK Shizuku 中转 + 用完删）；`phone_files` 区分索引缺失；`env_check` PRoot df 提示；`env_list` purgeLegacyQuickFallbacks；**`apk_build`**（merge 分类项目文件、WebView/原生/最小示例、离线 aapt2+javac+d8+zipalign+apksigner、输出 `应用/<项目>/app-debug.apk` 并交付）；`PhoneFileScanner` scanLock+原子写+scannedAt；`MiaoViewModel` applyPhoneScanResult 新旧保护 + 截断自动续写 + 空正文续跑 + 提示词（一次性 APP/分段落盘/df/版本标签）；`ChatScreen` AssistantCard SelectionContainer + 时间戳长按操作；`MainActivity`/`MiaoViewModel` 去除会话文件夹（抽屉扁平、删除文件夹弹窗/移动/多选移动与 VM 文件夹方法、开发仅绑定项目目录）；`ToolRegistry`/`ToolPolicy` 注册 apk_build；`ManualCatalog`/`SpotlightTour` 文案；版本 0.1.80/code 81；APK 49,439,025 字节 sha256 `cf0efc057c04dcb1d626765a05604c7ac48af79a289af4ac30deda9660f10d42`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.80-20261221测试版.apk`（旧 v0.1.79 本地包已删）；未实机
  - v0.1.79：`LinuxEnv.killProcessTree` 重写（TERM 宽限 250ms + `/proc/<pid>/task/<tid>/children` 递归 SIGKILL 整棵 PRoot 后代树 + `processPidOf`）；`DevEnvironment.call(timeoutSec)` + `timeoutAdvice`（android 1800/reverse 1200/compile·quick 900/lite 1200，脚本 120→600）；`ensureQuickFallbackTool` 环境就绪/安装中不创建且补 PATH/JAVA_HOME/ANDROID_HOME，`autoRepair` 不再误导，成功调用 `removeQuickFallback`，`env_list` 弃用区展示 quick-*；`DevSandbox` env_call 解析 `timeout_sec/timeoutSeconds/timeout`；`MiaoViewModel.buildTurns` 旧工具输出折叠（最近 4 条完整）、`persistStreamingSoon` 2.5s、`repeatedAutoCount` 连续复述 2 次提前停续跑、系统提示更新；`CloudChatService` 空闲 180s/readTimeout 210s；版本 0.1.79/code 80；APK 49,466,093 字节 sha256 `704dbb14ee0a9cd30992c2fed93bfefe6ec9771b934e99c16b745abbe48a2c82`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.79-20261220测试版.apk`（旧 v0.1.78 本地包已删）；未实机
  - v0.1.78：`DevEnvironment.joinPrelude` 修复 prelude 与命令拼接（`fi` 后无换行→`/bin/sh: syntax error: unexpected word`，Android 环境所有 env_call 失败、无法编译 APK），android 超时 1800s；`MiaoStore` 落盘 pending + `MiaoViewModel` 0.7s 流式节流落盘 / `onPause` flush / 启动 `recoverInterruptedConversations` 恢复中断态（保留思考/正文/工具行 + 「重新对话」）；`turnImages` 每新回合重置、`QueuedSend.images`、队列弹出 `steer=false`；去重 `pendingPreview` 与 Toast；`WebBrowser` 手动逐跳重定向校验 + 仅 http(s)；`WebcatManager` 校验 sha256/包名/版本 + 外链 scheme + 弹窗去重；`gradle.properties` 去 daemon UTF-8 修复中文路径单测；版本 0.1.78/code 79；APK 49,453,213 字节 sha256 `f39dfe82535bbb4d34ea32b92abf158513f4594754c004593f8dee1c0769d496`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.78-20261220测试版.apk`（旧 v0.1.77 本地包已删）；未实机
  - v0.1.77：`DevEnvironment/DevSandbox/ToolRegistry`+`PhoneControl/ShizukuSupport/PrivilegedShell` 增 `onOutput` 逐行回传；`MiaoViewModel` 工具进度协程刷实时输出尾巴 + `promotePendingSend`/`cancelPendingSend`；`ChatScreen` 工具行「正在调用工具」+执行中动态、`StreamingStatusPill` 去两按钮、`PendingSendsStrip` 右侧三按钮；`SpotlightTour` 新增 `api` 步 + `SettingsAiScreen` 锚点；版本 0.1.77/code 78；APK 49,446,213 字节 sha256 `4b808a9babb9899907554ad9a2dd9dad47b008561df3d3808463268c6a014113`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.77-20261220测试版.apk`（旧 v0.1.76 本地包已删）；未实机、未跑单测

## 2. 下一步（按优先级）

1. 真机验收 v0.2.00：模拟器 API34 已用本地流式模拟服务实测会话执行中新建/切换对话不中断、新会话无绑定、跨会话排队「等待发送」自动续发、余额/桌宠/台词气泡视觉；真机复核悬浮窗气泡显示（OverlayBubble 未实机截图）、真实模型长回复期间切换/后台保活、多会话排队体验

1. 真机验收 v0.1.99：沙盒新建未授权报错旁「去授权」→ 系统所有文件访问权限页 → 授权返回自动刷新可创建（模拟器 API34 已实测通过）；用真实云端 Key 复测多步工具循环不再出现 12 次工具调用提示、任务未完成持续执行、outside_workspace 确认卡片允许后仅本次重跑/拒绝保持未执行

1. 真机验收 v0.1.98：模拟器 API34（qyra34）已实测通过的项目按钮显示/隐藏与不遮挡、本地 SAF 绑定/解除、沙盒空名/重名报错与 slug 冲突、快选置顶、侧栏继承、重启/覆盖安装恢复、长按说话松手结束、面板返回键与侧栏绑定先收抽屉，在真机复核厂商长按手势、真实麦克风识别准确率、SAF 云盘 provider

1. 真机验收 v0.1.97 / v0.1.96：长按说话松手结束、新会话项目绑定按钮不遮挡/已有对话隐藏、apk_build 沙盒项目根构建与补扫、本地/沙盒双来源绑定与快选、工具层当前工作目录与 outside_workspace、侧栏沙盒继承

1. 真机验收 v0.1.91：语音输入识别回填与 TTS 播报（无引擎/语音包提示）、主题切换后「回到最新消息」半透明主色同步、设置「个性」保存/清空称呼与 AI 按配置称呼、旧「朋友」前缀消息与流式输出清洗、「安装包」入口更名

1. 真机验收 v0.1.90：通知/灵动岛发光圆点；上滑出现回到最新消息按钮并定位；思考过程展开/收起与完整思考链；自动标题/项目名（示例「搜索桌面应用APP开发」）与手动改名保护

1. 真机验收 v0.1.89：通知/灵动岛进度游标为水平向右箭头；续修轮次 APK 已生成时交付卡只显示 APK（不显示 mkmanifest.py）；坏 APK/安装失败点击后弹窗显示可复制原因；APK 交付行点按直接安装

1. 真机验收 v0.1.88：交付 APK 点击可安装（不再「安装包已损坏」）；有 Root/Shizuku 时点击交付 APK 自动静默安装成功，无权限时走系统确认页安装成功且错误原因友好；真机 arm64 上 `axml_dump`/`apk_info` 解析正常；通知与灵动岛显示阶段+步数+进度总结

1. 真机验收 v0.1.87：设置页手动/自动安装 Android 环境，确认 sdkmanager 走腾讯云镜像且 arm64 下载 ARM 工具包替换成功（日志出现「ARM 工具包已就绪」）；`env_call name=android command="aapt2 version && zipalign"` 在手机正常执行不再 Exec format error；发「开发一个 XX APP」→ `apk_build` 在手机真实编译出可安装 APK；会话中 AI 写入文件条目执行时显示加载旋转动画与「写入中」，点击展开显示实际写入文件内容/调用参数/AI 思考链，完成后展开仍以实际内容为主、不是只有「已写入」；会话执行期间 @ 图标旁无终止键，无输入时发送键为红色停止键可立即停止，有输入时发送键为绿色插话发送、长按可停止

1. 真机验收 v0.1.86：发「再次全面自检排查，说出所有问题」执行 system_info/env_check/list_files 后输出「继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。」会自动续跑并真正调用 apk_build，直到问题解决或明确说明阻塞；最终答案（含「已完成」/长总结）与「接下来你可以…」建议不被反复续跑

1. 真机验收 v0.1.85：发「再次全面自检排查，说出所有问题」只回一句计划时会自动续跑并真正调用工具；AI 写完 md 报告后交付卡片显示 md、点击预览正常；发「生成自检报告 md 文档」无文件时会自动续跑补齐；自检探针脚本的告警不拦截文档交付；普通问答（「解释一下这个函数」）不被误续跑

1. 真机验收 v0.1.84：终端仅 Alpine 容器并可自动初始化执行 `pwd && ls /root/workspace`；长输出/`yes` 不 OOM 不卡死；`sleep 600` 超时/取消无残留进程；`date` 时区与手机一致；共享存储 git 不再 dubious ownership；未充电 WiFi 启动不自动下载大环境、充电后继续；`env_check` 正常

1. 实机验收 v0.1.82：发「开发一个 XX APP」→ 对话交付卡片只显示 `app-debug.apk`（不混杂 Java/XML/HTML 源码）且点击弹出系统安装器；发「做网页」→ 交付卡片只显示 HTML；连续两次不同 limit 的 `search_files` 总命中数/扫描数一致；分析旧版本本应用 APK 出现「版本提醒」；重启后 `其他/临时分析/auto_*` 超过 24h 的副本被自动清理

1. 实机验收 v0.1.81：AI 回复**快速双击**进入自由选择复制并可拖选任意段落/点完成退出；长按显示「复制全文/引用/重新回答/补充内容/选择复制」；要求「开发一个 APP」只写 HTML 时会自动继续直到 `apk_build` 成功，未完成会标红提示「本轮任务未完成」且不显示交付文件卡片；`run command="echo x > 其他/…"` 提示与实际路径一致；`list_files category=应用/代码/截图` 正常、未知分类报错；手机文件索引缺失时启动/`phone_files` 自动重扫恢复且知识库数字与 stats 一致；`search_files` 两次扫描数稳定

1. 实机验收 v0.1.80：长按 AI 回复正文可拖选任意段落复制、长按时间仍可复制全文/引用/重新回答；会话抽屉扁平无文件夹/无移动入口；发「开发一个 XX APP 并编译 APK」一次对话内调用 `apk_build` 产出真实可安装 app-debug.apk（失败看 build 日志）；read_file 读 APK 被拒并给分析工具；run ls /root/workspace 有输出、管道提示改用 lite；phone_files 索引缺失提示重扫并能恢复；/data/app APK 自动中转后可分析

1. 实机验收 v0.1.79（体检测试报告 B1–B7）：env_call 超时/取消后无残留 PRoot 子进程；长任务用 timeout_sec 与 /tmp 写法能成功；环境已就绪不再生成/展示 quick-* 误导兜底（并清理历史残留）；长会话响应加快；流式长思考 180s 内不断流；重复说明提前停止续跑

1. 实机验收 v0.1.78：Android 应用开发环境 env_call 不再报 `syntax error: unexpected word` 并能执行 gradle 编译 APK；对话执行中切后台/杀进程重启后思考与正文保留并显示「重新对话」；排队消息重新编辑/立即读/取消、多模态发图后续纯文本不串图

1. 实机验收 v0.1.77：长命令（env_call/device_shell）执行中工具行实时输出、状态条无立即读/排队读取、待发送条右侧立即读/重新编辑/取消、引导「配置 API」步高亮

1. 实机验收 v0.1.76：待开发.md 清单维护流程、版本详情裁剪后开发文档可读性；并按 `docs/待开发.md` 推进真机验收与云端 Key 联调

1. 实机验收 v0.1.75：内置环境多选导出（勾选多个→导出所选到自定义目录）与多选导入（导入目录勾选多包批量安装）；AI 开发输出规范行为（普通对话不生成文件、开发任务自动建独立文件夹并写开发文档）

1. 实机验收 v0.1.74：运行日志实时刷新与「复制全部」、聚光灯引导第 12 步点下一步不闪退、引导步骤列表无第 9 步、输入框无项目绑定、记忆自动记录/提炼与知识整段注入、内置环境真实导出到自定义目录并可从自定义目录导入安装

1. 实机验收 v0.1.73：工作台底部四格功能栏（使用手册 / 扫描文件 / 产物 / 设置）等宽对齐与点击；使用手册「功能引导」逐项检查 26 步聚光灯是否与真实按钮重合、抽屉/工作台步骤自动展开、跳过按钮避让、遮罩封锁操作与结束恢复页面栈

1. 实机验收 v0.1.72：顶栏恢复样式且无工作台按钮；工作台底部「使用手册」「扫描文件」入口；扫描页递归文件夹分布/分类/压缩包；使用手册聚光灯引导高亮、遮罩操作封锁、右上角跳过/完成、结束恢复页面栈
2. 实机验收 v0.1.71（仍适用：独立扫描页权限/进度条/分类/压缩包）与 v0.1.70（统计融合、超级详情、双击返回、备份恢复、更新检测/免责声明、phone_files、简洁图标）
3. 实机验收 v0.1.69/v0.1.68 及更早历史项
4. 后续批次：真实云端 Key 验证 browse/subagent/长文本；本地 MNN/语音/RAG；MCP OAuth/stdio

## 3. 最近一轮做了什么

### 2026-12-25 17:10 — v0.2.03：AI 工具调用环境对齐 Aiqyll（原生 function calling 全链路）（versionCode 104）
- 需求：保持现有交付方式与其他功能 UI 不变，将工具调用环境调整为 Aiqyll 同款实现，对齐触发、参数组织、执行流程、结果解析、异常处理、中间过程与最终结果格式。
- 改动：`CloudProtocols.kt`（ChatTurn/StreamState/ToolCallAcc/ChatChunk.ToolCall、`sanitizeTurnsForRequest` 配对清理、OpenAI Chat+Responses / Anthropic / Gemini 的 tools 声明与原生 tool 回放、流式工具调用聚合、endChunks、DeepSeek reasoning_content 工具轮回传、Anthropic 后续工具轮关 thinking）；`NativeToolCatalog.kt`（32 内置工具 Schema、外部 MCP 原生工具、Aiqyll 风格 ToolResult JSON/模型投影）；`CloudChatService.kt`（tools 透传/ToolCall 转发/[DONE] flush）；`Models.kt`+`MiaoStore.kt`（toolCalls/toolCallId/toolResultJson/toolModelResult 持久化）；`MiaoViewModel.kt`（nativeTools 下发、原生调用优先执行、MCP 原生分支、结果投影写回、系统提示改原生协议）；`TurnContinuationPolicy` 输出规范标记。
- 验证：离线 compileDebugKotlin / testDebugUnitTest **147/147** / assembleDebug 通过；模拟器 qyra34 API34 + 本地 mock SSE 实测：请求含 32 tools + tool_choice=auto；分片 tool_calls 聚合执行 system_info；第二轮含 assistant tool_calls + role=tool/tool_call_id + success JSON 并显示最终答复；UI 不变；APK 108,236,448 字节 sha256 `4b0cd4aae2d349615f783b508fc0ae9e3e2d716ea7f2a061acfd970715eb41ab`；归档 `e开发产物/测试版/a沐云杪AI-v0.2.03-20261225测试版.apk`；未真机。

### 2026-12-25 14:20 — v0.2.02：几秒结束修复（BUILTIN_ENV_CALL）/ dev_call 纠偏 / 抽屉仅 AI 页 / 余额 Aiqyll 卡片（versionCode 103）
- 需求（附 3 张截图）：修复发消息几秒就结束；侧边菜单栏仅主页 AI 页可侧滑；修复裸 `<BUILTIN_ENV_CALL>` 不执行与「不存在占位工具 dev_call」；余额改 Aiqyll 同款；继续开发。
- 根因：裸 `<BUILTIN_ENV_CALL .../>` 不在解析/剥离链路内，正文被当最终答复结束（`TurnContinuationPolicy` 也不命中）。改动：`DevSandbox` 新增 `findBuiltinEnvCalls`/`parseTagAttributes`/`stripBuiltinEnvCalls`/`trimPartialBuiltinTail`，`parseCalls/stripCalls/stripStreamingCalls/hasUnfinishedCall` 接入；`TurnContinuationPolicy` 残留标签安全网；`resolvePlaceholderCall`/`inferToolFromArgs` 扩展并识别 env_call；`MainActivity` 抽屉手势仅 `Screen.Chat`；`WhaleBalance.kt` 重写为 Aiqyll 可展开卡片（桌宠保留头部左侧），`Models.Balance` 增加 granted/toppedUp/available，`CloudChatService` 解析 DeepSeek 构成，`ChatScreen.ComposerTopRow` 自然高度；系统提示增加思考克制。
- 验证：离线 compileDebugKotlin / testDebugUnitTest **136/136** / assembleDebug 通过；模拟器 qyra34（API34）实测：余额卡收起/展开截图核对、AI 页右滑出抽屉且设置页右滑不出、mock SSE 第 1 轮返回裸 BUILTIN_ENV_CALL→审批卡→执行→第 2 轮最终回复（不再几秒结束）、顶栏运行中「缓存命中率 50%」；APK 107,562,671 字节 sha256 `4d2862ff99546777f6ea35bb23f7f7c1418c3ccdb4c94fcd7a74cc5eb3770745`；归档 `e开发产物/测试版/a沐云杪AI-v0.2.02-20261225测试版.apk`；未真机。

### 2026-12-24 23:18 — v0.2.01：顶栏缓存文案 / 输出摘要化 / 思考 Token 成本控制 / 多会话并发开发 / 裸 invoke 与 env_call 容错（versionCode 102）
- 需求（附 3 张报错截图）：运行中顶栏由「云端」整体变为「缓存命中率」；AI 开发输出用结果摘要/关键变更/必要提示替代堆代码；历史 thinking/reasoning 不再作为输入计费、流式 reasoning 与 reasoning_content 去重、Claude budget_tokens/OpenAI reasoning_effort 限推理、监控 thinking_tokens 占比；截图裸 `<invoke>` 未执行与 env_call 缺 name 报错；多会话同 API 同模型并发开发；完成后继续开发未完成项。
- 改动：`CloudProtocols.kt`（`sanitizeTurnsForRequest`/`stripThinkingBlocks`/`extractInlineThinking`/`parseThinkingTokens`、`StreamState.reasoningField+acceptReasoning`、`Usage.thinkingTokens`、Anthropic budget 上限、三家协议请求清洗）；`MiaoViewModel.kt`（`streamingConversationIds`、`cacheHitRateByConv`、`lastThinkingTokens/lastRoundOutputTokens`、`chatJobs`/`steerAbortConvIds`/per-conv `turnImages`·`turnApprovedToolsByConv`·`turnBrowseReadsByConv`·`steerCarryByConv`·`turnFailuresByConv`、`sendMessage` 按目标会话忙碌、`stopGeneration(convId)`、`buildSystemPrompt(convId)` + 输出规范 + env_call 提示、Cost 日志）；`DevSandbox.kt`（裸 invoke 识别/剥离、env_call 缺 name 默认 lite）；`MainActivity.kt`/`ChatScreen.kt`/`WhaleBalance.kt`/`SettingsUsageScreen.kt`；单测新增 8 项。
- 验证：离线 compileDebugKotlin / testDebugUnitTest **132/132** / assembleDebug 通过；APK 107,549,247 字节 sha256 `a9a553d84b1a3171ce334b53d886e1179bfe01e07c00bfecb542ce834b10f0fe`；归档 `e开发产物/测试版/a沐云杪AI-v0.2.01-20261224测试版.apk`（旧 v0.2.00 本地测试包已替换删除）；并发与真实云端思考占比需真机/模拟器复核；未真机。

### 2026-12-24 22:10 — v0.2.00：会话执行中切换/新建对话不中断 + 新对话无绑定 + 悬浮球气泡/余额/桌宠美化（versionCode 101）
- 需求：修复会话执行中切换新对话中断；新对话默认无任何绑定目录、不继承上个会话；美化悬浮球气泡、余额显示、桌宠；参考 dsh-Go 与 Aiqyll。
- 根因：`newConversation`/`switchConversation` 开头无条件 `stopGeneration()`，且全局 `streaming` 让新会话显示旧任务执行态。修复：`streamingConversationId` 按会话隔离；新建/切换/酒馆会话不再停止；删除/清空仅影响执行中会话时停止；`sendMessage(targetConvId)` 支持跨会话排队（其他会话执行中发送排到目标会话，完成后自动续发且不切换当前查看会话）；UI 按当前会话显示执行态/发送键/待发送条（跨会话「等待发送」）。
- 新对话无绑定：`SandboxProjects.newConversation` 替代继承，`newConversation()` 生成全空绑定字段；单测更新为 `newConversation_startsWithoutAnyBinding`。
- 视觉：`OverlayBubble.kt`（球展开光环/渐变底/拖动缩放；气泡微渐变+主色描边；状态点/阶段词/圆形收起键；标题链接卡；自绘圆角进度条+百分比；排版/tnum）；`WhaleBalance.kt`（渐变胶囊/语义边框/状态圆点呼吸/等宽数字、修复消耗副行恒红；桌宠地面投影、Crossfade 动作切换、待机呼吸、y 不钳 0 可跳跃、2dp 间距、台词气泡 14dp 圆角+阴影）。
- 验证：离线 compileDebugKotlin / testDebugUnitTest **124/124** / assembleDebug 通过；模拟器 qyra34 API34 + 本地 OpenAI 兼容流式模拟服务（10.0.2.2:8765，逐字 0.32s ≈ 12s）实测：A 流式中新建 B，A 完整 41 字回复未中断、B 无执行态且 chip 为「项目」未绑定（旧会话绑定保留，DataStore 新会话字段全空）；A 执行中在 C 发送「bb」显示「等待发送」、A 完成后 C 自动收到完整回复；截图核对余额/桌宠/台词气泡；无 FATAL。悬浮球气泡未开启悬浮窗权限实机截图，真机待验。
- APK 107,535,871 字节 sha256 `cf6d15ec0ad89d9f35ce141e5ad9d329f0d5baa4f14c2d456cdbb34b2bd235a3`；归档 `e开发产物/测试版/a沐云杪AI-v0.2.00-20261224测试版.apk`（旧 v0.1.99 本地测试包已替换删除）；业务提交 `3645fcc` 已推送 main；发布 Pre-release v0.2.00 并清理旧 v0.1.99 Release/tag；未真机。
- 已知未做：悬浮球气泡实机截图；真机多会话长任务后台保活；历史真机验收项；本地目录 apk_build 不支持不变。

### 2026-12-24 20:10 — v0.1.99：沙盒未授权「去授权」引导 + AI 工具循环任务完成驱动 + outside_workspace 确认后继续执行（versionCode 100）
- 需求：补所有文件访问权限授权引导入口（报错旁「去授权」、返回刷新、仅未授权失败显示、跳转失败降级、不新增权限/不改目录创建与报错语义）；优化 AI 工具调用（任务未完成前一直运行、不再出现「已达到本次最多连续 12 次工具调用…」提示，参考 aiqyll 与 dshgo）；完成后继续开发未完成功能。
- 授权引导：`ui/ProjectBindSheet.kt` 复用 `DevWorkspace.needsAllFilesAccess` + `OnAppResume`；模拟器 qyra34（API34）实测：未授权创建 AuthTest 报错+去授权且不建目录；点去授权跳转 `com.android.settings/.spa.SpaActivity`（沐云杪AI 所有文件访问权限页）；系统页打开开关返回后报错消失、显示「已获得所有文件访问权限，可以重新创建项目了」、按钮隐藏，再点创建成功生成 `projects/authtest/` 并绑定；已授权后空名/重名报错均无去授权且不建目录；禁用 Settings 包模拟跳转失败显示降级文案、应用保持前台无崩溃（后已重新启用 Settings）；最终 v0.1.99 包覆盖安装冒烟通过；全程无 FATAL。
- 工具循环：新增 `core/ai/AgentLoopPolicy.kt`；`MiaoViewModel.kt` 移除 12 步/600 秒/自动续跑 12 次硬上限与中断提示，截断独立计数上限 12、协议轮次 120、复述停止保留，系统提示改持续执行；参考 Aiqyll StatefulAgentWorkflow（无迭代上限、工具批次结果回填继续、截断续写、上下文压缩）与 dsh-Go（Agent 循环仅并行工具调用上限、长任务持续到完成/取消、失败回合可继续）。
- 继续开发：`outside_workspace` 确认卡片允许后仅本次调用 `allowOutside=true` 重跑（`ProjectWorkspace.resolve`、`DevSandbox.execute` 全链路透传、`ToolRegistry`、`ToolPolicy` 标题、`MiaoViewModel.awaitApproval`/`executeDevCall`）；拒绝保留失败并提示改用项目内路径；`content://` 仍拒绝。
- 验证：离线 compileDebugKotlin / testDebugUnitTest **124/124** / assembleDebug 通过；APK 107,521,471 字节 sha256 `28c4f71973a1ba3177c85e29d43eedc516f5a8ead4275f629a50f2ee8724a6de`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.99-20261224测试版.apk`（旧 v0.1.98 本地测试包已替换删除）；业务提交 `9361602` 已推送 main；发布 Pre-release v0.1.99 并清理旧 v0.1.98 Release/tag；未真机（真实模型多步循环与确认卡片点击重跑需真实云端 Key 复核）。
- 已知未做：真机验收历史项；本地目录项目 apk_build 仍明确不支持；MCP OAuth/stdio、本地模型推理等未开工方向不变。

### 2026-12-24 16:48 — v0.1.98：模拟器功能测试 + 项目绑定面板返回键 / 侧栏绑定先收抽屉（versionCode 99）
- 需求：进版开发完成后进行模拟器测试功能操作，发现 bug 并修复。
- 模拟器实测（qyra34 · API34 · 1080×2340 · adb 无窗口）：`adb install -r` 覆盖安装 v0.1.97，逐项操作：项目按钮仅空会话显示且键盘弹起不遮挡、发送首条消息后隐藏、已有对话隐藏；SAF 选 Documents 绑定/解除（projectType=local、projectSlug=null）；沙盒新建空名「项目名称不能为空」、重名「已存在同名项目」、未授权所有文件访问时「无法写入公共目录 Mychangwu（请先授予所有文件访问权限），项目未创建」且不落目录；授予后创建 `projects/demo-app`、`projects/second-app`；磁盘已有 `projects/foo-bar` 时新建「Foo Bar」生成 `foo-bar-2`；快选「选择」即时绑定并关闭、lastUsedAt 置顶（DataStore 核对）；沙盒会话下「新对话」继承 Demo App 且不重复建目录；`am force-stop` 重启与覆盖安装后列表/绑定/chip 恢复；长按说话按住显示「正在聆听…松手结束」、松手结束、首次授权后不自动开录、Vosk 加载正常、无麦克风提示「没有识别到语音内容，请再试一次」；全程 logcat 无 FATAL。
- 发现 bug 与修复：① 输入框项目面板按系统返回键不关闭，穿透触发主页「再按一次返回桌面」→ `ChatScreen.kt` 引入 `BackHandler`，`projectSheetOpen` 时收起面板；② 侧栏长按「更改项目绑定」面板返回键无效且叠在未收起抽屉上（遮罩 64dp 断层）→ `MainActivity.kt` 新增 `bindConv != null` 的 `BackHandler`，`onBindDir` 先 `drawerOpen = false`；主页双击返回仍正常。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 116/116 / assembleDebug 通过；APK 107,514,807 字节 sha256 `31692eb1e7bf3ffac2269b193f3a7e39dd9cd559a8aa91a58a206cd0f81bce83`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.98-20261224测试版.apk`（旧 v0.1.97 本地包已替换删除）；业务提交 `9845a7d` 已推送 main；发布 Pre-release v0.1.98 并清理旧 v0.1.97 Release/tag；最终包已在模拟器复测通过；未真机。
- 已知未做：v0.1.96/v0.1.97 历史待真机项；本地目录项目 apk_build 仍明确不支持；outside_workspace 审批后继续执行未做。

### 2026-12-24 16:25 — v0.1.97：语音长按说话松手结束 + 项目绑定按钮仅新会话显示/防重叠 + apk_build 沙盒项目根（versionCode 98）
- 需求：语音长按输入/松手结束；优化项目绑定按钮与输入框背景文字不重叠；修复项目目录选择在已有对话显示、不在新会话显示的 bug，改为已有对话页面隐藏绑定按钮（侧栏长按修改）；完成后继续开发未完成功能。
- 改动：见上「做到哪了 v0.1.97」；新增 1 项单测（apk_build 本地目录拒绝）；同步文档/台账/待开发/决策。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 116/116 / assembleDebug 通过；APK 107,514,219 字节 sha256 `0da492ccce8cc69daa6592ac2b6aaf96844fa0c993b30302e284d906918f47bc`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.97-20261224测试版.apk`；业务提交 `852d352` 已推送 main；发布 Pre-release v0.1.97 并清理旧 v0.1.96 Release/tag；未实机。
- 已知未做：本地目录项目 apk_build 仍不支持（容器只挂载 Mychangwu，现明确报错）；outside_workspace 审批后继续执行未做；语音推按手势/Vosk 持续录音/模型首次加载需真机复核。

### 2026-12-24 15:40 — v0.1.96：输入框首次绑定 + 本地/沙盒双来源 + 沙盒项目快选 + 当前工作目录工具层 + 侧栏继承（versionCode 97）
- 需求：在 Kotlin+Compose+DataStore JSON 工程扩展「输入框首次绑定 + 侧栏项目文件夹」；会话新增 projectType/projectName/projectSlug/projectDir；DataStore 平级持久化 sandboxProjects；绑定面板双来源（本地 SAF / 沙盒新建+快选）；工具层只认 projectDir+projectType 统一当前工作目录、根外绝对路径 outside_workspace；侧栏新会话继承沙盒字段不重复建目录；输入框内右上角按钮首次对话后显示。
- 改动：见上「做到哪了 v0.1.96」；新增 3 个测试文件共 19 项；文档/台账/决策同步。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 115/115 / assembleDebug 通过；APK 107,509,131 字节 sha256 `aaf0b0e363896833bfc876990c978ef3eabcaf10ada2a048a32bb8fd28c9ba6d`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.96-20261224测试版.apk`；业务提交 `82678c2` 已推送 main；发布 Pre-release v0.1.96 并清理旧 v0.1.95 Release/tag；未实机。
- 已知未做：`apk_build` 仍走旧分类项目逻辑（scoped 项目根编译交付待补）；`outside_workspace` 仅返回失败并提示等待用户确认，不自动继续执行根外写入；SAF 仅支持可映射到外部存储的目录，云盘 provider 明确报错工作目录不可用。

### 2026-12-24 14:50 — v0.1.95：Vosk 内置离线语音识别 / OPPO 自动填充修复 / 新应用图标 / 更多功能与设置归位 / 个性三分类 / 使用统计分页（versionCode 96）
- 需求（附截图+图标）：① 语音输入改内置本地识别不接云端；② OPPO/真我长按输入框不弹自动填充；③ 图二图标换应用图标；④ 备份与恢复/运行日志/内置环境移入更多功能，移除后台任务，其他更多功能不得迁入设置；⑤ 记忆库与个性与语音整合为个性页三个按钮；⑥ 使用统计重排分页；继续未完成。
- 改动：`app/libs/vosk-android-0.3.47.aar`、`jna-5.13.0.aar`、`assets/vosk-model-small-cn-0.22.zip`；`MiaoSpeech.kt` 完全重写本地 Vosk；`SpeechUtils.kt` 中文规范化；`ChatScreen.kt` 输入框改 EditText 并去云端；`MainActivity.kt` 兜底；图标 mipmap；`SettingsCenterScreen.kt`/`AllFeaturesScreen.kt` 归位；`SettingsPersonaScreen.kt` 三分类 + `MemoryScreen.kt` MemoryContent；`SettingsUsageScreen.kt` 分页；版本 0.1.95/96；单测 96/96。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 96/96 / assembleDebug 通过；APK 107,438,543 字节 sha256 `e9c4eb7502b0e19d0c0487c1a1576964f6b5ba60c3c41afe1949e4e37c82d4e4`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.95-20261224测试版.apk`；未实机。

### 2026-12-23 23:20 — v0.1.94：内置语音识别 / 播报可停止 / 禁用自动填充 / 参考 Aiqyll+dsh-Go 省 Token / 设置归并 / 上下文缓存可视化（versionCode 95）
- 需求（附错误码 5 截图）：① 内置语音识别；② 播报播放中显示停止图标可点击停止；③ 解决长按输入框触发自动填充；④ 参考 aiqyll 与 dshgo 省 Token；⑤ 设置同类项归并、更多功能只留设置之外；⑥ 继续开发未完成项。
- 改动：`MiaoSpeech.kt`/`SpeechUtils.kt`（新增）、`MiaoVoice.kt`、`ChatScreen.kt`（语音状态条/播放停止/长按消费）、`MainActivity.kt`（禁用自动填充）、`ToolOutputCondenser.kt`（project）、`ToolRegistry.kt`、`ContextWindowPolicy.kt`（校准/4 轮/1400 摘要）、`MiaoViewModel.kt`（tokenPerChar/setSpeechConfig/240 字折叠）、`CloudProtocols.kt`（Anthropic cache_control）、`Models.kt`/`MiaoStore.kt`（语音配置持久化）、`SettingsPersonaScreen.kt`（语音识别卡）、`SettingsCenterScreen.kt`/`AllFeaturesScreen.kt`/`MemoryScreen.kt`/`SettingsConversationScreen.kt`（设置归并）、`SettingsUsageScreen.kt`（上下文与缓存卡片）、单测 96/96。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 96/96 / assembleDebug 通过；APK 49,674,401 字节 sha256 `34d5133e1fa544cfad95cf6bd5669a339d73ea97b80e4703ab5b718117d1dcd7`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.94-20261223测试版.apk`；未实机。

### 2026-12-23 22:28 — v0.1.93：回底 1000dp / 长按余额设置 / 语音服务兜底 / 顶栏固定与缓存命中率 / Token 上下文工程改造 / 全屏输入滚动 / 报错修复（versionCode 94）
- 需求（附 3 图）：① 回底改为上滑 >1000dp；② 长按余额进入余额设置修改；③ 解决无可用语音服务；④ 修复 edit_file/aapt2 报错；⑤ 顶栏长时间不变标题栏、保持常规|AI；⑥ 云端运行中显示缓存命中率；⑦ Token 消耗治理（工具压缩→Prompt Cache→滑动窗口/70%摘要/阶段切换→模型路由；build.sh/按需 schema/max_steps=12/600s/失败快摘）；⑧ 全屏输入长文本可下拉随字体扩展；继续补未完成。
- 实现：`ToolOutputCondenser.kt`、`ContextWindowPolicy.kt`、`ModelRouter.kt`、`BuildScriptGuard.kt`（均新增）；`CloudProtocols.kt` Usage.cachedTokens；`MiaoViewModel` 精简系统提示/动态尾注入/路由/墙钟/实测缓存率/上下文策略；`ToolRegistry` promptGuide/corePromptGuide + BuildScriptGuard + 输出压缩/失败摘要；`DevSandbox.editFileImpl` 别名 + aapt2 自动 repair 重试；`DevEnvironment.repairAndroidArmTools`；`SettingsAiScreen` 路由卡；`MainActivity` 固定切换/缓存率；`WhaleBalance` 长按设置弹窗；`ChatScreen` 语音兜底+权限+全屏滚动+1000dp；Manifest RECORD_AUDIO；单测 87/87。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 87/87 / assembleDebug 通过；APK 49,635,805 字节 sha256 `78710a20f08eaa0a5d298ef8aae7b7cb5979ad0fff75e5540a9ec1f4049b8db2`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.93-20261223测试版.apk`；未实机。

### 2026-12-23 18:55 — v0.1.92：日志仅异常/后台保活迁入/语音播放键与个性声音提示词/长按语音/截图报错修复/状态框与回底阈值/余额与预警/省Token（versionCode 93）
- 需求（附 5 图）：① 运行日志只记报错异常（参考 Aiqyll）；② 后台运行与保活迁入设备控制与权限；③ 语音播报改时间旁小播放键；④ 个性支持设置/导入播报声音与修改默认提示词；⑤ 移除语音按钮改长按输入框语音输入；⑥ 修复截图报错（run sed/管道、交付误判 APK、aapt2 架构不匹配）；⑦ 运行中固定「思考中」状态框且位于输入框上方第一位、其他按钮在上方；⑧ 回底按钮上滑阈值、优化 Token、余额点击显示消耗/完成后显示总消耗/DeepSeek 余额预警跳充值页；继续补齐未完成功能。
- 改动：`FileLogger.kt`/`RunLogScreen.kt`、`BackgroundKeepAliveSection.kt`（新增）/`BackgroundTasksScreen`/`SettingsPhoneControlScreen`/`SettingsCenterScreen`、`ChatScreen.kt`（时间旁播放键、长按语音、状态框顺序、200dp 阈值）、`MiaoVoice.kt`（`PersonaConfig`/`queryVoices`/导入音频 MediaPlayer）、`SettingsPersonaScreen.kt`（声音/导入/默认提示词）、`Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`（`PersonaConfig`、`totalCost`、`balanceAlertLow`、`recordUsage`、`setBalanceAlertLow`）、`WhaleBalance.kt`、`SettingsUsageScreen.kt`、`DevSandbox.kt`（run→lite）、`TaskDeliveryPolicy.kt`（appNoun 收紧）、`LinuxEnv.kt`（aapt2 ELF 校验）、省 Token（知识 6×420、工具 3 条+480 折叠）。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 74/74 / assembleDebug 通过；APK 50,235,631 字节 sha256 `428b87c8de7ce54ff047b32db755d5c2fc0010db2543100679b03742f663a88a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.92-20261223测试版.apk`；未实机。

### 2026-12-23 16:40 — v0.1.91：移除固定称呼前缀 / 回到最新消息主题半透明 / 安装包更名 / 设置个性 / 语音输入与播报（versionCode 92）
- 需求（用户附 2 图）：① 全局移除 AI 输出及展示文本固定前缀「朋友」；② 回到最新消息按钮改主题色半透明并随主题切换；③ APK 安装包资源更名「安装包」并更新引用；④ 设置新增「个性」自定义 AI 对用户称呼，未设置不添加固定称呼；⑤ 检查补齐未完成/占位功能。
- 改动：`core/ai/ReplyTextSanitizer.kt`（新增，5 项单测）；`MiaoViewModel` 流式/落盘/自动提取/系统提示清洗 + `setPersonaAlias` + 个性称呼独立注入；`MiaoStore` 旧消息/旧记忆迁移；`ChatScreen` 显示/菜单清洗、回底按钮半透明主题色、附件入口更名「安装包」、语音输入与语音播报；`core/device/MiaoVoice.kt` + `core/ai/VoiceTextPreparer.kt`（新增，4 项单测）；`ui/settings/SettingsPersonaScreen.kt` + 设置入口 + `Screen.SettingsPersona` 路由/恢复；手册与待开发清单同步。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 73/73 / assembleDebug 通过；APK 49,554,849 字节 sha256 `c30ad37c0227c587ce3a0b5bf74c4ec544b7ded861d5006be54ae01f00b4f108`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.91-20261223测试版.apk`；未实机。

### 2026-12-23 15:25 — v0.1.90：发光圆点通知游标 / 回到最新消息按钮 / 思考链展开收起 / 标题项目自动生成（versionCode 91）
- 需求（附 0 图，当前专家：程枢）：① 消息通知箭头换成带发光效果的圆点；② 上滑浏览历史离开最新位置显示返回最新消息按钮，点击滚动定位；③ 思考过程支持点击展开/收起并展示完整思考链；④ 项目名和会话标题按对话内容自动生成并更新（「开发可以搜索桌面上应用的APP」→「搜索桌面应用APP开发」）；⑤ 检查补齐未完成功能、确保界面状态与交互一致。
- 根因：ProgressStyle 用的是上一版直箭头图标；聊天列表只有自动贴底没有回底按钮且发送时未恢复跟随；ReasoningStrip 展开态与 active 绑定导致思考中无法收起/只显示三行窗口、工具详情思考链被裁 6000 字；会话标题仅取首条用户消息前 24 字、项目名旧正则剥掉动作词得到「可以搜索桌面上应用的APP」，无 titleAuto/projectAuto 标记无法区分手动命名。
- 改动：见「做到哪了 v0.1.90」。
- 模拟器验证：API34 qyra34 + 临时 debug DebugSeedActivity（已删除，最终 APK 确认不含）注入 20 条消息：`ic_notif_glow_dot` drawable 加载 PASS；思考条默认折叠「思考 · 首行… 展开」→ 点击展开「思考 · 完整思考链 / 收起」且完整文本（含 FULL_CHAIN_END_MARKER）出现在 UI 树 → 再点收起；上滑显示「回到最新消息」→ 点击后回到最新消息（思考条 bounds 回到 1321–1393）且按钮消失；最终 APK 安装启动 versionName 0.1.90/versionCode 91。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 64/64 / assembleDebug 通过；APK 49,533,921 字节；模拟器验证通过；真机未测。

### 2026-12-23 14:40 — v0.1.89：修复通知箭头方向 / APK 交付展示与安装失败弹窗，继续开发收尾（versionCode 90）
- 需求（附 2 图）：① 消息通知进度游标箭头改成正指向右；② APK 已生成但交付文件不显示反而显示 mkmanifest.py，不能安装原因要弹窗并可复制；③ 优化 APK 等交付文件展示，不用检测直接呈现点击即可安装；④ 继续开发未完成功能。
- 根因：① 实时活动 ProgressStyle 未设置 tracker icon，系统默认用斜向纸飞机游标；② 续修轮次 `requiresApkProduct(text)` 为 false，`deliveryDisplayFiles` 落回 `files.toList()` 展示本轮唯一写入的 mkmanifest.py；③ 安装失败仅 Toast，无完整原因/复制。
- 改动：见「做到哪了 v0.1.89」。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 50/50 / assembleDebug 通过；APK 49,512,596 字节；模拟器安装启动（见日志）；真机未测。

### 2026-12-23 14:20 — v0.1.88：修复交付 APK 安装失败与 AXML 解析 + 静默安装 + 通知/灵动岛进度总结 + 本地轻量 RAG（versionCode 89）
- 根因：① `ApkInspector` AXML 属性读取偏移错位（dataType 误读 res0@+14、data 误读 +15）且 aapt2 把属性名置空只留 resource map，导致 `axml_dump` 输出乱码/无法解析；手工拼的二进制 Manifest 不符合 Android 规范导致系统 PackageManager 拒绝（安装包已损坏），原 `apk_build` 交付前不做 Manifest/签名解析校验；② 交付 APK 安装走 FileProvider ACTION_VIEW，未预校验坏包，也无静默安装；③ 通知只有标题+短文本、灵动岛无开发进度总结；④ 知识库仅关键词计数排序。
- 改动：见「做到哪了 v0.1.88」。
- 模拟器验证（API34 qyra34）：用临时 debug 冒烟页（已删除，最终 APK 已确认不含 DevSelfTestActivity）RUN 到：axml_dump 真实 aapt2 Manifest PASS、坏 Manifest 诊断 PASS、validate 有效/坏包 PASS、PackageInstaller 会话提交后在系统确认页点 Install 成功安装 com.example.hello、实时活动通知 active 且 text/sub 含阶段/步数/进度总结、完成通知 text/big 含进度总结；`adb root` 下验证 `/data/local/tmp` 复制后 `pm install -r -d` Success、直接 `/sdcard` 路径失败（因此静默实现先复制到 /data/local/tmp）。模拟器无应用侧 Root/Shizuku，静默安装真机路径待验收。
- 验证：离线 compileDebugKotlin / testDebugUnitTest 49/49 / assembleDebug 通过；APK 49,499,393 字节；待提交推送与发布 Pre-release v0.1.88（清理 v0.1.87）。

### 2026-12-23 13:10 — v0.1.87：修复手机端 Android 环境构建失败（ARM 工具包 + 腾讯云镜像）与界面交互（写入内容展示/执行加载动画/思考链/终止键）（versionCode 88）
- 需求（用户附 4 张截图）：先解决环境构建失败，定位并替换导致失败的环境构建包，参考 Aiqyll 开发环境配置调整为手机端可运行并完成编译；写入文件条目展开显示实际待写入内容而非「已写入」状态文案；移除 @ 图标旁终止键并确认发送键位置终止键有效；工具调用/写入文件执行过程加加载动画，展开可看当前调用工具与思考链。
- 根因：① Google SDK build-tools 的 aapt2/zipalign/aapt/adb 为 x86_64 ELF，arm64 手机执行即 `Exec format error`；原替换脚本只抓 35.0.2、仅复制 4 个文件名、无镜像/代理回退、无执行校验；sdkmanager 未设腾讯云镜像（Aiqyll `android-sdk.sh` 设 `SDK_TEST_BASE_URL` 并整体覆盖 build-tools/platform-tools）；Gradle 未配置 `android.aapt2FromMavenOverride` 会拉取 x86_64 aapt2；② 工具消息未保存调用内容与思考，展开只能看 toolOutput（`已写入 …`）；执行中无加载动画；③ Composer 在 streaming+有输入时额外渲染独立停止键。
- 修复：见「做到哪了 v0.1.87」；`DevEnvironment.kt`、`DevSandbox.kt`、`Models.kt`、`MiaoStore.kt`、`MiaoViewModel.kt`、`ChatScreen.kt`、`app/build.gradle.kts`。
- 验证与发布：生成的安装脚本 `bash -n` 通过、Gradle aapt2 覆盖片段本地模拟幂等生效；离线 compileDebugKotlin / testDebugUnitTest 41/41 / assembleDebug 通过；APK 49,872,151 字节 sha256 `65e0bf39afc189947667e6ef9a2d037b88e499718df8d5c3468ac5c0f2a545ac`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.87-20261223测试版.apk`（旧 v0.1.86 本地包已删）；业务提交 `ead76be` 已推送 main、发布 Pre-release v0.1.87、清理旧 v0.1.86；未实机。

### 2026-12-23 12:05 — v0.1.86：修复多轮工具后行动预告被误判完成而结束会话（versionCode 87）
- 需求（用户附截图）：AI 执行思考几轮未解决就结束会话——截图里已调用 system_info/env_check/list_files，最后一句「继续第六轮自检：重新运行 apk_build，检查第五轮的 P1 是否已修复。」后结束，未调用 apk_build。
- 根因：`needsAutoContinue` 以子串匹配「已修复」判断完成，「检查…是否已修复」命中 → `hasDone=true` 跳过续跑；且行动预告分支只在 `!usedTools` 时生效，已用过工具后无分支命中。
- 修复：续跑判定抽到 `core/ai/TurnContinuationPolicy.kt`（`containsCompletionClaim` 疑问/否定语境排除、`isExplicitlyDone` 复用、`looksLikeActionPreview` 增 handoff 排除、`needsAutoContinue` 行动预告与使用工具解耦、待续词/引导词扩充、handoff 不续跑）；`MiaoViewModel` 接入并在 nudge 中点名提到的工具；新增 `TurnContinuationPolicyTest` 9 项。
- 验证与发布：离线 compileDebugKotlin / testDebugUnitTest 41/41 / assembleDebug 通过；APK 49,452,513 字节 sha256 `ee6b6d0a2284e497ed7e9607a9bb741ea2460230c9f1946e3940634df62a6e65`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.86-20261223测试版.apk`（旧 v0.1.85 本地包已删）；业务提交 `974fc9a` 已推送 main；发布 Pre-release v0.1.86，旧 v0.1.85 Release 清理；未实机。

### 2026-12-23 11:45 — v0.1.85：修复只回一段/不输出就结束会话 + 修复 md 等文档无法交付（versionCode 86）
- 需求（用户附截图）：刚发送对话 AI 输出一段话或不输出就结束会话；交付文件无法交付 md 等文档文件。
- 根因与修复：延续指令「再次全面自检排查，说出所以问题」不命中开发/动作关键词且会话开发上下文未计入 → `taskLike=false` 跳过全部续跑；现纳入 `devContextBefore` + 扩充动作词 + `looksLikeActionPreview` + 空回复/反问续跑。md 无法交付：文档类触发省略占位告警被交付校验拦截、探针脚本告警连带拦截、run/env_call 写出的 md 不入 turnFiles、无文档类成品校验与展示策略 → 现按文档类跳过省略告警、按成果形态过滤告警、`requiresDocumentProduct` 校验与只展示文档、`collectTurnDeliverables` 补扫项目目录本轮交付文件。
- 验证与发布：离线 compileDebugKotlin / testDebugUnitTest 32/32 / assembleDebug 通过；APK 49,450,353 字节 sha256 `6427ac55c4389506c5efcb79d0eb6ec0209d0e65194ee4456784834ba095ab29`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.85-20261223测试版.apk`（旧 v0.1.84 本地包已删）；业务提交 `6c2ff6a` 已推送 main；发布 Pre-release v0.1.85，旧 v0.1.84 Release 清理；未实机。

### 2026-12-23 11:40 — v0.1.84：清理旧容器/沙箱实现并只保留 Alpine PRoot 容器；对标 Aiqyll 低功耗与稳定性优化（versionCode 85）
- 需求：清理以前开发的容器/沙箱代码、配置、脚本及引用，只保留当前沙箱容器并确保依赖完整可运行；分析 Aiqyll 沙箱实现/核心模块/设计特点，对比提炼优化并低功耗；开发完成后上传 GitHub。
- 清理：删除 `scripts/termux/` 与 `core/dev/BuiltinShell.kt`；重写 `TerminalScreen.kt` 只连 Alpine 容器并自动离线初始化；清理 MainActivity/Navigation/SpotlightTour/ManualCatalog/ChatScreen/MiaoViewModel/README/assets docs 旧引用；补全 `dev-env.json`/`bootstrap.sh` 14 项依赖校验。
- 优化：`BoundedStream.kt`（行限幅/头尾限幅/POSIX 时区）、`LinuxEnv.run`（有界队列背压、限幅输出、`Os.kill`、100ms 轮询、TZ、git safe.directory、bash 优先）、`DevEnvironment.isCharging` + 充电/WiFi 门控自动安装，新增 `docs/Aiqyll沙箱对比与优化.md` 与 `BoundedStreamTest`。
- 验证与发布：`:app:compileDebugKotlin` / `:app:testDebugUnitTest` 28/28 / `:app:assembleDebug` 通过；`bootstrap.sh --verify-assets` 14/14 OK；APK 49,442,249 字节 sha256 `ddf8064e20e4379c0f80bb9c509454e38b8f071630c4c4046b2af6ddfce85419`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.84-20261223测试版.apk`（旧 v0.1.83 本地包已删）；业务提交 `ca2812e` 已推送 main；发布 Pre-release v0.1.84，旧 v0.1.83 Release 清理；未实机。

### 2026-12-23 10:45 — v0.1.83：无 Root Android Termux + proot-distro 部署脚本与配置（versionCode 84）
- 需求：作为 Android/Termux 部署工程师交付可落地脚本与配置：固定共享根/容器入口、至少两种 Agent 接入、单向同步轮转（file/tree 各留 3、5s 轮询兜底、不删源）、Termux:Boot 自启、权限风险与验收清单。
- 交付：`scripts/termux/`（agent-enter.sh、sync-outputs.sh、mcp-exec-command.sh、launchers、agent_openai_tools.py、boot、profile、config 模板、setup-termux.sh、README.md）。
- 验证：所有脚本语法检查、Python 编译、JSON 模板解析通过；本地模拟验证 file/tree 4 次轮转留 3、无 `.done` 轮询归档、实例锁防重复、boot 幂等、入口参数透传/禁用路径、Agent 路径沙盒/破坏性拦截；App 侧版本 0.1.83/code 84，compileDebugKotlin/testDebugUnitTest 23/23/assembleDebug 通过；APK 49,462,465 字节 sha256 `d9e3c31335c82283582a10acc7274313ad178e691d687784e4208d797f1e235f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.83-20261223测试版.apk`；业务提交 `b6126a6` 已推送 main；发布 Pre-release v0.1.83，旧 v0.1.82 Release 清理；Termux 真机未验收。

### 2026-12-21 01:40 — v0.1.82：交付文件严格按成果形态展示（APP 仅 APK）/ 第四轮自检报告修复 / 临时副本清理（versionCode 83）
- 需求：基于第四轮自检报告继续重构/修复/优化并逐项落实；交付文件必须按用户要求成果形态呈现（要应用交付可安装 APK，不展示 Java/XML 等局部源码）。
- 实现：`TaskDeliveryPolicy.deliveryDisplayFiles`（APP 只展示 APK、网页只展示 HTML、其他保留全部）；`MiaoViewModel` 修复 `apk_build` 产物未进入 turnFiles、env_call/gradle 产出按时间窗补扫、收尾按形态过滤交付文件、启动 `cleanupStaleStaging`、系统提示交付形态与工作区整洁；`ChatScreen` 交付卡片 APK 标题与一键安装（`installDeliveredFile`）；`DevSandbox.searchFilesImpl` 全量统计总命中（limit 只控展示条数）、apk/dex 旧版本提醒、`delete_file` 目录说明；`DevWorkspace.cleanupStaleStaging`；单测 +3（共 23）。
- 验证与发布：离线 compileDebugKotlin / testDebugUnitTest 23/23 / assembleDebug 通过；APK 49,462,473 字节 sha256 `26b3c381cc7cac007a47841f6932cfc14241465ff0a43825d589a68058d86379`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.82-20261221测试版.apk`（旧 v0.1.81 本地包已删）；业务提交 `945edfd` 已推送 main；发布 Pre-release v0.1.82（单资产 `MuyunMiaoAI-v0.1.82-test.apk`），旧 v0.1.81 Release 已清理；未实机。

### 2026-12-21 01:15 — v0.1.81：修复任务未完成却结束交付 / 快速双击选择复制与长按新菜单 / 第三轮自检报告修复 / 工具循环重构优化（versionCode 82）
- 需求：修复 AI 任务未完成就会话结束交付文件；自由选择复制改为快速双击，长按显示复制全文/引用/重新回答/补充内容/选择复制；读取第三轮自检报告修复并选择性重构优化 AI 工具调用。
- 实现：`core/ai/TaskDeliveryPolicy.kt`（交付判定抽取，APP/应用未写 APK 也要求构建、记录最后工具失败）；`MiaoViewModel` 未完成收尾不挂交付文件/不触发 onTaskDelivered/标红并可重新对话、工具同调用连续失败纠偏、系统提示完成铁律；`ChatScreen` 快速双击进入自由选择模式 + 长按菜单五项、双击/长按与 SelectionContainer 解耦；`PhoneFileScanner` 索引健康/原子覆盖/自动重扫/snapshot 同步知识库；`DevWorkspace.resolveTarget` 显式分类保留、`listFiles` 深度 12 + `listFilesInDir`；`DevSandbox.list_files` 分类/任意目录/未知报错、`search_files` 排序稳定、`phone_files` 自动重扫；新增单测 10 项。
- 验证与发布：离线 compileDebugKotlin / testDebugUnitTest 19/19 / assembleDebug 通过；APK 49,458,125 字节 sha256 `dac857aa4a760072f7af322795db9f576418d760040167ea8aa8877fcb1a3d59`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.81-20261221测试版.apk`（旧 v0.1.80 本地包已删）；业务提交 `2086c99` 已推送 main；发布 Pre-release v0.1.81（单资产 `MuyunMiaoAI-v0.1.81-test.apk`），旧 v0.1.80 Release 已清理；未实机。

### 2026-12-21 00:50 — v0.1.80：自检报告修复 / AI 输出自由选择复制 / 去会话文件夹 / 一次对话开发 APP 并编译交付 APK（versionCode 81）
- 需求：读取《自检问题汇总与会话中断记录（合并版）》分析修复；长按 AI 输出可自由选择复制段落；去除会话文件夹；一次对话直接开发出 APP 并自动编译 APK 交付。
- 实现：`DevSandbox` read_file 二进制拦截、run 路径映射/管道提示/去 shell_exec、`stagePrivateAppFile` /data APK 中转用完删、phone_files 索引缺失提示、env_check df 说明、env_list 清理 quick-*、**`runApkBuildTool`（apk_build：web/native/scaffold + 离线 aapt2+javac+d8+zipalign+apksigner）**；`PhoneFileScanner` scanLock/原子写/scannedAt；`MiaoViewModel` 扫描防旧覆盖 + 截断自动续写 + 空正文续跑 + 一次性 APP/分段落盘提示 + 去掉文件夹方法与自动建文件夹；`ChatScreen` AssistantCard 包 `SelectionContainer`、时间戳长按操作菜单；`MainActivity` 去掉文件夹分组/弹窗/移动/多选移动，抽屉扁平；`ToolRegistry`/`ToolPolicy` 注册 apk_build。
- 验证与发布：离线 compileDebugKotlin / testDebugUnitTest 9/9 / assembleDebug 通过；APK 49,439,025 字节 sha256 `cf0efc057c04dcb1d626765a05604c7ac48af79a289af4ac30deda9660f10d42`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.80-20261221测试版.apk`（旧 v0.1.79 本地包已删）；构建脚本 dash -n 与本机 SDK 冒烟通过；业务提交 `d842ce9` 已推送 main；发布 Pre-release v0.1.80（单资产 `MuyunMiaoAI-v0.1.80-test.apk`），旧 v0.1.79 Release 已清理；未实机。

### 2026-12-20 22:45 — v0.1.79：修复 AI 调用工具慢/老是环境报错（体检报告 B1–B7）（versionCode 80）
- 需求：读取 v0.1.78 体检测试报告并修复「AI 调用工具慢」「老是环境报错」，参考 Aiqyll 同款 PRoot 开发环境与工具调用方式。
- 实现：`LinuxEnv.killProcessTree` 回收整棵 PRoot 后代进程树（TERM 宽限 250ms → /proc children 递归 SIGKILL，修复孤儿进程）；`DevEnvironment.call` 支持 `timeoutSec` + `timeoutAdvice`（android 1800/reverse 1200/compile·quick 900/lite 1200，脚本类 600，超时给 /tmp、apktool d -s、勿原样重试提示）；quick-* 兜底收紧（环境就绪/安装中不创建，脚本补 PATH/JAVA_HOME/ANDROID_HOME，成功调用清理，env_list 归为已弃用）；`MiaoViewModel` 旧工具输出折叠（最近 4 条完整）、流式落盘 700ms→2.5s、重复说明 2 次提前停止续跑、系统提示更新；`CloudChatService` 流式空闲 90→180s、readTimeout 120→210s。
- 验证与发布：离线 `compileDebugKotlin`、`testDebugUnitTest` 9/9、`assembleDebug` 通过；APK 49,466,093 字节 sha256 `704dbb14ee0a9cd30992c2fed93bfefe6ec9771b934e99c16b745abbe48a2c82`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.79-20261220测试版.apk`（旧 v0.1.78 本地包已删）；业务提交 `4563b29` 已推送 main；发布 Pre-release v0.1.79（单资产 `MuyunMiaoAI-v0.1.79-test.apk`），旧 v0.1.78 Release 已清理；未实机。

### 2026-12-20 19:45 — v0.1.78：fix Android 环境调用/编译 APK + 后台回收保留思考正文 + 审计清零（versionCode 79）
- 需求：修复聊天截图里 Android 环境 env_call 全部 `/bin/sh: syntax error: unexpected word`、无法编译 APK（「编译成apk」无回复）；对话未完成时应用后台被回收导致思考/正文丢失；修复上轮审计全部问题。
- 根因与实现：android prelude 以 `fi` 结尾，`prelude + cmd` 拼成 `fi echo ...`（dash/ash 语法错）→ `joinPrelude` 必插换行；`MiaoStore` 落盘 pending、`MiaoViewModel` 0.7s 节流落盘 + `onPause` flush + 启动恢复中断态；`turnImages` 每回合重置 / `QueuedSend.images` / 队列弹出 `steer=false`；去重 ChatScreen 重复预览与 Toast；WebBrowser 手动逐跳校验重定向；Webcat 更新包 sha256/包名/版本校验 + 外链 scheme + 弹窗去重；gradle.properties 移除 daemon UTF-8 修复中文路径单测 ClassNotFoundException。
- 验证：离线 `compileDebugKotlin`、`testDebugUnitTest`（8/8）、`assembleDebug` 通过；APK 49,453,213 字节 sha256 `f39dfe82535bbb4d34ea32b92abf158513f4594754c004593f8dee1c0769d496`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.78-20261220测试版.apk`（旧 v0.1.77 本地包已删）；已推送 main 并发布 Pre-release v0.1.78（单资产 `MuyunMiaoAI-v0.1.78-test.apk`），旧 v0.1.77 Release 已清理；未实机。

### 2026-12-20 18:20 — v0.1.77：工具实时输出 / 状态条精简 / 待发送条三按钮 / 配置 API 教学（versionCode 78）
- 需求：工具名改「正在调用工具」；修复长执行无反应并可查看 AI 思考与工具动态；去掉状态条立即读/排队读取；待发送条立即读右移并加重新编辑/取消；引导新增配置 API；继续优化工具调用与输入输出。
- 实现：`onOutput` 逐行回调穿透 env_call 与 device_shell（LinuxEnv/PhoneControl/ShizukuSupport/PrivilegedShell → ToolRegistry/DevSandbox/DevEnvironment → MiaoViewModel 进度协程实时刷工具行）；工具行执行中动态预览；`StreamingStatusPill` 只留阶段+用时（含执行工具中）；`PendingSendsStrip` 右侧「立即读/重新编辑/取消」（promotePendingSend/cancelPendingSend）；`SpotlightTour` 新增 api 步（26 步）+ SettingsAi 锚点。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,446,213 字节 sha256 `4b808a9babb9899907554ad9a2dd9dad47b008561df3d3808463268c6a014113`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.77-20261220测试版.apk`（旧 v0.1.76 本地包已删）；业务提交 `8ffbc81` 已推送 main；已发布 Pre-release v0.1.77（单资产 `MuyunMiaoAI-v0.1.77-test.apk`），旧 v0.1.76 Release 已清理；未实机、未跑单测。


### 2026-12-20 18:00 — v0.1.76：待开发清单 + 版本详情滚动裁剪（versionCode 77）
- 需求：开发规范文档新增「未开发/待开发」文档；开发完成后与每满 10 个版本删除旧版本详情，避免上下文/Token 膨胀。
- 实现：新增 `docs/待开发.md`（待开发/未开发/技术选型未决三张表，完成即移入开发日志）；`docs/开发日志.md`/`docs/功能日志.md` 保留最近 10 版详情、更早版本压缩为一行历史索引；`docs/开发过程恢复.md` 仅保留最近 10 版关键位置表；`buildSystemPrompt` 开发输出规范补充同规则。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,438,953 字节 sha256 `959b2eab63bbd3469fd5b722d5a8ae4dfa1d1b39eb3611391c59ac397122e02d`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.76-20261220测试版.apk`（旧 v0.1.75 本地包已删）；业务提交 `558576d` 已推送 main；已发布 Pre-release v0.1.76（单资产 `MuyunMiaoAI-v0.1.76-test.apk`），旧 v0.1.75 Release 已清理；未实机、未跑单测。


### 2026-12-20 17:06 — v0.1.75：内置环境多选导出/导入 + AI 开发输出规范（Qyguifan + 沐云交接）（versionCode 76）
- 需求：内置环境多选导出/导入；两份开发规范（qyguifan.zip / muyun-handoff.zip）纳入 AI 开发输出规则；普通对话不生成文件，开发任务自动建独立文件夹存代码/数据/开发文档；结构与内容遵循两份规范并写清多选导出/导入实现与说明。
- 实现：`SettingsEnvScreen.kt` 多选导出模式（全选/清空/导出所选，环境卡与记录行勾选框 `SelectCheck`，`startBatchExport` 批量导出真实包到自定义目录）与多选导入（导入目录弹窗勾选多包 + 全选/清空/导入所选，`importArchivesFromDir`/`doImportOne` 批量还原）；`MiaoViewModel.buildSystemPrompt` 新增「开发输出规范（Qyguifan + 沐云交接）」（普通对话只回文字不落盘、开发任务建独立文件夹、Qyguifan 结构 + muyun-handoff `.handoff/` 层、文档写清多选导出/导入实现与用法、收尾核对）。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,438,865 字节 sha256 `7991af670d5ffb6161de5b5701897d4fbbd13c00e84cbb6afc31ce5dcdeaa45a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.75-20261220测试版.apk`（旧 v0.1.74 本地包已删）；业务提交 `5acfae6` 已推送 main；已发布 Pre-release v0.1.75（单资产 `MuyunMiaoAI-v0.1.75-test.apk`），旧 v0.1.74 Release 已清理；未实机、未跑单测。


### 2026-12-20 16:35 — v0.1.74：运行日志 / 聚光灯第 12 步闪退修复 / 移除输入框项目绑定 / 记忆知识直连 / 真实环境导出导入（versionCode 75）
- 需求：运行日志可实时记录报错/崩溃并随时复制定位；聚光灯第 12 步点下一步闪退修复；去除无用第 9 步引导；输入框去掉项目绑定；记忆库/知识库直连 AI 并加强记录；内置环境真实导出环境、可再次导入安装且导出/导入目录可自定义。
- 实现：`FileLogger` 升级（内存 600 条含堆栈、`version` StateFlow、`CrashLoggingHandler`、`copySnapshot`）+ 新增 `RunLogScreen`（筛选/复制/清空/实时）；`SpotlightTour` 高亮矩形安全夹取（滑入动画期间屏幕外锚点回退兜底）+ 删第 9 步 + 引导日志；`ChatScreen` 删除 `ComposerProjectChip`/`ProjectPickerSheet`；`MiaoViewModel` 知识按置顶+关键词相关度+时间注入 12 条全文、`autoCaptureMemory`/`distillMemoryFromConversations`、记忆字段扩容；`DevEnvironment.exportRecord(destTreeUri)` 打包真实 rootfs/环境文件+符号链接清单 v2、`importExportedArchive` 还原安装、`SettingsEnvScreen` 自定义导出目录/导入目录列表安装；`LinuxEnv.markBaseInstalled`。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,419,349 字节 sha256 `6c0f870cec2c1b4296b40a3ff1426ff9b527a4e346a2db83e7639307e12d3c7e`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.74-20261220测试版.apk`（旧 v0.1.73 本地包已删）；业务提交 `205d2da` 已推送 main；已发布 Pre-release v0.1.74（单资产 `MuyunMiaoAI-v0.1.74-test.apk`），旧 v0.1.73 Release 已清理；未实机、未跑单测。


### 2026-12-20 15:55 — v0.1.73：工作台底部四格功能栏 / 聚光灯真实控件坐标测量与每功能独立引导（versionCode 74）
- 需求：将工作台底部红色标注区的「使用手册 / 扫描文件」按钮移至绿色标注的底部快捷操作行并优化布局/间距/对齐/触控；修复聚光灯引导位置与按钮不一致，每功能单独配置一步且文案匹配。
- 实现：`WorkbenchPanel.kt` 新增 `WorkbenchActionBar`/`WorkbenchActionItem` 固定底部四格（使用手册/扫描文件/产物/设置，weight 等分、heightIn min 52dp、圆角 14dp、20dp 图标 + 10.5sp 标签），删除 `WorkbenchBottomLinks`/`WorkbenchBottomChip` 与信息页快捷图标行；`SpotlightTour.kt` 新增 `TourAnchors`/`Modifier.tourAnchor(id)` 实测控件 `boundsInRoot()`，步骤扩至 26 步（`anchor` + 兜底 `target` + `openDrawer/openWorkbench`），遮罩挖孔与卡片/跳过按钮自适应安全区、跳过与右上高亮冲突时下移；`MainActivity.kt` 顶栏三控件与抽屉头部锚点、引导切步自动展开收起抽屉/工作台并恢复；`ChatScreen.kt` 输入框/询问模式/思考状态条（演示态）/余额行锚点；`SettingsPage` 增 `tourAnchor` 并接入各设置子页、扫描页、首页 Hero、沙盒页头、更多功能搜索、终端模式行、手册头部、设置搜索框。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,379,789 字节 sha256 `904c3725f342457ba1dcc7629f5b430a0bff2499fa4ea263254254b83149d27a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.73-20261220测试版.apk`（旧 v0.1.72 本地包已删）；业务提交 `0ced98a` 已推送 main；已发布 Pre-release v0.1.73（单资产 `MuyunMiaoAI-v0.1.73-test.apk`），旧 v0.1.72 Release 已清理；未实机、未跑单测。


### 2026-12-20 15:16 — v0.1.72：顶栏恢复上一版 / 扫描入口迁至工作台底部 / 递归扫描文件夹内容 / 使用手册聚光灯引导（versionCode 73）
- 需求：扫描入口从设置使用手册旁移到工作台底部使用手册右边并递归扫描文件夹内全部文件；顶栏恢复上一版样式但继续去工作台按钮；使用教程加入每功能聚光灯引导（操作封锁 + 右上角跳过）。
- 实现：`MainActivity.kt` 恢复上一版顶栏并接入 `SpotlightTour` 覆盖层/切页/返回栈/拦截返回/禁横滑；`WorkbenchPanel.kt` 新增 `WorkbenchBottomLinks` 与 `onOpenScan`；`SettingsCenterScreen.kt` 移除扫描入口；新增 `SpotlightTour.kt` 与 `ManualScreen.kt` 引导入口；`PhoneFileScanner.kt` 递归全部文件夹（含隐藏）与 `topDirs`；`FileScanScreen.kt` 文件夹分布卡。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,369,213 字节 sha256 `fb48a631c2fe0280efd83fbf10cf7599876e338f706e4d5b242255f8e61900c8`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.72-20261220测试版.apk`（旧 v0.1.71 本地包已删）；业务提交 `008c2d8` 已推送 main；已发布 Pre-release v0.1.72（单资产 `MuyunMiaoAI-v0.1.72-test.apk`），旧 v0.1.71 Release 已清理；未实机、未跑单测。

### 2026-12-20 14:35 — v0.1.71：顶栏融合重构 / 设置快捷入口清理 / 文件扫描独立页（versionCode 72）
- 需求：右上角工作台按钮改常规/AI 切换并与云端融合加细线、原切换改显示会话名；去除设置更多功能快捷入口；扫描文件移到使用手册右边并进入带进度条/分类/压缩包的扫描页。
- 实现：`MainActivity.kt` 重写顶栏与融合胶囊；`SettingsCenterScreen.kt` 删除快捷入口、使用手册右侧 `ScanFileSideButton`；新增 `FileScanScreen.kt` 与 `Screen.FileScan`；`PhoneFileScanner.kt` 增加进度回调/分类/压缩包样本；移除工作台底部扫描条。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,332,685 字节 sha256 `824649dc60323813d06da64c67ed51568bb878e842f0c4f6197a4bde5b084826`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.71-20261220测试版.apk`（旧 v0.1.70 本地包已删）；业务提交 `3f5b229` 已推送 main；已发布 Pre-release v0.1.71（单资产 `MuyunMiaoAI-v0.1.71-test.apk`），旧 v0.1.70 Release 已清理；未实机、未跑单测。

### 2026-12-20 14:10 — v0.1.70：统计融合与超级详情 / 备份恢复 / 全盘扫描入库 / 搜索增强 / 更新与免责声明 / 简洁图标（versionCode 71）
- 需求：统计融合且不显示 App ID、双击返回防误触、环境导出、会话长按导出、设置备份、关于页检测更新与免责声明、使用统计超级详情、存储任意清理、全盘文件扫描入知识库并自动刷新且 AI 可查、设置模糊搜索覆盖更多功能、更多功能移除后台运行、图标更简洁。
- 实现：见上「新增关键位置」表；新增 `PhoneFileScanner`、`BackupManager`、`SettingsBackupScreen`，删除 `SettingsStatsScreen`，扩展 `DevSandbox.phone_files` 与 `ToolRegistry`，图标脚本简化重生成。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,297,081 字节 sha256 `179906b5bec8a42f94266a2978369a34cbfc422d168d9b43183d233dd7ceb33b`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.70-20261220测试版.apk`（旧 v0.1.69 本地包已删）；业务提交 `f6ace77` 已推送 main；已发布 Pre-release v0.1.70（单资产 `MuyunMiaoAI-v0.1.70-test.apk`），旧 v0.1.69 Release 已清理；未实机、未跑单测。

### 2026-12-20 13:30 — v0.1.69：任意位置横滑侧栏 / 几何风应用图标 / webcat 云控接入与使用统计页（versionCode 70）
- 需求：主页任意位置可滑动拉出侧栏；应用图标改几何风；按文档对接 webcat App ID `e7b5a745bd1642dd84ead6b322bdad40`。
- 实现：`MainActivity.kt` 根容器全屏 `pointerInput` 横滑（48dp）替代边缘热区；`scripts/gen_geometric_icon.py` 生成几何图标并覆盖五档 mipmap；新增 `core/net/*`（配置/客户端/本地统计/管理器）+ `ui/WebcatDialogs.kt` + `ui/settings/SettingsStatsScreen.kt` + 设置页顶栏「统计」入口 + 路由；清单与网络安全配置放行 webcat 明文、安装权限、FileProvider 下载路径。
- 验证与发布：接口 curl 实测 config/stat 均 `code=200, success=true`；离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,237,069 字节 sha256 `b022e9e233a28fd80011b26330770f25f1a13f2285404eb55ceb51d613481034`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.69-20261220测试版.apk`（旧 v0.1.68 本地包已删）；业务提交 `bd56697` 已推送 main；已发布 Pre-release v0.1.69（单资产 `MuyunMiaoAI-v0.1.69-test.apk`），旧 v0.1.68 Release 已清理；未实机、未跑单测。

### 2026-12-20 12:55 — v0.1.68：全屏键归位模式行 / 左右边缘滑动侧栏 / 悬浮球图标·吉祥物·应用图标重设计（versionCode 69）
- 需求：全屏按钮改到模式行右侧绿线处；左侧菜单支持左→右滑拉出、右侧菜单支持右→左滑拉出；参考图二/图三风格重设计悬浮球图标与吉祥物；生成应用图标。
- 实现：`WorkbenchPanel.kt` 移除顶栏全屏键，`WorkbenchLiveTab` 模式行右侧统一显示全屏/退出全屏；`MainActivity.kt` 14dp 左右边缘热区 + 44dp 阈值滑动打开抽屉/工作台；图像生成 3 张（消耗图像额度）：`whale_girl.webp` 512 新头像、`miao_mascot.png` 446×1024 透明底吉祥物并在 `SettingsAboutScreen` 关于页展示、`mipmap-*` 五档方形/圆形应用图标 + 清单 icon/roundIcon；原图保留 `e开发产物/图标设计/`。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 49,390,129 字节 sha256 `99af52a8bcef6dd488c2bbc8744ebb1bc19b641899cde46d1eb5b09bd914a547`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.68-20261220测试版.apk`（旧 v0.1.67 本地包已删）；业务提交 `b8945a8` 已推送 main；已发布 Pre-release v0.1.68（单资产 `MuyunMiaoAI-v0.1.68-test.apk`），旧 v0.1.67 Release 已删除；未实机、未跑单测。

### 2026-12-20 12:20 — v0.1.67：全屏退出键下移 / 底排对齐与左下按钮缩小 / 发送箭头居中 / 思考框贴底 / 进度条与余额同行（versionCode 68）
- 需求：退出全屏按钮放到绿线位置（模式行右侧）；多行输入时左下询问按钮与右侧按钮对齐并再缩小一号；发送箭头居中；思考框固定在输入框正上方第一位，其他确认卡与下载进度在其上；下载进度条与余额同一行（左进度右余额）。
- 实现：`WorkbenchPanel.kt` 移除右上角悬浮退出键，全屏时在模式行右侧显示「退出全屏」；`ChatScreen.kt` 底排 Bottom 对齐 + 左行 30dp 占位对齐，左下胶囊 5×3dp/9.5sp/9–10dp；`MiaoIcons.ArrowUp` y5..19 + SendButton 居中；悬浮层重排（思考条紧贴输入框）；`ComposerTopRow` 接入 `EnvProgressInline` 与余额同排（0.52/0.48），删除 `EnvAutoInstallBanner`。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 48,658,812 字节 sha256 `cfe476643b0c607ef47d588938f08a56dbf604c5aab3e2599c02d6dea17e23fb`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.67-20261220测试版.apk`（旧 v0.1.66 本地包已删）；业务提交 `c6c9f6b` 已推送 main；已发布 Pre-release v0.1.67（单资产 `MuyunMiaoAI-v0.1.67-test.apk`），旧 v0.1.66 Release 已删除；未实机、未跑单测。

### 2026-12-20 11:25 — v0.1.66：输入框恢复原大小 / 顶栏小时数延迟收缩 / 开发直显去除转语言与全屏顶层布局（versionCode 67）
- 需求：输入框恢复原大小仅底部按钮缩小；顶部 AI 小时数对话结束后过 3 秒再收缩；开发直显去除转 Python/转 C 按钮并重排布局；全屏后隐藏顶部工作台信息与操作按钮，全屏按钮上移顶层，充分利用空间。
- 实现：`ChatScreen.kt` `Composer` 恢复 9/6 内边距、42dp 输入区、36dp 底排行高、6dp 间距（按钮保持 30dp）；`MainActivity.kt` `ModeSwitch` 结束后保留 `AI·x.xh` 3 秒再收缩并 `animateContentSize`，BackHandler 全屏先退全屏；`WorkbenchPanel.kt` 移除转 Python/C 与转换逻辑、直显顶部合并单行工具条（自动刷新+刷新，多页面才显示文件胶囊）、全屏隐藏标题/页签及直显工具条、面板满屏无圆角、顶栏「全屏」入口、顶层 `WorkbenchFloatingButton`「退出全屏」。
- 验证与发布：离线 `compileDebugKotlin`/`assembleDebug` 通过；APK 48,659,808 字节 sha256 `1fe4ce790fd7d9275ed29db4f6058c26118fe5956180f7169da5c615fe1db34e`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.66-20261220测试版.apk`（旧 v0.1.65 本地包已删）；业务提交 `f02cb9e` 已推送 main；已发布 Pre-release v0.1.66（单资产 `MuyunMiaoAI-v0.1.66-test.apk`），旧 v0.1.65 Release 已删除；未实机、未跑单测。

### 2026-12-20 10:05 — v0.1.65：输入框底排收紧 / 任务中回显与发送方式上移 / 后台保活 / 完成态排版与报错复制 / 顶栏已用小时（versionCode 66）
- 需求：1) 缩小输入框底排按钮；2) 任务执行中发送内容即时显示输入框上方，立即读/排队读取移到思考中区域已用时旁；3) 修复挂后台开发调用中断，优化调用速度与超时；4) 任务完成/结论粗黑，仅报错红，完成时不显示自动续跑 12 次报错；5) 复制报错只复制错误信息；6) 顶栏 AI 旁 99 改为已使用小时数且仅对话中显示。
- 实现：`ChatScreen` 新增 `PendingSendsStrip`、`StreamingStatusPill` 并入紧凑 `SendModeChip`（立即读/排队读取）、`splitAssistantError`/`extractErrorOnly`、底排 30dp 圆键与胶囊收紧；`AssistantMarkdown` 标题/完成状态粗黑；`MiaoViewModel` `pendingSends` 回显、`looksLikeFinalAnswer` 完成判定、耗尽分支不再报错、任务临时前台服务；`MiaoBackgroundServices` `ACTION_TASK`/`startTaskService`/`stopTaskService`；`LinuxEnv` 缓存 30s+关闭流；`DevEnvironment` lite 600s/其他 300s；`MainActivity.ModeSwitch` 对话中 `AI·x.xh`。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,659,664 字节 sha256 `0df26f8628906dce4fdb395863b7b2cfb0601882b24c4d5458200b61d15bda9a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.65-20261220测试版.apk`（旧 v0.1.64 本地测试包已删）；**未实机、未跑单测**。

### 2026-12-20 01:35 — v0.1.64：询问按钮三色短标签 / 环境下载横条 / 沙盒与存储精简 / 环境详情折叠 / 灵动岛扩展 / 开发环境超时修复与更名（versionCode 65）
- 7 项：`AskMode` 标签 默认(绿)/询问(淡蓝)/危险(红)；`EnvAutoInstallBanner` 30dp 同宽横条仅名称+进度条；`WorkspaceScreen` 顶部大卡改紧凑条并精简文案；存储页拆细粒度项+新增清理动作+图例前 6；`SettingsEnvScreen`/`SettingsDataScreen` 环境工具详情默认折叠并精简；`MiaoLiveActivity`+`publishLive` 扩展阶段/详情/模型/供应商/步数/排队，旧版 BigTextStyle；`LinuxEnv.run`/宿主 sh stdin `/dev/null` + lite 超时 300s/校验 180s/终端 180s；全部用户可见「简易环境」更名「开发环境」。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,647,072 字节 sha256 `743e262952725ec57f6394e0090f86a7fa40ec8321b808c4f7f31354bc05d94f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.64-20261220测试版.apk`（旧 v0.1.63 本地测试包已删）；**未实机、未跑单测**。

### 2026-12-20 01:05 — v0.1.63：询问按钮精简 / 环境进度可折叠 / 重新对话缩小 / 预览修复与 XML·Markdown 实时预览 / 环境自动补齐与失败自愈（versionCode 64）
- 需求：左下角按钮文案缩短为「询问」；安装环境进度条点击缩小/折叠宽度并可再次展开；「重新对话」按钮改小；恢复交付文件等点击直接预览，支持 Java/py/C/C++/C#/xml/md 实时预览且文件变化同步刷新；AI 调不到已有环境时自动下载或创建快捷脚本工具，失败 3–6 次自动补齐缺失环境。
- 实现：`ChatScreen` `AskModeChip` 文案「询问」；`EnvAutoInstallBanner` 支持折叠为 158dp 胶囊（宽度动画+语义+rememberSaveable）；`AssistantCard` 重新对话按钮缩小；`DeliveredFilesCard` 改用 `pressableLong` 单手势修复点击预览（长按分享保留）；`DevWorkspace.previewKind` 增 `xml`/`markdown`，`JavaUiPreview.renderXml` + `DevPreview` `XmlPreview`/`MarkdownPreview` + 500ms 轮询刷新，`DevSandbox` 预览文件类型补齐；`DevEnvironment` 增别名映射、`call` 缺失环境自动安装与兜底、`ensureQuickFallbackTool`（`环境/auto/quick-*.sh`）、`inferEnvKeys`、`autoRepair`，`ToolRegistry.preflight` 不再拦截未安装环境；`MiaoViewModel` 失败计数阈值 4 次自动自愈（每轮最多 3 次、拒绝/计划模式不计、新一轮重置）+ 提示词「环境自愈与低依赖策略」。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,636,336 字节 sha256 `3bd4c754db5c3b114a1a20c0e8f0b556f43f5aced469de253544e61d99a042c4`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.63-20261220测试版.apk`（旧 v0.1.62 本地包已删）；**未实机、未跑单测**。

### 2026-12-20 00:10 — v0.1.62：输入框顶部内联确认卡 + 左下角中文询问模式（versionCode 63）
- 需求：工具调用/执行等确认弹窗从系统弹窗改为聊天输入框顶部（参考 dsh-Go 审批卡与 Aiqyll 内联权限面板）；输入框左下角新增中文询问模式按钮，至少含「调用和执行都需要询问」「全部无需询问」，切换同步影响后续工具调用与执行；保持原聊天输入体验与样式。
- 实现：`ToolPolicy.kt` 新增 `AskMode`（RISK 按风险 / ALL 调用和执行都需要询问 / NONE 全部无需询问）与 `needsApproval`；`Models.kt` `FeatureSettings.askMode` + `MiaoStore` 持久化；`MiaoViewModel.setAskMode` + `awaitApproval` 实时按模式判定（ALL 每次工具都确认、NONE 全放行并立即放行挂起请求、RISK 保留高危/MCP 确认），切换清空本轮「不再询问」记忆；`ChatScreen` 新增 `InlineToolApprovalHost`/`InlineApprovalCard`/`InlineMeteredEnvPrompt`/`ConfirmActionButton` 放在 `Composer` 上方，新增 `AskModeChip` 放在底排左下角（下拉三档策略），`Composer` 增加 `askMode/onAskModeChange`；`MainActivity` 删除原 `pendingApproval` 与 `showMeteredEnvPrompt` 两个 `AlertDialog`。
- 验证：离线 `:app:compileDebugKotlin` 与 `:app:assembleDebug` 通过；APK 48,617,044 字节 sha256 `48e26b435c1e5d60fb295b421b2d77f9d1e2efc646b3826b0ffc66a6b9e35b00`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.62-20261220测试版.apk`（旧 v0.1.61 本地测试包已删）；**未实机、未跑单测**。

### 2026-12-19 23:40 — v0.1.61：工具确认记忆 / 图片多模态输入 / 产物分享 / 终端通配符 / Gradle 加速（versionCode 62）
- 工具确认记忆：`MiaoViewModel` 新增 `turnApprovedTools` / `approvalTools`，`resolveApproval(id, allow, remember)`；`awaitApproval` 对本轮已确认的同类工具直接放行；`sendMessage` 非插话时清空记忆。`MainActivity` 确认弹窗增加「本轮内不再询问「工具名」」复选框。
- 图片多模态输入：`ChatTurn` 增 `images`（data URL）；`CloudProtocols` 新增 `splitDataUrl` / `openAiTurnContent` / `anthropicTurnContent` / `geminiTurnParts`，OpenAI（chat 与 Responses）、Anthropic、Gemini 三协议带图发送。`MiaoViewModel.sendMessage(images=)` + `turnImages` + `MAX_TURN_IMAGES=6`，图片只挂在本轮最后一条用户消息上，下一轮用户消息开始时重置（历史消息不保存图片）。`ChatScreen` 拍照/相册附件压缩为长边 1280 的 JPEG data URL（`bitmapToDataUrl` / `uriToDataUrl`），仅当模型配置为「文本 + 图片」时发送，否则保留文字说明。
- 产物：`DeliveredFilesCard` 长按弹出「分享 / 用其他应用打开」，经 FileProvider（Manifest provider + `res/xml/file_paths.xml`）授权。
- 终端通配符：`BuiltinShell.State.expandGlob`，`ls/dir/cat/cp/mv/rm/head/tail/wc/tree/find` 的路径参数支持 `*` 与 `?`，无匹配保留原样；help 增加说明。
- 内置环境：`DevEnvironment.gradleAccelerateStep()`（幂等）写入容器 `~/.gradle/init.d/muyun-mirrors.gradle`（阿里云 google / central / gradle-plugin 镜像优先，官方源保留）与 `~/.gradle/gradle.properties`（daemon / vfs.watch / parallel 关闭）；android 安装脚本与 `env_call` 前置命令都会执行。
- 构建：仅离线 `compileDebugKotlin` 通过；未运行 assembleDebug 与单元测试；工作区未提交；未推送、未发布；**未实机**。

### 2026-12-19 23:05 — v0.1.60：按代码审计报告修复安全与稳定性（versionCode 61）
- 安全闸门：`ToolPolicy.kt` + `MiaoViewModel` `pendingApproval`/`awaitApproval`/`resolveApproval` + `MainActivity` 确认弹窗（高危工具与外部 MCP 逐次确认）；计划模式黑名单补齐；`buildTurns` 工具结果标注不可信；`JsRuntime` 安全标准对象+禁 Java 类；`SecretBox` Keystore 加密 API Key/多 Key/请求头，Manifest 禁备份+网络安全配置仅放行回环；`env_install` 仅 HTTPS+必填 sha256 校验；`WebBrowser` 2MB/类型/内网拦截；WebView 关文件访问；BootReceiver 校验 action；Shizuku 读 stderr；MCP 分页+取消；保活唤醒锁 10 分钟续期。
- 稳定性：`persist {}` 统一持久化异常兜底（替换全部 store.save*）；Responses `StreamState` 去重；Anthropic 裁剪去首 assistant；90 秒独立看门狗取消连接；`findBalance` 深度上限 6。
- 工程：`buildConfig=true` + 版本号收口 `BuildConfig.VERSION_NAME`；`FileLogger` 滚动落盘（512KB×2）；新增 `app/src/test` 7 项单测（JUnitCore 直接运行 7/7 通过；Gradle `testDebugUnitTest` 在中文工程路径下 classpath argfile 编码异常，待 ASCII 路径或修复后复测）。
- 版本 0.1.60 / code 61；离线 compileDebugKotlin/assembleDebug 通过；APK 48,569,080 字节 sha256 `36f8b09ddad1a156d1cb17f2df8950eb2b9ba9f612ef174ae7b7ba0851ae7147`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.60-20261219测试版.apk`（旧 v0.1.59 删除）；未实机。

### 2026-12-19 21:45 — v0.1.59：浏览器防乱搜 / WiFi-流量环境安装与进度条 / 通知标题与保活 / 断点续传清理 / 内置免加载终端（versionCode 60）
- 浏览器：`WebBrowser` 搜索页解析前 5 条（标题/链接/摘要），失败明确提示；VM browse 单轮 3 次上限 + 输出 1.8/3.5KB 裁剪 + 提示词禁止本地任务联网。
- 环境安装：`DevEnvironment` 增加网络检测（WiFi 自动 / 流量弹窗询问 `showMeteredEnvPrompt`，`MainActivity` AlertDialog 允许/暂不）；`ChatScreen` 输入框上方 `EnvAutoInstallBanner` 显示安装环境名/百分比/进度条/阶段。
- 通知与保活：`runningNotification` 只显示标题大字「沐云杪正在运行中...」；KeepAliveService 45s 心跳续持锁并刷通知；流式唤醒锁 6h + WiFi 高性能锁。
- 断点续传：取消/失败保留已下载内容（apk 缓存、kotlin/jadx/apktool/gradle/SDK、.part）；脚本改 `curl -C -` + `unzip -tq`；新增 `clearIncompleteDownloads` 与设置页「清理未完成下载」按钮。
- 内置终端：新增 `BuiltinShell.kt` 纯 Kotlin 即时沙箱终端（无需下载/加载），`TerminalScreen` 默认内置沙箱并保留 Linux 容器/Root 切换；支持文件/文本命令、管道、重定向、js（Rhino）。
- 交付过滤：`turnFiles` 只收集 write/append/edit 写入产物，避免无关文件挂为交付并干扰任务结束。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 48,547,492 字节 sha256 `4f58d0f1a82b917579788d6e467fb495e9f2dd84d7bff81f94efe7f68addf641`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.59-20261219测试版.apk`（旧 v0.1.58 删除）；已推送 `16ec763` 并发布 Release v0.1.59。**未实机**。

### 2026-12-19 21:10 — v0.1.58：通知权限真实弹窗 / 默认环境自动加载（lite 即时+四环境后台安装）/ 检测信息折叠 / 持续工具循环修复（versionCode 59）
- 通知（`SettingsNotificationsScreen.kt`）：开关=notifyEnabled&&systemAllowed；点击开启按真实权限弹 POST_NOTIFICATIONS 授权框/跳系统通知设置；ON_RESUME 刷新；实时活动同步检查权限。
- 默认环境自动加载（`DevEnvironment.kt`、`DevSandbox.kt`、`MiaoViewModel.kt`、`ToolRegistry.kt`、`SettingsEnvScreen.kt`）：lite 拆为 liteEnv/defaultEnvs 并从 builtinEnvs 与设置页安装/登记列表移除，启动 `autoInstallDefaults` 离线确保 lite 就绪后后台顺序自动安装 reverse/compile/quick/android（已就绪跳过，进度卡显示）；`isAutoInstalling` 供 env_list/preflight/页面状态；installBuiltin 锁冲突提示自动安装中。
- 检测信息折叠（`SettingsEnvScreen.kt`）：`outputExpanded` 默认收起显示首行摘要与「展开 ▾」，点击展开/收起完整日志与报错复制。
- 工具循环（`MiaoViewModel.kt`、`DevSandbox.kt`）：`AUTO_CONTINUE_MAX` 4→12；`looksLikeToolIntent` 识别「我直接调用 dex_search 检索…」式预告并继续驱动；续跑提示附完整 DEV_CALL 模板与工具提示；`skippedTurnIds` 不让只说不做的文本回灌模型；`<tool_call>`/`function` 对象/裸 JSON 解析与剥离；JSON 解析失败给出格式纠正提示（最多 20 轮）。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 49,394,476 字节 sha256 `e763ec178bee28c5566fa4ad4f6a32ab3b7488c9117bf076619731b072bb28a7`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.58-20261219测试版.apk`（旧 v0.1.57 删除）；已推送 `83f098d` 并发布 Release v0.1.58（`MuyunMiaoAI-v0.1.58-test.apk`），旧 v0.1.57 Release/tag 清理。**未实机**。

### 2026-12-19 19:50 — v0.1.57：交付前成品校验防半成品完成 / 容错 DEV_CALL 与移除失败跳过 / 环境脚本修复+离线 lite+Rhino JS / 融合 Mika 界面观察与滚动查找（versionCode 58）
- 交付校验：`DevToolResult.warnings` + `contentWarningItems`；`MiaoViewModel.deliveryProblems` 检查文件完整性警告、APK 真实构建（BUILD SUCCESSFUL / outputs/apk/*.apk）、网页 .html 交付、开发成品文件；未通过自动续跑补齐≤4次，用尽 `outputIncomplete` + 明确「交付校验未通过，本轮任务未完成」；`finishAssistant(outputComplete=contentReady&&deliveryOk)`、`completionOk` 需 `deliveryOk`。
- 工具失败修复：`DEV_OPEN/CLOSE_REGEX` 容错 `<<</DEV_CALL>>>`、`</DEV_CALL>>>`、空白/大小写/1-4 尖括号；`stripCalls` 清孤立标记；`parseBareJsonCalls` 裸 JSON 兜底；删除 `failedCallCache` 同参数失败跳过，瞬时失败后重试真实执行。
- 环境：Android 安装脚本 `JAVA_HOME` 嵌套引号在 BusyBox ash 报语法错误 → 改为 `JAVA_BIN`/`JAVA_REAL`/`JAVA_HOME` 分步（五套脚本渲染 `sh -n` 全部通过）；新增 `lite` 离线零下载简易环境（跳过测速/联网，释放 rootfs 即可用 BusyBox sh/awk/sed/grep/tar/gzip）；新增 `js_run` + `core/dev/JsRuntime.kt`（Mozilla Rhino 1.7.14，离线 JS、指令计数超时中断、print/console 与返回值、code/path/timeout_ms）。
- GitHub 高星融合：检索 Mika(11.7k★/Apache-2.0)、termux(67.4k)、jadx(52.4k)、Acode(8.3k)、Xed-Editor(2.5k)、sora-editor(1.5k)、tiny_container(4.5k) 等；本轮融合 Mika 设计到 `PhoneAgent.deviceUi`：`observe`（控件树+OCR 文字坐标）、`find`（滚动查找不点击）、`wait` 支持 text/present/timeout、`scroll` 节点优先→手势回退+内容变化检测、screen/dump/texts 树文本<3 自动 OCR 且 OCR 失败不误判失败；Rhino 作为离线 JS 引擎。
- 构建：联网 compileDebugKotlin（拉取 Rhino 1.7.14）与离线 assembleDebug 通过；APK 48,488,216 字节 sha256 `72e338d4fc755217fd71bb77fe070112e4e3b196e9f77f7567374872124e725a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.57-20261219测试版.apk`（旧 v0.1.56 删除）；已推送 `f73103a` 并发布 Release v0.1.57（`MuyunMiaoAI-v0.1.57-test.apk`），旧 v0.1.56 Release/tag 清理。**未实机**。

### 2026-12-19 19:05 — v0.1.56：智能序号选人 + 自动续跑单次完成 / 微信 OCR 截图识别点击 / 截图自动清理 / 灵动岛步数进度条（versionCode 57）
- 智能操作：`app_send_message` 支持 contact=「第一个/列表第一个/第N个」或 index；`sendToOrdinal` 控件树按纵向分组取第 N 个会话行点击，不可读时 OCR 行分组坐标点击；资料页自动发消息；提示词明确不反问联系人、补充信息按上一轮问题理解。
- 自动续跑：`needsAutoContinue` 识别「接下来/下一步/稍等/我先看」等未完信号或已用工具无完成声明且未受阻/提问 → 隐藏续跑提示最多 4 次；耗尽不判定完成并提示；提问/受阻不续跑。
- OCR：新增 `ScreenshotOcr.kt` + ML Kit 中文 16.0.1（离线模型随包）；device_ui 新增 ocr；screen/dump/texts/click 与 app_send_message 搜索控件树不可读自动截图 OCR + 坐标点击。
- 截图清理：DevToolResult/AgentResult.screenshots 追踪 `截图/`；任务结束自动删除且不进交付列表；OCR 内存图不落盘。
- 灵动岛：MiaoLiveActivity.Content step/totalSteps/kind，ProgressStyle 分段进度条+setProgress+第 N/M 步 subText；publishLive 发布具体步骤/工具/详情/状态；基准 8 步、多调用扩展。
- 构建：离线 compileDebugKotlin / assembleDebug 通过；APK 47,764,385 字节 sha256 `f39c1082979b46f1728df6149d2bb00d3a54cd512c0e9dcdc827c0a864f26bf3`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.56-20261219测试版.apk`（旧 v0.1.55 删除）；已推送 GitHub 并发布 Release v0.1.56（`MuyunMiaoAI-v0.1.56-test.apk`），旧 v0.1.55 Release/tag 清理。**未实机**。

### 2026-12-19 18:45 — v0.1.55：旧 MCP 自动翻译 / 系统控制·文件·逆向直连重建 / 真实权限与首次启动权限页 / 模型拉取前隐藏（versionCode 56）
- 旧调用兼容：`LegacyMcpBridge.parseAll/toDirect/normalizeArgs` 把 MCP_CALL 全部翻译为直连 DEV_CALL，参数支持嵌套对象/JSON 字符串与 recipient/content/package/apk 等别名；`DevSandbox.stripCalls` 剥离全部标记；`ToolRegistry.execute` 对旧工具名同样可直连执行。
- 设备自动化：搜索入口多候选 + 顶部宽栏兜底 + `clickOrTap` 坐标手势兜底；`device_ui` 新增 `intent`（闹钟/计时器/日历/拨号/短信/分享/导航/设置页）与剪贴板读写；资料页自动点「发消息」与发送校验保留。
- 文件/系统/逆向：`edit_file`（精确替换 + 变更字数）、`search_files`、共享存储绝对路径支持；`PrivilegedShell` 统一 auto=Root 优先→Shizuku；`ApkInspector` 原生 apk_info/apk_analyze/apk_verify/axml_dump/dex_info/dex_strings/dex_search。
- 权限：无障碍=已开启且服务已连接；Shizuku=binder+授权；Root=su id uid=0；刷新清缓存；新用户首次启动 `PermissionOnboardingScreen`（右上角跳过、页内授权、实时探测），`onboarding_done` 持久化。
- 模型配置：新建供应商点击「拉取模型」前只显示「模型配置 · 尚未拉取模型」，DeepSeek 预设不预填模型。
- 构建：compileDebugKotlin、assembleDebug 离线通过；APK 25,430,023 字节 sha256 `235748f9fad8fc58330e6d7e7bc89466777ca9d0549073e03491b048f77e8aa2`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.55-20261219测试版.apk`（旧 v0.1.54 删除）；已推送 GitHub 并发布 Release v0.1.55（`MuyunMiaoAI-v0.1.55-test.apk`），旧 v0.1.54 Release/tag 清理。**未实机**。

### 2026-12-19 18:15 — v0.1.54：AI 输出默认折叠+变更字数 / 思考链平滑上移 / 内置工具去 MCP 直连 / 设备自动化修复（versionCode 55）
- 折叠与字数：`AssistantMarkdownText` 所有代码块默认收起（`语言 · N 行 · M 字 · 查看代码`）；`DevToolMessage` 默认折叠，`write_file/append_file/delete_file` 显示「+N 字 / -N 字」（`DevSandbox.DiffStats` 行 LCS 统计，>4M 行降级前后缀）；错误折叠态仅两行摘要，展开后可复制完整报错日志；`ChatMessage.toolAddedChars/toolRemovedChars` 持久化。
- 思考链上移：`ReasoningTickerWindow` 改渲染完整思考文本（不截断前缀，只底部追加），固定三行裁剪窗口 + 180ms LinearEasing translationY + 上下 16%/14% DstIn 渐隐遮罩 + 48ms 节流；消除 tail 替换重排跳动。
- 去 MCP 直连：删除 `LocAmcpServer.kt`/`LocAmcpCatalog.kt`/`liblocamcp.so`（APK 35,523,238 → 25,337,983 字节）；`MiaoViewModel` 清除 locamcp 启动/提示词/执行/runBuiltinTool/adaptedLocAmcpCall，旧存档自动过滤；所有内置工具经 `ToolRegistry → DevSandbox` 用 `<<<DEV_CALL>>>` 直接执行（新增 `device_shell`），误用 `MCP_CALL` 生成纠偏 tool 消息并继续重试；外部 MCP 仅在用户配置外部服务器时提示；设置页重写为直连工具分组与权限状态。
- 设备自动化：`PhoneControl.openApp` 走精确 `PhoneAgent.resolveApp`（QQ 不再误开 QQ 邮箱）；`PhoneAgent.sendMessage` 资料页自动点「发消息」、发送按钮仅底部对话区匹配、表情面板自动收起重试、输入法回车兜底、发送后校验输入框清空；`device_ui` 新增长按/滚动/清空/发送/应用列表/应用信息/按键。
- 构建：compileDebugKotlin（53s）、assembleDebug（42s）离线通过；APK 25,337,983 字节 sha256 `74ec31cc5328f19df28fd756fa1342de93b468d28cf0063fb30861af3204d1c9`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.54-20261219测试版.apk`（旧 v0.1.53 删除）；已推送 GitHub 并发布 Release v0.1.54（`MuyunMiaoAI-v0.1.54-test.apk`），旧 v0.1.53 Release/tag 清理。**未实机**。

### 2026-12-19 16:30 — v0.1.52：修复请求 400 模型名 / 模型上下文 128K·8K / 拉取模型 URL 异常 / Shizuku 应用内直接授权（versionCode 53）
- 请求失败：模型 ID 统一 `normalizeModelId`（去空白/零宽/尾逗号句号）；`describeHttpError` 解析服务商 error.message，400 模型不支持时输出「模型 X 不被支持（可用模型：deepseek-flash,deepseek-v4-pro），请拉取模型重新选择」。
- 上下文 128K/8K：`ModelCatalog.detect` 去空白标点匹配；DeepSeek `flash`/`v4`/裸 `deepseek` 内置 1M / 393,216 / 支持思考（v4 文本+图片）；`ModelMetadataCatalog.specFor` 清理尾标点/空格；`MiaoApp` 启动同步加载 models.json。
- 拉取模型：`ensureUrlScheme`/`normalizeBaseUrl` 补 https 并剥离误粘贴端点后缀，修复 `Expected URL scheme ... for 1/v1/models`；构造请求捕获 IllegalArgumentException；`/models` 加 Accept/UA 并兼容根数组、字符串条目、`data.models`、`result`。
- Shizuku：接入 Shizuku-API 13.1.5（api/provider/aidl/shared，MIT，离线缓存）；Manifest 声明 `<queries>` 与 `ShizukuProvider`（`com.muyun.miao.shizuku`）；新增 `ShizukuSupport.kt`（binder 存活 + checkSelfPermission 真实授权、应用内 `requestPermission`、授权结果监听、`IShizukuService.newProcess` 执行 shell）；`BuiltinPermissions.snapshot.shizuku` 改真实授权；设备权限页点「授权」直接应用内弹窗（无 Root 且服务未运行时先尝试 Root 后台启动），不再跳转 Shizuku 应用；终端 Shizuku 模式经 Shizuku 执行命令。
- 版本 0.1.52 / code 53；compileDebugKotlin（43s）、assembleDebug（8s）离线通过；APK 36,319,014 字节 sha256 `e76bec758ab547d5fa11c0da8e63d3dd207dcb94ba903bcbfdb19e2e1689c794`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.52-20261219测试版.apk`（旧 v0.1.51 删除）；业务提交 `2e4f057` 已推送 `origin/main`，发布 Release v0.1.52（`MuyunMiaoAI-v0.1.52-test.apk`），旧 v0.1.51 Release/tag 已清理。**未实机**。

### 2026-12-19 14:20 — v0.1.51：仅思考链折叠/正文完整展示 + apk 硬链接安装修复（link2symlink）+ 沙箱安卓目录挂载与读写自检（versionCode 52）
- 聊天：`AssistantCard` 删除 `isLongContent/bodyExpanded/collapsedMarkdownPreview` 与「展开全文/点击内容可收起」，正文始终完整渲染；仅 `ReasoningStrip` 保留默认收起/展开/点击内容收回与翻译；长按菜单仍由外层处理。
- 环境安装：根因 Android targetSdk 36 SELinux 禁止硬链接（Aiqyll 为 targetSdk 28），`unzip` 的 `usr/bin/zipinfo` 硬链接条目在 apk 解包时报 `Failed to create usr/bin/zipinfo: Permission denied` / `failed to rename usr/bin/.apk.*`；`LinuxEnv.run` 启用 PRoot `--link2symlink`；`apkInstallScript` 清理 `/usr/bin/.apk.*` → `apk update --no-check-certificate` → `apk fix` → `apk add --no-cache --no-check-certificate`，失败才 `df -h/free -m` + `apk fix` + `apk add -v` 重试；镜像扩为华为云/清华/中科大/腾讯云/阿里云/官方；`netFail` 不再匹配 `fetch` 误触发整轮重装。
- 沙箱：`LinuxEnv.run` 将 `/storage/emulated/0` 绑定 `/sdcard`，确保 `/sdcard`、`/root/env`、`/root/workspace` 挂载点存在；新增 `mountSummary()` 与 `checkSandbox()`（宿主+容器、目录可见性、4 目录写入→读回→删除实测、`ls /sdcard` 与工作区）；`DevSandbox` 新增 `env_check`、`env_list` 显示挂载映射；`ToolRegistry` 别名；`MiaoViewModel` 提示词；`SettingsEnvScreen` 按钮改为「检测沙箱挂载与读写」；guides `chat.md`/`builtin-env.md`/`dev-sandbox.md` 同步。
- 版本 0.1.51 / code 52；compileDebugKotlin（13s）、assembleDebug（6s）离线通过；APK 35,412,750 字节 sha256 `ce9a7ad97b4f185e947db8ff020d01233fb2b4be514de7ce9a0f622c2acd2d5a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.51-20261219测试版.apk`（旧 v0.1.50 删除）。**未实机**。


### 2026-12-19 13:40 — v0.1.50：AI 快速初始化与资源/镜像入库 / Aiqyll 模型拉取与上下文迁移 / 工具链重构与下载恢复 / 完整输出完成判定 / 提示词统一（versionCode 51）
- 初始化：dev-env.json（JDK/Gradle/SDK 镜像与依赖/资源/模型源配置）、bootstrap.sh/.ps1（校验→探测→镜像重试续传下载→local.properties→离线编译）、settings.gradle 阿里云镜像回退、DEV_SETUP.md、README/.gitignore。
- 模型：ModelMetadataCatalog（models.dev 目录 46 模型 + 多源刷新重试/TTL/缓存/回退 + 匹配规则）；ModelCatalog 用户>接口>元数据>内置；fetchModelInfosWithDebug 调试信息；弹层调试弹窗/复制/重试；原 UI 不变。
- 工具/下载：ToolRegistry 统一封装（别名/前置检测/降级/建议）+ LinuxEnv.diagnose* + 同轮失败调用缓存跳过；installFromUrl 3 次重试+Range 续传；installBuiltin 备用镜像重试。
- 完成判定：Done 结束原因完整性检查；截断/中断/空正文不完成；finishAssistant 先持久化成功再更新并返回结果。
- 提示词：重写为 身份/协议/工具/流程/数据/扩展 单一结构，只推荐 DEV_CALL 与 MCP_CALL。
- 版本 0.1.50 / code 51；bootstrap 检查+compileDebugKotlin、assembleDebug 离线通过（6s）；APK 36,014,478 字节 sha256 `a29fd77dc6f4efa4915622b7f5d644e06f570513cca18a7da05907e27d3c6e0f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.50-20261219测试版.apk`（旧 v0.1.49 删除）。**未实机**。


### 2026-12-19 13:05 — v0.1.49：报错日志详情一键复制 / 环境 apk 安装加固与 -v 抓错 / shell_exec 与裸 DEV_CALL 兼容 / 移除上下文使用量（versionCode 50）
- 报错详情：工具失败默认展开，新增「报错日志详情 · 点击复制」按钮（复制完整日志 30k + 已复制反馈）；AI 回复错误可复制；环境页失败卡显示日志尾部并可点击复制报错原因。
- 环境安装：df -h/free -m 资源检查 + apk fix + apk update --no-check-certificate + apk add --no-check-certificate，失败自动 apk add -v 抓详细错误；失败消息含 ERROR 摘要与尾部日志。
- 兼容：shell_exec 等映射 run；支持 <DEV_CALL>/<<DEV_CALL>>/<<<DEV_CALL>>> 及结束标签解析与流式剥离。
- 移除主页聊天输入框上下文使用量（ContextUsageChip）。
- 版本 0.1.49 / code 50；compileDebugKotlin、assembleDebug 离线通过（10s）；APK 35,358,588 字节 sha256 `6c658510bd8118ceb6d17673fa085625484ab851a62030e2c22077def178b908`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.49-20261219测试版.apk`（旧 v0.1.48 删除）。**未实机**。


### 2026-12-19 12:10 — v0.1.48：环境加速与本地一键安装 / 沙盒提速 / Aiqyll 模型上下文与拉取 / 对话输入输出优化 / 30 动作桌宠（versionCode 49）
- 环境：Alpine 镜像测速写最快源；本地 zip/tar.gz/脚本一键导入到 环境/local/ 并识别入口；`/root/env` 挂载；PRoot 轮询 20ms。
- 模型：总窗口/输入上限/输出上限三项独立 + 跟随自动（0/留空）；拉取候选 URL/完整 URL/自定义头与 limit.context/input/output 解析。
- 对话：TextFieldValue 光标保持；长按灯泡优化要求弹窗；上下文占用小条。
- 桌宠：用户 3 张图重新抠图生成 30 个透明底精灵（日常/交互/状态各 10），点击循环切换并显示动作气泡，空闲随机日常动作+动效。
- 版本 0.1.48 / code 49；compileDebugKotlin、assembleDebug 离线通过（17s）；APK 35,352,284 字节 sha256 `1fe690d0909e057f00ec12d26211171290304653afc048843ba72f4d4aab9450`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.48-20261219测试版.apk`（旧 v0.1.47 删除）。**未实机**。


### 2026-12-19 11:40 — v0.1.47：去重手机控制与内置能力 / 修复 read_file 误截断 / 解决一段话后长时间卡住（versionCode 48）
- 去重：移除重叠的 `phone_list_files/read_file/open_app/open_url/action/shell/status` 工具与独立手机控制开关；设置页仅保留统一内置能力分组与权限模式；旧调用返回迁移引导。
- 读取截断：≤24KB 文件 read_file 从 offset 起完整返回；parseFieldsLoose 保留 offset/limit 数值参数；大文件截断提示改为继续 read_file 下一段。
- 长时间卡住：工具先插入执行中工具行并实时刷新进度/已用时；停止/插话取消安装下载；SSE 增加 90 秒无内容空闲超时。
- 版本 0.1.47 / code 48；compileDebugKotlin、assembleDebug 离线通过（19s）；APK 33,719,154 字节 sha256 `c984bc52d9f1cd4e1b206140a307e5de71d43b003e20272b033cdc6ff46cbee4`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.47-20261219测试版.apk`（旧 v0.1.46 删除）。**未实机**。


### 2026-12-19 03:45 — v0.1.46：开发读写/流式性能优化 / 逆向工具会话复用与适配 / 冗余清理 / 内置环境实时进度条与取消（versionCode 47）
- 性能：根目录/数据目录写探测 3s 缓存、路径解析与 `relPathOf` 快速路径、`write_file` 单次解析写入且不再回读整行数、`read_file` 单遍流式窗口、流式工具标记剥离快速路径+预编译正则、状态未变跳过回写、`updateMessage` 单遍重建、聊天输入状态下放仅重组输入区、MCP 会话复用与 Root/分类缓存。
- 逆向工具：`McpService` 按 URL+请求头缓存会话（首次握手后复用 Mcp-Session-Id，失效重建重试，重启 `invalidateAll`）；`mergeLocAmcpTools` 合并权限与开关；`web_preview` 仅工作区内文件；`LocAmcpServer` 日志时机修正。
- 清理：删除 `DevSandbox.parseCall`/`stripCall`、废弃 `Screen.SettingsLocAmcp` 路由分支（旧持久化键仍重定向）、统一 `dirSize` 实现。
- 内置环境：启动后台预释放 Alpine；安装/下载进度 StateFlow 实时进度条（阶段/百分比/字节/日志尾）+「取消下载」；取消终止进程/断开连接、清理 `.part`/半成品目录/标记、恢复未安装并解锁；`env_call` 最近调用 60s 节流写盘。
- 版本 0.1.46 / code 47；`compileDebugKotlin`、`assembleDebug` 离线通过（36s）；APK 33,727,214 字节 sha256 `9c817a687e31bceb0a7b90155304b26063ebb576f2a85adb54f5ee5b4dd4e6c8`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.46-20261219测试版.apk`（旧 v0.1.45 删除）。**未实机**。


### 2026-12-19 03:05 — v0.1.45：多语言实时预览 / 模型与思考强度横向滑动 / 任务状态判定 / 灵动岛修复（versionCode 46）
- 多语言预览：新增 `CodeUiPreview.kt`；`previewKind` 增 `codeui`；预览弹窗 500ms 自动刷新。
- 模型/思考强度：长模型名可左右滑动看全，档位与默认强度行横向滚动。
- 任务状态：`isExplicitlyDone` 仅做标记；交付文件不再等于完成，新增 `OverlayPhase.DELIVERED`「已交付文件」，通知改「本轮结束」。
- 灵动岛：权限校验、发送后校验、被移除补发、MIN 渠道自愈、设置页状态与授权入口。
- 版本 0.1.45 / code 46；编译打包通过；APK 33,691,546 字节 sha256 `e405ade4dbcce8f84d276dc2626c53b4f692195b7830f19bd50361f5cf57e65d`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.45-20261219测试版.apk`（旧 v0.1.44 删除）。**未实机**。


### 2026-12-19 01:20 — v0.1.44：deepseek-flash 输出 384K 识别 / 工具解析纠错 / 去除自动续跑与未输出修复 / 内置 Android 构建环境（versionCode 45）
- 模型上限：deepseek-flash 393,216（384K）/1M，支持思考；/models 深度解析与 K/M 单位；预设加 262K/384K。
- 工具：删除旧重复 `parseCallJson` 使占位名纠偏真正生效；嵌套 arguments/缺 tool/字段别名自动纠正；工具输出头尾保留。
- 输出：移除自动续跑守卫与 nudge 行；对齐 Aiqyll/dsh-Go 的 SSE 完整性校验与思考/正文流式展示。
- 环境：Android 环境 JDK/SDK 36·35·34/build-tools 36·35·34/Gradle 8.11.1、ARM 替换、15 分钟超时、尾部报错保留。
- 版本 0.1.44 / code 45；编译打包通过；APK 33,750,454 字节 sha256 `bbbfe7603f47a604d0f087a99de8b26171b75d365e5239a918f103f09c51cd20`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.44-20261219测试版.apk`（旧 v0.1.43 删除）。**未实机**。


### 2026-12-19 01:04 — v0.1.43：协议纠偏强制真实工具执行 / 占位工具名纠偏 / 大文件分片追加与校验 / 计划句强制续跑（versionCode 44）
- 占位工具 `dev_call*` 自动解嵌套/按字段推断纠正，失败返回白名单+模板并立即重试；计划句扩展匹配与未闭合调用追问；系统提示新增强制协议与防截断分片规则；append_file + read_file offset/limit + 写入完整性校验。
- 版本 0.1.43 / code 44；编译打包通过；APK 33,651,474 字节 sha256 `8d1b1111650ad96d60c3cd39c7504b9aeef9601897973b2861d57785f93f0e1f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.43-20261219测试版.apk`（旧 v0.1.42 删除）。**未实机**。


### 2026-12-19 00:50 — v0.1.42：加强保活 / 被迫中断重新对话 / 分段开发自动续跑 / Java 实时 UI 预览（versionCode 43）
- 保活：前台服务 + WakeLock/WifiLock + stopWithTask=false + onTaskRemoved/看门狗拉起 + 电池优化白名单/应用设置入口；流式期间临时唤醒锁。
- 重新对话：网络异常等错误消息下新增按钮，回滚失败轮次并按原消息重发。
- 一次开发完：工具调用上限 120、自动续跑最多 8 次；强完成标记与 APK 未交付检测；提示词禁止分段交付。
- Java 实时预览：Android XML/程序化控件、Swing、类结构三种 HTML 渲染；500ms 自动刷新。
- 版本 0.1.42 / code 43；编译打包通过；APK 33,642,250 字节 sha256 `0a37c2853a7540a0e4957279692d60066933984c72e14eb22d0670b0ab435a46`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.42-20261219测试版.apk`（旧 v0.1.41 删除）。**未实机**。


### 2026-12-19 00:12 — v0.1.41：假性停止检测与自动催促 / 占位工具容错 / 补全内置开发环境 / 思考链滚动平滑（versionCode 42）
- 核查结论：截图确为「汇报式假性停止」——Agent 循环在无 DEV_CALL 时直接结束，模型只输出「继续补齐服务、下载、Root 安装、通知与保活相关类。」即被当成完工；`dev_call_placeholder` 为模型幻觉工具名，错误已作为 tool 消息回传（非直接死因）。
- 假性停止守卫：`MiaoViewModel.kt` 在开发上下文无工具调用且 progressOnly（`FALSE_STOP_INTENT`/未勾选任务清单/短冒号结尾）或空正文仅思考（未交付文件）时，追加 `nudge`（ChatScreen「自动续跑」）催促消息并继续同一任务循环，最多 2 次；提示词新增禁止只说不做/任务清单/完成标准/禁止占位名；DevSandbox 未知工具错误附可用工具+格式示例。
- 补全内置环境：compile + kotlinc 2.0.21；android + Gradle 8.11.1（镜像→官方回退）+ platforms 35/34 + build-tools 34.0.0；verify 与超时（1800s）同步。
- 思考链平滑：Ticker 50ms 节流、640 字尾窗、180ms 线性；去每 token 滚动协程；脉冲 alpha 绘制阶段读取；仅思考无正文沿用原样展示。
- 版本 0.1.41 / code 42；编译打包通过；APK 33,593,310 字节 sha256 `ac65db8bc0fce3411ea9e70921f70822c4abe12f259d2ce4c200b5d278d884ef`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.41-20261219测试版.apk`（旧 v0.1.40 删除）。**未实机**。


### 2026-12-18 23:45 — v0.1.40：解决不能一次性开发完（开发工具调用 12→72 / 批量调用 / 项目名与路径规范化 / 读写同规则）（versionCode 41）
- 根因：① 开发工具累计调用硬上限 12 次，多文件项目（GHInstaller 等）写 8 个文件+读取即触顶被强制停止；② 自动项目名把「开发一个应用：GHInstaller」截成「应用」，模型按提示写 `应用/GHInstaller/...` 被再次套项目/分类 → 文件分散在 `代码/应用/GHInstaller`、`其他/应用/GHInstaller`，读取被拼成 `应用/应用/GHInstaller/...` 报文件不存在。
- `MiaoViewModel.kt`：`DEV_MAX_CALLS = 72`；单回复所有 DEV_CALL 顺序执行（无 take(4)）；prompt 增加项目路径规范与一次开发完指引；`deriveProjectName` 宽泛词黑名单 + 英文标识提取；项目名以会话绑定项目强制覆盖模型 project。
- `DevWorkspace.kt`：`sanitizeSegment` 同时替换 `/`；项目模式 `resolveTarget` 去首段分类目录与项目名后按扩展名归类，统一 `<分类>/<项目名>/<相对路径>`。
- `DevSandbox.kt`：移除 `pathWithProject`；`resolveExisting` 用与写入一致的规范化路径查找并兼容旧路径，读取/运行/预览/删除/cat/rm 全部接入。
- 版本 0.1.40 / code 41；编译打包通过；APK 33,585,825 字节 sha256 `47144b8103291007e8bec94083cd23674cae387c14b6fd1b5594a0e54eb30eb3`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.40-20261218测试版.apk`（旧 v0.1.39 删除）。**未实机**。


### 2026-12-18 23:12 — v0.1.39：去除自动续写/空正文补全（原样输出）· OpenAI 兼容口径对齐 Aiqyll/dsh-Go（versionCode 40）
- `MiaoViewModel.kt`：删除空正文补全 3 次（`emptyBodyRetries`）、正文截断自动续写（`continuations`）、开发工具截断/未完成调用续写分支及全部「系统提示：…继续输出」tool 消息；保留 DEV_CALL/MCP 工具执行循环（执行结果回填后续轮思考，不属续写）。输出多少展示多少。
- 原样展示：`finishAssistant`/`stopGeneration` 仅有思考无正文时不再写入「（已思考完成，未返回正文）」，正文保持空，由 `AssistantCard` 既有「纯思考行」样式展示；完全空响应回退「（模型没有返回内容）」。
- `CloudProtocols.kt`：OpenAI 兼容请求按 Aiqyll 口径——o 系（`^o\d`）/gpt-5 系 system 改 `developer`、改发 `max_completion_tokens`；o 系/gpt-5/kimi-k3/deepseek-reasoner 不发送 `temperature`（Responses API 同样跳过）；保留 v0.1.38 的 `reasoning_details` 解析与流尾 usage 保留。
- 清理：`ChatScreen.kt` 移除 `continue` 工具标签/图标；`ModelCatalog.kt` 移除 `MAX_OUTPUT_CEILING`；`DevSandbox.kt` 注释更新；`guide/chat.md` 同步。
- 版本 0.1.39 / code 40；编译打包通过；APK 33,584,186 字节 sha256 `1c0ed60dbe5e7a4e713d75f11d268b5a33366ff6cbbcc0af153e04530808f409`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.39-20261218测试版.apk`（旧 v0.1.38 删除）。**未实机**。


### 2026-12-18 22:50 — v0.1.38：修复思考完成未返回正文 / 本轮费用显示 / 背景图与取色一体化开关 / 发送键随主题 / 模型上限自动识别与初次配置内联参数（versionCode 39）
- 思考未返回正文：`CloudProtocols.kt` 解析 `reasoning_details`、按上下文裁剪历史、Gemini 截断上报；`CloudChatService.kt` 不在 `Done` 提前 break，读到 `[DONE]`/EOF 后统一结束帧保留尾包与 usage；`MiaoViewModel.kt` 请求输出上限取模型配置/识别值（不再硬抬 8192）、空正文补全最多 3 次（翻倍至模型上限、末次 `reasoningEffort=none`）、正文截断自动续写最多 2 次、开发工具/MCP 达到上限或 MCP 未启用时明确说明（不再剥空成空正文）。
- 本轮消耗：`MiaoViewModel.kt` 每轮结束即时结算 token（usage 缺失按字符估算），取消/插话在 `finally` 估算在途轮次，插话 token 带入下一条合并计费，发新消息清空上轮成本；`CostEstimator.kt` 移除 0 价 `glm-4-flash` 行并在有 token 却为 0 元时回退默认价。
- 背景图一体化：`SettingsAppearanceScreen.kt` 合并为「背景图与主题色」单卡；`WallpaperConfig.extractTheme` + `MiaoStore` 持久化；开/关「使用背景图提取主题色」控制选图/换图是否自动取色并应用图片主题；手动选预设/自定义色自动关开关；移除旧取色入口及 `applyThemeFromImage`/`applyThemeFromWallpaper`。
- 发送键：`SendButton` 发送/插话用 `palette.primary`，停止保持 `palette.danger`。
- 模型参数：新增 `ModelCatalog.kt` 自动识别 + 合并；`CloudChatService.fetchModelInfos` 解析 `/models` 附带上下限/识图/思考；`ModelParamsForm`/`ModelConfigSheet` 复用表单，供应商编辑页（含新建）点模型行直接配置上下文/输出/识图/思考档位/默认思考强度；保存规范化 `normalizeSaved`；`MiaoUiState.config` 实际使用模型输出上限与上下文窗口；`AiModelConfig.defaultEffort` 会话未指定时生效。
- 版本 0.1.38 / code 39；编译打包通过；APK 33,589,238 字节 sha256 `9e0d8684824f4f654cb41ae1c099cf6792a52405021ce72af8b3899bc673c541`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.38-20261218测试版.apk`（旧 v0.1.37 删除）。**未实机**。


### 2026-12-18 21:59 — v0.1.37：余额点击刷新+Q弹 / 提示词优化撤回 / 隐藏项目按钮与发送键防挤压 / 修复思考完成未返回正文（versionCode 38）
- 余额：点击气泡调用 `refreshBalance`，`Animatable` 0.84→1 弹簧回弹 Q 弹；刷新中 `↻`。
- 提示词：记录原文与优化结果，优化后按钮变「撤回原内容」，输入新内容/修改后恢复优化；全屏输入同步。
- 输入框：对话开始隐藏项目按钮；按钮 `requiredSize(36.dp)` 固定、流式间距 4dp 防挤压。
- 思考未返回正文根因与修复：补 OpenAI `finish_reason` / Anthropic `stop_reason` 解析；空正文补全 2 次并使输出上限翻倍（≤65536），要求直接输出正文。
- 版本 0.1.37 / code 38；编译打包通过；APK 33,550,814 字节 sha256 `3b7d59100b860bb6db9b07bc7b0c263614a4a986e223c298156a1582d88bab6f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.37-20261218测试版.apk`；推送 + Release v0.1.37，旧 v0.1.36 清理。**未实机**。


### 2026-12-18 21:38 — v0.1.36：APK 提取送逆向 / 技能多选卸载·折叠·分类记忆 / 聊天长回复与思考点击收起 / 直显滑动·全屏·AI 可读控件涂画·HTML 转 Python/C / 权限页重构与自动开启（versionCode 37）
- 聊天：加号提取APK安装包（已安装应用列表/搜索/流式复制到 Mychangwu/应用/引用/预填逆向请求）；长回复折叠预览+展开全文+点击内容收起；思考链展开点击内容收起。
- 技能：长按多选卸载、全选、批量删除、确认；详情指令正文折叠可点击展开/收起；`skillsTab` 记忆分类返回不退回插件页。
- 直显：点选 JS 允许滑动、涂画双指滚动、全屏查看、点选控件与涂画自动以 AI 可识别格式填入输入框；新增 `HtmlUiConverter` 转 PyQt5 Python / GTK3 C。
- 设备控制与权限：总开关置顶、权限模式与授权状态融合、模式按钮在授权状态上方、缺权检测、手机控制工具并入统一分组；权限满足自动开启默认分组。
- 版本 0.1.36 / code 37；编译打包通过；APK 33,542,254 字节 sha256 `026d87724ffb8f14c9968c22b2728ebfd2b472136522f82b4bef21a5596f7232`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.36-20261218测试版.apk`；推送 + Release v0.1.36，旧 v0.1.35 清理。**未实机**。


### 2026-12-18 21:17 — v0.1.35：设备控制与权限合并 / Skills 改 @ / 工作台删 Agent 预设·打通模型深度思考权限·底部改手册 / 手册圈形跳功能页（versionCode 36）
- 合并：`SettingsPhoneControlScreen.kt` 改名「设备控制与权限」并加入「缺少权限检测」（缺什么权限→哪些功能不可调用→去授权/重新检测）与原内置逆向能力全部区块；删除 `SettingsLocAmcpScreen.kt`；`MiaoIcons.Shield` 新图标；设置中心/更多功能单入口；路由重定向；引导文案统一。
- 聊天：Skills 入口改「@」文字圆钮（`ComposerGlyphButton`）。
- 工作台：删 Agent 预设；模型行→`ConversationModelSheet`；深度思考行循环切换 `ReasoningEffortOptions` 并调用 `setConversationReasoningEffort`；权限行 `produceState` 真实检测 `BuiltinPermissions` 显示能力/缺失项并跳权限页；底部「对话」→「使用手册」。
- 手册：`ManualScreen` 增加 `onNavigate`，目录行圈形「进入功能」、正文底部圈形主操作 + 相关章节，参考 Aiqyll 相关章节跳转；指南同步（workbench/chat/extension/reverse-control/overview）。
- 版本 0.1.35 / code 36；编译打包通过；APK 33,458,234 字节 sha256 `a7e39b68e4351a9806d49fbc25014c17827dfd9feb02a41c211ac76798645bb5`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.35-20261218测试版.apk`；推送 + Release v0.1.35，旧 v0.1.34 清理。**未实机**。


### 2026-12-18 19:45 — v0.1.34：抽屉会话文件夹缩小 / 界面去内部名称 / 内置能力免启动直调 / 权限说明与校验（versionCode 35）
- 抽屉：`MainActivity.kt` 会话文件夹 Row 缩小（外 padding 2dp、内 8/2/4/4、图标 13dp、名称 11.5sp、副标题 9sp、项目徽标 8.5sp、箭头 14dp、编辑按钮 24dp/图标 11dp），空文件夹提示 9.5sp。
- 去内部名称：界面与手册（设置页、更多功能、SettingsCenter、SettingsMcp、SettingsAbout、ManualCatalog、reverse-control.md）不再显示内部组件名；内部标识/许可文件/代码标识保留，功能逻辑不变；工作目录改 `MuyunData/软件/逆向工具`，日志中性化。
- 内置化：条目名「内置工具」默认启用；`ensureLocAmcpReady` 自动启动引擎并拉取清单；设置页只保留总开关/权限授权/能力分组，移除服务地址与启停按钮；AI 直接调用并自动就绪；工具消息前缀改「内置工具 · 工具名」；提示词分内置能力与外部 MCP 两段。
- 权限：新增 `core/dev/BuiltinPermissions.kt`（所有文件访问→逆向分析/文件系统；Root 或 Shizuku→系统控制；无障碍或 Root→屏幕输入；网络部署/其他无需额外权限）；设置页实时显示四项权限状态（去授权/检测/打开）与分组「权限已满足/权限不足」、所需权限、禁用态开关、去授权按钮；VM 开启前校验、默认启用/刷新按权限过滤、`syncBuiltinPermissions` 收回权限自动关闭、工具运行前 `denialForTool` 再次校验并返回明确说明。
- 版本 0.1.34 / versionCode 35；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 33,445,146 字节 sha256 `03154bc6a4257a23d1b0c2e2b258e4b28e9d3e61172ab592ee319c1b8eb57e3b`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.34-20261218测试版.apk`（旧 v0.1.33 删除）；推送 GitHub + Release v0.1.34（`MuyunMiaoAI-v0.1.34-test.apk`），旧 v0.1.33 Release/tag 清理。**未实机**。


### 2026-12-18 17:50 — v0.1.33：内置 LOCAmcp + 长按弹层改版 + 任务中发送双策略（versionCode 34）
- 读取 LOCAmcp 社区开源版（MIT）源码与预编译二进制，将 arm64/x86_64 `liblocamcp.so` 内置并随包携带许可；`LocAmcpServer` 本机启动（127.0.0.1:15399 + Bearer Token + 工作目录 MuyunData/软件/LOCAmcp）、`LocAmcpCatalog` 分类/优先级、MCP 全量拉取工具、默认启用逆向/文件/系统/网络部署、系统提示 52 个常用工具 Schema + 其余工具名、`adaptedLocAmcpCall` 原生替代 web_preview/app_list/app_launch；`SettingsLocAmcpScreen` 启停/重启/刷新/分类开关/日志 + 设置中心/更多功能/手册/关于页许可。
- 长按弹层：`MessageActionOverlay` 底部面板（顶部消息预览、图标动作行+说明、取消），顶栏联动变暗，用户消息仅复制/引用。
- 任务中发送：回答「直接读还是等完成」——实现两种可切换模式：立即读（默认插话打断当前生成带上下文继续）与排队完成（不打断，队列在任务结束后自动继续）；状态条显示排队数量，停止清队列。
- 版本 0.1.33 / code 34；编译打包通过；APK 34,181,825 字节 sha256 `6bfd7dc32175b98966aceb3146c17b07f7a678317b9836c199983e2093879aa9`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.33-20261218测试版.apk`；推送 + Release v0.1.33，旧 v0.1.32 清理。**未实机**。


### 2026-12-18 10:18 — v0.1.32：任务中插话 / 长按复制引用再次回答补充 / 自动项目文件夹 / 可折叠文件夹绑定项目 / 统一数据 MuyunData（versionCode 33）
- 插话：`sendMessage` 流式时取消旧任务并 join，`steerAbortPending` 让 `finishAssistant(interrupted)` 保留上下文不写占位，再带完整会话上下文续写；提示加「任务中插话」；Composer 生成中有输入时显示主色插话发送 + 独立停止键。
- 长按消息：`MessageBubble` 助手区域 `combinedClickable` + `DropdownMenu`（复制/引用/再次回答/补充内容）；引用条 `QuotedChip`，发送附 `[消息引用：AI 回复]`，气泡只显示标签；空正文回退思考。
- 项目：`deriveProjectName`/`ensureDevProject`/`projectOf` 自动建项目文件夹与绑定会话；`resolveTarget` 项目子目录、`pathWithProject` 补项目段；@ 面板项目区引用并绑定。
- 文件夹：`ChatFolder.boundProject` 持久化；`createChatFolder(name, project)` 留空自动命名、`updateChatFolder`、`deleteChatFolder`、`moveConversations` 带项目绑定；`DrawerPanel` 分组默认收起、点击展开、铅笔编辑。
- 数据：`DataWorkspace`（MuyunData + 清单）、`DevEnvironment.envRoot` 指向 MuyunData/环境 + 启动迁移旧目录、`data_list`、系统提示、`SettingsDataScreen` 统一数据管理区添加/删除自定义项。
- 版本 0.1.32 / code 33；编译打包通过；APK 23,196,904 字节 sha256 `8b8f53fb820ed979cac3183c040b7e94012429e9b390becd5567ab24278d5c15`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.32-20261218测试版.apk`；推送 + Release v0.1.32，旧 v0.1.31 Release/tag 清理。**未实机**。


### 2026-12-17 15:52 — v0.1.31：直显选择框持久/单选多选/涂画 Aiqyll 画笔移植 / 全功能审计补漏（versionCode 32）
- 选择框消失：原 `PICKER_INSTALL_JS` 点选后 650ms 恢复 outline。改为 `__muyunPickMarks` 持久高亮（outline 画元素自身，参考 Aiqyll LiveDevWebView highlight），`__muyunSyncPicks` 按已选集合同步；`MiaoLocalWebPreview` 接收 `pickedSelectors`，`onPageFinished` 与 `LaunchedEffect(pickMode, pickedSelectors)` 同步（刷新恢复、单选仅 1 框、多选全保留、移除/离开还原）。
- 单选/多选：`pickMulti` 默认多选；单选替换并保留同元素要求；多选重复元素定位已有项不重复；提示横幅/计数/完成（N）适配。
- 涂画：移植 Aiqyll `LiveDevBrush.kt` 为 `WorkbenchBrush.kt`（GPL 头 + FUSION 登记）；四色圆点 + 笔宽循环 + 撤销/清空；`brushPromptLine()` 发各颜色笔数；涂画无文字按默认要求发送；修掉原「无 picks 强制要求文字」与占位提示矛盾。
- 全功能审计补漏：`ChatScreen.sendCurrent` 补漏文件/图片附件（原来被静默丢弃），文件附件选时 `readTextFile` 读取≤64KB 文本发送，图片占位提示暂不支持理解，气泡隐藏附件正文；`MiaoViewModel.chatDraft` 草稿跨页保留；手册 `workbench.md` 更新。未打通项已记入 STATE next（本地 MNN/语音/图片多模态/MCP OAuth/Shizuku binder 等）。
- 版本 0.1.31 / code 32；编译打包通过；APK 23,115,164 字节 sha256 `9c04643b622b3aadd842961d86d8a7dc0e663e68994fec0c3505ec8af23c792f`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.31-20261217测试版.apk`（旧 v0.1.30 删除）；推送 + Release v0.1.31，旧 v0.1.30 Release/tag 清理。**未实机**。


### 2026-12-17 11:42 — v0.1.30：修复 DSML 工具调用不出产物 / 隐藏 AI 代码 / 思考链自动窗口与次级 Markdown（versionCode 31）
- 用户 11:34 附两图：修复不生成产物；不显示 AI 生成代码；输出接近示例图（思考行→工具行→分点摘要→交付产物卡）；思考链参考 Aiqyll 与 dsh-Go。
- 根因：DeepSeek 模型把原生 DSML 工具调用标签直接输出在 content 中（`<...DSML...invoke name="write_file">` + `parameter name=...`），只识别 `<<<DEV_CALL>>>` 导致标签/整份 HTML 泄漏在气泡且 write_file 未执行。
- `DevSandbox.kt`：DSML 泛化解析（invoke/parameter 正则可容忍竖线/空格/换行）、XML 实体还原、normalizeTool；`parseCalls` 合并调用；`stripCalls`/`stripStreamingCalls` 去除完整/未闭合/半截 DSML（`findUnclosedDsml`/`trimPartialDsmlTail`）；`hasUnfinishedCall` 未闭合触发续写；普通正文 DSML 字样不误伤。
- `MiaoViewModel.kt`：提示词说明两种调用格式均可并勿重复；截断续写改写中性沿用原格式；交付摘要改清晰分点（文件/位置与打开方式/功能要点，几行到十来行）。
- `AssistantMarkdown.kt`：长代码块（>12 行）默认完全收起只显示「语言 · N 行 · 查看代码」，点击才展示源码；`secondary` 次级色。
- `ChatScreen.kt`：`ReasoningStrip` 传 `streaming = message.pending`；进行中自动展开三行实时窗口 + 标签呼吸；streaming 结束自动收回；折叠预览 `reasoningPreviewLine`（进行中取末行/结束取首行并剥 Markdown 记号）；展开用 `AssistantMarkdownText(secondary=true, 12sp/18sp)`。
- 版本 0.1.30 / code 31；compileDebugKotlin、assembleDebug 离线通过；APK 23,088,008 字节 sha256 `6a698e12a628ab90fdfe2c1ef2dfb023afccfc88e5c2f28e4b9f390ffd8a680b`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.30-20261217测试版.apk`（旧 v0.1.29 删除）；推送 GitHub + Release v0.1.30（`MuyunMiaoAI-v0.1.30-test.apk`），旧 v0.1.29 Release/tag 清理。**未实机**。


### 2026-12-17 10:25 — v0.1.29：AI 输出字号调小/排版紧凑、长代码块折叠、精简回复与 HTML 自动落盘产物、产物卡参考 dsh-Go（versionCode 30）
- 用户 10:10 指令：精简回复、开发产物展示参考 dsh-Go，不输出冗长说明；HTML 等内容直接生成或更新为可使用的开发产物；AI 输出对话区字体调小保持排版紧凑。
- `AssistantMarkdown.kt`：默认 16sp/26.4sp → 14sp/21sp；标题由正文派生（+3/+1.5/+0.5sp，行高 1.35–1.4）；代码 0.875 倍（12.25sp）行高 1.5；表格 13sp；引用块/代码块/表格内边距收紧；块间距 4dp；围栏代码块 >12 行默认显示前 8 行 + 「N 行 · 展开 / 收起」。
- `ChatScreen.kt`：`AssistantCard` 间距 4dp、正文 14/21sp；`ReasoningStrip` 摘要 11.5sp、展开思考 11sp/16sp、流式三行窗口 11sp/16sp；`SkillUsedRow`/`DevToolMessage`/`ToolResultBubble` 11–12sp 紧凑行距；`DeliveredFilesCard` 超 4 项折叠「全部 N 个文件 ⌄ / 收起」，26dp 徽标 + 12sp 文件名 + 10sp 路径·大小。
- `MiaoViewModel.kt`：`buildSystemPrompt` 全局精简回复 + 开发流程强调直接 write_file 生成/覆盖更新、回复仅 1–3 行、禁止正文粘贴整份代码；新增 `autoDeliverReplyArtifacts` 回合结束自动落盘回复中的完整 HTML/SVG 代码块并替换为产物提示（挂入 files）。
- 新增 `core/dev/ReplyArtifacts.kt`：围栏扫描（保留原下标可替换、兼容 CRLF）、HTML 闭合校验、title/h1/时间戳命名、同名序号去重。
- 版本 0.1.29 / versionCode 30；compileDebugKotlin、assembleDebug 离线通过；APK 23,082,444 字节 sha256 `3c772baff9781260697688a805e78bde3b1c0d749b636c7f8ef5a981d501286e`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.29-20261217测试版.apk`（旧 v0.1.28 删除）；推送 GitHub + Release v0.1.29（`MuyunMiaoAI-v0.1.29-test.apk`），旧 v0.1.28 Release/tag 清理。**未实机**。


### 2026-12-17 07:45 — v0.1.26：毛玻璃错位/环境校验/目录收纳/直显多选防键盘/skills搜索置顶/AI去边框/侧栏缩小（versionCode 27）
- 用户 07:32 指令（附 3 张截图，调用 code-surgeon/ui-ux-pro-max/karpathy）：顶部毛玻璃镜像重影；内置环境未装完显示已安装；绑定目录后会话出现绑定文件夹名并收纳；直显点选点击输入框弹键盘；点选新增多选可逐项提要求点完成回主对话并显示在对话框；开发主项目输入名字不随键盘上移；引用 skills 加搜索与置顶；取消 AI 输出边框；左侧栏会话按钮缩小。
- `MainActivity`：毛玻璃坐标修复（页面层 Box 去 `statusBarsPadding`，`AnimatedContent` 加全屏+状态栏内边距）；`ConversationItem` 整体缩小并去重同名目录标签；`WorkbenchLiveTab` 回调传 `onOpenChat`。
- `LinuxEnv/DevEnvironment/SettingsEnvScreen`：rootfs 内符号链接安全校验、`verifyCommand` 二次校验、`force` 复用、过滤失效环境记录、共享大小 0、脚本严格化。
- `MiaoViewModel/MiaoStore/ChatScreen`：文件夹自动收纳、`pinned_skills` 持久化与置顶、技能搜索、弹层 `imePadding`、`AssistantCard` 无框。
- `WorkbenchPanel`：点选 JS 拦截 + 原生失焦 + `PickedDraft` 多选列表与完成回对话。
- 版本 0.1.26 / versionCode 27；compileDebugKotlin、assembleDebug 通过；APK 23,038,880 字节 sha256 `adf4cc52781a5a91cb2433400ce1ffcc9372c4f1a55d79ad5bfa712584695bdb`；归档 `a沐云杪AI-v0.1.26-20261217测试版.apk`（旧 v0.1.25 删除）；业务提交 `b788b8a`；推送 GitHub + Release v0.1.26（`MuyunMiaoAI-v0.1.26-test.apk`），旧 v0.1.25 Release/tag 清理。**未实机**。

### 2026-12-16 22:35 — v0.1.25：思考防抽搐（三行窗口+逐帧贴底）/ AI 输出铺满 / 开发直显修复（versionCode 26）
- 用户 22:20 指令（附视频与截图，调用 ui-ux-pro-max/karpathy/沐云开发交接/code-surgeon）：修复视频中思考抽搐；AI 输出左右铺满；修复开发直显不显示；多用 Aiqyll 与 dsh-Go 源码。
- `ChatScreen.kt`：`ReasoningStrip(active)`、`ReasoningTickerWindow`（恒高 3×17sp，尾部 1200 字、无界高度 Layout 测量 + graphicsLayer 80 线性 160ms 上滑）、`reasoningTickerTail`；折叠摘要取首行前 40 字并显示「思考中」；`AssistantCard` thinkingActive/showTyping（思考流式时隐藏 TypingDots 占位行）。滚动改 Aiqyll 式逐帧贴底校准：`followBottom`、拖拽立即暂停、`snapshotFlow { !isScrollInProgress && !canScrollForward }` 恢复、帧循环 + `streamTick` 同帧 `scrollToItem(lastIndex, Int.MAX_VALUE)`。`BoxWithConstraintsCompat` 回传全宽，助手 `bubbleMax = maxBubbleWidth`、用户 `*0.82f`。
- `WorkbenchPanel.kt`：`WorkbenchLiveTab` 重写——扫描过滤 html/htm、index.html 优先、优先绑定项目、记录 `scanError` + 空态显示工作区路径；`MiaoLocalWebPreview`（remember WebView + DisposableEffect 销毁 + shouldInterceptRequest 虚拟源 `https://muyun.local/` 经 `localAssetResponse` 读文件并设 MIME、防穿越；外链拦截；加载中/404/错误态；刷新保留 scrollY）；`AndroidManifest.xml` 增 `usesCleartextTraffic=true`。
- 参考来源：dsh-Go `thinking_pill.dart`（ThinkingTicker 思路）、Aiqyll `AIChatPanel.kt`（逐帧贴底校准）、Aiqyll `LiveDevWebView.kt`（WebView 生命周期/导航/滚动保留思路），均已登记 PROVENANCE。
- 版本 0.1.25 / versionCode 26；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 23,016,672 字节 sha256 `76dc4bc0c50bf5ecd681b0c149167fce55302733598f360ac01b20cd2b6e03b7`；归档 `a沐云杪AI-v0.1.25-20261216测试版.apk`（旧 v0.1.24 删除）；业务提交 `d3b3d5c`；推送 GitHub + Release v0.1.25（`MuyunMiaoAI-v0.1.25-test.apk`），旧 v0.1.24 Release/tag 清理。**未实机**。

### 2026-12-16 21:54 — v0.1.24：修复 AI 流式输出抽搐 + 输出字号对齐 dsh-Go（versionCode 25）
- 用户 21:47 指令（调用 code-bug-analyzer）：修复 AI 输出内容抽搐；AI 输出改为 dsh-Go 同款大小。
- `ChatScreen.kt`：移除每 token 触发的 `animateScrollToItem`；`LazyColumn` 末尾加底部锚点；新增 `stickBottom` 贴底跟随（`collectIsDraggedAsState` 上滑暂停跟随、回底恢复；增量无动画 `scrollToItem`，仅新消息且非流式平滑滚动）；切换会话贴底；移除 `Modifier.animateItem()`；`ReasoningStrip` 摘要行 `weight(1f)` 防止箭头左右滑动。
- `AssistantMarkdown.kt` 重写：正文 16sp/26.4sp（dsh-Go `chatBody` 16sp × 1.65）；标题 20/18/16.5sp（行高 1.4/1.4/1.45）；行内代码/代码块 14sp（0.875 倍）、代码块行高 21.7sp（1.55）；表格 14.5sp/21sp；引用 15.5sp；新增 `MdInlineText` 用 `remember` 缓存 AnnotatedString，减少逐 token 整段重排。
- 版本 0.1.24 / versionCode 25；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,998,036 字节 sha256 `06f9c2358a6eb899ffac99f3d3d49fa0631698648682386aeaff3c12f63342ac`；归档 `a沐云杪AI-v0.1.24-20261216测试版.apk`（旧 v0.1.23 删除）；业务提交 `f888e62`；推送 GitHub + Release v0.1.24（`MuyunMiaoAI-v0.1.24-test.apk`），旧 v0.1.23 Release/tag 清理。**未实机**。

### 2026-12-16 19:45 — v0.1.23：开发对话修复 / 视频风格输出 / 右侧开发工作台 / 状态栏统一 / 输入体验 / 更多功能（versionCode 24）
- `DevSandbox`：`parseCalls/stripCalls/stripStreamingCalls/hasUnfinishedCall/repairJson/parseFieldsLoose`，恢复 `normalizeTool`。
- `MiaoViewModel`：默认 maxTokens 8192（Models/MiaoStore/UI state）+ requestCfg 下限；流式 rawResponse 与可见内容分离；多调用（每轮≤4、总≤12）；自动续写（`continue` 工具行）≤2；`turnFiles` 在 finally 挂到当前 assistant 并 `finishAssistant`；修复空正文回退；计划模式提示与工具拦截；任务计时字段。
- `AssistantMarkdown.kt` + `ChatScreen`：`AssistantCard` 纯思考中间消息一行条；正文 Markdown；`StreamingStatusPill`；紧凑字号；`hideImeForSheet` 接入 @/附件/引用/技能/项目；`Composer` 有草稿不透明 alpha 1f。
- `ui/workbench/WorkbenchPanel.kt` + `MainActivity`：右侧滑出工作台（信息/直显）；WebView 预览、JS 点选桥、Canvas 涂画、自动刷新、发送 AI；顶栏网格按钮；状态栏与顶栏共用 `bgTop` 0.99→0.94→0.46→0 渐变 + 模糊，页面层 statusBarsPadding；更多功能改名与去重；手册新增 workbench.md（14 篇）并同步更多功能字样。
- 版本 0.1.23 / versionCode 24；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,990,716 字节 sha256 `9838792f03505710805db36c8616d2b6c789c7fc1794d9ef8c244b5695a1880f`；归档 `a沐云杪AI-v0.1.23-20261216测试版.apk`（旧 v0.1.22 删除）；业务提交 `a067f99`；推送 GitHub + Release v0.1.23（`MuyunMiaoAI-v0.1.23-test.apk`），旧 v0.1.22 Release/tag 清理。**未实机**。

### 2026-12-16 19:10 — v0.1.22：顶部一体化 / 桌宠缩小 / 项目与会话文件夹 / 按项目导出 / 真实 Alpine Linux 环境 / Skills 主动引用 / 设置精简（versionCode 23）
- `MainActivity` 顶部栏 `TopBarFrostedBackdrop` 改 `bgTop` 渐变 0.98→0.92→0.46→0 + 模糊；`ModeSwitch`/`CloudLocalSwitch` 用 `palette.glass` 统一。
- `WhaleBalance.kt` 重写动态全宽：桌宠 30×36/36×44dp 休息在余额左侧、每 14–26s 沿输入框上沿全宽走 3.6s；余额缩小 11.5/9sp；`ComposerTopRow` rowHeight 40dp，消息底部留白 184dp、欢迎页 150dp。
- 项目/文件夹：`DevProject/listProjects/createProject`、`bindConversationProject/unbindConversationProject`（自动建/复用 ChatFolder，会话 folderId 自动归类）、系统提示注入项目上下文、`ComposerProjectChip` + `ProjectPickerSheet`（新建并绑定/项目列表/解除绑定）。
- 导出源码：`exportSourceZip(root, project)` 筛选项目；`ExportSourceDialog` 共用；全部功能与开发沙盒顶部按钮打开选择弹窗。
- 真实环境：复制 Aiqyll PRoot 5 个 .so 到 jniLibs（arm64-v8a/x86_64）与 Alpine rootfs 到 assets/container；`packaging.jniLibs.useLegacyPackaging=true`；新增 `LinuxEnv.kt`（Kotlin tar.gz 解压 + DNS/阿里云源 + PRoot 运行 + /root/workspace 挂载）；`DevEnvironment.kt` 重写为真实 apk 安装四套环境（quick/compile/reverse/android），manifest/工具清单；`DevSandbox` env_* 传 context；`SettingsEnvScreen` 重写为真实 Linux 卡（初始化/测试 uname -a）+ 内置环境安装 + 调用/删除；`SettingsDataScreen` 计 Linux rootfs；`TerminalScreen` 优先真实 Linux（输入「模式」切换）。
- Skills：`sendMessage(raw, forcedSkillName)`、`buildSystemPrompt(forcedSkill)` 注入强制要求；ChatScreen 星芒技能按钮、`SkillRefChip`、`SkillPickerSheet`，发送后清除。
- 设置精简：移除 悬浮窗助手/防烧屏/内置环境/对话与记忆 入口；存储空间标题简化；`AllFeaturesScreen` 常用组在前（终端/产出的文件/内置环境/导出项目源码/使用手册/浏览器/悬浮球/防烧屏/后台运行），更多组在后。
- 手册更新 chat/builtin-env/storage/faq/overview 与 Catalog 关键词。版本 0.1.22 / versionCode 23；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 22,874,244 字节 sha256 `8be6c39837801c78d1a9445955e7bce7173af5e4068ec4998c45c774065ad0d9`；归档 `a沐云杪AI-v0.1.22-20261216测试版.apk`（旧 v0.1.21 删除）；业务提交 `c8b2bb6`；推送 GitHub + Release v0.1.22（`MuyunMiaoAI-v0.1.22-test.apk`），旧 v0.1.21 Release/tag 清理。**未实机**。

### 2026-12-16 18:30 — v0.1.21：余额回旧 / 思考折叠 / 交付文件下置 / 全部功能搜索去重 / 使用手册 / 内置环境与统一目录 / 源码导出（versionCode 22）
- `WhaleBalance.kt` 恢复 v0.1.20 之前版本（余额 + 本轮消耗气泡、90dp 桌宠）；`ChatScreen` `ComposerTopRow` 恢复 44dp 旧布局，消息底部留白 192dp、欢迎页 160dp；`ReasoningStrip` 默认收起只在思考行显示摘要；`AssistantCard` 改为回复正文 + 下方 `DeliveredFilesCard`；`MiaoViewModel` 把 `result.files` 挂到新 assistant 消息、工具消息不再带 files；`attachDeliveredFilesToReply` 迁移旧会话。
- `AllFeaturesScreen.kt` 重写：搜索框 + 去重后的三组卡片（当前对话/扩展功能/自动化与开关），集中悬浮球、防烧屏、后台运行，新增内置环境、使用手册、导出项目源码。
- 新增 `ui/manual/ManualCatalog.kt`/`ManualScreen.kt` + `assets/docs/guide/` 13 篇 md；`Screen.Manual` 路由；设置中心/全部功能入口。
- 新增 `core/dev/DevEnvironment.kt`：统一目录 `Mychangwu/环境/`、manifest.json/工具清单.md、四套内置环境（android/quick/reverse/compile）、installBuiltin/installFromUrl/registerLocal/call/remove；`DevSandbox` 增 `env_list/env_install/env_call/env_remove` 与系统提示；`SettingsEnvScreen` + `Screen.SettingsEnv`；`SettingsDataScreen` 增环境占用与逐项删除（`EnvRecord`）。
- 新增 `DevWorkspace.exportSourceZip()`、`MiaoViewModel.exportProjectSource()`、`WorkspaceScreen` 顶部导出按钮与全部功能入口。
- 版本 0.1.21 / versionCode 22；`compileDebugKotlin`、`assembleDebug` 离线通过；APK 15,264,294 字节 sha256 `c12936d437dd1c9d4276cfe18e5e0e28eda518fe9edb5852221ca245436cfc4a`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.21-20261216测试版.apk`（旧 v0.1.20 测试包删除）；业务提交 `059d533`；推送 GitHub + Release v0.1.21（`MuyunMiaoAI-v0.1.21-test.apk`），旧 v0.1.20 Release/tag 清理。**未实机**。

### 2026-12-16 17:00 — v0.1.20：输入框改矮 / 余额优化 / 思考一体化 / 去黑色灵动岛改系统实时活动 / 悬浮球优化（versionCode 21）
- `ChatScreen.kt`：输入框改矮（文本区最小高 74→42dp、15sp/21sp、内边距 9/6dp），底部留白 224→178dp、欢迎页 190→150dp；新增 `AssistantCard` + `ReasoningStrip`（思考区淡主色 5% 底 + 分隔线 + 正文同卡）；移除旧 `ReasoningRow`。
- `WhaleBalance.kt`：90→46dp 单行紧凑；桌宠 32×42 / 40×44 贴底左侧/沿底部走动；胶囊单行「余额 │ -本轮消耗」（去掉「本轮消耗」长文案）。
- 灵动岛：`MainActivity.kt` 移除 `DynamicIsland`；新增 `core/device/MiaoLiveActivity.kt`（系统实时活动：静默常驻进度通知、API 36+ Live Update 提升字段与 ProgressStyle/shortCriticalText、chronometer、点击带会话 id 跳转）；`MiaoNotificationCenter.ensureChannels` 注册 `miao_live` 渠道；`AndroidManifest.xml` 增 `POST_PROMOTED_NOTIFICATIONS`；`MiaoViewModel` 任务开始/阶段切换/结束发布/停止实时活动，`optimizePrompt` 同步；`SettingsNotificationsScreen` 文案更新。
- 悬浮球优化：`AgentOverlayService.kt` 任务开始自动展开气泡、终态 2.6s 后自动收起（点球后取消自动）；`MiaoViewModel` 上报按 `OverlayPolicy.shouldFlushDelta`（120ms）合流思考/回复、阶段切换与结束强制 flush；`TaskRuntimeState` 计入 `promptOptimizing`；`optimizePrompt` 上报 OverlayFeed。
- `SettingsCenterScreen.kt` 搜索占位「搜索设置」、无结果提示精简；版本 0.1.20 / versionCode 21；`SettingsAboutScreen`/`SettingsCenterScreen` 版本文案 0.1.20。
- 构建：`compileDebugKotlin`、`assembleDebug` 通过；APK 15,103,150 字节 sha256 `d89d2f062b46b7d4d05d49392508504ab7a5857e5aa2a53f8232f629a06bae76`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.20-20261216测试版.apk`（旧 v0.1.19 测试包删除）；业务提交 `60df761`；推送 GitHub + Release v0.1.20。**未实机**。

### 2026-12-16 16:30 — v0.1.19：防烧屏与悬浮窗助手（悬浮球）完全照搬 Aiqyll 源码（versionCode 20）
- 新增 `core/device/antburnin/`：`AntiBurnInService.kt`（照搬 Aiqyll 扫描线/黑屏悬浮窗服务，去 Hilt 改 `MiaoServices` 单例）、`AntiBurnInBlackActivity.kt`、`AntiBurnInSettingsRepository.kt`（DataStore `anti_burn_in_prefs`：mode 0–3、线宽/间隔/速度、snapshot/restore）、`AntiBurnInBlackState.kt`、`TaskRuntimeState.kt`、`applyAntiBurnMode(context, mode)`。
- 新增 `core/device/overlay/`：`OverlayFeed.kt`（OverlayPhase/OverlayUiState/OverlayFeed/OverlayPolicy）、`OverlayWindowGeometry.kt`（placeBubble/BubbleAnchor）、`OverlaySettingsRepository.kt`（DataStore `overlay_prefs`）、`OverlayController.kt`、`AgentOverlayService.kt`（双窗口 ComposeView，自备 Lifecycle/SavedState/ViewModelStore 宿主）、`OverlayBubble.kt`（球+气泡+问题卡+授权卡）、`OverlayAgentModels.kt`（AskUserQuestionManager/ToolPermissionManager/PendingUserQuestion/PendingToolPermission/PermissionChoice）、`OverlayMiaoTheme.kt`；素材 `app/src/main/assets/overlay/whale_girl.webp`。
- 新增 `core/device/MiaoServices.kt`（手动单例容器，承接 Hilt @Singleton）、`core/ui/MiaoTokens.kt`（Spacing/Radius/OVERLAY_ENTER_MS/OVERLAY_EXIT_MS）、`core/util/FileLogger.kt`（轻量 logcat 版本）；`core/ui/Theme.kt` 增 `MiaoThemeState`；`MiaoBackgroundServices.kt` 删除旧 `MiaoFloatingBallService` 与 `FeatureServices.setFloatingBall`，`MiaoNotificationCenter.ensureChannels` 增 `anti_burn_in_service`/`agent_overlay` 渠道。
- 新增 `ui/settings/AntiBurnInSection.kt`、`SettingsAntiBurnScreen.kt`、`OverlaySettingsSection.kt`、`OverlaySettingsViewModel.kt`、`OverlayWidgets.kt`（AppSwitch/SingleChoiceDialog/SettingsGroup/SettingsRow/OverlaySettingsDivider/OpenAppResume/openAppDetails 适配）、`SettingsOverlayScreen.kt`。
- 接入与清理：`MiaoViewModel.kt` 上报 OverlayFeed（`onTaskStarted/onThinking/onReply/onPhase/onTokens/onBalance/onTaskFinished/onTaskCancelled`）、`ui.streaming` → `TaskRuntimeState.setRunning` + 任务开始 `applyAntiBurnMode`、主题切同步 `MiaoThemeState`；`MainActivity.kt` 移除 `BurnInProtectionOverlay`；`MiaoApp` 初始化 `MiaoServices`；`MainActivity` 增 `MiaoOverlayNav`/`consumeOverlayIntent`/`onNewIntent`、防烧屏 modeFlow 收集与 `onResume` 补启、`Screen.SettingsAntiBurn`/`Screen.SettingsOverlay` 路由与恢复；`SettingsCenterScreen`/`AllFeaturesScreen`/`BackgroundTasksScreen` 入口；`Navigation.kt` 新路由；`AndroidManifest.xml` 增 `FOREGROUND_SERVICE_DATA_SYNC`、两服务（dataSync）与黑屏 Activity，删旧悬浮球服务；`strings.xml` 增 Aiqyll 文案（"Aiqyll" → "沐云杪AI"）；版本 0.1.19 / versionCode 20；`SettingsAboutScreen`/`SettingsCenterScreen` 版本文案更新。
- 构建：`compileDebugKotlin` 通过、`assembleDebug` 通过；APK 15,103,122 字节 sha256 `445fdb67cffa395a097a283aca0fecd4a9fc328787a516eea6abe694d902cee0`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.19-20261216测试版.apk`（旧 v0.1.18 测试包删除）；业务提交 `48fb822`；推送 GitHub + Release v0.1.19。**未实机**。

### 2026-12-16 14:42 — 手机控制 + 内置浏览器/终端/酒馆/子代理 + 通知/灵动岛/悬浮球/防烧屏/后台运行 + @引用 + 全部功能页 + 设置搜索 + 存储空间分析清理（v0.1.18 / versionCode 19）
- `core/device/` 新增：`PhoneControl.kt`（权限检测/root-shell/app-shell/共享存储安全路径读写/打开应用/全局动作/手机工具执行）、`MiaoAccessibilityService.kt`（无障碍全局动作与开关检测）、`MiaoBackgroundServices.kt`（通知中心、后台运行服务、悬浮球服务、FeatureServices）。
- 新增 `core/dev/WebBrowser.kt`（网页抓取/HTML 转纯文本/URL 归一化/搜索）与 `SubAgents.kt`（4 角色）。
- `Models.kt`：`FeatureSettings` / `TavernCard` / `SubAgentRun` / `Conversation.tavernCardId`；`MiaoStore.kt`：features_json / tavern_cards_json / subagent_runs_json 持久化与编解码；`MiaoViewModel.kt`：features/tavernCards/subAgentRuns/pendingBrowserUrl 状态、updateFeatures、酒馆 CRUD/startTavernChat、exportCurrentConversationLog、pruneProviderModels、clearSubAgentRuns、translateText、executeDevCall（browse/subagent/phone_*/sandbox 分流）、runSubAgentTask、系统提示新增酒馆人设/手机控制/浏览器/子代理说明、finishAssistant/stopGeneration 后台通知。
- 新增页面：`AllFeaturesScreen.kt`、`TerminalScreen.kt`、`BrowserScreen.kt`、`TavernScreen.kt`、`SubAgentScreen.kt`、`BackgroundTasksScreen.kt`、`SettingsPhoneControlScreen.kt`、`SettingsNotificationsScreen.kt`；重写 `SettingsDataScreen.kt`（存储空间分析与清理 + 占比条 + 单项清理确认）；`SettingsCenterScreen.kt`（搜索框 + 新入口 + 版本 0.1.18）；`SettingsProviderEditScreen`/`SettingsProviderDetailScreen` 自动移除无效模型；`ChatScreen.kt` @ 引用文件和对话（选择层/引用 chip/发送拼接/气泡引用标签）、新工具行映射、思考翻译、Composer @ 按钮；`Navigation.kt`/`MainActivity.kt` 新路由（AllFeatures/Terminal/Tavern/SubAgent/BackgroundTasks/Browser/SettingsPhoneControl/SettingsNotifications）、pendingBrowserUrl 自动跳转、DynamicIsland 灵动岛、BurnInProtectionOverlay 防烧屏、onResume/onPause 前台标志与服务同步、抽屉新增全部功能入口、系统提示/权限（POST_NOTIFICATIONS / FOREGROUND_SERVICE(_SPECIAL_USE) / SYSTEM_ALERT_WINDOW / QUERY_ALL_PACKAGES）+ 无障碍服务声明 + 资源 ic_stat_miao / miao_accessibility_config。
- 版本 0.1.18 / versionCode 19；`compileDebugKotlin`、`assembleDebug` 通过；APK 15,335,249 字节 sha256 `4a6045a478bd38f961f46d81b9fb8b90878ca0b9fc4c48c1eb7172fa59235c92`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.18-20261216测试版.apk`（旧 v0.1.17 测试包删除）；推送 `origin/main`（e391da6）并发布 Release `v0.1.18`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.18 （单 APK 资产 `MuyunMiaoAI-v0.1.18-test.apk`）。**未实机**。

### 2026-12-16 14:25 — 内置开发沙盒 Mychangwu + 每日应用使用时间 + 气泡缩小 + dsh-Go 风格消息 + 顶部透明模糊（v0.1.17 / versionCode 18）
- 新增 `core/dev/DevWorkspace.kt`（Mychangwu 根目录解析/权限回退/分类规则/路径安全解析/扫描/删除/大小与时间标签）与 `core/dev/DevSandbox.kt`（`<<<DEV_CALL>>>` 解析与 strip、7 个工具 write_file/read_file/list_files/make_dir/run/preview/delete_file、基础 shell mkdir/ls/cat/echo/pwd/rm、HTML/图片预览标记）。
- 新增 `ui/dev/DevPreview.kt`（`DevFilePreviewDialog`：HTML WebView 沙盒运行、图片、文本/代码、其它信息；`DevFileBadge`）与 `ui/WorkspaceScreen.kt`（环境状态卡、权限引导按钮、分类胶囊、产物列表、点击预览、删除确认）。
- `Models.kt` ChatMessage 增 `toolName/toolDetail/toolOutput/files/skillName`；`MiaoStore.kt` 消息编解码扩展 + `app_usage_json` 存储；`MiaoViewModel.kt` `appUsage` 状态与 `addAppUsage`、启动后台创建 Mychangwu、系统提示加入沙盒工具说明与插件/Skills 分开注入、发送时匹配技能名、工具调用循环（最多 8 次，Dispatchers.IO 执行）、`matchSkill`、`buildTurns` 工具结果前缀。
- 使用统计：`SettingsUsageScreen.kt` 增加「每日使用应用时间」卡（应用时长合计、每天时长/占比条、AI 对话时长）、统计块改 2×2（Tokens/金额/AI 使用时间/应用使用时间）、`rangeDayKeys/dayKeyLabel`；`MainActivity.kt` 前台计时（onResume/onPause + 20 秒 ticker，`flushAppUsage`）；`SettingsCenterScreen` 副标题更新。
- 消息与聊天：`ChatScreen.kt` 气泡 14sp/13dp/12×8 内边距/最大宽 78%；助手消息独立 `SkillUsedRow` + `ReasoningRow`（思考 · 摘要可展开）+ 紧凑气泡；`DevToolMessage`（可展开工具行 + `DeliveredFilesCard` 交付文件卡片点击预览）；`ToolResultBubble` 改为可展开工具行；顶部/底部留白适配悬浮顶栏；`previewPath` 预览弹窗。
- 顶部容器透明模糊：`MainActivity.kt` MiaoRoot 重构为 `Box(statusBarsPadding)`，页面内容层用 `rememberGraphicsLayer` 录制，`TopBarFrostedBackdrop` 在 API 31+ 用 `BlurEffect(46f)` + `clipRect` + `drawLayer` 实时模糊背后内容，叠加竖向渐隐 `glassSoft` 薄纱；胶囊背景改 `surface 62%`；`HomeScreen`/`ChatScreen` 顶部内容留白 64/68dp 使内容可滚到顶栏下方；`HomeScreen` 新增「开发沙盒 · Mychangwu」入口；`DrawerPanel` 快捷胶囊与更多功能新增开发沙盒入口。
- 权限：`AndroidManifest.xml` 增加 MANAGE_EXTERNAL_STORAGE / READ_EXTERNAL_STORAGE(≤32) / WRITE_EXTERNAL_STORAGE(≤29) + requestLegacyExternalStorage；`MiaoApp.onCreate` 后台创建 Mychangwu；首次启动弹窗引导授权。
- 版本 0.1.17 / versionCode 18；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,751,505 字节 sha256 `ccfd62e52211d0778311e0ca5480cb9090cae0220790b79975b4650b46273f62`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.17-20261216测试版.apk`（旧 v0.1.16 测试包删除）；推送 `origin/main`（`cd14bd3`）并发布 Release `v0.1.17`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.17 （单 APK 资产 `MuyunMiaoAI-v0.1.17-test.apk`）。**未实机**。

### 2026-12-16 13:32 — 气泡/头像/附件预览/使用统计/清理入口/修复插件与 Skills 分类（v0.1.16 / versionCode 17）
- `ChatScreen.kt`：用户与 AI 气泡改四角统一 14dp 圆角；删除 AI 头像；新增 `PendingAttachment` 预览（相册/拍照显示图片缩略图无任何文字，文件显示格式徽标（扩展名/MIME）+ 文件名 + 移除键）；输入不再插入文字标记；发送清空附件。
- `Models.kt` / `MiaoStore.kt` / `MiaoViewModel.kt`：新增 `UsageRecord` 与 `usage_records_json`（id/ts/model/inputTokens/outputTokens/cost/currency/durationMs），每次云端轮次记录 `recordUsage`（失败计 0 金额保留时长，最多 2000 条）；初始化 id 防撞。
- `SettingsUsageScreen.kt` 重写：标题改「使用统计」，时间范围 今天/昨天/本月/上月/全部；汇总 Tokens、金额（按币种合并）、使用时间；每日使用时间按天分组列出时长/Token/金额/轮次；无记录时用历史对话兜底估算；保留云端余额卡。`SettingsCenterScreen` 入口改名并更新副标题。
- `SettingsAiScreen.kt` 移除「本地模型」分组与入口（参数 `onOpenLocalModel` 删除）；`MainActivity` 抽屉移除版本声明。
- 插件/Skills 分类：`importSkills`/`SkillImport` 导入归类 `kind="skill"`（合并为一个），手动新建保持 `plugin`；`MiaoStore.decodeSkills` 对旧版误存的导入 Skills 按特征迁移回 `skill`；文案同步。
- 版本 0.1.16 / versionCode 17；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,323,628 字节 sha256 `e9a4a2003af9d66838ef4b2cc154e2c76e45cca13e8c83d5ef2555ca17f4a440`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.16-20261216测试版.apk`（旧 v0.1.15 删除）；推送 `origin/main`（`2ac4572`）并发布 Release `v0.1.16`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.16 （单 APK 资产 `MuyunMiaoAI-v0.1.16-test.apk`，旧 v0.1.15 Release/tag 已清理）。**未实机**。

### 2026-12-16 12:10 — 输入框按 Aiqyll 视频重做：通透悬浮卡片 + 消息穿透 + 无多余容器（v0.1.15 / versionCode 16）
- `ChatScreen.kt`：消息/欢迎页铺满整屏（`fillMaxSize` + 键盘/导航 inset；LazyColumn bottom padding 224dp 保证最后一条可滚到输入框上方），输入层 `align(BottomCenter)` 悬浮于消息层之上；删除底部透明容器中的 Aiqyll 竖向渐变蒙版（避免遮挡/白雾），背后消息直接透过半透明输入框可见。
- `Composer` 重写为视频同款两排卡片：`RoundedCornerShape(20.dp)`、`palette.surface.copy(alpha=0.76f)` 半透明底、1dp `hairline` 描边、无投影；padding 水平16dp / 上14dp / 下10dp；上排 `BasicTextField` 文本区 min 74dp、占位「输入消息，与 AI 对话…」16sp；下排右对齐：灯泡优化 → ＋附件 → `SendButton` 36dp 素圆键（发=success 绿 / 停=danger 红 / 空闲 8% 文字底）；全屏展开键保留 36dp 位于发送键正上方且右缘对齐；高度过渡使用 `animateContentSize` + dsh-Go 动效令牌。
- 移除旧 dsh-Go 折叠 `open` 布局与 `SendKey`/`ContextRing` 残留，移除 `usageSummary`；`ComposerTopRow` 44dp 自定义 Layout 继续保证余额气泡位于输入框上方不被遮盖。
- 版本 0.1.15 / versionCode 16；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `9c62cc36cf68da62d44968f4e6d50adb1c276c42e05477cacb61717163c58cfa`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.15-20261216测试版.apk`（旧 v0.1.14 测试包删除）；推送 `origin/main`（`f9b6db0`）并发布 Release `v0.1.15`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.15 （单 APK 资产 `MuyunMiaoAI-v0.1.15-test.apk`，旧 v0.1.14 Release/tag 已清理）。**未实机**。

### 2026-12-16 11:12 — 修复余额遮盖 + 输入框 Aiqyll 外观/蒙版/按钮布局 + dsh-Go 动效（v0.1.14 / versionCode 15）
- `ChatScreen.kt`：`ComposerTopRow` 改 `Layout` 自定义测量：44dp 容器、子项解除高度限制完整测量 90dp 并底边对齐（`place(0, heightPx - placeable.height)`），余额气泡不再被输入框覆盖、桌宠向上溢出；底部区域包 `Box` 绘制 Aiqyll 竖向渐变蒙版（surface 0→0.98，只到余额位置）；`Composer` 按 Aiqyll 重做外观与按钮（14dp→展开，16dp→14dp 收起；无阴影；surface 98%；1dp border；padding 8/4；文本 padding 16/10 min 44dp max 140dp；左侧优化/＋平铺 36dp 20dp icon；右侧 `SendButton` 36dp 圆键 + 44dp 进度弧，发=success 绿、停=danger 红、空闲 8% 文字底；全屏展开 36dp 对齐发送圆右缘）；移除 `ContextRing`/`SendKey`/`usageSummary`。
- `WhaleBalance.kt`：取消 `requiredHeight`，恢复 `height(90dp)`（外层 Layout 已允许自然高度），`WhaleBalanceBar` 保持 `BottomEnd`。
- 版本 0.1.14 / versionCode 15；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `b98de36a58a9d6f57c661b65c2c385422d7ffd44097b24688057de5fdd7f0e15`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.14-20261216测试版.apk`（旧 v0.1.13 测试包删除）；推送 `origin/main`（`6871e01`）并发布 Release `v0.1.14`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.14 （单 APK 资产 `MuyunMiaoAI-v0.1.14-test.apk`，旧 v0.1.13 Release/tag 已清理）。**未实机**。

### 2026-12-16 10:26 — 输入框背后透明容器改矮到余额气泡位置，桌宠向上溢出（v0.1.13 / versionCode 14）
- `ChatScreen.kt` `ComposerTopRow`：高度 90→42dp（`height(42.dp).padding(bottom=4.dp)`），仅覆盖余额气泡行；容器保持完全透明（无背景/描边），输入框上移。
- `WhaleBalance.kt`：`WhaleBalanceBar` 内容对齐改 `BottomEnd`；`WhaleBalancePet` 根 Box 改 `requiredHeight(WhaleBarHeight)`，在 38dp 容器内保持 90dp 内部坐标系，桌宠向上溢出绘制到消息区上方，余额气泡贴容器底边不再错位。
- 版本 0.1.13 / versionCode 14；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `8cb20450845f73ff764e6ca739693a7caa9be337fe29f5aa08dda194bbe37a41`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.13-20261216测试版.apk`（旧 v0.1.12 测试包删除）；推送 `origin/main`（`2b84b9e`）并发布 Release `v0.1.13`：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.13 （单 APK 资产 `MuyunMiaoAI-v0.1.13-test.apk`，旧 v0.1.12 Release/tag 已清理）。**未实机**。

### 2026-12-16 09:30 — 输入框布局回正 + dsh-Go 开合动效 + 全屏按钮对齐 + 背后容器改矮（v0.1.12 / versionCode 13）
- `ChatScreen.kt`：`ComposerTopRow` 仅保留 `WhaleBalanceBar`，高度 112→90dp（透明容器）；底部 Spacer 14→8dp；`Composer` 重写为 dsh-Go 式单进度开合布局（`BoxWithConstraints` + `TextMeasurer` 换行探测 + `Layout` 3 子项：前导 ＋/提示词、文本框、尾部展开+用量环+发送），打开进度 `MiaoMotion.COLLAPSE_MS` + `MiaoMotion.Collapse`；输入框本体 `.background(palette.surface.copy(alpha=0.92f))` + 阴影 + 细描边（非透明）；＋ 与提示词优化进入输入框内部左侧 36dp 圆形按钮；≥150 字全屏展开按钮改为 36dp、在尾部列右缘对齐发送键（同尺寸同右缘）；移除旧 `TopActionButton`。
- `WhaleBalance.kt`：桌宠常量等比缩小（`WhaleBarHeight` 112→90dp、idle 52×64→44×54、happy 67×70→57×60）。
- 版本 0.1.12 / versionCode 13；`compileDebugKotlin`、`assembleDebug` 通过；APK 14,290,860 字节 sha256 `8218307170140ff5bc390c1353e20bf33a55d4c49dc661c91794713d8ed34b48`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.12-20261216测试版.apk`（旧 v0.1.11 测试包删除）；**未推送、未发布 Release**；未实机。

### 2026-12-16 07:20 — 笔记/知识库分离 + 会话多选/文件夹/绑定目录 + 输入框重构/附件/优化/全屏 + 云端胶囊会话模型 + MCP 双标签 + 插件/skills（v0.1.11 / versionCode 12）
- `Models.kt`/`MiaoStore.kt`：`Note` 两套存储键 `notes_json`/`knowledge_json`；`ChatFolder` + `chat_folders_json`；`Conversation` 新增 `folderId/boundDir/boundDirName/providerId/model/reasoningEffort`；`SkillItem.kind`（plugin/skill）；`AiConfig.reasoningEffort`；`ReasoningEffortOptions`。
- `MiaoViewModel.kt`：笔记与知识库 CRUD 分离；`createChatFolder/moveConversations/bindConversationDir/deleteConversations`；`effectiveProvider` 与按会话覆盖的 `config`；`setConversationModel/setConversationReasoningEffort`；`optimizePrompt/consumeOptimizedPrompt`；`importSkills` 合并为单个插件。
- `CloudProtocols.kt`：OpenAI Chat/Responses、Anthropic、Gemini 接入思考强度参数（归一化/预算/thinkingConfig）。
- `MainActivity.kt` + `ui/ConversationModelSheet.kt`（新）：笔记/知识库路由、`Screen.Knowledge`、编辑器 knowledge 参数；抽屉多选条/文件夹筛选/长按菜单（多选/移动文件夹/绑定目录）；云端胶囊点击打开会话模型底部弹层（配置/模型/思考强度/管理 API），长按仍切云端本地；绑定目录持久授权。
- `ChatScreen.kt` 重构：输入框透明描边；＋ 与提示词优化位于余额同行左侧；＋ 底部弹层「拍照/相册/文件」（TakePicturePreview/GetContent/OpenDocument）；移除语音键、爱心、笔、模型胶囊；发送键闲置态显示淡色上箭；≥150 字发送键上方显示全屏展开按钮 + 全屏输入 Dialog（可优化/发送）。
- `SettingsMcpScreen.kt`：列表卡片仅保留工具计数；编辑页「配置/工具」双切换，工具页搜索框 + 刷新工具 + 逐个开关。
- `SettingsSkillsScreen.kt`：标题/入口改「插件/skills」，插件/Skills 双切换，添加插件改底部弹层（遮罩+把手+四入口），编辑保留 kind；`SkillImport.kt` ZIP/文件夹多技能合并为一个插件。
- 验证：compileDebugKotlin、assembleDebug 通过；APK 14,547,704 字节 sha256 `89c0bb5a97516426511d23462b48a571e3cb52dfcbf8b595e3a39a029b28be97`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.11-20261216测试版.apk`（旧 v0.1.10 测试包删除）；Git 提交 `a4574d8` + `1c44c57`。**未实机**。

### 2026-12-16 00:45 — 余额对齐 + 原图桌宠 + 插件导入/改名 + MCP 作用域/工具开关 + 输入框一体化（v0.1.10 / versionCode 11）
- `WhaleBalance.kt`：改用上传原图透明底精灵（`pet_whale_idle/happy.png`），三态休息/走动/说话，嘴部气泡与小泡泡，删除 Canvas 手绘；`ChatScreen` 余额条右边距 16dp 对齐输入框。
- `core/skill/SkillImport.kt`（新）+ `SettingsSkillsScreen.kt` 重写：插件改名、＋ 菜单（新建/文件/ZIP/文件夹导入）、SAF 解析；`MiaoViewModel.importSkills`。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`McpServer.scope`、`McpToolInfo.enabled`、`toggleMcpTool`、测试保留启停、提示/调用过滤启用工具。
- `SettingsMcpScreen.kt`/`SettingsMcpEditScreen.kt`：全局/项目分组、作用域选择、工具行内开关与计数。
- `ChatScreen.kt` `Composer`：dsh-Go 模型胶囊 + Aiqyll 圆形按钮（记忆/新对话）+ dsh-Go tray 玻璃胶囊菜单。
- 验证：compileDebugKotlin、assembleDebug 通过；APK {size} 字节 sha256 `{sha}`。**未实机**。

### 2026-12-16 00:25 — 顶栏/输入框/矢量桌宠 + 本地模型参数 + 技能与 MCP + 设置精简（v0.1.9 / versionCode 10）
- `MainActivity.kt`：`AppTopBar` 单行化去掉 ＋；新增本地模型/技能/MCP 路由与分支（兼容旧 `settings_generation` 恢复）。
- `ChatScreen.kt`：Composer 收起态 footer 改 0 尺寸占位修复点击无反应，移除父级 clickable/FocusRequester；新增 `ToolResultBubble`。
- `WhaleBalance.kt`：重写为 Canvas 矢量桌宠 `drawBigFishMaid`（Lie/Walk/Talk）+ 自适应宽度余额气泡（`¥` 符号）+ 嘴部气泡/小泡泡；删除 3 张 PNG。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`SkillItem`/`McpServer`/`McpToolInfo`/`LocalModelConfig` + DataStore + 内置技能/CRUD/MCP 测试/本地模型保存/提示注入/MCP 工具调用循环。
- `core/ai/McpService.kt`（新）：Streamable HTTP MCP 客户端。
- 新设置页：`SettingsLocalModelScreen`、`SettingsSkillsScreen`（含 `SettingsSkillEditScreen`）、`SettingsMcpScreen`（含 `SettingsMcpEditScreen`）；删除 `SettingsGenerationScreen`；精简 `SettingsCenterScreen`/`SettingsAppearanceScreen`/`SettingsConversationScreen`。
- 验证：compileDebugKotlin、assembleDebug 通过；APK {size} 字节 sha256 `{sha[:8]}…{sha[-4:]}`。**未实机**。

### 2026-12-15 22:55 — 云端胶囊 + 大肥鱼桌宠 + 输入框开合 + 自定义背景图 + 抽屉长按菜单（v0.1.8 / versionCode 9）
- `MainActivity.kt`：`CloudLocalSwitch` 改单胶囊 `● 云端/● 本地`；`ModeSwitch` 计数 `AI·N`；`DrawerPanel` 去筛选/分组、扁平列表、层叠键展开更多功能、底部只留设置；`ConversationActionSheet` + `RenameConversationDialog` + `DeleteConversationDialog`；根层接入长按菜单状态。
- `WhaleBalance.kt` 重写：余额 134×34dp + 本轮消耗红字同胶囊（46dp，动画高度）；三态素材桌宠（lie/idle/happy PNG）定时走动与点击互动。
- `ChatScreen.kt` `Composer`：dsh-Go 风格单进度开合 `Layout`；`Motion.kt` 加 `COLLAPSE_MS/Collapse`。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`WallpaperConfig` + `wallpaper_*` 持久化 + 导入/移除/参数方法；`Conversation.pinned` + 重命名/置顶/复制全文。
- `core/ui/Wallpaper.kt`（新）+ `Theme.kt`/`Components.kt`：`LocalWallpaper`、`WallpaperBackdrop`（cover/zoom/align 窗口 + 模糊 + 薄纱 guard）；`SettingsAppearanceScreen.kt` 新增背景图设置卡；`MiaoIcons.kt` 新增 Pin/Copy/Image。
- 验证：compileDebugKotlin、assembleDebug 通过；APK 14,090,097 字节 sha256 `e6d17728…1c67`；归档 `e开发产物/测试版/a沐云杪AI-v0.1.8-20261215测试版.apk`（旧 v0.1.7 测试包删除）；Git 提交 `e76c7f4` 推送 main，tag/Release `v0.1.8`（prerelease，资产 `MuyunMiaoAI-v0.1.8-test.apk`），旧 v0.1.7 release 与 v0.1.7/v0.1.4 tag 清理。**未实机**。

### 2026-12-15 22:10 — 云端/本地切换 + 余额鲸娘 + 模型编辑/渠道详情 + dsh-Go 风格外观（v0.1.7 / versionCode 8）
- `MainActivity.kt`：`AiStatusPill` 替换为 `CloudLocalSwitch`（点击进 AI 设置、长按切换云端/本地，`pointerInput detectTapGestures`）；抽屉胶囊顺序 知识库/记忆库/待办；新增渠道详情/模型编辑路由与分支；`MiaoTheme` 传 `themeMode/customThemeColor`；`ApplySystemBars` 深色同步系统栏图标。
- `WhaleBalance.kt`（新）+ `ChatScreen.kt`：输入框右上余额胶囊（108×28dp）+ 本轮消耗红字（点击收起）；Canvas 自绘小鲸娘（鲸鱼兜帽/蓝发/肚兜/尾巴/眨眼/开心表情/水泡爱心），点击余额互动，9–16 秒定时爬上余额来回走动 5.2 秒；本地模式免消耗；输入框 `navigationBars.union(ime)` + 14dp 上移。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：`AiModelConfig` + `modelConfigs` 持久化；`engine_mode/theme_mode/custom_theme_color` 持久化；`setEngineMode` 允许本地（预留提示）；`saveModelConfig`。
- `SettingsProviderDetailScreen.kt`（新，参考 dsh-Go 渠道详情）：Hero 状态、模型数/协议、连接卡（Base URL/API Key/测试连接）、模型列表点击编辑、删除渠道确认。
- `SettingsModelEditScreen.kt`（新，参考图 2/3）：名称、上下文/最大输出（输入+预设胶囊）、输入类型分段、思考开关与五档位多选、保存校验。
- `SettingsAiScreen.kt` 去白条统一玻璃底并跳详情；`SettingsProviderEditScreen.kt` 模型行点击进编辑、右侧「使用/当前」切换当前模型。
- `Theme.kt` + `SettingsAppearanceScreen.kt`：6 套配色（新增暮霞/石墨）、深色派生、`customOf` 自定义主色；dsh-Go 风格外观页（浅/深/跟随系统预览卡、色环色卡、自定义色环槽、色相条+推荐色）；全页硬编码白色表面改 `palette.surface`。
- 验证：compileDebugKotlin 9s、assembleDebug 9s 通过；APK 13,480,187 字节 sha256 `ec1065a1…d018`；归档 v0.1.7；Release v0.1.7（旧 v0.1.6 清理）。**未实机**。

### 2026-12-15 20:10 — 抽屉精简 + 常规页恢复笔记 + 去自定义面板 + 顶栏响应式间距（v0.1.6 / versionCode 7）
- `MainActivity.kt`：`AppTopBar` 改为 `BoxWithConstraints` 响应式（≥380dp 单行 18dp 留白/42dp 按钮/12dp+10dp 弹性间隔；<380dp 两行：导航行 + 右对齐 AI 状态胶囊行）；`ModeSwitch`/`AiStatusPill` 尺寸收紧；抽屉去除云端 API 行，快捷胶囊「记忆 · 开/关」改「记忆库」，胶囊间距 10dp；版本脚注 v0.1.6。
- `HomeScreen.kt`/`EditorScreen.kt`：常规页恢复笔记文案（Hero 新建笔记、统计/快捷/区块/快速记录笔记、编辑器新建/编辑笔记）；列表间距 18dp、横排间距 12dp。
- `MemoryScreen.kt`/`SettingsCenterScreen.kt`/`SettingsConversationScreen.kt`/`ChatScreen.kt`：标题与文案改「记忆库」。
- `SettingsProviderEditScreen.kt`：移除「自定义面板」整卡（面板脚本/运行测试/脚本参数）及展开状态。
- 验证：compileDebugKotlin 8s、assembleDebug 7s 通过；APK 13,349,115 字节 sha256 `717b6213…0515`；归档 v0.1.6；Release v0.1.6（旧 v0.1.5 清理）。**未实机**。

### 2026-12-15 19:50 — 恢复移除功能 + AI 设置多供应商管理（v0.1.5 / versionCode 6）
- 恢复：顶栏 ＋（新建知识/新对话）；Home Hero 卡与 QuickAction（待办清单/问 AI/全部知识库）；Chat 输入条 ＋ 菜单（新对话/模型与 API 设置）与展开态胶囊（记忆/模型/新对话）；抽屉 Layers/更多功能（常规首页/知识库/待办/清空全部会话）/云端 API 行；生成参数页引擎模式。
- `Models.kt`/`MiaoStore.kt`/`MiaoViewModel.kt`：新增 `AiProvider` 多供应商模型与 `ai_providers_json/active_provider_id/ai_temperature/ai_max_tokens/ai_custom_prompt`，旧 `config_json` 迁移为「默认供应商」；`config` 由 activeProvider + 全局参数派生；新增 saveProvider/deleteProvider/selectProviderModel/setActiveProvider/setAiParams。
- `CloudProtocols.kt`/`CloudChatService.kt`：支持完整 URL、OpenAI Responses API（/responses 流式）、prompt_cache_key、多 Key 失败切换重发（401/402/403/429）、自定义请求头、单供应商 HTTP 代理。
- `ui/settings/SettingsAiScreen.kt` 重写为「AI 设置」供应商列表；新增 `SettingsProviderEditScreen.kt`（DeepSeek 预设、基本信息、自定义请求头、上游格式、选项开关、自定义面板、模型列表、拉取模型底部弹层）与 `SettingsGenerationScreen.kt`；`Navigation.kt`/`MainActivity.kt` 新增路由与恢复逻辑。
- 验证：compileDebugKotlin 5s、assembleDebug 8s 通过；APK 13,349,115 字节 sha256 `3cacd33c…906f`；归档 v0.1.5；Release v0.1.5（旧 v0.1.4 清理）。**未实机**。

### 2026-12-15 19:30 — 抽屉修复 + 知识库/用户记忆 + 顶栏模型/余额 + 费用红字 + 设置中心拆分（v0.1.4 / versionCode 5）
- `MainActivity.kt`：抽屉遮罩改独立 `fillMaxSize()` 层修复点击无法收回；顶栏移除 ＋，`CloudStatusPill` 改 `AiStatusPill`（配置后模型 3s → 余额，点击进 `SettingsAi`）；抽屉去 Layers/更多功能/云端 API 行，快捷胶囊改知识库/待办/记忆（打开 `MemoryScreen`）；新增 7 条路由与恢复逻辑。
- `MiaoViewModel.kt` / `Models.kt` / `MiaoStore.kt`：AI 参数（temperature/maxTokens/customPrompt）与 `UserMemory` 持久化；首次生成与重新生成记忆；`refreshBalance`；`sendMessage` 汇总 `ChatChunk.Usage` 计算 `lastTurnCost` 并刷新余额；新会话/切换/清空/保存配置清理红字提示；`quickAddNote`；系统提示合并自定义指令 + 用户记忆 + 知识库摘要。
- `CloudProtocols.kt` / `CloudChatService.kt` / `CostEstimator.kt`：三协议携带参数并解析 usage（OpenAI include_usage / Anthropic message_start+message_delta / Gemini usageMetadata）；新增余额查询（DeepSeek/Moonshot/SiliconFlow/OpenRouter）与计价估算。
- `HomeScreen.kt` 重写为常规页直接操作（内联待办/知识库快速记录、点按勾选、点开编辑）；`ChatScreen.kt` 输入条去 ＋ 菜单与重复胶囊、加红字本轮消耗；`MemoryScreen.kt` 新增；`ui/settings/` 8 个文件拆分设置中心与 6 子页，删除旧 `SettingsScreen.kt`。
- 验证：compileDebugKotlin 6s、assembleDebug 8s 通过；APK 13,201,659 字节 sha256 `312a534f…e9a9`；归档 v0.1.4；Release v0.1.4（旧 v0.1.3 清理）。**未实机**。

### 2026-12-15 19:00 — 侧边抽屉按参考图重做（v0.1.3 / versionCode 4）
- `MainActivity.kt` 重写 `DrawerPanel`：头部渐变圆标 +「来过 N 天」+ Layers 圆键（切换更多功能）+ 主色「新对话」胶囊；搜索胶囊（`MiaoInput`）+ 清除键；快捷 `SoftChip`（笔记/待办/记忆开/关）。
- 会话历史：全部对话标题 + 筛选（全部/今天/近7天/更早）+ 时间分组（`sessionGroupKey`/`buildSessionGroups`/`sessionGroupLabel`：今天/昨天/7天内/30天内/更早按月，参考 Aiqyll ChatDrawer GPL-3.0 口径）；`ConversationItem` 标题 + 云端 + 删除 + 搜索命中 `findSnippet`/`highlightKeyword` 高亮。
- 底部固定 `GlassCard`：更多功能（`MenuRow` 展开：常规首页/笔记/待办/清空全部会话）、云端 API 状态行、设置行；`MiaoIcons` 新增自绘 `Layers`/`Grid`。
- `MiaoStore` 新增 `first_use_at`/`saveFirstUse`；`MiaoViewModel` 计算 `daysUsed`。
- 验证：compileDebugKotlin 16s、assembleDebug 8s 通过；APK 13,136,123 字节 sha256 `c37f19c2…2844`；归档 v0.1.3；Release v0.1.3（旧 v0.1.2 清理）。**未实机**。

### 2026-12-15 18:35 — 入口记忆 + 会话历史抽屉 + 设置对齐 Aiqyll（v0.1.2 / versionCode 3）
- 新增 `Conversation` 模型与 DataStore 键 `conversations_json/current_conversation_id/last_mode/last_screen/show_reasoning`；旧 `chat_json` 自动迁移为单会话。
- `MiaoUiState` 改持 `conversations + currentConversationId`（`messages` 为派生属性）；新增会话新建/切换/删除/清空全部、思考过程开关、`rememberMode/rememberScreen`。
- `MainActivity`：`buildInitialStack` 按 `lastScreen/lastMode` 恢复上次页面（首次默认 AI）；`LaunchedEffect(current)` 写记忆；抽屉新增会话历史（`ConversationRow`）与设置分组；`MiaoSwitch` 迁到 `Components.kt` 共用。
- 常规首页移除时段问候；AI 欢迎页保留；`MessageBubble` 受 `showReasoning` 控制；设置页加对话与记忆、用量统计、清空当前/全部会话。
- 验证：compileDebugKotlin 51s、assembleDebug 11s 通过；APK 13,119,739 字节 sha256 `2fda89f6…b6ef`；归档 v0.1.2；Release v0.1.2（旧 v0.1.1 清理）。**未实机**。

### 2026-12-15 17:35 — 顶部双按钮导航 + 侧边抽屉（v0.1.1 / versionCode 2）
- 移除底部 Tab（`BottomBar`）；`MainActivity.kt` 新增 `AppTopBar`（44dp 菜单键、[常规|AI] 分段胶囊选中主色渐变、＋、云端状态胶囊）与 `DrawerPanel`（右侧 28dp 圆角白玻璃、遮罩点击关闭、`MiaoSwitch`、主题圆点）。
- 页面栈默认 `[Screen.Chat]`；常规↔AI 淡入上移缩放 240/280ms，子页右滑入 320ms；抽屉滑入 320ms 强调缓动。
- `ChatScreen.kt` 删除页内标题栏，`WelcomePane` 改居中共 36sp 渐变问候 + 日期 + 3 张 72% 宽白卡建议；`HomeScreen.kt` 顶部同样式问候。
- `ScreenTitle` 加 `onBack`；笔记/设置页补返回键。
- 验证：compile 56s、assembleDebug 13s 通过；APK 13,086,971 字节 sha256 `bc2da47c…4f975`；归档 v0.1.1，旧本地 v0.1.0 测试包删除；Release v0.1.1（旧 v0.1.0 release/tag 清理）。**未实机**。

### 2026-12-15 17:15 — 推送全新仓库并替换旧内容
- 按用户指令 `git remote add origin https://github.com/Lqin469/MuyunMiaoAI.git`，force push 全新 `main`（根提交 `1e68ae4`）覆盖旧仓库内容，旧提交历史不再可达。
- 删除旧仓库全部 Releases（v0.1.0/v0.2.0/v0.2.2/v0.4.0/v0.9.13/v0.9.40）与旧 tags（v0.1.0…v0.9.40 共 12 个）。
- 新建 Release `v0.1.0`（prerelease，target main），上传 APK 资产 `MuyunMiaoAI-v0.1.0-test.apk`。
- 地址：https://github.com/Lqin469/MuyunMiaoAI/releases/tag/v0.1.0

### 2026-12-15 16:40
- 按用户四项拍板在 `F:\AIzyqu\沐云杪AI` 全新创建 Kotlin + Compose 单模块工程，不引用原沐云杪AI 任何代码；仅沿用其界面设计语言与功能定位。
- 动效/转场参考 dsh-Go 公开数值曲线（未复制 AGPL 代码）；多供应商协议参考 Aiqyll（GPL-3.0，文件头标注）。
- 实现页面：首页、笔记列表/编辑、待办、对话、设置；DataStore JSON 持久化；三协议云端流式 SSE + 模型拉取；思考过程折叠/停止生成/记忆开关；四套主题。
- 验证：compileDebugKotlin 25s、assembleDebug 48s 通过；APK 归档 `e开发产物/测试版/a沐云杪AI-v0.1.0-20261215测试版.apk`（sha256 `cf7e873b…0e53d`，13,054,203 字节）。**未实机**。
- 业务提交 `0d8326b`（v0.1.1 导航改版），交接文档随其后提交并推送 origin/main。

## 4. 验证状态

| 项 | 状态 | 最后验证 |
|---|---|---|
| 安装 | 未做 | — |
| 构建 | ✅ 通过（v0.1.37 compileDebugKotlin / assembleDebug 通过） | 2026-12-18 21:59 |
| 测试 | 未授权 N/A | — |
| 本地运行 | 未做（无设备授权） | — |

## 5. 待用户拍板

- 鲸娘 Canvas 三态（趴/走/互动）是否需更多动作或宠物包导入？外观壁纸/图标/启动页是否补齐？图4 账号登录是否要做？
- 常规页笔记与知识库仍共用同一数据；多供应商切换在编辑页点选
- 下一批优先做附件多模态、语音、本地 MNN 还是 RAG？

## 6. 已知坑

- `.gradle.kts` 注释必须 `//`，不能 `#`。
- 离线环境 icons-extended / okhttp 4.12 无法解析：用 material-icons-core + `MiaoIcons.kt`，OkHttp 5.1.0。
- `expandVertically` 无 `easing` 参数，要用 `animationSpec = tween(...)`。
- 环境变量过大时 bash `xargs` 会报错，统计行数用 python。

（v0.1.2 业务提交 `c1b58d1`，交接文档随后提交并推送。）

（v0.1.3 业务提交 `dd95cdb`；v0.1.4 业务提交 `9cfedf0`，交接文档随后提交并推送。）
