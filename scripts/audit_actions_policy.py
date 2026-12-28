#!/usr/bin/env python3
import pathlib
import re
import sys

ROOT = (
    pathlib.Path(sys.argv[1]).resolve()
    if len(sys.argv) > 1
    else pathlib.Path(__file__).resolve().parents[1]
)
WORKFLOWS = ROOT / ".github/workflows"
errors: list[str] = []

for path in sorted(WORKFLOWS.glob("*.y*ml")):
    text = path.read_text()
    relative = path.relative_to(ROOT)

    for trigger in ("pull_request:", "pull_request_target:"):
        if re.search(rf"(?m)^\s*{re.escape(trigger)}\s*$", text):
            errors.append(f"{relative}: forbidden automatic trigger {trigger[:-1]}")

    if "permissions: write-all" in text:
        errors.append(f"{relative}: write-all permissions are forbidden")
    for permission in ("pull-requests", "issues", "actions", "checks", "id-token"):
        if re.search(rf"(?m)^\s*{permission}:\s*write\s*$", text):
            errors.append(f"{relative}: {permission}: write is forbidden")

    if "persist-credentials: true" in text:
        errors.append(f"{relative}: checkout credentials must not persist")
    for mutable in ("github.head_ref", "github.event.pull_request.head", "github.ref_name"):
        if mutable in text:
            errors.append(f"{relative}: mutable or event-controlled checkout ref {mutable}")

    for line_number, line in enumerate(text.splitlines(), 1):
        match = re.search(r"\buses:\s*([^\s#]+)", line)
        if not match:
            continue
        action = match.group(1)
        if action.startswith("./"):
            continue
        if not re.fullmatch(r"[^@]+@[0-9a-f]{40}", action):
            errors.append(f"{relative}:{line_number}: action is not pinned to a commit: {action}")

    if "actions/checkout@" in text:
        blocks = text.split("uses: actions/checkout@")[1:]
        for index, block in enumerate(blocks, 1):
            window = "\n".join(block.splitlines()[:10])
            if not re.search(r"(?m)^\s*ref:\s*\$\{\{\s*(?:needs\.[^}]+\.outputs\.sha|github\.sha)\s*\}\}\s*$", window):
                errors.append(f"{relative}: checkout #{index} lacks an approved immutable SHA ref")
            if not re.search(r"(?m)^\s*persist-credentials:\s*false\s*$", window):
                errors.append(f"{relative}: checkout #{index} must disable persisted credentials")

    if "secrets." in text:
        if path.name != "build-and-release.yml":
            errors.append(f"{relative}: secrets are allowed only in the protected release workflow")
        release_index = text.find("\n  release:")
        secrets_index = text.find("secrets.")
        if release_index < 0 or secrets_index < release_index:
            errors.append(f"{relative}: secrets must be scoped after the release job")
        release_section = text[release_index:] if release_index >= 0 else ""
        if not re.search(r"(?m)^\s{4}environment:\s*release\s*$", release_section):
            errors.append(f"{relative}: secret-bearing release job lacks the release environment")

    if re.search(r"(?m)^\s*contents:\s*write\s*$", text):
        if path.name != "build-and-release.yml" or "environment: release" not in text:
            errors.append(f"{relative}: contents: write is allowed only in protected release")

    if "gh pr review" in text or "submitPullRequestReview" in text:
        errors.append(f"{relative}: workflows must not approve pull requests")

codeowners = (ROOT / ".github/CODEOWNERS").read_text()
for protected in (
    "/.github/workflows/",
    "/app/build.gradle.kts",
    "/scripts/audit_actions_policy.py",
    "/scripts/verify_local_usb.sh",
    "/provider-probe/",
    "/scripts/run_provider_security_probe.sh",
    "/.gitignore",
):
    if protected not in codeowners:
        errors.append(f".github/CODEOWNERS: missing protection for {protected}")

if errors:
    print("\n".join(errors), file=sys.stderr)
    raise SystemExit(1)

print("GitHub Actions trust policy audit passed")
