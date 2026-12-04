#!/usr/bin/env bash
set -euo pipefail
aapt2=$1
shift
for apk in "$@"; do
    permissions=$("$aapt2" dump permissions "$apk")
    printf '%s\n' "$apk" "$permissions"
    grep -qx 'package: org.erthi.quran' <<< "$permissions"
    grep -qx "uses-permission: name='android.permission.INTERNET'" <<< "$permissions"
    unknown=$(grep -E '^uses-permission[^:]*:' <<< "$permissions" |
        grep -Fvx -e "uses-permission: name='org.erthi.quran.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'" \
            -e "uses-permission: name='android.permission.ACCESS_NETWORK_STATE'" \
            -e "uses-permission: name='android.permission.RECEIVE_BOOT_COMPLETED'" \
            -e "uses-permission: name='android.permission.INTERNET'" || true)
    if [[ -n "$unknown" ]]; then
        printf 'Unexpected permissions in %s\n%s\n' "$apk" "$unknown" >&2
        exit 1
    fi
done
