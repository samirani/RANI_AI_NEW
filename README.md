# RANI AI

RANI AI is a Persian-first Android voice assistant project for **Xiaomi POCO F3 / Android 13**. The project is developed through GitHub and mobile-friendly workflows; a laptop or Android Studio is not assumed.

> **Current state: source remediation only. The main-branch workflow runs unit tests and lint on relevant pushes/PRs or manual dispatch; it does not assemble, sign, upload, or publish an APK. Several legacy/experimental branches still contain push-triggered APK workflows; no push or dispatch to those branches is allowed until every APK workflow is hard-disabled and the user separately authorizes a build.**

## Product requirements

- Wake phrase: «سلام رانی».
- Persian conversational speech recognition with live partial text shown on the **main chat screen**, not in notification text.
- Voice and typed messages share one persistent chat history. RANI replies appear as separate assistant messages.
- The spoken terminal word «اوکی» ends a user turn when it occurs at the end of the utterance; it must not end the turn when spoken mid-sentence. The old «تموم شد» phrase and visible end-turn button are not part of the target behavior.
- Foreground notifications show service/model status only; they are not the conversation UI.
- Service on/off and spoken-response on/off are independent controls. Persian TTS prefers an installed offline male voice when the engine identifies one, offers a voice picker, and has a configurable output-volume slider; Android system volume remains the final loudness limit.
- Android permissions are requested when the relevant feature is used. Accessibility and other special permissions require the user's own approval in Android settings.
- Current main still asks for a second spoken confirmation before a call; this does not meet the latest master requirement. Target behavior is one explicit voice command, then only «پیدا کردم» before dispatch and no further message after successful dispatch. READ_CONTACTS/CALL_PHONE remain point-of-use permissions. The target behavior is not implemented or device-tested yet.
- Owner-voice verification remains an active master requirement but is not integrated into main. Draft PR #13 / branch `feature/owner-speaker-verification-sherpa` contains an isolated WeSpeaker VoxCeleb ResNet34 trial; it is not merged, is not Persian/Shirazi-validated, and has unresolved false-rejection diagnostics, 12-second command-audio limit, enrollment-phrase mismatch and license-notice review. Do not treat the trial as accepted.

## Current speech and language architecture

| Component | Current choice | Delivery |
|---|---|---|
| Persian ASR | Sherpa-ONNX + Nava Nano v1 Q8 streaming Zipformer2 | Pinned Apache-2.0 model assets staged at build time and bundled in the APK; extracted and SHA-verified locally |
| Speaker identity | Not in main; draft trial only | WeSpeaker VoxCeleb ResNet34 exists on a divergent draft branch; Persian/Shirazi accuracy, thresholds, consent UX and anti-replay limits are unverified |
| Local language model | Qwen3-0.6B LiteRT-LM (offline-only; no cloud fallback) | Pinned Apache-2.0 model asset staged at build time and bundled in the APK; extracted and SHA-verified locally |
| TTS | Android system TextToSpeech through `RaniTTS` | Uses the system-default engine; AvaCore can provide offline Persian output when selected as default and its offline Persian voice is available |

**Vosk is intentionally removed and must not be restored.** The current repository has no active Vosk dependency, manager, model assets, or extraction workflow. Historical Vosk files are excluded from recovery by the user's explicit decision.

The RANI-managed model baseline is Nava Nano Q8 plus Qwen3-0.6B (about 398.3 MiB combined before packaging overhead). The build task downloads only immutable model revisions, verifies pinned SHA-256 values, and stages the weights into APK assets. The app extracts them locally on first use; there is no in-app model download path. No speaker-embedding model is currently included; model selection is blocked on Persian validation, exact checksums and licensing review.

The target phone's Persian speech output currently depends on Android's system TTS provider (AvaCore when selected as the default engine). This is not a bundled TTS model and is not guaranteed on arbitrary devices. RANI must detect a missing offline Persian voice rather than claim speech output is ready.

Qwen3-0.6B is a compact local fallback, not a substitute for a large general reasoning model. Its RAM use, speed, heat and battery impact must be measured on the POCO F3 before calling the offline engine powerful or reliable.

## Repository workflow

- Master requirements: [RANI_MASTER_SPEC.md](RANI_MASTER_SPEC.md)
- Current source audit and remediation log: [docs/RANI_AUDIT_2026-12-28.md](docs/RANI_AUDIT_2026-12-28.md)
- Speech engine migration notes: [docs/SPEECH_ENGINE_MIGRATION.md](docs/SPEECH_ENGINE_MIGRATION.md)
- Legacy Persian specification: [docs/RANI_PROJECT_SPEC_FA.md](docs/RANI_PROJECT_SPEC_FA.md) (historical only; the master spec takes precedence)

