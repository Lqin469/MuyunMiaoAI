# 内置环境与统一工具目录

## 真实 Linux 基础环境

应用内置了真正的 Alpine Linux 3.21（PRoot 虚拟化，APK 自带 arm64-v8a 与 x86_64 rootfs 资产）：

- 首次使用时离线释放到应用私有目录 `filesDir/linux/rootfs`，不需要联网下载；应用启动后会在后台自动预释放，减少手动初始化步骤；
- 通过 PRoot 运行真实 Linux 用户态，可以执行 `apk add`、`sh`、`java`、`node`、`python3` 等真实命令；
- Mychangwu 工作区自动挂载到容器内 `/root/workspace`，AI、终端和工具操作同一批文件；
- 在「更多功能 → 内置环境」中可初始化 Linux 环境并「测试运行 uname -a」，在终端页会自动优先使用真实 Linux 环境（可输入「模式」切回沙盒命令）。

## 四套内置环境

| key | 名称 | 容器内真实安装内容 |
|---|---|---|
| android | Android 应用开发环境 | OpenJDK 17 JDK（java / javac）、Android cmdline-tools（sdkmanager）、platform-tools（adb）、platforms;android-36 / 35 / 34、build-tools;36.0.0 / 35.0.0 / 34.0.0、Gradle 8.11.1（arm64 自动替换 ARM 版 aapt2/zipalign/apksigner/d8） |
| quick | 快速开发工具环境 | Node.js / npm、Python 3 / pip、Git、curl、unzip / zip、bash |
| reverse | 逆向开发环境 | OpenJDK 17 JRE、Python 3、unzip、apktool 2.11.1、jadx 1.5.1 |
| compile | 编译 APK 与其他内容环境 | OpenJDK 17（java / javac / jar）、Kotlin 编译器 2.0.21（kotlinc / kotlin）、zip / unzip、bash |

安装 = 在真实 Alpine Linux 容器内执行 `apk add` 与工具下载，不再生成宿主机自检脚本。安装/下载过程会在「内置环境」页与 AI 对话中的工具行（执行中工具行实时刷新阶段/百分比/已用时）显示**实时进度**（当前阶段、百分比；URL 下载同时显示已下载 / 总字节数、日志尾部）与**取消下载**按钮：点击取消会立即终止容器进程或断开下载连接，删除 `.part` 临时文件与半成品目录、清除未完成的安装标记，界面恢复为未安装状态后可重新安装；同一时间只允许一个安装/下载任务。Android 环境首次安装需要下载 SDK 与 Gradle（腾讯镜像失败自动切 Google/Tencent 源），耗时较长（最长约 30 分钟），请保持网络连接；中断后再次 `env_install env=android` 会续装。容器内执行 Gradle 超时放宽到 15 分钟，工具输出保留头尾（避免看不到尾部报错）；构建成功后在项目目录生成 `app/build/outputs/apk/debug/app-debug.apk` 并复制为 `app-debug.apk` 便于交付。

## 统一目录与记录

- 统一记录目录：`MuyunData/环境/`；
- `manifest.json`：机器可读清单（名称、类型、环境、入口、来源、大小、安装时间、最近调用时间）；
- `工具清单.md`：人工可读清单表格与真实 Linux 环境状态；
- AI 下载/登记的工具文件同样存放在 `MuyunData/环境/<env>/`。

## AI 如何直接调用（不重复下载 / 安装）

- `env_list`：查看真实 Linux 基础环境状态、内置环境是否已安装、已登记工具记录。
- `env_install`：安装内置环境 `env=quick/compile/reverse/android/all`；或下载工具 `name + url`；或登记工作区已有文件 `name + path`。已存在/已安装会直接复用，不重复下载。
- `env_call`：在真实 Linux 容器内直接执行已安装环境或工具：`name` 传环境 key 或工具名，`command` 可选（例如 `node -v`、`javac Hello.java`、`apktool d /root/workspace/应用/xxx.apk`）。
- `env_remove`：移除环境安装标记或删除工具文件及记录。
- 环境/工具调用最近时间 60 秒内重复触发不会反复重写 `manifest.json`，避免连续工具调用时频繁写盘。

## 自定义删除

「更多功能 → 内置环境」和「设置 → 存储空间」的「内置环境与工具」区域会列出每一项及其占用，可逐项删除并确认；删除内置环境只移除其安装标记（共享 Linux 基础环境保留，可重新安装），删除工具会清理文件并同步更新清单。
