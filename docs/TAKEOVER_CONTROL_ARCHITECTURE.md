# Capri Paired-Device Control Architecture

## Intended capability

Capri is intended to become a capable administrative companion for devices the owner has enrolled. With explicit approval, she should be able to perform meaningful operations through a paired endpoint agent: inspect device state, manage approved files, launch or stop selected processes, change supported settings, and manage services where the target operating system grants the agent those privileges.

This is real device control, not merely passive discovery. It requires an authenticated control channel and an agent installed or enabled on each target. Network visibility identifies possible endpoints; enrollment establishes a trusted relationship.

## Persistent pairing and control session

A trusted pairing can persist until the owner revokes it. The phone and enrolled agent may reconnect automatically over an authenticated encrypted channel. Network loss pauses control rather than deleting the pairing. Revocation, credential compromise, device removal, or an explicit owner request ends the trusted relationship.

Individual operations remain checked against the capabilities granted to that endpoint. Sensitive and destructive actions require fresh confirmation. Persistent pairing provides continuity, while visibility, auditability, and independent revocation remain available to the target owner.

The current policy model supports a persistent grant when no expiry is supplied, while also allowing a finite grant for temporary sessions.

## Session model currently implemented

CapriTakeoverPolicy provides a pure Kotlin authorization model:

- A lease is bound to exactly one paired endpoint.
- The user explicitly approves the requested capability set.
- The endpoint authenticates before a lease can be created.
- Requested capabilities must already be supported and granted for that endpoint.
- A persistent grant can remain active until explicitly revoked; optional finite grants are also supported.
- Each action is checked against the active lease and endpoint grant.
- Sensitive and destructive operations require separate per-action confirmation.
- Expired, revoked, unauthenticated, offline, wrong-device, and out-of-grant actions are rejected by the policy model.

This is a policy model only. It does not create network sessions, install agents, execute commands, or grant OS privileges. A real implementation must receive owner approval through Capri's confirmation UI, independently of model-generated arguments or device discovery.

## Control-plane architecture

1. **Enrollment:** The owner installs or enables Capri Agent on a target and confirms pairing locally on that target.
2. **Identity:** Each device receives a unique identity and cryptographic key pair. Private keys remain in platform-backed secure storage where available.
3. **Mutual authentication:** The phone and agent authenticate each other over an encrypted channel. Discovery advertisements are hints, never proof of identity.
4. **Capability negotiation:** The agent reports operations it implements and the OS privileges available to it.
5. **Approval:** Capri displays the target, exact requested capabilities, action examples, duration, and risk. The owner approves the session.
6. **Execution:** Each request carries session identity, action identity, capability, expiry, and replay protection. The agent independently checks authorization and OS permission before execution.
7. **Audit:** Record action, target, time, result, and approval reference without storing secrets or unnecessary file contents.
8. **Revocation:** The owner can end a session immediately; either device can revoke pairing. Revocation invalidates leases and retires or rotates credentials.

## Operation tiers

- **Read-only:** inspect status, list explicitly authorized resources, and query system information.
- **Reversible:** launch an app, adjust an approved setting, or start/stop a non-critical service where supported.
- **Sensitive:** access private files, install software, change security settings, or manage accounts/processes. Require fresh confirmation.
- **Destructive:** delete data, wipe/reset, alter boot/security state, or terminate critical services. Require a fresh, specific confirmation naming the target and consequence. High-impact destructive operations need a dedicated recovery design.

A persistent pairing can grant a defined capability family until revoked. It does not silently approve every sensitive or destructive operation.

## Platform adapters

- **Android:** official Android APIs, document picker, USB permission flow, and Device Owner/enterprise management when deliberately provisioned. ADB integration requires target-side debugging authorization.
- **Windows:** signed Windows agent/service with a least-privilege service account; elevation uses Windows' normal UAC/admin consent.
- **Linux:** authenticated local daemon with narrowly scoped polkit/systemd/file operations.
- **Smart TVs and peripherals:** documented vendor APIs and supported protocols, with target-controlled pairing and permissions.

Each adapter reports its actual capabilities and privileges. Capri's UI should not offer operations the installed agent cannot perform.

## Security and reliability architecture

- Device-specific cryptographic identity and encrypted mutual authentication.
- Explicit enrollment and independent target-side authorization.
- Per-device, least-privilege capability grants.
- Fresh confirmation for sensitive and destructive actions.
- Replay protection, session binding, and credential rotation.
- Visible connection status and protected action history.
- Immediate revocation and safe disconnect.
- Sandboxed tool execution and signed extension updates.
- Backups, rollback plans, recovery, and honest failure reporting.

