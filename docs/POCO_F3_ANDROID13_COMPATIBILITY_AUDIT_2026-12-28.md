# POCO F3 / Android 13 Compatibility Audit — 2026-12-28

## Target profile

- Primary target: Xiaomi POCO F3, Android 13, MIUI.
- User screenshots confirm MIUI/system version `1.0.5.0.TKHMIXM`, model `M2012K11AG`, and displayed RAM `8 GB + 8 GB`; physical RAM is conservatively budgeted as 8 GB because the extra 8 GB may be memory extension.
- The app config targets API 35, supports API 24+, and filters native output to `arm64-v8a`. The POCO F3 uses a 64-bit ARM platform, so the configured ABI is appropriate.
- This is a static source review only. It is not a successful build, install, or device compatibility certification.

## Changes applied in this branch

1. **Least-privilege manifest:** removed permission declarations not used by current implementation: write contacts, read phone state, SMS read/send, direct location, broad storage/media, calendar read/write, Bluetooth scan/connect, and direct Wi-Fi state access/change.
2. **Permission UI:** the app now offers read-only contacts, direct calling, camera/torch, and optional notification permission. Microphone permission is requested only when the user turns on the voice service.
3. **Android 13 notification behavior:** notification permission is no longer bundled with the required microphone request. It is optional; the user can still start a foreground microphone service without granting normal notification-drawer visibility.
4. **System intent flows:** SMS composer, file picker, calendar insertion, maps navigation, and settings panels use Android system intents; they do not need the removed broad app permissions.
5. **Diagnostics:** reports the runtime manufacturer/model and Android/API version, checks active permissions only, and explains the extra MIUI Autostart/Battery Saver settings that may be needed for background operation.
6. **Direct-call prompt:** wording now matches the read-only contacts and direct-call permission controls.

## Static compatibility review

- `minSdk 24`, `compileSdk 35`, `targetSdk 35`.
- Java and Kotlin bytecode target 17.
- Sherpa-ONNX dependency is v2.0.4; the app is configured for CPU inference with three ASR threads and 16 kHz mono PCM input.
- Foreground service is declared with microphone service type; microphone, foreground-service, notification, wake-lock, and network declarations remain.
- GitHub Actions build job remains hard-disabled with `if: ${{ false }}`.
- No build, compile, lint, test, APK package, install, or device test was run.

## Known risks / unresolved items

- Wake-word detection uses continuous streaming ASR rather than a dedicated low-power keyword spotter. This can consume significant battery and cause heat during long idle periods. It must be measured on the POCO F3.
- The service holds a partial wake lock while active. This supports background operation but increases power use.
- The optional speaker model can increase RAM/CPU load. Its loading and recognition behavior need measured tests.
- MIUI may require the user to enable Autostart and set battery use to unrestricted/no restrictions. Android's standard battery-optimization exemption does not automatically grant those OEM settings.
- The SHA-256 digest for ASR `tokens.txt` is missing. The file is checked by minimum size and line count (2080) only.
- No Gradle wrapper is checked in. GitHub Actions installs Gradle 8.14.4.
- Both root `build.gradle` and `build.gradle.kts` exist. Their selected-build-file behavior remains to be confirmed in a non-packaging Gradle configuration check.
- CPU screenshot reports eight cores up to 3.2 GHz but does not show the chipset name. Storage screenshots conflict on available space; re-check before model downloads.

## Device acceptance checklist (must happen after the no-build hold is lifted)

- Fresh compile, unit tests, and lint in CI.
- Confirm Sherpa native libraries are packaged for `arm64-v8a` and load on the device.
- Test microphone foreground service start/stop with notification permission granted and denied.
- Test MIUI Autostart/background settings and at least eight hours of idle standby; record battery drain and temperature.
- Test wake phrase in quiet and noisy environments, false activations, partial/final chat transcription, TTS, and repeated start/stop.
- Measure model load time, peak memory, CPU load, and thermal behavior.
- Test direct calls with permissions granted/revoked, ambiguous contacts, and SMS composer fallback.
- Test flashlight, accessibility actions, notifications, and system-intent actions on MIUI.

## Build hold

The APK build workflow remains hard-disabled. This branch is not permission to build, install, or test an APK. The user must be told when source review is complete and must separately authorize any APK build.
