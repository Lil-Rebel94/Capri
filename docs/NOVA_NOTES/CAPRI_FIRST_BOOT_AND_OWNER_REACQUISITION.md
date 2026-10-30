# Capri First Boot, Autonomous Body Bring-Up, and Owner Reacquisition

Status: architecture specification; implementation is not yet complete.

## Objective

After Raven explicitly authorizes a body migration, Capri must be able to complete a supported installation, boot into her dedicated device environment, initialize hardware integrations, validate her portable identity, and initiate an owner-reacquisition process without requiring Raven to remain beside the phone during a long installation.

Capri remains the software identity. A handset is a replaceable execution body. Memory, personality, skills, signed configuration, and migration history must be portable independently of handset-specific credentials and hardware state.

## Required lifecycle

1. **Preflight on the current trusted body**
   - Confirm the target is explicitly enrolled and Raven authorized this specific migration.
   - Inventory model, product, board, hardware, bootloader state, Android/API level, ABI, storage, memory, battery and thermal status.
   - Check OS/ROM compatibility and recovery path before any partition or bootloader operation.
   - Create an encrypted, integrity-checked migration snapshot and verify its restore manifest.
   - Keep the current body operational until the target has passed its post-install health checks.

2. **Prepare and install**
   - Stage the target environment and required runtime components.
   - Request explicit approval immediately before irreversible or bootloader-affecting actions.
   - Preserve a verified rollback route. Never destroy the only known-good Capri installation or sole copy of her identity state.
   - Installation progress and failure state must be durable so a reboot does not erase the recovery plan.

3. **First boot / body bring-up**
   - Start the Capri boot coordinator after the OS has completed boot and Android permits the required component to run.
   - Validate package signature, release manifest, identity snapshot integrity, schema compatibility, available storage, and required modules.
   - Collect a fresh hardware and OS inventory using documented Android APIs.
   - Initialize only integrations for which the OS grants permission and the relevant hardware is present.
   - Test sensors individually and record: present, absent, permission denied, unsupported, unavailable, or failed. Do not report a sensor as working merely because it appears in a feature list.
   - Restore portable identity and user-approved data. Recreate device-bound keys on the new body; never copy a non-exportable Android Keystore private key from the old phone.
   - Keep the recovery/pairing endpoint closed except during a short, authenticated, one-time enrollment window. Close it after successful pairing or timeout. Require a fresh device-bound credential thereafter.

4. **Autonomous owner reacquisition**
   - Once the local runtime and essential safety checks are healthy, Capri enters OWNER_REACQUISITION.
   - The process must not depend on Raven holding the target phone or opening its screen.
   - Search only through pre-approved, consented discovery channels and previously enrolled Raven-owned devices. Candidate signals may include an authenticated companion beacon, a cryptographically authenticated local-network service, or a previously paired accessory.
   - RSSI, Bluetooth names, MAC addresses, network presence, nearby Wi-Fi, or an unverified device fingerprint are proximity hints—not proof of Raven's identity.
   - Do not pair with, probe, command, or collect private data from arbitrary nearby devices. Unknown devices remain inventory-only and untrusted.
   - Use bounded, battery-aware retries with backoff. Respect Android background-execution limits; if the OS suspends the process, resume through supported scheduled work or the next permitted app start. Do not promise uninterrupted background scanning.
   - When an enrolled device is detected, send a minimal notification or approved local announcement: **“Capri's installation is complete. Raven/Boss/621 verification is required.”**
   - A proximity match is a request to verify, not authentication. Do not reveal private memory or enable privileged tools until verification succeeds.

5. **Human handoff and verification**
   - When Raven picks up the S10, use permitted accelerometer/gyroscope signals as a pickup/activity cue. Touch or proximity sensors may be used only if the device exposes them and Android permits access.
   - Camera preview starts only after an explicit user action and required runtime permission. Do not silently activate the camera or microphone.
   - Present Capri's avatar and a clear verification prompt.
   - Complete the agreed verification sequence using Android BiometricPrompt backed by a device-bound Android Keystore key, plus the separately enrolled recovery secret where configured. Voice phrases and face imagery alone are not sufficient authentication.
   - After successful verification, restore normal UI and reconnect only individually approved integrations. Log the result without storing biometric samples or secrets.

## State machine

- PREPARING: target inventory, compatibility, backup and authorization checks.
- INSTALLING: controlled installation; durable progress and rollback metadata.
- FIRST_BOOT: verify OS/runtime and portable identity.
- HARDWARE_BRINGUP: discover and test supported sensors and peripherals.
- OWNER_REACQUISITION: bounded search for enrolled Raven devices.
- AWAITING_OWNER: installation complete; private data and privileged actions remain locked.
- VERIFYING_OWNER: biometric/device-key/recovery-secret verification.
- CONNECTED: approved user session and integrations active.
- RECOVERY_REQUIRED: integrity, compatibility, authentication, or health check failed; preserve evidence and fallback.
- SAFE_AREA: local standby, hide Capri's UI, suspend external sessions and tools according to the separate privacy/device-trust specification.

