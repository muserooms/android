package io.github.muserooms.ask

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A question to the owner, with what the screen needs to show it. The first answer counts, and it is this question's
 * and no other's: by the time a passcode is entered another one may show.
 */
abstract class OwnerQuestion<A : Any> {
    private val given = CompletableDeferred<A?>()

    /** Null: it went without an answer, for example under a phone call. */
    internal fun answer(answer: A?) { given.complete(answer) }

    /** Null when nobody answers for [waitMs], too. */
    internal suspend fun awaitAnswer(waitMs: Long): A? = withTimeoutOrNull(waitMs) { given.await() }
}

/** Questions of one kind, one at a time. Each kind has its own card, and says itself what may answer it: a voice, or only a press. */
internal class OneQuestion<A : Any, Q : OwnerQuestion<A>> {
    private val _now = MutableStateFlow<Q?>(null)
    /** The one that waits for the owner. */
    val now: StateFlow<Q?> = _now

    /** Shows [q] until it is answered; null without an answer. While another one waits, [busy] decides. */
    suspend fun ask(q: Q, waitMs: Long, busy: () -> A? = { throw alreadyAsked() }): A? {
        if (!_now.compareAndSet(null, q)) return busy()
        return try { q.awaitAnswer(waitMs) } finally { _now.compareAndSet(q, null) }
    }
}

/** What Muse is told while the owner has a question to answer already. */
internal fun alreadyAsked() = CommandFailure("busy", "The owner is already being asked. Wait for that answer.")
