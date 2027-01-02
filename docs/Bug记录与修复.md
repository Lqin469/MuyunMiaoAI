# 沐云杪AI Bug 记录与修复台账

> **定位**：只记录**尚未解决 / 可能再次出现**的 Bug。**修复完成并验证后立即从本文件删除该条**（过程明细留在 `docs/开发日志.md` 与 git 历史）；对修复没有十足把握（未真机验证、根因未确认、可能复现）的，保留在下方「待真机复验（可能复现）」区，方便再次修复。
> **使用规则（每次开发前必读）**：
> 1. 每次开发会话开始前，先读本文件与 `docs/待开发功能清单.md`，按优先级领取 **1–3 个 Bug 修复或功能开发**（复杂任务只做 1 个，不贪多）；
> 2. 动手前**全网搜索最新、最稳定的技术方案**（官方文档优先），把选型结论写进修复方案的「技术参考」；
> 3. 修复完成并跑过单测/编译验证后：**删除该条目**（待复验项确认后也删除）→ 回写 `.handoff/STATE.*` → commit/push/Release；
> 4. 新发现 Bug 沿用递增编号（已用至 **B53**，下一个从 **B54** 起），不重排、不复用已删除编号；已修复记录不要搬回本文件。
> 5. 最近整理：2027-01-02（v0.6.8，补齐 B58/B51 残留：插话等待可被停止/删除取消、插话等待窗口内新消息强制排队、`reconcileStaleTurns` 真正接入生产路径、过期轮次不再停新轮次实时活动；B51/B58 仍保留待真机复验；待修复仍为 0）。

---

## 状态统计（每次整理后更新）

| 状态 | 数量 | 编号 |
|---|---|---|
| 待修复 | 0 | — |
| 待真机复验（可能复现，暂留） | 13 | B13/B14、B33、B45、B46、B47、B48、B49/B50、B51、B53、B56、B57、B58 |
| 已修复（保留在日志，不列于此） | — | 见 `docs/开发日志.md` |

---

## 一、待修复

（当前无待修复 Bug；新发现请从 B54 起编号。）

---

## 二、待真机复验（可能复现，暂留）

> 以下条目已修复并有单测/编译证据，但**尚未真机验证**或根因受机型/系统策略影响，可能再次出现，保留以便复验失败时直接续修。复验通过后删除对应行。

