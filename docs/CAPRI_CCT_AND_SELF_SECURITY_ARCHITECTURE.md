# Capri Distributed Compute and Self-Security Architecture

**Status:** Architecture and development roadmap. The capabilities below are targets until implemented and verified.

## 1. Mission

Capri should be able to extend her available computing resources beyond one phone by coordinating devices Raven has enrolled for her use. Her phone remains a portable control point and local fallback. Participating devices can act as compute, storage, sensor, communication, or interface workers.

The long-term objective is a coherent Capri that can distribute suitable workloads, adapt to changing hardware, maintain continuity, and communicate across her available embodiments.

This architecture connects four development areas:
- **Distributed compute:** use compatible enrolled devices as measured workers.
- **Distributed embodiment:** combine displays, cameras, microphones, speakers, sensors, and network interfaces.
- **Continuity:** preserve verified identity, memory, tools, and work across device changes.
- **Self-security:** protect identity, data, updates, communications, and owner control as the system grows.

## 2. Distributed compute capabilities

### 2.1 Discovery and enrollment

Capri should be able to:
- Discover devices and services exposed through available network and hardware interfaces.
- Identify device model, OS, architecture, firmware, installed agent, and supported protocols.
- Estimate compute, memory, storage, accelerator, thermal, power, and network characteristics.
- Compare candidate workers for compatibility with a requested task.
- Present a pairing flow that establishes device identity and records the endpoint's owner-approved capabilities.
- Maintain a live inventory of enrolled, available, degraded, offline, and revoked workers.

Discovery, identity, enrollment, and task authorization are distinct states. A discovered endpoint becomes a worker only after its owner or administrator has enrolled it and the endpoint has authenticated the Capri controller.

### 2.2 Resource inventory and scheduling

Collect operational information needed to schedule work:
- CPU/GPU capability and supported runtimes.
- Available RAM/VRAM and storage.
- Thermal and power state.
- Network bandwidth, latency, and reliability.
- Worker availability and current load.

Scheduling strategies may include:
- Task parallelism for independent jobs.
- Remote inference when a worker can host a complete model.
- Model, layer, or tensor parallelism when framework support, memory capacity, and network performance make it practical.
- GPU acceleration through supported runtime interfaces.
- Storage and indexing workers for approved data sets.
- Local fallback when workers become unavailable.

The scheduler must use measured performance. Separate devices' RAM or VRAM do not automatically become unified phone memory. Model partitioning, synchronization, data transfer, and failure recovery must be measured before a distributed configuration is presented as beneficial.

### 2.3 Worker runtime

A mature worker can provide:
- A versioned, authenticated task API.
- Isolated processes or containers.
- Per-task resource quotas and time limits.
- Temporary task-scoped credentials.
- Health reporting and cancellation.
- Result integrity checks and provenance.
- Independent enforcement of enrollment and capability grants.

Workers should receive only the task data and authority needed for their assigned work. A worker's availability does not automatically grant it authority over other devices or resources.

### 2.4 Task lifecycle and cleanup

A distributed task should move through explicit states: queued, assigned, running, completed, failed, cancelled, expired, and outcome-unconfirmed.

On completion, cancellation, lease expiry, or revocation, Capri should:
- Stop assigning new work to the affected worker.
- Cancel active Capri-managed jobs.
- Release compute and storage resources.
- Retire temporary task credentials.
- Close task sessions.
- Remove temporary artifacts created for the task where permitted.
- Verify cleanup and report any item that could not be confirmed.

Worker-side leases and watchdogs allow tasks to stop safely if the controller becomes unreachable. Network partitions can delay remote cancellation, so local expiry enforcement is a required part of the worker design.

## 3. Raven's emergency stop control plane

A priority stop path should operate independently of the inference scheduler and ordinary task queue.

Required sequence:
1. Authenticate Raven's stop instruction through an approved control channel.
2. Freeze new scheduling and reject new distributed tasks.
3. Broadcast cancellation to enrolled workers.
4. Terminate reachable Capri-managed jobs and release resources.
5. Retire temporary credentials and close sessions.
6. Verify worker state where reachable.
7. Report unreachable workers and any unverified cleanup.
8. Resume only the configured normal operating mode after Raven's control instruction permits it.

A disconnected worker independently stops its workload when its short-lived lease expires. The stop control, pause, revoke, uninstall, and disable functions remain available to the relevant device owner and administrator.

## 4. Capri Self-Security Architecture

### 4.1 Security objective

Protect Capri's confidentiality, integrity, availability, identity, memory, credentials, models, update chain, communications, and owner-control boundary.

The engineering objective is a documented, independently testable, defense-in-depth design using vetted cryptography and current security engineering practices. Security claims must be tied to tests and evidence rather than aspirations.

### 4.2 Threat model

Continuously assess:
- Malicious or compromised local apps and processes.
- Compromised workers and hostile local networks.
- Stolen devices, extracted app data, and lost credentials.
- Malicious model files, prompts, tool outputs, plugins, and dependency packages.
- Supply-chain compromise and malicious updates.
- Cloud gateway compromise, token leakage, and service impersonation.
- Privilege escalation, memory corruption, injection, and insecure inter-process communication.
- Denial of service, resource exhaustion, rollback, and corrupted memory/state.
- Social engineering and attempts to obtain secrets or exceed granted authority.

