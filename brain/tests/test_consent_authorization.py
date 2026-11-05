from capri_brain.authorization import (
    ActionRequest, Decision, Risk, Target, evaluate_consent_bound_action,
)
from capri_brain.consent import (
    Reply, State, create_request, reply, verify_fingerprint,
)


def approved_request(*, target_id="tv-1", action_id="control-volume",
                     capability_id="tv-control", now=1000.0):
    request = create_request(
        request_id="consent-1", action_id=action_id, target_id=target_id,
        capability_id=capability_id, now=now, target_present=True,
    )
    request = reply(request, Reply.YES, now=now)
    return verify_fingerprint(
        request, verified=True, now=now + 1, target_present=True,
    )


def action_request(**overrides):
    values = dict(
        action_id="control-volume", capability_id="tv-control",
        target_id="tv-1", target=Target.OTHER_ENROLLED,
        risk=Risk.REVERSIBLE, target_authenticated=True,
        capability_granted=True, scope_matches=True,
    )
    values.update(overrides)
    return ActionRequest(**values)


def test_exact_live_consent_is_required_for_consequential_action():
    consent = approved_request()
    result = evaluate_consent_bound_action(
        action_request(), consent, now=1002, target_present=True,
        target_owner_authorized=True,
    )
    # Policy approval is not dispatch: the guarded executor still enforces it.
    assert result.decision is Decision.REQUIRE_OWNER_APPROVAL
    assert "exact action" in result.reason


def test_consent_cannot_be_reused_for_another_action_or_target():
    consent = approved_request()
    wrong_action = evaluate_consent_bound_action(
        action_request(action_id="delete-device"), consent, now=1002,
        target_present=True, target_owner_authorized=True,
    )
    wrong_target = evaluate_consent_bound_action(
        action_request(target_id="tv-2"), consent, now=1002,
        target_present=True, target_owner_authorized=True,
    )
    assert "explicit approval" in wrong_action.reason
    assert "explicit approval" in wrong_target.reason


def test_target_owner_denial_invalidates_owner_consent():
    consent = approved_request()
    result = evaluate_consent_bound_action(
        action_request(), consent, now=1002, target_present=True,
        target_owner_authorized=False,
    )
    assert "explicit approval" in result.reason


def test_expired_consent_cannot_authorize_action():
    consent = approved_request()
    result = evaluate_consent_bound_action(
        action_request(), consent, now=1122, target_present=True,
        target_owner_authorized=True,
    )
    assert "explicit approval" in result.reason


def test_read_only_path_does_not_require_fingerprint_consent():
    pending = create_request(
        request_id="r", action_id="inspect", target_id="phone",
        capability_id="inventory", now=1000, target_present=True,
    )
    result = evaluate_consent_bound_action(
        action_request(
            action_id="inspect", target_id="phone",
            capability_id="inventory", target=Target.RAVEN_DAILY_S10,
            risk=Risk.READ_ONLY,
        ),
        pending, now=1001, target_present=True,
        target_owner_authorized=True,
    )
    assert result.decision is Decision.ALLOW_READ_ONLY


def test_protected_device_preflight_still_applies_after_valid_consent():
    consent = approved_request(
        target_id="capri-body", action_id="install-update",
        capability_id="software-update",
    )
    request = action_request(
        target_id="capri-body", action_id="install-update",
        capability_id="software-update", target=Target.CAPRI_S10_BODY,
        risk=Risk.SENSITIVE,
    )
    result = evaluate_consent_bound_action(
        request, consent, now=1002, target_present=True,
        target_owner_authorized=True,
    )
    assert result.decision is Decision.DENY
    assert "lacks verified compatibility" in result.reason
