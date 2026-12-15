# 融合来源与许可（全新重写版）

> 本工程 2026-12-15 在 `F:\AIzyqu\沐云杪AI` 从零创建；**不包含原沐云杪AI（MuyunMiaoAI 旧仓库）的任何代码**。

## 源 A：沐云杪AI（原工程）

| 项 | 值 |
|---|---|
| 使用方式 | **仅沿用界面设计与功能定位**（晨雾浅色、白玻璃、圆角/间距口径、笔记/待办/对话/设置功能闭环） |
| 代码使用 | **无**。所有 Kotlin 代码独立编写，无文件复制 |
| 参考文档 | `F:\AIzyqu\沐云杪重构版\d开发文档\UI设计规范.md`、`F:\AIzyqu\AIgzqu\6-沐云杪AI\d开发文档\`、界面原型功能清单 |

## 源 B：dsh-Go（DeepSeek Harness 手机端）

| 项 | 值 |
|---|---|
| 本地路径 | `F:\AIzyqu\github项目源码\dsh-Go` |
| 基线提交 | `e81528355` |
| 许可证 | **AGPL-3.0** |
| 使用方式 | **只参考设计/数值/曲线**（输入条几何 36 键、玻璃材质降级参数、按压 0.9 缩放 90ms、160/240/280ms 节奏、缓动 `cubic-bezier(.65,0,.35,1)`），自行重写 |
| 代码使用 | **无**（未复制任何 `.dart` 代码） |

## 源 C：Aiqyll / AiCode

| 项 | 值 |
|---|---|
| 本地路径 | `F:\AIzyqu\AIgzqu\13-Qyaill\f源码\13-Qyaill源码工作树` |
| 版本 | V2.22（非 git 工作树） |
| 许可证 | **GPL-3.0** |
| 使用方式 | 参考多供应商协议层与模型清单拉取设计，移植为精简实现（OpenAI 兼容 / Anthropic `/v1/messages` / Gemini `:streamGenerateContent?alt=sse`） |

### 移植文件（GPL-3.0，文件头已标来源）

| 目标文件 | 来源（参考） | 说明 |
|---|---|---|
| `core/ai/CloudProvider.kt` | `feature/agent/domain/provider/ProviderType` | 收敛为三协议枚举 + 预设参数 |
| `core/ai/CloudProtocols.kt` | `provider/{OpenAIAdapter,AnthropicAdapter,GeminiAdapter}.kt` | 请求路径/鉴权头/请求体/SSE 事件/模型清单解析；未搬工具循环、多 Key 轮换、重试阶梯 |
| `core/ai/CloudChatService.kt` | `provider/` 流式交互 + `settings/.../ModelApiService` | 精简为 MVP 所需的流式客户端与模型拉取 |

## 组合结论

- 本工程整体按 **GPL-3.0** 发布（见 `LICENSE`）；与 Aiqyll（GPL-3.0）兼容。
- 未引入 dsh-Go 代码，不触发 AGPL 网络分发义务；若未来复制其代码，须整体按 AGPL-3.0 调整。
