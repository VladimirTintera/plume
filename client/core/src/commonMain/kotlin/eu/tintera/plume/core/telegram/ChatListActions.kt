package eu.tintera.plume.core.telegram

/**
 * Akce nad řádkem seznamu chatů: přečíst, označit jako nepřečtené, připnout, archivovat,
 * nastavení archivu a zobrazení skupiny jako témat.
 */
interface ChatListActions {
    /**
     * Označí jako přečtené všechny chaty složky (`readChatList`): zprávy, zmínky i reakce. Nové
     * počty přijdou updaty, nic se nepřepisuje lokálně.
     */
    suspend fun readAll(folder: ChatFolder): Result<Unit>

    /**
     * Přečte chat celý: nejnovější zprávu (a tím všechny před ní), zmínky, reakce a ruční
     * příznak nepřečtení. [setMarkedAsUnread] s `false` NESTAČÍ — shodí jen ruční příznak
     * a nepřečtené zprávy nechá, jak jsou.
     */
    suspend fun readChat(chatId: Long): Result<Unit>

    /**
     * Přečte chat [chatId] po zprávu [messageId] včetně, jako by ji uživatel viděl v historii.
     * Volá se za DRUHÝ účet společné skupiny nebo kanálu, když ji uživatel přečetl v prvním
     * (`SharedChats`): id zpráv jsou tam v obou účtech stejná. Zmínky a reakce zůstávají —
     * patří tomu účtu, kterého se týkají. Zpráva, kterou účet ještě nemá v databázi, se napřed
     * dočte; přečtení starší než to, co už účet přečetl, nic neudělá.
     */
    suspend fun readUpTo(chatId: Long, messageId: Long): Result<Unit> = Result.success(Unit)

    /** Ruční příznak nepřečtení. Nezávislý na počtu nepřečtených zpráv. */
    suspend fun setMarkedAsUnread(chatId: Long, unread: Boolean): Result<Unit>

    /**
     * Připne nebo odepne chat ve složce, ve které je. Připnutí je vlastnost pozice ve složce,
     * ne chatu: archiv má vlastní připnuté.
     *
     * Počet připnutých chatů je omezený (`pinned_chat_count_max`, v archivu
     * `pinned_archived_chat_count_max`) a Premium ho zvedá; při překročení vrátí TDLib chybu,
     * kterou je potřeba ukázat — jinak to vypadá, že se nic nestalo.
     */
    suspend fun setPinned(chatId: Long, folder: ChatFolder, pinned: Boolean): Result<Unit>

    /**
     * Nové pořadí připnutých chatů ve složce, jedním voláním (`setPinnedChats`).
     *
     * **[chatIds] musí být VŠECHNY připnuté chaty složky**: TDLib bere seznam jako nový stav
     * připnutých, ne jako přeskládání — chat, který v něm chybí, by odepnul. Nové pořadí přijde
     * zpátky updaty pozic, seznam chatů se přeskládá sám.
     */
    suspend fun setPinnedOrder(folder: ChatFolder, chatIds: List<Long>): Result<Unit>

    /**
     * Přesune chat do archivu nebo z něj zpátky do hlavního seznamu. Vratné, takže bez potvrzení.
     * Uložené zprávy archivovat nejdou (TDLib to odmítne), nabídka je proto u nich nemá.
     */
    suspend fun setArchived(chatId: Long, archived: Boolean): Result<Unit>

    /**
     * Nastavení archivu. Čte se na vyžádání — TDLib na jeho změnu žádný update neposílá, takže
     * se pak drží u toho, kdo ho zobrazuje.
     */
    suspend fun archiveSettings(): Result<ArchiveSettings>

    /** Zapíše nastavení archivu. [ArchiveSettings.canArchiveUnknownSenders] se ignoruje — to říká server. */
    suspend fun setArchiveSettings(settings: ArchiveSettings): Result<Unit>

    /**
     * Skupina s tématy jako seznam témat ([viewAsTopics] `true`), nebo jako jeden proud zpráv
     * (`toggleChatViewAsTopics`). Volba se ukládá na serveru, takže platí i na ostatních
     * zařízeních; potvrzení chodí updatem do [ChatSummary.viewAsTopics].
     */
    suspend fun setViewAsTopics(chatId: Long, viewAsTopics: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /**
     * Vrátí automaticky archivovaný chat mezi chaty ([SpamBar.canUnarchive]). Podle TDLib to
     * jsou DVĚ věci naráz: `addChatToList(ChatListMain)` a upozornění chatu zpátky na výchozí
     * — server chat od neznámého při archivaci i ztlumil. Pruh si pak TDLib upraví sám
     * (nahlášení a blokování z něj zmizí, přidání kontaktu zůstane).
     */
    suspend fun unarchiveFromSpamBar(chatId: Long): Result<Unit>
}
