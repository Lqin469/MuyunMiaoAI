# 开发沙盒与终端

## Mychangwu 工作区

- 默认目录：`/storage/emulated/0/Mychangwu`；未授予「所有文件访问权限」时回退到应用专属外部目录，保证功能可用。
- 目录结构：应用 / 代码 / 文档 / 图片 / 数据 / 其他，AI 写入文件时按扩展名自动分类。
- 「更多功能 → 产出的文件」或「开发沙盒」页可浏览产物、按分类筛选、点击预览、逐个删除。

## AI 沙盒工具

AI 通过 `<<<DEV_CALL>>>` 标记调用以下本地工具：

- `write_file`：写入文件（自动分类，可带 project 项目子目录）
- `read_file` / `list_files` / `make_dir` / `delete_file`
- `run`：预览运行 HTML/图片，或执行基础命令（mkdir / ls / cat / echo > / pwd / rm）
- `preview`：准备预览
- `browse` / `subagent` / `phone_*`：浏览器、子代理、手机控制
- `env_*`：内置环境与统一工具目录（见下一节）

## 内置终端

- 入口：更多功能 → 终端。
- 默认运行沙盒基础命令；在「设置 → 设备控制与权限」启用 Root 后切换为 Root shell（需设备已 Root 且授权）。
- 输入 `help` 查看可用命令，`clear` 清屏。

## 权限

把产物保存到公共 `Mychangwu` 需要「所有文件访问权限」。在开发沙盒页的提示卡中点击授权，或到系统设置中开启后返回应用即可自动检测。
