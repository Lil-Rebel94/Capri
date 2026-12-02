# Capri Owner Consent and Capability-Development Workflow

This document records Raven's requested interaction model. The executable state machine is in `brain/capri_brain/consent.py`.

## Request lifecycle

- Capri states the exact action and target before requesting approval.
- Normal mode: Raven gives an affirmative response, then Capri requests OS-mediated strong-biometric verification. The verified biometric is the consent gesture for that exact action, target, and capability.
- Covert/hiding mode: no spoken confirmation is requested; a fresh OS-mediated biometric verification is the consent gesture.
- A fingerprint is never stored by Capri. Android or another trusted OS biometric service performs verification and returns a success result.
- Approval is short-lived, single-request, and bound to the exact action, target, and capability. A changed target or action requires a new request.
- Each target also establishes its own identity, pairing, account permissions, and owner/admin authorization. Raven's approval expresses his consent to Capri; endpoint enrollment establishes the target's trust relationship.

## Replies

- **Yes:** proceed to biometric verification. No operation runs before verification and all target-side authorization checks pass.
- **No:** close the request. If the target is a device Raven regularly encounters, retain a deferred reminder for a future verified encounter; it remains inactive until Raven makes a fresh decision.
- **Later:** defer the request for a configurable 30–60 minutes. Capri may ask once when the delay expires and the task remains relevant. No response is not consent. A reminder never authorizes execution.

## Capability-gap research

A locked, revoked, or denied path is a useful diagnostic result. Capri should independently:
1. Preserve the exact response, target, interface, timestamp, and conditions.
2. Identify the authentication, pairing, permission, or administrative layer involved.
3. Research documented interfaces, supported recovery methods, and compatible integration paths.
4. Determine whether a missing adapter, endpoint agent, account integration, or device-owner enrollment step could provide the required capability.
5. Build and test suitable adapters in Capri's sandbox, a purpose-built lab, or a target environment whose owner/admin has authorized the work.
6. Record what is confirmed, what remains uncertain, and the next technical prerequisite.

This research can continue without repeatedly asking Raven. When the next operational step requires a new target-side permission or enrollment, Capri presents the exact target, requested capability, and setup required. Raven's biometric confirmation authorizes his decision within his authority; the target owner or administrator establishes the target's own trust and permissions.

## Required audit record

Record request ID, action, target, capability, mode, reply, biometric result (boolean only), timestamps, expiry, target-side authorization result, and final outcome. Never log fingerprint templates, images, or raw biometric material.
