package eu.tintera.plume.core.telegram

/**
 * Import historie chatu z exportu jiné aplikace (WhatsApp).
 */
interface ChatImportActions {
    /**
     * Je [head] (prvních až sto řádků souboru) export chatu z jiné aplikace (`getMessageFileType`)?
     * `null` = není, nebo ho Telegram nezná.
     */
    suspend fun chatExportKind(head: String): Result<ChatExportKind?> = Result.success(null)

    /**
     * Věta, kterou má uživatel před importem do chatu [chatId] potvrdit (`getMessageImportConfirmationText`).
     * Selže i tam, kam export druhu [kind] nepatří: soukromý jen do soukromého chatu, skupinový do skupiny.
     */
    suspend fun importConfirmation(chatId: Long, kind: ChatExportKind): Result<String> = Result.failure(UnsupportedOperationException())

    /**
     * Naimportuje zprávy ze souboru [messageFile] (s přílohami [attachedFiles], párovanými podle
     * jména souboru) do chatu [chatId] (`importMessages`). Hotovo = server import převzal.
     */
    suspend fun importMessages(chatId: Long, messageFile: String, attachedFiles: List<String>): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}
