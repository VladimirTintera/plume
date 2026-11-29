package eu.tintera.plume.core.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.net.toUri
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.WebProxyCarrierHandle
import eu.tintera.plume.core.telegram.WebProxyCarrierHost
import eu.tintera.plume.core.telegram.WebProxyCarrierSpec
import eu.tintera.plume.core.telegram.WebProxyError
import eu.tintera.plume.core.telegram.WebProxyMessage
import java.io.ByteArrayInputStream

/**
 * Nosiče webové proxy na Androidu: každý je skrytý `WebView` (nepřipojený k oknu) s přenosovou
 * stránkou a objektem mostu z `WebViewCompat.addWebMessageListener`. Ten má přesně tvar, jaký
 * TDLib chce (`postMessage` a `onmessage` s `{data}`), vkládá se jen do dokumentů s povoleným
 * originem a binární zprávy nese jako `ArrayBuffer` — přenosová stránka Telegramu s ním počítá
 * (adresa nese `#android=…`, „injected-bridge" režim).
 *
 * - **Adresa nosiče do logu nesmí** (nese oprávnění k proxy); loguje se jen origin a id.
 * - **Stránka smí jen na origin a pod prefix cesty**: navigace jinam = zakázaná navigace
 *   (`LoadFailed`), požadavky mimo prefix dostanou 403 (`shouldInterceptRequest`).
 * - **Zprávy jen z horního dokumentu** (`isMainFrame`). Objekt mostu by posluchač vložil i do
 *   rámce téhož originu; zprávy odtud se zahodí a data jdou jen hornímu dokumentu.
 * - Všechno s WebView běží na hlavním vlákně; [open] a handle si tam přepnou samy.
 */
class AndroidWebProxyCarrierHost(private val context: Context) : WebProxyCarrierHost {

    private val logger = Logger.withTag("WebProxy")
    private val main = Handler(Looper.getMainLooper())

    override val supported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_ARRAY_BUFFER)

    override fun open(
        spec: WebProxyCarrierSpec,
        onMessage: (WebProxyMessage) -> Unit,
        onError: (WebProxyError) -> Unit,
    ): WebProxyCarrierHandle? {
        if (!supported) return null
        val carrier = Carrier(spec, onMessage, onError)
        main.post { carrier.start() }
        return carrier
    }

    private inner class Carrier(
        private val spec: WebProxyCarrierSpec,
        private val onMessage: (WebProxyMessage) -> Unit,
        private val onError: (WebProxyError) -> Unit,
    ) : WebProxyCarrierHandle {
        private var webView: WebView? = null

        /** Odpověď hornímu dokumentu; známá až po první zprávě stránky. */
        private var reply: JavaScriptReplyProxy? = null

        /** Data od TDLib, která přišla dřív, než stránka promluvila (než je komu doručit). */
        private val pending = ArrayDeque<ByteArray>()

        private var closed = false
        private val origin: Uri = spec.origin.toUri()

        @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
        fun start() {
            if (closed) return
            val view = try {
                WebView(context.applicationContext)
            } catch (e: Exception) {
                // WebView chybí nebo se aktualizuje (výjimka z továrny) — platforma ho teď neumí.
                logger.w(e) { "Nosič ${spec.id}: WebView nejde vytvořit." }
                fail(WebProxyError.Unsupported)
                return
            }
            webView = view
            view.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = true
                setGeolocationEnabled(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            WebViewCompat.addWebMessageListener(view, spec.bridgeObjectName, setOf(spec.origin)) { _, message, sourceOrigin, isMainFrame, replyProxy ->
                if (closed || !isMainFrame || sourceOrigin.toString().trimEnd('/') != spec.origin.trimEnd('/')) return@addWebMessageListener
                reply = replyProxy
                flush()
                when (message.type) {
                    WebMessageCompat.TYPE_ARRAY_BUFFER -> onMessage(WebProxyMessage.Binary(message.arrayBuffer))
                    else -> message.data?.let { onMessage(WebProxyMessage.Text(it)) }
                }
            }
            view.webViewClient = CarrierClient()

            logger.i { "Nosič ${spec.id}: nahrávám stránku z ${spec.origin}." }
            view.loadUrl(spec.url)
        }

        override fun deliver(data: ByteArray) {
            main.post {
                if (closed) return@post
                pending.addLast(data)
                flush()
            }
        }

        @SuppressLint("RequiresFeature")
        private fun flush() {
            val target = reply ?: return
            try {
                while (pending.isNotEmpty()) target.postMessage(pending.removeFirst())
            } catch (e: Exception) {
                logger.w(e) { "Nosič ${spec.id}: data stránce nejde předat." }
                fail(WebProxyError.Terminated)
            }
        }

        override fun close(graceful: Boolean) {
            main.post {
                if (closed) return@post
                closed = true
                val target = reply
                if (graceful && target != null) {
                    runCatching { target.postMessage(CLOSE_MESSAGE) }
                    main.postDelayed({ destroy() }, CLOSE_DELAY_MS)
                } else {
                    destroy()
                }
            }
        }

        /** Chyba z platformy: nahlásit TDLib a WebView zahodit (nosič je mrtvý). */
        private fun fail(error: WebProxyError) {
            if (closed) return
            closed = true
            destroy()
            onError(error)
        }

        private fun destroy() {
            val view = webView ?: return
            webView = null
            reply = null
            pending.clear()
            runCatching {
                WebViewCompat.removeWebMessageListener(view, spec.bridgeObjectName)
                view.stopLoading()
                view.destroy()
            }
        }

        private fun allowed(uri: Uri): Boolean =
            uri.scheme == origin.scheme && uri.host.equals(origin.host, ignoreCase = true) &&
                uri.effectivePort() == origin.effectivePort() && (uri.path ?: "/").startsWith(spec.pathPrefix)

        private inner class CarrierClient : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return !allowed(request.url)
                if (allowed(request.url)) return false
                fail(WebProxyError.LoadFailed("forbidden navigation to another origin"))
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                // Přesměrování serverem shouldOverrideUrlLoading nemusí ukázat; hlídá se i tady.
                if (url != null && !allowed(url.toUri())) fail(WebProxyError.LoadFailed("forbidden navigation to another origin"))
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (allowed(request.url)) return null
                return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) fail(WebProxyError.LoadFailed("network error ${error.errorCode}: ${error.description}"))
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (request.isForMainFrame) fail(WebProxyError.LoadFailed("HTTP ${errorResponse.statusCode}"))
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                fail(WebProxyError.LoadFailed("TLS error ${error.primaryError}"))
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                logger.w { "Nosič ${spec.id}: proces WebView skončil (pád: ${detail.didCrash()})." }
                // WebView po ztrátě procesu nejde použít; zahodit ho musíme my, jinak by spadla aplikace.
                fail(WebProxyError.Terminated)
                return true
            }
        }
    }

    /** Port i bez zápisu v adrese: `https://host` a `https://host:443` je týž origin. */
    private fun Uri.effectivePort(): Int = port.takeIf { it != -1 } ?: if (scheme == "https") 443 else 80

    private companion object {

        /** Stránka tím ukončí relaci přenosu (dokumentace `updateWebProxyCarrierClosed`). */
        const val CLOSE_MESSAGE = """{"t":"close"}"""

        /** Po `{"t":"close"}` WebView zanikne „shortly after, for example, in 200 milliseconds". */
        const val CLOSE_DELAY_MS = 200L
    }
}
