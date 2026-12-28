# Local USB Security Audit

This document is the removal and hardening ledger for the `localUsb` build. The rule is to disable only external execution paths while preserving the local device-control contract. Each row records why a capability remains or is excluded and what proves the boundary.

## Security contract

- HTTP and WebSocket listen only on `127.0.0.1` and require the generated local bearer token for every request or handshake, including health checks.
- Host access is through `adb forward`; the APK does not expose a Wi-Fi listener.
- The exported ContentProvider accepts only the app UID, Android shell UID, or root UID.
- Android's ADB authorization and physical USB possession are the host trust boundary.
- Android device/app accounts are unaffected; the removed identity surface is limited to Mobilerun Cloud and other external provider/remote-service credentials.
- Model-provider credentials live only in the host-side operator/model runtime and never in this APK.
- Cloud authentication, cloud tasks, reverse WebSocket, ChatGPT/Skydive network signaling, self-update, and model/APK downloads are unavailable in `localUsb`.
- Explicitly enabled local services, local configuration, local token, keyboard, triggers, and keep-awake state survive reboot or package replacement. Boot never starts a cloud connection or arbitrary task.
- AccessibilityService screenshots, SMS, contacts, phone, location, storage, APK installation, accessibility, keyboard, overlay, notifications, and local triggers remain available. Android runtime permissions remain user-controlled.

## Capability inventory

| Capability / data flow | Classification | `localUsb` decision | Evidence / residual risk |
|---|---|---|---|
| Accessibility tree, screenshots, gestures, text and overlay | local-required | Preserve | Core operator contract; no external endpoint required. |
| HTTP server (`SocketServer`) | local-required | Preserve and bind to loopback | Auth must cover `/ping` as well as control endpoints. |
| WebSocket RPC/events (`PortalWebSocketServer`) | local-required | Preserve and bind to loopback | Handshake bearer/query token remains required. |
| ContentProvider | local-required | Preserve exported provider | Runtime caller policy permits app, shell and root only; manifest export alone is not the authorization boundary. |
| Unicode IME, package/activity/device state | local-required | Preserve | Local APIs and Android services only. |
| Local triggers, alarm/SMS receivers and task history | local-optional | Preserve | Trigger actions must not launch cloud tasks in the hardened build. |
| Accessibility screenshot | local-required | Preserve | Uses `AccessibilityService.takeScreenshot()` on the API 30+ product floor. |
| SMS, contacts, phone, location and storage | local-optional | Preserve | Dangerous permissions remain ungranted until Android/user approval. SMS cloud relay is disabled separately. |
| APK installation | local-optional | Preserve | Local operator capability. Portal self-update/download is a distinct external path and is disabled. |
| Keep-awake and boot/package-replacement restoration | local-required | Preserve | Restoration is limited to previously enabled local services and local scheduling. |
| Mobilerun Cloud device-code sign-in, provider OAuth and cloud API keys | external/cloud | Disable | No external provider OAuth, cloud API-key configuration, saved remote-service credentials, arbitrary remote-host credential UI, or external account/balance client belongs in the APK. |
| Reverse WebSocket and SMS cloud relay | external/cloud | Disable | `ReverseConnectionService`, restart receiver and reporter connect or publish externally. |
| Cloud task launch, model list, polling and cancellation | external/cloud | Disable | `PortalCloudClient` and task-prompt UI target `cloud.mobilerun.ai`. Local history storage may remain. |
| WebRTC, stream sessions, device audio and Skydive/ChatGPT | external/media | Remove | Dependency, signaling/RPC, managers, UI, permissions and tests are removed entirely. |
| Portal self-update and release feed | update/download | Disable | Update receivers, feed URL, APK download/install flow and relaunch path are excluded. Local operator-driven APK install remains. |
| Phonon model download | update/download | Disable | Download is reachable from Skydive voice initialization; Skydive entry components are excluded. Bundled/local media primitives remain. |
| QR code library (`zxing`) | external-supporting | Retain initially | Used by cloud sign-in UI. It is inert once sign-in is unavailable; removing shared-source compile dependencies requires a larger source-set split and is not treated as proof of runtime isolation. |
| OkHttp | mixed | Retain initially | Shared by external clients and potentially reusable local functionality. Runtime entry points and manifest components are the enforced boundary. |

## Manifest inventory

### Preserve

- `MobilerunAccessibilityService`, `MobilerunNotificationListener`, `PortalService`, `LocalServerForegroundService`, `KeepAliveService`, `MobilerunKeyboardIME`.
- Local UI, screen-capture and permission activities.
- `MobilerunContentProvider` with runtime UID enforcement.
- Local server notification action receiver, trigger alarm/boot/SMS receivers and SMS send-result receiver.
- Permissions supporting the preserved local capabilities, including `INTERNET` for loopback sockets.

