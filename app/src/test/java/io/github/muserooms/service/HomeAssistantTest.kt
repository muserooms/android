package io.github.muserooms.service

import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread

class HomeAssistantTest {
    private val base = "https://ha.example:8123"
    private val entity = "light.living_room_2"

    @Test fun requiresOneEntityId() {
        assertTrue(HomeAssistant.validEntity(entity))
        assertTrue(HomeAssistant.validEntity("input_boolean.2nd_floor"))
        for (bad in listOf("", "light", ".room", "light.", "light.a.b", "light.a/b", "Light.A", "light.a b",
            "light.a,light.b", "light.a?b", "light._a", "light.a__b", "light.a_")) {
            assertFalse(bad, HomeAssistant.validEntity(bad))
        }
    }

    @Test fun buildsOnlyAllowedServicePosts() {
        val commands = setOf("home.turn_on", "home.turn_off", "home.toggle")
        assertEquals(commands, QuickActions.allowed.filter { it.startsWith("home.") }.toSet())
        for (command in commands) {
            for (prefix in listOf("", "/proxy")) {
                val request = requireNotNull(HomeAssistant.request("$base$prefix///", "test", command, entity))
                assertEquals("$base$prefix/api/services/light/${command.substringAfter('.')}", request.url.toString())
                assertEquals("POST", request.method)
                assertEquals("Bearer test", request.header("Authorization"))
                val buffer = Buffer()
                requireNotNull(request.body).writeTo(buffer)
                assertEquals(JSONObject().put("entity_id", entity).toString(), buffer.readUtf8())
            }
        }
        assertNull(HomeAssistant.request(base, "test", "home.restart", entity))
        assertNull(HomeAssistant.request(base, "test", "home.toggle", "../bad"))
    }

    // Synthetic address ranges for URL and resolver tests.
    private fun ipv4(a: Int, b: Int, c: Int, d: Int) = listOf(a, b, c, d).joinToString(".")

    @Test fun permitsHttpOnlyForLanHosts() {
        for (host in listOf(ipv4(10, 0, 0, 1), ipv4(172, 16, 0, 1), ipv4(172, 31, 255, 254),
            ipv4(192, 168, 0, 1), ipv4(127, 0, 0, 1), ipv4(127, 255, 0, 2), "localhost", "[::1]", "HA.local", "ha.floor.LOCAL.")) {
            val url = "http://$host:8123/proxy/"
            assertTrue(url, HomeAssistant.validBase(url))
            val post = requireNotNull(HomeAssistant.request(url, "test", "home.toggle", entity))
            assertEquals("/proxy/api/services/light/toggle", post.url.encodedPath)
            assertEquals("http", post.url.scheme)
            assertEquals(8123, post.url.port)
        }
        val localName = "ha.local"
        val publicName = "public.example"
        for (host in listOf(ipv4(11, 0, 0, 1), ipv4(172, 15, 255, 255), ipv4(172, 32, 0, 1),
            ipv4(192, 169, 0, 1), ipv4(0, 0, 0, 0),
            ipv4(169, 254, 1, 2), ipv4(100, 64, 0, 1), "[2001:db8::1]", ipv4(10, 1, 2, 256), "10.1.2", "0${ipv4(10, 1, 2, 3)}",
            "${ipv4(127, 0, 0, 1)}.example", "ha.local.example", "$localName@$publicName", "$publicName@$localName",
            "ha", "local", ".local", "ha..local", "notlocal", "localhost.example", "home-assistant.invalid")) {
            val url = "http://$host"
            assertFalse(url, HomeAssistant.validBase(url))
            assertNull(url, HomeAssistant.request(url, "test", "home.toggle", entity))
        }
        assertTrue(HomeAssistant.validBase("https://public.example"))
        assertTrue(HomeAssistant.validBase("https://[2001:db8::1]"))
    }

    @Test fun rejectsPublicAnswersForLocalNames() {
        fun allowed(ip: String) = HomeAssistant.localAddress("ha.local", InetAddress.getByName(ip))
        assertTrue(allowed(ipv4(192, 168, 1, 2)))
        assertTrue(allowed("fd00::1"))
        assertFalse(allowed("203.0.113.1"))
        assertFalse(allowed("2001:db8::1"))
        assertFalse(HomeAssistant.localAddress("localhost", InetAddress.getByName(ipv4(10, 0, 0, 1))))
    }

    @Test fun sendsDirectlyWithOriginalHostAndDoesNotFollowRedirects() {
        val loopback = InetAddress.getByName(ipv4(127, 0, 0, 1))
        ServerSocket(0, 1, loopback).use { server ->
            server.soTimeout = 5000
            val headers = FutureTask {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    val size = lines.first { it.startsWith("Content-Length:") }.substringAfter(": ").toInt()
                    repeat(size) { reader.read() }
                    socket.getOutputStream().write(
                        "HTTP/1.1 302 Found\r\nLocation: /other\r\nContent-Length: 0\r\n\r\n".toByteArray()
                    )
                    lines
                }
            }
            thread(isDaemon = true) { headers.run() }
            val host = "${loopback.hostAddress}:${server.localPort}"
            val request = requireNotNull(HomeAssistant.request("http://$host", "test", "home.toggle", entity))
            HomeAssistant.call(request).execute().use { assertEquals(302, it.code) }
            val lines = headers.get()
            assertEquals("POST /api/services/light/toggle HTTP/1.1", lines.first())
            assertTrue("Host: $host" in lines)
            assertTrue("Authorization: Bearer test" in lines)
        }
    }

    @Test fun skipsMissingOrUnsafeConfiguration() {
        assertNull(HomeAssistant.request(base, " ", "home.toggle", entity))
        val host = "ha.example"
        for (url in listOf("", "invalid", "http://ha.example", "https://user@$host", "$base?q=x", "$base#x")) {
            assertNull(HomeAssistant.request(url, "test", "home.toggle", entity))
        }
    }

    @Test fun filtersInvalidSavedSteps() {
        val actions = QuickActions.parse(JSONArray("""[{"phrase":"lights","steps":[
            {"command":"home.turn_on"},
            {"command":"home.turn_off","params":{"entity":123}},
            {"command":"home.toggle","params":{"entity":"light.one","service":"other"}},
            {"command":"home.other","params":{"entity":"light.one"}},
            {"command":"home.turn_off","params":{"entity":"light.one"}}
        ]}]"""))
        assertEquals("home.turn_off", actions.single().steps.single().command)
    }
}
