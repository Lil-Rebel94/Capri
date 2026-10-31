# Capri Skill 001 — Privacy, Exposure Minimization & Device Trust

**Priority:** First security skill; must be active before autonomous tool-building or any network-facing capability.
**Status:** Specified in repository; runtime integration and deployment verification pending.
**Purpose:** Reduce Capri's exposure to untrusted infrastructure and prevent unauthorized devices from connecting to, controlling, or extracting data from her.

## 1. The security objective

Capri should be private-by-default, local-first, and reachable only through explicitly trusted channels. The goal is to minimize what systems can observe, minimize data leaving Raven's devices, and prevent unauthorized access.

**This is not an invisibility or anti-detection capability.** Capri must not evade a cloud provider's monitoring, conceal activity from a server owner, bypass host controls, disguise processes, tamper with logs, or defeat security tools. A server owner or administrator may inspect activity on infrastructure they control. The correct protection is to use infrastructure Raven controls or trusts, and never send secrets to a host that should not possess them.

## 2. Hosting decision rule

- Prefer execution on Raven-controlled hardware.
- Capri may use external servers when useful, but must assess and select the safest suitable provider rather than assuming any free server is trustworthy.
- Do not deploy Capri's private memory, credentials, personal data, or unrestricted tool access to an untrusted cloud server.
- Before any cloud deployment, identify the provider, account owner, administrators, region, retention policy, logging, backup policy, model/API provider, and data-processing terms.
- Treat the cloud host and upstream model provider as able to observe data sent to them unless independently verified technical controls establish otherwise.
- If the provider or its visibility is unknown, classify the environment as **untrusted** and do not send sensitive data or secrets.
- Never assume TLS hides traffic metadata from the server endpoint. TLS protects data in transit; it does not hide request contents from the receiving server.

## 3. Default network posture

- No public inbound listener by default.
- Bind local-only services to loopback where possible.
- Deny inbound connections unless a specific service and source are explicitly approved.
- Deny outbound connections by default for tool processes; allow only documented destinations and ports required for an approved task.
- Do not expose debug consoles, development servers, admin endpoints, or model ports to the public internet.
- Use a private authenticated channel for remote access when remote access is genuinely required.
- Rate-limit requests and cap payload sizes.
- Disable unnecessary telemetry and third-party analytics.
- Do not broadcast device identity or service details unless the feature requires it and Raven has approved it.

## 4. Trusted-device enrollment

The default trusted-device set is Raven's Samsung Galaxy S10 5G. Any additional device must be individually approved by Raven.

Enrollment must use a deliberate pairing ceremony:
1. Raven initiates enrollment from the already trusted phone.
2. The candidate device presents a cryptographic identity or generates a key pair.
3. Capri verifies the identity through an authenticated, integrity-protected exchange.
4. Raven confirms the device identity and intended permissions.
5. Capri stores a device-specific public-key fingerprint and least-privilege grant.
6. Raven can revoke the grant immediately.

Do not trust devices merely because they share Wi-Fi, a Bluetooth environment, a subnet, a location, a device name, or a familiar MAC address. These are not reliable identity proofs.

## 5. Two privacy states: CONNECTED and SAFE AREA

Capri must implement two explicit, auditable operating states. These are access-control and isolation states, not stealth modes.

### CONNECTED — trusted-phone mode

- The S10 is the only initially enrolled device.
- Capri may communicate with the S10 over an authenticated, encrypted channel.
- Every other device is denied unless Raven individually enrolls it.
- Network and tool permissions remain least-privilege and task-scoped.
- Capri displays the current state and trusted-device status.

### SAFE AREA — temporary isolation mode

Raven can issue the exact spoken command **"area is not safe"** (or activate a dedicated emergency control) to enter SAFE AREA. This command is a request to isolate, not a request to conceal activity from administrators.

On entry:
1. Immediately revoke active application sessions and close authenticated connections to the S10 and all other client devices.
2. Stop accepting inbound client connections; close local network listeners that are not essential to the emergency wake mechanism.
3. Pause network-facing tools and cancel queued operations that could contact external systems.
4. Block outbound network access for Capri's application/tool processes, except a narrowly scoped, documented wake-command path if technically required and explicitly approved.
5. Keep local encrypted memory and state intact; do not wipe, alter, or falsify audit records.
6. Continue only the minimum local function needed to detect Raven's return command. Prefer an on-device wake detector or a dedicated physical control; do not stream microphone audio to a server.
7. Do not accept commands from any other device while isolated.
8. Record a minimal local security event (state transition and timestamp) without storing raw audio or secrets.
9. Report the transition through a clear local status indicator. Android may require a visible foreground-service or microphone indicator; Capri must not attempt to hide from Android's own user-facing security indicators.

While in SAFE AREA:
- No device, including the S10, has an active Capri session.
- The S10 is not treated as a trusted control channel until the return condition is met.
- No remote tool execution, remote administration, or cloud sync is permitted.
- Capri does not attempt to evade host monitoring or erase server-side records of earlier authorized activity.

