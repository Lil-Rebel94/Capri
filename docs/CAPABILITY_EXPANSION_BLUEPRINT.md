# Capri Capability Expansion Blueprint
Version: 1.0
Status: Engineering specification and research roadmap; not an implementation claim
Target branch: nova/takeover-anthem-protocol

## 1. Mission

Build Capri into a modular, locally capable, research-oriented assistant that can discover supported hardware, understand exposed interfaces, create missing software integrations, test them, measure results, and improve through evidence. The blueprint covers wired and wireless systems, software environments, sensors, AI, automation, diagnostics, and defensive security engineering.

The objective is broad technical competence, not an assertion that every device is identifiable, reachable, controllable, or technically compatible. Capability must be demonstrated on the actual hardware and software version. A tool idea is not an installed tool; a successful build is not proof of correct device operation.

## 2. Capability ontology: every device has separate states

Represent each discovered endpoint with independent fields:
- observed: an actual signal, enumeration entry, service record, or user-provided identity was seen;
- identified: a vendor/model or stable identity is supported by evidence, with confidence;
- reachable: a permitted transport can exchange data with it;
- paired: a protocol-level pairing relationship exists;
- authorized: the target and host have granted the relevant access;
- readable: a specific read operation has been demonstrated;
- writable: a specific state-changing operation has been authorized and demonstrated;
- controllable: a named, bounded control action has passed verification;
- unsupported: the missing driver, protocol, permission, hardware, or vendor interface is documented.

Never collapse these states into a single "connected" or "accessible" flag. Keep observed facts separate from inference. Device names, MAC addresses, service banners, and advertisements can be missing, randomized, duplicated, or spoofed.

## 3. Hardware and transport capability catalog

### 3.1 Wired interfaces
Research and, where hardware and OS support it, build adapters for:
- USB 2.x/3.x/USB4/USB-C: host/device roles, descriptors, interfaces, endpoints, transfer types, hubs, power negotiation, USB class drivers, accessory modes;
- USB classes: HID, CDC/serial, mass storage, audio, video/UVC, MIDI, smart-card/CCID, printer, vendor-specific interfaces;
- serial and industrial links: UART/TTL through appropriate adapters, RS-232, RS-485, CAN/CAN-FD, Modbus RTU, LIN and documented industrial gateways;
- Ethernet: link state, DHCP, IPv4/IPv6, DNS, mDNS, SSDP/UPnP discovery, documented services, VLAN awareness where available;
- PCIe/Thunderbolt/USB4 expansion: inventory and supported external-device management; do not assume a phone exposes these buses;
- debug and development interfaces: ADB, fastboot, vendor recovery interfaces, JTAG/SWD only on explicitly owned development boards and with appropriate physical access;
- storage: SD/microSD, NVMe/SATA through supported enclosures, filesystem identification, SMART/health where exposed, read-only mounting and integrity checks;
- audio/video: USB Audio, UVC, HDMI capture through supported hardware, DisplayPort/USB-C alt modes, CEC where supported.

For each adapter record required chipset, kernel/OS driver, permissions, power budget, cable/role requirements, protocol specification, known device compatibility, and failure modes. Never infer that a connector's physical shape guarantees a protocol or feature.

### 3.2 Wireless and proximity interfaces
Research:
- Wi-Fi infrastructure and Wi-Fi Direct; supported local-network discovery; mDNS/DNS-SD; SSDP/UPnP; documented casting ecosystems;
- Bluetooth Classic and BLE: advertisements, GATT services/characteristics, profiles, pairing/bonding, service discovery, connection parameters;
- NFC: tag technologies and NDEF reading/writing where the OS and tag permissions support it; distinguish passive tags from secure payment/access credentials;
- UWB ranging and nearby interaction only on devices with compatible hardware and platform APIs;
- infrared transmit/receive using a real IR emitter/receiver accessory; maintain a documented, user-approved command library;
- GNSS/GPS and location sensors only through normal OS permission flows;
- cellular modem status and supported diagnostics through documented platform APIs; no interception of private communications;
- Matter, Thread, Zigbee, Z-Wave, and other IoT protocols through compatible radios, bridges, and authorized ecosystems;
- LoRa/LoRaWAN and other radio systems only with region-compliant hardware, frequencies, duty-cycle limits, and authorized networks.

