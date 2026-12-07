package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow

/**
 * Reakce, nepřečtené značky (reakce, hlasy v anketě, zmínky) a informace o zprávě s tím, co se s ní smí.
 *
 * Část [ConversationRepository] — volající ji dědí přes něj; implementuje ji
 * `TdlConversationRepository` sám, protože metody potřebují stav konverzace.
 */
interface ReactionActions {
    /** Reakce a počty příspěvku, které se u zprávy změnily. Klíč je `messageId`. */
    fun interactionUpdates(chatId: Long): Flow<MessageInteractions>

    /**
     * Počty nepřečtených zmínek a reakcí v chatu, živě. Na tlačítka „@" a „❤" nad tlačítkem dolů.
     */
    fun unreadMarks(chatId: Long): Flow<UnreadMarks>

    /**
     * Změny příznaku nepřečtených reakcí a hlasů u zpráv ([ChatMessage.hasUnreadReactions],
     * [ChatMessage.hasUnreadPollVotes]).
     */
    fun unreadMarkChanges(chatId: Long): Flow<UnreadMarkChange>

    /**
     * Nejstarší nepřečtená zmínka nebo zpráva s nepřečtenou reakcí; `null`, když žádná není.
     * Skáče se od nejstarší, jako u nepřečtených zpráv: přečtení skokem ji odebere a další
     * ťuknutí vede na následující.
     */
    suspend fun oldestUnreadMark(chatId: Long, kind: UnreadMarkKind): Result<Long?>

    /** Označí všechny zmínky, nebo všechny reakce v chatu za přečtené. */
    suspend fun readAllMarks(chatId: Long, kind: UnreadMarkKind): Result<Unit>

    /**
     * Nepřečtené zmínky uživatele a odpovědi na jeho zprávy (`SearchMessagesFilterUnreadMention`),
     * od NEJNOVĚJŠÍ, nejvýš [limit]. Nečte je (přečtení hlásí až otevřená konverzace).
     */
    suspend fun unreadMentions(chatId: Long, limit: Int): Result<List<ChatMessage>> = Result.success(emptyList())

    /**
     * Přidá nebo odebere reakci. TDLib má na to dvě samostatná volání, protože „přepnutí"
     * na jeho úrovni neexistuje — stav si musí pamatovat klient.
     */
    suspend fun setReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        add: Boolean,
    ): Result<Unit>

    /** Emoji nabízená u téhle zprávy. Liší se chat od chatu — kanály si sadu omezují. */
    suspend fun availableReactions(chatId: Long, messageId: Long): Result<ReactionChoices>

    /**
     * Vymaže seznam nedávno použitých reakcí. Je v cloudu, takže zmizí na všech zařízeních
     * účtu; nejčastější reakce (pořadí rychlého řádku) drží server zvlášť a ty zůstanou.
     */
    suspend fun clearRecentReactions(): Result<Unit> = Result.success(Unit)

    /**
     * Kdo na zprávu reagoval a čím, od nejnovější reakce.
     *
     * Vrací **jednu stránku** (nejvýš [REACTION_DETAIL_LIMIT] řádků). U příspěvku s tisíci
     * reakcemi seznam nikdo neprojde a stránkovat ho by znamenalo držet offset ve stavu sheetu;
     * až to bude potřeba, přibude sem parametr.
     */
    /** Kdo a čím reagoval; [reaction] zúží výsledek na jednu reakci (filtruje server). */
    suspend fun reactionDetails(chatId: Long, messageId: Long, reaction: String? = null): Result<List<ReactionDetail>>

    /**
     * Podrobnosti o zprávě pro sheet „Informace" — viz [MessageInfo].
     *
     * Dílčí dotazy (odkaz, zhlédnutí, čas přečtení) se ptají **současně** a selhání kteréhokoli
     * z nich sheet nezahodí: chybějící údaj se prostě nevypíše. Celé volání selže jen tehdy,
     * když se nepodaří načíst ani samotnou zprávu.
     */
    suspend fun messageInfo(chatId: Long, messageId: Long): Result<MessageInfo>

    /**
     * Co se dá s konkrétní zprávou udělat.
     *
     * Ptá se **až při otevření nabídky**, ne při načtení historie. TDLib tyhle příznaky ve zprávě
     * neposílá — jsou za samostatným `getMessageProperties`, takže načítat je dopředu by znamenalo
     * jeden dotaz na každou zprávu v historii kvůli nabídce, kterou uživatel skoro nikdy neotevře.
     */
    suspend fun messageActions(chatId: Long, messageId: Long): Result<MessageActions>
}
