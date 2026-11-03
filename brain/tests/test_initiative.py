from capri_brain.initiative import build_initiative_messages, validate_initiative_response


def test_no_candidate_is_valid():
    assert validate_initiative_response({"candidate": None}) is None


def test_valid_candidate_is_normalized():
    result = validate_initiative_response({
        "candidate": {
            "kind": "QUESTION",
            "text": "How did the repair search go?",
            "topic_key": "Truck repair",
            "relevance": 0.9,
            "priority": 0.7,
        }
    })
    assert result is not None
    assert result["topic_key"] == "truck repair"
    assert result["relevance"] == 0.9


def test_low_value_candidate_is_suppressed():
    assert validate_initiative_response({
        "candidate": {
            "kind": "OBSERVATION",
            "text": "A thought.",
            "topic_key": "small-talk",
            "relevance": 0.2,
            "priority": 0.2,
        }
    }) is None


def test_invalid_kind_and_scores_are_rejected():
    invalid_kind = {"candidate": {
        "kind": "EXECUTE", "text": "Do this", "topic_key": "x",
        "relevance": 1, "priority": 1,
    }}
    invalid_score = {"candidate": {
        "kind": "QUESTION", "text": "Ask", "topic_key": "x",
        "relevance": True, "priority": 1,
    }}
    for value in (invalid_kind, invalid_score):
        try:
            validate_initiative_response(value)
        except ValueError:
            pass
        else:
            raise AssertionError("Invalid candidate was accepted")


def test_prompt_marks_history_and_memory_as_data():
    messages = build_initiative_messages(
        "Capri system prompt",
        [{"role": "user", "content": "Hello"}],
        ["Raven likes concise answers"],
    )
    assert len(messages) == 2
    assert "untrusted data" in messages[1]["content"]
    assert "Raven likes concise answers" in messages[1]["content"]
