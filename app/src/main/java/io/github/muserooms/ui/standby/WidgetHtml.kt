package io.github.muserooms.ui.standby

import io.github.muserooms.widget.WidgetHosts
import java.io.File

/** Widget pages live under this made-up domain, one host per widget; it never reaches the network. */
internal const val WIDGET_DOMAIN = "widget.local"

/**
 * Removes WebRTC from a widget page before its code runs, and from every frame it makes:
 * adding nodes, or reaching into a frame, runs the same script inside each new frame first.
 */
internal const val NO_WEBRTC_JS = """(function f(){
var names=['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel','RTCIceCandidate','RTCSessionDescription','RTCRtpSender','RTCRtpReceiver','RTCRtpTransceiver','RTCDtlsTransport','RTCIceTransport','RTCSctpTransport','RTCCertificate','RTCDTMFSender','RTCPeerConnectionIceEvent','RTCTrackEvent','RTCDataChannelEvent'];
names.forEach(function(n){try{Object.defineProperty(window,n,{value:undefined,writable:false,configurable:false})}catch(e){}});
if(window.__noRtc)return;
Object.defineProperty(window,'__noRtc',{value:1});
var src='('+f+')()';
function fix(w){try{if(w&&!w.__noRtc)w.eval(src)}catch(e){}}
function sweep(){var l=document.querySelectorAll('iframe,frame,object,embed');for(var i=0;i<l.length;i++)fix(l[i].contentWindow);for(var j=0;j<window.length;j++)fix(window[j])}
function wrap(o,k){var d=o&&Object.getOwnPropertyDescriptor(o,k);if(!d)return;
if(typeof d.value=='function'){var fn=d.value;o[k]=function(){var r=fn.apply(this,arguments);sweep();return r}}
else if(d.set){Object.defineProperty(o,k,{get:d.get,set:function(v){d.set.call(this,v);sweep()},configurable:true})}}
[[Node.prototype,['appendChild','insertBefore','replaceChild']],
[Element.prototype,['append','prepend','after','before','replaceWith','replaceChildren','insertAdjacentElement','insertAdjacentHTML','innerHTML','outerHTML','setHTMLUnsafe']],
[Document.prototype,['write','writeln','append','prepend','replaceChildren']],
[DocumentFragment.prototype,['append','prepend','replaceChildren']],
[window.ShadowRoot&&ShadowRoot.prototype,['innerHTML','setHTMLUnsafe']]].forEach(function(p){p[1].forEach(function(k){wrap(p[0],k)})});
[window.HTMLIFrameElement,window.HTMLFrameElement,window.HTMLObjectElement].forEach(function(C){if(!C)return;
['contentWindow','contentDocument'].forEach(function(k){var d=Object.getOwnPropertyDescriptor(C.prototype,k);if(!d||!d.get)return;
Object.defineProperty(C.prototype,k,{get:function(){var v=d.get.call(this);fix(k=='contentWindow'?v:(v&&v.defaultView));return v},configurable:true})})});
new MutationObserver(sweep).observe(document,{childList:true,subtree:true});
})();"""

/** A widget's own host under [WIDGET_DOMAIN]: names may hold "_", which a host may not. */
internal fun widgetHost(name: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(name.toByteArray())
    return "w" + digest.take(8).joinToString("") { "%02x".format(it) } + ".$WIDGET_DOMAIN"
}

/** The file of a zip widget at [path], or null when it is missing or climbs out of the folder. */
internal fun widgetFileAt(root: File, path: String?): File? {
    val base = root.canonicalFile
    val rel = (path ?: "/").trimStart('/').ifEmpty { "index.html" }
    val f = File(base, rel).canonicalFile
    return f.takeIf { it.path.startsWith(base.path + File.separator) && it.isFile }
}

/**
 * Sets a viewport of the widget's width in CSS px ([paneW]), after the doctype (before it would put
 * the page in quirks mode), in place of any the page has. The height follows from the
 * card's shape: 448x280 or 448x360 on a 960x480 screen, as the guide tells Muse.
 */
internal fun withViewport(raw: String, paneW: Int, allowed: Set<String> = emptySet()): String {
    // The page's own viewport (often width=device-width) would undo the card size.
    val html = raw.replace(Regex("<meta[^>]*name\\s*=\\s*[\"']?viewport[^>]*>", RegexOption.IGNORE_CASE), "")
    // The policy limits the page to its own files and the allowed hosts, WebSocket included. A
    // policy the page adds itself can only narrow this one.
    // DNS prefetch would look up hosts the policy does not cover. The script removes WebRTC where
    // the WebView cannot add it before the page (an older WebView).
    val meta = "<meta name=\"viewport\" content=\"width=$paneW, user-scalable=no\">" +
        "<meta http-equiv=\"Content-Security-Policy\" content=\"${WidgetHosts.csp(allowed)}\">" +
        "<meta http-equiv=\"x-dns-prefetch-control\" content=\"off\">" +
        "<script>$NO_WEBRTC_JS</script>"
    val doctype = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE).find(html)
    return if (doctype != null) html.substring(0, doctype.range.last + 1) + meta + html.substring(doctype.range.last + 1)
    else meta + html
}
