# Changelog

All notable changes to this fork are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Releases are on
[GitHub Releases](https://github.com/muserooms/android/releases).

## [Unreleased]

- Muse can find out whether the owner is nearby, going by their iPhone (`phone.nearby`): beside, near, farther, away or unknown, with a rough
  distance and the strength of the BLE link's signal, which it comes from (`Nearness`). The owner is asked first, with an "Always allow" of its own (`MuseReads.NEARBY`).
  `ACTION_PHONE --es op signal` logs the readings.
- Muse may use it as a hint in a conversation, and check it before it speaks on its own (`sound.speak`, `muserooms.call`). Whether it speaks only when the owner is near is left to
  Muse and the owner (`PhoneCommands.GUIDE`).
- The light and the screen's brightness (`light.now`), and a log of them (`light.log`) and of whether the owner was near (`phone.nearby_log`),
  every 10 minutes over the last 24 hours. The log is on by default, with a switch in the settings, and stays on the device, encrypted
  (`Sensors`, `SensorLog`). Muse gets the light only with the owner's yes (`MuseReads.LIGHT`), the nearness with that of `phone.nearby`.
- The iPhone's notifications come over the link of its sound (ANCS over BR/EDR), and over BLE only when that does not work. An iPhone
  answers on BLE only now and then, so after an update or a lost link they could stay away until it was used (`AncsClient`). The signal's
  strength has a BLE link of its own (`PhoneSignal`), and is unknown until the iPhone answers there. Waiting for it listens for only about 2%
  of the time, so once a minute, and when Muse asks, it listens for half of the time for 8 seconds; not once a minute during a call or music.
  With BLE up the iPhone closes ANCS over BR/EDR and refuses it, so the notifications move to the link that is up (`AncsClient.onLeLink`).
- Each conversation leaves a line in the dump on how Muse's voice arrived: clicks, breaks, samples cut off and hiss, as numbers only (`VoiceCheck`).
- The room leaves the music loop as soon as the music is told to stop here, by voice, by Muse or on the card. It waited 4 seconds more, which is
  only meant for the short stop of a notification's sound (`BluetoothMusic.stopping`).
- The iPhone's notifications come back after the iPhone restarts. The Bluetooth stack kept the old table of its services, and the iPhone
  refused the subscription with error 3, which was taken for "Share System Notifications" being off. The services are now read afresh once.
- Muse Gadget SDK v0.9.0, which follows the official SDK of 2026-12-29: in a video call, a picture whose last packet was lost no longer mixes with
  the next one.
- A spoken answer to a question of Muse's access counts only when nothing else is said (`OwnerAsk.voiceAnswer`). "これから出かけるね" was taken for
  "from now on", and a request that came late ("LINEの通知読んで") for a yes.
- A yes that waits for the PIN answers the question it was given to, and no other; the PIN pad goes with its question, and closing it without a PIN is a no
  (`MuseReadGate`, `RecordAsk`, `CallOut`). Before, it went to whatever Muse asked by then, and Muse was told "declined" while the recording of calls went on.
- A call keeps its mute and whether it is recorded when its sound goes to the iPhone and comes back (`CallVoice.callEnded`). With the recording of
  every call on, one the owner had stopped began again.
- A phone call takes away what lies over its card: the browser, the settings, the PIN pad and the dialogs (`MainActivity.uncoverCall`). The card was
  under them, so nobody could see who called or answer.
- An update waits for a phone call, Muse's own call or words, and a voice being recorded, not only for a conversation with Muse
  (`UpdateMoment`): installing restarts the app, and it cut the call off.
- The answer to Muse's call is a yes, a no, or neither (`OwnerAsk.museCallAnswer`). A yes word anywhere used to start the conversation ("もういいよ",
  "Tokyo"). Now the yes has to begin the answer, and words that say neither turn the frame yellow and are asked for again, up to twice. `muserooms.call`
  returns `unclear` when it stays so.
- The words to say or press in a dialog are bold, without quotation marks.
- Muse's call card shows the avatar's still, whole, in place of the Muse mark. Without a still the mark stays.
- Pictures are loaded no finer than the screen can use, and those over 40 megapixels are refused as `too_large` (`Pictures`). Only the file's size was
  limited, so a small file with many pixels stopped the app ("trying to draw too large bitmap"), as a room again at every start.
- A failure in one round of a repeating job (scheduled notices, following the phone, turning the music down, avatar updates, old recordings,
  the light and nearby log) no longer ends the job until the next start (`oneRound`).
- A notification whose app icon cannot be saved (a full disk) no longer stops the app; the icon shows and is fetched again next time.
- The browser keeps at most three popups over a page. A page cannot open more by itself; when a person does, the oldest one closes.
- Music that was turned down for a conversation comes back to its level after a phone call that ended the conversation (`MusicDuck`). The call
  mutes the music, and its 0 was taken for a level someone had set, so the music stayed quiet.
- A voice Muse sent (`sound.speak`, `muserooms.call`) stops when the owner's phone rings or a call starts, and none begins during a call
  (`busy`). Muse's own call then ends as `no_answer`, with the phone given as the reason.
- The call card follows the owner to a second call and back: name, number, photo and time (`CallFaces`). It kept those of the first one.
- The settings, the passcode pad and open questions close when nobody touches the screen for the resting time (15 minutes at the latest), and the
  Echo Show can rest then (`IdleScreen`). Open settings kept it awake, and unlocked, for good. A page that plays sound is no longer dimmed or closed.
- iPhone notifications that arrive while the link moves between the phone's two radios (about 3 seconds) are shown and kept (`AncsRouter`). The phone lists
  them as earlier ones afterwards, and all of those were skipped. A call no longer looks over during the move.
- The app goes on when the renderer of its web pages goes away, as Android does when memory runs out. A widget loads again after a moment (longer each time
  in a row, `PageCrashes`), the browser opens its page once more. Android stopped the whole app before.
- Unpairing during a recorded phone call stops the tape there and keeps the call up to that moment, whole. The tape went on, and the parts already saved were deleted.
- The switch that turned the wake word off is gone; holding the top button turns the microphone off. The switch was also the only way back after an end of a
  conversation that could not be confirmed, so that pause now lasts only while the end is still being sent (`PendingEndCalls`). `ACTION_TOGGLE_WAKEWORD` and
  `wake_word_enabled` of `muserooms.health` are gone with it.
- On a phone Muse's voice plays as media, not as an assistant (`VoiceOutput`), and is turned up as on an Echo Show (`LoudVoice`). A device that can make
  calls counts as a phone even when it lists no earpiece. The voice was reported to come from the earpiece in a conversation, while the chimes came from the loudspeaker.
- When the owner's own wake word cannot be read, the microphone goes on (`DeafEar`). The whole capture loop failed and started again every 1.5 seconds, so a
  conversation started by a tap heard nothing either. The word and its speech model are now tried again, the screen says so, and "Hey Muse" is not turned on by itself.
- The notice of a newer version stands beside a widget, not half under it (`NoticePill.place`).
- The logs of notifications, calls, light and nearness outlive a start at which Android Keystore does not answer (`SealedFile.waiting`): they were taken for empty and written
  over. The log of light and nearness also outlives a start with a wrong clock, as after a power cut (`Sensors.rightNow`).
- The conversation card, widgets and notices have the same rounded corners (`CARD_RADIUS`).
- On a phone with a camera in the screen the layout fits what Android leaves of it (`readScreenGeometry`); it ran off the right edge. "Latest" on the conversation card has
  the size of the other words on any screen, a video call no longer writes its mode over the captions, and the avatar of a room without a scene is not shown twice.
- Hanging up ends only the call the owner is in (`HandsFree.hangUp`). The iPhone was asked once for every call there was, so one on hold, or another still ringing, went too.
- Words that arrive within 2 s of a question coming up do not answer it (`AnswerTiming`). The text of an earlier "うん" could arrive when the question to make a phone call, or to let Muse read
  something, was already on the screen, and was taken for a yes.
- The warning that the wake word is paused, as the end of a conversation could not be confirmed, stays for as long as it is. Connecting again, which the app does by itself to send the end, and
  another conversation took it away early.
- "Answer" on Muse's call opens the conversation also when the call that listened for the answer closes slowly. It gave up after 3 seconds, while a closing call may hold the next one back for 8.
- A conversation does not close when Muse runs a command such as the volume for something said later. Only the first words after the wake word can be a quick action, but the window for them stayed
  open for 10 seconds.
