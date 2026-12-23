#!/usr/bin/env bash
# Termux 一键安装脚本（无 Root）：把本目录脚本部署到 Termux 标准位置并生成配置占位。
# 用法：
#   bash setup-termux.sh                 # 仅部署文件 + 检查依赖（不联网）
#   bash setup-termux.sh --install-deps  # 先 pkg install 依赖
#   bash setup-termux.sh --with-distro   # 若 proot-distro 中未安装 DISTRO 则执行 proot-distro install
#   bash setup-termux.sh --start         # 部署后立即后台启动同步守护（幂等）
# 环境变量：DISTRO=debian（或 ubuntu 等）；HOST_APP 可覆盖共享根（禁用 ~/projects/myapp）
set -euo pipefail

PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
HOME_DIR="${HOME:-/data/data/com.termux/files/home}"
DISTRO="${DISTRO:-debian}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

INSTALL_DEPS=0
WITH_DISTRO=0
START_SYNC=0

for arg in "$@"; do
    case "$arg" in
        --install-deps) INSTALL_DEPS=1 ;;
        --with-distro) WITH_DISTRO=1 ;;
        --start) START_SYNC=1 ;;
        -h|--help)
            echo "用法: bash setup-termux.sh [--install-deps] [--with-distro] [--start]"
            exit 0
            ;;
        *) echo "未知参数：$arg（使用 --help 查看用法）" >&2; exit 2 ;;
    esac
done

say() { printf '[setup] %s\n' "$*"; }
warn() { printf '[setup][warn] %s\n' "$*" >&2; }

if [ ! -d "$PREFIX" ]; then
    warn "当前环境 PREFIX=$PREFIX 不存在，看起来不是 Termux；仍继续部署到 HOME=$HOME_DIR"
fi

# 1) 依赖检查/安装
MISSING=()
for cmd in proot-distro stat find sort cksum cp mv timeout; do
    command -v "$cmd" >/dev/null 2>&1 || MISSING+=("$cmd")
done
if [ "${#MISSING[@]}" -gt 0 ]; then
    warn "缺少命令：${MISSING[*]}"
    say "建议执行：pkg update -y && pkg install -y proot-distro coreutils findutils python inotify-tools termux-api"
fi
if [ "$INSTALL_DEPS" -eq 1 ]; then
    if command -v pkg >/dev/null 2>&1; then
        say "安装依赖（proot-distro coreutils inotify-tools python termux-api）…"
        pkg update -y || warn "pkg update 失败，继续尝试安装"
        pkg install -y proot-distro coreutils inotify-tools python termux-api || warn "pkg install 未完全成功，请检查网络/源后手动补装"
    else
        warn "未找到 pkg 命令（非 Termux 环境？），跳过依赖安装"
    fi
fi

if [ ! -d "$HOME_DIR/storage/shared" ]; then
    warn "未检测到 $HOME_DIR/storage/shared：请先在 Termux 执行 termux-setup-storage 并允许访问存储"
fi

# 2) 解析共享根（复用 agent-enter.sh 的规则：原路径优先、回退 shared、禁用 ~/projects/myapp）
HOST_APP="$(bash "$SCRIPT_DIR/agent-enter.sh" --print-host-app)"
say "共享根 HOST_APP=$HOST_APP"

# 3) 创建目录
mkdir -p \
    "$HOME_DIR/bin" \
    "$HOME_DIR/.config/miao-agent" \
    "$HOME_DIR/.config/miao-sync" \
    "$HOME_DIR/.local/share/miao-agent/sessions" \
    "$HOME_DIR/ai_outputs/latest" \
    "$HOME_DIR/.termux/boot" \
    "$PREFIX/etc/profile.d" \
    "$HOST_APP/output" \
    "$HOST_APP/agent"

# 4) 安装脚本（全部只在 Termux 侧/共享根，不改源端内容）
copy_exec() {
    local src="$1" dst="$2"
    cp -f -- "$src" "$dst"
    chmod 755 -- "$dst"
}
copy_exec "$SCRIPT_DIR/agent-enter.sh" "$HOME_DIR/bin/agent-enter.sh"
copy_exec "$SCRIPT_DIR/sync-outputs.sh" "$HOME_DIR/bin/sync-outputs.sh"
copy_exec "$SCRIPT_DIR/mcp-exec-command.sh" "$HOME_DIR/bin/mcp-exec-command.sh"
copy_exec "$SCRIPT_DIR/launchers/agent-container.sh" "$HOME_DIR/bin/agent-container.sh"
copy_exec "$SCRIPT_DIR/launchers/agent-host.sh" "$HOME_DIR/bin/agent-host.sh"
copy_exec "$SCRIPT_DIR/agent/agent_openai_tools.py" "$HOST_APP/agent/agent_openai_tools.py"

