# Widgets

[日本語](ja/widgets.md)

Widgets are small panels that Muse makes and the Echo Show shows on its standby screen.

The standby screen has 3 positions. To move between them, swipe sideways or tap beside Muse.

| Position | What it shows |
| --- | --- |
| Left | Widgets. Muse moves to the right. |
| Center | Only Muse. No widgets. |
| Right | The talk card. Muse moves to the left, and you can see the last part of the previous conversation. Tap the card to start a conversation right away. |

While the screen moves, the clock and widgets are hidden. After 1 minute without a touch, the screen goes back to its usual position.

Widgets go on the left (the default `side`). A widget placed on the right shows only during its time window (`from`, `to`).

## Size

| Kind | Size | How it shows |
| --- | --- | --- |
| Card | 448×280 | Below the clock. |
| Full | 448×360 | In place of the clock, filling that column. |

The device adds the rounded corners and the border line. Behind the card, the device lays frosted glass: a blurred image of the room. If the page background is transparent or a light tint (`rgba(…)` with an opacity of about 0.1 to 0.3), the frosted glass shows through. A page with a solid background hides it.

During a call, widgets show at the same size and position as on standby. Their width and bottom edge line up with the talk card, so during a call two panels of the same shape sit side by side.

## How pages are drawn

Widget pages are drawn by Android System WebView (Chromium 146).

The screen density of this device is 195 dpi. As it is, 1 CSS pixel would be 1.22 pixels, and a page made for 448×280 would not fit in the card. So the device adds a viewport setting (`width=448`) to the page. It lays out the page at 448×280 CSS pixels, then scales it down to the card's size. The page's own viewport setting is removed.

Only the fonts on the device can be used: Noto Sans CJK JP for Japanese, and Roboto for Latin letters and digits.

## Formats Muse can send

Muse sends widgets with `widget.save`. It can send these 3 formats.

| Format | Limit | Good for |
| --- | --- | --- |
| zip | 4 MiB (12 MiB unpacked, up to 100 files) | Pages with separate JS or images, content that changes every day |
| A single HTML file | 2 MiB | Simple displays |
| Image (PNG, JPEG, WebP) | 4 MiB | Pictures only |

The device keeps up to 12 widgets. Sending again with the same name replaces the widget. It is replaced even if the format changes, for example from HTML to zip.

## Contents of the zip

```text
news.zip
├── index.html   ← Required. The page starts here
├── style.css
├── js/app.js
├── images/…
└── data.json    ← The content data (optional)
```

Put `index.html` at the top level of the zip. If a whole folder was zipped (`news/index.html`), the device uses the inside of that folder.

The page can load other files with relative paths (`style.css`, `js/app.js`, `fetch('data.json')`). The page's URL is `https://w<hash of the name>.widget.local/`, different for each widget. For requests to this URL, the device returns the files from the zip stored on the device. Nothing goes out to the network.

The device does not accept a zip that:

- has a path that points outside the folder, for example with `..`
- has no `index.html`
- has more files or more data than the limits

## Talking to the network

By default, a widget page cannot talk to the network. It can load only the widget's own files. Each widget opens on its own origin (`https://w<hash of the name>.widget.local/`), so localStorage and similar data are kept apart for each widget. WebRTC cannot be used.

When the page must fetch data from the network itself, as with a weather API, Muse lists the hosts in `hosts` of `widget.save` (for example `["api.open-meteo.com"]`, up to 8). The device shows a dialog on the screen and asks, for each host, whether to allow it. The page can talk over HTTPS (and WSS) only to the hosts you allowed.

- Permission is per widget. Even for the same host, the device asks again for another widget.
- The device does not accept local names such as `localhost` and `.local`, or IP addresses. Widgets cannot reach devices on the home network.
- The dialog offers "Deny", "Allow once" and "Always allow", and shows during a call too, so you can also answer by voice ("allow", "always allow", "deny"). "Allow once" lasts until Muse saves the widget again. Allowing on the screen asks for the passcode, unless the device you set is connected; allowing by voice works only when no passcode is needed then.
- You can change what you allowed or refused at any time with "Widget network access" in the settings. You can turn on a host you refused, too.
- When Muse saves a widget again with the same name, your answers carry over for the hosts it still asks for, except "Allow once". When the widget is deleted, the answers are deleted too.

