#!/usr/bin/env bash
# 方式 A：容器内运行 Agent（经 agent-enter.sh 进入 proot，容器内直接读写 /workspace）
# 用法：agent-container.sh "任务描述"    或    agent-container.sh   （交互输入）
# 配置：默认读取容器内 ~/.config/miao-agent/agent.env（--termux-home 映射 Termux home），
#       切换配置：export AGENT_CONFIG_FILE=~/.config/miao-agent/agent.xxx.env
set -euo pipefail

ENTRY="${AGENT_ENTRY:-$HOME/bin/agent-enter.sh}"
if [ ! -x "$ENTRY" ]; then
    printf 'agent-container: 入口不存在或不可执行：%s（请先运行 setup-termux.sh）\n' "$ENTRY" >&2
    exit 127
fi

exec "$ENTRY" -- bash -lc '
set -e
export AGENT_RUN_MODE=container
if ! command -v python3 >/dev/null 2>&1; then
  echo "容器内缺少 python3：请先执行 agent-enter.sh --command \"apt-get update && apt-get install -y python3\"" >&2
  exit 127
fi
cd /workspace 2>/dev/null || true
exec python3 /workspace/agent/agent_openai_tools.py "$@"
' _ "$@"
