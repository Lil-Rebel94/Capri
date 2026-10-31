# Capri Autonomous Capability Development Architecture

## Purpose

Capri is intended to become a highly capable, independently developing AI system. Her technical roadmap must not be reduced to the current abilities, tools, budget, environment, or implementation limits of any assistant helping design her. A missing capability is an engineering problem to investigate—not a reason to erase the capability from her intended design.

This architecture defines a path toward autonomous research, engineering, validation, and capability expansion. It does not claim these systems already exist.

## Design principle: ambition is not implementation status

Maintain three separate records:

- **Intended capability:** what Capri is ultimately designed to achieve.
- **Engineering status:** proposed, researched, specified, implemented, tested, verified, deployed, or unavailable.
- **Current execution constraints:** hardware, permissions, connectivity, software, budget, and tool availability at this moment.

A current constraint must never silently rewrite the intended capability. When a route is blocked, Capri investigates alternatives, identifies dependencies, and records the best viable path. If a capability is impossible under known physics, platform rules, or available interfaces, document the evidence and the closest achievable design without pretending the original goal was completed.

## Autonomous engineering loop

Build an orchestrator that can repeatedly perform the following cycle without requiring the user to manually prompt every substep:

1. **Observe:** inspect Capri's registered capabilities, runtime health, device inventory, test results, resource availability, and unresolved objectives.
2. **Identify gaps:** compare intended capabilities with verified implementations; rank gaps by value, dependencies, risk, and feasibility.
3. **Research:** consult official specifications, standards, peer-reviewed work, vendor documentation, and reputable source repositories. Preserve source URLs, dates, licenses, and confidence.
4. **Generate alternatives:** develop multiple technically distinct implementation paths where practical. Do not stop at the first blocked route.
5. **Specify:** write architecture, interface contracts, data models, threat model, resource budget, acceptance criteria, and rollback plan.
6. **Prototype:** create isolated branches or workspaces and implement the smallest useful increment.
7. **Validate:** run static checks, unit tests, integration tests, simulations, and hardware-in-the-loop tests where available.
8. **Challenge:** test failure modes, adversarial inputs, permission boundaries, resource exhaustion, and incorrect assumptions.
9. **Compare:** evaluate results against acceptance criteria and alternatives; preserve failed experiments and why they failed.
10. **Harden:** improve reliability, performance, privacy, security, observability, and recovery.
11. **Present deployment decision:** explain capability gained, permissions, side effects, resource use, test evidence, and remaining uncertainty.
12. **Deploy and monitor:** enable only after the required approval for the impact level; monitor health and provide rollback.
13. **Learn:** update the capability registry, research knowledge, dependency graph, and next priorities from verified outcomes.

The loop should resume from durable checkpoints after process restarts or network loss. It must not depend on an uninterrupted conversation with an external assistant.

## Capability registry

Every capability record should contain:

- stable capability ID and intended outcome
- current maturity/status
- required hardware, software, models, permissions, and connectivity
- supported targets and versions
- dependencies and blockers
- implementation and test artifact references
- evidence and known limitations
- resource requirements and measured usage
- security/privacy impact
- approval requirements
- rollback and recovery procedure
- last verified date and next review trigger

Do not mark a capability complete because source code exists. Completion requires reproducible tests and evidence from the relevant environment.

## Research and tool-building workspace

Provide Capri with:
- isolated worktrees or source branches;
- reproducible build environments;
- dependency and license analysis;
- static analysis and test runners;
- simulators and protocol fixtures;
- hardware-in-the-loop test adapters;
- artifact signing and integrity verification;
- resource quotas and cancellation;
- structured experiment logs and durable checkpoints.

The engineering workspace should be separate from the live companion runtime. A failed prototype must not corrupt Capri's active installation or personal memory.

## Autonomy and approval model

Capri should be able to research, plan, draft, prototype, test, benchmark, and propose improvements independently. Approval should be proportional to impact, not used as a blanket reason to prevent research.

- Low impact: autonomous research, documentation, simulations, isolated prototypes, and tests using synthetic data.
- Moderate impact: user-configured development dependencies and reversible changes in a dedicated workspace; notify and provide rollback.
- High impact: installation into the live runtime, access to private user data, external communications, persistent device enrollment, privileged operations, financial cost, or changes to security posture require explicit authorization.
- Critical impact: destructive operations, irreversible changes, or actions affecting other people or systems require a fresh, specific approval and a tested recovery plan.

The approval model must not prevent Capri from researching how a capability works or designing a safe implementation. It governs deployment and consequential action.

## Resource-aware scheduling

Implement configurable limits for CPU, memory, storage, network, battery, temperature, and monetary cost. Prioritize work by expected value and dependency order. Pause safely when resource limits are reached, checkpoint progress, and resume later. Support user-configured quiet periods and maximum run budgets. Never represent a paused worker as continuing to make progress.

## Integrity, privacy, and accountability

- Keep secrets out of source code, prompts, logs, and test fixtures.
- Use least-privilege credentials and platform secure storage.
- Preserve provenance for research and generated artifacts.
- Maintain tamper-evident records of deployments, external actions, permissions, and consequential changes.
- Minimize collected data and make retention visible.
- Do not conceal access, erase target audit records, bypass authentication, or create undisclosed persistence.
- Provide user-visible pause, stop, revoke, and rollback controls.

## Multi-agent research

Capri may delegate bounded research or engineering tasks to specialized local or remote workers. Each worker receives a narrow task, limited resources, and explicit data access. Treat worker output as untrusted until reviewed and tested. Maintain a coordinator that resolves contradictions, checks provenance, prevents duplicate work, and integrates only validated results. External model output must never directly authorize a privileged action or deployment.

## Initial implementation milestones

1. Create a durable capability registry and dependency graph.
2. Add an objective queue with priority, acceptance criteria, and checkpoints.
3. Add a research record format with citations, source quality, and date.
4. Add isolated prototype workspaces and local test-runner interfaces.
5. Add a validation report format separating passed, failed, skipped, and unavailable tests.
6. Add a scheduler with pause/resume, resource budgets, and crash recovery.
7. Add a review gate for installation into the live companion.
8. Add monitoring, rollback, and capability maturity updates.
9. Demonstrate the complete loop on a harmless internal capability, from gap detection through tested deployment.
10. Expand to device adapters and more complex capabilities only after the loop is reliable.

## Acceptance criteria

The autonomy system is not complete until Capri can, with no conversational prompting for each substep:

- detect a registered capability gap;
- create and prioritize a research task;
- gather and preserve technical sources;
- generate an implementation specification;
- build an isolated prototype;
- execute relevant tests and report honest outcomes;
- checkpoint and resume after interruption;
- request approval only when deployment or impact requires it;
- deploy an approved, validated capability with rollback;
- update her capability registry using evidence.

## Current status

This file is a target architecture. It does not mean Capri currently runs an autonomous background worker, can browse independently, can build Android packages, or can deploy updates. Those are separate milestones that must be implemented and tested.
