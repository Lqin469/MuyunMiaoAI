#!/usr/bin/env bash
# 沐云杪AI 一键环境检查/初始化（AI 与开发者通用）
# 用法：bash scripts/bootstrap.sh [--check] [--download] [--verify-assets] [--skip-build] [--force-refresh-models]
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT" || exit 1
CONFIG="$ROOT/dev-env.json"
MODE_CHECK=0; MODE_DOWNLOAD=0; MODE_ASSETS=0; SKIP_BUILD=0; FORCE_MODELS=0
for arg in "$@"; do
  case "$arg" in
    --check) MODE_CHECK=1 ;;
    --download) MODE_DOWNLOAD=1 ;;
    --verify-assets) MODE_ASSETS=1 ;;
    --skip-build) SKIP_BUILD=1 ;;
    --force-refresh-models) FORCE_MODELS=1 ;;
    -h|--help) sed -n '2,4p' "$0"; exit 0 ;;
    *) echo "未知参数：$arg（可用：--check --download --verify-assets --skip-build --force-refresh-models）"; exit 64 ;;
  esac
done

PY="$(command -v python3 || command -v python || true)"
jget() {
  local key="$1" def="${2:-}"
  if [ -n "$PY" ] && [ -f "$CONFIG" ]; then
    local val
    val="$("$PY" -c 'import json,sys
cfg=json.load(open(sys.argv[1],encoding="utf-8"))
cur=cfg
for part in sys.argv[2].split("."):
    cur=cur[int(part)] if isinstance(cur,list) else cur[part]
print(json.dumps(cur,ensure_ascii=False) if isinstance(cur,(dict,list)) else ("" if cur is None else cur))' "$CONFIG" "$key" 2>/dev/null | tr -d '\r')"
    [ -n "$val" ] && { echo "$val"; return; }
  fi
  echo "$def"
}

info() { printf '  %s\n' "$*"; }
ok() { printf '  [OK] %s\n' "$*"; }
miss() { printf '  [MISS] %s\n' "$*"; }

download_with_retry() {
  local dest="$1"; shift
  local dir; dir="$(dirname "$dest")"; mkdir -p "$dir"
  local part="${dest}.part"
  for url in "$@"; do
    [ -z "$url" ] && continue
    for attempt in 1 2 3; do
      info "下载（第 $attempt/3 次）：$url"
      if command -v curl >/dev/null 2>&1; then
        curl -fL --retry 2 --connect-timeout 15 --max-time 900 -C - -o "$part" "$url" && [ -s "$part" ] && mv -f "$part" "$dest" && return 0
      elif command -v wget >/dev/null 2>&1; then
        wget -c -T 30 -O "$part" "$url" && [ -s "$part" ] && mv -f "$part" "$dest" && return 0
      else
        miss "未找到 curl/wget，无法自动下载"; return 1
      fi
      sleep $((attempt * 2))
    done
    miss "该源失败，尝试下一个镜像：$url"
  done
  return 1
}

