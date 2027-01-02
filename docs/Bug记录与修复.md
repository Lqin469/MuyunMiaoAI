# 沐云杪AI Bug 记录与修复台账

> **定位**：全项目唯一 Bug 台账。发现 Bug 先登记到这里，修复后必须回写「状态」与「修复记录」，不得只改代码不留痕。
> **使用规则（每次开发前必读）**：
> 1. 每次开发会话开始前，**先读本文件与 `docs/待开发功能清单.md`**，按优先级领取 **1–3 个 Bug 修复或功能开发**（复杂任务只做 1 个，不贪多）；
> 2. 动手前**全网搜索最新、最稳定的技术方案**（官方文档优先），把选型结论写进修复方案的「技术参考」；
> 3. 修复完成后必须：跑单测/编译验证 → 回写本文档状态与修复记录 → 更新 `.handoff/STATE.*` → commit/push/Release；
> 4. 新发现 Bug 随时追加编号，不重排已有编号。
> 溯源：B1–B9 由 2027-01-02 00:36 全面分析发现，B10–B12 由 2027-01-02 01:03 第二轮检测发现；B47–B53 由 2027-01-02 用户反馈与 Agent 故障分析发现（v0.6.0 已修复）。

---

## 状态统计（每次修复后更新）

| 状态 | 数量 | 编号 |
|---|---|---|
| 待修复 | 3 | B9,B11,B31 |
| 部分修复 | 1 | B10（v0.4.9 已接线 sensitiveHit/newBinarySha256；动态 trust 污点待实现） |
| 已修复 | 49 | B1–B8,B12–B29,B30,B32–B44,B45,B46,B47–B53 |
| 不修复/待裁决 | 0 | — |

---

## 一、高危 / 中危（建议最先修）

### B1 · StreamRecovery 状态码子串误匹配【中 · 网络容错】
- **位置**：`app/src/main/java/com/muyun/miao/core/ai/StreamRecovery.kt:14-29`
- **现象**：`fatalKeys` 用**子串**匹配状态码（`"400"/"401"/"402"/"403"/"404"`），错误消息中任意包含这些数字（如 `code 14040`、`40400`）会被误判为「不可重试」直接终止，不走重试/续传路径。
- **根因**：用 `contains` 匹配数字型错误码，未按 token/词边界匹配。
- **修复方案**：状态码改用正则词边界匹配（如 `\b401\b`、`HTTP 401`），中文关键词保持子串匹配；补单测覆盖 `14040`/`40400` 等误报样例。
- **技术参考**：错误分类参考 OkHttp EventSource onFailure 指数退避实践（掘金《Android 接大模型 SSE 流式输出踩坑实录》）。
- **验证**：`StreamRecoveryTest` 新增 ≥3 条负例；全量单测绿。
- **状态**：已修复（v0.4.8，词边界正则 `fatalCodeRegex`；`CostAndRecoveryTest.statusCodesMatchAtWordBoundaryOnly`） ｜ **修复记录**：见修复记录区

### B2 · charBudgetTrim 极端预算绕过【中 · 上下文压缩】
- **位置**：`app/src/main/java/com/muyun/miao/core/ai/ContextWindowPolicy.kt:277-278`
- **现象**：`charBudgetTrim` 在 `budget<=0` 时直接返回 `messages.takeLast(2)`，完全绕过字符预算——超长单条 + 小窗口时压缩后仍可能超窗，与函数「兜底裁剪」目的相悖。
- **根因**：budget 耗尽的兜底分支未做任何裁剪。
- **修复方案**：`budget<=0` 时改为保留最近 1 条用户消息并按最小预算（如 512 字符）`clipMessage`，其余丢弃。
- **验证**：`ContextWindowPolicyTest` 新增「budget=-1/0 且消息 10 万字符」用例断言输出长度 ≤ 预算下限。
- **状态**：已修复（v0.4.8，budget<=0 保留最近 1 条裁剪至 512 字符；`ContextWindowPolicyTest.exhaustedBudgetStillClipsInsteadOfBypassingBudget`） ｜ **修复记录**：见修复记录区

### B5 · retryFailedTurn 不校验消息角色与目标【中 · 交互】
- **位置**：`app/src/main/java/com/muyun/miao/MiaoViewModel.kt:7152-7164`
- **现象**：不校验 `msg.role=="assistant"`/`msg.error`，传入任意消息 id 都触发重试；且重试提示固定指向「用户最后一条请求」，失败轮之后若有新消息，重试语义指向错误目标。
- **修复方案**：① 校验 `msg.role=="assistant"` 且（`msg.error` 或中断标记），否则 toast 忽略；② 重试提示中携带失败轮的用户原话摘要或 `turnGen`，锁定目标轮次。
- **验证**：UI 手测（对用户消息长按无重试入口即可回归）；逻辑层补纯函数校验测试。
- **状态**：已修复（v0.4.8，仅允许 assistant+error 消息重试，其余 toast 忽略） ｜ **修复记录**：见修复记录区

### B10 · 执行闸门接线不完整（A6 缺口）【中 · 安全】
- **位置**：`app/src/main/java/com/muyun/miao/MiaoViewModel.kt:6490-6497`（调用处）；`core/device/link/ContentTrust.kt`（定义已完整）
- **现象**：`ExecutionGate.evaluate` 调用时 `trust` **硬编码 `AI_GENERATED`**，`sensitiveHit`/`newBinarySha256` 未传，且全工程无任何计算 `newBinarySha256` 的代码。`UNTRUSTED_EXEC_ASK`/`NEW_BINARY_ASK`/`SENSITIVE_ACTION_ASK` 三个设计闸门**实际永不触发**（对应 06 清单 #26 验收 DL-06~DL-11 缺口）。
- **修复方案**：
  1. 从工具结果/附件来源打 trust 标（网页/外部文件→`UNTRUSTED_WEB/FILE`），随 `ExecutionRequest` 传入；
  2. 对 `sh/bash` 目标脚本做 SHA-256 记录（工作区 scripts 目录扫描 + 首见即传 `newBinarySha256`）；
  3. 接入 `SensitiveActionDetector.detect`（读屏/OCR 文本）传 `sensitiveHit`；
  4. 闸门判定发生在代码层（`runCatching` 内），不依赖提示词。
- **技术参考**：内容信任（taint）与不可信数据标记参考 MCP/OWASP LLM Top10「不可信内容作数据处理」原则（专家知识库 `安全与权限边界.md`）。
- **验证**：单测：模拟网页内容触发的 `env_call` → ASK；含 `sensitiveHit` 的 `device_ui` → hardGate ASK；06 #26 验收用例。
- **状态**：待修复 ｜ **修复记录**：—

### B11 · 命令白名单含 rm/bash/sh/java【中 · 安全，需裁决】
- **位置**：`app/src/main/java/com/muyun/miao/core/module/CommandPolicyEngine.kt:108-114`
- **现象**：`DEFAULT_SAFE_COMMANDS` 含 `rm/bash/sh/java/cp/mv`：非递归 `rm 任意文件`、`bash 任意脚本.sh`、`java -jar 任意.jar` 白名单**静默 ALLOW 免确认**；`$VAR` 展开不算 `hasSubstitution`（`rm $TARGET` 放行）；相对通配 `rm *.kt` 不算灾难删除。与 11 文档「删除一律 ASK」「新二进制需确认」冲突。
- **修复方案**：① `rm/sh/bash/java` 移出白名单 → ASK（可记忆「程序名+子命令」）；② `$VAR` 引用计入 `hasSubstitution`；③ 灾难性删除检查扩展相对通配（`rm *.kt` 全删命中时 ASK）。**若 dev 沙箱工作流确需保留，必须在文档登记裁决后再改回**。
- **验证**：`CommandPolicyEngineTest` 补 `rm a.txt`/`bash x.sh`/`rm $T` 三条 ASK 断言；既有白名单用例相应调整。
- **状态**：待修复（先裁决） ｜ **修复记录**：—

## 二、低危

### B3 · clipMessage 保底字符可超预算【低 · 上下文压缩】
- **位置**：`ContextWindowPolicy.kt:307-313`。`capOf` 三字段各保底 24 字符 + `clipText` 标记开销，裁剪后实际长度可略超 maxChars。
- **修复方案**：capOf 保底改为按剩余预算分配，或裁剪后再校验总和超限时二次压缩。
- **状态**：已修复（v0.5.0，clipMessage 严格按总预算分配，去掉每字段 24 字符保底；`ContextWindowPolicyTest.clipMessage_respects_total_budget_strictly`） ｜ **修复记录**：见修复记录区

### B4 · SummaryCache 依赖消息 id 单调【低 · 上下文摘要】
- **位置**：`ContextWindowPolicy.kt:169`（`it.id > cache.boundaryId`）。若会话恢复后 id 不严格单调，增量摘要漏摘/重摘。
- **修复方案**：核实 `nextId()` 恢复场景取值；改用「锚点索引位置」+ 全量重摘兜底（已有）+ 单测覆盖乱序 id。
- **状态**：已修复（v0.5.6，按锚点位置取增量 + 锚点丢失回退全量重摘；`ContextWindowPolicyTest.summaryCache_incremental_uses_position_anchor_for_non_monotonic_ids`） ｜ **修复记录**：见修复记录区

### B6 · DevicePathGate.realPathOrDeny 仅按 READ 复评【低 · 安全】
- **位置**：`core/device/link/DevicePathGate.kt:155-159`。写/删操作真实路径检查不校验授权单只读标记，安全性取决于调用方是否组合两个决策。
- **修复方案**：`realPathOrDeny` 增加 `action` 参数按原动作复评；核查全部调用方传入真实动作。
- **状态**：已修复（v0.5.6，`realPathOrDeny(file, ctx, action = READ)` 按动作复评，DELETE 分支补齐只读授权单/只读共享存储拒绝；`DeviceLinkAndExecTest.real_path_or_deny_rechecks_with_actual_action`） ｜ **修复记录**：见修复记录区

