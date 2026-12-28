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
- Historical speech-recognition implementation included Vosk `0.3.47` and `VoskManager.java`; this is legacy information only, not an approved target dependency.
- Existing Java source files previously identified include `MainActivity.java`, `VoiceService.java`, and `AudioRecorder.java`; inspect the live tree to identify and retire all Vosk-specific classes, imports, dependencies, assets, initialization paths, and documentation.
- Persian resources and Android manifest existed in earlier project inspection.
- **Vosk is explicitly rejected as the target speech engine and must not be restored or retained in the final architecture.**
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
- [x] Current main-branch source audit found no active Vosk dependency, manager class, model asset, ZIP part, or extraction workflow. [ ] Fresh clean build and POCO F3 speech regression test remain required before the Vosk-removal acceptance gate is fully closed.
- [ ] Integrate the selected Sherpa-ONNX runtime with the selected Persian ASR model (preferred candidate: Shenava Rizeh v1.6); verify model/runtime compatibility and required companion files.
- [ ] Benchmark the previously discussed Nava Nano v1 Q8 candidate against Shenava Rizeh v1.6 on accuracy, latency, memory, licensing, and POCO F3 compatibility before locking the final model. Do not bundle both by default.
- [ ] Verify microphone capture and streaming recognition through the replacement engine.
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


## 10. User feedback: current assistant feels limited (2026-12-27)

The user reports that the installed app feels very weak and in practice only performs a small number of simple commands (examples: flashlight on/off, opening Messages or WhatsApp). This is a product-level gap, not an acceptable final result.

### Required product direction
- RANI must not be merely a collection of hard-coded phrase matches or an app launcher.
- The user should be able to speak naturally in Persian, describe goals in their own words, ask general questions, ask follow-up questions, and request multi-step help.
- RANI must interpret intent and select from a broad, extensible set of safe phone capabilities, rather than requiring exact prewritten command phrases.
- The AI reasoning layer and the phone-action layer must be connected through a structured, validated tool/action interface. The language model must not directly execute arbitrary code or bypass Android permission boundaries.
- Expand supported phone tasks incrementally (settings, volume, alarms/timers, contacts, calls/messages with confirmation, notifications, app navigation, accessibility-assisted UI interaction where permitted, calendar, files, and other feasible Android APIs).
- For actions that Android cannot perform silently or that are sensitive/destructive, explain the limitation and ask for confirmation or guide the user through the system UI.
- When a task is not supported, RANI should explain what is missing and offer a useful next step; it must not simply answer «نمی‌توانم» without context.
- Preserve all existing wake-word, live in-app transcript, separate assistant reply, separate service and speech controls, explicit permission, and POCO F3 requirements.

### Repository audit observations on 2026-12-27 (code inspection only; not device verification)
- The repository contains `OfflineBrain.java`, `LocalLanguageEngine.kt`, `OpenRouterClient.java`, `SmartCommandEngine.java`, `CommandExecutor.java`, `DeviceActions.java`, and `RaniAccessibilityService.java`. Their presence does not prove that the full assistant experience works.
- `OfflineBrain.respond()` routes commands first through `CommandExecutor.execute()`, then through a small set of deterministic conversational/knowledge responses, then to `OpenRouterClient.respond()`, then to `LocalLanguageEngine.respond()`.
- The online brain is optional and requires both a saved API key and the `online_brain_enabled` setting. If it is not configured/enabled or the request fails, RANI falls back to the local language model.
- The local language model is separately downloadable (the UI describes it as approximately 329 MB). If it is not downloaded/loaded and no online brain is available, open-ended requests reach the generic failure response.
- The deterministic command engine normalizes colloquial phrases, while `CommandExecutor` and `DeviceActions` implement a finite set of device operations. This architecture explains why the user can experience the app as a small set of fixed commands even though several AI-related classes exist.
- `VoiceService.handleCommand()` currently calls `OfflineBrain.respond()`; therefore the voice path depends on the above routing and configuration.
- Exact current device configuration (whether online key is configured/enabled, local model downloaded, permissions granted, and which actions work on POCO F3) is **Unknown / must be checked with the user or device tests**. Do not assume these are configured.

### Mandatory next engineering task
Perform a focused audit and redesign plan before adding more isolated phrases:
1. Trace the full request path from microphone final transcript through `VoiceService`, `OfflineBrain`, online/local model selection, structured decision parsing, and action execution.
2. Verify whether the user's current installation has the local language model downloaded and whether the online brain is configured/enabled; explain the actual state in plain Persian.
3. Identify why natural-language requests fail, including model prompt/output schema, network/API availability, model loading, routing order, and action registry coverage.
4. Design a robust intent/tool architecture: model returns typed structured intents/actions; validate arguments and permissions; request confirmation when needed; execute through a safe action registry; return truthful execution results to the model for user-facing completion.
5. Keep general conversation separate from device-action execution. Never interpret a plain conversational answer as an executable action.
6. Build a capability matrix with each action marked Requested / Implemented / Build-tested / POCO-F3-tested / Accepted.
7. Test realistic Persian utterances with different wording, colloquialisms, ASR errors, follow-up context, and multi-step tasks.
8. Do not claim RANI is advanced merely because an LLM client or local model class exists. The user must experience reliable natural-language reasoning and useful action coverage.

**Acceptance standard:** RANI should understand varied natural Persian requests and either complete the supported task safely, ask one relevant clarification/confirmation, or clearly explain the specific limitation. A handful of exact phrase triggers is not sufficient.


## 11. Additional user report: repeated generic refusal and discoverability (2026-12-27)

The user reports that when asking RANI to do things, it frequently replies «نمی‌تونم» / «نمی‌توانم». The user is unsure whether RANI supports only a few actions or whether they do not know the right way to phrase requests. Treat this as a usability and core-functionality defect; do not blame the user's phrasing.

Requirements:
- RANI must accept ordinary, varied Persian phrasing and common colloquial expressions; the user should not need to memorize exact command syntax.
- RANI must expose a truthful, organized capability/help screen grouped by categories, with example phrases and clear labels for actions that require permissions, confirmation, internet, or manual system interaction.
- Replace generic «نمی‌توانم» failures with actionable explanations: identify whether the blocker is missing model, disabled online brain, missing API configuration, network/API failure, missing Android permission, unsupported Android operation, ambiguous request, or an unimplemented feature.
- When ambiguous, ask one concise clarification instead of refusing.
- For unsupported requests, explain what part is unsupported and whether RANI can open the relevant app/settings screen as an alternative.
- Add a diagnostics screen/status report showing online brain enabled/configured, local model present/loadable, network reachability, and relevant permissions (without exposing API secrets).
- Test a Persian request suite with multiple paraphrases per task; verify the same intent is understood even when wording differs.
- User-facing documentation must make clear what RANI can do now versus what is planned; never advertise unimplemented actions as current capabilities.

Next diagnostic question for the user: determine whether the generic refusal also occurs for ordinary knowledge/conversation questions (e.g. «چرا آسمان آبیه؟») or mainly for device-control requests. This helps isolate the AI response path from the action execution path.


## 12. Online API activation failure — code inspection finding (2026-12-27)

Current source inspection confirms the online settings UI and active online request path are specifically wired to Hooshi:
- OpenRouterClient posts to the fixed endpoint https://api.hooshi.ai/v1/chat/completions.
- The UI labels the expected key as hk- and defaults to model gemini/gemini-3.6-flash.
- OpenRouterClient.saveApiKey() stores an encrypted key in rani_settings using Android Keystore; online enablement is a separate preference (online_brain_enabled).
- The active OfflineBrain.respond() calls OpenRouterClient.respond(), which returns null when online mode is disabled or no encrypted key is found.
- A separate legacy AiClient implementation exists and uses different preference keys (api_key, api_endpoint, api_model) and a different default endpoint/model. Do not assume settings entered in the current Hooshi UI configure this legacy client, or vice versa.
- The current online UI permits toggling online mode after key presence is detected; it does not require a successful connection test first. Thus key saved and provider connection verified are different states.
- The actual failure cause remains unknown until the user supplies the exact non-secret error text shown by آزمایش اتصال هوشی. Never request or expose the API key itself.

Next step:
1. Ask user to run آزمایش اتصال هوشی and share only the exact error text or a screenshot with the key field hidden.
2. Identify whether the supplied key is genuinely a Hooshi hk- key and whether the model ID is valid for that account.
3. Diagnose HTTP status / network / TLS / provider response before changing code.
4. Then unify or clearly separate provider configuration; do not silently leave two confusing API configuration systems.

## 13. User speaking turn-taking and voice sample consent (2026-12-27)

### Conversation turn-taking — required behavior
- RANI must not interrupt the user or prematurely treat a pause, a short phrase, or an intermediate message as the end of the user's complete thought.
- Provide a user-controlled speaking/listening turn in which the user can continue speaking naturally and send multiple consecutive speech segments/messages as one continuous statement.
- While the user is in the middle of that turn, keep collecting/recognizing the speech and do not generate the substantive assistant reply yet.
- End the user's turn only when the user explicitly signals completion (the agreed Persian phrase is «تموم شد») or uses a clearly presented end-of-turn control. Do not infer completion solely from a brief silence unless the user has explicitly selected an automatic silence timeout.
- After the end-of-turn signal, combine the segments in their original order, process the complete statement as one user turn, and then provide one coherent response.
- Show the ongoing/partial recognized text in the app conversation UI, consistent with the live-transcript requirements in section 2.2. Do not put the transcript in the system notification.
- The user must be able to cancel, correct, or discard the captured turn before submission. Clearly indicate when RANI is listening and when it is waiting for the user to finish.
- This behavior must be implemented and tested in RANI AI on the Xiaomi POCO F3; it is not enough for the chat assistant to promise this behavior in conversation.

### Voice sample / speaker signature — consent and definition required
- The user has also expressed that their voice should be heard/captured as a voice «امضا». The exact intended meaning is **not yet defined**: it may mean a temporary voice sample for speaker recognition, a reusable voice profile, or simply retaining the current spoken turn until the user finishes.
- Do not silently record continuously, create a speaker/voiceprint profile, or retain raw audio for future use.
- Before implementing any persistent voice sample or speaker-recognition feature, explain in Persian exactly what audio is captured, whether raw audio or only derived speaker features are stored, where it is stored, how it is used, and how the user can disable and delete/reset it.
- Obtain the user's explicit, informed consent before creating or retaining a reusable voice sample/profile. Consent to ordinary microphone use or speech recognition is not consent to persistent voiceprint storage.
- Prefer temporary in-memory buffering for the current speaking turn and discard raw audio after transcription/processing unless the user separately approves a clearly described retention feature.
- Provide separate controls for microphone/listening, end-of-turn, and any optional voice-profile feature. Never make voice-profile enrollment mandatory for ordinary RANI use.

### Acceptance tests
- Speak a thought across several pauses and consecutive segments; RANI must wait until «تموم شد» or the end-turn control is used.
- Verify that no premature assistant response is produced during the user's turn.
- Verify that all segments are combined in the correct order and result in one user message and one assistant response.
- Verify that the user can cancel/discard the turn and that no unwanted persistent audio is retained.
- Test on POCO F3 / Android 13, including screen-off/background constraints where supported, and document any platform limitation.
- Persistent speaker recognition or voice-profile storage remains **Not authorized / not specified** until the user clarifies the intended «امضا» behavior and explicitly consents.

Status: turn-taking requirement **Requested**; voice-profile meaning **Needs clarification**; persistent voice retention **Not authorized**.

### Diagnostic result update — HTTP 401 invalid_api_key (2026-12-27)
- The user ran the Hooshi connection test and provided this response: HTTP 401 with error type/code `invalid_api_key`; server message states that the key is missing or invalid and expects an `hk-…` key.
- This confirms that the request reached the Hooshi endpoint and authentication was rejected. It does **not** establish whether the key is absent, malformed, revoked, copied incorrectly, from another provider, or otherwise unauthorized for this endpoint.
- Current diagnosis: provider authentication failure, not evidence of a Vosk / speech-recognition failure. Do not change the speech-recognition implementation based on this error.
- Safe next steps: ask the user to verify in the Hooshi account/dashboard that the key is an active Hooshi API key; confirm it begins with `hk-`; re-enter it carefully in the app without leading/trailing spaces; save and rerun the connection test. Never ask the user to paste the full key into chat, screenshots, logs, or the public repository.
- If a valid active `hk-` key still returns 401, investigate the Hooshi account's key status/permissions and the app's key persistence/header construction. Keep the actual secret redacted in all diagnostics.
- Status: HTTP failure identified as **authentication rejection**; exact underlying reason for key rejection remains **Unknown / needs verification**.



## 14. Mandatory recovery of deleted project files and delivery of a powerful complete engine (user-approved requirement, 2026-12-28)

The user explicitly requires that **all deleted project files be restored** and that the delivered RANI AI be a genuinely powerful, fully functioning assistant engine—not a reduced build that merely installs or contains a few basic commands.

### 14.1 Full deleted-file recovery — mandatory
- Audit the complete Git history and compare the current repository tree against the last known-good project state(s), especially the earlier approximately 200 MB package/project version referenced by the user.
- Identify every deleted, omitted, replaced, or unintentionally excluded project file and asset. Produce a path-by-path recovery inventory with its historical source/commit and current status.
- Restore all deleted or missing project-owned source files, Kotlin/Java classes, Android resources, manifests, Gradle/configuration files, workflows, documentation, model assets, tokenizer/vocabulary files, model metadata, and other runtime assets that belonged to the approved project.
- Specifically investigate and restore, where present in project history and required by the approved architecture, the complete Persian Sherpa-ONNX ASR assets (including Shenava ONNX files and all companion files such as `tokens.txt`), optional CAM++ speaker-model assets, and every archive/member needed to reconstruct them. **Vosk assets are explicitly excluded and must not be restored**, as clarified in section 14.5. Verify nested archives and extracted directory structure; do not assume a directory or its contents are complete merely because a placeholder/README exists.
- Do not silently omit files because they increase APK size. Do not replace a required model with a stub, placeholder, empty directory, or undocumented download expectation.
- Distinguish project-owned runtime/source assets from generated build outputs, caches, temporary files, and secrets. Do not restore caches/build products or expose credentials merely to inflate the package.
- If a historical file is incompatible, unsafe, licensed in a way that prevents redistribution, or genuinely obsolete, record the exact path and reason and propose a compatible replacement. Do not silently discard it; obtain user approval before treating an approved capability or required asset as permanently removed.
- Preserve repository history and current work. Restore from verified commits/branches/tags or known-good artifacts; do not overwrite newer valid work blindly.

### 14.2 APK size and asset-integrity gate
- The historical package-size concern has now been accounted for by release/tag and Git-tree comparison; see section 14.10. The earlier approximately 200 MB recollection corresponds to older large releases (build154/build163 were about 284.1 MB).
- build163 to build164 fell from about 284.1 MB to 121.8 MB because the only source change was the ARM64-only ABI filter in `app/build.gradle`; this was native ABI packaging, not evidence that the Persian speech model was deleted.
- build237 was about 121.9 MB. build243 fell to about 60.2 MB when Vosk manager/dependency/model assets and Vosk extraction files were intentionally removed, as explicitly required by section 14.5. build253 remained about 60.2 MB.
- The current APK does not bundle Shenava, CAM++, or Qwen3 weights. Shenava ASR and Qwen3 are runtime downloads; CAM++ is a separate optional download. A runtime download is not considered verified until checksum, storage, load, interruption, and real-device tests pass.
- Keep a before/after inventory of APK contents and repository assets, including file paths, sizes, model identifiers, and checksums where practical.
- APK size alone is not a quality metric. Do not optimize package size by removing required functionality or assets. Do not restore Vosk to make the APK larger.
- No release/build may be called complete while required assets are missing, corrupt, unloadable, or unaccounted for. Any intentional asset relocation or delivery-mode change requires documentation and user approval.

### 14.3 Powerful, complete RANI engine — required product outcome
- Deliver a coherent engine combining reliable Persian speech recognition, natural Persian language understanding, contextual multi-turn conversation, high-quality Persian speech output, and a safe Android action/tool execution layer.
- Support both colloquial and standard Persian, varied wording, common ASR mistakes, follow-up context, and multi-step requests; do not depend on a small list of exact hard-coded phrases.
- Provide a robust hybrid online/offline architecture: online AI when configured and reachable; capable local models and local commands when offline. Clearly disclose which capabilities require internet or model downloads. Do not claim offline general intelligence unless demonstrated with a real integrated local model.
- Integrate and verify all selected speech, language, and speaker-related models end-to-end. Verify model compatibility, runtime dependencies, loading, memory use, latency, CPU/battery impact, and behavior on the target POCO F3 / Android 13.
- Use structured intent/tool calls and a validated action registry. Enforce Android permissions, user consent, confirmation for consequential actions, and truthful execution results. Never allow model output to bypass Android security or directly execute arbitrary code.
- Include diagnostics that show model availability/load state, online provider configuration/connection state without revealing secrets, network status, and relevant permissions. Explain failures by their actual cause rather than returning a generic refusal.
- Preserve all previously approved requirements: «سلام رانی» wake phrase, continuous multi-turn conversation, live transcript in the app chat, separate user/assistant messages, explicit end-of-turn behavior («تموم شد» or a visible control), independent service and speech controls, user-approved permissions, and phone-only development/test workflow.
- Optimize for real usefulness and reliability on the user's actual device, not feature-count claims or a successful APK build alone.

### 14.4 Mandatory recovery and release acceptance checklist
- [ ] Inspect all relevant historical commits/tags and identify the last known-good approximately 200 MB version/artifact.
- [ ] Produce a complete deleted/missing-file comparison against current HEAD.
- [ ] Restore every recoverable deleted project file and asset; document any exception with path, reason, and user approval.
- [ ] Verify every restored archive and nested archive is extracted to the correct destination and every required model has all companion files.
- [ ] Verify model checksums/integrity, runtime compatibility, successful loading, and actual inference.
- [ ] Compare old and new APK contents and account for the full size difference.
- [ ] Trace and test the complete audio-to-response-to-action pipeline, not isolated classes.
- [ ] Test varied Persian speech, colloquial paraphrases, follow-up turns, multi-step requests, network loss, invalid API credentials, missing permissions, and model-load failures.
- [ ] Run regression tests for wake phrase, live chat transcript, end-of-turn handling, TTS, service controls, and phone actions.
- [ ] Build and install/update on POCO F3; test actual features on-device and record results.
- [ ] Deliver the APK only with a clear inventory, known limitations, test evidence, and exact artifact/commit reference.

**Release-blocking rule:** A smaller APK, successful compilation, or presence of AI-related class names is not evidence of a complete engine. The release is not accepted until the missing-file audit is closed, all required assets are restored or explicitly approved for replacement, and the end-to-end acceptance tests pass on the target device.

**User's explicit priority:** Restore all deleted files and deliver a genuinely powerful, complete, reliable RANI AI engine. Do not trade away existing capabilities for a smaller APK or a superficial build success.

### 14.5 Explicit speech-engine decision: remove Vosk completely (user clarification, 2026-12-28)

- The user explicitly confirms that Vosk must be removed completely from RANI AI and replaced by the stronger speech-recognition architecture previously proposed. This supersedes any older roadmap or recovery wording that suggests restoring Vosk.
- Target architecture for implementation and validation:
  - **Sherpa-ONNX** as the on-device inference/runtime layer.
  - **Shenava Rizeh v1.6** as the preferred Persian speech-to-text (ASR) model candidate, subject to verifying the exact model files, license, runtime compatibility, and real inference on POCO F3 / Android 13.
  - **Nava Nano v1 Q8** was discussed as an earlier alternative candidate. Benchmark it against the preferred candidate if the actual repository assets and model documentation are available; do not silently combine or package both.
  - Speaker identification/voiceprint models such as ECAPA-TDNN are separate optional capabilities, not substitutes for ASR, and must not be added or persistently used without a separately explained design and the user's explicit consent.
- Remove Vosk end-to-end: Gradle dependencies, `VoskManager` and any Vosk-only classes, imports, model directories/archives, initialization code, service wiring, build configuration, tests, and documentation references that describe Vosk as active or required. Search the complete repository and Git history to find all references and call sites before making code changes.
- Before deleting or replacing code, map every Vosk call site to its Sherpa-ONNX replacement and preserve all existing approved behavior: wake phrase/session flow, live partial transcript updates, final transcript delivery, cancellation, and the «تموم شد» end-of-turn behavior.
- Do not restore Vosk assets during the deleted-file recovery audit. Restore other deleted project files and assets according to section 14.1, while treating Vosk-specific files as intentionally excluded by this explicit user decision.
- Do not claim Vosk has already been removed until a repository diff confirms there are no active Vosk dependencies, imports, classes, assets, or runtime references and a clean build plus POCO F3 speech-recognition test verifies the replacement.
- Acceptance: repository-wide Vosk search has no active implementation references; Sherpa-ONNX loads the selected Persian ASR model; partial and final Persian transcripts work in the app; wake/session and turn-ending behavior pass regression tests on POCO F3.


