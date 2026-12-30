# What's new

[日本語](ja/whats-new.md) · [简体中文](zh-CN/whats-new.md) · [繁體中文](zh-TW/whats-new.md)

What changed in MuseRooms, for the people who use it. The same list is under "What's new" in "System" in the settings, and you can ask Muse "What's new?" or "What came with 0.3.0?". Developers find every change in [CHANGELOG.md](../CHANGELOG.md).

## Next version

- You can now use a short phrase to turn lights and other devices on or off with Home Assistant. <!-- quick.add -->
- Muse can tell whether you are near the Echo Show, going by your iPhone. The screen asks you before Muse finds out. <!-- phone.nearby -->
- Muse can use that as a hint in a conversation, and before it speaks or calls out to you. Tell Muse if you want it to talk only when you are near. <!-- phone.nearby, sound.speak, muserooms.call -->
- The Echo Show records the light around it, its screen's brightness and whether you are near every 10 minutes, and keeps 24 hours. Muse can get the record, or the values of the moment, once you allow it on the screen. "Record light and nearness" in the settings turns it off. <!-- light.now, light.log, phone.nearby_log -->
- Fixed: the avatar's video for music went on for some seconds after you asked to stop the music.
- Fixed: the iPhone's notifications could stop coming to the Echo Show, for example after an update of the app or a restart of the iPhone.
- Fixed: while the screen asked whether Muse may see something, other talk could be taken for a yes. Only the answer itself counts now, such as "Allow once" or "Always allow".
- Fixed: with a PIN needed, a yes entered late could allow something else Muse had asked for meanwhile, and a yes to recording calls was told to Muse as a no although it was turned on.
- Fixed: a recording you had stopped began again by itself, and the mute was undone, when a call went to the iPhone and back to the Echo Show. The button still starts the recording again.
- Fixed: a phone call could not be seen or answered on the Echo Show while the browser or the settings were open. They close now when a call comes.
- Fixed: an update of the app could start during a phone call and cut it off. It now waits for the call to end.
- When Muse calls and your answer could be a yes or a no, the Echo Show no longer decides for you. The edge of the screen glows yellow and it asks again. <!-- muserooms.call -->
- When Muse calls, the card shows its avatar. <!-- muserooms.call -->
- Fixed: a very large picture as the room or a widget could make the app stop again and again.
- Fixed: a notification could make the app stop when the storage was full.
- Fixed: after a phone call came during a conversation with Muse, the music could stay quiet.
- Fixed: Muse's voice could play over a phone call. It stops now when the phone rings. <!-- sound.speak, muserooms.call -->
- Fixed: after switching to a second phone call, the card still showed the first person.
- The settings close by themselves when left open, so the Echo Show can rest. A video in the browser is no longer dimmed or closed while it plays.
- Fixed: an iPhone notification that arrived while the connection was being renewed was lost.
- Fixed: a web page or a widget that ran out of memory could make the app stop.
- Unpairing during a recorded phone call now stops the recording there and keeps it up to that moment.
- The switch for starting conversations with "Hey Muse" is gone from the settings. When you do not want to be heard, hold the top button to turn the mic off.
- After the end of a conversation could not be confirmed, "Hey Muse" sometimes stayed paused. It now comes back by itself.
- On a phone or tablet, Muse's voice in a conversation is louder, and plays from the speaker the way a video does.
- When your own wake word could not be loaded, Muse did not hear you even after a tap. Fixed: the word is loaded again by itself, and the screen tells you if that does not work.
- The "New version" notice no longer hides behind a widget.
- The history of notifications and calls, and the log of light and nearness, are no longer lost after an unlucky restart or a power cut.
- The conversation card, widgets and notifications now have matching rounded corners.
- The conversation screen no longer falls apart on a phone: its right side was cut off, and a button's words did not fit.
- In a video call, words no longer lie over the captions, and without a room the avatar no longer shows twice.
- Hanging up on the Echo Show no longer ends another call on hold or still ringing.
- A "yes" said just before a question appeared is no longer taken as permission to make a call or share something with Muse.
- The notice that the wake word is paused now stays on the screen until the wake word is heard again.
- "Answer" on Muse's call opens the conversation even when the connection is slow.
- A conversation no longer ends by itself when you ask for something like "turn it down" soon after your first words.
- With two phones connected, the Echo Show makes and takes calls with the phone you set, not the one that connected first.
- "Let Muse do it" in the browser is now on when the browser opens. While you have it off, Muse cannot see the page, use it or open another one.
- A password typed in the browser could reach Muse when it read the page. Fixed.

## 0.5.0 - 2026-12-30

- Muse's voice is louder and music a little quieter, so they are closer at the same volume.
- The other side of a phone call is louder, and the volume keys change it in smaller steps.
- Your own wake word works during a phone call too.
- The screens are also in Chinese, Simplified and Traditional. "Hey Muse, next song", and your answers to the questions on the screen, work in Chinese too.
- When several people match a name you ask to call, Muse asks you which one instead of showing a list. The person then shows on the call card, where you say yes. <!-- phone.call -->

