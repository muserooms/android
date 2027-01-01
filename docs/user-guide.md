# How to use it

[日本語](ja/user-guide.md) · [简体中文](zh-CN/user-guide.md) · [繁體中文](zh-TW/user-guide.md)

A guide for people who use the Echo Show. For installing and pairing, see [install.md](install.md). To make it a dedicated machine, see [kiosk.md](kiosk.md).

## Getting started

The first time the app starts, the screen guides you through the setup.

1. Register the SDK token. Enter it on the screen, or send it from a computer with `set-sdk-token.sh` (on Windows, `set-sdk-token.ps1`) from [muserooms/echo](https://github.com/muserooms/echo).
2. Connect to the Muse app on your phone. Press "Start" on the screen, then add this device in the Muse app.
3. Choose a passcode (4 to 8 digits) for opening the settings. If you choose "Later", you can set it under "Passcode" in the settings.

When an update adds setup items, the app shows only the new items once after the update.

## Talking to Muse

There are three ways to start a conversation:

- Say "Hey Muse"
- Tap Muse on the screen
- Tap the talk card on the right (the card that shows the last conversation)

You can go on speaking right after "Hey Muse": "Hey Muse, what's the weather today?" If you say only "Hey Muse" and wait, the connect sound of Muse's own apps plays a moment later. When you start with a tap, it plays right away. While it plays (about half a second) the microphone does not listen, so start talking after it.

When the Echo Show is set to Japanese, "Hey Muse" also works as it is said in Japanese (「ヘイ、ミューズ」).

If you say only a set phrase after "Hey Muse", such as "next track" or "show the weather forecast", the app does just that without opening a conversation. For details, see [quick-actions.md](quick-actions.md).

To end a conversation, say only a word such as "bye" or "that's all" ("OK, bye" works too), or press the red phone button. If you stay silent, it ends on its own after a while. The silence is counted from when Muse finishes speaking, and it waits longer when Muse's reply ends with a question. While Muse is at work, such as making a picture, it is not counted. You can choose how long it waits with "End after silence" in the settings: Short, Standard or Long.

With "Call mode" in the settings, you can choose to talk with voice only or to use video too.

Pictures and videos that Muse puts in the chat during a conversation show among the captions. Tap one to see it on the whole screen, or say "full screen". Of several sent one after the other, the first one opens. There, go through them with the buttons or with "next" and "previous", and close it with the button at the top right or "close". Videos play without sound.

### Changing the wake word

You can start a conversation with a word you like, such as "Hey Jolly", instead of "Hey Muse". It is learned from recordings of your voice, and reacts to your voice.

1. Ask Muse to change the wake word. Muse asks which word you want. "Hey" and a name works well, such as "Hey Jolly". A name alone is often too short, and a short word, or one you often say, wakes Muse by mistake more easily. Muse works out how it is read, in Japanese sounds, and asks you whether that is right.
2. Muse settles with you where it is trained: on a computer that Muse can use (Mac or Linux), or on Muse's VM. It runs a training program from GitHub ([muserooms/wakeword](https://github.com/muserooms/wakeword)) and downloads about 1 GB, so it asks for your permission.
3. After the conversation ends, the recording screen opens. Read the lines it shows, one at a time. There are 25, and it takes about three minutes. The second half is said from about 2 m away.
4. Press "Send", and the recordings go to Muse, which starts the training. It takes about 20 minutes on a Mac.
5. When it is done, [Muse calls you](#when-muse-calls-you). In that conversation the screen asks you to confirm: press "Change".

- From then on "Hey Muse" no longer starts a conversation. You can go back at any time with "Wake word" under "Conversation" in the settings. The new wake word works in an iPhone call too.
- If "Can't load your wake word" shows on the screen, your word does not work for now. The app keeps trying by itself. Tap the notice to go to the settings, where you can switch to "Hey Muse". You can still start a conversation with a tap.
- The training needs 3 GB of free disk and Python 3.10 to 3.14. When Muse's VM has little free memory, the training goes on, and picks up where it was if it is stopped on the way.
- It may react to someone with a similar voice, or to a recording of yours. It is not a lock. With other people's voices it was tested only with synthetic ones.
- So far it was tried with Japanese words. English ones can be set up, but how well they work is not tested yet.
- While it listens, it uses about half of one CPU core on an Echo Show 5.

### When Muse calls you

When Muse has something it wants to talk over, for example a video it was making is ready, it can call you. The Echo Show rings: a card shows the avatar's name and what it is about, and Muse calls out to you in its recorded voice, with what it is about in a few words, as a question you can answer with yes or no (for example "The video is ready. Shall we watch it?"). If music from your phone is playing, it goes down meanwhile.

- When the message ends, the microphone opens for 15 seconds, and the card says it is listening for your answer.
- Say "sure", "yes" or "OK": the conversation goes on from there and Muse gets to its point. Muse writes its call-out first in the chat chosen on the Echo Show, so the chat reads call-out, your answer, then the conversation.
- You can say more after it ("sure, what is it?"). "No", "later", a yes that puts it off ("yes, wait a moment"), or 15 seconds of silence ends the call.
- When your answer could be either, or is about something else, the Echo Show does not guess: the edge of the screen glows yellow, the card says "You can also say **yes** or **no**", and the microphone opens again. After the third unclear answer the call ends, and Muse is told that it was not clear.
- Press the green button to start talking at once, with no answer needed. Press the red button to decline.

The right side of the screen stays open from the ring to the end of the conversation, and closes when it ends. Nothing from the room reaches Muse while the message plays.

Muse does not call during a conversation, while the phone is ringing, or while the device you set is away; nor while the screen rests without listening.

## The button on top of the device

Use the mic button on top of the device like this:

| Action | What happens |
| --- | --- |
| Short press | The screen sleeps. While it sleeps, it does not listen for "Hey Muse". Press again or tap the screen to wake it. |
| Long press | Turns the mic off. The edge of the screen flashes red once. Long press again to turn it back on. |

While the mic is off, you cannot use "Hey Muse" or tap to talk. If you try to talk, "Hold to turn the mic on" shows at the button's position. For details, see [top-button.md](top-button.md).

## Standby screen

The standby screen has three positions. Swipe sideways or tap beside Muse to move between them.

| Position | What shows |
| --- | --- |
| Left | Widgets. Muse moves to the right. |
| Center | Muse only |
| Right | The talk card. It shows the end of the last conversation. |

After one minute with no use, the screen goes back to its usual position. If there is no use for the time set in "Auto sleep" in the settings, the screen sleeps. In this case it still listens for "Hey Muse" while it sleeps.

Tap the Muse mark at the top left to open the settings. When "the device you set" is not connected, the app asks for the passcode. You set the passcode under "Passcode" in "System" in the settings. Until you set it, anyone can open the settings, so set it first ([security.md](security.md)).

## The avatar's room (videos)

The background of the standby screen is a video that Muse made. Your avatar is in a room, and the video changes with the state of the conversation (listening, thinking, speaking). At night (6 p.m. to 6 a.m.), the night video plays if there is one.

Ask Muse "Make a room in MuseRooms". Muse first talks it over with you, makes a picture of the room alone and one with the avatar in it, and makes the videos once you agree. Until then, an empty white room shows with your avatar in a circle. To go back to no room, ask "Delete the room".

[rooms.md](rooms.md) has the steps with example pictures, the videos Muse makes, what to ask, the generation limit, and how to fix shifts.

## Widgets

Widgets are small panels that Muse makes and shows on the left of the standby screen. Use them for today's weather, your schedule, a news summary and so on.

Ask Muse something like "Make a weather widget" or "Show my schedule every morning from 7 to 9". Several widgets are stacked on top of each other. Swipe a card up or down to switch, and the dots beside the card show which one you are on.

- A widget can show only during set hours, or show right now for a while.
- If you ask Muse to "make a note", a short note stays at the front on the left. It stays until you delete it.
- For things you want rebuilt every day, such as a morning news summary, use notices ([notices.md](notices.md)). At a set time, the device asks Muse to rebuild it.

### Allowing network access

By default, a widget page cannot talk to anything outside. If a page needs to fetch data itself, Muse requests the hosts it needs. A dialog then shows on the screen. Choose "Deny", "Allow once" or "Always allow", or say it.

- Permission is per widget.
- It asks during a call too, and you can answer by voice. "Allow once" lasts until Muse makes the widget again.
- You can change it later in "Widget network access" in the settings. You can also turn on a host there that you denied by mistake.

For details, see [widgets.md](widgets.md).

## Music over Bluetooth

When you play music from a phone or tablet to the Echo Show over Bluetooth, a now-playing card shows on the standby screen. When playback starts or the track changes, the card shows at the front on the left for 15 seconds. After that, the room picture goes back to the center, and the track name and artist show in the strip at the bottom of the screen. Tap the strip to show the card again.

- Use the previous, play/pause and next buttons.
- The button at the right end of the controls on the card switches to the playlist. Press a track to play it.
- You can also ask Muse, for example "Play the next track", "What's this song?" or "Show the playlist".

For details, see [bluetooth-music.md](bluetooth-music.md).

## Talk only while the device you set is connected

If you turn on this switch in the settings, you can start a conversation only while the phone or tablet you set is connected over Bluetooth. If you take the device with you when you go out, nobody can talk to the Echo Show left at home.

If you try to start a conversation while the device is away, the edge of the screen flashes red once, and "The selected device is not connected" shows on the standby screen. For details, see [phone-gate.md](phone-gate.md).

## iPhone calls and notifications

When the device you set is an iPhone, the Echo Show shows who is calling in the conversation window while it rings, and its notifications over the clock. While it rings, a conversation with Muse waits and the music stops. A dimmed screen lights up while it rings. Turn on "Share System Notifications" for the Echo Show in the iPhone's Bluetooth settings. In the settings, "iPhone notifications" under "Phone" turns notifications off for each app. "Muse access" below it shows what you allowed Muse for the iPhone's notifications, the call history, the contacts, whether you are nearby and the light, and takes it back. For details, see [phone-gate.md](phone-gate.md#iphone-calls-and-notifications).

An Echo Show 5 (1st generation) can also take the iPhone's calls itself, once it is set up for that. See [Take the iPhone's calls on the Echo Show](https://github.com/muserooms/echo/blob/main/docs/calls.md).

## Other things you can ask Muse

- "Tell me when it's ready": Muse can speak in the room even when you are not talking with it. It records its own voice and plays it on the Echo Show (up to 30 seconds), to tell you something, for example that a video or a widget you asked for is done. While it speaks, Muse talks in its room and music from your phone goes down. It does not open a conversation: to answer, say "Hey Muse". When Muse wants to talk it over, it calls you instead.
- "Turn the volume down", "Make the screen brighter": changes the volume and brightness.
- "Show me Spaces", "Open YouTube", "Open the browser": opens the in-app browser full screen. If no site is named, it opens muse.ai. Tap the address field in the top bar to enter an address or words to search (if it is not an address, it searches Google). Muse can also read the open page, press links and buttons, type in search fields, scroll and go back to the previous page (for example, "Hey Muse, summarize this page" or "Open the top article"). What Muse does shows on the screen as it happens. While Muse is in control, a blue frame shows around the page and you cannot touch the page. "Let Muse do it" in the bar is on when the browser opens, and a press turns it off. While it is off, Muse cannot see the page, control it or open another one. It stays off when Muse closes the browser and opens it again. Turn it off to enter something Muse should not see, such as a password. The back key also turns it off while Muse is in control. Even while it is on, you can touch the page again once Muse has done nothing for 45 seconds. The device's keyboard has only Latin letters, so to search in Japanese, ask Muse, for example "Hey Muse, search for the weather in Tokyo". The button on the left goes back to the previous page. The full-screen button on videos also works. To close it, ask Muse to "close it" or press the close button at the top right.
- Desktop sites in the browser: with the browser open, ask Muse, for example "show the desktop site". It applies to all sites and stays on after the browser closes, until you ask for the normal page again. The page is shown whole, and you can zoom in with two fingers. Muse cannot switch it while "Let Muse do it" is off.
- Protected videos in the browser: videos protected against copying can play. Some services may not play, depending on the device.

## Troubleshooting

| What shows | Meaning and what to do |
| --- | --- |
| "The selected device is not connected" | Check the Bluetooth of the device you set. |
| "Can't reach Muse (tap to reconnect)" | The connection to Muse is lost. It reconnects on its own when Wi-Fi comes back. Tap to try to reconnect right away. |
| The Muse mark at the top left is gray, with light running across it | Connecting to Muse. You cannot start a conversation until it turns blue; if you try, the edge of the screen flashes red and it tries to connect again at once. |
| The Muse mark at the top left is gray and still | No Wi-Fi. It connects on its own when Wi-Fi comes back. |
| The mark at the top left has a slash | The mic is off. Long press the top button to turn it back on. |

For security and privacy, see [security.md](security.md).
