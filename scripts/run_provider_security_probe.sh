#!/usr/bin/env bash
set -euo pipefail

portal_package=com.mobilerun.portal
probe_package=com.mobilerun.portal.providerprobe
artifacts="${PORTAL_EMULATOR_ARTIFACTS:-build/headless-emulator}"
mkdir -p "${artifacts}"

./gradlew \
  assembleLocalUsbDebug \
  :provider-probe:assembleDebug \
  :provider-probe:assembleDebugAndroidTest \
  --no-daemon

portal_apk="$(find app/build/outputs/apk/localUsb/debug -maxdepth 1 -name '*.apk' | head -n1)"
probe_apk="$(find provider-probe/build/outputs/apk/debug -maxdepth 1 -name '*.apk' | head -n1)"
probe_test_apk="$(find provider-probe/build/outputs/apk/androidTest/debug -maxdepth 1 -name '*.apk' | head -n1)"
test -n "${portal_apk}"
test -n "${probe_apk}"
test -n "${probe_test_apk}"

adb uninstall "${probe_package}.test" >/dev/null 2>&1 || true
adb uninstall "${probe_package}" >/dev/null 2>&1 || true
adb install -r -t "${portal_apk}"
adb install -r -t "${probe_apk}"
adb install -r -t "${probe_test_apk}"

portal_uid="$(adb shell dumpsys package "${portal_package}" | sed -n 's/^[[:space:]]*appId=\([0-9]*\).*/\1/p' | head -n1 | tr -d '\r')"
probe_uid="$(adb shell dumpsys package "${probe_package}" | sed -n 's/^[[:space:]]*appId=\([0-9]*\).*/\1/p' | head -n1 | tr -d '\r')"
test -n "${portal_uid}"
test -n "${probe_uid}"
[[ "${portal_uid}" != "${probe_uid}" ]]
printf 'portal_uid=%s\nprobe_uid=%s\n' "${portal_uid}" "${probe_uid}" >"${artifacts}/provider-probe-uids.txt"

adb shell am instrument -w \
  "${probe_package}.test/androidx.test.runner.AndroidJUnitRunner" \
  | tee "${artifacts}/provider-probe-instrumentation.txt"
grep -q '^OK (' "${artifacts}/provider-probe-instrumentation.txt"

# ADB shell remains an intentional caller.
adb shell content query --uri "content://${portal_package}/version" \
  | tee "${artifacts}/provider-shell-access.txt"
grep -q '"status":"success"' "${artifacts}/provider-shell-access.txt"

echo "Foreign app UID rejected; ADB shell retained"