- With two phones connected, calls are those of the set phone (`HandsFree.theirs`): it is the one that rings, is called from, and whose contacts are used. It was whichever connected first. Without a
  set phone it still is.
- "Let Muse do it" in the browser is a switch that shows whether Muse may work the page, and is on when the browser opens. It looked off then, and after 45 idle seconds, though Muse could act. While it
  is off Muse can neither read the page nor open another one, which turned it on again.
- `browser.read` never gives what is in a password field. A field without an `aria-label` was labelled with its value. Fields for passwords shown as plain text, by their name or `autocomplete`, count too.
- While Muse's VM does not answer, a scheduled notice asks for the link again every 15 seconds, and is tried again within its hour when it could not be sent; it was
  marked as sent before that. A conversation that woke the VM also has the link for commands connect at once, not minutes later.
- A failed look for a new version is repeated after 10 minutes, not after six hours, and a failed automatic update within the same hour, not the next day. Muse is told of an update again when the
  message did not go out.
- An app's icon that could not be fetched for lack of a connection is asked for again after 5 minutes. It was noted as missing for a day, as if the App Store did not have the app.
- An `http://` address or link opens over https. Android opens nothing unencrypted here, so it showed an error page. A site without https still does.
- On Android 14 and later the app no longer stops at its first start and after a boot. Its service named the microphone before it was allowed, which Android refuses from 14 on. It starts as
  `specialUse` and takes the microphone once it may (`MuseRoomsService.toForeground`).
- A Bluetooth profile the device does not have is asked for once (`PhoneWatcher.ask`). With "Connect automatically" on, a request was added every 30 seconds while the phone was away and never let go.
- `AudioCaptureLoop` starts one capture loop only, also when two threads ask for it at the same moment.
- The registered quick actions are saved in one step, as the notices are. A power cut while saving could lose all of them.
- On a phone or a tablet the microphone is always on (`MicSilence`, `MicGate.present`). 0.6 seconds of pure silence was taken for the switch of an Echo Show, and neither the wake word nor a tap
  worked while it lasted.
