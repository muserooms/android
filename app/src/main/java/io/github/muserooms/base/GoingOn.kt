package io.github.muserooms.base

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * For a catch of any exception: throws again when somebody stopped this work. A time limit that ran out inside it, such as
 * the one of a request to Muse, is a [CancellationException] too, but it is a failure like any other, and the work goes on.
 */
internal suspend fun Exception.throwIfStopped() {
    if (this !is CancellationException) return
    if (this !is TimeoutCancellationException) throw this
    currentCoroutineContext().ensureActive()
}

/**
 * One round of work that comes again: a timer's tick, or one change of a state that is followed. When it fails, that is
 * logged and only this round is lost. Without it the exception ends the loop around it for good, until the app starts again.
 */
internal suspend fun oneRound(tag: String, what: String, work: suspend () -> Unit) {
    try {
        work()
    } catch (e: Exception) {
        e.throwIfStopped()
        Log.w(tag, "$what failed this time", e)
    }
}

/** What came of [work], or why it failed. Unlike `runCatching` it does not take a stop for a failure: that ends the work around it, too. */
internal suspend fun <T> tried(work: suspend () -> T): Result<T> = try {
    Result.success(work())
} catch (e: Exception) {
    e.throwIfStopped()
    // Stopped meanwhile, and then failed for another reason: nobody waits for that.
    currentCoroutineContext().ensureActive()
    Result.failure(e)
}

/** Does every step, also when one before it fails; then throws the first failure. */
internal suspend fun forgetEach(vararg steps: suspend () -> Unit) {
    var failed: Exception? = null
    for (step in steps) {
        try {
            step()
        } catch (e: Exception) {
            e.throwIfStopped()
            if (failed == null) failed = e
        }
    }
    failed?.let { throw it }
}