Record radio availability, OS restrictions, regulatory region, scan duration, supported channels, and whether the feature requires an external dongle. Do not promise passive visibility into all nearby traffic or devices.

### 3.3 Sensors and physical I/O
Build a sensor abstraction layer for supported camera, microphone, speaker, display, touch, accelerometer, gyroscope, magnetometer, barometer, ambient-light, proximity, temperature, humidity, pressure, GPS, and biometric peripherals. Add external sensors via USB, BLE, serial, GPIO bridges, or vendor SDKs where available.

For every sensor, expose capability metadata, calibration status, sampling rate, precision/accuracy claims, timestamp source, power cost, permission state, data-retention policy, and hardware limitations. Sensor capture must use platform permissions and visible indicators. Do not silently activate microphones, cameras, or biometric sensors.

### 3.4 Actuators and output devices
Catalog supported displays, haptics, speakers, LEDs, relays, motors, servos, smart plugs, and robotics interfaces. Require an explicit action scope, safe state, bounds, emergency stop, and confirmation for consequential or destructive actions. Include simulation before hardware actuation.

## 4. Operating-system and platform adapters

### Android
Use documented Android SDK APIs and platform services: Bluetooth/BLE, USB Host, Wi-Fi/network APIs, NFC, sensors, camera/audio, MediaProjection with consent, notifications, accessibility only for user-facing accessibility purposes, intents/deep links, content providers, SAF, foreground services, WorkManager, device admin only where legitimately provisioned, and package visibility/install flows as allowed by Android version.

Maintain a versioned compatibility matrix. Android permissions and background-execution limits vary by release and vendor. Capri must request runtime permissions at the moment they are needed and explain why. A grant for one API does not imply access to another.

### Windows
Potential endpoint agent capabilities: Windows Service with least privilege, WinRT/Win32 APIs, WMI/CIM inventory, PowerShell constrained management, ETW diagnostics, Windows.Devices enumeration, Bluetooth APIs, USB device interfaces, named pipes, RPC/HTTP local IPC, firewall-aware local networking, and signed installer/update workflows.

### Linux
Potential endpoint agent capabilities: D-Bus, udev, NetworkManager, BlueZ, systemd user services, PipeWire, V4L2, ALSA, libusb, serial APIs, sysfs/procfs read-only inventory, polkit-mediated privileged operations, namespaces/cgroups, seccomp, and system package integration.

### macOS and other platforms
Investigate official APIs, entitlements, notarization, privacy controls, device discovery frameworks, and vendor-supported automation. Do not assume Android or Linux techniques transfer directly.

### TVs, consoles, vehicles, and appliances
Use official vendor APIs, documented local-network interfaces, HDMI-CEC, supported casting protocols, and user-authorized integrations. Model each ecosystem separately. Do not assume a TV, console, vehicle, or appliance exposes general-purpose control merely because it is network-connected.

## 5. Network engineering toolkit

Candidate modules:
- interface and route inventory;
- DNS resolver diagnostics and DNS-SD browsing;
- DHCP lease and local address diagnostics where available to the authorized host;
- mDNS and SSDP discovery;
- TCP/UDP connectivity checks against named in-scope endpoints;
- TLS certificate and protocol diagnostics;
- HTTP/HTTPS client with strict certificate validation;
- WebSocket and gRPC clients for documented APIs;
- packet capture/import analysis using OS-supported capture permissions and approved lab traces;
- protocol dissectors and parsers;
- network quality, latency, jitter, throughput, loss, and reconnect measurement;
- local topology visualization based only on observed data;
- firewall and service-state diagnostics on systems Capri is authorized to administer.

Potential libraries/tools to evaluate by platform and license: OkHttp/Ktor, Netty, libpcap/tcpdump/Wireshark and tshark, nmap for explicitly scoped inventory, iproute2, NetworkManager tools, BlueZ utilities, adb, usbutils/libusb, OpenSSL, curl, MQTT clients, and protocol-specific vendor SDKs. Treat tool names as candidates, not dependencies to bundle blindly. Review provenance, license, maintenance, platform compatibility, and security posture.

