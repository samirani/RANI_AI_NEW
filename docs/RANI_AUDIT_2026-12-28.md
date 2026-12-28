# RANI AI — Repository Audit & Remediation Log
**Date:** 2026-12-28  
**Repository:** `samirani/RANI_AI_NEW`  
**Branch:** `main`  
**Audit baseline:** `9b90ab3c11d53902913ba7a5893a927555622d2e`  
**Build-hold commit:** `edf6ebbb61d1f624b496d0c2b015deb20049820c`  
**Device target:** Xiaomi POCO F3 / Android 13

> This is a source and repository inspection. No build, APK assembly, installation, or device test was run as part of this audit. The build hold in the master specification is active.

## 1. Executive result

The repository is not ready for a new APK. Several core requirements exist only in the specification or are partially implemented. The most serious confirmed gaps are: speech transcripts and answers are sent to notifications instead of the main chat; voice turns are finalized after a short silence rather than accumulated until «تموم شد»; optional speaker recognition is technically coupled to ASR; and model downloads are not protected by cryptographic integrity checks.

The repository-wide history comparison also shows that the files removed since the historical baseline are Vosk-specific. Since the user explicitly ordered complete Vosk removal, those files must stay removed. No other deleted source/configuration paths were identified in that comparison.

## 2. Historical file recovery

Compared the recursive tree at `0c7f50c5ec0c5137621099ce5e26a394dd66b673` with the current tree.

| Metric | Historical baseline | Current tree |
|---|---:|---:|
| Total paths | 93 | 57 |
| File blobs | 67 | 41 |
| Removed file paths | — | 26 |
| Added file paths | — | 5 |

All 26 removed paths are Vosk-related:
- `VoskManager.java`
- `app/src/main/assets/model/**`
- `vosk_parts/**`
- `extract-vosk.yml`

This is intentional and required by master spec section 14.5. **Do not restore any Vosk file or model.** The inspected historical tree contains no Shenava ONNX or Qwen LiteRT-LM weights. Their absence from the current source tree is consistent with the present runtime-download design, but the download flow still needs integrity validation.

This comparison covers the selected historical baseline. It cannot rule out losses before that commit or in an earlier user-held archive that is not present in Git history.

## 3. Confirmed findings

| ID | Severity | Area | Finding | Status |
|---|---|---|---|---|
| AUD-01 | Critical | Chat UI | `MainActivity` has no voice-service event receiver or durable conversation history. | Open |
| AUD-02 | Critical | Voice service | `VoiceService` puts recognized speech and assistant answers into notification content. | Open |
| AUD-03 | Critical | Turn-taking | A 1.1-second silence timer finalizes a turn; no multi-segment accumulation until «تموم شد» or UI end-turn control. | Open |
| AUD-04 | High | ASR / speaker | CAM++ is mandatory in model completeness, model loading, and the ASR audio path, so optional speaker recognition can block ASR. | Open |
| AUD-05 | High | Voice signature | Dedicated screen and three phrases exist, but no separate consent confirmation, no deletion confirmation, and no independent speaker enable/disable control. | Open |
| AUD-06 | High | Model integrity | Shenava/CAM++ downloads rely on file-size checks, not pinned SHA-256 checksums; progress uses a hard-coded 100 MB estimate. | Open |
| AUD-07 | High | Local LLM | Qwen3 LiteRT-LM download checks only a 300 MB minimum file length; no cryptographic integrity check. | Open |
| AUD-08 | High | Online LLM | Online requests contain only the current user message, not conversation history. | Open |
| AUD-09 | High | Online provider | Previous test returned HTTP 401 `invalid_api_key`; cause remains unverified. | Open |
| AUD-10 | High | Build config | Both root `build.gradle` and `build.gradle.kts` exist with different AGP versions; no Gradle wrapper is tracked. | Open |
| AUD-11 | Medium | Wake phrase | Wake phrase is matched against ASR text rather than a dedicated wake-word model; real reliability/background behavior is untested. | Open |
| AUD-12 | Medium | TTS | Android Persian TTS is used if installed, but voice selection and user-adjustable volume are absent. | Open |
| AUD-13 | Medium | Accessibility | Text click chooses the first partial text match; duplicate/ambiguous targets need rejection rather than first-match behavior. | Open |
| AUD-14 | Medium | Tests/docs | No test source tree is present; README is only 13 bytes; legacy Persian spec conflicts with the master spec. | In progress |

