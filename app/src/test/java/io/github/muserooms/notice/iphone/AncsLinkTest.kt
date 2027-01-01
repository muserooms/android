package io.github.muserooms.notice.iphone

import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.PhoneCalls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The connection to an iPhone's notification service: its steps, its retries, and the phone's two radios. */
class AncsLinkTest {
    private val bench = AncsBench()
    private val phone = bench.phone
    private val clock = bench.clock
    private val phase get() = bench.link.phase.toString()

    /** The iPhone rings: Sato. */
    private fun rings(on: FakeAncsGatt, flags: Int = 0) {
        on.notifies(0, flags, 1, 1, 1, 0, 0, 0)
        on.answers(0, 1, 0, 0, 0, 0, 21, 0, "com.apple.mobilephone", 1, 4, 0, "Sato", 2, 0, 0, 3, 0, 0, 5, 0, 0)
    }
    private val sato = PhoneCalls(PhoneCaller("Sato"))

    @Test fun eachStepWaitsForTheOneBefore() {
        bench.link.follow("00:11:22:aa:bb:cc", true)
        assertEquals(listOf("00:11:22:AA:BB:CC"), bench.asked)
        val g = phone.link
        assertEquals(emptyList<String>(), g.done)
        g.connects()
        assertEquals(listOf("mtu 185"), g.done)
        g.givesMtu()
        assertEquals("discover", g.done.last())
        g.givesServices()
        assertEquals("subscribe data", g.done.last())
        g.answersSubscription()
        assertEquals("subscribe notifications", g.done.last())
        assertEquals("subscribing", phase)
        assertEquals(0, bench.shared)
        g.answersSubscription()
        assertEquals("reading", phase)
        assertEquals(4, g.done.size)
        assertEquals(1, bench.shared)
        // Nothing watches a link that works.
        clock.pass(3_600_000)
        assertEquals(listOf(g), phone.links)
        assertFalse(g.closed)
    }

    @Test fun aPhoneThatSaysNothingAboutItsPacketsIsReadAnyway() {
        bench.phoneComes()
        phone.link.connects()
        clock.pass(2_999)
        assertEquals(listOf("mtu 185"), phone.link.done)
        clock.pass(1)
        assertEquals(listOf("mtu 185", "discover"), phone.link.done)
        // The answer after all: the services are not read twice.
        phone.link.givesMtu()
        assertEquals(2, phone.link.done.size)
    }

    @Test fun withoutBiggerPacketsTheServicesAreReadAtOnce() {
        phone.takesMtu = false
        bench.phoneComes()
        phone.link.connects()
        assertEquals(listOf("mtu 185", "discover"), phone.link.done)
        clock.pass(3_000)
        assertEquals(2, phone.link.done.size)
    }

    @Test fun aSetupThatStandsStillStartsOver() {
        bench.phoneComes()
        val first = phone.link
        first.connects(); first.givesMtu()
        clock.pass(29_999)
        assertFalse(first.closed)
        clock.pass(1)
        assertTrue(first.closed)
        assertEquals("waiting to retry", phase)
        clock.pass(10_000)
        phone.link.becomesReady()
        assertEquals("reading", phase)
    }

    @Test fun afterAnIphoneRestartedItsServicesAreReadAfreshExactlyOnce() {
        bench.phoneComes()
        val g = phone.link
        g.connects(); g.givesMtu(); g.givesServices()
        g.done.clear()
        // The stack wrote to where the subscription was before the restart.
        g.answersSubscription(3)
        assertEquals(listOf("refresh"), g.done)
        clock.pass(599)
        assertEquals(1, g.done.size)
        clock.pass(1)
        assertEquals(listOf("refresh", "discover"), g.done)
        g.givesServices(); g.answersSubscription(); g.answersSubscription()
        assertEquals(listOf("refresh", "discover", "subscribe data", "subscribe notifications"), g.done)
        assertEquals("reading", phase)
        assertEquals(1, phone.links.size)
    }

    @Test fun aPhoneThatDoesNotShareIsAskedFourTimesAndThenAgainLater() {
        bench.phoneComes()
        val g = phone.link
        g.connects(); g.givesMtu(); g.givesServices()
        g.answersSubscription(3)
        clock.pass(600)
        g.givesServices()
        g.done.clear()
        // Still error 3 with the fresh table: "Share System Notifications" is off.
        repeat(3) {
            g.answersSubscription(3)
            clock.pass(1_999)
            assertEquals(it, g.done.size)
            clock.pass(1)
            assertEquals("subscribe data", g.done.last())
        }
        g.answersSubscription(3)
        assertFalse("refresh" in g.done)
        assertTrue(g.closed)
        assertEquals("waiting to retry", phase)
        assertEquals(0, bench.shared)
        // The owner turns it on meanwhile.
        clock.pass(10_000)
        phone.link.becomesReady()
        assertEquals(1, bench.shared)
    }

