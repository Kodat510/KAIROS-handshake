#!/usr/bin/env bash
# Build one zip per model pack from models/ into dist/packs/: manifest.json plus the pack's files,
# stored uncompressed (the models do not compress). Pack ids and files must match Pack in ModelPaths.kt.
# Prints the size and SHA-256 of every zip, for the release notes.
#
# Usage: scripts/make_packs.sh [VERSION]   (default 1)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="${1:-1}"
OUT="$ROOT/dist/packs"
mkdir -p "$OUT"

python3 -I - "$ROOT/models" "$OUT" "$VERSION" <<'PY'
import hashlib, json, os, sys, zipfile

models, out, version = sys.argv[1], sys.argv[2], int(sys.argv[3])
packs = {
    "core": ["vad/silero_vad.onnx", "speaker/speaker.onnx"],
    "en": ["asr-en/model.int8.onnx", "asr-en/tokens.txt"],
    "hi": ["asr-hi/model.int8.onnx", "asr-hi/tokens.txt"],
    "ta": ["asr-ta/model.int8.onnx", "asr-ta/tokens.txt"],
    "kn": ["asr-kn/model.int8.onnx", "asr-kn/tokens.txt"],
    "llm": ["llm/functiongemma-270m.litertlm"],
}

def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()

for pack, files in packs.items():
    missing = [f for f in files if not os.path.isfile(os.path.join(models, f))]
    if missing:
        print(f"skip  {pack}: missing {', '.join(missing)} (run scripts/fetch_models.sh)")
        continue
    entries = [{"path": f, "size": os.path.getsize(os.path.join(models, f)), "sha256": sha(os.path.join(models, f))} for f in files]
    manifest = {"pack": pack, "version": version, "files": entries}
    target = os.path.join(out, f"handshake-pack-{pack}-v{version}.zip")
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_STORED, allowZip64=True) as z:
        z.writestr("manifest.json", json.dumps(manifest, indent=2))
        for f in files:
            z.write(os.path.join(models, f), f)
    print(f"ok    {sha(target)}  {os.path.getsize(target) / 1e6:7.1f} MB  {os.path.relpath(target)}")
PY
