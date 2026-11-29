package eu.tintera.plume.core.webview

import kotlin.math.abs
import android.view.ViewConfiguration
import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

/**
 * Android `WebView` widgetu.
 *
 * - **Síť**: `blockNetworkLoads` a každý požadavek, který přesto projde, dostane prázdnou
 *   odpověď 403 (`shouldInterceptRequest`); obrázky `data:` WebView nečte přes síť.
 * - **Navigace žádná** (`shouldOverrideUrlLoading` vždy `true`); ťuknutí na webový odkaz jde
 *   do `onLink`, kotvy `#id` v témže dokumentu sem nechodí vůbec.
 * - **Most jen pro origin widgetu** (`addWebMessageListener` s pravidlem na [origin]). Starší
 *   WebView bez posluchače dostane `addJavascriptInterface`: tam by most viděl i vložený rámec,
 *   jenže rámce widget mít nesmí (CSP `frame-src 'none'`) a pravidla stejně hlídá aplikace.
 * - **`prefers-color-scheme` podle [dark]**: od Androidu 13 (target 33+) ho WebView bere
 *   z `isLightTheme` motivu kontextu, proto `ContextThemeWrapper`. Algoritmické ztmavení je
 *   vypnuté — widget má barvy od nás.
 * - **Dotyky**: `GestureDetector` hlásí ťuknutí a podržení a nic nespotřebuje, takže stránka
 *   dostane všechny události; vlastní podržení WebView (výběr textu, nabídka) je vypnuté.
 * - **Vodorovný tah podle `touch-action`** ([WidgetGestureClaims]): první pohyb přes práh
 *   dotyku rozhodne za celý stisk. Do strany na nárokovaném prvku (mimo pruh u začátku) → rodič
 *   tah nedostane (`requestDisallowInterceptTouchEvent`), takže se nespustí odpověď tahem ani
 *   posun konverzace; jinak tah jde chatu jako dřív.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility", "JavascriptInterface")
@Composable
actual fun WidgetWebView(
    document: String,
    origin: String,
    dark: Boolean,
    active: Boolean,
    controller: WebAppViewController,
    onMessage: (String) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onLink: (String) -> Unit,
    claims: WidgetGestureClaims,
    modifier: Modifier,
) {
    val currentMessage by rememberUpdatedState(onMessage)
    val currentTap by rememberUpdatedState(onTap)
    val currentLongPress by rememberUpdatedState(onLongPress)
    val currentLink by rememberUpdatedState(onLink)
    key(document, origin, dark) {
        AndroidView(
            factory = { context ->
                val main = Handler(Looper.getMainLooper())
                val themed = ContextThemeWrapper(
                    context,
                    if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light,
                )
                WebView(themed).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isHapticFeedbackEnabled = false
                    with(settings) {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        blockNetworkLoads = true
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        mediaPlaybackRequiresUserGesture = true
                        setGeolocationEnabled(false)
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        textZoom = 100
                    }
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                        WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false)
                    }
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                        WebViewCompat.addWebMessageListener(this, BRIDGE_OBJECT, setOf(origin)) { _, message, _, isMainFrame, _ ->
                            val data = message.data
                            if (isMainFrame && data != null) currentMessage(data)
                        }
                    } else {
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun postMessage(data: String) {
                                    main.post { currentMessage(data) }
                                }
                            },
                            BRIDGE_OBJECT,
                        )
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url.toString()
                            if (request.isForMainFrame && request.hasGesture() && request.url.scheme == "https") {
                                main.post { currentLink(target) }
                            }
                            return true
                        }

                        // Hlavní rámec je sám dokument widgetu (`loadDataWithBaseURL` ho načítá jako
                        // požadavek na `data:`) — ten projít musí; jinam ho nepustí `shouldOverrideUrlLoading`.
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                            if (request.isForMainFrame) {
                                null
                            } else {
                                WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                            }
                    }
                    val gestures = GestureDetector(
                        context,
                        object : GestureDetector.SimpleOnGestureListener() {
                            override fun onSingleTapUp(e: MotionEvent): Boolean {
                                currentTap()
                                return false
                            }

                            override fun onLongPress(e: MotionEvent) {
                                currentLongPress()
                            }
                        },
                    )
                    val slop = ViewConfiguration.get(context).scaledTouchSlop
                    val edge = WIDGET_LEADING_EDGE_DP * resources.displayMetrics.density
                    var downX = 0f
                    var downY = 0f
                    var decided = false
                    setOnTouchListener { view, event ->
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = event.x
                                downY = event.y
                                decided = false
                                claims.reset()
                                val density = resources.displayMetrics.density
                                claims.claimAt(event.x / density, event.y / density)
                                claims.leadingEdge = if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
                                    event.x > view.width - edge
                                } else {
                                    event.x < edge
                                }
                            }
                            MotionEvent.ACTION_MOVE -> if (!decided) {
                                val dx = event.x - downX
                                val dy = event.y - downY
                                if (dx * dx + dy * dy > slop * slop) {
                                    decided = true
                                    // Do strany na nárokovaném prvku: celý stisk patří widgetu.
                                    if (abs(dx) > abs(dy) && claims.horizontal && !claims.leadingEdge) {
                                        view.parent?.requestDisallowInterceptTouchEvent(true)
                                    }
                                }
                            }
                        }
                        gestures.onTouchEvent(event)
                        false
                    }
                    // Vlastní podržení WebView (výběr, nabídka odkazu) by se pralo s nabídkou zprávy.
                    setOnLongClickListener { true }
                    controller.evaluate = { script -> evaluateJavascript(script, null) }
                    loadDataWithBaseURL("$origin/", document, "text/html", "utf-8", null)
                }
            },
            update = { view -> if (active) view.onResume() else view.onPause() },
            onRelease = { view ->
                controller.evaluate = null
                view.destroy()
            },
            modifier = modifier,
        )
    }
}

actual val widgetWebViewAvailable: Boolean = true

private const val BRIDGE_OBJECT = "PlumeWidgetBridge"
