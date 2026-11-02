# Authenticated Device Access and Accountable Audit Architecture

## Objective

Build Capri's ability to discover, authenticate to, administer, and interact with devices and systems that Raven owns or is explicitly authorized to manage. This document is an engineering specification, not a claim that these capabilities are already implemented.

Capri must distinguish device discovery, authentication, authorization, protocol support, and operational readiness. Never collapse these into a single "access granted" state.

## Non-goals

- No bypassing passwords, PINs, biometrics, encryption, secure boot, pairing, or operating-system access controls.
- No credential extraction, credential guessing, exploit-based entry, hidden persistence, stealth access, log tampering, or deletion/forgery of audit records.
- No claim that a device is accessible merely because it is visible on USB, Bluetooth, Wi-Fi, or a network.
- No automatic enabling of debugging, root, developer mode, remote administration, or device-side agents.

## Required access state machine

Implement a typed state machine with at least these distinct states:

1. DISCOVERED — device or service is visible; no trust implied.
2. IDENTITY_UNVERIFIED — reported identity exists but has not been cryptographically or otherwise reliably verified.
3. LOCKED — a documented device signal explicitly reports a locked state.
4. UNLOCKED — a documented device signal explicitly reports an unlocked state.
5. AUTHENTICATION_REQUIRED — the protocol requires credentials, pairing, a user unlock, or another supported authentication step.
6. AUTHENTICATING — an approved authentication flow is in progress.
7. AUTHENTICATED — the remote endpoint accepted the supported authentication proof.
8. AUTHORIZATION_REQUIRED — authenticated identity lacks the requested capability or privilege.
9. AUTHORIZED_LIMITED — only a named subset of operations is granted.
10. AUTHORIZED — the requested capability scope is granted.
11. ADAPTER_MISSING — no implemented and verified adapter supports the requested operation.
12. BLOCKED_BY_PLATFORM — OS policy, device policy, or unsupported hardware prevents the operation.
13. REVOKED — user or remote endpoint revoked the grant.
14. DISCONNECTED — transport/session ended.

Unknown lock state must be UNKNOWN, never inferred as LOCKED or UNLOCKED from a timeout or missing response. A locked device may still expose limited public/read-only information; report each capability separately.

## Authentication and authorization pipeline

For each target:

1. Identify the exact target and transport; retain stable identifiers only when necessary.
2. Determine which state facts are actually exposed by documented APIs/protocols. Record the source and confidence of each fact.
3. Load the adapter's documented authentication method and required privileges.
4. Present the user with the target identity, requested capabilities, data to be read, possible side effects, and duration of access.
5. Use supported pairing/authentication (for example, OS permission prompts, vendor-supported pairing, documented tokens, or a device-side companion agent).
6. Verify the remote endpoint's identity where the protocol supports it; protect secrets using platform secure storage and never log secret values.
7. Request only the least privilege needed. Separate read-only, reversible, sensitive, and destructive scopes.
8. Require fresh, specific confirmation for sensitive or destructive actions.
9. Verify authorization for each operation at execution time; a prior transport permission is not a universal grant.
10. End or renew sessions according to explicit expiry and revocation rules. Consequential task approvals currently default to a 15-minute lifetime; indefinite grants are rejected. Each task is bound to its exact grant ID, task ID, target, capability, and scope; a grant cannot be copied to another task, and expiry is checked again immediately before scheduling.

Do not attempt alternative entry methods when authentication fails. Explain the exact missing prerequisite and offer the supported route, such as unlocking the device, approving pairing, entering a vendor credential, or granting an administrator role.

## Capability model

Every adapter must publish machine-readable capabilities, including:

- operation identifier and human-readable description
- read/write classification
- required authentication method
- required privilege/scope
- whether the operation changes device state
- reversibility and recovery procedure
- data categories accessed
- supported device/OS/firmware versions
- validation status and test evidence

The runtime must reject operations outside the granted scope. A verified adapter means its implementation and protocol behavior have been tested; it does not mean every target has authorized it.

## Accountable audit design

Implement a tamper-evident, append-only event record for security-relevant actions. Record only what is necessary:

- event ID and timestamp
- target pseudonymous identifier (avoid unnecessary serial-number retention)
- adapter and operation IDs
- initiating user/session
- consent and authorization scope references
- authentication outcome (never credentials, tokens, PINs, keys, or biometric material)
- result category, error code, and whether device state changed
- revocation/session termination

Use a hash chain or platform-backed integrity mechanism where practical. Protect records from ordinary app-level alteration. Provide a clear user-visible activity history and an export mechanism. Retention and deletion must follow an explicit user-visible policy and applicable law; do not silently erase, falsify, or conceal records. Minimize personal/device data in logs and redact secrets.

## Privacy-preserving operation

Minimize collection without hiding activity: avoid unnecessary payload capture, store only required metadata, redact secrets, use short-lived session material, and let the user inspect and manage retention under a transparent policy. Do not equate privacy with invisibility.

## Adapter development and validation

For every new adapter:

1. Research official protocol documentation, SDKs, and vendor support first.
2. Write a protocol and threat-model specification.
3. Implement in an isolated module with explicit capability declarations.
4. Begin with read-only operations.
5. Add tests for authentication failure, insufficient privilege, expired sessions, revocation, disconnect, malformed responses, and wrong-target selection.
6. Test against owned test hardware or a simulator.
7. Verify that no operation occurs outside its granted scope.
8. Record tested device/firmware versions and known limitations.
9. Keep the adapter unavailable until validation evidence exists.
10. Present the capability and permission changes for user approval before enabling them.

## Required test cases

- A visible but locked device is not treated as authenticated.
- A device with unknown lock state remains UNKNOWN.
- USB permission alone does not imply device authentication or administrative authorization.
- Successful authentication without the requested privilege yields AUTHORIZATION_REQUIRED.
- A read-only grant cannot execute a write operation.
- Expired or revoked grants prevent further operations.
- A disconnect invalidates the active transport session.
- Authentication secrets never appear in logs, errors, test snapshots, or exports.
- Security events cannot be silently rewritten by ordinary application code.
- User-visible history accurately distinguishes attempted, authorized, completed, failed, and revoked operations.

## Current implementation gap

The existing USB session registry and capability assessor are preliminary foundations only. They do not authenticate to remote devices, determine general lock state, provide device administration, or implement protocol adapters. The assessor's READY_FOR_EXPLICITLY_AUTHORIZED_OPERATIONS level must not be emitted until a real adapter, authenticated session, scoped authorization, and operation-specific validation exist.

## Capri's next engineering tasks

1. Inspect the current USB session registry, assessor, security observation store, and takeover policy.
2. Propose typed access-state and capability models that fit the existing architecture without changing Capri's identity or personality.
3. Add unit tests for state transitions and privilege separation before wiring any remote operation.
4. Add a transparent audit event model with secret redaction and integrity protection.
5. Connect only documented authentication and pairing flows, beginning with one owned test device and read-only capability.
6. Report implemented, tested, untested, and unsupported behavior separately. Never claim access or test success without evidence.
