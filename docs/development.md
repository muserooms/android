# Development

[日本語](ja/development.md)

This page is for people who build or change MuseRooms themselves. If you only want to use it, install the release APK with the steps in [install.md](install.md). The working rules (commits, documents, care in a public repository) are in [AGENTS.md](../AGENTS.md).

## Building

You need Git, JDK 17 or later, and the Android SDK (`platforms;android-35`). Set `ANDROID_HOME`, or write `sdk.dir=<path>` in `local.properties`. The SDK's native libraries are taken prebuilt from JitPack, so you do not need the NDK.

```sh
git clone https://github.com/muserooms/android.git
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
```

To build the SDK from a local clone instead of JitPack, write `museGadgetSdkDir=../muse-gadget-android` in `local.properties`. See [sdk.md](sdk.md) for details.

An APK you build yourself is signed with your own key. Its signature differs from the release APK, so neither can be installed over the other. To switch, see "Switch from an APK you built yourself" in [install.md](install.md).

Meta's sounds (`res/raw/earcon_*.wav`) and the Muse logo (`res/drawable/ic_wave.png`, the mark on the screen) are in the repository. The app icon (`res/drawable-nodpi/ic_launcher_foreground.webp`) is made from a picture of Jolly that Muse made, and is listed there too. They are copyrighted works of Meta Platforms, Inc., not under the MIT License ([third-party-notices.md](third-party-notices.md)). `app/src/debug/` holds only local settings and is not committed.

## Testing the screens

