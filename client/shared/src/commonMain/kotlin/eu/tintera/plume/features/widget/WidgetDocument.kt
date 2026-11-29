package eu.tintera.plume.features.widget

import eu.tintera.plume.core.telegram.WidgetViewer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Dokument, který WebView widgetu načte: naše hlavička (CSP, výchozí styl, skript
 * `TelegramWidget`) a za ní HTML od bota.
 *
 * - **Síť zavírá CSP** (`default-src 'none'`, obrázky a písma jen `data:`), WebView ji navíc
 *   blokuje samo (Android `blockNetworkLoads`, navigace se ruší na obou platformách). Inline
 *   skripty a `eval` Bot API dovoluje, tak je CSP pouští.
 * - **Hlavička jde PŘED HTML od bota a jeho `<!DOCTYPE>` se odstraní.** Cokoli před doctype
 *   přepne stránku do quirks módu; náš doctype proto stojí první a bot svůj nemá kam dát.
 *   Meta CSP před `<html>` od bota parser umístí do `<head>`, kde platí, a značky `<html>`
 *   a `<head>` od bota se k už otevřeným jen připojí.
 * - **Výchozí styl je před stylem bota**, takže ho bot přebije (okraje, písmo, výběr textu);
 *   proměnné `--tg-*` na kořeni přebít nejde — skript je dává do `style` s `!important`.
 */
internal fun widgetDocument(html: String, init: WidgetInit): String = buildString {
    append("<!DOCTYPE html><meta charset=\"utf-8\">")
    append("<meta http-equiv=\"Content-Security-Policy\" content=\"").append(WIDGET_CSP).append("\">")
    append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">")
    append("<style>").append(baseCss(init.theme.isDark)).append("</style>")
    append("<script>window.__plumeWidgetInit=").append(init.json().jsSafe()).append(";").append(WIDGET_SHIM).append("</script>")
    append(html.replaceFirst(DOCTYPE, ""))
}

/** Co skript `TelegramWidget` ví od začátku. */
internal data class WidgetInit(
    val theme: WidgetTheme,
    val publicData: String?,
    val chatData: String?,
    val chatType: WidgetChatType?,
    val isForward: Boolean,
    val viewer: WidgetViewer?,
    val active: Boolean,
) {
    fun json(): String = buildJsonObject {
        put("colorScheme", theme.colorScheme)
        put("themeParams", theme.paramsJson())
        put("vars", theme.varsJson())
        put("publicData", publicData?.let(::JsonPrimitive) ?: JsonNull)
        put("chatData", chatData?.let(::JsonPrimitive) ?: JsonNull)
        put("chatType", chatType?.value?.let(::JsonPrimitive) ?: JsonNull)
        put("isForward", isForward)
        put("active", active)
        if (viewer == null) {
            put("viewer", JsonNull)
        } else {
            put(
                "viewer",
                buildJsonObject {
                    put("id", viewer.id)
                    viewer.firstName?.let { put("first_name", it) }
                    viewer.lastName?.let { put("last_name", it) }
                    viewer.username?.let { put("username", it) }
                    if (viewer.isPremium) put("is_premium", true)
                },
            )
        }
    }.toString()
}

private val DOCTYPE = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE)

internal const val WIDGET_CSP =
    "default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval'; style-src 'unsafe-inline'; " +
        "img-src data:; font-src data:; media-src 'none'; connect-src 'none'; frame-src 'none'; " +
        "worker-src 'none'; object-src 'none'; form-action 'none'; base-uri 'none'"

/**
 * Výchozí vzhled: bez okrajů, průhledné pozadí (pod widgetem je bublina), písmo a barva textu
 * z proměnných, výběr textu vypnutý (Bot API: zapíná ho až `user-select: text`), nic neroluje.
 */
private fun baseCss(dark: Boolean): String =
    ":root{color-scheme:${if (dark) "dark" else "light"};-webkit-text-size-adjust:100%}" +
        "html,body{margin:0;padding:0;overflow:hidden;background:transparent}" +
        "html{-webkit-user-select:none;user-select:none;-webkit-touch-callout:none;-webkit-tap-highlight-color:transparent}" +
        "body{font-family:system-ui,sans-serif;font-size:var(--tg-text-font-size);" +
        "line-height:var(--tg-text-line-height);color:var(--tg-theme-text-color)}" +
        "a{color:var(--tg-theme-link-color)}"

