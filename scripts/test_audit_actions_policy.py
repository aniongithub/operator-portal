#!/usr/bin/env python3
import pathlib
import subprocess
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).with_name("audit_actions_policy.py")
CHECKOUT_PIN = "11d5960a326750d5838078e36cf38b85af677262"


class ActionsPolicyAuditTest(unittest.TestCase):
    def run_audit(self, workflow: str, *, expect_success: bool) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            workflows = root / ".github/workflows"
            workflows.mkdir(parents=True)
            (workflows / "test.yml").write_text(workflow)
            (root / ".github/CODEOWNERS").write_text(
                "\n".join(
                    (
                        "/.github/workflows/ @aniongithub",
                        "/app/build.gradle.kts @aniongithub",
                        "/scripts/audit_actions_policy.py @aniongithub",
                        "/scripts/test_audit_actions_policy.py @aniongithub",
                        "/scripts/verify_local_usb.sh @aniongithub",
                        "/provider-probe/ @aniongithub",
                        "/scripts/run_provider_security_probe.sh @aniongithub",
                        "/.gitignore @aniongithub",
                    )
                )
            )
            result = subprocess.run(
                ["python3", str(SCRIPT), str(root)],
                capture_output=True,
                text=True,
                check=False,
            )
            self.assertEqual(expect_success, result.returncode == 0, result.stderr)

    def test_accepts_manual_pinned_immutable_checkout(self) -> None:
        self.run_audit(
            f"""
name: Test
on:
  workflow_dispatch:
permissions:
  contents: read
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@{CHECKOUT_PIN}
        with:
          ref: ${{{{ github.sha }}}}
          persist-credentials: false
""",
            expect_success=True,
        )

    def test_rejects_automatic_pull_request_and_mutable_action(self) -> None:
        self.run_audit(
            """
name: Unsafe
on:
  pull_request:
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
""",
            expect_success=False,
        )

    def test_rejects_pull_request_target(self) -> None:
        self.run_audit(
            """
name: Unsafe target
on:
  pull_request_target:
permissions:
  contents: read
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - run: echo forbidden
""",
            expect_success=False,
        )

    def test_rejects_automatic_pr_without_owner_gate(self) -> None:
        self.run_audit(
            f"""
name: Unsafe owner PR
on:
  pull_request:
permissions:
  contents: read
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@{CHECKOUT_PIN}
        with:
          ref: ${{{{ github.sha }}}}
          persist-credentials: false
""",
            expect_success=False,
        )

    def test_rejects_well_formed_but_unverified_action_pin(self) -> None:
        self.run_audit(
            """
name: Typo pin
on:
  workflow_dispatch:
permissions:
  contents: read
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/cache@0057852bfaa89a56745bca8c7296529d2fc39830
""",
            expect_success=False,
        )

    def test_rejects_secret_outside_protected_release(self) -> None:
        self.run_audit(
            """
name: Unsafe secret
on:
  workflow_dispatch:
permissions:
  contents: read
jobs:
  test:
    runs-on: ubuntu-latest
    env:
      TOKEN: ${{ secrets.TOKEN }}
    steps:
      - run: echo forbidden
""",
            expect_success=False,
        )


if __name__ == "__main__":
    unittest.main()