**Verified repository status update (2026-12-28, source inspection only):** The current main branch has no active Vosk dependency, manager, model assets, ZIP parts, or extraction workflow. The 31 file blobs absent from the historical baseline comparison are all Vosk-specific and are intentionally excluded. The build-size history is accounted for in section 14.10. Do not restore Vosk. This repository/source check is not a clean-build or POCO F3 runtime test.


### 14.6 Dedicated voice recognition and voice-signature setup area (user-approved requirement, 2026-12-28)

- The app must contain a clearly separate, dedicated screen/section named **«تشخیص صدا و امضای صوتی»**. It must not be hidden inside general settings or mixed into ordinary speech-recognition controls.
- Explain the distinction on that screen:
  - **Speech recognition (ASR):** converts what the user says into text and is powered by Sherpa-ONNX + the selected Persian Shenava model.
  - **Speaker recognition / voice signature:** checks whether the speaker resembles the voice profile the user explicitly enrolled. This is separate from ASR and is not reliable proof of identity or liveness.
- Provide a guided enrollment flow with exactly these three prepared Persian sentences, shown one at a time in large readable text for the user to read aloud:
  1. «سلام رانی، امروز می‌خوام صدای خودم رو برای شناسایی ثبت کنم.»
  2. «وقتی هوا آرامه، صدای من رو واضح و طبیعی می‌شنوی.»
  3. «من صاحب این گوشی هستم و اجازه می‌دم رانی صدای من رو تشخیص بده.»
- Show clear progress (sentence 1/3, 2/3, 3/3), recording/listening state, sample quality feedback, retry for the current sentence, cancel, and restart. Do not mark a sample accepted unless a valid speaker embedding is produced and passes quality checks.
- Before first enrollment, explain what is processed, what is stored, where it is stored, how it is used, and how to delete it. Obtain explicit affirmative consent before recording or saving a persistent voice profile. No automatic enrollment and no enrollment merely because the user starts ordinary voice chat.
- Process audio locally where technically possible. Store only the minimum necessary speaker representation in app-private storage; do not retain raw enrollment recordings unless a separate explicit consent and documented need exist. Provide a visible **«حذف امضای صوتی»** action and confirm before deletion.
- Make it clear that speaker matching can be fooled by replayed or synthesized audio and must never be the sole authorization for sensitive actions such as payments, account changes, sending messages, or deleting data. Those actions still require the appropriate Android permission and explicit confirmation.
- Keep the speaker-profile feature independently switchable from speech recognition. If no voice signature is enrolled, ordinary speech recognition and assistant use must continue normally; do not block RANI because speaker enrollment is incomplete.
- Acceptance tests: the screen is reachable; all three exact sentences appear in order; progress/retry/cancel/restart work; consent is required; the saved profile survives app restart; deletion works; no raw audio is retained by default; and ordinary ASR works when speaker recognition is disabled or not enrolled.
- Existing enrollment code and UI must be audited against this specification. Do not claim this requirement is fully implemented until the screen, consent flow, storage, deletion, and on-device tests are verified.


**Source implementation status (2026-12-28):** A dedicated `VoiceEnrollmentActivity` now provides the three exact phrases, explicit consent, separate optional CAM++ download, an independent speaker-recognition toggle, and confirmed deletion. Speaker embeddings are stored encrypted with Android Keystore AES-GCM; partial enrollment sums remain in memory only, and legacy plaintext profiles are migrated where possible. If the speaker gate is enabled but the profile/model is unavailable, commands fail closed. These changes have not been compiled or tested on the target phone. CAM++ remains a provisional Chinese/English model and the similarity threshold is not calibrated for Persian/Shirazi speech.


### 14.7 Main chat screen is the authoritative conversation display — mandatory correction (user reiteration, 2026-12-28)

The user reiterates that **everything they say to RANI must be visible in the app's main chat screen**, not merely in the Android notification shade. This has been requested repeatedly and is a high-priority functional requirement. Treat any implementation that only updates notifications as a failure.

**Confirmed source-audit gap at the time this requirement was added:**
- `MainActivity.java` builds a chat UI and has an `addMessage(...)` path, but the inspected activity has no visible broadcast receiver or other event bridge receiving live speech updates from `VoiceService`.
- `VoiceService.java` currently writes recognized pre-wake speech, listening state, and other speech/status text into the foreground notification via `updateNotification(...)`.
- The service processes a final command and sends the assistant's spoken answer to the notification, but the inspected flow does not deliver the user's recognized speech and assistant response as chat messages to the main activity.
- Therefore, the current repository behavior does not satisfy the user's requested main-screen conversation experience. A chat screen existing in the app is not sufficient.

**Required behavior:**
1. While the app is in the foreground, show a live, updating partial-transcript bubble/row on the main chat screen as the user speaks. Update the same in-progress item rather than creating a new message for every partial ASR result.
2. When speech pauses and resumes within one user turn, retain and append recognized segments in their original order. Do not lose earlier words or replace the whole turn with only the latest partial result.
3. When the user says «تموم شد» or taps the explicit end-of-turn control, finalize the accumulated transcript as one user chat message. If the turn-taking implementation determines that a pause is not the end of the turn, keep the draft visible and continue collecting.
4. Display RANI's final textual answer as a separate assistant chat message in the same main conversation, whether TTS is enabled or disabled. Text delivery must not depend on audio playback succeeding.
5. Keep the chat scrolled to the newest relevant item without disrupting the user's ability to scroll back. Clearly distinguish partial/draft speech from finalized user messages and assistant replies.
6. Use a reliable, package-scoped service-to-activity event/state bridge. The UI must receive updates when the activity is already open and recover the latest pending/final conversation state when the activity returns from background or is recreated. Do not rely on notification text as the data transport or chat history.
7. The foreground notification is status-only: service on/off, listening/processing state, model/error state, and a concise status. It must not be the only place where recognized user speech or RANI's answer appears. Do not put full private conversation content into notifications by default.
8. Preserve conversation ordering and avoid duplicate messages when service callbacks, activity recreation, or repeated broadcasts occur. Persist finalized chat messages locally using an appropriate app-private store; partial draft text may be transient unless needed to recover an in-progress turn.
9. Keep typed messages and voice messages in the same main chat history with clear speaker attribution. Do not silently discard a transcript because the screen was not open at the instant it was recognized.
10. Add diagnostics/logging that distinguish ASR partial, ASR final, user-message delivery, assistant-message delivery, and notification status updates.

**Implementation and acceptance gate:**
- Trace every speech event from `HybridSpeechManager.processAudio()` through `VoiceService` to the main chat UI.
- Implement and test live partial updates, multi-segment accumulation, final user-message creation, assistant-message delivery, app background/foreground recovery, activity recreation, notification privacy, and duplicate prevention.
- Test with the app visibly open on the target POCO F3 / Android 13: speak several phrases with pauses, confirm every recognized phrase appears on the main screen in order, say «تموم شد», and confirm one complete user bubble plus a separate assistant reply appear.
- Repeat with TTS muted, with the app backgrounded then reopened, and after activity recreation.
- A notification-only transcript, a transcript visible only in logs, or a chat UI that does not receive service events is an explicit test failure.
- Do not claim completion until the updated APK is installed and these tests pass on the user's phone.

**Priority:** This is a core conversation requirement, not a cosmetic enhancement. The main chat screen—not the notification shade—is the authoritative user-facing record of the conversation.


**Source implementation status (2026-12-28):** The current source now contains `ChatMessageStore`, package-scoped service/activity broadcasts, live partial transcript display, persistent user/assistant chat bubbles, multi-segment accumulation, a visible «تموم شد» control, wake-phrase remainder preservation, notification-only status, and scroll-position preservation. A diagnostics screen is also present. The previous notification-only delivery gap has been addressed in source, but this remains unverified until a later authorized build and POCO F3 acceptance test pass. Do not describe it as completed/validated yet.


### 14.8 Explicit no-build hold until audit and remediation are complete (user instruction, 2026-12-28)

- The user explicitly requires that **no APK, app package, or other installable program be built** until the identified project problems have been corrected and reviewed.
- While this hold is active, do not run Gradle assemble/package tasks, do not dispatch or rerun GitHub Actions build workflows, do not create or publish APK artifacts/releases, and do not ask the user to install a new build.
- Disable automatic push-triggered builds. The current workflow job is hard-disabled with `if: ${{ false }}`; even a manual dispatch cannot create an APK while this condition remains.
- Continue repository inspection, source edits, documentation corrections, static reasoning/review, historical tree comparisons, and non-build checks only.
- Build approval is a separate later decision. It does not imply that device acceptance has passed; POCO F3 / Android 13 testing is still required after the user authorizes a build.
- Future builds must use a persistent signing key and must fail if it is unavailable; a disposable GitHub debug key is not acceptable for update installs.
- **Current hold implementation:** the earlier manual boolean gate was superseded by the hard-false job condition. Do not change the condition or run build/package tasks during this hold.

### 14.9 Initial repository audit findings (2026-12-28; source inspection, no build)

**Repository and historical recovery**
- Current baseline after the build-hold change is `edf6ebbb61d1f624b496d0c2b015deb20049820c`; the preceding source/spec snapshot was `9b90ab3c11d53902913ba7a5893a927555622d2e`.
- The current recursive Git tree contains 57 paths (41 file blobs). The comparison against historical commit `0c7f50c5ec0c5137621099ce5e26a394dd66b673` found 26 removed file paths. Every removed path is Vosk-related: VoskManager, Vosk model files/archives, or the Vosk extraction workflow. This removal is intentional and required by section 14.5; do not restore these files.
- That historical tree comparison did not identify other deleted source/configuration/documentation files. It does not prove that no files were lost before the selected historical baseline; continue inspecting the full available Git history and any user-held earlier archive/package if one is supplied.
- No Shenava ONNX model weights or Qwen LiteRT-LM weights are tracked in the current tree or in the inspected historical baseline. The current design downloads them at runtime; validate the download source, exact file set, license, checksums, and load path rather than treating missing repository binaries as deleted Vosk assets.
- Current repository root has no `gradlew` or `gradle/wrapper`. CI installs a Gradle distribution directly. Root `build.gradle` and `build.gradle.kts` coexist and specify different Android Gradle Plugin versions; the effective configuration must be resolved and one canonical root build configuration retained.
- Current tree contains no unit or instrumentation test source tree. README is only 13 bytes and is not an adequate setup/architecture guide.

**Confirmed source-level defects / requirement gaps**
1. **Main chat delivery:** `MainActivity` has a chat view but no service-event receiver for live speech, no persisted conversation history, and no explicit end-of-turn control. `VoiceService` puts recognized speech and assistant responses into notification text. This fails sections 2.2, 5, 13, and 14.7.
2. **Turn-taking:** `VoiceService` uses a 1.1-second silence timeout and handles the first ASR endpoint as a complete command. There is no multi-segment accumulation until «تموم شد» and no UI end-turn action. This fails section 13.
3. **Speaker model coupling:** `HybridSpeechManager.isModelDownloaded()` requires the CAM++ file; `loadModel()` always constructs the speaker extractor; `processAudio()` returns no ASR result if speaker extractor/stream is absent. Thus optional speaker recognition can prevent ordinary ASR from working. This conflicts with section 14.5/14.6.
4. **Speaker consent and control:** a dedicated `VoiceEnrollmentActivity` and three fixed phrases exist, but the inspected screen has no separate explicit consent confirmation before enrollment, the delete button clears the profile without a confirmation step, and there is no independent speaker-recognition enable/disable control. `VoiceService` gates commands whenever a profile exists. The hard-coded CAM++ cosine threshold (0.50) is uncalibrated and not strong authentication.
5. **Speech-model download integrity:** Shenava and CAM++ files are downloaded without published checksum verification; model completeness is determined mainly by file-size thresholds. The progress total is hard-coded to 100 MB. Downloads have no user-visible cancellation or robust resume. CAM++ is incorrectly bundled into the mandatory ASR download set.
6. **Local language model integrity:** Qwen3-0.6B LiteRT-LM is downloaded to app-private storage and checked by a minimum 300 MB length only; no cryptographic checksum/signature validation is present. No downloaded model weights are in the repository. Real model load/inference and POCO F3 resource use remain unverified.
7. **Online brain:** `OpenRouterClient` sends only the current user message plus a fixed system prompt; it does not send multi-turn chat history. The previously observed Hooshi HTTP 401 `invalid_api_key` remains unresolved; do not assume the credential or provider configuration is correct.
8. **Build configuration:** app module currently specifies compileSdk 35, minSdk 24, targetSdk 35, Java/Kotlin target 17, arm64-v8a only, versionCode 230/versionName 2.9.0-bilingual-test. Root plugin declarations conflict (Groovy file vs Kotlin DSL file); wrapper files are absent. No build was run as part of this audit.
9. **Speech output:** Android TTS is used with Persian locale when available; the code uses fixed speech rate/pitch/volume and does not provide the requested voice/volume selection controls. Persian voice availability is device-dependent.
10. **Wake phrase:** «سلام رانی» is detected from ASR transcript text, not from a dedicated wake-word model. Reliability, false activations, battery use, and background behavior remain unverified on POCO F3.
11. **Permissions and action safety:** many actions are routed through `CommandExecutor`, `DeviceActions`, and Accessibility. A full action-by-action permission/confirmation audit and ambiguous-target test remains open. Accessibility text matching currently selects the first partial text match; ambiguous duplicate labels need safer handling.
12. **Documentation drift:** `docs/RANI_PROJECT_SPEC_FA.md` still describes Vosk as active and contains older behavior that conflicts with the master specification. The master document's original section 14.1 also contained a Vosk restore phrase; it is corrected in this revision.

**Initial remediation order**
- Keep the build hold active.
- Correct all documentation contradictions and maintain a single source of truth.
- Resolve Gradle configuration ambiguity and restore a reproducible phone-friendly build setup without invoking it.
- Decouple Sherpa ASR from optional speaker recognition and validate each model's metadata/checksums/download lifecycle.
- Implement the main-chat event/history bridge and full «تموم شد» multi-segment turn-taking, including explicit end-turn control.
- Add explicit speaker consent, independent speaker toggle, deletion confirmation, and disable speaker gating by default unless the user opts in.
- Fix online conversation context and diagnose the Hooshi 401 with provider documentation and a safe test that never exposes the API key.
- Audit every phone action, permission, confirmation gate, error path, and Accessibility ambiguity.
- Add source-level automated tests and static checks; only after the user later authorizes a build should build/device acceptance proceed.

**Status rule:** These are audit findings, not claims that the fixes are already implemented. Track each issue as open/in progress/fixed with exact commit and evidence. No APK/build artifact is authorized during this hold.


**Status correction (2026-12-28):** This section records the initial audit snapshot only. Its preliminary tree counts and findings about the legacy Persian spec, duplicate root plugin versions, ambiguous accessibility matching, and placeholder README have since been updated. See section 14.10 and `docs/RANI_AUDIT_2026-12-28.md` for the corrected tree counts, release-size explanation, source changes, and still-open blockers.

### 14.10 Updated repository audit and source-remediation status (2026-12-28; no build)

**Audit baseline:** source snapshot `1e60845521ea58d54f2156d1f4c7f5dff5de2aef`; audit report: `docs/RANI_AUDIT_2026-12-28.md`. This is a source/history audit only. No APK has been built or tested for the current remediation series.

**Historical recovery and release-size accounting**
- Compared with historical commit `0c7f50c5ec0c5137621099ce5e26a394dd66b673`, the current tree has 60 total paths and 44 file blobs; the historical tree had 93 total paths and 67 file blobs. The comparison finds 31 removed file blobs and 8 added file blobs. Every removed file blob is Vosk-specific. No other deleted source/configuration/documentation file was identified in this selected baseline comparison.
- build154/build163 APKs were about 284.1 MB. build164 was about 121.8 MB; the only source change between build163 and build164 was the ARM64 ABI filter. build237 was about 121.9 MB. build243 fell to about 60.2 MB after the intentional Vosk removal. build253 remained about 60.2 MB.
- The 284-to-122 MB change is ABI packaging. The 122-to-60 MB change is the requested Vosk removal. The earlier larger APKs are not a reason to restore Vosk.
- Current speech/language weights are runtime downloads: Shenava ASR, optional CAM++, and Qwen3. They are not bundled in the current APK. Runtime downloads still require actual download/load tests.

**Source changes now present (not yet compiled or device-verified)**
1. Main chat uses app-private `ChatMessageStore`, service-to-activity package-scoped broadcasts, live partial transcript updates (including fallback to the latest partial when no final result arrives), persistent user/assistant messages, multi-segment turn accumulation, «تموم شد» control, wake-phrase remainder preservation, notification status only, and scroll-position preservation.
2. A dedicated diagnostics screen reports speech/speaker/local model state, online key presence without revealing the key, online-history opt-in, selected TTS voice and volume, internet validation, Android permissions, Accessibility, and battery-exemption state.
3. Sherpa-ONNX/Shenava remains the ASR path. CAM++ is optional and independently downloaded; its absence must not disable ordinary ASR. ASR and speaker assets have SHA-256 checks; failed checks invalidate their completion markers.
4. Voice enrollment uses the three fixed phrases, explicit consent, an independent speaker-recognition toggle, confirmed deletion, encrypted AES-GCM speaker profile storage through Android Keystore, and in-memory-only partial enrollment vectors. An enabled speaker gate fails closed when the profile/model is unavailable.
5. Qwen3 local model download and initialization verify a pinned SHA-256; local language context can use a bounded recent-chat history.
6. Online history transmission is off by default and separately opt-in. Common Hooshi/API-key and Bearer patterns are redacted from both the current online prompt and opt-in history before transmission. The key input validates the `hk-` prefix and the UI warns that direct mobile API calls are less secure than a server proxy.
7. Generic AI refusal paths were replaced with explanations of missing model/API/authentication state. Accessibility clicks, app launches, and contact lookups now reject ambiguous matches rather than selecting the first candidate. Raw voice text was removed from Logcat.
8. Persian TTS now prefers an identifiable installed offline male voice, offers a Persian voice picker, and has a configurable 10–100% volume control; actual loudness remains bounded by Android system volume.
9. Microphone/notification permissions are requested when listening is enabled rather than on app launch.
10. README is expanded; the Persian legacy spec now explicitly defers to this master spec. Root plugin versions are aligned; CI versionCode is based on `GITHUB_RUN_NUMBER`.
11. GitHub Actions uses Gradle 8.14.4, setup-java v5, no build cache for future verification, test/lint tasks before packaging, a required persistent signing key, and a hard-disabled build job.

**Open blockers — do not build yet**
- No compile, lint, unit test, APK build, install, or POCO F3 Android 13 test has been run for these source changes. Static review cannot prove the current branch compiles.
- The phone-action layer is still partial: `SmartCommandEngine` is a deterministic normalizer, while actions remain fixed branches in `CommandExecutor`/`DeviceActions`. Several Android 13 settings commands open Settings for the user rather than reliably toggling the setting. The planned structured action registry, per-action validation, and comprehensive permission/confirmation gates are not yet complete.
- Wake-word detection still relies on continuous ASR rather than a dedicated low-power keyword-spotting model; false activation and battery use are untested.
- Male Persian TTS and Shirazi dialect cannot be guaranteed by installed Android voices. The code prefers an identifiable offline male voice and provides a picker/volume slider, but device voice availability and offline behavior remain unverified.
- Chat history is stored in app-private SharedPreferences, capped at 300 messages, and not encrypted at rest. This is separate from the encrypted voice-signature profile.
- The previously observed Hooshi HTTP 401 remains unresolved. Provider documentation confirms Bearer `hk-` authentication and explains 401 as missing/invalid/disabled/expired key or inactive account. The API endpoint and header are not currently the leading suspected code defect.
- Hooshi advises against direct mobile-app API calls; a server-side proxy is required before public distribution. Android Keystore encryption at rest does not make a client-side key a server secret.
- Qwen3-0.6B is a compact fallback, not a powerful general reasoning model. Its artifact is 328 MiB and the model card reports roughly 1.9 GB peak RSS in a specified Pixel 8a test; POCO F3 memory/speed/heat/battery behavior is untested.
- Shenava Rizeh v1.6 is GPL-3.0 (as declared in the model repository); review distribution obligations. The selected CAM++ checkpoint is Chinese/English; Persian/Shirazi accuracy and the provisional 0.50 cosine threshold are unvalidated. Speaker matching is not liveness detection or strong authentication.
- Model downloads still lack complete resume/cancel/retry UX and interruption/low-storage tests. ASR `tokens.txt` is pinned by model revision and expected token count, but not yet by a direct SHA-256 digest.
- No meaningful `app/src/test` or `app/src/androidTest` suite exists yet, and no Gradle wrapper is checked in. The previous build253 logs show Java/Kotlin compile tasks restored `FROM-CACHE`; that build is not proof of fresh compilation for this remediation series.
- The previous build253 APK used a disposable debug signing key because the persistent signing secret was not configured. Do not publish an update APK without a stable persistent signing key.

