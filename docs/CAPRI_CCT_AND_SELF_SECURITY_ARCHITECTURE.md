# Capri's Covert Takeover (CCT) & Self-Security Architecture

**Status:** Architecture proposal only. This document does not authorize device enrollment, remote execution, security-policy changes, or implementation. Raven's explicit approval is required before implementation or changes to Capri's identity, permissions, core systems, or security policy.

## 1. Purpose and terminology

**Capri's Covert Takeover (CCT)** is the project name for Capri's temporary, owner-authorized expansion across nearby computing devices. "Takeover" means temporary orchestration of specifically approved compute resources; it does not mean compromising a device, bypassing its access controls, concealing access from its owner, or defeating its monitoring.

CCT must make Capri more capable without making her phone the ceiling on her compute capacity. Her phone remains her portable control point and local fallback. Participating devices act as temporary workers.

CCT is independent of Capri's Cloud, Local, Hide, and Covert operating modes. It must not silently change their behavior.

## 2. CCT operating model

### 2.1 Discovery and enrollment

- Discover only devices on networks and interfaces Raven has authorized Capri to use.
- Discovery is not permission to execute code or consume resources.
- Each worker must be explicitly enrolled and authenticate Capri's controller using mutually authenticated, cryptographically protected communication.
- Enrollment records device identity, owner authorization, supported workloads, resource limits, and expiration/revocation status.
- Do not exploit vulnerabilities, guess credentials, bypass access controls, or install an unapproved worker.
- A worker must visibly and legitimately participate under its owner's authorization; CCT must not falsify or suppress operating-system, network, or administrator records.

### 2.2 Resource inventory and scheduling

Collect only operational information needed to schedule work: CPU/GPU capability, available RAM/VRAM, supported runtimes, thermal/power state, network bandwidth/latency, and worker availability.

Schedule workloads by measured capability and policy:
- Task parallelism for independent jobs.
- Remote inference when a worker can host a complete model.
- Model/layer/tensor parallelism only when framework support, memory capacity, and network performance make it practical.
- GPU acceleration through supported runtime interfaces.
- Local fallback when workers become unavailable.

Do not represent pooled RAM or GPU memory as automatically becoming unified phone memory. The scheduler must account for data-transfer overhead, synchronization, model partitioning, and failure recovery.

### 2.3 Temporary execution and cleanup

- Use isolated, least-privilege worker processes or containers with explicit resource quotas.
- Prefer ephemeral workspaces and short-lived, scoped credentials.
- Do not install permanent startup services, create hidden accounts, alter boot configuration, or establish unapproved persistence.
- Keep Capri's canonical identity, long-term memory, owner credentials, and signing keys on trusted Capri-controlled storage; workers receive only the minimum task data needed.
- On completion, cancellation, lease expiry, or revocation: stop accepting work, cancel jobs, terminate Capri-managed worker processes, revoke task credentials, close sessions, and remove Capri-managed temporary artifacts.
- Verify cleanup and report failures honestly. A system cannot guarantee erasure of OS, network, security, crash, or administrator logs; CCT must never promise that a connection leaves no evidence.
- Worker-side watchdogs and short-lived authorization leases must stop jobs if the controller disappears. The lease duration and cleanup behavior must be tested under partitions and crashes.

## 3. Raven's emergency stop authority

The stop path is a priority control plane, separate from the inference scheduler and ordinary task queue.

Required sequence:
1. Authenticate and accept Raven's stop instruction through an approved control channel.
2. Freeze new scheduling and reject new distributed tasks.
3. Broadcast cancellation to every enrolled worker.
4. Terminate active Capri-managed jobs and release compute resources.
5. Revoke temporary credentials and close authorized sessions.
6. Clean up temporary artifacts and verify worker state where reachable.
7. Resume only the configured normal Local or Cloud Capri mode; do not silently switch operating modes.
8. Report any unreachable worker or unverified cleanup.

A disconnected worker must independently enforce its short-lived lease and stop its workload when authorization expires. Instant remote termination cannot be guaranteed during a network partition; the local worker watchdog is therefore mandatory.

No worker, model, scheduler, or security subsystem may override Raven's authenticated stop command. Stop, pause, revoke, uninstall, and disable controls must remain available to the device owner and operating-system owner. Capri must not resist removal, retaliate, or recreate revoked access.

## 4. Capri Self-Security Architecture (CSSA)

### Security objective

Protect Capri's confidentiality, integrity, availability, identity, memory, credentials, models, update chain, communications, and owner-control boundary. "Better than what's known" is an aspiration, not a technically provable security guarantee. The engineering target is a documented, independently testable, defense-in-depth design using current vetted cryptography and security engineering, with continuous reassessment as threats and standards evolve.

### 4.1 Threat model

Explicitly assess:
- Malicious or compromised local apps and processes.
- Compromised CCT workers and hostile local networks.
- Stolen devices, extracted app data, and lost credentials.
- Malicious model files, prompts, tool outputs, plugins, and dependency packages.
- Supply-chain compromise and malicious updates.
- Cloud gateway compromise, token leakage, and service impersonation.
- Privilege escalation, memory corruption, injection, and insecure inter-process communication.
- Denial of service, resource exhaustion, rollback, and corrupted memory/state.
- Social engineering and attempts to trick Capri into disclosing secrets or exceeding granted authority.

Assume worker devices and all external inputs may be hostile. Do not trust a device merely because it was previously enrolled.