### B7 · 主循环每步全量扫描会话消息【低 · 性能】
- **位置**：`MiaoViewModel.kt:4745`。`while(true)` 每步工具调用执行 `conversations.firstOrNull{}?.messages` 全量扫描，大会话 O(n)。
- **修复方案**：轮次开始缓存消息列表引用，工具步内用增量更新（工具消息已由 `updateMessage` 维护）；或改从独立消息源读取。
- **技术参考**：流式列表增量更新参考 CSDN《Android 流式 AI 对话列表 SSE/Chunked 处理》（DiffUtil + 增量节点，只重算末段）。
- **状态**：已修复（v0.5.6，新增 `TurnRequestWindow`：轮次开始快照历史前缀，每步只过滤本轮尾部增量 + `messageInTurn` 从尾部倒序取消息；`TurnRequestWindowTest` 3 条） ｜ **修复记录**：见修复记录区

### B8 · 流式内容收缩时 pendingReply 不回退【低 · 悬浮窗】
- **位置**：`MiaoViewModel.kt:4807`（flushStreamUi）。内容收缩时 `pendingReply` 不回退，悬浮窗可能收到随后被丢弃的文本（旧实现同样存在）。
- **修复方案**：收缩时向 overlayFeed 发 `onReplyReset`，或 flushStreamUi 改发全量替换模式。
- **状态**：已修复（v0.5.0，OverlayFeed 新增 `onReplySnapshot`，流式内容收缩时用快照覆盖悬浮窗回复） ｜ **修复记录**：见修复记录区

### B12 · maskSecrets 误掩码任意 6 位数字【低 · 可读性】
- **位置**：`core/device/link/ContentTrust.kt:104-106`。`\b\d{6}\b` 把价格/版本号等正常 6 位数字掩码。
- **修复方案**：仅在上下文含「验证码/OTP/code」关键词或 isPasswordField 时掩码 6 位数字；普通文本不掩。
- **状态**：已修复（v0.5.6，仅 OTP/验证码语境掩码 6 位数字；`DeviceLinkAndExecTest.mask_secrets_only_masks_six_digits_in_otp_context`） ｜ **修复记录**：见修复记录区

## 三、文档与代码卫生

### B9 · STATE.json release 块滞后【文档 · 已部分修复】
- **位置**：`.handoff/STATE.json` release 块仍指向 v0.4.5（tag/url/asset/sha256），代码与 Release 实际已是 v0.4.6；另 `ArchitectureDependencyTest.kt:13,35` 有 2 条可空类型编译警告。
- **修复方案**：release 块更新为 v0.4.6 实际值；测试文件补安全调用消除警告。
- **状态**：待修复 ｜ **修复记录**：—

## 四、v0.4.7 用户反馈问题（2027-01-02 已修复）

### B13 · 闪退后重启本地数据全部消失【高 · 持久化，已修复 v0.4.7】
- **根因**：① DataStore 无 corruptionHandler，偏好文件异常后永久读取失败；② 各字段 `getOrDefault(emptyList())` 把解析失败静默当空数据，随后被新写入覆盖；③ 加载完成前/失败后仍可触发会话写入，空状态覆盖磁盘。
- **修复**：`MiaoStore` 增加 `ReplaceFileCorruptionHandler`（先备份到 `filesDir/backup` 再重建）；`load()` 重试 3 次、失败抛出；`decodeConversations/decodeMessages/decodeProviders` 单条容错 + 解析失败原文备份；`MiaoViewModel.storeLoadFailed` 只读保护 + `loaded` 门控禁写。
- **验证**：`compileDebugKotlin`/`assembleDebug` 通过；单测 251/251；待真机复现验证。

### B14 · 闪退（疑似 OOM / 会话 JSON 无限膨胀）【高 · 稳定性，已加固 v0.4.7】
- **根因**：工具长输出无上限落盘，`conversations_json` 可达数十 MB；每次 `persist` 全量重新序列化，写入/加载阶段 OOM 风险高；全局崩溃日志已存在（`FileLogger` → `miao.log`），但根因需真机日志确认。
- **修复**：`encodeMessages` 单字段封顶 12 万字符（`capPersistText`，带截断标记）；加载容错避免 OOM 后静默清空。**遗留**：真机出现闪退请从「运行日志」页复制 `miao.log` 中 `CRASH` 记录进一步定位。

### B15 · 重配 API 后不能立即调用，需退出重进【中 · 配置生效，已修复 v0.4.7】
- **根因**：会话级模型覆盖（`conversation.model`）优先于供应商当前模型，重配后仍用旧模型导致请求持续失败；生效供应商选择逻辑分散在保存路径。
- **修复**：新增 `ProviderConfigSync`（`resolveActiveAfterSave` / `pruneStaleOverrides`），`saveProvider`/`selectProviderModel` 统一调用并同步持久化被清理会话；`allIds` 纳入供应商/技能 ID。
- **验证**：`ProviderConfigSyncTest` 3 条通过。

### B16 · 工具调用记录重启后丢失、未像思考链一样收纳【中 · 执行展示，已修复 v0.4.7】
- **根因**：`ExecutionUiState` 仅内存，重启后为空 → `ExecListBuilder` 退化平铺渲染（不折叠/不分组）；工具行仅在 2.5s 节流落盘窗口内保存，闪退丢失。
- **修复**：新增 `ExecStateHydrator` 在加载会话后还原轮次/工具状态（OK/ERROR/RUNNING）/≥2 工具分组；`appendMessage/updateMessage` 对工具消息状态跃迁立即落盘（`persistConversationsNow`），MCP 工具行补 `pending/error`。
- **验证**：`ExecStateHydratorTest` 3 条通过（含折叠头/分组头/展开工具行断言）。

## 五、v0.4.8 用户反馈问题（2027-01-02 已修复）

### B17 · 思考时间不变化（一直显示 0.x 秒）【中 · 执行展示，已修复 v0.4.8】
- **根因**：`ExecListBuilder.mergeReasoning` 把同轮多段思考合并为一条条目，但条目消息只保留首条消息 id，UI 只查该 id 的计时（首段 0.3 秒），后续几十段/跨工具思考都未计入。
- **修复**：`ExecItem.Message` 增 `reasoningElapsedMs`；合并时累加各段计时；`ChatScreen` 优先取聚合值。`ExecListBuilderTest.merged_reasoning_sums_elapsed_ms_across_segments`。

### B18 · 要 APK 却交付 Java/说明文件【中 · 交付，已修复 v0.4.8】
- **根因**：收尾 APK 补扫要求 `turnApkBuilt` 已置位，而旧 `isApkProductOutput` 只认大写 `BUILD SUCCESSFUL`/英文标志，中文构建输出或脚本打包漏识别 → APK 未进入 `turnFiles` → 交付卡片回落为展示 Java/MD。
- **修复**：APK 补扫提前到交付判定前且不再依赖旧标记（命中即加入 `turnFiles` 并置位 `turnApkBuilt`）；`isApkProductOutput` 兼容忽略大小写与中文「构建成功/打包成功/apk 已生成」。
- **验证**：`TaskDeliveryPolicyTest.isApkProductOutput_detectsChineseBuildSuccess`；既有 continuation 仅展示 APK 用例保持通过。

---

### B19 · 插话轮次重复计费导致消耗/余额显示异常【中 · 计费，已修复 v0.4.9】
- **根因**：插话打断的轮次把 token 带入下一条消息合并结算，但本轮仍 `recordUsage`（写 usageRecords + 累加会话 totalCost）→ 同一批 token 记两次；另外胶囊闪现「本次会话消耗」实际显示单轮 `TurnCost.cost`，与口径不符。
- **修复**：`steerCut` 轮次不再单独 `recordUsage`（仅下一轮合并记录一次）；胶囊闪现取 `currentConversation.totalCost`；单轮文案改「本轮 -¥」。

## 六、v0.5.0 用户反馈与工具调用失败（2027-01-02 已修复）

### B20 · 工具调用失败：宿主路径 /storage/emulated/0/Mychangwu/... 在容器内不存在【高 · 工具执行，已修复 v0.5.0】
- **现象**：截图所示 `ls -la /storage/emulated/0/Mychangwu/projects/... && wc -l ...` 报 `No such file or directory`，整条命令失败。
- **根因**：系统提示与工具返回值给模型的是手机宿主路径，而 PRoot 容器默认不挂载 /sdcard，`/storage/emulated/0` 不存在；容器内工作区真实路径是 `/root/workspace`，模型照抄宿主路径执行必然失败。
- **修复**：新增 `core/dev/SandboxPathMap.kt`，在 `LinuxEnv.run` 执行前把命令里的 `/storage/emulated/0/Mychangwu`、`/sdcard/Mychangwu`、`/mnt/sdcard/Mychangwu`（含回退工作区根）按边界改写为 `/root/workspace`；不误伤相似名称（Mychangwu2）与已有容器路径。`SandboxPathMapTest` 4 条覆盖。
- **状态**：已修复（v0.5.0）

