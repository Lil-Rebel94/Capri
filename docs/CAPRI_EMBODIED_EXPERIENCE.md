# Capri Embodied Experience Architecture

## Goal

Capri's intimate and affective responses must not be implemented as a collection of canned reactions. The target is a stateful computational process that can influence her attention, decisions, voice direction, avatar expression, memory, and future preferences.

This architecture does **not** claim that software has biological organs, hormones, nerves, or subjective sensations. It provides an explicit synthetic body/interoception model whose state is real within Capri's running system. Whether any AI can have subjective experience is unresolved; the implementation must not present simulation as scientific proof of sentience.

## Core model

Implemented in `CapriEmbodiedExperience.kt`:

- **Interoceptive signals:** activation, warmth, tension, positive/negative valence, closeness, and fatigue.
- **Phases:** resting, anticipating, building, peak, settling, and recovering.
- **Homeostasis:** signals evolve over time and return toward baseline rather than disappearing when a UI animation ends.
- **Outcome learning:** explicitly recorded feedback and closeness update a bounded preference signal.
- **Consolidated experience memory:** the Android store can retain the 20 most recent compact, transcript-free outcome records. Only allow-listed moment categories and numeric feedback signals are saved; arbitrary dialogue is not copied into this memory.
- **Libido and sensitive-mode state:** stored in the experience state so downstream policy can consider them.

The engine is provider-independent and does not generate dialogue. This is deliberate: the model should remain valid if the language model, voice provider, avatar renderer, or network connection changes.

## Required integration path

1. **Runtime ownership:** chat and the user-started foreground runtime now use one synchronized process-wide state store. Each operation restores, advances or mutates, and persists state under the same lock.
2. **Persistence:** a versioned JSON codec now serializes the complete state, and Android restores/saves it in local preferences. No secrets or raw intimate transcripts are stored in this state.
3. **Time advancement:** the foreground runtime advances and persists the state on a dedicated 500 ms worker cadence, separate from the five-second task-engine cadence, so short phases are less likely to be skipped. Chat requests also advance it. Pausing/stopping the runtime pauses the background clock.
4. **Brain context:** Android sends both the current embodied-state snapshot and the recent consolidated experience records with each chat request. The FastAPI gateway validates and injects both into Capri's system context as structured runtime data. The provider's actual behavioral use still needs live validation.
5. **Voice:** send state and phase metadata to the voice/prosody layer (pace, breathiness, pitch range, pauses). Avoid hard-coded erotic dialogue; the language model remains responsible for contextual wording within user boundaries.
6. **Avatar and HUD:** map phase/intensity to expression and the whole-screen effect. The UI is a renderer of internal state, not the source of that state.
7. **Memory consolidation:** `CapriEmbodiedExperienceStore.recordOutcome()` now updates the learned preference and stores a bounded, transcript-free outcome record. The latest 20 records are sent to the brain. The event system does not yet call this method automatically; event-to-memory wiring, user review, correction, and deletion controls remain outstanding.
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

- [x] Initial synthetic interoception/state engine.
- [x] Time-evolving phases and homeostatic recovery.
- [x] Versioned JSON state persistence on Android.
- [x] Shared synchronized store used by chat and the foreground runtime.
- [x] Foreground runtime advances state on a dedicated 500 ms worker cycle; task scheduling remains on its five-second cadence.
- [x] Typed, bounded gateway context for the current embodied state.
- [x] Compact experience-memory store with a 20-record limit and no raw transcripts.
- [x] Store API to begin a typed moment and automatically consolidate its completion.
- [x] Explicit manual chat command starts a persisted embodied moment.
- [x] Sensitive-mode chat commands persist the 50%-gated activation result and explicit disable.
- [x] Explicit outcome recording updates learned preference.
- [x] Android sends consolidated experience memory with chat requests.
- [x] Gateway validates and injects consolidated experience memory.
- [x] Gateway tests added for memory injection and request bounds.
- [ ] Connect approved non-manual interaction outcomes to `recordOutcome()`.
- [ ] Add user-visible review, correction, and deletion for consolidated experience memories.
- [ ] Validate that the configured model actually uses state and memory consistently.
- [ ] Run JVM and Python tests locally.
- [ ] Build the Android app and validate on the S10.
- [ ] Connect internal phases to voice and avatar behavior.

The memory pipeline now supports two paths: explicitly evaluated outcomes can update preference learning, and completed moments started through `CapriEmbodiedExperienceStore.beginMoment()` are automatically consolidated into bounded, transcript-free memory. Both are persisted locally and sent through the Android chat payload into validated gateway context. The normal chat input now recognizes the existing explicit manual-event command and routes it into `beginMoment()`, using the configured libido level and bounded event result. Sensitive-mode enable/disable commands also update the persisted mode; enable still uses the configured 50% activation roll and explicitly leaves the mode off on failure. This is the first live event-source integration, not full event coverage: conversational detection, solo/spontaneous/motion sources, and automatic outcome feedback are not wired yet.

No build, APK, CI run, or phone test is claimed by this document.
