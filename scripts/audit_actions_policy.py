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
automatic_pr_workflows = {
    "headless-emulator.yml",
    "pr-test-build.yml",
}
APPROVED_ACTION_PINS = {
    "actions/cache": {
        "0057852bfaa89a56745cba8c7296529d2fc39830",
    },
    "actions/checkout": {
        "11d5960a326750d5838078e36cf38b85af677262",
    },
    "actions/setup-java": {
        "cf277c60eb25467037889841efdb72551f06f6c3",
    },
    "actions/upload-artifact": {
        "ea165f8d65b6e75b540449e92b4886f43607fa02",
    },
    "reactivecircus/android-emulator-runner": {
        "4c44018e59b437e86cdfc41da381398f93ed8808",
    },
}

for path in sorted(WORKFLOWS.glob("*.y*ml")):
    text = path.read_text()
    relative = path.relative_to(ROOT)

    has_pull_request = bool(re.search(r"(?m)^\s{2}pull_request:\s*$", text))
    if re.search(r"(?m)^\s*pull_request_target:\s*$", text):
        errors.append(f"{relative}: pull_request_target is forbidden")
    if has_pull_request:
        if path.name not in automatic_pr_workflows:
            errors.append(f"{relative}: automatic pull_request is not approved for this workflow")
        required_owner_gate = (
            "github.event.pull_request.user.login",
            "github.event.pull_request.head.repo.full_name",
            "github.event.pull_request.head.sha",
            "github.repository_owner",
            'echo "trusted=false" >> "${GITHUB_OUTPUT}"',
            "needs.resolve.outputs.trusted == 'true'",
        )
        for required in required_owner_gate:
            if required not in text:
                errors.append(f"{relative}: owner PR gate is missing {required}")
        if "github.event.pull_request.head.ref" in text:
            errors.append(f"{relative}: PR checkout must use the immutable head SHA, not head.ref")

    if "permissions: write-all" in text:
        errors.append(f"{relative}: write-all permissions are forbidden")
    for permission in ("pull-requests", "issues", "actions", "checks", "id-token"):
        if re.search(rf"(?m)^\s*{permission}:\s*write\s*$", text):
            errors.append(f"{relative}: {permission}: write is forbidden")

    if "persist-credentials: true" in text:
        errors.append(f"{relative}: checkout credentials must not persist")
    for mutable in (
        "github.head_ref",
        "github.event.pull_request.head.ref",
        "github.ref_name",
    ):
        if mutable in text:
            errors.append(f"{relative}: mutable or event-controlled checkout ref {mutable}")

    for line_number, line in enumerate(text.splitlines(), 1):
        match = re.search(r"\buses:\s*([^\s#]+)", line)
        if not match:
            continue
        action = match.group(1)
        if action.startswith("./"):
            continue
        pinned = re.fullmatch(r"([^@]+)@([0-9a-f]{40})", action)
        if not pinned:
            errors.append(f"{relative}:{line_number}: action is not pinned to a commit: {action}")
            continue
        repository, sha = pinned.groups()
        if sha not in APPROVED_ACTION_PINS.get(repository, set()):
            errors.append(
                f"{relative}:{line_number}: action pin is not in the verified allowlist: {action}"
            )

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

for workflow_name, contexts in {
    "pr-test-build.yml": ("portal/build",),
    "headless-emulator.yml": (
        "portal/conformance-api30",
        "portal/conformance-api34",
    ),
}.items():
    workflow_path = WORKFLOWS / workflow_name
    if not workflow_path.exists():
        continue
    text = workflow_path.read_text()
    for context in contexts:
        if text.count(context) < 2:
            errors.append(
                f".github/workflows/{workflow_name}: status context {context} "
                "must be published for pending and final results"
            )
    if text.count("statuses: write") != 2:
        errors.append(
            f".github/workflows/{workflow_name}: status writes must be isolated "
            "to pending and final metadata jobs"
        )
    if text.count("if: needs.resolve.outputs.trusted == 'true'") < 2:
        errors.append(
            f".github/workflows/{workflow_name}: external PRs are not excluded "
            "from all execution and pending-status jobs"
        )
    if "if: always() && needs.resolve.outputs.trusted == 'true'" not in text:
        errors.append(
            f".github/workflows/{workflow_name}: final status reporting is not "
            "gated on the trusted source decision"
        )

codeowners = (ROOT / ".github/CODEOWNERS").read_text()
for protected in (
    "/.github/workflows/",
    "/app/build.gradle.kts",
    "/scripts/audit_actions_policy.py",
    "/scripts/test_audit_actions_policy.py",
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
