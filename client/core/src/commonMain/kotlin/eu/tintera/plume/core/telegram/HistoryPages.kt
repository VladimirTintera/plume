package eu.tintera.plume.core.telegram

/**
 * Čtení stránek historie chatu [chatId] z TDLib — JEDNO pro všechny klienty (telefon přes
 * `ConversationViewModel`, televize a hodinky přes [LiveConversation]). Jen čte; co se stránkou
 * udělat, rozhoduje [MessageTimeline] (`withOlderPage`, `withNewerPage`, `withWindow`,
 * `withLatest`) a zapisuje ji vlastník stavu — telefon do `StateFlow`, televize a hodinky do
 * snapshotů Compose. Proto je čtení oddělené od držáku stavu.
 *
 * [conversations] může být zúžené (vlákno komentářů, téma): stránky pak jdou z něj.
 */
class HistoryPages(
    private val chatId: Long,
    private val conversations: ConversationRepository,
    private val pageSize: Int,
) {
    /**
     * [pageSize] zpráv starších než [fromMessageId] (0 = nejnovější), od nejnovější.
     * `getChatHistory` vrací TDLib často jen to, co má v lokální databázi (klidně jednu zprávu),
     * takže se dočítá od nejstarší, dokud stránka není plná nebo historie neskončí. Prázdná
     * stránka = začátek chatu: TDLib žádný příznak nedává.
     */
    suspend fun older(fromMessageId: Long): Result<List<ChatMessage>> = runCatching {
        val loaded = mutableListOf<ChatMessage>()
        var from = fromMessageId
        repeat(REFILLS) {
            if (loaded.size >= pageSize) return@runCatching loaded
            val page = conversations.history(chatId, fromMessageId = from, limit = pageSize - loaded.size).getOrThrow()
                .filterNot { message -> loaded.any { it.id == message.id } }
            if (page.isEmpty()) return@runCatching loaded
            loaded += page
            from = loaded.minOf { it.id }
        }
        loaded
    }

    /**
     * Zprávy NOVĚJŠÍ než [fromMessageId] (okno v historii se blíží k přítomnosti). Záporný posun
     * vrátí i výchozí zprávu; [MessageTimeline.withNewerPage] ji odfiltruje. Stránka bez novějších
     * zpráv = okno došlo k přítomnosti.
     */
    suspend fun newer(fromMessageId: Long): Result<List<ChatMessage>> =
        conversations.history(chatId, fromMessageId = fromMessageId, limit = pageSize, offset = -(pageSize - 1))

    /**
     * Okno kolem zprávy [messageId]: polovina starších (i ona sama), polovina novějších. Zpráva,
     * která už není (smazaná), v něm chybí — aspoň je vidět okolí.
     */
    suspend fun around(messageId: Long): Result<List<ChatMessage>> =
        conversations.history(chatId, fromMessageId = messageId, limit = pageSize, offset = -(pageSize / 2))
}

/** Kolikrát se nanejvýš dočítá neúplná stránka z lokální databáze TDLib ([HistoryPages.older]). */
private const val REFILLS = 3
