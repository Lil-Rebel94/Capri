# Capri

Capri is an Android-first companion prototype. This repository is the source of truth for development.

## Current milestone

- Native Android launcher app using Kotlin and the platform UI toolkit.
- Three selectable acting directions: playful curiosity, gleeful mischief, and quiet intensity.
- Acting mode persists between launches.
- Provider-independent personality prompt defines Capri's character, conversational style, trust rules, and voice examples for future brain integration.
- Configurable profanity style in the app: light, natural (default), or unfiltered. The selection persists across launches and changes both the on-screen sample and TTS preview.
- Speech preview uses Android's installed Text-to-Speech engine; the actual voice and accent depend on the device's configured engine.
- Explicit local memory notes can be saved and reviewed on-device. The prototype retains up to 50 notes and includes a clear-all control.
- GitHub Actions is configured to run unit tests and build a debug APK.

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

```sh
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Current limitations

This remains an early prototype. It does not yet include an LLM connection, automatic memory extraction, a background companion service, overlay avatar, or nearby-device discovery. The personality prompt is ready to be sent to a future model gateway, but it does not itself connect Capri to an AI model. The profanity selector currently changes the local sample and TTS preview; it will control live model replies once the brain gateway is connected. The memory feature only saves notes the user explicitly enters; it does not silently inspect other apps or device data. The speech preview does not clone any actor's voice and does not yet implement the project's eventual custom voice design.

## Safety and privacy defaults

- Android backup is disabled.
- No device-access permissions are requested for the current feature set.
- Device actions should use an explicit capability allowlist and user approval.
- Nearby-device discovery must respect Android permission and pairing rules; no bypassing encryption or access controls.
- Voice provider must be replaceable and use a voice the project is authorized to use.
