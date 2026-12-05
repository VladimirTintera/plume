package eu.tintera.plume.core.telegram

/**
 * Co si hledání pamatuje (nedávno nalezené chaty, hledané štítky, oblíbené chaty) a hlášení
 * sponzorovaných chatů ve výsledcích.
 */
interface SearchHistoryActions {
    /**
     * Naposledy hledané hashtagy (`getSearchedForTags`), od nejnovějšího. Zapisuje je TDLib sám
     * při hledání podle tagu; aplikace je jen čte a odebírá ([removeSearchedTag], [clearSearchedTags]).
     */
    suspend fun searchedTags(): Result<List<String>> = Result.success(emptyList())

    /** Jeden hashtag z historie hledání pryč (`removeSearchedForTag`). */
    suspend fun removeSearchedTag(tag: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Všechny hashtagy z historie hledání pryč (`clearSearchedForTags`); cashtagy Plume nehledá. */
    suspend fun clearSearchedTags(): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Zapíše chat do historie hledání — volá se po ťuknutí na výsledek. */
    suspend fun addRecentlyFound(chatId: Long): Result<Unit>

    suspend fun clearRecentlyFound(): Result<Unit>

    /** Odebere jeden chat z historie hledání (`removeRecentlyFoundChat`). */
    suspend fun removeRecentlyFound(chatId: Long): Result<Unit>

    /**
     * Odebere člověka z nejčastějších (`removeTopChat`). Telegram ho tam vrátí, až si s ním
     * uživatel zase začne psát často — tak to dělají i oficiální klienti.
     */
    suspend fun removeTopChat(chatId: Long): Result<Unit>

    /** Sponzorovaný chat byl na obrazovce celý (`viewSponsoredChat`); hlásí se jednou. */
    suspend fun reportSponsoredChatView(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Uživatel sponzorovaný chat otevřel (`openSponsoredChat`); hlásí se PŘED otevřením. */
    suspend fun reportSponsoredChatOpen(uniqueId: Long): Result<Unit> = Result.success(Unit)

    /** Krok nahlášení sponzorovaného chatu (`reportSponsoredChat`); `null` = první požadavek. */
    suspend fun reportSponsoredChat(uniqueId: Long, optionId: ReportOptionId?): Result<ReportStep> =
        Result.failure(UnsupportedOperationException())
}
