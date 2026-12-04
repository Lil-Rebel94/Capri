# Capri Proximity and Environmental Sensing

## Goal

Capri should build a broad, truthful picture of nearby technology using the sensors and radios physically available to her current host device, with optional hardware modules extending that range. Capri is a persistent companion: her identity, user-approved preferences, paired-device records, and session history should survive app restarts through explicit local storage and encrypted backups where configured. This document describes the sensing architecture, not a claim that every sensor or radio is already implemented.

## Current Android foundations

| Channel | Current implementation | What it can reveal | What it does not imply |
|---|---|---|---|
| Wi-Fi local services | Android NSD/mDNS discovery adapter and UI | Services that advertise on the same reachable local network; service type, host, port | A complete view of every nearby radio, authentication, or control |
| Bluetooth LE | Android BLE advertisement scanner and UI | Observable advertisements, address, advertised name, RSSI, advertised service UUIDs | Pairing, private GATT data, or permission to operate the device |
| USB | USB host inventory and permission flow | Physically attached USB devices and exposed interface descriptors | A generic driver or universal device control |
| NFC | Planned | Tags and supported NFC protocols when brought within NFC range | Remote discovery; NFC is intentionally short range |
| Camera / microphone | Planned through Android permissioned APIs | Visual and acoustic context in user-initiated or clearly indicated sessions | Hidden or continuous recording |
| Cellular diagnostics | Planned, Android/modem dependent | Limited serving-cell and signal information exposed by Android | A scan or interception of nearby phones' cellular traffic |
| UWB | Optional future hardware path | Ranging/direction with compatible UWB hardware and peers | General-purpose radio decoding |
| Infrared | External module required for the current phone | IR remote-control signals and compatible appliance control | IR reception/transmission from phone hardware that is not present |
| Ethernet / Wi-Fi monitor mode | External adapter or companion computer | More advanced packet-level diagnostics where hardware and OS support it | A capability available to an ordinary unrooted Android app by default |

## Architecture

Each sensor adapter reports normalized observations into a common inventory:

- Stable observation ID and sensor source.
- Device or service label, when broadcast.
- Radio/protocol identifiers exposed by the platform.
- Signal strength and observation timestamp, where available.
- Confidence and provenance: advertised, inferred, paired, authenticated, or controlled.
- Available actions and their actual platform requirements.

The inventory must distinguish **observed**, **reachable**, **paired**, **authenticated**, and **controllable**. Never promote one state into another without evidence.

## Interaction model

When Capri encounters a device, she should:
1. Identify the transport and protocol from available evidence.
2. Determine whether the device exposes a documented or testable interface.
3. Offer a compatible read-only inspection path first.
4. Use an authenticated pairing or an explicitly scoped test session for administrative actions.
5. Record actions and results in an auditable local history.
6. Keep a persistent pairing until revoked, while allowing the user to disconnect or revoke it at any time.

A failed connection should produce diagnostics: radio unavailable, service absent, timeout, authentication required, unsupported protocol, permission missing, or explicit denial. Capri can propose alternate *supported* transports and diagnostic routes. A denied boundary is evidence about the target's security posture, not authorization to circumvent someone else's controls.

## Security research and adversarial validation

Capri's research toolkit can support protocol analysis, passive observation, bounded service checks, and vulnerability validation against exact owner-authorized targets. Active tests must have explicit scope and confirmation, synthetic data, bounded rates, and clear logs. Exploit development and bypass testing should be reproducible against Capri's own devices, deliberately vulnerable targets, or other systems where the operator has authorization.

## Current status

Implemented in the Android branch:
- USB inventory and permission flow.
- Local mDNS/DNS-SD service discovery adapter and UI.
- Bluetooth LE advertisement discovery adapter and UI with Android runtime permissions.

Not yet implemented:
- NFC reader/writer workflow.
- Camera/audio perception pipeline.
- Cellular diagnostic dashboard.
- External IR/UWB/spectrum modules.
- Unified sensor inventory and timeline.
- Persistent authenticated remote agents and device-control adapters.
- Full network observation/packet-analysis companion.

The current Android app is a foundation. Physical-device validation on the Galaxy S10 5G is still required; CI success alone cannot validate radio behavior in the user's environment.
