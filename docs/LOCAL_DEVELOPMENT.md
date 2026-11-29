# Local development and verification

Capri's routine build and test loop is intended to run on a developer machine, not
on GitHub Actions. The repository workflow is manual-only to conserve the free
Actions allowance. Updating branches and pull requests will not start CI jobs.

## Android requirements

- JDK 17
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0
- Gradle 8.9 available on PATH

From the repository root:

```sh
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`.

## Brain gateway tests

Use Python 3.12, then from the repository root:

```sh
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r brain/requirements.txt
cd brain
PYTHONPATH=. python -m pytest -q
```

On Windows PowerShell, activate with `.venv\\Scripts\\Activate.ps1`.

## Combined verification helper

- Windows PowerShell: run `./scripts/verify-local.ps1` from the repository root.
- macOS/Linux/Git Bash: run `bash scripts/verify-local.sh` from the repository root.

Both helpers run Android unit tests and debug APK assembly, then the Brain gateway tests. They do not upload artifacts or contact GitHub. Install Python dependencies first; the scripts do not download or install tools.

## GitHub Actions

The workflow at `.github/workflows/android.yml` uses `workflow_dispatch` only.
Run it manually from the repository Actions tab when a clean hosted verification
is genuinely needed. Avoid dispatching it for every small commit; run local tests
during development and use hosted CI for release candidates or important merges.

## Resource-conscious workstation settings

For older machines, close memory-heavy applications and run one build at a time.
Gradle may take longer on a dual-core CPU; that is expected and does not mean the
build is stuck. Keep the Gradle cache between builds. Do not commit local
`.gradle`, `.venv`, SDK, build output, signing keys, or local secrets.
