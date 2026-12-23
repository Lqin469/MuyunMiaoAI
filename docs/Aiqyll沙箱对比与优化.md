# Aiqyll 沙箱对标分析与容器统一改造（v0.1.84）

> 目标：清理旧的容器/沙箱实现与外部部署脚本，只保留应用内正在维护的 Alpine Linux（PRoot）沙箱容器；对标 Aiqyll（V2.22，GPL-3.0）容器实现做低功耗与稳定性优化。

## 一、清理范围与结果

### 1. 删除的旧容器 / 沙箱实现

| 对象 | 类型 | 原因 |
|---|---|---|
| `scripts/termux/`（README、setup、agent-enter、sync-outputs、boot/profile、launchers、agent_openai_tools.py、config 等 13 个文件） | 外部部署脚本/配置 | 与当前应用内 PRoot 沙箱并行的另一套「Termux + proot-distro」容器方案，按「只保留当前沙箱容器」统一清理 |
| `app/src/main/java/com/muyun/miao/core/dev/BuiltinShell.kt` | 旧伪 shell 沙箱代码 | v0.1.59 纯 Kotlin 模拟命令（非真实 Linux 容器），与 Alpine PRoot 容器重复且行为不一致 |

### 2. 清理的引用与配置

- `ui/TerminalScreen.kt`：重写为**仅连接 Alpine Linux 容器**的终端；移除「内置沙箱 / Root」模式切换、`BuiltinShell`、`PrivilegedShell`、`ShizukuSupport` 引用；未就绪时自动离线初始化 +「初始化容器」重试；保留 `tourAnchor("terminal.modes")` 锚点。
- `MainActivity.kt`：`TerminalScreen` 调用签名同步。
- `ui/Navigation.kt`、`ui/manual/SpotlightTour.kt`、`ui/manual/ManualCatalog.kt`：终端页面说明改为 Alpine 容器终端。
- `ui/ChatScreen.kt`、`MiaoViewModel.kt`：提示词/流量安装文案更新（说明充电 + WiFi 自动安装门控）。
- `README.md`、`app/src/main/assets/docs/guide/{dev-sandbox,builtin-env,chat,overview}.md`：移除旧内置伪 shell / Root 终端 / Termux 脚本相关说明，补充容器终端与低功耗说明。
- `.handoff/`、`docs/待开发.md`：当前状态与入口表去除 Termux 部署套件；历史版本日志保留历史记录（v0.1.83 记录为后来被 v0.1.84 清理）。

### 3. 保留的唯一沙箱容器与依赖核验

| 依赖项 | 路径 | 状态（`bash scripts/bootstrap.sh --verify-assets`） |
|---|---|---|
| Alpine 3.21 rootfs（arm64） | `app/src/main/assets/container/alpine-rootfs-arm64.bin` | OK（3,850,365 字节） |
| Alpine 3.21 rootfs（x86_64） | `app/src/main/assets/container/alpine-rootfs-x86_64.bin` | OK（3,507,952 字节） |
| PRoot 全套（arm64） | `app/src/main/jniLibs/arm64-v8a/{libproot, libproot-loader, libproot-loader32, libtalloc, libandroid-shmem}.so` | 5/5 OK |
| PRoot 全套（x86_64） | `app/src/main/jniLibs/x86_64/{同名 5 个 .so}` | 5/5 OK |
| 解压/执行条件 | `app/build.gradle.kts` `packaging.jniLibs.useLegacyPackaging = true` | 保持 PRoot 可从 nativeLibraryDir 执行 |
| 必需资产清单 | `dev-env.json` `requiredAssets`、`scripts/bootstrap.sh` 兜底清单 | 已补全为 14 项（原仅校验 rootfs + libproot.so） |

当前唯一执行环境链路：`LinuxEnv`（PRoot 解压/运行/进程树回收） + `DevEnvironment`（内置环境 `lite/reverse/compile/quick/android` 与统一工具目录） + `DevSandbox`（`env_list/env_check/env_install/env_call/env_remove` 与开发工具） + `TerminalScreen`（容器终端）。

## 二、Aiqyll 沙箱实现分析

Aiqyll 容器代码位于 `feature/agent/domain/container/` 与 `tool/container/`：

### 1. 核心模块与设计特点

