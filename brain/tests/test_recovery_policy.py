from capri_brain.recovery_policy import evaluate_retry


def test_retry_requires_diagnosis():
    decision = evaluate_retry(
        previous_payload={"method": "A"},
        revised_payload={"method": "B"},
        diagnosis=" ",
        prior_same_strategy_failures=0,
    )
    assert not decision.allowed


def test_retry_rejects_identical_strategy():
    decision = evaluate_retry(
        previous_payload={"method": "A"},
        revised_payload={"method": "A"},
        diagnosis="Method A timed out.",
        prior_same_strategy_failures=0,
    )
    assert not decision.allowed


def test_retry_allows_diagnosed_changed_strategy():
    decision = evaluate_retry(
        previous_payload={"method": "A"},
        revised_payload={"method": "B"},
        diagnosis="Method A timed out; method B uses the supported local interface.",
        prior_same_strategy_failures=1,
    )
    assert decision.allowed


def test_retry_stops_repeating_same_strategy_after_limit():
    decision = evaluate_retry(
        previous_payload={"method": "A"},
        revised_payload={"method": "B"},
        diagnosis="The same route has failed twice without new evidence.",
        prior_same_strategy_failures=2,
        same_strategy_limit=2,
    )
    assert not decision.allowed
