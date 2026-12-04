# Capri Capability Discovery and Tool Engineering

## Purpose

Capri should be able to investigate unfamiliar devices and discover legitimate ways to integrate with them. When an integration is missing, she should be able to research, design, build, test, and propose a connector. This capability is for devices the user owns or is authorized to administer.

Tool-building can solve missing software support. A denial is a trigger for diagnosis, research, and capability development—not a reason to abandon the investigation. It cannot manufacture authorization, defeat access controls, or grant privileges the operating system or device owner has denied.

## Decision model

For every requested device action, classify the blocker before choosing a solution:

1. **Missing tool/driver** — the device exposes a documented or otherwise legitimately usable interface, but Capri lacks an adapter. Research and implement an adapter.
2. **Missing app-side permission** — Capri has not yet requested a permission available through the OS. Explain the permission and use the standard system consent flow.
3. **Target-side authorization required** — the target requires pairing, account login, ADB authorization, an administrator approval, or a vendor-specific trust prompt. Guide the user through that authorization.
4. **Unsupported or undocumented protocol** — identify the hardware and protocol safely; use read-only discovery, vendor documentation, or a compatible bridge. Do not send speculative write commands.
5. **Access explicitly denied, locked, or revoked** — stop the current access attempt, but do not stop learning. Independently classify the denial, research documented interfaces and legitimate recovery/permission paths, identify missing adapters or capabilities, and develop/test tools in an authorized sandbox. Record findings and propose a precise next step. Do not bypass authentication, encryption, revocation, pairing, or another party's access controls; a new attempt requires the target owner/admin authorization that the target system itself requires.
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

## Current implementation status

The repository has a manifest and staged tool-builder model, plus a capability-grant policy/store foundation. It does not yet have the autonomous research/build worker, sandboxed execution runtime, or end-to-end device adapter installation. This document defines the expected behavior and safety boundary for those future components.
