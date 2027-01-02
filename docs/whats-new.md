# What's new

[日本語](ja/whats-new.md) · [简体中文](zh-CN/whats-new.md) · [繁體中文](zh-TW/whats-new.md)

What changed in MuseRooms, for the people who use it. The same list is under "What's new" in "System" in the settings, and you can ask Muse "What's new?" or "What came with 0.3.0?". Developers find every change in [CHANGELOG.md](../CHANGELOG.md).

## Next version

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
- Scheduled notices are no longer skipped when Muse is slow to wake, and Muse can use the screen right after a conversation wakes it.
- When a check for a new version or an automatic update fails, it is tried again soon, not the next day.
- App icons that could not be loaded because of the connection appear sooner.
- Web addresses and links that start with "http://" now open, over https.
- On Android 14 and later, the app no longer stops when it is opened for the first time, before the microphone is allowed.
- On a phone or tablet, silence from the microphone is no longer taken for the Echo Show's microphone switch, which stopped both "Hey Muse" and taps.
- After another app has used the microphone, "Hey Muse" works again by itself.
- When Muse calls, an answer said at the last moment is no longer cut off.
- The widget card no longer stays shifted when it goes away in the middle of a flip.
- The music card is tidier when there is no track: only a note and the buttons.
- If the app stops in the middle of a call, the recording is kept up to the last 30 seconds or so.
- After a question from Muse that nobody answers, the screen goes back to sleep, and a sleep from the top button does not start listening for "Hey Muse".
- A scheduled notice that could not be sent, for example because the connection just dropped, is sent again.
- Muse no longer speaks, plays sounds or calls while you record your wake word.
- Unpairing from Muse now also deletes the list of the iPhone's apps in the notification settings.
- When you pair again with the same Muse, you can still choose the side chats made on the device, and the chat you had chosen is used again.
- Fixed: a sound in the room could cut Muse off between two sentences.
- Fixed: Muse's voice could break up with a short buzz in the middle of a sentence.
- Fixed: something Muse looked up could go unheard when the answer came late.
- Fixed: a conversation could stay open, with the microphone on, after you stopped talking.
- "Room video size" is gone from the settings. Muse's video generation has a fixed resolution, so choosing "½" did not make it generate smaller videos. Rooms made with "½" still show.
- Ask Muse in a conversation to switch to another side chat, or back to the main one. The conversation opens again in that chat at once, and later ones use it too. <!-- chat.switch, chat.create -->
- In a side chat, the conversation shows the name of the chat at the top.
- The frosted glass behind the cards now moves smoothly with the room. It used to change about once a second.
- Muse now trains your own wake word even when its VM has little free memory. It used to stop before it began.
- When a conversation cannot start or breaks off, the screen now says why, and you can try again from there. A side chat you deleted in the Muse app also goes from the list on the Echo Show.
- During a phone call, asking Muse to "hang up the call" could end only your conversation with Muse, while the phone call went on. This is fixed, and more wordings work. Right after "Hey Muse", just "hang up" is enough. If you say it later in the conversation, Muse asks whether to hang up the call. <!-- phone.hang_up -->
- When you unpair, everything the app keeps for you (such as call recordings and quick actions) is now deleted even if part of it fails at first or the app stops halfway.
- Fixed a problem where a call or notification from your iPhone sometimes did not appear, for example when several came at once.
- When a conversation with Muse begins while the passcode screen is open, that screen now closes. It used to cover the conversation.
- Fixed a problem where the room stopped moving when one of Muse's short action videos could not be played.
- Settings left open now close by themselves even while a web page is playing sound. The page keeps playing.
- In a conversation with video, your avatar now has a white screen that opens from a point, and keeps its size from start to end. Your own words show too, and saying goodbye ends the conversation.
- "Bye" also ends a conversation with a word or your avatar's name around it, for example "OK, bye".
- "Call mode" no longer goes back to voice after a restart or an update.
- Muse's voice no longer has noise in it during a conversation with video.
- When you remove the pairing, the icons of your iPhone's apps are now deleted from the device too.
- Fixed conversations sometimes failing with a timeout when Muse was just starting. The Echo Show now tries once more.
- Fixed the recordings for your own wake word being deleted when a phone call came in while the Echo Show asked whether to send them.
- Fixed settings such as scheduled notices and quick actions sometimes being lost when the power was cut just after a change, and a notice being skipped when the app restarted just before its time.
- Fixed an incoming call sometimes appearing twice in the call history.
- Fixed the last conversation and an open web page still being visible after the Echo Show was paired with someone else.
- Ask for a widget by any name you like. When the Echo Show does not know the name yet, Muse shows the widget, and from the next time it shows at once.
- Tidied the passcode and setup screens: the OK key is in line with the others, and the texts no longer sit too close together.
- Fixed a room video that the Echo Show cannot play taking the place of the one that was there. Muse is now told how to make it anew.
- Echo Show 8 (2nd generation): the microphone is opened in another way, as Muse could fail to understand you there although the mark moved with your voice.
- Echo Show 8 (2nd generation): a conversation no longer changes the call volume set in Android.
- Echo Show 8 (2nd generation): Muse's voice is quieter, to fit that model.
- Fixed a tap in the middle of the screen opening the talk card instead of starting a conversation while Muse's avatar has not been fetched.
- The browser can show the pages sites make for computers. Ask Muse, for example "show the desktop site".
- The browser can play videos protected against copying. Some services may not play, depending on the device.
- Fixed a message of a web page staying on the screen after the browser closed, also over a phone call. It now looks like the other cards.
- Fixed the notice at the bottom of the screen lying over the card when Muse calls.
- The lists and text fields that open from the settings now look like the other cards.
- Fixed a call made on the phone showing as one made from the Echo Show, after a call from the Echo Show had failed.
- Fixed the conversation with Muse not closing, and the picture standing still, after you spoke to Muse in a phone call with "Call mode" set to video. Muse also keeps moving while the Echo Show asks whether to call someone.
- Phone calls keep a volume of their own. Turning the music down no longer makes the next caller quiet, and the volume stays as you set it when the iPhone changes it during a call.
- When the Echo Show is set to Japanese, "Hey Muse" said with a Japanese accent is now recognized more easily.
- Fixed a conversation ending too soon after a question of Muse. It now waits longer also when an emoji follows the question, or when Muse says "let me know".
- With "Call mode" set to video, a short sound in the room no longer stops the countdown that ends a quiet conversation. After a question from Muse, you also keep the longer time to answer until Muse speaks again.
- While Muse cannot be reached, the home screen stays and you can still say "Hey Muse". The full screen "Muse is suspended" is gone. After two minutes, a line at the bottom tells you to open Muse on your phone.
- With "Call mode" set to video, a widget or the player Muse shows now comes up beside the conversation, as it does without video.
- "Let Muse do it", once you turn it off in the browser, now stays off when Muse closes the browser and opens it again.
- Opening the Wi-Fi settings from the home screen, and changing the passcode in the setup, now ask for your passcode first.
- Muse's calls, and the question whether to call someone, are no longer hidden behind a web page, the settings or another question.
- When you put a phone call on hold on the iPhone and go on with it, mute and recording stay as you set them.
- After a conversation that failed, a tap to talk always works again. A room or widget that cannot be saved leaves the one before in place.
- Asking "That's all?" no longer ends the conversation.
- A conversation no longer ends while Muse is still working on something, such as making a picture.
- A widget you tapped away in a conversation comes back when you ask for it again.
- In a conversation with video, you can answer a question on the screen by voice too, such as "yes" when Muse asks whether to make a phone call.
- A long conversation with video keeps its captions and still ends when you say goodbye, even when the connection was lost several times.
- When Muse sends several widgets or rooms at once, all of them are saved.
- A notice late in the evening still comes when the connection returns only after midnight, and after a power cut notices wait until the clock is right.
- When Muse sends two voice messages at once, one no longer cuts off the other.
- The name of your Muse no longer turns into "Muse" when the connection comes back.
- The widget of a notice for some days of the week no longer shows on the other days.
- Muse no longer gets a password or a PIN that a page shows as plain text. Unpairing also deletes the pages the browser had kept.
- Pictures and videos that Muse sends in a conversation show among the captions. Tap one or say "full screen" to see it on the whole screen, and say "next" for the next one.
- The volume buttons and the top button work while a question of Muse or another card shows. Resting the screen with the top button closes the card.
- While you pair with the Muse app, the screen tells what happens in the language you chose, no longer in Japanese only.
- A page or a picture left open no longer wakes the resting screen when it closes by itself after 15 minutes.
- Fixed a recording of your voice sometimes staying on the Echo Show when it was unpaired while you recorded your wake word.
- Fixed Muse being told "no" when a phone call came in while you entered your passcode to allow something.
- Fixed the music staying off and "Hey Muse" going unheard for a while after some phone calls.
- Fixed Muse being told that nobody answered when you tapped Muse and began to talk while it was calling you.
- Fixed "Hey Muse, never mind" not ending the conversation when you said it in one breath.
- Fixed part of a longer message you typed in the Muse app showing as Muse's words in the captions.
- When the pairing ends, something Muse was just saving, such as a widget, can no longer stay for the next owner.
- The room keeps its shape when you come back from the Android settings or another app. It could be stretched and off to one side.
- MuseRooms uses less memory until you open the browser or a widget for the first time. That first one appears a little later.
- While Muse asks for your permission, talk about something else no longer counts as a no.
- A call you answered no longer shows as ringing again after someone else called during it.
- Several quick actions that Muse adds at once are all kept.
- A room you remove no longer stays on the screen, and a web page's question no longer stays lit while the screen rests.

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