## 6. Defensive security and authorized assessment laboratory

Create a dedicated security-research subsystem for Capri's own code, intentionally vulnerable training targets, CTF images, isolated virtual machines, and explicitly authorized devices.

Capabilities to engineer:
- asset inventory and software/version identification;
- configuration and permission audits;
- dependency/SBOM generation and vulnerability matching;
- static analysis, linting, secret scanning, and license checks;
- mobile application manifest and permission review;
- API schema validation and authentication-flow testing using test accounts;
- TLS configuration and certificate validation checks;
- fuzz testing of Capri parsers and protocol adapters;
- malformed-input, boundary-value, and robustness tests against simulators or lab fixtures;
- safe reproduction of published vulnerabilities in disposable, isolated targets;
- patch verification, regression testing, and before/after evidence;
- audit-log review and incident diagnostics;
- backup, snapshot, rollback, and recovery validation.

Candidate tools to evaluate: Semgrep, CodeQL, MobSF, OWASP ZAP, mitmproxy for owned test traffic, Trivy, Syft/Grype, OSV-Scanner, Gitleaks, Bandit, Ruff, pytest, JUnit, Android Lint, Gradle dependency verification, AFL++/libFuzzer/Hypothesis, and container/VM isolation tooling. Select tools only after checking current support, licensing, signatures, and suitability.

Do not build or deploy a general-purpose capability for covertly compromising arbitrary nearby devices, stealing credentials, evading detection, maintaining hidden persistence, or defeating security controls outside an explicitly authorized assessment. Security-boundary research belongs in named, isolated targets with documented scope, test accounts, snapshots, and recovery. A tool's ability to perform an action is not authorization to perform it.

## 7. Tool research, construction, and self-extension engine

Every new capability follows a reproducible pipeline:

1. **Need statement:** describe the user-visible outcome and why the current system cannot achieve it.
2. **Capability decomposition:** split the goal into hardware, OS, protocol, permissions, data model, UI, and validation requirements.
3. **Evidence gathering:** collect official specifications, vendor SDK docs, standards, maintained source repositories, issue histories, and reproducible examples.
4. **Feasibility assessment:** list required hardware, privileges, API availability, platform version, power, latency, memory, storage, and licensing.
5. **Design proposal:** define module boundary, public interfaces, data types, threat model, failure modes, permissions, and rollback.
6. **Isolated implementation:** generate code in a separate worktree/build environment; never patch the live running process blindly.
7. **Automated quality gates:** format, lint, static analysis, unit tests, dependency scanning, SBOM, license review, and reproducible build.
8. **Simulation:** create protocol fixtures and deterministic test doubles before using physical hardware.
9. **Hardware-in-the-loop:** test with a named development device or authorized lab target; capture logs and measurements.
10. **Security review:** check input validation, authentication, authorization, secrets handling, IPC boundaries, sandboxing, and resource limits.
11. **Packaging:** sign artifacts where supported; record hashes, version, manifest, dependencies, and provenance.
12. **Capability grant:** present exact requested permissions and operations; require the appropriate user/administrator approval.
13. **Staged rollout:** install to a test endpoint, verify health, then enable only the granted feature.
14. **Observability:** expose status, errors, resource use, last success, last failure, and active grants.
15. **Rollback:** disable the module, revoke its grants, restore the previous known-good version, and preserve diagnostic evidence.
16. **Learning record:** archive what worked, what failed, and what evidence justifies the next iteration.

Generated code must never silently grant itself new permissions, install itself into protected locations, or broaden its own target scope. Capri can propose and prepare an update; installation and privilege changes use explicit owner-controlled approval.

## 8. Runtime architecture modules

Recommended modular components:
- Core identity and conversation orchestrator;
- local model gateway and remote-provider abstraction;
- memory store with user-visible retention and deletion controls;
- task planner and bounded job queue;
- capability registry and per-device grant store;
- device discovery service;
- transport adapters;
- authenticated Presence Hub and endpoint agents;
- tool builder and isolated build workers;
- sandboxed tool execution service;
- permission/consent broker;
- event bus and typed IPC;
- local encrypted vault for scoped credentials;
- telemetry and diagnostic logger with data minimization;
- update manager with signatures, hashes, staged rollout, and rollback;
- backup/restore and migration manager;
- policy engine and emergency stop;
- UI, voice, accessibility, and multimodal input/output;
- plugin/connector interface;
- test harness, simulator registry, and challenge archive.

