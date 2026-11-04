# Capri Wake-Word Runtime

## Intended owner experience

- Power On starts Capri's persistent foreground runtime and requests the microphone foreground service.
- The Activity is not launched by a wake phrase, a voice reply, or a notification action.
- The normal chat history is shared between typed local chat and background wake-word chat.
- Saying `Capri` followed by a request in one utterance sends the request after the speech provider finalizes it.
- Saying only `Capri` opens a five-second command window. The speech-recognition request asks the provider to finalize after approximately two to three seconds of silence.
- Capri's own TTS playback temporarily suppresses wake-word handling. TTS completion callbacks release the guard with a short post-speech grace period.
- Background voice chat uses the exact owner-selected, owner-approved local model file and SHA-256. If a different model is already loaded, voice chat refuses rather than silently using the wrong model; unload and explicitly load the selected model first. It does not silently fall back to AI Horde.
- The persistent runtime notification owns the master Power Off action. The listening notification also routes Power Off to that same master action; there is no independent microphone-stop control.
- At boot, the receiver requests runtime startup with wake listening. A sticky runtime-process restart also requests wake listening. Android may block the microphone foreground-service start from either background path; Capri then remains visibly on with a notification action for owner-tapped recovery, without opening the Activity.

## Android lifecycle limits

This is a best-effort foreground-service design, not a guarantee of uninterrupted 24/7 operation. Android, the device manufacturer, force-stop, reboot, revoked permissions, battery restrictions, and speech-provider failures can interrupt service. A notification action is an owner-initiated recovery path, not a bypass of Android restrictions.

The current microphone implementation uses Android `SpeechRecognizer`. The selected recognition provider controls availability, latency, language behavior, and whether audio is processed remotely. Capri does not claim offline wake-word recognition. The silence-duration extras are requests to the provider and may not be honored exactly. Normal no-speech and no-match results restart recognition after a short 250 ms delay; other recognition failures use bounded exponential backoff up to 30 seconds. This reduces ordinary-silence wake-word gaps but does not make the provider continuously available or guarantee uninterrupted capture.

## Device verification still required

Do not mark this feature device-tested until it has been verified on the target phone:

1. Power On requests both foreground services while the Activity is visible.
2. Minimize or leave the Activity; the Activity remains closed while wake-word conversation continues.
3. Test `Capri, <request>` in one utterance.
4. Test `Capri`, pause, then speak a request inside the five-second command window.
5. Verify a two-to-five-second silence ends the request as supported by the installed recognition provider.
6. Verify local replies use the selected, owner-approved model and append to the same encrypted chat history.
7. Verify Capri's own TTS does not trigger her wake word.
8. Verify Power Off from either persistent notification stops both runtime and listening.
9. Reboot with Capri previously powered on. Verify that boot restoration requests both runtime and wake listening; where Android blocks microphone foreground-service startup, verify the owner-tapped recovery path. Also test a sticky runtime process restart.
10. Measure idle battery use, thermal behavior, microphone reliability, and recognition latency over an extended session.

No APK build, automated test run, install, or target-phone verification is implied by this document.
