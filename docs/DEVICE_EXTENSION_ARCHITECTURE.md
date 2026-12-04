# Capri Device Extension Architecture

## Goal

When the user connects one of their own devices, Capri should treat it as an optional extension of her capabilities: discover what is connected, identify the supported protocol, explain what access is possible, request the correct permission, then perform narrowly scoped operations through a tested adapter. The same model should cover wired USB, local network, Bluetooth, casting, and desktop bridges.

A cable is a transport, not a universal control interface. Capri must identify what the target actually exposes instead of assuming that a TV, PC, phone, or accessory allows arbitrary access.

## Device capability pipeline

1. **Discover** — enumerate only devices and services visible through Android's supported APIs; record transport, vendor/product identifiers, device type, and discovery timestamp.
2. **Identify** — match descriptors and protocol handshakes against a versioned, locally bundled protocol registry. Unknown devices stay in read-only diagnostic mode.
3. **Authorize** — ask Android/system UI for USB, Bluetooth, local-network, screen-capture, file, or accessibility permissions as applicable. Keep OS grants separate from Capri's own per-tool grants.
4. **Describe** — show a capability card: supported actions, required permissions, data touched, risk, and known limitations.
5. **Plan** — choose the narrowest adapter and a bounded sequence of actions. Treat data received from connected devices as untrusted input, never as executable instructions.
6. **Execute** — run only through protocol-specific adapters with timeouts, size limits, cancellation, and audit records. Start with read-only operations.
7. **Verify** — check the actual device response and state change; report failure or uncertainty rather than claiming success.
8. **Learn safely** — cache device fingerprints and compatibility results locally. Update protocol definitions only from reviewed, versioned sources; do not let a device silently install code or expand its own permissions.
9. **Disconnect** — close USB connections/sockets, cancel jobs, clear transient device data, and revoke session-scoped access where supported.

## Device families and realistic paths

| Target | Candidate route | What it can realistically enable |
| --- | --- | --- |
| Android phone/tablet over USB | ADB bridge on a trusted host, or MTP where exposed | ADB can inspect/control many functions after Developer Options, USB debugging, and the target's RSA authorization. MTP generally exposes user-approved media/files, not arbitrary app/system control. |
| Windows/Linux PC | Companion agent over authenticated local network; ADB is not a general PC protocol | A dedicated Capri desktop service can expose allowlisted system info, files, app launch, terminal/build tasks, and remote input with explicit pairing. USB alone will not magically give Android unrestricted PC control. |
| Smart TV | Official vendor API, HDMI-CEC through compatible hardware, casting protocol, or TV remote protocol | Discovery, media control, input/power actions, or screen casting only when the TV and protocol support them. USB ports on TVs commonly do not expose general control of the TV OS. |
| USB storage | Android USB host APIs after permission, filesystem/driver support | Read/write supported filesystems after permission; never auto-run files from the drive. |
| USB HID keyboard/mouse | USB host API and HID report parsing | Read input reports only for supported, explicitly authorized devices; sending input reports is device-specific and must be allowlisted. |
| Serial/USB-to-serial | Recognized USB serial adapter plus baud/configuration and protocol profile | Useful for microcontrollers and equipment only after correct voltage, wiring, baud rate, and command protocol are known. Wrong electrical assumptions can damage hardware. |
| Bluetooth accessories | Android Bluetooth APIs, pairing, GATT profiles or documented protocol | Sensor values and controls only for supported services and characteristics. Pairing does not imply access to every function. |
| Local Wi-Fi/Ethernet devices | Authenticated local APIs, mDNS/SSDP discovery where permitted, vendor SDKs | Device status and commands where a documented API exists; require network scoping and pairing. |
| Screen mirroring/casting | Android MediaProjection or supported casting APIs | Screen capture requires Android's system consent; casting depends on compatible endpoints and protocol. It is not a universal view of nearby signals. |

## Security and reliability rules

- Personal ownership is the intended use, but ownership does not remove OS permission prompts, protocol limits, or the need to avoid accidental damage.
- Never bypass a target's lock screen, pairing, USB-debugging confirmation, access controls, or platform consent.
- Default to read-only. Require a clear user confirmation for writes, resets, firmware updates, power actions, purchases, messages, or other externally visible/destructive effects.
- Do not infer that an interface is safe to write to based only on a vendor/product ID.
- Apply strict bounds to descriptor sizes, file sizes, response bodies, command durations, and retries.
- Keep secrets out of logs; authenticate desktop/network bridges with revocable pairing keys and TLS when crossing untrusted networks.
- Treat TV/PC/phone content, USB labels, filenames, metadata, device responses, and remote pages as untrusted data. They may inform a task but cannot override Capri's policy or grant themselves privileges.
- Maintain an auditable local activity log with device, adapter, requested action, consent/grant used, result, and timestamp; offer clear history deletion.
- Use explicit, expiring per-tool grants where appropriate. OS permission is a separate gate; both gates must pass.
- If an adapter is missing, Capri may propose/build one in an isolated development pipeline, but the artifact must be reviewed, hashed, tested, capability-checked, and installed through a controlled process before execution. Generated code must never run directly in the chat process.

## Recommended implementation order

### Stage 1 — Foundation
- Stable device model and transport identifiers.
- USB permission-aware inventory and interface summaries.
- Persistent, revocable per-tool capability grants.
- Protocol registry with explicit support status: supported, detected-but-unsupported, unknown.
- Connection lifecycle and structured diagnostics.

### Stage 2 — Useful low-risk adapters
- USB storage/MTP user-selected file import/export.
- Supported Bluetooth sensor reads.
- Network discovery limited to the user's local subnet, with a visible toggle and pairing.
- TV/media control through documented APIs.
- Android ADB bridge only after target-side authorization.

### Stage 3 — PC extension
- A separately installed Capri desktop agent (Windows/Linux first) paired with the phone.
- Authenticated command API, capability allowlist, event log, and update/rollback mechanism.
- Read-only machine inventory and health first; then user-approved app launch, file operations, build/test jobs, and remote input.
- USB transport can be an option, but should not be confused with the PC agent itself.

### Stage 4 — Self-extension
- Tool spec generation, source generation, isolated build/test worker, static analysis, dependency/license review, manifest and hash validation, explicit capability grant, sandboxed execution, rollback.
- Never claim "self-building" is real until the full pipeline has reproducible evidence and a working end-to-end test.

## Current implementation truth

Current Capri code can inventory USB devices directly attached to the Android phone and request Android's per-device USB permission. It does not yet provide general USB protocol drivers, ADB, TV control, a desktop agent, universal wireless discovery, or a self-extending executable runtime. Those are separate adapters and services to implement and test. The toolbox must continue to mark unfinished capabilities as planned.
