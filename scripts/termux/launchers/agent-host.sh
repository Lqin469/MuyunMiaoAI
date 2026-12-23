#!/usr/bin/env bash
# 方式 B：Termux 宿主机运行 Agent，所有 shell 命令经 agent-enter.sh 进容器（隔离执行）
# 文件工具与容器共享根 HOST_APP 直接映射（逻辑路径仍为 /workspace）；
# 适用于 termux-mcp 等只允许在宿主机跑工具、但需要用容器隔离命令的场景。
# 用法：agent-host.sh "任务描述"    或    agent-host.sh
# 注意：宿主机需有 python3（pkg install -y python）。
set -euo pipefail

ENTRY="${AGENT_ENTRY:-$HOME/bin/agent-enter.sh}"
if [ ! -x "$ENTRY" ]; then
    printf 'agent-host: 入口不存在或不可执行：%s（请先运行 setup-termux.sh）\n' "$ENTRY" >&2
    exit 127
fi
if ! command -v python3 >/dev/null 2>&1; then
    printf 'agent-host: 宿主机缺少 python3，请先执行：pkg install -y python\n' >&2
    exit 127
fi

HOST_APP="$("$ENTRY" --print-host-app)"
AGENT_PY="$HOST_APP/agent/agent_openai_tools.py"
if [ ! -f "$AGENT_PY" ]; then
    printf 'agent-host: 未找到 Agent 脚本：%s（请先运行 setup-termux.sh）\n' "$AGENT_PY" >&2
    exit 127
fi

export AGENT_RUN_MODE=host
export AGENT_WORKSPACE="$HOST_APP"
export AGENT_ENTRY="$ENTRY"
export HOST_APP
exec python3 "$AGENT_PY" "$@"
