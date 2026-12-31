# Install

[日本語](ja/install.md) · [简体中文](zh-CN/install.md) · [繁體中文](zh-TW/install.md)

Steps to install and pair MuseRooms, for people who use it. To build it yourself, see [development.md](development.md).

## What you need

- An Echo Show 5, 1st or 2nd generation. Unlock it, install Android 11 or later (MuseRooms is tested on LineageOS 18.1), and turn on USB debugging in Developer options. This repository does not cover how to unlock the device. For everything after that, from installing LineageOS to making the device a kiosk, follow the guide in [muserooms/echo](https://github.com/muserooms/echo); it also installs MuseRooms.
- A computer that can run `adb` (Android SDK Platform-Tools).
- A Muse account and the Muse app on your phone.

## Install the APK (recommended)

We recommend installing the signed APK from [GitHub Releases](https://github.com/muserooms/android/releases). GitHub Actions builds and signs the release APK.

1. Download `muse-rooms-vX.Y.Z.apk` and `SHA256SUMS` for the version you want into the same folder.
2. Check that the file is not broken. If it prints `OK`, the file is fine.

   ```sh
   shasum -a 256 -c SHA256SUMS
   ```

3. Connect the Echo Show over USB, then install and start the app.

   ```sh
   adb install -r -g muse-rooms-vX.Y.Z.apk
   adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
   adb shell am start -n io.github.muserooms/io.github.muserooms.ui.MainActivity
   ```

The release APK is signed with the certificate below. To check it, compare it with the SHA-256 that the Android SDK's `apksigner verify --print-certs muse-rooms-vX.Y.Z.apk` prints.

```text
e901ffb4561804868e9d433bbaf5b4e73bc75b933afba733fa42d6f426b0cd18
```

## Setup and pairing

When the app starts, the screen guides you through the setup.

1. Make an SDK token (`mgst_…`) at [gadgets.muse.ai](https://gadgets.muse.ai/settings/sdk-tokens).
2. Register the token. Enter it on the screen, or send it over ADB with `set-sdk-token.sh --open-pairing` (macOS, Linux) or `set-sdk-token.ps1 -OpenPairing` from [muserooms/echo](https://github.com/muserooms/echo) (Windows). The script hides the token while you type it, so it does not stay in your shell history.
3. In the Muse app on your phone, turn on Settings > Devices > Developer mode > Allow community devices. Add the `MuseGadget…` device shown on the screen.
4. Choose a passcode (4 to 8 digits) for opening the settings. If you choose "Later", you can set it in the settings.

When you finish, the standby screen appears. Say "Hey Muse" or tap the screen to talk. For how to use it, see [user-guide.md](user-guide.md).

When you pair again with the same Muse, you can still choose the side chats made on the device, and the chat you had chosen is used again. You can change it under "Chat" in the settings. With another Muse, those side chats are not listed.

## Update

The app checks GitHub Releases for a new version 3 minutes after it starts and then every 6 hours. When there is one, the standby screen shows "New version: vX.Y.Z" at the bottom. Tap it to open the settings.

In the settings, "Update" under "System" shows the current version and its date, or the new version and its date. "What's new" below it tells what changed ([whats-new.md](whats-new.md)). "Check" checks now, and "Update" installs the new version. The app starts again when it is done. It never installs during a conversation; it waits for the conversation to end. You can also ask Muse "is there an update?" or "update the app" (`muserooms.update`).

After an update, the app tells Muse once in the Echo Show's own chat (the one notices use) that MuseRooms was updated, and asks it to read the room's guides again. Muse then answers about the room's features from the new version. The message holds only the version numbers.

When "Automatic updates" is "Daily", the app installs a new version by itself at the set time (3:00 at first). It is "Daily" at first. Set it to "Off" to get only the notice. It waits while you are on a phone call or talking with Muse, and installs after.

The app can update itself only when the release APK is installed and the app is the device owner (kiosk). In an app you built yourself, or one that is not the device owner, "Update" and "Automatic updates" cannot be pressed.

The app installs the APK only when all of these hold. If any one fails, it does not install it.

- The APK's SHA-256 matches the release's `SHA256SUMS`.
- The APK is this app, and its version is newer.
- The APK is signed with the same certificate as the installed app.

To update by hand, install the APK of the new version over the old one with the same command. Pairing, settings, room videos and widgets stay as they are.

```sh
adb install -r -g muse-rooms-vX.Y.Z.apk
```

When an update adds setup items, the app shows only the new items once after the update.

## Switch from v0.1.x

From v0.2.0 the application ID is `io.github.muserooms` (v0.1.x was `jp.nuits.echomuse`). To Android it is a different app, so v0.1.x cannot update itself to v0.2.0. Even if v0.1.x shows "New version v0.2.0", its Update button does not install it.

1. If you made it a dedicated machine, follow the "stop it for good" steps in [kiosk.md](kiosk.md) while v0.1.x is still installed.
2. Uninstall v0.1.x. The pairing, settings, room videos, widgets and passcode do not carry over.

```sh
adb uninstall jp.nuits.echomuse
```

3. Install v0.2.0, starting from "Install the APK". Register the SDK token and pair again, and if you want a dedicated machine, follow [kiosk.md](kiosk.md) again.

## Switch from an APK you built yourself

You cannot install an APK with a different signature over the old one. To switch from an APK you built yourself (a debug build, for example) to the release APK, uninstall it first. Uninstalling removes the pairing, settings, room videos, widgets and passcode. If you made MuseRooms a dedicated machine, first follow the "stop it for good" steps in [kiosk.md](kiosk.md).

```sh
adb uninstall io.github.muserooms
```

Then start again from "Install the APK".

## If you forget the passcode

You can clear it over ADB. After you clear it, anyone can open the settings, so set it again in the settings.

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a io.github.muserooms.ACTION_RESET_PIN
```
