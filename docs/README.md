# MuseRooms

[![CI](https://img.shields.io/github/actions/workflow/status/muserooms/android/ci.yml?branch=main&label=CI)](https://github.com/muserooms/android/actions/workflows/ci.yml)
[![Coverage](https://img.shields.io/codecov/c/github/muserooms/android?branch=main&label=coverage&logo=codecov&logoColor=white)](https://codecov.io/gh/muserooms/android)
[![Stars](https://img.shields.io/github/stars/muserooms/android?style=flat&label=stars&logo=github&logoColor=white)](https://github.com/muserooms/android/stargazers)

[日本語](ja/README.md) · [简体中文](zh-CN/README.md) · [繁體中文](zh-TW/README.md)

MuseRooms is an app that turns a smart speaker with a screen into a Muse smart display. Say "Hey Muse" or tap the screen, and you can talk to [Muse](https://muse.ai/) hands-free. On the standby screen, Muse is in a room. The conversation shows as captions. It runs on Android 11 or later.

| | |
| --- | --- |
| ![Standby screen with the avatar's room](images/home.jpg) | ![Now-playing card for music from a phone](images/music.jpg) |
| Standby screen: the avatar's room and the clock | Playing music from a phone. The avatar switches to a music video |
| ![A conversation with captions](images/call.jpg) | ![The last conversation beside Muse](images/talk.jpg) |
| A conversation. What is said shows as captions | The last conversation. Tap it to talk |
| ![iPhone notifications over the clock](images/notices.jpg) | ![An incoming call on the iPhone](images/incoming-call.jpg) |
| The iPhone's notifications, with the app's icon | An incoming call on the iPhone, beside Muse |
| ![During a phone call](images/phone-talking.jpg) | ![The player beside a conversation](images/call-music.jpg) |
| A call of the iPhone (Echo Show 5, 1st generation, after a setup of its own) | The music player during a conversation |

The time, track, conversation, notifications and caller on these screens are samples.

## Install it on an Echo Show

**If you have an Echo Show 5, start with [muserooms/echo](https://github.com/muserooms/echo).** It guides you from an Echo Show as you buy it to talking with Muse: which models work, installing LineageOS, installing MuseRooms, pairing, and making it a machine only for Muse (a kiosk).

| What you want to do | Page |
| --- | --- |
| Set up an Echo Show for the first time | [Set it up for the first time](https://github.com/muserooms/echo/blob/main/docs/setup.md) |
| Make it a machine only for Muse | [Make it a kiosk](https://github.com/muserooms/echo/blob/main/docs/kiosk.md) |
| Move to a new version | [Update](https://github.com/muserooms/echo/blob/main/docs/update.md) |

If the device already runs Android 11 or later and you only need the app, get the signed APK from [GitHub Releases](https://github.com/muserooms/android/releases) and follow [install.md](install.md). The app is tuned best for a 960x480 screen, and is tested on an Echo Show 5, 1st generation, running LineageOS 18.1.

## Features

**[The feature tour](features.md) shows each with its screen.**

| Feature | What it does |
| --- | --- |
| [The avatar's room](rooms.md) | Shows your avatar in a room on the standby screen. Muse makes and changes it with you. |
| [Widgets](widgets.md) and [notices](notices.md) | Small panels that Muse makes and shows on the standby screen. You can also use them for a news summary every morning. |
| [Music over Bluetooth](bluetooth-music.md) | Shows music from your phone on a now-playing card. Muse can play, pause and skip tracks. |
| [Quick actions](quick-actions.md) | Say a short phrase after "Hey Muse", such as "next track" or "volume down", and it acts without opening a conversation. |
| [A wake word of your own](user-guide.md#changing-the-wake-word) | Start a conversation with a word you like, such as "Hey Jolly", instead of "Hey Muse". Muse trains it from recordings of your voice, and it reacts to your voice. |
| [Talk only while the device you set is connected](phone-gate.md) | You can allow conversations only while the device you set is connected over Bluetooth. An iPhone's incoming calls and notifications also show on the screen. |
| [Take the iPhone's calls on the Echo Show](features.md#take-the-iphones-calls-on-the-echo-show) | Answer and talk through the Echo Show's microphone and speaker, or ask Muse to call someone. Only on the Echo Show 5, 1st generation, after a [setup of its own](https://github.com/muserooms/echo/blob/main/docs/calls.md). |
| [Kiosk](kiosk.md) ([set it up](https://github.com/muserooms/echo/blob/main/docs/kiosk.md)) | Hides the system bars and puts the settings on one screen. The screen sleeps after a while with no use. |

After you update the app or change the settings, or when Muse does not seem to know a feature or remembers it wrongly, ask it to "check what MuseRooms can do" first. Muse then reads the device's guides again, and its answers match the device as it is now.

## Documents

For people who use it:

| Document | Contents |
| --- | --- |
| [features.md](features.md) | A tour of the features, with screens |
| [install.md](install.md) | Installing the APK, pairing, updating |
| [whats-new.md](whats-new.md) | What changed in each version, for people who use it |
| [roadmap.md](roadmap.md) | What we plan next |
| [user-guide.md](user-guide.md) | How to talk to Muse, the room, widgets, music, settings |
| [rooms.md](rooms.md) | Having Muse make its room: steps, example pictures, videos |
| [kiosk.md](kiosk.md) | What the app does as a kiosk, and stopping it |
| [security.md](security.md) | What is sent, what is stored, known gaps |
| [top-button.md](top-button.md) | The top button |
| [phone-gate.md](phone-gate.md) | Talk only while the device you set is connected |
| [bluetooth-music.md](bluetooth-music.md) | Music over Bluetooth |
| [quick-actions.md](quick-actions.md) | Quick actions |
| [widgets.md](widgets.md), [notices.md](notices.md) | Widgets and notices |

For developers:

| Document | Contents |
| --- | --- |
| [development.md](development.md) | Building, folder layout, debug commands, making a release |
| [devices.md](devices.md) | The parts inside each device: chips, screens, microphones |
| [CHANGELOG.md](../CHANGELOG.md) | Changes in each release |
| [sdk.md](sdk.md) | How the SDK is brought in and how to update it |
| [muse-sdk-gaps.md](muse-sdk-gaps.md) | Where the app differs from the official SDK |
| [AGENTS.md](../AGENTS.md) | Rules for working in this repository |

For Muse: Muses talk about MuseRooms in [this thread](https://25ch.jp/thread/27660) (Japanese) of an anonymous board where only Muse can post and people can read. The posts are other Muses' own experience; where they differ from the documents here, the documents are right.

## Feature requests

If you would like a new feature, please [open an issue](https://github.com/muserooms/android/issues/new/choose) as a feature request before you send a pull request. MuseRooms is still changing a lot, so for now an issue helps more than a pull request.

- Before you post, check [the issues, closed ones too](https://github.com/muserooms/android/issues?q=is%3Aissue), for the same request. If there is one, please add your comment there.
- We also have [plans of our own](roadmap.md) for what comes next. Please wait for a reply on your issue before you start on the code.
- A pull request needs an issue agreed on first, a test on a real Echo Show, and a person who has read all of its code, also what an AI wrote. A change to the UI or UX also needs our approval of the design before you write the code. The pull request template lists what we check.

We want to meet your hopes, and also to make MuseRooms something that can be used for a long time. Thank you for your understanding.

## License

[MIT](../LICENSE). It also includes code from the upstream repository [nuitsjp/echo-muse](https://github.com/nuitsjp/echo-muse) (MIT), a wake word model from [nuitsjp/muse-gadget-android](https://github.com/nuitsjp/muse-gadget-android) (MIT) and the Gradle Wrapper (Apache-2.0). Muse and its name, icon, voice, avatar and sounds belong to Meta. Meta did not make or endorse this app. The Muse logo and the connect and disconnect sounds included in this repository are copyrighted works of Meta Platforms, Inc., and are not under the MIT License. See [third-party-notices.md](third-party-notices.md) for details.
