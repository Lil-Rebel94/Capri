# Capri conversational initiative

## Current Android behavior

- Initiative is disabled by default and requires an explicit opt-in.
- With opt-in enabled, Android schedules a check every 30 minutes only while
  the Capri activity is resumed (visible/foreground). The callback is removed
  when the activity pauses or is destroyed.
- The user can also request an immediate check with the manual button.
- A check sends up to the last 12 conversation messages and up to 50 saved
  memory notes to the configured HTTPS brain gateway. The gateway token is
  session-only and is not persisted by this feature.
- The model may return one candidate or no candidate. The Android initiative
  engine applies relevance, priority, expiry, duplicate-topic, opt-in, and
  cooldown checks before adding a candidate to chat.
- A delivered candidate is spoken only if the device TTS engine is ready.
- The initiative scheduler does not use the microphone, record ambient audio,
  run while the app is backgrounded, or execute tools/actions.

## Not implemented yet

- User-configurable quiet hours; the current initiative context does not
  apply a quiet-hours schedule.
- Reliable activity classification beyond the current UNKNOWN foreground
  state.
- Background scheduling or delivery while Capri is closed.
- A device-side integration test of the timer and network request lifecycle.

This is a foreground-only conversational feature, not a persistent background
agent. Android compilation, automated test execution, and S10 verification
remain separate validation steps.
