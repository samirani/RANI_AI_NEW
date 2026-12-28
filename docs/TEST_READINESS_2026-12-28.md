# RANI AI regression-test readiness — 2026-12-28

## Scope

This branch adds a first, deliberately small JVM regression-test layer for the pure-Java Persian normalization code. It does not claim that the Android application is ready to install.

## Changes

- Added JUnit 4.13.2 as a test-only dependency.
- Added `LanguageNormalizationTest` with five cases.
  - Arabic/Persian character and diacritic normalization.
  - Polite flashlight command normalization.
  - Flashlight-on synonym normalization.
  - Flashlight-off synonym normalization.
  - Colloquial WhatsApp phrase normalization.

## Small source correction found during test authoring

The new command tests exposed that common spoken forms `فلش رو روشن کن` and `چراغ قوه رو روشن کن` were not mapped to the canonical flashlight-on intent. Added those explicit variants to `IntentNormalizer`; added tests for both on and off forms. This is a narrow, source-reviewed correction, but it remains unexecuted until a safe test/compile run is authorized.

## Verification status

- Tests have been added but **have not been executed**.
- No Gradle build, compile, lint, APK build, install, or device test was run.
- The APK workflow remains hard-disabled. No workflow was enabled or dispatched.
- This is only an initial test layer. It does not cover chat event ordering, draft recovery, turn accumulation, wake-word false positives, speaker enrollment, permission denial paths, model downloads/integrity, foreground-service lifecycle, or device resource usage.

## Remaining blockers

1. Obtain and independently verify the SHA-256 digest of `tokens.txt` for the pinned Shenava model revision before adding checksum enforcement.
2. Add focused tests for wake phrase matching, chat persistence/order, model validation, and permission/service state logic. Android-dependent behavior will require instrumentation or device tests.
3. Add a checked-in Gradle Wrapper after verifying the selected Gradle distribution and wrapper checksum.
4. Investigate the repository's parallel root `build.gradle` and `build.gradle.kts` declarations. The project currently uses Groovy `settings.gradle` and `app/build.gradle`; do not remove either root script until Gradle's selected-script behavior is confirmed.
5. Resolve the outstanding online-provider HTTP 401 without exposing the API key. For public distribution, assess a server-side proxy rather than embedding a long-lived provider secret in the APK.
6. Measure wake-word latency, false activations, battery, memory, heat, and microphone recovery on the target POCO F3 / Android 13.

## Build hold

The user instructed that the app must not be built or sent for installation until the problems are resolved. Keep the existing workflow hard-disabled. A future no-cache compile/test/lint run and any APK build require the user's explicit approval at the appropriate stage.