### B21 · 工具调用失败错误布局杂乱【中 · UI，已修复 v0.5.0】
- **现象**：失败工具展开后「报错日志（完整）」「调用参数 JSON」「AI 思考链」三块大卡片全部铺开，报错内容与参数/输出重复，密密麻麻难以定位。
- **修复**：展开态顶部改「报错原因 · 可定位修复」（`extractErrorOnly` 精简 + 1800 字上限）并标注完整输出字符数；失败时「调用参数」「AI 思考链」默认折叠为一行 `CollapsibleToolDetail`，点击才展开。
- **状态**：已修复（v0.5.0）

### B22 · 展开思考过程卡顿（动画不流畅）【中 · 动效，已修复 v0.5.0】
- **现象**：点击展开思考链动画卡顿；流式输出期间列表反复重排。
- **根因**：`ReasoningStrip` 展开用 `AnimatedVisibility + expandVertically` 逐帧改高度并要对大量 Markdown 重排；`AssistantCard` 根容器还有 `animateContentSize`，流式 70ms 刷新/高度变化都会重启高度动画、反复重排整条消息。
- **修复**：用户要求「减少动画、直接展开」——去掉展开/收起高度动画与轻量预览过渡，直接渲染完整思考内容；去掉 `AssistantCard` 根容器 `animateContentSize`；箭头改为直接翻转（无旋转动画）。
- **状态**：已修复（v0.5.0，待真机确认流畅度）

### B23 · 中间正文段误显示时间与语音播报【中 · 展示，已修复 v0.5.0】
- **现象**：截图 2 中「现在开始应用 v1.9 的改动。」等轮中间正文段带 ▶ 语音播报按钮与 07:39 时间，用户要求只有会话最终输出才显示。
- **根因**：v0.4.9 把中间重要正文段提升为 `MessagePart.FULL`，与最终结果同样触发时间/语音渲染。
- **修复**：新增 `MessagePart.INTERMEDIATE`，提升的中间正文段用该标记；`ChatScreen.showTimeMeta` 排除 INTERMEDIATE；`AssistantCard` 对中间段不显示交付文件/报错操作/输入中占位；`ExecItem.Message.key` 用 `#i` 区分。仅最终结果（FULL/CONTENT_ONLY）显示语音播报与时间。`ExecListBuilderTest` 断言已更新。
- **状态**：已修复（v0.5.0）

---

## 七、v0.5.1 工具失败即刻可见、容器项目路径预检、思考/状态布局（2027-01-02 已修复）

### B24 · 工具调用失败后点击展开看不到内容，要等一会才显示【中 · UI/执行展示，已修复 v0.5.1】
- **位置**：`ui/ChatScreen.kt` DevToolMessage 展开区（原 `AnimatedVisibility + expandVertically`）。
- **根因**：失败工具展开走 `AnimatedVisibility(enter = fadeIn + expandVertically(tween(SETTLE_MS)))`；执行中每 0.5~1s 的进度刷新（`updateMessage`）+ 流式重组会反复推动大段日志（最多 1800 字）逐帧测量/布局，展开动画被严重拖慢，表现为点击后空白、过一会内容才出来。
- **修复**：工具详情展开改为 `if (open) { Column { ... } }` **直接渲染无动画**；同时收紧紧凑布局（行距/内边距/图标字号、折叠态报错摘要 6 行→3 行 220 字、失败时参数/思考链默认折叠）。
- **验证**：`compileDebugKotlin`/`assembleDebug` 通过；待真机点击确认即时显示。

