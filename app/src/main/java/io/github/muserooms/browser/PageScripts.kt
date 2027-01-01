package io.github.muserooms.browser

import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONObject
import org.json.JSONTokener

/** The small scripts that read and work the page shown; each element Muse may use gets a number when the page is read. */
internal object PageScripts {
    /**
     * Whether a field holds a password, a PIN or a one-time code, also one shown as plain text by the page's "show" button: then only
     * its name or its words tell. Short words count by themselves only: "pass" is one, "passenger", "compass" and "shipping" are not.
     */
    const val SECRET = "var secret=function(e){if(!/^(input|textarea)$/i.test(e.tagName))return false;var a=function(n){return e.getAttribute(n)||'';};" +
        "if((e.type||'').toLowerCase()==='password'||/password|one-time-code/i.test(a('autocomplete')))return true;" +
        "var n=[a('name'),a('id'),a('aria-label'),a('placeholder')].join(' ');" +
        "return /passw|passcode|passphrase|pwd|パスワード|暗証番号|密码|密碼/i.test(n)||" +
        "/(^|[^a-z])(pass|pw|pin|otp)([^a-z]|$)/i.test(n.replace(/([a-z])([A-Z])/g,'$1 $2'));};"

    /** A JavaScript string literal for [s]. */
    fun jsString(s: String): String = JSONObject.quote(s)

    /**
     * Reads the page: address, title, scroll position, its text from [from] (at most [max]
     * characters) and the elements that can be used, numbered (data-em-id), those on screen first.
     */
    fun read(from: Int, max: Int): String = """
(function(){
  $SECRET
  var vis=function(e){var r=e.getBoundingClientRect();var s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';};
  var label=function(e){var t=(e.getAttribute('aria-label')||e.innerText||(secret(e)?'':e.value)||e.placeholder||e.title||e.alt||e.name||'').replace(/\s+/g,' ').trim();if(!t){var i=e.querySelector&&e.querySelector('img[alt]');if(i)t=i.alt;}return t.slice(0,80);};
  var dec=function(u){try{return decodeURI(u);}catch(x){return u;}};
  document.querySelectorAll('[data-em-id]').forEach(function(e){e.removeAttribute('data-em-id');});
  var all=Array.prototype.slice.call(document.querySelectorAll('a[href],button,input:not([type=hidden]),textarea,select,[role=button],[role=link],[role=tab],[role=menuitem],[onclick],[contenteditable=true]')).filter(vis);
  var h=innerHeight;var on=function(e){var r=e.getBoundingClientRect();return r.bottom>0&&r.top<h;};
  all.sort(function(a,b){return (on(b)?1:0)-(on(a)?1:0);});
  var items=[];
  for(var i=0;i<all.length&&items.length<80;i++){var e=all[i];var tag=e.tagName.toLowerCase();var type=(e.type||'').toLowerCase();
    var it={id:items.length+1,tag:tag,label:label(e),on_screen:on(e)};
    if(tag==='input'||tag==='textarea'||tag==='select'){it.type=type||tag;if(secret(e)){it.type='password';}else it.value=String(e.value||'').slice(0,80);}
    if(tag==='a')it.href=dec(String(e.href||'')).slice(0,160);
    if(!it.label&&!it.href&&!it.type)continue;
    e.setAttribute('data-em-id',String(it.id));items.push(it);}
  var text=(document.body?document.body.innerText:'').replace(/\n\s*\n+/g,'\n').trim();
  return JSON.stringify({url:dec(location.href),title:document.title,scroll:{y:Math.round(scrollY),height:Math.round(document.documentElement.scrollHeight),view:h},
    text:text.slice($from,$from+$max),text_from:$from,text_length:text.length,items:items});
})()"""

    /** Clicks element [id] from the last read. */
    fun click(id: Int): String = """
(function(){var e=document.querySelector('[data-em-id="$id"]');if(!e)return JSON.stringify({error:'gone'});
  e.scrollIntoView({block:'center'});if(e.focus)e.focus();e.click();return JSON.stringify({clicked:true});})()"""

    /** Types [text] into element [id] (never a password field), then submits it if [submit]. */
    fun type(id: Int, text: String, submit: Boolean): String = """
(function(){$SECRET var e=document.querySelector('[data-em-id="$id"]');if(!e)return JSON.stringify({error:'gone'});
  if(secret(e))return JSON.stringify({error:'password'});
  e.scrollIntoView({block:'center'});e.focus();var v=${jsString(text)};
  if(e.isContentEditable){e.textContent=v;}else{var p=e.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:e.tagName==='SELECT'?HTMLSelectElement.prototype:HTMLInputElement.prototype;
    Object.getOwnPropertyDescriptor(p,'value').set.call(e,v);}
  e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));
  if($submit){var k={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true};e.dispatchEvent(new KeyboardEvent('keydown',k));e.dispatchEvent(new KeyboardEvent('keyup',k));
    if(e.form){if(e.form.requestSubmit)e.form.requestSubmit();else e.form.submit();}}
  return JSON.stringify({typed:true});})()"""

    /** Scrolls the page: down or up by most of a screen, or to the top or bottom. */
    fun scroll(direction: String): String {
        val js = when (direction) {
            "down" -> "scrollBy(0,innerHeight*0.8)"
            "up" -> "scrollBy(0,-innerHeight*0.8)"
            "top" -> "scrollTo(0,0)"
            "bottom" -> "scrollTo(0,document.documentElement.scrollHeight)"
            else -> throw CommandFailure("invalid_params", "direction is down, up, top or bottom")
        }
        return "(function(){$js;return JSON.stringify({y:Math.round(scrollY),height:Math.round(document.documentElement.scrollHeight)});})()"
    }

    /** The page's answer as an object: evaluateJavascript returns the JSON string quoted once more. */
    fun answer(raw: String): JSONObject {
        val inner = runCatching { JSONTokener(raw).nextValue() }.getOrNull() as? String
            ?: throw CommandFailure("unavailable", "The page did not answer")
        return JSONObject(inner)
    }
}
