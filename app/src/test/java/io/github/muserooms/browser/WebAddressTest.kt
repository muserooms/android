package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAddressTest {
    @Test fun anyWebPage() {
        listOf("muse.ai", "www.youtube.com", "example.com", "10.0.0.1")
            .forEach { assertTrue(it, WebAddress.mayNavigate("https", it)) }
        assertTrue(WebAddress.mayNavigate("http", "example.com"))
        assertTrue(WebAddress.mayNavigate("HTTPS", "muse.ai"))
    }

    @Test fun noAppLinksOrFiles() {
        listOf("intent", "market", "file", "content", "javascript", "data", null)
            .forEach { assertFalse("$it", WebAddress.mayNavigate(it, "muse.ai")) }
        assertFalse(WebAddress.mayNavigate("https", null))
        assertFalse(WebAddress.mayNavigate("https", ""))
    }

    @Test fun whatWasTypedBecomesAnAddress() {
        assertEquals(WebAddress.HOME, WebAddress.of("  "))
        assertEquals("https://muse.ai/spaces", WebAddress.of("/spaces"))
        assertEquals("https://youtube.com", WebAddress.of("youtube.com"))
        assertEquals("https://muse.ai/spaces?x=1", WebAddress.of("muse.ai/spaces?x=1"))
        assertEquals("https://example.com/a", WebAddress.of("http://example.com/a"))
        assertEquals("https://example.com/a", WebAddress.secured("HTTP://example.com/a"))
        assertEquals("https://example.com/http://b", WebAddress.secured("https://example.com/http://b"))
        assertEquals("https://localhost", WebAddress.of("localhost"))
        assertEquals("https://www.google.com/search?q=%E5%A4%A9%E6%B0%97+%E6%9D%B1%E4%BA%AC", WebAddress.of("天気 東京"))
        assertEquals("https://www.google.com/search?q=youtube", WebAddress.of("youtube"))
        assertEquals("https://www.google.com/search?q=v1.2+release", WebAddress.of("v1.2 release"))
    }

    @Test(expected = CommandFailure::class) fun otherSchemesRefused() {
        WebAddress.of("intent://scan#Intent;end")
    }

    @Test fun labelIsTheSite() {
        assertEquals("youtube.com", WebAddress.label("https://www.youtube.com/watch?v=1"))
        assertEquals("muse.ai", WebAddress.label("https://muse.ai/"))
        assertEquals("", WebAddress.label(null))
        assertEquals("other.example", WebAddress.label("https://muse.ai:x@other.example/"))
        assertEquals("other.example", WebAddress.label("https://other.example:8443#@muse.ai"))
    }
}