/**
 * `window.TelegramWidget` podle Bot API 10.4 (profil 1). Zprávy do aplikace jdou jako JSON
 * přes `PlumeWidgetBridge.postMessage` (Android) nebo `webkit.messageHandlers.plumeWidget`
 * (iOS), zpátky voláním `__plumeWidget.receive`.
 *
 * Skript kontroluje jen to, co má podle Bot API vyhodit `TypeError` hned u volání; co smí
 * widget kdy udělat (ťuknutí, dotazy na pozadí), rozhoduje aplikace ([WidgetBridge]) — kód bota
 * běží ve stejné stránce a skript by obešel.
 *
 * Peněženka TON chybí (`wallet: null`). `setResizeAnchor` jde aplikaci (`anchor`), která podle
 * něj drží při změně výšky horní nebo spodní okraj bubliny. Při každém stisku skript ohlásí, co si
 * prvek pod prstem nárokuje podle CSS `touch-action` (`gesture`; Bot API, „Gestures").
 */
internal const val WIDGET_SHIM = """(function(){
'use strict';
var init = window.__plumeWidgetInit || {};
try { delete window.__plumeWidgetInit; } catch (e) {}
var channel = (window.PlumeWidgetBridge && typeof window.PlumeWidgetBridge.postMessage === 'function')
  ? function (s) { window.PlumeWidgetBridge.postMessage(s); }
  : (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.plumeWidget)
    ? function (s) { window.webkit.messageHandlers.plumeWidget.postMessage(s); }
    : function () {};
function post(m) { try { channel(JSON.stringify(m)); } catch (e) {} }
function freeze(o) { return o == null ? null : Object.freeze(o); }
var st = {
  colorScheme: init.colorScheme || 'light',
  themeParams: freeze(init.themeParams || {}),
  vars: init.vars || {},
  publicData: init.publicData == null ? null : init.publicData,
  chatData: init.chatData == null ? null : init.chatData,
  active: init.active !== false
};
var handlers = {};
var TW;
function emit(type) {
  var list = handlers[type];
  if (!list) return;
  list.slice().forEach(function (h) { try { h.call(TW); } catch (e) { setTimeout(function () { throw e; }); } });
}
function applyVars() {
  var s = document.documentElement.style;
  Object.keys(st.vars).forEach(function (k) { s.setProperty(k, st.vars[k], 'important'); });
}
applyVars();
function WidgetRequestError(code) {
  var e = new Error('Widget request failed: ' + code);
  e.name = 'WidgetRequestError';
  e.code = code;
  return e;
}
function networkDisabled() { var e = new Error('Network access is disabled in widgets'); e.name = 'NetworkDisabledError'; return e; }
function blocked() { throw networkDisabled(); }
['fetch', 'XMLHttpRequest', 'WebSocket', 'EventSource', 'RTCPeerConnection', 'Worker', 'SharedWorker', 'BroadcastChannel', 'importScripts']
  .forEach(function (name) { try { Object.defineProperty(window, name, { value: blocked, writable: false, configurable: false }); } catch (e) {} });
try { if (navigator.sendBeacon) Object.defineProperty(navigator, 'sendBeacon', { value: blocked }); } catch (e) {}
window.alert = function () {};
window.print = function () {};
window.confirm = function () { return false; };
window.prompt = function () { return null; };
var pending = {};
var nextId = 1;
var busy = false;
function utf8Length(s) { return new TextEncoder().encode(s).length; }
function checkLink(url) {
  if (typeof url !== 'string' || url.length > 256 || url.indexOf('https://') !== 0) throw new TypeError('Invalid URL');
  var authority = url.slice(8).split(/[\/?#]/)[0];
  if (!authority || authority.indexOf('@') >= 0) throw new TypeError('Invalid URL');
  var host = authority.split(':')[0].toLowerCase().replace(/\.$/, '');
  if (host === 't.me' || host === 'telegram.me' || host === 'telegram.dog') throw new TypeError('Use openTelegramLink for Telegram links');
}
function checkStyle(value, allowed) { if (allowed.indexOf(value) < 0) throw new TypeError('Unknown value: ' + value); }
var haptic = {
  impactOccurred: function (style) { checkStyle(style, ['light', 'medium', 'heavy', 'rigid', 'soft']); post({ t: 'haptic', kind: 'impact', style: style }); return haptic; },
  notificationOccurred: function (type) { checkStyle(type, ['error', 'success', 'warning']); post({ t: 'haptic', kind: 'notification', style: type }); return haptic; },
  selectionChanged: function () { post({ t: 'haptic', kind: 'selection' }); return haptic; }
};
Object.freeze(haptic);
var inset = Object.freeze({ top: 0, right: 0, bottom: 0, left: 0, cornerRight: 0, cornerLeft: 0 });
var viewer = freeze(init.viewer || null);
var readySent = false;
TW = {
  profile: 1,
  isProfileAtLeast: function (n) { return 1 >= n; },
  isPreview: false,
  isForward: !!init.isForward,
  chatType: init.chatType || null,
  viewer: viewer,
  wallet: null,
  contentSafeAreaInset: inset,
  HapticFeedback: haptic,
  watchPublicData: function () { post({ t: 'watch', on: true }); },
  unwatchPublicData: function () { post({ t: 'watch', on: false }); },
  request: function (data, options) {
    if (typeof data !== 'string') return Promise.reject(new TypeError('data must be a string'));
    var length = utf8Length(data);
    if (length < 1 || length > 64) return Promise.reject(new TypeError('data must be 1-64 bytes'));
    if (busy) return Promise.reject(WidgetRequestError('BUSY'));
    var id = nextId++;
    busy = true;
    return new Promise(function (resolve, reject) {
      pending[id] = { resolve: resolve, reject: reject };
      post({ t: 'request', id: id, data: data, wallet: !!(options && options.wallet) });
    });
  },
  copyText: function (value) {
    if (typeof value !== 'string' || value.length < 1 || value.length > 256) throw new TypeError('text must be 1-256 characters');
    post({ t: 'copy', text: value });
  },
  openLink: function (url) { checkLink(url); post({ t: 'link', url: url }); },
  openTelegramLink: function (url) {
    if (typeof url !== 'string' || url.length > 256 || url.indexOf('https://t.me/') !== 0) throw new TypeError('Invalid Telegram URL');
    post({ t: 'tglink', url: url });
  },
  setResizeAnchor: function (anchor) {
    if (anchor !== 'top' && anchor !== 'bottom') throw new TypeError('anchor must be top or bottom');
    post({ t: 'anchor', bottom: anchor === 'bottom' });
  },
  ready: function () { if (!readySent) { readySent = true; post({ t: 'ready' }); } },
  onEvent: function (type, handler) {
    if (typeof handler !== 'function') return;
    var list = handlers[type] || (handlers[type] = []);
    if (list.length < 16 && list.indexOf(handler) < 0) list.push(handler);
  },
  offEvent: function (type, handler) {
    var list = handlers[type];
    if (list) { var i = list.indexOf(handler); if (i >= 0) list.splice(i, 1); }
  },
  onTheme: function (callback) { TW.onEvent('themeChanged', callback); }
};
Object.defineProperties(TW, {
  colorScheme: { get: function () { return st.colorScheme; }, enumerable: true },
  theme: { get: function () { return st.colorScheme; } },
  themeParams: { get: function () { return st.themeParams; }, enumerable: true },
  isActive: { get: function () { return st.active; }, enumerable: true },
  publicData: { get: function () { return st.publicData; }, enumerable: true },
  chatData: { get: function () { return st.chatData; }, enumerable: true }
});
Object.freeze(TW);
Object.defineProperty(window, 'TelegramWidget', { value: TW, writable: false, configurable: false });
window.open = function (url) { try { TW.openLink(String(url)); } catch (e) {} return null; };
try {
  Object.defineProperty(document, 'hidden', { get: function () { return !st.active; } });
  Object.defineProperty(document, 'visibilityState', { get: function () { return st.active ? 'visible' : 'hidden'; } });
} catch (e) {}
function receive(m) {
  if (!m || typeof m !== 'object') return;
  var p;
  switch (m.t) {
    case 'answer':
      p = pending[m.id]; delete pending[m.id]; busy = false;
      if (p) p.resolve(Object.freeze({ result: m.result == null ? null : m.result }));
      break;
    case 'error':
      p = pending[m.id]; delete pending[m.id]; busy = false;
      if (p) p.reject(WidgetRequestError(m.code));
      break;
    case 'state':
      var pub = m.publicData == null ? null : m.publicData;
      var chat = m.chatData == null ? null : m.chatData;
      if (pub !== st.publicData) { st.publicData = pub; emit('publicDataChanged'); }
      if (chat !== st.chatData) { st.chatData = chat; emit('chatDataChanged'); }
      break;
    case 'theme':
      st.colorScheme = m.colorScheme;
      st.themeParams = freeze(m.themeParams || {});
      st.vars = m.vars || {};
      applyVars();
      emit('themeChanged');
      break;
    case 'hold':
      hold();
      break;
    case 'active':
      if (st.active !== !!m.v) {
        st.active = !!m.v;
        emit(st.active ? 'activated' : 'deactivated');
        try { document.dispatchEvent(new Event('visibilitychange')); } catch (e) {}
      }
      break;
  }
}
Object.defineProperty(window, '__plumeWidget', { value: Object.freeze({ receive: receive }), writable: false, configurable: false });
function claimOf(el) {
  for (var n = el; n && n.nodeType === 1; n = n.parentElement) {
    var ta = '';
    try { ta = getComputedStyle(n).touchAction || ''; } catch (e) {}
    if (ta && ta !== 'auto' && ta !== 'manipulation') {
      if (ta.indexOf('none') >= 0) return { h: true, hold: true };
      if (ta.indexOf('pan-y') >= 0 && ta.indexOf('pan-x') < 0) return { h: true, hold: false };
      return { h: false, hold: false };
    }
  }
  return { h: false, hold: false };
}
var holdX = 0, holdY = 0;
document.addEventListener('pointerdown', function (e) {
  holdX = e.clientX; holdY = e.clientY;
  var c = claimOf(e.target);
  post({ t: 'gesture', h: c.h, hold: c.hold });
}, { capture: true, passive: true });
// Podržení prvku s `touch-action: none` hlásí aplikace (WebView ho sám nevydá, jeho podržení je
// vypnuté kvůli nabídce nad zprávou); skript ho doručí jako `contextmenu` na místo stisku.
function hold() {
  var el = document.elementFromPoint(holdX, holdY);
  if (!el || !claimOf(el).hold) return;
  try { el.dispatchEvent(new MouseEvent('contextmenu', { bubbles: true, cancelable: true, clientX: holdX, clientY: holdY })); } catch (e) {}
}
var claimTimer = 0;
function scanClaims() {
  claimTimer = 0;
  var out = [];
  var all = document.body ? document.body.getElementsByTagName('*') : [];
  for (var i = 0; i < all.length && out.length < 64; i++) {
    var el = all[i], ta = '';
    try { ta = getComputedStyle(el).touchAction || ''; } catch (e) {}
    if (!ta || ta === 'auto' || ta === 'manipulation') continue;
    var c = ta.indexOf('none') >= 0 ? 3 : (ta.indexOf('pan-y') >= 0 && ta.indexOf('pan-x') < 0 ? 1 : 0);
    var r = el.getBoundingClientRect();
    if (r.width <= 0 || r.height <= 0) continue;
    var depth = 0;
    for (var n = el; n; n = n.parentElement) depth++;
    out.push([Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height), c, depth]);
  }
  post({ t: 'claims', r: out });
}
function scheduleClaims() { if (!claimTimer) claimTimer = setTimeout(scanClaims, 50); }
try { new MutationObserver(scheduleClaims).observe(document.documentElement, { attributes: true, childList: true, subtree: true }); } catch (e) {}
var lastHeight = -1;
function measure() {
  var root = document.documentElement;
  var h = Math.ceil(root.getBoundingClientRect().height);
  if (h !== lastHeight) { lastHeight = h; post({ t: 'size', h: h }); }
  scheduleClaims();
}
function observe() {
  measure();
  try { new ResizeObserver(measure).observe(document.documentElement); } catch (e) {}
  if (document.body) { try { new ResizeObserver(measure).observe(document.body); } catch (e) {} }
}
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', observe); else observe();
window.addEventListener('load', measure);
post({ t: 'boot' });
})();"""
