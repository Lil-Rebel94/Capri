# Capri Private Vocal Engine

An isolated optional GPU service. It is not bundled into the Android APK or existing chat gateway. It uses no OpenAI services, public inference APIs, or third-party voice hosting.

## Current implementation

- POST /v1/moan creates a short non-verbal source using SoundGen, then attempts voice conversion to the configured Capri reference WAV.
- POST /v1/sing/convert converts an owner-provided WAV singing performance into the configured Capri reference voice.
- GET /v1/status reports whether CUDA, Seed-VC, and the private reference WAV are present.
- Every non-health endpoint requires Authorization: Bearer <CAPRI_VOCAL_TOKEN>.
- Audio work files are temporary. Converted response files are written to runtime/; deployment cleanup must remove them after delivery.

**Important:** The moan path is experimental. SoundGen generates a generic nonverbal source; Seed-VC must preserve that content while applying Capri's timbre. This has not yet been listening-tested, so the output must not be described as a successful Capri vocalization until evaluated.

The singing endpoint is a voice-conversion stage, not yet a complete text-to-song composer. The foreground Android app can select a WAV containing an actual sung performance and send it only to the configured private engine. The next milestone is connecting a licensed/local singing-source generator and routing its output through this service.

## Model and licensing

- Seed-VC provides zero-shot speech and singing voice conversion, a 1–30 second target-speaker speech reference, and F0-conditioned singing mode. The upstream project is archived and GPL-3.0. Keep it isolated as a separately installed service and review the license before distributing this service or derivative packages.
- SoundGen is an open-source parametric non-verbal vocalization synthesizer (GPL >= 2). It generates the source sound, not Capri's speaker identity.
- Seed-VC downloads checkpoints from Hugging Face automatically on first inference. Model weights are deliberately not committed to Git or the APK.

## Requirements

- Linux host with NVIDIA CUDA GPU and compatible CUDA-enabled PyTorch.
- Python 3.10 (upstream Seed-VC recommendation).
- R 4.x with the soundgen package.
- A private, locally generated 5–30 second WAV reference of Capri's existing Kokoro speaker 53 voice. Do not upload this reference to a public model demo or third-party inference provider.

The current assistant execution environment has no CUDA GPU and no outbound DNS/network access, so it cannot download or run the multi-gigabyte checkpoints here. This bootstrap script is intended for the private GPU host; it does not silently fall back to CPU.

## Create Capri's private voice reference

Copy the user's original voice-pack ZIP to the private GPU host, verify it against the expected SHA-256, and extract it into a private directory outside the repository. Do not commit or upload the pack to public storage.

Generate the 5–30 second speaker reference locally with the same Kokoro speaker used by the Android app:

    python vocal-engine/create_capri_reference.py --voice-pack /private/capri-voice --output /private/capri-reference.wav --speaker-id 53

Set CAPRI_VOCAL_REFERENCE_WAV to that output path. The generated reference stays on the private host and is used only as Seed-VC's target speaker sample.

## Install

1. Install a mutually compatible CUDA-enabled PyTorch, torchvision, and torchaudio set for the host's NVIDIA driver.
2. Run `bash vocal-engine/bootstrap.sh`. The bootstrap deliberately filters upstream Seed-VC's torch pins so it does not overwrite the host's CUDA-matched builds.
3. Set CAPRI_VOCAL_TOKEN to a long random owner-only bearer token.
4. Set CAPRI_VOCAL_REFERENCE_WAV to an absolute path to a locally generated speaker-53 reference WAV.
5. Optionally set CAPRI_SEED_VC_ROOT to the Seed-VC checkout path.
6. Start privately: uvicorn app:app --host 127.0.0.1 --port 8790
7. Place it behind the existing private gateway or a trusted private tunnel before connecting the Android client. Do not expose it directly to the public internet.

## API

- GET /health
- GET /v1/status
- POST /v1/moan returns WAV
- POST /v1/sing/convert returns WAV; multipart field audio must be a WAV singing source.

All endpoints except /health require owner bearer authentication. Uploads are limited to 30 MB. Singing conversion uses F0 conditioning and a higher diffusion-step count. Stop/cancel and Android playback integration are the next app-side tasks.

## Future singing direction

Seed-VC remains the current experimental conversion adapter, not the selected long-term singing generator. SoulX-Singer is now the preferred research candidate because its official project includes both score/lyrics-conditioned synthesis and singing voice conversion under Apache-2.0. Its reference-voice input may expect clean singing rather than ordinary speech, so Capri's speaker-53 Kokoro reference must be tested before integration. See [the singing-generation research note](../docs/CAPRI_SINGING_GENERATION_RESEARCH.md). Do not download SoulX-Singer weights or its preprocessing models until the owner approves model acquisition.
