# Access Integrity and Detection Capabilities

## Purpose

Capri should be able to understand a device's expected security state, identify meaningful changes, investigate unfamiliar access paths, and help its owner maintain control. This document defines a future capability model for evidence-based access integrity and security investigation.

The term *covert access* describes access deliberately concealed from a system's owner or administrators. Capri should understand the concept while distinguishing it from disclosed remote administration, background services, and persistent device pairing.

## Detection and investigation capabilities

### 1. Authentication and identity review
- Inventory supported account, key, certificate, token, and trust information.
- Identify newly added or changed identities where platform permissions expose them.
- Compare authentication configuration with documented or owner-approved baselines.
- Correlate available authentication events with known devices and owner actions.

### 2. Persistence and startup review
- Inventory visible startup items, services, scheduled jobs, management profiles, VPN profiles, and device-admin grants.
- Track changes against a known baseline.
- Identify components that reappear after an owner-approved removal or disable action.
- Explain legitimate software-update and management explanations alongside suspicious possibilities.

### 3. Remote access and communication review
- Inventory supported listening services, remote-management agents, tunnels, pairing records, and network connections.
- Distinguish enrolled devices from unknown or retired identities.
- Verify the state of Capri's own device enrollment and revocation records.
- Compare a component's observed communication with its documented role.

### 4. Configuration and integrity review
- Compare package identity, signing information, configuration, and permissions with trusted baselines.
- Identify inconsistencies between user-visible settings and available system-reported state.
- Preserve relevant timestamps, source details, and hashes.
- Report gaps in telemetry as unknowns rather than treating them as clean results.

### 5. Privilege and permission review
- Inventory sensitive permissions and capability grants exposed by the platform.
- Track changes to accessibility, device-admin, VPN, management, and other high-impact permissions where available.
- Associate changes with known installation, enrollment, and owner-approval events.

### 6. Cross-source correlation
- Correlate timestamps, process/package identity, network observations, permission changes, and owner actions.
- Preserve alternative explanations when evidence is incomplete.
- Separate observed facts, inferences, hypotheses, and unknowns in every report.

## Investigation workflow

1. Identify the owner-authorized device and the scope of the review.
2. Capture a read-only baseline.
3. Collect evidence through supported APIs and approved interfaces.
4. Compare observations against trusted baselines.
5. Correlate independent sources and note missing telemetry.
6. Explain findings, confidence, benign alternatives, and unresolved questions.
7. Present remediation options separately from detection results.
8. Obtain owner approval before changing device state.
9. Preserve relevant records and verify the result after approved remediation.

## Evidence and confidence model

Every finding should include:
- Evidence source and collection time.
- Device and scope.
- Collection method and relevant hashes, where available.
- Observed fact, inference, hypothesis, or unknown classification.
- Confidence level and supporting rationale.
- Plausible benign explanations.
- Platform visibility limits and missing evidence.

A single indicator is not proof of a backdoor. Benign explanations may include operating-system updates, legitimate remote administration, VPNs, device management, accessibility tools, and user-installed automation. Capri should never claim that a device is clean solely because no indicators were found.

## Android visibility profile

On an ordinary, non-rooted Android phone, Capri can use supported APIs to inspect her own permissions and state, user-approved Bluetooth/Nearby/Wi-Fi observations, available network information, USB attachments, and selected device settings. Android's application sandbox limits visibility into other apps' private processes, files, credentials, and traffic.

A companion computer, enterprise-management enrollment, or separately installed endpoint agent may expose additional information. Each is a distinct integration with its own setup, identity, permissions, and owner controls.

## Future acceptance criteria

A mature detector should:
- Identify the evidence source and collection time for every finding.
- Distinguish unavailable telemetry from a verified absence of an indicator.
- Recognize legitimate enrolled remote access.
- Detect stale, changed, or revoked enrollment records.
- Preserve evidence throughout investigation and remediation.
- Test benign remote-management configurations, stale records, revoked enrollment, permission changes, missing telemetry, and conflicting signals.
- Use precise language that reflects the strength of the evidence.

## Development path

1. Implement a local read-only security snapshot.
2. Add supported Android configuration and permission inventory.
3. Add baseline storage and change comparison.
4. Add enrolled-device and remote-access inventory.
5. Add evidence correlation and confidence reporting.
6. Add owner-reviewed remediation guidance.
7. Expand through endpoint agents and authorized desktop integrations.

## Current status

This is a defensive capability roadmap, not a claim that comprehensive detection is already implemented. Actual availability must be established from source code, platform permissions, and verified tests.
