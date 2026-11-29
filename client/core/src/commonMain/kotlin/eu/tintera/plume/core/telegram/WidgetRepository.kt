package eu.tintera.plume.core.telegram

/**
 * HTML widget ve zprávě (`MessageWidget`, Bot API 10.4): kód od bota, který se kreslí přímo
 * v bublině. Popisek je v [ChatMessage.text] jako u fotky.
 *
 * Kód se po odeslání nemění; stav ([publicData], [chatData]) mění jen bot a přichází úpravou
 * zprávy (`updateMessageContent`), u sdíleného widgetu i dotazem ([WidgetRepository.publicData]).
 * Viz „Widgety ve zprávách" v `docs/poznatky/typy-zprav.md`.
 */
data class ChatWidget(
    val html: String,
    /** Šířka v logických bodech; 0 = přes celou šířku bubliny. */
    val width: Int,
    /** Výška v logických bodech; 0 = podle obsahu (50–600). */
    val height: Int,
    /** Sdílený stav widgetu; `null` = žádný (prázdný řetězec od serveru). */
    val publicData: String?,
    /** Stav pro tenhle chat; `null` = žádný. V přeposlané zprávě ho server nikdy nedá. */
    val chatData: String?,
    /**
     * Id sdíleného widgetu (`widget_id`): jeden objekt na serveru pro všechny zprávy, které ho
     * ukazují, se společným stavem. 0 = statický widget jen v téhle zprávě.
     */
    val widgetId: Long = 0,
    val captionAbove: Boolean,
    val canSendQueries: Boolean,
    val canSendBackgroundQueries: Boolean,
) {
    /** Sdílený widget: stav se dotazuje, jednou na widget ([widgetId]), ne na zprávu. */
    val isShared: Boolean get() = widgetId != 0L
}

/**
 * Volání, která widget potřebuje od serveru. Bez stavu; co smí widget kdy zavolat, hlídá most
 * (`features/widget/WidgetBridge`), ne repository.
 */
interface WidgetRepository {
    /** Dotaz widgetu na bota (`TelegramWidget.request`); [data] 1–64 bajtů. */
    suspend fun query(chatId: Long, messageId: Long, data: String, withWallet: Boolean): WidgetQueryResult

    /**
     * Aktuální sdílený stav (`getWidgetPublicData`). Jen u widgetu, který je na obrazovce
     * a o dotazování požádal (`watchPublicData`); `null` = nepovedlo se.
     */
    suspend fun publicData(chatId: Long, messageId: Long): WidgetPublicState?

    /** Kdo se dívá (`TelegramWidget.viewer`), jen tam, kde widget smí posílat dotazy. */
    suspend fun viewer(): WidgetViewer?
}

/** Odpověď na dotaz widgetu. Chyby mají kódy z `WidgetRequestError` (Bot API). */
sealed interface WidgetQueryResult {
    /** Odpověď bota; `null` = prázdná. */
    data class Answer(val data: String?) : WidgetQueryResult

    data class Error(val code: WidgetErrorCode) : WidgetQueryResult
}

/** Kódy `WidgetRequestError.code`, jak je widget čte. */
enum class WidgetErrorCode { NOT_ALLOWED, BUSY, RATE_LIMITED, TIMEOUT, FAILED, INVALID_ANSWER }

/** Sdílený stav widgetu a za kolik vteřin se smí zeptat znovu. */
data class WidgetPublicState(val data: String?, val pollPeriodSeconds: Int)

/** `WidgetViewer` z Bot API: id jako `from.id` u bota. */
data class WidgetViewer(
    val id: Long,
    val firstName: String?,
    val lastName: String?,
    val username: String?,
    val isPremium: Boolean,
)