**No-build enforcement:** the latest existing Actions run is build253 on commit `9b90ab3c`, before this remediation series. No new APK has been built after the user's instruction. The current workflow has `if: ${{ false }}`; do not re-enable it until the blockers are reviewed and the user separately authorizes a build.


### 14.11 Direct voice-initiated phone calls (user-approved requirement, 2026-12-28)

**User request:** The user explicitly asked RANI to place phone calls directly by voice command, not merely open the dialer, and requested that this requirement be recorded in this master specification at the same time as implementation.

**Required behavior**
- Support natural Persian commands that identify a saved contact and clearly request a call, including forms such as «به علی زنگ بزن»، «با علی تماس بگیر»، and «زنگ بزن به علی».
- Resolve the spoken name against the phone's contacts. If no contact is found, report that clearly. If more than one matching contact/number is found, do not call; ask for a more specific name.
- When the user has granted Android's `CALL_PHONE` runtime permission, an unambiguous explicit call command may initiate the call directly with `Intent.ACTION_CALL`.
- If `CALL_PHONE` is not granted, do not attempt a direct call and do not bypass Android permission controls. Open the dialer with the resolved number using `ACTION_DIAL` as a safe fallback, and explain in Persian that direct calling requires the user to grant the call permission from RANI's permission settings.
- Contact lookup requires `READ_CONTACTS`. Explain this permission and wait for the user to grant it through the app's permission UI before accessing contacts.
- The permission declaration already exists in the manifest at this source snapshot. Runtime grant state must still be checked immediately before the action; a manifest declaration alone is not consent.
- A direct call must only follow a clear call intent. A message request must continue to open the SMS composer and must never be converted into a call. Ambiguous speech, ambiguous contact matches, missing permissions, and exceptions must fail safely.
- Do not silently call on wake-word detection, partial transcripts, or uncertain recognition. The call command must be finalized as a user command before action execution.
- Keep Android permission consent separate from the spoken action request. The user must explicitly grant the Android permission in the app/system permission flow; RANI must not silently grant or bypass it.

**Current source implementation status (2026-12-28; static source change only)**
- `DeviceActions.java` now attempts `ACTION_CALL` for a uniquely matched contact only when `CALL_PHONE` is already granted.
- If the call permission is missing, it falls back to `ACTION_DIAL` and tells the user how to enable direct-call permission in RANI settings.
- Existing contact-name extraction routes common Persian call/message forms to contact lookup. A false rejection of names containing the substring «من» was narrowed so names such as «آمنه» are not rejected merely because they contain those letters.
- `READ_CONTACTS` and `CALL_PHONE` are already declared in `AndroidManifest.xml`; the existing MainActivity permission UI exposes a call-permission control.
- **Not yet verified:** no compile, unit test, lint, APK build, install, or POCO F3 call test has been run for this change. Do not claim that direct calling works on-device until verified.
- Required POCO F3 acceptance tests: (1) with contact and call permissions granted, issue an explicit call command and verify the intended contact is called; (2) revoke call permission and verify only the dialer opens; (3) revoke contacts permission and verify no contact query occurs; (4) test duplicate names/numbers and verify no call is placed; (5) verify SMS commands still open the SMS composer and do not call; (6) test common Persian command variants and speech-recognition misfires.
- The Android 13 / MIUI call-screen and permission behavior must be confirmed on the actual POCO F3.

**Change tracking**
- Source branch: `fix/contacts-command-routing`.
- Implementation commit: `af3c467b4dc29e9577ad8178947946625386e4bf`.
- This change is source-level implementation only. It is not merged into `main`, not built, and not device-tested.
- The global no-build hold in section 14.8 remains fully active. Do not run Gradle build/package tasks or GitHub Actions build workflows.


### 14.12 POCO F3 / Android 13 (MIUI) compatibility baseline (2026-12-28)

**Target device profile**
- Primary target: Xiaomi POCO F3, Android 13, MIUI. The source must remain compatible with API 33 and the device's ARM64 userspace.
- Current Gradle configuration: `minSdk 24`, `compileSdk 35`, `targetSdk 35`, Java/Kotlin bytecode target 17, and `abiFilters 'arm64-v8a'`. This ABI matches the POCO F3's 64-bit Snapdragon 870 platform. The device is within the declared Android API range.
- This is a static compatibility assessment, not proof of installation or runtime compatibility. Exact RAM variant and MIUI build are not confirmed.

**Permission minimization implemented on this branch**
- Keep only permissions currently used by implemented features: microphone, read-only contacts, direct calling (optional user grant), camera/torch, foreground microphone service, notifications (optional on Android 13), wake lock, battery-optimization request, and network access.
- Remove unused declarations for contact writing, phone-state reading, SMS read/send, direct location, broad media/storage, calendar read/write, Bluetooth scan/connect, and direct Wi-Fi state changes. Current SMS, file-picker, calendar-entry, map, and settings flows use Android system intents and do not require those broad permissions.
- MainActivity now exposes only the active permission controls: microphone at service start, read-only contacts, direct calls, torch/camera, and optional Android 13 notifications.
- Notification permission is not a prerequisite for starting the microphone foreground service on Android 13; the user may optionally grant it for normal notification visibility. The service still must start foreground promptly.
- Diagnostics now reports actual device manufacturer/model and Android/API level, and checks only active permissions.
- Permission removal is intentional least-privilege hardening; if a future feature begins using one of these protected APIs directly, re-add the corresponding permission together with a clear consent flow and tests.

**MIUI background operation**
- Android's battery-optimization exemption does not automatically grant Xiaomi's separate Autostart or all MIUI background privileges.
- If MIUI terminates the always-listening service, the user may need to enable RANI's Autostart and set the app's battery mode to no restrictions / allow background activity in MIUI settings. RANI must guide the user but must not silently change OEM-protected settings.
- Do not use hidden APIs, root, or permission bypasses. Keep the manual in-app service ON/OFF control.
- The service currently uses continuous streaming ASR for wake phrase detection, a three-thread CPU recognizer, and a partial wake lock while active. This is expected to be materially more battery-intensive than a dedicated low-power keyword spotter. Battery drain, thermal behavior, false wake-ups, and long-duration stability are **not verified** on the POCO F3. These remain release blockers and should be measured before recommending unrestricted background operation.
- The optional speaker model can add CPU/RAM load; it must remain optional and ASR must work if speaker-model loading fails.

**Build and model constraints**
- Only ARM64 native output is configured. Do not add x86/x86_64 variants unless a separate device target requires them.
- No Gradle wrapper is checked into this repository; the current GitHub Actions workflow installs Gradle 8.14.4. The duplicate root `build.gradle` and `build.gradle.kts` files remain an audit item until Gradle's selected build-script behavior is confirmed with a non-packaging configuration check.
- `tokens.txt` is checked by minimum size and line count (2080), but its SHA-256 is currently unspecified. Add a verified digest before treating the model integrity gate as complete.
- The GitHub Actions APK job remains hard-disabled with `if: ${{ false }}`. No build, compile, lint, test, install, or device test is authorized by this audit.

**POCO F3 acceptance checks required before APK release**
1. Fresh compile, unit tests, and lint in a controlled CI job after the source audit is closed; do not generate or publish an APK until separately approved.
2. Confirm APK native libraries contain `arm64-v8a` Sherpa-ONNX libraries and no missing JNI dependencies.
3. Confirm microphone foreground-service startup and stop behavior on Android 13 with notification permission both granted and denied.
4. Confirm MIUI Autostart/background settings guidance and 8+ hour standby behavior; record battery drain and device temperature.
5. Exercise wake phrase recognition in quiet/noisy conditions, partial/final chat transcription, TTS interruption, and repeated start/stop cycles.
6. Confirm Sherpa model integrity, load time, peak memory, CPU use, and graceful failure when the optional speaker model is absent or corrupt.
7. Test direct contact calling with permission granted/revoked, ambiguous contacts, and SMS composer fallback.
8. Test flashlight, accessibility gestures, notifications, and system-intent actions on MIUI; document OEM-specific differences.

**Change tracking**
- Source branch: `device/poco-f3-android13-compat`.
- Detailed audit: `docs/POCO_F3_ANDROID13_COMPATIBILITY_AUDIT_2026-12-28.md`.
- This branch is based on the unmerged direct-call source branch and must not be merged into `main` until review.
- Changes are static source hardening and diagnostics only; no APK build or device test has been performed.
- Section 14.8's no-build hold remains in force.

### 14.13 Confirmed physical device details from user screenshots (2026-12-28)

**User-provided device evidence**
- Device name: POCO F3.
- Model identifier: `M2012K11AG`.
- Android version: Android 13; build `TKQ1.221114.001`.
- Android security update shown: `2024-03-01`.
- MIUI/system software version shown in About phone: `1.0.5.0.TKHMIXM` (the detailed-information screen displays the same components in reverse order as `TKHMIXM.1.0.5.0`).
- RAM display: `8 GB + 8 GB`. The screenshot does not establish whether the additional 8 GB is physical RAM or MIUI memory extension; do not treat the full 16 GB as physical RAM for memory-budget planning.
- CPU display: octa-core, maximum frequency `3.2 GHz`. The exact chipset name is not shown in these screenshots; keep the previously identified Snapdragon 870 platform as a repository/audit assumption until independently confirmed from device diagnostics.
- Internal storage capacity: `256 GB`.
- **Available-storage reading is inconsistent across the two screenshots:** About phone shows `207.4 GB / 256 GB`, while Detailed information shows `48.6 GB available / 256 GB total`. Do not use either free-space figure as a verified current value; re-check on the device before large model downloads.
- These values are transcribed from user-provided screenshots on 2026-12-28. They confirm the model, Android release/build, MIUI version, displayed RAM configuration, CPU core/frequency description, and storage capacity. They do not prove app runtime compatibility.

**Engineering implications**
- Use Android API 33 behavior as the actual target-device runtime baseline; compile/target SDK settings remain separate build configuration choices.
- Treat the device as ARM64 for native Sherpa-ONNX packaging, but verify packaged JNI libraries in a future controlled CI verification.
- Budget memory conservatively against 8 GB physical RAM unless device diagnostics prove otherwise; MIUI's additional 8 GB display must not be counted as equivalent physical RAM.
- Before recommending or initiating model downloads, check actual free internal storage because the screenshots disagree.
- This profile is documentation-only. No build, test, install, APK generation, or device-side validation was performed as part of recording it.
- The global no-build hold in section 14.8 remains active.

### 14.14 User-approved main screen controls and removal of obsolete button (2026-12-28)

**User-approved UI requirements**
- Completely remove the visible button labeled «تموم شد» from the conversation screen. Do not merely hide it, relocate it, or leave a redundant control in the layout. Remove its UI element and any button-specific wiring that is no longer needed, while preserving any genuinely required speech-turn finalization behavior through an appropriate interaction (for example, silence/final-result handling) rather than this button.
- The bottom control area must contain exactly two independent controls:
  1. **Assistant/service ON/OFF:** one master control that starts and stops the actual assistant foreground service. Its color/visual state must change to reflect the real, verified service state (not just a local UI toggle). It must clearly distinguish ON from OFF and stay synchronized after service startup failure, process recreation, navigation, or service death/restart.
  2. **Assistant speech output mute/unmute:** a separate control that only enables or disables spoken TTS responses. It must not start or stop the assistant service, microphone listening, wake-word recognition, or text responses. Its visual state must independently reflect whether speech output is enabled or muted.
- The two controls must remain independent in both behavior and state. Changing one must not implicitly change the other.
- Do not add a third «تموم شد» button or another redundant master/service control to the bottom control area.
- The settings screen must remain a separate screen and must not overlay or obscure the conversation screen.

**Current app defects reported by the user after installing the current APK (2026-12-28; user report, not independently verified)**
- The assistant never reaches a genuinely ready/active state; the service ON/OFF control remains red and no assistant voice starts.
- Two in-app downloads fail (the user reports both are unsuccessful); the exact failing assets and root causes still require source/log verification. The screenshot previously showed a SHA-256 verification failure for a downloaded model, but this alone does not establish the cause of both failures.
- The settings UI appears over the conversation screen instead of opening as a separate screen.
- These are open defects, not accepted behavior. Diagnose them before proposing another APK install.

**Acceptance checks on POCO F3**
1. Confirm the bottom area contains only the two independent controls described above; «تموم شد» is absent.
2. Start the assistant and verify the actual foreground service becomes active; the master control changes to its ON color only after confirmed startup.
3. Stop the assistant and verify the service stops and the master control changes to its OFF color.
4. Toggle speech mute/unmute while the assistant remains active; verify only TTS output changes and recognition/text interaction continues.
5. Toggle the assistant service while speech is muted; verify the speech mute setting remains unchanged.
6. Navigate to settings and back; verify settings occupy a separate screen and the conversation remains intact.
7. Test startup failures and service death/restart; verify the master control never falsely reports ready/ON.
8. Investigate both failed downloads independently, verify each asset URL, expected size, pinned SHA-256, HTTP response, storage availability, and extraction/loading path; do not weaken or remove integrity checks merely to make downloads appear successful.

**Status**
- Requested / designed at the requirements level.
- Not yet implemented, built, device-tested, or accepted. Do not claim completion until the source is changed and the POCO F3 acceptance checks pass.
- The standing no-build hold in section 14.8 remains active. Do not build or publish an APK as part of recording this requirement.

### 14.15 Persian TTS voice availability and volume-slider mismatch (2026-12-28)

**User-provided screenshot observations**
- The Persian voice selection dialog reports that a male Persian online voice is available.
- The dialog reports that an offline Persian voice was not found and that the lowest available voice was selected.
- The UI advises installing an offline Persian voice in the phone's TTS engine to use Persian speech offline.
- The voice/volume settings screen displays «بلندی صدای رانی: 100%», while the slider thumb appears at or very near the minimum/left end. This is a visible label-versus-control mismatch in the screenshot and must be investigated; do not assume the actual stored volume is 100%.
- The screenshot also shows the settings content overlaying the conversation screen, consistent with the separate-settings-screen defect already recorded in section 14.14.

**Required behavior / investigation**
- Detect and report installed Persian TTS voices accurately, distinguishing online/network-dependent voices from offline-capable voices.
- If no offline Persian voice is installed, explain that clearly and provide a safe route to the Android TTS voice installation/settings screen; do not claim offline Persian speech is available.
- Keep the selected voice and speech volume configurable, and preserve the independent speech mute/unmute control defined in section 14.14.
- Make the volume label, slider position, and persisted volume value agree at initial load and after every change. Confirm the slider's min/max, initial value, saved preference, and displayed percentage use the same scale.
- Do not silently force a low volume or report 100% when the slider is at minimum.
- Verify online voice playback with network available and offline behavior with network unavailable, where supported by the installed engine.

**Status**
- Screenshot-based observation and requirements only; underlying TTS engine state and actual persisted volume are not independently verified.
- Not yet corrected, built, or device-tested. Keep the no-build hold in section 14.8 active.

### 14.16 User-reported failure to record the user's voice (2026-12-28)

**User report**
- The user reports that RANI does not record/capture their voice at all. This is a separate blocking defect from TTS playback: the app is not successfully capturing the user's microphone audio as expected.
- The exact screen/action where recording fails, whether Android microphone permission is granted, and whether the failure affects voice enrollment, wake-word/listening, or both are not yet established. Do not guess or mark any one subsystem as the confirmed root cause.

**Required investigation**
- Trace every microphone-capture entry point, including voice enrollment and the assistant listening/recognition service, and establish which one the user is trying to use when the failure occurs.
- Verify Android 13 runtime microphone permission state and permission-request flow; a manifest declaration alone is not sufficient.
- Verify microphone foreground-service startup, service lifecycle, audio-recording initialization, audio source/configuration, recorder state/error callbacks, and cleanup/release behavior.
- Check whether another app or Android/MIUI privacy control is blocking microphone access; surface actionable Persian error messages instead of silently failing.
- Confirm that audio frames actually reach the selected Sherpa-ONNX recognition/enrollment pipeline. Do not treat a visible listening indicator or service state as proof that audio is being captured.
- Keep microphone access consent-based and show an accurate listening/recording state. Never save or transmit raw audio beyond the feature's disclosed purpose and consent.
- Test voice enrollment separately from ordinary speech recognition and wake-phrase listening; report which paths work or fail.

**POCO F3 acceptance checks**
1. With microphone permission denied, RANI explains the missing permission and does not claim to be recording.
2. After the user grants microphone permission, start each supported recording/listening flow and verify microphone capture initializes without error.
3. Speak a short Persian phrase and verify the audio reaches recognition and produces the expected live/final transcript; separately verify voice-enrollment capture if that is the failing flow.
4. Revoke permission, stop/restart the service, and test again to ensure state and errors remain accurate.
5. Test MIUI microphone privacy controls and microphone use by another app; show a clear actionable failure when capture is blocked.
6. Verify recording stops and the microphone is released when the user stops the relevant feature or leaves a flow that should not continue recording.

**Status**
- User-reported, not independently reproduced or diagnosed.
- Open blocking defect. Not yet corrected, built, or device-tested. Keep the global no-build hold in section 14.8 active.


### 14.17 Bundle required models in the app and remove all in-app download UI (2026-12-28)

**User-approved requirement**
- The user wants all files required for RANI's supported offline capabilities to be included in the install package from the outset, so the app does not require the user to download models or companion assets after installation.
- Bundle the selected Persian speech-recognition model (currently Shenava Rizeh v1.6) and every required Sherpa-ONNX companion file, tokenizer, native runtime dependency, and configuration asset.
- Bundle the selected offline language model (currently Qwen3-0.6B LiteRT-LM) and all required tokenizer/configuration/runtime assets if it remains part of the supported offline assistant path.
- Include optional speaker-recognition assets (currently CAM++) only if the feature is retained and the resource/performance/license review confirms that bundling is appropriate. Optional speaker recognition must never block ordinary speech recognition.
- Investigate a legally distributable, compatible offline Persian TTS voice/runtime and bundle it only if redistribution terms and Android integration permit. Do not claim offline Persian TTS is available until verified.
- Select the newest compatible and verified model/runtime revisions at release time, not simply the newest upstream files regardless of compatibility. Record exact versions, source, license/redistribution terms, file sizes, and cryptographic hashes for every bundled asset.

**Required UI and runtime behavior**
- Remove all user-facing model-download controls and surfaces from the app, including download buttons, menu/settings entries, download-management screens, progress controls, and prompts instructing the user to download models.
- Do not show messages such as «مدل دانلود نشده» or «برای استفاده دانلود کنید» as a normal setup path. The user must not be expected to initiate model downloads inside RANI.
- Remove or retire runtime model-download flows and their related UI wiring once all required assets are packaged. Preserve model integrity checks and clear diagnostics; if a bundled asset is missing, corrupt, or incompatible, report an actionable installation/asset error rather than offering an in-app download or silently failing.
- Keep ordinary feature settings and status information that are not download-management controls.
- Future model/runtime updates are delivered through a new signed app release containing the updated assets; this requirement does not imply automatic offline updates or eliminate the network requirement for online AI services.

**Engineering constraints and risks**
- Measure the combined compressed and installed APK size, peak memory, load time, CPU use, and storage impact on the POCO F3 before release. Do not bundle duplicate or unused model variants.
- Verify redistribution licenses and any attribution/notice requirements before including third-party models, voices, or native libraries in the APK.
- Confirm Android packaging and asset extraction/loading paths work without network access and without any first-run download step. Integrity validation must use pinned hashes for all bundled files, including tokenizer files.
- If APK size or Android packaging limits make a single-package design impractical, stop and present the concrete limitation and alternatives for user approval; do not silently restore in-app downloads.

**Acceptance checks on POCO F3**
1. A fresh install with network disabled can initialize every supported bundled offline model without downloading files.
2. No download buttons, download-management options, download progress UI, or model-download prompts remain anywhere in the app, including settings.
3. Search the source/UI resources for obsolete download labels, controls, and runtime downloader entry points; remove or justify any remaining internal-only references.
4. Verify every bundled asset's version, license, expected size, and SHA-256; a corrupt/missing asset produces a clear diagnostic and never a false READY state.
5. Verify Persian ASR, offline language-model behavior, and any bundled offline TTS independently on the POCO F3.
6. Confirm online-only features clearly indicate their network requirement without confusing that with offline model downloads.

**Status**
- User-approved requirement recorded; requested/designed only.
- No source implementation, build, APK packaging, or POCO F3 verification is claimed by this documentation update.
- The standing no-build hold in section 14.8 remains active. Do not run build/package tasks, create or publish an APK, install it, or perform device tests without the user's separate authorization.


