#!/usr/bin/env bash
# 无 Root Android / Termux 容器入口脚本（所有 Agent 启动与命令执行统一走这里）
# 固定挂载：HOST_APP(/storage/emulated/0/Mychangwu 或回退 $HOME/storage/shared/Mychangwu) -> 容器 /workspace
#
# 用法：
#   agent-enter.sh                         进入容器交互式 shell
#   agent-enter.sh --command "cmd"         在容器内用 bash -lc 执行命令字符串
#   agent-enter.sh -- bash -lc "pwd"       显式传参给容器（proot-distro login ... -- "$@"）
#   agent-enter.sh bash -lc "ls /workspace" 等价命令形式（自动补 --）
#   agent-enter.sh --probe                 验证容器内写 /workspace/output/.probe 后宿主机立即可见
#   agent-enter.sh --print-host-app        仅打印解析后的宿主机共享根路径
#
# 环境变量：
#   HOST_APP  覆盖共享根（默认原路径；不可用时回退 ~/storage/shared/Mychangwu；禁用 ~/projects/myapp）
#   DISTRO    容器发行版别名（默认 debian，可设 ubuntu 等已通过 proot-distro install 安装的发行版）
set -euo pipefail

DEFAULT_HOST_APP="/storage/emulated/0/Mychangwu"
HOME_DIR="${HOME:-/data/data/com.termux/files/home}"
SHARED_HOST_APP="$HOME_DIR/storage/shared/Mychangwu"
FORBIDDEN_PATH="$HOME_DIR/projects/myapp"
if [ -z "${DISTRO:-}" ] && [ -f "$HOME_DIR/.config/miao-agent/distro" ]; then
    DISTRO="$(tr -d '\r\n[:space:]' < "$HOME_DIR/.config/miao-agent/distro" 2>/dev/null || true)"
fi
DISTRO="${DISTRO:-debian}"
PROOT_DISTRO_BIN="${PROOT_DISTRO_BIN:-proot-distro}"

die() {
    printf 'agent-enter: %s\n' "$*" >&2
    exit 2
}

is_forbidden() {
    local p="$1"
    case "$p" in
        "$FORBIDDEN_PATH"|"$FORBIDDEN_PATH"/*) return 0 ;;
        *) return 1 ;;
    esac
}

# 解析共享根：显式 HOST_APP > 原路径 /storage/emulated/0/Mychangwu > $HOME/storage/shared/Mychangwu
resolve_host_app() {
    local candidate=""
    if [ -n "${HOST_APP:-}" ]; then
        candidate="$HOST_APP"
        is_forbidden "$candidate" && die "禁用路径 ~/projects/myapp，请使用固定共享根：$candidate"
        mkdir -p "$candidate/output" 2>/dev/null || die "无法创建/访问 HOST_APP=$candidate（请先执行 termux-setup-storage 并授权存储）"
        [ -d "$candidate" ] && [ -w "$candidate" ] || die "HOST_APP 不可写：$candidate"
        printf '%s\n' "$candidate"
        return 0
    fi
    if [ -d "$DEFAULT_HOST_APP" ] || mkdir -p "$DEFAULT_HOST_APP/output" 2>/dev/null; then
        if [ -d "$DEFAULT_HOST_APP" ] && [ -w "$DEFAULT_HOST_APP" ]; then
            mkdir -p "$DEFAULT_HOST_APP/output" 2>/dev/null || true
            printf '%s\n' "$DEFAULT_HOST_APP"
            return 0
        fi
    fi
    if [ -d "$SHARED_HOST_APP" ] || mkdir -p "$SHARED_HOST_APP/output" 2>/dev/null; then
        if [ -d "$SHARED_HOST_APP" ] && [ -w "$SHARED_HOST_APP" ]; then
            mkdir -p "$SHARED_HOST_APP/output" 2>/dev/null || true
            printf '%s\n' "$SHARED_HOST_APP"
            return 0
        fi
    fi
    die "找不到可写共享根：$DEFAULT_HOST_APP 与 $SHARED_HOST_APP 都不可用。请先在 Termux 执行 termux-setup-storage 并允许访问存储，再重试。"
}

require_proot_distro() {
    command -v "$PROOT_DISTRO_BIN" >/dev/null 2>&1 || die "未找到 proot-distro，请先执行：pkg install -y proot-distro"
}

run_login() {
    local host_app="$1"
    shift
    local -a args=("$@")
    if [ "${#args[@]}" -eq 0 ]; then
        exec "$PROOT_DISTRO_BIN" login "$DISTRO" --bind "$host_app:/workspace" --termux-home
    else
        exec "$PROOT_DISTRO_BIN" login "$DISTRO" --bind "$host_app:/workspace" --termux-home -- "${args[@]}"
    fi
}

main() {
    local host_app
    host_app="$(resolve_host_app)"

    if [ "${1:-}" = "--print-host-app" ]; then
        printf '%s\n' "$host_app"
        exit 0
    fi

    if [ "${1:-}" = "--probe" ]; then
        require_proot_distro
        local token probe_host
        token="probe-$(date +%s)-$$"
        probe_host="$host_app/output/.probe"
        rm -f "$probe_host" 2>/dev/null || true
        # 容器内通过绑定路径 /workspace/output/.probe 写入；宿主机不经同步脚本应立即可见
        "$PROOT_DISTRO_BIN" login "$DISTRO" --bind "$host_app:/workspace" --termux-home -- bash -lc "mkdir -p /workspace/output && printf '%s\n' '$token' > /workspace/output/.probe"
        if [ ! -f "$probe_host" ]; then
            die "探针失败：容器已执行写入，但宿主机看不到 $probe_host（检查 --bind 与共享根权限）"
        fi
        local host_value
        host_value="$(cat "$probe_host" 2>/dev/null || true)"
        if [ "$host_value" != "$token" ]; then
            die "探针失败：宿主机 $probe_host 内容不一致（期望 $token，实际 $host_value）"
        fi
        printf 'PROBE_OK host=%s container=/workspace/output/.probe token=%s\n' "$probe_host" "$token"
        exit 0
    fi

    require_proot_distro

    if [ "${1:-}" = "--command" ]; then
        [ -n "${2:-}" ] || die "--command 需要命令字符串，例如：agent-enter.sh --command \"ls /workspace\""
        run_login "$host_app" bash -lc "$2"
    fi

    if [ "${1:-}" = "--" ]; then
        shift
        run_login "$host_app" "$@"
    fi

    if [ "$#" -eq 0 ]; then
        run_login "$host_app"
    fi

    # 未带 -- 的命令形式：agent-enter.sh bash -lc "ls /workspace"
    run_login "$host_app" "$@"
}

main "$@"
