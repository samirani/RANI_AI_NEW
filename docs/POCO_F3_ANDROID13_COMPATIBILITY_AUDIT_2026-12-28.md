# POCO F3 / Android 13 Compatibility Audit — 2026-12-28

## Target profile

- Primary target: Xiaomi POCO F3, Android 13, MIUI.
- User screenshots confirm MIUI/system version `1.0.5.0.TKHMIXM`, model `M2012K11AG`, and displayed RAM `8 GB + 8 GB`; physical RAM is conservatively budgeted as 8 GB because the extra 8 GB may be memory extension.
- The app config targets API 35, supports API 24+, and filters native output to `arm64-v8a`. The POCO F3 uses a 64-bit ARM platform, so the configured ABI is appropriate.
- This remains a source-level compatibility audit, not a successful APK packaging, install, or device compatibility certification.

## Changes applied in the pre-build branch

1. **Least-privilege manifest:** removed unused write contacts, phone state, SMS read/send, direct location, broad storage/media, calendar read/write, Bluetooth scan/connect, and direct Wi-Fi state permissions.
2. **Permission flow:** read-only contacts, direct calling, camera/torch, and optional notification permissions have explicit user-facing controls. Microphone permission is requested only after the user turns on the voice service; the service now starts after that permission is granted.
3. **Foreground microphone service:** uses the microphone foreground-service type, an explicit permission check inside `AudioRecorder`, and a bounded microphone recovery path after unexpected audio read failures.
4. **Turn finalization:** manual end-of-turn stops new microphone chunks before finalizing the Sherpa stream. Empty turns restart capture safely.
5. **Speech output control:** the separate speech mute control now reaches the foreground service and stops active TTS without disabling microphone listening.
6. **Wake lock:** a partial wake lock is time-bounded and renewed while the service remains active. This supports continuous listening but still consumes power.
7. **Privacy:** Android 12+ cloud backup and device-transfer exclusions are explicit. The unused legacy API client that stored plaintext API keys was removed; the active online client uses Android Keystore encryption.
8. **System intent flows:** SMS composer, file picker, calendar insertion, maps navigation, and settings panels use Android system intents; broad SMS/storage/calendar/location permissions are not required.
9. **Diagnostics and OEM guidance:** diagnostics reports runtime manufacturer/model and Android/API version, checks active permissions, and explains MIUI Autostart/Battery Saver settings.
10. **UI and manifest cleanup:** fixed RTL gravity, optional telephony/camera hardware declarations, adaptive monochrome launcher icon, and the six Lint errors from the prior full report.
11. **Gradle configuration:** removed the duplicate root Kotlin DSL build script. Groovy `settings.gradle`, root `build.gradle`, and `app/build.gradle` are canonical.
12. **Versioning:** CI version codes now remain above the previous local version code, preventing Android from rejecting a new CI APK as a downgrade.

## Static compatibility review

- `minSdk 24`, `compileSdk 35`, `targetSdk 35`.
- Java and Kotlin bytecode target 17.
- Sherpa-ONNX dependency is v2.0.4; CPU inference uses three ASR threads and 16 kHz mono PCM input.
- The pinned Shenava streaming ASR assets total about 70 MB. The model repository declares GPL-3.0-or-later; review redistribution obligations before bundling or distributing weights.
- The optional CAM++ Chinese-English speaker model is about 28 MB and is not validated for Persian-language owner verification. Speaker similarity is not strong authentication.
- The verification workflow runs JVM unit tests and Android Lint only. It never runs APK packaging or publishing.
- The APK-producing workflow remains hard-disabled with `if: ${{ false }}`.
- The latest CI run completed all 12 JVM tests and Android Lint successfully (run #61, commit `a4b7992a62ac8703f1a9e4620ab3fdbc82324125`). The Lint report contains 12 non-blocking warnings: one Play Store battery-exemption policy warning and the rest hardcoded Persian UI text/translation warnings.
- The latest CI run verified tests and Lint only. No APK has been assembled, signed, uploaded, installed, or tested on the POCO F3.

## Known risks / unresolved items

- Wake-word detection uses continuous streaming ASR rather than a dedicated low-power keyword spotter. Battery drain and heat during long idle periods must be measured.
- MIUI may require the user to enable Autostart and set battery use to unrestricted/no restrictions. Android's standard battery-optimization exemption does not automatically grant those OEM settings.
- The SHA-256 digest for ASR `tokens.txt` is missing. The file is checked by minimum size and line count (2,080) only.
- Model downloads currently use activity-owned background threads rather than a durable WorkManager/foreground download workflow; MIUI may interrupt long downloads when the app is backgrounded.
- The online Hooshi provider's HTTP 401 remains unresolved and requires valid user-owned credentials. Never place the API key in source control or chat.
- The project has no checked-in Gradle Wrapper; GitHub Actions installs Gradle 8.14.4.
- The optional speaker model is trained/described for Chinese and English, not validated for Persian. The threshold is not calibrated for Persian speech and has no liveness detection.
- The Qwen3 LiteRT-LM model's exact license and redistribution terms still need to be recorded.
- CPU screenshot reports eight cores up to 3.2 GHz but does not show the chipset name. Storage screenshots conflict on available space; re-check before model downloads.

## Device acceptance checklist

After source verification passes and an APK build is separately authorized:

- Confirm Sherpa native libraries are packaged for `arm64-v8a` and load on the device.
- Test microphone foreground-service start/stop, permission granted/denied paths, screen-off operation, and MIUI Autostart/battery restrictions.
- Test wake phrase in quiet and noisy environments, false activations, partial/final chat transcription, manual turn finalization, and microphone recovery.
- Test TTS mute during active speech, Persian voice availability, and repeated start/stop.
- Measure model load time, peak memory, CPU load, temperature, and battery drain during long idle listening.
- Test direct calls with permissions granted/revoked, ambiguous contacts, and SMS composer fallback.
- Test flashlight, accessibility actions, notification access, and system-intent actions on MIUI.

## Build hold

The APK build workflow remains hard-disabled. This branch is not permission to build, install, or test an APK. Do not lift the hold until the latest CI test/Lint result is inspected, remaining source blockers are resolved or explicitly accepted, and the user separately approves APK production.
