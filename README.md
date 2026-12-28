# RANI AI

RANI AI is a Persian-first Android voice assistant project for **Xiaomi POCO F3 / Android 13**. The project is developed through GitHub and mobile-friendly workflows; a laptop or Android Studio is not assumed.

> **Current state: source remediation only. Automatic APK builds are disabled. The manual GitHub Actions workflow can run unit tests and lint only; it does not assemble, sign, upload, or publish an APK. Do not build an APK until internal tests are complete and the user authorizes the release step.**

## Product requirements

- Wake phrase: «سلام رانی».
- Persian conversational speech recognition with live partial text shown on the **main chat screen**, not in notification text.
- Voice and typed messages share one persistent chat history. RANI replies appear as separate assistant messages.
- The spoken terminal word «اوکی» ends a user turn when it occurs at the end of the utterance; it must not end the turn when spoken mid-sentence. The old «تموم شد» phrase and visible end-turn button are not part of the target behavior.
- Foreground notifications show service/model status only; they are not the conversation UI.
- Service on/off and spoken-response on/off are independent controls. Persian TTS prefers an installed offline male voice when the engine identifies one, offers a voice picker, and has a configurable output-volume slider; Android system volume remains the final loudness limit.
- Android permissions are requested when the relevant feature is used. Accessibility and other special permissions require the user's own approval in Android settings.
- Voice calls resolve a spoken phone number or contact, ask for a second spoken confirmation, and request READ_CONTACTS/CALL_PHONE only when needed. If direct-call permission is declined, RANI offers the system dialer; it never places a call on the first utterance.
- Speaker enrollment and local owner-voice verification are approved product requirements, but are not implemented yet. No speaker model is selected until its license, checksum, Android compatibility and Persian-language performance are validated.

## Current speech and language architecture

| Component | Current choice | Delivery |
|---|---|---|
| Persian ASR | Sherpa-ONNX + Nava Nano v1 Q8 streaming Zipformer2 | Pinned Apache-2.0 model assets staged at build time and bundled in the APK; extracted and SHA-verified locally |
| Speaker identity | Pending model validation | Candidate ERes2Net/CAM++ models are not bundled; Persian accuracy is unverified |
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

The GitHub Actions workflow is manual-only during remediation and runs tests/lint only; it has no APK assembly, signing, upload, or release steps. Automatic push builds are disabled. Do not add an APK task until internal tests are complete and the user separately authorizes the release step. Future release builds must use a persistent signing key; disposable GitHub debug signing is not acceptable for update installs.

## Current blockers

1. No Android/Gradle compile, lint, project test suite, APK build, install or POCO F3 device test has been run. Source-level invariants and an isolated speech-text logic harness have been checked.
2. The pinned build-time asset staging task and first-run extraction path have not yet been compiled or run; APK size and free-storage needs are estimates.
3. Qwen3 memory preflight and runtime behavior need validation on the POCO F3; the app now fails gracefully when available memory is below its configured reserve.
4. Nava Nano standard-Persian and colloquial-Persian recognition accuracy, endpoint behavior, latency and thermal impact need target-device validation.
5. No project test sources exist; automated unit/integration tests and a reproducible build/test workflow are still incomplete.
6. Android action coverage is partial: the current command layer is fixed branches, and several system toggles open Settings rather than changing the setting automatically.
7. Wake-word detection uses continuous ASR rather than a dedicated low-power wake-word model; battery and false-activation behavior are untested.
8. A male Persian TTS voice cannot be guaranteed by the installed Android TTS engine; voice selection is best-effort and system volume remains the loudness limit.
9. Chat history is app-private but not encrypted at rest and currently retains up to 300 messages. If notification access is enabled, up to 12 recent notification entries (maximum 500 characters each) are also stored locally and are not encrypted at rest.

The source code may contain changes that have not yet been compiled. Treat all newly implemented behavior as **unverified until a later authorized build and device test pass**.


## Current implementation baseline and approved online-search roadmap

The checked-in source currently has no online search client and removes Android INTERNET/ACCESS_NETWORK_STATE permissions; the local ASR and Qwen brain remain offline. The approved target design adds optional SearXNG metasearch only (no Gemini, ChatGPT or external AI-provider integration and no AI API key). RANI's local model must analyze retrieved web results and write the final Persian answer. A shared UI toggle and the spoken commands «آنلاین شو» / «آفلاین شو» control whether SearXNG requests are permitted. This feature is not implemented yet: SearXNG must first pass independent JSON, Persian-query, stability and target-network tests. The offline path must continue to work if the toggle is off, the network is unavailable, or the search endpoint fails.
