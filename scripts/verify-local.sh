#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle 8.9 is required on PATH. See docs/LOCAL_DEVELOPMENT.md." >&2
  exit 2
fi
if ! command -v python3 >/dev/null 2>&1; then
  echo "Python 3 is required. See docs/LOCAL_DEVELOPMENT.md." >&2
  exit 2
fi

echo "== Capri Android unit tests and debug APK =="
gradle --no-daemon testDebugUnitTest assembleDebug

echo "== Capri Brain gateway tests =="
(
  cd brain
  PYTHONPATH=. python3 -m pytest -q
)

echo "All local verification steps passed."
