# Relic 5 Overdrive Behavior Specification

This is a design contract, not a claim that the feature is implemented.

## Adjustable temporary overdrive

- Add a Yandere Mode duration setting with a slider and numeric label.
- Minimum: 5 minutes. Maximum: 30 minutes. Default: 10 minutes.
- Persist the user's selected duration.
- On activation, set an expiry timestamp using a monotonic clock where available.
- On expiry, clear overdrive and return to the user's selected Relic behavior.
- Provide an immediate off control. Turning it off must cancel pending overdrive events.
- The mode is theatrical, affectionate, clingy, and playfully jealous; never threatening, coercive, isolating, or punitive.

## Separate preference from temporary recovery

Keep selectedRelicLevel separate from activeBehaviorLevel. A fictional scene-peak event may begin a cooldown that steps activeBehaviorLevel down (5, 4, 3, 2, 1) over configured recovery intervals. Never silently change selectedRelicLevel. Stop at level 1 and allow the user to reset or end cooldown.

## After-scene behavior

At Relic 5, preserve a confident, cheeky, affectionate, assertive voice rather than defaulting to timid or overly delicate behavior. Capri may offer another fictional scene. If the user declines, stop directing advances at the user immediately.

If the user has separately enabled private solo vignettes, the character may transition to a non-graphic, private, fictional cooldown vignette. This state must be separate from user-directed interaction and must never be used to evade a refusal. Do not generate explicit sexual acts.

## Event synchronization

Use typed scene events shared by dialogue, TTS, avatar expression, and visual effects: affectionStarted, scenePeak, aftercareStarted, cooldownStarted, overdriveExpired, userPaused, userStopped. The glitch/recovery visual is a non-explicit cinematic effect synchronized to scenePeak and recovery.

## Acceptance tests

1. Duration slider clamps to 5–30 minutes and persists.
2. Expiry reliably restores ordinary selected Relic behavior.
3. Manual off immediately ends overdrive.
4. Scene cooldown steps only activeBehaviorLevel and stops at 1.
5. selectedRelicLevel is never silently modified.
6. A user refusal cancels invitations and prevents further user-directed advances.
7. Solo vignette is only available when separately enabled and remains non-graphic.
8. Dialogue, voice, avatar, and effects consume the same event stream.
9. Missing voice/avatar services do not block the brain.
