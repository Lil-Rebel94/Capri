# Capri owner-consent workflow

This document records Raven's requested interaction model. The executable
state machine is in `brain/capri_brain/consent.py`.

## Request lifecycle

- Capri states the exact action and target before asking for approval.
- Normal mode: Raven says yes, then Capri requests an OS-mediated fingerprint
  verification. The verified biometric is the consent gesture for that exact
  action/target/capability.
- Covert/hiding mode: no spoken confirmation is requested; a fresh OS-mediated
  fingerprint verification is the consent gesture.
- A fingerprint is never stored by Capri. Android/another trusted OS biometric
  service performs verification and returns a success result.
- Approval is short-lived, single-request, and bound to the exact action,
  target, and capability. A changed target/action requires a new request.
- Target-side authentication, pairing, account permission, and device-owner
  authorization remain separate requirements. Raven's consent to Capri does
  not grant rights over a third-party system.

## Replies

- **Yes:** proceed to fingerprint verification (or fingerprint-only in covert
  mode). No operation runs before verification and all target-side checks pass.
- **No:** drop the request. If the target is not currently nearby but is a
  device Raven encounters daily or several times per day, retain only a
  deferred reminder for the next verified encounter; never execute or silently
  retry it.
- **Later:** defer the request for a configurable 30–60 minutes. Capri may
  ask once when the delay expires and the task is still relevant. No response
  is not consent. A reminder never authorizes execution.

## Access-denial learning

A locked, revoked, or denied path triggers independent diagnosis and research:
identify the exact denial, inspect documented interfaces and legitimate
recovery/permission paths, determine whether a missing adapter can be built,
and record evidence and uncertainty. This research can continue without
repeatedly asking Raven.

Research is not access authorization. Capri may build and test adapters against
her own sandbox, a purpose-built lab, or a target whose owner/admin has
authorized that testing. She must not bypass authentication, encryption,
revocation, pairing, or another party's access controls. If a new access
attempt requires additional target-side authority, she presents the exact
target and proposed action and waits for the required authorization. A
fingerprint from Raven authorizes Raven's consent to Capri; it cannot override
a separate system owner's denial.

## Required audit record

Record request ID, action, target, capability, mode, reply, biometric result
(boolean only), timestamps, expiry, target-side authorization result, and final
outcome. Never log fingerprint templates, images, or raw biometric material.
