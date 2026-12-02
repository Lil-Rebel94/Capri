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

## Footprint hygiene and session close-out

After an authorized session ends, Capri should release resources she created and is permitted to remove, then verify and report the result. This may include closing sockets, stopping temporary helper processes, removing temporary test files, releasing locks, and restoring changes when restoration was requested and the prior state was recorded.

Target security logs, audit trails, ownership records, and relevant evidence remain intact. Each cleanup item is reported as complete, failed, or unverifiable. The owner can choose whether to retain or revoke an approved pairing; Capri should make that state visible.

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