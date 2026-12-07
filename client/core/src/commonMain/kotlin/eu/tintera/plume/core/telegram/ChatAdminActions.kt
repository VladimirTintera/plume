package eu.tintera.plume.core.telegram


/**
 * Pro správce: deník posledních akcí (i nahlášení omylu antispamu), seznam správců a boosty
 * chatu (stav a seznam po stránkách).
 */
interface ChatAdminActions {
    /**
     * Poslední akce ve skupině nebo kanálu (`getChatEventLog`), od nejnovější, stránkované
     * po [CHAT_LOG_PAGE]. Jen pro správce; Telegram je drží 48 hodin. [filter] zužuje hledáním,
     * druhem akce a autory.
     */
    suspend fun eventLog(chatId: Long, fromEventId: Long = 0, filter: ChatLogFilter = ChatLogFilter()): Result<ChatLogPage>

    /**
     * Nahlásí, že agresivní antispam smazal zprávu [messageId] omylem
     * (`reportSupergroupAntiSpamFalsePositive`). Jen u zpráv z [eventLog] s
     * [ChatLogEvent.antiSpamMessageId]; zprávu to nevrátí, Telegram tím ladí antispam skupiny.
     */
    suspend fun reportAntiSpamFalsePositive(chatId: Long, messageId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vlastník a správci skupiny nebo kanálu — kdo může v záznamu akcí figurovat jako autor
     * (filtr podle autora). Jen lidé; smazané účty vynechané.
     */
    suspend fun administrators(chatId: Long): Result<List<SenderInfo>>

    /** Stav boostů supergroupy nebo kanálu (`getChatBoostStatus`); správci vidí víc čísel. */
    suspend fun boostStatus(chatId: Long): Result<BoostStatus> = Result.failure(UnsupportedOperationException())

    /**
     * Jednotlivé boosty chatu (`getChatBoosts`), od posledního, po stránkách; [offset] je
     * [ChatBoostsPage.nextOffset] předchozí stránky. Jen pro správce.
     */
    suspend fun boosts(chatId: Long, offset: String = ""): Result<ChatBoostsPage> = Result.failure(UnsupportedOperationException())
}
