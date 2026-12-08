package eu.tintera.plume.features.widget

import eu.tintera.plume.core.webview.WidgetGestureClaims
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import eu.tintera.plume.core.telegram.ChatWidget
import eu.tintera.plume.core.telegram.WidgetQueryResult
import eu.tintera.plume.core.telegram.WidgetViewer
import eu.tintera.plume.core.ui.confirm
import eu.tintera.plume.core.ui.reject
import eu.tintera.plume.core.ui.threshold
import eu.tintera.plume.core.ui.tick
import eu.tintera.plume.core.webview.WebAppViewController
import eu.tintera.plume.core.webview.WidgetWebView
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.widgets_24dp
import eu.tintera.plume.resources.message_widget_unsupported_text
import eu.tintera.plume.resources.message_widget_unsupported_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Běžící widget: WebView s dokumentem ([widgetDocument]), most ([WidgetBridge]) a hostitel
 * ([WidgetHost]). Výška podle widgetu, nebo podle obsahu.
 *
 * - **Do stránky se doručuje až po startu skriptu** (`boot`); dřívější `evaluateJavascript`
 *   by se ztratil. Při startu (i po novém WebView, třeba po změně motivu) dostane stránka
 *   aktuální motiv, stav a aktivitu, takže dokument nemusí nést poslední hodnoty.
 * - **Dokument se skládá jednou** (na kód, účet a tmavý motiv). Stav a motiv jdou událostmi —
 *   nový dokument by znamenal nové WebView a widget by přišel o rozdělanou práci.
 * - **Sdílený stav se dotazuje jen u sdíleného widgetu, který o to požádal, a jen v popředí**
 *   (`watchPublicData`), v periodě od serveru.
 */
@Composable
internal fun WidgetFrame(
    widget: ChatWidget,
    chatId: Long,
    messageId: Long,
    isForward: Boolean,
    host: WidgetHost,
    theme: WidgetTheme,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accountId by host.accountId.collectAsState()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val heightKey = remember(chatId, messageId) { WidgetHeights.key(chatId, messageId) }
    var contentHeight by remember(heightKey) { mutableStateOf(WidgetHeights[heightKey]) }
    val height = widgetHeight(widget.height, contentHeight)

    val viewer by produceState<ViewerState>(ViewerState.Loading, widget.canSendQueries) {
        value = ViewerState.Loaded(if (widget.canSendQueries) host.viewer() else null)
    }
    // Druh chatu přijde s informacemi o chatu, chvíli po prvních zprávách. Bez něj by widget
    // dostal `chatType: null` a dotazy na pozadí by neprošly ani v soukromém chatu s botem.
    val chatType by host.chatType.collectAsState()
    val account = accountId
    val loadedViewer = viewer as? ViewerState.Loaded
    val knownChatType = chatType
    if (account == null || loadedViewer == null || knownChatType == null) {
        Box(modifier.height(height))
        return
    }

    val document = remember(widget.html, account, theme.isDark, loadedViewer) {
        widgetDocument(
            html = widget.html,
            init = WidgetInit(
                theme = theme,
                publicData = widget.publicData,
                chatData = widget.chatData,
                chatType = knownChatType,
                isForward = isForward,
                viewer = loadedViewer.viewer,
                active = active,
            ),
        )
    }

    // Most, ovladač, start i sledování patří JEDNOMU dokumentu (jedné stránce). Při novém WebView
    // (změna motivu) proběhne `onRelease` starého až po `factory` nového: sdílený ovladač by tím
    // přišel o spojení s novou stránkou a všechno doručování by se tiše zahazovalo (ověřeno na
    // emulátoru — po přepnutí do tmavého režimu zůstaly barvy z okamžiku přepnutí).
    val bridge = remember(document) { WidgetBridge(widget, knownChatType, isForward) }
    SideEffect { bridge.widget = widget }
    val controller = remember(document) { WebAppViewController() }
    var booted by remember(document) { mutableStateOf(false) }
    var watching by remember(document) { mutableStateOf(false) }
    var polledPublicData by remember(messageId) { mutableStateOf<String?>(null) }
    val claims = remember(document) { WidgetGestureClaims() }
    var anchorBottom by remember(document) { mutableStateOf(false) }
    val resize = LocalWidgetResize.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentTheme by rememberUpdatedState(theme)
    val currentWidget by rememberUpdatedState(widget)
    val currentActive by rememberUpdatedState(active)

    fun publicData() = polledPublicData ?: currentWidget.publicData

    fun send(payload: JsonObject) {
        if (booted) controller.run(deliver(payload))
    }

    WidgetWebView(
        document = document,
        origin = widgetOrigin(account, chatId, messageId),
        dark = theme.isDark,
        active = active,
        controller = controller,
        onMessage = { raw ->
            when (val command = bridge.handle(raw)) {
                null, WidgetCommand.Ready -> Unit
                WidgetCommand.Boot -> {
                    booted = true
                    send(themePayload(currentTheme))
                    send(statePayload(publicData(), currentWidget.chatData))
                    send(activePayload(currentActive))
                }
                is WidgetCommand.Resize -> {
                    val measured = command.height.toInt()
                    val before = widgetHeight(currentWidget.height, contentHeight)
                    contentHeight = measured
                    WidgetHeights[heightKey] = measured
                    val change = widgetHeight(currentWidget.height, measured) - before
                    // Kotvu drží seznam konverzace (jen ten ví, kde zpráva leží); viz LocalWidgetResize.
                    if (change != 0.dp) resize?.invoke(messageId, change, anchorBottom)
                }
                is WidgetCommand.ResizeAnchor -> anchorBottom = command.bottom
                is WidgetCommand.ClaimRegions -> claims.regions = command.regions.map {
                    WidgetGestureClaims.ClaimArea(it.left, it.top, it.width, it.height, it.horizontal, it.hold, it.depth)
                }
                is WidgetCommand.Gesture -> {
                    claims.horizontal = command.horizontal
                    claims.hold = command.hold
                }
                is WidgetCommand.Request -> scope.launch {
                    val result = host.query(messageId, command.data)
                    bridge.requestFinished()
                    send(
                        when (result) {
                            is WidgetQueryResult.Answer -> answerPayload(command.id, result.data)
                            is WidgetQueryResult.Error -> errorPayload(command.id, result.code)
                        },
                    )
                }
                is WidgetCommand.Reject -> send(errorPayload(command.id, command.code))
                is WidgetCommand.CopyText -> host.copyText(command.text)
                is WidgetCommand.OpenLink -> host.openLink(command.url)
                is WidgetCommand.OpenTelegramLink -> host.openTelegramLink(command.url)
                is WidgetCommand.Haptic -> when (command.kind) {
                    WidgetHaptic.Light, WidgetHaptic.Selection -> haptics.tick()
                    WidgetHaptic.Strong -> haptics.threshold()
                    WidgetHaptic.Success -> haptics.confirm()
                    WidgetHaptic.Failure -> haptics.reject()
                }
                is WidgetCommand.WatchPublicData -> watching = command.on
            }
        },
        onTap = bridge::onTap,
        // Prvek s `touch-action: none` si podržení bere sám (Bot API); nabídka nad zprávou ne.
        onLongPress = { if (claims.holdsPress) send(holdPayload()) else onLongPress() },
        // Ťuknutí na odkaz `<a href>` je gesto uživatele samo o sobě; otevírá se jako openLink.
        onLink = { url ->
            when {
                isWidgetTelegramLink(url) -> host.openTelegramLink(url)
                isAllowedLink(url) -> host.openLink(url)
            }
        },
        claims = claims,
        modifier = modifier.height(height),
    )

    LaunchedEffect(theme) { send(themePayload(theme)) }
    LaunchedEffect(widget.publicData, widget.chatData) {
        // Úprava zprávy nese čerstvý stav; dotazovaný ji nepřebije.
        polledPublicData = null
        send(statePayload(widget.publicData, widget.chatData))
    }
    LaunchedEffect(active) { send(activePayload(active)) }
    // Jeden dotaz na SDÍLENÝ widget, ne na zprávu: tok od hostitele sdílí všechny zprávy, které
    // tentýž widget ukazují (Bot API: „one poll per shared widget").
    LaunchedEffect(watching, active, widget.widgetId, booted) {
        if (!watching || !active || !widget.isShared || !booted) return@LaunchedEffect
        host.watchPublicData(widget.widgetId, messageId).collect { state ->
            if (state.data != publicData()) {
                polledPublicData = state.data
                send(statePayload(state.data, currentWidget.chatData))
            }
        }
    }
}

