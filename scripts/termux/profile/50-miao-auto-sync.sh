# 仅交互式 Termux shell 生效的自启备选（Termux:Boot 不工作/未安装时使用）
# 安装到 $PREFIX/etc/profile.d/50-miao-auto-sync.sh（由 setup-termux.sh 复制）
# 注意：profile.d 只覆盖“打开交互式终端”这一场景，不能替代 Termux:Boot 的开机自启；
# 如不想交互式自动拉起，可创建 $HOME/.config/miao-sync/disable-profile-autostart。
case "${-:-}" in
    *i*) ;;
    *) return 0 2>/dev/null || exit 0 ;;
esac

if [ -f "$HOME/.config/miao-sync/disable-profile-autostart" ]; then
    return 0 2>/dev/null || exit 0
fi

if [ -x "$HOME/bin/sync-outputs.sh" ]; then
    PIDFILE="$HOME/ai_outputs/sync.pid"
    OLD_PID=""
    if [ -f "$PIDFILE" ]; then
        OLD_PID="$(cat "$PIDFILE" 2>/dev/null || true)"
    fi
    if [ -z "$OLD_PID" ] || ! kill -0 "$OLD_PID" 2>/dev/null; then
        mkdir -p "$HOME/ai_outputs" 2>/dev/null || true
        command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock >/dev/null 2>&1 || true
        nohup "$HOME/bin/sync-outputs.sh" >> "$HOME/ai_outputs/boot.log" 2>&1 &
        printf '%s\n' "$!" > "$PIDFILE" 2>/dev/null || true
    fi
fi
