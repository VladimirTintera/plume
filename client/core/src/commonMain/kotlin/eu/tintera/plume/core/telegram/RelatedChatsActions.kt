package eu.tintera.plume.core.telegram


/**
 * Související chaty v profilu: společné skupiny, podobné kanály a boti (i hlášení, odkud se otevřely),
 * ukázky mini aplikace bota a údaje o sběratelském jménu nebo čísle z Fragmentu.
 */
interface RelatedChatsActions {
    /**
     * Jedna stránka členů skupiny s rolí. Jen skupiny, kde je server vydá
     * ([ChatProfile.canListMembers]).
     *
     * Bez dotazu jsou na první stránce **vlastník a správci napřed**, pak nedávní členové; další
     * stránky jsou už jen nedávní — a správce z nich volající musí vyřadit sám (`distinctBy`),
     * protože server je v nedávných vrací taky. S [query] hledá server podle jména a uživatelského
     * jména, v pořadí, které si určí sám.
     *
     * Stránkuje se jen supergroup (`getSupergroupMembers` s posunem). Základní skupina má nejvýš
     * pár set členů a vydá je naráz, takže [MemberPage.nextOffset] je u ní vždycky `null`.
     *
     * [filter] omezení a vyhození vydá jen supergroup (a kanál) a jen správci, který smí omezovat
     * — základní skupina vyhozené nevede, vyhození je v ní jen odebrání. Správci napřed tam nejsou.
     */
    /**
     * Skupiny, ve kterých je uživatel [userId] i účet (`getGroupsInCommon`), nejvýš
     * [RELATED_CHATS_LIMIT] — víc se do záložky profilu stejně nikdo dívat nebude.
     */
    suspend fun commonGroups(userId: Long): Result<List<RelatedChat>>

    /**
     * Kanály podobné kanálu [chatId] (`getChatSimilarChats`). Bez Premium jich server vydá
     * jen pár, a to stačí.
     */
    suspend fun similarChannels(chatId: Long): Result<List<RelatedChat>>

    /** Boti podobní botovi [botUserId] (`getBotSimilarBots`); i tady jich bez Premium server vydá pár. */
    suspend fun similarBots(botUserId: Long): Result<List<RelatedChat>> = Result.success(emptyList())

    /**
     * Uživatel otevřel [openedId] ze záložky Podobné u [sourceId] — kanál (`openChatSimilarChat`),
     * nebo bot ([bots], `openBotSimilarBot`, id jsou id uživatelů). Dokumentace TDLib to po klientovi
     * chce: server podle toho ladí doporučení. Selhání nic nezastaví, jen se zapíše.
     */
    suspend fun similarOpened(sourceId: Long, openedId: Long, bots: Boolean) = Unit

    /**
     * Ukázky mini aplikace bota (`getBotMediaPreviews`): fotky a videa, které autor bota nahrál
     * jako náhled aplikace. Prázdné = žádné (nebo bot mini aplikaci nemá).
     */
    suspend fun botMediaPreviews(botUserId: Long): Result<List<MessageMedia>> = Result.success(emptyList())

    /** Kdy a za kolik se sběratelské jméno nebo číslo koupilo na Fragmentu (`getCollectibleItemInfo`). */
    suspend fun collectibleInfo(item: CollectibleItem): Result<CollectibleInfo> =
        Result.failure(UnsupportedOperationException())
}
