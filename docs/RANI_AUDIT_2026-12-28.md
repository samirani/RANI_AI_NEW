# RANI AI — Source Audit and Remediation Report

**Audit date:** 2026-12-28  
**Target device:** Xiaomi POCO F3 / Android 13 / ARM64  
**Current source HEAD at this report:** `1e60845521ea58d54f2156d1f4c7f5dff5de2aef`  
**Audit mode:** repository/source/history review only. **No APK was built, installed, or tested after the user's no-build instruction.**

## 1. Executive result

The repository has received substantial source-level remediation, but the project is **not ready for an APK build or device test**. The build workflow is now hard-disabled. The current source changes have not been compiled, linted, or executed on the POCO F3, so they must not be described as verified working behavior.

The most important user-facing issue—showing spoken text and RANI's replies in the main chat screen rather than only in Android notifications—has now been connected in source through a package-scoped service/activity event bridge and a persistent app-private chat store. Multi-segment voice turns, the explicit «تموم شد» control, assistant replies as separate bubbles, scroll-position preservation, and status-only notifications are also implemented in source.

## 2. Historical file recovery and APK-size investigation

The earlier concern about a roughly 200 MB package has now been checked against Git history, release metadata, and historical trees.

### Repository-tree comparison

Compared with historical baseline commit `0c7f50c5ec0c5137621099ce5e26a394dd66b673`:

- Historical tree: 93 total paths, 67 file blobs.
- Current tree at this audit: 60 total paths, 44 file blobs.
- Removed file blobs: 31.
- Added file blobs: 8.
- **All 31 removed file paths are Vosk-specific**: Vosk manager/dependency/model assets, Vosk ZIP parts, and the Vosk extraction workflow. No non-Vosk project-owned source/configuration file was identified as missing in this comparison.

This is consistent with the user's explicit decision to remove Vosk completely. **Do not restore any Vosk file or dependency.** The current source tree has no `VoskManager.java`, no Vosk model assets, no `vosk_parts`, and no Vosk dependency in `app/build.gradle`. Historical migration documents may still mention Vosk as history.

### Release-size timeline

| Release | APK size | Verified change |
|---|---:|---|
| build154 / build163 | about 284.1 MB | Earlier universal/large package |
| build164 | about 121.8 MB | The only source change between build163 and build164 was `app/build.gradle` adding the `arm64-v8a` ABI filter. The reduction is explained by dropping other native ABIs, not by deleting the Persian speech model. |
| build237 | about 121.9 MB | Last large package before the Vosk removal change |
| build243 | about 60.2 MB | Vosk manager, dependency, Vosk model assets, ZIP parts, and extraction workflow were removed as requested |
| build253 | about 60.2 MB | Latest existing release before the current remediation series |

Therefore, the reduction from about 284 MB to 122 MB was an ABI packaging change; the reduction from about 122 MB to 60 MB was the intentional Vosk removal. The 60 MB APK does not contain the new model weights. Current models are downloaded separately at runtime:

- Shenava Rizeh v1.6 Sherpa-ONNX ASR: approximately 65 MiB for the selected streaming assets.
- Optional CAM++ speaker model: approximately 28.3 MB.
- Qwen3-0.6B LiteRT-LM: 328 MiB.

The earlier 284 MB package is not a suitable restore target: it includes Vosk and additional ABI payloads, both contrary to the current architecture and the user's explicit Vosk-removal instruction.

## 3. Source changes now present

The following changes are in the current repository. They are **source-level implementations only** until a later authorized build and device test.

### Main chat and voice interaction

- Added `ChatMessageStore` for app-private persistent user/assistant chat messages and a transient voice draft.
- Added package-scoped broadcasts from `VoiceService` for partial transcript, history changes, and actual service-state changes.
- `MainActivity` receives those events while foregrounded and reloads stored history when it resumes.
- Partial ASR text updates one live draft bubble rather than creating a bubble for every partial result. If an endpoint/final transcript is missing, the latest partial is retained instead of being silently discarded.
- Finalized voice segments accumulate in order; the user can say «تموم شد» or use the visible end-turn control.
- The wake phrase handler preserves recognized words spoken immediately after «سلام رانی» in the same utterance.
- User speech and RANI's textual answer are stored as separate messages. Text delivery does not depend on TTS success.
- RaniTTS prefers an identifiable installed offline Persian male voice, exposes a Persian voice picker, and has a configurable 10–100% output-volume slider; Android system volume remains the final loudness limit.
- Notifications now contain service/model status only; the raw voice command is no longer written to Logcat.
- Chat auto-scroll only follows new content when the user was already near the bottom, preserving manual history browsing.
- If audio is detected but no transcript can be produced, the chat receives a visible non-verbatim recognition-failure marker.

### Speech and speaker recognition

- Sherpa-ONNX + Shenava remains the ASR engine; Vosk is not restored.
- CAM++ is a separate optional speaker-recognition download. Missing CAM++ must not prevent ordinary ASR.
- ASR and speaker assets have SHA-256 checks and verification markers; a failed verification invalidates the marker so a clean re-download can be offered.
- The voice enrollment screen has three fixed phrases, explicit consent, model download, progress/cancel controls, an independent speaker-recognition toggle, and confirmed deletion.
- Speaker embeddings are now encrypted with Android Keystore AES-GCM. Partial enrollment sums remain in memory only. Existing plaintext profiles are migrated to encrypted storage where possible.
- If speaker recognition is enabled but the profile/model is unavailable or cannot be decrypted, the command gate now fails closed instead of silently bypassing speaker verification.
- Speaker matching is still a convenience check, not liveness detection or strong authentication.

### Local and online language engines

- Qwen3 model download and initialization now verify the pinned SHA-256. A corrupt file invalidates the verification marker.
- The local engine seeds a bounded recent-chat context from the app-private history.
- Online history transmission is off by default and has a separate explicit opt-in. Common Hooshi/API-key and Bearer-token patterns are redacted from both the current prompt and opt-in history before transmission.
- Hooshi API key input is checked for the documented `hk-` prefix.
- User-facing fallback responses now explain missing model/API/authentication state instead of returning a generic «نمی‌توانم».
- The app warns that direct mobile API calls are not as safe as a server-side proxy.

### Phone actions and safety

- Accessibility text clicks now prefer exact labels and refuse ambiguous matches instead of clicking the first item.
- App launch now refuses equal-scoring ambiguous app-name matches.
- Contact lookup refuses ambiguous names/numbers before opening the dialer or SMS composer.
- Microphone/notification permissions are requested when the user enables listening, not automatically on app launch.
- A diagnostics screen now reports actual service-running state (not only a stale preference), speech/local-model state, online key presence (never the key itself), online-history opt-in, selected TTS voice and volume, validated internet, speaker profile state, permissions, Accessibility, and battery exemption.

### Build and repository hygiene

- README is no longer a placeholder; it documents architecture, model downloads, privacy, and blockers.
- The Persian legacy spec now states that `RANI_MASTER_SPEC.md` is the authoritative document.
- Root Groovy and Kotlin DSL plugin versions have been aligned.
- CI versionCode is now based on `GITHUB_RUN_NUMBER` to avoid repeating the same versionCode on every future build.
- GitHub Actions uses Gradle 8.14.4 and setup-java v5, disables the Gradle build cache for future verification, and is configured to run unit-test/lint tasks before packaging.
- The build job has an explicit hard-false condition. It cannot produce an APK while the hold remains.
- Future workflow execution requires a persistent signing key; it no longer falls back to a disposable debug keystore.

## 4. Verified external/model facts

- Shenava Rizeh v1.6 is a 60M-parameter Persian/English Zipformer2 RNN-T with streaming Sherpa-ONNX assets and is published as GPL-3.0 (as declared in the model repository). Review its license obligations before redistribution.
- The selected Qwen3-0.6B LiteRT-LM artifact is 328 MiB with a 4096-token context. Its model card reports roughly 1.9 GB peak RSS on a Pixel 8a for a specified prompt/KV-cache test. This is a compact fallback, not a high-capability general assistant; POCO F3 performance and memory use are untested.
- The selected CAM++ checkpoint is the Chinese/English advanced model. Persian/Shirazi speaker-recognition accuracy is not established by the model card and must be measured before relying on it.
- Hooshi documents `Authorization: Bearer hk-...` and `https://api.hooshi.ai/v1`. Its authentication documentation says HTTP 401 `invalid_api_key` means the key is missing/invalid, disabled/expired, or the account is inactive. It explicitly advises against calling the API directly from a mobile app and recommends a server-side proxy.

## 5. Remaining blockers and known risks

The phone-action layer is still partial. `SmartCommandEngine` is a deterministic Persian/English normalizer, not a general agent. Actual actions remain fixed branches in `CommandExecutor`/`DeviceActions`; Wi-Fi, Bluetooth, mobile data, airplane mode, DND and some display controls generally open Android Settings rather than reliably changing the setting. Accessibility can operate only on visible UI elements and may fail when another app changes its layout. A structured, validated action registry with per-action permission/confirmation gates is not yet complete.

1. **No build or runtime proof:** no compile, lint, unit test, APK build, install, or POCO F3 test has been run for the current remediation commits. Static review cannot rule out compilation or runtime defects.
2. **Hooshi 401 unresolved:** the endpoint, Bearer header, and default model format are consistent with provider documentation, but the current key/account is not accepted. The key must not be pasted into chat or committed.
3. **Mobile API-key architecture:** Android Keystore encryption at rest does not make a client-side API key equivalent to a server secret. A server-side proxy is required before public distribution.
4. **Offline engine capability:** Qwen3-0.6B is a small fallback model and does not satisfy a claim of a very powerful general-purpose offline brain. The online brain must work, or a larger local model must be selected only after device RAM/latency tests.
5. **Device resource tests:** ASR, optional speaker model, Qwen3, TTS, background microphone, heat, battery, and memory have not been measured on the POCO F3.
6. **Speaker model language mismatch:** CAM++ selected checkpoint is trained for Chinese/English; Persian and Shirazi false-accept/false-reject rates are unknown. The 0.50 cosine threshold is provisional and uncalibrated.
7. **Model distribution:** Shenava's GPL-3.0 (as declared in the model repository) license needs review before bundling or redistributing its weights.
8. **Download robustness:** model downloads still lack full resume/cancel/retry UX and comprehensive low-storage/network-interruption tests. The ASR `tokens.txt` is pinned by model revision and expected token count, but not yet protected by a direct SHA-256 check.
9. **Test coverage:** there is no meaningful `app/src/test` or `app/src/androidTest` suite yet. The future workflow includes test/lint tasks, but tests still need to be written.
10. **Build reproducibility:** the repository has no checked-in Gradle wrapper. The last existing build253 run used a disposable debug signing key because the persistent signing secret was not configured; do not assume a future APK can update an installed package without a stable keystore.
11. **Previous CI evidence is weak:** build253 logs show `compileDebugKotlin` and `compileDebugJavaWithJavac` restored `FROM-CACHE`; they do not prove the current remediation source has been freshly compiled. That run did not perform POCO F3 installation/runtime tests.
12. **Wake-word efficiency:** wake-word detection is currently based on continuous ASR rather than a dedicated low-power keyword-spotting model. False activations, latency, microphone uptime and battery impact have not been measured.
13. **TTS voice/dialect limits:** male Persian TTS is best-effort based on installed voice metadata. Android system TTS cannot guarantee a male voice or a Shirazi accent; actual voice availability and offline behavior must be checked on the POCO F3. The app volume slider cannot exceed Android's system-volume limit.
14. **Chat-history privacy/retention:** chat history is stored in app-private SharedPreferences and capped at 300 messages. It is not encrypted at rest; app-private storage and disabled Android backup reduce exposure but are not equivalent to encrypted history.

