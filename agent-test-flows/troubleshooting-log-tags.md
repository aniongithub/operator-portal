# Troubleshooting Log Tags

Use focused logcat filters when a row fails.

## Useful Tags

| Area | Tags |
| --- | --- |
| Core state | `ApiHandler`, `MobilerunAccessibility`, `MobilerunContentProvider`, `PortalService` |
| Local and reverse transport | `SocketServer`, `PortalWSServer`, `ReverseConnService`, `LocalDeviceEventRelay`, `EventHub` |
| Accessibility screenshot | `AccessibilityScreenshotApi30`, `MobilerunAccessibilityService` |

| Triggers and notifications | `TriggerRuntime`, `TriggerApi`, `TriggerAlarmReceiver`, `TriggerSmsReceiver`, `MobilerunNotificationListener`, `EventHub` |
| Tasks and cloud | `TaskPrompt`, `PortalCloudClient`, `TaskPromptNotificationActionReceiver` |
| Files, input, updates | `GestureController`, `FileOperations`, `PackageInstallerAutoAccept`, `KeepAliveService`, `UpdateInstallReceiver` |

## Look For

- Request ID without a response.
- Stale `screen_bounds` after rotation.
- Accessibility screenshot failure or timeout.
- Accessibility screenshot completion or failure.
- Reverse disconnect during stream or task start.
- Missing notification access for notification trigger rows.
