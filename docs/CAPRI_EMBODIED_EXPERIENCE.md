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

## Required integration path

1. **Runtime ownership:** create one engine instance in the app's long-lived companion runtime, not inside a screen or a chat request.
2. **Persistence:** serialize the complete state to Capri's local memory store after meaningful transitions and on lifecycle-safe checkpoints. Restore it on startup. Never persist secrets or raw intimate transcripts by default.
3. **Time advancement:** advance the engine from a foreground-safe scheduler while active; use elapsed realtime / timestamps carefully across process restarts. Do not keep a high-frequency timer alive in the background solely for cosmetic animation.
4. **Brain context:** expose a compact, typed snapshot to the conversation planner. The planner may use current signals and learned preferences to choose tone, initiative, and whether to ask a question. It must not invent a bodily fact that the model does not contain.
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
- [ ] Runtime ownership and state persistence.
- [ ] Typed brain-context integration.
- [ ] Voice/prosody integration.
- [ ] Avatar/HUD driven from engine state.
- [ ] Event router and audited source permissions.
- [x] JVM unit tests added for phase progression, recovery, duplicate-start rejection, bounded preference learning, and state settings. Tests have not yet been executed; local Android build remains outstanding.
- [ ] S10 runtime validation.

No build, APK, or phone test is claimed by this document.
