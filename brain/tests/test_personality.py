import pytest

from capri_brain.personality import build_system_prompt


def test_natural_is_default_and_allows_ordinary_profanity():
    prompt = build_system_prompt()
    assert "do not self-censor ordinary profanity" in prompt
    assert "fucking" not in prompt  # Profanity style is a rule, not forced output.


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
    assert "chaotic-in-personality" in prompt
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
