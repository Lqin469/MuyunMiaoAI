#!/usr/bin/env bash
# 供 termux-mcp / 其他“exec_command”类工具调用：所有命令统一经 agent-enter.sh 进入 proot 容器执行
# 用法：mcp-exec-command.sh "<shell 命令>" [timeout_sec，默认 60]
# 返回：容器内命令的 stdout/stderr 与退出码；超时返回 124。
set -euo pipefail

if [ "$#" -lt 1 ] || [ -z "${1:-}" ]; then
    printf 'usage: %s "<command>" [timeout_sec]\n' "$0" >&2
    exit 2
fi

CMD="$1"
TIMEOUT_SEC="${2:-60}"
case "$TIMEOUT_SEC" in ''|*[!0-9]*|0) TIMEOUT_SEC=60 ;; esac

ENTRY="${AGENT_ENTRY:-$HOME/bin/agent-enter.sh}"
if [ ! -x "$ENTRY" ]; then
    printf 'mcp-exec-command: 入口不存在或不可执行：%s\n' "$ENTRY" >&2
    exit 127
fi

# -k 5s：超时先 TERM，5 秒后 KILL；避免容器内长命令挂死调用方
exec timeout --signal=TERM --kill-after=5s "${TIMEOUT_SEC}s" "$ENTRY" --command "$CMD"
