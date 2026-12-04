# Capri Low-Footprint Mode

## Purpose

Low-Footprint Mode minimizes Capri's unnecessary activity and data exposure during authorized work. It is a privacy, resource-efficiency, and operational-hygiene mode—not a promise of invisibility. Any interaction may be observable by the target, its operating system, network infrastructure, or security tooling.

## Operating phases

### Before connecting

- Do not probe, advertise, or scan unless the user explicitly starts a relevant discovery or connection workflow.
- Prefer an already enrolled endpoint and its documented management interface over broad rediscovery.
- Use the minimum supported protocol exchanges needed to establish the requested function.
- Do not collect unrelated device identifiers, content, or telemetry.
- Explain the requested permissions and the target identity before an enrollment or privileged action.

### During an authorized session

- Keep connections scoped to the enrolled target and approved capability set.
- Avoid background polling; use event-driven updates or conservative polling intervals where supported.
- Do not transmit unnecessary diagnostics, analytics, or personal data.
- Use encrypted transport and device-specific authentication.
- Keep temporary files and caches in a session-scoped location, with explicit ownership metadata.
- Respect target-side rate limits, security controls, access-denied responses, and audit mechanisms.
- Never disguise Capri's identity, evade monitoring, tamper with logs, bypass authentication, or conceal an agent or persistence mechanism.

### After disconnecting

- Close transports and stop temporary helpers.
- Release resources and remove only safe, Capri-created temporary artifacts within the approved scope.
- Restore configuration only from a verified before-state and only when rollback was authorized.
- Preserve target audit/security records and Capri's local action history.
- Verify cleanup where supported; otherwise mark it unverified.
- Retain an approved persistent pairing only when the target owner has explicitly enrolled it; make the enrollment visible and revocable.

## What the mode can promise

- No unnecessary discovery or background traffic initiated by Capri.
- Least-data collection and least-privilege operation.
- Conservative, bounded communication for supported operations.
- Session-scoped temporary artifacts and best-effort authorized cleanup.
- Clear reporting of what was sent, changed, cleaned, and left in place.
- Authenticated reconnect to explicitly enrolled endpoints.

## What the mode cannot promise

- That a target cannot observe or log a connection or operation.
- That network infrastructure cannot see traffic metadata.
- That operating systems will not record process, permission, pairing, or access events.
- That all traces can be removed or that cleanup can be verified on every platform.
- That an unpaired device can be controlled without its supported authorization mechanism.

## Acceptance criteria

Implementations must test that Low-Footprint Mode disables unsolicited scans, bounds polling and retries, scopes requests to the approved endpoint, minimizes collected fields, closes resources on cancellation and lifecycle shutdown, never targets audit/security logs for cleanup, and accurately reports cleanup verification. The UI must describe this mode as low-footprint—not invisible or undetectable.
