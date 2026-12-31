package io.github.muserooms.room

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceNavigationTest {
    @Test fun anyWebPage() {
        listOf("muse.ai", "www.youtube.com", "example.com", "10.0.0.1")
            .forEach { assertTrue(it, SpaceControls.mayNavigate("https", it)) }
        assertTrue(SpaceControls.mayNavigate("http", "example.com"))
        assertTrue(SpaceControls.mayNavigate("HTTPS", "muse.ai"))
    }

    @Test fun noAppLinksOrFiles() {
        listOf("intent", "market", "file", "content", "javascript", "data", null)
            .forEach { assertFalse("$it", SpaceControls.mayNavigate(it, "muse.ai")) }
        assertFalse(SpaceControls.mayNavigate("https", null))
        assertFalse(SpaceControls.mayNavigate("https", ""))
    }

    @Test fun whatWasTypedBecomesAnAddress() {
        assertEquals(SpaceControls.HOME, SpaceControls.addressFor("  "))
        assertEquals("https://muse.ai/spaces", SpaceControls.addressFor("/spaces"))
        assertEquals("https://youtube.com", SpaceControls.addressFor("youtube.com"))
        assertEquals("https://muse.ai/spaces?x=1", SpaceControls.addressFor("muse.ai/spaces?x=1"))
        assertEquals("https://example.com/a", SpaceControls.addressFor("http://example.com/a"))
        assertEquals("https://example.com/a", SpaceControls.secured("HTTP://example.com/a"))
        assertEquals("https://example.com/http://b", SpaceControls.secured("https://example.com/http://b"))
        assertEquals("https://localhost", SpaceControls.addressFor("localhost"))
        assertEquals("https://www.google.com/search?q=%E5%A4%A9%E6%B0%97+%E6%9D%B1%E4%BA%AC", SpaceControls.addressFor("天気 東京"))
        assertEquals("https://www.google.com/search?q=youtube", SpaceControls.addressFor("youtube"))
        assertEquals("https://www.google.com/search?q=v1.2+release", SpaceControls.addressFor("v1.2 release"))
    }

    @Test(expected = CommandFailure::class) fun otherSchemesRefused() {
        SpaceControls.addressFor("intent://scan#Intent;end")
    }

    @Test fun labelIsTheSite() {
        assertEquals("youtube.com", SpaceControls.label("https://www.youtube.com/watch?v=1"))
        assertEquals("muse.ai", SpaceControls.label("https://muse.ai/"))
        assertEquals("", SpaceControls.label(null))
        assertEquals("other.example", SpaceControls.label("https://muse.ai:x@other.example/"))
        assertEquals("other.example", SpaceControls.label("https://other.example:8443#@muse.ai"))
    }
}
