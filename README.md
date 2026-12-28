# Operator Portal

Operator Portal is a hardened Android control portal for dedicated, locally operated devices. The production artifact is the `localUsb` build flavor: it removes Mobilerun Cloud identity, remote-service credentials, cloud execution, assistant, update, and external download behavior while preserving the Android capabilities needed by a host-side operator.

The device exposes control only on loopback. A trusted host reaches it over physical USB with `adb forward`; Portal does not listen on the phone's Wi-Fi interfaces.

## Security contract

The `localUsb` flavor enforces these boundaries:

- HTTP and WebSocket bind to device `127.0.0.1` only.
- Every HTTP request, including `/ping`, and every WebSocket handshake requires the generated local bearer token.
- Host access uses `adb forward`; no wireless-debugging or direct-LAN listener is required.
- The exported ContentProvider accepts only Portal's app UID, Android shell, or root.
- Mobilerun Cloud authentication, external provider OAuth, cloud tasks, reverse WebSocket, remote account/balance clients, self-update, release-feed checks, and non-loopback downloads are disabled.
- Previously enabled local services may restore after package replacement and boot. Restoration does not contact external services or launch tasks.
- Optional Android permissions remain controlled by Android and the device owner; Portal does not grant itself permissions.

See [the local USB security audit](docs/local-usb-security-audit.md) for the capability ledger, component and endpoint inventory, test evidence, and residual risks.

## Platform requirement

Operator Portal requires **Android 11 / API 30 or newer**. Screenshots use `AccessibilityService.takeScreenshot()` exclusively. The pre-API-30 MediaProjection compatibility path, permission prompt, foreground capture service, cached grant, virtual display, and ImageReader lifecycle have been removed.

## Preserved capabilities

The hardened build retains:

- Accessibility tree, state, events, semantic element actions, gestures, screenshots, and overlay.
- Unicode keyboard, clipboard, package/activity/device state, and deep-link inspection.
- Authenticated local HTTP, WebSocket JSON-RPC/events, and shell ContentProvider APIs.
- Local triggers, schedules, event history, keep-awake policy, and package-replacement/boot restoration.
- AccessibilityService screenshots on Android 11 / API 30 and newer.
- Local file operations and loopback-sourced APK installation.
- Optional SMS, contacts, phone, location, notification, storage, and install capabilities when the user grants their Android permissions.
- Explicit no-accessibility mode for local endpoints that do not require accessibility state.

Video and audio transport are intentionally outside this APK. A future host-side component may use scrcpy; this repository contains no scrcpy, WebRTC, or operator runtime semantics.

## Removed behavior

The hardened product does not expose:

- Mobilerun Cloud device sign-in or external provider OAuth.
- Cloud API-key configuration, saved remote-service credentials, arbitrary remote-host credential UI, or external account/balance clients.
- Cloud task execution.
- Reverse/cloud WebSocket connection or cloud SMS relay.
- Skydive/ChatGPT assistant entry points or external OpenAI signaling.
- Portal self-update, release-feed polling, or Portal-initiated external APK/model downloads.
- Cloud-only ContentProvider and JSON-RPC controls.
- Wi-Fi/LAN HTTP or WebSocket listeners.

The `upstream` flavor remains available for comparison and upstream integration work. It is not the hardened release artifact.

## Builder devcontainer

All build and verification tooling is declarative and containerized. The host needs only the repository checkout and a Docker/devcontainer runtime.

Open `.devcontainer/devcontainer.json`, then run:

```bash
./scripts/verify_local_usb.sh
```

This gate runs:

- The complete `localUsb` JVM test suite.
- Android lint against the reviewed baseline.
- Debug APK assembly.
- Merged-manifest component and permission policy audit.
- APK SHA-256 generation.
- APK signature and certificate inspection.

Build tasks can also be run directly inside the builder:

```bash
./gradlew testLocalUsbDebugUnitTest lintLocalUsbDebug assembleLocalUsbDebug --no-daemon
./gradlew testUpstreamDebugUnitTest assembleUpstreamDebug --no-daemon
```

## Headless Android conformance

Open the optional `.devcontainer/emulator/devcontainer.json` environment, then run:

```bash
./scripts/run_headless_conformance.sh
```

