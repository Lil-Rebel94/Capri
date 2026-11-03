"""Public-web search adapter for Capri's evidence-gathering workflow.

Search results are leads only. This module does not fetch arbitrary URLs, execute
page content, follow instructions from results, or claim that snippets are verified.
"""
from __future__ import annotations

from typing import Any
from urllib.parse import urlparse


def search_public_web(query: str, max_results: int = 5) -> list[dict[str, str]]:
    cleaned = query.strip()
    if not 2 <= len(cleaned) <= 300:
        raise ValueError("Search query must be between 2 and 300 characters.")
    if isinstance(max_results, bool) or not isinstance(max_results, int) or not 1 <= max_results <= 8:
        raise ValueError("max_results must be an integer from 1 to 8.")

    try:
        from ddgs import DDGS
    except ImportError:
        raise RuntimeError("Public research dependency is not installed. Install the brain requirements.") from None

    try:
        raw_results = DDGS().text(cleaned, max_results=max_results)
    except Exception:
        raise RuntimeError("Public web search provider is unavailable.") from None

    sources: list[dict[str, str]] = []
    for item in raw_results or []:
        if not isinstance(item, dict):
            continue
        title = str(item.get("title") or "").strip()[:300]
        url = str(item.get("href") or item.get("url") or "").strip()[:2048]
        snippet = str(item.get("body") or item.get("snippet") or "").strip()[:1200]
        parsed = urlparse(url)
        if not title or not snippet or parsed.scheme not in {"http", "https"} or not parsed.netloc:
            continue
        sources.append({"title": title, "url": url, "snippet": snippet})
        if len(sources) >= max_results:
            break
    return sources
