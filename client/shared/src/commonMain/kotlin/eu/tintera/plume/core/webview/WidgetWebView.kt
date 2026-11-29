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
    /** Co si stisknutý prvek nárokuje (`touch-action`); WebView podle toho dělí tahy a podržení. */
    claims: WidgetGestureClaims,
    modifier: Modifier = Modifier,
)

/**
 * Nárok právě stisknutého prvku widgetu podle CSS `touch-action` (Bot API, „Gestures"): stránka
 * ho hlásí při `pointerdown`, WebView ho čte, když rozhoduje, komu tah nebo podržení patří.
 * Svislý tah patří chatu vždycky; [leadingEdge] = stisk v prvních 20 dp od začátku widgetu,
 * kde si nic nárokovat nejde (systémové gesto zpět). Jen hlavní vlákno.
 */
class WidgetGestureClaims {
    var horizontal = false
    var hold = false
    var leadingEdge = false

    /**
     * Prvky s vlastním `touch-action`, které stránka hlásí PŘEDEM (při změně rozložení): hlášení
     * při `pointerdown` jde přes most a přišlo až po prvním pohybu (naměřeno 25 ms pozdě), takže
     * o tahu se rozhoduje podle těchto obdélníků; to z `pointerdown` je jen oprava.
     */
    var regions: List<ClaimArea> = emptyList()

    /** Nárok v bodě [x], [y] (dp od levého horního rohu widgetu) podle [regions]. */
    fun claimAt(x: Float, y: Float) {
        val area = regions
            .filter { x >= it.left && x < it.left + it.width && y >= it.top && y < it.top + it.height }
            .maxByOrNull { it.depth }
        horizontal = area?.horizontal == true
        hold = area?.hold == true
    }

    /** Prvek s vlastním `touch-action` v dp widgetu; u vnořených rozhoduje nejhlubší ([depth]). */
    data class ClaimArea(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
        val horizontal: Boolean,
        val hold: Boolean,
        val depth: Int,
    )

    /** Podržení patří widgetu, ne nabídce nad zprávou. */
    val holdsPress: Boolean get() = hold && !leadingEdge

    fun reset() {
        horizontal = false
        hold = false
        leadingEdge = false
    }
}

/** Šířka pruhu u začátku widgetu, kde si nic nárokovat nejde (Bot API: „leading 20 px"). */
const val WIDGET_LEADING_EDGE_DP = 20

/** Umí platforma widget spustit? Desktop vestavěné WebView nemá, kreslí kartu s popiskem. */
expect val widgetWebViewAvailable: Boolean