    @Test fun aRefusalWhileTheLinkIsBeingEncryptedIsTriedAgainWithoutReadingAfresh() {
        bench.phoneComes()
        val g = phone.link
        g.connects(); g.givesMtu(); g.givesServices()
        g.answersSubscription(5)
        clock.pass(2_000)
        g.answersSubscription()
        g.answersSubscription()
        assertEquals("reading", phase)
        assertEquals(listOf("mtu 185", "discover", "subscribe data", "subscribe data", "subscribe notifications"), g.done)
    }

    @Test fun aConnectionThatBluetoothDoesNotTakeIsTriedAgain() {
        phone.refusesFor = 2
        bench.phoneComes()
        assertEquals(0, phone.links.size)
        clock.pass(60_000)
        phone.link.becomesReady()
        assertEquals(AncsLink.Phase.READING, bench.link.phase)
    }

    @Test fun aSecondReadOfTheServicesThatIsNotTakenStartsOver() {
        phone.offers = { false }
        bench.phoneComes()
        val first = phone.link
        first.connects(); first.givesMtu(); first.givesServices()
        phone.readsServices = false
        clock.pass(600)
        assertTrue(first.closed)
        assertEquals(AncsLink.Phase.RETRY, bench.link.phase)
    }

    @Test fun aLostLinkIsTriedAgainLessAndLessOften() {
        bench.phoneComes()
        for (seconds in listOf(10, 20, 40, 80, 160, 300, 300)) {
            val before = phone.links.size
            phone.link.breaks()
            assertTrue(phone.link.closed)
            clock.pass(seconds * 1_000L - 1)
            assertEquals("$seconds s", before, phone.links.size)
            clock.pass(1)
            assertEquals("$seconds s", before + 1, phone.links.size)
        }
        // Once it worked, the next break is mended soon.
        phone.link.becomesReady()
        phone.link.breaks()
        val before = phone.links.size
        clock.pass(10_000)
        assertEquals(before + 1, phone.links.size)
    }

    @Test fun withoutAnAnswerTheOtherRadioIsTried() {
        bench.phoneComes()
        assertFalse(phone.link.overLe)
        clock.pass(29_999)
        assertEquals(1, phone.links.size)
        clock.pass(1)
        assertTrue(phone.links[0].closed)
        // On LE it waits until the iPhone shows itself, for longer.
        assertTrue(phone.link.overLe && phone.link.whenSeen)
        clock.pass(299_999)
        assertEquals(2, phone.links.size)
        clock.pass(1)
        assertFalse(phone.link.overLe)
    }

    @Test fun aPhoneWithoutTheServiceOnOneRadioIsAskedOnTheOther() {
        phone.offers = { overLe -> overLe }
        bench.phoneComes()
        val classic = phone.link
        classic.connects(); classic.givesMtu(); classic.givesServices()
        // It may be an old copy: once afresh.
        assertEquals(listOf("mtu 185", "discover", "refresh"), classic.done)
        clock.pass(600)
        assertEquals("discover", classic.done.last())
        classic.givesServices()
        assertTrue(classic.closed)
        assertTrue(phone.link.overLe)
        phone.link.becomesReady()
        assertEquals("reading", phase)
    }

    @Test fun anAndroidPhoneIsAskedAgainEveryTenMinutes() {
        phone.offers = { false }
        bench.phoneComes()
        repeat(2) { round ->
            repeat(2) {
                val g = phone.link
                g.connects(); g.givesMtu(); g.givesServices()
                clock.pass(600)
                g.givesServices()
                assertTrue(g.closed)
            }
            assertEquals("no notice service", phase)
            assertEquals(2 * (round + 1), phone.links.size)
            // Its LE link changes nothing.
            bench.leChanges(true); bench.leChanges(false)
            clock.pass(599_999)
            assertEquals(2 * (round + 1), phone.links.size)
            clock.pass(1)
            assertFalse(phone.link.overLe)
        }
        // It is asked at once when it comes back.
        bench.phoneLeaves()
        val before = phone.links.size
        bench.phoneComes()
        assertEquals(before + 1, phone.links.size)
    }

