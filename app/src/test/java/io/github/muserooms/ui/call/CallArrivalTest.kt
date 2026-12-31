package io.github.muserooms.ui.call

import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.ui.call.CallArrival.Step.COMES
import io.github.muserooms.ui.call.CallArrival.Step.ENDS
import io.github.muserooms.ui.call.CallArrival.Step.NONE
import org.junit.Assert.assertEquals
import org.junit.Test

class CallArrivalTest {
    private val hanako = PhoneCaller("Hanako")
    private val taro = PhoneCaller("Taro")
    private fun ring(who: PhoneCaller = hanako) = CallFace.Ringing(who, canAnswer = true)
    private fun talk(muted: Boolean = false) = CallFace.Talking(hanako, since = 0, muted = muted)
    private val ended = CallFace.Ended(hanako, 1_000)

    private fun steps(vararg faces: CallFace?) = CallArrival().let { a -> faces.map(a::follow) }

    @Test fun aCallComesOnceAndEndsOnce() =
        assertEquals(listOf(NONE, COMES, NONE, NONE, ENDS, NONE), steps(null, ring(), talk(), ended, null, null))

    @Test fun nothingClosesWhileTheCallOnlyChanges() =
        // The name comes after the ring, and the owner mutes: what they opened meanwhile stays.
        assertEquals(listOf(COMES, NONE, NONE, NONE), steps(ring(PhoneCaller("")), ring(), talk(), talk(muted = true)))

    @Test fun aCallTheOwnerMakesComesToo() =
        assertEquals(listOf(COMES, NONE, ENDS), steps(CallFace.Calling(hanako), talk(), null))

    @Test fun aSecondCallDuringTheFirstComesAgain() =
        assertEquals(listOf(COMES, NONE, COMES), steps(ring(), talk(), ring(taro)))

    @Test fun aCallRightAfterTheLastComesAgain() =
        assertEquals(listOf(COMES, NONE, NONE, COMES), steps(ring(), talk(), ended, ring(taro)))

    @Test fun theNextCallComesAfterAnEnd() =
        assertEquals(listOf(COMES, ENDS, COMES), steps(ring(), null, ring(taro)))
}
