package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Uvítací zprávy skupiny: seznam, přidání a smazání.
 */
interface WelcomeMessageActions {
    /**
     * Uvítací zprávy chatu pro nové členy, od první po poslední (`loadChatWelcomeMessages`
     * a `updateChatWelcomeMessages`). Tok se ozve po načtení a po každé změně, i z jiného
     * zařízení. Jen pro vlastníka a správce s právem ([ChatEditRights.canManageWelcomeMessages]).
     */
    fun welcomeMessages(chatId: Long): Flow<List<WelcomeMessage>> = emptyFlow()

    /** Přidá uvítací zprávu s textem [text] (`addChatWelcomeMessage`). */
    suspend fun addWelcomeMessage(chatId: Long, text: String): Result<Unit> = Result.failure(UnsupportedOperationException())

    /** Smaže uvítací zprávu [id] (`deleteChatWelcomeMessage`). */
    suspend fun deleteWelcomeMessage(chatId: Long, id: Int): Result<Unit> = Result.failure(UnsupportedOperationException())
}
