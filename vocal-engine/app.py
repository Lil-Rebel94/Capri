from __future__ import annotations
import hmac, os, shutil, subprocess, sys, tempfile
from pathlib import Path
import torch
from fastapi import FastAPI, File, Header, HTTPException, UploadFile
from fastapi.responses import FileResponse
from starlette.background import BackgroundTask

ROOT = Path(__file__).resolve().parent
SEED_VC_ROOT = Path(os.getenv("CAPRI_SEED_VC_ROOT", ROOT / "vendor" / "seed-vc")).resolve()
REFERENCE_WAV = Path(os.getenv("CAPRI_VOCAL_REFERENCE_WAV", "")).resolve()
TOKEN = os.getenv("CAPRI_VOCAL_TOKEN", "")
MAX_UPLOAD_BYTES = 30 * 1024 * 1024
app = FastAPI(title="Capri Private Vocal Engine", version="0.1.0")

def require_owner(authorization: str | None) -> None:
    scheme, _, supplied = (authorization or "").partition(" ")
    if not TOKEN or scheme.lower() != "bearer" or not hmac.compare_digest(supplied, TOKEN):
        raise HTTPException(status_code=401, detail="Owner authentication failed.")

def require_ready(*, require_soundgen: bool = False) -> None:
    if not torch.cuda.is_available():
        raise HTTPException(status_code=503, detail="The private vocal engine requires a CUDA GPU; no CPU fallback is enabled.")
    if not (SEED_VC_ROOT / "inference.py").is_file():
        raise HTTPException(status_code=503, detail="Seed-VC is not installed. Run the bootstrap script.")
    if require_soundgen and shutil.which("Rscript") is None:
        raise HTTPException(status_code=503, detail="Rscript is unavailable; install R 4.x and the SoundGen package.")
    if not REFERENCE_WAV.is_file() or REFERENCE_WAV.stat().st_size < 16_000:
        raise HTTPException(status_code=503, detail="A private 5–30 second Capri speaker-53 reference WAV is required.")

def run_seed_vc(source: Path, output_dir: Path, *, singing: bool) -> Path:
    require_ready()
    command = [
        sys.executable, str(SEED_VC_ROOT / "inference.py"),
        "--source", str(source), "--target", str(REFERENCE_WAV),
        "--output", str(output_dir),
        "--diffusion-steps", "35" if singing else "25",
        "--length-adjust", "1.0", "--inference-cfg-rate", "0.7",
        "--f0-condition", "True" if singing else "False",
        "--auto-f0-adjust", "False", "--semi-tone-shift", "0", "--fp16", "True",
    ]
    completed = subprocess.run(command, cwd=SEED_VC_ROOT, capture_output=True, text=True, timeout=240, check=False)
    if completed.returncode != 0:
        raise HTTPException(status_code=502, detail="Capri voice conversion failed. Check the private engine logs.")
    outputs = sorted(output_dir.glob("*.wav"), key=lambda p: p.stat().st_mtime, reverse=True)
    if not outputs:
        raise HTTPException(status_code=502, detail="The voice model completed without producing a WAV file.")
    return outputs[0]

def persist_response(source: Path) -> Path:
    size = source.stat().st_size
    if size < 44 or size > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=502, detail="Converted audio is empty or exceeds the 30 MB response limit.")
    runtime_dir = ROOT / "runtime"
    runtime_dir.mkdir(mode=0o700, parents=True, exist_ok=True)
    os.chmod(runtime_dir, 0o700)
    descriptor, name = tempfile.mkstemp(prefix="capri-vocal-", suffix=".wav", dir=runtime_dir)
    response_path = Path(name)
    try:
        os.fchmod(descriptor, 0o600)
        with os.fdopen(descriptor, "wb") as output:
            with source.open("rb") as audio:
                shutil.copyfileobj(audio, output)
    except Exception:
        response_path.unlink(missing_ok=True)
        raise
    return response_path

@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok", "service": "capri-vocal-engine"}

