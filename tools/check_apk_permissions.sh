#!/usr/bin/env bash
set -euo pipefail
aapt2=$1
shift
for apk in "$@"; do
    permissions=$("$aapt2" dump permissions "$apk")
    printf '%s\n' "$apk" "$permissions"
    grep -qx 'package: org.erthi.quran' <<< "$permissions"
    unknown=$(grep -E '^uses-permission[^:]*:' <<< "$permissions" |
        grep -vx "uses-permission: name='org.erthi.quran.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'" || true)
    if [[ -n "$unknown" ]]; then
        printf 'Unexpected permissions in %s\n%s\n' "$apk" "$unknown" >&2
        exit 1
    fi
done
