package io.github.muserooms.state

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal enum class ChatAction { SELECT, CREATE, CREATE_AND_SELECT }

/** The label is local. Only the generated ID is used as a Muse thread ID. */
data class ChatTargets(
    val selected: String = MAIN,
    val threads: Map<String, String> = emptyMap(),
    val vmId: String = "",
) {
    val threadId: String? get() = if (selected == MAIN) null else threads.getValue(selected)

    fun select(name: String, extraMainNames: Set<String> = emptySet()): ChatTargets {
        val key = name.trim()
        // Existing user labels take priority even if the display language changes.
        if (key !in threads && (isMain(key) || key in extraMainNames)) return copy(selected = MAIN)
        if (key !in threads) {
            throw CommandFailure("unknown_chat", "Chat destination is not registered on this device")
        }
        return copy(selected = key)
    }

    /** Without the chats [gone]; when the chosen one is among them, the main one is chosen. */
    internal fun without(gone: Set<String>) = copy(selected = if (selected in gone) MAIN else selected, threads = threads - gone)

    /**
     * The side chats that Muse [vm] no longer has, by name. Asked twice, as a chat taken for deleted is lost to the owner here.
     * Another Muse does not know these chats, which says nothing about them.
     */
    internal suspend fun gone(vm: String, exists: suspend (String) -> Boolean): Map<String, String> {
        if (vm != vmId) return emptyMap()
        val missing = threads.filterValues { !exists(it) }
        if (missing.isEmpty()) return missing
        delay(AGAIN_MS)
        return missing.filterValues { !exists(it) }
    }

    internal suspend fun create(
        name: String,
        switch: Boolean,
        vm: String,
        firstMessage: String = FIRST_MESSAGE,
        reservedNames: Set<String> = emptySet(),
        send: suspend (String, String) -> Unit,
    ): ChatTargets {
        val key = name.trim()
        if (!validName(key) || isMain(key) || key in reservedNames) {
            throw CommandFailure("invalid_name", "Enter a name other than Main (1-32 characters)")
        }
        if (key in threads) throw CommandFailure("duplicate_chat", "A chat destination with that name already exists")
        if (threads.isNotEmpty() && vm != vmId) throw CommandFailure("vm_changed", "The connected Muse has changed")
        val id = UUID.randomUUID().toString()
        // Never forward dictated labels or previous conversations as a prompt.
        send(firstMessage, id)
        return ChatTargets(if (switch) key else selected, threads + (key to id), vm)
    }

    internal fun save(dir: File, owner: String) {
        val data = JSONObject().put("owner", owner).put("selected", selected)
            .put("vm", vmId).put("threads", JSONObject(threads))
        val temp = File.createTempFile("chats-", ".tmp", dir)
        try {
            temp.outputStream().use {
                it.write(data.toString().encodeToByteArray())
                it.fd.sync()
            }
            Files.move(temp.toPath(), File(dir, FILE).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    companion object {
        const val MAIN = "Main"
        const val FIRST_MESSAGE = "This chat will be used for MuseRooms conversations."
        private const val FILE = "call-chats.json"
        private const val AGAIN_MS = 500L

        private fun isMain(name: String) = name.equals(MAIN, ignoreCase = true) ||
            name.equals("Main Chat", ignoreCase = true) || name == "メイン" || name == "メインチャット"

        private fun validName(name: String) = name.isNotBlank() && name.length <= 32 &&
            !name.equals(MAIN, ignoreCase = true) && !name.equals("Main Chat", ignoreCase = true) &&
            name.none { it.isISOControl() }

        /** A damaged selection must never silently route a call to main. */
        internal fun load(dir: File?, owner: String, extraMainNames: Set<String> = emptySet()): ChatTargets? {
            if (owner.isEmpty()) return ChatTargets()
            if (dir == null) return null
            val file = File(dir, FILE)
            if (!file.exists()) return ChatTargets()
            val (savedOwner, chats) = read(file, extraMainNames) ?: return null
            return if (savedOwner == owner) chats else ChatTargets()
        }

        /**
         * Pairing again gives the device a new [owner] key. When it is still the same Muse ([vm]), the chats made under the
         * last pairing are saved for this one. Null when there is nothing to take over.
         */
        internal fun takeOver(dir: File?, owner: String, vm: String, extraMainNames: Set<String> = emptySet()): ChatTargets? {
            val file = File(dir ?: return null, FILE)
            if (owner.isEmpty() || vm.isBlank() || !file.exists()) return null
            val (savedOwner, chats) = read(file, extraMainNames) ?: return null
            if (savedOwner == owner || chats.vmId != vm || chats.threads.isEmpty()) return null
            return try {
                chats.also { it.save(dir, owner) }
            } catch (_: IOException) {
                null // Not kept, so not shown either; the next connection tries again.
            }
        }

        /** The owner key and the chats of [file], or null when it is damaged. */
        private fun read(file: File, extraMainNames: Set<String>): Pair<String, ChatTargets>? = try {
            val data = JSONObject(file.readText())
            val owner = data.get("owner") as String
            require(owner.isNotBlank())
            val saved = data.getJSONObject("threads")
            val threads = saved.keys().asSequence().associateWith { name ->
                require(validName(name))
                (saved.get(name) as String).also { require(UUID.fromString(it).toString() == it) }
            }
            val vm = data.get("vm") as String
            require(threads.isEmpty() || vm.isNotBlank())
            owner to ChatTargets(threads = threads, vmId = vm).select(data.get("selected") as String, extraMainNames)
        } catch (_: Exception) {
            null
        }
    }
}
