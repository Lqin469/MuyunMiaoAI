# 设备控制与权限（直连工具 · 无需 MCP）

入口：**设置 → 设备控制与权限**，或 **更多功能 → 设备控制与权限**。

## v0.1.54 工具架构

- 所有内置能力都是 **AI 直接通过 `<<<DEV_CALL>>>` 调用的工具**，不再注册为 MCP 服务，也不使用 `<<<MCP_CALL>>>` 标记；外部 MCP 仅在用户自行添加外部服务器时可用。
- 已移除旧的 phone_*、screen_*、input_* 重复工具与内置 MCP 引擎条目，只保留以下直连工具：
  - `app_send_message`：打开应用并按联系人发送消息（`app` / `contact` / `message`，可选 `send=false` 仅输入）。
  - `device_ui`：通用界面自动化——`screen` / `dump` / `texts` / `click` / `long_press` / `type` / `clear` / `send` / `tap` / `swipe` / `scroll` / `back` / `home` / `recents` / `notifications` / `key` / `open` / `apps` / `app_info` / `wait` / `screenshot` / `send_message`。
  - `device_shell`：以 Root 或 Shizuku 授权执行系统 shell 命令。
  - 开发沙盒与内置环境：`write_file` / `append_file` / `read_file` / `list_files` / `make_dir` / `run` / `preview` / `delete_file` / `browse` / `subagent` / `env_*` / `data_list`。

## 所需权限

| 能力 | 所需权限 |
|---|---|
| 开发沙盒与内置环境（含 Alpine 容器） | 无需额外权限（写入 Mychangwu 需要所有文件访问权限以保存到公共目录） |
| 应用发消息 / 界面自动化 | 无障碍服务（或 Root） |
| 系统命令 `device_shell` | Root 权限或 Shizuku 已授权 |

权限授权位置：
- **所有文件访问权限**：本页「去授权」按钮，或系统「所有文件访问 → 沐云杪AI」；
- **无障碍服务**：本页「去开启」，或系统「无障碍 → 沐云杪AI」；
- **Shizuku**：本页点「授权」直接在当前页面弹出 Shizuku 授权框（已接入 Shizuku-API 13.1.5 与 ShizukuProvider，无需跳转 Shizuku 应用）；Root 可直接检测 su 可用性。

## 应用自动化能力（v0.1.54 增强）

- 应用名精确解析：内置别名（QQ → com.tencent.mobileqq、微信 → com.tencent.mm、QQ邮箱 → com.tencent.androidqqmail 等）优先，避免「QQ」被模糊匹配成「QQ邮箱」。
- `app_send_message` 流程：启动应用 → 点击搜索入口（排除「搜索表情」等干扰）→ 输入联系人 → 精确匹配联系人条目 → 若进入资料页自动点击「发消息」进入聊天 → 输入消息 → 点击底部发送按钮并校验输入框已清空；发送按钮只在屏幕底部对话区匹配，表情面板打开时会先收起再重试，仍找不到则改用输入法回车提交。
- `device_ui` 的 `open` 同样复用精确应用解析；`click` 优先精确文本与可点击节点；`type` 支持 `submit=true` 直接提交；新增 `long_press` / `scroll` / `clear` / `send` / `apps` / `app_info` / `key` 等动作。

## 使用建议

- 发消息可直接说「打开 QQ 给张三发消息：明天上午十点开会」，AI 会调用 `app_send_message`；消息内容缺失时 AI 会先向你确认，不会臆造。
- 需要系统命令时 AI 调用 `device_shell`；普通容器内命令仍用 `env_call`；未授权时工具会返回明确授权引导，不会伪造结果。
- 全部能力运行在应用权限与 Android 系统限制之内。
