# Security Observation and Triage Boundary

## Two different data classes

Capri keeps passive inventory separate from access-risk evidence.

**Inventory observations** describe what a discovery mechanism saw:
- BLE advertisement and signal strength
- mDNS/NSD service announcement and resolved endpoint
- USB attachment, descriptors, and permission result
- Package self-check result

These facts are useful for situational awareness. By themselves they do not indicate compromise, unauthorized access, persistence, or hostile intent. Repeated sightings do not change that.

**Access indicators** are concrete, owner-reviewed observations deliberately classified as one of the `CapriAccessSignal` categories. They retain their source, timestamp, evidence text, corroboration status, and approval context.

## Enforcement in code

`CapriSecurityObservationStore` stores bounded session inventory records. It is not an input to `CapriAccessTriage`.

`CapriSecurityTriageAdapter` accepts only explicit `CapriClassifiedAccessIndicator` values. There is no automatic conversion from BLE, NSD, USB, or package inventory to access indicators.

The triage engine reports a review level, not a verdict. A high-concern result is not proof of a backdoor. An empty result is not proof that a device is clean. Findings are limited by the evidence and visibility available to the owner.

## Required evidence discipline

1. Preserve the original source and observation time.
2. Record the concrete fact, not an interpretation as if it were fact.
3. Treat independent corroboration separately from repeated copies of the same event.
4. Exclude known owner-approved changes from unexplained indicators.
5. Never infer malicious intent solely from a device name, MAC address, open service, signal strength, or vendor.
6. Show the owner the evidence and caveats behind every finding.

## Device-control boundary

Owner-authorized control is a separate capability from security triage. It must use supported Android/vendor APIs, documented local protocols, or explicit handoff to an already-authorized app. Grants are device-specific, least-privilege, visible, and revocable. Sensitive actions require fresh confirmation. No hidden authentication path, concealed persistence, authorization bypass, or stealth re-entry is part of the design.
