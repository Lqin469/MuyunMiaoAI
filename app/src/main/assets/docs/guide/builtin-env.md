# 内置环境与统一工具目录

## 真实 Linux 基础环境

应用内置了真正的 Alpine Linux 3.21（PRoot 虚拟化，APK 自带 arm64-v8a 与 x86_64 rootfs 资产）：

- 首次使用时离线释放到应用私有目录 `filesDir/linux/rootfs`，不需要联网下载；应用启动后会在后台自动预释放，减少手动初始化步骤；
- 通过 PRoot 运行真实 Linux 用户态，可以执行 `apk add`、`sh`、`java`、`node`、`python3` 等真实命令；
- Mychangwu 工作区自动挂载到容器内 `/root/workspace`，统一环境/工具目录挂载到 `/root/env`，安卓共享存储挂载到 `/sdcard`（`/sdcard/Mychangwu` 即工作区），AI、终端和工具操作同一批文件；共享存储的读写范围取决于系统授予的「所有文件访问权限」；
- 在「更多功能 → 内置环境」中可初始化 Linux 环境并「检测沙箱挂载与读写」（实际写入/读回/删除测试文件并列出安卓目录），终端页直接连接真实 Linux 容器（工作区 /root/workspace），与 AI 的 env_call 共用同一容器环境。

## 四套内置环境

| key | 名称 | 容器内真实安装内容 |
|---|---|---|
| android | Android 应用开发环境 | OpenJDK 17 JDK（java / javac）、Android cmdline-tools（sdkmanager）、platform-tools（adb）、platforms;android-36 / 35 / 34、build-tools;36.0.0 / 35.0.0 / 34.0.0、Gradle 8.11.1（arm64 自动替换 ARM 版 aapt2/zipalign/apksigner/d8） |
| quick | 快速开发工具环境 | Node.js / npm、Python 3 / pip、Git、curl、unzip / zip、bash |
| reverse | 逆向开发环境 | OpenJDK 17 JRE、Python 3、unzip、apktool 2.11.1、jadx 1.5.1 |
| compile | 编译 APK 与其他内容环境 | OpenJDK 17（java / javac / jar）、Kotlin 编译器 2.0.21（kotlinc / kotlin）、zip / unzip、bash |

安装 = 在真实 Alpine Linux 容器内执行 `apk add` 与工具下载（安装前自动测速切换最快 Alpine 镜像源），不再生成宿主机自检脚本。安装/下载过程会在「内置环境」页与 AI 对话中的工具行（执行中工具行实时刷新阶段/百分比/已用时）显示**实时进度**（当前阶段、百分比；URL 下载同时显示已下载 / 总字节数、日志尾部）与**取消下载**按钮：点击取消会立即终止容器进程或断开下载连接，删除 `.part` 临时文件与半成品目录、清除未完成的安装标记，界面恢复为未安装状态后可重新安装；同一时间只允许一个安装/下载任务。Android 环境首次安装需要下载 SDK 与 Gradle（腾讯镜像失败自动切 Google/Tencent 源），耗时较长（最长约 30 分钟），请保持网络连接；中断后再次 `env_install env=android` 会续装。容器内执行 Gradle 超时放宽到 15 分钟，工具输出保留头尾（避免看不到尾部报错）；构建成功后在项目目录生成 `app/build/outputs/apk/debug/app-debug.apk` 并复制为 `app-debug.apk` 便于交付。

## 下载加速与本地一键添加（v0.1.48）

