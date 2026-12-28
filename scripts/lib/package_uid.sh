#!/usr/bin/env bash

package_uid_from_dumpsys() {
  local package_name="${1:?package name is required}"
  local dumpsys_output="${2-}"
  local uid

  uid="$(
    printf '%s\n' "${dumpsys_output}" |
      sed -n \
        -e 's/^[[:space:]]*userId=\([0-9][0-9]*\).*/\1/p' \
        -e 's/^[[:space:]]*appId=\([0-9][0-9]*\).*/\1/p' |
      head -n1 |
      tr -d '\r'
  )"
  if [[ ! "${uid}" =~ ^[0-9]+$ ]]; then
    printf 'Unable to find a numeric userId or appId for package %s\n' "${package_name}" >&2
    return 1
  fi
  printf '%s\n' "${uid}"
}

package_uid() {
  local package_name="${1:?package name is required}"
  package_uid_from_dumpsys "${package_name}" "$(adb shell dumpsys package "${package_name}")"
}