The unit tests also draw screens on the computer, with [Robolectric](https://robolectric.org) (Android 11, the size of the Echo Show 5) and [Roborazzi](https://github.com/takahirom/roborazzi). The first run downloads about 130 MB of Android.

- Start with `@RunWith(RobolectricTestRunner::class)` and `OnScreen()`: `show` puts a view up, `tap` presses what has a text, and `texts` tells what can be read. `FakeControls` stands in for the features and keeps what the screen asked of them.
- `view.looksLike("name")` compares the view with `app/src/test/screens/name.png`. When they differ, the test fails and the comparison is in `app/build/outputs/roborazzi/`.
- After a change that is meant, draw the pictures anew and look at each one before the commit: `./gradlew :app:testDebugUnitTest -Pscreens=record`. Use only made-up names and texts.
- Video, the frosted glass and web pages are not drawn there. Look at them on the Echo Show.

## Folders

| Path | Contents |
| --- | --- |
| `app/src/main/java/io/github/muserooms/service/` | The resident service. It keeps the app running, and each feature has a folder of its own. `MuseRoomsRuntime.kt` connects the classes of the features to each other: give a new job a class of its own instead of adding it there |
| `app/src/main/java/io/github/muserooms/base/` | Small parts any feature may use: work on the main thread later (`MainSteps.kt`), a round of a loop that may fail (`GoingOn.kt`), files written whole (`WholeFile.kt`) or encrypted (`SealedFile.kt`), the texts of the screen (`AppStrings.kt`), the checks of what Muse sends (`CommandArgs.kt`), the last events for `dumpsys` (`CallDiagnostics.kt`), and the made-up people and songs of the sample screens (`PreviewSamples.kt`). Nothing here uses another folder of the app |
| `app/src/main/java/io/github/muserooms/state/` | What the app knows at one moment, for the screen and for every feature: `MuseRoomsUiState.kt` with the stage and the phase of a conversation, the phone's calls (`PhoneCalls.kt`), why a conversation failed (`CallFailure.kt`), and the chats to talk in (`ChatTargets.kt`). The classes that change it are in the folders of the features. Nothing here uses another folder of the app |
| `app/src/main/java/io/github/muserooms/music/` | The music and its volume. The rest of the app uses `MusicPlayer.kt`, and only `Music.kt` knows which player that is. The one player so far is the phone's music over Bluetooth, `bluetooth/BluetoothMusic.kt`, which connects the classes of `music/bluetooth/` to Android: `PhoneMusic.kt` puts together what the screen shows, `MusicConnection.kt` connects to the phone's player and tries again, `MusicWord.kt` decides what to believe of what the phone says, `MusicOrders.kt` starts and stops the music, and `MusicCommands.kt` runs Muse's commands on it. `OtherPlayer.kt` runs the same commands on another player on the device, which `MediaControls.kt` finds. `MediaAccessService` stays in `service/`, because Android remembers the permission to see notifications by the class's full name |
| `app/src/main/java/io/github/muserooms/notice/` | Notices that come to the device, the same for every source (`Notice.kt`). `PhoneNotices.kt` takes them and hands them on: `ShownNotices.kt` shows them, `KeptNotices.kt` keeps them encrypted for Muse (`NoticeLog.kt` is what is in it), `NoticedApps.kt` has the apps and the owner's switches, `AppIcons.kt` gets the icons of their apps, and `CallNotice.kt` finds the ones about a call |
| `app/src/main/java/io/github/muserooms/notice/iphone/` | The iPhone's notifications and calls. They come through `AncsLink.kt` (the connection and its retries): `AncsSetup.kt` takes a connection to its first notification, `AncsAsks.kt` writes the questions one at a time, `AncsRadio.kt` picks BR/EDR or LE, `Ancs.kt` reads and writes Apple's format, and `AncsRouter.kt` decides what the notifications mean. These know nothing of Android; `AncsBluetooth.kt` does the Bluetooth, and `AncsClient.kt` connects the two. `IPhoneNotice.kt` turns what the iPhone tells into a `Notice` |
| `app/src/main/java/io/github/muserooms/notice/scheduled/` | The notices Muse schedules. `NoticeControls.kt` has the schedules now, `ScheduledNotice.kt` is one of them, `NoticeStore.kt` saves them, `NoticeCommands.kt` has Muse's commands, and `NoticeSender.kt` sends them to Muse when they are due |
| `app/src/main/java/io/github/muserooms/phone/` | The owner's phone and its calls. `OwnerPhone.kt` puts its parts together: `nearby/` (which phone it is, `ChosenPhone.kt`; talk only while it is connected, `PhoneGate.kt`; its Bluetooth connection, `PhoneWatcher.kt`, and reaching out to it, `PhoneReach.kt`; whether the owner is near, by its signal, `PhoneSignal.kt`), `calls/` (the hands-free connection, `HandsFree.kt`, and the calls of now and before), `sound/` (the sound of a call, both ways), `recording/` (recorded calls) and `contacts/`. These folders do not use the classes beside them. `OwnerCalls.kt` and `CallSources.kt` follow a call, and `PhoneCommands.kt` runs what Muse asks of the phone. `CallOut.kt` makes a call for Muse and `CallAside.kt` holds one while the owner talks to Muse. |
| `app/src/main/java/io/github/muserooms/talk/` | Talking with Muse. A conversation with Muse is `Conversation.kt` (start, end, hanging up), `CallTalk.kt` (what goes on in between), `FreshSessions.kt` (connecting to the VM) and `ActiveCall.kt` (which one is on now); a call from Muse is `MuseRing.kt`. `MuseSound.kt` plays Muse's sounds and `MuseSpeech.kt` the recorded voice, with the music lowered by `MusicUnderTalk.kt`. `LiveVideo.kt` is the picture of a video call. `chat/` is the chat a conversation goes to, and how it is changed (`ChatController.kt`). `quick/` has the quick actions, which run a short request without opening the conversation screen: `QuickActions.kt` has the registered phrases and the switches (`QuickStore.kt` saves them, `QuickCommands.kt` has the commands), `BuiltInPhrases.kt` and `QuickIntent.kt` read the phrases that work without registering, and `MusicOnce.kt` keeps a music command from running twice, as Muse hears the same words |
| `app/src/main/java/io/github/muserooms/wake/` | The microphone and the word that wakes Muse. `AudioCaptureLoop.kt` opens the microphone, `Hearing.kt` decides what becomes of each piece of sound, and `MicSharing.kt` notices when another app has the microphone. `WakeWords.kt` keeps the words, and `WakeWordSetup.kt` sets up the owner's own. `WakeSettings.kt` is what wakes Muse. `VoiceTaking.kt` opens the recording of a voice, and `VoiceRecorder.kt` has the recordings. How a word is recognized is in `voice/` |
| `app/src/main/java/io/github/muserooms/link/` | The connection to Muse, and who the device belongs to. The connection to Muse is `MuseLink.kt` (the control link and the events of the SDK's service) and `NetworkReturn.kt` (connecting when the network comes back). Over it, `AvatarRounds.kt` fetches the avatar. Pairing is `PairingWindow.kt` (the time in which a phone can pair) and `Pairing.kt` (from one owner to the next). `EndCallSender.kt` sends the end of a conversation again until Muse has confirmed it. `SavedOwner.kt` shows what is saved of the owner |
| `app/src/main/java/io/github/muserooms/command/` | What Muse can ask of the device. The commands Muse can send are made in `MuseCommands.kt`. `DeviceGuide.kt` tells Muse what this device is. A new feature for Muse is a `Feature` (`base/Feature.kt`) in the folder of what it is about: what it loads, its commands, those of them that work in quick actions (`base/QuickStep.kt`), its guide and what it keeps of the owner. It takes one line in the list of `Features.kt`, which also gives it what it needs of the running app (`FeatureHome.kt`). `OwnerData.kt` deletes what was the owner's when the pairing goes |
| `app/src/main/java/io/github/muserooms/ask/` | Asking the owner first, where Muse needs their permission. `MuseReadGate.kt` asks before Muse reads something of the phone or the surroundings, and `CommandPermissions.kt` opens the Android settings for a permission that is missing. `OwnerAsk.kt` holds the question that takes an answer said aloud, and `OwnerAnswers.kt` tells what the words answer, with those of each language in `JapaneseAnswers.kt`, `EnglishAnswers.kt` and `ChineseAnswers.kt`. `OwnerPin.kt` is the passcode. It uses only `base/` |
| `app/src/main/java/io/github/muserooms/room/` | The room Muse makes behind the cards. `RoomControls.kt` is its pictures and videos: `SceneStore.kt` keeps the files, `RoomCommands.kt` has Muse's commands, and `RoomGuide.kt` is what Muse reads about making them. `PinnedNotes.kt` keeps the note Muse pinned, and `ScreenRest.kt` is the screen at rest |
| `app/src/main/java/io/github/muserooms/widget/` | The widgets. `WidgetControls.kt` has the saved ones and which of them shows now; the other files are in [widgets.md](widgets.md) |
| `app/src/main/java/io/github/muserooms/browser/` | The browser, without its screen (`ui/browser/`). `SpaceControls.kt` is the page that is open, and `BrowserControls.kt` who works it. `BrowserActions.kt` and `PageScripts.kt` read and work the page, `WebAddress.kt` decides which addresses open, `BrowserCommands.kt` has Muse's commands and `BrowserGuide.kt` the guide |
| `app/src/main/java/io/github/muserooms/sensor/` | What the device senses around it: `Sensors.kt` has the light, the screen's brightness and whether the owner is near, now and over the last day (`SensorDiary.kt`, `SensorLog.kt`). `LightCommands.kt` has Muse's commands |
| `app/src/main/java/io/github/muserooms/files/` | Files for any feature. `VmFiles.kt` takes the files Muse made on its VM (`VmDownload.kt` reads them in parts), `Media.kt` tells what is in a picture or a video, and `Pictures.kt` loads a picture no finer than the screen can use. It uses no feature |
| `app/src/main/java/io/github/muserooms/update/` | Updates of the app. `AppUpdater.kt` runs an update, at the time the owner set (`UpdateTimes.kt`) or when asked. `UpdateCheck.kt` asks GitHub at most once a minute, `Releases.kt` finds and downloads it, and `kiosk/AppInstaller.kt` puts it on the device. `UpdateMoment.kt` tells whether an update has to wait, and `WhatsNew.kt` is what the owner reads about it. `UpdateNews.kt` tells Muse about an update |
| `app/src/main/java/io/github/muserooms/admin/` | The commands from ADB, for maintenance and for trying things out. `UiPreview.kt` makes the sample screens. A new command from ADB goes into the `Admin…Commands.kt` file of its group. `AdminCommandReceiver` stays in `service/`, because the scripts and the documents call it by its full name |
| `app/src/main/java/io/github/muserooms/ui/` | Screens. Standby, the room, widgets. The settings, the PIN pad and the cards that ask the owner are in `ui/settings/`, where `OwnerScreens` holds them together; how texts, buttons and pills look (`Look.kt`), the card of every question (`MuseCard.kt`) and other parts any screen uses are in `ui/common/`, the frosted glass behind the cards is in `ui/glass/`, and the browser is in `ui/browser/` (`Browser`, with the bar in `BrowserBar` and the pages in `WebPages`). What shows for a state is decided by plain classes without views: `ScreenPlan.kt` (which layers show, and where Muse stands; `ScreenLayers.kt` alone says in which order they lie), `room/SceneLoop.kt` (which of Muse's loops plays) and `status/EdgeLight.kt` (the light at the screen edge). A part of the screen gets the controls of the features it uses (`TalkControls`, `PhoneControls`, `PairingControls`, `WakeControls`; `service/ScreenControls.kt` makes them) instead of calling `MuseRoomsRuntime`. `MainActivity.kt` builds the parts and connects them: give a new part a class of its own instead of adding it there |
| `app/src/main/java/io/github/muserooms/ui/standby/` | The standby screen: the clock and the date (`HomeClock`), the line at the bottom (`StandbyNotice` decides what it says, `NoticePill` shows it), the talk card, the music card and its playlist, the widget card and its stack, and the phone's notifications. `StandbyScreen` builds them and settles who makes room for whom; `MainActivity` tells it what else the screen shows |
| `app/src/main/java/io/github/muserooms/ui/mark/` | Muse's mark: what it tells (`MarkState`), how it is drawn (`MarkArt`) and how it moves (`MuseMark`) |
| `app/src/main/java/io/github/muserooms/ui/rest/` | The screen at rest: when it rests and what wakes it (`RestKeeper`), and the dimming |
| `app/src/main/java/io/github/muserooms/ui/input/` | What a tap, a swipe, the Back key and the top button do. These only decide; `MainActivity` does it |
| `app/src/main/java/io/github/muserooms/ui/status/` | What shows for a moment over any screen: the volume, the hint at the mic button, the result of a command, and the light at the screen edge |
| `app/src/main/java/io/github/muserooms/ui/call/` | Calls. The conversation with Muse (`CallScreen`), its window with the captions (`ConversationWindow`, which takes its words from the caller), the widget beside it, and the card for a call from the phone or from Muse. `MainActivity` builds them and passes on the state |
| `app/src/main/java/io/github/muserooms/ui/room/` | The room behind the cards, which `RoomView.kt` puts together: which clip plays (`SceneClips`), the player and its watchdog, how the scene fits the screen and slides sideways (`ScenePan`, `PanTouch`), the avatar's round frame, and the frame held while clips change |
| `app/src/main/java/io/github/muserooms/ui/setup/` | The setup screens, and which of them an update added (`SetupProgress`), and the permissions asked at the start (`AppPermissions`) |
| `app/src/main/java/io/github/muserooms/screen/` | Sizes and positions computed from the device's screen size. Also used for the sizes of things Muse makes |
| `app/src/main/java/io/github/muserooms/device/` | What is tuned for one model: the size of the screen's texts and buttons, its brightness at rest, how the microphone is opened and how Muse's voice is played (`DeviceProfile.kt`). See [Tuning for a model](#tuning-for-a-model) |
| `app/src/main/java/io/github/muserooms/kiosk/` | The kiosk, and installing a newer version of the app. `Kiosk.kt` locks the screen while the kiosk is on; `DeviceManager.kt` is who manages the device, today this app as Android's device owner |
| `app/src/main/java/io/github/muserooms/audio/` | How loud everything is, and the sound effects, such as the connect and disconnect sounds. `CallVolume.kt` turns the music down while Muse talks and back up afterwards. Muse's voice goes out by `VoiceOutput.kt`, at a volume that fits the music (`VoiceVolume.kt`, `VoiceSteps.kt`, `LoudVoice.kt`). `PhoneQuiet.kt` keeps the phone's music from playing where it should not. `MicLoan.kt` lends the microphone of the wake word to a phone call. Nothing here uses another feature of the app |
| `app/src/main/java/io/github/muserooms/words/` | Comparing what was said. `EndWords.kt` tells whether the words end a conversation. The words themselves, and those of the quick actions and of switching chats, are in `language/`, one file for each language: a further language is one more file, listed in `SpokenLanguage.kt`. `SpokenWords.kt` takes the wake word off what was said, and `SameWords.kt` finds the same words written a little differently |
| `app/src/main/java/io/github/muserooms/voice/` | "Hey Muse" (`HeyMuse.kt`, which picks the model by the device's language), the owner's own wake word: recording it, recognizing it, and what follows a wake word |
| `gradle/libs.versions.toml` | Dependency versions. The SDK is `museGadget` |
| `.github/workflows/` | CI (`ci.yml`) and releases (`release.yml`). CI sends the coverage and the test results to [Codecov](https://codecov.io/gh/muserooms/android), signed in with OIDC, without a token in Secrets, and the coverage to GitHub, in the format `cobertura.py` makes |
| `docs/ja/` | Japanese documents |

The device side (the kiosk setup script, the system overlays, and the scripts for a system app, WebView and the SDK token) is in [muserooms/echo](https://github.com/muserooms/echo). The program that trains the owner's own wake word is in [muserooms/wakeword](https://github.com/muserooms/wakeword).

## Tuning for a model

The app fits itself to the screen's size, and works the same on every model. Where one model needs other values, they go into `MODELS` in `device/DeviceProfile.kt`, under the model's code name (`adb shell getprop ro.product.device`). A model that is not listed uses the usual values.

| Value | What it changes | Usual |
| --- | --- | --- |
| `screen.size` | The size of texts, buttons and cards, from 0.5 to 1. Smaller leaves more room | 1 |
| `screen.restPercent` | The screen's brightness while Muse rests, in percent | 10 |
| `mic.stereo` | Opens the microphone at 48 kHz in stereo, unprocessed, and uses one channel (`right`), made up to `mostGain` times louder. If that fails, the microphone is opened the usual way | not used |
| `voice.keepsCallVolume` | Leaves Android's call volume as it was set by hand while Muse talks. The volume of phone calls works as on other models | off |
| `voice.percent` | How loud Muse's voice is, from 1 to 100, in percent of the loudness that fits the music | 100 |

- Add only values that were tried on that model, and say in the pull request how they were tried.
- Other code asks for the value and does not check the model's name. If a new kind of value is needed, add it to `DeviceProfile` with the usual behaviour as its default.

The Echo Show 8 (2nd generation, `athena`) is listed. Its values come from a report by someone who has one, with LineageOS 18.1: test tones were garbled the usual way and clear in stereo, and a conversation raised the call volume from 1 to 3 of 5. They were tried there with a build of their own; this code has not run on that model yet.

## Languages

The app's display language follows the device's language. English (`res/values/strings.xml`) is the default, shown for every language without a translation. Japanese is in `res/values-ja/strings.xml`, Simplified Chinese in `res/values-zh-rCN/` and Traditional Chinese, in Taiwan's wording, in `res/values-zh-rTW/`.

To add a language, copy `res/values/strings.xml` to `res/values-<language>/strings.xml`, leave out the entries marked `translatable="false"`, and translate the rest. The app language setting in Android 13 and later picks the new language up by itself.

- Keep every text on the screen in the string files, not in the code. Build a sentence as one string with placeholders, not by joining parts.
- Write placeholders with their number (`%1$s`) inside `<xliff:g id="…" example="…">`, so translators see what goes there and can change the order.
- Use `<plurals>` for a text that counts something, with the quantities the language needs.
- A phrase the screen tells people to say must be one the app understands: add the words of the language to its file in `words/language/` and to the answers in `ask/`, with tests.
- Take dates and lists of words from Android's own formats for the language.

`lintDebug` fails when a language lacks a text or its placeholders do not match, and CI runs it. Debug builds also have two pseudolocales, shown with `ACTION_PREVIEW_LOCALE`: `en-XA` (longer text) and `ar-XB` (right to left).

## Connection to Muse

`GadgetService` in [muserooms/muse-gadget-android](https://github.com/muserooms/muse-gadget-android) handles the connection to Muse. It is a fork that can be used on its own, matching the official SDK's behaviour and names. Where it differs from the official SDK is in [muse-sdk-gaps.md](muse-sdk-gaps.md).

## Commands from ADB

The app accepts broadcasts from ADB. It accepts them only from ADB (`com.android.shell`) and the system.

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a <action>
```

| Action (after `io.github.muserooms.`) | What it does |
| --- | --- |
| `ACTION_SET_TOKEN`, `ACTION_START_PAIRING`, `ACTION_STOP_PAIRING` | Registering the SDK token and pairing (used by `set-sdk-token.*` in [muserooms/echo](https://github.com/muserooms/echo)) |
| `ACTION_START_CALL`, `ACTION_HANGUP` | Start or end a conversation |
| `ACTION_KIOSK_ON`, `ACTION_KIOSK_OFF`, `ACTION_KIOSK_REMOVE_OWNER` | The kiosk ([kiosk.md](kiosk.md)) |
| `ACTION_RESET_PIN` | Clears the settings passcode |
| `ACTION_CHECK_UPDATE` | Checks for a new version now. With `--ez install true`, also installs it if there is one (installing works in release builds only). Answers within 8 seconds; what takes longer goes on, and the log (`AppUpdater`) says how it ends |
| `ACTION_PREVIEW_UI --es mode <name>` | Puts the screen into a sample state. `standby`, `clock` (fixed time), `conversation`, `side_chat`, `pictures`, `picture_full`, `call_failed`, `chat_gone`, `video_call`, `now_playing`, `speaking`, `thinking`, `warning`, `phone_ringing`, `phone_talking`, `muse_calling` (sample calls), `setup1` to `setup4` and more. `reset` goes back |
| `ACTION_PREVIEW_LOCALE --es locale en-US` | Debug builds only. Sets the app's display language apart from the device and restarts the app. An empty value goes back to the device's language |
| `ACTION_MIC_TAP`, `ACTION_WAKE_TEST` | Debug builds only. Writes the last 8 seconds of audio given to the wake word detector to a WAV file. Runs the detector on a WAV file and returns the score |
| `ACTION_BROWSER`, `ACTION_OPEN_MUSE` | Try browser actions without going through Muse (`ACTION_BROWSER` is debug builds only) |

The README screenshots are taken with a sample time and content, using `clock`, `now_playing` and `conversation` of `ACTION_PREVIEW_UI`, and `ACTION_PREVIEW_LOCALE`.

## Making a release

GitHub Actions (`.github/workflows/release.yml`) makes releases. When you push a `vX.Y.Z` tag, it does the following.

1. Checks that `versionName` in `app/build.gradle.kts` and the `## [X.Y.Z]` section of `CHANGELOG.md` match the tag.
2. Runs the tests, builds the release APK, and signs it with the key in Secrets.
3. Creates a GitHub Release with the APK and `SHA256SUMS` attached. Its description is the version's part of `docs/whats-new.md` in both languages, then that section of `CHANGELOG.md`.

What the person making the release does:

1. Raise `versionCode` by 1, and set `versionName` to the new version.
2. Rename "Next version" in all four `whats-new.md` (「次のバージョン」 in `docs/ja/`, 「下一版本」 in `docs/zh-CN/`, 「下一個版本」 in `docs/zh-TW/`) to `X.Y.Z - YYYY-MM-DD`. The app, Muse and the release show these. Move the contents of `## [Unreleased]` in `CHANGELOG.md` to a dated `## [X.Y.Z] - YYYY-MM-DD` section.
3. Commit and push, then push the tag.

   ```sh
   git tag -a vX.Y.Z -m "vX.Y.Z"
   git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push origin main vX.Y.Z
   ```

The signing key is in the repository's Secrets: `RELEASE_KEYSTORE_BASE64` (the keystore, Base64-encoded) and `RELEASE_KEY_PASSWORD`. The build signs with the only key in that keystore. The key is never put in the repository. If the key is lost, the next release cannot be installed over the current one, so the person who manages it keeps it safe. The app's automatic update also installs only an APK signed with the same certificate. If the key changes, devices already out there stop getting updates by themselves.

The repository where the app looks for new versions is `UPDATE_REPOSITORY` in `app/build.gradle.kts` (`muserooms/android`). Change it if you fork the app and ship it yourself.
