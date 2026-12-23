# 无 Root Android：Termux + proot-distro 部署手册

本目录是一套可直接落地的脚本与配置（Debian/Ubuntu 容器、工具调用 Agent、单向同步轮转、Termux:Boot 自启）。

## 1. 固定路径与目录规划

| 项 | 路径 | 说明 |
|---|---|---|
| 共享根（宿主机） | `/storage/emulated/0/Mychangwu/` | 优先 $HOME/storage/shared/Mychangwu（先执行 termux-setup-storage 授权）；禁用 `~/projects/myapp` |
| 容器绑定 | `/workspace` | `proot-distro login <distro> --bind <HOST_APP>:/workspace --termux-home -- ...` |
| 沙盒产物目录 | `/workspace/output` ↔ `$HOST_APP/output` | Agent 只往这里写产物；**同步脚本不清理源端** |
| Agent 脚本 | `$HOST_APP/agent/agent_openai_tools.py` | 容器内为 `/workspace/agent/agent_openai_tools.py` |
| 归档根 | `$HOME/ai_outputs/latest/` | 仅归档目录做轮转 |
| 归档日志 | `$HOME/ai_outputs/sync.log` | 同步日志（>5MB 轮转 `.1`）；Agent 日志 `$HOME/ai_outputs/agent.log` |
| 临时/状态/锁 | `$HOME/ai_outputs/.tmp/`、`.sync-state.tsv`、`.sync.lock/` | 原子发布、重启不重复归档、实例锁 |
| 入口脚本 | `$HOME/bin/agent-enter.sh` | 交互式与 `--command` 都走此入口 |
| 辅助入口 | `$HOME/bin/mcp-exec-command.sh`、`agent-container.sh`、`agent-host.sh` | termux-mcp 隔离/容器内 Agent/宿主机 Agent |
| Agent 配置 | `$HOME/.config/miao-agent/agent.env`、`api_key`（chmod 600）、`distro` | 模型为占位符，密钥只从文件或环境变量读取 |
| 同步配置 | `$HOME/.config/miao-sync/sync.env` | `MODE=file|tree`、`KEEP=3`、`POLL_SEC=5` 等 |
| 开机自启 | `$HOME/.termux/boot/00-start-sync` | Termux:Boot 调用；幂等、不重复启动 |
| 交互式备选 | `$PREFIX/etc/profile.d/50-miao-auto-sync.sh` | 只在交互式 shell 生效，不能替代开机自启 |

## 2. 前置条件与一键部署

```bash
# 1) Termux 内：授权共享存储（只执行一次；弹窗点允许）
termux-setup-storage

# 2) 安装依赖（联网；inotify-tools 可选，仅加速；python 用于宿主机 Agent 模式；termux-api 可选）
pkg update -y
pkg install -y proot-distro coreutils findutils python inotify-tools termux-api
# 安装 Termux:Boot（F-Droid 可装）；装完手动打开一次，并在系统设置允许自启动/后台运行、关闭电池优化

# 3) 安装发行版（示例 Debian；想用 Ubuntu 则 DISTRO=ubuntu）
proot-distro install debian
proot-distro login debian -- bash -lc "apt-get update && apt-get install -y python3"

# 4) 把本目录 scripts/termux 传到 Termux 后（例如放 ~/termux-deploy），执行部署：
bash ~/termux-deploy/setup-termux.sh
# 可选：bash setup-termux.sh --install-deps --with-distro --start
```

`setup-termux.sh` 会：创建目录、复制入口/同步/自启/Agent 脚本、生成配置占位（`agent.env`、`api_key`、`sync.env`、`distro`）、安装 Termux:Boot 与 profile.d 脚本；不会联网安装依赖（除非传 `--install-deps`）。若使用 Ubuntu：

```bash
DISTRO=ubuntu bash ~/termux-deploy/setup-termux.sh --install-deps --with-distro
```

### 配置 Agent（不硬编码密钥）

