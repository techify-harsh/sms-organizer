# SMS Organizer (clone)

An Android SMS app built to replace Microsoft SMS Organizer, which is being shut down. It sorts messages into People, Transactions, Updates, Offers and Starred, pulls reminders (bills, trips, OTPs) out of SMS, and shows bank balances per account and card on a Finance page.

This is for personal use. It is not on the Play Store and is not supported for anyone else.

English only. Android 8 (API 26) and up; built for Android 16 (targetSdk 36), tested on Android 16 and 17.

## Nothing leaves the phone

The app has no internet permission. Messages, categories, rules and the Finance data stay on the phone. Backup writes one file to a place you pick; it only goes anywhere if you move it.

## Permissions

| permission | why |
| --- | --- |
| SMS and MMS (read, receive, send, WAP push) | it is the default SMS app; Android gives these with the SMS role |
| Contacts | names and photos in place of numbers |
| Phone state | only on dual-SIM phones, to list the SIMs for sending |
| Notifications, vibrate | new message alerts |
| Exact alarms, run at boot | reminders and scheduled SMS fire on time, and survive a restart |
| Wake lock | optional "wake the screen" when a person or a code arrives (off by default) |
| Network state, foreground service | added by Android's WorkManager library for background jobs; the app makes no network calls |

## Build

Needs JDK 17 and the Android SDK (platform 36).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk, id com.example.smsclone.debug
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk, id com.example.smsclone
```

### Release signing

The release build is signed only when these four properties are set in `~/.gradle/gradle.properties` (outside the repo):

```properties
SMSORG_STORE_FILE=/absolute/path/to/sms-organizer-release.jks
SMSORG_STORE_PASSWORD=...
SMSORG_KEY_ALIAS=sms-organizer
SMSORG_KEY_PASSWORD=...
```

Without them the release build still works but comes out unsigned (`app-release-unsigned.apk`). Never put the keystore or the passwords in this repo. An update installs over the app only if it is signed with the same key: lose the keystore and the next version has to be a fresh install, which loses the app's own data.

Check a signed APK:

```bash
~/Library/Android/sdk/build-tools/36.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## Install

Install from a computer with `adb`:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

Then open the app and accept the prompt to make it the default SMS app.

Why adb: in India, Play Protect blocks apps that ask for SMS permissions when they are installed from a browser, a chat app or a file manager. An `adb install` is not blocked.

The debug and release builds have different ids, so they install side by side. Only one can be the default SMS app. Each keeps its own data (moves, stars, rules, bin); the SMS themselves are in the phone's store and both read them.

## Tests

`e2e/run.sh` runs the full suite on an emulator (`e2e/README.md`). Never run it against a real phone: some tests delete chats.
