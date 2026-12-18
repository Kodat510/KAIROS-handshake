#!/usr/bin/env bash
# Offline proof: fail if the built APK requests android.permission.INTERNET.
# Reads the permissions from the APK itself (aapt2), so library manifests are included.
# Usage: scripts/check_no_internet.sh [path/to/app.apk]
set -euo pipefail
APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
AAPT2="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)aapt2"
[[ -f "$APK" ]] || { echo "APK not found: $APK" >&2; exit 2; }
[[ -x "$AAPT2" ]] || { echo "aapt2 not found under $SDK/build-tools" >&2; exit 2; }
PERMS="$("$AAPT2" dump permissions "$APK")"
echo "$PERMS"
if grep -q "android.permission.INTERNET" <<<"$PERMS"; then
  echo "FAIL: APK requests android.permission.INTERNET" >&2
  exit 1
fi
echo "OK: no INTERNET permission in $APK"
