#!/usr/bin/env bash
# 单向同步 + 轮转归档：宿主机监听 $HOST_APP/output，复制到 $HOME/ai_outputs/latest
# 严禁：rsync --delete、双向同步、删除/修改源端文件。仅“复制到归档 + 只轮转 latest 中同分组旧版本”。
#
# 归档规则：
#   MODE=file（默认）：每个源文件 -> $HOME/ai_outputs/latest/<safe_name>.<timestamp>
#                     同 safe_name 分组只保留最近 KEEP(默认3) 份。
#   MODE=tree：$HOST_APP/output 下每个一级子目录 -> $HOME/ai_outputs/latest/<dir_basename>.<timestamp>/
#              同基名分组只保留最近 KEEP(默认3) 份整树快照。
# 就绪判定：mtime/size/相对路径连续两次观测不变（且间隔 >= STABLE_SEC），或存在完成标记：
#   file 模式：<file>.done          tree 模式：<dir>/.done 或 <dir>.done（与目录同级）
# 轮询兜底固定 POLL_SEC 秒；inotifywait 可用时仅用于加速，失败自动退回轮询。
#
# 环境变量 / 配置文件 $HOME/.config/miao-sync/sync.env（可选）：
#   MODE=file|tree  KEEP=3  POLL_SEC=5  STABLE_SEC=2  SYNC_USE_INOTIFY=auto|1|0  HOST_APP=...
# 测试/调试可用：sync-outputs.sh --once   （执行单次扫描，配合 .done 或已有稳定状态）
set -uo pipefail

HOME_DIR="${HOME:-/data/data/com.termux/files/home}"
CONF_FILE="${SYNC_CONF:-$HOME_DIR/.config/miao-sync/sync.env}"
if [ -f "$CONF_FILE" ] && [ -r "$CONF_FILE" ]; then
    set -a
    # shellcheck disable=SC1090
    . "$CONF_FILE"
    set +a
fi

DEFAULT_HOST_APP="/storage/emulated/0/Mychangwu"
SHARED_HOST_APP="$HOME_DIR/storage/shared/Mychangwu"
FORBIDDEN_PATH="$HOME_DIR/projects/myapp"

MODE="${MODE:-file}"
KEEP="${KEEP:-3}"
POLL_SEC="${POLL_SEC:-5}"
STABLE_SEC="${STABLE_SEC:-2}"
SYNC_USE_INOTIFY="${SYNC_USE_INOTIFY:-auto}"

case "$MODE" in file|tree) ;; *) MODE="file" ;; esac
case "$KEEP" in ''|*[!0-9]*|0) KEEP=3 ;; esac
case "$POLL_SEC" in ''|*[!0-9]*|0) POLL_SEC=5 ;; esac
case "$STABLE_SEC" in ''|*[!0-9]*) STABLE_SEC=2 ;; esac
if [ "$STABLE_SEC" -gt "$POLL_SEC" ]; then STABLE_SEC="$POLL_SEC"; fi

die() {
    printf 'sync-outputs: %s\n' "$*" >&2
    exit 2
}

