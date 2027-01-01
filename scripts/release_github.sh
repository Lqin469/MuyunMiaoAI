#!/usr/bin/env bash
# v0.4.1：发布测试版到 GitHub 的统一入口 —— 必须同时上传 Release Notes。
# 用法：bash scripts/release_github.sh <版本号> <APK路径> <发布说明文件> [旧版本tag]
# 行为：创建/更新 Pre-release（标题「沐云杪AI v<版本>（测试版）」，单 APK 资产 MuyunMiaoAI-v<版本>-test.apk），
#       写入 Release Notes；传旧版本 tag 时清理旧 Release 与 tag。
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION="${1:?版本号，如 0.4.1}"
APK_SRC="${2:?APK 路径}"
NOTES_FILE="${3:?发布说明文件（docs/发布说明.md）}"
OLD_TAG="${4:-}"

[ -f "$APK_SRC" ] || { echo "APK 不存在：$APK_SRC" >&2; exit 1; }
[ -s "$NOTES_FILE" ] || { echo "发布说明为空：$NOTES_FILE（必须写入本次更新内容）" >&2; exit 1; }

TAG="v$VERSION"
ASSET="/tmp/MuyunMiaoAI-$TAG-test.apk"
cp "$APK_SRC" "$ASSET"

if gh release view "$TAG" >/dev/null 2>&1; then
  gh release edit "$TAG" --title "沐云杪AI v$VERSION（测试版）" --notes-file "$NOTES_FILE" --prerelease
  gh release upload "$TAG" "$ASSET" --clobber
else
  gh release create "$TAG" "$ASSET" --target main --prerelease \
    --title "沐云杪AI v$VERSION（测试版）" --notes-file "$NOTES_FILE"
fi

if [ -n "$OLD_TAG" ] && [ "$OLD_TAG" != "$TAG" ]; then
  gh release delete "$OLD_TAG" --yes --cleanup-tag 2>/dev/null || git push origin ":refs/tags/$OLD_TAG" 2>/dev/null || true
fi
gh release view "$TAG" --json tagName,assets --jq '.tagName + " " + (.assets[] | .name + " " + ((.size)|tostring))'
