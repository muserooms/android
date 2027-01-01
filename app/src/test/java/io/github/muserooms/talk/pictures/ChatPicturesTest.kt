package io.github.muserooms.talk.pictures

import io.github.muserooms.files.FakeVm
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.ChatMedia
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPicturesTest {
    private val dir = Files.createTempDirectory("chat-pictures").toFile()
    private val waits = mutableListOf<Long>()
    private var whileWaiting = {}
    private val pictures = ChatPictures { waits += it; whileWaiting() }.apply { load(dir) }
    private val vm = FakeVm()
    private val cat = ChatMedia("cat", ChatMedia.Kind.IMAGE, "workspace/cat.webp")
    private val dog = ChatMedia("dog", ChatMedia.Kind.IMAGE, "workspace/dog.webp")

    @After fun clean() { dir.deleteRecursively() }

    private fun come(vararg media: ChatMedia, from: VmFiles.Vm = vm.reads) = runBlocking { pictures.expect(media.toList()); pictures.fetch(media.toList(), from) }

    @Test
    fun `they come from Muse's VM, each once`() {
        vm.has(cat.source, "meow"); vm.has(dog.source, "woof")
        come(cat)
        come(cat, dog)
        assertEquals(listOf(cat, dog), pictures.full.look.value.all)
        assertEquals("meow" to "woof", runBlocking { pictures.file(cat)!!.readText() to pictures.file(dog)!!.readText() })
        assertEquals("nothing else is left there", pictures.files.value.values.map { it!!.name }.toSet(), dir.list()!!.toSet())
    }

    @Test
    fun `one that cannot be had says so, and the next still comes`() {
        vm.has(dog.source, "woof")
        come(cat, dog)
        assertNull(runBlocking { pictures.file(cat) })
        assertTrue(cat.id in pictures.files.value)
        assertEquals("woof", pictures.files.value["dog"]!!.readText())
    }

    /** "さっきの画像を全画面で" in the next conversation. */
    @Test
    fun `the last ones stay until the next conversation has some`() {
        vm.has(cat.source, "meow"); vm.has(dog.source, "woof")
        come(cat)
        pictures.full.open("cat")
        pictures.begin()
        assertNull("it does not cover the new conversation", pictures.full.look.value.at)
        assertTrue(pictures.full.take("さっきの画像を全画面で見せて"))
        assertEquals("meow", runBlocking { pictures.file(cat)!!.readText() })
        come(dog)
        assertEquals(listOf(dog), pictures.full.look.value.all)
        assertEquals(1, dir.list()!!.size)
    }

    /** Muse may be saving a widget just then. */
    @Test
    fun `while another file is on its way it waits`() {
        vm.has(cat.source, "meow")
        var busy = 2
        come(cat, from = { path, max, d, out -> if (busy-- > 0) throw CommandFailure("busy", "Another file is being downloaded"); vm.reads.read(path, max, d, out) })
        assertEquals("meow", pictures.files.value["cat"]!!.readText())
        assertEquals(2, waits.size)
    }

    @Test
    fun `cleared there is nothing left, also of one still on its way`() {
        vm.has(cat.source, "meow"); vm.has(dog.source, "woof")
        come(dog)
        vm.meanwhile = { pictures.clear() }
        come(cat)
        assertTrue(pictures.files.value.isEmpty() && pictures.full.look.value.all.isEmpty())
        assertEquals(emptyList<String>(), dir.list()!!.toList())
        assertNull("nobody waits for it for ever", runBlocking { pictures.file(cat) })
    }

    @Test
    fun `gone meanwhile, it is not asked for again`() {
        whileWaiting = { pictures.clear() }
        come(cat)
        assertEquals(1, waits.size)
    }
}
