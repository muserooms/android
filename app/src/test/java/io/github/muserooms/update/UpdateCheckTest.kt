package io.github.muserooms.update

import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** GitHub is asked once a minute at most, however many want to know. */
class UpdateCheckTest {
    private var now = 5_000L
    private var asked = 0
    private var answer: () -> Releases.Release? = { Releases.Release("99.0.0", "https://x/app.apk", "app.apk", "https://x/SHA256SUMS") }
    private val check = UpdateCheck({ asked++; answer() }, { now })
    private fun latest() = runBlocking { check.latest() }

    @Test fun `the answer stands for a minute`() {
        assertEquals("at first it may be asked", 0L, check.againInMs())
        assertEquals("99.0.0", latest()?.version)
        assertEquals(60_000L, check.againInMs())
        answer = { null }
        now += 59_999L
        assertEquals(1L, check.againInMs())
        assertEquals("99.0.0", latest()?.version)
        assertEquals(1, asked)
        now += 1L
        assertEquals(0L, check.againInMs())
        assertNull(latest())
        assertEquals(2, asked)
        now += 900_000L
        assertEquals(0L, check.againInMs())
    }

    @Test fun `no newer release is an answer too`() {
        answer = { null }
        repeat(3) { assertNull(latest()) }
        assertEquals(1, asked)
    }

    /** Else each look at the settings without a network would try again at once. */
    @Test fun `a failure stands as long`() {
        answer = { throw IOException("no network") }
        repeat(3) { assertThrows(IOException::class.java) { latest() } }
        assertEquals(1, asked)
    }

    @Test fun `those who ask together get one answer`() = runBlocking {
        val told = List(5) { async { check.latest()?.version } }.awaitAll()
        assertEquals(List(5) { "99.0.0" }, told)
        assertEquals(1, asked)
    }
}
