package io.github.muserooms.audio

import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicLoanTest {
    @Test fun theCallWaitsUntilTheWakeWordHasClosedIt() {
        val loan = MicLoan()
        assertTrue(loan.hold())
        var closed = false
        val wakeWord = thread {
            while (!loan.wanted) Thread.sleep(1)
            Thread.sleep(30)
            closed = true
            loan.release()
        }
        loan.take(5_000)
        assertTrue(closed)
        wakeWord.join()
        assertFalse("not during the call", loan.hold())
        loan.giveBack()
        assertTrue(loan.hold())
    }

    @Test fun aMicrophoneThatIsNeverClosedDoesNotStopTheCall() {
        val loan = MicLoan()
        loan.hold()
        loan.take(20)
        assertTrue(loan.wanted)
    }
}
