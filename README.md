# SMS Desk

A private SMS app for India (id `net.smsdesk`, site smsdesk.net). It shows every sender ID as it arrived and flags look-alikes of your bank, sorts messages into People, Transactions, Updates, Offers and Starred, pulls reminders (bills, trips, OTPs) out of SMS, and shows bank balances per account and card on a Finance page.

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
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk, id net.smsdesk.debug
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk, id net.smsdesk
```

### Release signing

The release build is signed only when these four properties are set in `~/.gradle/gradle.properties` (outside the repo):

```properties
SMSORG_STORE_FILE=/absolute/path/to/your-release-key.jks
SMSORG_STORE_PASSWORD=...
SMSORG_KEY_ALIAS=your-key-alias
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

## Moving from the old app id

Up to 0.3.1 the app was `com.example.smsclone`. Android treats the new id as a new app, so its own data (pins, stars, moves, rules, blocked senders, the bin, settings) moves over through a backup file. The SMS themselves stay in the phone's store.

1. In the old app (0.3.1 or later): Settings › Backup › Back up now, to a folder outside any synced cloud folder.
2. Install SMS Desk next to it, open it, and make it the SMS app.
3. Settings › Backup › Restore, pick the file. Check pins, stars, rules and the blocked list against the old app.
4. Turn off the old app's notifications; uninstall it once you are happy. Until then you can switch back to it.

## Tests

`e2e/run.sh` runs the full suite on an emulator (`e2e/README.md`). Never run it against a real phone: some tests delete chats.
