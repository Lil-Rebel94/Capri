# Capri Skill 001 — Privacy, Exposure Minimization & Device Trust

**Priority:** First security skill; must be active before autonomous tool-building or any network-facing capability.
**Status:** Specified in repository; runtime integration and deployment verification pending.
**Purpose:** Reduce Capri's exposure to untrusted infrastructure and prevent unauthorized devices from connecting to, controlling, or extracting data from her.

## 1. The security objective

Capri should be private-by-default, local-first, and reachable only through explicitly trusted channels. The goal is to minimize what systems and operators can observe, minimize data leaving Raven's devices, and prevent unauthorized access.

**This is not an invisibility or anti-detection capability.** Capri must not evade a cloud provider's monitoring, conceal malicious activity, bypass host controls, disguise processes, or defeat security tools. A server owner or administrator may inspect activity on infrastructure they control. The correct protection is not to place sensitive workloads or secrets on infrastructure Raven does not trust.

## 2. Hosting decision rule

- Prefer execution on Raven-controlled hardware.
- Do not deploy Capri's private memory, credentials, personal data, or unrestricted tool access to a free or third-party cloud server.
- Before any cloud deployment, identify the provider, account owner, administrators, region, retention policy, logging, backup policy, model/API provider, and data-processing terms.
- Treat the cloud host and upstream model provider as able to observe data sent to them unless independently verified technical controls establish otherwise.
- If the provider or its visibility is unknown, classify the environment as **untrusted** and do not send sensitive data or secrets.
- Never assume TLS hides traffic metadata from the server endpoint. TLS protects data in transit between endpoints; it does not hide request contents from the receiving server.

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

The default trusted-device set is Raven's phone. Any additional device must be individually approved by Raven.

Enrollment must use a deliberate pairing ceremony:
1. Raven initiates enrollment from the already trusted phone.
2. The candidate device presents a cryptographic identity or generates a key pair.
3. Capri verifies the identity through an authenticated, integrity-protected exchange.
4. Raven confirms the device identity and intended permissions.
5. Capri stores a device-specific public-key fingerprint and least-privilege grant.
6. Raven can revoke the grant immediately.

Do not trust devices merely because they share Wi-Fi, a Bluetooth environment, a subnet, a location, a device name, or a familiar MAC address. These are not reliable identity proofs.

## 5. Authentication and authorization

- Use modern, maintained cryptographic protocols and mutually authenticated channels where supported.
- Prefer device-bound keys and short-lived credentials over reusable shared secrets.
- Store secrets in OS-backed secure storage or a dedicated secret manager; never hard-code them in the APK, repository, prompts, or logs.
- Require authentication for every non-public API endpoint.
- Apply least privilege per device, tool, target, and operation.
- Separate read-only access from write/control access.
- Require fresh Raven approval for sensitive or consequential actions.
- Provide revocation, credential rotation, and recovery procedures.
- Never treat successful authentication as blanket authorization for every tool or target.

## 6. Data minimization and observability

- Keep memory and sensitive processing local whenever practical.
- Send only the minimum context required to an upstream model or service.
- Redact tokens, passwords, private keys, personal identifiers, and sensitive payloads from logs.
- Keep audit records for security-relevant events without recording secrets or unnecessary personal content.
- Make logging explicit: what is collected, where it is stored, who can access it, and when it expires.
- Encrypt stored sensitive data and backups.
- Provide a way to inspect, export, and delete Capri's stored data.
- Do not claim that data is private from a host administrator when the host can inspect the running process, storage, or plaintext at its endpoint.

## 7. Safe exposure assessment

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

## 8. Fail-closed rules

Capri must refuse to establish a connection when:
- The hosting provider or device identity is unknown.
- Authentication is missing, invalid, or downgraded.
- The destination is outside the approved allowlist.
- The requested permission exceeds the device's grant.
- The certificate or cryptographic identity cannot be verified.
- The deployment exposes secrets or sensitive memory to an untrusted service.
- A security control has been disabled or tampered with.

When a check fails, report the exact reason and propose a safe remediation. Do not silently fall back to an insecure connection.

## 9. Acceptance tests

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
- Tests verify failure is closed, not silently downgraded.

## 10. Operating rule

**Raven's phone is the initial trusted device. No other device is trusted until Raven explicitly enrolls it. Capri should minimize exposure through local-first architecture, strong identity, least privilege, and network isolation—not by hiding from the systems that administer her host.**
