package io.github.muserooms.widget

import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WidgetHostsTest {
    @Test fun hostsComeAsAListOrACommaSeparatedString() {
        assertEquals(listOf("api.open-meteo.com", "news.example.org"),
            WidgetHosts.parse(JSONArray(listOf("API.Open-Meteo.com", "https://news.example.org/feed?x=1"))))
        assertEquals(listOf("a.example.com", "b.example.com"), WidgetHosts.parse(" a.example.com, b.example.com:443 ,a.example.com"))
        assertEquals(emptyList<String>(), WidgetHosts.parse(null))
    }

    @Test fun localNamesAndAddressesAreRefused() {
        for (bad in listOf("localhost", "192.168.1.2", "printer.local", "router.lan", "nas.home.arpa", "[::1]", "intranet", "bad_host.com")) {
            try {
                WidgetHosts.parse(bad)
                fail("accepted $bad")
            } catch (e: CommandFailure) {
                assertEquals("invalid_params", e.code)
            }
        }
    }

    @Test fun atMostEightHosts() {
        try {
            WidgetHosts.parse((1..9).joinToString(",") { "h$it.example.com" })
            fail("accepted nine hosts")
        } catch (e: CommandFailure) {
            assertEquals("invalid_params", e.code)
        }
    }

    @Test fun answersStayForHostsStillAskedFor() {
        val h = WidgetHosts(listOf("a.com", "b.com", "c.com"))
            .decide(listOf("a.com"), allow = true).decide(listOf("b.com"), allow = false)
        assertEquals(listOf("c.com"), h.pending)
        val again = h.requestAgain(listOf("a.com", "d.com"))
        assertEquals(setOf("a.com"), again.allowed)
        assertTrue(again.denied.isEmpty())
        assertEquals(listOf("d.com"), again.pending)
    }

    @Test fun anAnswerCoversOnlyHostsTheWidgetAskedFor() {
        val h = WidgetHosts(listOf("a.com")).decide(listOf("a.com", "other.com"), allow = true)
        assertEquals(setOf("a.com"), h.allowed)
    }

    @Test fun revokingMovesAHostToDenied() {
        val h = WidgetHosts(listOf("a.com"), allowed = setOf("a.com")).decide(listOf("a.com"), allow = false)
        assertTrue(h.allowed.isEmpty())
        assertEquals(setOf("a.com"), h.denied)
    }

    @Test fun onlyHttpsToAnAllowedHostPasses() {
        val allowed = setOf("a.com")
        assertTrue(WidgetHosts.allows(allowed, "https", "A.com"))
        assertTrue(WidgetHosts.allows(allowed, "wss", "a.com"))
        assertFalse(WidgetHosts.allows(allowed, "http", "a.com"))
        assertFalse(WidgetHosts.allows(allowed, "https", "b.com"))
        assertFalse(WidgetHosts.allows(emptySet(), "https", "a.com"))
    }

    @Test fun thePolicyNamesOnlyTheAllowedHosts() {
        assertEquals("default-src 'self' 'unsafe-inline' 'unsafe-eval' data: blob:; form-action 'none'; base-uri 'self'", WidgetHosts.csp(emptySet()))
        assertTrue(WidgetHosts.csp(setOf("a.com")).contains(" https://a.com wss://a.com;"))
    }

    @Test fun decisionsSurviveSaving() {
        val h = WidgetHosts(listOf("a.com", "b.com"), setOf("a.com"), setOf("b.com"))
        assertEquals(h, WidgetHosts.fromJson(JSONObject(h.toJson().toString())))
        assertEquals(WidgetHosts(), WidgetHosts.fromJson(null))
    }

    @Test fun allowedOnceLastsUntilTheWidgetIsSavedAgain() {
        val asked = WidgetHosts(listOf("a.example.com", "b.example.com"))
        val once = asked.allowOnce(listOf("a.example.com"))
        assertEquals(setOf("a.example.com"), once.reachable)
        assertEquals(listOf("b.example.com"), once.pending)
        val back = WidgetHosts.fromJson(once.toJson())
        assertEquals(once, back)
        val again = back.requestAgain(listOf("a.example.com", "b.example.com"))
        assertEquals(emptySet<String>(), again.reachable)
        assertEquals(listOf("a.example.com", "b.example.com"), again.pending)
    }

    @Test fun forGoodReplacesOnce() {
        val h = WidgetHosts(listOf("a.example.com")).allowOnce(listOf("a.example.com")).decide(listOf("a.example.com"), true)
        assertEquals(setOf("a.example.com"), h.allowed)
        assertEquals(emptySet<String>(), h.once)
        assertEquals(setOf("a.example.com"), h.requestAgain(listOf("a.example.com")).reachable)
    }
}
