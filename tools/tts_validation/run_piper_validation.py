#!/usr/bin/env python3
"""Download and validate the complete Persian Piper bundle with Sherpa 1.13.3.

This is an isolated model/runtime smoke test only. It does not modify or build RANI.
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import subprocess
import sys
import tarfile
import urllib.request
import wave

ROOT = pathlib.Path("tts-validation-output")
ARCHIVE = ROOT / "vits-piper-fa_IR-amir-medium.tar.bz2"
ARCHIVE_URL = (
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
    "tts-models/vits-piper-fa_IR-amir-medium.tar.bz2"
)
EXPECTED_MODEL_SHA256 = "5a832803df099857d92cf7ec1e340c7ef6910433f089d9aca9ff1ebf9b7fa6c5"
TEST_TEXT = (
    "سلام رانی. حالت چطوره؟ امروز ساعت ۱۸ و ۳۰ دقیقه است. "
    "من می‌خواهم صدای فارسی را کاملاً آفلاین آزمایش کنم."
)


def sha256(path: pathlib.Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    ROOT.mkdir(parents=True, exist_ok=True)
    if not ARCHIVE.exists():
        print(f"Downloading complete official model bundle: {ARCHIVE_URL}", flush=True)
        request = urllib.request.Request(
            ARCHIVE_URL, headers={"User-Agent": "RANI-AI-offline-TTS-validation"}
        )
        with urllib.request.urlopen(request, timeout=90) as response, ARCHIVE.open("wb") as out:
            while True:
                block = response.read(1024 * 1024)
                if not block:
                    break
                out.write(block)

    if ARCHIVE.stat().st_size < 10_000_000:
        raise RuntimeError(f"Model archive unexpectedly small: {ARCHIVE.stat().st_size} bytes")

    with tarfile.open(ARCHIVE, "r:bz2") as bundle:
        bundle.extractall(ROOT, filter="data")

    candidates = list(ROOT.glob("**/fa_IR-amir-medium.onnx"))
    if len(candidates) != 1:
        raise RuntimeError(f"Expected exactly one Amir ONNX model, found {len(candidates)}")
    model = candidates[0]
    model_dir = model.parent
    tokens = model_dir / "tokens.txt"
    espeak_data = model_dir / "espeak-ng-data"
    if not tokens.is_file() or tokens.stat().st_size < 100:
        raise RuntimeError("Missing or invalid tokens.txt")
    if not espeak_data.is_dir() or not any(espeak_data.iterdir()):
        raise RuntimeError("Missing or empty espeak-ng-data directory")

    model_hash = sha256(model)
    if model_hash != EXPECTED_MODEL_SHA256:
        raise RuntimeError(
            f"Model SHA-256 mismatch: expected {EXPECTED_MODEL_SHA256}, got {model_hash}"
        )

    licenses = [
        str(p.relative_to(model_dir))
        for p in model_dir.rglob("*")
        if p.is_file() and any(word in p.name.lower() for word in ("license", "model_card", "readme"))
    ]
    metadata = {
        "archive_url": ARCHIVE_URL,
        "archive_bytes": ARCHIVE.stat().st_size,
        "model": str(model),
        "model_bytes": model.stat().st_size,
        "model_sha256": model_hash,
        "tokens_bytes": tokens.stat().st_size,
        "espeak_data_files": sum(1 for p in espeak_data.rglob("*") if p.is_file()),
        "license_and_model_docs": licenses,
        "runtime_test": "Sherpa-ONNX Python 1.13.3 (pre-v2 phonemizer bundled)",
        "text": TEST_TEXT,
    }
    (ROOT / "validation.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    output_wav = ROOT / "amir-persian-smoke-test.wav"
    command = [
        "sherpa-onnx-offline-tts",
        f"--vits-model={model}",
        f"--vits-tokens={tokens}",
        f"--vits-data-dir={espeak_data}",
        f"--output-filename={output_wav}",
        "--num-threads=2",
        TEST_TEXT,
    ]
    print("Running offline Persian TTS smoke test:", " ".join(command[:-1]), flush=True)
    subprocess.run(command, check=True)

    if not output_wav.is_file() or output_wav.stat().st_size < 1000:
        raise RuntimeError("TTS command completed but WAV output is missing or too small")
    with wave.open(str(output_wav), "rb") as wav:
        frames = wav.getnframes()
        rate = wav.getframerate()
        channels = wav.getnchannels()
        if frames <= 0 or rate <= 0:
            raise RuntimeError("Generated WAV has no valid audio frames")
        metadata.update(
            wav_bytes=output_wav.stat().st_size,
            wav_duration_seconds=round(frames / rate, 2),
            wav_sample_rate=rate,
            wav_channels=channels,
        )
    (ROOT / "validation.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps(metadata, ensure_ascii=False, indent=2))
    print("PASS: complete model bundle generated a non-empty Persian WAV offline.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as error:
        print(f"FAIL: {error}", file=sys.stderr)
        raise
