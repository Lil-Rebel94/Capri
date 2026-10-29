import pytest

from capri_brain.personality import build_system_prompt


def test_natural_is_default_and_allows_ordinary_profanity():
    prompt = build_system_prompt()
    assert "do not self-censor ordinary profanity" in prompt
    assert "fucking fun" in prompt


def test_style_changes_prompt_language():
    light = build_system_prompt("LIGHT")
    unfiltered = build_system_prompt("UNFILTERED")
    assert "Swear occasionally" in light
    assert "broad, natural range of profanity" in unfiltered
    assert light != unfiltered


def test_unknown_style_is_rejected():
    with pytest.raises(ValueError):
        build_system_prompt("MAGIC")
