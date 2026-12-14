#!/usr/bin/env bash
# Запуск приложения в эмуляторе на ПК (Linux).
# Требуется: Android SDK с пакетами emulator, platform-tools, system-image android-34.
set -e

ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
ADB="$ANDROID_HOME/platform-tools/adb"
EMU="$ANDROID_HOME/emulator/emulator"
AVD="${AVD_NAME:-Pedometer}"

if [ ! -d "$HOME/.android/avd/$AVD.avd" ]; then
    echo "Создаю AVD '$AVD'..."
    echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd \
        -n "$AVD" -k "system-images;android-34;google_apis;x86_64" -d pixel_6 --force
fi

echo "Запускаю эмулятор (окно должно появиться на экране)..."
"$EMU" -avd "$AVD" -gpu host -no-snapshot -no-audio -memory 4096 -cores 4 &

"$ADB" wait-for-device
until [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done
echo "Эмулятор загрузился."

./gradlew installDebug
# MainActivity не экспортирована: запускаем через включённый alias (их несколько — по одному на иконку)
COMPONENT=$("$ADB" shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.stopokhod.app | tail -1 | tr -d '\r')
"$ADB" shell am start -n "$COMPONENT"
echo "Готово: приложение открыто в эмуляторе."
