# RANI AI speech engine replacement

RANI AI no longer uses Vosk.

## On-device speech recognition

- Model: Shenava Rizeh v1.6, Sherpa-ONNX streaming Zipformer2.
- Languages: Persian and English.
- Runtime: existing Sherpa-ONNX Android runtime, CPU provider.
- Model files are downloaded by the user from inside the app and stored in the app's private files directory.

Model card: https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx

**Model license:** GPL-3.0-or-later. Review the model license and distribution obligations before distributing a build that downloads or bundles these weights.

## On-device speaker identity

- Model: 3D-Speaker CAM++ Chinese/English speaker embedding model distributed by sherpa-onnx.
- Three enrollment utterances are converted to embeddings and averaged into a local speaker profile.
- The profile is stored in app-private SharedPreferences. Raw enrollment audio is not uploaded or retained by this feature.
- Speaker similarity is a convenience check, not liveness detection or strong authentication. A replayed or synthesized recording may pass. Do not use it alone to authorize sensitive actions.

Model download: https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models
- The selected CAM++ checkpoint is trained on Chinese/English speech, not Persian; accuracy with Persian speech, Shirazi accent, noise and the Poco F3 microphone must be calibrated with real samples before relying on verification.
- The initial cosine threshold is 0.50 and is only a starting point, not a validated security threshold.
- Model license: Apache-2.0.

## Text-to-speech

RaniTTS is intentionally unchanged. This migration replaces Vosk speech recognition and Vosk speaker vectors; it does not remove Android TextToSpeech or alter the response voice.

## Build policy

Do not run GitHub Actions or create an APK until the user explicitly says: «برنامه‌شو بساز».
