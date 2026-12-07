package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.UpdateChatWelcomeMessages
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.toResult

/** Uvítací zprávy nad TDLib; [TdlProfileRepository] na ni deleguje [WelcomeMessageActions]. */
internal class TdlWelcomeMessageActions(private val holder: TelegramClientHolder) : WelcomeMessageActions {
    private val client: TdlClient get() = holder.client

    override fun welcomeMessages(chatId: Long): Flow<List<WelcomeMessage>> =
        // Seznam přichází updatem: o načtení se smí říct až ve chvíli, kdy odběr stojí (`null`),
        // jinak by první dávka odešla do prázdna.
        holder.updatesFromSubscription { it is UpdateChatWelcomeMessages && it.chatId == chatId }.transform { update ->
            if (update !is UpdateChatWelcomeMessages) {
                client.loadChatWelcomeMessages(chatId = chatId).toResult().getOrThrow()
                return@transform
            }
            emit(
                update.messages.filterNotNull().map { message ->
                    WelcomeMessage(
                        id = message.id,
                        text = message.content.quotableText()?.text.orEmpty(),
                        description = message.content.previewTextOrNull(isOutgoing = true, isChannelPost = false),
                    )
                },
            )
        }

    override suspend fun addWelcomeMessage(chatId: Long, text: String): Result<Unit> =
        client.addChatWelcomeMessage(
            chatId = chatId,
            inputMessageContent = InputMessageText(
                text = FormattedText(text = text, entities = emptyArray()),
                linkPreviewOptions = null,
                clearDraft = false,
            ),
        ).toResult().map { }

    override suspend fun deleteWelcomeMessage(chatId: Long, id: Int): Result<Unit> =
        client.deleteChatWelcomeMessage(chatId = chatId, welcomeMessageId = id).toResult().map { }
}