```bash
# 编辑模型与接入点（模型是占位符，按你的 OpenAI 兼容服务文档填写模型 ID）
vi ~/.config/miao-agent/agent.env
#   AGENT_MODEL=REPLACE_WITH_MODEL_ID
#   OPENAI_BASE_URL=https://api.openai.com/v1

# 写入真实 Key（文件权限 600；不要把 Key 写进 agent.env 或仓库）
printf '%s\n' '把这里替换为真实Key' > ~/.config/miao-agent/api_key
chmod 600 ~/.config/miao-agent/api_key
```

切换配置：把另一份配置放到 `~/.config/miao-agent/agent.xxx.env`，然后：

```bash
export AGENT_CONFIG_FILE=~/.config/miao-agent/agent.xxx.env
agent-container.sh "任务描述"      # 或 agent-host.sh
```

## 3. 入口脚本与 .probe 验证

```bash
# 交互式进入容器（默认原路径，失败回退 $HOME/storage/shared/Mychangwu）
~/bin/agent-enter.sh

# 命令形式（内部同样走 proot-distro login ... --bind ... --termux-home --）
~/bin/agent-enter.sh --command "pwd && ls -la /workspace"
~/bin/agent-enter.sh -- bash -lc "echo hi > /workspace/output/test.txt"
~/bin/agent-enter.sh bash -lc "ls /workspace/output"

# 查看解析后的共享根（可用于排查回退）
~/bin/agent-enter.sh --print-host-app

# 探针：容器内写 /workspace/output/.probe，宿主机不做同步也应立即可见（绑定直通验证）
~/bin/agent-enter.sh --probe
# 期望输出：PROBE_OK host=... container=/workspace/output/.probe token=probe-...
```

## 4. Agent 接入（至少两种方式，可配置切换）

### 方式 A：容器内 Agent（默认，最直接）

Agent 进程在 proot 容器内运行，工具直接读写 `/workspace`、`bash -lc` 在容器内执行。

```bash
# 启动命令（脚本内部经 agent-enter.sh，强制 AGENT_RUN_MODE=container）
~/bin/agent-container.sh "把 /workspace/output/hello.txt 写成 hello world 并读回验证"
# 交互式（无参数；stdin 输入）
~/bin/agent-container.sh
```

- 运行目录：容器内默认 `cd /workspace`（由 launcher 设置）
- 配置目录：`~/.config/miao-agent/agent.env`（`--termux-home` 映射到容器 HOME，默认可见同一份；如发行版 HOME 映射不同，用 `export AGENT_CONFIG_FILE=...` 传入容器内可见路径）
- 会话记录：`$HOME/.local/share/miao-agent/sessions/<trace_id>.jsonl`（0600）
- 日志：`$HOME/ai_outputs/agent.log`（脱敏，不记录 Key）
- 自写 Agent 工具：`list_dir`、`read_file`、`write_file`、`exec_shell`；硬上限 `AGENT_MAX_STEPS=12`、`AGENT_WALL_TIMEOUT_SEC=600`；API 超时 60s、失败重试 3 次（指数退避+抖动）；破坏性 shell（`rm -rf`、`mkfs`、`dd`、重启等）默认拦截。

### 方式 B：Termux 宿主机 Agent / termux-mcp 隔离模式

Agent 进程在 Termux 宿主机运行；文件工具读写共享根 `$HOST_APP`（逻辑路径仍是 `/workspace/...`），所有 shell 经 `agent-enter.sh` 进容器执行。

```bash
~/bin/agent-host.sh "生成 /workspace/output/report.md 并执行 ls -la /workspace"
```

- host 模式需要宿主机 `python3`（`pkg install -y python`）。
- 切换：`AGENT_RUN_MODE=host` 由 launcher 设置；配置同 `~/.config/miao-agent/agent.env`，可加 `agent.host.env` 并 `export AGENT_CONFIG_FILE=...`。

### termux-mcp / 太墟 taixu / DSHBox / termcode 等外部 Agent 的 exec_command 接入

把它们的 shell/exec 工具指向 `~/bin/mcp-exec-command.sh`（内部强制走 `agent-enter.sh --command`，带 60s 默认超时与 5s KILL 兜底）：

