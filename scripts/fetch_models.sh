#!/usr/bin/env bash
# Download every model into models/ (git-ignored) and print SHA-256 checksums.
# Layout must match app/src/main/java/com/kairos/handshake/ModelPaths.kt.
# Sources and licences: docs/DEPENDENCIES.md.
#
# Usage: scripts/fetch_models.sh [--skip-indic] [--skip-llm]
#   --skip-indic skips the Hindi, Tamil and Kannada speech models (--skip-hindi is the old name)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/models"
SKIP_HI=0; SKIP_LLM=0
for a in "$@"; do
  case "$a" in
    --skip-indic|--skip-hindi) SKIP_HI=1 ;;
    --skip-llm) SKIP_LLM=1 ;;
    *) echo "Unknown option: $a" >&2; exit 2 ;;
  esac
done

GH=https://github.com/k2-fsa/sherpa-onnx/releases/download
HF_HI=https://huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx/resolve/dc0fe4b4f11c4970a76b2935a4191d7da3d128cc
HF_LLM=https://huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM/resolve/d34a12ed4ed517a0d3b1da3d0ac8f12494c55d74
ASR_EN=sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8

sha() { sha256sum "$1" | cut -d' ' -f1; }

# fetch URL DEST [EXPECTED_SHA256]
fetch() {
  local url="$1" dest="$2" want="${3:-}"
  mkdir -p "$(dirname "$dest")"
  if [[ -f "$dest" && -n "$want" && "$(sha "$dest")" == "$want" ]]; then
    echo "have  $(sha "$dest")  ${dest#"$ROOT"/}"
    return
  fi
  echo "get   ${dest#"$ROOT"/}"
  curl -fL --retry 3 --progress-bar -o "$dest.part" "$url"
  local got; got="$(sha "$dest.part")"
  if [[ -n "$want" && "$got" != "$want" ]]; then
    echo "CHECKSUM MISMATCH for $url" >&2
    echo "  expected $want" >&2
    echo "  got      $got" >&2
    rm -f "$dest.part"; exit 1
  fi
  mv "$dest.part" "$dest"
  echo "ok    $got  ${dest#"$ROOT"/}"
}

mkdir -p "$OUT"

# Silero VAD (0.6 MB)
fetch "$GH/asr-models/silero_vad.onnx" "$OUT/vad/silero_vad.onnx" \
  9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6

# Speaker embedding, WeSpeaker ResNet34-LM trained on VoxCeleb (26.5 MB)
fetch "$GH/speaker-recongition-models/wespeaker_en_voxceleb_resnet34_LM.onnx" "$OUT/speaker/speaker.onnx" \
  ce2c5db3fb2c438f1d58de35577c951bc27ea0d41ef74968de4a480a1a59e39b

# English ASR, NeMo Parakeet TDT-CTC 110M int8 (104 MB archive)
if [[ ! -f "$OUT/asr-en/model.int8.onnx" || ! -f "$OUT/asr-en/tokens.txt" ]]; then
  TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
  fetch "$GH/asr-models/$ASR_EN.tar.bz2" "$TMP/asr-en.tar.bz2" \
    17f945007b52ccd8b7200ffc7c5652e9e8e961dfdf479cefcabd06cf5703630b
  tar -xjf "$TMP/asr-en.tar.bz2" -C "$TMP" "./$ASR_EN/model.int8.onnx" "./$ASR_EN/tokens.txt"
  mkdir -p "$OUT/asr-en"
  mv "$TMP/$ASR_EN/model.int8.onnx" "$TMP/$ASR_EN/tokens.txt" "$OUT/asr-en/"
fi
echo "ok    $(sha "$OUT/asr-en/model.int8.onnx")  models/asr-en/model.int8.onnx"
echo "ok    $(sha "$OUT/asr-en/tokens.txt")  models/asr-en/tokens.txt"

# Hindi, Tamil and Kannada ASR: AI4Bharat IndicConformer int8 (about 190 MB each) + the repo's shared tokens.
INDIC_TOKENS=ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2
if [[ $SKIP_HI -eq 0 ]]; then
  fetch "$HF_HI/hi/model.int8.onnx" "$OUT/asr-hi/model.int8.onnx" \
    915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa
  fetch "$HF_HI/tokens.txt" "$OUT/asr-hi/tokens.txt" "$INDIC_TOKENS"
  fetch "$HF_HI/ta/model.int8.onnx" "$OUT/asr-ta/model.int8.onnx" \
    abb7b59d706b8d27ba3fb5e5e3db7671c9e1a09bf7bc6122de507c60030e65fb
  fetch "$HF_HI/tokens.txt" "$OUT/asr-ta/tokens.txt" "$INDIC_TOKENS"
  fetch "$HF_HI/kn/model.int8.onnx" "$OUT/asr-kn/model.int8.onnx" \
    b226ce7e4ea35b0dd66991964bd00e011b6b14b0fcdf4f7d1cccd777781c94dc
  fetch "$HF_HI/tokens.txt" "$OUT/asr-kn/tokens.txt" "$INDIC_TOKENS"
fi

# FunctionGemma 270M, LiteRT-LM format (297 MB)
if [[ $SKIP_LLM -eq 0 ]]; then
  fetch "$HF_LLM/model.litertlm" "$OUT/llm/functiongemma-270m.litertlm" \
    67ca5996bc3d2d4c2f2247275679cdde083d164398be24c404a1ef7273ba671c
fi

echo
echo "Models in ${OUT#"$ROOT"/}/:"
du -sh "$OUT"/* | sed "s|$ROOT/||"
