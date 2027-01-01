# Talk only while the device you set is connected

[日本語](ja/phone-gate.md)

This setting lets you start a conversation only while a device you set, such as a phone or tablet, is connected to the Echo Show over Bluetooth. If you take the device with you when you go out, nobody can talk to the Echo Show left at home.

It is off by default. When it is off, you can talk at any time, as before.

## How to set it up

1. In the settings, turn on "Allow conversations only while connected". If you have not set a device yet, a screen to choose one opens.
2. If your device is not in the list, press "Bluetooth settings". On the screen that opens, press "Pair new device". The Echo Show is visible to your device only while this screen is open.
3. In your device's Bluetooth settings, choose the Echo Show ("Echo Show 5-…") and pair. Check that both screens show the same number, then press "Pair" on both.
4. Go back to MuseRooms's settings, tap the "Linked device" row, and choose the device you paired.

The "Linked device" row shows the name of the device you set and whether it is connected now. If you turn the switch off, the device you set stays. Turn it on again and you can use it without choosing again.

## How it behaves

While the switch is on and the device is not connected, a conversation does not start, whether you say "Hey Muse" or tap the screen. The standby screen shows "The selected device is not connected". If you try to start a conversation, the edge of the screen flashes red once and fades after about a second and a half. If the Echo Show's Bluetooth is off, the app treats the device as not connected.

If the device goes away during a conversation, the conversation ends. The log records `call phone_away`. When the device connects again, you can talk right away.

## Notes

Here, "connected" means that the device's audio (A2DP), media control (AVRCP) or phone call (HFP) profile is connected. None of them can connect without the pairing key. HFP counts only on an Echo Show where it is turned on; LineageOS 18.1 has it off. A plain Bluetooth link (ACL) alone does not count as connected. An ACL link is made before authentication, so another machine spoofing the device's address could make one. The Echo Show acts as a speaker (an A2DP sink), so the device connects to it as an audio device.

So while connected, the sound of music or video on your device may come out of the Echo Show. On Android, you can choose the audio output in the settings for that device. On iPhone and iPad, choose the output again in Control Center. You can also control music playing on the Echo Show through Muse ([bluetooth-music.md](bluetooth-music.md)).

## iPhone calls and notifications

When the device you set is an iPhone, the Echo Show shows the iPhone's incoming calls and notifications. This works whenever a device is set, with the switch on or off. With an Android device, nothing changes.

To use it, turn on "Share System Notifications" for the Echo Show on the iPhone: Settings > Bluetooth > ⓘ next to the Echo Show. MuseRooms receives the iPhone's notifications (Apple Notification Center Service) over the same Bluetooth connection as its sound, so they come also while the iPhone's screen is off. While the iPhone is connected over Bluetooth LE too, they come over that. The iPhone's Bluetooth settings list the Echo Show once, but while it receives them, Notification Center (for example the Batteries widget) may list it twice: once for audio and once for notifications.

### Incoming calls

![An incoming call on the iPhone, beside Muse](images/incoming-call.jpg)

While the iPhone rings, a card shows in the conversation window: the caller's name, and under it "Incoming call on iPhone" with what the iPhone shows under the name, such as the number's area or "mobile". The notification does not include the phone number, so the card does not show it. The card goes away when the call is answered, declined or missed. The × button at its top right puts it away for that call. On an ordinary device you answer the call on the iPhone; the Echo Show does not carry its sound. If the browser, the settings or another window is open, it closes so that you can see the card.

