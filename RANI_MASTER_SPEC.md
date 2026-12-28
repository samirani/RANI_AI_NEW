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

### 14.14 Pre-build source audit update (2026-12-28)

**Completed in branch `prebuild/final-audit-2026-12-28`:**
- Removed the duplicate root `build.gradle.kts`. The project consistently uses Groovy `settings.gradle`, root `build.gradle`, and `app/build.gradle`; the duplicate Kotlin DSL root file was unnecessary and could confuse maintenance.
- Added `.github/workflows/verify.yml`, a source-verification workflow that runs `:app:testDebugUnitTest` and `:app:lintDebug` only. It deliberately does not run `assemble`, `bundle`, `package`, upload, or publish tasks.
- Kept the APK workflow `.github/workflows/build.yml` hard-disabled with `if: ${{ false }}`. No APK build was started by these changes.

**Still open — release/build blockers:**
- The new verification workflow has not yet returned a completed run result in this audit. Do not describe compilation, tests, or lint as passing until a successful run is inspected.
- The pinned Shenava model's `tokens.txt` still has no verified SHA-256 digest. Do not invent or infer a checksum; obtain it from the exact pinned model revision before checksum enforcement.
- The Android project still has no checked-in Gradle Wrapper. CI can install the pinned Gradle distribution, but a reproducible phone-only/local workflow remains less convenient until a verified wrapper is added.
- The online provider's HTTP 401 authentication issue remains unresolved; never place the API key in source control or ask the user to paste it into chat.
- Continuous streaming ASR / partial wake lock, speaker-model optional loading, model memory, battery, thermal behavior, long-duration microphone stability, and MIUI background survival have not been measured on the actual device.
- No end-to-end app behavior, native Sherpa library loading, APK signature/install/update, or Poco F3 device test has been verified.

**Decision:** source cleanup and a no-APK verification path are prepared, but the project is **not yet declared build-ready**. First inspect the verification workflow result and close all source-level failures. Then tell the user exactly what remains device-only and ask for explicit approval before enabling or dispatching any APK-producing workflow. Section 14.8's no-build hold remains in force.



### 14.15 Full source audit and remediation update (2026-12-28)

**Source corrections committed on `prebuild/final-audit-2026-12-28`:**
- Fixed Persian normalization that globally rewrote the substring `را`, corrupting ordinary words such as `چراغ`, `برای`, and `قرار`. Conversion now applies only to a standalone object particle.
- Fixed wake-word cleanup so `رانی` is removed only as a standalone wake phrase and does not corrupt `ایرانی`; made `اینستا` shorthand token-aware so canonical `اینستاگرام` remains intact.
- Expanded JVM normalization coverage to nine tests.
- Fixed active TTS mute propagation to the foreground service.
- Stopped microphone capture before manual ASR turn finalization.
- Added explicit microphone permission checks in `AudioRecorder`, cleanup after unexpected AudioRecord read errors, and bounded microphone recovery attempts in `VoiceService`.
- Changed the partial wake lock to a timed lock renewed while the service remains active.
- The start button now continues after the user grants microphone permission.
- Added explicit CAMERA permission checking before flashlight control.
- Removed unused `AiClient.java`, which stored a legacy API key in plaintext SharedPreferences. The active Hooshi client remains the only online client and uses Android Keystore encryption.
- Corrected the approximate Shenava ASR download size to about 70 MB.
- Fixed the six errors from the prior Android Lint report: two numeric LinearLayout orientations, two legacy receiver registration checks, and missing optional telephony/camera feature declarations.
- Added Android 12+ backup/data-extraction exclusions, a monochrome launcher icon layer, RTL-aware chat gravity, and monotonic CI version codes.
- Added `docs/THIRD_PARTY_MODEL_LICENSES.md` and refreshed the POCO compatibility and test-readiness documents.
- Added CI concurrency so newer verification runs supersede older runs on the same ref.