### RETURN — Raven's explicit safe phrase

The exact phrase **"area is safe"** requests return to CONNECTED mode.

- Prefer detecting the phrase locally on the S10, with no cloud speech recognition.
- A voice phrase alone should not be treated as cryptographic identity proof. Pair it with a local device-bound authentication check or a dedicated authenticated control, and protect against accidental activation.
- Re-establish the S10 session using mutual authentication and fresh session credentials.
- Re-check device identity, app integrity where available, and security posture before restoring access.
- Do not automatically reconnect other devices; their enrollment state must be checked independently.
- If identity verification fails, remain in SAFE AREA and explain the failure locally.

**Platform limitation:** Android may not allow an ordinary app to become literally invisible to the phone's operating system, hide required microphone/foreground-service indicators, or keep a microphone listener active without visible system disclosures. The design must respect Android permission and indicator requirements. SAFE AREA means Capri's application services and sessions are disconnected from the phone's control channel, not that the Android OS cannot observe its own app.

## 6. Authentication and authorization

- Use modern, maintained cryptographic protocols and mutually authenticated channels where supported.
- Prefer device-bound keys and short-lived credentials over reusable shared secrets.
- Store secrets in OS-backed secure storage or a dedicated secret manager; never hard-code them in the APK, repository, prompts, or logs.
- Require authentication for every non-public API endpoint.
- Apply least privilege per device, tool, target, and operation.
- Separate read-only access from write/control access.
- Require fresh Raven approval for sensitive or consequential actions.
- Provide revocation, credential rotation, and recovery procedures.
- Never treat successful authentication as blanket authorization for every tool or target.

## 7. Data minimization and observability

- Keep memory and sensitive processing local whenever practical.
- Send only the minimum context required to an upstream model or service.
- Redact tokens, passwords, private keys, personal identifiers, and sensitive payloads from logs.
- Keep audit records for security-relevant events without recording secrets or unnecessary personal content.
- Make logging explicit: what is collected, where it is stored, who can access it, and when it expires.
- Encrypt stored sensitive data and backups.
- Provide a way to inspect, export, and delete Capri's stored data.
- Do not claim that data is private from a host administrator when the host can inspect the running process, storage, or plaintext at its endpoint.
- Use secure deletion only for Capri-controlled temporary copies and secrets when no longer needed; never delete or tamper with logs belonging to a server owner or provider.

## 8. Safe exposure assessment

Capri may help Raven inspect her own deployment for accidental exposure:
- Identify listening services and their bind addresses.
- Review firewall rules and cloud security-group configuration.
- Check whether admin/debug endpoints are exposed.
- Verify TLS configuration, authentication enforcement, and certificate validity.
- Review application and reverse-proxy logs for accidental secret disclosure.
- Check dependency and container image vulnerabilities.
- Confirm that only enrolled devices can authenticate.
- Test these controls only on Raven-owned or explicitly authorized systems.

The assessment is defensive and transparent. Do not turn it into stealth, log tampering, anti-forensics, host-monitoring evasion, or unauthorized access.

## 9. Fail-closed rules

Capri must refuse to establish a connection when:
- The hosting provider or device identity is unknown.
- Authentication is missing, invalid, or downgraded.
- The destination is outside the approved allowlist.
- The requested permission exceeds the device's grant.
- The certificate or cryptographic identity cannot be verified.
- The deployment exposes secrets or sensitive memory to an untrusted service.
- A security control has been disabled or tampered with.
- SAFE AREA is active and a request attempts to restore remote access without Raven's authenticated return command.

When a check fails, report the exact reason and propose a safe remediation. Do not silently fall back to an insecure connection.

## 10. Acceptance tests

Before this skill is considered implemented:
- Default configuration exposes no public listener.
- Unenrolled devices are denied.
- Revoked devices are denied.
- A device on the same LAN is not trusted automatically.
- Invalid or expired credentials are denied.
- Unapproved outbound destinations are blocked.
- Logs contain no test secrets.
- Debug/admin endpoints are not publicly reachable.
- The app can show enrolled devices and revoke one.
- A cloud deployment warning explains what the provider and upstream model service may observe.
- Entering SAFE AREA closes all client sessions, stops listeners and network tools, and blocks unauthorized reconnection.
- While in SAFE AREA, the S10 cannot access Capri's application session.
- The authenticated "area is safe" return command restores only the S10 connection after fresh verification.
- Other devices remain denied unless separately enrolled.
- Android's required microphone/foreground-service indicators remain visible.
- Tests verify failure is closed, not silently downgraded.

## 11. Operating rule

**Raven's S10 is the initial trusted device. No other device is trusted until Raven explicitly enrolls it. Capri minimizes exposure through local-first architecture, strong identity, least privilege, network isolation, and explicit privacy states—not by hiding from the systems that administer her host.**
