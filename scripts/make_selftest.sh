#!/usr/bin/env bash
# Builds the self-test clips bundled in the app (Debug > Self-test) from scripts/selftest_sentences.tsv,
# with espeak-ng (offline speech synthesis) and ffmpeg: 16 kHz mono 16-bit WAV, half a second of
# silence on each side so the VAD sees a clean segment. English clips alternate two voices.
# Usage: scripts/make_selftest.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/assets/selftest"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
rm -rf "$OUT"; mkdir -p "$OUT"
n=0
: > "$OUT/index.tsv"
while IFS=$'\t' read -r lang expect text; do
  n=$((n + 1))
  name=$(printf "%02d-%s.wav" "$n" "$lang")
  voice="$lang"
  if [[ "$lang" == en ]]; then voice=$([[ $((n % 2)) == 0 ]] && echo en-us || echo en-gb); fi
  espeak-ng -v "$voice" -s 150 -w "$TMP/raw.wav" "$text"
  ffmpeg -nostdin -loglevel error -y -f lavfi -t 0.5 -i anullsrc=r=16000:cl=mono -i "$TMP/raw.wav" -f lavfi -t 0.5 -i anullsrc=r=16000:cl=mono \
    -filter_complex "[1:a]aresample=16000,aformat=channel_layouts=mono[s];[0:a][s][2:a]concat=n=3:v=0:a=1" \
    -ar 16000 -ac 1 -sample_fmt s16 "$OUT/$name"
  printf "%s\t%s\t%s\t%s\n" "$name" "$lang" "$expect" "$text" >> "$OUT/index.tsv"
done < "$ROOT/scripts/selftest_sentences.tsv"
echo "$n clips in $OUT ($(du -sh "$OUT" | cut -f1))"