**Verification state:**
- A prior CI run completed all nine JVM normalization tests successfully.
- The same run's Android Lint report found six errors and 44 warnings. All six reported errors have source corrections committed; a newer Lint run is required to confirm the fixes.
- The latest source head must complete both `:app:testDebugUnitTest` and `:app:lintDebug` before source verification can be called successful.
- The verification workflow does not assemble, upload, publish, or install an APK.
- The APK-producing workflow remains hard-disabled with `if: ${{ false }}`; no APK has been built.

**Remaining source/release risks:**
- Shenava `tokens.txt` still has no verified SHA-256 digest; minimum size and 2,080-line count are checked only.
- Shenava Rizeh v1.6 model repository declares GPL-3.0-or-later; review obligations before redistributing its weights or packaging them with an APK.
- Qwen3 LiteRT-LM license/redistribution terms still need recording.
- Activity-owned model download threads are not durable WorkManager/foreground downloads; MIUI may interrupt long downloads in background.
- Hooshi online provider HTTP 401 remains unresolved and needs valid user-owned credentials. Never expose the API key in source control or chat.
- No checked-in Gradle Wrapper exists; CI installs Gradle 8.14.4.
- The optional CAM++ model is described as Chinese/English and has not been validated for Persian-language owner verification; speaker similarity is not liveness detection or strong authentication.
- No native Sherpa loading, full APK packaging/signature/install/update, battery/thermal, or MIUI background test has been performed on the physical POCO F3.

**Decision:** project remains under the no-APK hold. Do not enable or dispatch the APK workflow until the latest CI tests and Lint pass, source-level blockers are closed or explicitly accepted, and the user separately approves APK production. Device-only acceptance must still follow a controlled APK build.


### 14.16 Latest full-audit verification result (2026-12-28)