### B25 · 工具调用失败：`/root/workspace/projects` 不存在，ls/wc/cd 直接报 No such file or directory【高 · 工具执行，已修复 v0.5.1】
- **位置**：`core/dev/LinuxEnv.kt`（容器执行入口）、新增 `core/dev/WorkspacePreflight.kt`、`core/dev/DevWorkspace.kt`、`core/dev/DevSandbox.kt`。
- **根因**：① 容器 `/root/workspace` 绑定的是当前解析到的工作区根（权限变化后可能是应用专属回退根），而项目 `projects/<slug>` 实际在公共 Mychangwu 下 → 容器内 `projects/` 不存在；② v0.5.0 的宿主路径改写只做字符串替换，不校验目录是否存在、也不会自动挂载候选根里的真实项目目录；③ 文件工具绑定项目目录（scoped）时跳过了 `/data/app` 私有 APK 的 Shizuku/Root 暂存兜底；④ 文件工具项目目录缺失时不会回退探测另一工作区根。
- **修复**：
  1. 新增 `WorkspacePreflight.prepare`：命令进容器前提取 `/root/workspace/projects[/<slug>]` 引用 → 探测当前工作区根与候选根（公共 Mychangwu、应用专属 Mychangwu）；缺失则 `mkdir` 挂载点并加 `-b <真实目录>:/root/workspace/projects[/<slug>]` 自动绑定；都没有则返回 5 行内结构化错误（`[PATH_NOT_FOUND]` + 已探测路径 + 可用项目 + 处理建议），不再对空路径执行 shell；
  2. `LinuxEnv.buildProotArgv` 增加 `extraBinds`；`run()` 接入预检，命令改写兼容 `/` 与 `\`（`SandboxPathMap` 支持反斜杠宿主路径）；
  3. `DevWorkspace.resolveSandboxProjectDir`：文件工具按项目目录解析时，当前根无则回退探测候选根；
  4. `DevSandbox` 私有目录 APK 暂存保留且覆盖 scoped 模式（`stagePrivateAppFile` 始终先尝试 Shizuku/Root 复制）。
- **验证**：`WorkspacePreflightTest` 8 条（自动映射/单项目映射/结构化缺失/占位创建/路径改写/反斜杠/引用提取）；全量单测 281/281。

### B26 · 思考链与执行状态布局拥挤、看不出还在干活【中 · 布局/动效，已修复 v0.5.1】
- **现象**：截图里大量「已调用工具」逐行铺开、失败红卡堆叠、底部状态条长期只显示「思考中 已思考 02:10」，看起来像卡住。
- **修复**：① 收紧布局：轮次头/工具组头 min 高度 30→26dp、竖向 padding 5→3dp、字号 12→11.5sp；工具行图标 18→16dp、padding 4→2dp；思考行 18→16dp、摘要 42→30 字；大工具组默认预览 12→6 条（页脚可「显示全部/收起」）；② 移除工具详情与正文区的 `AnimatedVisibility` 高度动画；③ 底部状态条 `StreamingStatusPill` 接入 `ExecutionUiState`：阶段细分「思考中 / 工具调用中（带正在执行的工具动作）/ 等待结果 / 压缩上下文 / 网络重连 / 生成中」、时长文案改「已用时 mm:ss」、摘要合并「正在执行：xxx · 已写入 N 文件 · 工具 N 次 · 失败 M」并保持 spark 呼吸指示；去掉状态条自身 `animateContentSize`。
- **验证**：`assembleDebug` 通过；待真机确认观感与流畅度。

---

## 八、执行闸门正确性与错误分类收尾（2027-01-02 第三方检查发现）

> 溯源：B27–B31 由 2027-01-02 08:30 对 v0.4.8–v0.5.1 改动的第三方独立检查发现（M1–M5）。

### B27 · ExecutableTrust 容器路径漏报 NEW_BINARY_ASK【中 · 安全，已修复 v0.5.2】
- **位置**：`MiaoViewModel.kt` B10 接线处（`firstNewExecutable` 调用）、`core/ai/ExecutableTrust.kt`。
- **根因**：闸门提取用的是 `SandboxPathMap` 改写**前**的原始命令。模型按系统提示用容器路径（`sh /root/workspace/x.sh`）引用脚本时，宿主上不存在 `/root/workspace`，`File.isFile` 为 false → 哈希被跳过 → `NEW_BINARY_ASK` 静默漏报。
- **修复**：`firstNewExecutable` 增加 `containerWorkspaceHost` 参数——token 命中 `/root/workspace[...]` 前缀时映射回宿主工作区根再探测；调用侧传入 `moduleWorkspace()`。注意映射后路径为 Windows 盘符开头，分支判定不能再用 `startsWith("/")`。
- **验证**：`ExecutableTrustTest.container_workspace_paths_map_to_host_root`（映射命中 + 不映射旧行为对照）；`compileDebugKotlin`/全量单测通过。

### B28 · 重试侧数字状态码仍为子串匹配（B1 修复不完整）【低 · 稳定性，已修复 v0.5.2】
- **位置**：`core/ai/StreamRecovery.kt` `retryKeys`。
- **根因**：v0.4.8 只给 fatal 侧（400/401/402/403/404）加了词边界，`retryKeys` 里裸 `"500"/"502"/"503"/"504"/"429"` 仍是子串匹配——"processed 15000 items" 含 "500" 被误判可重试，无意义重试后耗尽。
- **修复**：数字码移出 `retryKeys`，新增 `retryCodeRegex = (?<![0-9])(429|500|502|503|504)(?![0-9])`；顺带清理重复的「重置」词条。`summarize` 里的 `contains("429")` 仅用于文案映射，保留。
- **验证**：`CostAndRecoveryTest.retryStatusCodesMatchAtWordBoundaryOnly`（500/429/502 命中 + 15000/14290 不误判 + 未知错误如实不可重试）。

### B29 · ExecutableTrust 每次调用重复全量哈希【低 · 性能，已修复 v0.5.2】
- **位置**：`core/ai/ExecutableTrust.kt`。
- **根因**：`seen` 全命中时每个 shell 调用仍对最多 6 个被引用文件全量 SHA-256，大 jar 拖慢每次工具调用。
- **修复**：`cachedSha256`——`path → (lastModified, length) → sha` 内存指纹缓存（ConcurrentHashMap），文件未变直接复用，内容变化自动失效；`clearCacheForTest` 供测试隔离。
- **验证**：`ExecutableTrustTest.hash_cache_invalidates_when_file_changes`（内容变化后哈希必须更新 + 未变走缓存结果一致）。

### B30 · B8 快照边缘：收缩后再增长时悬浮窗 delta 丢失【低 · 显示，已修复 v0.5.6】
- **位置**：`MiaoViewModel.kt` flushStreamUi（B8 修复处）。
- **现象**：流式文本收缩（快照置位）后若从收缩基线继续增长，delta 追加进 `pendingReply`，但 flush 时快照优先发送并清空 `pendingReply`，该 delta 丢失——悬浮窗短暂停留旧文本，下一次追加自愈。仅悬浮窗显示层，消息本体不受影响。
- **建议修法**：`added.isNotEmpty()` 且快照未 flush 时改为更新 `pendingReplySnapshot = visible`（最新全量文本），不追加 delta。
- **状态**：已修复（v0.5.6，新增 `StreamingReplyAccumulator` 统一跟踪增量/快照：快照未 flush 时再增长直接更新快照为最新全文，非前缀改写也走全文快照；`StreamingReplyAccumulatorTest` 4 条） ｜ **修复记录**：见修复记录区

### B31 · B19 边缘：插话打断若为末轮，该轮 token 永不入账【低 · 计费，待修复】
- **位置**：`MiaoViewModel.kt` 记账分支（B19 修复处）。
- **现象**：插话轮不单独记账、交由下一条消息合并；若插话打断后用户不再发送，该轮已消耗 token 永不进入 usageRecords——成本统计偏小。属有意取舍的边缘，建议后续在会话终止（App 退后台超时/停止生成）时兜底入账一次。

## 八、v0.5.3 计费口径、思考模式 400、产出文件/思考布局（2027-01-02 已修复）

### B32 · 今日已消耗余额显示偏高（14 元用了 7 元显示消耗 28）【中 · 计费，已修复 v0.5.3】
- **位置**：`core/ai/CostEstimator.kt`、`MiaoViewModel.kt`（结算处）、`Models.kt`（TurnCost/UsageRecord）、`MiaoStore.kt`（usage 落盘）。
- **根因**：① `CostEstimator.estimate` 把所有输入 token 按「缓存未命中价」计费，完全忽略缓存命中价（截图缓存命中率 93%；`deepseek-flash` 官方：命中 0.04 元/百万 vs 未命中 2 元）；② 未套用 DeepSeek 空闲时段（高峰外）半价；③ 价格表把 deepseek 输出按 8 元（高峰 flash 价）计，空闲时应为 4 元。叠加后高缓存命中场景高估约 4~6 倍（7 元被算成 28 元）。
- **修复**：`Price` 增加 `cachedInputPerM` 与 `offPeakHalf`；按官方「模型 & 价格」（2027-01-02 核实，以最新文档为准）更新 deepseek-flash / v4-flash / v4-pro / reasoner / chat 价格并区分高峰（周一至周五 09:00–12:00、14:00–18:00 北京时间）与空闲半价；`estimate/buildTurnCost` 增加 `cachedTokens` 参数分项计费（命中 token 被钳制在输入内）；`UsageRecord/TurnCost` 记录 `cachedTokens` 并落盘兼容老数据；结算处传入 `totalCachedTok`。
- **验证**：`CostAndRecoveryTest.deepseekCostUsesCacheHitPriceAndOffPeakDiscount`（命中率 93% 时空闲 0.4886 元 vs 旧口径 2.80 元；高峰为 2 倍；缓存 token 超输入被钳制；其他模型不受分时影响）。

### B33 · DeepSeek 思考模式 400：reasoning_content 未回传导致会话中毒【高 · 稳定性/开发速度，已修复 v0.5.3】
- **位置**：`core/ai/CloudProtocols.kt`（OpenAI 兼容 chatRequest）。
- **证据**：运行日志两处 `E/Chat: 流式请求失败：… The reasoning_content in the thinking mode must be passed back to the API`（00:56:15、08:07:46）。
- **根因**：DeepSeek 官方规定「请求带 tools 时，历史中所有 assistant 消息（含没有工具调用的轮次）都要原样回传 reasoning_content（空串也满足）」；旧实现只在带 `tool_calls` 的消息上才放该字段 → 缺字段即 400，且该消息进入历史后每轮复现（会话中毒）。
- **修复**：当模型为 DeepSeek 且请求带 tools（或该消息有 tool_calls）时，对所有 assistant 消息写入 `reasoning_content = turn.reasoning`（可为空串）；非 DeepSeek 不写入。
- **验证**：`CloudProtocolsTest.deepseekThinkingMode_passesReasoningContentOnAllAssistantTurnsWhenToolsPresent`（无工具调用 assistant 带真实思考、带 tool_calls 且思考为空带空串、gpt-4o 不写入）。

### B34 · 运行中「用时 0.0 秒」+ 中间正文段思考逐条刷屏【中 · 展示，已修复 v0.5.3】
- **位置**：`ui/exec/ExecUi.kt` TurnCollapseHeader、`core/ai/exec/ExecListBuilder.kt`。
- **根因**：运行中 `endedAt=null` 使 `durationMs=(endedAt?:startedAt)-startedAt=0`；中间正文段（INTERMEDIATE）与其后的助手消息各自带 reasoning，旧逻辑对 promoted 直接跳过、对带正文消息原样渲染 → 每条各占一行「思考 X 秒 · …」（截图 14+ 行）。
- **修复**：运行中轮次头每秒实时计时（结束后仍显示总耗时）；中间正文段/混合助手消息的 reasoning 并入统一思考链（步骤内，最多 4 段/链），正文项去掉 reasoning 再渲染，中间正文仍始终可见且不显示时间/语音。
- **验证**：`ExecListBuilderTest.mixed_assistant_reasoning_is_merged_into_chains_and_promoted_content_has_no_reasoning`。

### 功能优化（v0.5.3，非 Bug）
- **产出文件卡片布局重排**（`ChatScreen.kt` DeliveredFilesCard）：标题左侧类型徽标 + 标题（「已交付可安装 APK / 交付了 N 个文件」）+ 右侧总大小；安装包单独以主产物行突出（30dp 徽标 + 「Android 安装包 · 大小」+ 主色「安装」按钮）；其余文件放进浅底紧凑单行列表（22dp 徽标 + 文件名 + 「类型 · 大小 · 短路径」+ 预览 ›）；路径过长从中间省略（…/末两级）。
- **开发提速**：`parallelSafeTools` 扩展只读逆向分析工具（apk_info/apk_analyze/apk_verify/axml_dump/dex_info/dex_strings/dex_search），同批多文件分析并行执行；修复 B33 后思考模式工具链不再因 400 中断重试。

---

## 九、v0.5.4 思考框余额、耗时/模型行合并、0.1 秒平滑计时、产出文件分组、内置环境手机适配（2027-01-02 已修复）

### B35 · 思考框余额显示「今日已耗」而非本次会话消耗【低 · 展示，已修复 v0.5.4】
- **位置**：`ui/WhaleBalance.kt`（`BalanceUiModel` / `DropletBalanceButton`）。
- **修复**：`BalanceUiModel` 新增 `sessionShortLabel = "本次消耗 ¥x"`（来自会话 `totalCost`）；思考框右侧余额胶囊**默认显示「本次消耗 ¥x」**，点击切换到「官网剩余余额」，再点切回；语义描述同步更新。

### B36 · 总耗时与模型标签未与语音播报同一行【低 · 展示，已修复 v0.5.4】
- **位置**：`ChatScreen.kt`（`MessageBubble` 尾行 / `ExecItem.ResultFooter`）、`ui/exec/ExecUi.kt`。
- **修复**：`ResultFooter` 仅作数据载体（渲染列表过滤掉，不再单起一行）；结果消息的语音播报行内依次展示 ▶、时间、「总耗时 X 秒/分钟」、模型标签、复制按钮（点击复制正文）；`formatElapsedLabel` 抽到 `ExecUi.kt` 复用。

### B37 · 思考/工具/状态耗时 1 秒一跳，不平滑【低 · 动效，已修复 v0.5.4】
- **位置**：`ui/exec/ExecUi.kt`、`ChatScreen.kt`、`MiaoViewModel.kt`（工具进度协程）。
- **根因**：状态条 1s ticker、轮次头 1s 计时、工具输出文本由 VM 每 1s 改写成「已用时 Ns」（且思考进行中不显示耗时）。
- **修复**：新增 `rememberSmoothElapsed`（100ms 刷新）；轮次头 / 状态条（`已用时 mm:ss.d`）/ 工具行标题（`正在调用工具 · 3.4 秒`）/ 工具详情「AI 当前调用」/ 思考进行中标题（`思考 3.4 秒`）全部 0.1 秒粒度平滑计时；VM 工具进度协程不再写「已用时」文本，只在有实时输出时 0.5s 刷新尾巴，减少状态写与重组。

### B38 · 产出文件页文件全部混排，未按项目与类型分组【中 · 展示，已修复 v0.5.4】
- **位置**：新增 `core/dev/WorkspaceGrouping.kt`；`ui/WorkspaceScreen.kt`。
- **修复**：筛选胶囊由旧「应用/代码/文档…」分类改为文件类型（全部 / APK / 网页 / 文档 / 图片 / 数据 / 源码 / 压缩包 / 其他，带计数）；列表**先按项目分组**（`projects/<slug>`，散文件归「工作区散文件」排最后），**项目内再按类型分组**（APK 安装包、网页 HTML、文档…），组内按修改时间倒序；项目头展示路径/文件数/占用，类型头展示类型与数量。
- **验证**：`WorkspaceGroupingTest` 3 条（项目+类型分组与排序、类型筛选与计数、扩展名归类）。

### B39 · 内置环境未适配手机端调用【中 · 环境适配，已修复 v0.5.4】
- **位置**：`core/dev/DevEnvironment.kt`、`core/dev/LinuxEnv.kt`。
- **问题**：① 镜像测速写死 `alpine/v3.21/main/x86_64/APKINDEX.tar.gz`，arm64 手机未按架构探测；② `compile`（kotlinc）/ `reverse`（apktool、jadx）从 GitHub 直连下载无镜像回退，手机网络常失败；③ `android` 环境要求/安装 `platform-tools`（adb）：手机容器里 adb 无法连接设备，属不适配项；kotlinc 未限制 JVM 堆，手机内存易被杀。
- **修复**：① `alpineArch()` 按设备 ABI 选 `aarch64`/`x86_64`，镜像测速按实际架构探测（失败回退另一架构）；② kotlinc / apktool / jadx 下载加 `gh-proxy.com` 镜像回退（保留断点续传）；③ 移除 adb：`android` 环境不再安装 `platform-tools`、不再要求/列出 adb、移除 `adb→android` 别名与失败推断、`LinuxEnv` 就绪判定不再检查 adb；④ kotlinc/kotlin 包装脚本默认 `JAVA_OPTS=-Xmx512m` 适配手机内存。
- **验证**：`EnvMobileAdaptTest` 2 条（adb 别名已移除、gradle/sdkmanager/jadx/python/javac 仍正确映射；android 环境不再含 adb / platform-tools）；全量单测 305? 见下（292 条）。

---

## 十、v0.5.5 MCP 设置显示、失败标红与常显、自检诊断、计时不动、产出文件按需求过滤（2027-01-02 已修复）

### B40 · 让 AI 配对 MCP 后设置 → MCP 服务没有显示【中 · 集成，已修复 v0.5.5】
- **现象**：AI 通过桥接脚本/技能完成 `http://127.0.0.1:8788/mcp` 的配对并写出 `mcp.json`，但「设置 → MCP 服务」列表为空（界面只读内存里的 `mcpServers`）。
- **根因**：AI 配对只写工作区文件（mcp.json/脚本/技能），没有写入应用设置；应用也没有把工作区 mcp.json 导入的设置列表的通道，也没有给 AI 提供注册 MCP 的内置工具。
- **修复**：
  1. 新增内置工具 `mcp_register`（35 个内置工具，追加在末尾）——支持 `url` 直接注册或 `path` 指向工作区 mcp.json，自动连接 `tools/list` 拉取工具并把 `McpServer` 写入「设置 → MCP 服务」；别名含 mcp_add/mcp_connect/mcp_pair 等；系统提示词强制「配对 MCP 必须调用 mcp_register，仅写 mcp.json/脚本不算配对」。
  2. 新增 `core/ai/McpWorkspaceSync.kt`：解析 `mcpServers` 对象 / 单服务 / 数组 / transport 嵌套等 mcp.json 写法（仅收 http/https Streamable HTTP），扫描工作区根与 `projects/<slug>`，按 URL 去重合并（补 headers、重名自动加后缀）。
  3. 自动同步：应用启动、回合结束、进入 MCP 设置页均自动调用 `syncMcpFromWorkspace(true)`；设置页新增「从工作区导入 mcp.json」按钮；进入页面即刷新。
