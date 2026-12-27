# RANI AI — Master Product & Engineering Specification

> This is the single source of truth for RANI AI requirements, decisions, constraints, implementation status, and development planning. Update this document whenever the user approves a new requirement or a verified implementation changes status. Do not silently drop, reinterpret, or overwrite requirements.

## 1. Project identity and goal

- Project name: RANI AI (رانی)
- Repository: https://github.com/samirani/RANI_AI_NEW
- Android application ID / namespace: `com.rani.ai`
- Primary user/device: Xiaomi POCO F3, Android 13.
- Development workflow: phone-only; user does not have practical access to a laptop/desktop or Android Studio. Prefer GitHub-based editing/build automation and instructions that can be completed on the phone.
- Product goal: a capable Persian voice-first Android assistant that can be called with «سلام رانی», converse naturally, answer general questions, speak responses, and perform permitted phone actions only with the user's informed consent.
- The user calls the assistant «رانی». Persian is the primary interaction language. A Shirazi conversational flavor may be used when appropriate, without sacrificing clarity.

## 2. Non-negotiable product requirements

### 2.1 Wake word and listening
- Desired wake phrase: «سلام رانی».
- After wake-up, the user should be able to continue a conversation without repeating the wake phrase for every sentence.
- Listening / wake-word behavior must be tested on the actual POCO F3, including background behavior and Android battery restrictions.
- Listening state must be explicit and controllable; do not imply always-listening works until verified.
- Microphone use must be visible and governed by Android permissions and current platform restrictions.

### 2.2 Conversation and chat UI
- Recognized user speech must appear in the app's conversation screen, not as the main content of a system notification.
- During speech recognition, the partial transcript should update live in the chat UI.
- When the user finishes speaking, the recognized text becomes a normal user chat message.
- RANI's answer appears as a separate assistant message.
- The system notification is only for service/status information and must not replace the in-app transcript or conversation.
- Support continuous, multi-turn conversation after activation.
- Preserve the conversation flow and avoid duplicate messages when partial recognition is finalized.

### 2.3 Voice output
- RANI should be able to speak its responses in Persian.
- Speech playback has its own independent control, separate from the assistant/service master on/off control.
- The user has expressed a preference for a male voice and louder output; voice choice and volume should be configurable where technically possible.
- Muting speech must not turn off the assistant, wake-word listener, or text responses.
- Text responses should remain available when speech is muted or TTS fails.

### 2.4 Service and manual controls
- Provide one clear master control for starting/stopping the assistant service. A single button changes its appearance/color and clearly reflects actual service state.
- The master assistant/service control is independent from the speech-output mute/unmute control.
- The master control must operate the real service, not merely change UI appearance.
- On restart or failure, UI state must be reconciled with the actual service state.
- The user must be able to manually turn the assistant off and on.

### 2.5 Intelligence / assistant brain
- RANI must do more than speech-to-text: it must interpret intent and answer questions naturally.
- Provide a conversational AI layer for general questions and multi-turn context.
- Plan for hybrid online/offline operation: local capabilities for supported offline tasks and an online AI route when connectivity is available. Do not promise full offline general intelligence unless an actual local model is integrated and tested.
- Clearly handle network loss, API failure, timeouts, and unsupported requests; keep the user informed.
- Do not hard-code every possible user phrase as the only way to interact. Use intent understanding with a safe command/action layer.

### 2.6 Phone control and permissions
- RANI should control the phone to the maximum extent Android legitimately permits and the user explicitly authorizes.
- Each permission or special access must be requested at the relevant point, with a plain Persian explanation of why it is needed and what it enables.
- Never silently enable permissions, bypass Android security, or claim access that the app does not have.
- If Android requires manual activation in Settings (e.g. Accessibility or notification access), guide the user to the correct system screen and wait for their consent.
- Phone actions must be limited to documented Android APIs and granted permissions. Sensitive, destructive, financial, communication, or externally consequential actions should require clear confirmation before execution.
- Provide graceful alternatives when Android version, OEM behavior, or permission policy prevents an action.

## 3. User/device and development constraints

