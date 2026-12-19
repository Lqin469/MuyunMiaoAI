# 开发沙盒与终端

## Mychangwu 工作区

- 默认目录：`/storage/emulated/0/Mychangwu`；未授予「所有文件访问权限」时回退到应用专属外部目录，保证功能可用。
- 目录结构：应用 / 代码 / 文档 / 图片 / 数据 / 其他，AI 写入文件时按扩展名自动分类。
- 项目开发：`path` 一律写相对项目根的路径（如 `app/build.gradle`），`project` 填项目名；系统统一落为 `<分类>/<项目名>/<相对路径>`，写入/读取/运行/删除同一套解析规则，写完读取不会再出现路径对不上。
- 单次任务最多可连续执行 120 次开发工具调用，模型可一轮输出多个 `write_file` 调用块，多文件项目/整套 Android 工程可一次开发完成。
- 输出方式参考 Aiqyll / dsh-Go：模型输出与思考原样流式展示，不做自动续跑或催促重发；工具调用按协议解析并执行，工具结果原样回填后由模型继续。
- 未知/占位工具名（如 dev_call_placeholder）会把可用工具清单与正确格式返回给模型要求重试。
- Java 实时预览：交付卡片点击 `.java` 文件即可实时渲染界面画面——Android Activity 自动解析 `setContentView(R.layout.xxx)` 对应布局 XML（含 `findViewById().setText()` 文案覆盖）或源码里的程序化控件；Java Swing 自动生成桌面窗口预览；Service/工具类显示类结构与方法预览；文件改动自动刷新，并可在预览底部展开查看源码。
- 多语言实时预览（v0.1.45）：`.py` / `.c` / `.h` / `.cpp` / `.cc` / `.cxx` / `.hpp` / `.hh` / `.cs` / `.kt` 同样支持点击交付文件直接渲染界面画面——Python（Tkinter / ttk、PyQt5·6 / PySide2·6、Kivy）、C / C++（GTK3、Win32、Qt Widgets、Dear ImGui）、C#（WinForms / WPF / MAUI 风格控件）、Kotlin（Jetpack Compose）；没有界面的源码显示类/函数结构预览，文件改动 500ms 内自动刷新，底部可展开源码。
- 「更多功能 → 产出的文件」或「开发沙盒」页可浏览产物、按分类筛选、点击预览、逐个删除。

## AI 沙盒工具

AI 通过 `<<<DEV_CALL>>>` 标记调用以下本地工具：

- `write_file`：写入文件（自动分类，可带 project 项目子目录；同名覆盖）
- `append_file`：向已有文件追加内容（不存在自动新建），大文件分段写入/从截断处续写；也兼容 `write_file` 带 `"append":true`
- `read_file`：读取文件（可选 `offset` 起始行、`limit` 字符数）；小文件（≤24KB）会从 `offset` 起一次返回完整剩余内容，不会误截断；大文件按 `limit` 分段并提示下一段 `offset`；`list_files` / `make_dir` / `delete_file`
- `run`：预览运行 HTML/图片/Java（实时 UI 预览），或执行基础命令（mkdir / ls / cat / echo > / pwd / rm）
- `preview`：准备预览
- `browse` / `subagent`：浏览器、子代理
- `env_*`：内置环境与统一工具目录（见下一节）

## 协议纠偏与防截断（v0.1.43）

- 唯一调用语法：`<<<DEV_CALL>>>` + JSON + `<<<END_DEV_CALL>>>`；解析器只接受白名单真实工具名，`dev_call` / `dev_call_placeholder` 等占位名会返回格式模板与白名单并要求立即用真实工具重试；若占位调用参数里已带 `path/content/command` 或嵌套 `arguments`，会自动纠正为对应的真实工具执行。
- 输出方式：模型输出与思考原样流式展示，不做自动续跑或催促重发；任务状态只在模型明确声明完成时才标「已完成」，仅交付文件不会算任务完成。
- 截断处理：大文件先 `write_file` 写前半，再 `append_file` 分段追加；写入后检测未闭合括号/省略标记并提示补全；`read_file` 小文件一次完整返回，大文件超长给出下一段 `offset` 提示（且不会建议对已有文件用 append_file）；工具调用标记不完整/JSON 损坏时自动要求重发合法调用。
- 长任务可见性：工具调用会立即显示「执行中」工具行并实时刷新进度/已用时；环境安装/下载在执行中显示阶段、百分比、已下载字节与日志尾部；点停止或插话会中断正在进行的安装/下载并清理临时资源。

## 内置终端

- 入口：更多功能 → 终端。
- 默认运行沙盒基础命令；在「设置 → 设备控制与权限」启用 Root 后切换为 Root shell（需设备已 Root 且授权）。
- 输入 `help` 查看可用命令，`clear` 清屏。

## 权限

把产物保存到公共 `Mychangwu` 需要「所有文件访问权限」。在开发沙盒页的提示卡中点击授权，或到系统设置中开启后返回应用即可自动检测。