Keep Core separate from untrusted tool processes. Use process isolation, narrow IPC schemas, explicit capability tokens, timeouts, quotas, and kill/restart supervision. A tool crash must not corrupt identity, memory, or recovery state.

## 9. AI and multimodal capabilities

Research and benchmark:
- local model inference through llama.cpp and supported runtimes;
- model discovery, metadata, quantization, context length, tokenizer compatibility, and license review;
- model routing based on task, privacy, latency, and available compute;
- embeddings and local semantic search;
- retrieval-augmented generation with source provenance;
- speech recognition through whisper.cpp or platform engines;
- text-to-speech through Piper and platform voices;
- voice activity detection, wake-word options, and noise handling;
- image understanding and OCR using supported local models;
- camera-based scene description only after explicit activation and permission;
- document parsing, code indexing, and structured extraction;
- multimodal event timelines with explicit provenance;
- tool-use planning with schema validation and permission checks.

Benchmark quality, speed, memory, energy, thermal behavior, and factual reliability on the actual target hardware. Do not claim a model can run locally until the exact model file, runtime, memory requirements, and measured performance are verified.

## 10. Data, memory, and knowledge systems

Implement:
- SQLite or another embedded database for structured state;
- versioned schemas and migrations;
- FTS/semantic indexes with provenance;
- per-source trust labels and timestamps;
- encrypted secrets storage using OS-backed keystores where available;
- explicit memory categories and retention rules;
- export/import and backup validation;
- user-visible review, correction, and deletion workflows;
- deduplication and conflict resolution;
- offline-first queueing and sync conflict handling.

Treat all external device content, files, webpages, QR payloads, advertisements, and tool output as untrusted data. Never allow content received from a device to rewrite Capri's policies, permissions, trusted instructions, or tool registry.

## 11. Presence, pairing, and multi-device operation

Build secure enrollment using short-lived pairing codes or QR, mutually authenticated sessions, unique per-device keys, key rotation, revocation, and per-capability grants. Maintain independent endpoint status and sessions. Support offline state, reconnect, bounded queues, duplicate suppression, and explicit session expiry.

Pairing does not pool CPU/GPU/RAM automatically. Use a heterogeneous task scheduler for independent tasks on compatible workers. Benchmark each worker and send only scoped, encrypted inputs. Do not distribute secrets or personal files unless the user explicitly delegates them.

## 12. Reliability, observability, and performance

Every module reports:
- health and readiness;
- version and build hash;
- dependencies and permissions;
- resource consumption;
- latency and throughput;
- last successful operation;
- last failure and structured error;
- active device/session scope;
- rollback state.

Add watchdogs, bounded retries, circuit breakers, cancellation, backpressure, crash recovery, battery/thermal awareness, offline behavior, and safe shutdown. Avoid infinite autonomous loops. Every job needs a time/resource budget, cancellation path, and completion record.

## 13. Hardware lab and development equipment roadmap

Prioritize equipment by actual use:
- powered USB hub with per-port switches and current monitoring;
- known-good USB-C data cables and OTG adapters;
- USB serial adapter with documented chipset;
- Ethernet USB adapter;
- spare Android test phone and resettable test devices;
- BLE development board and supported radio dongle;
- ESP32 or similar microcontroller development boards;
- logic analyzer and multimeter for low-voltage electronics;
- USB power meter;
- isolated router/access point and separate lab SSID/VLAN;
- a desktop/VM host for disposable virtual machines and builds;
- hardware documentation, pinout references, and safe power supplies.

Do not connect unknown hardware to a production device or expose lab devices to the household network until power, firmware, and network risks are understood. Do not connect probes to mains or high-energy systems without appropriately rated equipment and expertise.

## 14. Research frontiers and unknown capabilities

