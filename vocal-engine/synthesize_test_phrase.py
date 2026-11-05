#!/usr/bin/env python3
"""Render Capri's exact spoken test phrase with her canonical Kokoro speaker."""
from __future__ import annotations

import argparse
from pathlib import Path

import sherpa_onnx
import soundfile as sf

TEXT = "Hey choom! What the fuck do you want!"
SPEAKER_ID = 53
SPEED = 1.1


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Synthesize Capri's spoken test phrase using speaker 53."
    )
    parser.add_argument("--voice-pack", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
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
            ),
            num_threads=2,
            provider="cpu",
        ),
        max_num_sentences=1,
    )
    if not config.validate():
        raise SystemExit("sherpa-onnx rejected Capri's Kokoro voice configuration.")

    tts = sherpa_onnx.OfflineTts(config)
    try:
        # Never fall back to a stock speaker: speaker 53 is Capri's selected voice.
        audio = tts.generate(
            TEXT,
            sherpa_onnx.GenerationConfig(sid=SPEAKER_ID, speed=SPEED),
        )
        if not audio.samples or audio.sample_rate <= 0:
            raise SystemExit("Kokoro returned empty audio for Capri's test phrase.")
        args.output.parent.mkdir(parents=True, exist_ok=True)
        sf.write(str(args.output), audio.samples, audio.sample_rate, subtype="PCM_16")
    finally:
        del tts

    print(f"Created Capri speaker-{SPEAKER_ID} test phrase: {args.output}")
    print("Spoken text only; the requested giggle sound is not synthesized by this script.")


if __name__ == "__main__":
    main()