| 编号 | 问题 | 已做修复 | 为何保留 | 真机复验方式 |
|---|---|---|---|---|
| B13 / B14 | 闪退后本地数据消失；会话 JSON 膨胀疑似 OOM | DataStore 损坏备份重建；解析单条容错+原文备份；加载前只读保护；落盘单字段 12 万字符封顶 | 闪退根因未由真机 `CRASH` 日志确认 | 强杀/连续切换后重开，检查会话与供应商配置仍在；闪退时从「运行日志」取 `CRASH` |
| B33 | DeepSeek 思考模式 400（`reasoning_content must be passed back`） | 带工具请求对全部 assistant 历史回传 `reasoning_content`（含空串） | 需真实 Key + 多轮工具会话验证 | 用 DeepSeek 思考模型跑带工具的多轮长对话，观察无 400 |
| B45 | 三星 OneUI 后台误报「本轮回复未完整生成」并卡「自动执行已暂停」 | 进程级共享 `MiaoViewModel.shared`；取消轮按中断收尾不标红；取消时 AutoRun→`PAUSED_BY_USER`；`onUserContinue` 重置 `restartCount` | OneUI 后台策略差异大，未真机 | 长任务运行时切后台 5–10 分钟返回：任务继续、不报红、不卡暂停；真杀进程后自动恢复；手动「继续」后再被回收仍能恢复 |
| B46 | AI 仍在执行但页面显示已中断/暂停 | `finishAssistant` 按剩余会话重算 streaming；当前会话流式时隐藏 AutoRun 暂停/阻断卡 | 需真机多会话/长任务观感确认 | 并行多会话 + 长任务执行时切换查看，底部不出现暂停卡、不显示中断 |
| B47 | 输入框多行文字遮挡发送/操作按钮 | 去 Composer 高度动画；输入区最大 6 行（随字体缩放）+ 内部滚动 | 输入法与字体缩放差异未真机 | 粘贴长文、多次换行、调大字体后检查按钮不被遮挡且输入区可滚动 |
| B48 | 点击开启无障碍权限无响应/停留当前页 | `AccessibilitySettingsNavigator`：无障碍页→应用详情页→设置首页逐级回退 + `NEW_TASK`；引导页按钮不再依赖探测 | 各 ROM 设置页 action 支持不同 | 引导页与设备权限页分别点击，能跳到系统无障碍页并可开启 |
| B49 / B50 | 工具失败归因错误（含「未归类」）与同参失败空转 | 四类必命中归因 + 软件/外部归属 + 严格六字段；同工具同参失败 2 次后执行前拦截，连续失败上限 3 次终止并输出四字段摘要 | 需真实模型触发 Python Traceback 样本 | 用 `ValueError: subsection not found`（filesize 0xa42899d）、`KeyError: 5`（dyn 0x9bef158 0x230）触发，检查自检块与终止摘要，确认无「未归类失败」且失败 2 次后不原样重试 |
| B51 | 流式异常/结束事件丢失后 UI 仍显示「运行中」 | 主循环 catch + 外层 `CoroutineExceptionHandler` + `invokeOnCompletion` + finally `ensureTurnUiStopped`；`TurnFinished` 幂等并收口工具/计时；停止即时同步；**v0.6.8：`reconcileStaleTurns` 此前仅在单测使用、生产未调用 → 现接入 `sendMessage` / `stopGeneration` / `ensureTurnUiStopped`（`reconcileStaleExecTurns`：按活跃任务会话保留最新 RUNNING 轮，其余无主 RUNNING 轮收口为已取消）** | 真实断流/切网场景未验 | 执行中切飞行模式、断网重连、手动停止、退后台，观察状态立即变为已中断/已失败且不再空转；重启后历史轮不应残留「运行中」 |
| B53 | 出错时思考与工具过程占满屏幕 | 出错/失败/取消轮默认折叠整轮过程；失败工具与报错助手仍常显标红 | 实机观感未验 | 触发工具失败后确认过程默认折叠、顶部错误常显可见、可手动展开 |
| B56 | 一直出现 MCP 工具调用失败：CLEARTEXT 明文被拦截 / https 访问纯 HTTP（TLS 错配）/ 401 需鉴权 / 诊断误报成通用未预期异常 | `network_security_config` 允许局域网明文 MCP；`McpService` 支持 token→`Authorization: Bearer`（headers 显式 Authorization 优先）、私网 `https`→`http` 自动回退、friendly 错误；`mcp_register`/mcp.json/设置页支持 token；`ToolFailureDiagnosis` 新增 MCP/设备控制/交付校验针对性归因；修复重复注册连接失败却返回成功 | 需真实局域网 MCP 服务/令牌复验（模拟器无真机网络） | 分别对 `http://192.168.1.11:9945/mcp`、`https://` 同端口、带 401 令牌服务调用 `mcp_register` 与设置页「测试连接」，确认全部成功或给出准确中文指引且不再出现 CLEARTEXT/TLS 原始英文报错 |
| B57 | AI 自主添加的 MCP 无法删除（重进设置页/同步工作区 mcp.json 后复活）；新增长按多选删除 | 删除/批量删除时写内存墓碑、清 MCP 会话缓存，并清理工作区所有 mcp.json 中对应条目；设置页 MCP 列表卡片支持长按进入多选、全选、批量删除确认 | UI 多选与文件清理未真机点按验证 | 让 AI 用 mcp_register/mcp.json 注册后，长按卡片多选删除；返回列表、重进设置页、重启应用确认不再出现，其余 MCP 配置保留 |
| B58 | 前台发消息后平均 0.1~0.2 秒立即显示「（本轮执行已中断，可点「重试」或「继续」）」并累计大量中断卡片、自动执行停在第 N 段 | 新增 `TurnGuard` 轮次归属守卫 + `activeTurnGen` 启动前登记；`ensureTurnUiStopped` 仅收口本 turnId/本 `aiMsgId`（旧代际跳过 streaming/pending/AutoRun）；`finishAssistant` 过期轮次只合并自己消息不覆盖新轮次/不清 streaming；`finally`/`invokeOnCompletion` 仅 owner 清理；插话打断串行化；幽灵 streaming / 幽灵 pending 自愈；**v0.6.8 补齐：① `TurnGuard.decideIncoming` 统一判定走向——插话等待窗口内（streaming 可能已被清掉但 abort 标记仍在）新消息一律排队，不再并发两个同会话轮次；② 插话等待协程 join 后按 `steerAbortConvIds.remove` 结果决定是否续发，停止/删除后放弃续发；`deleteConversation(s)` 同步清标记；③ 过期轮次收尾不再停新轮次 `MiaoLiveActivity`；④ `finalizePending` 改局部变更标记避免误写其他会话** | 未在真机复现验证，根因为代码路径推断的竞态修复 | 前台连续发送消息（含旧回合执行中插话、排队续发、插话等待中点停止/删除、自动执行暂停后点「继续」），确认每条消息不会在 0.2 秒内变成已中断、不反复叠加中断卡片、点停止后不再自己续发；若复现，取「运行日志」中 `Chat` 的 `stopGeneration 请求 / 旧轮次收尾已过期 / 清理幽灵 streaming 残留 / 会话任务异常结束 / 插话续发已取消` 记录 |