An Echo Show 5, 1st generation, can take the call itself after a [setup of its own](https://github.com/muserooms/echo/blob/main/docs/calls.md), which adds `callaudio`, a system service that carries the sound of a call. On a device set up this way, the iPhone also sends the caller's number over the hands-free connection, and the card shows all of it on its own line. For a withheld or unavailable number the card shows the iPhone's words for it, or "Unknown number" when the iPhone gives none. A call made from the iPhone has no notification with a name; with "Sync Contacts" on for the Echo Show in the iPhone's Bluetooth settings, the card takes the name from the iPhone's contacts. Android copies the contacts, and the iPhone's list of recent calls, to the Echo Show when the iPhone connects. They reach Muse only when you allow it ([Contacts and Muse](#contacts-and-muse)). The card also has these buttons:

- While it rings: "Decline" and "Answer".
- During the call: "Mute", "Ask Muse" (holds the call while you talk to Muse) and "End", with "Record" in the top left corner and "Use iPhone" (moves the call to the iPhone) in the top right. Under the name is how long you have talked. Tap the name to see the number there for 5 seconds.
- Photo: when the person has one in the iPhone's contacts, the card shows it. Without one it shows the initials, or a figure when there is no name.

While you talk through the Echo Show, the card stays up, so notifications do not show. After the call the card shows its length for 2 seconds.

If Muse has made an "incoming" animation for the room (optional), Muse plays it while the iPhone rings. To have one made, ask Muse, for example "make an incoming-call scene for MuseRooms".

While the iPhone rings, and during the call whether you answered it or made it:

- A conversation with Muse cannot start, and a conversation in progress ends. This keeps the room's microphone from sending the phone call to Muse.
- The iPhone's music pauses, and the Echo Show plays no music. Music that was playing goes on 2 seconds after the call, unless you changed it on the Echo Show or by Muse during the call. The iPhone sends its ringtone as Bluetooth audio, so the Echo Show mutes it, and it does not show it as music.
- Notifications do not show while it rings. They show during a call on the iPhone.

### Notifications

![The iPhone's notifications over the clock](images/notices.jpg)

A notification shows as a card over the clock, with the app's icon, the title and the first line of the message. Up to two cards show at a time, the newest at the bottom. Each card goes away after 8 seconds, or when you swipe it up.

While you talk to Muse, a message that Muse writes in the same chat shows in the conversation, and the Muse app's notification of it gets no card. A message in another chat shows as a card, about 6 seconds after it arrives.

In the settings, "iPhone notifications" under "Phone" turns off all notifications, or the ones from each app. The apps appear in the list once they have sent a notification.

### History and Muse

MuseRooms keeps a history of the notifications and calls it receives in the app's private storage: the app, the title, the subtitle, the message (up to 500 bytes) and the time. For a call it also keeps whether you answered it (or made it), for how long you talked, on the iPhone or the Echo Show, and the number where the card can show it. For a call in another app, such as LINE, whether you answered may not be known. It keeps them for 7 days, up to 500. "Delete" in "Muse access" under "Phone" in the settings deletes the history, and so does unpairing from Muse.

When Muse wants to read the notifications, for example when you ask "any notifications?", the screen asks you first: "Deny", "Allow once" or "Always allow". You can also answer by voice ("allow", "always allow", "deny"). Allowing on the screen asks for the passcode unless the device you set is connected; allowing by voice works only when no passcode is needed then. The history goes to Muse only when you allow it ([security.md](security.md#iphone-notifications)). To go back to being asked after "Always allow", press "Revoke" on "iPhone notifications" in "Muse access" under "Phone" in the settings.

### Call history and Muse

Notifications about a call, also from other apps, count as call history: Muse does not get them with the notifications. MuseRooms tells them by their kind and wording, so a message that mentions a call may be left out of the notifications too.

You can ask Muse things like "who called?", "did I miss a call?" or "when did I last talk with Tanaka?". The screen asks you first, as for the notifications, but with its own "Always allow". Muse gets the time, whether you answered, missed or made the call, the name and the number.

On an Echo Show that has the iPhone's contacts, the iPhone's own list of calls comes with them: up to 100 each of answered, missed and made calls. It is copied when the iPhone connects, and the calls since then come from what the Echo Show kept. On other devices Muse gets only the calls of the last 7 days that the Echo Show kept. To go back to being asked, press "Revoke" on "Call history" in "Muse access".

### Contacts and Muse

On an Echo Show that has the iPhone's contacts (see [Incoming calls](#incoming-calls)), you can ask Muse things like "what is Tanaka's number?" or "whose number is this?". The screen asks you first, and shows what Muse is looking for: "Deny", "Allow once" or "Always allow". Voice and the passcode work as for the history. Muse gets only the names and numbers that match, up to 10 people, and cannot get the whole list. "Always allow" holds for each kind of information by itself. To go back to being asked, press "Revoke" on "Contacts" in "Muse access".

### Are you nearby?

You can ask Muse things like "am I nearby?" (`phone.nearby`). The screen asks you first, as for the history, with its own "Always allow". Muse gets one of these, going by your iPhone, in 5 to 15 seconds:

- Right beside: within about 1 m.
- Nearby: within about 5 m, about the same room. It may be right beside.
- Farther away: connected, but beyond that or behind a wall or a door.
- Away: the iPhone is not connected, as it is out of range or its Bluetooth is off.

Muse also gets the strength of the Bluetooth signal in dBm, which all this comes from. The distances are rough, and there is no direction. Walls, and whatever covers the iPhone, change it: in the same room it can count as farther away, and through a thin wall as nearby. It needs "Share System Notifications" on. The strength is read over a Bluetooth LE connection of its own, and an iPhone may not answer there for a while, for example after the Echo Show restarted or the app was updated. Until then Muse is told only that the iPhone is connected. It goes by the iPhone, so it is wrong about you when you left the iPhone somewhere.

Muse uses this to judge whether you are near, also without being asked: as a hint in a conversation, or before it speaks or calls out to you on its own. It can do so only after you allow it on the screen. What it makes of it is up to you and Muse: tell it, for example, "talk to me only when I'm near". It is asked not to write in the chat where you are.

To go back to being asked, press "Revoke" on "Whether you are nearby" in "Muse access".

### Light and nearness, now and over a day

The Echo Show also measures the light around it, the brightness of its screen and whether you are near, every 10 minutes, and keeps the last 24 hours. The record stays on the Echo Show, encrypted. "Record light and nearness" under "Phone" in the settings turns it off, which also deletes what was kept. It is on at first.

Muse gets this only after you allow it on the screen. The light and whether you are nearby are asked about separately, each with its own "Always allow", which covers the values of the moment and the record:

| | Now | The last 24 hours |
|---|---|---|
| Light | `light.now` | `light.log` |
| Whether you are nearby | `phone.nearby` | `phone.nearby_log` |

The values of the moment work with the record off too. To go back to being asked, press "Revoke" on each in "Muse access".

### Call recordings and summaries

On an Echo Show set up to take calls (see [Incoming calls](#incoming-calls)), calls can be recorded for Muse to summarise. "Record" on the call card starts recording, and stops it when pressed again. To record every call, turn on "Record calls automatically" under "Phone" in the settings; it is off at first.

After the call, ask Muse to "summarise the call I just had". Once you allow it on the screen, the recording goes to the chat with Muse as a file, and the summary comes there too. You answer as for the call history, with its own "Always allow".

- The other person is not told automatically. Tell them that you record the call. In some places you need their consent.
- Meanwhile the button on the call card has a red mark and says "Recording". Pressing it stops recording this call only.
- Only what is said through the Echo Show is recorded: not the call after you move it to the iPhone, nor your voice while muted, nor what you say to Muse while the call is on hold. The first 64 minutes of a call are recorded.
- The recordings stay on the Echo Show for 24 hours, the last 5 at most. "Delete" on "Call recordings" in "Muse access" removes them at once. You can also ask Muse to "delete that recording" or "delete all recordings".
- The recordings are encrypted on the device.
- Besides a summary, you can ask for a transcript or about what was said. With each recording, Muse is asked to delete it and its copies once the work is done. Transcripts and summaries stay. MuseRooms cannot check whether it is really gone from Muse's servers and the chat. Do not hand Muse a call that must not stay there.
- When you ask Muse to turn on automatic recording, the screen asks you. It is on only after you press "Turn on" there.

### Asking Muse to call someone

On an Echo Show set up to take calls (see [Incoming calls](#incoming-calls)), you can ask Muse to "call Tanaka" or to call a number, and the call goes out through the iPhone (`phone.call`). When there are several numbers, or several people with that name, Muse asks you in the conversation which one you mean. For this, Muse receives the names and numbers that match, so the Echo Show first asks whether Muse may access your contacts, unless you have always allowed it. Before it calls, the Echo Show always shows that one person on the call card and asks you. Answer with the buttons, or say "Yes" or "No". There is no setting to skip the question. Muse can also end a call, or decline one that rings (`phone.hang_up`). Use the button on the screen, or say "Hey Muse, hang up".

While you talk to Muse in a call, the call is on hold: the other person does not hear you or Muse, and you and Muse do not hear them. The call goes on when the conversation with Muse ends. "Resume" on the card goes back at once, and "End" ends the phone call. Only the "Hey Muse" itself can reach the other person. To end the phone call by voice, say "hang up the call"; this works at any point of the conversation with Muse. Right after "Hey Muse", "hang up" alone, or the Japanese or Chinese for "end" (終了, 结束), ends it too. Later in the conversation such a word may mean either, so Muse asks whether to hang up the call. "Bye" ends only the conversation with Muse, and the call goes on. This conversation is by voice, whatever "Call mode" is set to. When the other person hangs up first, it goes on in its usual window.

The other person cannot operate Muse: their voice is not played while Muse listens. The Echo Show also looks for the wake word ("Hey Muse", or your own) in the sound that comes from the phone, and ignores one that the other person said. When the wake word is not heard, press "Ask Muse" on the call card.

- Muse is not told whose number was found. It only learns whether the call was made or declined.
- Once you say yes, the conversation with Muse ends and a card shows "Calling…". You hear the ringing at the other end from the Echo Show. "End" hangs up, and "Use iPhone" moves the sound to the iPhone.
- It does not call emergency numbers such as 110, 119, 911 or 112. Call those from the iPhone. It does not dial numbers with `*` or `#` either.

## Auto-connect

If you turn on "Auto-connect" in the settings, the Echo Show tries to connect to the device you set every 30 seconds while it is not connected. This is because an iPhone sometimes does not connect to the Echo Show on its own when you turn Bluetooth back on or come back home. It is off by default.

The Echo Show asks for music (A2DP), and for phone calls (HFP) where they are turned on. It does not ask for the phone's Bluetooth tethering (PAN): that connection would take over from Wi-Fi and use the phone's mobile data.

Android lets only apps built into the system ask other machines to connect. So this feature works only when MuseRooms is installed as a system app. If it is not and you try to turn it on, the app tells you so.

### Install as a system app

[muserooms/echo](https://github.com/muserooms/echo) installs MuseRooms as a system app with its `install-system-app.sh`; see "MuseRooms as a system app" in its [manual steps](https://github.com/muserooms/echo/blob/main/docs/manual.md). It needs a userdebug build that allows `adb root`, such as LineageOS 18.1 for this device, and keeps your settings and pairing. Updates from the app's own update check install as before.

Within Bluetooth range (about the size of a house), the connection does not drop even if the device is in another room.

The name and address of the device you set are stored as Echo Show app settings. They are not removed when you unpair from Muse.
