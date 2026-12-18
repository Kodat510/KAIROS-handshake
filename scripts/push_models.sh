#!/usr/bin/env bash
# Push models/ into the debug app's private files dir: filesDir/models/.
# Works only for debug (debuggable) builds, because it uses `run-as`.
# Install the debug APK first, then run this once per phone.
#
# Usage: scripts/push_models.sh [-s SERIAL]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PKG=com.kairos.handshake
STAGE=/data/local/tmp/handshake-models
ADB=(adb)
if [[ "${1:-}" == "-s" && -n "${2:-}" ]]; then ADB=(adb -s "$2"); fi

[[ -d "$ROOT/models" ]] || { echo "No models/ folder. Run scripts/fetch_models.sh first." >&2; exit 1; }
"${ADB[@]}" shell pm path "$PKG" >/dev/null || { echo "$PKG is not installed on the device." >&2; exit 1; }

echo "Staging to $STAGE ..."
"${ADB[@]}" shell rm -rf "$STAGE"
"${ADB[@]}" shell mkdir -p "$STAGE"
"${ADB[@]}" push "$ROOT/models/." "$STAGE/"
"${ADB[@]}" shell chmod -R a+rX "$STAGE"

echo "Copying into app files dir ..."
"${ADB[@]}" shell run-as "$PKG" rm -rf files/models
"${ADB[@]}" shell run-as "$PKG" mkdir -p files
"${ADB[@]}" shell run-as "$PKG" cp -R "$STAGE" files/models
"${ADB[@]}" shell rm -rf "$STAGE"

echo "On device:"
"${ADB[@]}" shell run-as "$PKG" ls -lR files/models
