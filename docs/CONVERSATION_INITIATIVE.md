# Capri conversation initiative

## Current Android behavior

- Initiative is disabled by default and must be explicitly enabled in the app.
- When enabled, the Android activity schedules a check every 30 minutes while it is resumed in the foreground.
- The same check can be requested manually with the "Ask Capri" button.
- The scheduler is removed on pause and destruction; it is not a background service or a persistent job.
- Microphone transcripts do not trigger initiative checks.
- A check sends up to 12 recent chat messages and the user's explicitly saved memory notes to the configured HTTPS brain gateway.
- The brain may return one candidate or no candidate. The Android client validates and filters it before adding it to chat.
- Delivery is skipped if the activity is no longer resumed when the response arrives.
- A 30-minute cooldown is enforced from the last delivered initiative. Duplicate topic suppression is held in the in-memory initiative engine.

## Known limitations

- Quiet hours are not configured yet; the current initiative context passes quietHours=false.
- Activity classification is UNKNOWN, so the scheduler cannot yet distinguish focused work, sleep, or conversation with another person.
- Checks run only while the activity is foreground/resumed. They do not continue with the screen off or after the app leaves the foreground.
- A request already sent when the activity pauses may finish at the gateway, but its response is discarded by the Android client.
- The feature has not been compiled, unit-tested, integration-tested, or installed on a physical S10 in this work session.

## Privacy and control

- Opt-in defaults to off.
- Turning opt-in off removes future scheduled callbacks.
- The scheduler does not start microphone capture and does not send microphone transcripts.
- The gateway receives recent chat and saved notes only when an initiative request is made.
- No response, model output, or reminder authorizes device access or other external actions.
