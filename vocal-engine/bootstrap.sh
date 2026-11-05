#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
VENDOR="$ROOT/vendor"
mkdir -p "$VENDOR"
command -v Rscript >/dev/null 2>&1 || { echo "Install R 4.x first." >&2; exit 1; }
command -v python >/dev/null 2>&1 || { echo "Install Python 3.10 first." >&2; exit 1; }
if [[ ! -d "$VENDOR/seed-vc/.git" ]]; then
  git clone https://github.com/Plachtaa/seed-vc.git "$VENDOR/seed-vc"
fi
# Seed-VC is archived and GPL-3.0. Keep it isolated from the Android app and gateway.
python -m pip install -r "$VENDOR/seed-vc/requirements.txt"
python -m pip install -r "$ROOT/requirements.txt"
Rscript -e 'if (!requireNamespace("soundgen", quietly=TRUE)) install.packages("soundgen", repos="https://cloud.r-project.org")'
echo "Bootstrap complete. Seed-VC downloads checkpoints on first inference."
echo "Set CAPRI_VOCAL_TOKEN and CAPRI_VOCAL_REFERENCE_WAV before starting."
