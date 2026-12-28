#!/usr/bin/env python3
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]

forbidden = re.compile(
    r"MediaProjection|ScreenCaptureService|ScreenCaptureActivity|"
    r"MediaProjectionScreenshotter|MediaProjectionAutoAccept|CaptureSizing|"
    r"VERSION_CODES\.(?:O|O_MR1|P|Q)|"
    r"SDK_INT\s*[<>]=?\s*(?:26|27|28|29)"
)

paths = [
    ROOT / "app/src/main/java",
    ROOT / "app/src/main/AndroidManifest.xml",
]
violations: list[str] = []
for path in paths:
    files = path.rglob("*") if path.is_dir() else [path]
    for file in files:
        if not file.is_file() or file.suffix not in {".kt", ".xml"}:
            continue
        for line_number, line in enumerate(file.read_text().splitlines(), 1):
            if forbidden.search(line):
                violations.append(f"{file.relative_to(ROOT)}:{line_number}: {line.strip()}")

legacy_resource_dirs = sorted(
    path.relative_to(ROOT)
    for path in (ROOT / "app/src").glob("*/res/*-v2[6-9]")
    if path.is_dir()
)
if legacy_resource_dirs:
    violations.extend(f"legacy resource directory: {path}" for path in legacy_resource_dirs)

gradle = (ROOT / "app/build.gradle.kts").read_text()
if not re.search(r"\bminSdk\s*=\s*30\b", gradle):
    violations.append("app/build.gradle.kts does not set minSdk = 30")

if violations:
    print("\n".join(violations), file=sys.stderr)
    raise SystemExit(1)

print("API 30 floor audit passed: no pre-R compatibility branches or MediaProjection path")
