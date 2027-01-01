package io.github.muserooms.update

import android.os.SystemClock
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Asks GitHub for the latest release, by [ask], at most once in [ASK_AGAIN_MS], whoever wants to know (the settings,
 * Muse, an update): until then the last answer stands, a failure too.
 */
internal class UpdateCheck(private val ask: () -> Releases.Release?, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private class Answer(val at: Long, val release: Result<Releases.Release?>)
    private val asking = Mutex()
    @Volatile private var lastAnswer: Answer? = null

    /** The latest release when it is newer, or null. */
    suspend fun latest(): Releases.Release? = asking.withLock {
        lastAnswer?.takeIf { againInMs() > 0 }?.let { return@withLock it.release.getOrThrow() }
        val answer = try { Result.success(ask()) } catch (e: IOException) { Result.failure(e) }
        lastAnswer = Answer(clock(), answer)
        answer.getOrThrow()
    }

    /** How long until GitHub may be asked again; 0 when it may now. */
    fun againInMs(): Long = lastAnswer?.let { (it.at + ASK_AGAIN_MS - clock()).coerceIn(0L, ASK_AGAIN_MS) } ?: 0L

    private companion object { const val ASK_AGAIN_MS = 60_000L }
}
