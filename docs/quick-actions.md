# Quick actions

[日本語](ja/quick-actions.md) · [简体中文](zh-CN/quick-actions.md) · [繁體中文](zh-TW/quick-actions.md)

On standby, say "Hey Muse" and then only one of the set phrases. The app ends the call at once and performs the action. The conversation screen does not open, and Muse does not reply.

Only the first words after the wake word count. If you add other words, it becomes a normal conversation. For example, "tell me the weather forecast" becomes a conversation. Quick actions do not work in a conversation you started by tapping the screen.

Built-in phrases allow flexible wording. The app looks in what you said for "what to do" (stop, show, raise and so on) and "what to do it to" (music, weather forecast, volume and so on), in any order. If the rest is only words such as "please", "a little", "the" (in Japanese, 「を」「ちょっと」「にして」「ください」「お願い」), the app treats it as an action. "Stop the music", 「音楽ちょっと止めて」 (stop the music for a moment) and 「一旦音楽止めてください」 (please stop the music for now) all pause. If you add a question or a request to talk (`what`, `tell`, or Japanese words such as 「何」「教えて」「について」), it becomes a normal conversation.

Quick actions work in English, Japanese and Chinese (下一首, 播放音乐, 顯示天氣). They also work when the transcript comes back in katakana (プレイミュージック for "play music"), or when it starts with 「ミューズ」 ("Muse"). The app also hears you when you say it without a pause, as in "Hey Muse next song".

The app uses Muse's transcript to hear what you said. So it takes a few seconds to connect to Muse and get the words.

When the app cannot read what you said, it leaves it to Muse. If the first words look like a short request (no question or talk words, and up to 30 characters), the app waits 3.5 seconds without opening the conversation screen. If Muse runs one music, volume, brightness or widget action within 10 seconds of those words, the app ends the conversation. If Muse starts to speak, or you keep talking, it becomes a normal conversation.

"Quick actions" under "Voice control" in the settings turns the whole feature on and off. It is on at first. Under it, "View" on the "Phrases" row lists the phrases you can use, in the groups "Music (while your phone is playing)", "Volume and screen", "Widgets" and "Registered with Muse". You can turn off the built-in phrases one by one. A phrase you turn off becomes a normal conversation. You can delete phrases registered with Muse there.

## Built-in phrases

The examples below are in English and Japanese. Both work.

### Music

These work while a device is connected and its music can be controlled.

| Examples | Action |
| --- | --- |
| next song, next, skip (次の曲, 次, スキップ) | Next track |
| previous song, previous, back (前の曲, 前, ひとつ前) | Previous track |
| play music, play, resume (音楽再生, 再生, 音楽かけて) | Play |
| stop, stop the music, pause (止めて, 音楽止めて, 一時停止, ストップ) | Pause |
| restart, start over, from the start (最初から, 頭から, 今の曲を最初から) | Play the current track from the start |
| open the playlist, show the queue (プレイリストを開いて, キューを見せて) | Show the coming tracks on the card on the standby screen |

Muse may also hear the same phrase and send the same action. For 6 seconds after the app acts, the app does not run music actions from Muse. It replies "already done on the device" instead. If Muse acted first, the app does not act and only ends the conversation.

### Widgets

These show a saved widget by the name you call it. It shows for 1 minute. Tap the screen to close it sooner.

Muse gives the names when it saves the widget (`words` of `widget.save`, for example weather forecast, weekly weather). Then "Hey Muse, show the weather forecast" shows it without any registration. For a widget with no names, Muse adds them later with `widget.words`. The list has one row for each widget.

| Examples | Action |
| --- | --- |
| show the weather forecast, show me the weather (天気予報を表示して, 天気見せて) | Show a widget whose name contains `weather` |
| show the news (ニュースを表示して) | Show a widget whose name contains `news` |
| show the music player, show the music widget (音楽プレイヤー表示して, 音楽のウィジェット表示して) | Show the player of the phone's music on the left, while a phone is connected |
| show the widget (ウィジェット表示して) | Show the widget saved most recently |
| close the widget, close the weather forecast (ウィジェット閉じて, 天気予報を閉じて) | Close the widget on the screen |