- Primary test device: Xiaomi POCO F3 (M2012K11AG), Android 13.
- The user works from an Android phone only; avoid workflows requiring a PC, Android Studio, local command line, or desktop-only steps unless no phone-based route exists and the limitation is clearly explained.
- The user prefers complete replacement-ready files rather than snippets or line-by-line edits.
- Give short, sequential, phone-friendly instructions and wait for the user's confirmation at checkpoints when a manual action is required.
- The user has previously encountered installation conflicts between APK builds. Preserve package identity and signing continuity; diagnose update/signature conflicts before asking the user to uninstall an existing app. Do not tell the user to delete a working installation without a backup/clear reason.
- Build/install success is not proof of feature correctness. Every feature needs an explicit functional test on the POCO F3.

## 4. Known technical baseline (historical; re-verify against current repository before coding)

The following values were reported during project work and must be checked against the current default branch before relying on them:
- Application ID / namespace: `com.rani.ai`
- Android compile SDK / target SDK: 35
- Minimum SDK: 23 (some earlier project notes mention 24; inspect Gradle before changing)
- Java: 17
- Vosk Android dependency: `0.3.47`
- Existing Java source files previously identified: `MainActivity.java`, `VoiceService.java`, `AudioRecorder.java`, `VoskManager.java`
- Persian resources and Android manifest existed in earlier project inspection.
- Vosk model assets were previously reported incomplete (README-only at that time); verify actual current assets before claiming offline recognition is ready.
- Earlier Gradle constraints noted: JVM max heap 1536m, metaspace 512m, parallel=false, caching=true, AndroidX and non-transitive R enabled.
- GitHub Actions was introduced/planned for building debug APKs. Verify current workflow and most recent run before relying on it.
- A prior successful workflow artifact was named `RANI-AI-APK` and was about 64.3 MB; this is historical and must not be treated as the latest build without checking.
- A previous wake-word implementation/build was reported, but prior reviews also found wake-word behavior and the real service toggle incomplete. Treat both as unverified until tested on device.

## 5. Confirmed UI and interaction decisions

- Main conversation screen is the primary place for user transcript and assistant replies.
- Partial speech transcript updates live in the chat.
- Final recognized speech becomes a user message.
- Assistant response is a distinct message.
- Notifications are status-only.
- One master assistant/service toggle.
- A separate speech-output toggle.
- Master toggle and speech toggle must never be conflated.
- Explain and request permissions in context; user approves each permission explicitly.

## 6. Feature roadmap and acceptance tests

Statuses: **Not verified** means no claim of completion until tested on the target device. Update status only with evidence (build output plus device test where relevant).

### Phase A — Repository and build integrity
- [ ] Inspect current default branch, commit SHA, complete tree, Gradle configuration, manifest, resources, source files, model assets, and Actions workflow.
- [ ] Record exact package ID, signing configuration, SDK levels, dependency versions, and build command.
- [ ] Ensure reproducible GitHub Actions build and downloadable APK artifact.
- [ ] Ensure new APK can update the installed app without package/signature conflict; if signing prevents it, document a safe migration plan before uninstalling.
- Acceptance: clean build succeeds; artifact is retrievable; upgrade/install behavior is tested on POCO F3.

### Phase B — Real service lifecycle and controls
- [ ] Master toggle starts/stops the actual foreground service.
- [ ] UI displays actual service state, including service death/restart.
- [ ] Speech-output toggle independently enables/disables TTS.
- [ ] Service notification is status-only and has correct Android 13+ permission/channel behavior.
- Acceptance: repeatedly start/stop, navigate away, lock screen, reopen app, and verify state and notification on device.

### Phase C — Speech recognition and wake phrase
- [ ] Verify Vosk model files are present, complete, correctly extracted, and loadable.
- [ ] Verify microphone capture and streaming recognition.
- [ ] Verify partial transcript events are delivered to the chat screen in real time.
- [ ] Verify final transcript creates exactly one user message.
- [ ] Implement and test «سلام رانی» wake phrase.
- [ ] After activation, allow multi-turn conversation without repeating wake phrase according to the agreed listening/session policy.
- [ ] Verify behavior under screen-off/background conditions and document Android/OEM limitations.
- Acceptance: Persian speech test on POCO F3; partial text visibly changes in chat; final text is correct enough for intended use; wake phrase activates reliably in supported states.

