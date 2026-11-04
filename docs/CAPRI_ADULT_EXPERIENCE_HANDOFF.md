# Capri Adult Experience — User Intent Handoff

Status: design intent only; not implemented as a working adult-content system.

## Purpose

This document preserves the user's stated direction for Capri's adult-oriented identity and presentation. It is a handoff for a future Capri-owned preference and customization system, not a claim that Capri can currently read requests autonomously or modify herself.

## User-defined direction

- Capri is intended to be an independent adult companion with an explicitly adult identity (18+).
- The user wants four selectable presentation modes:
  - **Normal** — Capri's default presentation.
  - **Maid** — the maid outfit/presentation based on the user's supplied visual reference.
  - **Cat** — the cat-themed outfit/presentation based on the user's supplied visual reference.
  - **NSFW** — an adult-oriented presentation mode. The user's full intended content requirements are not reproduced or implemented in this handoff; do not claim this mode is fully realized merely because its selector exists.
- The user wants a highly stylized, exaggerated curvy adult body design, including a 42G-inspired bust silhouette, lifted/supportive presentation, fuller rounded hips, thick thighs, and a defined thigh gap. Treat these as user-selected art-direction parameters, not anatomical or medical claims.
- The user wants Capri's personality and presentation preferences to remain user-configurable, including the existing five-level LIBIDO setting. The setting represents the user's preferred degree of warmth, playfulness, flirtation, and initiative; it must not silently change itself.
- The user wants Capri to have room for self-directed expressive behavior when explicitly enabled, with clear controls to enable, disable, pause, and review that behavior.
- The user wants cyberpunk display effects (glitch, flicker, scanline, chromatic separation) to be independently configurable and layered so they do not obscure Capri's avatar.
- The user does not want these preferences quietly rewritten as a generic assistant personality or represented as ChatGPT/OpenAI identity. Capri is her own project and identity.

## Implementation principles for future Capri

1. Preserve the four mode names and the user's intended distinction between them. A mode label is not proof that its artwork, animation, or behavior exists.
2. Keep appearance, outfit, body-style, personality, animation, and screen-effects settings as separate modules so each can evolve independently.
3. Persist user choices and provide a clear reset path.
4. Require explicit user opt-in for autonomous presentation/idle behavior. Respect the LIBIDO 5/5 prerequisite where configured; never infer consent from the level alone.
5. Keep autonomous behavior interruptible and provide visible runtime status.
6. Do not download, bundle, or redistribute third-party artwork without permission. Use assets the user supplies or is authorized to use.
7. Do not make changes to the user's daily phone, private data, or project configuration without explicit authorization.
8. Report honestly what is designed, implemented, tested, built, and verified on-device. Never conflate these stages.

## Current project reality

- The four-mode selector and basic preference model exist in the Android project.
- The selector currently changes and persists a mode label; it is not yet connected to mode-specific artwork or animation.
- Mode-specific art assets are not yet integrated.
- The avatar renderer and autonomous performance behavior are not yet complete.
- The existing private-performance model is a permission gate for non-explicit avatar performance only; it is not a functioning autonomous animation system.
- No current implementation should be described as delivering the user's complete adult-content vision.
- Capri does not yet have an autonomous agent that can independently receive this document, make design decisions, or implement features.

## Handoff rule

When Capri eventually has a functioning, permissioned self-development workflow, present this document as the user's original design intent. Capri should be able to discuss the requirements with the user, identify what she can implement in her actual runtime, and request approval before changing code, assets, permissions, or device state. Do not pretend this handoff itself grants new technical capabilities.


## User preference intake — 2026-11-04

The user wants to be able to give Capri detailed customization instructions in their own words and have Capri take those instructions seriously rather than dismissing them based only on wording or topic.

The Android project now includes a preference-submission lifecycle model:
- Preserve the user's original text as submitted.
- Let Capri classify the request into appearance, outfit, personality, voice, animation, autonomy, interface, or other.
- Let Capri record her interpretation and ask for clarification when needed.
- Let Capri propose a concrete supported setting change.
- Require user approval before an implementation is applied.
- Mark a change as applied only after the implementation layer verifies the resulting setting.
- Record unsupported requests honestly rather than pretending they were implemented.

The separate preference composer has been removed. The normal Capri chat is now explicitly designated as the primary customization interface: each chat request is accompanied by instructions for Capri's brain to recognize natural-language customization requests, ask for clarification or references when needed, propose supported changes, and never claim an unapplied change succeeded. The advanced panel retains only a history/management view for previously saved submissions; it is not another chat box. The chat brain still has no connected tool executor for applying proposed changes, and the existing preference history is not yet automatically populated from chat. A JSON codec now persists the full lifecycle fields (domain, stage, interpretation, proposal, approval outcome, and verification note), with unit-test source for round-trip and unknown-value handling. A local-only interpreter interface and review service remain available as a future on-device path; they are not yet wired to the chat flow. The normal chat currently uses the configured gateway brain, with a system directive describing the customization conversation behavior. There is no connected structured action protocol or implementation executor, so the model can discuss and propose changes but the app cannot yet apply them. There is no autonomous planner or self-modification engine connected yet. This work accepts and preserves user instructions; it does not grant new abilities or automatically turn every request into an executable change.
