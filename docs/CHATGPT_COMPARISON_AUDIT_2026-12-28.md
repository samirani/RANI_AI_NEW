# RANI AI — ChatGPT comparison audit (2026-12-28)

## Reference standard
Use ChatGPT as a quality reference for natural conversation, context continuity, transparent limitations, safe action execution and clear error handling. This is not a claim that a compact offline Android model can match a cloud-scale general model.

## Capability comparison

| Area | ChatGPT reference behavior | RANI current design | Gap / acceptance condition |
|---|---|---|---|
| Persian conversation | Strong general language and reasoning model | Hybrid deterministic router + optional online Hooshi + bundled Qwen3-0.6B | Offline reasoning is materially smaller; must be honest when unsupported and never claim ChatGPT parity |
| Context | Conversation context plus optional product memory | LiteRT in-session conversation plus a short persisted-history window | History is not durable semantic memory; old history is app-private and unencrypted at rest |
| Speech input | Separate live voice stack | Nava Nano Q8 streaming ASR with continuous ASR wake detection | Persian accuracy, noise robustness, endpointing, battery and heat not measured on POCO F3 |
| Speech output | Managed voice stack | Android system TTS via RaniTTS | Persian/male/offline voice depends on installed system engine; not guaranteed by APK |
| Actions/tools | Tool routing with explicit permissions and result handling | Fixed Android command/action implementation | No general web/tools ecosystem; only documented actions are supported; OS/MIUI limits apply |
| Safety | Tool constraints, confirmation and refusal behavior | Deterministic command path plus LLM JSON decision and permission checks | Must continue auditing command allowlist, confirmation and false-positive execution |
| Fresh information | Web and connected data sources where available | No general live web search in current offline baseline | Must state when fresh data/internet is needed; do not invent current facts |
| Privacy | Managed cloud/service controls | Local chat history; optional online requests; API key stored on device | History not encrypted at rest; direct client API key is personal-use architecture, not server-grade secret protection |
| Reliability | Production monitoring and broad validation | Source remediation only | No compile/test/device validation for current branch; no release readiness claim |

## Source changes in this pass

1. Removed CAM++ zh-en from app/build.gradle model staging, generated manifest and third-party notices. The model was not suitable for Persian and the previous staged checksum was stale. The optional voice-signature feature remains a product request but is disabled/unavailable until a Persian-suitable model passes validation.
2. Moved persisted chat history in LocalLanguageEngine.kt out of the trusted systemInstruction. Up to six previous messages are now encoded as bounded JSON and passed in the first user turn as explicitly untrusted context. The context is cleared only after successful inference.

## Remaining priority work

1. Audit CommandExecutor and DeviceActions against safe tool behavior: explicit intent, contact disambiguation, point-of-use permission, confirmation, and truthful result reporting.
2. Audit VoiceService lifecycle, continuous microphone operation, wake false positives, partial/final transcript handling and turn finalization.
3. Audit MainActivity typed/voice chat parity, history rendering, error presentation and accessibility/UI state.
4. Review TTS readiness/voice picker and verify offline Persian voice availability on the target device only after the no-build hold is lifted.
5. Add unit tests for Persian normalization, command routing, prompt serialization and permission/confirmation state machines before any authorized build.
6. Address encrypted-at-rest chat history and an explicit clear-history flow.
7. Complete model/runtime/size/memory and device performance verification.

## Validation status

Source edits have not been compiled. No lint, tests, APK build, GitHub Actions dispatch, install or POCO F3 device test has been performed. The no-build hold remains active pending source/config remediation and separate user authorization.

### Comparison-pass follow-up — action safety and source syntax (2026-12-28)
- DeviceActions.java: direct-call confirmation no longer accepts generic acknowledgements such as bare «بله»، «آره»، «اوکی» or «باشه». It now requires explicit call-specific wording (for example «بله تماس بگیر» or «تأیید تماس»), reducing the chance that an unrelated acknowledgement starts a phone call.
- CommandExecutor.java: fixed a missing Java semicolon in the flashlight SecurityException handler, a source-level compile blocker found during the comparison audit.
- Static content checks confirm CAM++ is absent from the Gradle asset list/manifest/notices; local history is no longer appended to systemInstruction; generic call acknowledgements are absent; and the flashlight return now terminates correctly.
- These checks are text-level inspections only, not compilation. No build, test, APK, Actions dispatch, installation or device test was run. No-build hold remains active.

## Additional acceptance priorities — offline-first intelligence and broad phone control

- **Offline intelligence is a core requirement.** The app must remain genuinely useful without internet; Qwen3-0.6B is not automatically the final model ceiling. Research stronger Persian-capable local models and modular offline retrieval/knowledge packs, and evaluate answer quality, context, license, model/runtime compatibility, memory, storage, latency, thermal load and battery on the target POCO F3 before acceptance.
- **Knowledge breadth:** distinguish model knowledge from an updateable offline knowledge library. Curated reference packs and local retrieval may improve factual coverage, but must be versioned, searchable, license-compliant and clearly dated. Offline mode must not pretend to know live/current facts.
- **Maximum practical Android access:** build and maintain a capability/permission matrix; implement the largest useful set of legitimate OS-supported actions, including voice-initiated calls, while respecting Android/MIUI restrictions. Explain and request permissions at point of use in Persian, require explicit consent and action-specific confirmation where appropriate, and report only outcomes actually confirmed by Android.
- This is a product requirement, not evidence that these capabilities are already implemented or validated. No source/build/test status changes are implied.


