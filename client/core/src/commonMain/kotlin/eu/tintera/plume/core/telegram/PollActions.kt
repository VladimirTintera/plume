package eu.tintera.plume.core.telegram

/**
 * Hlasování, úpravy a meze anket a seznamů úkolů (odeslání nové ankety je v [ConversationRepository],
 * protože jde s odpovědí, tématem a převodem zprávy).
 */
interface PollActions {
    /**
     * Hlas v anketě. [answerIndexes] jsou pozice odpovědí v PŮVODNÍM pořadí
     * ([PollAnswer.index]), ne v tom, v jakém se ukazují; prázdný seznam hlas zruší.
     *
     * Výsledek dorazí změnou obsahu zprávy ([editedMessages]) — napřed s `isBeingChosen`,
     * po potvrzení se skutečnými počty. Lokálně se nepřepisuje nic.
     */
    suspend fun vote(chatId: Long, messageId: Long, answerIndexes: List<Int>): Result<Unit>

    /** Meze nové ankety (`poll_answer_count_max`, `poll_open_period_max`). */
    suspend fun pollLimits(): PollLimits

    /** Uzavře anketu; smí jen autor (nebo správce), pozná se podle `canBeEdited`. */
    suspend fun stopPoll(chatId: Long, messageId: Long): Result<Unit>

    /**
     * Přidá do ankety vlastní odpověď ([ChatPoll.canAddOption]), případně s přílohou [media]
     * (tytéž druhy jako u odpovědi při zakládání ankety). Novou odpověď přinese úprava obsahu
     * zprávy (`editedMessages`), jako hlas.
     */
    suspend fun addPollOption(chatId: Long, messageId: Long, text: String, media: PollDraftMedia? = null): Result<Unit>

    /**
     * Smaže odpověď z ankety ([PollAnswer.canDelete], id [PollAnswer.id]). Bez odpovědi přijde
     * úprava obsahu zprávy, jako po přidání.
     */
    suspend fun deletePollOption(chatId: Long, messageId: Long, optionId: String): Result<Unit>

    /**
     * Odškrtne úkoly [done] a zruší odškrtnutí u [notDone] v seznamu úkolů ([ChatChecklist]).
     * Jen s Premium; nový stav přinese úprava obsahu zprávy (`editedMessages`), jako hlas v anketě.
     */
    suspend fun markChecklistTasks(chatId: Long, messageId: Long, done: List<Int>, notDone: List<Int>): Result<Unit>

    /** Doplní do seznamu úkoly [tasks] ([ChatChecklist.canAddTasks], jen s Premium). */
    suspend fun addChecklistTasks(chatId: Long, messageId: Long, tasks: List<String>): Result<Unit>

    /**
     * Uloží upravený seznam úkolů ([ChatChecklist], vlastní zpráva s `canBeEdited`). Úkoly se
     * stávajícím id ([ChecklistDraft.taskIds]) si podrží odškrtnutí. Jen s Premium.
     */
    suspend fun editChecklist(chatId: Long, messageId: Long, checklist: ChecklistDraft): Result<Unit>

    /** Meze nového seznamu úkolů od serveru. */
    suspend fun checklistLimits(): ChecklistLimits
}