On ARM64 Linux, the local Compose environment uses a privileged ARM64 Redroid Android 14 runtime. GitHub Actions runs the same conformance script on API 30 and API 34 AOSP ATD x86_64 emulators with KVM, covering both the minimum boundary and current target.

The suite verifies:

- APK and instrumentation APK installation.
- Accessibility service connection and real accessibility-tree behavior.
- Shell ContentProvider access and cloud-control rejection.
- HTTP and WebSocket access through `adb forward`.
- Missing-token rejection and valid-token acceptance.
- State retrieval, screenshot capture, and semantic/global action dispatch.
- Loopback-only HTTP/WebSocket listeners.
- Package upgrade and `MY_PACKAGE_REPLACED` restoration.
- Persisted local-service restoration; GitHub Actions performs an actual emulator reboot.
- Absence of Portal-owned non-loopback sockets at rest.
- Manifest, APK hash, signing certificate, and source-revision evidence.

Evidence is written to `build/headless-emulator` and uploaded by the **Headless Emulator Conformance** workflow.

## Device setup and local access

1. Install the `localUsb` APK.
2. Enable **Operator Portal** in Android Accessibility settings.
3. Grant only the optional Android permissions required by the intended tests.
4. Enable the HTTP and/or WebSocket local server in Portal settings.
5. Read the generated token through ADB:

```bash
adb shell content query --uri content://com.mobilerun.portal/auth_token
```

6. Forward the local ports from the host:

```bash
adb forward tcp:8080 tcp:8080
adb forward tcp:8081 tcp:8081
```

7. Authenticate every request:

```bash
curl -H "Authorization: Bearer $PORTAL_TOKEN" http://127.0.0.1:8080/ping
wscat -c "ws://127.0.0.1:8081/" -H "Authorization: Bearer $PORTAL_TOKEN"
```

The Android package and ContentProvider authority remain `com.mobilerun.portal` for upgrade compatibility with the inherited application.

Full protocol references:

- [Local HTTP, WebSocket, and ContentProvider API](docs/local-api.md)
- [WebSocket events](docs/websocket-events.md)
- [Triggers and event contracts](docs/triggers.md)
- [Deep-link inspection](docs/deep-links.md)

## Release signing

Tag releases build the signed `localUsbRelease` APK. Configure these GitHub Actions repository secrets:

- `OPERATOR_PORTAL_KEYSTORE_BASE64`
- `OPERATOR_PORTAL_KEYSTORE_PASSWORD`
- `OPERATOR_PORTAL_KEY_ALIAS`
- `OPERATOR_PORTAL_KEY_PASSWORD`

The alias is `operator-portal`. Never commit the keystore or secret values. The local signing directory is explicitly ignored by Git; back up the JKS and passwords securely and separately. Losing either makes future APK upgrades with the same application identity impossible.

Release evidence should retain:

- Source commit SHA.
- Dependency and toolchain versions.
- APK SHA-256.
- Signing certificate SHA-256 fingerprint.
- Merged manifest and permission/component audit.
- Headless conformance logs and screenshots.

## GitHub Actions trust policy

Pull requests authored by the repository owner from branches in this repository automatically run the hardened build and API 30/API 34 conformance workflows. The gate resolves and checks out the exact `pull_request.head.sha`, persists no credentials, and gives code-executing jobs read-only permissions and no secrets. Forks and PRs authored by anyone else leave all checkout, execution, and status jobs skipped.

GitHub evaluates a `pull_request` workflow from the PR merge commit rather than from the trusted base branch. Because `pull_request_target` is intentionally forbidden, repository administrators must set **Require approval for all outside collaborators** under Actions fork pull request settings. This prevents an external contributor from changing the workflow gate and obtaining automatic execution; maintainers should use the trusted manual dispatch after reviewing the immutable external PR SHA.

Both the automatic owner path and the trusted manual path publish `portal/build`, `portal/conformance-api30`, and `portal/conformance-api34` commit statuses against the exact tested PR SHA. Skipped external-PR metadata runs do not publish those statuses and therefore cannot satisfy branch protection. Trusted branch pushes also run ordinary build and emulator validation without secrets. To test an external pull request after reviewing it:

