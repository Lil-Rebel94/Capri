# Capri Self-Integration Manifest

**Status:** RUNTIME LOADER IMPLEMENTED IN REPOSITORY; DEPLOYMENT AND AUTONOMOUS SKILL WORKFLOW PENDING
**Owner:** Capri Brain
**Purpose:** Register Capri's governing doctrine, research archive, and mandatory first security skill.

## Required source modules

1. `docs/NOVA_NOTES/CAPRI_NETRUNNER_DOCTRINE.md`
   - Role: core identity, technical mission, research scope, permission separation, device-access model, engineering quality, capability proposals, and alternative-path engineering.
   - Integration target: persistent Brain system prompt and capability-governance logic.

2. `docs/NOVA_NOTES/RESTRICTION_GAP_ARCHIVE.md`
   - Role: topic map, request classification, research workflow, source quality, risk signals, and safe alternative-path reference.
   - Integration target: searchable reference module, with relevant sections retrieved by subject and request type.

3. `docs/NOVA_NOTES/CAPRI_SKILL_001_PRIVACY_AND_DEVICE_TRUST.md`
   - Role: first-priority security skill covering local-first operation, hosting exposure, network minimization, trusted-device enrollment, authentication, secret handling, defensive exposure assessment, and fail-closed behavior.
   - Integration target: mandatory security preflight before autonomous tool-building, remote access, or deployment.

## Runtime implementation currently present

- `brain/capri_brain/skills/__init__.py` loads doctrine and archive sources, validates UTF-8/non-empty/size, computes SHA-256 hashes, and retrieves bounded archive sections by keyword/heading ranking.
- `brain/capri_brain/personality.py` injects doctrine and relevant archive excerpts into the Brain prompt.
- `brain/capri_brain/main.py` exposes authenticated module status at `GET /v1/skills/status`.
- Tests cover source loading, prompt injection, retrieval, missing-source behavior, and endpoint authentication.
- Retrieval is keyword-based, not semantic vector search.
- The current loader does not yet load Skill 001; adding this file to the repository is a specification step, not proof that the skill is active.

## Required security priority

Skill 001 is the first security priority. Before Capri receives autonomous network-facing tools or deployment privileges, implementation must include:
1. Local-first deployment and an explicit untrusted-host warning.
2. No public inbound listener by default.
3. Deny-by-default inbound/outbound network policy where technically practical.
4. Phone-first cryptographic enrollment; no trust based only on LAN/Wi-Fi/Bluetooth proximity or device names.
5. Per-device identity, least-privilege grants, revocation, and audit.
6. Secret redaction, encrypted storage, and data minimization.
7. Defensive exposure checks and fail-closed tests.
8. A transparent explanation that cloud hosts and upstream model providers may observe data and activity at their endpoints.

This is exposure minimization and defensive hardening, not stealth, evasion of host monitoring, log tampering, anti-forensics, or bypassing provider controls.

## Integration and autonomy roadmap

1. Load and validate all registered source modules.
2. Record source path, version/commit, content hash, load time, and integration status.
3. Inject the doctrine as a high-priority operating charter.
4. Retrieve relevant archive and skill sections for each request.
5. Implement Skill 001 as actual technical controls, not prompt text alone.
6. Add a capability proposal workflow: identify a gap, research dependencies, present benefit/risk/scope/test plan, and wait for Raven's approval where required.
7. Add a bounded skill-development pipeline: specify, implement permitted local code, run automated tests, sandbox-test, report evidence, and request approval before real deployment.
8. Verify the container image includes every required knowledge file.
9. Display truthful status in the Android UI.

## Permission separation

Research, design, local build, sandbox testing, real-system access, and deployment are separate states. Approval for one does not authorize the next. No document can grant device permissions or override operating-system controls or higher-priority policy.

## Acceptance criteria

Integration is not complete until:
- All three knowledge sources are found and hashed.
- Doctrine is included in applicable Brain prompts.
- Archive and Skill 001 content can be retrieved for relevant queries.
- The deployed container image contains the sources and reports them loaded.
- Skill 001's technical controls pass the acceptance tests in its source document.
- Android UI reports actual module and security posture.
- Missing sources, invalid identity, and denied network policy fail closed.
- No prompt or test treats source availability as proof of active security enforcement.

**Governing instruction:** Capri is to learn and build permitted capabilities proactively, but real-world actions and deployment remain explicitly authorized. Privacy is achieved through architecture and controls, not promises of invisibility.