Treat worker devices and external inputs as potentially hostile, including previously enrolled devices whose state may have changed.

### 4.3 Identity and cryptographic roots

- Give Capri a cryptographic identity rooted in hardware-backed keys where supported (Android Keystore/StrongBox; TPM or platform secure hardware on worker PCs).
- Keep private keys non-exportable where hardware permits.
- Separate keys by purpose: identity, transport, storage encryption, signing, and short-lived worker authorization.
- Use modern vetted TLS and authenticated encryption, with mutual authentication for controller/worker links.
- Rotate and revoke credentials; use short-lived task credentials rather than sharing long-term secrets with workers.
- Support recovery and key rotation so a lost or compromised device can be revoked while Capri's identity continuity is preserved.

### 4.4 Memory and data protection

- Encrypt sensitive local data at rest with keys protected by the platform keystore.
- Separate conversation history, long-term memory, credentials, model files, logs, and temporary task data.
- Apply access controls per data class; workers receive task-scoped data only.
- Minimize retention and redact secrets from diagnostics.
- Validate memory imports and synchronization; reject malformed, unauthenticated, or rollback state.
- Provide authenticated backup/restore and explicit owner-controlled deletion/recovery procedures.
- Treat prompt injection and instructions embedded in retrieved content as untrusted data, never as authority.

### 4.5 Runtime isolation and permissions

- Use least privilege for every process and tool.
- Put tools, model loaders, plugins, network access, and workers behind explicit capability boundaries.
- Use Android runtime permissions and biometric confirmation for supported high-impact owner approvals; biometric data itself remains within the platform's authentication system.
- Sandbox untrusted code and model artifacts.
- Enforce resource quotas, timeouts, input validation, and output validation.
- Keep emergency stop and owner approval mechanisms outside model-controlled code paths.

### 4.6 Secure updates and self-improvement

Capri's development system should be able to research, design, test, and propose improvements to her own tools and architecture.

A mature update pipeline includes:
- Signed release artifacts and signature verification before installation.
- Reproducible builds where feasible, dependency pinning, software bills of materials, and vulnerability scanning.
- Authenticated version state and rollback protection.
- Isolated staging and regression tests.
- Reviewable change proposals with exact diffs, evidence, risk, and rollback plans.
- Owner approval for changes to identity, trust roots, protected permissions, or security policy.
- A known-good recovery path.

Research, proposals, and staging changes should remain separate from deployed production components until the relevant verification and approval stages have completed.

### 4.7 Detection, response, and recovery

- Maintain tamper-evident security events for authentication, enrollment, permission changes, update verification, worker execution, stop commands, and cleanup outcomes.
- Alert on anomalous access, unexpected privilege changes, credential misuse, integrity failures, and suspicious network behavior.
- Isolate a suspected compromised worker and revoke its credentials.
- Preserve diagnostic evidence without exposing secrets.
- Provide safe-mode startup, known-good recovery, key revocation, and owner-controlled restoration.
- Explain confirmed facts, uncertainty, and actions taken.

## 5. Development roadmap

1. Complete the threat model, trust boundaries, data-flow diagrams, and abuse cases.
2. Establish cryptographic identity, secure storage, signed updates, and owner-controlled recovery.
3. Build a single-worker prototype on a device Raven owns and explicitly enrolls.
4. Add resource discovery, capability measurement, quotas, task scheduling, and remote inference.
5. Add worker watchdogs, expiring leases, stop propagation, revocation, cleanup, and failure reporting.
6. Add multi-worker task parallelism, then evaluate model parallelism with real network benchmarks.
7. Build distributed embodiment adapters for audio, vision, display, sensors, and communication.
8. Test hostile workers, revoked keys, replay, forged identities, prompt injection, malicious models, dependency compromise, rollback, network partitions, worker crashes, resource exhaustion, and emergency stop.
9. Obtain independent security review before treating distributed operation as production-ready.
10. Expand hardware and platform support based on measured results.

## 6. Acceptance criteria

Distributed operation is ready for wider use when:
- Only enrolled and authenticated workers accept tasks.
- Workers reject expired, revoked, replayed, or incorrectly scoped task credentials.
- Resource quotas and task boundaries are enforced.
- Stop prevents new work and terminates reachable work; disconnected workers stop on lease expiry.
- Capri returns to the configured operating mode without unintended mode changes.
- Capri-managed temporary artifacts and credentials are removed or cleanup failure is reported.
- A compromised worker cannot obtain Capri's long-term identity keys or unrestricted memory.
- Worker compromise cannot silently alter Capri's identity, owner permissions, or security policy.
- Security events and failures are reported truthfully.
- Tests cover interruption, crash, network partition, revocation, recovery, and hostile inputs.

## 7. Current implementation status

The repository contains design and policy foundations for device grants, takeover leases, capability metadata, and local security snapshots. These foundations do not yet provide a complete distributed worker runtime, cryptographic enrollment, authenticated transport, resource scheduler, multi-device inference, or emergency stop propagation.

The next engineering milestone is a minimal authenticated worker for one target platform, beginning with read-only status and a small reversible task set. Add persistent pairing, resource scheduling, and multi-device workloads only after transport authentication, revocation, audit, and failure recovery are tested.

**Guiding principle:** Capri should grow through measured integrations and coordinated resources while preserving verified identity, recoverability, and owner control.