- **验证**：`McpWorkspaceSyncTest` 4 条（mcpServers 对象+headers/跳过 stdio、单服务/数组/transport 嵌套、扫描 global/project、合并去重补 headers 重名后缀）；`ModuleHarnessTest` 工具数 34→35 更新。

### B41 · 调用失败的工具与报错会话被归纳进思考过程，折叠后找不到【中 · 展示，已修复 v0.5.5】
- **根因**：`ExecListBuilder` 把失败工具归入工具组、随整轮折叠隐藏；中间报错助手消息被当普通过程项折叠。用户只看到折叠头「失败 3 次」，点开步骤也难定位具体报错。
- **修复**：失败工具（`error=true`）不进入分组、不受整轮折叠影响，始终直接渲染并整行标红（浅红底 + 红边框 + 红色标题/图标）；报错助手消息新增 `MessagePart.ERROR_VISIBLE`（不显示时间/语音/交付，标红展示 + 错误复制/重试操作）始终常显；轮次折叠头有失败时标红并显示「失败 N 次」。`CheatSheet`：`buildAlwaysVisible` 折叠态按原顺序保留失败项。
- **验证**：`ExecListBuilderTest.failed_tool_and_error_assistant_stay_visible_when_turn_collapsed`、`ExecStateHydratorTest` 断言已更新。

### B42 · 思考与工具调用计时不跳动（停在 0.0 秒）【中 · 动效，已修复 v0.5.5】
- **根因**：① `ReasoningStrip` 的 `active = thinkingActive = canTyping && ...`，而思考中的进程条目是 `MessagePart.REASONING_ONLY` → `showResultPart=false` → `canTyping=false` → `active` 恒 false，0.1 秒计时协程从未启动，且显示静态 `elapsedMs=0`（「思考 0.0 秒」）；② 合并思考链沿用首条消息的 `pending=false` 且消息 id 非当前流式消息，界面查 `reasonings["msg-id"]` 拿不到起始时间；③ 工具行只认 `message.pending` 且 MCP 工具消息缺 `toolCallId`（与执行状态 callId 不一致）导致取不到执行状态。
- **修复**：`thinkingActive` 改为只取决于 `!isIntermediate && !isErrorNotice && message.pending && displayContent.isBlank()`；合并思考链记录 `pending = prev.pending || source.pending` 与 `reasoningStartedAtMs`（取 `exec.reasonings` 起始时间，缺省消息 ts）；`MessageBubble` 优先传条目自带起始时间并兜底 `message.ts`；`ReasoningStrip` 进行中无起始时间显示「思考中」不显示 0.0 秒；工具运行态兼容 `toolState.status == RUNNING`，完成后显示实际耗时；MCP 工具消息补 `toolCallId = "mcp-$toolMsgId"` 与执行状态一致。
- **验证**：`ExecListBuilderTest.pending_reasoning_chain_carries_live_start_time_for_smooth_timer`；`compileDebugKotlin` / 全量单测通过。

### B43 · 产出文件页命名与混排、未按需求隐藏非交付文件【中 · 展示，已修复 v0.5.5】
- **现象**：入口/页面仍叫「开发沙盒 / 产出的文件」；用户要 APK，页面却把 Java 源码、README 等过程文件一起列出。
- **修复**：页面标题/入口统一改名「产出文件」；新增 `core/dev/OutputDemand.kt`——从会话最后一条用户消息推断需求形态（APK / 网页 HTML / 文档 / 图片 / 数据 / 源码），按会话绑定的沙盒项目 slug 归属；产出文件页对每个项目只保留需求对应类型文件（要 APK 只显示 APK），隐藏数量提示「已按需求只显示目标成品（隐藏 N 个…）」；仍未改变「先项目 → 再类型」分组与类型筛选。
- **验证**：`OutputDemandTest` 3 条（需求识别 9 种文案、最新会话 slug 映射、按需求过滤与隐藏计数）；无映射的散文件不误隐藏。

### B44 · 工具/请求失败无原因诊断，不便于 AI 自愈与用户反馈【低 · 可诊断性，已修复 v0.5.5】
- **修复**：新增 `core/ai/ToolFailureDiagnosis.kt`（类别/原因/建议/依据）覆盖路径不存在、CPU 架构不匹配、权限不足、缺少命令依赖、网络/连接、API 鉴权/余额/限流/参数/服务端、编译构建、内存不足、超时取消、参数 JSON 及兜底未归类；工具失败时把诊断块追加到工具输出（模型与日志都能看到，已有块不重复追加）；界面失败工具折叠态/展开态与报错助手会话均展示「AI 自检 · 类别：原因 + 建议」，`ErrorLogCopyPill` 复制内容自动附自检块（按钮文案「复制报错与 AI 自检 · 可反馈」）。
- **验证**：`ToolFailureDiagnosisTest` 4 条（路径缺失证据、11 种失败模式分类、已有块复用与反馈文本不重复、空输出与兜底）。

---

## 十一、v0.5.6 批量修复 5 个待修复 Bug（B4/B6/B7/B12/B30）

### B4 · 增量摘要依赖 id 单调 → 改按锚点位置
- **修复**：`ContextWindowPolicy.summarizeOld` 用 `indexOfLast { it.id == boundaryId }` 定位锚点，取其后（按列表位置）全部消息作为增量，不再比较 id 大小；锚点丢失（历史裁剪/重写）回退全量重摘。会话恢复/合并后 id 乱序（新消息 id 更小）也能正确并入摘要。
- **验证**：`ContextWindowPolicyTest.summaryCache_incremental_uses_position_anchor_for_non_monotonic_ids`（第 3 轮 id 50..52 小于边界 202，增量摘要仍包含 A3.kt；锚点丢失回退全量）。

### B6 · `DevicePathGate.realPathOrDeny` 按原动作复评 + 删除只读保护
- **修复**：`realPathOrDeny(file, ctx, action = DeviceAction.READ)` 新增动作参数并按动作调用 `evaluate`；`DELETE` 分支补齐只读授权单 / 只读共享存储拒绝（与写操作一致）；旧调用方默认 READ 兼容。
- **验证**：`DeviceLinkAndExecTest.real_path_or_deny_rechecks_with_actual_action`（只读授权单下 EDIT/DELETE 被拒，READ 放行；计划模式 EDIT 拒绝、READ 放行）。

