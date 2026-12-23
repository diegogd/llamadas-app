# Llamadas

Local Android call recording with Shizuku. Automatic recording, contact exclusions, automatic MP3 compression and saved stop reasons. No root required; keeps your existing phone app.

**Experimental development build.** The interface is currently Spanish. Android 12+ is required, and capture compatibility depends on the device and firmware.

[Download APK](https://github.com/diegogd/llamadas-app/releases/latest) · [Installation guide](https://diegogd.github.io/llamadas-app/) · [Guide in this repository](docs/index.md) · [Assistant guide](CLAUDE.md)

## Install

1. Install [Shizuku](https://shizuku.rikka.app/download/) and follow its [official setup guide](https://shizuku.rikka.app/guide/setup/) to start it through wireless debugging or ADB.
2. Download `llamadas-0.3.0-debug.apk` from the latest release's **Assets** and install it. Alternatively: `adb install -r llamadas-0.3.0-debug.apk`.
3. Open **Llamadas**, allow notifications and optionally contacts, tap **Conectar Shizuku**, and authorize Llamadas in Shizuku.
4. Make a short answered telephone call and check the recording notification. End the call, wait for compression, then play the result to verify both voices.

Restart Shizuku after rebooting the phone, then reopen Llamadas. Updates must use the same signing certificate to retain app data. **Uninstalling or clearing storage deletes private recordings and notes.** Export important recordings first.

The [complete installation guide](docs/index.md) covers wireless pairing, USB setup, APK installation, permissions, updates, daily use and troubleshooting. Only record calls you are entitled to record; the app plays no announcement to the other person.

## Features

- Automatic recording when a system telephone call connects; manual start and stop, including a persistent stop notification.
- **Contactos sin grabación automática:** a local group excluded from automatic recording. Manual recording remains available. All current numbers are saved when a contact is added; remove and add it again after changing its numbers. Hidden numbers cannot be matched.
- Timestamp and contact name in filenames; falls back to the phone number or a private-number label.
- Automatic stereo MP3 compression at 96 kb/s: about **43 MB per hour**. Temporary PCM WAV capture uses about **691 MB per hour**. MP3 frames and duration are checked before deleting the WAV; conversion failures retain the original. Opening the app retries pending conversions and processes older WAVs.
- Saved stop reasons: manual stop, call state changes, two-hour limit, capture failures and recovered interruptions. Historical reasons for older recordings cannot be reconstructed.
- Playback, seeking, sharing, and swipe-to-reveal deletion with confirmation.
- Editable notes, saved locally and kept across WAV-to-MP3 conversion. Notes are not embedded in shared audio.
- No Internet permission, analytics or cloud backups. Audio and metadata stay in app-private storage unless explicitly shared.
- Interrupted WAV header recovery. Durations above one hour use `hours:minutes:seconds`.

## Limits and compatibility

- Android 12+; initial device testing used a Nothing A059P on Nothing OS 5 / Android 17. See [VALIDATION.md](VALIDATION.md) for what was actually checked.
- Maximum two hours per recording. A call put on hold closes the recording; resuming can create another file. Manual stop suppresses automatic restart for that same call.
- Requires 50 MB free to start, but long recordings need substantially more temporary storage before compression.
- Unanswered calls and self-managed VoIP calls such as WhatsApp are outside the automatic recording scope.
- Bluetooth, Wi-Fi calling, simultaneous calls and other devices require further testing. Internal Android APIs and shell permissions may change after system updates.
- If Android terminates the process, the app can mark a recovered interruption but cannot determine the precise cause of termination.
- Releases currently use the maintainer's local debug certificate. Keys are not published. Builds from other machines generally use a different certificate and cannot update an existing release installation directly. A stable distribution signing strategy is still pending.

## Build

Use Java 17+, Android SDK 37 and the included Gradle wrapper. Set the SDK path in an untracked `local.properties` (`sdk.dir=/your/android/sdk`) or configure your SDK environment.

```sh
git clone https://github.com/diegogd/llamadas-app.git
cd llamadas-app
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows: use `gradlew.bat`. Android Studio can also open the project. Build output is `app/build/outputs/apk/debug/app-debug.apk`; reports are under `app/build/reports/`. Do not commit generated files, signing keys or private recordings.

## Architecture

| Component | Responsibility |
| --- | --- |
| `CallMonitor` | Observe Telecom call state; automatic starts and contact exclusions. |
| `RecordingService` | Capture lifecycle, foreground notification and saved stop reason. |
| `ShellRecorder` | Shizuku shell Binder service; `VOICE_CALL` capture to an app-supplied descriptor. |
| `CompressionService`, `Mp3Exporter`, `Mp3Archive` | Local background conversion and validation before removing WAV. |
| `RecordingFiles`, `WavHeader` | File naming, PCM format and interrupted-file recovery. |
| `RecordingInfo`, `RecordingNotes` | Persistent stop reasons, durations and notes. |
| `RecordingProvider` | Read-only sharing of completed files with temporary URI permission. |
| `MainActivity` | Connection, recording controls, exclusions, playback and file management. |

The APK does not declare `RECORD_AUDIO` or `CAPTURE_AUDIO_OUTPUT`: capture occurs under Shizuku's shell identity, which checks its own audio permissions. Ordinary microphone access does not enable this capture path.

## Tests and support

The unit tests cover WAV format, invalid sizes, filename cleanup, MP3 conversion, cancellation, truncated input, MP3 frame/duration validation and preservation of the WAV when validation fails. Android Lint also runs. Device checks and remaining gaps are recorded in [VALIDATION.md](VALIDATION.md).

For installation assistance or code changes using an AI assistant, start with [CLAUDE.md](CLAUDE.md). To report a problem, [open an issue](https://github.com/diegogd/llamadas-app/issues) with device model, Android/app versions, Shizuku status, call type and stop reason. Remove personal data; do not upload private recordings.

## Dependencies and notices

- [Shizuku API / Provider](https://github.com/RikkaApps/Shizuku-API) 13.1.5, MIT.
- [jump3r](https://codeberg.org/RaphiMC/jump3r) 1.0.6, LGPL-2.1-or-later. Original source archive and license are included under `third_party/jump3r/`; `Mp3Encoder.java` is an Android adapter based on Ken Händel's module wiring and is also LGPL-2.1-or-later.
- AndroidX annotations, Apache-2.0, used transitively at compile time.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). License texts are bundled in APK assets. No additional license for the application's own code is granted by this README.

Technical references: [Android AudioRecord](https://developer.android.com/reference/android/media/AudioRecord), [scrcpy audio capture](https://github.com/Genymobile/scrcpy/blob/master/doc/audio.md). [ShizuCallRecorder](https://github.com/kitsumed/ShizuCallRecorder) was investigated for feasibility; this project implements its own recording service and does not include that project's code.
