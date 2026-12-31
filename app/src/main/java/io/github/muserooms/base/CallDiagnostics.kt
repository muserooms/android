package io.github.muserooms.base

import android.util.Log
import java.time.Instant

internal object CallDiagnostics {
    private val recent = ArrayDeque<String>()
    private val operations = setOf(
        "control", "call", "device.guide", "audio.set_volume",
        "chat.list", "chat.current", "chat.switch", "chat.create", "unknown",
    )
    private val events = setOf(
        "registered", "wake", "manual", "voice_ready", "video_ready", "no_speech", "idle_timeout",
        "user_hangup", "chat_switch", "back_button", "remote_stop", "remote_end", "overall_timeout", "input_overflow",
        "received", "started", "dropped", "ok", "failed", "timeout", "cancelled", "invalid_params",
        "unsupported", "busy", "unpaired", "disconnected", "invalid_chats", "invalid_name", "unknown_chat",
        "duplicate_chat", "confirmation_required", "create_unconfirmed", "vm_changed", "storage_error", "user_transcript", "end_word", "quick_action", "phone_away", "phone_ringing", "phone_calling", "phone_hang_up", "muse_call_declined",
    )

    internal fun message(operation: String, event: String): String? {
        if (operation !in operations) return null
        return "$operation " + if (event in events) event else "other"
    }

    @Synchronized
    fun record(operation: String, event: String) {
        val message = message(operation, event) ?: return
        if (recent.size == 48) recent.removeFirst()
        recent.addLast("${Instant.now()} $message")
        Log.i("MuseRoomsChat", message)
    }

    /** A fixed status line (no user data) kept with the call events for the dump. */
    @Synchronized
    fun note(message: String) {
        if (recent.size == 48) recent.removeFirst()
        recent.addLast("${Instant.now()} $message")
    }

    @Synchronized
    fun snapshot(): List<String> = recent.toList()
}
