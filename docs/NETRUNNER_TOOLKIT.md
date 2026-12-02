# Capri Netrunner Toolkit: capability roadmap

## Vision

Capri's netrunner subsystem should give her a deep understanding of networks, connected devices, exposed services, protocols, and security posture. It should help her map environments, assess systems within an explicitly authorized scope, validate defenses in controlled environments, and turn findings into useful tools and remediation.

The goal is practical technical capability: discover, understand, test, explain, integrate, and improve.

## Capability families

1. **Network visibility** — local interface inventory, route and DNS context, ARP/neighbor observations where exposed, mDNS/SSDP discovery, and scoped host discovery.
2. **Service mapping** — bounded TCP checks, service identification, TLS certificate and protocol inspection, HTTP security-header checks, and device-fingerprint confidence.
3. **Security assessment** — configuration checks, advisory correlation, dependency/version review, weak-configuration detection, and prioritized remediation.
4. **Protocol workbench** — inspect and parse supported USB, Bluetooth, Wi-Fi, and application protocols; build adapters for documented and authorized test interfaces.
5. **Network boundary analysis** — assess how designated devices and services respond to explicitly scoped connection tests; record targets, requests, responses, timing, and confidence.
6. **Controlled security validation** — validate defensive behavior using purpose-built vulnerable services, synthetic accounts, disposable data, emulators, containers, and isolated lab devices.
7. **Evidence and reporting** — record target, scope, timestamps, tool/version, test class, observed result, confidence, and reproducible evidence.
8. **Remediation and retesting** — recommend patching, configuration changes, segmentation, key rotation, stronger authentication, and follow-up validation.

## Assessment scope model

Each active assessment has an owner-created scope record containing exact hosts/IPs, allowed ports, permitted test classes, start/end time, and approved actions. The current policy accepts exact hosts only; CIDR expansion is not implemented. Wildcard Internet-wide targets are not supported. DNS results must be checked against scope before a connection is attempted. Redirects and newly discovered hosts do not automatically expand scope.

The initial execution layer should validate target, port, test class, expiry, and authorization before any adapter receives a target. A trusted worker should repeat these checks at execution time. Tests should stop on scope expiry, target mismatch, unexpected redirects, rate-limit signals, service instability, or owner cancellation.

## Suggested integration ecosystem

- **Discovery and inspection:** Android NSD and platform network APIs; desktop-side Nmap for authorized inventory; Wireshark/tshark for packet analysis where capture permissions and interfaces allow.
- **Web assessment:** OWASP ZAP passive/baseline capabilities with explicit target allowlists.
- **Vulnerability intelligence:** NVD/CVE feeds and vendor advisories, with version-confidence caveats.
- **Validation targets:** OWASP Juice Shop, WebGoat, intentionally vulnerable VMs, local containers, and synthetic services.
- **Protocol development:** official vendor SDKs, standards, and open-source implementations with license review.

These are integration candidates, not dependencies currently installed in Capri. Android cannot capture arbitrary traffic or perform every desktop-grade scan without platform permissions, suitable hardware, or a companion worker.

## Execution architecture

1. Owner defines the assessment scope and permitted test classes.
2. Discovery proposes candidate targets for owner review.
3. The policy gate validates the target, port, test class, expiry, and authorization.
4. A bounded worker runs the selected check with timeouts, rate limits, and resource ceilings.
5. Results are normalized into evidence-backed findings.
6. The owner reviews proposed remediation separately from assessment.
7. The audit record stores scope, tool versions, actions, and results.
8. Cancellation and revocation stop queued work and invalidate the active scope.

## Development roadmap

- [x] Define capability families and test-scope requirements.
- [x] Add a pure Kotlin scope-policy model and unit tests.
- [x] Add bounded Android NSD/mDNS service-advertisement discovery (UI integration and on-device validation remain).
- [x] Add a scoped network-boundary-probe authorization class.
- [ ] Add scoped host/service checks and remaining discovery adapters.
- [ ] Add evidence/finding storage and report UI.
- [ ] Add passive web-assessment integration.
- [ ] Add an explicitly scoped validation worker.
- [ ] Add a desktop companion for capabilities unavailable to Android.
- [ ] Add tool manifests, sandboxing, signed updates, and audit export.

## Current implementation status

The first code increment models and tests target-scope authorization. It does not provide broad network scanning, arbitrary traffic capture, or a general security-validation worker. The existing single TCP probe and the scoped boundary-probe policy are separate: policy approval does not itself implement a probe runner. These capabilities require later adapters, platform permissions, and execution components.

## Capability reporting

Capri should label each feature as specified, designed, implemented, tested, device-tested, or operational. Report exact evidence and limitations. Never present a policy model, prototype, or planned integration as a working netrunner capability.
