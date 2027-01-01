package io.github.muserooms.update

import io.github.muserooms.BuildConfig
import io.github.muserooms.FakeContext
import io.github.muserooms.link.OpenSession
import io.github.muserooms.link.closedSession
import io.github.muserooms.notice.scheduled.NoticeControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Muse hears of an update once, and not of a first install. */
class UpdateNewsTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }
    private val news = UpdateNews(CoroutineScope(Dispatchers.Unconfined)) { app }
    private val told get() = app.prefs("muserooms_update").kept
    private val key = "told_" + "owner".hashCode()

    @Before fun start() = NoticeControls.load(app)

    @After fun forget() {
        temp.root.resolve("notices.json").delete()
        NoticeControls.load(app)
    }

    @Test fun theMessageNamesBothVersions() {
        val m = UpdateNews.message("0.2.2", "0.3.0")
        assertTrue(m.contains("v0.3.0 (was v0.2.2)"))
        assertTrue(m.contains("muserooms.guide"))
        assertFalse(UpdateNews.message(null, "0.3.0").contains("was"))
    }

    @Test fun aFirstInstallIsOnlyRemembered() {
        news.tell(closedSession(), "owner")
        assertEquals(mapOf<String, Any?>(key to BuildConfig.VERSION_NAME), told)
    }

    @Test fun aMessageThatDidNotGoOutIsSentAtTheNextConnection() {
        told[key] = "0.0.1"
        val chat = NoticeControls.chat()
        news.tell(OpenSession().session, "owner")
        assertEquals("0.0.1", told[key])
        assertEquals("the link was lost, not the chat", chat, NoticeControls.chat())
    }
}