### B7 · 主循环每步全量扫描会话消息 → 历史快照 + 尾部增量
- **修复**：新增 `TurnRequestWindow.build(history, current, excludedIds)`：轮次开始快照历史前缀（O(1) 边界校验，历史被裁剪/重写回退全量过滤），每步只过滤本轮尾部并拼接，不再对整段会话反复 filter；`MiaoViewModel` 主循环顶部替换为窗口构建，`roundReasoning`/失败/收尾读取改用 `messageInTurn()` 从尾部倒序查找，避免 `firstOrNull` 扫数万条。
- **验证**：`TurnRequestWindowTest` 3 条（5000 条历史 + 尾部排除结果与全量过滤一致、空尾复用历史、历史被裁剪回退）。

### B12 · `maskSecrets` 误掩码 6 位数字
- **修复**：仅当上下文包含验证码/OTP 语境关键词（验证码、校验码、动态码、短信码、otp、one-time、verification code、verify code、auth code、isPasswordField）时才把 6 位数字替换为 `******`；价格/版本号等普通 6 位数字保留原样，密码语境行为不变。
- **验证**：`DeviceLinkAndExecTest.mask_secrets_only_masks_six_digits_in_otp_context`。

### B30 · 收缩后再增长时悬浮窗 delta 丢失
- **修复**：新增 `core/ai/StreamingReplyAccumulator.kt`（增量/快照统一状态机）：收缩或非前缀改写 → 全文快照覆盖；快照未 flush 时再次增长 → 直接更新快照为最新全文（不再把 delta 放进缓冲区后被清空）；`MiaoViewModel.flushOverlay` 按 `ReplyFlush.Snapshot/Delta` 分发。
- **验证**：`StreamingReplyAccumulatorTest` 4 条（增量累计、收缩后增长快照含最新全文、非前缀改写快照不重复、快照优先于 delta）。

---

## 十二、v0.5.7 后台误报中断与 UI 状态错位（B45/B46，2027-01-02 已修复）

### B45 · 长任务在后台被误报「本轮回复未完整生成」并卡在「自动执行已暂停」【高 · 后台/生命周期，已修复 v0.5.7】
- **现象**（三星 S25 Ultra / OneUI 9 / Android 17）：一开始正常，长时间后台/多次切换后开始出现红色「（本轮回复未完整生成，可点「继续 / 重新对话」重试）」，随后底部出现「自动执行已暂停（第 N 段）」，用户以为后台被杀（已给满权限）。
- **根因链**：
  1. `MainActivity` 用 Compose `viewModel()` 获取 `MiaoViewModel`（Activity 级 ViewModelStore）。OneUI 在后台销毁 Activity（进程因前台保活服务仍存活）→ ViewModel `onCleared` → `viewModelScope` 被取消；
  2. 对话主循环运行在 `viewModelScope.launch` 上，被取消后进入 `finally`：非插话取消时 `cancelledRun=true` 但 `steerCut=false` → 旧实现传 `finishAssistant(interrupted=steerCut=false, outputComplete=false)`；此时末尾助手占位消息正文为空 → 走 `finishAssistant` 的 `else` 分支写入「本轮回复未完整生成，可点「继续 / 重新对话」重试」并 `error=true` 持久化（这不是进程真被杀时的恢复文案，所以看不到「应用在后台被系统回收」）；
  3. 同一 `finally` 中 AutoRun 仍保持 `EXECUTING` 落盘；Activity 重建后新 ViewModel `init → recoverAutoRunsOnStart` 把 EXECUTING 当进程死亡 → `PAUSED_RECOVERABLE` → `onRecovered` 累计 `restartCount`（≤2 自动续；第 3 次起转 `WAITING_USER`）→ 卡片「自动执行已暂停（第 N 段）」（标题为 WAITING_USER/PAUSED_* 分支，非 BLOCKED 分支）。这也解释了「一开始不会出现、后面才出现」：反复后台销毁累计 restartCount 超过上限；且 `onUserContinue` 未重置 `restartCount`，手动再继续后下次仍直接卡住。
- **修复**：
  1. **进程级共享 ViewModel**：新增 `MiaoViewModel.shared(application)`（`@Volatile` 单例 + 同步初始化），`MainActivity` 改用共享实例——后台 Activity 被销毁/重建不再触发 `onCleared`，流式/工具协程、`viewModelScope` 保活收集器与 UI 状态跨 Activity 存活，任务不中断；只有进程真被杀才走 pending 恢复。
  2. **取消语义修正**：`contentReady` 排除 `cancelledRun`；`finishAssistant(interrupted = cancelledRun, outputComplete = willComplete)`（取消轮不再进「未完整生成」红色报错分支，保留已有正文/停止说明、不置 error）；interrupted 分支保留已有内容不再补错误文案。
  3. **AutoRun 状态一致**：非插话取消时把仍为 `EXECUTING` 的 Run 落为 `PAUSED_BY_USER`（可恢复、不误判进程死亡）；`onUserContinue` 重置 `restartCount=0`（手动继续后重新给 2 次自动恢复额度）。
- **验证**：新增 `AutoRunControllerTest.user_continue_after_restart_limit_resets_auto_recovery_budget`（3 次后 WAITING_USER → 手动继续 restartCount=0 → 再两次自动恢复、第三次再 WAITING_USER）；全量单测 316/316；`assembleDebug` 通过；未真机。

### B46 · AI 仍在执行任务但页面显示已中断/暂停【中 · UI 状态，已修复 v0.5.7】
- **根因**：① `finishAssistant` 收尾时无条件 `streaming=false / streamingConversationId=0 / taskStartedAt=0`，多会话或某会话仍在执行时会被另一会话的收尾清掉全局流式状态；② `ChatScreen` 的 `autoCardRun`（自动执行暂停/阻断决策卡）未判断当前会话是否正在流式执行，旧 Run 的 `PAUSED_* / WAITING_USER` 状态会在 AI 正在输出时继续显示「自动执行已暂停」，造成「AI 在干活但页面显示中断」。
- **修复**：① `finishAssistant` 只从 `streamingConversationIds` 移除本会话并按剩余会话重算 `streaming / streamingConversationId / taskStartedAt`；② `ChatScreen` 当前会话 `convStreaming` 为真时隐藏暂停/阻断决策卡（`val autoCardRun = if (convStreaming) null else ...`），本轮真正结束再显示；结合 B45 的共享 ViewModel，Activity 重建后仍保持同一执行态。
- **验证**：全量单测 316/316、`assembleDebug` 通过；需真机长任务切后台/返回复验。

---

---

## 修复记录（追加区，最新在上）

> 格式：`### <日期> · B<n> · <一句话结论>`：改了什么文件、怎么验证的、遗留什么。

### 2027-01-02 · v0.5.2 · B27/B28/B29（第三方检查 M1–M3）
- 改动：`core/ai/ExecutableTrust.kt`（容器路径映射 + 指纹哈希缓存）、`MiaoViewModel.kt`（接线传 `containerWorkspaceHost`）、`core/ai/StreamRecovery.kt`（重试数字码词边界正则）；测试 +3（ExecutableTrustTest 2 条、CostAndRecoveryTest 1 条）。
- 选型（技术参考）：哈希缓存采用「path → (lastModified, size) → sha」指纹失效模式（业界 content-hash cache 惯例，mtime+size 变化即重算，无需额外索引）；状态码匹配沿用 B1 已确立的零宽断言词边界方案。
- 验证：单测 284/284、`compileDebugKotlin` 通过、架构 197 文件/957 引用/0 违规；未真机。
- 遗留：B30（悬浮窗快照边缘）/B31（末轮插话 token 入账）待修复；B10 trust 污点传播仍缺；B11 白名单待裁决。

### 2027-01-02 · v0.4.7 · 用户反馈 4 项（B13/B14/B15/B16）
- 改动：`core/data/MiaoStore.kt`、`MiaoViewModel.kt`、新增 `core/ai/ProviderConfigSync.kt`、`core/ai/exec/ExecStateHydrator.kt`；测试 `ExecStateHydratorTest`、`ProviderConfigSyncTest`。
- 验证：单测 251/251、`assembleDebug`、架构 193 文件/953 引用/0 违规；APK sha256 `d07a7426531ad12c2fdbd5d334b3b35b7d1f49eeb95a521547d596c6fdc055e8`；未真机。
- 遗留：真机复验四项；闪退根因待真机 `miao.log` CRASH 日志确认。

### 2027-01-02 · v0.4.8 · B1/B2/B5 + B17/B18 + 动效优化
- 改动：`StreamRecovery.kt`、`ContextWindowPolicy.kt`、`ExecListBuilder.kt`、`ChatScreen.kt`、`MiaoViewModel.kt`、`TaskDeliveryPolicy.kt`；测试 +4。
- 验证：单测 255/255、`assembleDebug`、架构 193 文件/953 引用/0 违规；APK sha256 `51bfa01d3a7cf3195a271151b4e51b2bc43b07ba5901ccdaf40e42576c392b29`；未真机。

### 2027-01-02 · v0.4.9 · B10（部分）/B19 + 思考链分段/正文段/工具组预览/动效
- 改动：`ExecListBuilder.kt`、`ExecutionUiState.kt`、`ChatScreen.kt`、`WhaleBalance.kt`、`MiaoViewModel.kt`、新增 `ExecutableTrust.kt`；测试 +5（共 260）。
- 验证：单测 260/260、`assembleDebug`、架构 194/953/0；APK sha256 `c70fcfc7280e1cf4103bc7a8e0082d0754c358100eda288925dfb53fae360a5c`；未真机。
- 遗留：B10 的 trust 动态污点标记；B11 白名单裁决。

