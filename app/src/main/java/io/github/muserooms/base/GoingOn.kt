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
