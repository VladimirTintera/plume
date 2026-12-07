package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

/**
 * Připnuté zprávy chatu: seznam, připnutí, odepnutí a jejich změny.
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface PinActions {
    /**
     * Všechny připnuté zprávy chatu, od nejnovější.
     *
     * Nese i to, jestli je smí uživatel odepnout — právo připínat je v chatu jedno pro všechny
     * zprávy, takže se zjišťuje jednou, ne dotazem na každou.
     */
    suspend fun pinnedMessages(chatId: Long): Result<PinnedMessages>

    /** Odepne zprávu. Potvrzení dorazí přes [pinnedMessageChanges]. */
    suspend fun unpin(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Odepne všechny připnuté zprávy — v tématu skupiny jen ty z tématu
     * (`unpinAllForumTopicMessages`), jinak celého chatu (`unpinAllChatMessages`). Potvrzení
     * dorazí přes [pinnedMessageChanges].
     */
    suspend fun unpinAll(chatId: Long): Result<Unit>

    /**
     * Připne zprávu. Potvrzení dorazí přes [pinnedMessageChanges].
     *
     * [notify] upozorní členy skupiny nebo odběratele kanálu. [onlyForSelf] dává smysl jen
     * v soukromém chatu — jinde server připíná vždycky všem.
     *
     * Výchozí hodnoty (tiše, pro všechny) jsou pro „Vrátit" po odepnutí: to je oprava omylu,
     * ne nové oznámení.
     */
    suspend fun pin(
        chatId: Long,
        messageId: Long,
        notify: Boolean = false,
        onlyForSelf: Boolean = false,
    ): Result<Unit>

    /**
     * Ohlásí, že se v chatu něco připnulo nebo odepnulo.
     *
     * Nenese novou připnutou zprávu, jen signál — odepnutí nejnovější znamená, že nejnovější je
     * teď jiná, a tu zná jen TDLib. Čte se přes [pinnedMessages], poprvé na první signál (odběr stojí).
     */
    fun pinnedMessageChanges(chatId: Long): Flow<Unit>
}
