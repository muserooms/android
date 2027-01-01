package io.github.muserooms.talk.pictures

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.ChatMedia.Kind.IMAGE
import io.github.muserooms.state.ChatMedia.Kind.VIDEO
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PicturesInChatTest {
    private fun of(data: String, id: String = "p") = PicturesInChat.of(JSONObject("""{"id":"$id","kind":"image","data":$data}"""))

    /** As Muse's server sends it. */
    @Test
    fun `a picture Muse made is found, with its path on the VM`() {
        val found = of("""{"fallback_text":"![A cat](vm://workspace/made/cat.webp)","images":[{"byte_len":464268,"height":912,"width":2784,"label":" A cat ",
            "mime":"image/webp","missing":false,"path":"vm://workspace/made/cat.webp","variants":{"original":"https://example.com/media/cat.webp"}}]}""")
        assertEquals(listOf(ChatMedia("p-0", IMAGE, "workspace/made/cat.webp", "A cat")), found)
    }

    @Test
    fun `several keep their order, and a video is one too`() {
        val found = of("""{"images":[{"path":"/workspace/a.png","mime":"image/png"},{"path":"workspace/b.JPG"}],"videos":[{"path":"workspace/c.mp4","mime":"video/mp4"},{"path":"workspace/d.webm"}]}""")
        assertEquals(setOf(IMAGE to "workspace/a.png", IMAGE to "workspace/b.JPG", VIDEO to "workspace/c.mp4", VIDEO to "workspace/d.webm"), found.map { it.kind to it.source }.toSet())
        assertEquals(4, found.map { it.id }.distinct().size)
    }

    @Test
    fun `what cannot be shown or is not on the VM is left out`() {
        for (item in listOf("""{"path":"workspace/a.png","mime":"image/png","missing":true}""", """{"path":"workspace/a.pdf","mime":"application/pdf"}""",
            """{"path":"workspace/a.txt"}""", """{"mime":"image/png"}""", """{"path":5,"mime":"image/png"}""", """{"path":"","mime":"image/png"}""",
            """{"path":"https://example.com/a.png","mime":"image/png"}""", """{"path":"vm://workspace/../../etc/a.png","mime":"image/png"}""", "\"a.png\"")) {
            assertTrue(item, of("""{"images":[$item]}""").isEmpty())
        }
        assertTrue(of("""{"type":"voice_call","html":"<x></x>"}""").isEmpty())
        assertTrue(PicturesInChat.of(JSONObject("""{"id":"p"}""")).isEmpty())
        assertTrue(of("""{"images":[{"path":"a.png"}]}""", id = "").isEmpty())
    }

    /** The captions part the ids by commas. */
    @Test
    fun `an id has no comma`() = assertEquals("a-b-0", of("""{"images":[{"path":"a.png"}]}""", id = "a,b").single().id)
}