/**
 * Místo widgetu tam, kde neběží: desktop bez WebView a kopie zprávy v nabídce. Výška jako
 * u běžícího widgetu, aby kopie v nabídce seděla na místo zprávy.
 */
@Composable
internal fun WidgetPlaceholder(
    widget: ChatWidget,
    chatId: Long,
    messageId: Long,
    explain: Boolean,
    modifier: Modifier = Modifier,
) {
    val height = widgetHeight(widget.height, WidgetHeights[WidgetHeights.key(chatId, messageId)])
    val muted = LocalContentColor.current.copy(alpha = 0.7f)
    Box(modifier.height(height).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(painterResource(Res.drawable.widgets_24dp), contentDescription = null, tint = muted, modifier = Modifier.size(24.dp))
            Column {
                Text(stringResource(Res.string.message_widget_unsupported_title), style = MaterialTheme.typography.titleSmall)
                if (explain) {
                    Text(stringResource(Res.string.message_widget_unsupported_text), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}

/** Výška widgetu: pevná od bota, nebo podle obsahu; vždycky 50–600 (Bot API). */
internal fun widgetHeight(fixed: Int, measured: Int?): Dp {
    val value = if (fixed > 0) fixed else measured ?: PLACEHOLDER_HEIGHT
    return value.coerceIn(MIN_HEIGHT, MAX_HEIGHT).dp
}

/**
 * Změřené výšky widgetů v paměti procesu: složení položky při scrollu zpátky začne na výšce
 * z minula, ne na zástupné, a seznam neposkočí. Bot API: „remembered per message".
 * Jen hlavní vlákno.
 */
internal object WidgetHeights {
    private const val MAX_ENTRIES = 256
    private val heights = LinkedHashMap<String, Int>()

    fun key(chatId: Long, messageId: Long): String = "$chatId/$messageId"

    operator fun get(key: String): Int? = heights[key]

    operator fun set(key: String, value: Int) {
        heights.remove(key)
        heights[key] = value
        if (heights.size > MAX_ENTRIES) heights.remove(heights.keys.first())
    }
}

private sealed interface ViewerState {
    data object Loading : ViewerState

    data class Loaded(val viewer: WidgetViewer?) : ViewerState
}

private const val MIN_HEIGHT = 50
private const val MAX_HEIGHT = 600
private const val PLACEHOLDER_HEIGHT = 120
/**
 * Změna výšky widgetu pro seznam konverzace: zpráva [messageId] se změnila o [change]
 * a widget chce držet spodní ([anchorBottom]), jinak horní okraj bubliny (`setResizeAnchor`).
 * Kotvu umí jen seznam, který ví, kde zpráva leží; mimo konverzaci (náhled) `null`.
 */
internal val LocalWidgetResize = staticCompositionLocalOf<((messageId: Long, change: Dp, anchorBottom: Boolean) -> Unit)?> { null }
