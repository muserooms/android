package io.github.muserooms.ask

import io.github.muserooms.FakePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** How long an answer about a site's protected videos holds. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProtectedVideoTest {
    private val prefs = FakePrefs()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Before fun start() = ProtectedVideo.load(prefs)
    @After fun done() { scope.cancel(); ProtectedVideo.forgetOwner() }

    private fun ask(site: String) = scope.async { ProtectedVideo.mayPlay(site) }
    private fun answered(site: String, answer: OwnerAsk.Answer?): Boolean {
        val asked = ask(site)
        assertEquals(site, ProtectedVideo.question.value!!.site)
        ProtectedVideo.question.value!!.answer(answer)
        return asked.getCompleted()
    }
    private fun known(site: String): Boolean = ask(site).also { assertNull("asked again", ProtectedVideo.question.value) }.getCompleted()

    @Test fun onceHoldsUntilTheBrowserCloses() {
        assertTrue(answered("a.example", OwnerAsk.Answer.ONCE))
        assertTrue(known("a.example"))
        ProtectedVideo.browserClosed()
        assertFalse(answered("a.example", OwnerAsk.Answer.DENY))
        assertFalse("a page asks for each video", known("a.example"))
        assertTrue("each site on its own", answered("b.example", OwnerAsk.Answer.ONCE))
    }

    @Test fun alwaysOutlivesARestartUntilItIsTakenBack() {
        assertTrue(answered("a.example", OwnerAsk.Answer.ALWAYS))
        ProtectedVideo.browserClosed()
        ProtectedVideo.load(prefs)
        assertTrue(known("a.example"))
        ProtectedVideo.takeBack("a.example")
        assertFalse(answered("a.example", null))
        assertNotNull("no answer is no answer: it asks again", ask("a.example").let { ProtectedVideo.question.value })
    }

    @Test fun aSecondVideoWaitsForTheAnswerToTheFirst() {
        val first = ask("a.example")
        val second = ask("a.example")
        ProtectedVideo.question.value!!.answer(OwnerAsk.Answer.ONCE)
        assertTrue(first.getCompleted() && second.getCompleted())
        assertNull(ProtectedVideo.question.value)
    }

    @Test fun aPageThatIsGoneTakesItsQuestionWithIt() {
        ask("a.example").cancel()
        assertNull(ProtectedVideo.question.value)
    }

    @Test fun theNextOwnerIsAskedAnew() {
        answered("a.example", OwnerAsk.Answer.ALWAYS)
        ProtectedVideo.forgetOwner()
        ProtectedVideo.load(prefs)
        assertEquals(emptySet<String>(), ProtectedVideo.always.value)
    }
}
