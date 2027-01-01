# 三项目 Agent Harness 源码级对比研究简报

> 研究性质：P0 只读源码核查（未修改任何被分析项目文件，未执行构建/真机测试）。
> 核查日期：2026-12-27。证据口径：**只以三份本地源码树为事实源**；文档仅作线索，历史审计仅作线索并已逐项回源码复核。
> 标注约定：【已证实】= 源码路径:行号可直接核验；【推断】= 基于已证实事实的归纳；【待确认】= 已检索但未发现实现或上游实现不在本仓；【暂无资料】= 无可用证据；⚠ 冲突 = 不同来源口径不一致。

## 路径基准（全文相对路径均以此为准）

| 简称 | 绝对路径基准 | 说明 |
|---|---|---|
| 沐云杪AI | `F:/AIzyqu/沐云杪AI` | 排除 `app/build` 等构建产物 |
| dsh-Go | `F:/AIzyqu/github项目源码/dsh-Go` | 名称含 "Go" 但**不是 Go 工程**，未发现 `go.mod` |
| 13-Qyaill | `F:/AIzyqu/AIgzqu/13-Qyaill` | 源码工作树位于 `f源码/13-Qyaill源码工作树/`，故本文路径均带此前缀 |

---

## 一、三项目概览与技术栈定位

| 维度 | 沐云杪AI | dsh-Go | 13-Qyaill（Aiqyll） |
|---|---|---|---|
| 版本【已证实】 | `versionCode = 104` / `versionName = "0.2.03"`（`app/build.gradle.kts:19-20`） | `version: 2.1.2+1`（`app/pubspec.yaml:23`）；上游引擎锁 `@deepseek-ai/dsh@0.3.0-rc.2`（`runtime/locks/dsh-0.3.0-rc.2/package.json:3`） | `gitVersionName() = "2.22"`（`f源码/13-Qyaill源码工作树/app/build.gradle.kts:52`） |
| 技术栈【已证实】 | Kotlin 2.1.20 + Compose，单模块 Gradle；minSdk 26 / targetSdk 36；DataStore JSON 单文件，无 DI、无数据库（`README.md:56,27`；`app/build.gradle.kts:14-20`） | Flutter/Dart + Node.js/TypeScript 运行时；Android(Kotlin PRoot/direct) · iOS(Swift NodeMobile) · OHOS(ArkTS Node)；riverpod + sqlite3（`AGENTS.md:3`；`docs/architecture.md:62-72`） | Kotlin + Compose + Hilt + Room（含 61 个 SQL 迁移），3 模块（`:app` `:terminal-emulator` `:terminal-view`）；targetSdk 锁 28（`f源码/13-Qyaill源码工作树/app/build.gradle.kts:105-113`；`AGENTS.md` 项目信息） |
| 许可证【已证实】 | GPL-3.0（`LICENSE:1-3`） | AGPL-3.0（`LICENSE:1-3`） | GPL-3.0（`f源码/13-Qyaill源码工作树/LICENSE:1-3`） |
| 产品定位【已证实】 | 个人 AI 笔记/待办/多云端对话 + 手机端 Alpine PRoot 开发环境与手机控制（`README.md:3,17-19`） | 多平台 AI Harness：外部 Agent 主机（Claude/Codex/ACP）+ 上游 DSH 引擎 + 原生插件协议 + 插件市场（`docs/architecture.md:15-60`） | 全功能 Android AI 编程助手：工具权限引擎、多容器/SSH、Git、备份、MCP、技能、设备访问（`AGENTS.md` 项目信息、`d开发文档/README.md`） |
| ReAct 循环归属【已证实】 | 自研：`MiaoViewModel.kt` 内 `while(true)` 循环 | 双轨：自有对话走上游 `@deepseek-ai/dsh-agent-loop`（补丁在 `runtime/patches/dsh-agent-loop.diff`）；外部 Agent 走 `runtime/agent-host` 管理 Claude/Codex/ACP 进程（实现在 vendored `agent-backends.mjs`，`runtime/agent-host/lib/vendor/agent-backends/manifest.json:4-7`） | 自研：`StatefulAgentWorkflow.kt` 状态机 reducer |
| 与沐云杪的谱系关系【已证实】 | `NativeToolCatalog.kt:2-4` 明确标注参考 Aiqyll V2.22；PRoot 二进制与 Alpine rootfs 资产移植自 Aiqyll（`core/dev/LinuxEnv.kt:21`）；`README.md:4` 声明多供应商协议参考 Aiqyll、动效参考 dsh-Go | 独立谱系，仅作横向对标 | 沐云杪的直接上游血统来源之一，故大量设计可直接溯源 |

⚠ 冲突（版本口径）：沐云杪 `README.md:6` 写 `v0.1.76`，而 `app/build.gradle.kts:20` 为 `0.2.03`，`docs/待开发.md:13` 已出现 v0.2.03 真机验收项；以 `build.gradle.kts` 为准，README 版本信息滞后。

---

## 二、七维度总览对照表

| 维度 | 沐云杪AI | dsh-Go | 13-Qyaill |
|---|---|---|---|
| 1 工具调用 | 原生 function calling（OpenAI/Responses/Anthropic/Gemini）+ 文本 `<<<DEV_CALL>>>` 回退；31 内置工具 + 外部 MCP 原生化；顺序执行 | 上游 DSH 工具注册表 + MCP；iOS 侧 catalog JSON 精确 schema + 校验器；工具调用由上游引擎与后端处理 | 原生 function calling；`AgentTool` 抽象 + `ToolRegistry` 动态注册；MCP 工具适配为 `AgentTool`；同批并行 + 同路径互斥 |
| 2 代码执行 | `LinuxEnv.run` PRoot Alpine 单容器；`env_call`/`run`/`device_shell`；超时/进程树回收/有界输出 | 上游 `dsh-tool-bash` + `dsh-bash-sandbox` + `exec-hosts`（SSH 执行主机）；Android PRoot/direct/tawcroot；iOS/OHOS 独立沙箱 | `CommandEngine` 抽象（本地 PRoot / 远程 SSH）+ `DelegatingCommandEngine`；`Bash`/`terminal` 工具；有界输出与独立看门狗 |
| 3 代码解释器 | 无会话式解释器；仅 Rhino JS 一次性 `js_run`（ClassShutter 禁 Java 桥） | 上游 `dsh-tool-bash-persistent` / `dsh-tool-pwsh-persistent` + `runtime/bridge/dsh-go-bridge/lib/terminals/*` 常驻终端；PTY 会话 | 有：`TerminalSessionTool`（`start/send/key/read/close` + `notify` 唤醒 AI），PTY 常驻会话；无独立 Python REPL |
| 4 沙盒 | PRoot 伪 root，非安全沙箱；`/sdcard` 可写绑定；无 cgroup/资源配额；有路径范围、高危确认、下载哈希、Java 桥关闭 | 分层沙箱：`runtime/direct/policy-provider.mjs` + 上游 `dsh-sandbox-policy` / `dsh-bash-sandbox`；iOS 虚拟 FS Proxy + `bound_admission.c` 原生路径准入 + 根盘写授权；插件效果白名单 | PRoot 默认不绑 `/sdcard`；多 `ContainerProfile` + `extraBindings`；`ToolPermissionPolicyEngine` 规则引擎（DENY/ASK/ALLOW、灾难性 rm 拦截、可记忆前缀）；仍非内核级安全沙箱 |
| 5 程序化工具调用 | 未发现实现（已检索关键词 `ptc/programmatic/orchestrat/workflow`）；`js_run` 无工具桥 | 有：上游 `@deepseek-ai/dsh-tool-registry-ptc`、`dsh-tool-workflow`、`dsh-tool-jobs`、`dsh-tool-ralph`（锁清单 + 补丁证实）；详见 §3.5 | 未发现显式 PTC；有脚本化批量调用（Bash + 内置 `reverse-engineering/re.sh` 八子命令技能） |
| 6 底层 Action Interface | 无统一抽象：`DevCall` + `DevToolResult` 数据类 + `ToolRegistry.execute` 巨型 `when` 分发 | 多层契约：原生插件 `package.json dshGo` manifest + `ctx.dshGo` + 效果白名单；MCP `createMcpToolDefinition`；上游 `dsh-tools` 工具契约 | 有统一抽象：`AgentTool` 基类 + `ToolCapability` + `StreamingAgentTool` + `ToolResult` 密封类 + `AgentTool/toJsonSchema()` |
| 7 ReAct 循环 | `MiaoViewModel.kt` 内嵌 `while(true)`；无步数/墙钟上限；截断续写 ≤12、协议轮 ≤120；工具结果结构化投影 + 确定性摘要 | 上游 `dsh-agent-loop` + `dsh-compaction` 等；外部 Agent Hub 管会话/审批/取消/历史接缝 | `StatefulAgentWorkflow` reducer 状态机（`AgentSessionState`/`AgentAction`/`AgentSideEffect`）；压缩阈值 75%；无迭代步数硬上限 |

---

## 三、逐维度详述

### 3.1 工具调用（Tool Calling / function calling）

#### 沐云杪AI【已证实】