check_assets() {
  echo "== 1. 必要资源与内置模块 =="
  local missing=0
  local list
  list="$(jget requiredAssets '[]')"
  if [ -n "$PY" ] && [ "$list" != "[]" ]; then
    while IFS= read -r f; do
      [ -z "$f" ] && continue
      if [ -s "$ROOT/$f" ]; then ok "$f ($(wc -c < "$ROOT/$f" | tr -d ' ') bytes)"; else miss "$f（缺失或为空）"; missing=1; fi
    done < <("$PY" -c 'import json,sys; [print(x) for x in json.loads(sys.argv[1])]' "$list" | tr -d '\r')
  else
    for f in app/src/main/assets/container/alpine-rootfs-arm64.bin app/src/main/assets/container/alpine-rootfs-x86_64.bin app/src/main/assets/models.json app/src/main/assets/config/model_sources.json app/src/main/jniLibs/arm64-v8a/libproot.so app/src/main/jniLibs/arm64-v8a/libproot-loader.so app/src/main/jniLibs/arm64-v8a/libproot-loader32.so app/src/main/jniLibs/arm64-v8a/libtalloc.so app/src/main/jniLibs/arm64-v8a/libandroid-shmem.so app/src/main/jniLibs/x86_64/libproot.so app/src/main/jniLibs/x86_64/libproot-loader.so app/src/main/jniLibs/x86_64/libproot-loader32.so app/src/main/jniLibs/x86_64/libtalloc.so app/src/main/jniLibs/x86_64/libandroid-shmem.so; do
      if [ -s "$ROOT/$f" ]; then ok "$f"; else miss "$f（缺失或为空）"; missing=1; fi
    done
  fi
  if [ -f "$ROOT/app/src/main/assets/models.json" ] && [ -n "$PY" ]; then
    if "$PY" -c 'import json,sys; d=json.load(open(sys.argv[1],encoding="utf-8")); assert sum(len(v.get("models",{})) for v in d.values())>0' "$ROOT/app/src/main/assets/models.json" 2>/dev/null; then
      ok "模型元数据目录 JSON 可解析"
    else
      miss "app/src/main/assets/models.json 不是合法 JSON"; missing=1
    fi
  fi
  if [ "$missing" != 0 ]; then
    echo "  → 修复：git checkout -- app/src/main/assets app/src/main/jniLibs 或重新拉取完整仓库（资源已随仓库提交，无需额外下载）"
    return 1
  fi
  echo "  → 模型元数据刷新配置：$(jget modelResources.sourcesConfig app/src/main/assets/config/model_sources.json)（TTL $(jget modelResources.refreshHours 12)h，重试 $(jget modelResources.retries 2) 次）"
  return 0
}

JAVA_HOME_FOUND=""
check_java() {
  echo "== 2. JDK 17 =="
  local candidates=()
  [ -n "${JAVA_HOME:-}" ] && candidates+=("$JAVA_HOME")
  candidates+=("C:/Users/admin/.jdks/jbr-17.0.14" "$HOME/.jdks/jbr-17.0.14" "/usr/lib/jvm/java-17-openjdk-amd64" "/usr/lib/jvm/temurin-17-jdk-amd64")
  if [ -n "$PY" ]; then
    while IFS= read -r h; do [ -n "$h" ] && candidates+=("$h"); done < <("$PY" -c 'import json,os,sys; [print(os.path.expandvars(x)) for x in json.load(open(sys.argv[1],encoding="utf-8"))["jdk"].get("hints",[])]' "$CONFIG" 2>/dev/null | tr -d '\r')
  fi
  for c in "${candidates[@]}"; do
    if [ -x "$c/bin/java" ] || [ -x "$c/bin/java.exe" ]; then
      local ver; ver="$("$c/bin/java" -version 2>&1 | head -n 1)"
      if echo "$ver" | grep -qE '"(1\.)?(1[7-9]|2[0-9])'; then JAVA_HOME_FOUND="$c"; ok "JAVA_HOME=$c（$ver）"; return 0; fi
    fi
  done
  if command -v java >/dev/null 2>&1; then
    local ver; ver="$(java -version 2>&1 | head -n 1)"
    if echo "$ver" | grep -qE '"(1\.)?(1[7-9]|2[0-9])'; then
      JAVA_HOME_FOUND="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"; ok "java 可用：$ver（JAVA_HOME=$JAVA_HOME_FOUND）"; return 0
    fi
  fi
  miss "未找到 JDK 17（需要 17+，项目默认 JBR 17）"
  local dir; dir="$(jget gradle.installDir .tools)"
  if [ "$MODE_DOWNLOAD" = 1 ] && [ -n "$PY" ]; then
    mkdir -p "$ROOT/$dir"
    local mirrors=()
    while IFS= read -r u; do [ -n "$u" ] && mirrors+=("$u"); done < <("$PY" -c 'import json,sys; [print(x) for x in json.load(open(sys.argv[1],encoding="utf-8"))["jdk"].get("mirrors",[])]' "$CONFIG" | tr -d '\r')
    if download_with_retry "$ROOT/$dir/jdk17.zip" "${mirrors[@]}"; then
      (cd "$ROOT/$dir" && (unzip -q -o jdk17.zip -d jdk17 2>/dev/null || "$PY" -c 'import zipfile; zipfile.ZipFile("jdk17.zip").extractall("jdk17")'))
      JAVA_HOME_FOUND="$("$PY" -c 'import os
for r,d,f in os.walk("jdk17"):
    if os.path.basename(r)=="bin" and ("java.exe" in f or "java" in f):
        print(os.path.abspath(os.path.dirname(r))); break' | tr -d '\r')"
      ok "已下载 JDK 到 $JAVA_HOME_FOUND"; return 0
    fi
    miss "JDK 自动下载失败"
  fi
  echo "  → 手动修复：安装 JDK 17 并 export JAVA_HOME=<jdk17目录>；或运行 bash scripts/bootstrap.sh --download"
  return 1
}

