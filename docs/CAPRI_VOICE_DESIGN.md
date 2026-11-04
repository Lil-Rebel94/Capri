# Capri Voice Design and Temporary TTS Plan

## Voice identity

Capri's voice should feel like one recognizable character, not a stock assistant or generic anime-girl preset.

Owner-established direction:
- Female voice with a bright, textured, slightly husky quality.
- Warm lower register with lively forward resonance.
- Conversational and elastic rhythm; sly pauses and playful emphasis.
- Mischievous theatricality, layered amusement and curiosity, and occasional quiet intimidation.
- Distinctive "flavor" without becoming a caricature.
- Original voice identity. Do not clone or imitate Brittany Lauda, or create a recognizable soundalike. A source voice may be adapted only with permission and only if the result is genuinely original and non-identical.

The TTS voice and Capri's expressive behavior are separate layers. Her dialogue, punctuation, pacing, and delivery cues should reinforce her personality, but must not pretend that a flat synthesizer has expressive abilities it does not possess.

## Current implementation (source inspection)

- Foreground chat and background runtime both use Android `TextToSpeech`.
- Both currently select `Locale.getDefault()`; neither persists an explicit voice selection.
- The installed Android TTS engine determines the actual voice and accent. Current pitch and speech rate are not customized.
- This is a working temporary output path, not Capri's chosen or finished voice.
- The app already has utterance callbacks for wake-echo suppression and speaking-state UI; voice replacement must preserve those behaviors and work while the Activity is closed.

## Temporary voice path

1. Keep Android TTS as the immediate fallback so speech remains available without downloading a model or requiring a network connection.
2. Add an owner-controlled voice selector that lists only voices actually exposed by the installed Android TTS engine, with a preview action. Persist the selected voice ID and apply the same selection in both Activity and background runtime.
3. Keep speech rate and pitch as restrained owner-adjustable controls; avoid exaggerated pitch changes as a substitute for a distinctive voice.
4. If the installed system voice is unsuitable, evaluate a small local Piper ONNX voice as an optional temporary engine. The previous Nova project used Piper Amy ONNX successfully, but that does not automatically make Amy the right Capri voice or grant permission to bundle/redistribute its model. Inspect the exact model card and license before adoption.
5. Do not send Capri dialogue to a hosted TTS provider. Temporary and final voice output should remain local unless Raven explicitly approves a specific remote service and the data disclosure.

## Final voice path

- Choose or create a properly licensed source voice with explicit permission for the intended use.
- Develop an original voice profile rather than a recognizable performer imitation.
- Evaluate naturalness, intelligibility, emotional range, latency, CPU/RAM use, battery and thermal behavior on representative hardware before selecting a runtime.
- Keep the voice model independently importable/replacable; changing the TTS model must not change Capri's identity, memories, or chat history.
- Preserve cancellation, utterance completion/error handling, echo suppression, and background speech.

## Acceptance checks

- Same selected voice is used in foreground and background.
- Voice choice survives app restart and runtime process recreation.
- Owner can preview available voices and return to system default.
- TTS stays local and works offline.
- No hidden download, account, paid service, or automatic external audio transmission.
- No voice model is bundled until its exact license and provenance are reviewed.
- A voice is not called "Capri's final voice" until Raven has heard and approved it.

## Current status

Voice direction is established. Android TTS is the temporary fallback already in source. A selectable/persisted voice setting is not implemented. No dedicated Capri voice model has been selected, downloaded, integrated, or auditioned on the S10.