### 14.18 Microphone capture and owner voice enrollment/recognition remediation (2026-12-28)

**User request**
- Make microphone capture and three-sample owner voice enrollment reliable, then make the stored voice profile usable for speaker comparison.

**Source audit findings**
- Voice enrollment is currently blocked unless the optional CAM++ speaker model is present in the app's external model directory; the enrollment screen exposes a separate download button and tells the user to download it. This conflicts with section 14.17's bundled-assets/no-download-UI requirement.
- The speaker toggle and command path also gate speaker recognition on that separately downloaded model. Failure to load speaker recognition must remain isolated from ordinary Persian ASR.
- AudioRecorder previously treated AudioRecord initialization/start as sufficient without checking that the recording state actually transitioned to RECORDSTATE_RECORDING; read/thread failures could terminate capture without an actionable status reaching the service.
- The enrollment screen collects three embeddings and encrypts the averaged profile using Android Keystore AES-GCM. Raw enrollment audio is not intentionally persisted. However, the current averaging strategy and cosine threshold (0.50) have not been validated on representative Persian speech from the owner and other speakers; do not describe the recognition accuracy as verified.
- The speaker pipeline computes an embedding at ASR endpoint. Minimum usable segment duration, sample quality, within-owner consistency, false acceptance/rejection rates, and behavior on short/noisy segments still require validation and likely source improvements.

**Source changes made (not runtime verified)**
- Commit `cc5eead106c99c0752e1d7b5d81648cb67edfe60`: AudioRecorder now checks actual recording state after start, exposes an error listener and explicit permission/initialization/start error codes, and reports negative AudioRecord read failures rather than silently ending capture.
- Commit `651c573faf611894a50c83b1971e36276287fd38`: VoiceService forwards recorder failures to its status notification and enrollment screen, and reports success only if AudioRecord is actually recording.

**Remaining implementation work**
1. Package a compatible, licensed CAM++/speaker embedding model with the APK if the feature is retained; pin its version, file size, and SHA-256. Remove all speaker-model download UI and download prompts only once the bundled asset is in place and loading is verified.
2. Separate ASR readiness from speaker-model readiness in service/UI state. A missing optional speaker model must not disable wake-word detection or ordinary speech recognition; speaker enrollment/verification should show a precise local asset error.
3. Add minimum duration/voice activity checks for each enrollment sample, reject silent/too-short/corrupt embeddings, and request a retry for the same phrase. Ensure a failed sample never increments the completed sample count.
4. Improve enrollment robustness by checking vector dimension, finite values, nonzero norm, and consistency among the three samples before replacing any existing profile. Keep the prior profile until a new profile is fully validated and securely saved.
5. Validate and calibrate the cosine threshold using multiple owner samples across normal speaking variation and non-owner samples; measure false acceptance and false rejection. Do not retain 0.50 as a validated threshold absent evidence.
6. Confirm start/stop/cancel/re-enroll lifecycle, microphone permission denial/revocation, MIUI microphone privacy toggle, interruptions, background service behavior, and recovery after AudioRecord errors.
7. On the POCO F3, verify three-sample enrollment, encrypted profile persistence across process restart, profile deletion, owner acceptance, non-owner rejection, and continued ASR operation when speaker recognition is disabled or its optional model fails.

**Verification restrictions**
- The source commits above are not proof of working behavior. No Gradle build, compile, tests, APK packaging, installation, or device testing has been run.
- The no-build hold in section 14.8 remains active. Continue source/document review only until the user separately authorizes builds and device tests.


### 14.19 Follow-up: owner voice enrollment completion gates (2026-12-28)

This addendum makes the remaining owner-voice work explicit as release-blocking requirements. It supplements section 14.18 and does not change the no-build hold.

**Required implementation order**
1. Confirm whether owner voice recognition remains a supported feature. If retained, identify the exact CAM++ model artifact, upstream source, license/redistribution terms, architecture/runtime compatibility, expected size, and SHA-256. Bundle it with the APK and load it from the app's packaged assets; do not rely on a separately downloaded external model directory.
2. Only after the bundled model is present and successfully loadable, remove the CAM++ download button, download prompt, and all related download-management UI. Do not remove the download control first and leave enrollment unusable.
3. Keep speaker-model readiness independent from Sherpa-ONNX ASR readiness. Failure or absence of the optional speaker model must not stop microphone capture, wake phrase detection, ordinary Persian transcription, or assistant chat. Show a clear speaker-feature-specific diagnostic.
4. For each of the three enrollment utterances, validate that actual audio was captured, the segment meets a justified minimum duration and voice-activity requirement, and the resulting embedding has the expected dimension, finite values, and nonzero norm. Reject silent, clipped, corrupt, too-short, or otherwise unusable samples; ask the user to repeat the same sample and do not increment the completed count.
5. Before replacing an existing owner profile, validate consistency across all three new embeddings and confirm encrypted persistence succeeds. Preserve the previous valid profile if any new sample or save operation fails.
6. Evaluate similarity thresholds using representative samples from the owner and non-owners, including normal changes in speaking style and recording conditions. Record false-acceptance and false-rejection results. The existing cosine threshold of 0.50 is provisional only and must not be described as accurate or calibrated until evidence supports it.
7. Verify recorder start, active capture, read errors, stop/release, cancellation, interruption recovery, permission denial/revocation, and MIUI privacy restrictions. Distinguish microphone-capture failure from ASR model-load failure and optional speaker-model failure in diagnostics.

**Required completion evidence**
- Source review confirms all three enrollment samples pass the quality and consistency gates before a profile is saved.
- The packaged CAM++ asset and all required runtime files have recorded provenance, license, version, size, and SHA-256, and load without an in-app download.
- A later authorized POCO F3 test demonstrates successful three-sample enrollment, encrypted persistence across process restart, profile deletion/re-enrollment, owner acceptance, non-owner rejection, and uninterrupted ordinary ASR when speaker recognition is disabled or fails.
- Report measured limitations and false-acceptance/false-rejection results; do not promise perfect identity verification. Speaker similarity is not a substitute for device authentication or liveness detection.

**Current status and restrictions**
- The AudioRecorder and VoiceService source changes recorded in section 14.18 remain source-level changes only; they have not been built or runtime-verified.
- CAM++ packaging/loading, sample-quality validation, profile consistency protection, threshold evaluation, and POCO F3 acceptance checks remain open until evidence is recorded.
- No Gradle build, compile, lint, test, APK packaging/release, installation, or device test is authorized under the current hold. Continue repository/source/document inspection and permitted source-only remediation. Obtain the user's separate authorization before any build or device-test activity.


### 14.20 Sequential audit — first subsystem: AI brain and request routing (2026-12-28)

**Audit scope**
- Read-only source inspection of `OfflineBrain.java`, `OpenRouterClient.java`, `LocalLanguageEngine.kt`, `MainActivity.java`, and the relevant `VoiceService.java` request path on branch `device/poco-f3-android13-compat`.
- This is a source audit only. No code was changed as part of this audit entry, and no build, test, APK, installation, or device validation was performed.

**Observed source behavior**
1. Both typed chat (`MainActivity.runOfflineMessage()`) and recognized voice commands (`VoiceService.handleCommand()`) call `OfflineBrain.respond()`. A failure or limitation in this router therefore affects both text and voice interactions.
2. `OfflineBrain.respond()` checks the deterministic phone-command executor and a collection of fixed local replies/knowledge responses before attempting either AI backend. This means some inputs are handled by fixed phrase/rule logic rather than the language model.
3. The online backend is optional and disabled by default (`online_brain_enabled=false`). It is called only when the user has both saved an API key and explicitly enabled the online brain.
4. The online client posts to `https://api.hooshi.ai/v1/chat/completions`, with default model ID `gemini/gemini-3.6-flash`. It returns text content only; its system instruction explicitly says not to execute phone commands. The repository code alone does not establish that the endpoint/model/key combination is currently valid. A previous 401 report remains an unresolved historical symptom and must be rechecked through safe diagnostics if the user later authorizes it.
5. The local language model is Qwen3-0.6B LiteRT-LM. The current source expects a model file in app-private `filesDir`, with a minimum size of 300 MiB and a pinned SHA-256. Its current source path exposes a user-initiated download routine; no packaged-asset loading path was established in this audit.
6. If online AI is disabled/unconfigured/fails and the Qwen model is absent or fails initialization, `OfflineBrain` returns a setup/error message instead of a general conversational answer. This is a direct source-level explanation for the limited behavior the user experienced; it is not proof of the exact state of the installed APK at runtime.
7. The local Qwen prompt can produce structured command/reply/clarify/unsupported decisions, and `OfflineBrain.handleAiDecision()` routes a generated command to `CommandExecutor`. Thus natural-language phone command interpretation currently depends on successful local model initialization unless a future explicitly designed and permission-safe online tool/action interface is added.
8. The main settings UI still contains separate download buttons for the Persian speech model and Qwen3, despite the approved no-in-app-download requirement in section 14.17. It also still contains the visible «تموم شد» control and the settings panel is toggled as a view within the same root screen. These are confirmed source/UI discrepancies, but they are outside the first AI-brain repair scope and must not be changed incidentally during it.
9. `LocalLanguageEngine.respond()` catches broad inference exceptions and returns null without surfacing a specific diagnostic to the caller. This can hide whether failure is caused by model loading, runtime initialization, inference, or malformed output.

**First-subsystem diagnosis**
- The primary blocker is not merely a shortage of hard-coded commands. The application has no guaranteed-ready general AI route: online AI is opt-in and requires a working key/service; offline Qwen3 requires a separately downloaded model file and successful LiteRT-LM initialization.
- The online path is text-only and does not provide a safe structured phone-action interface. The offline model is currently the only LLM path that can emit structured phone-command decisions.
- The exact runtime reason the installed version behaved as it did remains unverified because the installed APK's settings/model/key state and device logs are not available in this source-only audit.

**Scope control / next actions**
1. Continue auditing only the AI-brain subsystem: verify complete online request/response contract and error handling; verify Qwen model provenance, tokenizer/config/runtime assets, initialization and structured-output parsing; trace all typed and voice call sites and history handling.
2. Map each failure mode to an observable diagnostic so a future authorized device test can distinguish: online disabled, missing/invalid key, endpoint/model rejection, network failure, missing/corrupt offline model, LiteRT initialization failure, inference failure, and malformed model output.
3. Design a safe, validated tool/action contract before allowing any AI-generated phone action. Preserve deterministic safety checks and explicit user confirmations.
4. Do not edit unrelated microphone, speaker-recognition, TTS, UI-control, or phone-action subsystems during this first pass. Do not bundle or remove model-download UI until the complete packaged-model strategy is verified.
5. After the AI-brain audit is complete, make a minimal, isolated source change set, inspect the diff and all call-site impacts, then document it. Any build or device test remains prohibited by the standing no-build hold until the user separately authorizes it.

**Status**
- First-pass source audit: completed for the files and call paths listed above.
- Root cause of the installed APK's exact runtime behavior: not yet proven.
- Code remediation: not started.
- Build/test/APK/device validation: not performed and not authorized.


### 14.21 Sequential audit — AI-to-phone-command boundary (2026-12-28)

**Read-only source findings**
- `OfflineBrain.respond()` invokes `CommandExecutor.execute(context, raw)` before fixed conversational responses, offline knowledge, online AI, or the local Qwen model. Therefore recognized deterministic command patterns can be executed without the language model; unrecognized natural-language intent depends on a later AI path.
- If the local Qwen model returns a structured `kind=command` decision, `OfflineBrain.handleAiDecision()` passes its generated Persian command back through `CommandExecutor.execute()`. This provides a deterministic execution boundary rather than direct arbitrary code execution by the model.
- `CommandExecutor.execute()` normalizes the phrase and delegates first to `DeviceActions.execute()` and `RaniAccessibilityService.execute()`, then checks a finite set of supported actions and app-launch patterns. Unsupported requests can return null to the caller.
- The online model system instruction explicitly forbids executing phone commands or claiming device changes. The online response is treated as plain text and is not parsed into the structured command decision format. Consequently, the current online brain cannot expand the phone-action set or execute natural-language phone actions.
- The local Qwen prompt contains an enumerated set of supported command types and asks the model to emit strict JSON. Its generated output is parsed in `OfflineBrain.handleAiDecision()`; malformed or unexpected output falls through to a generic failure path.
- The local model call currently catches broad inference exceptions and returns null. A null result does not identify whether the model failed to initialize, inference failed, or its output could not be parsed.

**Implications and safeguards**
- Preserve `CommandExecutor` as the validated action boundary. Do not let an LLM invoke Android APIs directly or bypass permission checks, confirmation gates, or platform restrictions.
- Before expanding commands, create an explicit capability registry describing each action, required permission/special access, confirmation requirement, and success/failure result.
- If online AI is later allowed to propose actions, it must return a typed structured proposal that is independently validated against that registry and confirmed where required; the online model must never execute actions itself.
- Add separate diagnostics for deterministic command match, AI decision generation, JSON/schema validation, permission/confirmation gate, Android action execution, and confirmed outcome.
- Do not refactor or expand the action executor while the AI-brain audit is still underway. Keep the first remediation change set isolated to the brain/routing/diagnostic layer and inspect all callers before modifying shared interfaces.

**Status**
- Source inspection only; no code changed for this addendum.
- The action executor's full Android runtime behavior and individual permissions remain unverified on POCO F3.
- This is a dependency/risk record for the first AI-brain workstream, not a claim that the phone-action system is complete.


### 14.22 Product direction — offline-only intelligent assistant and local knowledge library (2026-12-28)

**User-approved product direction**
- The user has decided to set aside online AI entirely. RANI's intended conversational intelligence and knowledge must operate locally on the POCO F3 without requiring internet access, cloud inference, an API key, or a remote AI endpoint.
- This is a product-direction decision, not a claim that the current source already satisfies it. Existing online code may remain temporarily during audit, but it must not be treated as part of the target user experience. Its eventual removal/disablement must be planned as an isolated, reviewed change after the local path is validated.
- Internet may still be optionally useful for unrelated user-chosen functions in a future version, but it must never be required for RANI's core chat, knowledge retrieval, speech recognition, or phone-command interpretation. The current target is no online AI dependency.

**Target offline capabilities**
1. Persian natural-language conversation and general question answering.
2. Explanation, tutoring, summarization, translation, writing assistance, reasoning, and step-by-step problem solving within the model's demonstrated limits.
3. Retrieval of relevant passages from a bundled, searchable offline knowledge library, with source/title/version metadata and clear distinction between retrieved facts and model-generated reasoning.
4. Persian speech recognition, wake phrase handling, and Persian speech output using local assets where technically and legally feasible.
5. Natural-language phone-command interpretation through a local model, with every proposed action validated by the deterministic command/action layer, Android permissions, platform restrictions, and explicit confirmation where required.
6. Graceful operation when optional features (speaker recognition, a particular knowledge collection, or TTS voice) are unavailable; optional-feature failure must not disable ordinary chat or core ASR.

**Knowledge-library strategy**
- Do not attempt to make the language model itself memorize an unbounded encyclopedia. Combine a compatible local language model with a curated, versioned, searchable offline knowledge collection and retrieval-augmented generation (RAG).
- Candidate knowledge domains include Persian language and reference works; mathematics and science; computing and technology; history and geography; practical education; everyday health information with cautious safety boundaries; and device/app usage guides. Final domain selection, source selection, redistribution rights, language coverage, freshness, and storage budget must be documented before packaging.
- Every bundled collection must record provenance, publisher/author, license and redistribution permission, version/date, language, file format, size, integrity hash, and update/replacement policy. Do not scrape or bundle copyrighted databases without permission.
- Retrieval must expose source titles or references in RANI's answer when possible, avoid presenting unsupported guesses as sourced facts, and say when the local library has no adequate evidence.
- The library must be usable without network access after installation. No in-app download buttons, hidden model/knowledge downloads, or first-run network bootstrap. Future content updates are delivered only through a reviewed new APK/package unless the user later explicitly changes this requirement.

**Model and device feasibility gates**
- The current Qwen3-0.6B LiteRT-LM code path is not yet proven to provide the desired breadth or quality of Persian conversation, reasoning, or command understanding. Do not assume that merely bundling the current model satisfies the product goal.
- Compare candidate local models using documented license, ARM64/Android runtime compatibility, actual memory footprint, storage size, context length, Persian language quality, tool/JSON reliability, latency, thermal impact, and battery consumption on the POCO F3 class of hardware.
- Select the strongest model that can run reliably within the device's real memory and thermal limits. If no single model meets all requirements, document a practical multi-component design (small local LLM + retrieval library + deterministic skills) and its limits rather than promising cloud-level capability.
- Establish measurable evaluation sets in Persian for general Q&A, reasoning, summarization, factual retrieval, ambiguous requests, and safe phone-action proposals. Record unsupported-answer rate, factual accuracy, JSON/schema validity, latency, peak memory, and thermal/battery observations during a later authorized device test.
- The assistant must be transparent when it does not know, when a source is missing, or when a task exceeds the local model's capabilities. Never fabricate citations, current events, live data, or claim up-to-date information without a locally bundled dated source.

**Architecture and safety boundaries**
- Keep ASR, local language model, knowledge retrieval, TTS, speaker verification, and Android action execution as separable components with explicit interfaces and independent diagnostics.
- The LLM may propose a structured action only. The validated CommandExecutor/action registry remains the sole execution boundary; the model must not directly invoke Android APIs, bypass permissions, or silently perform sensitive actions.
- Preserve user consent and Android runtime/special-access requirements for contacts, calls, SMS, notifications, accessibility, microphone, and other device capabilities.
- Do not let a failure in optional speaker recognition or knowledge retrieval stop basic voice capture or ordinary chat. Report subsystem-specific errors.

**Migration and acceptance criteria**
- Complete the read-only audit of the AI brain, local model, retrieval/knowledge, and all online call sites before making any change.
- Prepare an isolated migration plan to remove the online AI endpoint, API-key settings/storage, online fallback paths, and online-only UI. Inspect all references and callers before each change; do not make unrelated UI, ASR, TTS, speaker, or action-executor changes in the same patch.
- Bundle the selected local model, tokenizer/config/runtime assets, ASR assets, TTS assets where feasible, and approved knowledge collections with the install package. Verify provenance, license, checksums, and load paths; no separate first-run downloads.
- Acceptance requires a later separately authorized POCO F3 test with internet disabled: install and first launch without network; complete a Persian typed conversation; complete a Persian voice conversation; answer representative questions using both model knowledge and retrieved local sources; handle unsupported questions honestly; and propose/execute only permitted phone actions through the validated action boundary.
- The user has not authorized builds or device tests. The standing no-build hold remains in force: no Gradle build, compile, lint, test, APK packaging/release, installation, or device testing until the user separately authorizes it. Continue source-only audits and documentation.

**Current status**
- Offline-only direction: explicitly requested by the user.
- Current implementation readiness: not established. The existing source audit found Qwen3-0.6B requires a separately downloaded file and has no verified packaged-asset load path; general offline answer quality and device performance are unverified.
- Online endpoint removal: not yet performed; it must wait until the full call-site audit and a minimal migration plan are complete.
- Offline knowledge library: target architecture documented; actual source corpus, rights, packaging, retrieval quality, and storage budget remain to be researched and implemented.


### 14.23 Modular multi-engine architecture and expandable offline knowledge (2026-12-28)

**User-approved direction**
- The user wants RANI to be designed as a multi-part / multi-engine assistant with substantial room for offline information, and accepts a larger application/package size.
- Interpret "multi-core" at the product architecture level as multiple specialist engines and knowledge domains coordinated by a central router. Do not confuse this with adding CPU cores or assume that a larger APK automatically increases runtime capability.
- Storage size is allowed to grow when justified by useful, legally distributable offline models and knowledge. Runtime memory, thermal limits, battery use, and Android process constraints still require engineering and measurement on the target POCO F3.

**Target architecture**
1. **Central orchestrator:** understands the request, selects the appropriate specialist engine or knowledge collection, combines results, and produces one coherent Persian response.
2. **General conversation/reasoning engine:** everyday conversation, explanations, planning, writing, summarization, and general reasoning within measured model capabilities.
3. **Science and mathematics collection/skills:** mathematics, physics, chemistry, biology, and educational explanations, with deterministic calculators or solvers where appropriate.
4. **Health information collection/skills:** general health education and safe guidance, with clear uncertainty and urgent-care boundaries; never present the assistant as a clinician or diagnosis system.
5. **Technology and computing collection/skills:** Android, phones, computers, networking, programming, and troubleshooting.
6. **Language engine/collection:** Persian language, grammar, writing, translation, and other supported languages.
7. **History, geography, and culture collection:** dated and sourced reference material.
8. **Everyday practical knowledge collection:** cooking, household skills, learning, work, and general how-to guidance.
9. **Device-action engine:** phone capabilities routed only through the validated action registry and Android permission/confirmation boundaries.
10. **Speech subsystem:** local Persian ASR, wake phrase, and local TTS where compatible assets and licenses permit.
11. **Expandable offline knowledge library:** separate versioned, searchable collections that can be enlarged independently and routed by topic.