```bash
# 手工等价验证：与 MCP 工具最终执行完全一致
~/bin/mcp-exec-command.sh "pwd && ls -la /workspace && echo hi > /workspace/output/mcp.txt" 60
```

`config/termux-mcp.template.json` 是配置骨架：把 `command` 指向 `HOME_PLACEHOLDER/bin/mcp-exec-command.sh`，参数传 `{command}`。不同版本 termux-mcp / 太墟 / DSHBox / termcode 的配置键名与会话目录不同，**字段名请按本机版本 `--help`/README 调整**（不臆造）。通用落地方式：

1. 若工具支持自定义 shell 命令：设为其 `shell_command`/`exec_command` 指向 `$HOME/bin/mcp-exec-command.sh`（或命令模板 `... "$HOME/bin/agent-enter.sh" --command "{command}"`）。
2. 若工具直接运行程序：用 `agent-container.sh` 启动（容器内），或在 Termux 侧把它自己放进宿主机，再把它的命令执行工具桥接到 `mcp-exec-command.sh`。
3. 模型配置全部走 OpenAI 兼容环境变量（`OPENAI_BASE_URL`、`OPENAI_API_KEY_FILE` 或各自支持的 base_url/env），**不要**把密钥写进脚本/仓库；会话目录各自放 `$HOME/.local/share/...` 并保持权限 600。

## 5. 同步与轮转脚本（`~/bin/sync-outputs.sh`）

启动：

```bash
# 前台调试
~/bin/sync-outputs.sh
# 后台（boot 脚本会自动管理 pid；也可手工）
nohup ~/bin/sync-outputs.sh >> ~/ai_outputs/boot.log 2>&1 &
```

规则（严格单向、不删源端）：

- 监听 `$HOST_APP/output`；归档到 `$HOME/ai_outputs/latest`；日志 `$HOME/ai_outputs/sync.log`。
- `MODE=file`：每个源文件 → `latest/<safe_name>.<timestamp>`；同 `safe_name` 分组只保留最近 `KEEP=3` 份。
- `MODE=tree`：`output/` 下每个一级子目录 → `latest/<dir_basename>.<timestamp>/` 整树快照；同基名只保留最近 3 份。
- 就绪判定：同一路径 `size+mtime` 连续两次观测不变（间隔 ≥ `STABLE_SEC`，默认 2s）才复制；或存在 `.done` 标记：
  - file 模式：`output/<file>.done`
  - tree 模式：`output/<dir>/.done` 或 `output/<dir>.done`
  - `.done` 只用于催熟，不会被脚本删除；`.done` 文件/隐藏文件不归档。
- 复制前复核大小/mtime，复制期间源变化则丢弃临时副本下一轮重试；只在 `$HOME/ai_outputs/.tmp` 暂存后原子 `mv` 进 `latest`。
- 只用 `cp -a`/`cp` 复制；**不使用 `rsync --delete`**；不做双向同步；轮转只发生在 `latest` 内同分组旧版本（`find ... | sort -r`，等价于 `ls -1t` 保留最新 3 份）。
- `POLL_SEC=5` 固定轮询兜底；`inotifywait` 存在时用于加速，共享存储上 inotify 不可靠，出错/立刻返回会自动退回 5s 轮询（日志记录）。
- 实例锁 `mkdir $HOME/ai_outputs/.sync.lock`；已有存活实例时新实例直接退出（避免 boot/profile 重复启动）。
- 切换 `MODE=tree`：编辑 `~/.config/miao-sync/sync.env` 后重启同步进程。
- 单次扫描：`~/bin/sync-outputs.sh --once`（配合 `.done` 便于验收）。

## 6. 自启（Termux:Boot）与 profile.d 备选

