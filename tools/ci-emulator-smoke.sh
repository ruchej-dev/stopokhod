#!/usr/bin/env bash
# Smoke test of the debug build on a booted emulator (CI matrix API 26 / 36).
set -euo pipefail

APK="app/build/outputs/apk/debug/app-debug.apk"
PKG="com.stopokhod.app"

if [[ ! -f "$APK" ]]; then
    echo "Missing debug APK: $APK" >&2
    exit 1
fi

adb install -r "$APK"

API="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
echo "Emulator API level: $API"

# Grant runtime permissions up front so the smoke run does not wait on system dialogs.
if [[ "$API" -ge 29 ]]; then
    adb shell pm grant "$PKG" android.permission.ACTIVITY_RECOGNITION
fi
if [[ "$API" -ge 33 ]]; then
    adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
fi

# MainActivity is not exported: launch through the enabled launcher alias.
COMPONENT="$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$PKG" | tail -n 1 | tr -d '\r')"
if [[ -z "$COMPONENT" || "$COMPONENT" != "$PKG/"* ]]; then
    echo "Cannot resolve the launcher activity: $COMPONENT" >&2
    exit 1
fi

adb shell am start -W -n "$COMPONENT"
sleep 3

PID="$(adb shell pidof "$PKG" | tr -d '\r')"
if [[ -z "$PID" ]]; then
    echo "The app process is not running after launch" >&2
    exit 1
fi

adb shell uiautomator dump /sdcard/window.xml >/dev/null
if ! adb shell cat /sdcard/window.xml | grep -q "package=\"$PKG\""; then
    echo "The app window is not in the foreground" >&2
    exit 1
fi

# The foreground tracking service must start when the permission is granted.
for _ in $(seq 1 10); do
    if adb shell dumpsys activity services "$PKG" | grep -q "StepCounterService"; then
        break
    fi
    sleep 1
done
if ! adb shell dumpsys activity services "$PKG" | grep -q "StepCounterService"; then
    echo "StepCounterService is not running" >&2
    adb shell dumpsys activity services "$PKG" || true
    exit 1
fi

# Cold restart must restore the process and the service without a crash.
adb shell am force-stop "$PKG"
# MainActivity is not exported: launch through the enabled launcher alias.
COMPONENT="$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$PKG" | tail -n 1 | tr -d '\r')"
if [[ -z "$COMPONENT" || "$COMPONENT" != "$PKG/"* ]]; then
    echo "Cannot resolve the launcher activity: $COMPONENT" >&2
    exit 1
fi

adb shell am start -W -n "$COMPONENT"
sleep 3
if [[ -z "$(adb shell pidof "$PKG" | tr -d '\r')" ]]; then
    echo "The app did not restart after force-stop" >&2
    exit 1
fi

if adb logcat -d -s AndroidRuntime:E | grep -q "FATAL EXCEPTION"; then
    echo "Crash found in logcat" >&2
    adb logcat -d -s AndroidRuntime:E || true
    exit 1
fi

echo "Emulator smoke test passed on API $API"
