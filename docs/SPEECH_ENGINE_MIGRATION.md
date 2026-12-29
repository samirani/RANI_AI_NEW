# RANI AI speech and offline-model architecture

**Status (2026-12-28): source-level migration implemented; compilation and device runtime remain unverified.** The current baseline is described in `RANI_MASTER_SPEC.md`; this document records model-specific implementation details.

## Persian streaming ASR

- Model: Nimruz/Nava-Nano-v1 Q8 streaming Zipformer2 transducer.
- Immutable model revision: `30233584c981e593b36394812b99525d887b08bd`.
- Runtime: sherpa-onnx Android v2.0.4 (Apache-2.0; https://github.com/k2-fsa/sherpa-onnx), CPU provider, 16 kHz PCM, 80-dimensional features, Zipformer2 transducer, modified beam search with four active paths.
- App runtime threads: two. Endpoint detection remains enabled for RANI's multi-segment conversational flow; the upstream reference transcribe script disables endpoint detection for its batch-style example.
- Required files: `encoder.int8.onnx`, `decoder.int8.onnx`, `joiner.int8.onnx`, `tokens.txt`.
- Upstream SHA-256:
  - encoder: `bd3109e2884bc24ede4c106a85bdc092c3e9fd9b1283190de17d50f81d1cb356`
  - decoder: `437b56fea3046342df20362a6dfb42cc0b252651c92615d203b03d67142168e8`
  - joiner: `f13b0cb908e8beddf161ec9f97279459a5856ca218c911e08c3b00e72f504705`
  - tokens: `fb632348a1aea97e363b5d525b66edd6f712789fc232ab5b9c02b79514e48fb4`
- License: Apache-2.0. Upstream attribution/modification notices are retained; the model files are redistributed unchanged.
- Source: https://huggingface.co/Nimruz/Nava-Nano-v1

## Local language model

- Model: `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`, 344,686,592 bytes (328.72 MiB), Apache-2.0.
- Immutable repository revision: `2670e142a0d16a1b685be6604e5b4f2b31a826d7`.
- SHA-256: `96491bb0f78fa68098bf8f1d3628194c97041aff7894f8cc29303b3acdb877a9`.
- Runtime: LiteRT-LM Android 0.20.0 (Apache-2.0; https://github.com/google-ai-edge/LiteRT-LM), CPU backend.
- Model context: 4096 tokens. App output is capped at 220 tokens; recent chat context is bounded. Initialization checks available system memory and declines to load when less than 2250 MiB is available, avoiding an unsafe attempt under low-memory conditions.
- This is a compact local command/dialog fallback, not a large general reasoning model. Peak RSS reported by the upstream project was about 1.9 GiB on a different Android device and is not a POCO F3 measurement.
- Source: https://huggingface.co/litert-community/Qwen3-0.6B

## Bundling and local installation

- `app/build.gradle` defines `stageRaniModelAssets`, a preBuild task that downloads only immutable model revisions, checks SHA-256 and minimum sizes, and stages the files under generated APK assets. Model binaries are not committed as ordinary Git blobs.
- The build task includes attribution notices for both models and the two direct runtime libraries, plus the complete Apache-2.0 license text. Transitive dependency licenses still require review from the resolved dependency graph before public distribution.
- `BundledModelInstaller.kt` copies the bundled ASR/Qwen assets into app-private storage using temporary files, verifies hashes, syncs and atomically renames each file, then writes a group verification marker.
- `HybridSpeechManager.kt` and `LocalLanguageEngine.kt` load only the verified app-private paths. They contain no runtime HTTP model downloader.
- Main settings no longer expose ASR/Qwen model download buttons. Diagnostics report bundled asset state. The legacy English↔Persian translation dictionary downloader was removed; it was not an ASR lexicon and must not be reintroduced as one.
- Build-time staging and first-run extraction are implemented in source but have not been executed. No APK has been built.

## Speaker identity

CAM++ was not selected for the main baseline. Owner-voice verification remains an active requirement in `RANI_MASTER_SPEC.md`; it is not integrated into main. A separate open draft PR #13 / `feature/owner-speaker-verification-sherpa` contains a WeSpeaker VoxCeleb ResNet34 trial, not CAM++. That branch is divergent (56 ahead / 80 behind), uses English VoxCeleb training data, has no Persian/Shirazi calibration, and has unresolved false-rejection diagnostics, a 12-second command-audio cap, non-approved enrollment phrases and incomplete consent/UI requirements. Treat it as experimental, not accepted.

## Text-to-speech

- `RaniTTS` uses Android's standard `TextToSpeech` API and the currently selected system-default engine.
- AvaCore can provide offline Persian speech on the target phone when installed, selected as Android's default TTS engine, and exposing an offline Persian voice. RANI does not embed AvaCore code or force the user's system engine selection.
- TTS is not self-contained in the RANI APK; other devices need a compatible offline Persian system TTS provider. Runtime confirmation on the POCO F3 remains pending.

## Build and verification policy

Do not dispatch GitHub Actions, build an APK, install or request device testing until the user separately authorizes a build. Source changes remain uncompiled and unverified. The next verification pass must check Gradle configuration, model staging, extraction, checksums, sherpa runtime loading, LiteRT memory behavior, Persian accuracy and TTS output on the POCO F3.


## Offline Persian lexicon status

- No separate Persian ASR lexicon or hotword list is currently bundled. Nava's `tokens.txt` is the model's output token inventory, not automatically a general-purpose dictionary or a compatible BPE vocabulary file.
- Historical research identified morphology-aware Lilak (Apache-2.0) and supplemental CC0 Persian word/name/place lists as candidates, but they are not integrated. Before integration, verify upstream revision, license, data quality, colloquial coverage, model tokenizer/modeling unit, and Sherpa hotword format.
- Do not use the removed translation dictionary downloader as a speech lexicon. Do not apply command-only fuzzy normalization to ordinary transcript text. Raw ASR output must remain available, and any correction must be conservative and measured for false corrections.
- Online Google/Android speech recognition and cloud AI providers remain excluded. Main does declare INTERNET/ACCESS_NETWORK_STATE for optional user-controlled SearXNG web search; local ASR and Qwen inference remain on-device.


## Branch-status correction (2026-12-29)

The main-branch no-APK workflow does not cover every branch. Push-triggered APK workflows remain on `feature/owner-speaker-verification-sherpa`, `feature/persian-offline-piper-tts`, `feature/shenava-rizeh-asr`, `feature/speaker-verification-spike`, `fix/direct-voice-enrollment`, `rani-apk-validation-2026-12-29`, `rani-apk-validation-final-2026-12-29`, `rani-v2-clean`, `rani-v2-real-assistant`, and `rani-v2.2-voice-fix`; `prebuild/final-audit-2026-12-28` is manual-only with `allow_build=true`. Do not push or dispatch any of these while the global no-build hold is active. The owner-speaker PR body is stale (it mentions CAM++ and says no APK workflow); current code stages WeSpeaker ResNet34 and a separate workflow builds a trial APK.
