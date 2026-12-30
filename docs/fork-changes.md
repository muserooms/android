# Changes from the upstream repository

[日本語](ja/fork-changes.md)

This repository ([muserooms/android](https://github.com/muserooms/android)) is a fork of [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse).

The working branch is `main`. The branch `upstream` holds the upstream repository's `main` as it is. The upstream `main` is merged up to PR #43 (commit `a64acb5`). This fork also takes in PR #39 (the app side of the v0.3.0 candidate), which the upstream repository has not merged yet. To see the whole difference, run `git diff upstream main`.

The changes that the upstream repository does not have are listed below by category. The "Location" column is a path relative to `app/src/main/java/io/github/muserooms/`.

## Target device

| Change | Location |
| --- | --- |
| Runs on an Echo Show 5 1st generation (`checkers`) with LineageOS 18.1. The upstream repository targets the 2nd generation (`cronos`) | README |
| Kiosk. When the app is the device owner, it locks the screen to this app. The class that is registered as the device owner, `io.github.muserooms.kiosk.KioskAdminReceiver`, must keep its name: renaming it would break the registration | `kiosk/Kiosk.kt`, `res/xml/kiosk_device_admin.xml` |
| An overlay that hides the system bars by setting their height to 0 | [muserooms/echo](https://github.com/muserooms/echo) `overlays/nobars/` |
| A key layout for the microphone button on top of the device | [muserooms/echo](https://github.com/muserooms/echo) `scripts/gpio-privacy-button.kl` |
| The app calculates the screen layout, and the size of the room videos and widgets that Muse makes, from the device's screen size. At 960×480 the result is the same as before | `screen/ScreenGeometry.kt`, `screen/DisplayGeometry.kt` |

## Standby screen and the avatar's room

| Change | Location |
| --- | --- |
| The standby screen shows the room video that Muse made. It uses a day video and a night video, a 1440×480 panorama that moves slowly sideways, and short videos for each call state | `ui/RoomView.kt`, `service/RoomControls.kt` |
| The app uses the generated video as it is. It does not cut the character out and composite it onto a background. The instructions given to Muse also state this rule | `service/RoomControls.kt` |
| The instructions tell Muse to decide what to make together with the user before it generates a video. Muse asks "does this look OK?" and starts only after the user agrees. The same applies when Muse remakes a video | `service/RoomControls.kt` |
| The instructions start with three conditions that come before everything else: the character's size, a matching framing of the full background, and a matching character design. A video that misses any one of them is made again. For the body's size, a difference from the reference of up to about 6% of its height (24 px on this screen) counts as the same, and a clip is remade at most twice, so it does not use too many tokens | `service/RoomControls.kt` |
| Removed the upstream standby motion (`StandbyMotion.kt`) | — |
| The Muse mark at the top left shows connected, disconnected and suspended. While Muse uses a device command, and while it listens, the color inside the mark moves | `ui/MainActivity.kt`, `service/MuseBusy.kt` |
| When Muse's VM is suspended, the app shows a video of Muse sleeping and a quiet notice. The reconnect loop does not wake the VM | `ui/MainActivity.kt`, `service/MuseRoomsRuntime.kt` |
| While the device rests, the screen brightness goes down to 10% | `ui/MainActivity.kt` |

## Widgets, notices and spaces

| Change | Location |
| --- | --- |
| Small panels (widgets) that Muse made are shown on the left and right of the standby screen. They can be stacked. Muse can send several files together in a zip, or update only the data ([widgets.md](widgets.md)) | `service/WidgetControls.kt` |
| Notes from `display.card` are shown as cards inside the widget stack | `service/WidgetControls.kt` |
| Notices. Muse remakes a widget at a set time ([notices.md](notices.md)) | `service/NoticeControls.kt` |
| When asked, the app opens a browser inside the app (WebView) in full screen. Besides muse.ai spaces, it can open any site, and the address bar can navigate and search. Muse can also read the page, click, type, scroll and go back. The user can switch between letting Muse operate it and operating it themselves | `service/SpaceControls.kt`, `service/BrowserControls.kt`, `ui/MuseWebPanel.kt` |

## Calls

| Change | Location |
| --- | --- |
| Tapping Muse starts a conversation. Tapping during a call interrupts Muse. Tapping the left or right side opens the widget on that side | `ui/MainActivity.kt` |
| The conversation is shown as captions on a frosted-glass card. Muse's latest reply is shown brighter, and new lines slide up from the bottom | `ui/MainActivity.kt` |
| The light at the screen edge spreads with the volume of the voice that is speaking and the voice that is heard | `ui/MainActivity.kt`, `service/VoiceLevel.kt` |
| During a call the screen is split into left and right, and a widget that Muse showed appears on one side | `ui/MainActivity.kt` |
| The hang-up button is shown at the bottom right. A few seconds before the call ends, its color warns the user | `ui/MainActivity.kt` |
| Saying only an end word such as "goodbye" ends the call | `service/EndWords.kt` |
| `sound.speak` plays an MP3 of Muse's own text-to-speech voice outside a call, and the room shows the `speak` loop while it plays. It plays at the call volume, as Muse's voice in a conversation, and the phone's music goes down meanwhile. Muse uses it only to tell the owner something, for example that what it was making is ready (`muserooms.call` is for a conversation). Before either, Muse can check whether the owner is nearby (`phone.nearby`). It is an app command, not the SDK's | `service/MuseRoomsRuntime.kt`, `ui/MainActivity.kt` |
| `muserooms.call`: Muse calls the owner when it wants to talk something over. The ring card shows the avatar's name and the topic, and Muse's recorded call-out (an MP3 with what it is about, concisely, as a yes-or-no question). Muse writes the same words in the chat first, so the chat's log starts from the call. When the message ends, the microphone opens for 15 seconds under the ring card. When the first words are a yes (sure, yes, OK) with nothing that puts it off (wait, busy, later; "Sure, what's up?" counts), that same call goes on as the conversation (one session); a no, anything else or silence ends the call. The answer button starts it at once, with no answer needed. Nothing from the room reaches Muse while the message plays | `service/MuseRoomsRuntime.kt`, `service/CallCoordinator.kt`, `service/OwnerAsk.kt`, `ui/MainActivity.kt` |
| Saying only a set phrase such as "Hey Muse, next song" or "Show the weather forecast" performs the action without opening the conversation screen, then ends the call. Users can also ask Muse to register phrases ([quick-actions.md](quick-actions.md)) | `service/QuickActions.kt`, `service/QuickMusic.kt` |
| End-of-call notifications that could not be sent are sent again later (from upstream PR #39) | `service/PendingEndCalls.kt` |
| The app loads the pairing information before connecting, so calls start sooner | `service/MuseRoomsRuntime.kt` |
| The app opens the microphone at its real sample rate (16 kHz on the Echo Show 5), and the SDK converts it to 24 kHz. Android's resampling by linear interpolation tends to miss "Hey Muse" said with Japanese pronunciation | `service/AudioCaptureLoop.kt` |
| When a call does not finish closing (for example, while it waits for name resolution) for more than 8 seconds, it no longer blocks the next call or wake word listening | `service/MuseRoomsRuntime.kt` |
| The log and the service dump record why the app is not listening for the wake word, near-miss scores, and why a connection failed. Debug builds can write out the audio passed to the detector (`ACTION_MIC_TAP`) and score a WAV file (`ACTION_WAKE_TEST`) | `service/AudioCaptureLoop.kt`, `service/MicTap.kt` |
| A wake word of the owner's own that reacts to their voice. It is recorded on the Echo Show, and Muse trains it with [muserooms/wakeword](https://github.com/muserooms/wakeword) and adds it | `voice/`, `service/WakeWords.kt`, `service/WakeWordSetup.kt`, `service/WakeWordCommands.kt` |
| A switch lets the user talk only while a chosen device is connected over Bluetooth ([phone-gate.md](phone-gate.md)) | `service/PhoneGate.kt` |
| Music streamed from a device over Bluetooth is shown on a now-playing card. Muse can control it and check the play queue ([bluetooth-music.md](bluetooth-music.md)) | `service/BluetoothMusic.kt`, `service/BluetoothMusicModel.kt`, `service/MediaControls.kt` |
| During a conversation the music volume is lowered, and Muse's voice and the sound effects play at the same volume on the call audio stream ([bluetooth-music.md](bluetooth-music.md)) | `service/CallVolume.kt` |
| An overlay that enables Bluetooth album art (AVRCP cover art) | [muserooms/echo](https://github.com/muserooms/echo) `overlays/bt-coverart/` |
| The connect and disconnect sounds play from `res/raw`. The sound files are in the repository, marked as Meta's copyrighted works | `audio/AndroidAudioEngine.kt` |

## Top button and resting screen

For details, see [top-button.md](top-button.md).

| Change | Location |
| --- | --- |
| A short press of the top button puts the screen to rest. A long press turns the microphone off | `ui/MainActivity.kt`, `service/AudioCaptureLoop.kt` |
| The app reads the microphone switch state from sysfs. Right after the microphone is turned off, the screen edge glows red | `service/AudioCaptureLoop.kt` |
| On an error, the red screen edge is shown only for 8 seconds after the error. The message stays | `ui/MainActivity.kt` |
| Widgets, the now-playing card and the last-conversation card now have the same frosted glass (a blurred room video) behind them as the conversation card. Muse is told to make widget page backgrounds transparent or lightly tinted | `ui/MainActivity.kt`, `service/WidgetControls.kt` |
| The last-conversation card and the conversation card share one window (frosted glass and frame). Tapping the last-conversation card keeps the window and changes only its content to the conversation | `ui/MainActivity.kt` |
| The time until a call ends in silence is counted from when Muse's reply has finished playing. When the conversation reaches its limit while Muse is still speaking, the app waits until Muse finishes (up to 2 minutes). SDK v0.6.5 | `gradle/libs.versions.toml` |
| The conversation limit changed from 5 minutes to 30 minutes. A silent conversation still ends after the silence time, as before | `service/MuseRoomsRuntime.kt` |
| When nobody touches the device for a while, it rests in the same way as when the button is pressed. In this case the app still listens for "Hey Muse" while resting | `ui/MainActivity.kt` |

## Connection

| Change | Location |
| --- | --- |
| The SDK's `GadgetService` handles the control connection. The upstream repository connected in a loop inside the app | `service/MuseRoomsRuntime.kt`, `service/LinkCoordinator.kt` |
| When Wi-Fi comes back, the app reconnects at once. There is no reconnect button. The app shows a text notice only when it is still disconnected after 2 minutes | `service/MuseRoomsRuntime.kt` |
| When the pairing is gone, the app deletes the previous owner's data | `service/MuseRoomsRuntime.kt` |
| Crash reports are not sent by default | `service/MuseRoomsRuntime.kt` |

## Settings screen

| Change | Location |
| --- | --- |
| Settings open from the Muse mark. The button on the home screen was removed | `ui/MainActivity.kt` |
| The items are listed together: the time until the device rests automatically (can be off), the time until a call ends in silence, whether "Hey Muse" starts a conversation, and the switch and device for talking only while a chosen device is connected | `ui/MainActivity.kt`, `res/values*/strings.xml` |
| The user can choose the size at which room videos are generated. With "½ (scaled up)", Muse makes a video at half the width and height, and the device shows it scaled up 2 times. This saves Muse's usage quota | `service/SceneSize.kt`, `service/RoomControls.kt`, `ui/MainActivity.kt` |

Home Assistant settings under Voice control let registered [quick actions](quick-actions.md) switch devices on or off or toggle them. `service/HomeAssistant.kt` uses OkHttp directly.

## SDK and dependencies

For details, see [sdk.md](sdk.md).

| Change | Location |
| --- | --- |
| The SDK is the fork [muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android), taken from JitPack. The upstream repository uses nuitsjp/muse-gadget-android | `gradle/libs.versions.toml` |
| Dependency versions are collected in the Gradle version catalog | `gradle/libs.versions.toml` |
| With `museGadgetSdkDir` set, the app builds with a local copy of the SDK | `settings.gradle.kts` |
| The differences from the official SDK are listed ([muse-sdk-gaps.md](muse-sdk-gaps.md)) | `docs/`, `docs/ja/` |

## Development

| Change | Location |
| --- | --- |
| GitHub Actions runs the build, tests and lint. Actions are named by major version, and their commits are pinned in a lockfile. Dependabot updates dependencies | `.github/` |
| Added tests. They cover talking only while the set device is connected, Bluetooth music, end words, resending, widget zips, notice schedules and more | `app/src/test/` |
| Every document is in English and Japanese: English in `README.md` and `docs/`, Japanese in `docs/ja/`. The working rules are in AGENTS.md | `README.md`, `docs/`, `docs/ja/`, `AGENTS.md` |
| The website and the Cloudflare deployment from the upstream repository are not in this repository, because the upstream repository moved them to a separate repository | — |

## Meta's works, and what is not in the repository

The Muse logo and the connect and disconnect sounds are in the repository, marked as copyrighted works of Meta Platforms, Inc. (see [third-party-notices.md](third-party-notices.md)). `app/src/debug/` stays on your own machine.
