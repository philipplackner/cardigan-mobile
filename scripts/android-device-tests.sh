#!/bin/sh
# Runs the Android device tests. With no device or emulator connected, it starts
# an emulator through the Android CLI first and stops it again afterwards.
# The AVD is ANDROID_TEST_AVD when set, otherwise the first one `android emulator list` prints.
set -u

cd "$(dirname -- "$0")/.." || exit 1

has_device() {
    adb devices | awk 'NR > 1 && $2 == "device" { found = 1 } END { exit !found }'
}

started=""
if ! has_device; then
    command -v android >/dev/null 2>&1 || {
        echo "No Android device is connected and the Android CLI (android) is not on PATH." >&2
        exit 1
    }
    avd=${ANDROID_TEST_AVD:-$(android emulator list 2>/dev/null | head -n 1)}
    [ -n "$avd" ] || {
        echo "No Android device is connected and no AVD exists. Create one with: android emulator create" >&2
        exit 1
    }
    echo "No Android device connected. Starting emulator $avd ..."
    android emulator start --headless "$avd" || {
        echo "Could not start emulator $avd." >&2
        exit 1
    }
    started=$avd
    has_device || {
        echo "Emulator $avd started, but adb sees no device." >&2
        android emulator stop "$avd" >/dev/null 2>&1
        exit 1
    }
fi

./gradlew connectedAndroidDeviceTest
status=$?

[ -n "$started" ] && android emulator stop "$started" >/dev/null 2>&1
exit "$status"