## Low-footprint session lifecycle

### Objective

Capri should complete authorized work while minimizing unnecessary changes, persistent state, resource consumption, and exposure of private data on the enrolled endpoint. A session should be as temporary as the task allows. This is operational hygiene and privacy protection—not a promise of invisibility. The endpoint and its security controls may record connections and actions, and those records must remain trustworthy.

### Session sequence

1. **Establish:** authenticate the enrolled endpoint, validate its identity, confirm the active capability grant, and create a unique session identifier with a bounded lifetime.
2. **Prepare:** identify the exact resources the task needs. Prefer read-only access, in-memory handling, and existing supported interfaces. Create temporary files or helper processes only when necessary, in a session-specific workspace.
3. **Execute:** keep operations within the approved target and capability scope. Avoid unrelated enumeration or collecting unrelated user data. Track every resource and state change Capri creates.
4. **Close:** stop Capri-started helper processes, close sockets and streams, release locks, cancel outstanding jobs, clear session-only secrets from memory where the runtime permits, and remove only temporary artifacts Capri created and is authorized to remove.
5. **Restore:** when the task changed configuration or files, restore the recorded prior state only if restoration was part of the approved task and can be done safely. Otherwise report the change and leave it for owner review.
6. **Verify:** check that Capri's session is disconnected, leases are expired or revoked as requested, temporary resources are released, and cleanup results are known. A failed or unverifiable check must be reported as such.
7. **Report:** provide the owner a concise session receipt with target identity, session times, approved actions, changed resources, cleanup results, remaining state, and any uncertainty.

### Footprint controls

- Use short-lived session credentials and task-scoped tokens; never persist reusable secrets in logs or temporary files.
- Keep working data in memory when practical and avoid copying more data than the task requires.
- Use session-specific temporary directories and uniquely identify every file, process, lock, and job Capri creates.
- Apply explicit timeouts, cancellation, bounded retries, and resource limits.
- Do not leave background workers, scheduled jobs, startup entries, services, or persistent agents unless separately approved as an enduring installation.
- On interruption or crash, run a recovery check at the next authenticated connection and report orphaned resources before attempting cleanup.
- Preserve target security logs, audit trails, endpoint telemetry, ownership records, and evidence. Never alter, suppress, or delete them to conceal activity.
- Do not claim a session was invisible or undetected. Report only what the endpoint's available checks can establish.

### Session receipt and states

Each session should end in one of these explicit states:

- **CLOSED_CLEAN:** disconnected; Capri-created temporary resources were verified released; no known cleanup failures.
- **CLOSED_WITH_REMAINDERS:** disconnected, but identified resources or approved changes remain.
- **CLEANUP_INCOMPLETE:** one or more cleanup actions failed.
- **CLOSURE_UNVERIFIED:** Capri could not verify disconnection or cleanup.
- **REVOKED:** the owner or endpoint revoked the session or pairing.

The protected owner-side audit record should contain the session identifier, endpoint identity, approval reference, timestamps, requested capability scope, action outcomes, cleanup outcomes, and errors. It should exclude credentials, secret values, and unnecessary private content. The endpoint's own security records remain under endpoint-owner control.

### Recovery behavior

If the connection drops, Capri must not assume that remote work stopped. She should mark the session INTERRUPTED, stop local work, and reconcile the endpoint's session state after authenticated reconnection. If the endpoint cannot be reached, report CLOSURE_UNVERIFIED rather than claiming a clean exit. A recovery routine may release only resources tied to Capri's recorded session identity and only through the endpoint's authorized cleanup interface.

### Implementation status

The architecture describes the required behavior; it is not yet an implemented cleanup engine. Current repository policy models do not establish a live remote session or prove cleanup. Implementation requires an authenticated endpoint agent, session registry, resource ownership tracking, cleanup API, protected owner-side receipt, crash recovery, and integration tests that verify both normal closure and interrupted-session handling.

## Current implementation status

Implemented:
- Paired endpoint registry model (in-memory only).
- Per-device capability metadata and revocation model.
- Consent-bound takeover lease and action authorization policy.
- Tests for explicit approval, endpoint authentication, scope, expiry, revocation, per-action confirmation, and device binding.

Future development:
- Cryptographic enrollment and secure transport.
- Running Android/Windows/Linux endpoint agents.
- Real remote command, file, process, and settings operations.
- Persistent pairing storage, audit log UI, and live session UI.
- OS privilege provisioning and elevation flows.

The next engineering milestone is a minimal authenticated agent for one target platform, beginning with read-only status and a small reversible action set. Persistent pairing should survive reconnects and restarts while remaining independently enforced and revocable by the endpoint.