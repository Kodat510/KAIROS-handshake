#!/usr/bin/env bash
# Push model packs into the debug app's private files dir (filesDir/models/), for developers.
# Works only for debug (debuggable) builds, because it uses `run-as`. The app checks every file's
# SHA-256 on its next start and drops any that do not match.
# Install the debug APK first.
#
# Usage: scripts/push_models.sh [-s SERIAL] [--packs core,en,hi,ta,kn,llm]   (default: core,en,llm)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PKG=com.kairos.handshake
STAGE=/data/local/tmp/handshake-models
ADB=(adb)
PACKS="core,en,llm"
while [[ $# -gt 0 ]]; do
  case "$1" in
    -s) ADB=(adb -s "$2"); shift 2 ;;
    --packs) PACKS="$2"; shift 2 ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
done

dirs_for() {
  case "$1" in
    core) echo "vad speaker" ;;
    en) echo "asr-en" ;;
    hi|ta|kn) echo "asr-$1" ;;
    llm) echo "llm" ;;
    *) echo "Unknown pack: $1" >&2; exit 2 ;;
  esac
}

[[ -d "$ROOT/models" ]] || { echo "No models/ folder. Run scripts/fetch_models.sh first." >&2; exit 1; }
"${ADB[@]}" shell pm path "$PKG" >/dev/null || { echo "$PKG is not installed on the device." >&2; exit 1; }

"${ADB[@]}" shell rm -rf "$STAGE"
"${ADB[@]}" shell mkdir -p "$STAGE"
"${ADB[@]}" shell run-as "$PKG" mkdir -p files/models
for pack in ${PACKS//,/ }; do
  for d in $(dirs_for "$pack"); do
    [[ -d "$ROOT/models/$d" ]] || { echo "models/$d missing. Run scripts/fetch_models.sh." >&2; exit 1; }
    echo "Pushing $d ($pack pack)"
    "${ADB[@]}" push "$ROOT/models/$d" "$STAGE/"
    "${ADB[@]}" shell chmod -R a+rX "$STAGE/$d"
    "${ADB[@]}" shell run-as "$PKG" rm -rf "files/models/$d"
    "${ADB[@]}" shell run-as "$PKG" cp -R "$STAGE/$d" "files/models/$d"
  done
done
"${ADB[@]}" shell rm -rf "$STAGE"

echo "On device:"
"${ADB[@]}" shell run-as "$PKG" ls -lR files/models
