package io.github.muserooms

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Resources
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.SecretSealer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import java.io.File
import java.io.IOException

/** The app's files under [files], and its settings in memory. Every list of texts is [list]. It has no system services. */
internal class FakeContext(private val files: File, private val list: Array<String> = emptyArray()) : ContextWrapper(null) {
    private val settings = HashMap<String, FakePrefs>()
    fun prefs(name: String) = settings.getOrPut(name) { FakePrefs() }
    override fun getApplicationContext(): Context = this
    override fun getFilesDir() = files
    override fun getCacheDir() = File(files, "cache")
    @Suppress("DEPRECATION")
    private val texts = object : Resources(null, null, null) { override fun getStringArray(id: Int) = list }
    override fun getResources(): Resources = texts
    override fun getPackageName() = "io.github.muserooms"
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs(name)
}

/** Settings that keep each change at once. */
internal class FakePrefs : SharedPreferences, SharedPreferences.Editor {
    val kept = HashMap<String, Any?>()
    @Suppress("UNCHECKED_CAST") private fun <T> read(key: String?, other: T) = if (key in kept) kept[key] as T else other
    private fun put(key: String?, value: Any?) = apply { if (value == null) kept.remove(key) else kept[key!!] = value }

    override fun getAll(): MutableMap<String, *> = kept
    override fun getString(key: String?, other: String?) = read(key, other)
    override fun getStringSet(key: String?, other: MutableSet<String>?) = read(key, other)
    override fun getInt(key: String?, other: Int) = read(key, other)
    override fun getLong(key: String?, other: Long) = read(key, other)
    override fun getFloat(key: String?, other: Float) = read(key, other)
    override fun getBoolean(key: String?, other: Boolean) = read(key, other)
    override fun contains(key: String?) = key in kept
    override fun edit(): SharedPreferences.Editor = this
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun putString(key: String?, value: String?) = put(key, value)
    override fun putStringSet(key: String?, value: MutableSet<String>?) = put(key, value?.toSet())
    override fun putInt(key: String?, value: Int) = put(key, value)
    override fun putLong(key: String?, value: Long) = put(key, value)
    override fun putFloat(key: String?, value: Float) = put(key, value)
    override fun putBoolean(key: String?, value: Boolean) = put(key, value)
    override fun remove(key: String?) = put(key, null)
    override fun clear() = apply { kept.clear() }
    override fun commit() = true
    override fun apply() = Unit
}

/** Not a cipher: only to see that everything goes through it. [busy]: the keystore does not answer now. */
internal class FakeSealer(var busy: Boolean = false) : SecretSealer {
    override fun seal(plain: ByteArray) = ByteArray(plain.size) { (-plain[it]).toByte() }
    override fun open(sealed: ByteArray) = if (busy) throw IOException("busy") else seal(sealed)
}

/** Runs one of Muse's commands. The SDK keeps the code behind it to itself, so it is found by its name. */
@Suppress("UNCHECKED_CAST")
internal fun List<Command>.run(name: String, vararg params: Pair<String, Any?>): JSONObject {
    val command = single { it.name == name }
    val code = Command::class.java.methods.single { it.name.startsWith("getHandler") }.invoke(command) as suspend (JSONObject) -> JSONObject
    return runBlocking { code(JSONObject(params.toMap())) }
}

/** What Muse is told when [block] refuses. */
internal fun assertRefused(code: String, block: () -> Unit): String {
    try { block() } catch (e: CommandFailure) { assertEquals(code, e.code); return e.message }
    fail("expected $code")
    return ""
}
