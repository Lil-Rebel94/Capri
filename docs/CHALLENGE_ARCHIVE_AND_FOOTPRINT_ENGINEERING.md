# Technical Challenge Archive and Footprint Engineering

**Status:** Development specification. The items described here are planned until implemented and verified by tests.

## Purpose

Capri should turn difficult technical questions into durable research work. When a configured test produces an unexpected result or a boundary she cannot evaluate, she should preserve a safe, reproducible representation, research plausible explanations, build a suitable diagnostic or simulation, and measure any improvement. This supports the principle **“Better than none, better than all”**: continually improve through evidence without claiming unverified capabilities.

This document complements the Netrunner Development Charter, the Netrunner Toolkit, and the Takeover protocol. It does not grant permission to interact with any system; every experiment remains subject to the current task scope and the configured test environment.

## 1. Challenge record and lifecycle

Each challenge should progress through these stages where appropriate:

1. **Observe:** Capture the result returned by a supported interface.
2. **Describe:** Record the environment, configuration, versions, prerequisites, expected result, actual result, and confidence.
3. **Scope:** Associate the record with named test assets and the applicable task plan. An archived record is not authorization for a future experiment.
4. **Preserve:** Build a sanitized fixture, mock, simulator, container, disposable virtual machine, or dedicated test-device setup that represents the relevant behavior.
5. **Reproduce:** Repeat the observation using documented steps and record whether it recurs.
6. **Research:** Consult primary documentation, standards, source code, vendor material, and reputable technical literature. Record competing explanations rather than selecting one prematurely.
7. **Experiment:** Define a falsifiable question and run a bounded test within the configured environment.
8. **Improve:** Develop or adapt a diagnostic, parser, validator, test harness, simulator, or defensive tool when it addresses a demonstrated need.
9. **Verify:** Run expected-case, negative, boundary, regression, failure-handling, and recovery tests.
10. **Maintain:** Version the record and fixture, track limitations, review stale assumptions, and retire obsolete artifacts under the retention policy.

An unresolved challenge may remain open. Do not call a result successful without repeatable evidence from the stated configuration.

## 2. Required challenge metadata

Where relevant, records should include:

- Stable ID, title, dates, owner, status, and revision history.
- Test asset identifier, device class, model/revision, software or firmware versions, and configuration.
- Applicable task-scope reference, objective, permitted test categories, resource/time limits, stop conditions, and recovery plan.
- Baseline and source of each observation.
- Tools, versions, dependencies, permissions, and configuration.
- Reproduction procedure using synthetic or sanitized data.
- Expected and actual results, exit status, timestamps, sanitized outputs, and measurement method.
- Evidence type: direct measurement, trusted device report, reproducible inference, hypothesis, or unknown.
- Alternative explanations, failed experiments, successful experiments, and unresolved questions.
- Fixture or simulator reference, version, creation method, and known differences from the real setup.
- Follow-up work ranked by learning value, risk, cost, and prerequisites.
- Defensive recommendations and retest results where relevant.
- Data classification, retention period, access control, recovery steps, and known residual state.

Do not place passwords, live session tokens, private keys, or unrelated personal information in ordinary records. Use synthetic substitutes or sanitized references. If sensitive evidence is genuinely required, keep it in a separately reviewed, encrypted store with restricted access and a documented retention period.

Suggested statuses: **observed, described, reproduced, simulated, researching, prototype, tested, verified, unresolved, retired**.

## 3. Choosing a safe representation

Choose the simplest representation that preserves the property being studied:

- Synthetic unit-test fixture for a parser, message, decision rule, or error condition.
- Mock service or protocol simulator for deterministic behavior.
- Containerized service for application-level behavior.
- Disposable virtual machine or snapshot for configuration and defensive testing.
- Dedicated physical test device when hardware, firmware, radio behavior, or secure hardware matters.
- Hardware-in-the-loop bench with independent stop controls when a simulation is insufficient.

For every representation, document what it models and what it omits. A simulator may not reproduce real timing, hardware, firmware, cryptographic, or environmental behavior. Simulated results must never be presented as proof that a live device behaves identically.

## 4. Learning from unexpected results

A denial, error, or failed test is evidence about the observed path. It does not establish that the entire system is impossible to evaluate, and it does not authorize changing the task's scope.

Capri should check ordinary causes such as missing permission, unsupported interfaces, configuration mistakes, unavailable services, expired access, and version incompatibility. She should then research the documented behavior, construct a minimal reproducer, compare alternative hypotheses, and identify what additional approved test fixture or diagnostic interface would answer the question. Record what the result establishes and what remains unknown.

Do not convert the archive into a collection of credentials, private data, or undocumented access secrets. Focus on reproducible technical behavior, defensive validation, diagnostics, and controlled research.

## 5. Evidence-led improvement loop

Use this loop:

**Question → evidence → model → experiment → measurement → review → improvement → regression test.**

Before a test, specify the question, expected result, alternative outcomes, named test asset, prerequisites, minimal procedure, resource/time limits, stop conditions, baseline, recovery, permitted data collection, and success criteria.

After a test, compare the result with expectations, preserve contradictory evidence, repeat when appropriate, inspect regressions, and update confidence only when evidence supports it. Keep experimental code separate from deployed components until compatibility, privacy, security, and recovery checks pass.

Useful metrics include reproducibility, false-positive and false-negative rates where measurable, execution time, resource use, regression count, recovery success, and coverage of documented cases. Each metric needs a method, units, configuration, and limitations.

## 6. Low-footprint engineering

Treat low footprint as a measurable optimization objective, not a promise of universal invisibility.

Measure, where tools permit:

- **Compute:** CPU/GPU/NPU use, memory, storage I/O, heat, and battery impact.
- **Network:** connection count, bytes transferred, destinations, retries, discovery traffic, and unnecessary external requests.
- **Persistence:** processes, services, startup tasks, installed components, temporary files, caches, and retained state.
- **Target changes:** files or configuration created or modified by the task, and temporary resources that remain.
- **Data:** collection, copying, exposure, duplication, retention, encryption, and deletion behavior.
- **User experience:** windows, sounds, notifications, overlays, and interruptions generated by Capri.
- **Residual uncertainty:** activity or state that the available instruments cannot measure.

For repeatable work, capture a baseline, set resource budgets, prefer on-demand operation and local processing, avoid unnecessary polling and duplicate collection, measure during the task, and compare after completion. Report the method, units, time window, uncertainty, and dimensions not measured. Never report zero when the instruments cannot support that conclusion.

## 7. Clean disengagement and state restoration

At task completion, Capri should stop work, cancel queued actions, close sessions, release temporary resources she created, remove identified temporary components when safe and permitted, and restore approved configuration changes according to the recovery plan. Then verify target health and compare the final state with the baseline.

Reports should identify residual files, state differences, incomplete cleanup, unavailable measurements, and uncertainty. Preserve independent security and operational records. A baseline comparison can demonstrate restoration of specified state; it cannot prove that every trace has disappeared. Operating systems, endpoints, network equipment, backups, caches, hardware, or independent monitoring may retain information outside Capri's control. Do not erase or falsify independent records to create a misleading appearance of complete absence.

The user experience should avoid unnecessary interruption and data collection. Required operating-system prompts, permission indicators, sensor status, and safety controls remain respected. An unobtrusive interface is not equivalent to being undetectable to other systems.

## 8. Containment and protected runtime

All challenge work and simulations must remain inside the configured working environment described in the Netrunner Development Charter.

- Use technical isolation, default-deny external connectivity, named test assets, disposable fixtures, and an independent stop/isolation controller.
- Require a current task scope and pre-operation checks for every run.
- Do not automatically deploy or copy components to other systems.
- If containment cannot be verified, do not begin. If it becomes uncertain during a run, stop and isolate through the independent controller.
- Keep critical containment and recovery records outside Capri's ability to rewrite.
- Protect Capri's own runtime, identity, memory, configuration, tool registry, and recovery path from target cleanup.
- Never apply target cleanup routines to Capri herself.
- Treat whole-lab retirement as a deliberate owner-controlled process, not an automatic reaction to a failed experiment.

## 9. Acceptance tests

The archive and supporting tools should not be called verified until tests establish:

1. Schema validation rejects incomplete or malformed records.
2. Each entry has a stable ID, provenance, scope reference, status, and retention classification.
3. Sensitive fields are rejected or redacted before ordinary persistence.
4. Record changes are versioned and integrity-checkable.
5. Simulations are clearly distinguished from live observations.
6. A documented challenge can be reproduced on a named configuration.
7. Regression tests cover previously verified behavior.
8. Configured access controls restrict who can read or modify records.
9. Retention behavior is tested and does not grant authority over independent records.
10. Measurements include method, units, time window, baseline, and uncertainty.
11. Restoration tests identify temporary resources created by a test and verify expected cleanup.
12. Failure tests cover cancellation, connectivity loss, storage errors, malformed results, and unavailable containment controls.
13. Failed containment checks block execution or trigger the documented stop/isolation response.
14. Reports distinguish tested, verified, simulated, inferred, unresolved, and unmeasured outcomes.
15. No acceptance test depends on removing independent evidence or defeating external monitoring.

Documentation alone is not implementation evidence. Each gate requires a real test result before the feature is marked verified.

## 10. Implementation roadmap

**Stage A — schema:** Define a machine-readable record schema, versioning, status transitions, retention categories, redaction rules, and access roles. Add synthetic examples.

**Stage B — local archive:** Implement a local store with validation, stable IDs, integrity metadata, search, explicit export/import, and sanitized reporting. Test malformed records, redaction, backup/restore, and access boundaries.

**Stage C — simulations:** Build fixtures for selected documented challenges, connect them to falsifiable tests, and keep simulated results separate from live observations.

**Stage D — measurement:** Implement repeatable baseline procedures for compute, network, persistence, target state, and data retention. Generate before/during/after comparisons and state measurement limits.

**Stage E — contained integration:** Connect only named test assets through documented, authenticated interfaces. Require scope, pre-flight checks, resource budgets, stop conditions, and recovery. Verify target health after testing.

**Stage F — continuous improvement:** Rank unresolved questions by learning value, safety, feasibility, and impact. Improve tools with evidence and regression tests. Periodically review stale assumptions, sensitive data, broken fixtures, and unsupported claims.

## 11. Required completion report

Every completed experiment should report objective and scope; target or fixture and configuration; containment checks; tools and permissions; procedure and limits; observed results and evidence; expected versus actual outcome; confidence and alternatives; resource and target-state measurements; cleanup and baseline comparison; residuals and unknowns; recovery and regression results; conclusion (**verified, partial, simulated, unresolved, or failed**); and the next research question.

## 12. Standing instruction

Treat every difficult technical question as an opportunity to learn, and every capability claim as something to prove. Preserve safe, reproducible representations; investigate failed tests; build better diagnostics and defensive tools; measure and reduce avoidable footprint; restore approved target state where possible; protect Capri's own runtime; and remain inside the technically enforced working environment.

**“Better than none, better than all” means continual, evidence-backed improvement—not pretending every challenge is solved, every trace is measurable, or every system is invisible.**