# Capri self-extending tool architecture

## Goal

When Capri cannot complete a valid request because a capability is missing, she should identify the gap, research available APIs/libraries, propose a tool, implement it, test it, and make it available with the minimum necessary permission. She should report what passed and what remains blocked rather than claim success without evidence.

## Required lifecycle

1. **Detect the gap** — distinguish a missing tool from a missing permission, unavailable hardware, unsupported OS feature, network failure, or ambiguous request.
2. **Write a bounded specification** — goal, input/output schema, dependencies, capability IDs, risk level, offline behavior, and acceptance tests.
3. **Research dependencies** — prefer maintained open-source libraries and official APIs; record license, version, provenance, and known vulnerabilities.
4. **Generate/implement** — build in an isolated worker, not in the privileged Android process.
5. **Validate** — static analysis, dependency audit, unit/integration tests, resource limits, network policy checks, and regression tests.
6. **Review capability scope** — request only the smallest required grants. User-approved grants may be reused only when the grant is still valid and the platform permits it.
7. **Sign and install** — install a versioned artifact with a manifest, integrity hash, provenance, and rollback path. Never execute arbitrary model output directly.
8. **Run constrained** — use a sandbox/worker with least privilege, bounded CPU/memory/time, explicit filesystem roots, and restricted network destinations.
9. **Observe and recover** — capture structured results, detect crashes/timeouts, disable repeatedly failing extensions, and roll back safely.
10. **Report honestly** — state success only when the tool's expected postcondition is verified. If blocked, identify the exact blocker and offer the nearest permitted route.

## Extension manifest (conceptual)

A future manifest should include:
- stable ID and semantic version;
- human-readable purpose and owner/source;
- entry point and artifact digest;
- declared capabilities and permissions;
- input/output JSON schema;
- network hosts and filesystem scopes;
- risk class and whether a one-time user approval is needed;
- test report, build provenance, signature, and rollback version.

## Permission policy

A remembered user grant is not a universal operating-system bypass. Capri may act without repeated questions for low-risk operations covered by an active, narrowly scoped grant. Android runtime permissions, MediaProjection, accessibility enablement, Bluetooth/Wi-Fi pairing, Samsung Smart View/DeX, and target-device authorization remain governed by the relevant system/service.

Separate permission tiers:
- **Tier 0 — read-only local:** safe inspection of Capri's own data and explicitly selected files.
- **Tier 1 — reversible local changes:** user-configured edits with undo/backup.
- **Tier 2 — network or external device:** allowlisted hosts/devices, scoped credentials, clear logs.
- **Tier 3 — consequential actions:** purchases, money movement, sending messages to others, deleting important data, changing security settings, or granting permissions. Require a specific confirmation at the point of action unless a well-defined, revocable automation policy explicitly covers the exact operation.
- **Tier 4 — prohibited/unsupported:** bypassing access controls, defeating encryption, covert surveillance, or evading platform security. Find a legitimate alternative rather than trying to defeat the boundary.

## Reliability contract

Capri should:
- translate requests into explicit acceptance criteria;
- keep working through independent steps without unnecessary check-ins;
- use tools when they materially improve correctness;
- test before reporting completion;
- preserve checkpoints and recover from failures;
- distinguish verified facts, assumptions, and unknowns;
- never claim 100% success or conceal failed tests.

A system cannot guarantee flawless execution of every natural-language request. The engineering target is high completion rate, low avoidable friction, clear failure handling, and measurable verification.

## Current implementation status

The Android app currently has:
- a capability catalog with availability and approval metadata;
- a CapriToolBuilder data model for proposal → implementation evidence → test evidence → installation approval → installed state;
- unit tests for required lifecycle gates.

Not yet implemented:
- model-driven tool specification/code generation;
- source/library research automation;
- isolated build/test workers;
- manifest signing, registry, runtime sandbox, permissions UI, rollback, or tool execution;
- automated self-repair loops.

Do not describe the prototype as autonomously building or installing tools until those pieces exist and pass end-to-end tests.
