package io.github.muserooms.ui.standby

import io.github.muserooms.R
import io.github.muserooms.base.replaceWith
import io.github.muserooms.widget.Widget
import java.io.File

/**
 * The app's own pages in the widget stack: the note Muse pinned, and how to get a widget. They are written to [dir], which
 * Android may clear: then they are written again. With no room to write there is no card.
 */
internal class OwnWidgets(
    private val dir: File,
    /** The note Muse pinned with display.card, empty for none. */
    private val pinnedNotice: () -> String,
    private val string: (Int) -> String,
) {
    private var howToCache: Widget? = null

    /** The card that says how to get widgets. */
    fun howTo(): Widget? {
        howToCache?.takeIf { it.file.isFile }?.let { return it }
        fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val f = File(dir, "howto-widget.html")
        val page = HOWTO_PAGE
            .replace("{{TITLE}}", esc(string(R.string.widget_howto_title)))
            .replace("{{LEAD}}", esc(string(R.string.widget_howto_lead)))
            .replace("{{EX1}}", esc(string(R.string.widget_howto_example1)))
            .replace("{{EX2}}", esc(string(R.string.widget_howto_example2)))
        if (!f.replaceWith(page)) return null
        return Widget(HOWTO_NAME, f, html = true, from = null, to = null, stamp = 1L).also { howToCache = it }
    }

    private val memoFile = File(dir, "memo-widget.html")
    private var memoText = ""
    private var memoCache: Widget? = null

    /**
     * The note Muse pinned with display.card, as a card in the widget stack: a small page
     * written to the cache, in the widgets' translucent style, its text shrunk to fit.
     */
    fun memo(): Widget? {
        val text = pinnedNotice().trim()
        if (text.isEmpty()) {
            // Unpinned, or its owner is gone: the words go too.
            memoFile.delete()
            memoText = ""; memoCache = null
            return null
        }
        if (text == memoText && memoCache?.file?.isFile == true) return memoCache
        val esc = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
        if (!memoFile.replaceWith(MEMO_PAGE.replace("{{TEXT}}", esc))) return null
        memoText = text
        memoCache = Widget(MEMO_NAME, memoFile, html = true, from = null, to = null, stamp = text.hashCode().toLong())
        return memoCache
    }

    private companion object {
        const val MEMO_NAME = "memo"
        /** The how-to card shown before any widget exists; "#" keeps it apart from Muse's names. */
        const val HOWTO_NAME = "#how_to"
        val HOWTO_PAGE = """<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:100%;height:100%;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font-family:sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.35);
  box-sizing:border-box;padding:24px 26px;display:flex;flex-direction:column;justify-content:center}
h1{font-size:26px;margin:0 0 8px;font-weight:700}
p{font-size:19px;line-height:1.45;margin:0 0 14px;opacity:.85}
.ex{font-size:20px;line-height:1.3;margin:0 0 8px;padding:9px 14px;border-radius:14px;background:rgba(255,255,255,.14)}
</style>
<h1>{{TITLE}}</h1>
<p>{{LEAD}}</p>
<div class="ex">{{EX1}}</div>
<div class="ex">{{EX2}}</div>"""
        val MEMO_PAGE = """<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:100%;height:100%;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font-family:sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.4);
  display:flex;align-items:center;box-sizing:border-box;padding:22px 26px}
#t{font-size:30px;line-height:1.45;word-break:break-word}
</style>
<div id="t">{{TEXT}}</div>
<script>
var t=document.getElementById('t'),s=30;
while(s>16&&t.scrollHeight>document.body.clientHeight-44){s-=1;t.style.fontSize=s+'px';}
</script>"""
    }
}
