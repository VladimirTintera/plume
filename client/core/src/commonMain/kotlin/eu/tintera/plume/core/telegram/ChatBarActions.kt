package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Pruh nad konverzací (spam, přidat do kontaktů, sdílet číslo, firemní bot), blokování odesílatelů,
 * nahlášení chatu a kontakty z něj.
 */
interface ChatBarActions {
    /**
     * Pruh nad konverzací, živě (`UpdateChatActionBar`); `null` = žádný (viz [ChatBar]).
     */
    fun chatBar(chatId: Long): Flow<ChatBar?>

    /** Zavře pruh nad konverzací napořád (`removeChatActionBar`). */
    suspend fun dismissChatBar(chatId: Long): Result<Unit>

    /** Nasdílí vlastní telefonní číslo protějšku, který ho nevidí ([SharePhoneBar]). */
    suspend fun sharePhoneNumber(chatId: Long): Result<Unit>

    /** Přidá protějšek soukromého chatu do kontaktů pod jménem, které má v Telegramu. */
    suspend fun addToContacts(chatId: Long): Result<Unit>

    /** Odebere uživatele [userId] z adresáře účtu (`removeContacts`); chat s ním zůstane. */
    suspend fun removeContact(userId: Long): Result<Unit>

    /**
     * Pruh firemního bota (`updateChatBusinessBotManageBar`, jen účty s Telegram Business):
     * bot, který za uživatele odpovídá v tomhle chatu; `null` = žádný.
     */
    fun businessBotBar(chatId: Long): Flow<BusinessBotBar?> = kotlinx.coroutines.flow.flowOf(null)

    /** Pozastavit / obnovit firemního bota v chatu (`toggleBusinessConnectedBotChatIsPaused`). */
    suspend fun setBusinessBotPaused(chatId: Long, paused: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Firemní bot v chatu přestane odpovídat napořád (`removeBusinessConnectedBotFromChat`):
     * chat přibude mezi vyloučené v nastavení Business.
     */
    suspend fun removeBusinessBotFromChat(chatId: Long): Result<Unit> = Result.failure(UnsupportedOperationException())

    /**
     * Zablokuje protějšek soukromého chatu, nebo blokování zruší (`setMessageSenderBlockList`).
     *
     * Blokovaný nenapíše ani nezavolá; u bota je to zároveň jeho zastavení. Chat v seznamu
     * ZŮSTÁVÁ — blokování a mazání jsou dvě různé věci a nabídka je nabízí každou zvlášť.
     */
    suspend fun setBlocked(chatId: Long, blocked: Boolean): Result<Unit>

    /**
     * Zablokuje odesílatele, nebo blokování zruší — podle [BlockedSender.id], tedy bez chatu.
     * Seznam blokovaných nese i ty, se kterými uživatel chat smazal; [setBlocked] by na ně
     * nedosáhl, protože stojí na chatu.
     */
    suspend fun setSenderBlocked(senderId: Long, blocked: Boolean): Result<Unit>

    /**
     * Stránka blokovaných odesílatelů (`getBlockedMessageSenders`, hlavní seznam blokování).
     * Blokovat jde i chat (kanál, skupinu), ne jen člověka — proto odesílatel, ne uživatel.
     */
    suspend fun blockedSenders(offset: Int, limit: Int): Result<BlockedSendersPage>

    /**
     * Zablokování a odblokování odkudkoli, i z jiného zařízení (`updateChatBlockList`).
     * [BlockChange.chatId] je u člověka zároveň id uživatele.
     */
    fun blockChanges(): Flow<BlockChange> = emptyFlow()

    /**
     * Jeden krok nahlášení chatu moderátorům Telegramu (`reportChat`).
     *
     * Je to PRŮVODCE, ne jedno volání: na úvodní prázdný [ReportRequest] server odpoví, co chce
     * dál — volbu důvodu, text, nebo zprávy —, a teprve po posledním kroku vrátí
     * [ReportStep.Done]. Jen chat se spamovým action barem ([SpamActions.reportsSpamDirectly])
     * nahlásí jako spam hned úvodní požadavek.
     */
    suspend fun report(chatId: Long, request: ReportRequest): Result<ReportStep>
}
