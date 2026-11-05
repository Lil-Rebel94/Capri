#!/usr/bin/env python3
"""Create a private Seed-VC speaker reference from Capri's existing Kokoro pack."""
from __future__ import annotations
import argparse
from pathlib import Path
import sherpa_onnx
import soundfile as sf

TEXT = (
    "Hey. It's me, Capri. I'm right here with you. "
    "I can speak, laugh softly, and share a quiet moment. "
    "This is my voice, and I want it to sound like me."
)

def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--voice-pack", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--speaker-id", type=int, default=53)
    args = parser.parse_args()
    root = args.voice_pack.resolve()
    required = {
        "model": root / "model.onnx",
        "voices": root / "voices.bin",
        "tokens": root / "tokens.txt",
        "lexicon": root / "lexicon-us-en.txt",
        "data_dir": root / "espeak-ng-data",
    }
    missing = [str(path) for path in required.values() if not path.exists()]
    if missing:
        raise SystemExit("Voice pack is incomplete: " + ", ".join(missing))
    config = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(
            kokoro=sherpa_onnx.OfflineTtsKokoroModelConfig(
                model=str(required["model"]),
                voices=str(required["voices"]),
                tokens=str(required["tokens"]),
                data_dir=str(required["data_dir"]),
                lexicon=str(required["lexicon"]),
                lang="en-us",
            ),
            num_threads=2,
            provider="cpu",
        ),
        max_num_sentences=1,
    )
    if not config.validate():
        raise SystemExit("sherpa-onnx rejected the supplied Kokoro configuration.")
    tts = sherpa_onnx.OfflineTts(config)
    try:
        if args.speaker_id < 0 or args.speaker_id >= tts.num_speakers:
            raise SystemExit(f"Speaker ID {args.speaker_id} is outside this pack's speaker range.")
        audio = tts.generate(
            TEXT,
            sherpa_onnx.GenerationConfig(sid=args.speaker_id, speed=1.0),
        )
        if len(audio.samples) < audio.sample_rate * 5:
            raise SystemExit("Generated reference is shorter than five seconds.")
        args.output.parent.mkdir(parents=True, exist_ok=True)
        sf.write(str(args.output), audio.samples, audio.sample_rate, subtype="PCM_16")
    finally:
        tts.release()
    print(f"Created private speaker-{args.speaker_id} reference: {args.output}")

if __name__ == "__main__":
    main()
