# 设备控制与权限（直连工具 · 真实权限 · 无需 MCP）

入口：**设置 → 设备控制与权限**，或 **更多功能 → 设备控制与权限**。

## v0.1.55 工具架构

- 所有内置能力都是 **AI 直接通过 `<<<DEV_CALL>>>` 调用的工具**，不注册 MCP 服务，也不需要 `<<<MCP_CALL>>>`。
- 旧对话或模型习惯输出的 `<<<MCP_CALL>>>`（server=内置工具/内置逆向与系统能力/设备界面，tool=ui_dump / screen_foreground / app_launch / send_message / apk_verify_v2 / axml_dump / dex_* 等）会自动翻译成直连 DEV_CALL 执行并把标记从正文剥离；无法识别的才会给出纠正提示并让模型重试。

### 系统控制与设备自动化（参考 Aiqyll RootTool/ShizukuTool 与 dsh-Go AndroidShell / tool catalog 设计）

- `device_shell`：真实系统命令执行。权限模式 `auto`（默认）严格按「有 Root 先用 Root，没有 Root 用 Shizuku」；也可在设置页选 `root`/`shizuku`/`accessibility`。每次执行都真实校验 `su id` 返回 uid=0（Root）或 Shizuku binder 存活 + 已授权；未授权返回可操作提示。
- `device_ui`：原生无障碍界面自动化——`screen` / `dump` / `texts` / `click` / `long_press` / `type` / `clear` / `send` / `tap` / `swipe` / `scroll` / `back` / `home` / `recents` / `notifications` / `key` / `open` / `apps` / `app_info` / `wait` / `screenshot` / `send_message` / `intent`（闹钟/计时器/日历/拨号/短信草稿/分享/导航/系统设置页）/ `clipboard_get` / `clipboard_set`。
- `app_send_message`：打开应用并按联系人发送消息。精确解析应用（QQ→com.tencent.mobileqq、微信→com.tencent.mm，不会再误开「QQ邮箱」）；搜索入口多点候选 + 无文字搜索栏点击顶部栏兜底 + 手势坐标点击兜底（修复微信首页搜索栏不响应 ACTION_CLICK）；联系人资料页自动点「发消息」进入聊天；底部发送按钮专用匹配、表情面板自动收起、输入法回车兜底。
- 参数兼容：嵌套 `arguments/args`（对象或 JSON 字符串）与 `recipient/contact_name/to`、`content/msg` 等别名统一归一。

### 文件写入与编辑（参考 Aiqyll FileTools / EditFileTool）

- `write_file` / `append_file` / `edit_file`（old_string→new_string 精确替换，可选 replace_all）/ `read_file` / `list_files` / `search_files`（文本搜索返回 路径:行号: 内容）/ `delete_file` / `make_dir` / `preview`。
- 默认操作 Mychangwu 工作区；也可传 `/storage/emulated/0/...`（或 `/sdcard/...`）绝对路径操作共享存储。写入/编辑/删除共享存储需要「所有文件访问权限」，禁止 Android/data 与 Android/obb；写入/编辑/删除工具行显示「+N 字 / -N 字」变更量。

### 逆向分析（原生重写，参考 Aiqyll reverse-engineering 技能流程）

- `apk_info`：PackageManager 解析包名/版本/SDK/权限/组件/启动入口/文件 SHA-256/签名证书 SHA-256。
- `apk_analyze`：一键深度分析 = 包信息 + ZIP 结构 + DEX 类/方法/字段统计 + v1/v2/v3 签名方案。
- `apk_verify`（兼容旧名 `apk_verify_v2`）：检测 META-INF v1 与 APK Signing Block 的 v2(0x7109871a)/v3(0xf05368c0) 并输出证书 SHA-256。
- `axml_dump`：原生解析二进制 AndroidManifest.xml（字符串池/资源映射/元素/属性/值类型），无需 apktool/aapt2。
- `dex_info` / `dex_strings` / `dex_search`：原生解析 classes*.dex 的类描述符、字符串表与关键字搜索。
- 需要反编译 Java/Smali / 重打包签名时：先 `env_install env=reverse`（内置 Alpine 环境安装 apktool/jadx），再 `env_call name=reverse command="jadx -d /root/workspace/out <apk>"`。

## 权限真实获取

- 所有文件访问：读取 `Environment.isExternalStorageManager()`（Android 11+）。
- 无障碍：系统设置已启用 **且** `MiaoAccessibilityService` 实例已连接（onServiceConnected）才算真实可用；设置页/引导页会区分「未开启」「系统已开启但服务未连接」。
- Shizuku：要求 binder 存活 + `Shizuku.checkSelfPermission()` 已授权；页内点「授权」直接发起应用内授权弹窗。
- Root：每次检测/刷新先清缓存执行 `su -c id`，输出含 `uid=0` 才算已授权。
- 新用户首次启动会进入「开启所需权限」页（右上角「跳过」），所有状态实时探测并可直接在当前页发起授权。
- 全部能力运行在应用权限与 Android 系统限制之内；权限不足时工具返回明确授权引导，不会伪造结果。

## v0.1.56 补充

- `app_send_message` 支持会话列表序号：`contact` 可为「第一个 / 列表第一个 / 第N个 / 第2个人」，或 `index=N`；先按控件树取第 N 个会话行，控件树不可读时截图 OCR 取第 N 行并坐标点击，之后自动进入聊天/资料页点「发消息」并发送。
- 截图识别点击：`device_ui` 新增 `action=ocr`；`screen`/`dump`/`texts` 在控件树无文字时自动本地 OCR 返回「文字 + 中心坐标」；`click(text)` 控件未命中时自动 OCR 定位并点击文字中心。OCR 使用 ML Kit 中文离线模型（随包，不联网上传）。
- 截图文件在任务结束后自动删除；OCR 兜底截图只在内存识别不落盘。

## v0.1.57 界面自动化增强（参考高星开源项目 Mika）

- **observe**：一次返回前台应用 + 控件树（可见文本节点数，少于 3 个标注「树可能不完整」）+ 本地截图 OCR 文字与中心坐标，界面读不懂时优先调用。
- **scroll**：先找可滚动节点执行 `ACTION_SCROLL_FORWARD/BACKWARD`（支持 `amount=1-5`），无节点或无效再回退手势滑动；对比滚动前后可见文本，返回「内容已变化 / 可能已到底」，不再把正常到底误判为工具失败。
- **find**：在当前屏与向下滚动中查找文字（max_scrolls 默认 5），不直接点击，返回中心坐标与边界供 `tap` 或 `click`；控件树不可读时用截图 OCR 查找。
- **wait**：支持 `text` + `present=true/false` + `timeout_ms` 等待界面文字出现/消失；不传 text 时保持毫秒等待。
- **screen / dump / texts**：控件树文本稀疏（<3 个）时自动补充截图 OCR；OCR 不可用但读到了界面结构时仍返回成功并说明原因，避免误报失败。
- 工具调用标记容错：`<<</DEV_CALL>>>`、`</DEV_CALL>>>`、裸 JSON 工具块均可解析执行并从正文剥离。
