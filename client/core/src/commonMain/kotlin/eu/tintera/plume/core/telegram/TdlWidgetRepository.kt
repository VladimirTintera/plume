package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlThrowable
import dev.g000sha256.tdl.dto.MessageWidget
import dev.g000sha256.tdl.dto.WidgetQueryTypeData
import dev.g000sha256.tdl.toResult

/**
 * Widgety ve zprávách nad TDLib. Peněženka TON (`WidgetQueryTypeSentTransaction`,
 * `WidgetQueryTypeSignData`) chybí záměrně — Plume ji nemá a widget dostane `wallet: null`.
 */
class TdlWidgetRepository(private val holder: TelegramClientHolder) : WidgetRepository {

    private val logger = Logger.withTag("Widget")

    private val client: TdlClient get() = holder.client

    override suspend fun query(chatId: Long, messageId: Long, data: String, withWallet: Boolean): WidgetQueryResult =
        client.getWidgetQueryAnswer(
            chatId = chatId,
            messageId = messageId,
            queryType = WidgetQueryTypeData(withWallet = withWallet),
            data = data.encodeToByteArray(),
        )
            .toResult()
            .fold(
                onSuccess = { WidgetQueryResult.Answer(it.data.ifEmpty { null }) },
                onFailure = { failure ->
                    logger.w(failure) { "Dotaz widgetu ve zprávě $messageId neprošel." }
                    WidgetQueryResult.Error(widgetErrorCode(failure))
                },
            )

    override suspend fun publicData(chatId: Long, messageId: Long): WidgetPublicState? =
        client.getWidgetPublicData(chatId = chatId, messageId = messageId)
            .toResult()
            .map { WidgetPublicState(data = it.data.ifEmpty { null }, pollPeriodSeconds = it.pollPeriod) }
            .onFailure { logger.w(it) { "Stav widgetu ve zprávě $messageId nejde načíst." } }
            .getOrNull()

    override suspend fun viewer(): WidgetViewer? =
        client.getMe()
            .toResult()
            .map { me ->
                WidgetViewer(
                    id = me.id,
                    firstName = me.firstName.ifBlank { null },
                    lastName = me.lastName.ifBlank { null },
                    username = me.usernames?.activeUsernames?.firstOrNull(),
                    isPremium = me.isPremium,
                )
            }
            .onFailure { logger.w(it) { "Vlastní účet pro widget nejde načíst." } }
            .getOrNull()
}

/**
 * Chyba TDLib → kód pro widget. 502 je podle TDLib „bot neodpověděl včas", 429 omezení počtu
 * dotazů (Bot API: víc než 5 za 5 s); zbytek (zpráva pryč, bot zablokovaný, výpadek) je FAILED.
 */
internal fun widgetErrorCode(failure: Throwable): WidgetErrorCode = when ((failure as? TdlThrowable)?.code) {
    502 -> WidgetErrorCode.TIMEOUT
    429 -> WidgetErrorCode.RATE_LIMITED
    else -> WidgetErrorCode.FAILED
}

/** Widget ze zprávy v doménové podobě. */
internal fun MessageWidget.toChatWidget(): ChatWidget = ChatWidget(
    html = html,
    width = width,
    height = height,
    publicData = publicData.ifEmpty { null },
    chatData = chatData.ifEmpty { null },
    isShared = widgetId != 0L,
    captionAbove = showCaptionAboveMedia,
    canSendQueries = canSendQueries,
    canSendBackgroundQueries = canSendBackgroundQueries,
)