1. 安装 **Termux:Boot**（F-Droid），打开一次让系统注册。
2. 系统设置 → 应用 → Termux / Termux:Boot：允许自启动、允许后台活动、**电池优化设为“不限制”**（不同厂商还有“锁定后台/允许关联启动”等开关）。
3. 自启脚本已安装到 `~/.termux/boot/00-start-sync`：获得 `termux-wake-lock`（保持 CPU/WiFi 唤醒），检查 `~/ai_outputs/sync.pid` 存活则跳过，否则 `nohup` 拉起同步脚本并记录 pid。开机/重复调用幂等，不会重复启动。
4. profile.d 备选：`$PREFIX/etc/profile.d/50-miao-auto-sync.sh` 仅在交互式 shell（`$-` 含 `i`）尝试拉起同步；不想交互式拉起可 `touch ~/.config/miao-sync/disable-profile-autostart`。**它不能替代 Termux:Boot**（重启不开终端不会执行）。
5. Termux:Boot 实际可靠性受厂商 ROM 杀后台影响；若发现重启后未启动，先手动打开一次 Termux 再检查 `~/ai_outputs/boot.log`，并确认电池优化/自启动权限。

## 7. 权限与风险说明

| 风险/限制 | 说明与应对 |
|---|---|
| Scoped Storage | Android 11+ 必须 `termux-setup-storage` 通过 Termux 共享存储访问；`/storage/emulated/0/Mychangwu` 不可用时自动回退 `$HOME/storage/shared/Mychangwu`；禁止 `~/projects/myapp`（脚本显式拒绝）。`Android/data`、`Android/obb` 不可访问。 |
| 共享存储 inotify 不可靠 | FUSE/sdcardfs 上 inotify 可能丢事件或不支持；脚本固定 5s 轮询兜底，inotifywait 失败自动禁用；大文件先写临时名再原子重命名 + `.done` 更可靠。 |
| PRoot 非安全隔离边界 | PRoot 只是用户态路径重映射/模拟 root，**不是安全沙箱**；容器内进程仍以 Termux 应用 UID 运行，能访问 Termux 可访问的共享存储。不要把不可信代码或真实密钥交给容器内 Agent；`AGENT_ALLOW_DESTRUCTIVE=0` 只拦截常见破坏性命令，不是完整审计。 |
| 路径/挂载排查 | `agent-enter.sh --print-host-app` 看实际共享根；`--probe` 看 /workspace 与宿主机是否直通；容器内 `pwd; ls -la /workspace; mount | grep workspace`；确认 `--bind <HOST_APP>:/workspace` 路径存在且 Termux 有读写权限。 |
| 权限问题 | 共享存储需 Termux 存储权限；脚本/配置权限：`api_key`、`agent.env` 600；`~/bin/*` 755；`~/.termux/boot/00-start-sync` 755；`sync-outputs.sh` 只读源端，只对 `$HOME/ai_outputs` 写入。 |
| 自启可靠性 | 依赖 Termux:Boot 与系统后台策略；若系统杀进程，需关闭电池优化/允许后台；profile.d 仅在打开交互终端时补拉起。 |

## 8. 验收命令清单