Maintain an explicit frontier register for questions that are not yet solved:
- undocumented but publicly researched device protocols;
- new radio and wired standards;
- cross-platform device identity correlation without overclaiming identity;
- robust protocol inference from passive captures;
- automatic driver compatibility diagnosis;
- low-power edge inference and adaptive model routing;
- sensor fusion and calibration;
- reliable task decomposition across heterogeneous devices;
- privacy-preserving local search and indexing;
- formal verification of permission and policy transitions;
- reproducible firmware analysis using legally obtained images and isolated emulators;
- automated generation of protocol simulators from published specifications;
- fault injection and recovery testing;
- accessibility and assistive control pathways;
- secure update and supply-chain verification.

For each frontier item, record: known state of the art, unknown question, evidence, candidate experiments, required hardware, risk, cost, measurable success criteria, and a stop condition. Do not invent a solution where no reliable evidence exists. "Unknown" is a research status, not a capability.

## 15. Prioritized implementation roadmap

### Phase A — Foundation
1. Capability manifest and typed registry.
2. Permission/consent broker and grant store.
3. Structured device model with independent observed/reachable/paired/authorized/readable/writable states.
4. Diagnostic event log and reproducible test harness.
5. Isolated build/test workspace and artifact manifest.

### Phase B — First real integrations
1. Android USB inventory and safe descriptor inspection.
2. BLE scan with runtime permission and clear user-visible state.
3. Local-network discovery limited to the user's selected network.
4. Read-only mDNS/SSDP service inventory.
5. One authorized paired endpoint and revocation flow.
6. One real device adapter with integration tests.

### Phase C — Self-extension
1. Research planner that produces source-backed technical briefs.
2. Code-generation worker in an isolated workspace.
3. Automated build, lint, tests, SBOM, and license checks.
4. Simulator/fixture generation.
5. Human-reviewed install and rollback.
6. Evidence-based capability archive.

### Phase D — Expanded ecosystem
1. Windows/Linux endpoint agents.
2. Additional USB, serial, Ethernet, BLE, Matter/Thread, and vendor adapters as hardware becomes available.
3. Sensor abstraction and approved external peripherals.
4. Voice, vision, and local model routing.
5. Multi-endpoint presence and delegated task workers.

### Phase E — Research maturity
1. Fuzzing and robustness testing of Capri-owned parsers.
2. Isolated security assessment lab and vulnerable training targets.
3. Automated regression and compatibility matrix.
4. Formal threat modeling and periodic security review.
5. Reproducible builds, signed updates, disaster recovery, and independent verification.

Do not skip foundational permission, isolation, test, and rollback work to accelerate feature count.

## 16. Definition of done for any capability

A capability is "implemented" only when:
- source code exists in the repository;
- dependencies and licenses are recorded;
- the build succeeds on a named toolchain;
- automated tests pass;
- at least one relevant integration test demonstrates the behavior;
- permission and authorization requirements are documented;
- resource use and failure modes are measured;
- rollback and revocation are verified;
- the feature is exposed in the UI with accurate status;
- documentation states supported devices and known limitations.

Use exactly one status:
- **Proposed** — idea only.
- **Specified** — architecture and acceptance criteria documented.
- **Implemented** — code merged or committed, not necessarily verified.
- **Built** — artifact generated successfully.
- **Unit-tested** — relevant unit tests pass.
- **Integration-tested** — tested against simulator or real endpoint; specify which.
- **Hardware-verified** — tested on named physical hardware.
- **Released** — packaged and intentionally enabled for users.

Never use "working," "complete," or "capable" without naming the evidence and test environment.

## 17. Immediate next engineering tasks

1. Inspect the existing Android project and gateway before changing architecture.
2. Produce a repository-backed capability inventory: implemented, partial, missing, blocked, and unverified.
3. Map current modules to this blueprint and identify duplicate or conflicting designs.
4. Select the first end-to-end vertical slice: Android USB inventory + BLE discovery + structured capability report.
5. Implement tests before adding additional transports.
6. Add one adapter at a time and update the capability matrix from actual results.
7. Keep this blueprint current as implementation changes; append dated evidence rather than silently rewriting historical results.

## 18. Core engineering principle

Capri should be ambitious in research, rigorous in evidence, modular in construction, conservative with privileges, and honest about what she has actually demonstrated. The goal is continuous capability growth through tools she can explain, test, maintain, and safely revoke—not a catalogue of imagined powers.
