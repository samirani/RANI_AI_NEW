# RANI AI — Source Audit and Remediation Report

**Audit date:** 2026-12-28  
**Target device:** Xiaomi POCO F3 / Android 13 / ARM64  
**Current source HEAD:** `300316ff79e5e3569cafd2b9f41a20f78df54bcb`  
**Audit mode:** live repository source/tree inspection only. No Gradle build, lint, test, APK build, install, or device test was run.

## 1. Executive result

The current repository is an **offline-only AI source baseline**. The online AI provider path has been removed from the active application source. The current tree contains no OpenRouter client, Hooshi client, online AI settings UI, API-key entry UI, online-history transfer path, or cloud fallback. The Android manifest contains merger directives removing both `INTERNET` and `ACCESS_NETWORK_STATE`, including if a transitive dependency attempts to add them.

This is a source-level finding, not a merged-manifest or runtime proof: because no authorized build has been run, the final APK manifest and runtime behavior have not yet been verified.

The project is **not yet accepted as ready for a test APK**. Important runtime, compatibility, packaging, and permission behaviors require an authorized build and POCO F3 validation.

## 2. Current source architecture

| Area | Current source implementation | Validation status |
|---|---|---|
| Runtime AI | Local LiteRT-LM / Qwen3 through `LocalLanguageEngine`; deterministic local handling through `OfflineBrain` | Source inspected; runtime untested |
| Persian ASR | Sherpa-ONNX streaming recognizer with Nava Nano v1 Q8 assets | Source inspected; runtime untested |
| Wake phrase | `WakeWordManager` detects «سلام رانی» from streaming ASR output | Source inspected; false activations and battery use untested |
| Model delivery | Pinned model files staged at build time, SHA-256 checked, packaged as APK assets, then extracted and verified locally | Source inspected; staging/build not run |
| TTS | Android system TextToSpeech via `RaniTTS`; selects only a voice not marked network-required | Source inspected; installed Persian voice and actual offline speech untested |
| Conversation | App-private chat store and service/activity broadcasts for partial transcript and message history | Source inspected; lifecycle and duplicate-message behavior untested |
| Phone actions | Local command/action layer with point-of-use permission requests and confirmation for direct calls | Source inspected; permission and device-action flows untested |
| Online AI | No active online AI provider/client, UI, API-key flow, history upload, or cloud fallback found in current tree | Static source scan |
| Build automation | GitHub Actions build job is hard-disabled with `if: ${{ false }}` | Workflow source inspected; no run triggered |

## 3. Offline AI removal — source findings

The following current-source checks were performed:

- Recursive source tree contains no `OpenRouterClient` or other online AI client source file.
- Repository code search returned no active matches for `OpenRouterClient`, `OpenRouter`, `Hooshi`, or the legacy online enable preference key.
- `MainActivity.clearLegacyOnlineSettings()` removes legacy encrypted API-key values, model selection, online enable/history preferences, and attempts to remove the old Android Keystore alias.
- The active manifest removes `INTERNET` and `ACCESS_NETWORK_STATE` permissions through manifest-merger directives.
- The active local language engine initializes from the verified local model path. The offline brain routes local knowledge, commands, and local model inference; no cloud fallback was found in the inspected active source.

**Important distinction:** the build script uses HTTPS to retrieve immutable model assets and the Apache license during Gradle model staging. This is a build-time packaging operation, not an AI request made by the installed app. A clean build therefore needs network access or a valid cached model staging directory. The final installed app is intended to run without network access.

## 4. Model packaging and integrity

The current `app/build.gradle` pins the following assets:

- Nava Nano v1 Q8 streaming ASR: encoder, decoder, joiner, and tokenizer files.
- Qwen3-0.6B LiteRT-LM model file.
- Immutable upstream revisions, expected minimum file sizes, and SHA-256 digests.

The `stageRaniModelAssets` task verifies existing cached files or downloads and verifies the pinned files before packaging them into the app assets. `BundledModelInstaller` contains the runtime copy-and-verify path and does not open a network connection.

The combined model payload is approximately 398 MiB before APK/package overhead. Actual APK size, compressed size, install storage, extraction time, and available-space behavior have not been measured because no build or device test was run.

## 5. Existing user-facing behavior in source

- «سلام رانی» wake phrase and continuous ASR processing are present in source.
- Partial recognized speech is sent to the chat UI as a draft; finalized user speech and assistant responses use separate stored messages.
- The visible «تموم شد» control was removed; turn completion is intended to use a spoken phrase.
- Assistant service enable/disable and speech-output enable/disable are separate controls.
- TTS voice selection filters voices requiring a network connection and reports unavailable state when no selectable offline Persian voice is found.
- Microphone permission is a startup requirement; notification permission is treated as optional. Other permissions are requested when their corresponding actions are invoked. Accessibility and notification-listener access remain user-controlled special settings.
- Direct calls require a confirmed target and permission; the source includes a system-dialer alternative.

These are source observations only. They are not claims of successful end-to-end behavior.

## 6. Build and validation hold

The GitHub Actions workflow remains hard-disabled. No build was started during this audit.

Not performed:
- Gradle sync or dependency resolution.
- `:app:testDebugUnitTest`, any other unit/instrumentation test, or lint.
- Model staging task execution or model checksum verification in a real build environment.
- Merged-manifest inspection or APK contents/signature/ABI inspection.
- APK generation, installation, upgrade-signature validation, or POCO F3 test.
- Runtime verification of microphone, wake phrase, TTS, local inference, or phone actions.

The no-build hold remains in effect until the source audit is closed and the user explicitly authorizes a test build. A request to prepare the project for a future test build is not, by itself, a request to dispatch the disabled workflow now.

## 7. Remaining acceptance blockers

1. **Compile and packaging:** run Gradle sync/build, resolve any compile/dependency errors, verify merged manifest, native ABI, packaged model assets, APK integrity/signature, and real package size after authorization.
2. **Model staging:** verify pinned model downloads and SHA-256 checks in a clean build environment; confirm the build task is correctly wired into all relevant APK variants.
3. **ASR and wake phrase:** test Persian standard and colloquial speech, «سلام رانی», recognition latency, partial/final segments, and false activations on the POCO F3.
4. **Turn boundaries and chat:** verify continuous conversation, spoken «تموم شد» including endpoint-split cases, no duplicate messages, and UI lifecycle/recovery.
5. **Background service:** verify Android 13 foreground microphone service behavior, MIUI battery restrictions, lock-screen behavior, process restart, and manual stop/start.
6. **Offline TTS:** verify the installed AvaCore or other Android TTS engine exposes an actual offline Persian voice, then test voice selection, volume, interruptions, and failure fallback.
7. **Local model:** measure Qwen initialization, RAM, inference latency, heat, battery impact, context behavior, and graceful failure on the target device.
8. **Phone actions and permissions:** test granted/denied/revoked permissions, contacts lookup, call confirmation, dialer fallback, and accessibility-dependent actions.
9. **Test coverage:** add and run meaningful unit/integration tests. The current tree has no dedicated test source set.

## 8. Readiness decision

**Status: source remediation baseline recorded; not yet cleared for APK build or device testing.**

The online AI removal is present in current source and the stale report has been reconciled. The remaining blockers cannot be truthfully closed by documentation or static inspection alone. After the source review is complete, the user must explicitly authorize the build step; only then can the project be compiled, tested, and prepared as an installable trial APK.
