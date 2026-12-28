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


## 9. 2026-12-28 2026-12-28T20:51:07.014+03:30 — Full source review checkpoint

**Reviewed HEAD:** `069f80b59871fd335dbec7083c6a31609bded10c`  
**User intent:** proceed toward a trial APK after a complete review.  
**Actions in this checkpoint:** source/tree inspection and documentation only; no code or workflow changes, no build dispatch.

### Scope inspected

- Recursive Git tree and current branch HEAD.
- `AndroidManifest.xml`, app/root Gradle files, settings, Gradle properties and disabled Actions workflow.
- MainActivity/UI and settings, VoiceService lifecycle and turn flow, AudioRecorder, Sherpa streaming ASR manager, WakeWordManager, bundled asset installer, LocalLanguageEngine, OfflineBrain, OfflineKnowledge, IntentNormalizer, SmartCommandEngine, CommandExecutor, DeviceActions, AccessibilityService, NotificationListener, RaniTTS, DiagnosticsActivity, strings and accessibility XML.
- Master specification, README and speech-engine migration notes.

### Findings

1. **Online AI:** no active OpenRouter/Hooshi provider/client, API-key controls, online-history transfer, online fallback or online-AI UI remains in the current tree. Manifest merger removal directives exclude `INTERNET` and `ACCESS_NETWORK_STATE`. This is source-level evidence; the merged APK manifest is not yet available.
2. **Build-time model staging:** Gradle downloads pinned Nava Nano Q8 and Qwen3-0.6B assets plus Apache-2.0 license text at build time, verifies expected minimum sizes and SHA-256, and stages model files as APK assets. The installed app's BundledModelInstaller copies from APK assets and verifies hashes without runtime network code. The task has not been executed, so packaging is not yet proven.
3. **Runtime architecture:** source paths exist for streaming ASR, «سلام رانی», live chat draft, multi-segment turns closed by spoken «تموم شد», local Qwen routing, system TTS restricted to voices not marked network-required, and a permission-aware phone action layer. No runtime or end-to-end behavior is claimed as tested.
4. **Build/test coverage:** no dedicated test source set was found in the recursive tree. No Gradle compile, lint, test, model staging, merged-manifest check, APK build, signature verification, install or device test has been run.
5. **Device risks:** Qwen initialization refuses to load below a 2250 MiB available-memory threshold; actual POCO F3 availability, model RSS/latency/thermal behavior, Nava recognition quality, wake-word false activations, MIUI background microphone behavior, and AvaCore/offline Persian TTS remain unknown until device testing.
6. **Phone actions:** actions are implemented through deterministic command routing and Android APIs/Accessibility. The current capability surface is not equivalent to unrestricted phone control; individual commands, permission-denied paths, call confirmation, and Android/MIUI restrictions need device validation.
7. **Signing:** the workflow requires a persistent keystore supplied through GitHub secrets. Secret availability and compatibility with any previously installed APK cannot be inferred from source and must be checked before issuing an installable update.

### Decision and next gate

The source review checkpoint is recorded, but it does **not** close the build-readiness blockers. The workflow remains hard-disabled and no APK was created. The user has expressed intent to proceed toward a trial build; before dispatch, verify the manual workflow gate and persistent signing configuration, then run compile/lint/tests and APK integrity checks. Any source/build issue discovered must be fixed and logged in both this report and the master specification before the next build attempt. POCO F3 functional testing is still required after a successful build.


## 10. 2026-12-28T21:14:50.182+03:30 — Signing confirmation and manual build gate

The user confirmed that the persistent signing key has been configured in GitHub Actions Secrets. This is recorded as user-reported and is not independently verifiable through the available GitHub integration; no secret values were accessed or requested.

The workflow job condition is now `inputs.allow_build == true`. The workflow remains manual-only: no push-triggered build is enabled, and a human must dispatch it with the explicit boolean approval. The available integration exposes workflow reads and run inspection but no workflow-dispatch operation, so no build was started by the assistant.

**Files changed:** `.github/workflows/build.yml`, `RANI_MASTER_SPEC.md`, and this audit. **Result:** manual trial-build gate prepared. **Not performed:** build, Gradle tests/lint, model staging, APK signing verification, artifact download, install/update, or POCO F3 functional tests.

**Next step:** manually run the workflow in GitHub Actions with `allow_build=true`, then review the run and artifact. Any failure must be corrected and logged before the APK is offered for installation.
