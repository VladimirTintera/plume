package eu.tintera.plume.core.webview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * WebView pro HTML widget ve zprávě (Bot API 10.4). Na rozdíl od mini aplikace ([WebAppWebView])
 * nejde na web: načte dokument z paměti ([document], skládá ho `features/widget/WidgetDocument`)
 * pod vlastním originem ([origin]) a ven nesmí nic.
 *
 * - **Síť zavřená**: CSP v dokumentu a navíc WebView samo (Android `blockNetworkLoads`
 *   a zachycení požadavků, obě platformy ruší každou navigaci). Odkaz `<a href="https://…">`
 *   ťuknutím jde do [onLink] — otevře se jako `openLink`, s potvrzením.
 * - **Most**: stránka posílá JSON přes `PlumeWidgetBridge.postMessage` (Android) nebo
 *   `webkit.messageHandlers.plumeWidget` (iOS) → [onMessage]; zpátky [WebAppViewController.run].
 * - **Ťuknutí a podržení hlásí WebView z dotyků** ([onTap], [onLongPress]), ne stránka:
 *   na ťuknutí stojí, co smí widget udělat, a stránka by ho uměla předstírat. Podržení otevře
 *   nabídku nad zprávou.
 * - **[dark] řídí `prefers-color-scheme`** (motiv chatu, ne systému). Na Androidu se čte
 *   z motivu kontextu při vytvoření, takže změna znamená nové WebView — Bot API s tím počítá
 *   („widget can be destroyed and recreated at any time").
 * - [active] = aplikace v popředí; mimo něj se WebView uspí, kde to platforma umí.
 */
@Composable
expect fun WidgetWebView(
    document: String,
    origin: String,
    dark: Boolean,
    active: Boolean,
    controller: WebAppViewController,
    onMessage: (String) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
)

/** Umí platforma widget spustit? Desktop vestavěné WebView nemá, kreslí kartu s popiskem. */
expect val widgetWebViewAvailable: Boolean
