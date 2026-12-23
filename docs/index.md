---
layout: default
title: Install Llamadas
---

# Your calls, stored on your phone

Llamadas is an experimental Android call recorder powered by Shizuku. It does not replace your phone app or require root. The app interface is currently in Spanish.

[Download the latest APK](https://github.com/diegogd/llamadas-app/releases/latest) · [Source code](https://github.com/diegogd/llamadas-app) · [Report a problem](https://github.com/diegogd/llamadas-app/issues)

## Before you start

- Android 12 or later.
- [Shizuku](https://shizuku.rikka.app/download/) installed and running.
- Enough free storage: recording temporarily uses about **691 MB per hour** before compression. The final MP3 uses about **43 MB per hour**. The app requires at least 50 MB free to start; this does not guarantee enough space for a long call.
- Compatibility must be tested on your device. Initial testing used a Nothing A059P running Nothing OS 5 / Android 17. Bluetooth, Wi-Fi calling, other manufacturers and future Android updates are not guaranteed.

Only record calls you are entitled to record. The app does not play an announcement to the other person. Check the rules that apply to your use.

## 1. Start Shizuku

Use the [official Shizuku setup guide](https://shizuku.rikka.app/guide/setup/) if your device's menus differ.

### Without a computer: wireless debugging

1. Install Shizuku from its official download page.
2. Enable Android **Developer options**. On most devices, tap **Build number** repeatedly under **Settings → About phone** until developer mode is enabled.
3. Connect to Wi-Fi. In Developer options, enable **USB debugging** and **Wireless debugging**.
4. Open Shizuku and choose **Pairing**. Allow its notifications so you can enter the pairing code.
5. In Android's Wireless debugging settings, choose **Pair device with pairing code**. Enter that code in the Shizuku pairing notification.
6. Return to Shizuku and tap **Start** under wireless debugging. Confirm that it reports that it is running.

Pairing normally only needs to be done once. Starting Shizuku must be repeated after rebooting the phone. Follow the official guide for manufacturer-specific restrictions.

### With a computer: USB / ADB

1. Install Google's [Android SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools).
2. Install Shizuku on the phone and enable Developer options and USB debugging.
3. Connect a data-capable USB cable and accept the debugging authorization on the phone.
4. Run:

```sh
adb devices
adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
```

The device must appear as `device`, not `unauthorized` or `offline`. Confirm in Shizuku that it is running. Depending on your shell, use `./adb` or `adb.exe` instead of `adb`. With multiple devices, add `-s SERIAL` to each ADB command.

## 2. Install the APK

### Directly on the phone

1. Open [the latest release](https://github.com/diegogd/llamadas-app/releases/latest).
2. Expand **Assets** and download `llamadas-0.3.0-debug.apk`. The source ZIP is not an installable app.
3. Open the APK. If prompted, allow **Install unknown apps** for the browser or file manager used to open it. You can turn this permission off afterwards.
4. Confirm installation and open **Llamadas**.

This is a development APK signed with the project's current local debug certificate, not a Play Store release. No signing keys are included in the repository. Do not disable system security checks to force an installation.

### Using ADB

Download the APK to your computer, then run:

```sh
adb install -r llamadas-0.3.0-debug.apk
adb shell am start -n es.diego.llamadas/.MainActivity
```

`-r` updates an existing installation while retaining app data, provided the signing certificate matches. If Android reports an incompatible signature, **do not uninstall as a first step**: uninstalling deletes private recordings and notes. Export important recordings first and use an APK signed with the same certificate when possible. A locally rebuilt debug APK will generally have a different signature on another machine.

The release includes `SHA256SUMS.txt`. Optionally compare the downloaded APK checksum with `shasum -a 256 llamadas-0.3.0-debug.apk` (macOS), `sha256sum llamadas-0.3.0-debug.apk` (Linux), or `Get-FileHash llamadas-0.3.0-debug.apk -Algorithm SHA256` (PowerShell). A checksum detects accidental file changes; it is not an independent publisher identity check.

## 3. Connect and grant permissions

1. Allow notifications. These show recording and compression activity and let you stop recording from the lock screen.
2. Allow contacts if you want contact names and the ability to select excluded contacts.
3. Tap **Conectar Shizuku** (Connect Shizuku).
4. In Shizuku's authorization prompt, allow Llamadas. If necessary, check Shizuku's list of authorized applications.
5. Wait for **Listo para grabar** (Ready to record).

Llamadas enables its `MANAGE_ONGOING_CALLS` operation through Shizuku to observe system telephone calls. Audio capture runs in the Shizuku shell service; the app does not request ordinary microphone permission. Keep the system's phone app as your dialer.

## 4. Make a short test call

1. Begin with a short, answered telephone call without Bluetooth or speakerphone.
2. **Grabar automáticamente** (Record automatically) is enabled by default. Recording starts when the call connects. Alternatively, tap **Grabar llamada** (Record call).
3. Check that the recording notification is visible. Tap **Detener** (Stop) to stop early, or end the call.
4. Wait for the compression notification to finish. Play the recording and verify that **both voices** are audible.
5. Check the displayed duration and **Parada** (Stop reason).

A successful installation does not prove that your device supports two-sided call capture. Test the audio before relying on the app.

## Everyday use

- **Automatic compression:** completed WAV recordings become stereo 96 kb/s MP3 files. Every MP3 frame and its duration are checked before the original WAV is deleted. A failure keeps the WAV. Opening the app retries pending conversions and processes older WAV recordings.
- **Excluded contacts:** open **Contactos sin grabación automática**, then **Añadir contacto**. All current phone numbers on that contact are saved locally. You can still tap **Grabar llamada** to record manually. Tap an entry to remove it. Remove and add the contact again if its phone numbers change. Hidden numbers cannot be matched to an excluded contact.
- **Manual stop:** stops automatic recording for that same call; use the button to restart manually if needed.
- **Long calls:** each recording is limited to two hours. Putting a call on hold closes the file; resuming can create another recording. Durations of an hour or more use `hours:minutes:seconds`.
- **Stop reasons:** the app saves manual stops, call state changes, the two-hour limit, capture failures and recovered interruptions. If Android kills the process, recovery can identify an interruption but cannot reconstruct the precise cause. Older recordings have no historical stop reason.
- **Notes:** open a recording and edit **Descripción**. Notes save locally and are not embedded in shared audio.
- **Sharing:** open a recording and choose **Compartir**. Saved MP3 files share directly. For a remaining WAV, choose MP3 or the original WAV.
- **Deleting:** swipe a recording left, tap the bin and confirm. Uninstalling or clearing app storage deletes all private recordings and notes.
- **After reboot:** restart Shizuku, then open Llamadas and reconnect. If Android force-stops Llamadas, open it again before the next call.

The app has no Internet permission and makes no cloud backups. Explicitly sharing an audio file sends it to the app you select. Export recordings you want to keep before uninstalling.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Shizuku does not start | Follow the official guide; check Wi-Fi, wireless debugging, pairing and background restrictions. |
| “Conecta Shizuku” stays visible | Start Shizuku, authorize Llamadas and tap Connect again. |
| No automatic recording | Check the automatic switch, excluded contacts, Shizuku and whether the app was force-stopped. Calls must be answered system telephone calls. |
| Silent audio or only one voice | Test without Bluetooth or Wi-Fi calling. Device audio routing or firmware may be incompatible. |
| WAV remains after a call | Check the compression message and free space; reopen the app to retry. Do not remove the only working audio file. |
| Recording stopped early | Read its stop reason; check for hold events, Shizuku disconnection and Android background restrictions. A recovered interruption does not identify its exact cause. |
| APK update fails | Check Android version, free space and signing certificate. Preserve recordings before considering uninstalling. |
| WhatsApp calls are not recorded | Self-managed VoIP calls are outside the supported automatic monitoring scope. |

When [reporting an issue](https://github.com/diegogd/llamadas-app/issues), include phone model, Android version, app version, Shizuku status, call type, approximate duration and the stop reason. Remove phone numbers, contact names and other personal information from screenshots or logs. Do not upload private call audio.

## For developers and assistants

See the [README](https://github.com/diegogd/llamadas-app#readme), [CLAUDE.md](https://github.com/diegogd/llamadas-app/blob/main/CLAUDE.md), and [validation record](https://github.com/diegogd/llamadas-app/blob/main/VALIDATION.md).