resolve_host_app() {
    local candidate=""
    if [ -n "${HOST_APP:-}" ]; then
        candidate="$HOST_APP"
        case "$candidate" in
            "$FORBIDDEN_PATH"|"$FORBIDDEN_PATH"/*) die "禁用路径 ~/projects/myapp" ;;
        esac
        printf '%s\n' "$candidate"
        return 0
    fi
    if [ -d "$DEFAULT_HOST_APP" ] && [ -w "$DEFAULT_HOST_APP" ]; then
        printf '%s\n' "$DEFAULT_HOST_APP"
        return 0
    fi
    if [ -d "$SHARED_HOST_APP" ] && [ -w "$SHARED_HOST_APP" ]; then
        printf '%s\n' "$SHARED_HOST_APP"
        return 0
    fi
    die "共享根不可用：$DEFAULT_HOST_APP 与 $SHARED_HOST_APP 均不存在或不可写（请先 termux-setup-storage 并授权）"
}

HOST_APP="$(resolve_host_app)"
SRC_DIR="$HOST_APP/output"
ARCHIVE_ROOT="$HOME_DIR/ai_outputs"
LATEST_DIR="$ARCHIVE_ROOT/latest"
TMP_DIR="$ARCHIVE_ROOT/.tmp"
STATE_FILE="$ARCHIVE_ROOT/.sync-state.tsv"
LOCK_DIR="$ARCHIVE_ROOT/.sync.lock"
LOG_FILE="$ARCHIVE_ROOT/sync.log"

mkdir -p "$SRC_DIR" "$LATEST_DIR" "$TMP_DIR" "$ARCHIVE_ROOT" || die "无法创建目录（$SRC_DIR / $ARCHIVE_ROOT）"

# 日志超过 5MB 时轮转一次（归档日志本身不属于 latest 轮转对象）
if [ -f "$LOG_FILE" ]; then
    log_size="$(wc -c < "$LOG_FILE" 2>/dev/null | tr -d ' ' || printf '0')"
    case "$log_size" in ''|*[!0-9]*) log_size=0 ;; esac
    if [ "$log_size" -gt 5242880 ]; then
        mv -f "$LOG_FILE" "$LOG_FILE.1" 2>/dev/null || true
    fi
fi

log() {
    printf '%s %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" >> "$LOG_FILE" 2>/dev/null || true
}

LOCKED=0
release_lock() {
    if [ "$LOCKED" -eq 1 ] && [ -d "$LOCK_DIR" ]; then
        local owner
        owner="$(cat "$LOCK_DIR/pid" 2>/dev/null || true)"
        if [ "$owner" = "$$" ]; then
            rm -rf "$LOCK_DIR" 2>/dev/null || true
        fi
        LOCKED=0
    fi
}

acquire_lock() {
    if mkdir "$LOCK_DIR" 2>/dev/null; then
        printf '%s\n' "$$" > "$LOCK_DIR/pid"
        LOCKED=1
        trap 'release_lock' EXIT
        trap 'release_lock; exit 0' INT TERM HUP
        return 0
    fi
    local old=""
    old="$(cat "$LOCK_DIR/pid" 2>/dev/null || true)"
    if [ -n "$old" ] && kill -0 "$old" 2>/dev/null; then
        log "已有同步实例运行（pid=$old），本实例退出"
        return 1
    fi
    # 清理上次异常退出的陈旧锁
    rm -rf "$LOCK_DIR" 2>/dev/null || true
    if mkdir "$LOCK_DIR" 2>/dev/null; then
        printf '%s\n' "$$" > "$LOCK_DIR/pid"
        LOCKED=1
        trap 'release_lock' EXIT
        trap 'release_lock; exit 0' INT TERM HUP
        return 0
    fi
    log "获取实例锁失败：$LOCK_DIR"
    return 1
}

declare -A ARCHIVED=()
declare -A LAST_SIG=()
declare -A LAST_SINCE=()

load_state() {
    ARCHIVED=()
    if [ -f "$STATE_FILE" ]; then
        local key val
        while IFS=$'\t' read -r key val; do
            [ -n "$key" ] || continue
            ARCHIVED["$key"]="$val"
        done < "$STATE_FILE"
    fi
}

save_state() {
    local tmp="$STATE_FILE.tmp.$$"
    : > "$tmp" || return 0
    local key
    for key in "${!ARCHIVED[@]}"; do
        printf '%s\t%s\n' "$key" "${ARCHIVED[$key]}" >> "$tmp"
    done
    mv -f "$tmp" "$STATE_FILE" 2>/dev/null || rm -f "$tmp" 2>/dev/null || true
}

safe_name() {
    local s="$1"
    s="${s//\//__}"
    s="${s//\\/_}"
    s="$(printf '%s' "$s" | sed 's/[[:space:]]/_/g; s/[*?]/_/g; s/\[/_/g; s/\]/_/g; s/^\.\+//')"
    [ -n "$s" ] || s="unnamed"
    printf '%s' "$s"
}

file_sig() {
    local f="$1" size mtime
    size="$(stat -c '%s' "$f" 2>/dev/null)" || return 1
    mtime="$(stat -c '%Y' "$f" 2>/dev/null)" || return 1
    printf '%s:%s\n' "$size" "$mtime"
}

tree_sig() {
    local dir="$1" out
    # 逐个 stat 再排序校验和：不依赖 find -exec + / xargs（对环境变量长度与 busybox 兼容更稳）
    out="$(
        find "$dir" -type f ! -name '.*' ! -name '*.done' -print 2>/dev/null |
            while IFS= read -r f; do
                [ -n "$f" ] || continue
                stat -c '%n|%s|%Y' "$f" 2>/dev/null || true
            done | LC_ALL=C sort | cksum 2>/dev/null
    )" || return 1
    printf '%s\n' "$out" | tr -s ' ' ':' | sed 's/[[:space:]]*$//'
}

# 轮转：仅删除 latest 中同分组的旧版本，按时间戳文件名倒序保留前 KEEP 份
rotate_group_files() {
    local safe="$1" count=0 f
    while IFS= read -r f; do
        [ -n "$f" ] || continue
        count=$((count + 1))
        if [ "$count" -gt "$KEEP" ]; then
            rm -f -- "$f" && log "轮转删除文件 $(basename "$f")"
        fi
    done < <(find "$LATEST_DIR" -maxdepth 1 -type f -name "$safe.*" -print 2>/dev/null | LC_ALL=C sort -r)
}

rotate_group_dirs() {
    local base="$1" count=0 d
    while IFS= read -r d; do
        [ -n "$d" ] || continue
        count=$((count + 1))
        if [ "$count" -gt "$KEEP" ]; then
            rm -rf -- "$d" && log "轮转删除目录 $(basename "$d")"
        fi
    done < <(find "$LATEST_DIR" -maxdepth 1 -type d -name "$base.*" -print 2>/dev/null | LC_ALL=C sort -r)
}

unique_dest() {
    local base="$1" dest n=1
    dest="$base"
    while [ -e "$dest" ]; do
        dest="${base}-$(printf '%02d' "$n")"
        n=$((n + 1))
    done
    printf '%s\n' "$dest"
}

archive_file() {
    local src="$1" rel="$2" sig="$3"
    local safe ts dest tmp new_sig
    safe="$(safe_name "$rel")"
    ts="$(date '+%Y%m%d-%H%M%S')"
    dest="$(unique_dest "$LATEST_DIR/$safe.$ts")"
    tmp="$TMP_DIR/file.$$.$ts.$RANDOM"
    rm -f -- "$tmp" 2>/dev/null || true
    if ! cp -a -- "$src" "$tmp"; then
        log "归档失败（cp）：$rel"
        rm -f -- "$tmp" 2>/dev/null || true
        return 1
    fi
    new_sig="$(file_sig "$src" 2>/dev/null || true)"
    if [ -n "$new_sig" ] && [ "$new_sig" != "$sig" ]; then
        rm -f -- "$tmp" 2>/dev/null || true
        log "复制期间源文件发生变化，稍后重试：$rel"
        return 1
    fi
    if ! mv -- "$tmp" "$dest"; then
        log "归档失败（mv）：$rel"
        rm -f -- "$tmp" 2>/dev/null || true
        return 1
    fi
    ARCHIVED["f:$rel"]="$sig"
    save_state
    log "归档文件 $rel -> latest/$(basename "$dest")"
    rotate_group_files "$safe"
    return 0
}

archive_tree() {
    local src="$1" raw_base="$2" sig="$3"
    local base ts dest tmp new_sig
    base="$(safe_name "$raw_base")"
    ts="$(date '+%Y%m%d-%H%M%S')"
    dest="$(unique_dest "$LATEST_DIR/$base.$ts")"
    tmp="$TMP_DIR/tree.$$.$ts.$RANDOM"
    rm -rf -- "$tmp" 2>/dev/null || true
    if ! cp -a -- "$src" "$tmp"; then
        log "归档失败（cp -a 目录）：$raw_base"
        rm -rf -- "$tmp" 2>/dev/null || true
        return 1
    fi
    new_sig="$(tree_sig "$src" 2>/dev/null || true)"
    if [ -n "$new_sig" ] && [ "$new_sig" != "$sig" ]; then
        rm -rf -- "$tmp" 2>/dev/null || true
        log "复制期间源目录发生变化，稍后重试：$raw_base"
        return 1
    fi
    if ! mv -- "$tmp" "$dest"; then
        log "归档失败（mv 目录）：$raw_base"
        rm -rf -- "$tmp" 2>/dev/null || true
        return 1
    fi
    ARCHIVED["t:$raw_base"]="$sig"
    save_state
    log "归档目录 $raw_base -> latest/$(basename "$dest")/"
    rotate_group_dirs "$base"
    return 0
}

scan_files() {
    local now f rel key sig marker since
    now="$(date +%s)"
    while IFS= read -r f; do
        [ -n "$f" ] || continue
        rel="${f#"$SRC_DIR"/}"
        key="f:$rel"
        sig="$(file_sig "$f")" || continue
        if [ "${ARCHIVED[$key]:-}" = "$sig" ]; then
            continue
        fi
        marker=0
        if [ -f "$f.done" ]; then marker=1; fi
        if [ "$marker" -eq 1 ]; then
            archive_file "$f" "$rel" "$sig" || true
            LAST_SIG["$key"]="$sig"
            LAST_SINCE["$key"]="$now"
            continue
        fi
        if [ "${LAST_SIG[$key]:-}" = "$sig" ]; then
            since="${LAST_SINCE[$key]:-$now}"
            if [ $((now - since)) -ge "$STABLE_SEC" ]; then
                archive_file "$f" "$rel" "$sig" || true
                LAST_SIG["$key"]="$sig"
                LAST_SINCE["$key"]="$now"
            fi
        else
            LAST_SIG["$key"]="$sig"
            LAST_SINCE["$key"]="$now"
        fi
    done < <(find "$SRC_DIR" \( -name '.*' -prune \) -o \( -type f ! -name '*.done' -print \) 2>/dev/null | LC_ALL=C sort)
}

scan_trees() {
    local now d raw_base base key sig marker since
    now="$(date +%s)"
    while IFS= read -r d; do
        [ -n "$d" ] || continue
        raw_base="$(basename "$d")"
        base="$(safe_name "$raw_base")"
        key="t:$raw_base"
        sig="$(tree_sig "$d")" || continue
        if [ "${ARCHIVED[$key]:-}" = "$sig" ]; then
            continue
        fi
        marker=0
        if [ -f "$d/.done" ] || [ -f "$SRC_DIR/$raw_base.done" ]; then marker=1; fi
        if [ "$marker" -eq 1 ]; then
            archive_tree "$d" "$raw_base" "$sig" || true
            LAST_SIG["$key"]="$sig"
            LAST_SINCE["$key"]="$now"
            continue
        fi
        if [ "${LAST_SIG[$key]:-}" = "$sig" ]; then
            since="${LAST_SINCE[$key]:-$now}"
            if [ $((now - since)) -ge "$STABLE_SEC" ]; then
                archive_tree "$d" "$raw_base" "$sig" || true
                LAST_SIG["$key"]="$sig"
                LAST_SINCE["$key"]="$now"
            fi
        else
            LAST_SIG["$key"]="$sig"
            LAST_SINCE["$key"]="$now"
        fi
    done < <(find "$SRC_DIR" -mindepth 1 -maxdepth 1 -type d ! -name '.*' -print 2>/dev/null | LC_ALL=C sort)
}

scan_once() {
    if [ "$MODE" = "tree" ]; then
        scan_trees
    else
        scan_files
    fi
    # 清理可能残留的过期临时文件（只清 .tmp 中超过 1 小时的自身临时项）
    find "$TMP_DIR" -mindepth 1 -maxdepth 1 -mmin +60 -exec rm -rf -- {} + 2>/dev/null || true
}

main() {
    acquire_lock || exit 0
    load_state
    if [ "${1:-}" = "--once" ]; then
        scan_once
        release_lock
        exit 0
    fi

    log "同步启动 pid=$$ MODE=$MODE HOST_APP=$HOST_APP SRC=$SRC_DIR KEEP=$KEEP POLL_SEC=$POLL_SEC STABLE_SEC=$STABLE_SEC"

    local inotify_ok=0
    if [ "$SYNC_USE_INOTIFY" != "0" ] && command -v inotifywait >/dev/null 2>&1; then
        inotify_ok=1
    fi
    if [ "$inotify_ok" -eq 0 ] && [ "$SYNC_USE_INOTIFY" = "1" ]; then
        log "已设置 SYNC_USE_INOTIFY=1 但未找到 inotifywait，将使用 ${POLL_SEC}s 轮询兜底"
    fi

    while true; do
        scan_once
        if [ "$inotify_ok" -eq 1 ]; then
            local started rc elapsed
            started="$(date +%s)"
            inotifywait -q -t "$POLL_SEC" -e modify,close_write,create,delete,moved_to,moved_from "$SRC_DIR" >/dev/null 2>&1
            rc=$?
            elapsed=$(( $(date +%s) - started ))
            if [ "$rc" -ne 0 ] && [ "$elapsed" -lt $((POLL_SEC - 1)) ]; then
                inotify_ok=0
                log "inotifywait 不可用（rc=$rc，共享存储常见），已退回 ${POLL_SEC}s 轮询"
                sleep "$POLL_SEC"
            fi
        else
            sleep "$POLL_SEC"
        fi
    done
}

main "$@"
