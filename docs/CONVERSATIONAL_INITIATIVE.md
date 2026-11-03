# Capri persistent runtime and conversational initiative

## Owner directive

Capri is intended to remain operational 24/7 until Raven explicitly presses
the dedicated **Power Off Capri** control. Closing the activity, navigating
away, locking the screen, or switching apps must not be interpreted as a
request to shut Capri down.

The owner-visible power control is the sole normal shutdown path. A separate
emergency OS stop or loss of power may still terminate execution; Android
cannot guarantee operation through device shutdown, force-stop, crashes,
battery depletion, or revoked permissions.

## Required runtime architecture

- Move persistent runtime ownership out of the Activity and into an Android
  foreground service with an ongoing, visible notification.
- Activity lifecycle events must not stop the runtime. The UI binds/unbinds
  from the service and displays its actual state.
- Add a dedicated, explicit **Power Off Capri** action. It requests an orderly
  shutdown, stops scheduled work and listening, releases resources, and stops
  the foreground service.
- Add a deliberate **Start Capri** action after a user-initiated shutdown.
  Persist the desired on/off state and restore the runtime after ordinary
  process recreation or reboot only when Android permissions and platform
  policy allow it.
- Do not use hidden execution, notification suppression, permission bypasses,
  or attempts to defeat Android force-stop/background restrictions.
- Keep a visible status indicator for running, starting, paused by platform,
  disconnected, and powered off states. Never report running when the service
  is not alive.

## Initiative behavior

- Keep conversational initiative opt-in separate from Capri's master power.
- When initiative is enabled and Capri is powered on, schedule checks
  independently of whether the Activity is open.
- Keep the existing cooldown, relevance/priority/expiry validation, duplicate
  topic suppression, and explicit saved-context limits.
- Add configurable quiet hours and a user-visible pause control.
- Do not infer that the owner is available merely because the process is alive.
  Presence and activity classification must be privacy-preserving and
  conservative; UNKNOWN must not be treated as permission for intrusive
  interruptions.
- Network requests may use the configured HTTPS brain gateway. If disconnected,
  queue no sensitive data for indefinite replay; report offline and use only
  explicitly configured local fallback capabilities.

## Listening and privacy

- Persistent runtime does not mean unrestricted ambient recording.
- Microphone use requires a separate explicit listening opt-in, Android
  microphone permission, a visible foreground-service microphone indicator,
  and an obvious in-app/notification stop control.
- Do not store raw ambient audio. Do not transmit ambient audio or transcripts
  without the separately defined consent and local-recognition policy.
- The owner power-off control must stop microphone capture and release the
  microphone immediately.
- Do not access cameras, sensors, accounts, or other devices merely because
  Capri is powered on. Each capability retains its own permission and
  action-specific owner consent.

## Validation status

The existing initiative timer is Activity-scoped and is not yet a persistent
runtime. This document defines the target architecture, not a claim that it
has been implemented. Android compilation, service lifecycle tests, reboot
behavior, notification/action verification, battery testing, and physical S10
verification remain outstanding. Do not install or test on Raven's daily S10
without explicit permission.
