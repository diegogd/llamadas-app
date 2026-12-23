# Assistant guide

## Project

Llamadas is an experimental Android 12+ call recorder. Java 17, Android SDK 37, Gradle wrapper, Shizuku 13.1.5, jump3r 1.0.6. Package: `es.diego.llamadas`. UI strings are currently Spanish; public documentation is English.

Read `README.md`, `docs/index.md`, `THIRD_PARTY_NOTICES.md` and `VALIDATION.md` before installation or changes. The installation guide is the source of truth for user support. Never describe untested device compatibility as verified.

## Installation support

1. Identify phone model, Android version and whether Shizuku is installed/running.
2. Follow the official Shizuku setup guide linked in `docs/index.md`; restart it after reboot.
3. Download the APK from this repository's GitHub Releases assets, not an arbitrary mirror. The repository source ZIP is not an APK.
4. With explicit user authorization to install, use `adb devices -l`, select the intended device and run `adb -s SERIAL install -r APK_PATH`.
5. Preserve the existing signing identity. Never uninstall or clear app storage to work around an update error without explaining the data loss and obtaining explicit authorization.
6. Open Llamadas, allow notifications, optionally contacts, connect Shizuku and authorize the app. A short real call is needed to verify both voices. Do not place calls or share audio without permission.
7. For failures, inspect the saved stop reason and compression message. Do not collect private recordings, phone numbers or full personal logs by default.

## Build and validate

Use Java 17+ and Android SDK 37. Set `sdk.dir` in an untracked `local.properties`, or configure the SDK environment on the build machine.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Read the test and lint reports under `app/build/reports/`. Debug signing keys differ between machines; a newly built APK may not update a release APK. Never commit signing keys, local SDK paths, recordings, personal logs or generated build outputs.

## Architecture and invariants

- `CallMonitor`: system call callbacks and automatic start. Excluded contacts block automatic capture only; manual recording remains available.
- `RecordingService`: foreground capture lifecycle and persistent stop reasons.
- `ShellRecorder`: Shizuku shell process, `VOICE_CALL` capture to an app-supplied descriptor. Never accept arbitrary destination paths or remove its permission checks.
- `CompressionService`, `Mp3Exporter`, `Mp3Archive`: background WAV-to-MP3 conversion. Keep the WAV until MP3 frame validation and duration checks succeed. Failures must preserve recoverable audio. Keep partial output out of the recording list.
- `RecordingFiles`, `WavHeader`: PCM format, file naming and interrupted WAV recovery. Do not treat MP3 as WAV during recovery.
- `RecordingInfo`, `RecordingNotes`: metadata and notes must survive format changes.
- `RecordingProvider`: share only completed recording files, read-only, with narrow temporary URI grants. Preserve path validation.
- `MainActivity`: recording controls, contact exclusions, playback, sharing and confirmed deletion.

The app has no Internet permission. Keep processing local. Do not add analytics, uploads or backups without user direction. Maintain third-party license notices and bundled jump3r source. Test capture/compression/recovery changes with meaningful unit tests and device checks where available; distinguish synthetic tests from real calls in `VALIDATION.md`.

## Publishing

Keep versionCode/versionName in `app/build.gradle.kts` consistent with the release tag. Build and validate first. Publish APKs as GitHub release assets, include SHA-256 checksums, and identify debug builds clearly. Never publish a private signing key. Maintain a consistent certificate for future upgrades; obtain the existing signer locally rather than inventing a replacement. User authorization is required to publish a new release or modify external resources unless the current task already authorizes it.
