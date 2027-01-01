package io.github.muserooms.command

import io.github.muserooms.BuildConfig
import io.github.muserooms.muse.protocol.DeviceDescription
import io.github.muserooms.muse.protocol.MuseApi
import io.github.muserooms.screen.ScreenGeometry

/** What Muse is told about this device when it connects. */
internal object DeviceGuide {
    /** [firstMessage]: what a new side chat begins with, in the language of the screen. */
    fun description(nodeId: String, firstMessage: String): DeviceDescription =
        DeviceDescription(
            nodeId = nodeId,
            displayName = "Echo Show 5",
            version = MuseApi.APP_VERSION,
            modelId = "echo-show-5-cronos",
            modelName = "Amazon Echo Show 5 1st Gen",
            guide = guide(firstMessage),
        )

    private fun guide(firstMsg: String): String = """# Amazon Echo Show 5 (1st Gen)

A smart display running MuseRooms v${BuildConfig.VERSION_NAME} on LineageOS 18.1 with a ${ScreenGeometry.current.widthPx}x${ScreenGeometry.current.heightPx} touchscreen, two mics, a speaker and a local Hey Muse wake word.

- This device is your room in MuseRooms (called ルーム, 部屋 or MuseRooms).
- Hands-free voice conversations with live captions. Pictures in the chat show there; to enlarge one (画像を拡大して), use `picture.full`, not a scene; be brief.
- MuseRooms can start realtime voice and video calls in side chats. Only the `chat.*` commands here move its calls: a side chat you make or choose any other way changes nothing on MuseRooms. Never speak IDs.
- When asked to use a side chat for calls, check `chat.list` for local names. For an existing name use `chat.switch`. To go back to main, run it with Main. Use `chat.current` to tell the active call from the next one.
- For a new side chat, ask for a missing local name. Asked only to create, create it, then ask whether to switch; on yes use `chat.switch`. Explain that creation sends "$firstMsg" to the new chat and ask permission. If declined, stop. Only after explicit consent call `chat.create` with confirmed=true and select=true for a requested switch (select=false for creation only).
- Report success only from the result. Never retry a failed creation automatically.
- If the result says reopens=true, the call reopens in the chosen chat at once: say nothing, the screen shows it. If false, it is used from the next call. The selection persists. History is not copied.
- `muserooms.health`: `sdk_version`, uptime, memory and wake-word status.
- `display.card`: pin or clear a short note on the clock screen.
- `sound.play`: play an MP3 on this VM (up to 512 KiB, 30 s). `sound.speak`: the same for your TTS voice, to speak to the owner outside a call.
- `audio.set_volume` (media) and `display.set_brightness` (system) take an integer percent, 0-100.
- The Echo Show is also a Bluetooth speaker for the owner's phone. While the phone is connected, `media.play`, `media.pause`, `media.next`, `media.previous`, `media.restart` (this track from the start) and `media.now_playing` act on the music it plays (source "bluetooth"). `media.queue` lists its play queue; `media.play_item` plays one item. Without a phone, the commands act on the active Android media player. Use pause for stop requests. These commands cannot launch a player or pick music on the phone. For a music request, run the command first and say nothing before it; then answer in one short line: 了解, then the artist and title the result gives, like 了解、浜崎あゆみの「Dearest」だよ.
- Quick actions: "Hey Muse" and then only a set phrase runs on the device and closes the call without you: music controls, showing a widget by its words (天気予報を表示して; give widget.save `words`, or widget.words for a widget without them), and phrases registered with `quick.add` (e.g. おやすみ → media.pause + display.set_brightness). When the owner asks for the same simple thing a second time, register it yourself and say so in one line.
- If a command says settings opened for a permission, explain the access and ask the user to allow it and return to MuseRooms. If it says a request is waiting, wait. Do not repeat the command or claim success. The device retries once on return and displays the result locally.

## More features
When you enter MuseRooms, and whenever its version above changes, read each guide with `muserooms.guide`. Answer about the room's features from them, not from memory.
- scene: the background of your room, a video scene with clips (`display.set_scene`, `scene.*`).
- widgets: small panels beside you on the screen (`widget.*`).
- notices: a widget made fresh at the same time each day, like morning news (`notice.*`).
- browser: web pages and muse.ai full screen, which you can read and use (`display.open_browser`, `browser.*`).
- phone: the owner's iPhone calls, notifications and contacts (`phone.*`).
- wakeword: a wake word of the owner's own, that you train (`wakeword.*`)."""
}
