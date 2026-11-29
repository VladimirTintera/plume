package eu.tintera.plume.core.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURL
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UILongPressGestureRecognizer
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIUserInterfaceStyle
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeLinkActivated
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject

/**
 * iOS `WKWebView` widgetu.
 *
 * - **Síť zavírá CSP v dokumentu**; delegát navigace pustí jen načtení dokumentu a kotvy
 *   v něm, ťuknutí na webový odkaz jde do `onLink`, všechno ostatní zruší.
 * - **Most jen z hlavního rámce** (`WKScriptMessage.frameInfo.mainFrame`); rámce widget nemá.
 * - **`prefers-color-scheme` řídí `overrideUserInterfaceStyle`** podle [dark].
 * - **Ťuknutí a podržení hlásí gesture recognizery** se souběžným rozpoznáváním — stránka
 *   dotyky dostane dál (`cancelsTouchesInView = false`).
 *
 * Uspání mimo popředí iOS u WebView nemá; stránka se to dozví událostí `deactivated`.
 * Jen přeložené, za běhu neověřené.
 */
@OptIn(ExperimentalForeignApi::class)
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
    val base = "$origin/"
    val handler = remember {
        object : NSObject(), WKScriptMessageHandlerProtocol {
            override fun userContentController(userContentController: WKUserContentController, didReceiveScriptMessage: WKScriptMessage) {
                if (!didReceiveScriptMessage.frameInfo.mainFrame) return
                (didReceiveScriptMessage.body as? String)?.let { currentMessage(it) }
            }
        }
    }
    val navigation = remember(base) {
        object : NSObject(), WKNavigationDelegateProtocol {
            override fun webView(
                webView: WKWebView,
                decidePolicyForNavigationAction: WKNavigationAction,
                decisionHandler: (WKNavigationActionPolicy) -> Unit,
            ) {
                val url = decidePolicyForNavigationAction.request.URL
                val target = url?.absoluteString.orEmpty()
                val sameDocument = target.substringBefore('#') == base
                val allow = when {
                    decidePolicyForNavigationAction.navigationType == WKNavigationTypeLinkActivated && !sameDocument -> {
                        if (url?.scheme?.lowercase() == "https") currentLink(target)
                        false
                    }
                    else -> sameDocument
                }
                decisionHandler(
                    if (allow) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel,
                )
            }
        }
    }
    val gestures = remember { WidgetGestures({ currentTap() }, { currentLongPress() }) }
    key(document, origin, dark) {
        UIKitView(
            factory = {
                val configuration = WKWebViewConfiguration().apply {
                    userContentController.addScriptMessageHandler(handler, name = HANDLER)
                    preferences.javaScriptCanOpenWindowsAutomatically = false
                }
                WKWebView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), configuration = configuration).apply {
                    setOpaque(false)
                    setBackgroundColor(UIColor.clearColor)
                    scrollView.setBackgroundColor(UIColor.clearColor)
                    scrollView.scrollEnabled = false
                    scrollView.bounces = false
                    overrideUserInterfaceStyle =
                        if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
                    navigationDelegate = navigation
                    gestures.attach(this)
                    controller.evaluate = { script -> evaluateJavaScript(script, completionHandler = null) }
                    loadHTMLString(document, baseURL = NSURL.URLWithString(base))
                }
            },
            onRelease = { webView ->
                controller.evaluate = null
                webView.navigationDelegate = null
                webView.configuration.userContentController.removeScriptMessageHandlerForName(HANDLER)
                webView.stopLoading()
            },
            modifier = modifier,
        )
    }
}

actual val widgetWebViewAvailable: Boolean = true

/** Ťuknutí a podržení na WebView; rozpoznává souběžně s gesty stránky a nic jí nebere. */
@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
private class WidgetGestures(
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
) : NSObject(), UIGestureRecognizerDelegateProtocol {

    fun attach(view: WKWebView) {
        val tap = UITapGestureRecognizer(target = this, action = NSSelectorFromString("tapped:"))
        tap.cancelsTouchesInView = false
        tap.delegate = this
        view.addGestureRecognizer(tap)
        val hold = UILongPressGestureRecognizer(target = this, action = NSSelectorFromString("held:"))
        hold.cancelsTouchesInView = false
        hold.delegate = this
        view.addGestureRecognizer(hold)
    }

    @ObjCAction
    fun tapped(recognizer: UITapGestureRecognizer) {
        if (recognizer.state == UIGestureRecognizerStateEnded) onTap()
    }

    @ObjCAction
    fun held(recognizer: UILongPressGestureRecognizer) {
        if (recognizer.state == UIGestureRecognizerStateBegan) onLongPress()
    }

    override fun gestureRecognizer(
        gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer,
    ): Boolean = true
}

private const val HANDLER = "plumeWidget"