## 4. Current technical facts

- `app/build.gradle`: compileSdk 35, minSdk 24, targetSdk 35, Java/Kotlin target 17, arm64-v8a only, versionCode 230, versionName `2.9.0-bilingual-test`.
- Dependencies: LiteRT-LM Android 0.20.0 and Sherpa-ONNX v2.0.4. No Vosk dependency appears in this module file.
- `AndroidManifest.xml`: microphone foreground service and the app's requested permissions are declared; runtime permission UX and Android/OEM restrictions still require a detailed action-by-action audit.
- Speech ASR candidate: Shenava Rizeh v1.6 streaming Zipformer2 through Sherpa-ONNX.
- Speaker model: 3D-Speaker CAM++ trained on Chinese/English; Persian/Shirazi accuracy is not established.
- Local LLM candidate: Qwen3-0.6B LiteRT-LM.
- Online endpoint: `https://api.hooshi.ai/v1/chat/completions`; default model `gemini/gemini-3.6-flash`; key is encrypted with Android Keystore.
- No Shenava, CAM++, or Qwen model weights are currently tracked in the repository tree.
- The previous main-branch commit triggered GitHub Actions run 253 before the current no-build instruction. That run completed successfully. It is not evidence that the identified runtime requirements pass on the phone.

## 5. Changes already made during this audit

1. **Build automation hold:** commit `edf6ebbb61d1f624b496d0c2b015deb20049820c` removed push-triggered APK builds and added a manual boolean opt-in gate. Do not enable it during this hold.
2. **Master spec:** commit `a8513f85486282a4a1d6479bb84a063698fd7772` corrected the old Vosk-recovery wording and added sections 14.8–14.9.
3. **Legacy spec alignment:** commit `46bafd74f0b48e7717cadcce28aa72ee79da95cf` marked `docs/RANI_PROJECT_SPEC_FA.md` as legacy and corrected its Vosk and build-policy contradictions.

These are documentation/workflow corrections. They do not mean the runtime defects above are fixed.

## 6. Remediation sequence

1. Preserve the no-build hold.
2. Fix service-to-main-chat event delivery, persisted chat history, live partial transcript, and notification privacy.
3. Implement multi-segment turn accumulation and «تموم شد» / explicit end-turn behavior.
4. Decouple ASR from optional speaker recognition; add independent speaker controls and consent/deletion confirmations.
5. Add pinned model metadata and SHA-256 validation; separate ASR and speaker downloads; improve retry/resume/cancel and accurate progress.
6. Fix online context handling and diagnose the provider's 401 without exposing the API key.
7. Resolve Gradle configuration ambiguity and provide a reproducible phone-friendly workflow without running a build.
8. Audit permission gates, action results, ambiguous Accessibility targets, TTS controls, wake-word reliability, and resource use.
9. Add non-build static checks and source tests. Only after all source problems are addressed and the user separately authorizes a build may build/device acceptance begin.

## 7. Acceptance gates

- Every spoken phrase appears on the main chat screen in order; partial text updates in place; one finalized user message is stored; assistant text appears separately.
- A pause does not prematurely execute a command. RANI waits for «تموم شد» or the explicit end-turn control.
- Notification content is status-only and contains no full private transcript or answer by default.
- ASR remains operational with CAM++ absent, disabled, or failing.
- Speaker enrollment requires informed affirmative consent; profile deletion requires confirmation; speaker recognition is independently switchable.
- Every downloaded model is verified against pinned cryptographic metadata before loading.
- Online requests preserve approved conversation context and the 401 failure is diagnosed with evidence.
- All actions are permission-aware, confirmation-gated where consequential, and report only verified outcomes.
- Build and device tests remain **not authorized** until the user lifts the hold.

