#!/usr/bin/env bash
set -euo pipefail

artifacts="${PORTAL_EMULATOR_ARTIFACTS:-build/headless-emulator}"
mkdir -p "${artifacts}"

if adb devices | grep -q $'\tdevice$'; then
  exit 0
fi

serial="${PORTAL_ANDROID_SERIAL:-android-runtime:5555}"
deadline=$((SECONDS + 360))
until adb connect "${serial}" >"${artifacts}/adb-connect.txt" 2>&1; do
  if (( SECONDS >= deadline )); then
    echo "Headless Android runtime did not accept ADB within 360 seconds" >&2
    exit 1
  fi
  sleep 2
done

export ANDROID_SERIAL="${serial}"
adb wait-for-device
while [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]]; do
  if (( SECONDS >= deadline )); then
    echo "Headless Android runtime did not boot within 360 seconds" >&2
    exit 1
  fi
  sleep 2
done

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82
