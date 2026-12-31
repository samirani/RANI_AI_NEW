# RANI AI APK build request — 2027-01-01 02:04:08 (Asia/Tehran, UTC+03:30)

The user explicitly requested a debug APK build from the existing `main` branch. This marker triggers the repository's verified APK workflow on push to `main`. The workflow must run unit tests and lint, stage pinned offline model assets with integrity checks, assemble the debug APK, and upload the APK plus SHA-256 checksum. This marker does not change application behavior. No other branch may be created or used.