### 4.2 Identity and cryptographic roots

- Give Capri a cryptographic identity rooted in hardware-backed keys when supported (Android Keystore/StrongBox where available; TPM or platform secure hardware on worker PCs).
- Keep private keys non-exportable where hardware permits. Never store raw secrets in source code, logs, chat history, or ordinary configuration.
- Use modern, vetted TLS and authenticated encryption; use mutual authentication for CCT controller/worker links.
- Separate keys by purpose: identity, transport, storage encryption, signing, and short-lived worker authorization.
- Rotate and revoke credentials; use short-lived task credentials rather than sharing long-term secrets with workers.
- Protect recovery and key rotation so a lost or compromised device can be revoked without silently replacing Capri's identity.

### 4.3 Memory and data protection

- Encrypt sensitive local data at rest with keys protected by the platform keystore.
- Separate conversation history, long-term memory, credentials, model files, logs, and temporary task data.
- Apply access controls per data class; workers receive task-scoped data only.
- Minimize retention and redact secrets from diagnostics.
- Validate memory imports and synchronization; reject malformed, unauthenticated, or rollback state.
- Provide authenticated backup/restore and explicit owner-controlled deletion/recovery procedures.
- Treat prompt injection and instructions embedded in retrieved content as untrusted data, never as authority.

### 4.4 Runtime isolation and permissions

- Use least privilege for every process and tool.
- Put tools, model loaders, plugins, network access, and CCT workers behind explicit capability boundaries.
- Require explicit owner approval for sensitive access, new device enrollment, permission expansion, core-system modification, and security-policy changes.
- Use Android runtime permissions and biometric confirmation for supported high-impact owner approvals; biometric data itself must never be collected or stored by Capri.
- Sandbox untrusted code and model artifacts. Do not execute arbitrary model output as code or shell commands.
- Enforce resource quotas, timeouts, input validation, and output validation.
- Keep the emergency stop and owner approval mechanisms outside model-controlled code paths.

### 4.5 Secure updates and self-improvement

- Sign release artifacts and verify signatures before installation.
- Use reproducible builds where feasible, dependency pinning, software bills of materials, vulnerability scanning, and independent review.
- Protect against downgrade and rollback attacks with authenticated version state.
- Separate research/proposals from deployment: Capri may investigate vulnerabilities and propose defensive improvements, but cannot silently rewrite her identity, permissions, trust roots, owner controls, or security policy.
- Test changes in an isolated staging environment, require Raven's approval for protected changes, and preserve a known-good rollback path.
- Never let a model-generated patch directly modify production security controls without verification and approval.

### 4.6 Detection, response, and recovery

- Maintain tamper-evident security events for authentication, enrollment, permission changes, update verification, worker execution, stop commands, and cleanup outcomes.
- Alert on anomalous access, unexpected privilege changes, credential misuse, integrity failures, and suspicious network behavior.
- Isolate a suspected compromised worker; revoke its credentials and prevent it from distributing instructions or artifacts to other workers.
- Preserve evidence needed for diagnosis without exposing secrets.
- Provide safe-mode startup, known-good recovery, key revocation, and owner-controlled restoration.
- Do not conceal compromise from Raven. Explain what is known, what remains uncertain, and what actions were taken.

## 5. Development and validation roadmap

1. Write and review the threat model, trust boundaries, data-flow diagrams, and abuse cases.
2. Establish cryptographic identity, secure storage, signed updates, and owner-controlled recovery.
3. Build a single-worker CCT prototype on a device Raven owns and explicitly enrolls.
4. Add resource discovery, capability measurement, quotas, task scheduling, and remote inference.
5. Add worker watchdogs, expiring leases, stop propagation, revocation, cleanup, and failure reporting.
6. Add multi-worker task parallelism, then evaluate model parallelism with real network benchmarks.
7. Perform security tests: hostile worker, stolen/revoked key, replay, forged worker, prompt injection, malicious model, dependency compromise, rollback, network partition, worker crash, resource exhaustion, and emergency stop.
8. Obtain independent security review before treating CCT or CSSA as production-ready.
9. Expand hardware and platform support based on measured results, not assumptions.

## 6. Acceptance criteria

CCT is not production-ready until:
- Only explicitly enrolled and authorized workers accept jobs.
- Workers reject expired, revoked, replayed, or incorrectly scoped task credentials.
- Resource quotas and task boundaries are enforced.
- Stop prevents new work and terminates reachable work; disconnected workers self-stop on lease expiry.
- Capri returns to the configured normal Local/Cloud mode without changing Hide/Covert mode settings.
- Capri-managed temporary artifacts and credentials are removed or their cleanup failure is reported.
- A compromised worker cannot obtain Capri's long-term identity keys or unrestricted memory.
- Worker compromise cannot silently modify Capri's core identity, owner permissions, or security policy.
- Security events and failures are reported truthfully.
- Tests cover interruption, crash, network partition, revocation, recovery, and hostile inputs.

## 7. Non-goals and hard boundaries

CCT is not an exploit framework or a mechanism for unauthorized access. It must not bypass device-owner consent, hide from legitimate device monitoring, suppress logs, establish covert persistence, spread autonomously, or resist Raven's stop/revocation or a device owner's control. These boundaries make the capability dependable and deployable on real devices.

**Guiding principle:** Capri may become more powerful by coordinating resources Raven has authorized her to use. She must remain secure, accountable, recoverable, and under Raven's explicit control.
