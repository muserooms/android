package io.github.muserooms.state

/** Who is calling, as the phone shows it. */
data class PhoneCaller(
    /** Empty when the phone gives no name. */
    val name: String,
    /** What the phone shows under the name, such as the number's area or "mobile"; may be empty. */
    val detail: String = "",
    /** As written for reading; empty where only the notification tells of the call, or when withheld. */
    val number: String = "",
)

/** The set phone's calls at one moment. */
data class PhoneCalls(
    /** The call that rings now, or null. */
    val ringing: PhoneCaller? = null,
    /** A call is going on: answered, or made from the phone. */
    val talking: Boolean = false,
    /** The owner made a call and waits for the other end to pick up. */
    val dialing: Boolean = false,
) {
    /** The owner is busy with the phone. */
    val busy: Boolean get() = ringing != null || talking || dialing

    /** For the log and dumpsys: never a name. */
    internal val forLog: String get() = when { ringing != null -> "call ringing"; talking -> "call going on"; else -> "no call" }
}

/** What the screen shows of the phone's call. */
sealed interface CallFace {
    val caller: PhoneCaller

    /** [canAnswer]: the Echo Show can take the call; else it only says who is calling. */
    data class Ringing(override val caller: PhoneCaller, val canAnswer: Boolean) : CallFace
    /** The owner calls someone through the Echo Show, who has not picked up yet. */
    data class Calling(override val caller: PhoneCaller) : CallFace
    /** The owner talks through the Echo Show, since [since] on the clock. */
    data class Talking(override val caller: PhoneCaller, val since: Long, val muted: Boolean) : CallFace
    /** [lastedMs]: 0 when nobody picked up. */
    data class Ended(override val caller: PhoneCaller, val lastedMs: Long) : CallFace
}
