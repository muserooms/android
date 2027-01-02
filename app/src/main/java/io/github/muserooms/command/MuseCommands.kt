package io.github.muserooms.command

import android.content.Context
import android.os.SystemClock
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.audio.soundPlayCommand
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.music.MediaControls
import io.github.muserooms.state.MuseBusy
import io.github.muserooms.talk.chat.ChatCommands
import io.github.muserooms.talk.sanitizeDisplayText
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.update.UpdateCommands
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The commands Muse can send to this device: those of the device itself, of the chats ([ChatCommands]) and of every
 * [Feature]. Each is made for one pairing and refuses once that is not the current one.
 */
internal class MuseCommands(
    private val store: () -> GadgetStateStore?,
    private val context: () -> Context?,
    private val permissions: CommandPermissions,
    private val chats: ChatCommands,
    private val device: DeviceCommandHandler,
    private val room: Room,
    private val home: FeatureHome,
    private val features: Features,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    /** Only the main thread changes the pending command of [permissions]. */
    private val main: () -> CoroutineContext = { Dispatchers.Main.immediate },
) {
    /** What the commands need of the app. */
    interface Room {
        /** Plays Muse's recorded voice; with [onlyIf], unless that is not so any more when it is there. */
        suspend fun speak(session: LinkSession, path: String, onlyIf: (() -> Boolean)? = null): JSONObject
        /** Muse calls the owner about [topic]. */
        suspend fun ring(topic: String, speak: suspend (onlyIf: () -> Boolean) -> Unit): JSONObject
        val updater: AppUpdater
        /** Updates the app when nothing is in the way. */
        fun updateApp()
    }

    fun build(
        session: LinkSession,
        ownerKey: String,
        player: SoundPlayer,
    ): List<Command> {
        // Each command first checks that the pairing it was registered for still holds.
        val stillPaired: () -> Unit = {
            if (store()?.matchesPairing(ownerKey) != true) throw CommandFailure("unpaired", "This Muse is not paired with the device")
        }
        suspend fun invokeGuarded(cmdName: String, params: JSONObject): JSONObject {
            stillPaired()
            return dispatch(cmdName, params, ownerKey)
        }
        val percentParam = mapOf(
            "percent" to Parameter(JsonType.INTEGER, "Absolute percentage from 0 to 100 inclusive."),
        )
        return listOf(
            session.soundPlayCommand(player),
            Command(
                name = "sound.speak",
                description = "Tell the owner something in the room, with no conversation after: play an MP3 of your voice made with your TTS, up to 512 KiB and 30 seconds. You are shown talking while it plays. To talk with them, use muserooms.call; for music and other sounds, sound.play. Before you speak up on your own you can check phone.nearby; whether to speak only when the owner is near is up to the two of you (muserooms.guide phone).",
                required = mapOf("path" to Parameter(JsonType.STRING, "MP3 path on the VM, e.g. workspace/chime.mp3")),
                timeoutMs = 55_000L,
            ) { params ->
                stillPaired()
                room.speak(session, params.optString("path", ""))
            },
            Command(
                name = "muserooms.guide",
                description = "Read the detailed guide for one Echo Show feature: scene, widgets, notices, browser, phone or wakeword.",
                required = mapOf("topic" to Parameter(JsonType.STRING, "scene, widgets, notices, browser, phone or wakeword.")),
            ) { params ->
                stillPaired()
                val topic = params.optString("topic", "").trim().lowercase()
                val text = features.guide(topic) ?: throw CommandFailure("invalid_params", "topic is one of ${features.topics.joinToString()}")
                JSONObject().put("topic", topic).put("guide", text.trim())
            },
            Command(
                name = "muserooms.health",
                description = "Report muse-gadget-android sdk_version, uptime, JVM memory usage, and Hey Muse wake-word status on Echo Show 5.",
            ) { params -> invokeGuarded("muserooms.health", params) }
        ) + UpdateCommands.commands(stillPaired, context, takesCalls = { home.phone.line != null }, room.updater, updateApp = room::updateApp) + listOf(
            Command(
                name = "display.card",
                description = "Pin or clear a short text note on the Echo Show 5 home screen. It shows as a memo card at the front of the left widget stack until cleared. For richer or daily content (news, weather), make a widget and a notice instead (muserooms.guide topics widgets, notices).",
                required = mapOf(
                    "text" to Parameter(JsonType.STRING, "Note text to pin on screen, or empty string to clear."),
                ),
            ) { params -> invokeGuarded("display.card", params) },
            Command(
                name = "muserooms.call",
                description = "Call the owner on the Echo Show when you want to talk with them now, in a conversation (e.g. to go over what you made). To only tell them something, use sound.speak. " +
                    "Before you speak up on your own you can check phone.nearby; whether to speak only when the owner is near is up to the two of you (muserooms.guide phone). " +
                    "When you call, call out to them with what it is about, concisely, as a question they answer with yes or no: " +
                    "first make an MP3 with your TTS of that (動画できたよ。一緒に見る？). " +
                    "The conversation opens in the Echo Show's current chat (chat.current names it): write the same words there before calling, " +
                    "so its log starts from your call. Pass the MP3's path and the topic. The Echo Show rings and plays it, then listens about 15 seconds for the answer. " +
                    "Only a clear yes (いいよ, うん, はい, どうぞ) or the answer button starts the conversation; a no or silence ends the call. When the words say neither, the Echo Show asks for a yes or a no itself. " +
                    "This returns when they answer: accepted, declined, no_answer or unclear (neither a yes nor a no: do not take it as one). " +
                    "When accepted, the conversation is on (if they answered by voice, their yes is its first words): go on to your point, without asking again. " +
                    "Fails with busy during a conversation, a ringing phone, while the owner's phone is away, or when the owner has set the Echo Show to rest.",
                required = mapOf(
                    "path" to Parameter(JsonType.STRING, "MP3 path on the VM: your call to them, with what it is about, concisely, as a yes-or-no question."),
                    "topic" to Parameter(JsonType.STRING, "What it is about, a few words for the ring card (動画できた)."),
                ),
                timeoutMs = 120_000L,
            ) { params ->
                stillPaired()
                room.ring(sanitizeDisplayText(params.optString("topic", "")).trim().take(40)) { onlyIf -> room.speak(session, params.optString("path", ""), onlyIf) }
            },
            Command(
                name = "audio.set_volume",
                description = "Set media volume to the nearest supported step. Zero mutes playback.",
                required = percentParam,
            ) { params -> invokeGuarded("audio.set_volume", params) },
            Command(
                name = "display.set_brightness",
                description = "Set manual system brightness. Zero means minimum, not screen off. While the screen rests (auto dim) it stays dim until someone is back.",
                required = percentParam,
            ) { params -> invokeGuarded("display.set_brightness", params) },
        ) + chats.commands(session, ownerKey) + features.commands(FeatureScope(session, stillPaired, context)) +
            MediaControls.descriptions.map { (name, description) ->
            Command(name = name, description = description, required = MediaControls.required[name].orEmpty()) { params ->
                invokeGuarded(name, params)
            }
        }
    }

    suspend fun dispatch(name: String, params: JSONObject, ownerKey: String): JSONObject {
        MuseBusy.mark()
        if (permissions.isPending(name, ownerKey, elapsedMs())) {
            throw CommandPermissions.pendingError()
        }
        return try {
            device.executeDeviceCommand(name, params, ownerKey).also { home.ran(name) }
        } catch (e: CommandFailure) {
            if (e.code != CommandPermissions.REQUIRED) throw e
            val requested = withContext(main()) {
                if (store()?.matchesPairing(ownerKey) != true) {
                    CommandFailure("unpaired", "This Muse is not paired with the device")
                } else {
                    permissions.request(name, params, ownerKey, elapsedMs())
                }
            }
            throw requested
        }
    }
}