When a widget has no names, the app links words about its content to parts of widget names: weather (天気, `weather`), news (ニュース, `news`), plans and calendar (予定, カレンダー, `calendar`, `schedule`), clock (時計, `clock`), stocks (株価, `stock`), trains (電車, `train`), garbage (ゴミ, `garbage`), meals (献立, `menu`, `recipe`), to-dos (やること, `todo`) and more. When more than one widget matches, the newer one shows. The widget's own name (such as `weather-week`) also works.

To show, say "show", "open" or "display" (「表示して」「見せて」「出して」「開いて」). To close, say "close", "hide" or "dismiss" (「閉じて」「消して」「しまって」).

### Volume and screen

| Examples | Action |
| --- | --- |
| volume up, turn the volume up (音量上げて, ボリューム大きくして) | Raise the volume by about 20% |
| volume down, quieter, too loud, turn the volume down (音量下げて, 音を小さく, うるさい) | Lower the volume by about 20% |
| screen brighter, brightness up (画面を明るくして, 明るさを上げて) | Raise the screen brightness by 25% |
| screen darker, dim the screen, brightness down (画面を暗くして, 明るさを下げて) | Lower the screen brightness by 25% |

Add "a little" or "a bit" (「ちょっと」「少し」) for a smaller step (about 10% for volume, 10% for brightness). To change the screen brightness, MuseRooms must be allowed to modify system settings.

## Registering phrases

To register a phrase and its actions, ask Muse. For example, say "When I say good night, pause the music and dim the screen", and Muse registers it with `quick.add`. When you ask for the same simple thing a second time, Muse registers it by itself and tells you "Next time, you can just say "Hey Muse, ..."". Registering the same phrase again replaces the old one. The app checks registered phrases before the built-in ones.

A phrase can have up to 5 actions, run in order. These actions can be used.

| Command | What it does |
| --- | --- |
| `media.play`, `media.pause`, `media.next`, `media.previous`, `media.restart` | Music controls |
| `audio.set_volume` | Volume (0 to 100) |
| `display.set_brightness` | Screen brightness (0 to 100) |
| `widget.show` | Show a widget. `seconds` sets how long (60 seconds by default) |
| `widget.hide` | Close the widget |
| `audio.volume_up`, `audio.volume_down` | Raise or lower the volume from where it is. Set `small` to true for a smaller step |
| `display.brightness_up`, `display.brightness_down` | Raise or lower the brightness from where it is. Set `small` to true for a smaller step |
| `media.show_queue` | Show the coming tracks |
| `home.turn_on`, `home.turn_off`, `home.toggle` | Turn on, turn off or toggle one entity. Supply only `params.entity` (`domain.object_id`). |

You can register up to 100 phrases, each up to 24 characters. In the settings, the "Registered with Muse" group of "Phrases" lists them, and you can delete them there. Muse reads the list with `quick.list` and deletes with `quick.remove`.

Registered phrases belong to the person who paired. They are deleted when you pair again.

## Home Assistant

1. In Settings → Voice control, turn on “Quick actions” and open “Home Assistant”. Enter your server’s base URL and long-lived access token, then tap “Save”.
2. Ask Muse to register a phrase such as “lights out” to turn off `light.living_room`. Use your own entity ID.
3. On standby, say “Hey Muse, lights out”. After matching the transcript from Muse, the app ends the call and sends the request directly to Home Assistant.

Keep the token out of conversations with Muse. Use HTTPS whenever possible. HTTP sends the token unencrypted. Public servers require HTTPS. HTTP is limited to private IPv4 addresses, loopback and `.local` names that resolve locally.

The token field opens blank. Enter the token again each time you save. “Remove” clears the URL and token but keeps your phrases. Pairing again clears all three. If the connection is unset or a request fails, the app skips that step and continues without a spoken reply.