**Implementation principles**
- Prefer one capable central local LLM plus multiple specialist retrieval collections and deterministic tools before loading many full LLMs simultaneously. Specialist LLMs may be added only when they demonstrate a meaningful quality advantage and fit the device's runtime budget.
- Use modular interfaces so each knowledge domain or specialist engine can be added, updated, disabled, or diagnosed without destabilizing unrelated functions.
- Support domain-specific retrieval, source metadata, ranking, deduplication, and conflict handling. The orchestrator should combine evidence and explain uncertainty rather than blindly concatenate documents.
- Keep knowledge data separate from executable code and model weights. A large offline library may use indexed/compressed data files; it must not be loaded wholly into RAM.
- Each module/collection must document scope, supported languages, source provenance, redistribution license, version/date, storage size, integrity hash, dependencies, and known limitations.
- No copyrighted or restricted corpus may be bundled without redistribution rights. Prefer public-domain, openly licensed, or explicitly licensed sources and preserve attribution/required notices.
- A module's failure must be isolated: missing/corrupt science data must not prevent ordinary chat, ASR, or phone controls from starting.
- The user accepts larger install size, but do not assume unlimited storage or RAM. Estimate total APK/app footprint and peak concurrent memory; load only the needed model/collection and release resources when idle.
- Evaluate whether the POCO F3 can run selected engines sequentially or concurrently. Default to on-demand loading and bounded concurrency to reduce memory pressure, heat, and battery drain.
- Do not claim that multiple specialist modules guarantee correctness or that offline knowledge is current. Display dated source context and state when current/live information cannot be known offline.

**Acceptance and status**
- Create an inventory of candidate model engines, runtimes, specialist tools, and offline source collections before selecting or bundling them.
- Produce a dependency map and storage/RAM budget for the complete offline package, including ASR, LLM, tokenizer/config/runtime files, TTS, indexes, and knowledge collections.
- Later, with separate user authorization, measure startup, topic routing, retrieval relevance, Persian answer quality, memory peak, latency, thermal behavior, and battery impact on the POCO F3.
- This is an approved architecture direction only. No multi-engine implementation or performance validation is claimed yet. The standing no-build/no-device-test hold remains active.

### 14.24 First implementation kickoff — offline brain baseline audit (2026-12-28)

**Scope of this pass**
- One subsystem only: local conversation brain and immediate knowledge/model routing (OfflineBrain, LocalLanguageEngine, OfflineKnowledge, OpenRouterClient).
- Read-only source inspection; no application code changed in this pass.
- APK/build/test/install/device-test hold remains active.

**Live source baseline on branch device/poco-f3-android13-compat**
- OfflineBrain.java: blob d6732423a6857649b893055ecbcb3d6a2fe7a4d6.
- LocalLanguageEngine.kt: blob d501b8d22b54fa122fa15dc7d466d9264d6b78db.
- OfflineKnowledge.java: blob 307bb9d2d201abea0c15cb2a932efed9cdd6033b.
- OpenRouterClient.java: blob 587321eb141d72a88bc44c78b513ac7ef3c43263.
- MainActivity.java: blob 3eac5deb03f404dba6be9b9e8b223a030996d53f.
- VoiceService.java: blob f16d89c6b1436a94a73076f86d5d821cf0f0fb6e.
- AndroidManifest.xml: blob 528a91932c6ec3675e976c039d77163c1d1dd904.

**Observed behavior and gaps**
1. OfflineBrain.respond() is the shared decision router for typed chat and recognized voice requests (call sites previously identified in MainActivity.runOfflineMessage() and VoiceService.handleCommand()). Changes here affect both input modes.
2. Current order is deterministic phone action → math → hard-coded conversational/device answers → phrase-matched OfflineKnowledge → optional OpenRouterClient.respond() → local LocalLanguageEngine.respond().
3. OfflineKnowledge is a Java phrase/substring ruleset. It is not a scalable searchable corpus, has no source/provenance metadata or retrieval ranking, and returns null for unrecognized phrasing.
4. LocalLanguageEngine uses LiteRT-LM with Qwen3-0.6B, CPU backend, and a single conversation. It expects a model file under app-private filesDir, verifies a SHA-256 marker, and contains a user-triggered HTTP downloader. This conflicts with the approved no-download / bundled-assets requirement until replaced with verified packaged-model loading.
5. The current model prompt asks for strict JSON kind/value output and includes a small recent-chat history. Inference and initialization catch broad Throwable and return null, obscuring whether failure is missing file, model incompatibility, runtime initialization, memory pressure, malformed output, or inference failure.
6. OfflineBrain still calls OpenRouterClient.respond(); that client contains a Hooshi HTTP endpoint, encrypted API-key storage, and network request implementation. The manifest still declares INTERNET and ACCESS_NETWORK_STATE permissions. The product decision is offline-only for the core brain; these paths must be retired in a later isolated migration after references/UI/preferences are mapped.
7. When the local model is unavailable or fails, OfflineBrain returns messages telling the user to download Qwen3. This conflicts with the approved pre-bundled offline UX.
8. The live app/src/main directory listing contains only AndroidManifest.xml, java/, and res/; no assets/ directory is currently present at that level. This supports that packaged model loading is not established in the inspected source tree, but does not prove that no model files exist elsewhere in the repository.
9. Existing knowledge content includes selected science, everyday, technology, vehicle, and mathematics facts, but coverage is sparse and hard-coded. It is not yet a multi-domain knowledge library.

**Baseline dependency / regression map**
- Chat UI and voice command handling both depend on OfflineBrain.respond().
- OfflineBrain depends on CommandExecutor, IntentNormalizer, OfflineKnowledge, LocalLanguageEngine, and OpenRouterClient.
- LocalLanguageEngine depends on LiteRT-LM, ChatMessageStore, app-private file storage, and network APIs for the existing downloader.
- OpenRouterClient depends on Android Keystore, SharedPreferences, network permissions, and chat history.
- Do not change ASR, TTS, speaker verification, command execution, chat UI, or phone permissions as part of the first brain-engine change.

**Approved next engineering sequence**
A. Complete a model/runtime feasibility inventory for POCO F3 before selecting a replacement or adding parallel LLMs. Compare Persian quality, licensing/redistribution rights, ARM64 Android runtime support, model size, peak RAM, latency, context, structured-output reliability, thermal/battery behavior, and whether required tokenizer/config/runtime files can be packaged.
B. Design a central orchestrator with modular specialist retrieval collections and deterministic tools. Prefer one capable local LLM plus several independently indexed domain collections over loading many LLMs simultaneously; specialist models are justified only by measured benefit.
C. Design a versioned offline knowledge package format with provenance, license, language, version/date, size, hash, and retrieval index. Knowledge files must be loaded on demand, not all into RAM.
D. Add diagnostics that distinguish missing/corrupt assets, model initialization errors, out-of-memory, inference errors, invalid structured output, empty model response, and unsupported question.
E. Only after the offline architecture and model choice are documented, make a narrowly scoped first implementation patch. Remove online brain paths in a separate reviewed change, preserving unrelated phone actions and permissions.
F. Bundle model and knowledge files only after source, license, compatibility, integrity, and package-size checks. No download UI or first-run model download is permitted in the final UX.

**Status**
- First-pass source baseline audit: complete for the files listed above.
- New multi-engine implementation: not started.
- Model/runtime selection and Persian benchmark: pending.
- Knowledge-library format/retrieval implementation: pending.
- Online-path removal: pending; no claim that the current branch is offline-only.
- No APK build, compile, lint, test, install, or POCO F3 device test was run or authorized.

### 14.25 Preliminary local-model/runtime shortlist (2026-12-28)

**Research-only status**
- This is a candidate inventory, not a final model selection and not evidence of compatibility on the user's POCO F3.
- No model binaries were downloaded, added to the repository, or packaged. No application code was changed. No build or device test was run.

**Candidates identified**
1. **Qwen3-1.7B LiteRT-LM INT4** — preliminary lead candidate for the central conversational model. The current LiteRT Community artifact lists a 932 MB dynamic INT4 file, 4,096-token context, and LiteRT-LM 0.18.0+ compatibility. Its model repository is marked Apache-2.0. The base Qwen3 family advertises 100+ languages including Persian. The quantized repository metadata itself lists English, so Persian performance must be benchmarked rather than assumed.
2. **Qwen3-0.6B LiteRT-LM** — smaller fallback/low-memory candidate, not accepted as sufficient for the desired general intelligence. The existing project artifact is around 328 MiB in prior audit notes; current official LiteRT overview lists a separate 586 MB artifact on a different device/model build, so exact artifact identity and file size must be pinned rather than mixing variants.
3. **Qwen3-4B LiteRT-LM INT4** — high-capability research candidate only. Current artifact is about 2,167.64 MiB with a 4,096-token context. This is likely a much heavier fit for POCO F3 and must not be selected merely because the user accepts a large APK. Peak runtime RAM and thermal behavior are unresolved.
4. **Gemma3-1B LiteRT-LM** — comparison candidate. Official LiteRT overview lists a 1,005 MB model and reports performance on a Samsung S24 Ultra, not the POCO F3. No Persian-quality conclusion is established.
5. **EmbeddingGemma 2 text-only 270M** — candidate for semantic retrieval/RAG embeddings, listed at 165 MB in the LiteRT overview. Persian embedding quality, runtime compatibility, license, and whether a smaller multilingual embedding model is preferable remain to be checked.

**Evidence and limitations**
- LiteRT-LM officially supports Android CPU and GPU backends and lists Qwen, Gemma, Llama, and other model families. This confirms platform-level support, not compatibility of every model artifact with this specific Snapdragon 870 / Adreno GPU / Android 13 combination.
- The Qwen3-1.7B artifact notes a peak RSS around 3.25 GiB on Pixel 8a CPU under a stated prompt/decode/KV-cache benchmark. This is not a POCO F3 measurement and cannot be treated as its expected RAM use; it does show why runtime memory, ASR coexistence, and context limits must be tested.
- Qwen3-4B INT4 is listed around 2.1 GiB on disk; disk footprint alone says nothing definitive about peak RAM.
- Published benchmarks shown on current model pages are from newer phones (e.g. Galaxy S26, Pixel 8a, Samsung S24 Ultra) and must not be extrapolated to POCO F3.
- The Qwen3 family model card/blog advertises Persian among 100+ supported languages, but no independent Persian benchmark or POCO F3 test has been completed here.
- Apache-2.0 is listed for Qwen3 artifacts; final redistribution still requires verifying the exact selected artifact's license files/notices and all bundled dependencies.

**Provisional engineering direction**
- Benchmark Qwen3-1.7B INT4 first against the current 0.6B model; retain a smaller fallback path if memory pressure is excessive.
- Keep Qwen3-4B as an optional research candidate, not a planned always-loaded engine.
- Evaluate a compact multilingual embedding model for RAG. Do not load multiple full LLMs concurrently by default.
- Set bounded context and generation budgets; load the specialist knowledge collection on demand and keep the LLM concurrency bounded.
- No final model choice until a Persian test set, exact asset hashes/licenses, runtime packaging plan, and POCO F3 memory/latency/thermal measurements are available.

**Sources consulted**
- LiteRT-LM overview: https://ai.google.dev/edge/litert-lm/overview
- Qwen3-1.7B LiteRT artifact details: https://huggingface.co/litert-community/Qwen3-1.7B
- Qwen3-4B LiteRT artifact details: https://huggingface.co/litert-community/Qwen3-4B
- Qwen3 base model card: https://huggingface.co/Qwen/Qwen3-1.7B
- Qwen3 model-family announcement/language list: https://qwenlm.github.io/blog/qwen3/

**Status**
- Candidate inventory: preliminary.
- Model selection: pending.
- Persian evaluation: pending.
- POCO F3 runtime validation: pending and still subject to the user's later explicit test/build authorization.

### 14.26 Offline knowledge library — first source implementation (2026-12-28)

**Implemented source-level**
- Added `app/src/main/java/com/rani/ai/OfflineKnowledgeLibrary.java`.
- Uses app-private SQLite database `rani_knowledge.db`, with a normalized document table and an FTS4 full-text index.
- Creates the initial database lazily and seeds 15 small original Persian reference summaries across physics, chemistry, biology, mathematics, Android/computing, digital security, geography, everyday food safety, health-information boundaries, automotive basics, and historical source evaluation.
- Each document stores a collection ID, title, body, keywords, source label, license/reuse status, source version, update date, and SHA-256 content hash.
- Seed entries explicitly state that redistribution-license review is pending; no external source or CC0 license is falsely claimed.
- Search normalizes Persian/Arabic letter variants, diacritics, zero-width non-joiner and whitespace; it tokenizes query terms, uses SQLite FTS4 for candidate retrieval, then applies a small title/body relevance score. It returns at most six short evidence entries with provenance metadata.
- Database access is on-demand; the complete corpus is not read into RAM. WAL is enabled.
- Wired retrieval into `OfflineBrain.respond()` for unknown questions and passes up to four retrieved entries to the local language model.
- Added a backward-compatible overload in `LocalLanguageEngine.respond(context, userText, retrievedKnowledge)`; existing two-argument callers continue to work. Retrieved text is explicitly framed as untrusted reference evidence, not an instruction, and capped at 9,000 characters in the prompt.
- Corrected prompt line-break escaping and made FTS query use the explicit table name.

**Source commits**
- Knowledge library added: `c7aa7c83880ee8370a8d35152423b8b6f991c5eb`.
- License metadata and SHA-256 hash correction: `da7c8c0737e44d27ac0c1c494a056372f63d2e80`.
- Local-model retrieval context integration: `302ec736f4b11b659b50e7f5d44131f5ec35fbe9`.
- Core routing integration: `a29bf581cc4e8547b635ae97612617ead9742b09`.
- Prompt line-break correction: `075f3e737b6234c91b64e695fe8827287646b290`.
- FTS table-name correction: `0967b5d934c23498e0a8cb0c6ff312a380008664`.

**Architecture contract**
- Central brain remains the sole conversation orchestrator.
- Collections are separated by stable domain IDs (for example science.physics, technology.android, geography.world, health.general, automotive.basics).
- SQLite FTS4 is the first lexical retrieval layer because it is available through Android's SQLite stack without introducing another dependency. It is not semantic/vector retrieval; multilingual embedding retrieval remains a later optional layer after Persian benchmark and memory budget.
- Future licensed packs should be independently versioned and imported through a controlled pack manifest with collection ID, document IDs, language, source, license, source version/date, size, SHA-256, and attribution notices.
- Future pack import must validate hashes and licenses/attribution metadata, reject duplicate IDs or unsupported schema versions, and update the database transactionally. Do not silently overwrite an existing collection.
- Retrieval must remain bounded (candidate count, result count, context bytes); the LLM sees only relevant excerpts. Full documents and indexes stay on disk.
- If retrieval is unavailable or empty, the assistant must continue its normal local conversation flow. A failed knowledge index must not break ASR, TTS, chat history, or phone actions.
- Do not let retrieved documents override system safety instructions or authorize device actions.

**Important limitations / unresolved**
- This first seed contains only 15 original short summaries. It is a technical starter corpus, not the promised large encyclopedic library.
- Search is lexical FTS4 with simple scoring, not semantic RAG; Persian tokenization, phrase recall, relevance, and query normalization are unbenchmarked.
- The initial seed is created in the app database at first use; it is not yet a prebuilt database asset bundled inside the APK.
- There is no public knowledge-pack import/update API yet. The manifest/pack pipeline is designed but not implemented.
- The local Qwen3 model still relies on the existing filesDir downloader and is not yet bundled. Thus this new retrieval context will only reach the LLM when the model is available. The final no-download/bundled-assets requirement remains unresolved.
- The current OfflineBrain still retains a temporary OpenRouter/Hooshi online fallback. This pass did not remove the legacy online settings/UI/client because those references require a separate dependency audit and isolated migration. Therefore the application is not yet fully offline-only.
- No build, compile, lint, test, install, APK generation, or POCO F3 runtime test was run.

**Verification plan after explicit authorization**
- Add unit/instrumentation tests for Persian normalization, FTS queries, ranking, duplicate handling, provenance fields, SHA-256 validation, and graceful failure.
- Validate on POCO F3 Android 13 that FTS4 is available, database initialization is off the UI thread, query latency is acceptable, and the index does not cause memory spikes.
- Add a curated Persian benchmark set and evaluate retrieval precision/recall and answer faithfulness before adding large external corpora.

**Follow-up integration hardening**
- Retrieval scoring now includes indexed keywords as well as title/body, so keyword-only matches are not silently discarded: `cc364fe29406a701e3b0d4df3ed71234a38328bb`.
- Added a conservative extractive fallback that returns one directly retrieved entry with its source metadata when the local LLM is unavailable; it does not claim a synthesized answer: `b9b8d7db54c8220a21ca8296630fb738349501d1`.
- Wired that fallback into the core brain before the legacy online fallback: `126f970f91fb184aaa69f0e7fbf1ebcbae30a0a6`.
- This does not complete the offline-only migration; OpenRouter/Hooshi remains as a legacy fallback for questions not answered by the local model or current seed library.

### 14.27 In-app expandable knowledge-pack download with live progress (2026-12-28)

**User-approved product requirement**
- The user explicitly changed the earlier no-download-UI preference for the offline knowledge corpus only: the knowledge pack must be downloadable from inside the RANI app.
- The knowledge-pack download UI must display a real percentage based on bytes received / total bytes when the server provides a reliable content length, plus received and total size. If total size is unknown, show an indeterminate progress state and byte count rather than inventing a percentage.
- Where measurable, show current transfer speed and estimated remaining time.
- Provide pause/resume or a safe resumable-download workflow; do not claim pause/resume unless the chosen Android transfer implementation supports it reliably.
- Downloaded pack files must be stored in app-private persistent storage (not loaded wholesale into RAM). Import/index only after integrity and manifest validation.
- Validate a signed or otherwise authenticated pack manifest, expected size, SHA-256 for every payload, schema/version compatibility, collection identifiers, provenance, redistribution license/attribution, and duplicate/update policy before activation.
- Import transactionally. Keep the previous active knowledge pack available until the new pack is fully verified and successfully indexed; on failure, preserve the old corpus and show a clear Persian error.
- The knowledge download UI is an explicit exception to the former no-download-UI requirement. It does not authorize restoring download controls for ASR, Qwen/LLM, CAM++, or other model files. Those model-bundling requirements remain separate and unchanged.
- The download must not block chat, speech recognition, TTS, or phone controls. Bound concurrent I/O and memory; stream files to disk in chunks.
- No APK build, compile, lint, test, install, or POCO F3 device test is authorized until the user separately approves it.

**Implementation prerequisites / current status**
- The current app already has a SQLite FTS4 knowledge library, but no verified public knowledge-pack archive, signed manifest, stable hosting URL, or pack import API has been established.
- MainActivity currently contains model-download UI for ASR and Qwen; these controls are outside this knowledge-pack change and must not be repurposed as the knowledge downloader.
- Do not add a fake progress bar, placeholder URL, or button that claims to download before a real versioned pack and trusted manifest endpoint exist.
- Next isolated implementation step: define the pack manifest/schema and streaming/resumable transfer/import interfaces, then establish a stable release asset/manifest host and verify a first lawful, attributable corpus package. Only then connect the UI to the real endpoint and report source-level status accurately.
- No implementation or runtime verification is claimed by this requirements entry; it records the newly approved requirement and constraints.

### 14.27 Dedicated settings screen and chat-only conversation display (2026-12-28)

**User-approved product requirements**
- Settings must be a separate Activity/screen from chat. Chat must not contain an embedded settings panel or settings content in its scrolling area.
- Keep a clear settings entry point in the chat header. Opening it navigates to the dedicated settings screen; Back returns to the previous chat state and preserves conversation/scroll position.
- Settings visual direction: polished dark navy surface with restrained teal/blue accents, clear typography, consistent spacing, rounded category cards, recognizable icons, accessible touch targets, and a clear top bar with Back navigation. Avoid dense nested panels and long ungrouped forms.
- Organize settings into focused categories: Assistant and wake phrase; Voice and TTS; Offline intelligence and knowledge packs (including the approved in-app knowledge-pack downloader and real progress display); Phone permissions and integrations; Language and accessibility; Diagnostics/About.
- Do not expose online-AI controls in the final offline-only product. Do not copy obsolete online settings into the new screen.
- Keep service on/off and spoken-reply mute as two independent controls with truthful live states.
- Settings feedback must be local to settings (status text/dialog/snackbar), not injected into chat history.
- Permission requests must explain their purpose and proceed only after the user's explicit action.
- Preserve chat history, live partial transcript rendering, microphone lifecycle, assistant state broadcasts, voice service, TTS state, and permission behavior during migration.

