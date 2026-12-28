#!/usr/bin/env bash
set -euo pipefail

package=com.mobilerun.portal
accessibility_component="${package}/.service.MobilerunAccessibilityService"
artifacts="${PORTAL_EMULATOR_ARTIFACTS:-build/headless-emulator}"
mkdir -p "${artifacts}"

cleanup() {
  adb forward --remove tcp:18080 >/dev/null 2>&1 || true
  adb forward --remove tcp:18081 >/dev/null 2>&1 || true
  adb logcat -d >"${artifacts}/logcat.txt" 2>/dev/null || true
  adb shell dumpsys package "${package}" >"${artifacts}/package.txt" 2>/dev/null || true
  adb shell dumpsys accessibility >"${artifacts}/accessibility.txt" 2>/dev/null || true
}
trap cleanup EXIT

./scripts/start_headless_emulator.sh
./gradlew \
  testLocalUsbDebugUnitTest \
  lintLocalUsbDebug \
  assembleLocalUsbDebug \
  assembleLocalUsbDebugAndroidTest \
  --no-daemon

apk="$(find app/build/outputs/apk/localUsb/debug -maxdepth 1 -name '*.apk' | head -n1)"
test_apk="$(find app/build/outputs/apk/androidTest/localUsb/debug -maxdepth 1 -name '*.apk' | head -n1)"
test -n "${apk}"
test -n "${test_apk}"
cp "${apk}" "${artifacts}/portal-local-usb.apk"

adb uninstall "${package}.test" >/dev/null 2>&1 || true
adb uninstall "${package}" >/dev/null 2>&1 || true
adb install -r -t "${apk}"
adb install -r -t "${test_apk}"
adb shell pm clear "${package}" >/dev/null
adb shell settings put secure enabled_accessibility_services "${accessibility_component}"
adb shell settings put secure accessibility_enabled 1
adb shell am start -W -n "${package}/.ui.MainActivity" >"${artifacts}/launch.txt"

adb shell am instrument -w \
  -e class \
  com.mobilerun.portal.AccessibilityStatusActivityTest,com.mobilerun.portal.core.AccessibilityTreeBuilderInstrumentedTest,com.mobilerun.portal.LocalUsbConformanceInstrumentedTest \
  "${package}.test/androidx.test.runner.AndroidJUnitRunner" \
  | tee "${artifacts}/instrumentation.txt"
grep -q '^OK (' "${artifacts}/instrumentation.txt"
./scripts/run_provider_security_probe.sh

adb shell settings delete secure enabled_accessibility_services || true
adb shell settings put secure accessibility_enabled 0 || true
sleep 1
adb shell settings put secure enabled_accessibility_services "${accessibility_component}" || true
adb shell settings put secure accessibility_enabled 1 || true
adb shell am start -W -n "${package}/.ui.MainActivity" >"${artifacts}/launch-after-tests.txt"
deadline=$((SECONDS + 30))
until adb shell content query --uri "content://${package}/triggers/status" |
  grep -q '"accessibilityServiceConnected":true'; do
  if (( SECONDS >= deadline )); then
    echo "Accessibility service did not reconnect after instrumentation" >&2
    exit 1
  fi
  sleep 1
done

adb shell content insert \
  --uri "content://${package}/toggle_socket_server" \
  --bind enabled:b:true \
  --bind port:i:8080 |
  tee "${artifacts}/enable-http.txt"
adb shell content insert \
  --uri "content://${package}/toggle_websocket_server" \
  --bind enabled:b:true \
  --bind port:i:8081 |
  tee "${artifacts}/enable-websocket.txt"

token="$(
  adb shell content query --uri "content://${package}/auth_token" |
    tr -d '\\' |
    sed -n 's/.*"result":"\([^"]*\)".*/\1/p' |
    tr -d '\r'
)"
test -n "${token}"

adb forward tcp:18080 tcp:8080
adb forward tcp:18081 tcp:8081

deadline=$((SECONDS + 30))
until curl -fsS -H "Authorization: Bearer ${token}" http://127.0.0.1:18080/ping >"${artifacts}/ping.json"; do
  if (( SECONDS >= deadline )); then
    echo "HTTP server did not become ready" >&2
    exit 1
  fi
  sleep 1
done

unauthorized="$(
  curl -sS -o "${artifacts}/unauthorized.json" -w '%{http_code}' \
    http://127.0.0.1:18080/ping
)"
[[ "${unauthorized}" == "401" ]]
curl -fsS -H "Authorization: Bearer ${token}" \
  http://127.0.0.1:18080/state >"${artifacts}/state.json"
grep -q '"status":"success"' "${artifacts}/state.json"
curl -fsS -H "Authorization: Bearer ${token}" \
  http://127.0.0.1:18080/screenshot >"${artifacts}/screenshot.json"
python3 - "${artifacts}/screenshot.json" "${artifacts}/screenshot.png" <<'PY'
import base64
import json
import pathlib
import sys

response = json.loads(pathlib.Path(sys.argv[1]).read_text())
if response.get("status") != "success":
    raise SystemExit(f"screenshot failed: {response}")
pathlib.Path(sys.argv[2]).write_bytes(base64.b64decode(response["result"]))
PY
[[ "$(od -An -t x1 -N 8 "${artifacts}/screenshot.png" | tr -d ' \n')" == "89504e470d0a1a0a" ]]
curl -fsS \
  -H "Authorization: Bearer ${token}" \
  -H 'Content-Type: application/json' \
  --data '{"action":2}' \
  http://127.0.0.1:18080/global >"${artifacts}/semantic-action.json"
