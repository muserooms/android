package io.github.muserooms.widget

import io.github.muserooms.screen.ScreenGeometry

/** What Muse reads about making widgets. */
internal object WidgetGuide {
    /** The widgets guide for muserooms.guide, with this screen's sizes from [geo]. */
    fun text(geo: ScreenGeometry = ScreenGeometry.current): String {
        val (cardW, cardH) = geo.widgetCss(full = false)
        val fullH = geo.widgetCss(full = true).second
        val (picW, picH) = geo.widgetPx(full = false)
        val picFullH = geo.widgetPx(full = true).second
        val ratio = String.format(java.util.Locale.ROOT, "%.2f", geo.density)
        return """
## Widgets on the screen
Small panels you make for the Echo Show home screen. The home screen rests in three places: left (the widgets), centre (just you) and right (the last conversation, a tap to talk); the owner swipes sideways to move, and a tap on you starts a call. Put widgets on the left (the default); one on the right shows only in its from/to window. In a call nothing shows by itself: a widget appears beside the conversation only when you save it (widget.save or widget.save_data) or call widget.show during that call, for 30 seconds or widget.show's seconds; the owner can tap it away.

### Size
- card: ${cardW}x$cardH px, under the clock. full: ${cardW}x$fullH px, the whole column (no clock).
- Design for exactly that box: no scrolling, no buttons, no hover. The owner reads it from about 2 m: body text 22 px or more, headings 28-36 px, at most about 6 short lines.
- The device puts frosted glass behind the box (a blur of the room under a light dark tint), rounds the corners (22 px) and draws a thin light frame. Leave the page background transparent, or a light tint (rgba about .1-.3 alpha), so the glass shows; a solid or heavy fill hides it. Keep text white with a soft text-shadow.

### Rendering (how the device draws your page)
- Engine: Android System WebView, Chromium 146, on a weak ARM GPU. Modern HTML, CSS (flex, grid, clamp, :has, container queries) and JavaScript (ES2023, fetch) work. No WebGL-heavy effects; keep animation to slow CSS fades.
- Viewport: the page is laid out at exactly $cardW CSS px wide and $cardH tall ($fullH for full): window.innerWidth/innerHeight report that, so design in CSS px at that size, and 100vw/100vh equal it. The device sets the viewport itself (your own viewport meta is removed) and scales the page to the card. devicePixelRatio reads about $ratio; ignore it.
- Fonts: only the system's: Noto Sans CJK JP for Japanese, Roboto for Latin (font-family: sans-serif). No web fonts. Emoji render as Noto Color Emoji.
- Not drawn: scrollbars, hover, focus rings; the page gets no touches (the owner's swipes flip the stack).

### Formats
- zip (best): index.html at the top, plus its own CSS, JS, images and data.json. Up to 4 MiB zipped, 12 MiB unzipped, 100 files.
- single-file HTML, or a PNG/JPEG picture at ${picW}x$picH or ${picW}x$picFullH.
- Pages run from the device: keep everything in the zip (no CDNs or web fonts). Use the system sans-serif font.

### Network
- A page reaches nothing outside by default. If it must fetch live data itself (for example weather from api.open-meteo.com), list the hosts in widget.save's `hosts`. The owner is asked on the screen to allow each one, for this widget only; widget.save and widget.list report allowed, pending and denied hosts.
- Only HTTPS (and WSS) to an allowed host works; local names and IP addresses are refused. Handle a failed fetch calmly (show the last data or a placeholder): a host may be pending or denied.
- WebRTC is not available, and each widget has its own storage.
- Prefer data.json with `widget.save_data` when you can fetch the data yourself: it needs no permission.

### Frame and data
Make the zip the frame (layout and style) and keep the content in data.json. index.html reads it with fetch('data.json'). Later, refresh only the data with `widget.save_data` (name, data as a JSON object up to 256 KiB); the page reloads by itself. Render a calm placeholder if a field is missing.

Template:
```html
<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:${cardW}px;height:${cardH}px;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font:22px/1.35 sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.4)}
h1{font-size:30px;margin:20px 24px 8px}
ul{margin:0 24px;padding-left:1em}
</style>
<h1 id="t"></h1><ul id="l"></ul>
<script>
fetch('data.json').then(r=>r.json()).then(d=>{
  t.textContent=d.title||'';
  l.innerHTML=(d.items||[]).slice(0,5).map(x=>'<li>'+x+'</li>').join('');
});
</script>
```
data.json: {"title":"Today's news","items":["...","...","..."]}

### Stack
Widgets on the same side form a stack, like on iPhone: the owner swipes up or down on the card to flip through them, and dots beside the card show where they are. After a minute untouched it goes back to the usual one for the time of day. So several widgets on the left are fine; give each one a clear job.

### When it shows
- `widget.save` with a daily from/to window (HH:mm) shows it at that time every day; without one it waits in the stack.
- `widget.show` shows one now for some minutes; `widget.hide` ends that.
- When the owner asked for one by a name it does not have yet, give that as `word` of `widget.show`: next time the device shows it at once, without you.
- `widget.list`, `widget.remove`. For content rebuilt every day at a set time (morning news, weather), use a notice (`muserooms.guide` topic notices): it asks you then and you send fresh data with `widget.save_data`.

### Good widgets
Things worth a glance at a time of day: today's weather, the day's plan, a countdown, a short news digest, a word for the day. One idea per widget. A soft, calm look that suits your scene; no bright full-white backgrounds, no flashing or fast animation (slow fades are fine)."""
    }}