- The microphone is opened anew when another app stops recording and when the device's own mute ends (`MicSharing.cameBack`).
- An answer said at the end of the 15 seconds of Muse's call is waited for, up to 6 seconds more (`AnswerWait`), and an answer that comes together with the end of the time counts once.
- `ACTION_CHECK_UPDATE` answers within 8 seconds; a check or an install that takes longer goes on without it.
- The widget card is back in its place after a flip through the stack was cut off, and a widget whose time is over no longer takes the next one with it.
- The music card with no track shows only the note and the buttons, with no "Not playing", device name or lone 0:00, says "Playing" when only the title is unknown, and leaves no empty line for the artist.
- A recorded call survives the app being killed: what there is of it is kept every 30 seconds, encrypted, and becomes a recording the next time.
- A question for the owner that nobody answers leaves the screen in the rest it woke it from, so a rest from the top button does not listen for the wake word afterwards.
- A scheduled notice whose message surely never reached Muse (refused, or no link) is sent again, up to 3 times.
- `sound.play`, `sound.speak` and `muserooms.call` answer "busy" while the owner records their wake word.
- Unpairing also forgets the iPhone's app names and which of them were turned off (`PhoneNotices.forgetOwner`).
- Pairing again with the same Muse carries over the list of side chats made on the device, and the one chosen (`ChatTargets.takeOver`, #73). They were tied to
  the pairing, whose key is new each time. Another Muse never gets them: they are taken over only when the Muse's VM ID matches.
- `scene.brief` has Muse compare the shape of things in a finished clip with the reference picture, and look for what is missing at the top and bottom (#78). A room was
  stretched upright by about 1.3 while its video was made, and lost its ceiling.
- Muse Gadget SDK v0.10.0. The room uses its `holdMicDuringReply`: the microphone stays shut through the pauses of Muse's reply, where a
  sound in the room could cut Muse off. A reply starts once 60 ms of it have come, so a late packet leaves no gap. Results that Muse
  reports late are heard, a call ends on silence again, and a video call survives a passing network error.
- Settings: the size of room videos ("½", scaled up) is gone (`SceneSize`). Muse's video generation always makes 720p, so asking for a smaller scene
  did not make a smaller video. Rooms made at half size still show.
- `chat.switch`, and `chat.create` with `select=true`, move the conversation that is on: it closes at once and a new one opens in the
  chosen chat, over a connection made ahead and with the card still on the screen (`ChatMove`; `reopens` in the result). Before, the choice was used from the next conversation. A talk in a held phone call stays.
  The guide says that only these commands move the calls: Muse had made a side chat of its own instead, and told the owner it had switched.
- "Go back to main" or "switch to the … chat", said on its own in a conversation, is taken by the device itself (`ChatWords`): Muse sometimes only
  answered, without running `chat.switch`.
- The conversation shows the name of the side chat it is in, and changes to it with a short move (`ConversationWindow.setName`).
- The frosted glass of the cards is drawn with GL from the same frame as the room (`ui/glass/`), so it moves with the video and with the card. Before, it was a
  small copy renewed once a second (`RoomGlass`, now gone). Where GL fails, the cards are plain grey and the room plays on.
- Muse trains a wake word also when its VM shows little free memory; it was told to stop below 1.5 GB (`WakeWordCommands`).
  It uses v0.1.2 of muserooms/wakeword, which goes on as well.
- A conversation that does not open or breaks off is explained on a card, with a button to start again (`CallFailures`, `CallFailureCard`), while the
  edge of the screen glows yellow (`SignalMode.FAILED`). Only the edge flashed red before. A side chat deleted in Muse made every conversation fail with HTTP 500: Muse is now asked whether the chat exists
  (`openSideChat`), and a deleted one goes off the list and the main chat is chosen (`ChatController.dropGone`). Also looked up when the settings open and for `chat.list`.
- Muse Gadget SDK v0.10.1: a conversation ends on silence in a noisy room too. Any sound at the microphone stopped the countdown; now only what
  Muse takes for speech does.
- "Hang up the call", said to Muse in a phone call, ends that call in more wordings and also later in the talk (`PhoneWords`). Muse said it had hung up and ended only its own
  conversation; `phone.hang_up` now tells it the difference. "終わり" alone, which may mean either, no longer ends the talk while a call is held (`EndWords`): said right after
  "Hey Muse" it ends the phone call, later in the talk Muse asks.
- After unpairing, a feature that failed to delete its part of the last owner's data kept the ones after it from deleting theirs, and nothing went on with it when the app was
  killed meanwhile. Each part is now deleted by itself and tried again (`OwnerData.forget`), and a mark in the app's storage has the next start finish it. The log of light and
  nearness and the quick actions go at once with the pairing.
- An iPhone's call or notification could be lost when others came right behind it while Bluetooth was busy: each of them used up one of its tries at once (`AncsAsks`). The link
  to the iPhone is also tried again when Bluetooth does not take the connection (`AncsLink`) or the second read of the services (`AncsSetup`), and services that are not all
  there yet no longer count as reading.
- The passcode pad goes when a conversation with Muse begins, as it does for a phone call. It stayed over the conversation, and the passcode then opened the settings over it.
- A one-shot clip in the room that cannot be opened, never starts or stands still is given up, and the room's own loop goes on. It was tried again and again, and the room stood
  still meanwhile (`RoomView`).
- Muse is told the truth in three cases: `sound.speak` fails with `interrupted` when a ringing phone stopped the voice, `quick.add`, `quick.remove`, `notice.schedule` and
  `notice.remove` fail when the change could not be saved, and `muserooms.guide`, `muserooms.update` and `muserooms.history` are refused to a Muse that is not paired any more.
- The phone's music: the track's name no longer blinks between two tracks, and the player stays its two minutes from the pause on. A cover that could not be read is tried again,
  three times at most.
- The line at the bottom of the home screen: its colours and icon follow at once when the microphone goes off, "tap to talk" no longer lies over the talk card, and the line
  about an unreadable wake word has no dark microphone on its dark ground.
- Settings, a passcode pad or a question left open over a web page that plays sound close by themselves too, after the same time as elsewhere (`IdleScreen`).
  The page goes on. Before, the sound kept them open.
- The token dialog goes with its screen, and `reset` of `ACTION_PREVIEW_UI` ends the `offline` sample too.
- `muserooms.call`: when the owner presses the answer button, Muse is told `accepted` only once the conversation is on. When it cannot open, Muse gets `no_answer`
  with the reason, instead of going on as if they were talking (`MuseRing`).
- Conversations with video: Muse is on white over the whole screen, which opens from a point (`VideoStage`), instead of in a round frame. The live video shows Muse
  as large as the still picture before it (`FigurePlace`). The owner's words, which come by the chat there, show in the window, and an end word ends the talk.
  "Call mode" is kept over a restart.
- An end word may have a word or the avatar's name around it: "OK, bye" (`EndWords`).
- Muse Gadget SDK v0.10.2: Muse's voice in a conversation with video no longer has gaps, heard as noise, when a packet comes a little late. 100 ms of it are gathered
  before it plays, and again after a gap.
- An emergency number written with a leading `+` is left to the phone, too (`Dialing`). A widget whose `from` and `to` are the same time is refused; it was
  saved but never shown (`WidgetControls`).
- Conversations with video, from a review: one that Muse began is by voice, so the room stays in view (`talkHasVideo`). On a change of the chat Muse's picture stands
  in until the next video, and each video is whitened from its own colors (`VideoStage`). The text the app sends with a recording does not show as the owner's words
  (`ChatFile`), an endless message does not stop the captions, and after a late connection a "no, I'm fine" does not end the talk (`CallThread`).
- The icons of the iPhone's apps go with the pairing: they stayed on the device and told the next owner which apps the last one had (`AppIcons`).
- A request to Muse that ran out of time counts as a failure, not as a stop (`throwIfStopped`). A conversation begun while Muse was still starting
  ended after 20 seconds without its second try, a new side chat that got no answer said nothing, and a timed-out step kept the last owner's data
  from being deleted to the end. Also: hanging up during a change of the chat still waits for the last conversation to close, a voice of Muse that was
  stopped as it began stays silent, and a wake word recording ends after 90 seconds without a word also with the microphone switched off.
- The recordings for the owner's own wake word are deleted only when the owner presses Cancel (`WakeAsk`). A phone call that took the question
  away counted as a no. Muse calling off a recording (`wakeword.delete_recordings`) also stops one that waits for the end of the conversation, and
  a file for the chat is not sent to the main one when the chosen chat cannot be read.
- What Muse and the owner set is written to the storage before it replaces the old file (`File.becomes`): notices, quick actions, widgets, rooms,
  the wake word and recordings. A power cut just after a change could leave an empty file. A scheduled notice counts as sent once it has gone out:
  an update or a power cut in between lost that day's. A lost link no longer makes a new chat for the notices.
- A call whose notification comes again over the iPhone's other link is kept once in the call history (`CallJournal`). After the clock was set
  back, the wait after wrong passcodes comes to an end (`OwnerPin`). The browser's address bar shows the site itself, not a name written before an "@"
  (`SpaceControls.label`).
- What the last owner said does not stay behind: the talk card forgets the last conversation (`LastTalk`), an open page closes, and the page of a
  pinned note is deleted. The app's own widget pages are written again when Android cleared its cache, and a full disk no longer stops the app there
  (`OwnWidgets`). The glow at the edge no longer jumps when the clock is set.
- What a widget is called comes from Muse alone (`words` of `widget.save`): the app no longer guesses it from the widget's name. A request by
  any other name goes to Muse, which shows the widget, and the conversation closes by itself (`QuickRequests.museRan`).
  With `word` of `widget.show` Muse says what the owner called it, and the device shows it at once the next time.
- The OK key of the PIN pad is in line with its row (it was aligned by its smaller letters), and the setup's second heading has room above it when
  the text before it takes two lines.
- A video this device has no decoder for (10-bit, 4:2:2 or 4:4:4 colour) is refused with `not_playable` and how to encode it, instead of taking the
  place of the room or the action that was there.
- Values for one model of device are in one place (`DeviceProfile`): the size of what the screen shows, its brightness at rest, how the microphone is opened and how Muse's
  voice is played. Every other model works as before.
- Echo Show 8, 2nd generation (`athena`): the microphone is opened at 48 kHz in stereo and unprocessed, and the right channel is used (`StereoMic`), with the usual way as
  the fallback. Android's call volume stays as set by hand in a conversation, and is put back after a phone call. Muse's voice is at 25% of the loudness that fits
  the music (`VoicePercent`). Thanks to [ykanbe](https://github.com/ykanbe), who found the causes on
  that model and wrote [the changes](https://github.com/ykanbe/android/tree/fix/echo-show-8-audio) this is based on. Not yet run on that model in this form.
- Changing the settings of the wake word several times in quick succession no longer leaves the microphone open twice, or the wake word unheard
  (`AudioCaptureLoop`). The next one to listen stopped the one before it, but never began when it was replaced at once.
- A tap on Muse starts a conversation also while her avatar is not there, as when it could not be fetched (`RoundFrame.span`). Her place was taken
  for the left edge of the screen, so a tap anywhere opened the talk card.
- Muse switches the browser to desktop sites when asked (`browser.desktop`), for all sites and kept (`DesktopMode`). Pages get the user agent and the client hints of Chrome on
  Linux, without the device's name, and are shown whole (`SiteIdentity`).
- Sites in the browser may play protected videos (`RESOURCE_PROTECTED_MEDIA_ID`). Every such request was refused before. The camera and the
  microphone still are.
- What a web page asks by itself (`alert`, `confirm`, `prompt`, leaving a page) shows as a card of the app and goes with the browser (`PageDialogs`).
  Android's own dialog stayed on the screen after the browser had closed, also over a phone call.
- While Muse calls, the notice at the bottom of the home screen waits, as it does for a call of the phone (`StandbyNotice`). It lay over the card.
- The lists and the fields the settings open (the chat, a new chat, the wake word, updates, the phone, the SDK token) are cards of the app
  (`ChoiceCard`, `MuseCard.field`). They were Android's own dialogs.
- A call that Android could not make from the Echo Show no longer marks the next one, made on the phone, as made here (`HandsFree.dial`).
- A conversation with Muse in a phone call is by voice, also with the video on. Its video had no place beside the call's card, but it stopped the
  room's. When the phone call is over first, the conversation goes on as any other (`CallAside`): it kept the state of a held call, without a window,
  a button to end it, or the words that may mean either call.
- Muse's live video stays beside the card that asks whether to call someone (`ScreenPlan.videoInView`). It was hidden while the room stood still for it.
- The caller's volume is kept from call to call, apart from the music's (`CallLoudness`): each call began again from the music's level. What the
  phone sets in the middle of a call is put back to it too, not only just after the answer.
- While the device is in Japanese, "Hey Muse" is heard with a model that learned the Japanese way to say it too, from
  nuitsjp/muse-gadget-android v0.5.1 (`HeyMuse`, `res/raw/hey_muse_ja_en.pte`). In other languages, and when it does not run, Meta's model in the SDK
  is used as before. A change of the device's language opens the right one. The SDK is unchanged.
- More replies of Muse count as a question, after which a silent conversation stays open for longer: with an emoji or a bracket after the
  question mark, and endings such as 「どうする」, 「教えてね」, "let me know" and 「吗」 (`Questions`).
- Muse Gadget SDK v0.10.3. In a conversation with video, sound has to last about 0.3 s to count as speech: any short one cancelled the countdown on
  silence. The longer wait after a question of Muse lasts until its next reply.
- The link to Muse follows the official clients when the VM does not answer: it asks for the VM to be woken (`POST /vm/wake`) and tries again after
  2 seconds to a minute, also when the server lists the VM as `SUSPENDED` (`ServicePolicy` with its defaults). The full screen "Muse is suspended" is
  gone. The home screen stays, "Hey Muse" and a tap still start a conversation, and after two minutes a line at the bottom says to open Muse on a phone
  (`vmUnreachable`), since the server may refuse to wake the VM for a device.
- A recorded call that ends right at one of its 8-minute cuts no longer leaves an empty last part, which Muse could not read (`CallRecorder`).
- After a new pairing, the settings tell again how to share the iPhone's notifications, until that iPhone has shared them (`PhoneNotices`).
- What lies over what on the screen is decided in one list (`ScreenLayer`, `ScreenLayers`). The call card has a layer of its own, apart from the home
  screen, so the question whether to call someone also shows in a conversation with video. Widgets and the player show there, too.
- "Let Muse do it", switched off in the browser, stays off when Muse closes the browser and opens it again, or a call takes its place. It came on
  again, so Muse could get past it (`SpaceControls.putAway`).
- Android's Wi-Fi settings, opened by holding the notice line while there is no network, ask for the passcode, as the settings do.
- The setup's passcode step asks for the passcode in use before a new one is set (`OwnerGate.setNewPin`).
- When Muse calls, an open web page, the settings and questions make room for its card, as they do for a call of the phone. The question whether to call
  someone is no longer hidden under the settings, the passcode pad or a widget's question. A press on it answers for the person it showed.
- The question about a widget's hosts keeps its buttons on the screen however many hosts there are, and the notice line no longer shows through a call card.
- A call the iPhone puts on hold is no longer taken for over: mute and the choice to record stay when it goes on (`CallsNow`).
- "Use iPhone" within two seconds of a call made here is no longer undone, and no call is made when the phone rang after the owner's yes.
- A conversation that starts in the moment the phone rings gives way to it, as one that was on already does.
- Recorded calls are deleted after 24 hours also on a device that no longer takes calls.
- A conversation that fails under Muse's own call or a held phone call no longer leaves the screen deaf to a tap; one given up while it waited for Muse says so.
- A new scene, clip or widget replaces the old one only once it is saved; before, a full storage or a power cut could lose both.
- Asking "終わり？" or "That's all?" no longer ends the conversation, "电话挂了吗" no longer the phone call, and "この前の" or "次は" no longer changes the track.
- The silence of a conversation is not counted while Muse works on something (`agent.status` of the chat, `MuseAtWork`), five minutes at the most.
- A widget tapped away in a conversation shows again when `widget.show` asks for it. The service's dump and the log name the widget, scene, display and sound commands with their result, without any of their contents.
- In a conversation with video, words said to this device (`chat_context` of `message.user`) answer a question on the screen, as they do by voice. What was typed elsewhere still does not.
- The chat of a conversation is followed until the conversation ends, however often the link breaks. Before, a conversation with video had no captions of the owner and heard no goodbye after five breaks.
- Files that Muse sends at the same time (rooms, widgets, their data) wait for each other for up to 20 seconds. Before, all but the first were refused as `busy`.
- A scheduled notice may be an hour late across midnight too, and none is taken as due while the clock is wrong after a power cut (`RightClock`).
- A second recorded message of Muse is refused as `busy` while the first one is still being downloaded; it used to cut the first short.
- Muse's name stays as it was when a new connection does not tell it; it fell back to "Muse".
- The widget of a scheduled notice with `days` shows by itself on those days only. Asked for, it shows on any day.
- Browser: a password, PIN or one-time code field that the page shows as plain text is known by its name and its words (`pass`, `pw`, `pin`, `otp`, パスワード, 密码 …). Unpairing waits until the open page is gone and deletes the cache too.
- Pictures and videos of the chat (`delta.presentation`) show among the captions of a conversation and, by a tap or by voice, on the whole screen (`ChatPictures`, `FullPage`). Their files come from Muse's VM and stay until another conversation has new ones. Muse opens, changes and closes them with `picture.full`. Going on and back, they slide (`PageTurn`). Of several that came one after the other, the first opens.
- `scene.brief` asks for the pairing first, as every other command does. Its answer is a fixed text.
- Asked to enlarge a picture (画像を拡大して), Muse could replace the background of its room with it. The guide, `display.set_scene` and `picture.full` now tell the two apart. Muse says little when it enlarges one.
- Over ADB, the export of the wake word's recordings (`ACTION_VOICE`) checks the name before it deletes the last export: `..` could delete other files of the app. `ACTION_WAKE_TEST` (debug builds) only opens files that are in the cache.
- The volume buttons and the top button work while a question of Muse or another card shows. Resting the screen with the top button closes the card.
- While you pair with the Muse app, the screen tells what happens in the language you chose, no longer in Japanese only.
- A page or a picture left open closes after 15 minutes without waking the screen from rest (`RestKeeper.gone`). Its closing counted as use, so the screen came on with nobody there.
- Unpairing deletes the recordings of the owner's voice that were still being written at that moment (`VoiceRecorder.forgetOwner`), and the plain copies made with `ACTION_VOICE` `--es op export`. Both stayed.
- A phone call or a conversation that takes the passcode pad away while the owner allows something answers Muse's question with "no answer" (`PinPad.close`), no longer with a no. Muse was told not to ask again.
- After an answered phone call, the iPhone's notice of the ring counts no more (`AnsweredRing`). Where it stayed longer than the call, the owner was taken to be on the phone until it went, 3 minutes after the ring at most: the music stayed off, and "Hey Muse" was not answered.
- When the owner opens a conversation of their own while Muse calls them, `muserooms.call` answers "accepted" with a note, no longer "no_answer" (`MuseRing.takenByOwner`). Muse's call is refused at once while the owner is dialling (`ownerOnPhone`).
- "Hey Muse, never mind", said in one breath, closes the conversation (`EndWords.matches`). The words were compared together with the wake word, so only a goodbye worked there.
- The captions keep who said a long message, or one with empty lines in it (`CallTranscript`). Such a message of the owner showed in part as Muse's, and the mark of its speaker could be cut off.
- A call dialled from the Echo Show just as the iPhone went out of reach is forgotten (`HandsFree`). The next call made on the iPhone itself was taken for one made from the Echo Show.
- When a phone call or the rest of the screen takes a question of Muse's away, Muse is told at once that nobody answered (`CardAnswer`), not after 40 seconds.
- When the pairing ends, something Muse was just saving, such as a widget, can no longer stay for the next owner.
- The room is no longer stretched and off to one side after another app or the Android settings were on the screen.
- Android's web engine is loaded with the first web page or widget, not at the start of the app. Until then it takes no memory; the first page after a start appears a little later.
- A question of Muse's is refused by voice only with words that say nothing but no. "結構いいね" or "いや、もっと大きくして" in a conversation counted as a no, and for a widget's sites it was kept (`OwnerAnswers`). "No, thanks" is understood.
- A call that was answered does not ring again on the screen after somebody else rang during it (`AnsweredRing`).
- Quick actions that Muse adds at the same time are all kept (`QuickActions`).
- A room that is taken away leaves the screen also when no clip of the avatar follows; a web page's question goes when the screen rests; going back from a popup that still loads does not wait 8 seconds; a widget flipped while it slides in comes to its place.

## [0.5.0] - 2026-12-30

- Muse's voice is as loud as music at the same volume. Songs are made much louder than speech, so the voice sounded small beside them,
  even with no music on. The app measures the voice as it plays and turns it up, by at most 14 dB, without distortion
  (`VoiceLift`). Recorded messages (`sound.speak`, `muserooms.call`) are turned up by as much.
- Muse's voice follows every step of the volume. Its stream has 5 steps and the music 15, so at some volumes it was about 5 dB
  too quiet or too loud (`VoiceSteps`).
- Music plays one level lower than before beside the voice, and its top is one level lower (about 3 dB on an Echo Show 5). The volume
  is taken down by a level once, at the update; the voice stays as loud (`CallVolume.top`, `VoiceSteps.ABOVE_MUSIC`).
- The other side of a phone call is as loud as Muse. It was not turned up, and with the 5 steps of the call volume it was often
  5 dB too quiet besides. The volume keys move it in the music's small steps instead of up to 14 dB at once (`CallLoudness`).
- The owner's own wake word works in a phone call. Only "Hey Muse" did (`OwnerWakeEar`).
- The screens are translated into Chinese, Simplified (`zh-CN`) and Traditional with Taiwan's wording (`zh-TW`), and so are the
  documents for people who use the app (`docs/zh-CN/`, `docs/zh-TW/`). Quick actions, the words that end a conversation or a phone
  call, and the answers to a question on the screen are understood in Chinese. A permission takes only a whole answer (`ChineseAnswers`).
- Muse settles whom to call (`phone.call`). When several people or numbers match, nobody is called and Muse gets them (`result: choose`),
  after the question about the contacts, and asks the owner in the conversation. The list to choose from on the screen is gone. The
  one person then shows on the call card, which takes the conversation's place, with "Cancel" and "Call"; a yes or no said aloud
  counts as before.
- The sample screens for pictures (`ACTION_PREVIEW_UI`) are in the language of the screen (`PreviewSamples`), and sample notices are not kept.
- The list of quick actions names a widget in the language of the screen. In English it showed the Japanese word, such as 天気.

## [0.4.1] - 2026-12-29

- The update check no longer uses GitHub's API, which takes 60 requests an hour from all devices of a network together. Past that,
  the check said it failed, and Update did not install. It reads the address of the latest release's page and `SHA256SUMS` instead.
- GitHub is asked for a new version at most once a minute, by the settings, Muse (`muserooms.update`) and an update together. "Check"
  is off meanwhile, and Muse gets the last answer.
- An update started by hand or by Muse that did not work says so on the screen. It ended without a word, after "Updating". A failed
  check is logged.
- Music goes at least 18 dB under Muse's voice in a conversation. At low volumes it went down by 9 dB only, and drowned the voice.

## [0.4.0] - 2026-12-29

- A wake word of the owner's own that listens to their voice. The owner asks Muse for one. Muse asks which word, and for permission to
  run the training program, [muserooms/wakeword](https://github.com/muserooms/wakeword) v0.1.1, on the owner's computer or on its VM.
  A card leads the owner through 25 lines to say (`wakeword.record`). Muse trains the word from the recordings, calls the owner when it is
  done (`muserooms.call`), and brings the word back (`wakeword.add`). Sending the recordings and changing the wake word each need a press
  on the screen. `wakeword.status`, `wakeword.send` and `wakeword.delete_recordings` go with it, and `muserooms.guide` has the topic wakeword.
  The app runs the word (`OwnVoiceDetector`, about half of one core on an Echo Show 5) in place of "Hey Muse", and has a settings row to
  switch between the two. Recordings and the word are encrypted and go with the pairing. In a phone call "Hey Muse" stays the word.
  The speech model it runs on is fetched and checked when a word is added; it is not in the app. For developers: `ACTION_VOICE` and `ACTION_WAKE_WORD`.
- In the settings, the choices of a row (sensitivity, talk mode, silence, sleep, scene size) are joined in one control, and the
  wake word is picked from a list.
- Words said right after the wake word reach Muse ("Hey Muse, play music" in one breath). The start sound cut off about the
  first 0.6 seconds; it now plays only when nothing follows the wake word (`WakeOpening`).
- The wake word is heard about a second sooner after a conversation.
- LiteRT (TensorFlow Lite) is a new dependency, for that model. Native libraries are compressed in the APK.

## [0.3.5] - 2026-12-29

- The card with the last conversation scrolls, so all that is kept of it can be read back. Touching it to scroll
  started a new conversation. A tap still does.
- The list of people to choose from before a call has more room between its rows.
- The iPhone's calls on the Echo Show (0.3.4) can now be set up by anyone with an Echo Show 5, 1st generation, with
  `setup-calls` of [muserooms/echo](https://github.com/muserooms/echo) v0.2.0; the documents and the list of what is new say so.
- `docs/features.md`: a tour of the features with their screens. `ACTION_PREVIEW_UI` has `phone_ringing`,
  `phone_calling`, `phone_talking` and `muse_calling` for them, and `clock` shows the name as Muse.
- The line with the track playing no longer lies over that card.
- A conversation that opens with a long text goes on to its newest line. It could stay at the first one.

## [0.3.4] - 2026-12-29

- A ringing iPhone wakes the screen from rest. The card with the caller was there, but hidden on the dimmed
  screen. When the ringing stops and nobody touched the screen, it goes back to rest.
- The incoming call card goes away when you answer. It stayed until the call ended, and also came up for a
  call made from the iPhone. During the call the music stays off, as while it rings, and Muse does not listen unless the call is taken here (below).
- The screen edge no longer flashes red, and the Muse mark no longer turns red, when another app takes the
  microphone. Android gives MuseRooms silence then, which was taken for a switched-off mic.
- Groundwork for taking the iPhone's calls on the Echo Show itself (the `phone` package): answering, hanging up,
  both ways of the sound, and a card for the call with the caller's number, and with buttons to answer or decline, then to mute, end the call
  or move it to the iPhone. It does nothing yet on an ordinary device: it needs a system service, `callaudio`,
  that is not released. There the card still only tells who is calling. The sound of a call
  is carried at 16 kHz, so voices are clearer, and waits less in the app. The call has the microphone to itself, in
  the device's own setting for calls. A howl between two phones in one room is taken out.
- The card of a call made from the iPhone names the other end, from the iPhone's contacts, on an Echo Show set up to
  take calls. Muse can look someone up in them (`phone.contacts`) when
  you allow it, once or from now on, and gets only the people who match.
- Muse can read the iPhone's calls, made, answered and missed (`phone.calls`), when you allow it, once or from now on.
  An Echo Show set up to take calls has the iPhone's own list, up to 100 of each; others have the last 7 days.
- The settings have "Muse access" under "Phone": the iPhone's notifications, the call history and the contacts, each
  with what you allowed. `phone.notifications` no longer includes calls, nor other apps' notifications of a call; they are in `phone.calls`, asked about by itself.
- Music that a phone call stopped plays on 2 seconds after the call, unless it was changed on the device or by Muse meanwhile.
- Music over Bluetooth follows its sound (Android's list of what plays) where that differs from the phone's last word: after
  a call the iPhone can stop telling the track and whether it plays. The buttons then sent "pause" whatever was pressed.
  MuseRooms notices this in silence, and connects the music (not the calls) anew, which brings the track back.
- The play button changes at once when pressed; the iPhone's sound can take seconds to follow.
- The music card is no longer kept away for good when the music plays on right after a call, and comes when asked for.
- A caller's name and photo appear during the ring when the contacts are still being copied as it begins.
- The history of the iPhone's notifications and calls is encrypted on the device (AES-256-GCM, key in Android Keystore). One
  kept in plain text by an older version is encrypted when the app starts.
- In a conversation's captions the user's words stand where they were said. They were put above any reply that had begun
  less than 8 seconds before, also when they were an answer to it. Their place is now kept when Muse takes them in.
- During a conversation MuseRooms follows its chat (`/chat/subscribe`, over the control link) and puts what Muse writes there
  into the captions, unless Muse said the same. The Muse app's notification of a message that is in the captions gets no card;
  it stays in the history.
- The music player shows in a conversation. It counted as due only for its few seconds at the front of the home screen, which
  a conversation never started. `widget.show` and `widget.hide` take `music_player`, `widget.list` names it (`built_in`), and
  `media.play` shows it also when the music plays already. `media.show_queue` works in a conversation too.
  Its buttons and playlist take taps there as well (any tap used to close it), and it stays for 20 seconds after a touch.
- Quick actions know the music player: "Hey Muse, show the music player" (音楽プレイヤー表示して, 音楽のウィジェット表示して) shows it on
  the left of the home screen without a conversation. It also stays for its time when the conversation it was asked for in ends.
- `sound.speak` during a conversation tells Muse to write the message in its chat instead, where it shows at once.
- The talk card shows one line, "Tap to talk to" and the avatar's name, instead of two.
- App icons on notifications are looked up in the App Store of the owner's country too (language, then time zone). Apps
  sold only there had no icon.
- The call card shows the photo from the iPhone's contacts. "Use iPhone" moved to the card's top corner.
- Calls taken on the Echo Show can be recorded, for Muse to summarise when you ask (`phone.recording`): with "Record" on
  the call card, or every call once you turn that on in the settings. The last 5 recordings stay on the device for 24 hours, and go to Muse only when you allow it.
- Muse has a guide to the iPhone's notifications, calls and contacts (`muserooms.guide`, topic phone).
- The call history that Muse can read, once you allow it, now has one entry for each call: whether you answered,
  how long you talked, and the number where the hands-free connection gives it. It had one entry for the ring and
  one for the talk, and did not say what came of the call.
- Touching the room while the call card is up no longer opens the talk card behind it, to show when the call ends.
- On a phone, or another device with an earpiece, Muse's voice comes from the loudspeaker. It came from the
  earpiece. It follows the media volume there.
- The labels and messages use the standard wording of an app, in English and Japanese.
  The phrase list no longer suggests "louder" by itself, which did not work without "volume".
- Dates, plurals and lists follow the language of the device, and Android 13 and later offers the app's languages
  in its settings. The build fails when a language lacks a text.
- Muse can call someone through the iPhone when you ask (`phone.call`), on an Echo Show set up to take calls. The screen
  asks you every time, with the name and number, and a card shows the call from dialing to its end. It does not call
  emergency numbers. Muse can also end a call, or decline one that rings (`phone.hang_up`).
  "Hey Muse" works in a call that is taken here, and the call is held while the owner talks to Muse: the other person is
  not played and hears nothing. A "Hey Muse" they say is
  ignored. The call card has a button for it too.
- Music fades out in 0.4 seconds before it is paused, by voice, by Muse or on the card.
- "What's new" in the settings tells what changed in each version, in plain words; Muse reads the same with
  `muserooms.history`, for all versions, one, or those since one, with the commands behind each change, and is told of it
  after an update. On an Echo Show set up to take calls, Muse also reads there what is still in development.
  Releases start with it. It is written in `docs/whats-new.md` and `docs/ja/whats-new.md`.
- The standby screen no longer shows the chat's name at the top right.
- The music card shows the pause button, and pauses, while the phone plays at another speed such as 2x. It showed
  the play button when the phone reported that as fast forward. The time and the bar follow
  the real speed, which is measured, as the phone does not tell it.
- Muse's voice keeps its loudness after a phone call. Android's Bluetooth could leave it at the lowest volume.

## [0.3.3] - 2026-12-28

- The "Latest" button fades away as soon as you scroll back down to the newest words; it stayed for
  four seconds.

## [0.3.2] - 2026-12-28

- Scrolling back through a conversation stops at its first line. It ran on into the blank space above
  the words. A conversation that already fits in the card no longer shows the "Latest" button when dragged.
  That button is now a dark pill centered beside the hang-up button; it was bright blue and covered part of it.
  Words fade to clear at the top and bottom of the card while there is more to scroll to; they were cut off there.
- The setup screen for the SDK token points to the guide in muserooms/echo; it named a script that is no longer
  in this repository.
- The device side moves to its own repository, [muserooms/echo](https://github.com/muserooms/echo):
  the scripts (`install-system-app.sh`, `install-webview.sh`, `set-sdk-token.*`), the system
  overlays and their steps. Its `setup-kiosk.sh` makes an Echo Show running LineageOS a MuseRooms
  kiosk in one command, with only `adb` and `curl`. This repository keeps the app.

## [0.3.1] - 2026-12-28

- A yes to Muse's call written in kanji or katakana ("良いよ、どう？", "イイヨ", "オッケー") is
  taken as a yes; it was taken as a no. "今はいいよ" is a no.

## [0.3.0] - 2026-12-28

- When the device you set is an iPhone ("Share System Notifications" on the iPhone), the Echo Show
  shows its calls and notifications. While it rings, a card in the conversation window shows who is
  calling, with what the iPhone shows under the name; the iPhone's music pauses and its ringtone is
  not played or shown as music; a conversation with Muse waits, and one in progress ends. Muse can
  make an optional "incoming" animation for the room. Notifications show over the clock, two at a time with
  the app's icon, for 8 seconds or until swiped up. In the settings, "iPhone notifications" turns
  them off for each app; an app that is off is neither shown nor kept. The history (7 days, up to
  500) stays on the device. When Muse asks for it with `phone.notifications`, the screen asks the
  owner first ("Deny", "Allow once", "Always allow"), who can also answer by voice. A widget asking
  for hosts gets the same question, during a call too; "Allow once" lasts until Muse saves it again.
  A yes on the screen asks for the PIN as before; a yes by voice counts only when no PIN is needed. A new
  notification wakes the screen from rest once; it rests again when the notifications are gone.
- The room brief lets Muse's body differ from the reference by about 6% of its height (24 px on
  this screen) before remaking a clip, and remakes a clip at most twice, so making a room takes fewer
  rounds.
- The room's state loops are now named connect, listen, think, speak and sleep. Clips saved under the
  older names (connecting, waking, listening, thinking, working, speaking, sleeping) are renamed on
  the device, with no new upload.
- "Hey Muse" plays the connect sound of Muse's own apps right away, as a tap does, in place of the
  short tick and the later connect sound.
- After an update, MuseRooms tells Muse once in the device's own chat to read the room's guides
  again, and the device guide names the version, so Muse answers from what the room can do now.
- Muse can call the owner with `muserooms.call` when it wants to talk something over. The Echo
  Show rings with the avatar's name and the topic and plays Muse's recorded call-out, with what it
  is about in a few words; Muse writes the same words in the chat first, so its log starts there.
  Then the microphone opens for 15 seconds: only a yes ("いいよ", also "いいよ、どうした？") goes on as the
  conversation, in the same call; "no", anything else or silence ends the call. The answer button
  starts it at once. The conversation stays open on the right from the ring to its end.
- When the iPhone stops its music for a moment (a notification's sound), Muse's music loop in the
  room keeps playing instead of jumping back to the main loop.
- `sound.speak` is now the app's own command and only tells the owner something. Muse's voice plays
  at the call volume, and music from the phone goes down while it plays.
- Muse Gadget SDK v0.8.2.
- The settings now list their groups down the left (Talk, Voice commands, Phone, Screen, Muse, This
  device) and show the chosen group's rows on the right.
- The cards on the room (widget, conversation, call) no longer have a border. With a widget shown,
  the date sits beside the time.
- While MuseRooms is connecting to Muse, the gray mark has light running across it; with no Wi-Fi it
  stays still. A conversation no longer starts while the mark is gray: the edge flashes red and it
  tries to connect again at once. A resting Muse VM shows the white mark, and a conversation still
  wakes it.
- Right after the Echo Show starts, the connection to Muse no longer waits out a two-minute retry
  when Wi-Fi comes up a moment later.
- After the Bluetooth app restarts, "Connect automatically" reaches out to the set phone again.
- When only a BLE link to the set phone drops while its music stays connected, MuseRooms no longer
  says the phone is away.
- The Muse mark's moving light no longer stutters.
- A widget now slides in from its own edge of the screen and slides back out to it, as the
  conversation card does.
- A failed command now answers Muse in the official Linux client's shape, a plain message, with the
  muse-gadget-android SDK v0.8.0. The messages that were only a word now say what to do.

- New script `scripts/install-system-app.sh` installs MuseRooms as a system app, so that "Connect
  automatically" can ask the set phone to connect (and `--revert` makes it an ordinary app again).
  See [docs/phone-gate.md](docs/phone-gate.md).
- "Connect automatically" also asks for phone calls (HFP) where they are turned on, besides music.
  It never asks for the phone's Bluetooth tethering. An HFP connection counts as connected for "Talk
  only while the device I set is connected".

## [0.2.2] - 2026-12-28

- New page [docs/rooms.md](docs/rooms.md) (and Japanese): how Muse makes its room with you, with the example pictures.
- The name is written MuseRooms, without a space, on the screen, to Muse and in the documents.
- No more Echo Muse names inside the app: the service is `MuseRoomsService`, log tags start with
  `MuseRooms`, and the notification channel is new (the old one is removed). The key that keeps the
  SDK token and the pairing encrypted is renamed too: on the first start, secrets sealed with the old
  key move to the new one, and the old key is deleted. Nothing to re-enter.
- The device overlays are `MuseRoomsNoBars`, `MuseRoomsVolumePanel` and `MuseRoomsBtCoverArt`; the
  install steps remove the old `EchoMuse…` folders.
- Release signing reads `MUSE_ROOMS_KEYSTORE` and `MUSE_ROOMS_KEY_PASSWORD`, and uses the keystore's
  only key whatever its name.
- A quick request that Muse answers with `widget.show` or `widget.hide` now closes the call, as music
  commands do.
- A quick request in one call no longer keeps the talk card closed in the next call.
- `scene.action` plays the `-night` clip at night, as the home screen does.
- The room's state loop (sleeping, music, speaking) comes back after Muse changes the room.
- A web widget no longer comes back empty after a drag.
- Leaving the settings through Re-pair, the token, or Android settings asks for the PIN next time.
- A tap on the talk card right after a call no longer leaves the screen thinking a call is on.
- The app update asks again just before installing whether a call has started, and drops a failed
  install session.
- Two saves at once (for example a widget and its data) no longer delete each other's download, and
  a widget's settings are written whole, one change at a time.
- The PIN wait is never longer than 15 minutes, even after the clock was changed.
- Wrong `browser.*` arguments answer `invalid_params`.
- The call keeps the device awake for its full length (up to 30 minutes).
- Cleaner shutdown of the screen: web pages, dialogs, and the picture decoder are released.
- Japanese screen text reviewed: shorter labels (for example 「最新：v0.2.1」 instead of
  「最新です」), plain wording, and no spaces between Japanese and English words.

## [0.2.1] - 2026-12-28

- On entering MuseRooms, Muse reads each feature guide to learn what the room can do.
- The clock picks white or deep ink as soon as the room behind changes, and turns deep ink only on a
  really bright wall; each has a strong edge in the other colour so the time always reads.
- The room brief shows Muse an example pair of base pictures (with Jolly, the default Muse character)
  and asks it to put its own avatar in its pictures; the user guide shows the pair too.

## [0.2.0] - 2026-12-28

- Before Muse makes a room, the home screen shows an empty white room with Muse's avatar in the
  middle; it slides left and right like Muse's rooms, and calls keep the same size and height. While
  the avatar downloads after pairing, a ring and "Getting Muse ready" show instead of a blank disc.
- With no widget yet, the left side shows a card on how to ask Muse for one (after the music card
  when that is there).
- Muse makes two base pictures for a room first (the room alone, then with Muse in it, both agreed
  with the owner) and makes the videos from them; the empty room is a rough guide on 960x480.
- Muse knows the device as its room in MuseRooms (ルーム, 部屋 or MuseRooms).
- The app name no longer shows above Muse on the home screen; the clock is always the small one.
- Changing the SDK token to one other than the token used for pairing (such as another Muse account's)
  unpairs at once and deletes the old owner's room, widgets, notices, note and quick actions. Before,
  the old pairing and its data stayed until the app data was cleared.
- The Muse mark on the screen and the connect and disconnect sounds are now included, stated as
  copyrighted works of Meta Platforms, Inc.
- The README no longer warns about Wi-Fi tethering.
- A new app icon: Jolly, from a picture Muse made.
- The app and the repository are now called MuseRooms (was Echo Muse / echo-muse). The release APK is
  `muse-rooms-vX.Y.Z.apk`. The application ID is now `io.github.muserooms` (was `jp.nuits.echomuse`):
  v0.1.x cannot update itself to this version. Uninstall it (after the kiosk "stop it for good" steps
  if you use them), install this one and pair again; nothing carries over. See docs/install.md.
- Updates from GitHub Releases: the app checks 3 minutes after start and every 6 hours, shows a newer
  version on the standby screen, and installs it from the settings (Check, Update), by asking Muse
  (`muserooms.update`), or by itself daily at a set time (3:00 by default; can be off). It installs
  only when the SHA-256 matches SHA256SUMS and the APK is signed with the same certificate, and waits
  for a call to end. Only the release APK as the device owner can update itself.

## [0.1.2] - 2026-12-28

- Muse's room is video (or a picture) only. HTML and three.js scenes are no longer accepted or shown,
  and the scene brief no longer offers them. Widgets are unchanged.
- Up to 100 quick actions can be registered (was 30).

## [0.1.1] - 2026-12-28

### Fixed

- A long reply from Muse could be cut off by the silence timeout: the timer now starts only after
  Muse's reply has fully played. At the call limit, a reply still playing finishes first (up to two
  more minutes). SDK v0.6.5.

### Changed

- A call may run up to 30 minutes (was 5); a quiet call still ends by the silence timeout.

## [0.1.0] - 2026-12-27

The first release of this fork.

### Security

- The settings open only for the owner: at once while the device set for the phone switch is
  connected, otherwise after a passcode of 4 to 8 digits. Allowing a widget's hosts asks the same.
  The passcode is kept as a salted PBKDF2 hash; wrong tries make the next wait longer (30 s,
  doubling up to 15 minutes). ADB can remove it (`ACTION_RESET_PIN`).
- While the kiosk is on, Settings cannot factory-reset the device, boot to safe mode, add or switch
  users, or allow unknown sources.
- The phone switch counts the device as connected only while its A2DP or AVRCP profile is
  connected, not on a bare Bluetooth link, which a device copying the phone's address could raise.
- The SDK token field hides what is typed and keeps it out of the keyboard's learning.
- Each widget page has its own origin (no shared storage). WebRTC is removed before a page runs, in
  every frame it makes; DNS prefetch and service workers are off for widgets.
- An HTML room scene is handed over as text from `https://room.local/`, with no file access.
- The browser opens only http(s) pages, never app links or device files, and downloads nothing;
  unpairing clears its cookies and storage.
- The Muse Gadget SDK from JitPack is checked against SHA-256 hashes (Gradle dependency
  verification); Dependabot no longer bumps it.

### Added

- Documents split for people who use it (`docs/ja/install.md`, recommending the release APK, and
  `docs/ja/kiosk.md` for a dedicated device) and for developers (`docs/ja/development.md`); the
  READMEs are short, with screenshots.
- Releases: a tag builds the signed release APK in GitHub Actions and publishes it with its
  SHA-256 sum (`.github/workflows/release.yml`).
- Screenshots in the README (English and Japanese). The UI preview has a sample clock
  (`ACTION_PREVIEW_UI --es mode clock`) and an English sample conversation; debug builds can show
  the app in another language for screenshots (`ACTION_PREVIEW_LOCALE --es locale en-US`).
- Settings › Room video generation size: Full, or Half (scaled up). At half size Muse makes scenes and clips
  at half the width and height (720x240 on a 960x480 screen), and the device scales them up 2x;
  this uses much less of Muse's video generation allowance. Full is the default.
- The log and the service dump say why the wake word is not being listened for (call, after a
  hang-up, resting, muted and so on), calls refused while the set phone is away, near misses with
  their score, and calls that ended before Muse answered, with the reason. Debug builds can dump
  the last 8 s the detector heard (`ACTION_MIC_TAP`) and score a WAV with the detector
  (`ACTION_WAKE_TEST`).
- The muse.ai panel is now a browser in the app's own WebView: "YouTubeを開いて" or "ブラウザを開いて"
  opens any http(s) site or a search (muse.ai when none is named), and tapping the address bar types
  another address or words to search on Google. A line shows loading, and a video's full screen
  button works. App links and files still do not open. The commands are now `display.open_browser`
  and `display.close_browser` (were `display.open_muse` and `display.close_muse`).
  Muse can use it too: `browser.read` gives the page's text and numbered links, buttons and fields;
  `browser.click`, `browser.type`, `browser.scroll` and `browser.back` act on them, shown on the screen.
  While Muse works it, a blue frame covers the page and takes no touches; the bar's take-over button
  (or back) gives it to the person, and Muse's actions are refused until they press Let Muse do it.
  Muse idle for 45 s gives it back. It never types into a password field. Debug builds can try them from ADB (`ACTION_BROWSER`).
  Its bar has the settings screen's look (colour, round outlined back and close buttons), and it
  fades out on close before the page goes.
- During a call the phone's music really goes down (to about a third) and comes back after. Android's
  ducking had no effect on Bluetooth music (AAudio), so the music stream itself goes down; Muse's voice
  and the chimes play on the voice call stream, kept as loud as the volume setting (SDK v0.6.0,
  `AndroidPcm24kTrack(usage = ...)`). The volume keys and Muse change the level it comes back to.
  Music that starts during the call goes down too, and if the app restarts during a call, the music
  comes back to its level when it starts again.
- Quick actions read varied wording: the device finds what to do and what to do it on in any order
  ("音楽ちょっと止めて", "Stop the music"), and refuses questions. "音量ちょっと下げて" and "画面を明るくして"
  step the volume and brightness; "プレイリストを開いて" opens the music card's list (new
  `media.show_queue`). When the device cannot read a short request, the card waits 3.5 s, and if
  Muse runs one music, volume, brightness or widget command for it, the call closes too.
- `device/volume-panel-overlay/` turns off Android's volume panel, so a volume change from the phone
  shows only Echo Muse's display.
- While music plays, the now-playing card shows for 15 s when it starts or the track changes, then
  the scene returns to the centre and the notice line names the track; tapping it brings the card back.
- The quick action list shows there is more to scroll: the bottom melts into the card, a chevron
  beside the close button nudges, and the top fades once scrolled.
- Widgets carry what the owner calls them (`widget.save`'s `words`, or `widget.words` later), so
  "Hey Muse, 天気予報を表示して" shows one without registering. The settings list every phrase by
  music, widgets and those registered with Muse; each built-in phrase can be switched off. Muse
  registers a quick action by itself when asked for the same simple thing a second time.
- Quick actions: "Hey Muse" and then only a set phrase runs on the device and closes the call.
  Besides the music controls, "天気予報を表示して" shows a saved widget by its topic for a minute and
  "ウィジェット閉じて" closes it. Muse registers more phrases with `quick.add` (up to five steps of
  music, volume, brightness and widget commands); `quick.list` and `quick.remove` manage them. The
  settings have a switch and a list to remove phrases.
- While the phone is connected, the now-playing card stays in the left stack even when nothing plays,
  to play from the screen. When Muse plays or changes the music the card comes forward over a look
  the owner chose earlier; when Muse pauses it the card goes and the scene returns to the centre.
- `media.restart` plays the current track from the start. `media.previous` now always goes to the
  track before: when the phone only went back to the start of the current track, it sends
  "previous" once more. After a track change Muse says 了解 and then the artist and title.
- "Hey Muse, next song" (or previous song, play, pause) while the phone's music is connected:
  the device runs the control and closes the call without opening the conversation card. Muse's
  own copy of the command is answered without acting, so the track does not move twice.
  After the wake word only a short tick plays, so the words can follow in one breath; the
  connect sound plays when the conversation card opens.
- The phone's music plays on, quieter, during a call. When Muse plays or changes the music, the
  now-playing card comes to the front, in a call too. A track change waits up to 2 seconds for the
  phone to report the new track and returns its title and artist; Muse answers in one line after
  acting, naming both.
- An optional `music` loop Muse can make (listening or a DJ set, always saved as `music`): it plays on standby, looping, while the phone's music
  plays through the Echo Show. Muse's scene guide and brief describe it.
- "Connect automatically" in the settings: while the device set for the phone switch is away, the
  Echo Show asks it to connect every 30 seconds. Off by default; it works only when Echo Muse is
  installed as a system app, as Android allows that request only there.
- A setup in four screens in the settings' style: the SDK token, connecting the Muse app, the
  passcode, and a done screen with how to talk and the owner's Muse in a round frame. A bar shows
  the progress. When an update adds a setup
  screen, devices set up earlier see only that screen once after the update.
- Until Muse has made a room, standby shows Muse in a circle in the middle, and the notice line asks
  the owner to say "make the Echo's room". Muse's guide treats that request as the room videos.
- Kiosk mode for the Echo Show 5 1st generation (`checkers`) on LineageOS 18.1, with an overlay
  that removes the system bars and a key layout for the top button.
- Muse's room: the standby screen plays scenes Muse makes, day and night, with panoramas and
  short clips for each call state. Generated video is used as is, never composited.
- Widgets Muse makes and shows on standby and during calls, and daily notices that Muse rebuilds
  at a set time.
- Opening muse.ai full screen when the owner asks to see a space.
- A call screen with captions on a frosted card, an edge glow that follows the voice, and a
  hang-up button.
- End words: saying only a goodbye ends the call.
- The top button rests the screen; a long press mutes the mic. The screen also rests after idle time.
- Talk only while the device you set (a phone or tablet) is connected over Bluetooth, turned on and
  off with a switch in Settings. Trying to talk while it is away flashes the screen edge red once.
- Bluetooth music: music from a phone shows on a now-playing card with play/pause and skip buttons,
  and Muse can read the track and play queue (`media.queue`, `media.play_item`) and control playback.
  A button on the card swaps the track details for the playlist, showing only the rows that fit.
- `scripts/set-sdk-token.sh` for macOS and Linux; both token scripts ask for the token with the input hidden.
- Widget network access per widget: a widget page reaches nothing outside unless Muse lists the host
  in `widget.save` (`hosts`) and the owner allows it on the screen. Answers can be changed in Settings.
- An overlay that turns on AVRCP cover art in the Bluetooth stack (`device/bt-coverart-overlay/`).
- Settings grouped on one screen, opened from the Muse mark.
- GitHub Actions CI, a lockfile for the actions, and Dependabot.
- The screen layout and the sizes Muse is told to make (scenes, clips, widgets) come from the
  device's screen size. On the Echo Show 5 (960x480) everything stays as before.

### Changed

- Widgets, the now-playing card and the talk card sit on frosted glass (a blur of the room), as the
  call's card does. Muse is told to keep widget pages transparent or lightly tinted so the glass
  shows; pages it made earlier keep their own background.
- The talk card and the call's card share one window: a tap on the talk card keeps the window
  where it is and only its contents change, instead of the card leaving and the call's card sliding
  in again.
- Muse's room brief no longer asks for quality first: making videos that way used up most of
  Muse's generation allowance, leaving little for remakes.
- A network error lights the screen's edge red instead of amber, so it is not mistaken for the
  hang-up countdown, which stays amber. The red edge shows for 8 seconds when the error appears,
  then goes off; the message stays.
- Before generating any room video, Muse talks with the owner about what to make, sums up the plan,
  asks "Something like this?", and starts only after the owner agrees; remakes too.
- The room brief puts three things ahead of everything else, and a clip that misses any is remade:
  the same character size, the whole background matching the reference framing, and the same
  character design.
- Muse makes loops that join without a fade: the reference frame starts and ends each loop (or it is
  cut where the motion comes back), and the join is checked, instead of a 0.4 s crossfade that showed
  two of Muse at once. Loops made before keep their fade until Muse makes them again.
- The now-playing card: one line each for the title, artist and phone; words too long for it rest,
  glide to the end and fade back to the start. The elapsed time and the track's length sit at the
  ends of a longer, thicker bar, with the same gap above it as below it; the art fills the room
  above. The playlist button moved to the
  control row, fades between the track and what plays next, and shows only the tracks after the
  current one; a step to the next track slides the list up. It hides when the playing track is not
  in the phone's queue (an iPhone can send another playlist than the one playing).
- The SDK token and the device's tokens are kept encrypted on disk with a key in Android Keystore
  (muse-gadget-android v0.5.0, `AndroidKeystoreSealer`). Plain files from earlier versions are
  encrypted on the next start.
- The Muse Gadget SDK comes from [ttsuru/muse-gadget-android](https://github.com/ttsuru/muse-gadget-android)
  on JitPack (now v0.5.1), and the control link runs on its `GadgetService`.
- With SDK v0.5.1, Muse's voice no longer builds up delay or goes silent when the phone's codec
  answers late, and a Keystore that fails for a moment no longer makes the device look unpaired.
- Reconnects as soon as Wi-Fi returns, and never wakes a sleeping Muse VM from the link loop.
- Crash reports are off by default; the previous owner's data is wiped when the pairing ends.
- README in English for this fork; other documents in Japanese under `docs/ja/`.
- Third-party notices moved to `docs/third-party-notices.md` and list only what this repository contains.

### Removed

- The standby motion from the original app, replaced by Muse's room.

### Fixed

- After the talk card, the home screen's clock came back invisible until the next move; it fades
  back in now.
- A call could end mid-reply with "Incomplete AudioTrack write" when the voice track was full; the
  SDK now waits briefly and keeps the call going (v0.6.4).
- "Hey Muse" missed often on the Echo Show 5, whose microphone runs only at 16 kHz: Android resampled
  it to 24 kHz by linear interpolation, which cost the detector enough to miss a Japanese "Hey Muse".
  The microphone now opens at its own rate and the SDK resamples it (v0.6.2).
- A call that waited on a slow name lookup kept the wake word and taps off for minutes after it was
  hung up. A call still closing after 8 s no longer holds the next one back.
- The wake word sensitivity is kept across restarts; it went back to the default before.
- `scripts/install-webview.sh` refused Google's genuine WebView on macOS: the certificate the device
  trusts is stored without base64 padding, and macOS `base64` dropped its last bytes.
  Its adb calls no longer read the script's input, so an answer piped to "Continue?" reaches it.
- Quick actions also match when the words arrive in katakana (プレイミュージック), with the wake word
  in front (ミューズ、次の曲), or spelled ウイジェット. Debug builds log how the first words were matched.
- "音楽を止めて" and other music phrases with the particle を started a conversation instead of the
  quick action.
- Quick music controls closed the call but did nothing: the device's own command was taken for
  Muse's copy of it and skipped.
- Closing the settings with the close button left the room's video paused until something else
  redrew the screen; it now plays again at once.
