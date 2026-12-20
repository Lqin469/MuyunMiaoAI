# qyguifan 开发产出规范（v1.0.2 · 低耗技能版）

由《Qyguifan 规范（合并版）》技能化而来：规则原文逐字保留，只改加载结构。SKILL.md 常驻模式、三条硬规则、行为边界、开工顺序与环节路由；19 节细则原文拆进 references 七个文件，到达环节再读。手机、电脑两端通用。

## 目录结构
- SKILL.md —— 唯一规则源（常驻核心＋路由）
- references/project-lib.md —— 根目录、结构树、项目库文档（原 §7–9）
- references/source-docs.md —— 源码文档、测试调试（原 §10–11）
- references/tools.md —— 工具索引与模板（原 §12）
- references/release.md —— 版本、归档、备份（原 §13–15）
- references/ui.md —— UI 统一（原 §16）
- references/memory.md —— 长期记忆（原 §17）
- references/closing.md —— 收尾清单、速记（原 §18–19）
- scripts/build.py —— 单源生成脚本
- global-redlines.md —— 全局兜底红线（脚本生成，勿手改）
- assets/qyguifan-单文件合并版.md —— 自包含合并版（脚本生成，勿手改），章节指引，供不支持技能目录的平台粘贴
- README.md —— 本文件，随包分发，不参与规则加载

打包：zip 根即技能根（SKILL.md 与 references、scripts、assets 同级），包名 `qyguifan.zip`，不带版本号。

### 打包形态（zip 根即技能根）
平台只允许两级目录（`根目录/二级目录/文件`），所以包内不再套 `qyguifan/` 一层，否则 `references/*.md` 会变成三级目录被拒。

- 导入端自动解压到同名目录：直接上传 `qyguifan.zip`，正常。
- 导入端就地解压到技能扫描根：先手工建 `qyguifan/` 目录，再把包内文件解压进去；否则 `SKILL.md`、`README.md`、`assets/`、`scripts/` 会散在扫描根，与其他技能混在一起。
- 首次安装后确认一次：技能目录里应是 `qyguifan/` 一个条目，不是四个裸条目。本机未做真机导入验证，属【待确认】。

## Token 实测（cl100k 分词器，GPT 系口径；其他模型中文效率不同，作对比基准）
- 原合并版全量常驻：3417 tokens。
- 新常驻核心：1458 tokens，降 57.3%（v1.0.1 为 1429，v1.0.2 补第 0 步 +29）。
- 典型会话＝核心＋1~2 份细则，约 1700~2600 tokens；全部细则加载的极端情况 4293 tokens。
- 兜底红线 1364 字符（≤2000）；单文件合并版 4780 字符。

## 单源维护
SKILL.md 与 references 是唯一规则源。global-redlines.md 与 assets 下的合并版由 scripts/build.py 生成，不手写第二份。改规则流程：只改源文件，在 qyguifan 目录下运行 python3 scripts/build.py。脚本自检：合并版无外部路径引用、不残留 references 与兜底字样、兜底含降级句且不超 2000 字、路由无断链。产物只落技能内，不写上级目录。

## 部署
### 电脑端：WorkBuddy
- 常见约定路径：用户级 ~/.workbuddy/skills/qyguifan/，项目级 <项目>/.workbuddy/skills/qyguifan/。
- 核实提示：上述为常见约定，未必官方标准；安装前以应用内实际技能目录或官方文档为准，不一致时以平台实际为准。
- 放入 qyguifan 整个文件夹（SKILL.md＋references＋scripts＋assets），或上传 `qyguifan.zip`；新开会话自动发现。

### 电脑端：DeepSeek Harness（DSH）
- 项目级：<repo>/.dsh/skills/qyguifan/ 或 <repo>/.agents/skills/qyguifan/；用户级：~/.dsh/skills/qyguifan/ 或 ~/.agents/skills/qyguifan/。
- 必须 qyguifan/SKILL.md 一层结构，不支持递归嵌套；靠扫描目录发现，无需安装命令。
- 全局提示词整体约 4000 字、单段约 2000 字：只粘 global-redlines.md 正文（1294 字），不要塞完整技能正文。

### 手机端：支持技能目录的 AI App
- 把 qyguifan 文件夹整个放进该 App 技能目录（设置或文件管理内），不改名、不拆散；只接受技能包的 App 直接上传 zip。

### 手机端：不支持技能目录的 AI App
- 优先粘 global-redlines.md 进自定义指令；技能不存在时按兜底原则执行、细则从简，不会卡住。
- 需要完整规则时粘 qyguifan-单文件合并版.md，内部引用已改为章节指引，无需外部文件。
- 无命令执行能力的环境：备份等动作按规范转为操作清单交用户执行。

## 版本说明
技能包自身版本 1.0.2。项目版本递增按 references/release.md 的版本规则执行（+0.01/+0.1/+1，按项目已有格式），两者互不混用。

| 版本 | 变更 |
|------|------|
| 1.0.2 | 收尾清单引入 `N/A`：未发生的环节标 N/A 并写明原因，不补做不造假（对应"未授权测试不写""无变更不备份"两条细则）；开工顺序补第 0 步，`项目路径.md` 不存在时先问路径再建档；合并版删除"技能不可用"降级句（粘贴件无此前提）；`description_en` 由 474 压到 344 字符；README 补打包形态说明 |
| 1.0.1 | 补齐平台必填 frontmatter（display_name、display_name_en、description_zh/en、agent_created、user-invocable、argument-hint）；合并版三处自指改指向本文件章节；构建产物移入 assets/，不再写上级目录；删除结构树中已不存在的 规范.md；重打包为 qyguifan.zip（根即技能根） |
| 1.0.0 | 首发，由合并版技能化，单源＋渐进加载 |

## 使用
加载即接受规则，不自动执行，有业务指令才执行；默认执行模式，用户说「评审/只讨论/先别动」切评审模式。开工按顺序读 项目路径.md、AGENTS.md、工具索引，再按环节路由读细则。收尾按 closing.md 逐项过清单。