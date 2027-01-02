package io.github.muserooms.base

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoingOnTest {
    @Test fun aFailedRoundDoesNotEndTheFollowing() = runBlocking {
        val seen = mutableListOf<Int>()
        flowOf(1, 2, 3).collect { oneRound("t", "round") { if (it == 2) error("full disk"); seen += it } }
        assertEquals(listOf(1, 3), seen)
    }

    @Test fun aFailedNoticeDoesNotEndTheLoopThatSendsThem() = runBlocking {
        var rounds = 0
        val loop = launch {
            while (isActive && rounds < 3) {
                rounds++
                launch { oneRound("t", "notice") { error("no pairing file") } }
                delay(1)
            }
        }
        loop.join()
        assertEquals(3, rounds)
        assertTrue(!loop.isCancelled)
    }

    @Test fun stoppingStillStops() = runBlocking {
        var after = false
        val job = launch { oneRound("t", "round") { delay(60_000) }; after = true }
        delay(20)
        job.cancelAndJoin()
        assertTrue(job.isCancelled && !after)
        val passed = runCatching { oneRound("t", "round") { throw CancellationException("stop") } }.exceptionOrNull()
        assertTrue(passed is CancellationException)
    }

    @Test fun whatIsTriedTellsItsFailureButStopsWithTheWorkAroundIt() = runBlocking {
        assertEquals(3, tried { 3 }.getOrNull())
        assertEquals("full disk", tried { error("full disk") }.exceptionOrNull()?.message)
        assertTrue("a time limit of its own", tried { withTimeout(1) { delay(60_000) } }.isFailure)
        var after = false
        val job = launch { tried { delay(60_000) }; after = true }
        delay(20)
        job.cancelAndJoin()
        assertTrue(!after)
        // A download notices the stop only by its broken connection.
        val failsLate = launch { tried { try { delay(60_000) } finally { error("no network") } }; after = true }
        delay(20)
        failsLate.cancelAndJoin()
        assertTrue(!after)
    }

    /** A request that runs out of time ends with the same kind of exception as a stop. */
    @Test fun aTimeLimitThatRanOutIsAFailureNotAStop() = runBlocking {
        var rounds = 0
        val loop = launch { repeat(2) { oneRound("t", "request") { rounds++; withTimeout(1) { delay(60_000) } } } }
        loop.join()
        assertEquals(2, rounds)
        assertTrue(!loop.isCancelled)
    }

    @Test fun aTimeLimitAroundTheWorkStopsIt() = runBlocking {
        var after = false
        val passed = runCatching { withTimeout(20) { oneRound("t", "round") { delay(60_000) }; after = true } }.exceptionOrNull()
        assertTrue(passed is CancellationException && !after)
    }
}
