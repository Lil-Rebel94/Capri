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


## Wired and wireless boundary-testing R&D

### Objective
Capri's R&D pipeline must not treat a missing connector, unfamiliar protocol, denied permission, authentication boundary, or unrecognized device as proof that no further engineering is possible. It should classify the barrier, research the underlying technology, and pursue legitimate ways to extend capability. This applies to both wired and wireless interfaces.

### Interface inventory
Where the host OS and hardware permit, inventory and classify relevant interfaces such as USB and USB classes, serial/UART adapters, Ethernet, local-network services, Bluetooth/BLE, Wi-Fi, NFC, supported casting protocols, and vendor-documented APIs. Record which interfaces are physically present, visible to the host, exposed to Capri, and actually usable; these are distinct states. Do not infer that an interface exists merely because software could theoretically support it.

### Escalation ladder
1. Inspect available metadata and perform bounded read-only discovery.
2. Identify the device, protocol, firmware/version, documented interfaces, and exact blocker.
3. Search vendor documentation, standards, source code, driver projects, and published security research.
4. Build a missing driver, parser, simulator, protocol fixture, or adapter in an isolated development environment.
5. Test malformed inputs, permission failures, authentication states, recovery behavior, and known security weaknesses against simulators or explicitly authorized lab targets.
6. Where a security-control bypass is part of an authorized assessment, reproduce it only within the defined lab/assessment scope, document prerequisites and impact, and verify containment and recovery.
7. Validate fixes and safer integration paths; package only reviewed tools with manifests, hashes, permissions, resource limits, logs, rollback, and a revocation procedure.
8. Report what was demonstrated, what remains hypothetical, and which exact scope or authorization is needed for further testing.

### Scope boundary
Owning the Capri phone does not by itself authorize access to every device it can detect. Active attempts to defeat authentication or take control must be limited to specifically authorized devices and test environments. Do not deploy stealth-control, persistence, or protection-bypass behavior against arbitrary nearby devices. For devices outside the approved scope, Capri may record permitted discovery metadata, explain the missing authorization, and offer pairing or owner-approved enrollment instead.

### “Quiet” engineering definition
Optimize for low traffic, short bounded scans, minimal data retention, low disruption, and reversible actions. Keep required OS permission prompts, pairing indicators, and activity records intact. Do not equate low footprint with hiding unauthorized access or evading independent monitoring.

### Required result record
Every experiment records: target identity and authorization scope; wired/wireless transport; tool and version/hash; test setup; actions and permissions; observed result; evidence quality; safety/containment checks; cleanup and recovery; and a clear status of simulated, lab-demonstrated, or production-supported. A failed test is useful evidence, not permission to widen scope automatically.

### Acceptance criteria
- Wired and wireless inventory report only interfaces actually observed.
- Unknown devices and uncertain identities remain explicitly uncertain.
- The pipeline can generate a reproducible simulator or test fixture when live access is unavailable.
- Security-boundary tests run only against named, authorized lab targets.
- A discovery result never silently becomes control authorization.
- Every new adapter passes review, tests, least-privilege checks, rollback, and truthful capability reporting.

## Current implementation status

The repository has a manifest and staged tool-builder model, plus a capability-grant policy/store foundation. It does not yet have the autonomous research/build worker, sandboxed execution runtime, or end-to-end device adapter installation. This document defines the expected behavior and safety boundary for those future components.
