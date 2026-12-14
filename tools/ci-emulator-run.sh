#!/usr/bin/env bash
# Entry point executed inside reactivecircus/android-emulator-runner on a booted emulator.
# Kept as a file because the action splits inline multiline scripts with shell functions.
set -euo pipefail

API_LEVEL="${API_LEVEL:?API_LEVEL is required (matrix api-level)}"

capture_logs() {
    adb logcat -d > "logcat-api-$API_LEVEL.txt" || true
}

if ! bash tools/ci-emulator-smoke.sh; then
    capture_logs
    exit 1
fi

if [[ "$API_LEVEL" == "36" ]]; then
    # Macrobenchmark budgets on the current API level (release-like build).
    adb uninstall com.stopokhod.app || true
    if ! ./gradlew :benchmark:connectedBenchmarkAndroidTest --stacktrace; then
        capture_logs
        exit 1
    fi
    if ! python3 tools/check_benchmark_budget.py \
        benchmark/budgets.json \
        benchmark/build/outputs/connected_android_test_additional_output; then
        capture_logs
        exit 1
    fi
fi
