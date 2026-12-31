package io.github.muserooms.state

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.UUID

class ChatTargetsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun mainAtFirstThenPersistMultipleChatsWithoutChangingAnActiveCall() = runBlocking {
        val dir = temp.newFolder()
        val empty = requireNotNull(ChatTargets.load(dir, "owner"))
        assertNull(empty.threadId)
        val ids = mutableListOf<String>()
        val send: suspend (String, String) -> Unit = { message, id ->
            assertEquals(ChatTargets.FIRST_MESSAGE, message)
            assertEquals(id, UUID.fromString(id).toString())
            ids.add(id)
        }
        val living = empty.create(" Living Room ", true, "vm", send = send)
        val food = living.create("Cooking", false, "vm", send = send)
        assertEquals(2, ids.distinct().size)
        assertEquals("Living Room", food.selected)
        assertEquals(ids[0], food.threadId)
        val next = food.select("Cooking")
        assertEquals(ids[0], living.threadId)
        assertEquals(ids[1], next.threadId)
        next.save(dir, "owner")
        assertEquals(next, ChatTargets.load(dir, "owner"))
        assertEquals(ChatTargets(), ChatTargets.load(dir, "other"))
        next.select(ChatTargets.MAIN).save(dir, "owner")
        val restored = requireNotNull(ChatTargets.load(dir, "owner"))
        assertNull(restored.threadId)
        assertEquals(ids[0], restored.select("Living Room").threadId)
    }

    @Test fun refuseInvalidDuplicateOrForeignNamesBeforeSending() = runBlocking {
        val existing = ChatTargets().create("Cooking", true, "vm") { _, _ -> }
        for (name in listOf(" ", "Main", "MAIN", "Main Chat", " Cooking ", "a\nb", "x".repeat(33))) {
            val error = runCatching { existing.create(name, true, "vm") { _, _ -> fail() } }.exceptionOrNull()
            assertTrue(error is CommandFailure)
        }
        val changed = runCatching { existing.create("Other", true, "other") { _, _ -> fail() } }.exceptionOrNull()
        assertTrue(changed is CommandFailure)
        assertThrows(CommandFailure::class.java) { existing.select("Missing") }
        assertEquals("Cooking", existing.selected)
    }

    @Test fun localizedMainNamesNormalizeToMainAndStayReserved() = runBlocking {
        val extraMainNames = setOf("Primary", "Primary Chat")
        val existing = ChatTargets().create("Cooking", true, "vm") { _, _ -> }
        for (name in listOf("main", " Main ", "Primary", " Primary Chat ")) {
            assertEquals(ChatTargets.MAIN, existing.select(name, extraMainNames).selected)
        }
        assertThrows(CommandFailure::class.java) { existing.select("Primary") }
        val reserved = runCatching {
            existing.create("Primary", true, "vm", reservedNames = extraMainNames) { _, _ -> fail() }
        }.exceptionOrNull()
        assertEquals("invalid_name", (reserved as CommandFailure).code)

        val dir = temp.newFolder()
        existing.copy(selected = "Primary").save(dir, "owner")
        assertNull(ChatTargets.load(dir, "owner"))
        val restored = requireNotNull(ChatTargets.load(dir, "owner", extraMainNames))
        assertEquals(ChatTargets.MAIN, restored.selected)
        assertEquals(existing.threads, restored.threads)
    }

    @Test fun createSendsTheGivenFirstMessage() = runBlocking {
        var sent = ""
        ChatTargets().create("Cooking", true, "vm", firstMessage = "Hello") { message, _ -> sent = message }
        assertEquals("Hello", sent)
    }

    @Test fun failedPostIsNotRetriedOrSelected() = runBlocking {
        var sends = 0
        val before = ChatTargets()
        val failure = runCatching {
            before.create("Cooking", true, "vm") { _, _ ->
                sends++
                throw IOException()
            }
        }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(1, sends)
        assertEquals(ChatTargets(), before)
    }

    @Test fun corruptedSelectionIsNotMain() {
        val dir = temp.newFolder()
        val file = File(dir, "call-chats.json")
        for (data in listOf("{", "{}", """{"owner":"owner","vm":"v","selected":"lost","threads":{}}""",
            """{"owner":"owner","vm":"v","selected":"lost","threads":{"lost":""}}""")) {
            file.writeText(data)
            assertNull(ChatTargets.load(dir, "owner"))
        }
    }

    @Test fun pairingAgainWithTheSameMuseKeepsTheChatsAndTheChoice() = runBlocking {
        val dir = temp.newFolder()
        val chats = ChatTargets().create("Living Room", true, "vm") { _, _ -> }.create("Cooking", false, "vm") { _, _ -> }
        chats.save(dir, "first pairing")
        assertEquals(chats, ChatTargets.takeOver(dir, "second pairing", "vm"))
        assertEquals(chats, ChatTargets.load(dir, "second pairing"))
        assertEquals("only once", null, ChatTargets.takeOver(dir, "second pairing", "vm"))
    }

    @Test fun anotherMuseNeverGetsTheChats() = runBlocking {
        val dir = temp.newFolder()
        val chats = ChatTargets().create("Cooking", true, "vm") { _, _ -> }
        chats.save(dir, "first pairing")
        for (vm in listOf("other", "", " ")) assertNull(ChatTargets.takeOver(dir, "second pairing", vm))
        assertNull(ChatTargets.takeOver(dir, "", "vm"))
        assertEquals(ChatTargets(), ChatTargets.load(dir, "second pairing"))
        assertEquals("the first Muse can still come back", chats, ChatTargets.takeOver(dir, "third pairing", "vm"))
    }

    @Test fun nothingOrDamagedChatsAreNotTakenOver() {
        val dir = temp.newFolder()
        assertNull(ChatTargets.takeOver(null, "owner", "vm"))
        assertNull(ChatTargets.takeOver(dir, "owner", "vm"))
        File(dir, "call-chats.json").writeText("{")
        assertNull(ChatTargets.takeOver(dir, "owner", "vm"))
        assertEquals("{", File(dir, "call-chats.json").readText())
    }

    @Test fun reservedNamesAndStoredDestinationsAreLocaleIndependent() = runBlocking {
        val english = setOf("Main", "Main Chat")
        val japanese = setOf("メイン", "メインチャット")
        val dir = temp.newFolder()
        for (name in english + japanese) {
            val failure = runCatching {
                ChatTargets().create(name, true, "vm", reservedNames = english) { _, _ -> fail() }
            }.exceptionOrNull()
            assertEquals("invalid_name", (failure as CommandFailure).code)
        }
        val saved = ChatTargets("メイン", mapOf("メイン" to java.util.UUID.randomUUID().toString()), "vm")
        saved.save(dir, "owner")
        for (names in listOf(english, japanese)) {
            val restored = requireNotNull(ChatTargets.load(dir, "owner", names))
            assertEquals(saved.threadId, restored.select("メイン", names).threadId)
            assertNull(restored.select(ChatTargets.MAIN, names).threadId)
        }
    }

    @Test fun onlyAChatThatMuseTwiceSaysItDoesNotHaveIsGone() = kotlinx.coroutines.runBlocking {
        val chats = ChatTargets("A", mapOf("A" to "1", "B" to "2", "C" to "3"), "vm")
        val asked = mutableListOf<String>()
        // "3" is missed once only.
        val gone = chats.gone("vm") { id -> asked += id; id == "2" || id == "3" && asked.count { it == "3" } > 1 }
        assertEquals(mapOf("A" to "1"), gone)
        assertEquals(emptyMap<String, String>(), chats.gone("another") { false })
        assertEquals(ChatTargets(ChatTargets.MAIN, mapOf("B" to "2", "C" to "3"), "vm"), chats.without(gone.keys))
        assertEquals("A", chats.without(setOf("B")).selected)
    }
}
