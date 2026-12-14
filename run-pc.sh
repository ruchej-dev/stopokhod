#!/usr/bin/env bash
# Смотреть приложение на ПК без Qt-окна эмулятора:
# headless-эмулятор + scrcpy (обычное окно, работает под niri/Wayland без артефактов).
set -e

ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
ADB="$ANDROID_HOME/platform-tools/adb"
EMU="$ANDROID_HOME/emulator/emulator"
AVD="${AVD_NAME:-Pedometer}"

# где взять scrcpy: системный, либо статическая сборка рядом
if command -v scrcpy >/dev/null; then
    SCRCPY_BIN="$(command -v scrcpy)"
else
    SCRCPY_BIN="${SCRCPY:-$HOME/android-env/scrcpy-linux-x86_64-v5.1/scrcpy}"
fi

if [ ! -x "$SCRCPY_BIN" ]; then
    echo "scrcpy не найден. Поставьте его: pacman -S scrcpy" >&2
    echo "или скачайте статическую сборку scrcpy-linux-x86_64-*.tar.gz с github.com/Genymobile/scrcpy/releases" >&2
    exit 1
fi

# 1. AVD (создаётся при первом запуске)
if [ ! -d "$HOME/.android/avd/$AVD.avd" ]; then
    echo "Создаю AVD '$AVD'..."
    echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd \
        -n "$AVD" -k "system-images;android-34;google_apis;x86_64" -d pixel_6 --force
fi

# 2. Эмулятор без окна (окно Qt под niri/Wayland глючит: панель уезжает в отдельную колонку)
if ! "$ADB" shell true >/dev/null 2>&1; then
    echo "Запускаю headless-эмулятор..."
    "$EMU" -avd "$AVD" -no-window -gpu swiftshader_indirect \
        -no-snapshot -no-audio -no-boot-anim -memory 4096 -cores 4 &
    "$ADB" wait-for-device
    until [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
        sleep 2
    done
    # компактное разрешение, чтобы окно scrcpy влезало в экран
    "$ADB" shell wm size 480x1067
    "$ADB" shell wm density 187
fi

# 3. Сборка, установка, запуск
./gradlew installDebug
"$ADB" shell pm grant com.stopokhod.app android.permission.ACTIVITY_RECOGNITION 2>/dev/null || true
# MainActivity не экспортирована: запускаем через включённый alias (их несколько — по одному на иконку)
COMPONENT=$("$ADB" shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.stopokhod.app | tail -1 | tr -d '\r')
"$ADB" shell am start -n "$COMPONENT"

# 4. Окно на ПК
exec "$SCRCPY_BIN" --no-audio --window-title="Стопоход (эмулятор)" --stay-awake