grep -q '"status":"success"' "${artifacts}/semantic-action.json"
python3 scripts/websocket_handshake_check.py --port 18081 --token "${token}" \
  | tee "${artifacts}/websocket-auth.txt"

adb shell 'cat /proc/net/tcp /proc/net/tcp6' >"${artifacts}/tcp-before-restart.txt"
python3 - "${artifacts}/tcp-before-restart.txt" <<'PY'
import pathlib
import sys

rows = pathlib.Path(sys.argv[1]).read_text().splitlines()
for port in ("1F90", "1F91"):
    matches = [row.split()[1] for row in rows if row.split()[1].endswith(":" + port)]
    if not matches:
        raise SystemExit(f"port {port} is not listening")
    if any(
        not value.startswith("0100007F:")
        and not value.startswith("00000000000000000000000001000000:")
        and not value.startswith("0000000000000000FFFF00000100007F:")
        for value in matches
    ):
        raise SystemExit(f"port {port} is listening on a non-loopback address: {matches}")
print("HTTP and WebSocket listeners are loopback-only")
PY

adb shell settings delete secure enabled_accessibility_services || true
adb shell settings put secure accessibility_enabled 0 || true
adb shell content insert \
  --uri "content://${package}/set_no_a11y_mode" \
  --bind enabled:b:true

token_before_upgrade="${token}"
adb install -r -t "${apk}"
sleep 5
token_after_upgrade="$(
  adb shell content query --uri "content://${package}/auth_token" |
    tr -d '\\' |
    sed -n 's/.*"result":"\([^"]*\)".*/\1/p' |
    tr -d '\r'
)"
[[ "${token_after_upgrade}" == "${token_before_upgrade}" ]]
curl -fsS -H "Authorization: Bearer ${token_after_upgrade}" \
  http://127.0.0.1:18080/ping >"${artifacts}/ping-after-upgrade.json"

product_name="$(adb shell getprop ro.product.name | tr -d '\r')"
if [[ "${product_name}" == redroid* ]]; then
  adb shell am force-stop "${package}"
  adb root
  adb wait-for-device
  adb shell am broadcast \
    -a android.intent.action.BOOT_COMPLETED \
    -f 0x20 \
    -n "${package}/.service.LocalOnlyRestartReceiver" \
    >"${artifacts}/boot-receiver-broadcast.txt" 2>&1 || true
  # A shell-injected protected broadcast does not receive Android's real boot
  # temporary allow-list. Start the persisted no-a11y host explicitly after
  # proving receiver delivery; CI performs the actual reboot lifecycle.
  adb shell am start-foreground-service \
    -n "${package}/.service.PortalService" \
    >"${artifacts}/boot-simulated-service-start.txt"
else
  adb reboot
  adb wait-for-device
  deadline=$((SECONDS + 180))
  while [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]]; do
    if (( SECONDS >= deadline )); then
      echo "Emulator did not reboot within 180 seconds" >&2
      exit 1
    fi
    sleep 2
  done
fi
adb forward tcp:18080 tcp:8080
deadline=$((SECONDS + 30))
until curl -fsS -H "Authorization: Bearer ${token_after_upgrade}" \
  http://127.0.0.1:18080/ping >"${artifacts}/ping-after-boot.json"; do
  if (( SECONDS >= deadline )); then
    echo "Local server did not restore after boot" >&2
    exit 1
  fi
  sleep 1
done

uid="$(
  adb shell dumpsys package "${package}" |
    sed -n \
      -e 's/^[[:space:]]*userId=\([0-9][0-9]*\).*/\1/p' \
      -e 's/^[[:space:]]*appId=\([0-9][0-9]*\).*/\1/p' |
    head -n1 |
    tr -d '\r'
)"
test -n "${uid}"
adb shell 'cat /proc/net/tcp /proc/net/tcp6 /proc/net/udp /proc/net/udp6' \
  >"${artifacts}/network-sockets.txt"
python3 - "${artifacts}/network-sockets.txt" "${uid}" <<'PY'
import ipaddress
import pathlib
import sys

rows = pathlib.Path(sys.argv[1]).read_text().splitlines()
uid = sys.argv[2]
external = []
for row in rows:
    fields = row.split()
    if len(fields) < 8 or fields[7] != uid:
        continue
    remote_hex, remote_port = fields[2].split(":")
    if int(remote_port, 16) == 0:
        continue
    if len(remote_hex) == 8:
        address = ipaddress.IPv4Address(bytes.fromhex(remote_hex)[::-1])
    else:
        raw = bytes.fromhex(remote_hex)
        address = ipaddress.IPv6Address(b"".join(raw[index:index + 4][::-1] for index in range(0, 16, 4)))
    if not address.is_loopback and not address.is_unspecified:
        external.append(f"{address}:{int(remote_port, 16)}")
if external:
    raise SystemExit("Portal owns non-loopback sockets: " + ", ".join(external))
print("Portal owns no non-loopback network sockets at rest")
PY

./scripts/verify_local_usb.sh | tee "${artifacts}/static-verification.txt"
source_revision="${GITHUB_SHA:-${PORTAL_SOURCE_REVISION:-}}"
if [[ -z "${source_revision}" ]]; then
  source_revision="$(git rev-parse HEAD 2>/dev/null || printf 'unavailable-local-worktree')"
fi
printf '%s\n' "${source_revision}" >"${artifacts}/source-revision.txt"
cp \
  app/build/intermediates/merged_manifest/localUsbDebug/processLocalUsbDebugMainManifest/AndroidManifest.xml \
  "${artifacts}/merged-manifest.xml"
echo "Headless Android conformance passed"
