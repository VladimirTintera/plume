package eu.tintera.plume.core.webview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Desktop vestavěné WebView nemá (viz [WebAppWebView]); widget se tu kreslí jako karta. */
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
) = Unit

actual val widgetWebViewAvailable: Boolean = false