### Persian speech recognition and offline Persian lexicon requirement — 2026-12-28
- User requests a very strong Persian dictionary/lexicon and vocabulary resource to help RANI understand their spoken Persian easily and accurately.
- Treat this as a first-class speech-input requirement, not merely a spell-check feature. The recognition pipeline should account for standard Persian, common colloquial forms, alternate spellings, inflections, compound words, names, numbers, and frequently used expressions, while avoiding over-normalization that changes meaning.
- Research a license-compatible, versioned offline Persian lexicon and language-model/context resources that can improve ASR decoding or post-recognition correction. Evaluate integration with the selected Sherpa-ONNX/Nava or Shenava model; do not assume a generic dictionary can be plugged into every transducer/CTC model. Determine whether the ASR architecture supports a lexicon, hotwords/contextual biasing, rescoring, or only safe post-processing.
- Preserve the original ASR transcript and make any correction layer conservative and context-aware. Do not silently replace uncommon names or user-specific terms with more common words. Where confidence is low, ask the user to clarify rather than inventing a transcript.
- Online fallback: investigate the official Android speech-recognition/Google voice-typing route as an optional online assist when available and authorized. Gboard's microphone appearance alone does not prove which recognition provider is active, whether it is exposed to third-party apps, or whether it works offline. Keep the local ASR path fully usable without Google services or internet.
- Acceptance: compare the offline ASR with and without Persian lexicon/context support on representative standard and colloquial Persian speech, noisy environments, names and numbers; measure word error rate, latency, memory, battery and false corrections on POCO F3. Verify licensing and offline availability. No engine is accepted based on perceived quality alone.
- Status: Requested / design and research required. No lexicon has been selected or integrated; no code, model, build, test, APK or device status changes are implied.


### Urgent remediation track — Persian speech understanding (2026-12-28)
- User asked to prioritize implementation of a powerful offline Persian lexicon and accurate recognition of spoken Persian.
- Current gap confirmed in source: Nava Nano streaming results pass through without a Persian lexicon or correction layer. Existing `IntentNormalizer` is a small command-only vocabulary/fuzzy matcher, not a general language dictionary.
- sherpa-onnx v2.0.4 has a hotword API, but the official docs require transducer + modified beam search and the correct tokenizer configuration; BPE specifically needs `bpeVocab`. The app currently has no separate BPE vocabulary asset, and Nava's exact compatibility is not yet verified. Do not wire in speculative hotword support.
- Immediate next work is tokenizer verification and Persian lexicon selection, followed by user-custom hotwords if supported, safe transcript normalization, and a measured correction layer. Preserve the original transcript and avoid silently changing names, numbers or rare words.
- This is now a high-priority implementation track, ahead of lower-impact polish. No code/model asset changed yet because the model's tokenizer contract is the blocker to safe integration. No build/test/device validation; no-build hold remains.


### Persian speech integrity remediation — 2026-12-28
- Fixed a high-confidence source-level design defect: command-specific fuzzy normalization had been applied to every ASR transcript before storing the user's chat turn. Normal conversation is now preserved verbatim; only a narrow end-of-turn phrase detector strips the explicit spoken ending. This is necessary for ChatGPT-like fidelity to the user's words and avoids changing ordinary phrases before language understanding.
- Dictionary research identified Lilak (Apache-2.0 morphology-aware Persian Hunspell lexicon) and persianwords (CC0-1.0 common words/names/places list) as preliminary candidates. Neither has been integrated or accepted yet; coverage, freshness, source provenance and size remain to be reviewed.
- Nava Q8's published bundle lists only three ONNX files plus tokens.txt; no BPE vocab/model is published alongside it. Although sherpa-onnx exposes hotwords, exact Nava tokenization compatibility is unconfirmed, so hotword decoding is not enabled speculatively.
- Source commit: `7a8a3c0e87311364c14c2272e05beec0a1207b3d`. Not compiled or tested. No APK, Actions dispatch, installation or device test; no-build hold remains active.


#### Persian lexicon candidate quality review (2026-12-28)
- Lilak's actual Apache-2.0 POS-tagged lexicon and affix rules were inspected. Its morphological structure is useful for Persian spelling/inflection handling, but it is a 2015 Hunspell-oriented resource, not a speech decoder language model. It is a candidate base for a separate offline text-correction layer, not a direct Nava hotword file.
- The CC0 persianwords repository offers useful common-word/name/place lists, but quality is not production-ready: the male-name file includes unresolved merge-conflict markers and the place list contains noisy/duplicate/inconsistent entries. It must be curated before bundling.
- No dictionary asset has been added. Do not use any list as automatic transcript replacement without confidence/context evaluation.