| 模块 | 职责 | 设计特点 |
|---|---|---|
| `CommandEngine`（接口） | 抽象「在哪执行命令」：流式/同步/带退出码/不限幅/仅就绪时执行，并暴露初始化进度、shell 选择、就绪提示 | 本地 PRoot 与远程 SSH 同一接口解耦；`DelegatingCommandEngine` 按当前执行模式转发 |
| `LinuxContainerEngine` | PRoot 调用构造、执行、超时看门狗、取消回收、环境注入、初始化串行化、诊断日志 | ① 完整 argv：`-r rootfs -b /dev /proc /sys /system -0 --link-on-exit --kill-on-exit` + profile 额外绑定/参数；② `--link2symlink` 规避 SELinux 硬链接限制；③ `stdin=/dev/null` 防止等输入命令假超时；④ 看门狗独立 scope 处理超时（先 TERM 宽限 200ms 再 KILL），取消时递归 `/proc/<pid>/task/<tid>/children` 终止整棵进程树；⑤ 环境变量注入 `PROOT_TMP_DIR/PROOT_LOADER/PROOT_LOADER_32/LD_LIBRARY_PATH/HOME/PATH/TMPDIR/LANG/TZ/GIT_CONFIG_*`（safe.directory=*）；⑥ 容器诊断（rootfs/标记/proot/loader/provision 日志/磁盘/`/dev/ptmx`） |
| `ContainerInstaller` | rootfs 解压、proot 路径解析、自定义容器安装、重置、兼容性修复、DNS/resolv.conf | ① proot 必须来自 `nativeLibraryDir`（`useLegacyPackaging`）；② 自定义删除用 `NOFOLLOW_LINKS` 防符号链接下钻；重置先删标记避免半删被当已装；③ 解压防 zip-slip、保留 symlink/hardlink/权限位；④ `prootTmpDirFor(profile)` 按容器隔离；⑤ `repairRootfsCompatibility` 修 coreutils 权限 / node-glob 自引用；⑥ init 仅解压 rootfs，基础软件包由终端 provision 菜单按需安装，不启动自动联网装包 |
| `ContainerProfile` / `ContainerImageCatalog` / `ContainerOsDetector` | 可切换容器画像（内置 Alpine / 本地导入 / 远程 SSH）、镜像目录（源+架构 URL 模板）、OS ID 缓存 | 多容器隔离；profile 切换不重装共享用户数据（`aicodeDir` 挂 `/root/.aiqyll`）；系统目录放 `cacheDir` 可被系统清理 |
| `BoundedOutput` / `BoundedLineReader` | 输出内存保护 | 行级上限（`MAX_STREAM_LINE_CHARS`）防超长单行 OOM；输出保留头尾各 20k 字符、中间标注省略，另有 8MB 硬上限模式供 git diff 等结构化输出 |
| `ActiveCommandRegistry` | 按会话登记/杀掉活动命令进程 | 用户点停止时可立即杀进程，不依赖阻塞读的协程取消 |
| `ExecuteCommandTool` / `TerminalSessionTool`（`BackgroundTerminalTools.kt`） | Agent 工具层：同步/流式执行、后台常驻终端 start/send/key/read/close/notify | 带权限询问、危险命令检测与提权重试、流式输出推 UI、后台命令结束主动唤醒 AI、长驻交互会话（PTY） |
| `provision.sh` + `env-common.sh` | 容器内环境初始化/场景化安装（apk/apt/dnf/yum/pacman） | 单一脚本两入口（首次进终端初始化菜单 + `aiqyll` 命令随时装环境）；包管理/镜像换源/版本探测集中在公共库；诊断日志写宿主可见目录；初始化失败不阻塞进 shell |

### 2. 关键设计思想

1. **单一执行后端抽象 + 明确就绪状态**：所有命令走同一引擎，流式与同步共用进程构建逻辑；未就绪直接给引导而不是隐式重装。
2. **有界资源**：输出行/头尾/总长均有上限，不让模型工具或终端被大输出拖垮。
3. **进程生命周期可靠**：stdin `/dev/null`、`--kill-on-exit` + 后代进程树递归回收、独立看门狗、按 owner 杀进程。
4. **低功耗/低打扰初始化**：rootfs 只在首次解压，基础工具不自动启动下载，由进入终端时的菜单/命令按需安装；无操作时不后台运行容器。
5. **可诊断**：初始化前后打印结构化诊断（rootfs、proot、provision 日志、空间、`/dev/ptmx`），失败有证据。
6. **容器与用户数据分离**：rootfs 可重置/升级，skills/MCP/git 凭据放在独立绑定目录，不随 rootfs 丢失。
7. **明确边界**：PRoot 不是安全沙箱；自定义错误提示与根因日志可查。