**Latest source verification passed:**
- GitHub Actions run `52248903526` on commit `a4b7992a62ac8703f1a9e4620ab3fdbc82324125` completed successfully.
- `:app:testDebugUnitTest`: all 12 JVM tests passed.
- `:app:lintDebug`: passed. Twelve non-blocking warnings remain: one Play Store policy warning for `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; the other warnings concern hardcoded Persian UI text/translation resources.
- The verification workflow still runs tests and Lint only. It does not package, upload, publish, or install an APK.

**Additional final-audit corrections:**
- Added explicit `MODIFY_AUDIO_SETTINGS` permission for volume commands.
- Removed the unused overlay-permission button because no overlay feature exists.
- Removed obsolete SDK guards now that `minSdk` is 24, removed unused resources, allowed system orientation, and explicitly disabled legacy full backup in addition to Android 12+ data-extraction exclusions.
- Added safe tests for AI decision handling; AI-generated `command` output is never executed. Only deterministic parsing of the user's raw utterance may initiate device actions.
- Added more natural Persian contact-call and message command phrasing.
- Added microphone-start cleanup for partially initialized `AudioRecord` instances and improved bounded recovery after read errors.

**Still not verified / not yet release-ready:**
- No APK assembly/package/signature/ABI validation has been run.
- No physical POCO F3 install, native Sherpa load, long-running microphone, MIUI Autostart, battery/thermal, TTS, accessibility, contact-call, or notification test has been performed.
- Shenava `tokens.txt` still has no verified SHA-256; it is checked by minimum size and 2,080-line count only.
- Shenava ASR model repository declares GPL-3.0-or-later; public redistribution obligations need review. Qwen3 model license still needs recording.
- Model downloads use activity-owned background threads rather than durable WorkManager/foreground downloads; MIUI may interrupt background downloads.
- Hooshi online provider HTTP 401 remains unresolved and needs valid user-owned credentials.
- No Gradle Wrapper is checked in; CI installs Gradle 8.14.4.
- The optional CAM++ model is described as Chinese/English and has not been validated for Persian-language owner verification; it is not liveness detection or strong authentication.
- A persistent signing keystore and GitHub Actions signing secrets must be configured before repeatable update APKs can be produced.

**Decision:** JVM tests and Android Lint now pass, but APK packaging and device acceptance remain unverified. Keep the APK workflow hard-disabled until remaining release risks are explicitly accepted, signing setup is ready, and the user separately approves APK production.


## 2026-12-28 user-approved online/offline behavior update

- The online AI is optional and must not be required for core RANI operation.
- With no Hooshi API key saved in the app, RANI must stay on local/offline routes; it must not attempt an online request.
- When the user enters and successfully saves an `hk-` key in the app's settings, the online AI toggle is enabled automatically. Saving model settings without a stored key leaves online AI disabled.
- Clearing the stored key must disable online AI. The user may still turn online AI off manually while retaining the saved key.
- The app must never ask the user to paste an API key into ChatGPT, a screenshot, logs, or source control.
- A locally accepted key format does not prove that Hooshi accepts the key. The connection test remains the way to verify account/key validity; if authentication fails, RANI must clearly report the failure and continue offline.
- The user has asked to prioritize fixing all remaining non-online issues. Keep APK creation and device testing on hold until source remediation and the user separately approves a build.


### 14.17 Consolidated source audit and remediation checkpoint (2026-12-28)

**Audited source head before this document update:** `ffd888055e21682b0069ecea95f047d5572503cd` on `prebuild/final-audit-2026-12-28`. This is a repository/source review, not a device acceptance report.

#### Changes made in this work session
- Confirmed the optional online-AI behavior from the user's latest decision: no saved Hooshi key means no online request; saving a key successfully enables the online route; clearing the key disables it; the user can manually disable it while retaining the key. The current `MainActivity` save path and `OpenRouterClient.respond()` guard were inspected. A saved `hk-` prefix is only local format validation, not proof of provider authentication.
- Confirmed that the source-only verification workflow runs JVM tests and Android Lint, while the APK-producing workflow remains hard-disabled. No APK build/package/upload/release/install was initiated.
- Re-reviewed the chat bridge, voice-service lifecycle, audio recorder cleanup, Sherpa-ONNX/Qwen model loading, online-client guard, command normalization, action handling, Accessibility service, manifest declarations, Gradle configuration, and CI workflows.
- **Safety correction:** contact calls now always open Android's system dialer with the selected contact's number. RANI does not use `ACTION_CALL` even when CALL_PHONE permission exists; the user must review the recipient and press the system Call button. Removed the unnecessary direct-call permission control from the app settings. This correction is source-implemented but awaits the current CI verification run.
- Relevant source commits: `16c8b7e8d93b924dc096a76ce64c0b53f1e3a7d1` (contact calls require dialer confirmation) and `ffd888055e21682b0069ecea95f047d5572503cd` (remove direct-call permission UI).

#### Current implementation status — do not overstate
| Area | Source status | Build / device status |
|---|---|---|
| Main chat, saved user/assistant messages, live partial transcript, end-turn flow, status-only notification | Implemented in source per audit | Not built or device-tested |
| Foreground service master toggle and separate TTS mute | Implemented in source; lifecycle edge cases remain | Not built or device-tested |
| Sherpa-ONNX + Shenava Rizeh ASR and optional CAM++ speaker model | Integrated in source; model/license/language risks remain | Native loading and POCO F3 behavior unverified |
| «سلام رانی» wake phrase | Source path exists through continuous ASR; no dedicated low-power KWS | Reliability, false activation, battery and screen-off behavior unverified |
| Persian voice output | Android TTS integration and voice/volume controls in source | Installed Persian male voice and actual sound unverified |
| Local Qwen3-0.6B brain | Source integration and model integrity check exist | Model download/inference, memory and useful Persian quality unverified |
| Optional Hooshi online brain | Key-gated source path; user can toggle; key is Keystore-encrypted at rest | Provider HTTP 401/account validity unresolved; mobile-key design is not suitable for public distribution |
| Natural Persian phone commands | Normalization plus a finite set of deterministic actions | Not a general-purpose agent; broad action registry is not complete |
| Contact lookup, call and SMS | Contact lookup and composer/dialer handoff in source; calls now require manual dialer confirmation | Permission flows and contact ambiguity require device testing |
| Settings, flashlight, volume, timer/alarm, app launch, calendar/file chooser, notification access, Accessibility navigation | Partial source implementations | Individual actions and OEM behavior unverified; several connectivity controls only open Android Settings |
| Privacy, data and model handling | API-key encryption, optional history opt-in, secret redaction and app-private chat store in source | Chat history is not encrypted at rest; retention/clear-history UX and full threat review remain open |
| CI verification | No-APK test/lint workflow configured | Latest run for this checkpoint must finish successfully before source verification is called green |
| APK, signing, update install and release | Intentionally held | No APK built; persistent signing secrets and upgrade path not verified |

#### Remaining work that is still required
1. **Compile/test gate:** wait for the newest no-APK CI run after the two call-safety commits and this document update. Inspect test and lint jobs/steps. A prior successful run on an earlier commit does not verify the current head.
2. **Automated tests:** expand tests for chat partial/final ordering and duplicate suppression, multi-segment turns, speaker-enrollment fail-closed behavior, permission-denied paths, contact ambiguity, dialer-only calls, model hash rejection, online-key enable/clear/manual-disable behavior, and safe AI decision parsing.
3. **Phone action architecture:** replace the growing collection of phrase branches with a structured, typed action registry. Each action must define argument validation, required runtime/special access, confirmation level, execution result, and a truthful user-facing response. Do not let model-generated output execute arbitrary actions.
4. **Phone-action coverage:** continue implementing feasible alarms/timers, contacts, call/SMS handoff, notification reading, app navigation, calendar and file workflows. Do not claim that Wi-Fi/Bluetooth/mobile data/airplane mode/DND can be toggled directly where Android 13/OEM policy only permits opening Settings.
5. **Online AI:** the current provider authentication failure remains unresolved. Never ask the user to paste a key into ChatGPT or commit it. Before public distribution, move provider credentials behind a server-side proxy or explicitly keep this as a private, user-managed experimental integration.
6. **Offline intelligence:** Qwen3-0.6B is a compact fallback, not evidence of powerful general-purpose offline intelligence. Assess alternatives only with licensing, RAM, latency, Persian quality and POCO F3 compatibility evidence.
7. **Speech/model readiness:** verify Shenava `tokens.txt` with a checksum from the exact pinned model revision; review GPL-3.0-or-later redistribution obligations; record Qwen model license; assess CAM++ Persian/Shirazi suitability or keep speaker verification optional and fail-closed.
8. **Reliability/privacy:** add durable/cancellable/resumable model downloads; assess encrypted chat-history storage and retention controls; test microphone contention, process death, battery/thermal use, MIUI autostart/background restrictions and permission revocation.
9. **Release readiness:** verify a persistent signing keystore and GitHub secrets without exposing them. No Gradle wrapper is checked in. Package/signature/ABI/update-install checks remain undone.
10. **Device acceptance:** after source checks and user approval of an APK build, test every accepted workflow on the actual POCO F3 Android 13. This is a later, separate gate; source inspection and CI cannot substitute for it.

#### Latest CI state at the time of this update
- The prior run `52255915768` was still reported as in progress during inspection; it was not a completed success.
- A subsequent run for the contact-call safety correction was created, then superseded by the next push under the workflow's concurrency rule.
- The newest run observed before this document update was `52256192397`, status **pending**, on source commit `ffd888055e21682b0069ecea95f047d5572503cd`. It is not a pass. The master-document commit will trigger another run; inspect that newest run after this update.
- Earlier run `52249308551` succeeded on an earlier commit, but it does not validate the current source head.

**Decision and hold:** this checkpoint is not a declaration that all features are complete. The source has meaningful implemented portions, but important work remains in structured command execution, tests, online authentication/security, model licensing/integrity, reliability, and all device-only acceptance. Keep the APK workflow hard-disabled. Do not build, publish, install, or ask the user to test an APK until the source-level gates are closed or explicitly accepted and the user separately authorizes APK production.