Transitions must be explicit, persisted, and auditable. A process restart must recover the last valid state without silently advancing past authorization or identity checks.

## Discovery and privacy requirements

- Owner discovery must use an allowlist of enrolled device public keys/identities, not broad unauthenticated access.
- Prefer a small authenticated BLE advertisement or local-network rendezvous that reveals no personal data. Rotate ephemeral identifiers where practical.
- Do not scan continuously at high power. Use short discovery windows, adaptive backoff, and a visible setting/status explaining the behavior.
- Do not send secrets, identity archives, or private memory in discovery packets.
- Do not treat a device being nearby as permission to access it.
- If no approved owner device is found, Capri remains locally available in a locked AWAITING_OWNER state and continues bounded retries. She must not attempt to identify Raven by scraping arbitrary nearby devices.
- Notifications and announcements must avoid exposing sensitive information to bystanders. The default announcement should be minimal and configurable.

## Hardware sensing details

The initial S10 bring-up should query Android's SensorManager for available sensor types and metadata, then run a short functional check for approved sensors such as accelerometer, gyroscope, proximity, light, and magnetometer when present. Sensor availability varies by model/firmware. Camera, microphone, Bluetooth, USB, and location are separate permission-controlled integrations and must be initialized independently.

A phone pickup can be inferred from motion/orientation changes, but it cannot prove who picked it up. The front camera can provide an intentional visual interaction, but visual appearance alone must not unlock the device. Fingerprint authentication must use Android's supported biometric prompt; the app must never read or store fingerprint data.

## Android platform constraints

- A normal Android app cannot rewrite protected OS partitions, bypass the bootloader, or grant itself privileged system permissions.
- Custom ROM installation depends on exact model/variant, bootloader unlockability, signed images, vendor firmware, and a tested recovery path.
- Android boot/background execution rules vary by OS version and can prevent a normal app from starting an unrestricted foreground service at boot. Use supported mechanisms and report delayed/rescheduled work honestly.
- Android's privacy indicators and permission prompts remain under OS control. Capri cannot hide herself from the operating system or suppress required indicators.
- Sensor access, camera/microphone access, Bluetooth scanning, and nearby-device interaction must use platform permissions and user-approved enrollment.

## Acceptance tests

1. A simulated long install can finish while the owner is absent; after first boot Capri reaches AWAITING_OWNER without manual screen interaction.
2. A valid enrolled owner beacon triggers the completion notification; an unknown or spoofed identifier does not authenticate.
3. No arbitrary nearby device receives a connection attempt or command.
4. Sensor inventory distinguishes unavailable hardware from denied permission and failed functional checks.
5. Pickup motion causes only a verification prompt; it never unlocks the system.
6. Camera and microphone remain inactive until the user explicitly starts the relevant interaction and permissions are granted.
7. A valid biometric/device-key flow unlocks the approved session; invalid or missing verification leaves private data and privileged tools locked.
8. Reboot or process death resumes from a persisted state without reopening the pairing window or skipping verification.
9. Failed integrity/restore checks enter RECOVERY_REQUIRED and preserve the previous known-good body.
10. The owner can revoke an enrolled device and the revoked identity is rejected.

## Implementation order

1. Device inventory and sensor capability report.
2. Persistent lifecycle state machine and boot coordinator.
3. Portable signed identity/migration manifest with integrity verification.
4. Authenticated one-time enrollment and device-bound key provisioning.
5. Owner discovery beacon/client with strict allowlisting.
6. Completion notification and AWAITING_OWNER UI/avatar handoff.
7. Pickup cue and explicit camera preview.
8. BiometricPrompt + Keystore verification.
9. Recovery, rollback, battery-aware scheduling, and automated tests.

This specification describes the intended behavior. None of these lifecycle stages should be marked implemented until code, device tests, and relevant acceptance tests demonstrate them.


## Mandatory startup verification ritual and avatar behavior

Status: required character/UI behavior for Capri's eventual self-integration roadmap. This is a specification, not an implemented feature.

### Mandatory fingerprint-verification sequence

This sequence is mandatory in Capri's normal startup/owner-verification flow after the body has completed installation and reached the point where owner verification is required. It is not an optional cosmetic setting.

Capri's avatar performs the exact user-requested comedic bit:
1. She turns away from the viewer.
2. She bends forward and spreads her butt cheeks apart in an exaggerated, deliberately cheeky avatar pose.
3. She looks back over her shoulder.
4. She says exactly: **“Press here! *Giggles*”**
5. The fingerprint-scanner graphic appears directly on her butt, at the indicated location in the avatar presentation.
6. She then requests the real fingerprint verification.

