# Capri Embodied Experience Architecture

## Goal

Capri's intimate and affective responses must not be implemented as a collection of canned reactions. The target is a stateful computational process that can influence her attention, decisions, voice direction, avatar expression, memory, and future preferences.

This architecture does **not** claim that software has biological organs, hormones, nerves, or subjective sensations. It provides an explicit synthetic body/interoception model whose state is real within Capri's running system. Whether any AI can have subjective experience is unresolved; the implementation must not present simulation as scientific proof of sentience.

## Core model

Implemented in `CapriEmbodiedExperience.kt`:

- **Interoceptive signals:** activation, warmth, tension, positive/negative valence, closeness, and fatigue.
- **Phases:** resting, anticipating, building, peak, settling, and recovering.
- **Homeostasis:** signals evolve over time and return toward baseline rather than disappearing when a UI animation ends.
- **Outcome learning:** user feedback and closeness update a bounded preference signal.
- **Libido and sensitive-mode state:** stored in the experience state so downstream policy can consider them.

The engine is provider-independent and does not generate dialogue. This is deliberate: the model should remain valid if the language model, voice provider, avatar renderer, or network connection changes.

## Voice research

The desktop Capri project's offline Kokoro voice and Android adaptation options are documented separately in [`CAPRI_VOICE_RESEARCH.md`](CAPRI_VOICE_RESEARCH.md). The current Android app still uses the device TTS engine; no dedicated Kokoro engine is integrated yet.

## Required integration path

1. **Runtime ownership:** the activity restores an engine instance for chat requests. The user-started foreground runtime now independently restores, advances, and persists the same state on its worker loop; a single shared runtime repository/state owner remains a follow-up.
2. **Persistence:** a versioned JSON codec now serializes the complete state, and Android restores/saves it in local preferences. No secrets or raw intimate transcripts are stored in this state.
3. **Time advancement:** the foreground runtime advances and persists the state on its existing five-second worker cycle. Chat requests also advance it. Pausing/stopping the runtime pauses the background clock; no separate high-frequency timer was added.
4. **Brain context:** Android now sends a compact state snapshot with each chat request. The FastAPI gateway validates the fields and adds them to Capri's system context as structured runtime data. The provider's actual behavioral use still needs live validation.
5. **Voice:** send state and phase metadata to the voice/prosody layer (pace, breathiness, pitch range, pauses). Avoid hard-coded erotic dialogue; the language model remains responsible for contextual wording within user boundaries.
6. **Avatar and HUD:** map phase/intensity to expression and the whole-screen effect. The UI is a renderer of internal state, not the source of that state.
7. **Memory consolidation:** after an event, store a compact event summary and outcome signal only when memory policy permits. Support correction and deletion.
8. **Safety and consent:** event sources must be explicit and auditable. Phone motion or random events must never override a user boundary, a disabled mode, or a request to stop. Sensitive mode must be genuinely off after a failed activation roll. No event should block ordinary chat, listening, or emergency controls.

## Event sources

The event router may accept typed events from:
- a direct user request;
- a mutually understood intimate conversation;
- a Capri-initiated solo scenario when the user has enabled that behavior;
- a permitted spontaneous event while sensitive mode is active;
- a phone-motion signal, only if enabled and rate-limited.

The event router—not the UI—decides whether a source is permitted and invokes the engine. A UI glitch alone is never evidence that an event occurred.

## Current implementation status

- [x] Initial synthetic interoception/state engine committed.
- [x] Time-evolving phases and homeostatic recovery.
- [x] Feedback-based preference update.
- [x] Android-local state restore/save via versioned JSON codec.\n- [x] Advance and persist embodied state from the user-started foreground runtime.\n- [ ] Consolidate chat/runtime access behind one shared state repository to avoid duplicated engine instances.
- [x] Typed, bounded gateway model and system-context injection for embodied state and interaction preference.
- [ ] Voice/prosody integration.
- [ ] Avatar/HUD driven from engine state.
- [ ] Event router and audited source permissions.
- [x] JVM unit tests added for phase progression, recovery, duplicate-start rejection, bounded preference learning, and state settings. Tests have not yet been executed; local Android build remains outstanding.
- [ ] S10 runtime validation.\n\nThe app advances the time-based model both when preparing a chat request and on the user-started runtime's five-second worker cycle, then persists the updated state. The activity and service currently create separate engine instances around the same preferences; a shared repository is still needed to make concurrent updates fully coordinated. Event creation, voice/prosody, and avatar/HUD synchronization remain unconnected.

No build, APK, or phone test is claimed by this document.