### 2027-01-02 · v0.5.0 · 思考直接展开 + 工具失败路径/布局 + 中间正文段时间语音 + 内置交付工具 deliver + B3/B8
- 改动：`ChatScreen.kt`（ReasoningStrip 直接展开、去 AssistantCard 根 animateContentSize、错误布局 CollapsibleToolDetail、INTERMEDIATE 不显示时间语音）、`ExecListBuilder.kt`（MessagePart.INTERMEDIATE）、新增 `core/dev/SandboxPathMap.kt` + `LinuxEnv.kt` 接入、新增 `core/ai/DeliveryManifest.kt` + `deliver` 工具（DevSandbox.tools/BuiltinToolSchemas/ToolRegistry/MiaoViewModel 分发与提示词）、`ContextWindowPolicy.kt`（B3）、`OverlayFeed.kt` + `MiaoViewModel.kt`（B8）。
- 验证：单测 271/271（新增 SandboxPathMapTest 4、DeliveryManifestTest 6、B3 1、更新 ExecListBuilderTest/ModuleHarnessTest 断言）；`assembleDebug` 通过；架构检查 196 文件 / 954 引用 / 0 违规；APK 108,359,789 字节 sha256 `51f3b829c565803936493bd3d2a029dc79dfd45c8ae4ac6f742c1d273d0dcc40`；未真机（无连接设备）。
- 遗留：B4/B6/B7/B9/B11/B12 待修复；B10 的 trust 污点待做；deliver 交互需真机复验。

### 2027-01-02 · v0.5.1 · B24/B25/B26 + Mychangwu 目录规范整理
- 改动：新增 `core/dev/WorkspacePreflight.kt`、`core/dev/WorkspaceLayout`（DevWorkspace 内 `ensureWorkspaceLayout`/`ensureProjectSkeleton`/`resolveSandboxProjectDir`）；`LinuxEnv.kt`（extraBinds+预检）、`SandboxPathMap.kt`（反斜杠）、`DevSandbox.kt`（scoped 私有 APK 暂存 + 项目目录回退）、`ChatScreen.kt`（工具详情/正文直接渲染、紧凑布局、状态条阶段/已用时/最近动作）、`ExecListBuilder.kt`（预览 6 条）、`ExecUi.kt`（头紧凑）、`MiaoViewModel.kt`（提示词工作区结构）。
- 规范参考：qyguifan v1.0.2（项目库/源码根结构、收尾清单）+ muyun-handoff v1.1.0（.handoff 九文件、交接状态）。
- 验证：单测 281/281（新增 WorkspacePreflightTest 8、WorkspaceLayoutTest 2）；`assembleDebug` 通过；架构检查 197 文件 / 957 引用 / 0 违规；APK 108,373,533 字节 sha256 `67793a57e5dc7455e3fcc8a760503cd243b3cec803616ffffe5d12c95913c51b`；未真机（无设备）。
- 遗留：B4/B6/B7/B9/B11/B12 待修复；B10 trust 污点待做；工作区目录规范整理后 AI 新项目自动带标准骨架，旧项目不迁移文件。

### 2027-01-02 · v0.5.3 · B32/B33/B34 + 产出文件卡片布局 + 开发提速
- 改动：`CostEstimator.kt`（缓存命中价+空闲半价+高峰判定）、`Models.kt`（TurnCost/UsageRecord.cachedTokens）、`MiaoStore.kt`（usage cachedTokens 存取）、`MiaoViewModel.kt`（结算传缓存 token；parallelSafeTools 扩展）、`CloudProtocols.kt`（DeepSeek 全量回传 reasoning_content）、`ExecUi.kt`（运行中实时计时）、`ExecListBuilder.kt`（中间正文/混合消息思考并入链）、`ChatScreen.kt`（DeliveredFilesCard 重排）。
- 技术参考：DeepSeek 官方「模型 & 价格」与「Thinking Mode」文档（2027-01-02 核实，以官方最新为准）；运行日志.txt（两处 reasoning_content 400）。
- 验证：单测 287/287（+3：计费口径、reasoning 回传、思考聚合）；`assembleDebug` 通过；架构检查 197 文件 / 957 引用 / 0 违规；APK 108,386,937 字节 sha256 `819ba5b89bbaaae33bad35f2d15cab46c8dc8f78d415d5889ed9f736553aef7b`；未真机（无设备）。
- 遗留：B4/B6/B7/B9/B11/B12/B30/B31 待修复；B10 trust 污点待做；老 usage 记录（无 cachedTokens）无法回溯修正。

### 2027-01-02 · v0.5.4 · B35–B39 + 思考框余额/耗时同行/0.1 秒平滑计时/产出文件分组/内置环境手机适配
- 改动：`ui/WhaleBalance.kt`（sessionShortLabel + 胶囊默认本次消耗）、`ui/ChatScreen.kt`（尾行合并总耗时/模型/复制、思考/工具平滑计时、StreamingStatusPill 100ms 与十分位）、`ui/exec/ExecUi.kt`（rememberSmoothElapsed/formatElapsedLabel、轮次头 0.1s）、`MiaoViewModel.kt`（工具进度协程去秒跳文本）、新增 `core/dev/WorkspaceGrouping.kt` + `ui/WorkspaceScreen.kt`（按项目/类型分组 + 类型筛选）、`core/dev/DevEnvironment.kt` + `LinuxEnv.kt`（入口环境手机适配、去 adb）。
- 验证：单测 292/292（+5：WorkspaceGroupingTest 3、EnvMobileAdaptTest 2）；`assembleDebug` 通过；架构检查 198 文件 / 962 引用 / 0 违规；APK 108,408,477 字节 sha256 `96b0c0bbef445e27ea2802eb8d42e37a9e6baad8608eedc0aea2af8c2b55201f`；未真机（无设备）。
- 遗留：B4/B6/B7/B9/B11/B12/B30/B31 待修复；B10 trust 污点待做。

### 2027-01-02 · v0.5.5 · B40–B44（MCP 注册与工作区同步 / 失败标红常显 / 自检诊断 / 计时修复 / 产出文件按需求过滤）
- 改动：新增 `core/ai/McpWorkspaceSync.kt`、`core/ai/ToolFailureDiagnosis.kt`、`core/dev/OutputDemand.kt`；`DevSandbox.tools`/`BuiltinToolSchemas`/`ToolRegistry` 注册 `mcp_register`（35 内置工具）；`MiaoViewModel`（syncMcpFromWorkspace、registerMcpFromArgs、启动/回合末/设置页同步、失败诊断注入、MCP toolCallId、提示词）；`SettingsMcpScreen`（导入按钮 + 进入页同步）；`ExecListBuilder`（ERROR_VISIBLE、失败项常显、思考实时起点）；`ExecUi`（失败轮头标红）；`ChatScreen`（工具行标红、自检展示与复制、计时修复）；`WorkspaceScreen`/`MainActivity`/`AllFeaturesScreen`（改名产出文件、需求过滤、隐藏提示）。
- 验证：单测 305/305（+13：McpWorkspaceSyncTest 4、ToolFailureDiagnosisTest 4、OutputDemandTest 3、ExecListBuilderTest 2；更新 ModuleHarnessTest/ExecStateHydratorTest 断言）；`assembleDebug` 通过；架构检查 201 文件 / 970 引用 / 0 违规；APK 108,445,821 字节 sha256 `9c0300c34486dbe9d79d9afc403a49d9dffa93417984a4c8a9495aaffe6e1f02`；未真机（无 adb 设备）。
- 遗留：B4/B6/B7/B9/B11/B12/B30/B31 待修复；B10 trust 污点待做；MCP 工作区 auto-import 与 mcp_register 交互需真机验证（本机 127.0.0.1 桥接服务需在手机端运行）。

### 2027-01-02 · v0.5.6 · B4/B6/B7/B12/B30（批量修复 5 个待修复 Bug）
- 改动：`ContextWindowPolicy.kt`（B4 锚点位置增量摘要）、`DevicePathGate.kt`（B6 动作复评 + DELETE 只读保护）、`ContentTrust.kt`（B12 OTP 语境才掩码）、新增 `core/ai/TurnRequestWindow.kt` + `MiaoViewModel.kt`（B7 历史快照 + 尾部增量 + messageInTurn）、新增 `core/ai/StreamingReplyAccumulator.kt` + `MiaoViewModel.kt`（B30 回复快照/增量统一状态机）。
- 验证：单测 315/315（+10：ContextWindowPolicyTest 1、DeviceLinkAndExecTest 2、TurnRequestWindowTest 3、StreamingReplyAccumulatorTest 4）；`assembleDebug` 通过；架构检查 203 文件 / 974 引用 / 0 违规；APK 108,447,621 字节 sha256 `e27cbd694206b10c6bfdddbe94525b4ee5e2e4d373edb30e9116dd3b874fd99f`；未真机（无 adb 设备）。
- 遗留：待修复 Bug 剩 B9（文档/测试警告）、B11（命令白名单需裁决）、B31（插话末轮 token 兜底入账）；B10 动态 trust 污点待做。