GRADLE_BIN=""
check_gradle() {
  echo "== 3. Gradle 8.14 =="
  local gv; gv="$(jget gradle.version 8.14)"
  local candidates=()
  command -v gradle >/dev/null 2>&1 && candidates+=("$(command -v gradle)")
  candidates+=("$ROOT/.tools/gradle-$gv/bin/gradle" "$HOME/.gradle/wrapper/dists/gradle-$gv-all/"*"/gradle-$gv/bin/gradle")
  for c in "${candidates[@]}"; do
    if [ -f "$c" ]; then GRADLE_BIN="$c"; ok "Gradle: $c"; return 0; fi
  done
  if [ "$MODE_DOWNLOAD" = 1 ] && [ -n "$PY" ]; then
    local dir; dir="$(jget gradle.installDir .tools)"
    mkdir -p "$ROOT/$dir"
    local mirrors=()
    while IFS= read -r u; do [ -n "$u" ] && mirrors+=("$u"); done < <("$PY" -c 'import json,sys; [print(x) for x in json.load(open(sys.argv[1],encoding="utf-8"))["gradle"].get("mirrors",[])]' "$CONFIG" | tr -d '\r')
    local zip="$ROOT/$dir/gradle-$gv-all.zip"
    if download_with_retry "$zip" "${mirrors[@]}"; then
      (cd "$ROOT/$dir" && (unzip -q -o "gradle-$gv-all.zip" 2>/dev/null || "$PY" -c 'import zipfile,sys; zipfile.ZipFile(sys.argv[1]).extractall(".")' "gradle-$gv-all.zip"))
      if [ -f "$ROOT/$dir/gradle-$gv/bin/gradle" ]; then GRADLE_BIN="$ROOT/$dir/gradle-$gv/bin/gradle"; ok "已下载 Gradle 到 $GRADLE_BIN"; return 0; fi
    fi
    miss "Gradle 自动下载失败"
  else
    miss "未找到 Gradle $gv"
  fi
  echo "  → 手动修复：下载 $(jget gradle.downloadUrl '') 解压到 .tools/，或运行 bash scripts/bootstrap.sh --download"
  return 1
}