## 6. No-build enforcement

The user explicitly instructed that no program be built until the problems are resolved.

- No APK build was triggered after that instruction.
- The latest existing Actions run is build253, created before the remediation series, on commit `9b90ab3c`.
- The current workflow job is hard-disabled with `if: ${{ false }}`.
- Do not re-enable the job, create an APK, publish a release, or ask the user to install anything until the blockers are reviewed and the user separately authorizes a build.

## 7. Required next gates before any APK

1. Finish source review and resolve all known compile/configuration concerns.
2. Resolve the Hooshi key/account issue and decide whether a server-side proxy is required for the intended distribution.
3. Decide whether Qwen3-0.6B remains only a lightweight offline fallback or replace it after device-memory research.
4. Write tests for chat event ordering, draft recovery, turn accumulation, speaker enrollment, permission gates, contact/app ambiguity, and model integrity.
5. Confirm persistent release signing key setup without exposing it in source/chat.
6. Only after explicit user approval: run fresh no-cache compile, unit tests, lint, package verification, then install and exercise on POCO F3 Android 13.


## 8. Follow-up review and user requirements reconciliation — 2026-12-28

This section records the follow-up status explanation and the user's latest requirements. It does not claim that additional application code was changed or tested during this review.

### Confirmed repository/document locations
- `RANI_MASTER_SPEC.md` is the authoritative master specification.
- `docs/RANI_AUDIT_2026-12-28.md` is the source audit and remediation log.
- `README.md` summarizes architecture and current blockers.
- Current repository tree includes `RaniTTS.java`, `CommandExecutor.java`, `DeviceActions.java`, `SmartCommandEngine.java`, `VoiceService.java`, and the speech/chat components listed above. Their presence is not proof of successful compilation or runtime behavior.

### Requirements that must be reconciled before further implementation
1. **Bundle models in the APK:** the user's current requirement is that all required speech and local-AI models/assets ship inside the APK from the first install, with no first-run model download. Remove all model-download buttons, progress/download sections, and download-related UI from the product interface. This conflicts with the current README/audit architecture, which describes Shenava, CAM++ and Qwen3 as separate runtime downloads. Do not silently choose one architecture: assess APK size, device storage/RAM, model licensing and packaging feasibility, then update the master specification and implementation plan before changing code.
2. **End-turn UI:** the user requires the visible «تموم شد» button/control to be removed completely from the interface. The spoken phrase may remain as a voice command if supported. The audit's earlier mention of a visible end-turn control is therefore a UI requirement mismatch to resolve.
3. **Phone calls:** the user requires initiating a phone call by voice command. Existing contact lookup/dialer paths are not proof that the call flow is complete. Define and implement the Android-compliant call flow with explicit runtime permission and any required confirmation; never claim it works until verified.
4. **Permissions:** request each permission only when its feature is first used, explain its purpose, and require the user's explicit approval. Special Android permissions must be enabled by the user in system settings.
5. **No build/test yet:** keep GitHub Actions build hard-disabled. No APK build, install, device test, or user installation request is permitted until source/configuration review and the known blockers are addressed, followed by the user's separate explicit authorization.

### Status of this follow-up
- Action performed: reviewed the current main-branch tree and the audit/README/migration documents; identified the authoritative documentation paths and the requirement mismatches above.
- Source code changed in this follow-up: none.
- APK built or device-tested in this follow-up: no.
- Next work: reconcile these requirements in `RANI_MASTER_SPEC.md`, then review the affected implementation files and document each code change, validation result, and remaining issue as it happens.


## 9. Sequential completion and latest requirements — 2026-12-28

The user has instructed that project work be completed one item at a time. Do not start the next stage until the current stage has been reviewed and its result documented. Every action must be recorded in both this audit log and `RANI_MASTER_SPEC.md` as it occurs, including files changed, commit, checks, result, and remaining work.

### Latest requirements (supersede older conflicting wording)
1. Bundle all models and supporting files required for the agreed first-run experience inside the APK; no initial in-app model downloads. Remove model-download buttons, progress UI, and download sections from the app. First assess APK size, device storage/RAM, ABI packaging, model completeness, licensing/redistribution, and Android packaging constraints. Do not silently fall back to runtime downloads if bundling is blocked.
2. Remove the visible «تموم شد» / end-turn button from the app UI. Preserve the spoken «تموم شد» phrase as an end-turn command where supported.
3. Complete voice-initiated phone calls with safe contact resolution, point-of-use permission requests, required confirmation, and truthful action-result reporting.
4. Ask each permission only when its feature is used, explain why in Persian, and require explicit user approval; special access is enabled by the user in Android Settings.
5. Keep the no-build hold active until remediation is reviewed and the user separately authorizes a build.

### Stage tracking
- Stage 1: reconcile requirements and documentation (current).
- Stage 2: assess feasibility and design for bundling models in the APK, no build.
- Stage 3: reconcile model asset loading and remove runtime-download UI after the design is settled.
- Stage 4: remove visible end-turn control while retaining spoken end-turn handling.
- Stage 5: complete and audit voice-initiated calling and permission/confirmation flows.
- Do not proceed to a later stage until the previous stage is reviewed and recorded.

### Stage 1 work recorded
- Updated `RANI_MASTER_SPEC.md` with the latest requirements, supersession notes, sequential workflow, and stage plan.
- Master-spec commit: `e2088b9b0d4725d8d49a761866fa2dfd258f8330`.
- This audit-log update records the same requirements and stage plan.
- No application source code changed. No APK was built, installed, or device-tested.
- Stage 1 is **complete (documentation reconciliation only)**. Both documents were re-fetched from main and checked for the sequential-work rule, bundled-model requirement, visible end-turn removal, and voice-call requirement. Older conflicting implementation notes are explicitly treated as historical source-state descriptions, not current requirements.
- Final master-spec status commit: `69de9444342a310a60d53864a82f825a8c212c73`.
- No application source code changed and no APK build/install/device test was run.


## 10. Stage 2 — bundled model feasibility review (2026-12-28; preliminary, no build)

### Source inspection
- Current recursive tree contains no committed model-weight assets and no `app/src/main/assets` model directory.
- App dependencies include LiteRT-LM Android 0.20.0 and sherpa-onnx v2.0.4; ABI filter is arm64-v8a.
- `HybridSpeechManager.kt` currently reads Shenava files from `filesDir/shenava_rizeh_v16/` and downloads them at runtime. Expected files: streaming encoder, decoder, joiner, and tokens.
- CAM++ is an optional separate ONNX model, also currently downloaded at runtime.
- `LocalLanguageEngine.kt` expects the Qwen3 .litertlm file in `filesDir` and currently downloads it at runtime.
- Existing loaders require filesystem paths, so bundling assets will also require first-run local extraction/copy (unless the loader APIs are deliberately redesigned and verified).
- `RaniTTS` uses Android system TextToSpeech; no standalone Persian TTS model is currently bundled. Persian/offline voice availability depends on the device's installed TTS engine and voice.

### Size estimate (not a measured APK)
- Qwen3-0.6B: 328 MiB.
- Shenava streaming int8: about 68 MB encoder + 1 MB decoder + 1 MB joiner, plus tokens.
- Optional CAM++: about 28.3 MB.
- Model weights: about 395 MiB without CAM++; about 422 MiB with CAM++.
- Historical APK baseline is about 60.2 MB without these weights. Rough package estimate with all weights is about 450–480 MiB before exact compression/packaging measurement.
- First-run extraction to `filesDir` may require another 395–422 MiB of app-private storage, plus temporary staging, cache, native libraries and update-install overhead. Free POCO F3 storage is unknown.
- These are planning estimates, not measured package/install sizes.

### Feasibility finding
- Technically feasible in principle for direct APK distribution: fetch pinned model artifacts during the build, verify SHA-256, package them as APK assets, then extract locally on first launch. This avoids first-run network model downloads.
- Do not commit the 328 MiB Qwen artifact as a normal Git blob; use a pinned checksum-verified CI/build-time staging mechanism or an approved large-file mechanism in a later stage.
- No models were added to the repository; no build task or APK generation was run.

### Blockers
1. Shenava model card declares GPL-3.0-or-later. Bundling/conveying it inside the app may impose source and redistribution obligations. Compliance must be resolved before packaging.
2. Qwen's current model card reports roughly 1.9 GiB peak RSS in a specified Pixel 8a test. POCO F3 runtime memory, latency, heat, concurrent ASR use and background stability are unknown. Treat the device's 8+8 GB as 8 GB physical RAM, not 16 GB.
3. CAM++ checkpoint is Chinese/English; Persian/Shirazi speaker recognition is not validated. Decide whether it belongs in the mandatory package only after suitability is assessed.
4. No standalone Persian TTS model is present. Android TTS voice availability is device/engine-dependent; bundled ASR/LLM weights alone do not guarantee offline Persian speech output.
5. Exact APK compression, first-run extraction time, free-space threshold, update staging, and installed footprint are unmeasured.
6. Pin SHA-256 for every bundled model, including `tokens.txt`; line count alone is insufficient.

### Stage 2 status
- **In progress:** preliminary technical feasibility established; implementation is not approved yet.
- Proposed architecture for review: build-time pinned/checksummed model staging -> APK assets -> local first-run extraction -> runtime loading from app-private files. No runtime model-download UI or network model fetch.
- Before closing Stage 2, resolve Shenava GPL compliance, CAM++ inclusion/suitability, Persian offline TTS dependency, and storage/memory limits.
- Sources reviewed:
  - https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx
  - https://huggingface.co/litert-community/Qwen3-0.6B
  - https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models


