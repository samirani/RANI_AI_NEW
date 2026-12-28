# RANI AI speech engine replacement

RANI AI no longer uses Vosk.

## On-device speech recognition

- Model: Shenava Rizeh v1.6, Sherpa-ONNX streaming Zipformer2.
- Languages: Persian and English.
- Runtime: existing Sherpa-ONNX Android runtime, CPU provider.
- Model files are downloaded by the user from inside the app and stored in the app's private files directory.

Model card: https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.6-sherpa-onnx

**Model license:** GPL-3.0 (as declared in the model repository). Review the model license and distribution obligations before distributing a build that downloads or bundles these weights.

## On-device speaker identity

- Model: 3D-Speaker CAM++ Chinese/English speaker embedding model distributed by sherpa-onnx.
- Three enrollment utterances are converted to embeddings and averaged into a local speaker profile.
- The final averaged profile is stored in app-private SharedPreferences as AES-GCM ciphertext; the encryption key is held by Android Keystore. Partial enrollment sums stay in memory only. Raw enrollment audio is not uploaded or persisted.
- Speaker similarity is a convenience check, not liveness detection or strong authentication. A replayed or synthesized recording may pass. Do not use it alone to authorize sensitive actions.

Model download: https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models
- The selected CAM++ checkpoint is trained on Chinese/English speech, not Persian; accuracy with Persian speech, Shirazi accent, noise and the Poco F3 microphone must be calibrated with real samples before relying on verification.
- The initial cosine threshold is 0.50 and is only a starting point, not a validated security threshold.
- Model license: Apache-2.0.

## Text-to-speech

RaniTTS is intentionally unchanged. This migration replaces Vosk speech recognition and Vosk speaker vectors; it does not remove Android TextToSpeech or alter the response voice.

## Build policy

Do not run GitHub Actions or create an APK until the user explicitly says: «برنامه‌شو بساز».


## Dedicated owner voice enrollment screen

- A dedicated `VoiceEnrollmentActivity` displays the three fixed Persian enrollment phrases in order.
- It shows enrollment progress and service status, and supports starting again, canceling, and clearing the locally stored voice profile.
- The foreground voice service broadcasts progress after each accepted speaker embedding and reports retry/failure/completion states to the screen.
- Canceling removes only the in-progress enrollment samples; a previously saved owner profile remains intact.
- The three samples are averaged and normalized before the final speaker profile is encrypted and stored locally. Legacy plaintext profiles are migrated to encrypted storage when possible; deleting the profile also deletes its Android Keystore key.
- Sherpa-ONNX must produce a valid, finite, non-zero speaker embedding (at least 32 dimensions); samples without a usable embedding are rejected and the same phrase is requested again.
- Raw microphone audio is not written to a file by this enrollment screen.

No APK build or GitHub Actions build workflow is enabled until the user explicitly asks to build the app.
