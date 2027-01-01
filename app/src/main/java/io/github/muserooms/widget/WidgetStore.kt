package io.github.muserooms.widget

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.becomes
import io.github.muserooms.base.filesStored
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * The saved widgets in [dir]: a page or a picture named after its widget, or a folder with an index.html, and beside it
 * a JSON file with what Muse and the owner chose for it.
 */
internal class WidgetStore(val dir: File) {
    /** Guards each read-change-write of a widget's meta file: the screen and Muse both change it. */
    private val metaLock = Any()

    fun list(): List<Widget> = dir.listFiles()?.filter { !it.name.startsWith(".") }?.mapNotNull { f ->
        val bundle = f.isDirectory
        val name = if (bundle) f.name else f.nameWithoutExtension
        val page = if (bundle) File(f, "index.html").takeIf { it.isFile } ?: return@mapNotNull null
            else f.takeIf { it.extension.lowercase() in HTML_EXT + CommandArgs.IMAGE_EXT } ?: return@mapNotNull null
        val metaFile = File(dir, "$name.json")
        val meta = metaFile.takeIf { it.exists() }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        // A new data.json or a new answer about hosts changes the stamp too, so the screen reloads the page.
        val stamp = maxOf(if (bundle) maxOf(page.lastModified(), File(f, DATA_FILE).lastModified()) else page.lastModified(), metaFile.lastModified())
        Widget(name, page, bundle || page.extension.lowercase() in HTML_EXT,
            meta?.optString("from")?.let(CommandArgs::time), meta?.optString("to")?.let(CommandArgs::time), stamp,
            meta?.optString("side") == "right", meta?.optString("size") == "full", bundle,
            WidgetHosts.fromJson(meta?.optJSONObject("hosts")), WidgetForm.words(meta?.opt("words")))
    }?.sortedBy { it.name } ?: emptyList()

    fun folder(name: String) = File(dir, name)

    /** Unpacks [zip] as [name], in place of what was saved before; the number of its files. */
    fun putZip(name: String, zip: File): Int {
        val unpacked = try { WidgetZip.unpack(zip, dir) } finally { zip.delete() }
        val place = folder(name)
        // A folder cannot take another's place: the one before steps aside, and comes back if the new one cannot be kept.
        val before = File(dir, ".before-$name").also { it.deleteRecursively() }
        val stepped = place.renameTo(before)
        if (!unpacked.filesStored() || !unpacked.renameTo(place)) {
            unpacked.deleteRecursively()
            if (stepped) before.renameTo(place)
            throw notSaved()
        }
        before.deleteRecursively()
        delete(name, keepMeta = true, except = place)
        return place.walkTopDown().count { it.isFile }
    }

    /** Keeps [file], a page or a picture, as [name], in place of what was saved before. */
    fun putFile(name: String, file: File, ext: String) {
        val place = File(dir, "$name.$ext")
        if (!file.becomes(place)) { file.delete(); throw notSaved() }
        delete(name, keepMeta = true, except = place)
    }

    fun putData(name: String, file: File) {
        if (!file.becomes(File(folder(name), DATA_FILE))) { file.delete(); throw CommandFailure("failed", "Could not save the data") }
    }

    /** Keeps what [form] chose; the hosts, with the answers the owner gave this widget before for those it still asks for. */
    fun putMeta(form: WidgetForm): WidgetHosts = synchronized(metaLock) {
        val old = readMeta(form.name)
        val hosts = WidgetHosts.fromJson(old?.optJSONObject("hosts")).requestAgain(form.hosts)
        val meta = JSONObject().put("side", if (form.right) "right" else "left").put("size", if (form.full) "full" else "card").put("hosts", hosts.toJson())
        val words = form.words ?: WidgetForm.words(old?.opt("words"))
        if (words.isNotEmpty()) meta.put("words", JSONArray(words))
        if (form.from != null && form.to != null) meta.put("from", form.from.toString()).put("to", form.to.toString())
        writeMeta(metaFile(form.name), meta)
        hosts
    }

    /** The owner's answer about [hosts], see [WidgetControls.decideHosts]. */
    fun decideHosts(name: String, hosts: Collection<String>, allow: Boolean, once: Boolean): Unit = synchronized(metaLock) {
        val meta = readMeta(name) ?: return
        val asked = WidgetHosts.fromJson(meta.optJSONObject("hosts"))
        val next = if (allow && once) asked.allowOnce(hosts) else asked.decide(hosts, allow)
        // The screen asks again next time if this could not be kept.
        runCatching { writeMeta(metaFile(name), meta.put("hosts", next.toJson())) }
    }

    /** The words [name] has are now what [change] makes of them. */
    fun setWords(name: String, change: (List<String>) -> List<String>) = synchronized(metaLock) {
        val meta = readMeta(name) ?: JSONObject()
        val words = change(WidgetForm.words(meta.opt("words")))
        if (words.isEmpty()) meta.remove("words") else meta.put("words", JSONArray(words))
        writeMeta(metaFile(name), meta)
    }

    fun remove(name: String): Boolean = delete(name, keepMeta = false)

    private fun metaFile(name: String) = File(dir, "$name.json")
    private fun readMeta(name: String): JSONObject? = runCatching { JSONObject(metaFile(name).readText()) }.getOrNull()

    /** Writes a meta file through a temp file, so a crash on the way never leaves half a JSON. */
    private fun writeMeta(file: File, meta: JSONObject) {
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        tmp.writeText(meta.toString())
        if (!tmp.becomes(file)) {
            tmp.delete()
            throw notSaved()
        }
    }

    /** Removes every saved form of a widget but [except]: a single file, an unpacked folder, or both. */
    private fun delete(name: String, keepMeta: Boolean, except: File? = null): Boolean =
        dir.listFiles()?.filter { it != except }?.filter { (it.isDirectory && it.name == name) || (it.isFile && it.nameWithoutExtension == name && (!keepMeta || it.extension != "json")) }
            ?.map { it.deleteRecursively() }?.any { it } == true

    private fun notSaved() = CommandFailure("failed", "Could not save the widget")

    companion object {
        const val DATA_FILE = "data.json"
        val HTML_EXT = setOf("html", "htm")
    }
}
