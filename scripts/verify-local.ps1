$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $repoRoot

try {
    if (-not (Get-Command gradle -ErrorAction SilentlyContinue)) {
        throw "Gradle 8.9 is required on PATH. See docs/LOCAL_DEVELOPMENT.md."
    }

    $python = Get-Command python -ErrorAction SilentlyContinue
    $py = if ($python) { $null } else { Get-Command py -ErrorAction SilentlyContinue }
    if (-not $python -and -not $py) {
        throw "Python 3 is required. Install it and see docs/LOCAL_DEVELOPMENT.md."
    }

    Write-Host "== Capri Android unit tests and debug APK =="
    & gradle --no-daemon testDebugUnitTest assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Android verification failed with exit code $LASTEXITCODE." }

    Write-Host "== Capri Brain gateway tests =="
    Push-Location (Join-Path $repoRoot "brain")
    try {
        if ($python) {
            & $python.Source -m pytest -q
        } else {
            & $py.Source -3 -m pytest -q
        }
        if ($LASTEXITCODE -ne 0) { throw "Brain gateway tests failed with exit code $LASTEXITCODE." }
    }
    finally {
        Pop-Location
    }

    Write-Host "All local verification steps passed."
}
finally {
    Pop-Location
}