- **软件源自动测速**：每次安装内置环境前并行探测华为云 / 清华 / 中科大 / 腾讯云 / 阿里云 / Alpine 官方六个镜像（3 秒窗口），自动把最快的源写入容器 `/etc/apk/repositories`，进度卡实时显示当前软件源；15 分钟内复用测速结果。Linux 容器统一环境目录同时挂载到 `/root/env`，本地导入的脚本/工具可直接在容器内执行。
- **apk 安装修复（v0.1.51，参考 Aiqyll 快速配置）**：Android targetSdk 29+ 下 SELinux 禁止应用创建硬链接，`apk` 安装含硬链接条目的包（如 unzip 的 `usr/bin/zipinfo`）会报 `Permission denied` / `failed to rename usr/bin/.apk.*`。现在 PRoot 统一启用 `--link2symlink` 扩展，把容器内硬链接自动替换为等价符号链接；安装脚本改为「清理残留 → `apk update` → `apk fix`（修复上次中断的半安装包）→ `apk add --no-cache`」，首次失败时输出 `df -h` / `free -m` 资源信息并再次 `apk fix` 后用 `-v` 重试；失败回退只匹配真正的网络/镜像错误，避免权限类失败误触发整轮重装。
- **沙箱自检（v0.1.51）**：`env_check` 工具与「内置环境 → 检测沙箱挂载与读写」会在容器内检查 `/root/workspace`、`/root/env`、`/tmp`、`/sdcard` 是否存在并执行「写入 → 读回 → 删除」实测，同时输出宿主侧目录权限、`uname -a`、`ls /sdcard` 与工作区列表；必需目录读写失败时返回失败与详细日志，`/sdcard` 不可写仅提示（通常是未授予所有文件访问权限）。
- **环境缺失检测与下载恢复（v0.1.50）**：调用 `env_install`/`env_call` 前会先检测设备架构、rootfs 资产、PRoot 运行库与目标环境是否已安装，缺失时直接返回清晰原因与修复步骤；内置环境安装失败且疑似网络/镜像问题时自动切换备用 Alpine 镜像重试；`env_install name=... url=...` 下载对网络异常/429/5xx 自动重试 3 次，保留 `.part` 断点并用 Range 续传，取消时仍会清理临时文件。
- **apk 安装加固与报错详情**：容器内先执行 `df -h / /tmp` 与 `free -m` 确认磁盘/内存，再 `apk fix`、`apk update --no-check-certificate`，并以 `apk add --no-cache --no-check-certificate` 安装；若仍失败，自动用 `apk add -v` 重试抓取详细错误输出。失败信息会包含从日志提取的报错摘要与日志尾部，「内置环境」页和 AI 对话的工具行都提供「报错日志详情 · 点击复制」，一键复制完整日志排查。不要在对话中调用 `shell_exec`，容器内命令统一用 `env_call name=<环境> command="..."` 执行。
- **本地一键添加安装**：「更多功能 → 内置环境」新增「本地一键添加环境 / 工具」卡片：
  1. 选择本地 `zip` / `tar.gz` / `tgz` 压缩包或单个脚本、二进制文件；
  2. 确认名称与类型（本地环境 / 工具，压缩包可选自动解压或仅登记文件）；
  3. 点击「一键安装」即可离线导入到 `MuyunData/环境/local/`，自动探测 `run.sh` / `start.sh` / `main.py` / `main.js` 等启动脚本、添加执行权限并写入 `manifest.json` / `工具清单.md`，无需联网下载；取消/失败会清理半成品。
- 已有安装/下载任务进行中时再次点击安装会提示等待或先取消，不会并发写入损坏环境。

## 统一目录与记录

- 统一记录目录：`MuyunData/环境/`；
- `manifest.json`：机器可读清单（名称、类型、环境、入口、来源、大小、安装时间、最近调用时间）；
- `工具清单.md`：人工可读清单表格与真实 Linux 环境状态；
- AI 下载/登记的工具文件同样存放在 `MuyunData/环境/<env>/`。

## AI 如何直接调用（不重复下载 / 安装）

- `env_list`：查看真实 Linux 基础环境状态、沙箱挂载映射（`/root/workspace`、`/root/env`、`/sdcard`）、内置环境是否已安装、已登记工具记录。
- `env_check`：检测沙箱环境——容器信息、安卓目录挂载与各目录真实文件读写测试结果；怀疑挂载/权限/读写异常时先调用它。
- `env_install`：安装内置环境 `env=quick/compile/reverse/android/all`；或下载工具 `name + url`；或登记工作区已有文件 `name + path`。已存在/已安装会直接复用，不重复下载。
- **下载安全（v0.1.60）**：`env_install` 下载工具只接受 `https://` 地址，且必须同时提供 `sha256`（工具发布页给出的 SHA-256）；下载后校验不一致会删除文件并报错，未提供校验则不会保留/设为可执行。
- **说明**：内置 Alpine/PRoot 环境是「真实 Linux 开发环境」而非安全沙箱，容器内可读写已授权的共享存储目录；不要用它运行来源不明的命令。
- `env_call`：在真实 Linux 容器内直接执行已安装环境或工具：`name` 传环境 key 或工具名，`command` 可选（例如 `node -v`、`javac Hello.java`、`apktool d /root/workspace/应用/xxx.apk`）。
- `env_remove`：移除环境安装标记或删除工具文件及记录。
- 环境/工具调用最近时间 60 秒内重复触发不会反复重写 `manifest.json`，避免连续工具调用时频繁写盘。

## 自定义删除

「更多功能 → 内置环境」和「设置 → 存储空间」的「内置环境与工具」区域会列出每一项及其占用，可逐项删除并确认；删除内置环境只移除其安装标记（共享 Linux 基础环境保留，可重新安装），删除工具会清理文件并同步更新清单。