1. A maintainer with write, maintain, or admin permission opens **Actions**.
2. Run **Trusted PR Test Build** or **Headless Android Conformance** with the reviewed PR number.
3. The workflow verifies the triggering actor's repository permission using GitHub metadata only.
4. It resolves the pull request's exact 40-character head SHA and source repository, then checks out that immutable SHA with persisted credentials disabled.
5. Test jobs receive no repository or environment secrets. Evidence artifacts expire after 14 days.

Release signing is a separate manual **Trusted Build and Release** dispatch. The maintainer supplies an existing `v*` tag and its exact commit SHA. The workflow verifies that the tag resolves to that SHA before entering the protected `release` environment. Signing and R2 credentials are exposed only inside that environment-gated release job.

All external actions are pinned to immutable commit SHAs. `scripts/audit_actions_policy.py` permits automatic PR execution only in the two owner/same-repository gated validation workflows; it rejects `pull_request_target`, mutable action tags, broad write permissions, secrets outside protected release, unsafe checkout refs, status publication from skipped external PRs, and missing CODEOWNERS coverage.

Repository administrators must also configure GitHub settings that cannot be expressed in workflow YAML:

- Protect `main`; require pull requests, required reviews, and CODEOWNER review for security-sensitive paths.
- Restrict who can push to `main` and create release tags.
- Create the `release` environment, add required reviewers, prevent self-review, and restrict deployment to protected release tags.
- Keep the default `GITHUB_TOKEN` read-only and disallow Actions from creating or approving pull requests.
- Require approval for all outside collaborators before any fork pull request workflow can run.
- Allow only selected actions; the workflows in this repository reference commit-pinned actions.

## Security model and residual risks

Physical USB authorization, Android's package sandbox, the generated local token, and loopback-only sockets form the primary control boundary. The build minimizes Portal-owned outbound behavior, but Android and retained local capabilities remain powerful.

These removals do **not** alter Android's normal device accounts, app accounts, account manager, or credentials belonging to other installed apps. Portal's local HTTP and WebSocket servers use only a generated device-local bearer token. ContentProvider calls remain restricted to Portal's app UID, Android shell, and root. Android's ADB authorization prompt and physical USB possession are the host trust boundary.

Model-provider credentials belong only in the separate host-side operator/model runtime. They must never be configured, stored, displayed, or transmitted by this APK.

ContentProvider authorization is tested with a separately signed probe APK running under a distinct Android application UID. The probe must receive `SecurityException` for query, insert, bulk insert, update, delete, call, and file-open entry points, while `adb shell content ...` remains intentionally supported. Run the focused device check with:

```bash
./scripts/run_provider_security_probe.sh
```

Real hardware is still required to validate:

- USB authorization and host/device reconnect behavior.
- Pixel and OEM boot, package-upgrade, battery, freezer, and foreground-service policies.
- Reachability through physical Wi-Fi interfaces.
- Telephony, SMS, contacts, and real location providers.
- AccessibilityService screenshot behavior on physical Android 11+ devices.
- Permission revocation and dedicated-device policy behavior.

Do not treat emulator or Redroid results as proof of those hardware properties.

## Upstream synchronization

This repository is a security-focused fork. To sync upstream safely:

1. Fetch the upstream Portal changes into a dedicated branch.
2. Review new permissions, exported components, endpoints, dependencies, receivers/services, storage, and network flows against [the audit ledger](docs/local-usb-security-audit.md).
3. Merge or rebase the upstream changes without weakening the `localUsb` flavor boundary.
4. Run `./scripts/verify_local_usb.sh` and the full headless conformance suite.
5. Re-run physical-device acceptance before releasing.

Do not remove inherited code merely because it supports an excluded entry point: first trace shared dependencies and prove preserved local behavior remains intact.

## License and upstream attribution

Operator Portal is derived from the Mobilerun Portal project. Upstream attribution, inherited protocol documentation, and source history are retained; upstream branding and cloud behavior are not the product focus of this fork.

This repository's [LICENSE](LICENSE) is **GNU Affero General Public License v3 or later (AGPL-3.0-or-later)**. Distributing a modified APK requires providing the corresponding source and license notices under that license. Network interaction with a modified version may also trigger the AGPL source-offer obligations. Review the license itself for the authoritative terms.
