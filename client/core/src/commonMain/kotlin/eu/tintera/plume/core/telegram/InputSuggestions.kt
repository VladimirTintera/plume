package eu.tintera.plume.core.telegram

/**
 * Hledání v chatu a napovídání do pole: členové, zmínky, nedávní inline boti a hashtagy.
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface InputSuggestions {
    /**
     * Zprávy s [query] v tomhle chatu, od nejnovější. Další stránka od [fromMessageId]
     * z předchozí ([ChatSearchPage.nextFromMessageId]); nula je první stránka.
     */
    suspend fun searchInChat(
        chatId: Long,
        query: String,
        fromMessageId: Long = 0,
        /** Jen zprávy tohohle uživatele; s ním smí být [query] i prázdný (všechny jeho zprávy). */
        senderUserId: Long? = null,
    ): Result<ChatSearchPage>

    /**
     * Členové skupiny podle jména, pro hledání podle odesílatele. Jen uživatelé — anonymní správce
     * vystupující za skupinu ani kanál se filtrovat nedá. Server u velké skupiny vrátí jen část,
     * proto se hledá podle [query], ne listuje.
     */
    suspend fun searchMembers(chatId: Long, query: String): Result<List<SenderInfo>>

    /**
     * Členové, které jde v chatu zmínit a jejichž jméno (nebo uživatelské jméno) začíná
     * [query]; prázdný dotaz vrátí ty, se kterými se v chatu píše nejvíc. Vlastní účet ne.
     */
    suspend fun mentionCandidates(chatId: Long, query: String): Result<List<MentionCandidate>>

    /**
     * Nedávno použití inline boti (`getRecentInlineBots`, nejvýš 20, od posledního) jako kandidáti
     * do napovídání po `@`. Lokální, bez serveru.
     */
    suspend fun recentInlineBots(): Result<List<MentionCandidate>>

    /**
     * Dříve použité hashtagy začínající [prefix] (bez `#`), od nejčastějších (`searchHashtags`).
     * Vrací je bez `#`. Lokální — TDLib si je pamatuje z odeslaných zpráv a hledání.
     */
    suspend fun recentHashtags(prefix: String): Result<List<String>>

    /** Odebere [hashtag] (bez `#`) z historie, ze které čte [recentHashtags] (`removeRecentHashtag`). */
    suspend fun removeRecentHashtag(hashtag: String): Result<Unit>
}
