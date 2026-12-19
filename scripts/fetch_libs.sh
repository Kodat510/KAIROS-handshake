#!/usr/bin/env bash
# Download native libraries that have no Maven artifact into app/libs/ (git-ignored), checksum verified.
# Needed before any Gradle build. Sources: docs/DEPENDENCIES.md.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SHERPA_VERSION=2.0.4
SHERPA_SHA256=1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc
DEST="$ROOT/app/libs/sherpa-onnx-$SHERPA_VERSION.aar"

mkdir -p "$ROOT/app/libs"
if [[ -f "$DEST" && "$(sha256sum "$DEST" | cut -d' ' -f1)" == "$SHERPA_SHA256" ]]; then
  echo "have  $SHERPA_SHA256  app/libs/${DEST##*/}"
  exit 0
fi
curl -fL --retry 3 --progress-bar -o "$DEST.part" \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SHERPA_VERSION/sherpa-onnx-$SHERPA_VERSION.aar"
GOT="$(sha256sum "$DEST.part" | cut -d' ' -f1)"
if [[ "$GOT" != "$SHERPA_SHA256" ]]; then
  rm -f "$DEST.part"
  echo "CHECKSUM MISMATCH for sherpa-onnx-$SHERPA_VERSION.aar: got $GOT" >&2
  exit 1
fi
mv "$DEST.part" "$DEST"
echo "ok    $GOT  app/libs/${DEST##*/}"