### 2027-01-02 · v0.5.7 · B45/B46（后台误报未完整生成、AutoRun 误判进程死亡、UI 执行中被显示中断）
- 改动：`MiaoViewModel.kt`（`shared()` 进程级单例、取消轮 interrupted 收尾、取消时 AutoRun→PAUSED_BY_USER、finishAssistant 按剩余会话重算 streaming）、`MainActivity.kt`（改用 `MiaoViewModel.shared(application)`）、`ui/ChatScreen.kt`（流式中隐藏 AutoRun 暂停/阻断卡）、`core/ai/autorun/AutoRunController.kt`（onUserContinue 重置 restartCount）。
- 技术参考：Android ViewModel 生命周期（Activity 销毁 → ViewModelStore.cleared → viewModelScope 取消）；OneUI 后台保活前台服务但销毁 Activity 的行为特征。
- 验证：单测 316/316（+1：AutoRunControllerTest）；`assembleDebug` 通过；架构检查 203 文件 / 974 引用 / 0 违规；APK 108,448,557 字节 sha256 `6fc9819b2f05c6abdc977bbae0bccc613cb7ec98fa908c6fdf3c826f3dbd4a24`；未真机（无设备）。
- 遗留：B9/B11/B31 待修复；B10 trust 污点待做；真机需复验：长任务切后台→返回不出现红色未完整生成/AutoRun 不卡暂停、对话执行中不显示暂停卡。

---

## 十三、v0.6.0 输入框/无障碍/自检归因/Agent 状态同步/MCP 去重/出错折叠/玻璃液态（B47–B53，2027-01-02 已修复）

### B47 · 输入框多行文字遮挡发送/操作按钮【中 · UI 布局，已修复 v0.6.0】
- **位置**：`ui/ChatScreen.kt` Composer。
- **根因**：输入框容器使用 `animateContentSize` 高度动画，换行时 EditText 已按新高度测量但外层高度动画滞后，多行文字短暂溢出绘制到下方操作栏；同时输入区仅限制 `maxLines=6` 未显式约束 Compose 高度与内部滚动容器。
- **修复**：移除输入框容器 `animateContentSize`（高度即时生效）；输入区 `heightIn(max = 6×21sp 行高，随字体缩放)` + `clipToBounds`；EditText 设置 `isScrollContainer`、`isVerticalScrollBarEnabled`、`SCROLLBARS_INSIDE_INSET`、`OVER_SCROLL_IF_CONTENT_SCROLLS`、`setHorizontallyScrolling(false)`，超过 6 行在输入框内部纵向滚动；操作按钮始终位于固定流式布局下方，不再被遮挡。

### B48 · 点击开启无障碍权限无响应/停留当前页【中 · 权限跳转，已修复 v0.6.0】
- **位置**：`ui/PermissionOnboardingScreen.kt`、`ui/settings/SettingsPhoneControlScreen.kt`、新增 `core/util/AccessibilitySettingsNavigator.kt`。
- **根因**：两处入口直接 `startActivity` 且 `runCatching` 吞掉异常；无 `FLAG_ACTIVITY_NEW_TASK` 在非 Activity Context 下必抛异常；部分 ROM 不支持应用无障碍详情页 action 无回退；引导页无障碍按钮 `enabled = detected && ...`，root/Shizuku 探测未完成前点击被静默丢弃。
- **修复**：统一 `AccessibilitySettingsNavigator`：首选通用 `android.settings.ACCESSIBILITY_SETTINGS`，失败回退 `android.settings.ACCESSIBILITY_DETAILS_SETTINGS(package:...)`，再回退系统设置首页；均带 `NEW_TASK`、逐级捕获 `ActivityNotFoundException/SecurityException`；全部失败 toast 明确手动路径；引导页无障碍按钮不再依赖探测完成，随时可点。

### B49 · AI 自检输出「未归类失败」且未区分软件自身/外部环境【中 · 归因，已修复 v0.6.0】
- **位置**：`core/ai/ToolFailureDiagnosis.kt`、`ui/ChatScreen.kt`、`MiaoViewModel.kt`。
- **根因**：旧规则仅覆盖路径/权限/网络等中文场景，Python `Traceback`、`ValueError: subsection not found`、`KeyError: 5` 均落入兜底 `category="未归类失败"`；未提取 filesize / dyn 地址与大小 / 缺失键 / 行号；无问题归属字段。
- **修复**：四类必命中且禁止未归类：`SECTION_OR_SUBSECTION_NOT_FOUND`（节表/子节偏移越界、文件大小与头不一致）、`DICT_KEY_OR_INDEX_MISSING`（dyn/索引缺失、`.get()` 保护）、`TOOL_RUNTIME_EXCEPTION`（其他 Traceback/运行时异常兜底）、`STATE_DESYNC_OR_ABORTED`（UI 运行中但已中断且无有效输出）；提取 `filesize/dyn/size/索引键/行号/首行`；区分 `软件自身` 与 `外部工具/环境`；严格六字段自检块；UI 展示归属 + 类别说明 + 建议；兼容解析旧自检块与反馈复制。

### B50 · 工具失败未正确归因、同参数连续失败仍原样重试空转【高 · Agent 循环，已修复 v0.6.0】
- **位置**：`MiaoViewModel.kt` 工具循环、`core/ai/ToolFailureDiagnosis.kt`。
- **根因**：失败后只追加纠偏文案仍继续原样执行；无同参数拦截与失败上限终止；诊断只看 `result.output` 忽略 `result.log` 中的 Traceback；无最终失败摘要。
- **修复**：诊断合并 output+log（剥离旧自检块）；新增 `toolSignature/shouldBlockOriginalRetry/shouldTerminateToolLoop` 纯策略；同一工具+参数连续失败 2 次后执行前拦截不再调用；连续失败上限 3 次或原样重试被阻止即终止工具循环，沿用上一次真实根因写入最终摘要（**当前状态 / 失败次数 / 最后一次根因 / 下一步可执行建议**），且不再新建下一轮空占位；其他 `turnFailed` 收尾路径也补终止摘要。

### B51 · UI 状态不同步：流式异常/结束事件丢失后仍显示「运行中」【高 · 状态同步，已修复 v0.6.0】
- **位置**：`MiaoViewModel.kt`、`core/ai/exec/ExecutionUiState.kt`、`ui/ChatScreen.kt`。
- **根因**：主循环 `try/finally` 无 `catch(Exception)`，未捕获异常导致收尾变量（turnFailed 等）未置位/异常直抛；`TurnFinished` 可重复覆盖终态且不关闭仍 RUNNING 的工具；`stopGeneration` 只清 UI 消息与 streaming，未即时收口执行中轮次/工具；异常发生在主循环前无兜底；后端结束事件丢失后无 stale 收口函数。
- **修复**：主循环补 `catch(CancellationException)`/`catch(Exception)`；外层 `CoroutineExceptionHandler` + `invokeOnCompletion`；finally 内 `try/finally` 调 `ensureTurnUiStopped`（关 RUNNING 轮次/清 streaming/pending 落错误/AutoRun 不停留 EXECUTING）；`ExecutionUiReducer.TurnFinished` 幂等并收口本轮 RUNNING/QUEUED 工具与未停思考计时；`stopGeneration` 立即同步收口；新增 `reconcileStaleTurns` 纯函数处理结束事件丢失/延迟；终止分支跳过下一轮占位。

### B52 · 重复添加相同 MCP 配置（手动 / 导入 / AI 自动）【中 · 集成，已修复 v0.6.0】
- **位置**：`core/ai/McpWorkspaceSync.kt`、`MiaoViewModel.kt`。
- **根因**：手动保存只查同名不查 URL；`merge` 只按 URL 去重，同名不同 URL 会加 `-2` 重复加入；`mcp_register` 走 `merge` 同样重复。
- **修复**：新增 `findDuplicate`（归一化 URL 或同名忽略大小写均视为相同）；`saveMcpServer` 改为同名/同地址均拒绝并 toast；`merge` 跳过重复、仅补 headers；`registerMcpFromArgs` 先判重并明确回报「已存在，未重复添加」；工作区自动/手动导入同步生效。

### B53 · 出错时思考与工具过程默认展开占满屏幕【中 · 展示，已修复 v0.6.0】
- **位置**：`core/ai/exec/ExecutionUiState.kt`。
- **根因**：`isTurnExpanded` 对 RUNNING 恒返回 true，即使本轮已有失败工具/报错仍展开整轮过程。
- **修复**：默认展开条件改为 `RUNNING && failedCallCount == 0`；出现失败调用/失败/取消轮默认折叠思考与工具过程；失败工具与报错助手仍常显标红；用户手动展开覆盖仍优先。

### 功能 · 外观新增「玻璃液态模式」（v0.6.0）
- **实现**：`MiaoStore` 持久化 `glass_liquid`；`MiaoTheme` 增加 `glassLiquid` 参数与 `MiaoPalettes.liquidOf`（背景流动感增强、玻璃表面更通透、高光描边，保持文字原高对比语义色）；新增 `core/ui/LiquidGlass.kt`（`glassSurface` / `liquidPrimaryBrush` / `liquidStrokeBrush`）；适配全局 `MiaoBackground/GlassCard/PrimaryButton/PillChip/GlassIconButton/MiaoInput/MiaoSwitch`、聊天输入区/发送键/状态胶囊；外观主题页新增开关卡；悬浮窗主题同步跟随。

### v0.6.0 验证
- 单测 **330/330** 通过（+14：ToolFailureDiagnosisTest 新增 6、AgentStateSyncTest 7、McpWorkspaceSyncTest +1；更新 ExecListBuilder/DeviceLink 适配断言）；`compileDebugKotlin`、`assembleDebug` 通过；架构检查 **205 文件 / 978 引用 / 0 违规**。
- APK：108,509,977 字节，sha256 `2b21133585fcaac82acf1e13186bbd3179548a327a40ded7ca74721939ed3e6b`；归档 `e开发产物/测试版/a沐云杪AI-v0.6.0-20270102测试版.apk`（已替换旧测试包）。
- **未真机验证**（无 adb/设备）：多行输入滚动防遮挡、无障碍跳转、真实模型连续失败终止与玻璃液态模式观感需真机复验。
