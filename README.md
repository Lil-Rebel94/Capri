# Capri

Capri is an Android-first companion prototype. This repository is the source of truth for development.

## Current milestone

- Native Android launcher app using Kotlin and the platform UI toolkit.
- Three selectable acting directions: playful curiosity, gleeful mischief, and quiet intensity.
- Voice direction is provider-independent so a licensed or locally installed speech engine can be swapped later.
- GitHub Actions builds the debug APK and runs unit tests on pushes and pull requests.

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

```sh
gradle --no-daemon testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Important limitations

This is an early UI/core scaffold, not a finished companion. It does not yet provide an LLM connection, persistent memory, background service, overlay avatar, device discovery, or speech synthesis. The current voice modes change acting-direction text only; they do not clone or synthesize any actor's voice. Add those capabilities in small testable modules, with explicit permission before accessing devices or personal data.

## Safety and privacy defaults

- Android backup is disabled in the initial manifest.
- No permissions are requested until a feature requires them.
- Device actions should use an explicit capability allowlist and user approval.
- Nearby-device discovery must respect Android permission and pairing rules; no bypassing encryption or access controls.
- Voice provider must be replaceable and use a voice the project is authorized to use.
