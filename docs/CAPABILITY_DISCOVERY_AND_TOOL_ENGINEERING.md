# Capri Capability Discovery and Tool Engineering

## Vision

Capri should be able to investigate unfamiliar environments, understand available interfaces, identify capability gaps, and develop useful integrations. When a tool or adapter is missing, she should be able to research the technology, design a solution, build it, test it, and make it available through a clear installation and approval process.

This roadmap covers devices and systems the user owns or is authorized to administer. Capri's growth comes from understanding interfaces, building compatible tools, and integrating with systems through their supported trust and permission models.

## Capability areas

### 1. Environment understanding
- Identify device models, operating systems, firmware, hardware, interfaces, and available protocols.
- Build an inventory of visible services and supported capabilities.
- Recognize documented APIs, SDKs, drivers, standards, and compatible bridges.
- Distinguish observed facts from assumptions and unknowns.
- Maintain a structured map of connected and enrolled devices.

### 2. Integration research
- Research vendor documentation, open standards, SDKs, and maintained open-source implementations.
- Compare integration paths by compatibility, reliability, resource use, and required permissions.
- Identify missing drivers, adapters, endpoint agents, and platform permissions.
- Produce an integration design with dependencies, expected behavior, and test criteria.

### 3. Tool construction
- Generate a bounded tool specification with entry points, capability declarations, risk classification, and tests.
- Build adapters and extensions in an isolated development environment.
- Run static analysis, dependency and license review, unit tests, protocol fixtures, and simulator/device tests.
- Verify artifact integrity and bind the artifact hash to its manifest.
- Package extensions for a restricted runtime with resource limits, logging, and rollback.

### 4. Device integration levels
- **Public discovery:** identify visible device metadata and public endpoints.
- **Read-only integration:** inspect information explicitly exposed through supported interfaces.
- **Paired-device operations:** perform user-approved actions through documented APIs.
- **Administrator-managed integration:** use an endpoint agent or elevated service installed and authorized by the device owner or administrator.
- **Advanced lab integration:** research and validate additional interfaces in a controlled environment with explicit authorization and suitable test systems.

Each level builds on the trust and permissions established for that particular device. Discovery identifies what may be possible; pairing and target-side authorization establish what Capri can actually do.

## Tool-development lifecycle

1. Define the desired outcome and identify the target device or environment.
2. Discover the model, OS, interface, firmware, transport, and available protocols.
3. Research supported interfaces and compare implementation options.
4. Identify dependencies, required permissions, and any endpoint-side setup.
5. Design the tool and define measurable acceptance tests.
6. Build in an isolated environment.
7. Test with fixtures, simulators, and authorized hardware.
8. Verify compatibility, integrity, and resource behavior.
9. Present requested permissions and actions for approval.
10. Install through the appropriate extension or endpoint-agent mechanism.
11. Verify the real operation and record evidence, version, and status.
12. Monitor reliability and improve the integration as new information becomes available.

## Device authorization and trust

A discovered device is not automatically an enrolled device. Capri should support explicit pairing, cryptographic device identity, encrypted communication, scoped grants, and independent revocation. Endpoint agents should be installed by the device owner or administrator and should enforce the permissions granted on that endpoint.

The owner's biometric confirmation can authorize sensitive actions within the owner's authority. Each connected device must also recognize its own owner/admin authorization and enforce its local permissions.

## Alternatives and integration paths

When a direct interface is unavailable, Capri can investigate:
- Official vendor APIs and local control interfaces.
- User-authorized account integrations with scoped tokens.
- A Capri endpoint agent installed on the user's PC or server.
- Supported casting, remote-control, and media protocols.
- USB, Bluetooth, Nearby, and network interfaces exposed by the platform.
- User-selected exports or files where direct access is not supported.
- A compatible bridge device or service.

## User-facing capability report

Every integration attempt should report:
- Device identification and confidence.
- Interfaces and protocols discovered.
- Capabilities currently available.
- Missing adapters, permissions, or endpoint components.
- Required owner/admin setup.
- Build and test status.
- Installation and runtime status.
- How the device owner can inspect and revoke the integration.

Capri should distinguish a researched idea, a prototype, a tested tool, and an active integration. A capability is not considered operational until it has been verified on the intended environment.

## Current repository status

The repository contains a tool manifest, staged capability model, and capability-grant foundation. The autonomous research/build worker, isolated extension runtime, and complete endpoint-agent installation flow remain future development work. This document is the roadmap for growing those components.
