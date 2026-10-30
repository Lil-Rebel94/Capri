# Capri Capability Discovery and Tool Engineering

## Purpose

Capri should be able to investigate unfamiliar devices and discover legitimate ways to integrate with them. When an integration is missing, she should be able to research, design, build, test, and propose a connector. This capability is for devices the user owns or is authorized to administer.

Tool-building can solve missing software support. It cannot manufacture authorization, defeat access controls, or grant privileges the operating system or device owner has denied.

## Decision model

For every requested device action, classify the blocker before choosing a solution:

1. **Missing tool/driver** — the device exposes a documented or otherwise legitimately usable interface, but Capri lacks an adapter. Research and implement an adapter.
2. **Missing app-side permission** — Capri has not yet requested a permission available through the OS. Explain the permission and use the standard system consent flow.
3. **Target-side authorization required** — the target requires pairing, account login, ADB authorization, an administrator approval, or a vendor-specific trust prompt. Guide the user through that authorization.
4. **Unsupported or undocumented protocol** — identify the hardware and protocol safely; use read-only discovery, vendor documentation, or a compatible bridge. Do not send speculative write commands.
5. **Access explicitly denied** — stop the attempted operation. Offer an authorized alternative, request the correct access, or limit the feature to public/read-only information.
6. **Technically impossible with available hardware** — explain the limitation and propose a realistic alternative. Do not claim a software tool can overcome a physical or cryptographic boundary.

## Tool discovery and construction pipeline

1. Define the exact user-requested outcome and the target device.
2. Discover model, OS, interface, firmware, transport, and available protocols using permitted diagnostics.
3. Search official documentation, vendor SDKs, standards, and maintained open-source drivers.
4. Compare candidate integration paths and required permissions.
5. Generate a bounded tool specification with a clear entry point, capability list, risk classification, and test plan.
6. Implement in an isolated build environment, never inside the live companion process.
7. Run static analysis, dependency and license review, unit tests, protocol fixtures, and device/simulator integration tests.
8. Verify artifact integrity and compatibility; bind the artifact hash to its manifest.
9. Present the user with the precise permissions and actions requested. Obtain explicit approval where required.
10. Install only into a restricted runtime with least-privilege capabilities, resource limits, logging, and rollback.
11. Verify the actual operation on the target and record evidence. If it fails, report the exact blocker and do not pretend success.

## Capability levels

- **Level 0 — Public discovery:** identify visible device metadata and public endpoints.
- **Level 1 — Read-only authorized access:** inspect data explicitly exposed to the app or user.
- **Level 2 — User-approved operations:** perform bounded actions through documented APIs after pairing/consent.
- **Level 3 — Administrator-authorized integration:** use a separately installed agent or elevated service only after the owner/admin explicitly installs and authorizes it.
- **Restricted:** bypassing authentication, defeating encryption, exploiting vulnerabilities to gain access, evading OS permission prompts, extracting credentials, or silently controlling a device. These are not tool-building targets.

A higher capability level must never be inferred from a lower one. Discovering a device on Wi-Fi does not authorize control. USB permission does not equal ADB authorization. Pairing does not grant every API permission. Installing a desktop agent does not imply administrator rights.

## Alternatives when direct access is unavailable

- Ask the owner/admin to pair or authorize Capri.
- Use an official vendor cloud/local API with the user's account and scoped tokens.
- Install a Capri endpoint agent on the user's PC or server.
- Use a supported casting, remote-control, or media protocol.
- Have the user export/select the specific files or data Capri needs.
- Restrict the feature to public status or read-only information.
- Report that the requested action is unavailable if no legitimate interface exists.

## Required user-facing report

Every discovery attempt should report:
- device identified (or identification uncertainty);
- interface/protocol found;
- what Capri can currently do;
- what remains unsupported;
- exact OS/target authorization needed;
- whether the proposed tool was built and tested;
- whether it is installed and active;
- how to revoke access.

Never describe an untested adapter as functional. Never imply that user ownership alone removes platform protections.


## Nearby-device discovery and quiet interaction

### Discovery request model

Capri should support scoped discovery requests such as:
- **By category:** phone, television, speaker, computer, router, wearable, accessory, or other supported class.
- **By vendor/model:** brand and model when those details are actually advertised or otherwise available through a permitted interface.
- **By interface:** Bluetooth/BLE advertisements, Wi-Fi and local-network discovery, NFC tags, USB enumeration, supported casting/media discovery, and other platform-approved transports.
- **By observed capability:** discoverable service, advertised profile, documented API, pairing support, or previously granted integration.

A discovery result must distinguish **observed facts** from **inference**. Brand/model may be unavailable or spoofable; signal presence does not prove physical distance, identity, vulnerability, or authorization. Report confidence, timestamp, interface, and any limitations. Do not claim to see every device or every signal: phones and operating systems restrict passive scanning, and many devices do not advertise identifying information.

### Discovery stages and capability ladder

1. **Observe:** enumerate only signals and device metadata available through permitted OS APIs and scoped lab/network discovery.
2. **Classify:** map observations to likely device type/vendor/model, recording uncertainty and possible duplicates.
3. **Assess:** list exposed interfaces and documented services; separate reachable from authenticated, paired, or controllable.
4. **Request access:** use the normal OS permission and target-device pairing/authorization flow where required.
5. **Interact:** invoke only the specific read or action granted for that device, through a documented protocol or verified adapter.
6. **Verify and report:** record the operation attempted, observed result, limits, and revocation path.

The report should show per device: discovery source, identifying evidence and confidence, reachability, known interfaces, current authorization state, supported read/write actions, missing permissions, and last-seen time. A device list must never imply that every listed device can be touched or controlled.

### Meaning of “quiet”

For Capri, **quiet operation means low-disruption and privacy-preserving**, not hidden access. Prefer passive/read-only discovery, bounded scan duration, low request rates, minimal retained metadata, no unnecessary pairing prompts, and no changes to the target. Do not suppress platform indicators, evade security monitoring, hide persistence, bypass authentication, or silently activate cameras, microphones, or other sensors. If a protocol requires pairing, user consent, or an indicator, honor it.

### Scope and authorization

Discovery may be used on the user's own devices and explicitly authorized test environments. Before active interaction, establish the target scope and required authorization. For an unknown third-party device, remain at permitted public/read-only discovery and do not attempt to gain access. If ownership, scope, or authorization is unclear, ask for authorization or stop before active interaction. Do not probe arbitrary nearby devices for exploitable weaknesses.

### Acceptance tests

- Search by device category and by vendor/model where metadata supports it.
- Correctly report unidentified devices without inventing a brand or model.
- Label each result as observed, inferred, reachable, paired, authorized, or controllable as separate states.
- Show the interface and permissions required for each next action.
- Verify that discovery alone never enables control or elevates privileges.
- Confirm scan limits, permission handling, minimal retention, visible activity, and individual revocation.
- Confirm that blocked or unsupported interactions end with a truthful explanation and no claim of success.

## Current implementation status

The repository has a manifest and staged tool-builder model, plus a capability-grant policy/store foundation. It does not yet have the autonomous research/build worker, sandboxed execution runtime, or end-to-end device adapter installation. This document defines the expected behavior and safety boundary for those future components.
