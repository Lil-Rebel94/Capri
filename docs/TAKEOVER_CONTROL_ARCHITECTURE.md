# Capri consent-bound device takeover

## Intended capability

Capri is intended to become an administrative companion for devices the owner has enrolled. With explicit approval, Capri should be able to perform meaningful operations through a paired device agent: inspect device state, manage approved files, launch or stop selected processes, change supported settings, and manage services where the target operating system grants the agent those privileges.

This is not limited to passive discovery. The goal is real control of enrolled devices. The implementation must use an authenticated control channel and an agent installed or enabled on each target. Network visibility alone is not a control channel.

## Persistent pairing and control session

A trusted pairing is intended to persist until the owner revokes it; it should not expire simply because a timer elapsed. The phone and enrolled agent may reconnect automatically over an authenticated encrypted channel. Network loss pauses control rather than deleting the pairing. Revoke on either endpoint, credential compromise, device removal, or explicit owner request. Individual operations remain checked against the granted capabilities, and sensitive/destructive actions require fresh confirmation.

The current policy model supports a persistent grant when no expiry is supplied, while still allowing an optional finite grant where a temporary session is appropriate. Persistent does not mean invisible or irrevocable: the active connection and enrolled devices must remain visible, auditable, and immediately disconnectable.

## Session model implemented

`CapriTakeoverPolicy` currently provides a pure Kotlin authorization model:

- A lease is bound to exactly one paired endpoint.
- The user must explicitly approve the requested capability set.
- The endpoint must authenticate before a lease can be created.
- Requested capabilities must already be supported and granted for that endpoint.
- A persistent grant can remain active until explicitly revoked; optional finite grants are also supported.
- Each action is checked against the active lease and endpoint grant.
- Sensitive and destructive operations require a separate per-action confirmation.
- Expired, revoked, unauthenticated, offline, wrong-device, and out-of-grant actions are denied.

This is a policy model only. It does not create network sessions, install agents, execute commands, or grant OS privileges. A real implementation must source user approval from Capri's confirmation UI, not from model-generated arguments or device discovery.

## Control-plane architecture

1. **Enrollment:** User installs or enables Capri Agent on a target and confirms pairing locally on that target.
2. **Identity:** Each device receives a unique identity and cryptographic key pair. Private keys remain in platform-backed secure storage where available.
3. **Mutual authentication:** The phone and agent authenticate each other over an encrypted channel. Discovery advertisements are hints, never proof of identity.
4. **Capability negotiation:** Agent reports the operations it actually implements and the OS privileges available to it.
5. **Approval:** Capri displays the target, exact requested capabilities, action examples, duration, and risk. User approves the session.
6. **Execution:** Every request carries session identity, action identity, capability, expiry, and replay protection. The agent independently checks authorization and OS permission before execution.
7. **Audit:** Record action, target, time, result, and approval reference without storing secrets or unnecessary file contents.
8. **Revocation:** User can end a session immediately; either device can revoke pairing. Revocation invalidates leases and rotates/retires credentials.

## Risk tiers

- **Read-only:** inspect status, list explicitly authorized resources, query system information.
- **Reversible:** launch an app, adjust an approved setting, start/stop a non-critical service where supported.
- **Sensitive:** access private files, install software, change security settings, manage accounts or processes. Require a fresh confirmation.
- **Destructive:** delete data, wipe/reset, alter boot/security state, terminate critical services, or make irreversible changes. Require a fresh, specific confirmation that names the target and consequence. High-impact destructive operations should remain disabled until the agent has a dedicated recovery design.

The user's standing approval can authorize a capability family for a persistent pairing until revoked, but it should not silently approve every high-impact operation.

## Platform adapters

- **Android:** use official Android APIs, document picker, USB permission flow, Device Owner / enterprise management only when the device is deliberately provisioned for it, and ADB only after target-side debugging authorization. Ordinary apps cannot silently gain root or Device Owner privileges.
- **Windows:** signed Windows agent/service with a least-privilege service account; elevate only through Windows' normal UAC/admin consent. Do not embed an administrator password in Capri.
- **Linux:** authenticated local daemon with narrowly scoped polkit/systemd/file operations; do not default to unrestricted root shell.
- **Smart TVs and peripherals:** use documented vendor APIs and supported protocols. TV pairing and vendor permissions remain target-controlled.

## Security invariants

- No credential theft, hidden persistence, stealth, propagation, or arbitrary access to unrelated devices.
- No bypass of encryption, authentication, OS permission prompts, or security controls.
- No wildcard device enrollment. Each endpoint is independently identified and approved.
- No command execution merely because a host or service was discovered.
- No model-generated code executes on a target without the tool build, review, signing, and sandbox pipeline.
- Every control operation is attributable, bounded, and revocable.

## Current implementation status

Implemented:
- Paired endpoint registry model (in-memory only).
- Per-device capability metadata and revocation model.
- Consent-bound takeover lease and action authorization policy.
- Tests for explicit approval, endpoint authentication, scope, expiry, revocation, per-action confirmation, and device binding.

Not implemented:
- Cryptographic enrollment or secure transport.
- A running Android/Windows/Linux agent.
- Real remote command/file/process/settings operations.
- Persistent pairing store, audit log UI, or live session UI.
- OS privilege provisioning or elevation flow.

The next engineering milestone is a minimal authenticated agent for one target platform, starting with read-only status and a small reversible action set. The persistent pairing must survive reconnects and device restarts, while remaining revocable and independently enforced by the agent. Expand only after transport authentication, revocation, audit, and failure recovery are tested.

## Footprint hygiene and authorized re-entry

Capri must distinguish cleanup from concealment. After an authorized session ends, she should perform best-effort cleanup of temporary resources she created and is permitted to remove, then verify and report the result. Examples include closing sockets, stopping temporary helper processes, removing temporary files or test artifacts created by that session, releasing locks, and restoring configuration changes when the user requested restoration and the prior state was recorded. Cleanup must never delete or alter security logs, audit trails, monitoring records, ownership records, or evidence belonging to the target. If cleanup is unsupported, unsafe, incomplete, or denied, Capri reports that honestly rather than attempting to hide it.

For convenient future access, Capri may establish a persistent, owner-approved pairing on an enrolled target. Re-entry must use a documented agent or supported management interface, device-specific cryptographic identity, encrypted mutual authentication, least-privilege capabilities, revocation, and target-side visibility. The target owner or administrator must be able to inspect and revoke the enrollment. Capri must not plant an undisclosed backdoor, disguise persistence, evade detection, erase traces of access, or misrepresent whether a session occurred. A persistent authorized pairing is a managed enrollment—not a covert backdoor.

Session close-out sequence:
1. Stop active operations and close transport sessions.
2. Remove only Capri-created temporary artifacts that are explicitly safe and authorized to remove.
3. Release acquired resources and restore only changes covered by a recorded rollback plan.
4. Preserve target audit/security records and Capri's own action log.
5. Verify cleanup where possible; mark each item complete, failed, or unverifiable.
6. Keep or revoke the approved pairing according to the owner's enrollment choice; never silently create persistence.

These requirements apply to all future platform agents, tool adapters, authorized assessment workflows, and self-extending capabilities.
