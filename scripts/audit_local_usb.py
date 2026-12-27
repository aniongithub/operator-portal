#!/usr/bin/env python3
import argparse
import hashlib
import pathlib
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"

FORBIDDEN_COMPONENTS = {
    "com.mobilerun.portal.service.ReverseConnectionService",
    "com.mobilerun.portal.service.ReverseConnectionRestartReceiver",
    "com.mobilerun.portal.skydive.SkydiveService",
    "com.mobilerun.portal.skydive.SkydiveTile",
    "com.mobilerun.portal.skydive.SkydiveStartActivity",
    "com.mobilerun.portal.skydive.SkydiveAssist",
    "com.mobilerun.portal.skydive.SkydiveSayActivity",
    "com.mobilerun.portal.skydive.SkydiveReturnActivity",
    "com.mobilerun.portal.update.UpdateInstallReceiver",
    "com.mobilerun.portal.update.UpdateRelaunchReceiver",
    "com.mobilerun.portal.taskprompt.TaskPromptNotificationActionReceiver",
}

REQUIRED_COMPONENTS = {
    "com.mobilerun.portal.service.MobilerunAccessibilityService",
    "com.mobilerun.portal.service.LocalServerForegroundService",
    "com.mobilerun.portal.service.ScreenCaptureService",
    "com.mobilerun.portal.service.MobilerunContentProvider",
    "com.mobilerun.portal.service.LocalOnlyRestartReceiver",
    "com.mobilerun.portal.input.MobilerunKeyboardIME",
}

REQUIRED_PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.RECORD_AUDIO",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
    "android.permission.FOREGROUND_SERVICE_MICROPHONE",
}


def fail(message: str) -> None:
    print(f"ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def component_names(root: ET.Element) -> set[str]:
    application = root.find("application")
    if application is None:
        fail("merged manifest has no application")
    names = set()
    for tag in ("service", "receiver", "provider", "activity", "activity-alias"):
        for element in application.findall(tag):
            name = element.get(ANDROID + "name")
            if name:
                names.add(name)
    return names


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("manifest", type=pathlib.Path)
    parser.add_argument("--apk", type=pathlib.Path)
    args = parser.parse_args()

    root = ET.parse(args.manifest).getroot()
    components = component_names(root)
    forbidden = sorted(FORBIDDEN_COMPONENTS & components)
    missing = sorted(REQUIRED_COMPONENTS - components)
    permissions = {
        element.get(ANDROID + "name")
        for element in root.findall("uses-permission")
        if element.get(ANDROID + "name")
    }
    missing_permissions = sorted(REQUIRED_PERMISSIONS - permissions)

    if forbidden:
        fail("forbidden external components remain: " + ", ".join(forbidden))
    if missing:
        fail("required local components are missing: " + ", ".join(missing))
    if missing_permissions:
        fail("required local permissions are missing: " + ", ".join(missing_permissions))

    print(f"manifest: {args.manifest}")
    print(f"components: {len(components)} checked; external entry points absent")
    print("preserved: accessibility, loopback servers, ContentProvider, IME, WebRTC/media projection permissions")

    if args.apk:
        digest = hashlib.sha256(args.apk.read_bytes()).hexdigest()
        print(f"apk_sha256: {digest}  {args.apk}")


if __name__ == "__main__":
    main()
