# RANI AI source verification and test readiness — 2026-12-28

## Scope

This document records source-level remediation and CI verification only. It does not certify APK packaging, native runtime loading, or POCO F3 device behavior.

## Regression tests

- JUnit 4.13.2 is test-only.
- The latest CI run executed 12 JVM tests successfully:
  - Arabic/Persian character and diacritic normalization.
  - Polite and colloquial flashlight commands.
  - Flashlight on/off synonym normalization.
  - Colloquial WhatsApp normalization.
  - Preservation of ordinary Persian words containing the letters «را», including «برای», «قرار», and «چراغ».
  - Preservation of the canonical «اینستاگرام» name.
  - Removal of «رانی» only as a standalone wake-word, without corrupting «ایرانی».
  - AI-generated device commands are rejected; only the deterministic parser may execute device actions.
  - AI-generated reply text remains a reply; unknown decision kinds are ignored.

## Source corrections made during the audit

- Replaced global Persian substring rewriting of «را», which corrupted common words, with a standalone-token rule.
- Restricted wake-word removal to standalone «رانی» and made «اینستا» shorthand token-aware.
- Prevented the local AI model from executing its own generated device commands. Device actions must originate from the user's raw utterance and pass the deterministic command parser.
- Propagated the speech mute toggle to the foreground service so active TTS stops immediately.
- Stopped microphone capture before manual turn finalization to prevent late chunks racing the final ASR result.
- Added microphone permission checks inside `AudioRecorder`, release of partially initialized AudioRecord instances, cleanup after unexpected read failures, and bounded service-level microphone recovery attempts.
- Changed the partial wake lock to a timed lock renewed while the service remains active.
- The start button now continues after the user grants microphone permission.
- Added explicit CAMERA permission checking before flashlight control and declared the normal `MODIFY_AUDIO_SETTINGS` permission for media-volume commands.
- Removed the unused legacy `AiClient`, which stored an API key in plaintext SharedPreferences; the active online client uses Android Keystore encryption.
- Added more Persian contact-call/message phrasing to deterministic contact parsing.
- Removed an unused overlay-permission control that had no implemented overlay feature.
- Corrected the approximate Shenava download size to about 70 MB.
- Fixed the six errors from the earlier Android Lint report, then cleaned obsolete SDK guards, unused resources, fixed-orientation declarations, RTL gravity, backup configuration, and the launcher monochrome layer.
- Added explicit Android 12+ backup/data-extraction exclusions and monotonic CI version codes.
- Added third-party model licensing notes and refreshed the POCO compatibility audit.

## Latest CI verification

<badge color="success">Passed</badge>

- Workflow run #61: `52248903526`
- Commit tested: `a4b7992a62ac8703f1a9e4620ab3fdbc82324125`
- `:app:testDebugUnitTest`: successful, 12 tests.
- `:app:lintDebug`: successful.
- Lint report: 12 non-blocking warnings remain. One is the Play Store policy warning for `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`; the others concern hardcoded Persian UI text/translation resources.
- The verification workflow runs tests and Lint only. It does not run APK packaging, upload, publish, or installation.
- The APK-producing workflow remains hard-disabled with `if: ${{ false }}`.

## Remaining source and release risks

1. The pinned Shenava `tokens.txt` has no verified SHA-256 digest in the app. It is checked by minimum size and 2,080-line count only; do not invent a checksum.
2. The project has no checked-in Gradle Wrapper. CI installs Gradle 8.14.4.
3. The online Hooshi provider's HTTP 401 remains unresolved and requires the user's own valid provider credentials. Never commit or paste an API key into chat.
4. The Qwen3 LiteRT-LM model's exact license/redistribution terms still need to be recorded before public distribution.
5. The Shenava ASR model repository declares GPL-3.0-or-later. Review obligations before redistributing its weights or packaging them with an APK.
6. Model downloads currently use activity-owned background threads rather than a durable WorkManager/foreground download workflow; MIUI may interrupt long downloads when the app is backgrounded.
7. Actual microphone read failure, native Sherpa loading, speaker-model loading, TTS voice availability, battery/thermal behavior, and MIUI Autostart restrictions have not been tested on the physical POCO F3.
8. The persistent signing keystore and required GitHub Actions signing secrets must be configured before a repeatable update APK can be produced.
9. The optional CAM++ speaker model is described as Chinese/English and has not been validated for Persian-language owner verification; similarity is not liveness detection or strong authentication.

## Device acceptance checklist

After a separately authorized APK build:

- Verify packaged Sherpa native libraries and ARM64 ABI; load the native runtime on the POCO F3.
- Test microphone foreground-service start/stop, denied permissions, screen-off operation, and MIUI Autostart/battery restrictions.
- Test wake phrase accuracy, false activations, partial/final chat transcription, manual turn finalization, and recovery after microphone read errors.
- Test TTS mute during active speech, Persian voice availability, and repeated start/stop.
- Measure model load time, peak memory, CPU, temperature, and battery drain during long idle listening.
- Test direct calls with permissions granted/revoked, ambiguous contacts, and SMS composer fallback.
- Test flashlight, accessibility actions, notification access, and system intents on MIUI.

## Build hold

The APK workflow remains hard-disabled. No APK has been built, uploaded, published, installed, or tested. Source-level JVM tests and Lint now pass, but packaging/signature/native ABI and device acceptance remain unverified. Do not lift the hold until the remaining release risks are explicitly accepted, the signing setup is ready, and the user separately approves APK production.
