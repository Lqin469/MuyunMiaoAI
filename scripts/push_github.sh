#!/usr/bin/env bash
# v0.3.14：完整上传更新内容到 GitHub 的发布辅助脚本。
# 解决「只选择性 add 部分文件导致未跟踪/修改内容没上传」的问题：
#   1) git add -A 暂存全部非忽略变更（.gitignore 的 build/apk 等仍不会入库）；
#   2) 有暂存变更才提交；
#   3) push 后校验远端 main 与本地 HEAD 一致，不一致直接失败。
# 用法：bash scripts/push_github.sh "commit message"
set -euo pipefail
cd "$(dirname "$0")/.."
git add -A
if ! git diff --cached --quiet; then
  git commit -m "${1:-chore: sync updates}"
fi
git push origin main
local_sha="$(git rev-parse HEAD)"
remote_sha="$(git ls-remote origin refs/heads/main | awk '{print $1}' | head -n1)"
if [ "$local_sha" != "$remote_sha" ]; then
  echo "上传校验失败：本地 $local_sha != 远端 $remote_sha" >&2
  exit 1
fi
if [ -n "$(git status --porcelain)" ]; then
  echo "警告：仍有未提交内容：" >&2
  git status --short >&2
  exit 2
fi
echo "已上传并校验：main = $local_sha"
