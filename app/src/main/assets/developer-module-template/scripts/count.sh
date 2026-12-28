#!/bin/sh
# LOCAL_DEV 开发者模板脚本：仅在工作区内统计文本行数，输出 JSON。
# 宿主已校验 MOD_ARGS_JSON，脚本不得读取其他宿主环境变量或访问宿主私有目录。
set -eu

: "${MOD_ARGS_JSON:?missing MOD_ARGS_JSON}"
: "${MOD_CALL_ID:?missing MOD_CALL_ID}"

TARGET="$(printf '%s' "$MOD_ARGS_JSON" | sed -n 's/.*"path"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -n 1)"
case "$TARGET" in
  ""|*..*|/*) printf '{"ok":false,"error":"path must be a workspace relative path"}\n' >&2; exit 2 ;;
esac

FILE="root/workspace/$TARGET"
if [ ! -f "$FILE" ]; then
  printf '{"ok":false,"error":"file not found"}\n' >&2
  exit 3
fi
LINES="$(wc -l < "$FILE" | tr -d ' ')"
printf '{"ok":true,"lines":%s,"path":"%s"}\n' "$LINES" "$TARGET"
