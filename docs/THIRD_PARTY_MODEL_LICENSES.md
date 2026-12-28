# Third-party model assets and licensing

Audit date: 2026-12-28

## Shenava Rizeh v1.6 — Persian ASR

- Source: `Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx`
- Pinned revision: `e0041d6`
- License shown by the model repository: GPL-3.0-or-later.
- The model card identifies the model as Persian plus English and lists 2,080 tokens.
- The app downloads the model assets at runtime; they are not checked into this source repository.
- The three ONNX model files are SHA-256 checked. `tokens.txt` is currently checked by minimum size and 2,080-line count only; no verified SHA-256 is enforced yet.

Before publicly redistributing model files or a package containing them, review and satisfy the model's GPL-3.0-or-later obligations. Do not assume that downloading the model at runtime removes its license requirements. The application source and model-weight licensing should be assessed separately.

## CAM++ Chinese-English advanced — optional speaker embedding

- Asset: `3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx`
- Upstream sherpa-onnx release tag retains the upstream spelling `speaker-recongition-models`.
- SHA-256 pin in the app: `aa3cfc16963a10586a9393f5035d6d6b57e98d358b347f80c2a30bf4f00ceba2`.
- The upstream model card identifies the CAM++ Chinese-English embedding model as Apache-2.0. The mirrored artifact reports the same SHA-256 pin used by the app.
- The model is described as Chinese/English speaker embedding and is not validated for Persian-language owner verification.
- Treat speaker similarity as an optional convenience gate only, never as strong authentication or proof of liveness.

## Qwen3 LiteRT-LM — optional local text model

- The app pins the downloaded model with a SHA-256 check.
- Its upstream model license and any redistribution obligations still need to be recorded and checked before public distribution.

## Release rule

Do not bundle or redistribute third-party weights in an APK until each model's exact revision, license, attribution, checksum, and redistribution obligations have been reviewed. Runtime downloads must remain pinned and integrity-checked.
