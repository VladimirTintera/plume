package eu.tintera.plume.core.navigation

/** Chat k otevření nad konverzací; s [messageId] se v něm skočí na zprávu. */
data class ChatTarget(
    val chatId: Long,
    val messageId: Long? = null,
    /** Vlákno komentářů v [chatId] (kořenová zpráva); `null` = celý chat. */
    val threadId: Long? = null,
    /** Téma skupiny s tématy; `null` = celý chat. */
    val topicId: Int? = null,
    /**
     * Skupina s tématy bez určeného tématu ani zprávy: otevře se seznam témat, ne konverzace —
     * stejně jako ze seznamu chatů. Zjišťuje ViewModel konverzace (`ConversationViewModel.openTarget`).
     */
    val forum: Boolean = false,
)