### Phase D — Chat experience
- [ ] Conversation history and message roles (user/assistant) are distinct.
- [ ] Live partial transcript is visibly differentiated from sent/final user message.
- [ ] Assistant responses appear as separate messages.
- [ ] Handle recognition cancellation, silence, errors, and duplicate callbacks.
- Acceptance: complete several back-to-back voice turns and confirm correct ordering with no notification transcript substitution.

### Phase E — Persian speech output
- [ ] Integrate Android TTS or another legally/technically available Persian-capable engine.
- [ ] Verify installed voice availability on the target device; do not assume Persian voice is installed.
- [ ] Add independent speech mute/unmute and volume/voice settings where supported.
- [ ] Text fallback always works.
- Acceptance: assistant reply is audible in Persian when enabled; mute affects only speech output.

### Phase F — AI conversation brain
- [ ] Define a provider abstraction so the AI backend can be changed without rewriting the chat UI.
- [ ] Integrate a suitable online AI backend only after endpoint, credentials, cost, privacy, and connectivity handling are designed.
- [ ] Maintain multi-turn context appropriately.
- [ ] Add offline fallback for supported local commands and informational functions; distinguish it from online general AI.
- [ ] Never embed private API keys in public source code or APK assets.
- Acceptance: ask varied Persian questions; verify coherent responses, context continuity, offline/network error behavior, and no fabricated action success.

### Phase G — Phone action engine
- [ ] Create an explicit registry of supported actions and required Android permissions.
- [ ] For each action, explain required access in Persian and request user consent.
- [ ] Use Accessibility only for tasks that genuinely require it and only after explicit user activation in Settings.
- [ ] Add confirmation for high-impact actions.
- [ ] Report success only after Android confirms the action; otherwise explain failure.
- Acceptance: test each action individually on POCO F3, with granted and denied permissions.

### Phase H — Reliability, privacy, and release
- [ ] Handle process death, microphone contention, battery optimization, network changes, and permission revocation.
- [ ] Minimize collected/stored data; explain what is processed locally versus sent online.
- [ ] Add clear controls for microphone/service state and data handling.
- [ ] Run regression tests after every change.
- [ ] Produce a release checklist and versioned APK only after acceptance tests pass.

## 7. Development rules — mandatory workflow

1. Read this master specification at the start of every new work session.
2. Inspect the live GitHub repository and latest commit before planning or editing. This document is requirements memory, not proof of current code state.
3. Maintain a clear distinction between:
   - **Requested**: user wants the feature.
   - **Designed**: implementation approach agreed.
   - **Implemented**: code exists.
   - **Built**: build succeeded.
   - **Device-tested**: tested on POCO F3.
   - **Accepted**: behavior meets the user's requirement.
4. Never label a feature complete based only on code presence or APK build success.
5. Before modifying code, identify impacted existing features and regression risks.
6. Do not remove, weaken, or change an approved requirement without asking the user.
7. Provide complete replacement-ready files when code edits are needed, not isolated snippets, unless the user explicitly asks for a snippet.
8. Keep changes small, coherent, and testable. Avoid unrelated refactors.
9. After each implementation, report exact files changed, commit/build result, artifact location, and the precise device test the user should perform.
10. Update this document whenever a requirement, decision, status, known issue, or next step changes.
11. If the context or repository does not establish a fact, mark it **Unknown / needs verification** instead of guessing.
12. Do not repeatedly ask the user to restate requirements already recorded here.

## 8. Change log

### 2026-12-27 — Initial consolidated master specification
- Consolidated requirements and workflow rules from prior RANI AI discussions and available project context.
- Explicitly separated requirements from verified implementation status.
- Added roadmap and acceptance criteria to prevent loss of requirements across chat sessions.
- Current repository commit and exact implementation status: **must be re-verified from GitHub before next code change**.

## 9. New requirement intake template

For every new request, record:
- Date:
- User's exact request:
- Interpretation / expected behavior:
- UI impact:
- Permissions / privacy impact:
- Dependencies:
- Existing features affected:
- Acceptance test on POCO F3:
- Status: Requested / Designed / Implemented / Built / Device-tested / Accepted.

---
**Standing rule:** This file is the canonical requirements record. The current repository code and device tests determine implementation truth. Both must be checked before every development decision.
