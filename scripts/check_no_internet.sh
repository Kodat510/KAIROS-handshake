#!/usr/bin/env bash
# Offline proof: fail if a built APK requests android.permission.INTERNET.
# Reads the permissions from each APK itself (aapt2), so library manifests are included.
# Usage: scripts/check_no_internet.sh [path/to/app.apk ...]   (default: every APK under app/build/outputs/apk)
set -euo pipefail
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
AAPT2="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)aapt2"
[[ -x "$AAPT2" ]] || { echo "aapt2 not found under $SDK/build-tools" >&2; exit 2; }
if [[ $# -gt 0 ]]; then APKS=("$@"); else mapfile -t APKS < <(find app/build/outputs/apk -name '*.apk' | sort); fi
[[ ${#APKS[@]} -gt 0 ]] || { echo "No APK found. Build first." >&2; exit 2; }
status=0
for APK in "${APKS[@]}"; do
  [[ -f "$APK" ]] || { echo "APK not found: $APK" >&2; exit 2; }
  if "$AAPT2" dump permissions "$APK" | grep -q "android.permission.INTERNET"; then
    echo "FAIL: $APK requests android.permission.INTERNET" >&2
    status=1
  else
    echo "OK: no INTERNET permission in $APK"
  fi
done
exit $status