# 5) 配置占位（已存在不覆盖，避免覆盖用户配置/后续密钥路径）
if [ ! -f "$HOME_DIR/.config/miao-agent/agent.env" ]; then
    cp -f -- "$SCRIPT_DIR/config/agent.env.example" "$HOME_DIR/.config/miao-agent/agent.env"
    chmod 600 -- "$HOME_DIR/.config/miao-agent/agent.env"
    say "已生成 $HOME_DIR/.config/miao-agent/agent.env（模型为占位符，请编辑）"
else
    say "保留已有配置：$HOME_DIR/.config/miao-agent/agent.env"
fi
if [ ! -f "$HOME_DIR/.config/miao-agent/api_key" ]; then
    printf '%s\n' 'REPLACE_WITH_YOUR_API_KEY' > "$HOME_DIR/.config/miao-agent/api_key"
    chmod 600 -- "$HOME_DIR/.config/miao-agent/api_key"
    say "已生成 API Key 占位文件 $HOME_DIR/.config/miao-agent/api_key（chmod 600，请写入真实 Key）"
fi
printf '%s\n' "$DISTRO" > "$HOME_DIR/.config/miao-agent/distro"
if [ ! -f "$HOME_DIR/.config/miao-sync/sync.env" ]; then
    cp -f -- "$SCRIPT_DIR/config/sync.env.example" "$HOME_DIR/.config/miao-sync/sync.env"
    chmod 600 -- "$HOME_DIR/.config/miao-sync/sync.env"
    say "已生成 $HOME_DIR/.config/miao-sync/sync.env"
fi
cp -f -- "$SCRIPT_DIR/config/termux-mcp.template.json" "$HOME_DIR/.config/miao-agent/termux-mcp.template.json"
chmod 644 -- "$HOME_DIR/.config/miao-agent/termux-mcp.template.json"

# 6) 自启脚本：Termux:Boot + profile.d 交互式备选
cp -f -- "$SCRIPT_DIR/boot/00-start-sync" "$HOME_DIR/.termux/boot/00-start-sync"
chmod 755 -- "$HOME_DIR/.termux/boot/00-start-sync"
cp -f -- "$SCRIPT_DIR/profile/50-miao-auto-sync.sh" "$PREFIX/etc/profile.d/50-miao-auto-sync.sh"
chmod 644 -- "$PREFIX/etc/profile.d/50-miao-auto-sync.sh"

# 7) 可选安装 distro
ROOTFS_DIR="$PREFIX/var/lib/proot-distro/installed-rootfs/$DISTRO"
if [ ! -d "$ROOTFS_DIR" ]; then
    if [ "$WITH_DISTRO" -eq 1 ] && command -v proot-distro >/dev/null 2>&1; then
        say "安装 proot-distro 发行版：$DISTRO（需要联网）"
        proot-distro install "$DISTRO" || warn "proot-distro install $DISTRO 失败，请手动执行后重试"
    else
        warn "未检测到已安装的发行版目录：$ROOTFS_DIR；请手动执行：proot-distro install $DISTRO（或重新运行 setup 加 --with-distro）"
    fi
fi

# 8) 可选立即启动同步守护（幂等）
if [ "$START_SYNC" -eq 1 ]; then
    PIDFILE="$HOME_DIR/ai_outputs/sync.pid"
    OLD_PID=""
    [ -f "$PIDFILE" ] && OLD_PID="$(cat "$PIDFILE" 2>/dev/null || true)"
    if [ -n "$OLD_PID" ] && kill -0 "$OLD_PID" 2>/dev/null; then
        say "同步守护已在运行 pid=$OLD_PID"
    else
        nohup "$HOME_DIR/bin/sync-outputs.sh" >> "$HOME_DIR/ai_outputs/boot.log" 2>&1 &
        printf '%s\n' "$!" > "$PIDFILE"
        say "已启动同步守护 pid=$(cat "$PIDFILE")"
    fi
fi

cat <<EOF

[setup] 部署完成。接下来请按顺序执行：
1. 授权共享存储（如尚未）：termux-setup-storage
2. 安装发行版与容器内 Python（示例 Debian）：
   proot-distro install $DISTRO
   $HOME/bin/agent-enter.sh --command "apt-get update && apt-get install -y python3"
3. 编辑配置与密钥（模型占位，不写入仓库）：
   $HOME/.config/miao-agent/agent.env      # AGENT_MODEL / OPENAI_BASE_URL
   $HOME/.config/miao-agent/api_key        # 写入真实 Key，保持 chmod 600
   切换配置：export AGENT_CONFIG_FILE=~/.config/miao-agent/agent.xxx.env
4. 验证挂载：
   $HOME/bin/agent-enter.sh --probe
5. 启动同步（或重启由 Termux:Boot 自启）：
   $HOME/bin/sync-outputs.sh  （或 $HOME/bin/sync-outputs.sh --once 单次）
6. 关闭 Termux 与 Termux:Boot 的电池优化，允许后台运行/自启动（见 scripts/termux/README.md）
EOF