## 三、当前沙箱对比与差距（v0.1.83 基线）

| 维度 | Aiqyll | 当前沐云杪AI（改造前） | 差距/风险 |
|---|---|---|---|
| 进程入口 | `CommandEngine` 抽象 + 本地/远程委托 | `LinuxEnv.run` 单一本地实现 | 无远程需求（当前仅本地），不强行引入接口层 |
| 长行输出 | `BoundedLineReader` 限幅 | `bufferedReader().readLine()` 无单行上限 | 超长单行可致大内存分配/OOM |
| 输出累积 | `BoundedOutput` 头尾各 20k、块式滑动 | `StringBuilder` 超 40 万字符做中间 delete | 长任务反复大字符串搬移，CPU/GC 偏高 |
| 取消/超时信号 | `/system/bin/kill -9` 逐节点 | 同样 fork `/system/bin/kill` 逐节点 | 回收进程树时额外 fork 多个进程，慢且耗电 |
| 轮询/等待 | 同步阻塞读 + 看门狗 | 主循环 20ms `queue.poll` 轮询 | 长命令 5 次/100ms 唤醒，低功耗角度偏高 |
| 环境变量 | TZ 跟随手机、`GIT_CONFIG_* safe.directory=*` 等 | 无 TZ（容器 UTC）、无 git safe.directory | 容器内时间不符、共享存储 git 可能 dubious ownership |
| shell 选择 | 已安装 bash 时优先 `/bin/bash` | 固定 `/bin/sh` | 用户/工具装 bash 后仍只能 sh |
| 就绪与初始化 | 唯一终端入口触发 rootfs 释放；基础包按需 | 启动预释放 rootfs + 自动依次装 4 套大环境（WiFi） | 未充电启动也持续下载/装包，耗电/耗流量 |
| 终端 | 容器终端（PTY，真实 shell） | 默认内置伪 shell 沙箱 + Linux/Root 切换 | 多套执行环境不一致、伪命令行为误导 |
| 输出/进程保护 | 有界输出、进程树回收、诊断 | 已有进程树回收、stdin `/dev/null`、head-tail clip | 缺行限幅/高效累积/直接信号 |
| 工具权限/确认 | 完整权限引擎 + 流式工具 | 已有 ToolPolicy 确认与流式 onOutput | 当前工具层已满足，不照搬重框架 |

## 四、本轮优化点与变更说明（v0.1.84）

1. **统一唯一容器终端**（`ui/TerminalScreen.kt`、`MainActivity.kt`）
   - 删除内置伪 shell 沙箱 / Root 终端切换；终端直接通过 `LinuxEnv` 运行 Alpine 容器命令，工作目录 `/root/workspace`。
   - 进入终端若 rootfs 未释放则自动离线初始化（与 Aiqyll 终端唯一初始化入口一致）；初始化失败提供「初始化容器」按钮；保留 `terminal.modes` 聚光灯锚点与原有深色终端 UI 风格。
   - 删除 `BuiltinShell.kt` 与外部 `scripts/termux/`，清理相关文档/手册/提示词引用。

2. **有界输出与高效累积**（新增 `core/dev/BoundedStream.kt`，`LinuxEnv.kt`）
   - `BoundedLineReader`：单行上限 16,384 字符，超出截断并附提示；支持 `\n`/`\r\n`/`\r`。
   - `BoundedOutput`：头 16,000 + 尾 24,000 字符，尾部用分块队列滑动，替代反复 `StringBuilder.delete` 中段；输出超限附省略字符数。
   - 读取线程使用容量 512 的有界队列 `put` 形成背压，避免 `yes`/疯狂日志无限堆积字符串；结束/取消时边排空边等读取线程，保证尾部输出不丢。