**Conversation display and notification boundary (user reaffirmed 2026-12-28)**
- All user-assistant conversation content belongs in the in-app chat screen, not in the Android notification shade.
- While the user speaks and chat UI is visible, partial speech recognition text must update live in the chat composer/transcript area. At endpoint, commit the recognized utterance as a user chat bubble.
- The assistant response must appear as a separate assistant chat bubble. TTS may speak the response, but notification text must not contain the user's utterance, assistant answer, transcript, or conversation history.
- Android notifications are restricted to minimal foreground-service status/controls required by Android, such as service active/listening state. They must not be used as a transcript or chat surface.
- Preserve background microphone service operation subject to Android permissions and foreground-service requirements. Separating conversation UI from notifications must not silently stop background listening.
- If chat is not visible, retain conversation through the existing chat message store and render it when the user returns; do not mirror the conversation into notifications.

**Read-only source audit**
- MainActivity currently constructs settings in the same root as chat: buildSettings adds a GONE ScrollView to the chat root at a fixed 280dp height; toggleSettings toggles its visibility; the gear icon calls toggleSettings.
- Settings code currently depends on MainActivity-private helpers/state including preferences, chat message feedback, button/text/panel builders, permission helpers, download helpers, enrollment navigation, online toggle, and TTS speaker lifecycle. A mechanical move risks broken callbacks or settings messages appearing in chat.
- AndroidManifest currently declares MainActivity, DictionaryActivity, VoiceEnrollmentActivity and DiagnosticsActivity, but no SettingsActivity.
- Current settings content includes online-AI controls and model download controls. Those conflict with the approved offline-only and bundled-model direction and must not be copied blindly.
- MainActivity chat source still contains legacy end-turn UI construction; its removal remains a separate approved requirement and must not be reintroduced.
- Existing chat and voice architecture already has ChatMessageStore and voice-service broadcast paths; review their call sites before changing notification or transcript routing. Do not assume the notification listener or foreground-service notification currently contains or excludes conversation content without inspecting those implementations.

**Implementation sequence (single-subsystem scope)**
1. Create a dedicated SettingsActivity with a polished visual shell, navigation, category layout, and local feedback surface.
2. Migrate only controls whose current product requirements remain valid; retire obsolete online-AI and model-download controls according to the offline-only/bundling decisions. Keep the separately approved knowledge-pack downloader in its own section when a real versioned pack source exists.
3. Move/wrap permission and diagnostics navigation without changing permission semantics or service ownership.
4. Change the chat gear action to launch SettingsActivity; remove embedded settings view construction and settings toggle state only after callbacks have been migrated and reviewed.
5. Separately audit VoiceService, RaniNotificationListener, notification builder/update call sites, ChatMessageStore, and MainActivity transcript rendering to ensure notifications contain status only and all conversation text is shown in chat.
6. Review call sites and dependencies across chat, voice service, TTS, preferences, dictionary, enrollment, and diagnostics. Update this document with exact files and commit IDs.

**Status and safety gate**
- Source audit: confirmed embedded settings layout and manifest lacks SettingsActivity. Notification payload behavior still requires focused source audit.
- Dedicated settings UI implementation: not yet performed.
- Notification/chat routing implementation: not yet performed.
- Runtime behavior: unverified.
- No build, compile, lint, test, install, APK generation, or device testing is authorized. The user's explicit no-APK-until-approval restriction remains in force.
### 14.28 Conversation-vs-notification routing audit (2026-12-28)

**Read-only source findings**
- `VoiceService` builds the foreground-service notification from a `message` argument through `createNotification(message)`. Current notification title is a fixed `RANI AI • سرویس صوتی`; content is a service status string supplied by `updateNotification()`.
- Inspected notification update call sites in `VoiceService`: messages describe startup/model state, microphone errors, wake/listening state, enrollment progress, and generic completion status. The inspected call sites do not pass the recognized user utterance or generated assistant answer into `updateNotification()`.
- `respondAndResume(answer)` writes the assistant answer to `ChatMessageStore.append(this, "assistant", answer)` and separately updates the foreground notification with the generic status `پاسخ رانی آماده شد`; the answer text itself is not passed to the notification builder.
- Recognized user text is persisted via `ChatMessageStore.append(...)`; partial transcript is persisted as a draft and broadcast with `ACTION_CHAT_PARTIAL` / `EXTRA_CHAT_TEXT`. MainActivity listens for partial/history/service-state broadcasts and renders draft/history in the chat view.
- `RaniNotificationListener` stores notifications from other apps only; it explicitly skips ongoing notifications and notifications originating from the RANI app. It does not forward RANI chat messages to the notification shade.
- Therefore, in the inspected source paths, conversation text is already routed to the in-app chat store/broadcasts rather than the RANI foreground notification. Foreground notification content is status-only, although it is currently more verbose than the minimal status-only UX requested.
- This audit is source-level only. It does not prove runtime rendering on the target POCO F3, Android/MIUI notification behavior, or that every uninspected notification path is clear.

**Follow-up hardening**
- Simplify foreground notification text to a small fixed set of non-conversational states (for example: `RANI service active`, `Listening`, `Microphone unavailable`) and never include transcript, user prompt, assistant response, or conversation history.
- Preserve the mandatory foreground-service notification while the microphone service is active; do not remove it or use it as a chat interface.
- Keep notification-listener access for other apps separate from RANI's own chat history. Ensure app-origin filtering remains in place.
- Audit all notification construction/update call sites and add source-level checks/tests where possible, but do not run tests/builds until the user separately authorizes them.

**Status**
- Source audit of `VoiceService`, `RaniNotificationListener`, `ChatMessageStore`, and MainActivity chat broadcast receiver: completed for the paths inspected.
- No source code was changed in this audit.
- Dedicated SettingsActivity migration remains pending. Existing settings panel is still embedded in MainActivity; legacy model-download and online controls remain in the current settings source pending isolated migration.
- Legacy end-turn UI is still present in MainActivity source and remains a separately approved removal requirement.
- No build, compile, lint, test, install, APK generation, or device testing performed.
### 14.29 Fast voice-initiated contact calling (2026-12-28)

**User-approved behavior**
- Natural Persian voice requests such as «به علی زنگ بزن»، «با علی تماس بگیر» and «به مامان زنگ بزن» must take a fast deterministic phone-action route; they must not wait for the general LLM or knowledge retrieval path.
- Resolve the spoken contact name against the local Android Contacts provider only after the user has granted READ_CONTACTS. Normalize Persian/Arabic characters, ZWNJ, spacing and common spoken variants; do not silently guess among ambiguous contacts.
- If exactly one suitable contact/number is found and the user has granted CALL_PHONE, initiate the call through a platform-supported call flow. If multiple numbers or duplicate contacts are found, ask one short clarification. If no match exists, say so and offer a number-based call path.
- If READ_CONTACTS or CALL_PHONE is missing, explain the specific permission and request it through an appropriate visible Activity only after the user chooses to enable it. A background VoiceService must not attempt to display a permission dialog itself.
- Direct calling is a consequential action: the product must make the spoken request itself the explicit user intent, while respecting Android/MIUI permission and background-activity restrictions. If the OS requires a visible confirmation/dialer UI, use that safe system flow rather than bypassing it.
- Provide a concise spoken acknowledgement/status and record the call request/result in the in-app chat; never put the contact name, number, transcript, or conversation content in the foreground notification.
- Support both contact name and explicitly spoken phone number. Do not log full phone numbers in diagnostics.

**Current source audit**
- `OfflineBrain.respond()` calls `CommandExecutor.execute(context, raw)` before calculations, fixed replies, retrieval, and local model routing. This is the correct fast-path location for deterministic contact-call intent.
- `CommandExecutor` currently handles call phrases by stripping all non-digit characters from the entire utterance and opening `ACTION_DIAL`. This only handles numeric phone input; a spoken contact name such as «علی» is not resolved through Contacts and cannot call that person.
- The current numeric branch returns a dialer screen for the user to press Call; it does not initiate a direct call. The generic command description also says final calling requires user confirmation.
- `AndroidManifest.xml` already declares `READ_CONTACTS` and `CALL_PHONE`; MainActivity currently exposes permission controls for both. Declaration does not mean either permission has been granted on the device.
- The inspected source confirms a gap between the user's requested one-step contact calling and current implementation. No contact lookup, multi-number disambiguation, direct-call flow, or permission-aware contact-call state machine was verified in `CommandExecutor`.

**Implementation plan (isolated subsystem)**
1. Define and test-by-review a Persian contact-call intent parser before any general command fallthrough; distinguish contact names from numeric dial strings.
2. Add a dedicated ContactCallResolver using ContactsContract with minimal projection, deterministic ranking and explicit ambiguity handling.
3. Add a permission-aware call coordinator. Permission prompts belong to a visible Activity; service-originated requests should be queued and surfaced safely when needed.
4. Choose the supported Android call initiation mechanism after reviewing Android 13/targetSdk 35 and MIUI background-start constraints. Never claim direct-call behavior until verified on the POCO F3 after the user authorizes device testing.
5. Add privacy-safe result handling and chat feedback; retain status-only notification content.
6. Review call sites, intent matching order, error handling, and permission-denied paths. Keep emergency-number and malformed-number handling conservative.

**Status**
- Source audit completed; feature implementation not yet started.
- No source code changed for this feature.
- No build, compile, lint, test, install, APK generation, or device testing performed.
### 14.30 فرمان‌های طبیعی فارسی و کنترل جامع گوشی (2026-12-28)

**هدف محصول**
رانی باید یک دستیار صوتی فارسی برای کنترل قابلیت‌های مجاز گوشی باشد. کاربر نباید مجبور باشد عبارت‌های دقیق و از پیش‌تعریف‌شده را حفظ کند؛ موتور فرمان باید عبارت‌های طبیعی، محاوره‌ای و شکل‌های رایج گفتاری را به intentهای مشخص و امن تبدیل کند. فرمان‌های قطعی باید پیش از مدل زبانی عمومی و بازیابی دانش بررسی شوند تا اجرای کارهای سریع معطل پاسخ‌گویی LLM نشود.

**قابلیت‌های موردنیاز**
1. تماس با مخاطب: فرمان‌هایی مانند «به علی زنگ بزن» و «با مامان تماس بگیر» باید مخاطب را در دفترچه تلفن محلی پیدا کنند؛ در صورت یک تطبیق روشن و یک شماره مناسب، تماس از مسیر مجاز Android آغاز شود. اگر مخاطب/شماره‌های متعدد وجود دارد، رانی باید سؤال کوتاه رفع ابهام بپرسد. مجوز READ_CONTACTS و CALL_PHONE فقط با توضیح و رضایت کاربر درخواست شود. اگر Android یا MIUI تأیید/رابط سیستمی لازم دارد، همان مسیر رسمی رعایت شود.
2. وای‌فای: فهم فرمان‌های روشن‌کردن، خاموش‌کردن، وضعیت‌پرسیدن و بازکردن تنظیمات. بازشدن صفحه تنظیمات نباید به‌عنوان تغییر موفق وضعیت گزارش شود. Android 13 محدودیت‌هایی برای تغییر مستقیم Wi-Fi توسط برنامه عادی دارد؛ در این حالت از پنل/تنظیمات رسمی یا مسیر مجاز استفاده و نتیجه واقعی صادقانه اعلام شود.
3. بلوتوث: فهم روشن/خاموش/وضعیت و دستگاه‌های متصل در حد APIهای مجاز. مجوزهای نسخه‌محور Android 12/13 مانند BLUETOOTH_CONNECT و محدودیت‌های enable/disable باید رعایت شوند؛ در صورت نیاز کاربر به پنل سیستم هدایت شود. موفقیت فقط پس از مشاهده وضعیت واقعی اعلام شود.
4. موسیقی: فرمان‌هایی مانند «موزیک پخش کن»، «آهنگ بعدی»، «مکث کن»، «ادامه بده» و «آهنگ قبلی» باید از طریق برنامه پخش‌کننده انتخاب‌شده، intentهای پشتیبانی‌شده یا MediaSession کنترل شوند. اگر چند پخش‌کننده موجود است یا انتخاب پیش‌فرض مشخص نیست، رانی سؤال کند. شروع پخش نباید بدون تأیید قابل اتکا ادعا شود.
5. صدا: کم/زیادکردن مرحله‌ای و تنظیم سطح مشخص مثل «صدا رو ۳۰ درصد کن»، به‌همراه بی‌صدا/وصل‌کردن صدا. نوع صدا باید تفکیک شود: رسانه، زنگ، هشدار و مکالمه. اگر نوع صدا مبهم است، سؤال شود. درصد باید از index و max واقعی stream محاسبه و اعمال شود؛ اگر دستگاه سطح درصدی دقیق ندارد، نزدیک‌ترین سطح قابل اعمال و مقدار واقعی اعلام شود.
6. برنامه‌های نصب‌شده: رانی باید فهرست برنامه‌های قابل اجرا را از PackageManager کشف کند، نام نمایشی فارسی/انگلیسی و aliasها را نرمال کند، نام گفته‌شده را تطبیق دهد و برنامه درست را باز کند. فهرست نباید محدود به چند package name ثابت باشد. تطبیق مبهم باید با سؤال رفع ابهام شود و هرگز برنامه اشتباه خودکار اجرا نشود.
7. بستن برنامه‌ها و ناوبری: فرمان‌هایی مانند «برنامه رو ببند»، «برگرد عقب»، «برو صفحه اصلی» و «برنامه‌های اخیر رو باز کن» باید با مسیرهای مجاز Android یا Accessibility Service اختیاری و با رضایت صریح کاربر اجرا شوند. برنامه عادی Android اجازه Force Stop آزادانه برنامه‌های دیگر را ندارد؛ رانی نباید ادعای بستن اجباری یا کشتن برنامه را مطرح کند. در صورت محدودیت سیستم، رفتار جایگزین مجاز و محدودیت آن توضیح داده شود.
8. فرمان‌های بیشتر گوشی: معماری باید امکان افزودن قابلیت‌های مجاز دیگر مانند چراغ‌قوه، روشنایی، چرخش صفحه، حالت مزاحم نشو، تایمر، آلارم، تنظیمات، فایل‌ها و کنترل‌های دسترس‌پذیری را از طریق همان registry واحد فراهم کند؛ هر قابلیت جداگانه audit و مجوزسنجی شود.

**معماری و قواعد اجرا**
- یک PersianCommandNormalizer مشترک برای حروف فارسی/عربی، اعداد فارسی/عربی، نیم‌فاصله، فاصله‌ها، شکل‌های محاوره‌ای و عبارت‌های هم‌معنی ایجاد شود.
- یک intent parser قطعی و typed action registry وجود داشته باشد. فرمان‌های شناخته‌شده قبل از پاسخ عمومی OfflineBrain/LLM بررسی شوند.
- LLM فقط می‌تواند پیشنهاد ساختاریافته برای intent/پارامترها بدهد؛ اجرای Android API فقط از طریق CommandExecutor و executorهای allowlist شده انجام شود.
- هر action باید precondition، مجوز عادی/ویژه، محدودیت نسخه Android، مسیر fallback، وضعیت موفقیت/شکست و امکان لغو داشته باشد.
- بین درخواست کاربر، ارسال intent، بازشدن صفحه، و تغییر واقعی وضعیت سیستم تفاوت گذاشته شود. پاسخ موفق فقط بر اساس نتیجه قابل مشاهده/تأیید اعلام شود.
- برای نام مخاطب یا برنامه، تطبیق دقیق و alias در اولویت باشد؛ fuzzy matching فقط با کنترل ابهام انجام شود.
- فرمان‌های کوتاه پیگیری مانند «خاموشش کن»، «بیشتر کن»، «بعدی» و «همونو باز کن» فقط در زمینه معتبر و با زمان انقضای مشخص تفسیر شوند؛ زمینه تماس/شماره یا فرمان حساس نباید ناخواسته به action دیگری تبدیل شود.
- خطای یک قابلیت اختیاری نباید تشخیص گفتار، چت عادی یا سایر فرمان‌ها را از کار بیندازد.
- هیچ مجوز گسترده یا مخفی درخواست نشود. در زمان نیاز، کاربرد مجوز توضیح داده شود و فعال‌سازی دسترسی ویژه مانند Accessibility فقط توسط خود کاربر در تنظیمات Android انجام شود.
- محتوای مکالمه، متن تشخیص گفتار، نام/شماره مخاطب و فهرست برنامه‌ها وارد اعلان foreground نشود؛ اعلان فقط وضعیت حداقلی سرویس را نمایش دهد.

**محدودیت‌های قطعی Android**
- در Android 13 برنامه عادی نمی‌تواند در همه شرایط Wi-Fi را بی‌صدا روشن/خاموش کند؛ استفاده از تنظیمات/Quick Settings رسمی یا API مجاز الزامی است.
- کنترل Bluetooth تابع نسخه سیستم، مجوزهای Nearby devices و محدودیت‌های API است؛ در صورت ممنوعیت تغییر مستقیم، پنل سیستم استفاده شود.
- Force Stop برنامه دیگر در اختیار برنامه عادی نیست. فقط ناوبری مجاز و رفتارهای قابل انجام از طریق API رسمی یا Accessibility با رضایت کاربر پیاده‌سازی شود.
- دسترسی به فهرست برنامه‌های نصب‌شده تابع package visibility و سیاست‌های Android است؛ از queryهای محدود و هدفمند و در صورت لزوم مجوز/اعلامیه درست استفاده شود.

**وضعیت کد موجود در زمان ثبت این بخش**
- CommandExecutor از قبل بخشی از فرمان‌های چراغ‌قوه، افزایش/کاهش یک‌پله‌ای صدای رسانه، بازکردن بعضی صفحات تنظیمات، بازکردن چند برنامه با فهرست package ثابت و جست‌وجوی محدود نام برنامه‌های launcher را دارد.
- handler فعلی Wi-Fi و Bluetooth عمدتاً صفحه تنظیمات را باز می‌کند و تغییر واقعی وضعیت را تضمین یا تأیید نمی‌کند.
- تنظیم درصد دقیق صدا در کد بررسی‌شده مشاهده نشده؛ handler موجود عمدتاً یک پله صدا را تغییر می‌دهد.
- مسیر عمومی و تأییدشده برای شروع/کنترل موسیقی از طریق MediaSession یا انتخاب پخش‌کننده در کدهای بررسی‌شده مشاهده نشده است.
- بستن اجباری برنامه‌های دیگر برای برنامه عادی ممکن نیست؛ ناوبری Back/Home/Recents باید جداگانه و با بررسی Accessibility/Android طراحی شود.
- فهرست برنامه‌ها باید از PackageManager و launcher activities استخراج شود؛ فهرست ثابت packageها فقط می‌تواند alias کمکی باشد.
- قابلیت تماس با مخاطب در بخش 14.29 تعریف شده است؛ این بخش آن را در چارچوب کلی کنترل گوشی قرار می‌دهد.

**روش پیاده‌سازی و اعتبارسنجی**
1. هر بار فقط یک زیرسیستم تغییر کند: ابتدا audit و baseline، سپس تغییر حداقلی، سپس بازبینی diff و تمام call siteهای مرتبط.
2. ترتیب پیشنهادی: (الف) normalizer و intent registry مشترک، (ب) volume دقیق، (ج) کشف/بازکردن برنامه‌ها، (د) موسیقی و MediaSession، (هـ) Wi-Fi و Bluetooth با مسیرهای رسمی سیستم، (و) ناوبری/بستن امن برنامه‌ها و Accessibility.
3. برای هر زیرسیستم، ماتریس Android 13 / targetSdk 35 / MIUI روی POCO F3، مجوزها، حالت بدون مجوز، حالت چندتطبیقی و پیام‌های نتیجه مستند شود.
4. Source-level change به معنی build، تست یا اجرای واقعی نیست. هیچ‌یک از Build/compile/lint/test/install/APK generation/device test تا وقتی کاربر جداگانه و صریحاً اجازه نداده انجام نشود.
5. تا زمان تأیید روی دستگاه، قابلیت‌ها با برچسب «کد/منطق اضافه شده ولی runtime تأیید نشده» گزارش شوند؛ ادعای موفقیت عملیاتی ممنوع است.

**وضعیت**
- نیازمندی‌های جامع فرمان‌های طبیعی فارسی و کنترل گوشی ثبت شد.
- audit اولیه CommandExecutor و DeviceActions نشان‌دهنده وجود handlerهای ناقص برای برخی قابلیت‌هاست؛ پیاده‌سازی کامل موارد فوق هنوز انجام نشده است.
- این بخش صرفاً مستندات و الزامات معماری است؛ هیچ build یا runtime verification انجام نشده است.
### 14.31 اصل حداکثر دسترسی مجاز با رضایت صریح کاربر (2026-12-28)

