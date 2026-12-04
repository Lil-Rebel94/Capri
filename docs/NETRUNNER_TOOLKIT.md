# Capri Netrunner Toolkit: architecture and security assessment

## Purpose

Capri's netrunner capability is a first-class security-research and device-assessment subsystem. It should help the owner understand their network, enumerate services, identify misconfigurations, assess defenses against explicitly authorized targets, and produce useful remediation guidance.

This is not a promise of universal access. A device can be owned by the user and still enforce authentication, encryption, firmware restrictions, OS permissions, or a separate administrator boundary. The toolkit must report those boundaries accurately.

## Capability families

1. **Network visibility** — local interface inventory, route/DNS context, ARP/neighbor observations where the OS exposes them, mDNS/SSDP discovery, and user-scoped host discovery.
2. **Service mapping** — bounded TCP connect checks, service/banner identification, TLS certificate and protocol inspection, HTTP security-header checks, and device fingerprint confidence.
3. **Security assessment** — configuration checks, known-vulnerability correlation from maintained advisories, dependency/version review, weak configuration detection, and prioritized remediation.
4. **Protocol workbench** — parse and inspect supported USB, Bluetooth, Wi-Fi, and application protocols; build adapters only for documented or legitimately testable interfaces.
5. **Network boundary probing** — send bounded, explicitly scoped test traffic to an owner-designated device or service within the approved scope to determine which connections are accepted, rejected, filtered, or authenticated. Record the exact request and response. A probe may test a documented vulnerability only within the approved assessment scope; it must not hide itself, evade detection, or turn a denial into an instruction to bypass controls.
6. **Adversarial validation** — verify whether deliberately vulnerable services and intentionally denied test accounts/ports resist expected classes of access attempts. Use synthetic credentials and disposable data. Prefer purpose-built vulnerable VMs, containers, emulators, or isolated devices.
7. **Evidence and reporting** — record exact target, scope, timestamps, tool/version, request type, observed result, confidence, and reproducible safe evidence. Distinguish confirmed findings from hypotheses.
8. **Remediation** — recommend configuration changes, patching, segmentation, key rotation, stronger authentication, and retesting.

## Scope and authorization model

Every active assessment must have a scope record created by the owner. It contains exact hostnames/IPs, allowed ports, permitted test classes, start/end time, and the actions explicitly authorized for that assessment. The current policy accepts exact hosts only; CIDR expansion is not implemented. Wildcard Internet-wide targets are not valid scopes. DNS results must be checked against scope before a connection is attempted. Redirects and discovered secondary hosts do not silently expand scope.

- Passive observation can be enabled independently.
- Active service checks require an unexpired scope and exact target match.
- Network boundary probes and exploit validation require an explicitly authorized scope, exact target/port, synthetic test data, and explicit per-run confirmation. The first probe implementation is limited to bounded connection checks and protocol observations.
- Tests must stop on scope expiry, target mismatch, unexpected redirect, rate-limit signal, service instability, or owner cancellation.
- No credential theft, persistence, stealth/evasion, destructive payloads, indiscriminate password guessing, data exfiltration, or propagation to adjacent hosts.
- Do not bypass OS permission prompts, encryption, or target authentication. A failed authorization check is a finding to document, not a cue to evade it.

The first implementation should enforce scope locally before any network adapter receives a target. The eventual execution service must repeat the check server-side/in the trusted worker; UI-only checks are insufficient.

## Suggested toolchain (select components only when needed)

- Discovery/inspection: Android NSD and platform network APIs; desktop-side Nmap for authorized host/service inventory; Wireshark/tshark for packet analysis where capture permissions and interfaces allow.
- Web checks: OWASP ZAP baseline/passive checks; explicit target allowlists and no active attack mode by default.
- Vulnerability intelligence: NVD/CVE feeds and vendor advisories, with version-confidence caveats.
- Validation targets: OWASP Juice Shop, WebGoat, intentionally vulnerable VMs, local containers, and synthetic services.
- Protocol development: official vendor SDKs, standards, and open-source implementations with license review.

These are integration candidates, not dependencies currently installed in Capri. Android cannot capture arbitrary traffic or perform every desktop-grade scan without platform permissions, suitable hardware, or a companion worker.

## Execution architecture

1. Owner creates a time-bounded assessment scope.
2. Discovery proposes targets; it cannot add them to scope.
3. A policy gate validates target, port, test class, expiry, and authorization scope.
4. A bounded worker runs the selected check with timeouts, rate limits, and resource ceilings.
5. Results are normalized into evidence-backed findings.
6. Owner reviews high-impact actions; remediation is separate from assessment.
7. Audit log records the scope, tool versions, actions, and results. Revocation/cancellation stops queued work.

## Initial roadmap

- [x] Define capability families and test-scope requirements.
- [x] Add a pure Kotlin scope-policy model and unit tests.
- [x] Add bounded Android NSD/mDNS service-advertisement discovery (UI integration and on-device validation remain); [ ] add scoped host/service checks and remaining discovery adapters.
- [x] Add a scoped network-boundary-probe authorization class; actual probe execution beyond the existing single TCP check remains future work.
- [ ] Add evidence/finding storage and report UI.
- [ ] Add passive web assessment integration.
- [ ] Add an scoped validation worker for explicitly scoped validation.
- [ ] Add desktop companion for capabilities unavailable to Android.
- [ ] Add tool manifest, sandboxing, signed updates, and audit export.

## Current implementation status

The first code increment only models and tests target-scope authorization. It does not perform broad network scans, exploit services, bypass access controls, capture arbitrary traffic, or execute external tools. The existing single TCP probe and the new scoped boundary-probe policy are separate: policy approval does not itself implement a probe runner. Those require later adapters, permissions, and the required execution controls.
