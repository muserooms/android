package io.github.muserooms.widget

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.files.Media
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Takes in what Muse made for a widget: fetched from its VM, checked, then put in the [WidgetStore]. What fails on the way
 * leaves the widget there was. [guard] throws once the pairing a command came with is gone, also after the download.
 */
internal class WidgetIntake(
    private val widgets: WidgetControls, private val vm: VmFiles.Vm, private val geo: ScreenGeometry, private val media: Media,
    private val guard: () -> Unit,
) {
    /** widget.save: a page, a zip or a picture, with its window, side and size. */
    suspend fun save(params: JSONObject): JSONObject {
        val form = WidgetForm.of(params)
        val store = widgets.store()
        if (widgets.widgets.value.none { it.name == form.name } && widgets.widgets.value.size >= MAX_WIDGETS) {
            throw CommandFailure("full", "Up to $MAX_WIDGETS widgets; remove one first")
        }
        val got = VmFiles.fetch(vm, form.path, form.maxBytes, store.dir, form.ext)
        val info = withContext(Dispatchers.IO) { keep(form, got.file, store) }
        widgets.saved(form.name)
        return info.put("saved", form.name).put("bytes", got.size).put("shown_in_call", widgets.inCall())
            .put("side", if (form.right) "right" else "left").put("size", geo.widgetSize(form.full))
            .put("window", if (form.from != null) "${form.from}-${form.to} daily" else "none: show it with widget.show")
    }

    private fun keep(form: WidgetForm, file: File, store: WidgetStore): JSONObject {
        val info = try {
            guard()
            if (form.zip || form.html) JSONObject() else pictureInfo(file, form.full)
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
        if (form.zip) info.put("kind", "zip").put("files", store.putZip(form.name, file)) else store.putFile(form.name, file, form.ext)
        val hosts = store.putMeta(form)
        return info.put("hosts", hosts.report().apply {
            if (hosts.pending.isNotEmpty()) put("note", "The owner is asked on the screen to allow the pending hosts; requests to them fail until then")
        })
    }

    /** A picture is shown at the card's size in screen px; a page is laid out in CSS px. */
    private fun pictureInfo(file: File, full: Boolean): JSONObject {
        val (picW, picH) = geo.widgetPx(full)
        val (w, h) = media.picture(file)
        val info = JSONObject().put("width", w).put("height", h)
        if (w * picH != h * picW) info.put("note", "Not ${picW}x$picH in shape; it is cropped to fit")
        return info
    }

    /** widget.save_data: replaces data.json in a zip widget; the screen reloads the page if it is up. */
    suspend fun saveData(params: JSONObject): JSONObject {
        val name = CommandArgs.name(params.optString("name", ""))
        val path = VmFiles.checkPath(params.optString("path", ""))
        if (!path.lowercase().endsWith(".json")) throw CommandFailure("unsupported", "Data is a .json file")
        val store = widgets.store()
        if (widgets.widgets.value.none { it.name == name && it.bundle } || !store.folder(name).isDirectory) {
            throw CommandFailure("not_found", "No zip widget named $name; data goes into a widget saved from a zip")
        }
        val got = VmFiles.fetch(vm, path, MAX_DATA, store.dir, "json")
        withContext(Dispatchers.IO) {
            try {
                guard()
                val text = got.file.readText()
                if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text)
            } catch (e: CommandFailure) {
                got.file.delete(); throw e
            } catch (e: Throwable) {
                got.file.delete(); throw CommandFailure("invalid_json", "The data is not valid JSON")
            }
            store.putData(name, got.file)
        }
        widgets.saved(name)
        return JSONObject().put("saved", "$name/${WidgetStore.DATA_FILE}").put("bytes", got.size).put("shown_in_call", widgets.inCall())
    }

    private companion object {
        const val MAX_WIDGETS = 12
        const val MAX_DATA = 256 * 1024
    }
}
