# RANI AI — Source Audit and Remediation Report

**Audit date:** 2026-12-28  
**Target device:** Xiaomi POCO F3 / Android 13 / ARM64  
**Current source HEAD at this report:** `41ccd58c41670b2c73443eda4ea1f6a0ff09a28e`  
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


## 8. Second-pass source review (2026-12-28; no build)

**Reviewed commit:** `41ccd58c41670b2c73443eda4ea1f6a0ff09a28e`  
**Scope:** current Java/Kotlin speech pipeline, Gradle configuration, Android manifest, workflow, and the Sherpa-ONNX v2.0.4 Kotlin API source.

### Confirmed checks
- Current app module is Groovy DSL (`app/build.gradle`); the root Groovy and Kotlin DSL plugin declarations both specify AGP 8.13.2 and Kotlin Android 2.4.0. The Sherpa dependency is pinned to v2.0.4 and JitPack is configured.
- The Sherpa v2.0.4 Kotlin API exposes the exact symbols and signatures used by the current `HybridSpeechManager.kt` for `OnlineRecognizer`, `OnlineStream`, `SpeakerEmbeddingExtractor`, and their configuration classes. This reduces API-signature uncertainty but is not a substitute for compiling the Android module.
- The current microphone recorder uses 16 kHz, mono, PCM-16, matching the model input rate configured by the ASR manager.
- The Android manifest declares microphone foreground-service permissions/type and the runtime permissions used by the current app. Actual Android 13 / Xiaomi background-start behavior still requires device testing.
- The active workflow remains hard-disabled with `if: ${{ false }}`; no build was started or enabled.
- No Vosk dependency, Vosk manager, Vosk model assets, or Vosk extraction workflow is present in the reviewed current app tree.

### Findings still open
1. The source has **not** been compiled, linted, or executed. No compile error can honestly be marked fixed or cleared without a fresh build, and the existing no-build hold remains in force.
2. The ASR model's `tokens.txt` is checked for its expected 2,080 lines and minimum size, but does not yet have a pinned SHA-256 digest. Obtain and verify the exact digest for the pinned model revision before adding a checksum; do not guess one.
3. There are no meaningful unit or instrumentation tests in the repository. Chat event ordering, endpoint/final transcript behavior, speaker enrollment, model integrity, permission gates, and service lifecycle remain without automated regression coverage.
4. The Android service's continuous-ASR wake phrase strategy has no dedicated low-power keyword-spotting model; battery use and false activations remain unmeasured.
5. The existing `AudioRecorder` / service lifecycle and multi-turn recognition flow need real-device stress testing, including rapid start/stop, microphone contention, screen-off, and Xiaomi battery management.
6. The online provider's HTTP 401 remains an account/key issue until a safe connection test with a valid user-held key succeeds. Never request that key in chat or commit it.

### Second-pass disposition
No source-code defect was confirmed strongly enough to justify an unverified behavioral patch during this pass. The actionable confirmed work is to add checksum coverage once the exact tokens digest is independently verified, add regression tests, then obtain explicit authorization for a fresh no-cache compile/lint/test run. The APK build hold remains unchanged.