- **定义与注册**：`core/dev/DevSandbox.kt:62-95` 以 `val tools: List<Pair<String, String>>` 声明 32 个内置工具白名单（名称 + 中文描述），无对象化注册接口。`core/ai/NativeToolCatalog.kt:28` 单例 `NativeToolCatalog` 遍历 `DevSandbox.tools` 生成 `ToolDefinition(name, description, parameters: JSONObject)`（`core/ai/CloudProtocols.kt:36-40`）；`schemaOf(name)`（`NativeToolCatalog.kt:89-212`）用私有 `SchemaBuilder`（`:66-87`）按工具名硬编码 JSON Schema（仅 string/integer/boolean/array of string，无嵌套 object）；`builtinDescriptions`（`:31-64`）提供精简描述。外部 MCP 工具复用 `McpServer.tools` 缓存，映射名 `mcp__<server>__<tool>`（`NativeToolCatalog.kt:220-224`），`buildDefinitions(servers)`（`:227-249`）尾部追加并保持固定顺序以命中 Prompt Cache。
- **协议下发**：`MiaoViewModel.kt:3679` `val nativeTools = NativeToolCatalog.buildDefinitions(state.mcpServers)` → `:3787` `CloudChatService.stream(requestCfg, system, turns, nativeTools)` → `core/ai/CloudChatService.kt:84` `codec.chatRequest(attemptConfig, system, turns, tools)`。四套序列化器：`openAiChatTools`（`CloudProtocols.kt:415-429`，`tools=[{type:function,function:{name,description,parameters}}]` + `tool_choice="auto"` `:620-622`）、`openAiResponsesTools`（`:432-442`，扁平 + `tool_choice="auto"` `:561-563`）、`anthropicTools`（`:445-456`，`input_schema`，最后一个工具加 `cache_control ephemeral`）、`geminiTools`（`:459-470`，`functionDeclarations`）。工具请求体完整支持多 Key 轮换（`CloudChatService.kt:82-84`）。
- **流式聚合与参数解析**：`StreamState`（`CloudProtocols.kt:77-123`）含 `toolAccs: LinkedHashMap<Int, ToolCallAcc>`、`namedToolAccs: LinkedHashMap<String, ToolCallAcc>`、`toolCallsFlushed`；`ToolCallAcc`（`:43-61`）累积分片 arguments；`takeToolCalls(prefix)`（`:109-122`）按 index 排序一次性吐出 `ChatChunk.ToolCall(id, name, arguments)` 并清空；`ProtocolCodec.endChunks(state)`（`:149`）兜底无结束帧时抽取工具调用；`MiaoViewModel.kt:3860-3862` 收集到 `pendingNativeCalls`。三家解码入口：OpenAI `:826-855`、Anthropic `:1082/1114/1136`、Gemini `:1300/1317/1329`。参数解析 `NativeToolCatalog.parseArguments(raw)`（`:264-270`）用 `JSONObject` 解析，失败剥 ```json 围栏，再失败回退空对象——**无字段级 schema 校验**，校验下沉到各工具实现（如 `DevSandbox.kt:1114-1119` 检查 `path`/`content` 必填）。
- **分发与结果回传**：`MiaoViewModel.kt:3994-4004` 合并 `nativeDevCalls + textCalls`（`DevSandbox.parseCalls(rawFinal)` 支持 `<<<DEV_CALL>>>`、`<tool_call>`、`<invoke>`、`<BUILTIN_ENV_CALL>`、裸 JSON，`DevSandbox.kt:98-125`）；`:4025` **顺序（非并行）**逐个执行；`:4140` `executeDevCall(cfg, devCall, convId, onOutput)` → `MiaoViewModel.kt:4823-4987`：先 `NativeToolCatalog.resolveMcp` 路由外部 MCP（`:4832-4858`），再计划模式黑名单（`:4860-4871`），再 `awaitApproval`（`:4873`），再 `browse`/`subagent`/`ToolRegistry.execute`（`:4880-4946`）。`ToolRegistry.execute`（`core/dev/ToolRegistry.kt:271-312`）做别名归一（`aliases` `:51-103`、`canonical` `:180-184`）、LegacyMcpBridge 兼容翻译、`BuildScriptGuard.rejectDirectGradle`（`BuildScriptGuard.kt:15-28`）、`preflight`（`ToolRegistry.kt:223-268`）、`DevSandbox.execute`（`DevSandbox.kt:1085`）、确定性输出压缩 `ToolOutputCondenser.project`（`ToolRegistry.kt:306`；`core/ai/ToolOutputCondenser.kt:132-148`）。结果通过 `NativeToolResults.toTransportJson` / `modelText`（`NativeToolCatalog.kt:293-327`）生成 `{"status":"success","data":{...}}` / `{"status":"error","code":...}` 与写文件单行确认投影，连同 `toolCallId` 落入 `ChatMessage`（`MiaoViewModel.kt:4231-4246`），并在 `buildTurns`（`:5084-5091`）回放为 `ChatTurn("tool", body, toolCallId=..., toolName=...)`。最近 2 条工具结果完整保留，更早折叠（`MiaoViewModel.kt:5074,5104-5110`）。
- **确认闸门**：`core/dev/ToolPolicy.kt:47-53` 硬编码 `ALWAYS_CONFIRM`（10 个高危工具）与 `DEVICE_UI_CONFIRM`（8 个动作）；`AskMode`（`:19-44`）三档 RISK/ALL/NONE；`needsApproval`（`:67-72`）；`awaitApproval`（`MiaoViewModel.kt:711-740`）用 `CompletableDeferred<Boolean>` 挂起，UI 弹窗在 `ui/ChatScreen.kt:821-823`，回传 `resolveApproval`（`MiaoViewModel.kt:612`）。外部 MCP 一律 `force = true`（`MiaoViewModel.kt:4833,4299`）。项目根外路径 `outside_workspace` 需二次确认后单次放行（`MiaoViewModel.kt:4947-4973`；`core/dev/ProjectWorkspace.kt:73-97`）。
- **MCP 客户端**：`core/ai/McpService.kt:148-175` 支持 `tools/list` 的 `nextCursor` 分页（≤20 页）；`:214-251` 协程取消联动 `invokeOnCompletion { reqCall.cancel() }`；`:177-186` `tools/call` 展平 text/image/resource；仅 Streamable HTTP/SSE，无 OAuth/stdio（`docs/待开发.md:33`）。

#### dsh-Go【已证实 + 部分待确认】

- **工具定义与注册（本仓可见部分）**：iOS 侧采用声明式 catalog：`runtime/ios/phone/catalog.json:1` 一列 13 个手机工具（`apps/open/intent/notify/clipboard/screen/collect/tap/type/scroll/key/tap_xy/handoff`），每个含完整 JSON Schema（`additionalProperties:false`）；`runtime/ios/browser/catalog.json`、`runtime/ios/system/catalog.json` 同理。`runtime/ios/phone/plugin.mjs:23-54` 在 `apply(ctx, config)` 中校验 catalog 的 SHA-256（`:10,28`），对每个工具调用 `ctx.tools.register(createMcpToolDefinition(ctx, { name: 'mcp__phone__'+tool.name, rawName, description, inputSchema, call }))`（`:49-53`）；浏览器与系统工具同理（`:55-72`）。Agent 互通工具 `PEER_TOOLS` 在 `runtime/agent-host/lib/agents/peer-tools.js:8-85` 以 MCP 兼容 `inputSchema` 声明（`peers/send/wait/read/work`）。
- **参数校验与分发**：`runtime/ios/phone/actions.mjs:17-71` `actionFor(name, args)` 按名分发并做严格边界校验（UTF-8 字节上限、URL 协议白名单、电话号码正则、iOS 能力降级抛 `ERR_IOS_PHONE_UNSUPPORTED`），`:75-79` `runner()` 额外限制序列化参数 ≤16384 字节；`runtime/ios/phone/bridge.mjs` 承载实际 IPC；`runtime/ios/phone/plugin.mjs:14-21` `systemAnswer()` 将系统返回标注 `trust: 'untrusted-native-content'`，防结果注入。
- **上游工具链（本仓以锁清单 + 补丁形式存在，实现细节【待确认】）**：`runtime/locks/dsh-0.3.0-rc.2/package-lock.json` 锁定 `@deepseek-ai/dsh-tools`、`dsh-tool-registry-native`、`dsh-tool-registry-ptc`、`dsh-tool-fs`、`dsh-tool-fs-search`、`dsh-tool-bash`、`dsh-tool-terminal`、`dsh-tool-workflow`、`dsh-tool-jobs`、`dsh-tool-subagent`、`dsh-tool-web`、`dsh-tool-skill` 等；`runtime/patches/dsh-tools.diff:1-8` 涉及 JSON Schema 类型与工具调用归因补丁。原生插件侧：`runtime/bridge/dsh-go-bridge/lib/native/manifest.js:41` `parseManifest(pkgJson, pkgDir)` 校验 `package.json` 的 `dshGo` 清单，`:29-43` `insidePackage()` 做路径逃逸检测；`docs/design/native-plugins-protocol.md:41-133` 定义 manifest 与 surface；`docs/plugins/actions.md:11-24` 定义 8 种效果白名单及「永远不开放」清单（`:119-121`）。
- **外部 Agent 与工具**：`docs/design/bridge-contract.md:554-566` 规定 `mcpServers`、`skills`、`subagents`、`instructionFiles` 清单；`docs/design/multi-backend-agents.md:43-57` 规定 `ask_dsh` 借出 stdio MCP 服务（默认等待 150 秒、分次续等、原 cursor 复用）；`runtime/agent-host/lib/agents/dsh-ask-mcp.js`、`runtime/bridge/dsh-go-bridge/lib/agents/dsh-ask.js` 为对应实现。

#### 13-Qyaill【已证实】

- **定义与注册**：`f源码/13-Qyaill源码工作树/app/src/main/java/com/aiqyll/feature/agent/domain/tool/AgentTool.kt:113-124` 抽象基类：`name` / `description` / `parameters: Map<String, ToolParameter>` / `permissionPolicy` / `capabilities` / `effectiveCapabilities(args)` / `execute(args)`；`toJsonSchema()`（`:275-292`）生成 JSON Schema；`StreamingAgentTool`（`:308-318`）定义 `executeStream(...): Flow<ToolStreamEvent>`。`ToolRegistry.kt:7-41` 用 `@Singleton` + `Collections.synchronizedMap(LinkedHashMap<String, AgentTool>())` 保序注册（`:10`，注释说明为命中隐式前缀缓存），提供 `register/getTool/unregister/getAvailableTools`。`di/AgentModule.kt:356-411` 集中注册 25 个内置工具（`readFile`、`writeFile`、`editFile`、`Bash`、`Shizuku`、`root`、`terminal`、`browser`、`task`、`planMode`、`memory`、`loadSkill` 等）。
- **MCP 动态注册**：`feature/agent/domain/mcp/McpManager.kt:170-179` 把远端工具包装为 `McpTool(client, descriptor)` 并 `toolRegistry.register(tool.name, tool)`；`:321,329` 断连/重载时 `unregister`。`McpTool.kt:29-85` 覆写 `toJsonSchema()` 透传 server 原始 `inputSchema`，命名空间 `mcp__server__tool`（`buildNamespacedName` `:42-49`，超 64 字符 SHA-1 截断），`permissionPolicy = ASK`（`:71`）、`capabilities = {EXTERNAL_TOOL}`（`:68`）。
- **协议下发与聚合**：`feature/agent/domain/provider/AIProvider.kt:123-215` `AIProvider.complete/stream` 接收 `tools: List<AgentTool>`；`OpenAIAdapter.kt:101,293` 调用 `tool.toJsonSchema()`，`:200-201` 写 `tools`/`tool_choice="auto"`，`:425-429` 聚合 `delta.tool_calls`。`AgentTool.kt:16-49` `ToolResult` 密封类（`Success/Error/Partial`）与 `toTransportString()`（`:47-49`，`classDiscriminator = "status"`）；`ModelProjection.kt:21-59` 对 `editFile`/`writeFile` 成功结果生成精简投影，`StatefulAgentWorkflow.kt:524` 把 `modelResult` 附到 `ToolResultMessage`。
- **分发、并行与权限**：`StatefulAgentWorkflow.kt:431-440` 本批 `toolCalls` 全部进入待权限队列逐个弹窗；`:817-854` 全批批准后 `coroutineScope { async { ... } }` **并行执行**，同路径用 `Mutex`（`:835,848-850`）串行化以防读-改-写覆盖；`:858-893` 按原始顺序组装 `ToolBatchResult`；用户拒绝任一个则整批取消并补齐所有 `tool` 响应（`:460-490`）。权限评估 `requestPermissionIfNeeded`（`:1476-1536`）先过 `ToolPermissionPolicyEngine.evaluate`（`feature/agent/domain/permission/ToolPermissionPolicyEngine.kt:127-139`），再 `ToolPermissionManager.awaitApproval`（`feature/agent/domain/tool/ToolPermissionManager.kt:42-56`）。批量并行直接由 `ToolRegistry.getTool(name)` 分发（`:839`）。

---

### 3.2 代码执行（Code Execution）

#### 沐云杪AI【已证实】

- **入口**：`core/dev/DevSandbox.kt:1569-1591` `env_call`（`name` 缺省按 `command` 默认 `lite`，`:1574`；`timeout_sec` clamp 30..1800 由 `DevEnvironment.call` 处理，`DevEnvironment.kt:1979`）→ `DevEnvironment.call`（`DevEnvironment.kt:1917-2060`）→ `LinuxEnv.run`；`DevSandbox.kt:1614-1632` `device_shell` 走 `PrivilegedShell.run`（`core/device/PrivilegedShell.kt:14-50`，auto=Root 优先否则 Shizuku，超时默认 25s、clamp 1..120s）；`DevSandbox.kt:1394` `run` 处理基础命令或路径预览。
- **运行时与工作目录**：`LinuxEnv.kt:28-32` 内置 Alpine 3.21.3 minirootfs（arm64/x86_64 资产），PRoot 5 件套来自 `nativeLibraryDir`（`:267,387-389`，`app/build.gradle.kts:38` `useLegacyPackaging = true`）。`LinuxEnv.run`（`:372-457`）argv：`libproot.so -r <rootfs> -b /dev -b /proc -b /sys -b /system -0 --link2symlink --kill-on-exit`，绑定共享存储到 `/sdcard`（`:409-414`）、`Mychangwu` 到 `/root/workspace`（`:417-419`）、`MuyunData/环境` 到 `/root/env`（`:421-425`），默认 `-w /root/workspace`，shell 优先 `/bin/bash` 否则 `/bin/sh`（`:362`），`stdin=/dev/null`（`:440`），`stderr` 合并 stdout（`:438`）。session 级工作目录由 `ProjectScope`（`core/dev/ProjectWorkspace.kt:11-29`）+ `ProjectWorkspace.resolve`（`:73-97`）约束，根外绝对路径需确认（`MiaoViewModel.kt:4947-4973`）。
- **超时与输出采集**：`LinuxEnv.kt:525` deadline；`:468-496` `/proc/<pid>/task/<tid>/children` 递归收集后代，先 `Os.kill(SIGTERM)`、250ms 宽限后 `SIGKILL`；`BoundedLineReader` 单行上限 16,384 字符（`core/dev/BoundedStream.kt:11,15-64`），`BoundedOutput` 头 16,000 + 尾 24,000 字符分块队列滑动（`:70-129`）；`MiaoViewModel.kt:4080-4136` 工具行实时输出尾（900 字）+ 500ms 进度协程回传 `DevEnvironment.progress`；最终 `ToolOutputCondenser.project`（`ToolOutputCondenser.kt:132-148`）与 `head 1200 + tail 4800` 裁剪（`MiaoViewModel.kt:4219-4220`）。
- **工程硬约束**：`BuildScriptGuard.rejectDirectGradle`（`BuildScriptGuard.kt:15-28`）禁止 Agent 直接拼 `gradle/gradlew assemble/build` 命令，强制走项目内 `build.sh`；`apk_build` 内置离线 aapt2+javac+d8+zipalign+apksigner 产出 APK（`DevSandbox.kt:85,1738`）。

#### dsh-Go【已证实 + 部分待确认】

- **Android**：PRoot / direct / tawcroot 运行 Ubuntu rootfs + Node（`docs/architecture.md:67`；`runtime/build-runtime.sh`）；`runtime/direct/processes.mjs:11-45` `createCommands(config, paths)` 规划 direct `child_process`/`node-pty` 调用并做 guest/host 环境变量路径转换，`runtime/direct/fs-provider.mjs:6-26` 将容器路径映射到宿主 direct 文件系统、越界拒绝（`:13-16`）。
- **执行主机抽象**：`runtime/bridge/dsh-go-bridge/lib/exec-hosts/subprocess.js:60-140` `createAppSshSubprocessPlugin` 严格白名单化 SSH 子进程 argv（仅 `app-ssh`/`app-keygen` 固定参数形态），把实际命令转交 App 侧 SSH 通道，`collected(limit)`（`:27-43`）只保留尾部有界字节且按 UTF-8 边界切分；`docs/design/bridge-contract.md:191-215` 定义执行主机错误码与 `open/opened/status` 协议。
- **上游执行工具**：锁清单含 `dsh-tool-bash`、`dsh-tool-bash-persistent`、`dsh-tool-terminal`、`dsh-tool-exec-host`、`dsh-bash-sandbox`、`dsh-sandbox-local`；默认超时/资源配额的具体数值【待确认】（上游包不在本仓）。
- **iOS/OHOS**：`runtime/ios/guest/{virtual-filesystem,root-grants,route}.mjs`、`runtime/ios/guest/native/bound_admission.c`；OHOS 虚拟进程（`runtime/ohos/process/`），见 §3.4。

#### 13-Qyaill【已证实】

- **抽象与实现**：`feature/agent/domain/container/CommandEngine.kt:37-132` 定义 `runCommandStream/runCommandSync/runCommandSyncWithExit/runCommandSyncUnbounded/runCommandSyncIfReady/isContainerInstalled/isProvisioned/defaultShell/notReadyHint/ensureInstalled`；默认 `DEFAULT_TIMEOUT_MS = 120_000`、`MAX_TIMEOUT_MS = 1_800_000`（`:127-130`）；`DelegatingCommandEngine.kt` 按执行模式转发本地 PRoot 或远程 SSH；`RemoteSshEngine.kt` 为 SSH 后端。
- **工具入口**：`feature/agent/domain/tool/container/ExecuteCommandTool.kt:55-84` `name="Bash"`，`permissionPolicy=ASK`，`capabilities={EXECUTE_COMMANDS}`，`DEFAULT_TIMEOUT_SECONDS=120`、`MAX_TIMEOUT_SECONDS=1800`，`elevate` 参数（`:73-79`）用于一次性提权重试；`:104-160` 同步与流式执行（`executeStream` 实现 `StreamingAgentTool`）。`feature/agent/domain/tool/container/BackgroundTerminalTools.kt:51-150` 长驻终端工具。
- **PRoot 与输出**：`LinuxContainerEngine.kt:763-862` `buildProotInvocation`：标准绑定 `/dev /proc /sys /system -0 --kill-on-exit`，工作区绑 `/root/workspace`，`~/.aiqyll` 绑 `/root/.aiqyll`（`:810-812`），`DEFAULT_PROOT_ARGS` 经 profile 注入 `--link2symlink`（`ContainerProfile.kt:46,54`）；`LinuxContainerEngine.kt:152-158` 超时常量与 `TIMEOUT_KILL_GRACE_MS=200`；`:395-451` 独立 watchdog scope + `BoundedOutput`（头尾各 2 万字符，源码注释 `:79-80`）；`:466-488` git 凭据弹窗在途时 watchdog 暂缓（绝对上限 30 分钟）；命令日志脱敏 `sanitizeCommandForLog`（`CommandEngine.kt:138-154`）。`core/util/BoundedLineReader.kt`、`domain/container/BoundedOutput.kt` 为限幅实现。

---

### 3.3 代码解释器（Code Interpreter：会话式/有状态解释器、状态持久化、包/依赖管理）

#### 沐云杪AI【已证实：无会话式解释器】

- **Rhino JS 一次性执行**：`core/dev/JsRuntime.kt:14-94` `fun run(code: String, timeoutMs: Long = 8000L): Result`，`timeoutMs` clamp 500..60000（`:49`），`optimizationLevel = -1` 解释模式（`:54`），`ContextFactory.observeInstructionCount` 每 4000 条指令检查 deadline（`:22-29`）；`ClassShutter { false }` + `initSafeStandardObjects()`（`:59-60`）彻底关闭 Java 桥（2026-12-19 审计问题 3 已修复）。`PRELUDE`（`:34-46`）仅提供 `print`/`console.*` 与 `__muyun_out`；**每次 `run()` 新建 scope、无跨调用变量持久化、无工具调用桥、无 npm/包管理**。调用口为 `DevSandbox.kt:1707` `js_run`，高危需确认（`ToolPolicy.kt:47-50`）。
- **容器侧依赖管理**：`DevEnvironment.kt:374-620` 5 套内置环境（`lite/reverse/compile/quick/android`）通过容器内 `apk`/`curl`/`sdkmanager` 脚本安装；`installFromUrl`（`:1307-1510`）仅 HTTPS（`:1320`）+ 强制 SHA-256 校验（`:1472-1485`），失败删除且不赋可执行权限；`isCharging`（`:918`）+ 未计量 WiFi 门控（`:956`）；`EnvRecord`（`:61-83`）持久化于 `MuyunData/环境/manifest.json`。
- **会话状态持久化**：`MiaoStore.kt`（DataStore JSON）保存会话与消息；容器内无持久解释器会话（终端页 `ui/TerminalScreen.kt` 每次通过 `LinuxEnv.run` 起新 PRoot 进程，无 PTY）。沐云杪 `docs/Aiqyll沙箱对比与优化.md:113` 明确「未采用 PTY 交互终端 / 后台常驻终端标签」。

#### dsh-Go【已证实 + 部分待确认】

- **有状态解释器/终端**：上游锁清单含 `dsh-tool-bash-persistent`、`dsh-tool-pwsh-persistent`、`dsh-terminal`、`dsh-terminal-bash`、`dsh-tool-jobs`；本仓桥接侧 `runtime/bridge/dsh-go-bridge/lib/terminals/{engine,host-manager,mount,remote}.js` 提供终端桥接，`runtime/ios/guest/route.mjs:1-20` 对 guest shell 命令做 AST 路由与静态规划，`runtime/ios/process/worker-env.mjs` 提供进程环境。**具体 PTY 会话持久化格式与恢复策略【待确认】**（上游实现不在本仓）。
- **依赖管理**：上游 `dsh-tool-workspace-dependencies`、`dsh-skill-filesystem`（`runtime/direct/skills-provider.mjs:5-41` 继承原生 `FileSystemSkillProvider` 并监听 `fs/observed` 刷新）；插件包管理见 `runtime/agent-host/lib/agents/package-install.js:1-188`（`installPackages` 供 Claude Agent SDK 按需安装）与 `app/lib/state/plugins/plugin_install_queue.dart:1-504`。

#### 13-Qyaill【已证实】

- **有状态后台终端**：`feature/agent/domain/tool/container/BackgroundTerminalTools.kt:39-50,51-150` `TerminalSessionTool` 合并 `run_background_command`/`send_terminal_input`/`read_terminal_output` 为 `start/send/key/read/close`；`start` 启动常驻 PTY 标签并立即返回 `tab_id`，`notify=true` 时命令退出由 `AgentNotificationCenter` 主动唤醒 AI（`StatefulAgentWorkflow.kt:895-904`）；`key` 支持 `ctrl+c/d/z/l/u/w`、`esc`、`tab`、方向键（`:410-434`）；`read` 省略 `tab_id` 列出所有标签（`:446-463`）；`executeStream` 支持实时输出增量（`:243-331`）。
- **终端仿真与持久化**：`terminal-emulator/src/main/java/com/termux/terminal/TerminalSession.java`、`SubprocessBackend.java`、`terminal-view/src/main/java/com/termux/view/TerminalView.java` 提供真实 PTY 终端仿真。
- **包/依赖管理**：容器 `provision.sh` + `env-common.sh` + `lib/scenarios/{python,node,java,go,rust,android,flutter,php,base,common}.sh`（`app/src/main/assets/aiqyll/`）提供场景化安装；`feature/agent/domain/env/EnvRegistry.kt:75-444` 以 `~/.aiqyll/env-registry.json` 为清单真源，`probeAndMerge`（`:387`）探测、`requestRefreshIfInstalled`（`:253-261`）在安装类命令后 6s 节流后台重扫；`EnvCatalog.kt:9-123` 定义 `EnvKind`/`EnvStatus`/用途词典；`EnvRegistry.deleteManaged`（`:357`）只允许删 `~/.aiqyll/tools` 下的内容，其余仅「移除登记」。
- **技能自带脚本状态**：`app/src/main/assets/skills/reverse-engineering/re.sh`（check/info/entry/manifest/unpack/java/build/sign/verify 八子命令，见 `AGENTS.md` 永久事实）随技能安装到 `~/.aiqyll/skills/reverse-engineering/`，由 `BuiltinSkillInstaller` 清单制维护。

---

### 3.4 沙盒（Sandbox）

#### 沐云杪AI【已证实】

- **隔离机制**：PRoot 用户态伪 root（`LinuxEnv.kt:394-434`），**不是内核级安全沙箱**。默认挂载 `/dev /proc /sys /system` + `/sdcard`（**可写**，`:409-414`）+ `/root/workspace` + `/root/env`；`--link2symlink` 规避 Android SELinux 硬链接限制（`:402-405`）；`--kill-on-exit` 回收后代。
- **资源配额**：未发现 cgroup/内存/CPU/网络配额实现（已检索 `LinuxEnv.kt`、`DevEnvironment.kt`、`DevSandbox.kt` 全量方法名与关键词 `quota/cgroup/memory limit`）；仅有超时（`LinuxEnv.kt:525`）、输出限幅（`BoundedStream.kt:11,70-73`）、有界队列背压（512 容量，`docs/Aiqyll沙箱对比与优化.md:89`）、网页抓取长度限制（`MiaoViewModel.kt:4896-4909` 单轮 ≤3 次、正文 ≤3500 字）。
- **文件/网络访问控制**：会话项目根（`ProjectWorkspace.kt:73-97`）+ 根外确认；`SecretBox` 加密密钥（`core/data/SecretBox.kt:18-60`）与 `allowBackup=false`/`networkSecurityConfig`（`AndroidManifest.xml:38,46`）；`DevEnvironment.installFromUrl` 仅 HTTPS + SHA-256（`DevEnvironment.kt:1320,1472-1485`）；`JsRuntime` 禁 Java 桥（`JsRuntime.kt:59-60`）；`ToolPolicy` 高危确认（`:47-72`）。**但容器内 `/sdcard` 整体可写**，共享存储无细粒度白名单；旧审计问题 11（PRoot 非沙箱）在源码中仍成立。

#### dsh-Go【已证实 + 部分待确认】

- **多层隔离**：
  - Android：`runtime/direct/policy-provider.mjs:1-27` 继承上游 `@deepseek-ai/dsh-sandbox-policy` 的 `SandboxPolicyService`，将 guest 路径映射到宿主路径；`runtime/direct/fs-provider.mjs:6-26` 对需要兼容启动的路径抛 `FS_IO_ERROR`；锁清单含 `dsh-sandbox`、`dsh-sandbox-local`、`dsh-bash-sandbox`、`dsh-fs-sandbox`、`dsh-sandbox-policy-git`、`dsh-sandbox-windows-acl`（**上游具体策略细节【待确认】**）。
  - iOS guest：`runtime/ios/guest/virtual-filesystem.mjs:7-60` 用 `MountableFs`/`ReadWriteFs` 构建虚拟 FS，Proxy 拦截所有读写方法，仅允许挂载根与临时目录，`read-only` 模式拒绝变更方法（`:31,40-42`），单文件/拷贝上限 64 MiB（`:15-16`）；`runtime/ios/guest/native/bound_admission.c:1-80` 原生路径规范化与 `..`/符号链接拦截；`runtime/ios/guest/root-grants.mjs:9-79` 以 inode/dev 身份 + 一次性 token + 每次 approval 约束 Linux 系统盘写权限（三态 `read-only`/`workspace-write`/`danger-full-access`）。
  - 插件边界：`docs/design/native-plugins-protocol.md:498` 与 `docs/plugins/actions.md:119-121` **永不开放**审批工具调用、改权限、手机操控、装卸插件、读凭据；`docs/plugins/capabilities.md:29` 插件代码不在 App 进程执行；`runtime/bridge/dsh-go-bridge/lib/native/limits.js` 与 `capabilities.js:13-23` 定义字节/频率/并发预算，连续 5 次违规降级（`native-plugins-protocol.md:507`）。
  - 手机操控最终审批门：`app/android/app/src/main/kotlin/io/github/ccch1mneyyy/dsh_app/phone/SafetyGate.kt:207`；按应用规则 `deny`/`confirmEachStep`/`normal`（`app/lib/ui/phone/app_rules_page.dart:19-31,243-244`）；密码/验证码/支付框默认拒绝并 `handoff`（`runtime/ios/phone/catalog.json:1` 中 `type` 描述、`runtime/ios/phone/actions.mjs:73-74`）。
- **资源配额**：`runtime/ios/guest/root-grants.mjs:37-46` 显式三态策略；`runtime/ios/guest/virtual-filesystem.mjs:15-16` 64 MiB；`runtime/bridge/dsh-go-bridge/lib/native/capabilities.js:13-23` 插件文件与能力预算；`runtime/bridge/dsh-go-bridge/lib/native/manifest.js:29-43` `insidePackage` 防路径穿越；上游容器 cgroup 配额【待确认】。

#### 13-Qyaill【已证实】

- **隔离机制**：`LinuxContainerEngine.kt:784-822` PRoot 标准绑定 + 工作区 + `~/.aiqyll`，**默认不绑定 `/sdcard`**（共享存储需用户通过 `ContainerProfile.extraBindings` 手动添加，`ContainerProfile.kt:23-24`）；`ContainerProfile`（`:17-34`）支持自定义 rootfs（Asset/LocalFile/RemoteSsh）、额外 `-b` 与 `extraArgs`、`DEFAULT_PROOT_ARGS = ["--link2symlink","--kill-on-exit"]`（`:46`）；`ContainerInstaller.kt` 解压防 zip-slip、`NOFOLLOW_LINKS` 安全删除（见 `沐云杪AI/docs/Aiqyll沙箱对比与优化.md:46` 及 `AGENTS.md`）。
- **危险命令拦截**：`ToolPermissionPolicyEngine.kt:96-124` 内置根目录/通配符/家目录/工作区根/系统关键目录删除保护与不可静态判定破坏性命令保守拦截；`:15-32` 评估顺序（DENY > 不可静态判定 ASK > 内置白名单 ALLOW > 记忆 ALLOW > ASK），`Shizuku`/`root` 一律 ASK 不可记忆（`:24-25,42-52`）；`BuiltInSafeCommands.kt` 白名单；`ShellCommandParser.kt` 分段解析。
- **资源配额**：无 cgroup/内存硬配额；有 `MAX_TIMEOUT_MS=1_800_000`（`CommandEngine.kt:130`）、`BoundedOutput` 头尾各 2 万字符（`CommandEngine.kt:79-80`）、`ActiveCommandRegistry` 按会话杀进程、`BoundedLineReader` 行限幅。
- **文件/网络控制**：`AgentTool.executeWithContext`（`AgentTool.kt:126-175`）对绑定项目目录做写越界拦截（`PROJECT_BIND_WRITE_OUT_OF_BOUND`，`:157-166`）；`ReadOnlyBindValidator` 三档绑定校验；`ApprovedRemoteConnectionResolver` 与 SSH 主机密钥库（`SshHostKeyStore.kt`）。

---

### 3.5 程序化工具调用（Programmatic Tool Calling / 编排）

#### 沐云杪AI【未发现实现 · 待确认】

- 已检索 `app/src/main/java` 全量关键词 `programmatic / ptc / orchestrat / workflow / 批量调用 / 编排`，未发现「模型生成代码来批量调用工具」的执行器。`js_run`（`JsRuntime.kt:48-62`）沙箱无工具桥，只能做纯计算；`subagent`（`SubAgents.kt:7-40`）是角色化单次云端调用而非工具编排；`NativeToolCatalog.buildDefinitions` 把多个工具一次声明给模型，执行时 `MiaoViewModel.kt:4025` 仍顺序逐个执行（同批无并行）。`docs/待开发.md:14` 明确「Aiqyll 同款并行工具批执行」尚待开发。

#### dsh-Go【已证实存在，细节待确认】

- **PTC 包实证**：`runtime/locks/dsh-0.3.0-rc.2/package-lock.json` 明确锁定 `@deepseek-ai/dsh-tool-registry-ptc`、`@deepseek-ai/dsh-tool-workflow`、`@deepseek-ai/dsh-tool-jobs`、`@deepseek-ai/dsh-tool-ralph`、`@deepseek-ai/dsh-tool-schedule`、`@deepseek-ai/dsh-tool-agent-team`、`@deepseek-ai/dsh-tool-subagent`。
- **补丁佐证**：`runtime/patches/dsh-tool-registry-ptc.diff:1-21` 修改 `@deepseek-ai/dsh-tool-registry-ptc/lib/types/ptc.js:462`（上游 npm 包内路径，包源码不在本仓，见本页§3.5「待确认」）与 `lib/index.js:653`，在嵌套 program 调用中透传 `phoneCaller`（`Inherit host phone attribution through nested program calls while preserving ToolStep and parent target`），说明 PTC 运行时支持嵌套程序化调用并带 `parent: { token, host }` 上下文；`dsh-tool-workflow.diff:1-19` 显示 `renderResult(name, agentsStarted, value, maxChars)` 渲染工作流返回值；`dsh-tool-jobs.diff:1-57` 显示后台作业结果与字节上限裁剪；`dsh-tool-ralph.diff:1-16` 显示固定终止信封的结果裁剪。
- **外部 Agent 编排**：`runtime/agent-host/lib/agents/peer-tools.js:8-85` 的 `work` 工具提供房间任务列表（add/take/step/done/made/drop/ask），多 Agent 协作编排；`docs/design/multi-backend-agents.md:63-65` 蜂巢互问。
- **上游 PTC 完整 schema/执行模型【待确认】**：`@deepseek-ai/dsh-tool-registry-ptc` 源码不在本仓，仅有锁清单与 21 行补丁。

#### 13-Qyaill【未发现显式 PTC · 待确认】

- 已检索关键词 `programmatic / ptc / 批量调用 / orchestrat / workflow`，未发现模型生成代码调用工具的执行器。存在两类近似编排：① `StatefulAgentWorkflow.kt:817-854` 同批多次 tool_calls 并行执行（模型编排而非代码编排）；② 技能脚本 `app/src/main/assets/skills/reverse-engineering/re.sh` 八子命令 + `feature/agent/domain/tool/container/BackgroundTerminalTools.kt` 长驻终端，由模型通过 `Bash` 调用脚本间接组合多个动作；③ `feature/agent/domain/tool/subagent/TaskTool.kt` 子代理任务。

---

### 3.6 底层 Action Interface（统一抽象、生命周期、序列化、权限声明）

#### 沐云杪AI【已证实：无统一 Action 抽象】

- 数据结构：`DevCall(tool, args: JSONObject)` 与 `DevToolResult(ok, tool, title, detail, output, ...)`（`core/dev/DevSandbox.kt` 顶层与 `ToolRegistry.kt:271-312` 使用），无接口/基类、无生命周期钩子、无权限声明字段。
- 分发：`ToolRegistry.execute`（`ToolRegistry.kt:271-312`）以 `when` 在 `DevSandbox.execute`（`DevSandbox.kt:1085-1740+`）内按字符串名称分支；权限独立在 `ToolPolicy`（`ToolPolicy.kt:15-80`）按工具名 + 参数字典查询，易与注册表漂移（例如 `NativeToolCatalog.kt:31-64` 描述、 `ToolRegistry.kt:15-48` 标题、 `DevSandbox.kt:62-95` 白名单三处并列维护）。
- 序列化：结果 JSON 由 `NativeToolResults.toTransportJson`（`NativeToolCatalog.kt:293-312`）构造；`ChatMessage` 通过 Gson/MiaoStore 存 DataStore JSON；无独立 Action 序列化协议。

#### dsh-Go【已证实：多契约分层】

- **原生插件清单契约**：`runtime/bridge/dsh-go-bridge/lib/native/manifest.js:41` `parseManifest(pkgJson, pkgDir)` 解析 `package.json` 的 `dshGo` 段（版本 `v`、最低 App `minApp`、`wants`、`capabilities`、`contributes`）；`sdk/plugin-kit/schema/{manifest,contributions,stream,invoke,view}.schema.json` 与 `market/schema/plugin.schema.json` 为机器可读契约；`docs/design/native-plugins-protocol.md:1-4` 为冻结稿。
- **生命周期与序列化**：`runtime/agent-host/lib/agents/hub.js` 管理 live 实例、attach/detach/close、历史接缝（见 `docs/design/multi-backend-agents.md:7-25`）；`runtime/bridge/dsh-go-bridge/lib/native/routes.js` 提供 `/dsh-go/v1/{capabilities,inventory,occupancy,contributions,views,invoke,assets,stream,...}`；`docs/design/native-plugins-protocol.md:270-480` 规定视图/流/invoke 边界、错误码与延后效果；`app/lib/state/plugins/installed_plugins.dart:90-100` 有卸载撤销窗口 `undo/commitNow`。
- **权限声明**：`runtime/bridge/dsh-go-bridge/lib/native/capabilities.js:7-23` `FEATURES`/`CAP_LIMITS`/`FILE_LIMITS`；`runtime/ios/phone/plugin.mjs:8-10` `name`/`inject`/`catalogSha256`；`runtime/ios/phone/catalog.json:1` 以 JSON Schema `additionalProperties:false` 声明每个工具的参数契约；上游工具通过 `createMcpToolDefinition` 注册（`plugin.mjs:49`）。

#### 13-Qyaill【已证实：统一 Action 抽象】

- **接口签名**（`AgentTool.kt:113-124`）：`abstract class AgentTool { abstract val name: String; abstract val description: String; abstract val parameters: Map<String, ToolParameter>; open val permissionPolicy: ToolPermissionPolicy; open val capabilities: Set<ToolCapability>; open fun effectiveCapabilities(args): Set<ToolCapability>; abstract suspend fun execute(args: Map<String, JsonElement>): ToolResult; open suspend fun executeWithContext(args, context: AgentContext): ToolResult; open fun buildPermissionRequest(callId, args, argsPreview): PendingToolPermission; open fun toJsonSchema(): Map<String, Any> }`。
- **权限与能力声明**：`ToolPermissionPolicy`（`AUTO_APPROVE`/`ASK`，`:69-71`）；`ToolCapability` 14 项（`:73-92`，含 `READ_WORKSPACE`/`WRITE_WORKSPACE`/`EXECUTE_COMMANDS`/`NETWORK_*`/`MODIFY_CONTAINER_ENV`/`CONTROL_DEVICE` 等）；`PendingToolPermission`（`:94-111`）带 `rememberablePatterns`、`rememberDisabledReason`、`sessionId`。
- **序列化**：`ToolResult` `@Serializable` 密封类（`Success/Error/Partial`，`:16-32`），`toTransportString()` 用 `classDiscriminator = "status"`（`:34-49`）；`ToolCall`（`:295-300`）`data class ToolCall(id, name, arguments: Map<String, JsonElement>)`；`ToolStreamEvent`（`:313-318`）。
- **生命周期**：`ToolRegistry.register/unregister`（`ToolRegistry.kt:12-22`）+ `McpManager` 按连接生命周期注册/注销（`McpManager.kt:175,321,329`）；`AgentTool.executeWithContext` 为统一前置守卫（`AgentTool.kt:126-175`）；`StreamingAgentTool` 为流式扩展点（`:308-310`）。

---

### 3.7 ReAct 循环（Thought→Action→Observation）

#### 沐云杪AI【已证实】

- **位置与循环**：`MiaoViewModel.kt:3686` `viewModelScope.launch(start = CoroutineStart.LAZY)` 内 `:3755 while (true)`。每轮：`:3759 buildTurns` → `:3787 CloudChatService.stream` → 收集 `Delta/Reasoning/Usage/ToolCall/Done/Failure`（`:3790-3881`）→ OutputIncomplete 判定与截断续写（`:3893-3930`）→ `:3994-4266` 执行工具并 `continue` → `:4268-4334` 旧 MCP_CALL 分支 → `:4375-4390` 未闭合标签纠正 → `:4417-4460` 自动续跑判定 → `:4570-4600` 交付校验 → 结束。
- **终止条件与步数**：`AgentLoopPolicy.kt:12-31`：`canExecuteToolCall(devRounds) = devRounds >= 0`（**无步数硬上限**）；`MAX_TRUNCATION_CONTINUES = 12`；`MAX_PROTOCOL_ROUNDS = 120`；`shouldAutoContinue` 仅在 `pendingStop || deliveryBlocked` 且非 `repeatBlocked` 时续跑；`TurnContinuationPolicy.kt:160-196` `needsAutoContinue(text, usedTools, taskLike)` 用中文关键词规则判定「只说不做/行动预告/反问续跑/最终答复」；`TaskDeliveryPolicy.kt:128` `deliveryIssues` 校验产物完整性。**无单轮墙钟强制截断**（`MiaoViewModel.kt:3756-3757`）。
- **错误恢复**：`maybeAutoRepairToolFailure`（`MiaoViewModel.kt:657-710`）+ `TURN_FAILURE_REPAIR_THRESHOLD=4` / `TURN_AUTO_REPAIR_MAX=3`（`:374-375`）；相同工具+参数连续失败 ≥2 注入纠偏提示（`:4162-4171`）；`TurnFailureState` 按会话计数（`:376-383`）；输出截断自动续写（`:3898-3930`）；`CloudChatService.kt:49,122,134` 180 秒空闲超时与多 Key 轮换（`:82-84`）。
- **上下文压缩与流式/多轮记忆**：`ContextWindowPolicy.kt:18-180`（`RECENT_ROUNDS=4`、`TRIGGER_RATIO=0.70`、`MAX_SUMMARY_CHARS=1400`、`DEFAULT_CONTEXT_TOKENS=64000`），确定性摘要不二次摘要，`MiaoViewModel.kt:5067` 调用；`buildTurns`（`:5058-5101`）把动态摘要与知识库放最后一条用户消息前以保 Prompt Cache；`ToolOutputCondenser.kt:132` 工具结果投影；仅最近 2 条工具结果完整保留（`:5074`）。流式 UI 用 120ms 窗口合流悬浮窗（`OverlayPolicy.shouldFlushDelta`，`:3734-3752`）；`chatJobs: ConcurrentHashMap<Long, Job>`（`:334`）支持多会话并发 + 排队与插话（`pendingSends` `:233`、`steerAbortConvIds` `:344`、`queuedSends` `:357`）。

#### dsh-Go【已证实：上游 + Hub 分层】

- **ReAct 实现归属**：上游 `@deepseek-ai/dsh-agent-loop`（`ReactLoopAgent`、durable `Inbox`、`stateVersion: 5`，见 `runtime/patches/dsh-agent-loop.diff:1-120` 的 `@@` 上下文）；补丁修复输入认领/中断恢复/会话删除围栏。压缩与防重复由 `@deepseek-ai/dsh-compaction`、`dsh-compaction-basic`、`dsh-compaction-tool-result-pruner`、`dsh-repeat-tool-reminder`、`dsh-session-projection-cache` 承担（`runtime/locks/dsh-0.3.0-rc.2/package-lock.json`；补丁 `dsh-compaction-tool-result-pruner.diff`、`dsh-repeat-tool-reminder.diff`）。**具体最大步数与终止条件【待确认】**（上游不在本仓）。
- **外部 Agent 循环的生命周期**：`runtime/agent-host/lib/agents/hub.js`（`docs/design/multi-backend-agents.md:7-25`）：每数据目录一个主机，观察者断线只 detach、后台回合继续；输入登记先于派发（`:27-33`）、取消携带 `instanceId`+`turnToken` 双围栏（`:35-41`）、历史事件+实时事件接缝（`:15-23`）、上下文用量推送（`docs/design/bridge-contract.md:476-477`）；`runtime/agent-host/lib/agents/routes.js` 提供快照屏障。
- **流式与多轮记忆**：`packages/dsh_client/lib/src/` 的 `DshRpc`/`DshMux`/`ChatTranscript` 经 WS `$events` 消费 durable `seq` 严格连续事件（`docs/architecture.md:143-145`）；外部 Agent 交接包 `docs/design/bridge-contract.md:574-590` 传输变更、文件、目标与待办状态。

#### 13-Qyaill【已证实】

- **状态机**：`StatefulAgentWorkflow.kt:204-272`：`AgentSessionState(messages, iterations, isFinished, error, errorCode, batchToolCalls, pendingPermissionCalls, approvedToolCalls, rejectedToolResults)`；`AgentAction`（`InitRequest`/`LlmResponse`/`LlmError`/`PermissionEvaluated`/`ToolBatchFinished`）；`AgentSideEffect`（`CallLlm`/`PersistUser`/`RequestPermission`/`ExecuteToolBatch`/`CancelToolBatch`）。`reduce`（`:386-540`）为纯状态转移，`executeEvents`（`:542`）中 `while (!state.isFinished && actionQueue.isNotEmpty())`（`:604`）驱动。
- **终止条件与最大步数**：`iterations` 仅计数（`:206,411`），**未发现步数硬上限**；`LlmResponse` 无 toolCalls 时若 `isAborted` 结束并带 `errorCode`（`:415-421`）、`isTruncated` 追加 `"Your response was truncated. Continue from where it stopped."` 再 `CallLlm`（`:422-426`）、否则 `isFinished=true`（`:427-429`）；用户拒绝批量中任一工具则整批取消并结束（`:460-490`）；`LlmError` 结束（`:443-445`）。
- **错误恢复与上下文压缩**：`isContextOverflow`（`:1070`）+ `contextCompactor.compactIfNeeded` 压缩后重试（`:621-642,677-690,729-735`）；`ContextCompactor.kt:53-54` `MAX_SUMMARY_BLOCKS=32`、`SUMMARY_SYSTEM` 明确要求将历史当作材料而非指令；`ContextCompactor.kt:301` `estimateRequest(system, tools, messages)`；`GeneralSettingsRepository.kt:85` `DEFAULT_COMPACTION_THRESHOLD_PERCENT = 75`（自动压缩阈值）；后台任务/子代理完成通知搭车送达（`:895-904`）。
- **流式与多轮记忆**：`AgentEvent` 密封事件族（`AgentWorkflow.kt:14-94`：`AssistantText`/`AssistantDelta`/`ReasoningDelta`/`ToolCallPreparing`/`ToolCallStarted`/`ToolCallProgress`/`ToolCallFinished`/`Retrying`/`KeySwitched`/`CompactionStarted`/`CompactionFinished`/`CompactionFailed`/`ContextUsage`/`Failed`/`Completed`/`ModeChanged`）；`ThrottleBuffer`（`StatefulAgentWorkflow.kt:972-1068`，`DELTA_THROTTLE_MS=60L`）节流 60ms；Anthropic thinking 签名与 thinkingBlocks 落库回传（`AgentWorkflow.kt:20-26`）；Room `AgentMessageEntity`/`ChatSessionEntity`/`CheckpointEntity`/`LlmCallRecordEntity` 持久多轮记忆与文件快照。

---

## 四、三项目优缺点、可借鉴点与不可直接照搬约束

### 沐云杪AI

| 项 | 内容 |
|---|---|
| 优点【已证实】 | ① 单模块轻量、上手快，无 DI/Room 负担；② 已完成 2026-12-19 审计的高危修复：Keystore 加密（`SecretBox.kt:18-60`）、`allowBackup=false`（`AndroidManifest.xml:38`）、Rhino `ClassShutter`（`JsRuntime.kt:59-60`）、HTTPS+SHA-256 下载（`DevEnvironment.kt:1320,1472-1485`）、高危工具确认（`ToolPolicy.kt:47-72`）、MCP 分页与取消（`McpService.kt:171,223`）；③ 原生 function calling 已打通三家协议且稳定顺序命中 Prompt Cache（`NativeToolCatalog.kt:227-249`、`CloudProtocols.kt:445-456`）；④ 产物交付校验与工具输出投影实用（`TaskDeliveryPolicy.kt:128`、`ToolOutputCondenser.kt:132`）；⑤ 逆向分析与 APK 构建工具内置直连（`DevSandbox.kt:85-92,1641`）；⑥ 已补齐 21 个纯逻辑单测（`app/src/test/java/com/muyun/miao/`）与滚动落盘日志/崩溃堆栈处理器（`core/util/FileLogger.kt:20-24,45-52,65-94,97-118`：仅 WARN/ERROR/CRASH 落盘、单文件 512KB 保留 2 备份、600 条内存环形缓冲）。 |
| 缺点【已证实】 | ① 工具定义三处分散（`DevSandbox.tools` / `ToolRegistry.titles` / `NativeToolCatalog.builtinDescriptions`），无统一 `AgentTool` 抽象与权限声明；② `MiaoViewModel.kt` 5532 行、`DevSandbox.kt` 3027 行、`DevEnvironment.kt` 2770 行巨型文件，循环内嵌 UI 状态更新，难以单测；③ 同批工具调用顺序执行、无路径锁与并行（`MiaoViewModel.kt:4025`）；④ PRoot 默认可写绑定 `/sdcard`（`LinuxEnv.kt:409-414`），无容器级危险命令拦截（仅 `BuildScriptGuard` 针对 Gradle）；⑤ 无状态解释器/PTY；已有 21 个纯逻辑单测（`app/src/test/java/com/muyun/miao/`），但 `MiaoViewModel` 循环与 UI 强耦合仍难以单测、尚无批量并行测试；⑥ 权限确认模式 `NONE` 可一键关闭全部确认（`ToolPolicy.kt:34-38`）；⑦ `MiaoViewModel.kt:3293` 提示词称「env_call 省略 name 会被拒绝」，而 `DevSandbox.kt:1572-1574` 实际默认 `lite`，提示与实现轻微不一致。 |
| 可借鉴点 | 保持轻量化、单容器低功耗门控（`DevEnvironment.kt:918,956`）、结构化工具结果投影与写文件单行确认、确定性上下文摘要、多会话并发与插话队列、`Os.kill` 直接进程树回收（`LinuxEnv.kt:480-496`）。 |
| 不可直接照搬约束 | 本仓为 GPL-3.0；`targetSdk 36` 下 SELinux 限制硬链接，必须保留 `--link2symlink` 与 `useLegacyPackaging`；PRoot 二进制只能放 `jniLibs` 以 `nativeLibraryDir` 执行；`/sdcard` 整体需 `MANAGE_EXTERNAL_STORAGE`（`AndroidManifest.xml:7`），Play 上架审核严格。 |

### dsh-Go

| 项 | 内容 |
|---|---|
| 优点【已证实】 | ① 最完整的「用户可开发/安装/卸载模块」体系：manifest schema + 校验器（`runtime/bridge/dsh-go-bridge/lib/native/manifest.js:41`）+ 效果白名单 + 能力协商 + 违规降级 + 卸载撤销窗口（`app/lib/state/plugins/installed_plugins.dart:90-100`）；② 沙箱分层最严谨：iOS 虚拟 FS Proxy（`virtual-filesystem.mjs:7-60`）、原生路径准入（`bound_admission.c`）、inode 绑定的一次性系统盘写授权（`root-grants.mjs:9-79`）、手机操控 `SafetyGate` 与应用级规则；③ 工具 catalog 精确 JSON Schema + SHA-256 防篡改 + 严格参数校验（`runtime/ios/phone/plugin.mjs:27-28`、`actions.mjs:17-79`）；④ 上游模块化 PTC/Workflow/Jobs/Compaction 生态；⑤ 外部 Agent Hub 的输入登记、取消围栏、历史接缝与断线恢复（`docs/design/multi-backend-agents.md`）。 |
| 缺点/代价【已证实】 | ① 架构与依赖极重：Flutter + Node 运行时 + 上游 npm 锁包 + 补丁链（`runtime/patches/` 数十个 diff）+ 三端宿主 + 市场/Worker，单端改造成本远高于沐云杪；② 插件协议刻意**不提供插件内置 AI 工具直接注册**（`docs/plugins/capabilities.md:18-29` 与 `docs/plugins/actions.md:119-121` 限定插件只能返回 UI 效果，工具注册由引擎/MCP 负责）；③ 上游核心实现不在本仓，审计与移植需额外拉取锁定 npm 包；④ AGPL-3.0 传染性高于 GPL-3.0。 |
| 可借鉴点 | 模块清单化与能力声明/协商、效果白名单与「永不开放」清单、catalog SHA-256 校验、违规降级、外部工具结果标注 `trust: 'untrusted-native-content'`（`runtime/ios/phone/plugin.mjs:14-21`）、后台作业完成主动唤醒、输入幂等登记与取消围栏。 |
| 不可直接照搬约束 | **AGPL-3.0 许可证**（与 GPL-3.0 同源但网络服务条款更严，不可直接拷代码）；Flutter/Dart + Node 运行时 + 多端通道整套技术栈；上游 `@deepseek-ai/dsh-*` 包与 `runtime/patches` 双哈希锁绑定；iOS/CoreDevice/XCTest 与 OHOS N-API 专属机制在 Android 不适用。 |

### 13-Qyaill

| 项 | 内容 |
|---|---|
| 优点【已证实】 | ① 与沐云杪同源同语言，设计可直接对照移植：`AgentTool` 基类 + `ToolCapability` + `ToolResult` 密封类 + `StreamingAgentTool`（`AgentTool.kt:16-318`）；② `StatefulAgentWorkflow` reducer 状态机（`204-272,386-540`）职责清晰、可单测，批量并行 + 同路径 `Mutex`（`:817-854`）；③ `ToolPermissionPolicyEngine` 命令级规则引擎（DENY/ASK/ALLOW、可记忆前缀、灾难性 rm 拦截、root/Shizuku 不可记忆，`ToolPermissionPolicyEngine.kt:15-124`）；④ `CommandEngine` 抽象（本地 PRoot/远程 SSH，`CommandEngine.kt:37-132`）+ 独立 watchdog + 凭据弹窗宽限（`LinuxContainerEngine.kt:466-488`）；⑤ 常驻 PTY `TerminalSessionTool`（`BackgroundTerminalTools.kt:39-150`）+ `notify` 唤醒 AI；⑥ `EnvRegistry` 工具清单与 `deleteManaged` 安全边界（`EnvRegistry.kt:253-444`）；⑦ 默认不绑 `/sdcard`，隔离优于沐云杪；⑧ 61 个 SQL 迁移脚本（`app/src/main/assets/migrations/`，最后一个为 `61_add_connection_sort_order.sql`）、159 个 `*Test*.kt` 测试文件（`app/src/test`）、FileLogger 落盘（`core/util/FileLogger.kt`）。 |
| 缺点/代价【已证实】 | ① Hilt + Room + 多模块 + 55 万行级代码体量，维护成本高；② `targetSdk 28` 锁定导致无法上 Google Play（`app/build.gradle.kts:106,256`），中文路径导致 AIDL 编译失败需 ASCII 镜像打包（`AGENTS.md`）；③ 无显式 PTC；④ 仍为 PRoot 用户态沙箱，非内核级隔离；⑤ 无步数硬上限同样存在理论无限循环风险（靠模型自然收尾/用户停止）。 |
| 可借鉴点 | 优先借鉴其 `AgentTool`/`ToolCapability`/`ToolResult` 抽象、`ToolPermissionPolicyEngine` 危险命令拦截与可记忆授权、`StatefulAgentWorkflow` reducer 与批量并行+路径锁、`CommandEngine` 接口边界、`TerminalSessionTool` 的 PTY 会话模型、`EnvRegistry` 清单制、默认不绑 `/sdcard` 的隔离策略。 |
| 不可直接照搬约束 | GPL-3.0 可兼容但需保留来源标注；Hilt/KSP/Room 与多模块迁移成本对单人维护的沐云杪过高；`targetSdk 28` 与 AIDL 中文路径构建坑不应继承；远程 SSH/Git/备份/局域网共享属不同产品范围；`Skills` 自带脚本（`re.sh`）具备实际系统写能力，需纳入权限边界。 |

---

## 五、关键设计洞察

1. **同源谱系决定「移植成本最低路径」**：沐云杪的 PRoot 资产、`NativeToolCatalog` 的 `ToolResult` 传输格式、`AgentLoopPolicy` 的无步数上限策略、压缩与投影思路均直接源自 13-Qyaill。因此沐云杪补齐 Action Interface、权限规则引擎、PTY 会话时，参考 13-Qyaill 的实现比参考 dsh-Go 少一层语言/运行时转换；但需**选择性移植**（不要连带 Hilt/Room/多模块）。
2. **「轻量单模块」与「可扩展模块生态」的结构性张力**：沐云杪目前工具白名单、描述、schema、风险分级分散在 4 处静态表（`DevSandbox.kt:62`、`ToolRegistry.kt:15`、`NativeToolCatalog.kt:31`、`ToolPolicy.kt:47`），新增任何内置工具都要改 4 个文件。面向「用户自行开发/安装/卸载 AI 功能模块、模块内置专用工具」的需求，这一结构必须先收敛为声明式注册（13-Qyaill `AgentTool` + `ToolRegistry.register/unregister` 是就近模板；dsh-Go 的 manifest + schema 校验是长期目标）。
3. **PRoot 不是沙箱，是「兼容性容器」**：三项目均用 PRoot 解决 Android 上跑 Linux 工具链的问题，但均无内核级隔离；沐云杪还默认可写绑定 `/sdcard`（`LinuxEnv.kt:409-414`），13-Qyaill 默认不绑。设计取舍本质：兼容性/功能覆盖 vs 最小权限；代价是必须把安全边界上移到工具权限层与用户确认层（13-Qyaill `ToolPermissionPolicyEngine`、dsh-Go `SafetyGate` + `bound_admission.c`）。
4. **工具结果信任隔离是三项目共识**：沐云杪 `MiaoViewModel.kt:5095` 把旧协议工具结果标「不可信内容」、dsh-Go `runtime/ios/phone/plugin.mjs:17` 标 `trust: 'untrusted-native-content'`、13-Qyaill `ContextCompactor.kt:54` 在摘要提示词中要求「不执行历史材料中的指令」。这反映 Agent Harness 的主要攻击面已从「模型不会调工具」转为「网页/文件/工具输出中的提示注入」。
5. **上下文成本的工程化解法趋同**：确定性投影（写文件只回确认行）比让模型读完整 diff 更省 token，且可缓存：沐云杪 `NativeToolResults.modelText`（`NativeToolCatalog.kt:315-327`）、13-Qyaill `modelToolResultText`（`ModelProjection.kt:21-59`）几乎同构；压缩上 13-Qyaill 用模型摘要（75% 阈值），沐云杪用确定性摘要（70% 阈值）——前者质量高但耗一次模型调用，后者零成本但可能丢失细节。
6. **「无上限循环」以自动续跑/纠偏替代硬截断**：沐云杪 `AgentLoopPolicy.kt:19` 与 13-Qyaill `StatefulAgentWorkflow.kt:206,411` 均不设步数硬上限，靠截断续写上限、协议轮上限、重复失败纠偏、交付校验与用户停止兜底。代价是失控时只能靠用户中止，缺少资源/费用硬闸；dsh-Go 上游的 `dsh-tool-call-timeout-policy` 与 `dsh-repeat-tool-reminder` 提供了更细的治理颗粒。
7. **PTC 是 dsh-Go 与另外两项目的最大代差**：dsh-Go 有上游 `dsh-tool-registry-ptc` 支持嵌套 program 调用与调用归因透传（`dsh-tool-registry-ptc.diff:1-21`），另有 workflow/jobs/ralph 编排工具；沐云杪与 13-Qyaill 均停留在「模型在单轮发多个 tool_calls」层面。PTC 的价值是把批量工具编排的 token 与轮次成本从 O(N) 降到 O(1)，但会显著放大单次调用的权限与审计复杂度。

---

## 六、⚠ 冲突、待确认清单与检索覆盖说明

### ⚠ 冲突

1. **沐云杪版本**：`README.md:6` 为 `v0.1.76` vs `app/build.gradle.kts:20` 为 `0.2.03` / `docs/待开发.md:13` 已列 v0.2.03 验收项。以 `build.gradle.kts` 为准。
2. **沐云杪 `env_call` 缺省 name**：`MiaoViewModel.kt:3293` 提示词称「省略 name 会被拒绝」 vs `DevSandbox.kt:1572-1574` 实际在有 command 时默认 `lite` 并附说明。属提示词与实现口径不一致，不阻断执行。
3. **历史审计基线过期**：`F:/AIzyqu/沐云杪AI代码审计与横向对标-2026-12-19.md` 基于 v0.1.59，其中 4 项高危（工具零确认、Rhino Java 桥、明文密钥、`env_install` 无校验）在当前源码已修复（见 §4 优点）；MCP 分页与取消也已修复（`McpService.kt:171,223`）。其余问题（PRoot 非沙箱、巨型文件、无统一 Action 抽象）仍成立；「无测试/日志不落盘」已不成立（`app/src/test` 21 个单测、`core/util/FileLogger.kt:20-24,65-94` 滚动落盘）。

### 待确认清单

| 编号 | 项 | 检索范围 | 状态 |
|---|---|---|---|
| Q1 | dsh-Go 上游 `@deepseek-ai/dsh-agent-loop` / `dsh-tool-registry-ptc` / `dsh-sandbox-policy` 的完整实现、最大步数、PTC schema 与资源配额 | `runtime/locks/dsh-0.3.0-rc.2/package-lock.json`、`runtime/patches/*.diff` | 【待确认】上游包未随本仓提供，仅锁清单与补丁可证 |
| Q2 | dsh-Go 常驻终端的会话持久化格式与恢复策略 | `runtime/bridge/dsh-go-bridge/lib/terminals/*`、`docs/design/` | 【待确认】本仓仅有桥接层 |
| Q3 | 沐云杪 / 13-Qyaill 是否存在内核级沙箱（seccomp/cgroup/容器命名空间） | 全量方法名与关键词 `quota/cgroup/seccomp` | 未发现实现（【待确认】为设计取舍而非遗漏） |
| Q4 | 沐云杪 / 13-Qyaill 显式程序化工具调用（模型生成代码直接调工具） | 全量关键词 `programmatic/ptc/orchestrat/workflow/批量调用/编排` | 未发现实现 |
| Q5 | 三项目真机运行行为（PRoot 超时回收、TZ、充电门控、权限弹窗） | 源码 + 文档 | 【暂无资料】本阶段未编译、未真机验证 |
| Q6 | ~~13-Qyaill 测试文件数与 159 个单测的精确统计~~ 已核实：`app/src` 下 `*Test*.kt` 共 159 个 | `find app/src -name "*Test*.kt"` | 已解决 |
| Q7 | 沐云杪 `MiaoStore` 单 JSON 会话文件的并发写一致性 | `core/data/MiaoStore.kt`、`MiaoViewModel.kt:595` | 【待确认】有 `persist` 异常兜底，但未见事务/锁 |

### 检索覆盖说明

- **沐云杪AI**：完整阅读 `NativeToolCatalog.kt`、`ToolRegistry.kt`、`ToolPolicy.kt`、`AgentLoopPolicy.kt`、`ContextWindowPolicy.kt`、`ToolOutputCondenser.kt`、`TurnContinuationPolicy.kt`、`MiaoStore.kt` 密钥段、`SecretBox.kt`、`JsRuntime.kt`、`BoundedStream.kt`、`BuildScriptGuard.kt`、`ProjectWorkspace.kt`、`BuiltinPermissions.kt`、`PrivilegedShell.kt`、`SubAgents.kt`、`McpService.kt`、`AndroidManifest.xml`、`app/build.gradle.kts`，及 `MiaoViewModel.kt`/`CloudProtocols.kt`/`DevSandbox.kt`/`LinuxEnv.kt`/`DevEnvironment.kt` 的关键区段与全量符号扫描；阅读 `README.md`、`docs/Aiqyll沙箱对比与优化.md`、`docs/待开发.md` 及历史审计。
- **dsh-Go**：阅读 `AGENTS.md`、`docs/architecture.md`、`docs/design/{agent-host,multi-backend-agents,bridge-contract,native-plugins-protocol}.md`、`docs/plugins/{actions,capabilities}.md`；源码覆盖 `runtime/bridge/dsh-go-bridge/lib/native/{manifest,capabilities}.js`、`exec-hosts/subprocess.js`、`runtime/agent-host/lib/agents/{claude-sdk,peer-tools}.js`、`runtime/agent-host/lib/gateway/gateway.js`、`runtime/direct/{fs-provider,policy-provider,skills-provider}.mjs`、`runtime/ios/phone/{catalog.json,actions.mjs,plugin.mjs}`、`runtime/ios/guest/{virtual-filesystem,root-grants}.mjs`、`runtime/ios/guest/native/bound_admission.c`、`app/lib/state/plugins/installed_plugins.dart`、`app/lib/plugins/native/native_state.dart`、`runtime/patches/*.diff` 关键补丁、`runtime/locks/dsh-0.3.0-rc.2/package-lock.json`、`market/policy.json`。
- **13-Qyaill**：阅读 `AGENTS.md`（39KB）、`d开发文档/README.md`；源码覆盖 `feature/agent/domain/tool/{AgentTool,ToolRegistry,ToolPermissionManager,ModelProjection}.kt`、`domain/workflow/{AgentWorkflow,StatefulAgentWorkflow,ContextCompactor}.kt`、`domain/permission/ToolPermissionPolicyEngine.kt`、`domain/container/{CommandEngine,LinuxContainerEngine,ContainerProfile}.kt`、`domain/tool/container/{ExecuteCommandTool,BackgroundTerminalTools}.kt`、`domain/env/{EnvCatalog,EnvRegistry}.kt`、`domain/mcp/{McpManager,McpTool}.kt`、`domain/provider/{AIProvider,OpenAIAdapter}.kt`、`di/AgentModule.kt`、`app/build.gradle.kts`、技能资产目录。