    @Test fun theNoticesMoveToLeAndBackWithTheRingStayingOnTheScreen() {
        val classic = bench.ready()
        rings(classic)
        assertEquals(listOf(sato), bench.calls)

        bench.leChanges(up = true)
        assertTrue(classic.closed)
        // The iPhone is there already: it is called, not waited for.
        assertTrue(phone.link.overLe && !phone.link.whenSeen)
        val le = phone.link
        le.becomesReady()
        rings(le, flags = 4)
        // Changes that are none: the link stays.
        bench.leChanges(up = true)
        assertEquals(2, phone.links.size)

        bench.leChanges(up = false)
        assertTrue(le.closed)
        assertFalse(phone.link.overLe)
        phone.link.becomesReady()
        rings(phone.link, flags = 4)
        clock.pass(10_000)
        assertEquals(listOf(sato), bench.calls)
        phone.link.notifies(2, 0, 1, 0, 1, 0, 0, 0)
        assertEquals(PhoneCalls(), bench.calls.last())
    }

    @Test fun aPhoneOnLeFromTheStartIsAskedThere() {
        bench.leUp = true
        bench.phoneComes()
        assertTrue(phone.link.overLe && !phone.link.whenSeen)
    }

    @Test fun leComingUpDoesNotWaitForTheNextRetry() {
        bench.phoneComes()
        phone.link.breaks()
        bench.leChanges(up = true)
        assertEquals(2, phone.links.size)
        phone.link.becomesReady()
        // The retry that was planned does not open another.
        clock.pass(60_000)
        assertEquals(2, phone.links.size)
        assertEquals("reading", phase)
    }

    @Test fun aSecondBreakIsWaitedOutInFull() {
        bench.phoneComes()
        phone.link.breaks()
        clock.pass(5_000)
        bench.leChanges(up = true)
        phone.link.breaks()
        // Ten seconds from this break, not from the first.
        clock.pass(9_999)
        assertEquals(2, phone.links.size)
        clock.pass(1)
        assertEquals(3, phone.links.size)
    }

    @Test fun whenThePhoneLeavesNothingStaysAndNothingIsTried() {
        val g = bench.ready()
        rings(g)
        bench.phoneLeaves()
        assertTrue(g.closed)
        assertEquals("idle", phase)
        assertEquals(PhoneCalls(), bench.calls.last())
        // The stack still tells of the end; the LE link goes too.
        g.breaks()
        bench.leChanges(false)
        clock.pass(3_600_000)
        assertEquals(1, phone.links.size)
        assertEquals("idle", phase)
    }

    @Test fun hearingAgainThatThePhoneIsHereLeavesTheLinkAlone() {
        val g = bench.ready()
        bench.phoneComes()
        assertEquals(listOf(g), phone.links)
        assertFalse(g.closed)
    }

    @Test fun anotherPhoneEndsTheCallsOfTheFirst() {
        rings(bench.ready())
        bench.link.follow("00:11:22:AA:BB:DD", true)
        assertEquals(PhoneCalls(), bench.calls.last())
        assertTrue(phone.links[0].closed)
        assertEquals("00:11:22:AA:BB:DD", bench.asked.last())
        assertEquals(2, phone.links.size)
    }

    @Test fun aClosedLinkIsNotHeardAnymore() {
        val old = bench.ready()
        old.breaks()
        clock.pass(10_000)
        val now = phone.link
        old.breaks(); old.givesMtu(); old.givesServices(); old.confirmsCommand()
        rings(old)
        assertFalse(now.closed)
        assertEquals("connecting", phase)
        assertEquals(emptyList<String>(), now.done)
        assertEquals(emptyList<PhoneCalls>(), bench.calls)
    }

    @Test fun withoutBluetoothNothingHappensUntilThePhoneComesAgain() {
        bench.bluetooth = false
        bench.phoneComes()
        assertEquals("idle", phase)
        bench.bluetooth = true
        bench.phoneComes()
        assertEquals(1, phone.links.size)
    }

    /** Neither bigger packets nor the services can be asked for: only the next try counts, not the watch over the lost one. */
    @Test fun aConnectionThatTakesNothingIsTriedAgainOnce() {
        bench.phone.takesMtu = false
        bench.phone.readsServices = false
        bench.phoneComes()
        bench.phone.link.connects()
        assertTrue(bench.phone.link.closed)
        assertFalse(bench.notes.any { "stalled" in it })
        bench.clock.pass(60_000)
        assertFalse(bench.notes.any { "stalled" in it })
    }
}