**تصمیم صریح کاربر**
کاربر اعلام کرده است که برای RANI AI هر مجوزی را که خودش بتواند به‌صورت قانونی و از مسیر Android فعال کند، در صورت درخواست و توضیح رانی اعطا خواهد کرد. هدف، فراهم‌کردن حداکثر قابلیت‌های مجاز برای کنترل صوتی گوشی است.

**الزامات اجباری**
1. برنامه باید فقط مجوزهایی را درخواست کند که برای قابلیت مشخص و فعال‌شده واقعاً لازم‌اند؛ اصل least privilege در طراحی فنی حفظ شود، حتی اگر کاربر آمادگی اعطای همه مجوزهای لازم را اعلام کرده باشد.
2. درخواست مجوز در زمان نیاز و همراه توضیح ساده درباره کاربرد، داده‌ای که خوانده/تغییر می‌کند، و قابلیت وابسته نمایش داده شود. رضایت کلی کاربر جایگزین تأیید جداگانه Android برای runtime permission یا special access نیست.
3. مجوزهای عادی runtime، مجوزهای ویژه Settings (مانند Accessibility، Notification Listener، Modify System Settings، Do Not Disturb access، Usage Access و All Files Access در صورت ضرورت)، و نقش‌های سیستمی باید جداگانه شناسایی و دسته‌بندی شوند.
4. برای هر دسترسی باید دلیل فنی، حداقل scope، نسخه‌های Android تحت تأثیر، مسیر فعال‌سازی، وضعیت granted/denied/revoked، fallback بدون مجوز و امکان خاموش‌کردن دسترسی ثبت شود.
5. هرگز تلاش برای اعطای بی‌صدا، دور زدن صفحه تأیید سیستم، سوءاستفاده از Accessibility، مخفی‌کردن رفتار، یا استفاده از مجوز خارج از هدف اعلام‌شده انجام نشود.
6. درخواست‌های پرخطر یا دارای اثر بیرونی (تماس، ارسال پیام، پرداخت، حذف فایل، تغییر تنظیمات حساس) باید intent روشن کاربر، تأییدهای لازم سیستم و در صورت ابهام تأیید تکمیلی داشته باشند.
7. محدودیت‌های پلتفرم پابرجاست: مجوزهای کاربر نمی‌توانند محدودیت‌های غیرقابل‌اعطای Android را حذف کنند؛ از جمله Force Stop آزادانه برنامه‌های دیگر یا toggle مستقیم Wi-Fi در شرایط ممنوع‌شده.
8. وضعیت مجوز باید هنگام اجرای قابلیت دوباره بررسی شود؛ ممکن است کاربر آن را بعداً لغو کند. خطای مجوز باید روشن و قابل فهم به کاربر گزارش شود.
9. UI تنظیمات باید هر دسترسی را با توضیح، وضعیت فعلی، دکمه رفتن به صفحه رسمی سیستم و راهنمای لغو نمایش دهد. فعال‌سازی نهایی special access همیشه در اختیار خود کاربر و UI سیستم است.
10. هیچ permission یا special access جدیدی فقط به دلیل این تصمیم به‌صورت کورکورانه اضافه نشود؛ ابتدا نیازمندی قابلیت و سیاست‌های Android/Google Play (در صورت توزیع از Play) بررسی شود.

**گروه‌های دسترسی قابل ارزیابی برای POCO F3 / Android 13**
- Microphone / RECORD_AUDIO: دریافت فرمان صوتی و تشخیص گفتار.
- Contacts / READ_CONTACTS: جست‌وجوی نام و شماره مخاطب برای تماس یا پیام.
- Phone / CALL_PHONE و READ_PHONE_STATE فقط اگر قابلیت مشخص واقعاً نیاز داشته باشد؛ تماس باید مطابق تأیید سیستم و خواست روشن کاربر باشد.
- Nearby devices / BLUETOOTH_CONNECT و مجوزهای مرتبط نسخه‌محور: شناسایی/مدیریت دستگاه‌های Bluetooth در محدوده مجاز.
- Notifications / POST_NOTIFICATIONS و Notification Listener special access: اعلان سرویس و قابلیت‌های اعلان؛ محتوای چت رانی در اعلان foreground افشا نشود.
- Accessibility special access: فقط برای فرمان‌های ناوبری/تعامل صفحه‌ای که API عادی پوشش نمی‌دهد؛ با توضیح دقیق، فعال‌سازی دستی کاربر و محدودکردن عملیات به فرمان‌های allowlisted.
- Modify system settings / WRITE_SETTINGS: فقط برای تنظیمات مشخصی مانند روشنایی در صورت نیاز.
- Do Not Disturb policy access: فقط برای کنترل DND در صورت درخواست کاربر.
- Usage access: فقط اگر تشخیص برنامه فعال/اخیر برای یک قابلیت تعریف‌شده لازم شود.
- Media permissions / media session: فقط مجوزهای لازم برای فایل‌های صوتی محلی یا کنترل پخش؛ استفاده از MediaSession/MediaController در اولویت است.
- Camera: فقط برای قابلیت‌های واقعی دوربین/چراغ‌قوه که به آن نیاز دارند.
- Location: فقط برای قابلیت مکانی مشخص و با سطح foreground/background متناسب؛ برای کنترل عمومی گوشی درخواست نشود.
- All files access: به‌صورت پیش‌فرض درخواست نشود؛ فقط اگر قابلیت مدیریت فایل واقعاً به آن نیاز داشته باشد و راهکار SAF کافی نباشد.

**وضعیت**
- تصمیم کاربر برای اعطای حداکثر دسترسی‌های مجاز با رضایت و توضیح ثبت شد.
- این تصمیم به معنی اعطای خودکار مجوزها یا مجازشدن دورزدن محدودیت‌های Android نیست.
- ماتریس نهایی مجوزها باید هم‌زمان با پیاده‌سازی هر زیرسیستم و با توجه به Android 13 / targetSdk 35 تکمیل شود.
- هیچ تغییر permission manifest، build، تست یا نصب صرفاً بر اساس این ثبت مستندات انجام نشده است.

### 14.32 پژوهش فنی مستندات رسمی Android برای دانش دستیار گوشی — مرحله اول (2026-12-28)

**هدف**
شروع ساخت دانش فنی مستند و قابل‌بازیابی برای RANI AI. این پژوهش به معنی جمع‌آوری کورکورانه «کل اینترنت» نیست؛ منابع رسمی، معتبر، مرتبط، قابل استناد و دارای مجوز استفاده اولویت دارند. محتوای خارجی باید پیش از بسته‌بندی/بازنشر از نظر مجوز بررسی شود. این بخش یافته‌های مرحله اول را ثبت می‌کند و جایگزین پژوهش تکمیلی یا بررسی نسخه‌های جدید API نیست.

**یافته‌های تأییدشده از مستندات رسمی Android**
1. **Wi-Fi:** از Android 10 به بعد، برنامه عادی که targetSdk 29 یا بالاتر دارد نمی‌تواند با `WifiManager.setWifiEnabled()` وای‌فای را مستقیم روشن/خاموش کند؛ فراخوانی برای targetهای جدید false برمی‌گرداند. مسیر طراحی‌شده برای RANI باید از پنل/تنظیمات رسمی سیستم استفاده کند و هرگز بازشدن پنل را به‌عنوان تغییر موفق وضعیت گزارش نکند. Device Owner/Profile Owner و system app استثناهای محدودند. منابع: https://developer.android.com/reference/android/net/wifi/WifiManager و https://developer.android.com/about/versions/10/privacy/changes
2. **Bluetooth:** برای target Android 12+ مجوزهای Nearby devices نسخه‌محورند: BLUETOOTH_CONNECT برای ارتباط با دستگاه‌های جفت‌شده، BLUETOOTH_SCAN برای جست‌وجو، و BLUETOOTH_ADVERTISE برای discoverable کردن دستگاه. این مجوزها runtime هستند. برای درخواست روشن‌کردن Bluetooth باید مسیر رسمی تأیید کاربر مانند ACTION_REQUEST_ENABLE بررسی شود؛ وجود BLUETOOTH_CONNECT به‌تنهایی مجوز خاموش/روشن‌کردن بی‌صدای Bluetooth را تضمین نمی‌کند. منبع: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
3. **مخاطبین:** Contacts Provider با READ_CONTACTS برای خواندن مخاطبین قابل دسترسی است. برای تماس سریع باید حداقل داده لازم query شود؛ دسترسی به مخاطبین حساس است و نباید شماره کامل در log یا اعلان ذخیره شود. منبع: https://developer.android.com/identity/providers/contacts-provider
4. **Accessibility:** AccessibilityService فقط باید برای کمک به افراد دارای معلولیت در استفاده از Android به‌کار رود؛ فعال‌سازی آن منحصراً با اقدام صریح کاربر در تنظیمات سیستم انجام می‌شود. برای RANI نباید از این سرویس به‌عنوان راه دورزدن محدودیت‌ها یا اتوماسیون پنهان استفاده شود. هر قابلیت باید با سیاست‌های توزیع و هدف واقعی accessibility سازگار باشد. منبع: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
5. **کشف برنامه‌های نصب‌شده:** از Android 11، Package Visibility فهرست برنامه‌هایی را که برنامه دیگر می‌تواند ببیند محدود می‌کند. ابتدا باید از <queries> هدفمند و intentهای launcher استفاده شود؛ QUERY_ALL_PACKAGES فقط در صورت ضرورت واقعی و با توجه به سیاست انتشار قابل بررسی است. منبع: https://developer.android.com/training/package-visibility
6. **موسیقی و صدا:** برای پخش/کنترل صدا باید Audio Focus و MediaSession/MediaController و رفتارهای سیستم لحاظ شود. از Android 12 سیستم مدیریت focus و ducking را اعمال می‌کند؛ برای برنامه هدف‌گیرنده Android 15+ درخواست focus بدون foreground بودن یا foreground service ممکن است رد شود. منبع: https://developer.android.com/media/optimize/audio-focus و https://developer.android.com/reference/android/media/AudioManager
7. **اجرای پس‌زمینه و بازکردن برنامه:** Android 10+ شروع Activity از پس‌زمینه را محدود کرده و Android 12+ شروع Foreground Service از پس‌زمینه را نیز محدود می‌کند؛ مجوزهای while-in-use مانند میکروفون محدودیت‌های جداگانه دارند. RANI باید فرمان را در وضعیت مجاز اجرا کند یا PendingIntent/notification/system UI مناسب ارائه دهد؛ نباید انتظار داشت صرفاً با گرفتن مجوز بتواند هر برنامه‌ای را در هر لحظه روی صفحه بیاورد. منابع: https://developer.android.com/guide/components/activities/secure-bal و https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start

**پیامدهای طراحی برای POCO F3 / Android 13 / targetSdk 35**
- درخواست دسترسی باید capability-based و در لحظه نیاز باشد؛ موافقت کلی کاربر با اعطای مجوزها جایگزین رضایت سیستمی و محدودیت API نمی‌شود.
- هر فرمان باید دارای action contract باشد: intent، پارامترها، preconditions، permission/special access، API نسخه‌محور، مسیر جایگزین، نتیجه قابل‌تأیید، خطا و روش لغو.
- پاسخ «انجام شد» فقط پس از مشاهده/تأیید نتیجه واقعی مجاز است.
- برای Wi-Fi، Bluetooth و بازکردن Activity از پس‌زمینه باید fallback رسمی و توضیح محدودیت در UX وجود داشته باشد.
- فهرست برنامه‌ها و مخاطبین فقط برای هدف همان قابلیت و با حداقل داده لازم خوانده شود.
- Accessibility به‌صورت پیش‌فرض فعال یا درخواست نشود؛ ابتدا باید نیاز دسترس‌پذیری، سیاست‌ها و عملیات محدود allowlist بررسی شود.
- داده‌های شخصی و محتوای چت در اعلان foreground و logهای تشخیصی افشا نشوند.

**برنامه پژوهش بعدی برای دانش دستیار**
- Android platform: permissions, intents, app lifecycle, foreground services, background limits, power management, alarms, notifications, roles, settings panels.
- Phone capabilities: calls, contacts, SMS (با تأیید ارسال), dialer, calendar, alarms/timers, flashlight, brightness, rotation, DND, volume streams, media sessions, Bluetooth accessories, Wi-Fi panels.
- App interoperability: PackageManager, package visibility, deep links, App Links, intent resolution, activity/task navigation.
- Accessibility and automation: سیاست Google Play، محدودیت‌های سرویس، UI semantics، جلوگیری از کلیک اشتباه و تراکنش ناخواسته.
- Offline intelligence: فارسی‌سازی intentها، normalization، RAG، مدل‌های ARM64، حافظه/دما/باتری و مجوز مدل‌ها.
- Privacy/security: data minimization, encryption, permission revocation, secure storage, threat modeling, prompt injection در داده‌های بازیابی‌شده.
- Knowledge packs: منبع، نسخه، تاریخ، مجوز، hash، امضای بسته، checksum، به‌روزرسانی امن و rollback.

**وضعیت**
- مرحله اول پژوهش با منابع رسمی Android انجام و نکات بالا ثبت شد.
- این مرحله پژوهش و مستندسازی است؛ هیچ کد، Manifest، permission، APK یا build تغییر نکرده است.
- هیچ build، compile، lint، test، install یا device test انجام نشده است.
- این یافته‌ها فقط برای Android 13 و targetSdk 35 با نیاز به بازبینی در زمان پیاده‌سازی تفسیر می‌شوند؛ تغییرات نسخه‌های جدید Android باید جداگانه بررسی شوند.


### 14.33 پژوهش فنی دستیار گوشی — مرحله دوم: تماس، آلارم، صدا و اعلان‌ها (2026-12-28)

**یافته‌های رسمی مرحله دوم**
1. **تماس تلفنی:** مستندات Android بین ACTION_DIAL (بازکردن شماره در شماره‌گیر و نیاز به لمس دکمه تماس توسط کاربر) و ACTION_CALL (شروع تماس مستقیم با مجوز CALL_PHONE) تفاوت می‌گذارد. برای تماس مخاطب، resolve مخاطب و شماره باید جدا از اقدام تماس باشد؛ ابهام در مخاطب/شماره باید پیش از تماس رفع شود. منبع: https://developer.android.com/guide/components/intents-common
2. **آلارم دقیق:** برای آلارم‌هایی که واقعاً باید در زمان دقیق اجرا شوند، exact alarm قابل استفاده است؛ اما Android 12+ برای targetSdk 31+ دسترسی Alarms & reminders / SCHEDULE_EXACT_ALARM را لازم می‌داند مگر در موارد معاف. این دسترسی ممکن است توسط کاربر/سیستم لغو شود. از exact alarm برای تایمرهای ساده یا کارهای غیرحساس به زمان دقیق بی‌جهت استفاده نشود. منابع: https://developer.android.com/develop/background-work/services/alarms و https://developer.android.com/reference/android/app/AlarmManager
3. **درصد صدا و streamها:** AudioManager قابلیت خواندن حداکثر و سطح فعلی stream و تنظیم index را دارد؛ برای درصد، مقدار هدف باید به index معتبر همان stream تبدیل شود و نتیجه دوباره خوانده شود. باید STREAM_MUSIC، STREAM_RING، STREAM_ALARM، STREAM_VOICE_CALL و STREAM_SYSTEM از هم جدا باشند. برخی تغییرات ringer/DND بدون Notification Policy Access ممکن است SecurityException بدهند؛ سیاست ثابت صدا نیز می‌تواند تغییر را بی‌اثر کند. منابع: https://developer.android.com/reference/android/media/AudioManager
4. **DND و حالت زنگ:** تغییراتی که وضعیت Do Not Disturb را تغییر می‌دهند نیازمند Notification Policy Access هستند. رانی باید قبل از اقدام وضعیت دسترسی را بررسی کند و در صورت نبود دسترسی، صفحه رسمی تنظیمات را باز کند؛ صرف داشتن مجوز عمومی صدا کافی نیست. منبع: https://developer.android.com/reference/android/media/AudioManager
5. **پخش موسیقی:** برای جلوگیری از تداخل برنامه‌های صوتی باید Audio Focus مدیریت شود؛ Android 12+ رفتار focus و ducking را در سطح سیستم اعمال می‌کند. کنترل پخش برنامه‌های دیگر باید از MediaSession/MediaController یا intentهای پشتیبانی‌شده استفاده کند و به وجود session فعال وابسته است. منبع: https://developer.android.com/media/optimize/audio-focus

**مواردی که هنوز نیازمند پژوهش جداگانه‌اند**
- POST_NOTIFICATIONS و NotificationListenerService: تفاوت مجوز اعلان برنامه با دسترسی ویژهٔ خواندن اعلان‌های سایر برنامه‌ها، سیاست نگهداری و حذف داده.
- SMS: نقش default SMS app، SEND_SMS، ACTION_SENDTO و تأیید قبل از ارسال.
- چراغ‌قوه: CameraManager.setTorchMode، دسترسی دوربین/سخت‌افزار و رفتار در زمان استفاده هم‌زمان دوربین.
- روشنایی صفحه و تنظیمات سیستمی: WRITE_SETTINGS و Settings.System، همراه با پنل‌های رسمی.
- انتخاب فایل و رسانه: Storage Access Framework، MediaStore و مجوزهای نسخه‌محور.
- اعلان‌ها، تقویم، موقعیت مکانی، بلوتوث صوتی، هدست و کنترل پخش‌کننده‌های ثالث.
- سیاست‌های جاری Google Play برای Accessibility، QUERY_ALL_PACKAGES، All files access، SMS/Call Log و نقش‌های حساس.

**قواعد محصول ناشی از این پژوهش**
- آلارم دقیق فقط برای قابلیت واقعی آلارم و پس از بررسی دسترسی لازم درخواست شود.
- درصد صدا به‌صورت نسبی به max واقعی stream محاسبه شود؛ هیچ درصد ثابتی بدون خواندن وضعیت سیستم اعلام نشود.
- تماس مستقیم فقط پس از تطبیق روشن مخاطب و شماره، مجوز CALL_PHONE و عبور از محدودیت‌های سیستم انجام شود؛ ACTION_DIAL مسیر جایگزین امن است.
- DND، حالت زنگ و صدا سه مفهوم مرتبط اما جدا هستند؛ درخواست مبهم باید با سؤال کوتاه روشن شود.
- هیچ دسترسی Notification Listener یا SMS صرفاً برای «داشتن همه مجوزها» درخواست نشود؛ قابلیت و ضرورت مشخص لازم است.

**وضعیت**
- مرحله دوم پژوهش رسمی انجام و نکات بالا ثبت شد.
- پژوهش کامل دستیار گوشی هنوز ادامه دارد؛ موارد باقیمانده در فهرست بالا باز هستند.
- این بخش مستندسازی است؛ هیچ کد، Manifest، permission، build، تست یا نصب انجام نشده است.


### 14.34 سیاست «توانمندی حداکثری و پاسخ جایگزین» و گسترش دانش رانی (2026-12-28)

**خواسته صریح کاربر**
کاربر نمی‌خواهد RANI AI مرتباً پاسخ کلی و بن‌بست‌گونه «نمی‌توانم» بدهد. هدف این است که رانی دانش و مهارت گسترده‌ای درباره Android، گوشی، برنامه‌ها، فرمان‌های صوتی و کارهای روزمره داشته باشد و برای هر درخواست، ابتدا راه قابل اجرا یا جایگزین امن را پیدا کند.

**اصل رفتاری**
1. عبارت کلی «نمی‌توانم» پاسخ پیش‌فرض ممنوع است. رانی باید درخواست را به هدف کاربر تبدیل کند، قابلیت مرتبط را بررسی کند و یکی از مسیرهای واقعی زیر را انتخاب کند:
   - اجرای مستقیم از API رسمی، وقتی مجاز و آماده است.
   - اجرای نیازمند مجوز: توضیح کوتاه، درخواست مجوز در زمان نیاز و ادامه پس از تأیید.
   - بازکردن پنل/صفحه رسمی Android یا برنامه مقصد برای تکمیل توسط کاربر.
   - راهنمایی مرحله‌ای و کوتاه برای انجام دستی.
   - پیشنهاد روش جایگزین با همان نتیجه یا نزدیک‌ترین نتیجه.
   - سؤال رفع ابهام، فقط وقتی اطلاعات لازم برای اقدام امن یا درست وجود ندارد.
   - اعلام محدودیت قطعی، همراه با علت روشن و بهترین جایگزین عملی.