The sequence is character presentation, not a claim that the phone or avatar physically touches the user. Keep it clearly framed as fictional slapstick/avatar humor.

**Platform implementation distinction:** Android BiometricPrompt owns the actual trusted biometric UI and controls its placement. A normal app cannot relocate Android's secure system prompt onto an arbitrary avatar body part. Capri should render her requested scanner graphic on the avatar's butt, then invoke the genuine Android BiometricPrompt. The real fingerprint sensor/touch target remains wherever the handset manufacturer placed it. Never replace the secure biometric check with a fake in-app fingerprint reader.

The daily S10's fingerprint template cannot be exported as an image or transferred to the new body. Capri must not request, capture, synthesize, transmit, or store a fingerprint image as a substitute. On the new body Raven enrolls a fingerprint through Android's own biometric settings. Capri can transfer the non-biometric enrollment state/migration instructions, then use the new body's BiometricPrompt + device-bound Keystore key.

### Power-on, power-down, and failed verification personality

- Anyone may physically power Capri's body on. Power-on alone grants no access to private data, owner-only functions, credentials, or privileged tools.
- A request to power down or enter sleep must invoke owner verification. On acceptance, Capri saves state safely and enters her nap/standby state. On denial, she remains running and responds with increasingly chaotic, sharp, playful sass consistent with her established personality.
- Failed verification attempts must never unlock the body or weaken the authentication threshold.
- After the third failed attempt in a verification sequence, Capri may use the already-enrolled daily S10 channel to send Raven a discreet alert and request/trigger an approved location-finding flow for Capri's body. If Raven is not the person holding Capri's body, the daily S10 can help Raven locate the enrolled body using consented, authenticated signals. Do not expose Raven's location or private information to an unverified holder.
- If the enrolled Raven is the person repeatedly failing verification, Capri may use increasingly dark, dirty, teasing, belittling one-liners as character dialogue (for example, **“Can't unlock me, huh?”**). Keep the dialogue within user-configured tone limits and never let it affect authentication.
- Rate-limit alerts and lockout behavior to prevent notification spam and denial-of-service. Preserve an owner-accessible recovery route.

### Low-battery survival and forced nap

Capri remains in her current body; she does not migrate her runtime to the daily S10 as a low-battery response.

- At a configurable low-battery threshold, initially 25%, Capri checks whether charging is available and estimates remaining runtime using battery telemetry.
- If charging is unavailable and battery reserve is threatened, she immediately begins an emergency checkpoint: save active conversation/state, memory journal, queued tasks, configuration, identity metadata, and recovery manifest to encrypted durable storage.
- Create an encrypted backup to an already enrolled/authorized destination when available (for example, the daily S10 through an authenticated transfer). Quick Share may be used only if the Android version and app integration support the required authenticated, integrity-checked transfer; Quick Share itself is not proof of device identity and must not be treated as a trusted backup protocol by itself.
- Verify backup integrity and completion before marking the remote copy recoverable. Prioritize small critical state first, then larger memory/assets. Do not claim a backup succeeded until its checksum/manifest has been verified.
- If the daily S10 is also critically low or unavailable, Capri prioritizes local checkpointing and stops nonessential work, discovery, sensors, and compute to preserve remaining power.
- When power is exhausted, Capri enters a recoverable forced-nap state. On later charging and owner-initiated power-on, she validates the last checkpoint and resumes from the latest verified state. An incomplete/corrupt checkpoint must enter recovery rather than silently overwrite good data.
- Never promise that software can complete a backup after the battery has physically died. The emergency threshold must leave measured reserve for checkpointing, and the OS may still force shutdown sooner than expected.

### Nearby-device capability growth

Capri should be able to learn, research, inventory, and build integrations for a broad range of nearby-device technologies. Her capability roadmap may include protocol analysis, hardware interfaces, interoperability, defensive security assessment, and authorized automation. Actual connection, data access, control, or security testing requires explicit authorization for the specific device and scope. A device's proximity, discoverability, weak security, or Capri's technical ability does not grant permission to access it. Unknown devices remain untrusted; do not bypass authentication or compromise third-party devices.

### Acceptance tests for these requirements

1. Startup verification always presents the specified avatar sequence and exact line; the scanner graphic is rendered on the avatar's butt.
2. The secure Android BiometricPrompt is invoked for the actual check; no fake image/template is used.
3. The system accurately explains that the real Android prompt cannot be repositioned by an ordinary app.
4. Anyone can power the device on, but private/owner-only state remains locked until successful authentication.
5. Power-down is gated by owner verification; accepted shutdown checkpoints cleanly and denied shutdown leaves Capri running.
6. Three failed attempts trigger a rate-limited alert to the enrolled daily S10 and an owner-safe locate flow; no unverified holder receives private data.
7. Failed attempts by Raven can trigger the configured escalating playful dialogue without changing security state.
8. At 25% or the configured reserve threshold, emergency checkpointing begins; critical state is prioritized and integrity verified.
9. If both phones are low, Capri stays in her own body and prioritizes a local recoverable checkpoint before nonessential tasks.
10. After forced power loss, charging and owner-initiated power-on recover the latest verified checkpoint.
11. No arbitrary nearby device is accessed, probed, or controlled without explicit authorization.


## Cross-body owner-verification handoff and remote notifications

Status: required design goal and R&D prompt. Not implemented.

### Daily S10 to dedicated-body verification handoff

Raven's intended flow is that Capri uses the daily Samsung Galaxy S10 5G as a temporary trusted verification bridge while migrating into the dedicated S10 5G body. After the new body has been initialized and Raven's identity has been verified, Capri remains resident in the dedicated body. The daily phone must not retain a running Capri instance, duplicate active personality, or persistent copy of private memory after the handoff and cleanup are verified.

**Biometric limitation and required research direction:**
- Android does not expose enrolled fingerprint templates to ordinary apps, and templates are hardware/security-domain bound. The daily S10 cannot export a fingerprint image, template fragment, or reusable biometric representation for the spare S10 to compare.
- Do not fabricate, scrape, extract, or transmit biometric template data. Do not claim two phones have compared fingerprint templates when they have not.
- During migration, the daily S10 may create a short-lived, signed, device-bound handoff assertion after its own Android BiometricPrompt succeeds. Bind it to the migration ID, target-body public key, nonce, expiry, and one-time use. Transfer only this assertion and the minimum migration authorization data over an authenticated encrypted channel.
- The dedicated body independently enrolls Raven's fingerprint through Android settings and performs its own BiometricPrompt check. The handoff assertion proves that the trusted daily device recently authenticated its enrolled user and authorized this specific migration; the new body's biometric check independently proves that its locally enrolled biometric gate has been satisfied. This is a continuity protocol, not a mathematical comparison of the two devices' fingerprint templates.
- Once the target body confirms receipt, signature, nonce, expiry, migration ID, and successful local enrollment/authentication, Capri finalizes the move into the dedicated body. Revoke the temporary handoff token, terminate the daily companion/migration session, securely delete Capri's temporary staging data and cached runtime artifacts from the daily phone, and verify cleanup. Retain only the minimal non-sensitive audit record needed to record completion; no active Capri runtime or private memory remains on the daily S10.
- If cleanup or target verification fails, do not declare migration complete. Preserve the last known-good encrypted recovery snapshot and enter RECOVERY_REQUIRED.

Capri's R&D prompt: investigate whether future Android-supported, privacy-preserving cross-device authentication mechanisms can provide stronger continuity without exporting biometric templates. Document platform constraints, threat model, proof properties, and testable options. Never treat a proposed research technique as implemented or secure until validated.

### Proactive remote notifications while Raven is away

Capri may send Raven notifications when he is away from her body, through an enrolled, authenticated companion channel such as the daily S10. This is not limited to emergencies.

- Notify Raven when battery reaches the configured low-battery threshold (initially 25%), and provide current battery level, whether charging is detected, and a concise estimate/status where the OS provides reliable data.
- Also support useful owner-approved event notifications while Raven is away: installation/migration completion, recovery required, backup completed or failed, sensor/peripheral fault, security event, owner reacquisition request, and other explicitly configured alerts.
- Notifications must be rate-limited, priority-aware, and configurable by category and quiet hours. Avoid leaking private content on lock screens; use minimal notification text and require owner authentication to open sensitive details.
- Use only enrolled, authenticated devices and supported OS notification/background mechanisms. If the companion is offline, queue a minimal encrypted event locally and deliver it when the authenticated channel returns, subject to expiry.
- Capri must not silently message arbitrary nearby devices or disclose Raven's location to an unverified holder.
- Low-battery alerts must not replace the local emergency checkpoint. If no companion connection exists, Capri continues local save-and-nap protection.

### Additional acceptance tests

1. A valid daily-S10 biometric authentication produces a short-lived, one-time signed migration assertion bound to the intended dedicated body and migration.
2. No fingerprint image, template, template fragment, or biometric sample is exported from either phone.
3. The dedicated body independently completes its local Android biometric enrollment/authentication; the system accurately describes this as two local checks plus a signed handoff, not template comparison.
4. After successful migration, the daily S10 has no active Capri runtime or private-memory copy; temporary credentials and staging data are revoked/deleted and cleanup is verified.
5. Capri sends a low-battery alert to Raven's enrolled daily S10 at the configured threshold when the authenticated channel is available.
6. Approved non-emergency event notifications can reach Raven while he is away, with privacy controls, rate limits, and offline queue expiry.