The device stops network traffic in 2 ways. It checks WebView's requests and refuses loads from hosts that are not allowed. It also adds a Content-Security-Policy to the page. This also stops WebSocket, which the request check cannot catch. If the page adds its own CSP, it cannot make the device's CSP any wider. WebRTC passes both, so the device removes it before the page's code runs (also inside iframes that the page makes). It also stops DNS prefetching and Service Worker registration.

If Muse can fetch the data itself, it is simpler for Muse to send `data.json` with `widget.save_data`. No permission is needed.

## Keep the template and the data apart

For something where only the content changes, such as the morning news, keeping the template and the data apart makes updates simple.

1. First, Muse sends the template once as a zip. The page is built to read `data.json` and show it.
2. When the content changes, Muse sends only `data.json` with `widget.save_data`. It must be JSON, up to 256 KiB.

When the data is sent again, the widget on the screen reloads. The data file name is always `data.json`. The page only has to read a file with a fixed name, so whoever makes it does not have to guess.

`widget.save_data` works only for widgets sent as a zip.

## Notes

Short notes that Muse sends with `display.card` show in the same card as widgets. A note goes to the front of the left stack and stays until Muse removes it. It stays even after the device restarts. When there is no other widget to show, the device shows the notes.

## When widgets show

When Muse adds a daily time window (`from`, `to`) to `widget.save`, the widget shows during that time. With `widget.show`, Muse can show a widget right now for a while. You can also show a widget by voice, for example "Hey Muse, show the weather forecast". For this, Muse gives the widget names to call it by (`words`) when it saves it. To add them later, Muse uses `widget.words` ([quick-actions.md](quick-actions.md)). If you want the content made again at a fixed time every day, use [notices](notices.md). The player of the phone's music is built in: `widget.show` with the name `music_player` shows it, in a conversation too. Its buttons work there as well; tap beside them to close it.

## Stack

Widgets on the left are stacked, like the stack on an iPhone. Swipe the card up or down to switch to the next widget. The dots beside the card show which one you are on. After 1 minute without a touch, the stack goes back to the usual widget for that time of day. Tapping the card works the same as before.

## Where widgets are stored

The device stores widgets in `files/widgets/`.

| What Muse sent | How it is stored |
| --- | --- |
| HTML or an image | One file, such as `<name>.html` |
| zip | The unpacked `<name>/` folder |
| Side, size, time window | `<name>.json` |

The device unpacks a zip into a hidden folder (`.incoming-dir-…`) and renames it only after unpacking is done. So if something fails partway, the previous widget stays as it was.

## Code

| File | What it does |
| --- | --- |
| `app/.../widget/WidgetControls.kt` | The saved widgets, and which of them shows now |
| `app/.../widget/WidgetCommands.kt` | The `widget.*` commands. `WidgetForm.kt` checks what `widget.save` asks for, and `WidgetIntake.kt` fetches the files from the VM and saves them |
| `app/.../widget/WidgetStore.kt` | Saving the files and settings. `WidgetZip.kt` unpacks zips |
| `app/.../widget/WidgetGuide.kt` | What Muse reads about making widgets |
| `app/.../widget/WidgetHosts.kt` | Checking hosts, allowing and refusing, CSP |
| `app/.../ui/standby/WidgetPages.kt` | `bind` (showing), `widgetFile` (passes files in the zip to the page) |
| `app/.../ui/standby/WidgetHtml.kt` | What is added to a page before it is shown: the viewport, the CSP, the removal of WebRTC |
| `app/.../ui/standby/WidgetStack.kt` | Which widget shows, and the order of the stack |
| `app/src/test/.../WidgetZipTest.kt` | Tests for unpacking zips |
