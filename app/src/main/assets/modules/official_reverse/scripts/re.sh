#!/bin/sh
# 逆向分析模块容器脚本（适配自 13-Qyaill app/src/main/assets/skills/reverse-engineering/re.sh）
# 来源：13-Qyaill（GPL-3.0-only）；本适配文件同样以 GPL-3.0-only 发布，保留原始来源声明。
# 调用契约：宿主传入 MOD_ARGS_JSON / MOD_PKG / MOD_TOOL / MOD_CALL_ID / MOD_OUT_DIR；
# 参数不拼接进 sh -c 命令串，脚本内只读取 MOD_ARGS_JSON 并经 POSIX 参数校验后调用容器工具。
set -eu

: "${MOD_TOOL:?missing MOD_TOOL}"
: "${MOD_ARGS_JSON:?missing MOD_ARGS_JSON}"

WORK="${MOD_OUT_DIR:-/root/workspace/.module_tmp/official_reverse}"
mkdir -p "$WORK"

arg_of() {
  # 从 MOD_ARGS_JSON 中安全提取顶层字符串字段，不执行任何动态求值。
  KEY="$1"
  printf '%s' "$MOD_ARGS_JSON" | sed -n "s/.*\"$KEY\"[[:space:]]*:[[:space:]]*\"\([^\"]*\)\".*/\1/p" | head -n 1
}

bool_of() {
  KEY="$1"
  case "$(printf '%s' "$MOD_ARGS_JSON" | sed -n "s/.*\"$KEY\"[[:space:]]*:[[:space:]]*\(true\|false\).*/\1/p" | head -n 1)" in
    true) printf 'true' ;;
    *) printf 'false' ;;
  esac
}

resolve_path() {
  P="$1"
  case "$P" in
    /*) printf '%s' "$P" ;;
    *) printf 'root/workspace/%s' "$P" ;;
  esac
}

case "$MOD_TOOL" in
  re_check)
    for bin in java apktool aapt2 jadx zipalign apksigner; do
      command -v "$bin" >/dev/null 2>&1 || { echo "MISSING:$bin" >&2; exit 2; }
    done
    printf '{"ok":true,"tools":["java","apktool","aapt2","jadx","zipalign","apksigner"]}\n'
    ;;
  re_info)
    APK="$(resolve_path "$(arg_of path)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    printf '{"file":"%s","sha256":"%s"}\n' "$APK" "$(sha256sum "$APK" | cut -d ' ' -f 1)"
    aapt2 dump badging "$APK" 2>/dev/null | head -n 12 || true
    apksigner verify --verbose "$APK" 2>&1 | head -n 8 || true
    ;;
  re_entry)
    APK="$(resolve_path "$(arg_of path)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    aapt2 dump badging "$APK" | grep -m 1 'launchable-activity' || true
    ;;
  re_manifest)
    APK="$(resolve_path "$(arg_of path)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    apktool d -f -s -o "$WORK/manifest_out" "$APK" >/dev/null
    cat "$WORK/manifest_out/AndroidManifest.xml"
    ;;
  re_unpack)
    APK="$(resolve_path "$(arg_of path)")"
    OUT="$(resolve_path "$(arg_of outdir)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    if [ "$(bool_of resources)" = "true" ]; then
      apktool d -f -o "$OUT" "$APK"
    else
      apktool d -f -s -o "$OUT" "$APK"
    fi
    printf '{"outdir":"%s","files":%s}\n' "$OUT" "$(find "$OUT" -type f | wc -l | tr -d ' ')"
    ;;
  re_java)
    APK="$(resolve_path "$(arg_of path)")"
    OUT="$(resolve_path "$(arg_of outdir)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    mkdir -p "$WORK/jadx_tmp" "$OUT"
    jadx -d "$WORK/jadx_tmp" "$APK" >/dev/null
    cp -R "$WORK/jadx_tmp/." "$OUT/"
    printf '{"outdir":"%s","files":%s}\n' "$OUT" "$(find "$OUT" -type f | wc -l | tr -d ' ')"
    ;;
  re_build)
    DIR="$(resolve_path "$(arg_of dir)")"
    OUT="$(resolve_path "$(arg_of out)")"
    test -d "$DIR" || { echo "DIR_NOT_FOUND:$DIR" >&2; exit 3; }
    apktool b -f -o "$OUT" "$DIR"
    printf '{"out":"%s","sha256":"%s"}\n' "$OUT" "$(sha256sum "$OUT" | cut -d ' ' -f 1)"
    ;;
  re_sign)
    IN_APK="$(resolve_path "$(arg_of inApk)")"
    OUT_APK="$(resolve_path "$(arg_of outApk)")"
    test -f "$IN_APK" || { echo "APK_NOT_FOUND:$IN_APK" >&2; exit 3; }
    KEYSTORE="$WORK/debug.jks"
    if [ ! -f "$KEYSTORE" ]; then
      keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
    fi
    zipalign -f -p 4 "$IN_APK" "$OUT_APK"
    apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android "$OUT_APK"
    printf '{"out":"%s","sha256":"%s"}\n' "$OUT_APK" "$(sha256sum "$OUT_APK" | cut -d ' ' -f 1)"
    ;;
  re_verify)
    APK="$(resolve_path "$(arg_of path)")"
    test -f "$APK" || { echo "APK_NOT_FOUND:$APK" >&2; exit 3; }
    apksigner verify --verbose "$APK"
    printf '{"sha256":"%s"}\n' "$(sha256sum "$APK" | cut -d ' ' -f 1)"
    ;;
  *)
    echo "UNKNOWN_MOD_TOOL:$MOD_TOOL" >&2
    exit 4
    ;;
esac
