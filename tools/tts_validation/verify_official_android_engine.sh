#!/usr/bin/env bash
set -euo pipefail

APK_URL="https://huggingface.co/csukuangfj2/sherpa-onnx-apk/resolve/main/tts-engine-new/2.0.4/sherpa-onnx-2.0.4-arm64-v8a-fas-tts-engine-vits-piper-fa_IR-amir-medium.apk"
OUT_DIR="tts-engine-validation-output"
APK="$OUT_DIR/sherpa-onnx-2.0.4-arm64-v8a-fas-tts-engine-vits-piper-fa_IR-amir-medium.apk"
REPORT="$OUT_DIR/verification.txt"

mkdir -p "$OUT_DIR"
rm -f "$APK" "$REPORT"

curl --fail --location --retry 4 --retry-all-errors --connect-timeout 30 --max-time 600 \
  --user-agent "RANI-AI-offline-TTS-validation" \
  "$APK_URL" --output "$APK"

test -s "$APK"
BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
APKSIGNER="$BUILD_TOOLS/apksigner"
AAPT="$BUILD_TOOLS/aapt"
test -x "$APKSIGNER"
test -x "$AAPT"

SIGNATURE_OUTPUT="$("$APKSIGNER" verify --verbose --print-certs "$APK" 2>&1)"
BADGING="$("$AAPT" dump badging "$APK")"
PERMISSIONS="$("$AAPT" dump permissions "$APK")"
MANIFEST_TREE="$("$AAPT" dump xmltree "$APK" AndroidManifest.xml)"
ARCHIVE_LIST="$(unzip -Z1 "$APK")"

grep -q "package: name='com.k2fsa.sherpa.onnx.tts.engine'" <<< "$BADGING"
grep -q "versionName='2.0.4'" <<< "$BADGING"
grep -q '^lib/arm64-v8a/' <<< "$ARCHIVE_LIST"
grep -q '^lib/arm64-v8a/libpiper-phonemize-jni.so$' <<< "$ARCHIVE_LIST"
grep -q 'fa_IR-amir-medium.onnx' <<< "$ARCHIVE_LIST"
grep -q 'tokens.txt' <<< "$ARCHIVE_LIST"
grep -q 'android.intent.action.TTS_SERVICE' <<< "$MANIFEST_TREE"
grep -q 'TtsService' <<< "$MANIFEST_TREE"

if grep -q 'android.permission.INTERNET' <<< "$PERMISSIONS"; then
  INTERNET_STATUS="WARNING: INTERNET permission is declared; runtime offline behavior still requires device test."
else
  INTERNET_STATUS="PASS: no INTERNET permission declared."
fi

{
  echo "RANI official Persian TTS companion verification"
  echo "Source: $APK_URL"
  echo "Package/version:"
  echo "$BADGING" | head -n 4
  echo "APK size: $(stat -c '%s' "$APK") bytes"
  echo "APK SHA-256: $(sha256sum "$APK" | awk '{print $1}')"
  echo "ABI: arm64-v8a"
  echo "Piper phonemizer JNI: present"
  echo "Amir model and token assets: present"
  echo "Android TTS_SERVICE and TtsService: present"
  echo "$INTERNET_STATUS"
  echo "Signature verification:"
  echo "$SIGNATURE_OUTPUT"
  echo "Third-party license entries:"
  printf '%s\n' "$ARCHIVE_LIST" | grep -Ei 'license|notice|copying' || true
  echo "GPL source/license: https://github.com/csukuangfj/piper-phonemize/tree/v1.6.1"
  echo "Sherpa source: https://github.com/k2-fsa/sherpa-onnx/tree/v2.0.4/android/SherpaOnnxTtsEngine"
  echo "This is a separate Android TTS provider; it is not embedded in the RANI APK."
} | tee "$REPORT"

rm -f "$APK"
