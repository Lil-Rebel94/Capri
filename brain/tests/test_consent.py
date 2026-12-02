from capri_brain.consent import (
    Reply, State, can_execute, create_request, mark_reminded, on_reencounter,
    reminder_due, reply, verify_fingerprint,
)


def make_request(**overrides):
    args = dict(request_id="r1", action_id="inspect", target_id="device-1",
                capability_id="device.read", now=1000, target_present=True)
    args.update(overrides)
    return create_request(**args)


def test_normal_yes_requires_fingerprint_before_approval():
    request = reply(make_request(), Reply.YES, now=1001)
    assert request.state is State.AWAITING_FINGERPRINT
    assert request.verbal_yes
    approved = verify_fingerprint(request, verified=True, now=1002,
                                  target_present=True)
    assert approved.state is State.APPROVED


def test_covert_mode_uses_fingerprint_without_verbal_yes():
    request = make_request(covert_mode=True)
    approved = verify_fingerprint(request, verified=True, now=1001,
                                  target_present=True)
    assert approved.state is State.APPROVED


def test_no_drops_request_unless_frequent_device_is_away():
    assert reply(make_request(), Reply.NO, now=1001).state is State.DROPPED
    frequent = make_request(target_present=False, frequently_encountered=True)
    assert reply(frequent, Reply.NO, now=1001).state is State.DEFERRED_UNTIL_REENCOUNTER


def test_frequent_device_only_reopens_on_same_device_reencounter():
    request = reply(make_request(target_present=False, frequently_encountered=True),
                    Reply.NO, now=1001)
    assert on_reencounter(request, target_id="other", target_present=True, now=2000) == request
    assert on_reencounter(request, target_id="device-1",
                          target_present=True, now=2000).state is State.AWAITING_FINGERPRINT


def test_later_reminder_waits_30_to_60_minutes_and_is_one_shot():
    request = reply(make_request(), Reply.LATER, now=1000,
                    reminder_after_seconds=1800)
    assert not reminder_due(request, now=2799, target_present=True)
    assert reminder_due(request, now=2800, target_present=True)
    reminded = mark_reminded(request, now=2800, target_present=True)
    assert reminded.state is State.AWAITING_FINGERPRINT
    assert reminded.created_at == 2800
    # A reminder only reopens the question: a fresh verbal yes is still required.
    assert verify_fingerprint(reminded, verified=True, now=2801,
                              target_present=True).state is State.AWAITING_FINGERPRINT
    renewed = reply(reminded, Reply.YES, now=2800.5)
    approved = verify_fingerprint(renewed, verified=True, now=2801,
                                   target_present=True)
    assert approved.state is State.APPROVED
    assert not reminder_due(reminded, now=4000, target_present=True)


def test_approval_is_bound_to_action_target_capability_and_target_auth():
    request = reply(make_request(), Reply.YES, now=1001)
    request = verify_fingerprint(request, verified=True, now=1002,
                                 target_present=True)
    common = dict(now=1003, target_id="device-1", action_id="inspect",
                  capability_id="device.read", target_present=True,
                  target_authenticated=True, capability_granted=True,
                  target_owner_authorized=True)
    assert can_execute(request, **common)
    assert not can_execute(request, **{**common, "action_id": "delete"})
    assert not can_execute(request, **{**common, "target_owner_authorized": False})
    assert not can_execute(request, **{**common, "target_id": "device-2"})


def test_fingerprint_without_normal_mode_yes_does_not_approve():
    request = make_request()
    assert verify_fingerprint(request, verified=True, now=1001,
                              target_present=True).state is State.AWAITING_FINGERPRINT


def test_expired_fingerprint_window_is_rejected():
    request = reply(make_request(), Reply.YES, now=1001)
    # The fingerprint window is 120 seconds from request creation (t=1000).
    approved = verify_fingerprint(request, verified=True, now=1120,
                                  target_present=True)
    assert approved.state is State.APPROVED
    assert not can_execute(approved, now=1241, target_id="device-1",
                           action_id="inspect", capability_id="device.read",
                           target_present=True, target_authenticated=True,
                           capability_granted=True, target_owner_authorized=True)
    assert verify_fingerprint(request, verified=True, now=1120.1,
                              target_present=True).state is State.EXPIRED
    assert verify_fingerprint(request, verified=True, now=1119,
                              target_present=False).state is State.EXPIRED
