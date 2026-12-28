# RANI AI source verification and test readiness — 2026-12-28

## Scope

This document records source-level remediation and CI verification only. It does not certify the APK, native runtime, or POCO F3 device behavior.

## Regression tests

- JUnit 4.13.2 is test-only.
- `LanguageNormalizationTest` now contains 9 JVM cases covering:
  - Arabic/Persian character and diacritic normalization.
  - Polite and colloquial flashlight commands.
  - Flashlight on/off synonym normalization.
  - Colloquial WhatsApp normalization.
  - Preservation of ordinary Persian words containing the letters «را», including «برای», «قرار», and «چراغ».
  - Preservation of the canonical «اینستاگرام» name.
  - Removal of «رانی» only as a standalone wake-word, without corrupting «ایرانی».

## Source corrections made during the audit

- Replaced global Persian substring rewriting of «را» with a standalone-token rule; it previously corrupted common words.
- Restricted wake-word removal to standalone «رانی»; it previously damaged words such as «ایرانی».
- Made the shorthand «اینستا» conversion token-aware so «اینستاگرام» is not expanded twice.
- Propagated the speech mute toggle to the foreground service so active TTS stops immediately.
- Stopped microphone capture before manual turn finalization to prevent late chunks racing the final ASR result.
- Added microphone permission checks inside `AudioRecorder`, cleanup after unexpected read failures, and bounded service-level microphone recovery attempts.
- Added a timeout-renewed partial wake lock while the foreground voice service is active.
- Automatically starts the voice service after the user grants the microphone permission requested by the start button.
- Added explicit camera permission checking before flashlight control.
- Removed the unused legacy `AiClient`, which stored an API key in plaintext SharedPreferences.
- Corrected the approximate Shenava download size to about 70 MB.
- Fixed six Android Lint errors reported by the prior full report: numeric LinearLayout orientations, receiver export flags on API 33+, and optional telephony/camera hardware declarations.
- Added explicit Android 12+ backup/data-extraction exclusions, a monochrome launcher icon layer, and RTL-aware chat gravity.
- Made CI version codes monotonic above the previous local version code.

## CI verification status

- A prior verification run completed all 9 JVM unit tests successfully.
- The same run's Android Lint report found 6 errors and 44 warnings. All 6 reported errors have source corrections committed; a subsequent Lint run is required to confirm the fixes.
- The verification workflow prints the full Lint report and cancels superseded runs on the same ref.
- The verification workflow runs unit tests and Android Lint only. It does not run APK packaging, upload, publish, or installation tasks.
- The APK-producing workflow remains hard-disabled with `if: ${{ false }}`.

## Remaining source and release blockers

1. The pinned Shenava `tokens.txt` has no verified SHA-256 digest in the app. It is checked by minimum size and 2,080-line count only; do not invent a checksum.
2. The project has no checked-in Gradle Wrapper. CI installs Gradle 8.14.4.
3. The online Hooshi provider's HTTP 401 remains unresolved and requires the user's own valid provider credentials. Never commit or paste an API key into chat.
4. The Qwen3 LiteRT-LM model's exact license/redistribution terms still need to be recorded before public distribution.
5. The Shenava ASR model repository declares GPL-3.0-or-later. Review obligations before redistributing its weights or packaging them with an APK.
6. Model downloads are activity-owned background threads, not a durable WorkManager/foreground download workflow; MIUI may interrupt long downloads when the app is backgrounded.
7. Actual microphone read failure, native Sherpa loading, speaker-model loading, TTS voice availability, battery/thermal behavior, and MIUI Autostart restrictions have not been tested on the physical POCO F3.
8. The persistent signing keystore and required GitHub Actions signing secrets must be configured before a repeatable update APK can be produced.

## Device acceptance checklist

After source verification passes and an APK build is separately authorized:

- Verify packaged Sherpa native libraries and ARM64 ABI; load the native runtime on the POCO F3.
- Test microphone foreground-service start/stop, denied permissions, screen-off operation, and MIUI Autostart/battery restrictions.
- Test wake phrase accuracy, false activations, partial/final chat transcription, manual turn finalization, and recovery after microphone read errors.
- Test TTS mute during active speech, Persian voice availability, and repeated start/stop.
- Measure model load time, peak memory, CPU, temperature, and battery drain during long idle listening.
- Test direct calls with permissions granted/revoked, ambiguous contacts, and SMS composer fallback.
- Test flashlight, accessibility actions, notification access, and system intents on MIUI.

## Build hold

The APK workflow remains hard-disabled. No APK has been built, uploaded, published, installed, or tested. Do not lift the hold until the latest CI test/Lint result is inspected, remaining source blockers are resolved or explicitly accepted, and the user gives separate approval for APK production.
