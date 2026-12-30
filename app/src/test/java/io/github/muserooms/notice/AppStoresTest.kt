package io.github.muserooms.notice

import org.junit.Assert.assertEquals
import org.junit.Test

class AppStoresTest {
    @Test
    fun `the owner's stores come before the default one, each once`() {
        assertEquals(listOf("jp", "us"), AppStores.of("JP", "JP"))
        assertEquals(listOf("us", "jp"), AppStores.of("US", "JP"))
        assertEquals(listOf("us"), AppStores.of("", "001"))
    }
}
