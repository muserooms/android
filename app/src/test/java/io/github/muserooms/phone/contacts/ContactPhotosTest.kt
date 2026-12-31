package io.github.muserooms.phone.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactPhotosTest {
    @Test
    fun `a shared number shows the photo of the one the card names`() {
        val home = listOf("Taro" to "a", "Hanako" to "b", "Jiro" to null)
        assertEquals("b", ContactPhotos.choose(home, "Hanako"))
        assertNull(ContactPhotos.choose(home, "Jiro"))
        assertNull(ContactPhotos.choose(home, "Suzuki"))
        assertEquals("a", ContactPhotos.choose(home.take(1), ""))
        assertEquals("a", ContactPhotos.choose(listOf("Taro" to "a", "Taro" to "a"), ""))
        assertNull(ContactPhotos.choose(emptyList(), "Taro"))
    }
}
