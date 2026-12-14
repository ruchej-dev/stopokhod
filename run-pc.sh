#!/usr/bin/env bash
# Смотреть приложение на ПК без Qt-окна эмулятора:
# headless-эмулятор + scrcpy (обычное окно, работает под niri/Wayland без артефактов).
#
# SDK берётся из local.properties, $ANDROID_HOME или ~/Android/Sdk — см. tools/android-env.sh.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"
# shellcheck source=tools/android-env.sh
. "$PROJECT_DIR/tools/android-env.sh"

AVD="${AVD_NAME:-Pedometer}"
# Компактное разрешение, чтобы окно scrcpy влезало в экран (переопределяется через env).
DEVICE_SIZE="${DEVICE_SIZE:-480x1067}"
DEVICE_DENSITY="${DEVICE_DENSITY:-187}"

find_scrcpy() {
    if command -v scrcpy >/dev/null 2>&1; then
        command -v scrcpy
        return 0
    fi
    if [ -n "${SCRCPY:-}" ] && [ -x "${SCRCPY}" ]; then
        printf '%s\n' "$SCRCPY"
        return 0
    fi

    # Статическая сборка, распакованная рядом с JDK/SDK.
    local candidate
    candidate="$(ls -1dt "$HOME"/android-env/scrcpy-*/scrcpy 2>/dev/null | head -n 1 || true)"
    if [ -n "$candidate" ] && [ -x "$candidate" ]; then
        printf '%s\n' "$candidate"
        return 0
    fi

    return 1
}

resolve_android_sdk
require_emulator
SCRCPY_BIN="$(find_scrcpy)" || die "scrcpy не найден.
Поставьте пакет: pacman -S scrcpy
или распакуйте scrcpy-linux-x86_64-*.tar.gz в ~/android-env/
или укажите путь: SCRCPY=/путь/к/scrcpy ./run-pc.sh"

if adb_has_device; then
    echo "Использую уже запущенное устройство: $("$ADB" get-serialno)"
else
    ensure_avd "$AVD"
    # Окно Qt под niri/Wayland глючит: панель уезжает в отдельную колонку, поэтому headless.
    start_emulator "$AVD" -no-window -gpu swiftshader_indirect -no-boot-anim
    echo "Эмулятор загрузился."
fi

# Компактный экран нужен окну scrcpy, поэтому выставляется и на уже запущенном устройстве.
"$ADB" shell wm size "$DEVICE_SIZE"
"$ADB" shell wm density "$DEVICE_DENSITY"

launch_app

exec "$SCRCPY_BIN" --no-audio --window-title="Стопоход (эмулятор)" --stay-awake
