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


## Runtime implementation checkpoint — 2026-11-03

The first Android runtime foundation is now present in the application source:

- `CapriRuntimeService` is a separate Android foreground service, not owned by the Activity.
- The service is declared as a visible `specialUse` foreground service with a specific companion-runtime subtype and required Android permission.
- The UI now exposes explicit **Power On Capri** and **Power Off Capri** controls.
- The persistent notification exposes its own **Power Off Capri** action.
- The service uses `START_STICKY` for Android-initiated process recreation and `stopWithTask=false` so removing the Activity task does not itself stop the service.
- The runtime state is stored separately from Activity state.
- The core runtime does not request microphone access. The existing microphone service remains separately user-started.

Important limits at this checkpoint:

- This is a persistent-process foundation, not yet Capri's complete autonomous brain/runtime loop. It does not yet perform background inference, schedule initiative, or reconnect to the gateway.
- Reboot restoration is not implemented.
- Android can still stop or restrict a service because of force-stop, OS policy, resource pressure, permission changes, shutdown, or battery exhaustion. The app cannot promise literal uninterrupted 24/7 operation.
- Android 14+ special-use foreground service eligibility and distribution-policy compliance must be checked before release. The notification remains visible; no stealth or OS-control evasion is intended.
- Build, unit tests, device install, task-removal behavior, and process-recreation behavior have not been verified. No GitHub Actions run was started.


### Runtime lifecycle follow-up

The runtime service now also persists a separate owner-desired-power state:

- Explicit Power On records both desired-on and active state.
- Explicit Power Off clears desired-on before stopping the service.
- If Android recreates a sticky service after process death, a null restart intent checks the saved desired-on flag before resuming.
- A boot receiver requests restoration only when the owner had left Capri powered on.
- Boot restoration catches Android background-start and permission denials; it does not retry, hide itself, or bypass platform restrictions.
- Service destruction clears the live-active indicator but preserves desired-on, allowing a system recreation to restore the service.

This remains unverified on-device. Some Android/OEM configurations may deny boot restoration or special-use foreground service eligibility. The user-visible notification and explicit owner power-off remain mandatory.


### Gateway handoff checkpoint — 2026-11-03

The Android app now stores gateway URL and the opt-in encrypted bearer token in a
shared app-private preference file so the foreground runtime can read them
without depending on the Activity. Existing Activity-scoped values are migrated
when the UI opens. Session-only tokens remain unavailable to the service after
the Activity/process ends, by design.

The runtime performs one bounded authenticated HTTPS request to
`/v1/status` when it starts or is recreated. It disables redirects, uses
bounded connect/read timeouts, and reports the HTTP outcome in its ongoing
notification. The status endpoint only confirms gateway/provider readiness;
it does not run chat inference or an initiative loop.

Outstanding: validate the full chat path from the service, add an owner-controlled
background initiative scheduler, improve actual runtime-state reporting, and
verify lifecycle behavior on supported Android versions. No build, tests,
Actions run, or device installation has been performed for this checkpoint.

### Presence-policy correction — 2026-11-03

The initiative decision policy now treats UNKNOWN user activity as unavailable
for initiating a conversation. Initiative requires an explicit
SPEAKING_TO_CAPRI classification, in addition to opt-in, no quiet hours, and
the cooldown. This prevents a powered-on runtime or missing presence signal
from being interpreted as permission to interrupt. Unit-test expectations were
updated accordingly; tests have not been run.

### Manual request remains distinct — 2026-11-03

The foreground “Ask Capri” button is an explicit owner request. It does not
use the automatic initiative presence gate or its automatic cooldown. The
background initiative policy remains conservative: automatic suggestions
require an explicit SPEAKING_TO_CAPRI activity classification. This avoids
accidentally making the manual button unusable when presence is UNKNOWN.
### Owner-controlled server worker lifecycle — 2026-11-03

The cloud worker now has two separate controls:

- `CAPRI_WORKER_ENABLED=true` is a server-operator capability ceiling. It allows the authenticated owner to start the worker; it no longer starts work automatically at server boot.
- `POST /v1/worker/start` explicitly starts the worker after gateway-token authentication.
- `POST /v1/worker/stop` stops the worker and cancels all pending/running tasks. Completed task evidence remains in the ledger.
- `/v1/status` distinguishes server-side worker availability from whether the worker is actually enabled/running.
- Task and goal submission return HTTP 409 while the worker is off, preventing new work from accumulating in a disabled queue.
- The durable queue enforces a transactional ceiling of 24 active tasks and 3 active goals; only the two registered text-only task kinds can be submitted.
- Server shutdown also stops the worker and cancels active queued work.

This is a server-side control surface, not yet an Android integration. The Android runtime does not currently call the start/stop endpoints or send a worker heartbeat. Until that integration and a bounded lease/heartbeat design are complete, powering off the Android runtime cannot be assumed to stop a remote worker. Do not enable server worker capability for unattended use yet.

Task cancellation is cooperative: active async handlers are cancelled by the worker shutdown path; the task ledger marks pending/running work cancelled so late results cannot be recorded as authoritative. External services may still finish an already-issued request after cancellation.

Validation remains pending. No build, test suite, GitHub Actions run, or device installation was started for this change.


### Cloud worker lease follow-up — 2026-11-03

The server now grants a 90-second lease when the owner explicitly starts the cloud worker. The Android runtime must renew the lease through authenticated `POST /v1/worker/heartbeat`. A dedicated monitor runs independently of goal evaluation; when the lease expires, it cancels pending/running tasks, stops the worker, and stops the goal supervisor. The Android foreground runtime now has a separate persisted cloud-background-work opt-in. When the runtime is on and the owner has explicitly saved the HTTPS gateway token using Android Keystore-backed encrypted storage, it calls `/v1/worker/start`, renews the lease every 30 seconds, and requests `/v1/worker/stop` on Power Off or opt-out. Session-only credentials are never copied into background storage. If Android kills the process or connectivity disappears, the 90-second server lease expires. The Android app can submit owner-directed goals through `/v1/goals`; it does not yet autonomously invent topics or goals. The worker processes owner-submitted goals and other supported tasks already present in the server queue. No build, tests, Actions run, deployment, or S10 installation has been performed; this integration is source-implemented but not runtime-verified.


### Owner-directed cloud goals — 2026-11-03

The Android app now exposes explicit submit, check, and cancel controls for the existing `/v1/goals` workflow. Queueing requires Capri runtime Power On, the separate cloud-worker opt-in, and an owner-saved encrypted gateway token. The server plans 1–8 bounded text-reasoning steps; it does not grant code execution, device access, credentials, tools, or external-action authority. Android stores only the returned opaque goal ID for status retrieval. The workflow uses the already-configured upstream model; no new provider or paid service was selected, and any provider usage/billing depends on that existing configuration. Source implementation only; build and runtime validation remain pending.


### Owner-directed background research — 2026-11-03

The Android app can queue the user's current public-research query as a `research.search` task and retrieve its status/results later. It does not invent the query. Returned sources are labeled unverified leads. The Android UI exposes owner-authenticated cancellation for the last queued research task through `POST /v1/tasks/{task_id}/cancel`. The task store atomically marks the task cancelled, so a worker cannot later overwrite that terminal state with a result. A blocking search already running in a background thread may still finish its external request, but its result is discarded. Master Power Off continues to cancel all pending/running tasks and stop the cloud worker. Search execution uses the existing server search integration; no new paid search provider was selected.
