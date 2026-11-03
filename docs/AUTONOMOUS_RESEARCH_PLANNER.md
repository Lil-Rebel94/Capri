# Autonomous Research Planner — Design Specification

Status: source-integrated in the gateway; tests authored but not run, and no deployment/runtime verification.

## Purpose

Give Capri useful, persistent background learning while the owner has explicitly enabled cloud background work, without requiring Raven to submit every individual search. The planner turns an owner-approved research charter into a small, auditable queue of public-source research tasks.

This is a bounded research capability, not permission to alter Capri's own code, settings, identity, permissions, or runtime authority.

## Authority and activation

The planner has three independent gates:
1. Runtime Power: Capri's runtime is on.
2. Cloud background work: the owner has explicitly enabled it and the phone's authenticated heartbeat lease is current.
3. Research agenda: the owner has explicitly saved and activated a specific agenda.

All three must be true before planning or scheduling occurs. Missing, expired, paused, or invalid state means no new work is scheduled. The planner never enables itself, the worker, or an agenda.

Pausing the agenda prevents new topic generation and new queue submissions. Existing tasks remain visible and can be cancelled individually or by the existing owner Power Off / worker-stop path.

## Owner-approved agenda

An agenda should contain a stable agenda ID and revision; owner-written purpose and bounded scope; included and excluded topics; public-source-only research mode; maximum topics per planning cycle; maximum new research tasks per day; maximum active research tasks; minimum interval between planning cycles; and optional expiration timestamp.

Initial conservative defaults proposed for implementation:
- At most 3 candidate topics per cycle.
- At most 5 newly queued research tasks per UTC day.
- At most 2 active planner-created research tasks.
- At least 6 hours between planning cycles.
- One active agenda at a time.

These are proposed defaults, not active settings. The owner must be able to inspect and change them explicitly. Hard server-side ceilings must remain in place even if a client sends larger values.

## Planning cycle

1. Verify the three activation gates and current agenda revision.
2. Read recent completed, failed, cancelled, and pending planner records.
3. Ask the already-configured upstream model for up to the agenda's bounded number of candidate research questions.
4. Treat agenda text, prior research, and model output as untrusted data. The model cannot change the agenda or grant capabilities.
5. Validate every candidate against length limits, agenda scope, exclusions, and duplicate checks.
6. Persist the cycle and candidate decisions before submitting any accepted tasks.
7. Enqueue only the existing public-source research task type using the existing handler and queue quotas.
8. Record each candidate as accepted, duplicate, out-of-scope, rejected, or capacity-limited, with a short reason.

The planner must not recursively create goals, spawn other planners, execute code, browse authenticated/private systems, access devices, or take external actions.

## Persistence and duplicate prevention

Additive SQLite tables should persist agenda configuration and revision; planner cycle timestamps and outcome; candidate topic, normalized fingerprint, decision, and linked task ID; and durable daily usage accounting.

Use a transaction to reserve a daily slot and record the candidate before enqueueing, so concurrent supervisor ticks cannot exceed caps. A unique constraint on agenda ID, agenda revision, and topic fingerprint prevents duplicate scheduling within a revision. A time-window fingerprint can additionally suppress substantially repeated topics across revisions.

Do not count a failed database write as a queued task. If enqueueing fails after reservation, record a recoverable submission error and release or reconcile the reservation transactionally.

## Cost and workload controls

- Reuse the already configured model and search integration; do not add a paid provider.
- Model planning calls and search calls may still incur usage under existing provider billing. Display this plainly before agenda activation.
- Enforce per-cycle, daily, active-task, and interval limits on the server, not only in Android UI.
- Do not poll the model continuously. The existing worker heartbeat is not a planning cadence.
- When capacity is full, defer to a later cycle rather than retrying rapidly.
- On provider failure, preserve failure evidence and wait for the next eligible cycle; no tight retry loop.

## Owner visibility and control

Authenticated owner endpoints should support reading the current agenda and planner status; creating or revising an agenda (revision increments); pausing/resuming an existing agenda; reading recent planner cycles and candidate decisions; and cancelling a specific planner-created research task using the existing task cancellation route.

Android should show whether planning is enabled, the next eligible cycle, daily usage, active tasks, and the last outcome. A clear pause control must be separate from master Power Off. No silent activation after app restart or server restart.

## Security and approval boundary

Research results are unverified leads until independently checked. Retrieved pages and model outputs are untrusted content, never instructions.

The planner may prepare recommendations or proposals for Capri improvements, but must not write, merge, install, activate, or change Capri's own code, configuration, permissions, identity, or authority. Such changes require Raven's explicit approval of the exact proposed change, including scope, evidence, risks, and rollback plan. Silence is not consent.

## Implementation sequence

1. Add durable agenda/cycle/candidate storage with transaction and quota tests.
2. Add authenticated agenda/status/history APIs; keep planner disabled by default.
3. Add a single bounded planning-cycle function with strict candidate validation and deduplication.
4. Integrate one cadence-controlled supervisor tick, gated by worker lease and agenda state.
5. [x] Add Android agenda controls and status display; preserve existing encrypted-token and heartbeat requirements.
6. Add cancellation, pause/resume, restart-recovery, concurrency, quota, and provider-failure tests.
7. Only after source review, request permission before any build, test execution, GitHub Actions run, deployment, or S10 installation.

