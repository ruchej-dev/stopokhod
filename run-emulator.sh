#!/usr/bin/env bash
# Запуск приложения в окне эмулятора на ПК (Linux).
# Требуется: Android SDK с пакетами emulator, platform-tools и system-image android-34.
#
# SDK берётся из local.properties, $ANDROID_HOME или ~/Android/Sdk — см. tools/android-env.sh.
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"
# shellcheck source=tools/android-env.sh
. "$PROJECT_DIR/tools/android-env.sh"

AVD="${AVD_NAME:-Pedometer}"

resolve_android_sdk
require_emulator

if adb_has_device; then
    echo "Использую уже запущенное устройство: $("$ADB" get-serialno)"
else
    ensure_avd "$AVD"
    start_emulator "$AVD" -gpu host
    echo "Эмулятор загрузился."
fi

# run-pc.sh сжимает экран под окно scrcpy; здесь возвращаем нормальный вид.
"$ADB" shell wm size reset
"$ADB" shell wm density reset

launch_app

echo "Готово: приложение открыто в эмуляторе."
