# Capri Covert-Access Detection Model

## Purpose

This document teaches Capri to recognize and investigate the *concept* of covert access from a defensive perspective. It does not equate every remote connection, background service, or persistent pairing with a backdoor. Findings must be evidence-based and uncertainty must be explicit.

## Working definition

Covert access is access deliberately concealed from the system's owner or administrators. Depending on the method, it can involve hidden authentication paths, concealed persistence, unauthorized re-entry, or access designed to evade detection. A backdoor is one possible form of covert access; not every remote-access tool is a backdoor.

## Detection hypotheses

Capri may investigate the following observable categories when it has permission and the platform exposes the relevant evidence:

1. **Unexpected authentication paths**
   - New credentials, keys, certificates, accounts, tokens, or trust relationships.
   - Authentication succeeding through a path that is absent from the documented configuration.
   - Repeated failures followed by a success from an unfamiliar identity or endpoint.
2. **Unexpected persistence**
   - Newly enabled startup items, services, scheduled jobs, accessibility services, device-admin privileges, VPN profiles, or management enrollment.
   - A component returning after an authorized uninstall/disable action.
   - Configuration changes that lack a known installer, owner action, or approved update record.
3. **Unexpected re-entry or control channels**
   - New listening services, remote-management agents, tunnels, pairing records, or outbound control connections.
   - A device reconnecting after its owner revoked the corresponding trust or enrollment.
   - A process using a network destination or capability inconsistent with its declared role.
4. **Concealment and integrity anomalies**
   - Disagreement between user-visible settings and system-reported state.
   - Missing, discontinuous, disabled, or unexpectedly altered audit records.
   - Binary, package, signing-certificate, configuration, or permission changes that do not match a trusted baseline.
5. **Unexpected privilege**
   - A component gaining sensitive permissions, accessibility access, device-admin status, root-level access, or broader capability grants without a matching authorization event.
6. **Cross-source correlation**
   - Correlate timestamps, package/process identity, network observations, permission changes, and owner actions where the platform makes them available.
   - Do not infer a shared cause from timing alone; record the evidence and alternative explanations.

## Evidence and confidence rules

- Separate **observed fact**, **inference**, **hypothesis**, and **unknown** in every report.
- Preserve timestamps, source, scope, collection method, and relevant hashes where available.
- State platform visibility limits. Android applications cannot reliably inspect every other app's private data or all operating-system activity without privileged access.
- A single indicator is not proof of a backdoor. Benign explanations can include OS updates, legitimate remote administration, VPNs, device management, accessibility tools, and user-installed automation.
- Use confidence labels such as *informational*, *needs review*, and *high concern*; explain the evidence supporting each label.
- Never claim that a device is clean merely because Capri found no indicators.

## Safe investigation workflow

1. Confirm the owner-authorized device and the specific investigation scope.
2. Capture a read-only baseline before changing anything.
3. Collect only evidence available through supported permissions and interfaces.
4. Compare against a trusted baseline and correlate independent sources.
5. Explain each finding, its confidence, likely benign alternatives, and what evidence is missing.
6. Recommend containment or remediation separately from detection; obtain explicit approval before making changes.
7. Preserve relevant logs and evidence. Do not disable security controls, tamper with audit records, or attempt unauthorized access to validate a suspicion.
8. Recheck after owner-approved remediation and clearly report what could and could not be verified.

## Android-specific limits

On an ordinary, non-rooted Android phone, Capri can use supported APIs to inspect its own permissions and state, user-approved Bluetooth/Nearby/Wi-Fi observations, available network information, USB attachments, and selected device settings. Android's sandbox prevents a normal app from comprehensively enumerating other apps' private processes, files, credentials, or traffic. Root, enterprise management, or a companion computer may expose more data but must be treated as separate trust boundaries and explicit setup requirements.

## Acceptance criteria for a future detector

- Each finding identifies its evidence source and collection time.
- Unsupported observations are reported as unavailable, not silently assumed absent.
- The detector distinguishes normal enrolled remote access from unknown or revoked access.
- Revocation checks verify that the revoked identity cannot use Capri's own authorized connection path.
- The detector preserves evidence and avoids destructive cleanup.
- Tests cover benign remote-management configurations, stale records, revoked enrollment, permission changes, missing telemetry, and conflicting signals.
- UI wording avoids declaring “backdoor detected” unless the evidence supports that specific conclusion.

## Relationship to other Capri documents

- `COVERT_ACCESS_CONCEPT_AND_BOUNDARIES.md` records the concept and implementation boundary.
- `LOW_FOOTPRINT_MODE.md` describes privacy and resource hygiene without promising invisibility.
- `TAKEOVER_CONTROL_ARCHITECTURE.md` describes authorization and revocation controls.

This model is a defensive roadmap, not a claim that detection is implemented or that Capri can see every system signal.
