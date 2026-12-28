#!/usr/bin/env bash
set -euo pipefail

./scripts/test_package_uid.sh

./gradlew testLocalUsbDebugUnitTest lintLocalUsbDebug assembleLocalUsbDebug --no-daemon
./gradlew :provider-probe:assembleDebug :provider-probe:assembleDebugAndroidTest --no-daemon

manifest="$(find app/build/intermediates/merged_manifest/localUsbDebug -name AndroidManifest.xml | head -n1)"
apk="$(find app/build/outputs/apk/localUsb/debug -maxdepth 1 -name '*.apk' | head -n1)"

if [[ -z "${manifest}" || -z "${apk}" ]]; then
  echo "localUsb manifest or APK was not produced" >&2
  exit 1
fi

python3 scripts/audit_local_usb.py "${manifest}" --apk "${apk}"
python3 scripts/audit_api30_floor.py
python3 scripts/audit_actions_policy.py
python3 scripts/test_audit_actions_policy.py
sha256sum "${apk}"
"${ANDROID_HOME}/build-tools/35.0.0/apksigner" verify --verbose --print-certs "${apk}"
