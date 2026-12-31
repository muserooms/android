package io.github.muserooms.base

import android.util.Log
import kotlinx.coroutines.CancellationException

/**
 * One round of work that comes again: a timer's tick, or one change of a state that is followed. When it fails, that is
 * logged and only this round is lost. Without it the exception ends the loop around it for good, until the app starts again.
 */
internal suspend fun oneRound(tag: String, what: String, work: suspend () -> Unit) {
    try {
        work()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(tag, "$what failed this time", e)
    }
}

/** Does every step, also when one before it fails; then throws the first failure. */
internal suspend fun forgetEach(vararg steps: suspend () -> Unit) {
    var failed: Exception? = null
    for (step in steps) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (failed == null) failed = e
        }
    }
    failed?.let { throw it }
}
