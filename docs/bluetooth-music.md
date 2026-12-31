# Music over Bluetooth

[日本語](ja/bluetooth-music.md)

The Echo Show can be a Bluetooth speaker for a smartphone or tablet. While a device plays music to the Echo Show, the standby screen shows a now-playing card, and Muse can control the playback too.

## The card on the standby screen

When playback starts and when the track changes, the app puts the now-playing card at the front of the widget stack on the left, even if another widget is showing. After 15 seconds, the app puts the card away and moves the room picture back to the center. While you touch the card, it stays until 15 seconds after your last touch.

While the room picture is in the center, the notice strip at the bottom of the screen shows a music note and "title · artist". Tap the strip to show the card again for 15 seconds.

The card shows the cover art (when it arrives), the title, the artist, the device name, and the playback position. A bar shows the position, with the elapsed time on the left and the track length on the right. When the title or other text does not fit on one line, it waits 3 seconds, scrolls to the end, and fades back to the start. The previous track, play and pause, and next track buttons control playback.

Music does not stop when a conversation starts, for example with "Hey Muse". During the conversation, the music goes down to about one third of its volume or lower, so that Muse's voice stands out, and it goes back when the conversation ends. If you change the volume during the conversation with the volume buttons or through Muse, the volume it goes back to changes too.

On Android 11, when the app asks Android to make music quieter, it has no effect on Bluetooth music (because it plays through AAudio). So the app lowers the music volume itself. Muse's voice and the sound effects play as call audio (`STREAM_VOICE_CALL`), apart from the music, at the same level as the music volume setting. (On the Echo Show 8, 2nd generation, the call volume stays as you set it in Android.) So lowering the music does not make Muse's voice quieter. Music that starts during a conversation is lowered too. If the app restarts during a conversation, it puts the volume back the next time it starts (if you changed the volume to something else in between, it leaves it). When the Echo's volume changes, the volume shown on the device (an iPhone, for example) may move too. If you ask Muse during a conversation, for example "next song", it switches right away. When Muse plays music or changes the track, the now-playing card also slides in from the left on the conversation screen and slides back to the left after 8 seconds.

The button at the right end of the row of controls shows the coming tracks in place of the track information, with a fade. Press it again to go back. It lists the tracks after the current one, as many as fit on the card (4 tracks on the Echo Show 5). When the next track starts, the list moves up by one row. Press a track to play it. The app does not show this button when the device sends no playlist, or when the current track is not in the playlist. This is because an iPhone may send a playlist different from the one it is playing. After 1 minute without a touch, or when playback starts, the card goes back to the track information.

When Muse plays music or changes the track, the app shows this card for 15 seconds and moves the room picture to the right, even if you moved the screen to the center or to the talk card side before. When you pause through Muse or with "Hey Muse, stop", the app puts the card away at once and moves the room picture back to the center. When you pause with the button on the card, the card stays. However you pause, the sound fades out in about 0.4 seconds first; your volume setting stays as it was.

2 minutes after a pause, the card moves back from the front. While the device stays connected, the card stays in the left stack, and you can show it by tapping the left side or dragging to the left. With no track, the card shows only a note and the buttons; while something plays whose title is unknown, it shows "Playing". When the device disconnects, the card goes away at once. It does not show on the call screen.

## Control from Muse

Muse can control the device's playback with these commands. When no device is connected, they control the app that is playing on the Echo Show.

| Command | What it does |
| --- | --- |
| `media.now_playing` | Title, artist, album, playback state, position and length, whether there is cover art |
| `media.play`, `media.pause` | Play, pause |
| `media.next`, `media.previous` | Next track, previous track |
| `media.restart` | Play the current track from the start |
| `media.queue` | The play queue (playlist). Up to 50 tracks, starting a little before the current track |
| `media.play_item` | Plays a track, given its number in the play queue (from 1) |
| `media.show_queue` | Opens the card on the standby screen at the list of coming tracks. Works only for Bluetooth music from a device |

Whether a device sends its play queue depends on the device. For a device that does not, `media.queue` returns that only the current track is known. Muse cannot start an app on the device, or search for and pick music.

The app connects to the MediaBrowserService that the Bluetooth app exports (`com.android.bluetooth/.avrcpcontroller.BluetoothMediaBrowserService`), reads the track information, and sends the controls. It does not need notification access.

When a track has played for a few seconds, an iPhone treats "previous track" as "play the current track from the start". When `media.previous` sees that the iPhone went back to the start of the current track, it sends "previous track" once more, to move to the previous track. To hear the current track from the start, use `media.restart`. If less than 3 seconds have passed since the start of the track, it does nothing and returns "already at the start". The previous track button on the standby card works like other players, and keeps the iPhone's behaviour.

After it changes the track, Muse says "Got it" and then the new track's artist and title in one line, for example: Got it, "Dearest" by Ayumi Hamasaki.

## Control by voice only

On standby, say "Hey Muse" and then only a phrase such as "next song" or "stop". The app acts without opening the conversation screen. For the list of phrases, see [quick-actions.md](quick-actions.md).

## Volume display

When you change the volume on the device, the Echo Show's volume changes too, and MuseRooms shows its volume display on the screen. At this point, Bluetooth on LineageOS 18.1 also shows Android's volume panel, so the two overlap. To stop Android's volume panel from showing, install the overlay that sets the SystemUI resource `enable_volume_ui` to false. The headphone volume warning still shows.

[muserooms/echo](https://github.com/muserooms/echo)'s `setup-kiosk.sh` (on Windows, `setup-kiosk.ps1`) installs it; see its [manual steps](https://github.com/muserooms/echo/blob/main/docs/manual.md) to do it by hand or undo it.

## Cover art

By default, Bluetooth on LineageOS 18.1 does not receive cover art (AVRCP cover art). To receive it, install the overlay that sets the Bluetooth app's resource `avrcp_controller_enable_cover_art` to true. Whether cover art actually arrives also depends on whether the device sends it.

[muserooms/echo](https://github.com/muserooms/echo)'s `setup-kiosk.sh` (on Windows, `setup-kiosk.ps1`) installs it and enables the component that hands the pictures to apps; see its [manual steps](https://github.com/muserooms/echo/blob/main/docs/manual.md) to do it by hand or undo it.