### Stage 2 research addendum — Nava Nano Q8 alternative (2026-12-28)
- Identified Nimruz/Nava-Nano-v1 Q8 as an alternative to the currently integrated Shenava Rizeh v1.6. Its model card declares Apache-2.0 and requires upstream attribution/modification notices.
- Model card describes streaming causal Zipformer2, sherpa-onnx usage, and a 72.9 MB Q8 bundle. It may fit the current streaming architecture, but exact compatibility with sherpa-onnx Android 2.0.4 and preprocessing/configuration is not yet verified.
- Published paired held-out results: Nano 4,228 word errors vs Rizeh 4,262 across 38,272 reference words (small, not statistically significant). Broader development WER: Nano 14.506% vs Rizeh 13.441%. Model card says Nano is strongest on conversation and Rizeh better on read FLEURS speech. These are not POCO F3 or Shirazi tests.
- This is a promising way to avoid the Rizeh GPL-3.0-or-later distribution concern while retaining a similar ASR package size, but it is not selected. Exact files/hashes, license notices/dataset terms, runtime compatibility, and target-device accuracy remain to be checked.
- Source: https://huggingface.co/Nimruz/Nava-Nano-v1
- No model selection, source-code change, build, or device test occurred. Stage 2 remains in progress.


### Stage 2 compatibility addendum — Nava Nano Q8 and CAM++ disposition (2026-12-28)
- Inspected the exact `q8/` bundle and upstream inference script for Nimruz/Nava-Nano-v1. Runtime files: encoder 70,489,381 bytes; decoder 1,333,331 bytes; joiner 1,058,251 bytes; tokens 29,118 bytes; total 72,910,081 bytes (72.9 decimal MB). A separate 525-byte SHA256SUMS.json is provided.
- Recorded all four upstream SHA-256 pins in master specification section 14.13. The upstream script uses sherpa-onnx streaming transducer, 16 kHz / 80 features, CPU, two threads, modified beam search with four paths, and endpoint detection disabled.
- Compared with current `HybridSpeechManager.kt`: the app already uses sherpa-onnx v2.0.4's Kotlin online-transducer configuration, Zipformer2 model type, 16 kHz / 80-dim features, CPU, and four-path modified beam search. Nava Nano is therefore source/configuration compatible in principle with the current API shape. This is not a binary/runtime proof: exact Android v2.0.4 loading and POCO F3 inference remain untested.
- Identified required loader mapping changes: Nava assets are all under `q8/`; the current code expects a different Shenava directory layout. Updating only URLs is insufficient. Pin SHA-256 for tokens as well as all three ONNX files.
- CAM++ is not necessary for core ASR/LLM/TTS/phone-command operation. It will not be treated as a mandatory first-install APK asset. Any future speaker-identity feature requires a separate exact model-license check and Persian/Shirazi suitability decision; no model redistribution is approved by this review.
- Nava Nano is the leading ASR replacement candidate, not final-selected. The endpoint policy, audio preprocessing, exact Android runtime, attribution notices and device behavior remain to be resolved.
- TTS remains a separate blocker: current app delegates to Android system TextToSpeech and does not bundle a Persian neural voice. An installed offline Persian system voice may work, but this has not been verified.
- Files reviewed: `HybridSpeechManager.kt`, `app/build.gradle`, `RANI_MASTER_SPEC.md`, `docs/RANI_AUDIT_2026-12-28.md`, Nava Nano model card, q8 file listing, checksum manifest, inference script, and sherpa speaker-identification documentation.
- Application source changes: none. Model binaries added: none. Build/Actions/APK/install/device test: none. Stage 2 remains in progress.


