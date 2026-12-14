# shellcheck shell=bash
#
# Shared helpers for run-pc.sh and run-emulator.sh. Sourced, never executed directly.
#
# The SDK is looked up in this order:
#   1. $ANDROID_HOME / $ANDROID_SDK_ROOT
#   2. sdk.dir from local.properties (the source of truth on a developer machine)
#   3. ~/Android/Sdk (the Android Studio default)
# Step 2 is what makes a bare `./run-pc.sh` work on a machine where the SDK lives somewhere else.

PROJECT_DIR="${PROJECT_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
APP_PACKAGE="com.stopokhod.app"
APP_ACTIVITY_PERMISSION="android.permission.ACTIVITY_RECOGNITION"

die() {
    echo "Ошибка: $*" >&2
    exit 1
}

# Prints sdk.dir from local.properties, if the file has one.
sdk_from_local_properties() {
    local props="$PROJECT_DIR/local.properties"
    [ -f "$props" ] || return 1

    local dir
    dir="$(sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*=[[:space:]]*//p' "$props" | tail -n 1)"
    [ -n "$dir" ] || return 1
    printf '%s\n' "$dir"
}

# Sets ANDROID_HOME, ADB and EMU; fails with an actionable message when the SDK is unusable.
resolve_android_sdk() {
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
    if [ -z "$sdk" ]; then
        sdk="$(sdk_from_local_properties || true)"
    fi
    if [ -z "$sdk" ]; then
        sdk="$HOME/Android/Sdk"
    fi

    ANDROID_HOME="$sdk"
    ADB="$ANDROID_HOME/platform-tools/adb"
    EMU="$ANDROID_HOME/emulator/emulator"
    export ANDROID_HOME

    if [ ! -x "$ADB" ]; then
        die "adb не найден: $ADB
Создайте local.properties со строкой sdk.dir=/путь/к/Android/Sdk
или выполните export ANDROID_HOME=/путь/к/Android/Sdk"
    fi
}

require_emulator() {
    [ -x "$EMU" ] || die "эмулятор не найден: $EMU (пакет emulator в sdkmanager)"
    if [ ! -w /dev/kvm ]; then
        echo "Предупреждение: /dev/kvm недоступен, эмулятор будет очень медленным" >&2
    fi
}

# Creates the AVD when it does not exist yet.
ensure_avd() {
    local avd="$1"
    [ -d "$HOME/.android/avd/$avd.avd" ] && return 0

    local avdmanager="$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager"
    [ -x "$avdmanager" ] || die "нет $avdmanager — установите cmdline-tools;latest"

    echo "Создаю AVD '$avd'..."
    echo no | "$avdmanager" create avd \
        -n "$avd" -k "system-images;android-34;google_apis;x86_64" -d pixel_6 --force
}

adb_has_device() {
    "$ADB" get-state >/dev/null 2>&1
}

# Waits until the connected device finished booting; returns non-zero on timeout.
wait_for_boot() {
    local timeout_s="${1:-600}"
    timeout "${ADB_WAIT_TIMEOUT:-180}" "$ADB" wait-for-device ||
        return 1

    local waited=0
    while [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; do
        if [ "$waited" -ge "$timeout_s" ]; then
            return 1
        fi
        sleep 2
        waited=$((waited + 2))
    done
}

# Starts the emulator in the background and waits for a booted Android.
start_emulator() {
    local avd="$1"
    shift

    local log="${EMULATOR_LOG:-/tmp/stopokhod-emulator.log}"
    echo "Запускаю эмулятор '$avd' (лог: $log)..."
    nohup "$EMU" -avd "$avd" -no-snapshot -no-audio -memory 4096 -cores 4 "$@" >"$log" 2>&1 &

    if ! wait_for_boot; then
        echo "--- последние строки $log ---" >&2
        tail -n 15 "$log" >&2 || true
        die "эмулятор не загрузился, смотрите $log"
    fi
}

# Builds, installs and opens the app on the connected device.
launch_app() {
    local install_output status=0
    install_output="$(cd "$PROJECT_DIR" && ./gradlew installDebug 2>&1)" || status=$?
    if [ "$status" -eq 0 ]; then
        printf '%s\n' "$install_output"
    elif printf '%s\n' "$install_output" | grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; then
        # The emulator keeps an app signed with another key (for example the release build).
        # Debug scripts only ever install the debug build, so replace it with a clean debug install.
        echo "Установленная версия $APP_PACKAGE подписана другим ключом — удаляю её и ставлю debug-сборку заново." >&2
        "$ADB" uninstall "$APP_PACKAGE" >/dev/null 2>&1 || true
        (cd "$PROJECT_DIR" && ./gradlew installDebug)
    else
        printf '%s\n' "$install_output" >&2
        return "$status"
    fi

    # Permissions granted earlier survive a reinstall; granting again is harmless.
    "$ADB" shell pm grant "$APP_PACKAGE" "$APP_ACTIVITY_PERMISSION" 2>/dev/null || true

    # MainActivity is not exported: the app is opened through the enabled icon alias.
    local component
    component="$("$ADB" shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$APP_PACKAGE" |
        tail -n 1 | tr -d '\r')"
    [ -n "$component" ] || die "не удалось найти launcher-компонент $APP_PACKAGE — приложение установлено?"

    "$ADB" shell am start -n "$component"
}
