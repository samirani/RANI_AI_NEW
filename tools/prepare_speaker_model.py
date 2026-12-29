#!/usr/bin/env python3
"""Add the metadata required by Sherpa-ONNX to the official WeSpeaker ONNX model.

The model weights are not modified; only ONNX custom metadata is added.
Build-time tool only. Never used by the installed Android app.
"""
from __future__ import annotations

import argparse
import hashlib
from pathlib import Path

import onnx
import onnxruntime as ort


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def prepare(source: Path, destination: Path, source_url: str) -> tuple[str, int, int]:
    if not source.is_file():
        raise FileNotFoundError(source)

    # Inspect the original model with ONNX Runtime before changing metadata.
    session = ort.InferenceSession(str(source), providers=["CPUExecutionProvider"])
    inputs = session.get_inputs()
    outputs = session.get_outputs()
    if len(inputs) != 1 or len(outputs) != 1:
        raise RuntimeError(f"Expected one model input/output, got {len(inputs)}/{len(outputs)}")
    input_shape = inputs[0].shape
    output_shape = outputs[0].shape
    if len(input_shape) != 3 or input_shape[2] != 80:
        raise RuntimeError(f"Unexpected WeSpeaker input shape: {input_shape}")
    if len(output_shape) != 2 or not isinstance(output_shape[1], int) or output_shape[1] < 32:
        raise RuntimeError(f"Unexpected WeSpeaker output shape: {output_shape}")
    output_dim = int(output_shape[1])

    # The official WeSpeaker ResNet34 model uses 16 kHz, 80-d fbank features.
    # Sherpa's WeSpeaker path multiplies normalized [-1, 1] samples by 32768.
    model = onnx.load(str(source))
    del model.metadata_props[:]
    metadata = {
        "framework": "wespeaker",
        "language": "English",
        "url": source_url,
        "comment": "Official WeSpeaker ResNet34 VoxCeleb ONNX model. Sherpa-ONNX v2.0.4 metadata added by RANI AI build tooling; model weights unchanged.",
        "sample_rate": "16000",
        "output_dim": str(output_dim),
        "normalize_samples": "0",
    }
    for key in sorted(metadata):
        entry = model.metadata_props.add()
        entry.key = key
        entry.value = metadata[key]

    destination.parent.mkdir(parents=True, exist_ok=True)
    onnx.save(model, str(destination))

    # Reload the prepared model and exercise a CPU inference with a valid
    # [batch, frames, 80] feature tensor before it is staged into the APK.
    prepared_session = ort.InferenceSession(str(destination), providers=["CPUExecutionProvider"])
    actual_meta = prepared_session.get_modelmeta().custom_metadata_map
    for key, value in metadata.items():
        if actual_meta.get(key) != value:
            raise RuntimeError(f"Prepared model metadata mismatch for {key}")
    import numpy as np
    sample = np.zeros((1, 100, 80), dtype=np.float32)
    result = prepared_session.run(None, {prepared_session.get_inputs()[0].name: sample})
    if len(result) != 1 or result[0].shape != (1, output_dim):
        raise RuntimeError(f"Prepared model inference returned unexpected shape: {result[0].shape if result else None}")
    if not np.isfinite(result[0]).all():
        raise RuntimeError("Prepared model inference returned non-finite values")

    return sha256(destination), destination.stat().st_size, output_dim


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--source-url", required=True)
    args = parser.parse_args()
    digest, size, output_dim = prepare(args.input, args.output, args.source_url)
    print(f"Prepared WeSpeaker model: {args.output}")
    print(f"Output dimension: {output_dim}")
    print(f"Prepared size: {size}")
    print(f"Prepared SHA-256: {digest}")


if __name__ == "__main__":
    main()
