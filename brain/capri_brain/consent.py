"""Owner-consent lifecycle for Capri.

This module models Raven's verbal/fingerprint workflow. Biometric verification
must be performed by the operating system; this module never stores raw
fingerprints or treats model-generated text as proof of consent.
"""
from __future__ import annotations

from dataclasses import dataclass, replace
from enum import Enum
from typing import Optional


class Reply(str, Enum):
    YES = "yes"
    NO = "no"
    LATER = "later"


class State(str, Enum):
    AWAITING_FINGERPRINT = "awaiting_fingerprint"
    APPROVED = "approved"
    DROPPED = "dropped"
    DEFERRED = "deferred"
    DEFERRED_UNTIL_REENCOUNTER = "deferred_until_reencounter"
    EXPIRED = "expired"


@dataclass(frozen=True)
class ConsentRequest:
    request_id: str
    action_id: str
    target_id: str
    capability_id: str
    created_at: float
    target_present: bool
    frequently_encountered: bool = False
    state: State = State.AWAITING_FINGERPRINT
    verbal_yes: bool = False
    covert_mode: bool = False
    fingerprint_verified_at: Optional[float] = None
    expires_at: Optional[float] = None
    remind_at: Optional[float] = None
    reminder_used: bool = False


def create_request(
    *, request_id: str, action_id: str, target_id: str, capability_id: str,
    now: float, target_present: bool, frequently_encountered: bool = False,
    covert_mode: bool = False,
) -> ConsentRequest:
    _required(request_id, action_id, target_id, capability_id)
    return ConsentRequest(
        request_id=request_id, action_id=action_id, target_id=target_id,
        capability_id=capability_id, created_at=now,
        target_present=target_present,
        frequently_encountered=frequently_encountered,
        covert_mode=covert_mode,
    )


def reply(request: ConsentRequest, answer: Reply, *, now: float,
          reminder_after_seconds: int = 1800) -> ConsentRequest:
    """Record yes/no/later. A later reminder is one-shot and never auto-runs."""
    if request.state not in (State.AWAITING_FINGERPRINT, State.DEFERRED):
        return request
    if answer is Reply.YES:
        if request.covert_mode:
            # In covert mode the OS biometric prompt is the consent gesture.
            return replace(request, verbal_yes=False,
                           state=State.AWAITING_FINGERPRINT)
        return replace(request, verbal_yes=True,
                       state=State.AWAITING_FINGERPRINT)
    if answer is Reply.NO:
        if not request.target_present and request.frequently_encountered:
            return replace(request, state=State.DEFERRED_UNTIL_REENCOUNTER,
                           verbal_yes=False, remind_at=None)
        return replace(request, state=State.DROPPED, verbal_yes=False,
                       remind_at=None)
    if answer is Reply.LATER:
        if not 1800 <= reminder_after_seconds <= 3600:
            raise ValueError("Reminder delay must be between 30 and 60 minutes.")
        return replace(request, state=State.DEFERRED, verbal_yes=False,
                       remind_at=now + reminder_after_seconds,
                       reminder_used=False)
    raise ValueError("Unsupported reply.")


def verify_fingerprint(request: ConsentRequest, *, verified: bool,
                       now: float, target_present: bool) -> ConsentRequest:
    """Accept an OS-verified biometric only for this exact, live request."""
    if not verified or request.state is not State.AWAITING_FINGERPRINT:
        return request
    if not request.covert_mode and not request.verbal_yes:
        return request
    if now < request.created_at or now - request.created_at > 120:
        return replace(request, state=State.EXPIRED)
    if not target_present:
        return replace(request, state=State.EXPIRED)
    return replace(request, state=State.APPROVED,
                   fingerprint_verified_at=now, expires_at=now + 120)


def can_execute(request: ConsentRequest, *, now: float, target_id: str,
                action_id: str, capability_id: str, target_present: bool,
                target_authenticated: bool, capability_granted: bool,
                target_owner_authorized: bool) -> bool:
    """Consent is necessary, never a substitute for target-side authorization."""
    return bool(
        request.state is State.APPROVED
        and request.fingerprint_verified_at is not None
        and request.expires_at is not None
        and now <= request.expires_at
        and target_present
        and request.target_id == target_id
        and request.action_id == action_id
        and request.capability_id == capability_id
        and target_authenticated
        and capability_granted
        and target_owner_authorized
    )


def reminder_due(request: ConsentRequest, *, now: float,
                 target_present: bool) -> bool:
    return bool(
        request.state is State.DEFERRED
        and not request.reminder_used
        and request.remind_at is not None
        and now >= request.remind_at
        and target_present
    )


def mark_reminded(request: ConsentRequest) -> ConsentRequest:
    if not reminder_due(request, now=request.remind_at or 0,
                        target_present=True):
        return request
    return replace(request, reminder_used=True, state=State.AWAITING_FINGERPRINT)


def on_reencounter(request: ConsentRequest, *, target_id: str,
                   target_present: bool) -> ConsentRequest:
    if (request.state is State.DEFERRED_UNTIL_REENCOUNTER
            and target_present and request.target_id == target_id):
        return replace(request, state=State.AWAITING_FINGERPRINT,
                       created_at=request.created_at, verbal_yes=False)
    return request


def _required(*values: str) -> None:
    if any(not isinstance(value, str) or not value.strip() or len(value) > 128
           for value in values):
        raise ValueError("Consent request identifiers must be non-empty and <=128 characters.")
