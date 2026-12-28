#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ASSET_DIR="$ROOT/app/src/main/assets/tts"
TMP_DIR="$ROOT/.rani-tts-provision"
RELEASE="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"
MODEL_ARCHIVE="vits-piper-fa_IR-reza_ibrahim-medium.tar.bz2"
MODEL_SHA256="c5a6c1da647f93e284c7956013dd2262210365b80a4870bc28f1ba7bc1f00bfe"
ESPEAK_ARCHIVE="espeak-ng-data.zip"
ESPEAK_SHA256="bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39"

mkdir -p "$ASSET_DIR" "$TMP_DIR"
cleanup() { rm -rf "$TMP_DIR"; }
trap cleanup EXIT

if [[ -s "$ASSET_DIR/model_fa.onnx" && -s "$ASSET_DIR/tokens_fa.txt" \
      && -s "$ASSET_DIR/.rani_tts_assets_v1" && -d "$ASSET_DIR/espeak-ng-data" ]]; then
  echo "RANI Persian TTS assets already provisioned."
  exit 0
fi

echo "Downloading the pinned Persian Piper Reza Ibrahim male voice model (build-time only)..."
curl --fail --location --retry 3 "$RELEASE/$MODEL_ARCHIVE" -o "$TMP_DIR/$MODEL_ARCHIVE"
echo "$MODEL_SHA256  $TMP_DIR/$MODEL_ARCHIVE" | sha256sum --check --status

mkdir -p "$TMP_DIR/model"
tar -xjf "$TMP_DIR/$MODEL_ARCHIVE" -C "$TMP_DIR/model"
MODEL_FILE="$(find "$TMP_DIR/model" -type f -name 'fa_IR-reza_ibrahim-medium.onnx' -print -quit)"
TOKENS_FILE="$(find "$TMP_DIR/model" -type f -name 'tokens.txt' -print -quit)"
if [[ -z "$MODEL_FILE" || -z "$TOKENS_FILE" ]]; then
  echo "Expected Piper model or tokens file is missing from the pinned archive." >&2
  exit 1
fi

echo "Downloading the pinned eSpeak-NG phonemizer data (build-time only)..."
curl --fail --location --retry 3 "$RELEASE/$ESPEAK_ARCHIVE" -o "$TMP_DIR/$ESPEAK_ARCHIVE"
echo "$ESPEAK_SHA256  $TMP_DIR/$ESPEAK_ARCHIVE" | sha256sum --check --status
mkdir -p "$TMP_DIR/espeak"
unzip -q "$TMP_DIR/$ESPEAK_ARCHIVE" -d "$TMP_DIR/espeak"
ESPEAK_DIR="$(find "$TMP_DIR/espeak" -type d -name 'espeak-ng-data' -print -quit)"
if [[ -z "$ESPEAK_DIR" ]]; then
  echo "Expected espeak-ng-data directory is missing from the pinned archive." >&2
  exit 1
fi

install -m 0644 "$MODEL_FILE" "$ASSET_DIR/model_fa.onnx.tmp"
install -m 0644 "$TOKENS_FILE" "$ASSET_DIR/tokens_fa.txt.tmp"
rm -rf "$ASSET_DIR/espeak-ng-data.tmp"
cp -a "$ESPEAK_DIR" "$ASSET_DIR/espeak-ng-data.tmp"
mv -f "$ASSET_DIR/model_fa.onnx.tmp" "$ASSET_DIR/model_fa.onnx"
mv -f "$ASSET_DIR/tokens_fa.txt.tmp" "$ASSET_DIR/tokens_fa.txt"
rm -rf "$ASSET_DIR/espeak-ng-data"
mv "$ASSET_DIR/espeak-ng-data.tmp" "$ASSET_DIR/espeak-ng-data"
printf '%s\n' '1' > "$ASSET_DIR/.rani_tts_assets_v1"

echo "RANI Persian TTS assets are ready for APK packaging."
