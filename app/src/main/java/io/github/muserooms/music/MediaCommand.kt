package io.github.muserooms.music

import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter

/** What Muse and the quick actions can do with the music. In the order Muse gets them. */
internal enum class MediaCommand(
    /** The command's name. */
    val wire: String,
    val description: String,
    val required: Map<String, Parameter> = emptyMap(),
    /** It changes nothing about the music. */
    val onlyLooks: Boolean = false,
    /** It makes sense with a play queue only. */
    val needsList: Boolean = false,
) {
    PLAY("media.play",
        "Play or resume music: the phone's over Bluetooth while one is connected, else the active Android media player."),
    PAUSE("media.pause",
        "Pause the phone's Bluetooth music, or the active Android media player."),
    NEXT("media.next",
        "Skip to the next track on the phone over Bluetooth, or in the active player. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns."),
    PREVIOUS("media.previous",
        "Skip to the previous track on the phone over Bluetooth, or in the active player. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns."),
    RESTART("media.restart",
        "Play the current track again from the start. Use this for 最初から or もう一度この曲; media.previous always goes to the track before."),
    NOW_PLAYING("media.now_playing",
        "Get playback state, title, artist and album, and position when known. source is bluetooth for the phone's music.", onlyLooks = true),
    QUEUE("media.queue",
        "List the play queue (playlist) of the phone's Bluetooth music, or of the active player: items numbered from 1, the current one marked. available=false when the player does not share one.", onlyLooks = true, needsList = true),
    SHOW_QUEUE("media.show_queue",
        "Open the play queue (playlist) on the screen: the music card's list page, for the phone's Bluetooth music. Use this for プレイリストを開いて / 見せて; media.queue only reads it.", onlyLooks = true, needsList = true),
    PLAY_ITEM("media.play_item",
        "Play one item of the play queue by its index from media.queue. Call it at once, saying nothing first; afterwards answer in one line: 了解, then the artist and title it returns.",
        required = mapOf("index" to Parameter(JsonType.INTEGER, "The item's index in media.queue, from 1.")), needsList = true);

    companion object {
        fun of(wire: String): MediaCommand? = entries.find { it.wire == wire }
    }
}