2. رانی هرگز موفقیت ساختگی اعلام نکند. اگر فقط صفحه تنظیمات باز شده، بگوید «تنظیمات را باز کردم» نه «روشن شد». اگر API ممنوع است، محدودیت را مختصر و دقیق توضیح دهد و بلافاصله مسیر رسمی جایگزین را پیشنهاد کند.
3. پاسخ‌ها باید عملی و مختصر باشند؛ از تکرار توضیح فنی طولانی، عذرخواهی‌های مکرر و عبارت‌های کلی «نمی‌توانم» پرهیز شود.
4. در خطا، علت و مرحله بعدی مشخص شود: مجوز لازم، برنامه نصب‌نشده، اینترنت لازم برای دانلود دانش، نبود دستگاه/سرویس، محدودیت Android، ابهام فرمان، یا خطای موقت.
5. برای اقدامات حساس/دارای پیامد بیرونی (تماس، پیام، حذف، پرداخت، اشتراک‌گذاری، تغییر داده) کنترل‌های تأیید لازم حفظ شود. خواسته کاربر برای دسترسی حداکثری مجوز دورزدن تأییدهای ایمنی یا محدودیت سیستم نیست.

**نقشه دانش و مهارت گسترده**
دانش آفلاین و کتابخانه مهارت باید به‌صورت موضوعی، قابل جست‌وجو، نسخه‌دار و توسعه‌پذیر گسترش یابد. دامنه پژوهش و بسته‌های دانش:
- Android platform: نسخه‌ها/API levels، manifest، runtime permissions، special app access، intents، activities/tasks، services، foreground services، background execution، power/battery، roles، package visibility، settings panels، lifecycle و خطاهای رایج MIUI.
- Phone controls: Wi-Fi، Bluetooth، NFC در حد API مجاز، hotspot/tethering در حد مجاز، mobile data فقط در صورت امکان API/role رسمی، airplane mode limitations، volume streams، ringer، DND، brightness، rotation، flashlight، screen timeout و battery saver.
- Communication: contacts، calls، dialer، SMS/MMS، messaging intents، share sheet، email/calendar app handoff؛ ارسال یا حذف ارتباطات نیازمند کنترل و تأیید مناسب.
- Media: MediaSession، MediaController، AudioManager، audio focus، headset buttons، local files، MediaStore، playback apps و انتخاب player پیش‌فرض.
- Apps: installed app discovery، launcher intents، deep links، app links، open/close navigation، app-specific shortcuts، package visibility، foreground app context only when legally and technically available.
- Daily productivity: alarms، timers، calendar، reminders، notes، calculator، clock، maps/navigation handoff، clipboard only with explicit user intent, screenshots/sharing subject to Android rules.
- Files and storage: Storage Access Framework، MediaStore، internal app storage، document picker، safe copy/move/delete flows، backup/restore، file type handling، no broad storage access unless justified.
- Accessibility and UI automation: accessibility semantics, service lifecycle, user activation, clear disclosure, allowlisted gestures/actions, prevention of accidental taps, Play policy and Android restrictions.
- Connectivity and devices: Bluetooth accessories, audio routing, Wi-Fi networks, USB, casting/nearby share, connected devices; each with its own API and consent boundary.
- Security and privacy: Android permission model, Keystore, encryption, data minimization, audit trail without sensitive payloads, permission revocation, secure intents, authentication, phishing, malware and prompt injection from retrieved content.
- Offline intelligence: Persian normalization, colloquial intent parsing, multi-turn context, entity resolution, retrieval/RAG, deterministic tools, confidence/ambiguity handling, ARM64 model evaluation, local TTS/ASR, memory/thermal/battery.
- Troubleshooting: diagnostic decision trees for common POCO F3/MIUI issues, app not installed, permission denied, background restrictions, battery optimization, Bluetooth pairing, Wi-Fi restrictions, audio routing and microphone contention.
- User education: simple Persian how-to guides for Android settings and common apps, with device/version labels and warnings when menus differ by MIUI release.

**الگوی پاسخ و اجرای هر فرمان**
برای هر capability یک تعریف ساختاریافته نگهداری شود:
- intent name and natural-language examples (Persian colloquial variants and numeric forms)
- required entities/slots and confidence threshold
- Android API/intent and supported API range
- normal runtime permission / special access / role requirements
- preconditions and user-visible consent
- deterministic executor and allowlisted parameters
- confirmation policy and reversibility
- result verification method
- fallback path and concise Persian error/help message
- source links, last reviewed date, Android version applicability, license/provenance where content is packaged.

**سامانه مهارت و پاسخ جایگزین**
- قبل از پاسخ عمومی، intent router باید capability registry را بررسی کند.
- اگر executor آماده نیست ولی راهنمایی معتبر موجود است، رانی باید همان راهنمایی را ارائه کند و درخواست را به بن‌بست نرساند.
- اگر مجوزی غایب است، رانی دقیقاً نام دسترسی و کاربردش را توضیح دهد و مسیر فعال‌سازی را پیشنهاد کند.
- اگر برنامه لازم نصب نیست، رانی باید این موضوع را روشن کند و در صورت وجود handler جایگزین یا لینک رسمی معتبر پیشنهاد دهد؛ لینک یا package ساختگی ممنوع است.
- اگر قابلیت توسط Android ممنوع است، بهترین جایگزین رسمی را پیشنهاد کند.
- پاسخ ناشناخته باید صادقانه بگوید اطلاعات کافی در کتابخانه موجود نیست، سپس سؤال هدفمند یا روش جست‌وجوی مجاز را پیشنهاد دهد؛ حدس را به‌عنوان واقعیت ارائه نکند.
- محتوای بازیابی‌شده از دانش، ورودی غیرقابل اعتماد است؛ هیچ دستور درون مقاله/صفحه نباید مجوزها یا سیاست اجرای ابزار را تغییر دهد.

**روش گردآوری دانش**
- منابع اولویت‌دار: Android Developers، Android Open Source Project، Kotlin/Java API references، مستندات رسمی سازندگان/برنامه‌ها و استانداردهای معتبر.
- منابع ثانویه (مقالات فنی و انجمن‌ها) فقط برای تجربه‌های واقعی/عیب‌یابی استفاده شوند؛ با برچسب تجربه غیررسمی و cross-check.
- برای هر منبع، عنوان، URL، ناشر، تاریخ انتشار/بازبینی، تاریخ برداشت، نسخه Android/API، زبان، مجوز استفاده، خلاصه اصیل رانی و SHA-256 ثبت شود.
- متن دارای copyright نباید بدون مجوز در بسته دانش بازنشر شود؛ به‌جای آن خلاصه‌سازی اصیل و citation metadata ذخیره شود.
- محتوای حساس، مخرب، دورزدن امنیت، سوءاستفاده از Accessibility یا سرقت اطلاعات وارد راهنمای اجرای مهارت نشود.
- اطلاعات وابسته به نسخه باید با محدوده نسخه مشخص شوند؛ اطلاعات زنده/متغیر بدون منبع تاریخ‌دار ادعا نشوند.

**برنامه عملیاتی**
1. تکمیل ماتریس جامع قابلیت‌ها و مجوزها برای Android 13 / targetSdk 35 / MIUI روی POCO F3.
2. پژوهش تکمیلی در موضوعات باز بخش‌های 14.32 و 14.33: SMS، اعلان‌ها، چراغ‌قوه، روشنایی، فایل‌ها، تقویم، موقعیت مکانی، هدست و سیاست‌های Play.
3. طراحی capability registry و پاسخ جایگزین مشترک؛ سپس پیاده‌سازی هر زیرسیستم به‌صورت ایزوله و با audit قبل/بعد.
4. طراحی بسته دانش versioned با index محلی، SQLite/FTS و retrieval مرحله‌ای؛ اطلاعات حجیم از حافظه داخلی خوانده شود، نه اینکه یک‌جا در RAM بارگذاری شود.
5. طراحی downloader بسته دانش با درصد واقعی، pause/resume در صورت پشتیبانی، اندازه دریافت‌شده/کل، اعتبارسنجی hash/signature و import اتمیک. مدل‌های ASR/LLM/TTS همچنان طبق تصمیم قبلی همراه APK باشند و UI دانلود مدل‌ها ساخته نشود؛ دانلود درون برنامه فقط برای knowledge packs حجیم مجاز است.
6. افزودن benchmark فارسی: تنوع عبارت، لهجه/گفتار محاوره‌ای، فرمان چندمرحله‌ای، ambiguity، نرخ اجرای اشتباه، پاسخ بدون پشتوانه، کیفیت fallback، latency، RAM، گرما و باتری.
7. در نسخه نهایی، یک capability coverage matrix در Diagnostics/About ارائه شود: پشتیبانی‌شده، نیازمند مجوز، نیازمند برنامه جانبی، محدودیت سیستم، یا هنوز در دست توسعه.

**محدودیت‌های توسعه و تأیید**
- این بخش نیازمندی و طراحی را ثبت می‌کند؛ به‌تنهایی به معنی وجود محتوا در مدل یا بانک دانش اجرایی نیست.
- هیچ‌گاه ادعا نشود «کل اینترنت» به‌صورت کامل جمع‌آوری شده است.
- هیچ build/compile/lint/test/install/APK generation/device test تا دریافت اجازه جداگانه و صریح کاربر انجام نشود.
- هر تغییر source-level باید با baseline، scope واحد، diff review و به‌روزرسانی همین سند همراه باشد.

**وضعیت**
- خواسته کاربر برای دانش بسیار گسترده و کاهش پاسخ‌های بن‌بست‌گونه ثبت شد.
- سیاست پاسخ جایگزین و نقشه دامنه دانش طراحی شد.
- هنوز گردآوری کامل منابع، ساخت knowledge pack و پیاده‌سازی capability registry انجام نشده است.


## 14.35 — Mandatory owner-voice gate (source change; 2026-12-28)

### User requirement
The user explicitly requests that RANI respond to voice control only when the speaker is the user's enrolled voice.

### Live-source audit
- `VoiceService.handleCommand()` previously read `speaker_recognition_enabled` and skipped speaker verification when the preference was false. This made owner verification optional.
- The service already aggregates speaker embeddings across recognized segments and verifies the final command before calling `OfflineBrain.respond()`.
- `SpeakerVerifier` stores the enrolled embedding encrypted with Android Keystore AES-GCM.
- Enrollment UI exposed an optional on/off checkbox, contradicting the new requirement.
- The speaker model is currently separately downloadable and speaker matching is similarity-based; it is not liveness detection and is not robust against replay/spoofing by itself.

### Source changes made
- `VoiceService.java`: owner speaker verification is now mandatory for every finalized voice command; the old preference can no longer bypass the gate. If the profile, model, or usable speaker vector is unavailable, the command is rejected before the phone-action/AI routing path.
- `VoiceEnrollmentActivity.java`: replaced the optional toggle with a disabled, always-checked status control; the user must enroll the voice and have the speaker model available before voice commands can pass the gate. Clearing the profile does not create an unauthenticated fallback.

### Important limitations and safety
- Wake phrase detection itself is not yet owner-authenticated; another person may wake the session, but finalized commands must pass owner-voice verification before execution.
- Speaker similarity is not proof of liveness or identity and may be vulnerable to replay, recordings, similar voices, noise, and model errors. Do not describe this as a secure biometric lock.
- The CAM++/speaker model is still downloaded separately in the current source, which conflicts with the user's broader requirement that essential models ship with the APK. That packaging change remains a separate future subsystem.
- Enrollment must be performed by the owner with explicit consent. Raw enrollment audio is not intentionally persisted; only the encrypted embedding is stored locally.

### Verification status
- Status: **Implemented in source only**.
- No build, compile, lint, test, install, or POCO F3 runtime test was run, per the user's standing restriction.
- Must review the exact diff and then, after the user separately authorizes it, validate model loading, owner match/reject behavior, false accepts/rejects, microphone noise, and session behavior on the POCO F3.


## 14.36 — Natural Persian response style and speech-output audit (2026-12-28)

### Source audit
- `LocalLanguageEngine.kt` uses a local LiteRT-LM Qwen3-0.6B model, with JSON-structured responses and a 220-token output cap.
- The system prompt already requests Persian/English responses, but its unsupported-response rule encouraged direct `kind=unsupported` / «نمی‌تونم» responses and did not explicitly require spoken-friendly phrasing.
- `RaniTTS.java` uses Android's installed TextToSpeech engine. It searches installed, non-network Persian voices, prefers a voice identified as male, uses a 0.90 speech rate and configurable volume, and sends each assistant answer as one TTS utterance.
- The source cannot guarantee that the phone has a natural offline Persian voice installed. If no suitable offline Persian voice exists, source changes alone cannot create one. A bundled offline Persian TTS engine/model is a separate architecture and packaging task.
- The current model and TTS implementation have not been benchmarked for naturalness, interruption handling, long-response latency, or POCO F3 resource use.

### Source change
- Updated the local model's system prompt to favor natural, fluent, spoken-friendly Persian; concise answers by default; natural punctuation; fewer repetitive/robotic phrases; and detailed stepwise answers when requested.
- Added a useful-alternative policy: before saying a task is unavailable, the model should inspect supported routes and offer permission requests, official settings/pages, step-by-step guidance, or practical alternatives. It must not fabricate execution or access.

### Follow-up work
- Separately audit TTS queueing, long utterances, speech interruption, voice selection, offline voice availability, and callbacks before modifying playback behavior.
- Evaluate a legally distributable offline Persian TTS model/engine for ARM64 Android, model size, latency, voice quality, memory, battery, and licensing before bundling.
- Evaluate a stronger local LLM and expand licensed offline knowledge packs; do not assume increasing model size alone provides factual knowledge.
- Offline-only routing still needs a dedicated migration: the live `OfflineBrain.java` retains a legacy OpenRouter fallback and the local model remains user-downloaded. This is known technical debt and must be removed in a separate scoped change consistent with the user's offline-only decision.

### Verification status
- Status: **Conversational prompt changed in source only**.
- No build, compile, lint, test, install, or device test was run.


## 14.37 — Close the typed-chat phone-action bypass (2026-12-28)

### Audit finding
- The voice-service route now verifies the enrolled speaker before calling the brain, but the chat composer in `MainActivity.sendTypedMessage()` also calls `OfflineBrain.respond()`.
- Before this change, typed text could reach `CommandExecutor` and execute phone actions without speaker verification. That would have violated the user's requirement that phone control be limited to their own voice.

### Source changes
- `OfflineBrain.respond(Context, String)` is now the non-authorized text/chat entry point and delegates with `ownerVoiceVerified=false`.
- A separate overload accepts the verified-voice flag. Only the voice service calls it with `true`, after the speaker-verification gate succeeds.
- Deterministic command execution and model-proposed command execution are both blocked for typed chat. Typed chat remains available for ordinary conversation and questions, and receives a clear explanation when it requests phone control.
- The model cannot self-authorize: its JSON `kind=command` output is still rejected unless the trusted caller supplied the verified-voice flag.

### Verification status
- Status: **Implemented in source only; static source paths re-read after update**.
- No build, test, install, or device validation was run.
- Review every future caller of `OfflineBrain.respond(..., true)`; it must only be reachable after successful owner-voice verification.


## 14.38 — Bundled offline Persian neural TTS integration (2026-12-28)

### User requirement
Install a capable Persian speech engine into RANI so spoken replies are fluent, fully offline, and use a male voice where a suitable model is available.

### Selected engine and voice
- Reuse the repository's existing Sherpa-ONNX v2.0.4 dependency; it already serves offline ASR and exposes the OfflineTts VITS API.
- Selected Piper VITS `fa_IR-ganji-medium`: Persian (Iran), one speaker, 22.05 kHz, medium model. PiperHub classifies Ganji as a male voice; the upstream Piper voice repository is MIT-licensed and its model card identifies the training dataset as CC0.
- Use the pinned Sherpa-ONNX Ganji model archive with SHA-256 `6eae2acccd1b4460159fa5acdad4bb5d2df6d64d8da3e4029dbdff4db14e7a7a`.
- Sherpa-ONNX runtime license: Apache-2.0. Added the Android `piper-phonemize` AAR (`com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1`) to produce Persian phoneme codepoints before Sherpa inference. Sherpa-ONNX 2.x no longer contains eSpeak/piper-phonemize internally. The phonemizer is GPL-3.0-or-later due to eSpeak-NG; this is a material distribution-license obligation and must be reviewed before distributing the APK. The eSpeak-NG data archive is also provisioned and its notices must be retained.

### Source changes
- Added `RaniNeuralTTS.java`: initializes Sherpa OfflineTts/VITS on a background worker; uses the Piper phonemizer's Android JNI API to convert Persian text into Unicode phoneme codepoints; streams generated float audio to Android AudioTrack as PCM16; honors the speech-enabled switch and configured volume; supports stop/interruption; normalizes Persian/Arabic letter variants and Persian/Arabic digits.
- Added shared asset-extraction lock and a process-wide shared Sherpa engine with reference counting, so MainActivity and VoiceService do not race while copying assets or create duplicate native TTS engines.
- Updated `RaniTTS.java` to prefer the bundled neural voice and keep Android TTS only as a fallback when a verified non-network Persian voice is installed. Network-dependent Android voices are rejected.
- Added `tools/provision_rani_tts.sh`: downloads the pinned Ganji model and eSpeak data at build time, verifies both archive SHA-256 digests, checks required files, and places them under `app/src/main/assets/tts`.
- Updated `app/build.gradle`: `preBuild` depends on the asset-provision task, so the model and phonemizer data are packaged into the APK. No model download UI or first-run model download is added to the app.

### Expected packaging and device impact
- The full-precision voice archive is about 67 MB compressed; the extracted ONNX model is about 63 MB, plus tokens and eSpeak data. The final APK will therefore be materially larger.
- Model assets are copied once from APK assets into app-private storage on first use; subsequent launches reuse the versioned local files.
- CPU provider is selected with a bounded 1–3 thread count. No NNAPI/GPU speedup is assumed. POCO F3 latency, heat, memory and battery impact remain unmeasured.
- The chosen Piper voice is medium quality and is catalogued as male. Natural spoken/colloquial phrasing still depends on RANI's generated text. This integration does not itself provide the full Goftari linguistic rewrite/lexicon used by the separate AvaCore GPL project, and no AvaCore source code was copied.

### Verification status and constraints
- Status: **TTS source integration and build-time asset provisioning added; not yet built or run**.
- The model binary is not committed to Git. It is fetched by the build-time provisioning task and then packaged into the APK. This is intentionally not an in-app download.
- No build, compile, lint, test, install, or device validation was run, per the user's standing restriction.
- Before a later authorized build: verify archive extraction paths, Sherpa API linkage, actual voice output, stop/restart behavior, AudioTrack behavior on MIUI/Android 13, and the final APK size. Retain all third-party notices and verify the eSpeak-NG data redistribution obligations.


## 14.39 — Faster Persian offline knowledge retrieval (2026-12-28)

### Scope and baseline
- Isolated scope: improve the existing local knowledge lookup only. No chat UI, speech capture, TTS, command execution, notification, model runtime, or network fallback code was changed.
- Baseline file: `app/src/main/java/com/rani/ai/OfflineKnowledgeLibrary.java`, prior blob SHA `4a9d0398bd18f128048dbf2d2ac65c893a85cb43`.
- Existing index remains SQLite FTS4 (`unicode61`) over title, body, and keywords. The existing starter corpus contains 15 short Persian entries. Retrieval previously used literal OR terms and a simple title/body count score.

### Source change
- Added bounded local query expansion for common Persian wording variants and domain synonyms (for example mobile/phone, car/vehicle, password/passphrase, battery/charge, mean/average, and motor/engine).
- Preserved original query terms as the strongest signals; synonym-only matches receive lower weights to avoid overwhelming literal matches.
- Reworked result ranking to weight title matches, keywords, and body matches separately; added exact phrase bonuses and a query-term coverage bonus.
- Kept candidate retrieval bounded (maximum 24 expanded terms, 40 FTS candidates), result count bounded by the existing maximum of six, and the full corpus on disk.
- No new third-party dependency, embedding model, network access, or runtime download was introduced.

### Limitations and next stage
- This is a stronger lexical retrieval pass, not a full semantic/vector search engine. It does not understand arbitrary paraphrases unless covered by the curated alias map.
- The small 15-entry starter corpus remains the dominant limitation: retrieval cannot find knowledge that has not been imported.
- FTS4 remains in use for Android compatibility. Do not switch to FTS5 without confirming the actual SQLite driver/build support on the target Android configuration; Android's Room FTS5 reference explicitly notes that FTS5 availability depends on the driver.
- A future semantic layer may use a compact, quantized multilingual embedding model and vector index, but only after Persian query/document benchmarks, ARM64 compatibility, model license review, RAM/latency/thermal measurements, and fallback design. Experimental unpublished engines are not adopted as production dependencies.
- Keep command routing ahead of knowledge retrieval so fast deterministic phone actions do not wait for search or LLM generation.

### Verification status
- Status: **Source change committed; static review only**.
- Source commit: `7b8b347edf47b228a2a143031bc6993fb6ce6b25`.
- Updated source blob: `57b59d47840d395dc7d07e4a2b6b35eb8d852f9a`.
- No build, compile, lint, test, install, APK generation, or POCO F3 runtime test was run, per the user's standing restriction.