@app.get("/v1/status")
def status(authorization: str | None = Header(default=None)) -> dict[str, object]:
    require_owner(authorization)
    cuda = torch.cuda.is_available()
    seed_vc = (SEED_VC_ROOT / "inference.py").is_file()
    reference = REFERENCE_WAV.is_file()
    soundgen_runtime = shutil.which("Rscript") is not None
    base_ready = cuda and seed_vc and reference
    nonverbal_ready = base_ready and soundgen_runtime
    return {"cuda_available": cuda, "seed_vc_installed": seed_vc, "capri_reference_ready": reference,
            "soundgen_runtime": soundgen_runtime,
            "singing_conversion_ready": base_ready,
            "moan_renderer_ready": nonverbal_ready,
            "laugh_renderer_ready": nonverbal_ready,
            "sigh_renderer_ready": nonverbal_ready,
            "gasp_renderer_ready": nonverbal_ready,
            "kiss_renderer_ready": soundgen_runtime,
            "nonverbal_renderer_ready": nonverbal_ready,
            "ready": nonverbal_ready}

VOCALIZATION_KINDS = {"moan", "laugh", "kiss", "sigh", "gasp"}


def render_vocalization(kind: str, authorization: str | None) -> FileResponse:
    require_owner(authorization)
    if kind not in VOCALIZATION_KINDS:
        raise HTTPException(status_code=404, detail="Unknown vocalization kind.")
    if kind == "kiss":
        if shutil.which("Rscript") is None:
            raise HTTPException(status_code=503, detail="Rscript is unavailable; install R 4.x and the SoundGen package.")
    else:
        require_ready(require_soundgen=True)
    with tempfile.TemporaryDirectory(prefix="capri-vocal-") as temporary:
        work = Path(temporary)
        source_dir, output_dir = work / "source", work / "converted"
        source_dir.mkdir(); output_dir.mkdir()
        source = source_dir / "source.wav"
        completed = subprocess.run(
            ["Rscript", str(ROOT / "soundgen_moan.R"), kind, str(source)],
            cwd=source_dir, capture_output=True, text=True, timeout=45, check=False
        )
        if completed.returncode != 0 or not source.is_file():
            raise HTTPException(status_code=502, detail="Non-verbal source synthesis failed.")
        # A kiss-like lip/breath effect is an SFX, not a speaker-identity utterance.
        # Voiced sounds are converted to Capri's private speaker-53 reference.
        converted = source if kind == "kiss" else run_seed_vc(source, output_dir, singing=False)
        response_path = persist_response(converted)
    return FileResponse(
        response_path, media_type="audio/wav", filename=f"capri-{kind}.wav",
        background=BackgroundTask(response_path.unlink, missing_ok=True)
    )


@app.post("/v1/vocalize/{kind}")
def create_vocalization(kind: str, authorization: str | None = Header(default=None)) -> FileResponse:
    return render_vocalization(kind, authorization)


@app.post("/v1/moan")
def create_moan(authorization: str | None = Header(default=None)) -> FileResponse:
    # Backward-compatible route for earlier Android clients.
    return render_vocalization("moan", authorization)

@app.post("/v1/sing/convert")
async def convert_singing(authorization: str | None = Header(default=None),
                          audio: UploadFile = File(...)) -> FileResponse:
    require_owner(authorization)
    require_ready()
    if audio.content_type not in {"audio/wav", "audio/x-wav", "audio/wave"}:
        raise HTTPException(status_code=415, detail="Upload a WAV singing performance.")
    payload = await audio.read(MAX_UPLOAD_BYTES + 1)
    if len(payload) > MAX_UPLOAD_BYTES:
        raise HTTPException(status_code=413, detail="Audio upload exceeds 30 MB.")
    if len(payload) < 44 or not payload.startswith(b"RIFF") or payload[8:12] != b"WAVE":
        raise HTTPException(status_code=415, detail="The upload is not a valid WAV container.")
    with tempfile.TemporaryDirectory(prefix="capri-singing-") as temporary:
        work = Path(temporary)
        source, output_dir = work / "singing.wav", work / "converted"
        output_dir.mkdir(); source.write_bytes(payload)
        converted = run_seed_vc(source, output_dir, singing=True)
        response_path = persist_response(converted)
    return FileResponse(response_path, media_type="audio/wav", filename="capri-singing.wav", background=BackgroundTask(response_path.unlink, missing_ok=True))