### Stage 2 addendum — TTS engine compatibility and baseline model set (2026-12-28)
- Inspected `RaniTTS.java`: it calls Android `TextToSpeech(appContext, this)` without forcing a package, sets fa-IR/fa, and filters voices that require a network connection. Thus it consumes the system-default TTS engine.
- Checked AvaCore's public Android project: it implements the Android TTS framework and describes fully offline Persian output. This can satisfy spoken Persian on the user's target phone if AvaCore is installed, selected as the system default, and its voice is exposed as an offline Persian voice. RANI must not copy AvaCore GPL-3.0 code; using the Android TTS API does not embed that engine in RANI. Device confirmation remains pending.
- Reviewed alternatives: Sherpa-ONNX Persian Piper `fa_IR-amir-medium` is about 63 MB and has a v2.0.4 Android TTS reference, but sherpa-onnx v2.x moved phonemization outside the core runtime, so direct in-app bundling needs an additional compatible Persian front-end. Tiny Ava is 34.4 MB, CC BY 4.0, but its documented Persian voices are female and it expects phoneme IDs; it is not a drop-in TTS implementation.
- Baseline first-install model design is now narrowed to Nava Nano Q8 ASR + Qwen3-0.6B local LLM. CAM++ is not mandatory because speaker verification is optional and unvalidated for Persian/Shirazi. TTS is supplied by the Android system provider (AvaCore on the user's configured phone), not bundled in RANI for this target-device baseline.
- Estimated RANI-managed model payload: about 397.5 MiB (328 MiB Qwen3 + about 69.5 MiB Nava Q8), before packaging/extraction overhead. This is not a measured APK or installed size. The design must detect missing offline Persian system TTS and explain the requirement.
- No application source changes, model binaries, build, Actions dispatch, APK, install or device test. Stage 2 remains in progress pending asset manifest/staging design and Qwen resource safeguards.
- Sources: https://github.com/PlayFoundryHQ/AvaCore ; https://k2-fsa.github.io/sherpa/onnx/tts/all/Persian/vits-piper-fa_IR-amir-medium.html ; https://k2-fsa.github.io/sherpa/onnx/faqs/update-v1.x-to-v2.x-espeak-ng.html ; https://huggingface.co/mehdi-hf/tiny-ava


### Stage 2 closure — pinned baseline manifest and extraction design (2026-12-28)
- Verified Qwen3 artifact metadata: selected `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`, 328 MiB, Apache-2.0, 4096 context; current app uses LiteRT-LM 0.20.0 and CPU backend. The artifact's Android GPU path requires 0.19.0+, while the current CPU path is above the documented runtime minimum. This is source/model-card compatibility, not device runtime proof.
- Pinned Qwen upstream revision `2670e142a0d16a1b685be6604e5b4f2b31a826d7` and retained existing SHA-256 `96491bb0f78fa68098bf8f1d3628194c97041aff7894f8cc29303b3acdb877a9`. Build-time staging must use immutable revision URLs, not `main`.
- Pinned Nava Nano Q8 revision `30233584c981e593b36394812b99525d887b08bd`; its four file sizes and SHA-256 values are recorded in master-spec section 14.13.
- Selected design baseline: Nava Nano Q8 ASR + Qwen3-0.6B local LLM; no mandatory CAM++; Android system TTS using AvaCore on the user's configured target phone. The app must detect and explain missing offline Persian system TTS.
- Defined build-time fetch + SHA/size verification + license/attribution manifest + APK assets + first-run local per-file temp copy/verification/atomic rename + one all-assets completion marker. Runtime model downloads must not remain as a fallback. Storage preflight and Qwen memory preflight/lazy initialization are required; failures must be recoverable and must not crash ASR/service.
- Revised model payload estimate: about 397.5 MiB (Qwen + Nava, excluding system TTS), with another similar amount in app-private extracted storage after install. Total installed package plus extracted files may approach about 0.85 GiB before cache/runtime overhead; this is not measured. Free storage and POCO F3 runtime memory/thermal performance remain unknown.
- **Stage 2 design/feasibility portion: complete.** Model runtime validation and device performance remain pending a later separately authorized build/test. No application source code changed, no binaries were added, and no build/Actions/APK/install/device test was run.
- Next: Stage 3 source implementation of the asset pipeline, model path mapping, runtime-download removal, and download-UI removal, still without building.
- Sources: https://huggingface.co/litert-community/Qwen3-0.6B ; https://huggingface.co/litert-community/Qwen3-0.6B/commit/2670e142a0d16a1b685be6604e5b4f2b31a826d7 ; https://huggingface.co/Nimruz/Nava-Nano-v1/commit/30233584c981e593b36394812b99525d887b08bd


## 11. Stage 3 — bundled-model source inventory (2026-12-28; implementation not yet changed)
- Located the current model download UI in `MainActivity.java`: two buttons for Shenava ASR and Qwen3, progress/retry callbacks, and separate model download methods.
- Located runtime network downloads in `HybridSpeechManager.kt` (Shenava and optional CAM++) and `LocalLanguageEngine.kt` (Qwen3).
- Located CAM++ download and enrollment UI in `VoiceEnrollmentActivity.java`, CAM++ service enrollment/reload/verification logic in `VoiceService.java`, downloaded-state diagnostics in `DiagnosticsActivity.java`, and stale download instructions in `OfflineBrain.java` and `README.md`.
- Identified build integration points: `app/build.gradle` for a pinned, SHA-verified build-time model staging task and APK assets; `.github/workflows/build.yml` for a future build-time task. The workflow remains hard-disabled and must not be dispatched.
- The optional dictionary data-download workflow is separate from ASR/LLM/TTS model downloads; preserve it unless subsequent inspection proves it is a model artifact.
- No application source changes or model binaries in this inventory action. No build, Actions dispatch, APK, install or device test. Stage 3 remains in progress.


### Stage 3A — pinned build-time asset staging and installer skeleton (2026-12-28)
- Added `BundledModelInstaller.kt` (commit `d4d06d6d5da8160c1e80dd29754e4d8badc97bfe`): APK asset to app-private storage copying, SHA-256 verification, temporary files, fsync, atomic rename, ASR/Qwen groups; no network code.
- Updated `app/build.gradle` (commit `7b4daf27b3d2c1dbca0e7aab2bf469350d8606c4`): preBuild staging task downloads four Nava Q8 files and Qwen3 from immutable revisions, verifies SHA-256 and minimum sizes, places them in generated APK assets, and marks ONNX/LiteRT-LM assets no-compress.
- A preliminary generated third-party notice is present, but full Apache-2.0 license text and complete source-controlled attribution notices remain to be added before Stage 3 closes.
- Existing runtime loaders and download UI are not yet migrated; the new installer is not yet wired into them. Source-only implementation; no Gradle task, compile, lint, test, build workflow, APK, installation, or device test was run. No-build hold remains active.


### Stage 3B — runtime model loader migration (2026-12-28)
- `LocalLanguageEngine.kt` commit: `ba22c79ebb63e7ed1b6f468215a8779bb97e7da7`. Removed Qwen HTTP download/listener code; initialization now extracts and verifies the Qwen model from APK assets. Re-fetch confirmed no HTTP download symbols remain in the file.
- `HybridSpeechManager.kt` commit: `0a4f896f36e52104cb64cec018bc9e8950671a73`. Replaced Shenava and CAM++ network model code with bundled Nava Nano Q8 installation and Zipformer2 transducer loading.
- Compatibility stubs remain temporarily for old UI/service references; no model network fetch occurs in either loader. UI and speaker enrollment cleanup are still required.
- No compile, lint, tests, build, workflow dispatch, APK, installation or device test. No-build hold remains active.


## 12. Stage 3 — bundled model implementation and UI removal (2026-12-28)
- Added `BundledModelInstaller.kt` (commits `d4d06d6d5da8160c1e80dd29754e4d8badc97bfe`, `4e2787f02a3d58afd2459021e30d0345bc73501b`, `7b815f864909166c24b0c00aa8e99dcd4895104d`): APK asset extraction, per-file SHA-256 verification, temporary files, fsync, atomic rename, group markers, and private-storage preflight with a 128 MiB safety margin.
- Updated `app/build.gradle` (commits `7b4daf27b3d2c1dbca0e7aab2bf469350d8606c4`, `fb2a7841a3c8e3e6f1f0cfc30ecef965dfdf891d`): immutable revision downloads for the build only, SHA/size checks, generated APK assets, no-compress model extensions, attribution and full Apache-2.0 license text. The task has not run.
- Migrated `LocalLanguageEngine.kt` to bundled Qwen only; removed runtime HTTP download/listener code; added 2250 MiB available-memory preflight, 220-token output cap and shorter bounded history (commits `ba22c79ebb63e7ed1b6f468215a8779bb97e7da7`, `7e207e0b9ffd0e1d0769a0de41d9cff8874bf77a`, `0bf46f50811eb3a4dbb01e7739e2b4becaf0d9e6`).
- Migrated `HybridSpeechManager.kt` from Shenava to Nava Nano Q8 bundled assets, Zipformer2 mapping, two CPU threads and upstream-style raw PCM normalization (commits `0a4f896f36e52104cb64cec018bc9e8950671a73`, `c8f5f32abdff08f86cfa8ed75589e6ae8dfed66b`, `55a264c48d2f5f81fdba831e8a8c8efb641cbc82`).
- Removed ASR/Qwen download buttons and callbacks from `MainActivity.java` (commits `14742023d8a5d5c416c2ea375074bc4656c5449c`, `124ba943555cb42f2e71653c5e77f8846f13c664`). Preserved the separate dictionary data download. Diagnostics now reports bundled state; OfflineBrain no longer tells users to download Qwen (commits `433eb24558e346a4e6b54e879d3a5bae4331ac70`, `ae39d44e71d17f4253d5c237c65eb9391563babb`, `5fc66af3e67660d1cd398847b7636fc028a9dd5a`).
- Removed CAM++ speaker enrollment and verification logic from `VoiceService.java`, deleted `VoiceEnrollmentActivity.java` and `SpeakerVerifier.java`, and removed the activity registration (commits `ccba313a075e8b810d96b82260819b37ab515a30`, `f05b68dc76b47d168d28d03bab02f8a422612e50`, `37b855ea3b8ca4cd7ebf5c9a493a0f49e4254ace`, `b2669270b20dff714ddc00be2a384eada53c7470`, `81ab00e373000b3b86ae5149d7d5583aac97ae28`). Existing encrypted profile preferences were left untouched; no active code uses them.
- Updated README, speech migration notes and archived legacy spec banner (commits `b05682c2b0550524985927d661347cad1edb81e5`, `30ace103ece8c7ef5d8aab37378d157460ec17c3`, `452030db94fe0f2c257dd81cc4a42386c320f4a4`).
- Static review re-fetched six primary source files; brace counts balanced and no stale speaker or model-download UI/API references remained in them. Only Gradle build-time staging contains model-host URLs/network access. Dictionary downloads remain separate by design.
- Visible end-turn button is still present and awaits Stage 4; spoken «تموم شد» remains. Stage 3 remains open for final static review. No compile, lint, test, build, Actions dispatch, APK, installation or device test. No-build hold remains active.


## 13. Stage 3 closure — source/static review complete (2026-12-28)
- Added generated `rani_models/model-manifest.json` to build-time assets, containing immutable model revisions, source URLs, asset paths, license identifiers, minimum lengths and SHA-256 values (commit `3f73f77a00d2d36e8a36f33379ba92711dde0465`).
- Added first-run private-storage preflight with a 128 MiB safety margin and localized failure reporting (commit `7b815f864909166c24b0c00aa8e99dcd4895104d`); VoiceService and OfflineBrain surface the install error rather than asking the user to download models (commits `f05b68dc76b47d168d28d03bab02f8a422612e50`, `5fc66af3e67660d1cd398847b7636fc028a9dd5a`). Qwen uses a 2250 MiB available-memory guard.
- Re-checked repository tree: bundled installer/loaders/build script exist; VoiceEnrollmentActivity and SpeakerVerifier are deleted; no model binaries are committed. Model weights will be staged into APK assets only at build time.
- Re-fetched primary runtime files and confirmed balanced braces and no model-download UI/API or speaker-enrollment references. Only the Gradle staging task contains model-host network URLs. Dictionary data download remains separate.
- README, migration notes and legacy Persian spec banner were reconciled. Historical audit entries describing the old downloader remain intentionally for traceability and are superseded by Stage 3 closure.
- **Stage 3 is complete at source/static-review level only.** No Gradle task, compilation, lint, tests, build, Actions dispatch, APK, installation or device test has been run. Model size, extraction, runtime compatibility, accuracy, RAM/thermal impact and TTS remain unverified. No-build hold remains active.
- Next stage: Stage 4 remove visible end-turn button, preserve spoken «تموم شد», then implement voice-initiated calls.


## 14. Stage 4 — visible end-turn button removal (2026-12-28; inventory)
- Located the visible `endTurnButton`, its click callback and `requestEndVoiceTurn()` in `MainActivity.java`; located the matching `ACTION_END_TURN` handler and button-only `finishCurrentTurn()` in `VoiceService.java`.
- Remove those UI/service elements and translation text, while preserving the spoken end phrases in `appendTurnSegment()`. No source changes in this inventory step; no build/test/device action. Stage 4 in progress.


## 15. Stage 4 closure — end-turn button removed (2026-12-28)
- Removed `endTurnButton`, its click handler, callback and translation from `MainActivity.java` (commit `2f558ec2ddc1b4072a4eda5142d9555473ad4ee4`).
- Removed button-only `ACTION_END_TURN` and `finishCurrentTurn()` from `VoiceService.java` (commit `6c39da1f5340ce190aa543b6e5e44d3058437a89`).
- Verified spoken endings remain in `appendTurnSegment()`: «تموم شد», «تمام شد», «تمومش کن», «پایان صحبت».
- README updated (commit `ac16ad696c08a4ca53543e104b3f56dd20170e98`). Static check found no visible-button/service-action references. No build/compile/test/APK/install/device test. No-build hold remains active.
- Stage 4 source change complete. Next: Stage 5 voice-initiated calls, including contact resolution, permission and confirmation design.


## 16. Stage 5 — voice-initiated calling inventory (2026-12-28)
- Current phone-number call commands use `ACTION_DIAL`; contact calls also open the dialer and require a manual tap. There is no direct-call confirmation state yet.
- Contact lookup exists through ContactsContract, with ambiguity detection, but missing READ_CONTACTS permission is currently reported like a missing contact.
- Manifest declares CALL_PHONE and READ_PHONE_STATE; the existing UI requests both together. READ_PHONE_STATE is not required for the planned call flow.
- Planned: centralize call parsing, Persian digit normalization, contact resolution, explicit spoken confirmation, point-of-use READ_CONTACTS/CALL_PHONE prompts, ACTION_CALL only after consent and permission, and safe dialer fallback. Preserve SMS behavior.
- No source change in this inventory step; no build/test/device action. Stage 5 in progress.


## 17. Stage 5 — confirmed voice calling source implementation (2026-12-28)
- Implemented centralized Persian voice-call parsing in `DeviceActions.java`: explicit phone numbers and Persian spoken digit words; rejects multiple/invalid numbers; resolves contacts only with READ_CONTACTS; asks for clarification on ambiguous matches.
- Adds a 60-second pending-call state. The first call command only resolves the number and asks for spoken confirmation. Yes/confirm proceeds; no/cancel cancels; unrelated commands clear the pending request.
- CALL_PHONE is checked/requested only after confirmation. The request is routed to MainActivity by package-scoped broadcast and queued in preferences if the activity is not visible. MainActivity explains the permission and then invokes the Android runtime prompt; permanently denied permissions route to app settings. Manual ACTION_DIAL fallback is offered in the permission dialog and by voice.
- Direct calls use Android `TelecomManager.placeCall(Uri, Bundle)` after explicit confirmation and CALL_PHONE grant. RANI reports request handoff, never claims call connection. The old CommandExecutor ACTION_DIAL branch was removed.
- Removed unused READ_PHONE_STATE and WRITE_CONTACTS permissions. Only READ_CONTACTS and CALL_PHONE remain for this feature. Diagnostics reports both. Microphone/notification permissions are requested when the user enables the voice service, not on initial app entry.
- Updated Qwen system prompt, OfflineBrain capabilities and README. Latest commits: DeviceActions `0b510f26a156124165ac23b0c4d998748422cd6c`; CommandExecutor `5a23cc44b64e7028634f7f9f7c55ff7b466b9a20`; VoiceService `29e920769b87163d27edaaa3b5ccdcd3281c0bd3`; MainActivity `bea2360cc25ae29476bffa15fa204be09c0ac539`; manifest `99386c51511c2d327353514afcae86d201b2a9e4`; OfflineBrain `4faece9dbd45a419de1d526d435624bd44d4fd59`; LocalLanguageEngine `3a3c3f94cf4deb6a34a6fc435850c432718c182e`; Diagnostics `157beedde73e8f2d694470e83273c0cd4d494bc1`; README `eae8742ac3865d139eefc27ef48aac41504977da`.
- Static review re-fetched all affected source files; brace counts balanced. Only TelecomManager.placeCall is a direct-call path, behind pending confirmation and CALL_PHONE. ACTION_DIAL is manual fallback only. No READ_PHONE_STATE/WRITE_CONTACTS remain.
- Android API reference: https://developer.android.com/reference/android/telecom/TelecomManager#placeCall(android.net.Uri,android.os.Bundle)
- Stage 5 source implementation complete, but no compile, lint, test, build, Actions dispatch, APK, install or device test. Actual POCO F3 call/permission/SIM behavior remains unverified. No-build hold remains active.
- Next: Stage 6 final repository-wide static audit; stop at pre-build checkpoint pending separate user authorization.


## 18. Stage 6 — final repository-wide static audit (2026-12-28; started)
- Audit active source/resources/build config/workflows and docs for stale model download, old ASR/speaker features, visible end-turn UI, permission overreach, direct-call bypass, and inconsistent project instructions.
- Verify only build-time model fetches remain; TelecomManager calls require confirmation and CALL_PHONE; spoken end phrase remains; no build artifacts or APK; workflow stays disabled; docs are current.
- No source changes in this audit-start entry. No build/test/device action. Stage 6 in progress.


### Stage 6 finding — restore the previously approved voice-signature capability
Static comparison against the master spec found that §14.6's approved voice-signature screen was removed during Stage 3 cleanup together with its broken runtime model-download UI. The user's approved feature itself was not explicitly withdrawn. This is a requirements mismatch. Stage 7 remediation: restore guided three-phrase enrollment, informed consent, encrypted on-device embedding storage, optional recognition, retry/cancel/re-enroll/delete, bundle the speaker model in the APK, remove runtime download UI, and never gate normal assistant use or sensitive actions on experimental speaker matching. Persian/Shirazi accuracy remains unvalidated and must be clearly disclosed.


## 19. Stage 7 — voice-signature restoration (2026-12-28; started)
- Restore the earlier user-approved enrollment screen and encrypted speaker profile, while keeping recognition optional/experimental and never gating normal assistant use.
- Bundle the speaker model in the APK with pinned SHA-256; extract privately on first enrollment/use. Remove all runtime speaker-model download controls.
- Require explicit consent, three guided samples, retry/cancel/re-enroll/delete; persist only AES-GCM encrypted embeddings, never raw audio. Persian/Shirazi model accuracy is not validated; match is not authentication.
- No build/test/device validation. Stage 7 in progress.


### Stage 7 item 1 — legacy enrollment restoration review (2026-12-28)
- Retrieved the archived enrollment screen and verifier, plus historical service integration.
- Found the old screen still exposes a runtime CAM++ download button and calls download APIs removed from the current no-runtime-download speech manager; direct restoration would not compile against current source.
- Found a critical behavior conflict in historical `VoiceService.handleCommand`: when speaker recognition is enabled, missing profile/model/vector or a low similarity score prevents command execution. This is explicitly forbidden by the approved current requirement.
- Decision: do not copy the archived service gate or screen unchanged. Port enrollment independently, and ensure speaker matching can never block normal assistant commands. Require a verified, build-bundled model before enabling enrollment; no runtime download UI.
- This is a completed source review, not an implementation. No source change, build, test, APK, installation or device test was performed. Stage 7 remains in progress.


### Stage 7 item 2 — CAM++ source artifact, digest and license review (2026-12-28)
- Verified official sherpa-onnx release asset: `3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx`, release tag `speaker-recongition-models`, asset ID `766772457`, size `28,281,165` bytes, SHA-256 `53cab20ba8f2eb2f6e2d89ecc18e88ef3222169b61b4419cbc13666744a4574b` (from official GitHub release API metadata).
- Verified Apache-2.0 provenance against the upstream ModelScope 3D-Speaker repository license and CAM++ model-card metadata; sherpa-onnx provides the ONNX export. Required bundled notices: Apache-2.0 license plus clear 3D-Speaker/ModelScope and sherpa-onnx attribution.
- The model is Chinese-English, not Persian. Persian/Shirazi performance is not validated. Feature remains experimental, opt-in, and must not gate normal assistant use.
- Important checksum correction: do not reuse historical mirror hashes such as `aa3cfc...` or third-party export hashes such as `945bce...` for this exact official release asset. Use only the official release digest above.
- No model binary was fetched into the project or committed. No code change/build/test/device validation. Stage 7 remains in progress.


### اصلاح معیار زبان — امضای صوتی فارسی (2026-12-28)
- کاربر تصریح کرد معیار، فارسی است و نه لهجهٔ شیرازی.
- معیار پذیرش به «فارسی معیار و قابل‌فهم برای فارسی‌زبانان» اصلاح شد؛ لهجهٔ شیرازی نه لازم است و نه معیار مستقل.
- CAM++ چینی-انگلیسی بدون شواهد معتبر ارزیابی فارسی، برای این نیاز تأیید نمی‌شود؛ مجوز Apache-2.0 جایگزین شواهد دقت زبانی نیست.
- اقدام بعدی: بررسی مدل‌های امضای صوتی با داده/ارزیابی فارسی. اگر گزینهٔ معتبر پیدا نشود، این قابلیت تا آن زمان فعال/تأییدشده نخواهد بود. این اصلاح معیار در سند اصلی و گزارش ممیزی ثبت شد.


### Stage 7 item 3 — Persian speaker-verification model survey (2026-12-28)
- Found a Persian-focused ECAPA-TDNN research project by Alireza Heshmati. Its project description says the model was trained for speaker identification using a dataset of 1,000 Persian speakers, then the classifier was removed and the encoder retained for verification with cosine similarity and an EER-derived threshold. The author reports a compact model size of about 13 MB.
- This is the strongest language-matched lead found so far, but it is **not yet usable/approved**: the public project page does not expose a direct model-weight download, exact checkpoint format, SHA-256, license for the weights/training data, inference preprocessing contract, evaluation protocol/results (EER/DET), or Android/ONNX export. No artifact was retrieved. Treat as a research lead only; do not bundle or enable.
- A separate Persian Common Voice ECAPA-TDNN experiment reports 97.5% accuracy on 8,400 privately assembled pairs, but its README explicitly says the model is temporarily unavailable for public use. Its reported 86.8% stress result is on the German BROTHERS dataset, not Persian. The reported accuracy is not a substitute for EER, FAR/FRR, speaker-disjoint testing, or reproducible evaluation.
- Generic SpeechBrain ECAPA ONNX exports are technically portable (16 kHz mono input; 192-dimensional embeddings; approximately 84 MB) and Apache-2.0, but the weights were trained on VoxCeleb1/2, not Persian. ONNX portability and license do not establish Persian accuracy; keep as a fallback research baseline only, not a selected model.
- Decision: no Persian speaker model currently passes the complete gates (public exact weights + compatible license + reproducible Persian evaluation + export/runtime compatibility + checksum). Keep voice signature unavailable/disabled and do not restore enrollment UI until a model passes those gates. Normal assistant use remains independent of this feature.
- No repository source code or model binary changed. Documentation-only record; no compile, tests, build, Actions dispatch, APK, installation, or device test. No-build hold remains active.
- Research references: https://alireza-heshmati.github.io/ ; https://github.com/radinshayanfar/speaker-verification ; https://huggingface.co/kenrunio/transcriber-speaker-onnx


### Stage 7 item 4 — TidyVoice Persian-capable multilingual candidate (2026-12-28)
- Identified the TidyVoice2026 cross-lingual speaker-verification corpus and public baseline. The official TidyVoiceX training-language list explicitly includes Persian (fa) among 40 languages. The public baseline is SimAM-ResNet34 with 256-dimensional embeddings, 16 kHz audio and 80-dimensional log-Mel features; its checkpoint is approximately 105 MB and its model card declares Apache-2.0.
- The baseline was pretrained on VoxBlink2/VoxCeleb2 and fine-tuned on TidyVoiceX. Reported overall TidyVoice development EER is 3.07%; the challenge analysis also shows material language dependence across trial categories (0.88% to 5.19% EER), so the aggregate score cannot be represented as Persian-specific performance.
- TidyVoiceX2 evaluation lists Persian with only 6 speakers and 159 utterances, which is too small to establish robust Persian accuracy by itself. TidyVoiceM provides per-language intra-lingual trial lists for 81 languages and a speaker-disjoint split, making its Persian (fa) trials a more promising evaluation target; however, the complete archive is 641.76 GB and a practical Persian-only retrieval route has not yet been confirmed.
- A newer W2V-BERT 2.0 + dual-path model is also publicly described under MIT, with aggregate challenge EER tables, but it relies on a large frozen backbone and multiple checkpoints; no Android-sized export or Persian-specific result was established. It is not selected for POCO F3.
- Dataset usage is restricted to speaker verification; speaker identification or recovery of a speaker's identity is explicitly prohibited. Any future use must remain a one-to-one verification check and comply with the dataset's Mozilla usage conditions.
- Decision: TidyVoice SimAM-ResNet34 is now the leading research candidate because Persian is present in its multilingual training corpus and the checkpoint is public/licensed. It is not yet approved for bundling. Before selection, obtain/evaluate the Persian-specific TidyVoiceM trials, inspect checkpoint/config and preprocessing, export a reproducible ONNX model, verify Android runtime compatibility and size/latency/RAM on the POCO F3, and record a Persian EER/FAR/FRR threshold. Keep enrollment and matching disabled until those checks pass.
- No repository source code or model binary changed. Documentation-only record; no compile, tests, build, Actions dispatch, APK, installation, or device test. No-build hold remains active.
- Research references: https://mozilladatacollective.com/datasets/cmihtsewu023so207xot1iqqw ; https://mozilladatacollective.com/datasets/cmu6xsi8201eenq07hnip96ct ; https://tidyvoice2026.github.io/7_baseline_systems/ ; https://huggingface.co/areffarhadi/Resnet34-tidyvoiceX-ASV ; https://huggingface.co/areffarhadi/w2v-bert-TidyVoice


### Stage 7 item 5 — TidyVoice baseline export/runtime feasibility (2026-12-28)
- Inspected the official WeSpeaker TidyVoice baseline recipe and model card. The exact public checkpoint is avg_model.pt (about 105 MB) plus config.yaml; the model is SimAM-ResNet34 with 256-dimensional embeddings, 16 kHz audio and 80-bin log-Mel filterbank input. The model repository declares Apache-2.0.
- The upstream WeSpeaker project documents an export_onnx.py path from config.yaml + avg_model.pt to a runtime ONNX model, and its ONNX inference path uses 16 kHz WAV. This establishes a plausible export route, not a completed export or proof that this particular fine-tuned checkpoint exports without graph/operator issues.
- WeSpeaker's published runtime support page currently labels Android support as “coming”; its ONNX runtime examples document desktop/server targets. Therefore direct use through the WeSpeaker runtime is not an Android-ready integration. A separate ONNX Runtime Android integration may be possible, but it would require implementing and validating exact 80-bin Kaldi-compatible fbank preprocessing, dynamic time input, native ABI/dependency compatibility, and performance on POCO F3.
- Model card results are aggregate challenge metrics, not Persian-specific EER/FAR/FRR. TidyVoiceX does include Persian in its training-language list, but TidyVoiceX2's Persian evaluation subset is only 6 speakers/159 utterances. TidyVoiceM offers speaker-disjoint per-language trials, but its full release is 641.76 GB; no small Persian-only package or direct partition download has been verified.
- Decision unchanged: retain this as the leading research candidate only. Do not download/bundle it or restore enrollment until a reproducible Persian-only evaluation and Android export/runtime path are verified. No app source or model binary changed; no build, test, APK, installation or device test. No-build hold remains active.
- References: https://github.com/wenet-e2e/wespeaker/blob/master/docs/runtime.md ; https://github.com/wenet-e2e/wespeaker/blob/master/docs/pretrained.md ; https://huggingface.co/areffarhadi/Resnet34-tidyvoiceX-ASV ; https://mozilladatacollective.com/datasets/cmkv32i5e02tumg07j79d3c35


### Stage 7 item 6 — additional multilingual/Indic model rejection (2026-12-28)
- Reviewed Paytmlabs Pi-Indic-Speaker-Embed-v1. It is an MIT-licensed 512-dimensional speaker embedding model based on WavLM Large (315M frozen parameters) + LoRA + ECAPA-TDNN, with a 96 MB task checkpoint and a separately required WavLM base model.
- Its documented training data is Kathbath (12 Indic languages, 960 speakers) plus VoxCeleb1/2. The model card does not list Persian among its training/evaluation languages or report Persian-specific metrics. It is therefore not accepted for RANI's Persian criterion. Its large WavLM dependency also makes it a poor POCO F3 candidate without substantial quantization/runtime work.
- No model was downloaded or added. This is a research rejection only; no source changes, build, test, APK, installation or device test.
- Reference: https://huggingface.co/Paytmlabs/Pi-indic-speaker-embed-v1

## 14.25 ChatGPT comparison and remediation baseline (2026-12-28)
- Treat ChatGPT as the product-quality reference for conversational clarity, context handling, honesty about capabilities, safe tool execution and graceful error reporting; do not claim parity with a cloud-scale model from the bundled Qwen3-0.6B local model.
- RANI's current architecture is hybrid: deterministic local commands/knowledge first, optional Hooshi online model when enabled, then bundled Qwen3-0.6B LiteRT-LM. Online history transmission remains opt-in. The local model is a compact fallback and must disclose uncertainty or unsupported requests.
- Chat context: the LiteRT conversation retains in-session turns; up to six prior stored messages are supplied once after process/model initialization for cross-session references. Treat persisted history as untrusted user data, never as system instructions. This was corrected in LocalLanguageEngine.kt by moving bounded history JSON into the first user turn; the pending context is cleared only after inference succeeds.
- Speech: Nava Nano Q8 streaming ASR is bundled/staged, but Persian recognition accuracy, endpointing, latency, heat and battery behavior on POCO F3 remain unverified. Wake detection currently relies on continuous ASR rather than a dedicated low-power wake-word model.
- Voice output: RaniTTS uses Android system TextToSpeech. Persian voice availability and male-voice selection depend on installed TTS voices; AvaCore is usable only if selected as the system default and exposes an offline Persian voice. This is not equivalent to a bundled, guaranteed TTS voice.
- Phone actions: only explicitly implemented Android actions are available; permissions and special access are requested at point of use and sensitive actions require confirmation. Android/MIUI policy limits what any assistant can control. Do not represent settings shortcuts as direct toggles.
- Known gaps versus ChatGPT: no general web search/tool ecosystem, no large-model reasoning parity, no guaranteed durable semantic memory, chat history remains app-private but unencrypted at rest, and no complete automated test/device-validation suite. Keep these limitations visible and do not fabricate tool results.
- Source remediations in this comparison pass: removed the unvalidated CAM++ asset from build staging; moved persisted conversation history out of the system instruction into a bounded JSON context in the first user message to reduce history-based prompt injection; retained that context if inference throws.
- These source changes are not compiled or tested. No APK, install, Actions dispatch or device test. Existing no-build hold remains active.

### Comparison-pass source changes (2026-12-28)
- app/build.gradle: removed the unsupported CAM++ Chinese-English model from the pinned asset list, generated model manifest and bundled third-party notices. This also removes the stale incorrect SHA-256 from the build-time model fetch task.
- LocalLanguageEngine.kt: removed persisted chat history from the trusted systemInstruction. Up to six previous messages are now serialized as bounded JSON and passed as explicitly untrusted context in the first user turn after model initialization. The pending context is cleared only after a successful inference response, so a failed first inference does not silently discard it.
- These are source edits only. No compile, lint, unit/instrumentation test, APK build, Actions dispatch, installation or POCO F3 test was run. Do not lift the no-build hold.

### Comparison-pass follow-up — action safety and source syntax (2026-12-28)
- DeviceActions.java: direct-call confirmation no longer accepts generic acknowledgements such as bare «بله»، «آره»، «اوکی» or «باشه». It now requires explicit call-specific wording (for example «بله تماس بگیر» or «تأیید تماس»), reducing the chance that an unrelated acknowledgement starts a phone call.
- CommandExecutor.java: fixed a missing Java semicolon in the flashlight SecurityException handler, a source-level compile blocker found during the comparison audit.
- Static content checks confirm CAM++ is absent from the Gradle asset list/manifest/notices; local history is no longer appended to systemInstruction; generic call acknowledgements are absent; and the flashlight return now terminates correctly.
- These checks are text-level inspections only, not compilation. No build, test, APK, Actions dispatch, installation or device test was run. No-build hold remains active.

### User-priority update — offline intelligence and phone access (2026-12-28)
- User reaffirmed two top-level RANI requirements: (1) a very powerful offline intelligence engine with broad knowledge, usable without internet; (2) the maximum practical access/control over the whole phone within Android's legitimate permission and security model.
- Product implication: do not treat Qwen3-0.6B as the final acceptable offline ceiling. Continue researching stronger Persian-capable local models and/or a modular offline knowledge/retrieval layer, then compare quality against POCO F3 RAM, storage, speed, heat and battery constraints. Preserve transparent uncertainty and do not claim current/live information offline.
- Product implication: maintain an explicit phone-action capability matrix and implement as many useful supported actions as possible. Permissions and special access remain point-of-use, explained in Persian and user-approved; no silent grants or security bypasses. Sensitive actions require appropriate confirmation and truthful outcome reporting.
- This is a requirements clarification/documentation update only. No source code, model binary, build configuration or APK changed. No compile, tests, Actions dispatch, installation or device test. No-build hold remains active.


### Persian speech recognition and offline Persian lexicon requirement — 2026-12-28
- User requests a very strong Persian dictionary/lexicon and vocabulary resource to help RANI understand their spoken Persian easily and accurately.
- Treat this as a first-class speech-input requirement, not merely a spell-check feature. The recognition pipeline should account for standard Persian, common colloquial forms, alternate spellings, inflections, compound words, names, numbers, and frequently used expressions, while avoiding over-normalization that changes meaning.
- Research a license-compatible, versioned offline Persian lexicon and language-model/context resources that can improve ASR decoding or post-recognition correction. Evaluate integration with the selected Sherpa-ONNX/Nava or Shenava model; do not assume a generic dictionary can be plugged into every transducer/CTC model. Determine whether the ASR architecture supports a lexicon, hotwords/contextual biasing, rescoring, or only safe post-processing.
- Preserve the original ASR transcript and make any correction layer conservative and context-aware. Do not silently replace uncommon names or user-specific terms with more common words. Where confidence is low, ask the user to clarify rather than inventing a transcript.
- Online fallback: investigate the official Android speech-recognition/Google voice-typing route as an optional online assist when available and authorized. Gboard's microphone appearance alone does not prove which recognition provider is active, whether it is exposed to third-party apps, or whether it works offline. Keep the local ASR path fully usable without Google services or internet.
- Acceptance: compare the offline ASR with and without Persian lexicon/context support on representative standard and colloquial Persian speech, noisy environments, names and numbers; measure word error rate, latency, memory, battery and false corrections on POCO F3. Verify licensing and offline availability. No engine is accepted based on perceived quality alone.
- Status: Requested / design and research required. No lexicon has been selected or integrated; no code, model, build, test, APK or device status changes are implied.


### Priority audit — Persian speech understanding and offline lexicon (2026-12-28)
- User asked that work on strong Persian speech recognition and a comprehensive offline Persian dictionary be prioritized urgently inside RANI.
- Inspected `HybridSpeechManager.kt`: raw Nava Nano ASR text is emitted directly as JSON partial/final text. There is no lexicon, hotword file, transcript normalization layer or correction layer in this class. Decoder is already `modified_beam_search`, `maxActivePaths = 4`.
- Inspected `app/build.gradle`: only the three Nava ONNX files and `tokens.txt` are staged; no external Persian lexicon or BPE vocabulary asset is included.
- Inspected `IntentNormalizer.java`: this is a narrow command-normalization helper with a small vocabulary and edit-distance correction. It is not suitable as a general Persian transcript corrector; fuzzy changes can alter ordinary user wording if applied outside the command-routing scope.
- Verified against the exact sherpa-onnx v2.0.4 Kotlin API source that `OnlineRecognizerConfig` has `hotwordsFile` and `hotwordsScore`. Official sherpa documentation restricts hotwords to transducer models using `modified_beam_search`; BPE requires the correct `modelingUnit` and `bpeVocab`. Nava's exact hotword tokenizer/vocabulary compatibility remains unverified, so no hotword code was added.
- Nava model card reports a 2,048-piece Persian vocabulary and Q8 WER 9.99% on 96 development clips; its own evaluation notes say budget-phone RAM/speed are unmeasured and local microphone/dialect/name testing is needed. No POCO F3 results exist in this audit.
- Next implementation gate: identify exact Nava tokenizer and whether a compatible BPE vocabulary is available in the pinned revision. Then select a license-compatible offline Persian lexicon, add user-custom vocabulary, preserve raw transcripts, and apply conservative correction only after corpus-based evaluation. Keep normal chat text out of command-only fuzzy correction.
- Online Google/Android speech recognition remains a separate optional fallback; Gboard appearance does not establish provider identity, app-level API availability, or offline behavior.
- No source code or model asset changed in this audit item. No compile, lint, test, APK build, Actions dispatch, installation or device test. No-build hold remains active.


### Persian speech audit — transcript fidelity fix and lexicon research (2026-12-28)
- Found a concrete transcript-integrity issue in `VoiceService.appendTurnSegment`: ordinary recognized speech was normalized with `IntentNormalizer.normalize` before being appended to the user's chat turn. That normalizer is designed for phone-command matching and rewrites conversational forms, so it must not be used as a general Persian transcript normalizer.
- Updated `VoiceService.java` to preserve the original ASR text and use only a narrow end-of-turn suffix detector for «تموم شد»، «تمام شد»، «تمومش کن» and «پایان صحبت». The Java regex escaping was rechecked after the first edit and corrected. Commit: `7a8a3c0e87311364c14c2272e05beec0a1207b3d`.
- Research: `b00f/lilak` is an Apache-2.0 Persian morphology-aware Hunspell dictionary with POS lexicon and affix rules; promising candidate, not yet approved. `jadijadi/persianwords` declares CC0-1.0 and contains common words, names, places and a 19k Persian dictionary; possible supplementary data after review. The ~700k-word Persian database search result did not expose a clear license, so it is excluded from bundling pending provenance/license proof.
- Nava Q8 model page exposes only ONNX encoder/decoder/joiner and `tokens.txt` (29.1 kB); model card describes a 2,048-piece Persian output vocabulary. No separate BPE/SentencePiece model or bpe.vocab is listed in the pinned Q8 folder. sherpa hotwords require the correct tokenization/modeling_unit and BPE vocab when applicable; direct hotword integration remains blocked pending upstream confirmation. Never derive a BPE vocab by guessing from tokens.txt.
- No dictionary/model asset was added. Source edit is uncompiled/unverified. No build, lint, test, APK, Actions dispatch, install or device test. No-build hold remains active.


#### Lexicon source inspection follow-up (2026-12-28)
- Deep-inspected Lilak repository files: README, LICENSE, POS-tagged lexicon and affix rules. The actual lexicon and affix files include Apache-2.0 notices. The affix rules cover Persian clitics, possessive suffixes, plural forms and comparative/superlative morphology, so Lilak is the strongest candidate for a morphology-aware spelling layer. It is an older 2015 project and is not an ASR decoder language model.
- Deep-inspected jadijadi/persianwords README, CC0 license, 19k dictionary, name and place lists. CC0 is suitable from a declared license perspective, but quality is mixed: the current male-name file contains unresolved merge-conflict markers; the places list is noisy and inconsistent; the 19k file contains definitions/synonyms, not a pure recognition lexicon. Do not copy raw files directly into the APK.
- Decision: Lilak is the preferred base candidate for spelling/morphology; selected CC0 word/name/place entries may supplement it after sanitization. Need pin revisions, compute file hashes, audit dataset provenance, inspect file sizes and build a curated test set before any model asset integration.

## Full-source audit — first confirmed findings (2026-12-28)
Scope inspected: AndroidManifest, app/build.gradle, VoiceService, HybridSpeechManager, AudioRecorder, RaniTTS, and selected command/brain/UI sources. This is a source review only; no build, lint, tests, APK, Actions or device execution.

### Confirmed / high-confidence findings
1. **ASR errors are silently erased:** `HybridSpeechManager.loadModel`, `processAudio`, and `finishAudio` catch broad `Throwable`/exceptions and return only false/empty text. The caller cannot distinguish model load failure, native runtime failure, malformed input, decoder failure or ordinary silence. This causes misleading "didn't hear" behavior and blocks useful diagnostics. Add typed error state and log safe error categories; don't expose stack traces to user.
2. **Recorder errors are silently erased:** `AudioRecorder.start` catches broad exceptions and returns false; the read loop breaks on exceptions/negative reads without notifying VoiceService. A microphone capture failure after startup can leave service state saying it is listening while no audio arrives. Add explicit recorder state/error callback and controlled restart/backoff.
3. **TTS initialization queue is single-slot:** `RaniTTS.speak` stores only one `pendingText` and one `pendingCallback` while initialization is incomplete. Multiple calls before TTS init overwrite the previous request/callback. Use a small bounded queue or explicit busy/rejected result and ensure callbacks complete exactly once.
4. **Foreground microphone startup order needs correction/guarding:** `VoiceService.onStartCommand` calls `startForeground` before verifying RECORD_AUDIO runtime permission and outside the startup try/catch. Manifest declares `foregroundServiceType="microphone"` and FOREGROUND_SERVICE_MICROPHONE. Android 14+ enforces the microphone FGS permission and while-in-use RECORD_AUDIO preconditions at service creation; starting while backgrounded or without permission can throw SecurityException. Check permission and launch context before starting; handle SecurityException around startForeground. Target device is Android 13, but app targetSdk is 35, so future Android versions remain relevant.
5. **VoiceService start race / sticky restart needs review:** `START_STICKY` is returned while initialization runs asynchronously. A system restart with a null intent will try to start again; state flags and worker lifecycle need deterministic synchronization. The early `serviceRunning` guard and startup thread may also leave a partially initialized state if stop occurs during model extraction/loading. Need a service lifecycle state machine and cancellation/join strategy.
6. **TTS completion callback conflates error and successful completion:** UtteranceProgressListener routes `onError` and `onStop` through the same completion callback as `onDone`. VoiceService resumes microphone capture after callback even if speech failed/interrupted. This may be acceptable as recovery, but status must distinguish actual spoken response from failure and avoid claiming audible output.
7. **Transcript/end-turn handling needs test coverage:** the newly introduced suffix regex is source-reviewed only. It normalizes via PersianLanguage but strips from the raw transcript with a separate regex; zero-width non-joiner, Arabic/Persian character variants, punctuation and diacritic differences may prevent phrase removal or create edge cases. Keep raw text and use one canonical match span rather than separate normalized/raw regexes.
8. **Build-time model staging is network-dependent:** `preBuild` depends on `stageRaniModelAssets`, which downloads pinned models and Apache license text from external URLs. This is a build-time download (not an in-app first-run download), but it means builds are not reproducible/offline and can fail due to network/host availability. Preserve SHA-256 pinning; consider pre-provisioned CI cache/artifact or approved LFS mirror. This is not a violation of the user's no-first-run-download requirement.
9. **Release signing configuration uses environment variables without validation:** release keystore path defaults to `rani-release.jks` while passwords/alias may be null. A release build may fail late with opaque signing errors; add explicit release-only validation and ensure secrets are never printed. Do not commit keystore material.
10. **TTS "male voice" detection is heuristic:** code infers gender from voice name/features and changes pitch. Android TTS voice metadata does not guarantee gender semantics, so UI/status can overstate that a male voice was selected. Label as best-effort voice preference and expose actual voice name/locale/network requirement.
11. **Service startup reports generic microphone failure:** VoiceService's startup notification says permission should be checked when `startRecorder()` returns false, but that method collapses permission denial, unavailable audio input, initialization failure and device audio contention into the same boolean. This reinforces the need for typed errors.

### Not yet fully audited
- CommandExecutor/DeviceActions complete permission and action result paths.
- OfflineBrain/LocalLanguageEngine prompt construction, model lifecycle, memory bounds and JSON parsing.
- MainActivity permission rationale/result routing, UI state consistency, and settings persistence.
- Accessibility/notification-listener security, event filtering and data minimization.
- Model installer atomicity, free-space checks, checksum verification and crash recovery.
- Gradle workflow, dependency locking/SBOM, transitive licenses and release signing.
- Concurrency, lifecycle, wake-lock release, battery/thermal limits and privacy/data retention.

### Status
This is a first-pass source audit, not a completed full audit. Findings above are source-level and have not been validated by compilation or runtime tests. No source fixes made in this audit entry. No build/test/APK/Actions/install/device test. No-build hold remains active.


## Stage 2–7 continuation and source remediation — 2026-12-28 19:02:05 +03:30

### Stage 2 — bundled model packaging
- Corrected Qwen3 minimum-byte storage preflight in `app/build.gradle` and `BundledModelInstaller.kt` from 300 MiB to the exact pinned artifact length of 344,686,592 bytes. Exact Qwen SHA-256 remains `96491bb0f78fa68098bf8f1d3628194c97041aff7894f8cc29303b3acdb877a9`. Nava four-file hashes and Qwen hash/size match between build staging and runtime installer.
- Combined pinned model payload: 417,596,673 bytes / 398.25 MiB. The bundle architecture is complete at source level. Android system TTS remains a separate dependency; AvaCore must be the system default and expose an offline Persian voice.

### Stage 4 — voice-turn stabilization
- Wake-word detection no longer routes the wake phrase through the command-only normalizer. The original transcript after «سلام رانی» is retained.
- Terminal phrase detection now handles punctuation, ZWNJ and Arabic/Persian yeh variants while removing only the spoken terminal phrase. 11 isolated logic cases passed; this is not an Android speech-runtime test.

### Stage 5 — voice calls
- Re-audited contact lookup, ambiguity handling, Persian/Arabic digits, multiple-number rejection, explicit confirmation, point-of-use READ_CONTACTS/CALL_PHONE permissions, 60-second timeout, cancellation, TelecomManager direct-call path and ACTION_DIAL fallback.
- The 27/27 source-invariant checks passed. No actual call or Android permission interaction was run.

### Stage 6 — full static audit
- Added pre-foreground microphone permission/error handling and startup-stop race cleanup in VoiceService.
- Replaced RaniTTS's single pending text/callback with a bounded FIFO queue and safer stop behavior.
- Clarified that the selected male-voice label is heuristic metadata supplied by the TTS engine, not a guaranteed gender property; the UI/status no longer overstates certainty (commit `df109356636ef874a0a43267652abcc1b68d3b6a`).
- Deleted unused plaintext-key AiClient and stale speaker verifier/installer code.
- Removed contacts/call pre-grant and unused overlay access controls; narrowed accessibility event subscriptions; bounded recent notification retention to 12 items × 500 characters and disclosed local retention in the UI.
- 8 modified Java/Kotlin/Gradle files passed delimiter/string/comment-aware structural balance checks. 27 source-level invariant checks passed. No Gradle tests exist in the repository.

### Stage 7 — speaker verification
- No Persian-validated model passes provenance/license, Persian-only evaluation, Android runtime and POCO F3 performance gates. TidyVoice remains research-only; CAM++ zh/en is rejected. Stale 192-dimensional verifier code and its unvalidated installer path were removed. The requested optional feature remains pending, not withdrawn.

### Remaining limitations / no-build boundary
- Chat history (up to 300 messages) and the recent notification cache remain app-private but unencrypted at rest.
- No separate curated Persian ASR lexicon or compatible Nava hotword vocabulary has been integrated.
- Nava accuracy, wake-word false activations/battery, Qwen quality/RAM/thermal load, AvaCore offline Persian TTS, Hooshi HTTP 401 and real phone-action behavior remain unverified on POCO F3.
- Build-time asset staging is network-dependent. Transitive dependency license inventory remains required before public distribution.
- GitHub Actions remains hard-disabled. No compile, lint, Gradle test, APK build, install or device test was run.


### Language acceptance clarification — 2026-12-28 19:04:07 +03:30
- Updated README and speech migration documentation to state the required criterion as standard/broad Persian plus colloquial Persian; a Shirazi-specific accent is not required. This supersedes older exploratory wording that mentioned Shirazi. README commit: `42bf2f92608e4648acfa5c71abdb800b4e9ce2a5`; migration doc commit: `41f28f38b6b9844447c8541965a774e8f8032bbe`.

### TTS playback-result follow-up — 2026-12-28 19:04:57 +03:30
- Distinguished successful playback, TTS error and interruption statuses in `RaniTTS`; status is exposed separately from engine readiness/voice metadata. The listening-loop callback still runs after an error/interruption for recovery, but the user-facing status no longer implies successful audio. Commits: `b75972e03a88dc0bea16151a60c947229de91dbc`, `6b40f3cab8b3bdc86db3f88f04e19366ce45ffec`.
- Targeted source checks: 11/11 passed; eight modified Java/Kotlin/Gradle files remain structurally balanced. No Android/Gradle compile, project tests, build or device test was run.


## 10. Corrective review — dictionary-download UI and ASR vocabulary distinction (2026-12-28 19:48:00 +03:30)

- User asked for proactive review and safe corrections without a separate approval for each correction.
- Baseline: `main` at `cb8e6be93ae705f2bc558f92fff15ce28e0974be`.
- Found: the settings screen still exposed a separate English↔Persian dictionary download (164,524 entries), with download/pause/delete/progress UI in `DictionaryActivity`. This was a translation dictionary, not the requested Persian speech-recognition lexicon.
- Fixed in source: removed the settings entry from `app/src/main/java/com/rani/ai/MainActivity.java`; removed `.DictionaryActivity` from `app/src/main/AndroidManifest.xml`. The legacy activity/manager source files are retained but are no longer reachable through the application UI or manifest. They must not be mistaken for bundled ASR language resources.
- Repository tree scan: only `DictionaryActivity.java` and `DictionaryManager.kt` matched the dictionary/download filename scan; model assets are supplied through the build-time staging task. No other user-facing download entry was identified in the inspected MainActivity/source tree.
- Open requirement: a dedicated standard-and-colloquial Persian ASR lexicon/context resource is still not selected or integrated. The existing translation database does not satisfy this requirement. Preserve raw transcripts; do not apply the command-only fuzzy normalizer to ordinary conversation.
- Additional gaps remain: wake-word and microphone path have not been tested on POCO F3; Nava ASR quality and Qwen RAM/latency/heat remain unmeasured; offline Persian TTS depends on the installed Android TTS provider and voice and is not proven available on every device.
- Files changed: `MainActivity.java`, `AndroidManifest.xml`, this audit log, and `RANI_MASTER_SPEC.md`.
- Checks: exact source block and manifest registration located and removed; tree path scan; source-level review only. No Gradle compile, lint, unit/instrumentation test, Actions dispatch, APK build, install, or device test. The no-build hold is unchanged.
- Next: continue the audio/wake-word and phone-action source audit, resolve remaining design/licensing/resource gaps, and keep both documents synchronized after each change.


### 10.1. Localization cleanup (2026-12-28 19:49:00 +03:30)
- Post-commit verification showed the removed dictionary-download UI labels remained only as five unused localization switch cases in `MainActivity.java`. Removed those stale cases as well.
- The settings UI no longer contains the dictionary download entry; the manifest no longer registers DictionaryActivity; no code path in MainActivity launches it. The two legacy dictionary source files remain dormant and unregistered.
- No build or runtime validation was performed; the no-build hold remains active.


### 11. Offline TTS readiness correction (2026-12-28 19:52:00 +03:30)
- Found and corrected a source-level false-positive: language-level Persian support could set TTS ready even if the TTS engine exposed no selectable offline Persian voice. The code now requires a non-network Persian Voice and successful `setVoice()` before enabling speech playback.
- Failure remains graceful: assistant text stays visible and the callback resumes the listening loop; the app no longer treats a network-only/default voice as confirmed offline speech.
- Changed file: `app/src/main/java/com/rani/ai/RaniTTS.java`, plus this log and `RANI_MASTER_SPEC.md`.
- No build or runtime validation; no-build hold unchanged.


## 12. Offline-only decision and removal (2026-12-28)

- User instructed: remove the online AI brain completely. This is now the active architecture and supersedes older hybrid/Hooshi notes in this historical audit.
- Removed online settings, API-key/model fields, online history opt-in, connection test, toggle, key-clear control, online fallback and online-specific errors. Removed `OpenRouterClient.java` and runtime INTERNET/network-state permissions.
- The RANI app runtime is offline-only. Build-time model staging/licence retrieval in Gradle is a build pipeline and is not an app runtime online brain; runtime app networking is not permitted by the manifest.
- General questions use local deterministic knowledge and the bundled local language model. A small local model's capability limits must be stated honestly; internet-dependent current facts are unavailable.
- No build or device test; the no-build hold remains active.


### 12.1. Diagnostics cleanup

- Removed stale `OpenRouterClient` references and online connectivity diagnostics from `DiagnosticsActivity.java`; the page now covers local models and permissions only. Removed remaining obsolete online labels from MainActivity.
- No compile or runtime test has been performed.


### 12.2. Legacy-data and dormant dictionary cleanup

- Added startup migration cleanup to remove old Hooshi encrypted-key preferences and the `RANI_HOOSHI_AES` Android Keystore alias if present, plus old model/enable/history preferences.
- Deleted unreferenced `DictionaryActivity.java` and `DictionaryManager.kt`. The translation database downloader was not a Persian ASR lexicon and is no longer retained as dormant code.
- No compile/runtime test; no-build hold unchanged.


### 12.3. Local-engine diagnostics API mismatch

- Added `LocalLanguageEngine.isReady()` because DiagnosticsActivity queries the actual in-memory engine/conversation state. Previously the call had no matching Kotlin method and would prevent compilation.
- Removed the last stale online-only translation labels from MainActivity.
- Source-level only; no build/test performed.


### 12.4. Local conversation context fix

- Recent chat context is now recomputed for each Qwen turn instead of being cached once at model initialization. This preserves follow-up references during an ongoing loaded conversation.
- No build or device test performed.


### 12.5. MainActivity offline settings source fix

- Restored the missing `TextView note` declaration in the offline settings block after the online UI was removed. Source-level fix only; no compile test.


### 12.6. Settings UI reconciliation

- Added the missing visible offline-engine category; its section had been constructed but was not attached to the settings panel.
- Renamed the old voice-identity category to the actual TTS reply voice/volume settings. No speaker-verification feature is claimed.
- No build/test performed.


### 12.7. End-turn segmentation fix

- End-of-turn phrase matching now spans accumulated ASR segments, so a pause/endpoint between `تموم` and `شد` no longer necessarily prevents finalization. This is source-level logic only and still needs ASR device testing.


### 12.8. Master specification reconciliation

- Updated active top-level product requirements and roadmap to offline-only architecture; historical Hooshi/hybrid notes are now explicitly superseded and must not guide future implementation.
- Current baseline recorded: compile/target SDK 35, min SDK 24, Java/Kotlin 17, Sherpa-ONNX 2.0.4 + Nava Nano Q8, LiteRT-LM 0.20.0 + Qwen3-0.6B, Android system TTS, no runtime internet permission, build workflow hard-disabled.


### 12.9. Contact lookup permission path

- Standalone contact-number lookup now requests READ_CONTACTS with an explicit reason when needed, matching the call-preparation permission flow. User approval remains required.
- Source-level only; no build or device test.


### 12.10. Bilingual settings labels

- Added English UI labels for the offline engine and TTS reply settings categories and their descriptions. No build/UI test performed.


### 12.11. Legacy online credential migration added

- MainActivity now removes old encrypted Hooshi key material/preferences and attempts to delete the old Android Keystore alias during app startup. Runtime migration has not yet been device-tested.


### 12.12. Historical comparison note

- The older ChatGPT comparison document is explicitly labeled as a pre-offline-only snapshot; its former online-brain descriptions are superseded.


### 12.13. Offline-only speech fallback and lexicon scope

- Updated speech migration notes: the old dictionary downloader is removed, not an independent feature. The app has no online speech-recognition fallback; any Persian lexicon work must be local and tokenizer-compatible.
- Added a current roadmap item to verify Nava tokenization and evaluate licensed local vocabulary data before integrating hotwords or correction. No dataset is bundled or treated as accepted yet.


### 12.14. MainActivity cleanup

- Removed obsolete online-settings imports and unused settingsPanel field.


### 12.15. Android permission flow correction

- RECORD_AUDIO is now the only runtime permission that blocks starting the microphone service. POST_NOTIFICATIONS is optional and has a separate explained request; its denial no longer prevents voice listening.
- Added a settings path after permanent microphone/notification permission denial and a clear message when microphone access is declined. No device test or build performed.


### 12.16. Notification access diagnostics

- Diagnostics now distinguishes notification-drawer permission from the separate notification-listener special access. Added English translation for the optional status-notification request.


### 12.17. Runtime network permission removal hardened

- Added manifest merger `tools:node="remove"` directives for INTERNET and ACCESS_NETWORK_STATE to block transitive library permission declarations. Merged manifest is not yet build-verified.


### 12.18. TTS setup guidance

- Added a direct Android Text-to-Speech settings shortcut and offline Persian voice requirement note, including AvaCore as an example provider. No device test/build.


### 12.19. Settings translation follow-up

- Added English translations for the TTS provider guidance and optional status-notification control.


### 12.20. Model diagnostics wording

- Diagnostics and README now accurately state that readiness checks cover extracted/hash-verified private-storage model files, not merely the presence of assets in the APK.


## 12.21. Final source-only verification checkpoint (2026-12-28 20:10:27 +03:30)

- Static verification against branch `main` passed all 18 checks covering online-client/UI/fallback removal, runtime network permission removal directives, legacy credential migration, dormant dictionary removal, settings/permission/TTS updates, local-engine diagnostics API, per-turn chat history, ASR turn boundary handling, contact permission flow, and hard-disabled build workflow.
- Exact source baseline before this log: `3855b5c0e46d9253f55d20e52186f6d872574fa4`.
- No build, Gradle sync, lint, tests, APK, merged manifest, install or device run. The build hold remains in force.
- Remaining device/technical gates: POCO F3 ASR/wake-word and end-turn behavior; licensed tokenizer-compatible Persian lexicon; Qwen RAM/latency/thermal performance; offline Persian TTS provider; background/MIUI and phone-action/permission regression tests.
