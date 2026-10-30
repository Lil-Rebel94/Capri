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

## Optional playful fingerprint-prompt animation

Capri may offer an optional, user-enabled cheeky avatar animation before the standard biometric prompt. The intended comedic beat is a brief turn-away pose, a glance back over her shoulder, and the line: **“Press here! *giggles*”** The avatar may use an exaggerated cartoon butt-slap sound/gesture as slapstick, without requiring physical contact with the phone or user.

- This is strictly an optional avatar animation and dialogue skin; it does not change authentication logic or grant access.
- The actual fingerprint check must still be performed by Android BiometricPrompt and the device's secure biometric hardware. Capri must never capture, store, export, or reuse fingerprint images/templates.
- The animation must not imitate or claim that the user physically touched Capri, and it must never be required to complete verification.
- Provide a neutral prompt and an easy disable setting; keep the screen's actual biometric touch target clearly identified and accessible.
- Trigger only when the user has enabled playful verification animations and is actively present at the verification screen. Never play unexpectedly during unattended owner discovery or public completion announcements.
- The daily S10 cannot export its enrolled fingerprint template to the spare S10. Raven must enroll a fingerprint on the new body through Android's own settings/biometric enrollment flow.