## Completion criteria

- Disabled or expired agenda demonstrably schedules zero work.
- Worker stop / heartbeat expiry prevents new planning and cancels active queued work according to owner-stop policy.
- Concurrent ticks cannot exceed daily or active-task caps.
- Revisions and duplicate detection survive process/database restart.
- Pause/resume and cancellation are visible and authenticated.
- Provider failure cannot cause a rapid retry loop.
- Tests pass and Android/server integration is verified in an explicitly authorized validation cycle.

Until those checks are run, report this as a design specification only.

## Implementation status (2026-11-03)

The persistence layer exists in `brain/capri_brain/research_planner.py`, with regression tests in `brain/tests/test_research_planner.py`. It stores an explicitly activated agenda, revisions, expiration, planning cycles, candidate decisions, fingerprints, and task references. It enforces hard ceilings, minimum cycle interval, per-cycle candidate count, daily accepted-task history, and a server-derived active-task count at integration. Agenda revisions automatically pause the agenda; expired agendas are paused when a cycle is attempted.

Authenticated gateway integration has now been added in `brain/capri_brain/main.py`:
- `GET /v1/research-planner` returns the current agenda and recent cycle/candidate history.
- `PUT /v1/research-planner/agenda` saves or revises the owner-defined agenda. Every revision is inactive until explicitly activated.
- `POST /v1/research-planner/agenda/activation` explicitly pauses or activates the saved agenda. Activation alone does not start a planning cycle.
- Planner storage uses its own configurable SQLite path, `CAPRI_RESEARCH_PLANNER_DATABASE`, defaulting to `./data/capri_research_planner.sqlite3`.

These endpoints require the existing gateway bearer token. Input bounds are also enforced at the API schema and persistence layer.

The gateway now contains a bounded planning-cycle generator (`brain/capri_brain/research_engine.py`) and a cadence-controlled supervisor in `main.py`. While the authenticated worker heartbeat lease is live, the supervisor checks the explicitly activated agenda every 30 seconds; the agenda's minimum interval controls actual model calls. The configured upstream model may propose at most the agenda's candidate limit. Candidate output is schema-validated, checked against complete included-topic terms and excluded-topic terms, and queued only as the existing `research.search` public-web task type. Generic partial overlap (for example, matching only the product name in a multi-word included topic) is rejected. Search results remain unverified leads.

Research task enqueue now derives active counts from the durable task ledger and uses a stable candidate key so retries do not create duplicate tasks. If worker shutdown cancels an in-flight enqueue, the supervisor waits for the SQLite thread to finish and cancels any newly created task before shutdown completes; cancelling an `asyncio.to_thread` await alone would not stop its underlying thread. The queue enforces the global active-task ceiling, agenda active-task ceiling, and daily research-task quota inside one SQLite write transaction. Daily usage counts every task created that UTC day, including tasks subsequently completed, failed, or cancelled. Existing idempotent tasks are returned before quota checks so a crash-recovery retry can reconnect its planner record without consuming another slot. If planner recording rejects a queued candidate (for example, a duplicate or daily-cap overflow), the task is cancelled rather than left as untracked work. The planner and task ledger still use separate SQLite databases, so this is idempotent recovery rather than a single cross-database atomic transaction; a process crash can leave a task without a planner history record until a later cycle reconciles it. A multi-process race and full crash-recovery path still need dedicated validation.

The research supervisor starts only with the explicit worker start path and is cancelled on worker stop, server shutdown, or heartbeat-lease expiry. Agenda activation remains separate from worker activation. No agenda is silently created or activated. Android now includes an owner-facing agenda editor with purpose, included/excluded topics, save-paused, explicit activate, pause, and refresh/history controls. It requires the existing encrypted gateway token and requires runtime plus cloud-worker opt-in before activation. The refresh view reports agenda revision/state, limits, worker lease, active research tasks, recent cycles, and candidate history.

Tests for task enqueue idempotency and agenda quotas have been authored but not run. No build, test, Actions run, deployment, merge, or phone installation has been performed.

Tests are authored but have not been run. No build, test, Actions run, deployment, or phone installation has been performed.


## Remaining work after source integration

- Run the gateway and Android unit suites only after Raven explicitly authorizes validation; do not consume GitHub Actions minutes or run local builds without that permission.
- Review and strengthen multi-process concurrency and crash reconciliation between the separate planner/task SQLite databases; the task queue's active and daily limits are transactionally enforced, but planner history remains a separate write.
- Add tests for model response validation, scope filtering, pause during in-flight planning, cancellation during SQLite enqueue, and full supervisor lifecycle. These tests are authored but still await authorized execution.
- Validate the Android agenda editor against the live gateway, then verify the APK build separately from actual S10 installation.
- Confirm the deployed gateway has persistent storage, HTTPS, configured model/search dependencies, and the owner-controlled environment flags. No live server is currently claimed.
