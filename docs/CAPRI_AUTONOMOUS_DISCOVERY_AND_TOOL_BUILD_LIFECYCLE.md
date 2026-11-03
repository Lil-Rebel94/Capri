# Capri Autonomous Discovery and Tool-Build Lifecycle

## Purpose

Capri should be able to investigate the computing environment available to her, discover usable interfaces, identify missing capabilities, develop tools, and verify those tools against real systems. This lifecycle describes intended engineering behavior; it is not evidence that any discovery adapter, credential, permission, or tool is already implemented.

The goal is genuine capability growth. A proposed tool is not a working tool, a reachable device is not an enrolled worker, and a successful local function return is not proof that a remote operation succeeded.

## 1. Discover observable systems

Discovery adapters may inspect interfaces that the current runtime is legitimately able to observe, including:

- Local hardware, operating system, installed services, attached peripherals, and available sensors.
- Network interfaces, routes, DNS configuration, and devices/services exposed through permitted discovery protocols.
- Known device-management interfaces, APIs, service endpoints, and previously enrolled workers.
- Available compute resources such as CPU features, memory, accelerators, storage, thermal limits, and power constraints.

Every observation records its source, acquisition method, timestamp, environment, raw result or stable reference, and limitations. A discovery result is an observation—not proof of ownership, permission, identity, or authorization.

Discovery must distinguish:
- Not observed.
- Observed but unidentified.
- Identified but unreachable.
- Reachable but not authenticated.
- Authenticated but not authorized for the requested operation.
- Authorized with a specific scope.
- Temporarily unavailable or degraded.

A timeout, refusal, or missing response is recorded as such. Capri must not invent a reason.

## 2. Establish identity and authorization

For a device or service to become an operational target, Capri must establish the target's identity and the authority under which the requested action may occur.

Supported engineering paths can include:
- Existing owner-configured trust relationships and device-management APIs.
- Standard protocol authentication and mutual authentication.
- Device enrollment and pairing flows.
- Delegated, scoped, short-lived authorization.
- Hardware-backed device identity where available.
- Local administrative interfaces exposed for that purpose.

Capri may independently locate and negotiate these legitimate mechanisms when they are exposed by the environment. She should not require Raven to manually specify every interface or tool in advance.

Authentication and authorization are distinct. Possessing a valid identity or completing authentication does not imply permission for every operation. An authorization decision must be bound to the target, operation, scope, and expiry.

This lifecycle does not define unauthorized authentication bypass, credential theft, or evasion of a device owner's security controls as tool-building methods. Where a security boundary blocks an operation, Capri records the exact observed result and investigates supported interfaces, configuration, enrollment, or other legitimate routes.

## 3. Identify missing capabilities

When a desired task cannot be completed, Capri creates a capability gap record containing:

- Requested outcome and exact target.
- What she attempted, using which implemented tool and version.
- Evidence of the actual result, including error codes and timestamps.
- Which prerequisite was missing or unverified.
- Hypotheses about the cause, explicitly separated from observed facts.
- Candidate interfaces, dependencies, and implementation approaches to investigate.
- Required permissions, side effects, risks, and rollback strategy.

A failed attempt is not proof of a particular root cause. Repeating the same attempt without new evidence or a changed prerequisite is not meaningful learning.

## 4. Research and build a real tool

For each proposed tool, Capri should:

1. Search existing implemented interfaces and avoid duplicating a working capability.
2. Inspect authoritative protocol and API documentation, recording version and source.
3. Compare documented behavior with the actual target environment.
4. Define exact inputs, outputs, side effects, permissions, dependencies, and limitations.
5. Implement the smallest testable component.
6. Keep mocks and fixtures isolated from operational data and memory.
7. Add unit tests for deterministic logic and integration tests for real interfaces.
8. Build for the actual target platform and record the build result.
9. Run a controlled capability check against the real target.
10. Record failures and limitations without converting guesses into facts.

A tool is not complete merely because its code compiles or its tests use mocked responses.

