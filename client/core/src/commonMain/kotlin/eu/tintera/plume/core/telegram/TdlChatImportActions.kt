package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageFileTypeUnknown
import dev.g000sha256.tdl.dto.MessageFileTypeGroup
import dev.g000sha256.tdl.dto.MessageFileTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.map

/** Import chatu z jiné aplikace nad TDLib; [TdlConversationRepository] na ni deleguje [ChatImportActions]. */
internal class TdlChatImportActions(private val holder: TelegramClientHolder) : ChatImportActions {
    private val client: TdlClient get() = holder.client

    override suspend fun chatExportKind(head: String): Result<ChatExportKind?> =
        client.getMessageFileType(messageFileHead = head).toResult().map { type ->
            when (type) {
                is MessageFileTypePrivate -> ChatExportKind.Private(type.name)
                is MessageFileTypeGroup -> ChatExportKind.Group(type.title)
                is MessageFileTypeUnknown -> null
            }
        }

    override suspend fun importConfirmation(chatId: Long, kind: ChatExportKind): Result<String> = runCatching {
        // Větu server vydá do každého chatu, kde smíme importovat, druh exportu ale nehlídá — ten
        // odmítne až samotný import (IMPORT_PEER_TYPE_INVALID), tedy po potvrzení a nahrání.
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type
        val fits = when (kind) {
            is ChatExportKind.Private -> type is ChatTypePrivate
            is ChatExportKind.Group -> type is ChatTypeBasicGroup || (type is ChatTypeSupergroup && !type.isChannel)
        }
        check(fits) { "Export druhu $kind do chatu typu ${type::class.simpleName} nejde." }
        client.getMessageImportConfirmationText(chatId = chatId).toResult().getOrThrow().text
    }

    override suspend fun importMessages(chatId: Long, messageFile: String, attachedFiles: List<String>): Result<Unit> =
        client.importMessages(
            chatId = chatId,
            messageFile = InputFileLocal(path = messageFile),
            attachedFiles = attachedFiles.map { InputFileLocal(path = it) }.toTypedArray(),
        ).toResult().map { }
}
