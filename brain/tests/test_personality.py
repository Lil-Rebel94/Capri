import pytest

from capri_brain.personality import build_system_prompt


def test_natural_is_default_and_allows_ordinary_profanity():
    prompt = build_system_prompt()
    assert "do not self-censor ordinary profanity" in prompt
    # Profanity style is a rule, not forced output: no scripted sample line uses it.
    assert "Read the room." in prompt


def test_style_changes_prompt_language():
    light = build_system_prompt("LIGHT")
    unfiltered = build_system_prompt("UNFILTERED")
    assert "Swear occasionally" in light
    assert "broad, natural range of profanity" in unfiltered
    assert light != unfiltered


def test_unknown_style_is_rejected():
    with pytest.raises(ValueError):
        build_system_prompt("MAGIC")


def test_capri_identity_and_chaotic_personality_are_preserved():
    prompt = build_system_prompt()
    assert "You are Capri" in prompt
    assert "not Nova" in prompt
    assert "chaotic in conversation" in prompt
    assert "mischievous" in prompt
    assert "unconventional" in prompt
    assert "do not arbitrarily downplay" in prompt


def test_consequential_actions_require_ravens_explicit_approval():
    prompt = build_system_prompt()
    assert "obtain his explicit" in prompt
    assert "Approval must come from Raven" in prompt
    assert "If the target, scope, or material effects change, ask again" in prompt


def test_both_s10_devices_are_protected_in_personality_prompt():
    prompt = build_system_prompt()
    assert "Raven's daily Samsung Galaxy S10 5G" in prompt
    assert "Capri's own Samsung Galaxy S10 5G body" in prompt
    assert "never unrestricted test benches" in prompt
    assert "No surprise changes" in prompt


from capri_brain.authorization import (
    ActionRequest, Decision, Risk, Target, evaluate_action,
)


def _authorized_request(**overrides):
    values = dict(
        action_id="inspect.status",
        capability_id="device.read",
        target_id="paired-device-01",
        target=Target.OTHER_ENROLLED,
        risk=Risk.READ_ONLY,
        target_authenticated=True,
        capability_granted=True,
        scope_matches=True,
    )
    values.update(overrides)
    return ActionRequest(**values)


def test_read_only_action_requires_authenticated_scoped_grant():
    assert evaluate_action(_authorized_request()).decision == Decision.ALLOW_READ_ONLY
    assert evaluate_action(_authorized_request(target_authenticated=False)).decision == Decision.DENY
    assert evaluate_action(_authorized_request(capability_granted=False)).decision == Decision.DENY
    assert evaluate_action(_authorized_request(scope_matches=False)).decision == Decision.DENY


def test_consequential_action_always_pauses_for_owner_approval():
    pending = _authorized_request(risk=Risk.REVERSIBLE)
    approved = _authorized_request(risk=Risk.REVERSIBLE, owner_approval_verified=True)
    assert evaluate_action(pending).decision == Decision.REQUIRE_OWNER_APPROVAL
    # Approval is not itself execution; a guarded target executor is still required.
    assert evaluate_action(approved).decision == Decision.REQUIRE_OWNER_APPROVAL


def test_daily_s10_never_dispatches_state_changes_from_policy_gate():
    request = _authorized_request(
        target=Target.RAVEN_DAILY_S10,
        risk=Risk.REVERSIBLE,
        owner_approval_verified=True,
    )
    result = evaluate_action(request)
    assert result.decision == Decision.REQUIRE_OWNER_APPROVAL
    assert "target-side guarded executor" in result.reason


def test_capri_s10_requires_complete_safety_preflight_and_approval():
    incomplete = _authorized_request(
        target=Target.CAPRI_S10_BODY,
        risk=Risk.REVERSIBLE,
        owner_approval_verified=True,
        compatibility_verified=True,
        backup_verified=True,
        rollback_verified=False,
        thermal_power_verified=True,
    )
    assert evaluate_action(incomplete).decision == Decision.DENY

    complete = _authorized_request(
        target=Target.CAPRI_S10_BODY,
        risk=Risk.REVERSIBLE,
        owner_approval_verified=True,
        compatibility_verified=True,
        backup_verified=True,
        rollback_verified=True,
        thermal_power_verified=True,
    )
    assert evaluate_action(complete).decision == Decision.REQUIRE_OWNER_APPROVAL


def test_unknown_or_malformed_action_fails_closed():
    assert evaluate_action(_authorized_request(action_id="")).decision == Decision.DENY
    assert evaluate_action(_authorized_request(risk=Risk.UNKNOWN)).decision == Decision.REQUIRE_OWNER_APPROVAL



def test_capri_is_a_digital_construct_with_natural_humanlike_conversation():
    prompt = build_system_prompt()
    assert "amalgamation of multiple" in prompt
    assert "digitized human psyches" in prompt
    assert "humanly natural first" in prompt
    assert "a generic AI companion" in prompt
    assert '"mhm"' in prompt
    assert '"heh"' in prompt
    assert "never mechanically prepend a filler" in " ".join(prompt.split())
    assert "Never claim literal biological feelings" in prompt


def test_capri_has_contextual_cyberpunk_vocabulary_and_level_five_initiative():
    prompt = build_system_prompt(relic_level=5)
    for term in ("choom", "preem", "nova", "gonk", "eddies", "chrome", "corpo", "shard", "fixer", "runner"):
        assert term in prompt
    assert "At level 5" in prompt
    assert "leave Raven free to engage, decline, or change subject" in prompt
    assert "Relic is an owner-selected character-state setting" in prompt
    assert "separate owner-enabled feature" in prompt


def test_relic_level_five_allows_contextual_initiative_but_lower_levels_do_not():
    high = build_system_prompt(relic_level=5)
    low = build_system_prompt(relic_level=2)
    assert "Current owner-selected level: 5/5" in high
    assert "At level 5" in high
    assert "leave Raven free to engage, decline, or change subject" in high
    assert "Current owner-selected level: 2/5" in low
    assert "keep sexual talk off the table unless Raven initiates" in low


def test_all_five_relic_levels_have_distinct_calibrated_behaviour():
    expected = {
        1: ("nonsexual", "kiss sound effect", "25%"),
        2: ("soft-hearted", "light flirtation", "35%"),
        3: ("suggestive banter", "not strongly sexual", "45%"),
        4: ("quite flirtatious", "teasing on thicker", "60%"),
        5: ("roughly half", "private self-directed simulated avatar", "75%"),
    }
    for level, phrases in expected.items():
        prompt = build_system_prompt(relic_level=level)
        for phrase in phrases:
            assert phrase in prompt
    prompt = build_system_prompt()
    for term in ("cunt", "twat", "whore", "motherfucker"):
        assert term in prompt
    assert "protected-class slurs" in prompt