```bash
# 0) 入口与挂载：交互式与 --command 均可见 /workspace（两种都要测）
~/bin/agent-enter.sh --command "pwd && ls -ld /workspace /workspace/output"
~/bin/agent-enter.sh            # 进入后执行：cd /workspace && pwd && ls -la
~/bin/agent-enter.sh --probe    # 期望：PROBE_OK ...，且宿主机 $HOST_APP/output/.probe 立即存在

# 1) 容器内写 test.txt，宿主机立即可见（绑定直通，不依赖同步）
~/bin/agent-enter.sh --command "echo hi > /workspace/output/test.txt"
cat "$("$HOME/bin/agent-enter.sh" --print-host-app)/output/test.txt"   # 期望：hi

# 2) latest 生成副本（file 模式；touch .done 立即同步，否则等一个轮询周期）
touch "$("$HOME/bin/agent-enter.sh" --print-host-app)/output/test.txt.done"
~/bin/sync-outputs.sh --once       # 若同步守护在运行，可跳过 --once 直接等待几秒
ls -1 ~/ai_outputs/latest | grep '^test.txt\.'
tail -n 5 ~/ai_outputs/sync.log

# 3) 同一文件改 4 次，latest 同分组只留最近 3 份
APP="$("$HOME/bin/agent-enter.sh" --print-host-app)"
for i in 1 2 3 4; do
  printf 'version %s\n' "$i" > "$APP/output/test.txt"
  touch "$APP/output/test.txt.done"
  ~/bin/sync-outputs.sh --once
done
ls -1 ~/ai_outputs/latest | grep '^test.txt\.' | wc -l   # 期望：3
# 源文件仍在且内容为 version 4（同步不删源端）
cat "$APP/output/test.txt"

# 4) tree 模式同基名只留 3 份整树快照
#    先把 ~/.config/miao-sync/sync.env 改为 MODE=tree，并重启同步进程
APP="$("$HOME/bin/agent-enter.sh" --print-host-app)"
mkdir -p "$APP/output/demo/sub"; echo '<h1>v0</h1>' > "$APP/output/demo/index.html"; echo sub > "$APP/output/demo/sub/a.txt"
touch "$APP/output/demo/.done"; ~/bin/sync-outputs.sh --once
for i in 1 2 3 4; do echo "<h1>v$i</h1>" > "$APP/output/demo/index.html"; touch "$APP/output/demo/.done"; ~/bin/sync-outputs.sh --once; done
ls -1 ~/ai_outputs/latest | grep '^demo\.' | wc -l      # 期望：3（且目录内是整树快照）
ls -1 ~/ai_outputs/latest/demo.*/index.html

# 5) 重启自启不重复：检查 pid 存活与 boot.log 只有一次 started
cat ~/ai_outputs/sync.pid
ps -o pid,ppid,comm -p "$(cat ~/ai_outputs/sync.pid)" 2>/dev/null || ps -A | grep sync-outputs | grep -v grep
grep -c 'started sync' ~/ai_outputs/boot.log             # 多次触发/重启后应只增加一次
```

## 9. 文件清单

| 文件 | 作用 |
|---|---|
| `setup-termux.sh` | 一键部署脚本与配置占位（可选装依赖/发行版/启动同步） |
| `agent-enter.sh` | 统一容器入口（交互/`--command`/`--`/`--probe`/`--print-host-app`） |
| `sync-outputs.sh` | 单向同步 + `.done`/稳定性判定 + file/tree 轮转 + 实例锁 + 5s 轮询 |
| `mcp-exec-command.sh` | termux-mcp/外部 Agent 的 exec_command 桥接（经入口 + 超时） |
| `launchers/agent-container.sh` | 方式 A：容器内启动自写 OpenAI tool-calling Agent |
| `launchers/agent-host.sh` | 方式 B：宿主机启动 Agent，shell 经入口隔离 |
| `agent/agent_openai_tools.py` | 自写 Agent（4 工具、有界步数/超时/重试、脱敏日志、会话 JSONL） |
| `boot/00-start-sync` | Termux:Boot 自启（wake-lock + 幂等 pid 检查） |
| `profile/50-miao-auto-sync.sh` | profile.d 仅交互式备选 |
| `config/agent.env.example` | Agent 配置占位（模型/接入点/上限/模式） |
| `config/sync.env.example` | 同步配置模板（MODE/KEEP/POLL_SEC 等） |
| `config/termux-mcp.template.json` | termux-mcp 接入骨架（字段名按实际版本核实） |

## 10. 待核实清单

- `[待核实: 本机 proot-distro --help]` `proot-distro login <distro> --bind <HOST_APP>:/workspace --termux-home -- <cmd>` 的参数顺序在本机版本是否一致（脚本按该顺序实现；若版本不同按 `--help` 调整）。
- `[待核实: 本机 termux-mcp/太墟/DSHBox/termcode 文档]` 这些工具的原生配置字段名、默认会话/配置目录与 `exec_command` 参数占位符（本目录提供 `mcp-exec-command.sh` 与模板骨架；字段名需按你安装的版本核实）。
- `[待核实: 设备 ROM]` Termux:Boot 在 realme/ColorOS 等系统的自启权限与电池优化设置路径不同，需按机型号设置并实测重启。
- `[待核实: 镜像源]` `pkg install` 与 Debian/Ubuntu `apt-get` 依赖你的网络/镜像源可用性。