3. **低功耗进程与调度**（`LinuxEnv.kt`）
   - 超时/取消终止进程树改用 `android.system.Os.kill(pid, SIGTERM/SIGKILL)` 直接系统调用，不再为每个后代 fork `/system/bin/kill`。
   - 主循环轮询 `20ms → 100ms`：长命令期间无效唤醒减少约 5 倍，取消响应仍 <0.1s。
   - 保持 `stdin=/dev/null`、`--link2symlink`、`--kill-on-exit`、`/proc` 后代递归回收与 250ms TERM 宽限。

4. **容器环境完善（借鉴 Aiqyll）**（`LinuxEnv.kt`、`BoundedStream.kt`）
   - 注入 `TZ`：优先手机 IANA 时区（rootfs 有 zoneinfo 文件时），否则用 `posixTimeZoneFor()` 生成 POSIX 偏移（如 `<UTC+8>-8`），容器内 `date`/Python/Node/JVM 与手机一致。
   - 注入 `GIT_CONFIG_COUNT=1 / GIT_CONFIG_KEY_0=safe.directory / GIT_CONFIG_VALUE_0=*`，避免共享存储仓库属主差异导致 git 拒绝操作。
   - rootfs 内存在 `/bin/bash` 时优先 bash，否则回退 `/bin/sh`。

5. **低功耗自动安装门控**（`DevEnvironment.kt`、提示词/文档）
   - 新增 `DevEnvironment.isCharging(context)`（`BatteryManager` 属性 + 兼容 Android 13+ 的 sticky 广播）。
   - 启动自动安装：`lite` 仍离线即时确保；`reverse/compile/quick/android` 仅在**未计量 WiFi 且充电**时后台自动安装；未充电时启动不下载（用户明确允许移动数据 `allowMetered=true`、设置页手动安装、`env_call` 按需自动补齐不受此限），降低待机下载/解压耗电。
   - 提示词与帮助文档同步说明低功耗门控。

6. **依赖完整性加固**
   - `dev-env.json` `requiredAssets` 与 `scripts/bootstrap.sh` 兜底校验补全为 14 项（两套 rootfs + 两架构各 5 个 PRoot 库 + 模型资源），`--verify-assets` 实测全部 OK。
   - 保留 `packaging.jniLibs.useLegacyPackaging = true`，确保 `nativeLibraryDir` 可执行 PRoot。

### 未采用项（有意保持精简）

- **多容器 Profile / 自定义镜像 / 远程 SSH**：当前产品只需要本地 Alpine 单容器，引入 profile/镜像目录/SSH 会显著扩大状态与 UI 复杂度，且「低功耗」不指向远程通道；后续确有需求再按 `CommandEngine` 式接口拆。
- **PTY 交互终端 / 后台常驻终端标签**：需要额外终端仿真依赖与生命周期管理（当前无缓存依赖），现有容器终端已满足命令执行；保留未来替换 `TerminalScreen` 的边界。
- **provision.sh 交互式安装菜单 / 跨发行版包管理器**：当前内置环境已通过 `DevEnvironment` 的 Alpine 安装脚本与引导完成；不复制 Aiqyll 脚本（避免许可证与重复维护）。
- **容器诊断 JSON/日志面板**：现有 `env_check` 与工具输出已覆盖挂载读写诊断；容器诊断可在后续按需补充。

## 五、验证记录

- 基线（改造前）：`bash scripts/bootstrap.sh --verify-assets` 通过旧清单；`:app:testDebugUnitTest` 23/23 通过。
- 改造后：
  - `bash scripts/bootstrap.sh --verify-assets`：14/14 资产 OK。
  - `:app:compileDebugKotlin`、`:app:testDebugUnitTest`（**28/28**，新增 `BoundedStreamTest` 5 项：行限幅/空输入/头尾限幅/小输出精确/时区偏移）、`:app:assembleDebug` 通过。
  - App 代码层面无 Windows 上的 Android/PRoot 运行环境：容器实际执行、`Os.kill`、`TZ`、充电门控与终端 UI 需 Android 真机验收（见下）。
- 真机待验收项：终端进入自动初始化并执行 `pwd && ls /root/workspace`；长输出命令（如 `yes | head -n 100000`）UI 不卡顿/OOM；超时/取消 `sleep 600` 后无残留进程；`date` 时区与手机一致；未充电 WiFi 启动不自动下载大环境、充电后自动继续；`env_check` 各挂载读写正常。
