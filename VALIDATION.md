# Validation record

This record distinguishes local checks from device compatibility guarantees. It is not a claim that every Android device can capture both sides of a call.

## Build and automated checks

- Debug APK builds with the included Gradle wrapper, Java 17+ and Android SDK 37.
- Nine unit tests passed after automatic compression was added.
- Android Lint completed with zero errors and 14 warnings in the December 18, 2026 checks. Warnings include internal framework APIs, synchronous metadata persistence and UI localization.
- Tests cover PCM WAV headers, invalid sizes, filename cleanup, MP3 conversion, cancellation cleanup, truncated WAV rejection, successful validated archival, preservation of WAV with an invalid MP3, and preservation with an incorrect MP3 duration.

Run the current checks yourself:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

## Device observations

Device used: Nothing A059P, Nothing OS 5 / Android 17.

- Before the app was built, the owner confirmed that both voices were audible in a `VOICE_CALL` capture made using ADB/scrcpy on this phone. This alone does not validate every APK version.
- Local MP3 conversion was exercised on the phone with synthetic stereo tones at different frequencies in each channel. Independent decoding verified both channels.
- A two-second synthetic WAV was automatically converted by the app into a 24,480-byte MP3. Independent FFprobe inspection reported 48 kHz, stereo, 96 kb/s and 2.04 seconds including encoder padding. The original duration metadata remained 2000 ms; the WAV was removed after frame and duration validation.
- Duration and stop-reason metadata were persisted for the synthetic recording. Its reason correctly indicated that historical stop information was unavailable.
- The synthetic test file was removed afterwards. Opening the app also started compression of older user WAV recordings.
- The MP3 share chooser opened; no recording was sent to another person.
- Notes were edited, saved, shown in the list and recovered after reopening playback.
- Swipe-to-reveal deletion showed a bin and required confirmation before removing the synthetic WAV and its note.
- Contact exclusion and compression builds were installed using an in-place APK update.

## Still requiring real-device checks

- Actual calls with each stop condition: manual stop, hang-up, hold, switching calls, two-hour limit and Shizuku disconnection.
- Contact exclusions with incoming/outgoing calls, national/international numbers, persistence after reopening, and manual recording of an excluded contact.
- Long-call recording completeness and the previously reported observation of a recording showing 59:59. The implementation has a two-hour limit; the reported large file was unavailable for inspection, so the cause was not established.
- Bluetooth, Wi-Fi calling, other device manufacturers and future firmware versions.
- Restart behavior, battery restrictions, interrupted conversion recovery and sharing into recipient apps.

If Android kills the process, recovery can identify an interrupted recording but cannot reconstruct the exact cause. Tests do not establish universal device or audio-routing compatibility.
