package io.github.muserooms.service

import android.content.Context
import android.util.Log
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal object HomeAssistant {
    private const val TAG = "HomeAssistant"
    val commands = setOf("home.turn_on", "home.turn_off", "home.toggle")
    private val entityId = Regex("[a-z0-9]+(?:_[a-z0-9]+)*\\.[a-z0-9]+(?:_[a-z0-9]+)*")
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(3, TimeUnit.SECONDS)
            .followRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("home_assistant", Context.MODE_PRIVATE)

    fun baseUrl(ctx: Context) = prefs(ctx).getString("base", "").orEmpty()

    fun save(ctx: Context, base: String, token: String) {
        prefs(ctx).edit().putString("base", base).putString("token", token).apply()
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    fun validEntity(entity: String) = entityId.matches(entity)

    private const val LAN_ALIAS = "home-assistant.invalid"
    private val localName = Regex("""(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+local\.?""")

    private fun lanHost(host: String): Boolean {
        if (host == "localhost" || host == "::1" || localName.matches(host)) return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map {
            val n = it.toIntOrNull() ?: return false
            if (n !in 0..255 || it != n.toString()) return false
            n
        }
        return when (octets[0]) {
            10, 127 -> true
            172 -> octets[1] in 16..31
            192 -> octets[1] == 168
            else -> false
        }
    }

    private fun parseBase(base: String): HttpUrl? {
        val url = base.toHttpUrlOrNull() ?: return null
        return url.takeIf {
            it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null &&
                (it.isHttps || lanHost(it.host))
        }
    }

    fun validBase(base: String) = parseBase(base) != null

    internal fun request(base: String, token: String, command: String, entity: String): Request? {
        if (token.isBlank() || command !in commands || !validEntity(entity)) return null
        val root = parseBase(base) ?: return null
        val url = root.newBuilder().encodedPath(root.encodedPath.trimEnd('/') + "/api/services")
            .addPathSegment(entity.substringBefore('.')).addPathSegment(command.substringAfter('.')).build()
        val body = JSONObject().put("entity_id", entity).toString()
        return Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
    }

    // A .local suffix alone does not guarantee that the resolver returned a LAN address.
    internal fun localAddress(host: String, address: InetAddress): Boolean {
        if (address.isLoopbackAddress) return true
        if (host == "localhost") return false
        if (address is Inet4Address && address.isSiteLocalAddress) return true
        val uniqueLocal = address is Inet6Address && (address.address[0].toInt() and 0xfe) == 0xfc
        return localName.matches(host) && (address.isLinkLocalAddress || uniqueLocal)
    }

    // Android allows cleartext by domain, not by subnet. Resolve the reserved alias only
    // in this call, with a separate pool so a change of server cannot reuse an old socket.
    internal fun call(request: Request): okhttp3.Call {
        val url = request.url
        if (url.isHttps) return client.newCall(request)
        require(lanHost(url.host))
        val direct = client.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    require(hostname == LAN_ALIAS)
                    val addresses = Dns.SYSTEM.lookup(url.host).filter { localAddress(url.host, it) }
                    if (addresses.isEmpty()) throw UnknownHostException("No local address")
                    return addresses
                }
            }).build()
        return direct.newCall(request.newBuilder()
            .url(url.newBuilder().host(LAN_ALIAS).build())
            .header("Host", url.toUri().rawAuthority)
            .build())
    }

    /** Called on the quick action IO dispatcher after hangup. Never log request or exception details. */
    fun run(ctx: Context, step: QuickActions.Step) {
        try {
            val settings = prefs(ctx).all
            val request = request(
                settings["base"] as? String ?: "", settings["token"] as? String ?: "",
                step.command, step.params.optString("entity"),
            )
            if (request == null) {
                Log.w(TAG, "Skipping quick step: missing configuration or invalid parameters")
                return
            }
            call(request).execute().use {
                if (!it.isSuccessful) Log.w(TAG, "Quick step failed: HTTP ${it.code}")
            }
        } catch (_: Exception) {
            Log.w(TAG, "Quick step failed")
        }
    }
}
