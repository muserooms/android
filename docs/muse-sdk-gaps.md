# Where the app differs from the official SDK

[日本語](ja/muse-sdk-gaps.md)

What MuseRooms does differently from [Meta's official Muse Gadget SDK](https://github.com/meta/muse-gadget-sdk). It is compared with the official Linux client (`linux/src/musegadget/`) at commit `61fa0f1`. On 2027-01-01 this page was written anew, with each item checked against the app's code.

- Only the differences of this app are here. Those of the SDK it uses are in the SDK's [conformance.md](https://github.com/muserooms/muse-gadget-android/blob/main/docs/conformance.md).
- A reason is given only where a decision is on record. An item without one just says what the app does.
- What was not checked on a device or with the server is marked "unverified".

## Differences

| # | Item | Official | MuseRooms |
| --- | --- | --- | --- |
| 1 | The VM cannot be reached | Asks for it to be woken | Does not ask, except to start a conversation or send a notice |
| 2 | The server calls the VM `SUSPENDED` | Does not look | Does not connect, and shows the suspended screen |
| 3 | Silence before a conversation ends | 45 seconds | 7 to 60 seconds, by the situation |
| 4 | Limit of a whole conversation | 300 seconds | 30 minutes |
| 5 | Wake word | Off by default | Always on |
| 6 | Sound around the wake word | Always sends the second before it | Sends it only when you go on speaking |
| 7 | Nobody speaks after the wake word | Ends after 5 seconds | Ends after 7 or 14 seconds |
| 8 | Microphone during a reply | Opens between sentences | Stays shut until the reply is over |
| 9 | Crash reports | Sends them | Does not |
| 10 | End words and quick actions | None | The device hears them and acts |

### 1. The VM cannot be reached

When a connection is refused with 502, 503 or 504, the official client asks for the VM to be woken with `POST /vm/wake`. It asks at most once every 30 seconds, and waits 10 minutes after a 401, 403 or 404.

MuseRooms does not ask. It looks again every 15 seconds to 2 minutes (`ServicePolicy(wakeUnreachableVm = false)`). It asks only to start a conversation and to send a notice.

Asking does not mean that the VM wakes. In the official repository there are reports that the request is refused with 401 when it comes with a device's token ([#964](https://github.com/meta/muse-gadget-sdk/issues/964), [#996](https://github.com/meta/muse-gadget-sdk/issues/996)). The official commit [`7817857`](https://github.com/meta/muse-gadget-sdk/commit/781785734a5991f3ce74875c4de51aef50c6d888) also says that the server does not accept it yet. In each of these reports the connection came back once Muse was opened on a phone or elsewhere. Whether the Echo Show is refused too is unverified.

### 2. `vm_state: SUSPENDED`

The official client does not look at the VM's state in the answer of `fetch_vms`.

MuseRooms does not connect to a VM in the state `SUSPENDED`, and shows the "Muse is suspended" screen (`skipSuspendedVm = true`). Meanwhile neither "Hey Muse" nor a tap starts a conversation, so the request of item 1 cannot come from a conversation either.

In the official repository there is a report that `SUSPENDED` arrives ([#701](https://github.com/meta/muse-gadget-sdk/issues/701)). On an Echo Show it is unverified.

### 3. Silence before a conversation ends

The official client ends after 45 seconds of silence. MuseRooms has a time for each situation, chosen with "End after silence" in the settings. The last 5 seconds are counted down on the screen.

| Setting | Until the first words | After speech | After a question from Muse |
| --- | --- | --- | --- |
| Short | 7 seconds | 10 seconds | 20 seconds |
| Standard | 7 seconds | 15 seconds | 30 seconds |
| Long | 14 seconds | 30 seconds | 60 seconds |

In a voice conversation, only what the server takes for speech starts the wait anew. In one with video the server does not tell, so sound with a level (RMS) of 120 or more has to last about 0.3 seconds.

### 4. Limit of a whole conversation

It is 300 seconds in the official client and 30 minutes in MuseRooms (`CallTalk.CALL_LIMIT_SEC`). When Muse is speaking or thinking at the limit, MuseRooms waits up to 2 minutes. The official client ends in the middle of a reply.

### 5. Wake word

It is off by default in the official Linux client. In MuseRooms it is always on, with no setting to turn it off. There was one, and it was removed as not needed.

To stop listening, hold the button on top of the device, which turns the microphone off. The wake word is looked for on the device, and no sound is sent before a conversation starts.

While the device is in Japanese, "Hey Muse" is heard with a model that learned both the Japanese and the English way to say it (`HeyMuse`). You can also use a wake word of your own.

### 6. Sound around the wake word

The official client always sends Muse the second before, which has the wake word in it.

MuseRooms keeps about the last 1.3 seconds in the device's memory. What it sends depends on what follows the wake word (`WakeOpening`).

| After the wake word | Sent to Muse |
| --- | --- |
| You go on without a pause ("Hey Muse, what's the weather tomorrow?") | All of it from the kept sound on, the wake word included |
| You go on after a short pause | From the first word after the pause |
| You say nothing | Not the kept sound. The start sound plays, and what comes after it is sent |

### 7. Nobody speaks after the wake word

The official client ends a voice conversation started by the wake word after 5 seconds when nobody speaks (`no_speech`). MuseRooms does not use this (`wakePreRollBytes = null`). It ends after the time "until the first words" of item 3.

### 8. Microphone during a reply

The official Linux client opens the microphone between the sentences of Muse's reply as well. MuseRooms keeps it shut until the reply is over, like the official ESP32 firmware (`holdMicDuringReply = true`), because a sound in the room between two sentences could stop the reply.

### 9. Crash reports

The official client tells Muse about a crash when it connects again. MuseRooms neither records nor sends one: it was decided not to send them by default.

### 10. End words and quick actions

The official client leaves it to Muse to end a conversation. MuseRooms also looks at the transcript of your words.

- Only an end word, such as "bye", ends the conversation.
- Only a short request, such as "next song", or words you have registered: the device carries it out and ends the conversation. This does not work in a conversation with video.

## Small differences

- An unknown command is answered with `"unknown command"`. A command that fails is answered as in the official client, with `{"ok":false,"error":"<message>"}`. Error codes stay in the device's log.
- `platform` is `"android"`. In the official client it is `"linux"`.
- Without a network the app waits and does not try to connect. It connects at once when Wi-Fi is back.
- The session for a conversation is connected beforehand. The official client connects for each one.
- For 1 second after a conversation, no new one starts.
- While the start sound plays, the microphone's sound is not sent.
- When Muse could not be told that a conversation ended, the app tries again for 10 minutes at most.
- The SDK token and the pairing are stored encrypted with a key of the Android Keystore. The official client has plain files.

## Only in MuseRooms

- Muse can use 68 commands: for the room, widgets, notices, phone calls, music, the browser and more. They are listed in [commands.txt](../app/src/test/resources/golden/960x480/commands.txt).
- The description of the device has two parts: `device.guide`, within the official limit of 4096 bytes, and `muserooms.guide`, which gives the details of each feature.
- Your words and Muse's show as text on the screen. In a conversation with video yours come from the chat, so they show later than by voice.
- Some commands run only after you allow them, on the screen or by voice.
