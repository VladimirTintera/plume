package eu.tintera.plume.features.widget

import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.Stable
import eu.tintera.plume.core.telegram.WidgetPublicState
import eu.tintera.plume.core.telegram.WidgetQueryResult
import eu.tintera.plume.core.telegram.WidgetViewer
import kotlinx.coroutines.flow.StateFlow

/**
 * Co widget ve zprávě potřebuje od konverzace: dotazy na bota, sdílený stav, odkazy, schránku.
 * Implementuje ji konverzace (`ConversationWidgets`); kopie zprávy v nabídce hostitele nemá
 * a widget v ní neběží.
 *
 * Co smí widget kdy zavolat (ťuknutí, dotazy na pozadí, délky), hlídá už [WidgetBridge] —
 * hostitel dostane jen dovolená volání.
 */
@Stable
interface WidgetHost {
    /**
     * Id vlastního účtu. Je součástí originu widgetu ([widgetOrigin]), takže se Web Storage
     * dvou účtů nepotká ani tam, kde mají stejný chat s botem (id chatu = id bota) a stejná id
     * zpráv. `null`, dokud ho nevíme — widget pak počká.
     */
    val accountId: StateFlow<Long?>

    /**
     * Druh chatu pro `TelegramWidget.chatType` a pro pravidla dotazů na pozadí; `null`, dokud
     * konverzace nenačte informace o chatu — widget do té doby počká.
     */
    val chatType: StateFlow<WidgetChatType?>

    suspend fun viewer(): WidgetViewer?

    suspend fun query(messageId: Long, data: String): WidgetQueryResult

    /**
     * Sdílený stav widgetu [widgetId], dokud se sbírá: JEDNO dotazování na widget, ať ho ukazuje
     * kolik zpráv chce (Bot API). [messageId] je zpráva, přes kterou se ptá první odběratel.
     */
    fun watchPublicData(widgetId: Long, messageId: Long): Flow<WidgetPublicState>

    /** Webový odkaz z widgetu — vždycky s potvrzením celé adresy (Bot API to předepisuje). */
    fun openLink(url: String)

    /** Odkaz `https://t.me/…` — otevře ho aplikace sama, bez vlastního potvrzení. */
    fun openTelegramLink(url: String)

    /** `TelegramWidget.copyText`: do schránky a hláška s textem. */
    fun copyText(text: String)
}

/** Hodnoty `TelegramWidget.chatType`. */
enum class WidgetChatType(val value: String) {
    Private("private"),
    Group("group"),
    Supergroup("supergroup"),
    Channel("channel"),
}

/**
 * Origin, pod kterým widget běží: vlastní pro účet, chat a zprávu. Web Storage widgetu je tak
 * „na zprávu" (Bot API: 4 KB na oblast a zprávu) a do jiného widgetu nevidí. Doména `.invalid`
 * se nikdy nepřeloží a síť stejně blokuje CSP i WebView.
 */
internal fun widgetOrigin(accountId: Long, chatId: Long, messageId: Long): String =
    "https://w${accountId.label()}-c${chatId.label()}-m${messageId.label()}.widget.plume.invalid"

private fun Long.label(): String = toString().replace('-', 'n')
