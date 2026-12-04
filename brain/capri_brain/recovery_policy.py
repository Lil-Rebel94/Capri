"""Evidence-based retry policy primitives for Capri tasks.

This module does not execute retries. The task orchestrator must call these
helpers after collecting attempt evidence and before explicitly requeueing.
"""
from __future__ import annotations

from dataclasses import dataclass
from typing import Any


@dataclass(frozen=True)
class RetryDecision:
    allowed: bool
    reason: str


def evaluate_retry(
    *,
    previous_payload: dict[str, Any],
    revised_payload: dict[str, Any],
    diagnosis: str,
    prior_same_strategy_failures: int,
    same_strategy_limit: int = 2,
) -> RetryDecision:
    """Require diagnosis and a changed strategy; bound repetition of one strategy."""
    if not diagnosis.strip():
        return RetryDecision(False, "A recorded diagnosis is required.")
    if revised_payload == previous_payload:
        return RetryDecision(False, "The proposed retry repeats the same strategy.")
    if same_strategy_limit < 1 or prior_same_strategy_failures < 0:
        raise ValueError("Retry limits and failure counts must be valid non-negative values.")
    if prior_same_strategy_failures >= same_strategy_limit:
        return RetryDecision(
            False,
            "This strategy has reached its repeat limit; gather new evidence or choose another approach.",
        )
    return RetryDecision(True, "A diagnosed, materially changed strategy may be attempted.")