## 0.4.1 - 2026-12-29

- Fixed: checking for an update could fail, for example when you pressed "Check" many times.
- When an update does not work, the screen tells you.
- In a conversation, your phone's music goes down further when the volume is low, so Muse is easier to hear.

## 0.4.0 - 2026-12-29

- You can start a conversation with a word you like, such as "Hey Jolly", instead of "Hey Muse". It is learned from recordings of your voice and reacts to your voice. Ask Muse to change the wake word. The training needs a computer that Muse can use, or enough room on Muse's VM. <!-- wakeword.record, wakeword.add, wakeword.status -->
- "Wake word" in the settings switches between "Hey Muse" and your own word.
- You can go on speaking right after "Hey Muse", without waiting for the sound: "Hey Muse, what's the weather today?"
- The choices in the settings are joined in one control, so it is easier to see which one is on.

## 0.3.5 - 2026-12-29

- The last conversation, on the card beside Muse, can be scrolled back. A tap on it still starts a conversation.
- The Echo Show 5, 1st generation, can take the iPhone's calls after a setup of its own. The steps are in muserooms/echo on GitHub. The lines on calls below are for a device set up this way.
- You can take the iPhone's calls on the Echo Show: answer or decline, mute, end the call, or move it to the iPhone.
- In a call you can say "Hey Muse". The call is on hold while you talk to Muse, and the other person cannot operate Muse. "Hey Muse, hang up" ends the call. <!-- phone.hang_up -->
- You can ask Muse to call someone. The screen asks before every call. Emergency numbers cannot be called. <!-- phone.call -->
- You can ask Muse, by voice or in the chat, to end a call or decline one that rings. <!-- phone.hang_up -->
- You can ask Muse about the iPhone's contacts. They are sent to Muse only if you allow it. <!-- phone.contacts -->
- Calls on the Echo Show can be recorded, and Muse can summarise them. Press "Record" on the call card, or turn on automatic recording in the settings, and after the call say "Summarise the call I just had". <!-- phone.recording, phone.delete_recording, phone.auto_record -->
- The call card shows the photo of the person, from the iPhone's contacts.

## 0.3.4 - 2026-12-29

- The settings have "What's new", to look up what changed at any time. <!-- muserooms.history -->
- The names and messages in the settings are clearer.
- Music fades out quickly when you stop it, instead of cutting off. <!-- media.pause -->
- Music that was playing goes on by itself after a phone call.
- After a phone call, the music's title and buttons work again, and music that has stopped no longer shows as playing.
- Notifications show the icons of apps that are only in your country's App Store.
- The history of your iPhone's notifications and calls is now encrypted on the device.
- In the text of a conversation, what you said no longer slips above Muse's earlier reply.
- While you talk to Muse, what it writes in the same chat shows in the conversation, without a second notification.
- "Hey Muse, show the music player" shows the player on the left of the home screen. <!-- widget.show -->
- You can ask Muse to show the music player while you talk, and use its buttons there. <!-- widget.show -->
- Music played at another speed, such as 2x, shows the pause button and the right position.
- When the phone rings while the screen is dimmed, the screen lights up and shows who is calling.
- You can ask Muse about your calls. They are sent to Muse only if you allow it. <!-- phone.calls -->
- On a phone or tablet, Muse's voice comes from the loudspeaker.

## 0.3.3 - 2026-12-28

- After reading back through a conversation, the "Latest" button goes away as soon as you return to the bottom.

## 0.3.2 - 2026-12-28

- Reading back through a conversation stops at its first line, not in the empty space above it.
- The "Latest" button has a clearer color and place.

## 0.3.1 - 2026-12-28

- More ways of saying yes to a call from Muse are understood.

## 0.3.0 - 2026-12-28

- Your iPhone's incoming calls and notifications show on the screen. <!-- phone.notifications -->
- Muse can call you. Say yes and the conversation starts. <!-- muserooms.call -->
- "Hey Muse" is answered with a sound right away.
- The settings are arranged in groups.
- Muse needs fewer tries to make its room, so it is ready sooner. <!-- scene.brief -->

## 0.2.2 - 2026-12-28

- A widget no longer goes blank after you move it. <!-- widget.show -->
- The room keeps its music and conversation scenes after you change it.

## 0.2.1 - 2026-12-28

- The clock is easy to read in bright and dark rooms.

## 0.2.0 - 2026-12-28

- The app is now called MuseRooms, with a new icon.
- The app updates itself. You can choose the time in the settings. <!-- muserooms.update -->
- Until Muse has made its room, it waits for you in a white one. <!-- display.set_scene -->

## 0.1.2 - 2026-12-28

- You can have up to 100 quick actions. <!-- quick.add -->

## 0.1.1 - 2026-12-28

- Long answers from Muse are no longer cut off.
- A conversation can last up to 30 minutes.

## 0.1.0 - 2026-12-27

- The first version: Muse's room, widgets, conversations with "Hey Muse", and music from your phone. <!-- display.set_scene, widget.save, notice.schedule, media.play, display.open_browser -->
