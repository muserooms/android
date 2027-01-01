package io.github.muserooms.notice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** The apps that have sent a notice, and what the owner lets show: all of them or none, and each app. */
internal class NoticedApps {
    /** An app that has sent a notice: its [NoticeApp.key], its name, and whether the owner lets it show. */
    data class App(val id: String, val name: String, val on: Boolean)

    private val _apps = MutableStateFlow<List<App>>(emptyList())
    val apps: StateFlow<List<App>> = _apps
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled
    private var prefs: SharedPreferences? = null

    fun load(ctx: Context) {
        prefs = ctx.getSharedPreferences("phone_notices", Context.MODE_PRIVATE)
        _enabled.value = prefs?.getBoolean("enabled", true) ?: true
        _apps.value = read()
    }

    fun setEnabled(on: Boolean) {
        prefs?.edit()?.putBoolean("enabled", on)?.apply()
        _enabled.value = on
    }

    /** Whether what [app] sends may be shown and kept. */
    fun allows(app: NoticeApp): Boolean = _enabled.value && _apps.value.none { it.id == app.key && !it.on }

    fun setOn(id: String, on: Boolean) {
        val p = prefs ?: return
        val off = p.getStringSet("off", emptySet()).orEmpty().toMutableSet()
        if (on) off.remove(id) else off.add(id)
        p.edit().putStringSet("off", off).apply()
        _apps.value = read()
    }

    /** [app] sent a notice: it joins the list. */
    fun remember(app: NoticeApp, name: String) {
        if (app.id.isEmpty()) return
        val p = prefs ?: return
        val names = names(p)
        if (names.optString(app.key, "") == name || (name.isEmpty() && names.has(app.key))) return
        names.put(app.key, name.ifEmpty { app.id })
        p.edit().putString("names", names.toString()).apply()
        _apps.value = read()
    }

    /** The iPhone has shared its notifications at least once: the "turn on sharing" hint is no longer needed. */
    fun markShared() {
        val p = prefs ?: return
        if (!p.getBoolean("shared", false)) p.edit().putBoolean("shared", true).apply()
    }

    fun everShared(): Boolean = prefs?.getBoolean("shared", false) ?: false

    /** The apps are the owner's, and go with them. */
    fun forget() {
        prefs?.edit()?.remove("names")?.remove("off")?.remove("shared")?.apply()
        _apps.value = read()
    }

    private fun read(): List<App> {
        val p = prefs ?: return emptyList()
        val off = p.getStringSet("off", emptySet()).orEmpty()
        val names = names(p)
        return names.keys().asSequence().map { App(it, names.optString(it), it !in off) }.sortedBy { it.name.lowercase() }.toList()
    }

    private fun names(p: SharedPreferences) = runCatching { JSONObject(p.getString("names", "{}") ?: "{}") }.getOrElse { JSONObject() }
}