The main-branch GitHub Actions workflow runs unit tests/lint only and has no APK assembly, signing, upload, or release steps. However, the no-build hold is not global. Active APK workflows remain on `feature/owner-speaker-verification-sherpa`, `feature/persian-offline-piper-tts`, `feature/shenava-rizeh-asr`, `feature/speaker-verification-spike`, `fix/direct-voice-enrollment`, `rani-apk-validation-2026-12-29`, `rani-apk-validation-final-2026-12-29`, `rani-v2-clean`, `rani-v2-real-assistant`, and `rani-v2.2-voice-fix`; `prebuild/final-audit-2026-12-28` also has a manual `allow_build=true` gate. Do not push or dispatch any of these branches. Before any future build, hard-disable all APK-producing workflows and obtain separate build authorization. Future release builds must use a persistent signing key; disposable GitHub debug signing is not acceptable for update installs.

## Current blockers

1. Main source commit `a971d4b2da1fceb65f4287376ba2cd6bf0183d9d` passed Gradle compile, unit tests and lint in workflow run #402. The run excluded `stageRaniModelAssets`; it did not assemble an APK, install it, or test on POCO F3. The two test classes contain 10 pure unit-test methods; no Android instrumentation tests exist.
2. Historical model-staging/build runs exist on older commits, but workflow #402 skipped `stageRaniModelAssets`; current main's model staging and first-run extraction have not been revalidated on the exact current source snapshot. APK size and free-storage needs remain estimates.
3. Qwen3 memory preflight and runtime behavior need validation on the POCO F3; the app now fails gracefully when available memory is below its configured reserve.
4. Nava Nano standard-Persian and colloquial-Persian recognition accuracy, endpoint behavior, latency and thermal impact need target-device validation.
5. Two pure test classes exist (`VoiceTurnRulesTest` and `RaniTTSLocaleTest`) with 10 test methods. Coverage is narrow: no contact/call, wake-remainder, speaker, model-inference, network, SAF, reminder-alarm or Android lifecycle integration tests; no `androidTest` suite exists.
6. Android action coverage is partial: the current command layer is fixed branches, and several system toggles open Settings rather than changing the setting automatically.
7. Wake-word detection uses continuous ASR rather than a dedicated low-power wake-word model; battery and false-activation behavior are untested.
8. A male Persian TTS voice cannot be guaranteed by the installed Android TTS engine; voice selection is best-effort and system volume remains the loudness limit.
9. Chat history is app-private but not encrypted at rest and currently retains up to 300 messages. If notification access is enabled, up to 12 recent notification entries (maximum 500 characters each) are also stored locally and are not encrypted at rest.

The main-source snapshot used by run #402 compiled and passed unit tests/lint, but no current APK or POCO F3 device test exists. Any behavior requiring runtime/device validation remains **unverified until a later authorized build and device test pass**.


## Current implementation baseline and approved online-search roadmap

The checked-in main source includes optional SearXNG metasearch and declares INTERNET/ACCESS_NETWORK_STATE permissions; no Gemini, ChatGPT or external AI-provider integration or AI API key is used. A UI toggle, spoken commands «آنلاین شو» / «آفلاین شو», and custom HTTPS endpoint setting control whether search requests are permitted. The local Qwen model analyzes returned web context and writes the final Persian answer. In workflow run #402, all six public endpoints returned HTTP 429 from the GitHub runner (0/6); the probe step was continue-on-error, and the user's own endpoint/network has not been tested. Offline ASR and local responses must continue when search is off or unavailable.


## Current branch and no-build caveats (2026-12-29)

- Main package ID is `com.rani.ai`. The owner-speaker trial branch uses debug suffix `.speakertrial` and package ID `com.rani.ai.speakertrial`, so it installs as a separate app rather than updating main.
- Draft PR #13 is open and not merged. Its current source uses WeSpeaker VoxCeleb ResNet34, although the PR body still says CAM++. The model repository advertises Apache-2.0, while upstream WeSpeaker documentation states pretrained model licensing follows the dataset and cites CC BY 4.0 for VoxCeleb; preserve notices and resolve this before redistribution.
- The trial branch is 56 commits ahead and 80 behind main. Do not merge it wholesale. It needs selective porting after source reconciliation, Persian/noisy-environment validation, speaker failure diagnostics, longer command-audio support, approved enrollment phrases and UI/consent review.
- The main app has no general offline knowledge pack/RAG and no complete file manager. The 106-rule `OfflineKnowledge` table is not a downloadable knowledge base; the SAF picker is not a file manager.


### Complete no-build branch inventory (2026-12-29)

- Main and the audit/device/contacts branches have a no-APK workflow or hard-false build job.
- Push-triggered APK workflows remain on: `feature/owner-speaker-verification-sherpa` (separate trial workflow), `feature/persian-offline-piper-tts`, `feature/shenava-rizeh-asr`, `feature/speaker-verification-spike`, `fix/direct-voice-enrollment`, `rani-apk-validation-2026-12-29`, `rani-apk-validation-final-2026-12-29`, `rani-v2-clean`, `rani-v2-real-assistant`, and `rani-v2.2-voice-fix`.
- `prebuild/final-audit-2026-12-28` is manual-only but still allows an APK when `allow_build=true`. Old branches may also contain Vosk extraction workflows; do not trigger them or restore Vosk assets.
- The user has not authorized any APK build. No push, dispatch, or build has been performed during this audit.
