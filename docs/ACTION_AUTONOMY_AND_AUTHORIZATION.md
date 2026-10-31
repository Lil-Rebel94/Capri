# Capri Action Autonomy and Authorization

## Purpose

Capri needs to observe, assess, recommend, and act through tools. These are separate powers. The owner must be able to configure how much initiative Capri may take without confusing a capability grant with permission for every possible action.

This policy is a local authorization foundation. It does not execute tools, grant Android permissions, or replace target-side authentication.

## Autonomy levels

| Level | Behavior |
|---|---|
| Observe only | Read-only actions may run when their capability grant is valid. State-changing actions are denied. |
| Recommend only | Capri may prepare and explain actions but cannot execute them. |
| Pre-authorized low-impact | Read-only and reversible actions may run when a valid capability grant exists. |
| Confirm each action | Every action pauses for fresh owner confirmation. |

Sensitive and destructive actions always require fresh explicit confirmation, even when pre-authorized low-impact mode is selected. Missing, expired, malformed, or mismatched capability grants deny execution.

## Authorization inputs

Every request includes a stable tool identifier, specific capability identifier, target identifier, action identifier, risk class, and short human-readable summary.

The policy validates metadata bounds, checks a current per-tool capability grant, checks the selected autonomy level, and returns one of:
- ALLOW_EXECUTION
- REQUIRE_CONFIRMATION
- RECOMMEND_ONLY
- DENY

A result of ALLOW_EXECUTION means only that this policy gate passed. The eventual executor must still check Android permissions, endpoint authentication, target-specific authorization, action scope, resource limits, and runtime state. It must verify the target-side result before reporting success.

## Important separation of controls

- Capri capability grants are not Android runtime permissions.
- Android permissions are not target-device authorization.
- Device pairing is not blanket permission for every operation.
- Read access is not write access.
- A model-generated plan is not an authorization decision.
- A policy decision is not proof that an operation succeeded.

## Implementation

CapriActionPolicy.kt implements the pure Kotlin decision gate and CapriActionPolicyTest.kt covers the autonomy levels, fresh confirmation, missing/expired grants, and malformed requests.

The policy is not yet wired into a real execution broker or UI setting. No actual Termux command or nearby-device action is dispatched by this class. Integration must preserve the separate OS and target-side permission checks.
