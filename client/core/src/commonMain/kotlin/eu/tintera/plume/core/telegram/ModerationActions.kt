package eu.tintera.plume.core.telegram

/**
 * Co správce smí udělat s cizími zprávami a reakcemi: smazat, nahlásit, zablokovat autora.
 */
interface ModerationActions {
    /**
     * Co smí správce supergroupy při smazání [messageIds] udělat s jejich autorem navíc
     * ([senderModerationRights]). `null` = nic: zprávy od víc lidí nebo vlastní, soukromý chat,
     * kanál, základní skupina, chybějící práva.
     */
    suspend fun senderModeration(chatId: Long, messageIds: List<Long>): Result<SenderModeration?>

    /**
     * Smaže cizí zprávy a s jejich autorem udělá, co si správce zaškrtl. Pořadí: napřed
     * nahlášení (zprávy musí ještě existovat), pak smazání jeho nedávných reakcí, vyhození,
     * nakonec mazání — buď všeho od autora, nebo jen [messageIds]. Selhání jednoho kroku další nezastaví; vrátí se první chyba.
     */
    suspend fun deleteAsModerator(
        chatId: Long,
        messageIds: List<Long>,
        userId: Long,
        choice: ModerationChoice,
    ): Result<Unit>

    /**
     * Co smí správce s cizími reakcemi u zprávy (`messageProperties.canDeleteReactions`,
     * `canReportReactions`). Nezjištěno = nic.
     */
    suspend fun reactionModeration(chatId: Long, messageId: Long): ReactionModeration = ReactionModeration()

    /** Smaže všechny reakce odesílatele [senderId] u zprávy (`deleteMessageReactionsFromSender`). */
    suspend fun deleteReactionsFrom(chatId: Long, messageId: Long, senderId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** Nahlásí reakce odesílatele [senderId] u zprávy moderátorům (`reportMessageReactions`). */
    suspend fun reportReactionsFrom(chatId: Long, messageId: Long, senderId: Long): Result<Unit> =
        Result.failure(UnsupportedOperationException())
}
