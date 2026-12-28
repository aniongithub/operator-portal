#!/usr/bin/env bash
set -euo pipefail

source "$(dirname "${BASH_SOURCE[0]}")/lib/package_uid.sh"

api30_fixture=$'Packages:\n  Package [com.example.portal]:\n    userId=10123\n    appId=99999'
newer_fixture=$'Packages:\n  Package [com.example.portal]:\n    appId=10456'

test "$(package_uid_from_dumpsys com.example.portal "${api30_fixture}")" = 10123
test "$(package_uid_from_dumpsys com.example.portal "${newer_fixture}")" = 10456

error_file="$(mktemp)"
trap 'rm -f "${error_file}"' EXIT
if package_uid_from_dumpsys com.example.missing 'Package has no numeric identifier' \
  2>"${error_file}"; then
  echo "Missing UID fixture unexpectedly succeeded" >&2
  exit 1
fi
grep -q 'Unable to find a numeric userId or appId for package com.example.missing' \
  "${error_file}"

echo "Package UID parser tests passed"
