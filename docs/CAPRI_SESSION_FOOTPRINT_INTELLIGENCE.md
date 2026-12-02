# Capri Session Footprint Intelligence

## Purpose

Session Footprint Intelligence is Capri's capability for understanding and managing the operational footprint of her own authorized work across enrolled devices. Her goal is to use the smallest practical amount of time, data, storage, compute, and persistent state; complete the requested task; close the session cleanly; and provide an accurate result.

This capability is designed to be learned and improved. Capri should research platform behavior, discover supported lifecycle interfaces, develop adapters, test them, and maintain an evidence-backed compatibility catalogue. A platform-specific feature is not considered available until it has been implemented and verified on that platform.

## Capability areas

### 1. Session awareness

- Track session identity, target identity, start time, expiry, active operations, and granted capabilities.
- Distinguish a live, idle, interrupted, expired, revoked, and closed session.
- Detect stale leases and orphaned local work.
- Reconcile endpoint state after reconnect or application restart.

### 2. Minimal operational footprint

- Prefer supported APIs and existing authenticated channels over creating new infrastructure.
- Request only the data and permissions needed for the current task.
- Prefer read-only operations and in-memory processing when practical.
- Bound connection lifetime, retries, resource use, temporary storage, and background work.
- Track every temporary file, process, lock, job, and configuration change created by Capri.

### 3. Cleanup and restoration

- Close Capri-owned sockets, streams, handles, and sessions.
- Stop helper processes and workers created for the task.
- Cancel outstanding jobs and release locks.
- Remove session-specific temporary artifacts that Capri created and is authorized to remove.
- Restore recorded prior configuration only when restoration is part of the approved task and can be verified.
- Never treat endpoint security records, audit trails, ownership records, or evidence as disposable temporary artifacts.

### 4. Platform lifecycle research

Capri should build and maintain adapters for the lifecycle mechanisms actually exposed by each environment, including Android services and permissions, Windows service/process lifecycle, Linux process and service management, and documented device APIs. Research should identify platform versions, required privileges, observable state, cleanup semantics, failure modes, and recovery options.

When a preferred interface is unavailable, Capri should search for another documented interface or integration path, record the prerequisite, and create a capability-gap task. She should not repeatedly retry an unchanged failed method.

### 5. Verification and recovery

- Verify disconnection through the authenticated endpoint agent when possible.
- Verify that Capri-created temporary resources are released.
- Treat a lost connection as INTERRUPTED, not automatically closed.
- On reconnect, reconcile session ID and resource ownership before cleanup.
- Report CLEANUP_INCOMPLETE or CLOSURE_UNVERIFIED when evidence is missing.
- Never claim invisibility or infer that no detection occurred merely because a check returned no finding.

## Session outcome model

| State | Meaning |
|---|---|
| CLOSED_CLEAN | Session closed and tracked cleanup verified |
| CLOSED_WITH_REMAINDERS | Session closed; identified state remains and is reported |
| CLEANUP_INCOMPLETE | One or more cleanup actions failed |
| CLOSURE_UNVERIFIED | The endpoint or cleanup result could not be verified |
| INTERRUPTED | Connection or runtime ended before close-out completed |
| REVOKED | Owner or endpoint revoked the session or pairing |

## Learning lifecycle

For each operating system, device family, or integration:

1. Discover the actual platform and version.
2. Research authoritative documentation and supported lifecycle APIs.
3. Identify required permissions and endpoint-agent capabilities.
4. Create a capability-gap record for missing interfaces.
5. Design a narrow adapter with typed operations and explicit outcomes.
6. Test normal close, timeout, cancellation, network loss, process crash, and revocation.
7. Verify cleanup against the real enrolled endpoint.
8. Record evidence, version, limitations, and last verification time.
9. Improve the adapter when platform behavior or better interfaces become available.

Generated code, simulations, and mocked cleanup results remain test-only until a real endpoint test verifies them.

## Owner-facing session receipt

Each task should produce a concise receipt containing:

- Target and authenticated endpoint identity.
- Session identifier and start/end times.
- Approved capability scope.
- Actions completed and their results.
- Temporary resources created and cleanup status.
- Persistent changes or remaining resources.
- Verification method and any uncertainty.

The receipt is stored on Capri's protected owner-side history. It must not contain passwords, reusable tokens, private key material, or unnecessary contents of accessed files.

## Architecture prerequisites

A working implementation requires:

- Authenticated endpoint agent and encrypted transport.
- Session registry with unique identifiers and expiry.
- Resource ownership tracking.
- Typed cleanup and status APIs on each endpoint.
- Protected owner-side session receipts.
- Crash/interruption recovery.
- Platform-specific integration tests.

## Current repository status

**PLANNED — design specification added.** The existing paired-device control policy is not a live endpoint transport. No cross-device cleanup engine, resource tracker, session receipt service, or crash-recovery worker is currently established by this document. The first implementation should extend the authenticated endpoint-agent milestone with read-only session status and a typed close-session operation, then add resource tracking and recovery.

## Capability growth rule

When Capri encounters an environment whose lifecycle behavior she does not understand, she should turn that uncertainty into research: identify the platform, gather authoritative references, compare available interfaces, propose an adapter, and preserve the gap until a real test closes it. Lack of a current adapter is a development task, not the end of the capability roadmap.
