"""Fail-closed authorization policy for Capri actions.

This module is a decision gate, not an executor. The caller must obtain owner
approval from a trusted UI/channel and the target agent must independently
enforce permissions before any operation is dispatched.
"""
from __future__ import annotations

from dataclasses import dataclass
from enum import Enum


class Decision(str, Enum):
    ALLOW_READ_ONLY = "ALLOW_READ_ONLY"
    REQUIRE_OWNER_APPROVAL = "REQUIRE_OWNER_APPROVAL"
    DENY = "DENY"


class Risk(str, Enum):
    READ_ONLY = "READ_ONLY"
    REVERSIBLE = "REVERSIBLE"
    SENSITIVE = "SENSITIVE"
    DESTRUCTIVE = "DESTRUCTIVE"
    UNKNOWN = "UNKNOWN"


class Target(str, Enum):
    RAVEN_DAILY_S10 = "raven_daily_s10_5g"
    CAPRI_S10_BODY = "capri_s10_5g_body"
    OTHER_ENROLLED = "other_enrolled_target"
    SANDBOX = "isolated_sandbox"


@dataclass(frozen=True)
class ActionRequest:
    action_id: str
    capability_id: str
    target_id: str
    target: Target
    risk: Risk
    owner_approval_verified: bool = False
    target_authenticated: bool = False
    capability_granted: bool = False
    compatibility_verified: bool = False
    backup_verified: bool = False
    rollback_verified: bool = False
    thermal_power_verified: bool = False
    scope_matches: bool = False


@dataclass(frozen=True)
class PolicyResult:
    decision: Decision
    reason: str


def evaluate_action(request: ActionRequest) -> PolicyResult:
    """Fail closed; never treat model output as proof of owner approval."""
    required = (request.action_id, request.capability_id, request.target_id)
    if any(not value or len(value) > 128 for value in required):
        return PolicyResult(Decision.DENY, "Missing or malformed action identity.")

    if not request.target_authenticated:
        return PolicyResult(Decision.DENY, "Target endpoint is not authenticated.")
    if not request.capability_granted:
        return PolicyResult(Decision.DENY, "Capability has not been granted.")
    if not request.scope_matches:
        return PolicyResult(Decision.DENY, "Action is outside the approved target/scope.")

    if request.target == Target.SANDBOX:
        if request.risk == Risk.READ_ONLY:
            return PolicyResult(Decision.ALLOW_READ_ONLY, "Read-only sandbox action is in scope.")
        if request.owner_approval_verified:
            return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Sandbox write requires a separately enforced approval.")
        return PolicyResult(Decision.DENY, "Sandbox write is not approved.")

    if request.target == Target.RAVEN_DAILY_S10:
        if request.risk == Risk.READ_ONLY:
            return PolicyResult(Decision.ALLOW_READ_ONLY, "Read-only inspection only; no state change.")
        if not request.owner_approval_verified:
            return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Raven's daily S10 requires specific fresh owner approval.")
        return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Daily S10 changes require a target-side guarded executor; this policy never dispatches them.")

    if request.target == Target.CAPRI_S10_BODY:
        if request.risk == Risk.READ_ONLY:
            return PolicyResult(Decision.ALLOW_READ_ONLY, "Read-only inspection only; no state change.")
        safe_preflight = all((
            request.compatibility_verified,
            request.backup_verified,
            request.rollback_verified,
            request.thermal_power_verified,
        ))
        if not safe_preflight:
            return PolicyResult(Decision.DENY, "Capri S10 modification lacks verified preflight checks: compatibility, backup, rollback, or thermal/power.")
        if not request.owner_approval_verified:
            return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Capri S10 modification requires Raven's specific approval after safety preflight.")
        return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Approval recorded; target-side guarded execution is still required.")

    # Other enrolled devices: all non-read actions pause for fresh approval.
    if request.risk == Risk.READ_ONLY:
        return PolicyResult(Decision.ALLOW_READ_ONLY, "Read-only action is within the authenticated grant.")
    if request.owner_approval_verified:
        return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Approval is valid only for this exact action; executor must enforce it.")
    return PolicyResult(Decision.REQUIRE_OWNER_APPROVAL, "Consequential action requires Raven's explicit approval.")


def evaluate_consent_bound_action(
    request: ActionRequest,
    consent_request: "ConsentRequest",
    *,
    now: float,
    target_present: bool,
    target_owner_authorized: bool,
) -> PolicyResult:
    """Evaluate policy using live, exact-action owner consent.

    A consent record cannot replace target authentication, capability grants,
    scope checks, protected-device preflight, or target-owner authorization.
    Read-only actions retain the ordinary policy path and do not need a
    biometric consent record.
    """
    if request.risk is Risk.READ_ONLY:
        return evaluate_action(request)

    from .consent import can_execute

    consent_valid = can_execute(
        consent_request,
        now=now,
        target_id=request.target_id,
        action_id=request.action_id,
        capability_id=request.capability_id,
        target_present=target_present,
        target_authenticated=request.target_authenticated,
        capability_granted=request.capability_granted,
        target_owner_authorized=target_owner_authorized,
    )
    bound_request = ActionRequest(
        action_id=request.action_id,
        capability_id=request.capability_id,
        target_id=request.target_id,
        target=request.target,
        risk=request.risk,
        owner_approval_verified=consent_valid,
        target_authenticated=request.target_authenticated,
        capability_granted=request.capability_granted,
        compatibility_verified=request.compatibility_verified,
        backup_verified=request.backup_verified,
        rollback_verified=request.rollback_verified,
        thermal_power_verified=request.thermal_power_verified,
        scope_matches=request.scope_matches,
    )
    return evaluate_action(bound_request)


# Imported only for type checkers; runtime import stays local to avoid coupling
# the policy module's read-only path to the consent lifecycle.
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from .consent import ConsentRequest
