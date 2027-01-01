package io.github.muserooms.widget

import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONArray
import org.json.JSONObject

/**
 * The outside hosts one widget may reach. Muse asks for them when it saves the widget; the owner
 * allows or refuses each on the screen. Decisions belong to that widget only: another widget
 * asking for the same host is asked about again.
 */
data class WidgetHosts(
    /** What Muse asked for in the last widget.save. */
    val requested: List<String> = emptyList(),
    val allowed: Set<String> = emptySet(),
    val denied: Set<String> = emptySet(),
    /** Allowed this time only: until Muse saves the widget again. */
    val once: Set<String> = emptySet(),
) {
    /** Asked for and not yet answered. */
    val pending: List<String> get() = requested.filter { it !in allowed && it !in denied && it !in once }

    /** What the widget may reach now. */
    val reachable: Set<String> get() = allowed + once

    /** After a new widget.save asking for [next]: earlier answers stay for hosts still asked for, but not "this time". */
    fun requestAgain(next: List<String>) = WidgetHosts(next, allowed intersect next.toSet(), denied intersect next.toSet())

    /** "This time only" for [hosts]. */
    fun allowOnce(hosts: Collection<String>): WidgetHosts {
        val h = hosts.toSet() intersect requested.toSet()
        return copy(once = once + h, allowed = allowed - h, denied = denied - h)
    }

    /** The owner's answer for [hosts]. */
    fun decide(hosts: Collection<String>, allow: Boolean): WidgetHosts {
        val h = hosts.toSet() intersect requested.toSet()
        return if (allow) copy(allowed = allowed + h, denied = denied - h, once = once - h)
            else copy(allowed = allowed - h, denied = denied + h, once = once - h)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("requested", JSONArray(requested)).put("allowed", JSONArray(allowed.sorted())).put("denied", JSONArray(denied.sorted()))
        .put("once", JSONArray(once.sorted()))

    /** What widget.save and widget.list tell Muse. */
    fun report(): JSONObject = JSONObject()
        .put("allowed", JSONArray(reachable.sorted())).put("pending", JSONArray(pending)).put("denied", JSONArray(denied.sorted()))

    companion object {
        const val MAX_HOSTS = 8
        private val LABEL = "[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?"
        private val HOST = Regex("^(?=.{1,253}$)$LABEL(\\.$LABEL)+$")
        private val IPV4 = Regex("^[0-9.]+$")

        fun fromJson(o: JSONObject?): WidgetHosts {
            if (o == null) return WidgetHosts()
            fun list(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            return WidgetHosts(list("requested"), list("allowed").toSet(), list("denied").toSet(), list("once").toSet())
        }

        /**
         * The hosts in widget.save's hosts parameter: an array or a comma-separated string of
         * host names such as api.open-meteo.com. A URL is cut down to its host. Local names and
         * IP addresses are refused, so a widget cannot reach the home network.
         */
        fun parse(raw: Any?): List<String> {
            val items = when (raw) {
                null, JSONObject.NULL -> return emptyList()
                is JSONArray -> (0 until raw.length()).map { raw.optString(it) }
                is String -> raw.split(',')
                else -> throw CommandFailure("invalid_params", "hosts is a list of host names")
            }
            val hosts = items.map { normalize(it) }.filter { it.isNotEmpty() }.distinct()
            if (hosts.size > MAX_HOSTS) throw CommandFailure("invalid_params", "Up to $MAX_HOSTS hosts per widget")
            hosts.forEach { h ->
                val local = h == "localhost" || h.endsWith(".local") || h.endsWith(".localhost") || h.endsWith(".internal") ||
                    h.endsWith(".lan") || h.endsWith(".home.arpa") || IPV4.matches(h)
                if (local || !HOST.matches(h)) {
                    throw CommandFailure("invalid_params", "$h is not a public host name (e.g. api.open-meteo.com); local names and IP addresses are refused")
                }
            }
            return hosts
        }

        private fun normalize(raw: String): String {
            var s = raw.trim().lowercase()
            s = s.substringAfter("://", s)
            s = s.substringBefore('/').substringBefore('?').substringBefore('#')
            if (s.startsWith("[")) return s  // an IPv6 literal: refused by the host check
            return s.substringBefore(':').trimEnd('.')
        }

        /** Whether a page may load [scheme]://[host]: only https (or wss) to a host the owner allowed. */
        fun allows(allowed: Set<String>, scheme: String?, host: String?): Boolean =
            (scheme == "https" || scheme == "wss") && host != null && host.lowercase() in allowed

        /**
         * A Content-Security-Policy for a widget page: its own files (its own host under widget.local),
         * inline code, data: and blob:, and only the allowed hosts. It also covers WebSocket,
         * which the WebView's request hook does not see.
         */
        fun csp(allowed: Set<String>): String {
            val hosts = allowed.sorted().joinToString("") { " https://$it wss://$it" }
            return "default-src 'self' 'unsafe-inline' 'unsafe-eval' data: blob:$hosts; form-action 'none'; base-uri 'self'"
        }
    }
}