ANDROID_SDK_FOUND=""
check_android() {
  echo "== 4. Android SDK =="
  local candidates=()
  [ -n "${ANDROID_HOME:-}" ] && candidates+=("$ANDROID_HOME")
  [ -n "${ANDROID_SDK_ROOT:-}" ] && candidates+=("$ANDROID_SDK_ROOT")
  if [ -f "$ROOT/local.properties" ]; then
    local sd; sd="$(grep -E '^sdk.dir=' "$ROOT/local.properties" | head -n1 | cut -d= -f2- | sed 's#\\\\#/#g')"
    [ -n "$sd" ] && candidates+=("$sd")
  fi
  candidates+=("C:/Users/admin/AppData/Local/Android/Sdk" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk")
  if [ -n "$PY" ]; then
    while IFS= read -r h; do [ -n "$h" ] && candidates+=("$h"); done < <("$PY" -c 'import json,os,sys; [print(os.path.expandvars(x)) for x in json.load(open(sys.argv[1],encoding="utf-8"))["androidSdk"].get("hints",[])]' "$CONFIG" 2>/dev/null | tr -d '\r')
  fi
  local cs; cs="$(jget androidSdk.compileSdk 36)"
  for c in "${candidates[@]}"; do
    [ -z "$c" ] && continue
    if [ -d "$c/platforms/android-$cs" ] && [ -d "$c/build-tools" ]; then
      ANDROID_SDK_FOUND="$c"; ok "Android SDK: $c（platforms/android-$cs 存在）"
      if [ ! -f "$ROOT/local.properties" ] || ! grep -q '^sdk.dir=' "$ROOT/local.properties"; then
        echo "sdk.dir=${c//\\//}" > "$ROOT/local.properties"; info "已写入 local.properties 的 sdk.dir"
      fi
      return 0
    fi
  done
  miss "未找到包含 platforms/android-$cs 的 Android SDK"
  if [ "$MODE_DOWNLOAD" = 1 ] && [ -n "$PY" ]; then
    local dir; dir="$(jget gradle.installDir .tools)"
    local sdk="$ROOT/$dir/android-sdk"; mkdir -p "$sdk"
    local zip="$ROOT/$dir/cmdline-tools.zip"
    local urls=()
    while IFS= read -r u; do [ -n "$u" ] && urls+=("$u"); done < <("$PY" -c 'import json,sys; [print(x) for x in json.load(open(sys.argv[1],encoding="utf-8"))["androidSdk"].get("downloadUrls",[])]' "$CONFIG" | tr -d '\r')
    if download_with_retry "$zip" "${urls[@]}"; then
      rm -rf "$sdk/cmdline-tools" && mkdir -p "$sdk/cmdline-tools"
      (cd "$sdk/cmdline-tools" && (unzip -q -o "$zip" 2>/dev/null || "$PY" -c 'import zipfile,sys; zipfile.ZipFile(sys.argv[1]).extractall(".")' "$zip"))
      if [ -d "$sdk/cmdline-tools/bin" ]; then mkdir -p "$sdk/cmdline-tools/latest-tmp" && mv "$sdk/cmdline-tools/"* "$sdk/cmdline-tools/latest-tmp/" 2>/dev/null; mkdir -p "$sdk/cmdline-tools/latest"; mv "$sdk/cmdline-tools/latest-tmp/"* "$sdk/cmdline-tools/latest/" 2>/dev/null; rmdir "$sdk/cmdline-tools/latest-tmp" 2>/dev/null; fi
      local sm="$sdk/cmdline-tools/latest/bin/sdkmanager"
      if [ -f "$sm" ]; then
        [ -n "$JAVA_HOME_FOUND" ] && export JAVA_HOME="$JAVA_HOME_FOUND"
        local pkgs; pkgs="$(jget androidSdk.requiredPackages '["platform-tools","platforms;android-36","build-tools;36.0.0"]')"
        while IFS= read -r p; do
          [ -z "$p" ] && continue
          yes | "$sm" --sdk_root="$sdk" --licenses >/dev/null 2>&1 || true
          "$sm" --sdk_root="$sdk" "$p" || miss "安装 $p 失败"
        done < <("$PY" -c 'import json,sys; [print(x) for x in json.loads(sys.argv[1])]' "$pkgs" | tr -d '\r')
        if [ -d "$sdk/platforms/android-$cs" ]; then
          echo "sdk.dir=${sdk//\\//}" > "$ROOT/local.properties"
          ANDROID_SDK_FOUND="$sdk"; ok "已下载 Android SDK 到 $sdk 并写入 local.properties"; return 0
        fi
      fi
    fi
    miss "Android SDK 自动安装失败"
  fi
  echo "  → 手动修复：安装 Android SDK（API $cs + build-tools），设置 ANDROID_HOME 或写 local.properties 的 sdk.dir=..."
  echo "  → 镜像：$(jget androidSdk.downloadUrls '')；或运行 bash scripts/bootstrap.sh --download"
  return 1
}

check_model_resources() {
  echo "== 5. 模型/资源下载配置 =="
  if [ -f "$ROOT/app/src/main/assets/config/model_sources.json" ]; then ok "应用内镜像源配置存在（models.dev → jsDelivr → GitHub Raw，失败回退内置 models.json）"; else miss "缺少 app/src/main/assets/config/model_sources.json"; return 1; fi
  [ "$FORCE_MODELS" = 0 ] && return 0
  local urls=()
  if [ -n "$PY" ]; then while IFS= read -r u; do [ -n "$u" ] && urls+=("$u"); done < <("$PY" -c 'import json,sys; [print(x) for x in json.load(open(sys.argv[1],encoding="utf-8"))["modelResources"].get("mirrors",[])]' "$CONFIG" | tr -d '\r'); fi
  local out="$ROOT/.tools/models.refresh.json"
  if download_with_retry "$out" "${urls[@]}"; then
    if "$PY" -c 'import json,sys; d=json.load(open(sys.argv[1],encoding="utf-8")); assert isinstance(d,dict) and len(d)>0' "$out" 2>/dev/null; then
      cp -f "$out" "$ROOT/app/src/main/assets/models.json"; ok "模型元数据已刷新到 app/src/main/assets/models.json"
    else miss "下载内容不是合法模型目录，保留原 assets/models.json"; fi
  else miss "模型元数据刷新失败（应用运行时会自动回退内置/缓存目录）"; fi
  return 0
}

run_build() {
  [ "$SKIP_BUILD" = 1 ] && { info "跳过构建验证（--skip-build）"; return 0; }
  if [ -z "$GRADLE_BIN" ]; then miss "缺少 Gradle，跳过编译验证"; return 1; fi
  echo "== 6. 编译验证（:app:compileDebugKotlin --offline）=="
  local task; task="$(jget verify.compile ':app:compileDebugKotlin --offline -Pandroid.overridePathCheck=true')"
  # shellcheck disable=SC2086
  JAVA_HOME="${JAVA_HOME_FOUND:-${JAVA_HOME:-}}" "$GRADLE_BIN" $task --console=plain && ok "编译通过，已进入可开发状态" && return 0
  miss "离线编译失败：若依赖缓存缺失，请联网运行一次（settings.gradle.kts 已配置阿里云镜像，自动回退官方源）"
  return 1
}

if [ "$MODE_ASSETS" = 1 ]; then check_assets; exit $?; fi
FAIL=0
check_assets || FAIL=1
check_java || FAIL=1
check_gradle || FAIL=1
check_android || FAIL=1
check_model_resources || FAIL=1
if [ "$FAIL" = 0 ] && [ "$MODE_CHECK" = 0 ]; then run_build || FAIL=1; fi
echo
if [ "$FAIL" = 0 ]; then
  echo "环境就绪：JDK=$JAVA_HOME_FOUND"
  echo "          Gradle=$GRADLE_BIN"
  echo "          AndroidSDK=$ANDROID_SDK_FOUND"
  echo "下一步：JAVA_HOME=\"${JAVA_HOME_FOUND}\" \"${GRADLE_BIN}\" :app:assembleDebug --offline -Pandroid.overridePathCheck=true"
else
  echo "环境尚未就绪：请按上面的 [MISS] 提示修复（可加 --download 自动从镜像补齐；模型/元数据与 APK 内置资源已随仓库提交）。"
fi
exit $FAIL