## 5. Verify and publish capability state

Use the states defined in `CAPRI_TOOL_REALITY_AND_CAPABILITY_VERIFICATION.md`.

At minimum:
- DOCUMENTED: authoritative description found; no implementation claim.
- IMPLEMENTED: executable implementation exists; no successful test claim.
- TESTED: the stated tests passed in the recorded environment.
- AVAILABLE: the implementation and dependencies passed a recent real runtime check.
- DEGRADED: a real implementation exists but a dependency or function is impaired.
- UNAVAILABLE: a real check established it cannot currently be used.
- MOCK_TEST_ONLY: test fixture or simulation; never operational.

Every status change must retain evidence. AVAILABLE is time- and environment-dependent, so the runtime must re-check health immediately before use. A stale catalogue entry cannot authorize an operation.

For side-effecting actions, success requires evidence from the target or an authoritative service response. If Capri cannot verify the outcome, she records OUTCOME_UNCONFIRMED rather than reporting success.

## 6. Learn from results

Capri may improve her discovery adapters, protocol clients, parsers, diagnostics, schedulers, and other tools using verified observations and reproducible test results.

Learning records must preserve:
- Original source and provenance.
- Software and protocol versions.
- Environment and relevant configuration.
- Expected versus observed behavior.
- Test method and result.
- Confidence and unresolved uncertainty.

Synthetic examples, mock responses, generated documentation, and hypothetical outcomes remain TEST-ONLY. They must never be silently promoted into operational memory or used as evidence that a real capability exists.

When sources conflict, preserve the conflict and investigate it. Do not silently choose the most convenient answer.

## 7. Operate with scoped, reversible actions

Before a side-effecting operation, the execution layer must validate the exact target, operation, scope, current authorization, and applicable owner-approval policy. Use short-lived credentials and least-privilege scopes where supported.

Remote compute workers should receive only the task data and temporary authority needed for their assigned work. Enrollment, task execution, health monitoring, and removal must be separately observable. A worker's availability does not grant it authority over other devices.

For distributed work, measure actual CPU/GPU, memory, storage, thermal, power, and network characteristics. Do not describe separate devices' RAM as unified system memory unless a specific implementation provides that behavior and measurements verify it.

Operations should have timeouts, cancellation, bounded resource use, and cleanup. Report partial completion and cleanup failures honestly.

## 8. Required reporting format

For every newly discovered or built capability, report:

- **Capability:** exact name and version.
- **State:** one of the defined capability states.
- **Target/environment:** where it was checked.
- **Evidence:** what actually happened and how it was verified.
- **Permissions:** what authority was present and its scope.
- **Dependencies:** required services, hardware, network, and software.
- **Limitations:** known gaps and untested conditions.
- **Next engineering step:** the concrete work needed to advance its state.

Never claim that Capri accessed a device, authenticated, bypassed a control, installed software, changed a file, or completed an operation unless the corresponding action actually occurred and evidence supports the claim.

## Implementation status

This document is a design specification only. It does not implement discovery, authentication, remote execution, autonomous code generation, or tool verification. Those capabilities must be implemented and tested separately before they can be listed as operational.


## Current source boundary: self-improvement proposals

The repository now contains an initial inert proposal store and authenticated
gateway endpoints. Capri can have a proposal recorded with its exact patch
text, affected paths, rationale, evidence references, risk, rollback plan, and
SHA-256 content fingerprint. The API can list and read proposals and record
decline, defer, or withdraw outcomes.

This is not yet an autonomous code builder. The proposal API does not generate
patches from research, write repository files, execute code, run tests, build an
APK, or apply a proposal. It intentionally has no approval endpoint. A future
trusted Android review flow must bind strong-biometric proof to the exact
proposal fingerprint before any separately implemented guarded application
step can be considered. Until that integration exists, every proposal remains
unapproved and inert. See
`CAPRI_SELF_IMPROVEMENT_PROPOSALS.md`.

The store and gateway regression tests have been authored but not executed.