### Exclude from `localUsb`

- `ReverseConnectionService` and `ReverseConnectionRestartReceiver`.
- `SkydiveService`, `SkydiveTile`, `SkydiveStartActivity`, `SkydiveAssist`, `SkydiveSayActivity`, and `SkydiveReturnActivity`.
- `UpdateInstallReceiver` and `UpdateRelaunchReceiver`.
- Cloud task notification actions and cloud-only task UI entry points where they would initiate network work.

## External endpoint inventory

Runtime endpoints found before hardening:

- `wss://api.mobilerun.ai/v1/providers/personal/join` (reverse connection default).
- `https://cloud.mobilerun.ai` (task and account APIs).
- `https://api.openai.com/auth`, `https://auth.openai.com`, `https://chatgpt.com/realtime/sd` (Skydive/ChatGPT).
- GitHub release `latest.json` (self-update).
- Hugging Face Phonon model artifact (on-demand model download).

Loopback callback/example URLs are local and remain allowed. Documentation, schema, font-license and source-attribution URLs are not runtime network flows.

## Dependency and test policy

A dependency is not deleted merely because one caller is excluded. Shared-source dependencies are retained unless the local build can compile and exercise the preserved feature set without them. The security checks instead verify the merged manifest, runtime build flags, loopback bind addresses, mandatory authentication, disabled external entry points, and absence of forbidden endpoint strings from the packaged hardened APK where practical.

Every coherent hardening commit must pass its focused JVM tests. The final static gate builds and lints `localUsb`, inspects the merged manifest/APK, records the APK SHA-256 and signing certificate, and runs an endpoint/component audit.

## Headless Android conformance

`scripts/run_headless_conformance.sh` runs the same deterministic contract against:

- The optional local `.devcontainer/emulator/devcontainer.json` Compose environment. On this ARM64 host it uses an ARM64 Redroid Android 14 runtime; package replacement is real, while boot delivery is simulated and the persisted service host is started explicitly because a shell-injected protected broadcast does not receive Android's boot foreground-service allow-list.
- The `Headless Emulator Conformance` GitHub Actions job. It uses an API 34 AOSP ATD x86_64 Android Emulator with KVM and performs a real reboot.

The suite covers install, instrumentation accessibility behavior, shell ContentProvider access, mandatory HTTP/WebSocket auth, `adb forward`, state, screenshot and semantic action calls, loopback-only listeners, package-replacement restoration, boot restoration, absence of non-loopback Portal sockets at rest, manifest policy, APK hash, signature, and source revision. Evidence and logs are retained under `build/headless-emulator` and uploaded by Actions.

ContentProvider rejection is verified by `provider-probe`, a separately signed APK with a distinct application UID. Its instrumentation test must receive `SecurityException` from query, insert, bulk insert, update, delete, call, and file-open entry points; the same run separately proves ADB shell access still succeeds. A physical-device result produced only with `adb shell content` is not a foreign-UID test.

Real hardware remains required for USB authorization behavior, OEM background/battery policies, physical Wi-Fi interface reachability, telephony/SMS, real microphone/playback capture, Accessibility screenshot behavior, and Pixel reboot/upgrade conformance. The headless suite does not claim those checks.

The product minimum is Android 11 / API 30. No MediaProjection classes, services, permissions, cached grants, virtual displays, ImageReaders, WebRTC, audio capture, or continuous media transport remain in the APK.

The static gate runs `scripts/audit_api30_floor.py`, and GitHub Actions runs headless conformance on both API 30 and API 34.

## CI trust boundary

Untrusted pull requests never execute automatically. Maintainers manually dispatch PR validation only after review; the workflow checks the actor's write-level permission, resolves the PR through GitHub metadata, and checks out the exact immutable head SHA with credentials disabled. PR and emulator validation receive no secrets.

Release is manual and requires an existing tag plus its exact commit SHA. Signing and deployment secrets are scoped only to the `release` job, which uses the protected `release` environment. Workflows cannot approve pull requests, actions are commit-pinned, and CODEOWNERS covers workflows plus signing/release configuration. `scripts/audit_actions_policy.py` enforces these invariants.

GitHub administrators must separately protect `main`, require CODEOWNER review, restrict tag creation, configure required reviewers and protected tags on the `release` environment, keep the default workflow token read-only, disable Actions PR approval, and restrict allowed actions. These server-side controls cannot be created by repository files alone.
