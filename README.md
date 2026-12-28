# RANI AI

RANI AI is a Persian-first Android voice assistant project for **Xiaomi POCO F3 / Android 13**. The project is developed through GitHub and mobile-friendly workflows; a laptop or Android Studio is not assumed.

> **Current state: source remediation only. APK builds are hard-disabled. Do not install or publish a new package until the audit is closed and the user separately authorizes a build.**

## Product requirements

- Wake phrase: «سلام رانی».
- Persian conversational speech recognition with live partial text shown on the **main chat screen**, not in notification text.
- Voice and typed messages share one persistent chat history. RANI replies appear as separate assistant messages.
- Pauses do not automatically end a user turn. Segments accumulate until «تموم شد» or the visible end-turn control is used.
- Foreground notifications show service/model status only; they are not the conversation UI.
- Service on/off and spoken-response on/off are independent controls. Persian TTS prefers an installed offline male voice when the engine identifies one, offers a voice picker, and has a configurable output-volume slider; Android system volume remains the final loudness limit.
- Android permissions are requested when the relevant feature is used. Accessibility and other special permissions require the user's own approval in Android settings.
- A dedicated «تشخیص صدا و امضای صوتی» screen provides explicit consent, three enrollment phrases, an independent speaker-recognition toggle, and confirmed profile deletion. The saved speaker embedding is encrypted with Android Keystore AES-GCM; incomplete enrollment vectors stay in memory only.
- A diagnostics screen reports model, network, provider and permission state without exposing API keys.

## Current speech and language architecture

| Component | Current choice | Delivery |
|---|---|---|
| Persian ASR | Sherpa-ONNX + Shenava Rizeh v1.6 streaming Zipformer2 | Downloaded separately, about 65 MB |
| Speaker identity | 3D-Speaker CAM++ | Optional separate download, about 28 MB |
| Local language model | Qwen3-0.6B LiteRT-LM | Downloaded separately, about 328 MiB |
| Online language model | Hooshi chat-completions API, default model `gemini/gemini-3.6-flash` | Requires internet and a valid `hk-` API key |
| TTS | Android system TextToSpeech through `RaniTTS` | Depends on installed Persian voices |

**Vosk is intentionally removed and must not be restored.** The current repository has no active Vosk dependency, manager, model assets, or extraction workflow. Historical Vosk files are excluded from recovery by the user's explicit decision.

The Shenava model is distributed under GPL-3.0 (as declared in the model repository); review its license and distribution obligations before distributing a package that downloads or bundles it. CAM++ speaker matching is a convenience feature, not liveness detection or strong authentication. Its selected checkpoint is trained on Chinese/English speech; Persian and Shirazi accuracy still requires real-device validation.

Qwen3-0.6B is a compact local fallback, not a substitute for a large general reasoning model. Its RAM use, speed, heat and battery impact must be measured on the POCO F3 before calling the offline engine powerful or reliable.

## Online API and privacy

- The API key is stored encrypted with Android Keystore, but the current design sends requests directly from the phone. This is less secure than a server-side proxy and is intended only for personal testing.
- Never commit or share an API key in chat, source code, logs, screenshots or GitHub.
- Recent chat history is **not** sent online by default. The user must enable the separate opt-in control. Common API-key and bearer-token patterns are redacted from both the current prompt and opt-in history before transmission.
- A previous Hooshi request returned HTTP 401 `invalid_api_key`. The endpoint, Bearer authorization format and default model match the provider's documented API; the key/account state remains unresolved.

## Repository workflow

- Master requirements: [RANI_MASTER_SPEC.md](RANI_MASTER_SPEC.md)
- Current source audit and remediation log: [docs/RANI_AUDIT_2026-12-28.md](docs/RANI_AUDIT_2026-12-28.md)
- Speech engine migration notes: [docs/SPEECH_ENGINE_MIGRATION.md](docs/SPEECH_ENGINE_MIGRATION.md)
- Legacy Persian specification: [docs/RANI_PROJECT_SPEC_FA.md](docs/RANI_PROJECT_SPEC_FA.md) (historical only; the master spec takes precedence)

The GitHub Actions workflow is intentionally hard-disabled during remediation. It must not be re-enabled or dispatched until source review is complete and the user separately approves a build. Future builds must use a persistent signing key; disposable GitHub debug signing is not acceptable for update installs.

## Current blockers

1. No compile, lint, automated test, APK build, install or POCO F3 device test has been run for the current remediation commits.
2. The Hooshi HTTP 401 must be resolved without exposing the API key.
3. Model downloads need real-device verification, retry/resume/cancel behavior and resource measurements.
4. The Qwen3 local model's capability and memory use must be evaluated on the target phone.
5. The speaker model's Persian/Shirazi accuracy and threshold need validation.
6. Automated source tests and a reproducible build/test workflow are still incomplete.
7. Android action coverage is partial: the current command layer is fixed branches, and several system toggles open Settings rather than changing the setting automatically.
8. Wake-word detection uses continuous ASR rather than a dedicated low-power wake-word model; battery and false-activation behavior are untested.
9. A male Persian TTS voice and Shirazi accent cannot be guaranteed by the installed Android TTS engine; voice selection is best-effort and system volume remains the loudness limit.
10. Chat history is app-private but not encrypted at rest and currently retains up to 300 messages.

The source code may contain changes that have not yet been compiled. Treat all newly implemented behavior as **unverified until a later authorized build and device test pass**.
