package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateForumTopic
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.DirectMessagesChatTopic
import dev.g000sha256.tdl.dto.ForumTopic as TdlForumTopic
import dev.g000sha256.tdl.toResult

/**
 * Hranice přečtení a počet nepřečtených v tématu.
 *
 * [lastReadInboxMessageId] 0 = účet v tématu nic nečetl a hranici nezná ani server.
 */
internal data class TopicReadState(val lastReadInboxMessageId: Long, val unreadCount: Int)

/** Zpráva tématu, jak ji potřebuje [unreadSince]: jen id a směr. */
internal data class TopicHistoryEntry(val id: Long, val isOutgoing: Boolean)

/**
 * Stav přečtení tématu, se kterým se dá počítat.
 *
 * **Téma, ve kterém účet ještě nic nečetl, má od serveru `read_inbox_max_id` 0 a počet
 * nepřečtených taky 0** — i s deseti novými zprávami. Týká se tématu, které založil někdo jiný,
 * i všech témat skupiny, kterou účet četl jen jako jeden proud zpráv (stav čtení celého chatu
 * se do témat nepropisuje). TDLib hodnotu přebírá beze změny a tdesktop takový počet schválně
 * neukazuje (`RepliesList::displayedUnreadCount`), takže seznam témat mlčel, zatímco řádek
 * skupiny v seznamu chatů hlásil nepřečtené. Ověřeno na emulátoru 2. 12. 2026.
 *
 * Bez hranice tématu se proto počítá od hranice CELÉHO chatu — tu server vede a počet
 * v seznamu chatů z ní vychází: nepřečtené jsou příchozí zprávy tématu novější než ona
 * (a novější než vlastní poslední zpráva, viz [unreadSince]). Dočítá se jen tehdy, když
 * poslední zpráva tématu za hranicí opravdu leží, takže přečtené téma nic nestojí.
 */
internal suspend fun TdlClient.topicReadState(topic: TdlForumTopic): TopicReadState {
    val known = TopicReadState(topic.lastReadInboxMessageId, topic.unreadCount)
    if (topic.lastReadInboxMessageId != 0L) return known
    val last = topic.lastMessage ?: return known
    val chatReadUpTo = getChat(chatId = topic.info.chatId).toResult().getOrNull()?.lastReadInboxMessageId
        ?: return known
    if (last.isOutgoing) return TopicReadState(maxOf(chatReadUpTo, last.id), 0)
    if (last.id <= chatReadUpTo) return TopicReadState(chatReadUpTo, 0)
    val history = getForumTopicHistory(
        chatId = topic.info.chatId,
        forumTopicId = topic.info.forumTopicId,
        fromMessageId = 0L,
        offset = 0,
        limit = UNREAD_SCAN_LIMIT,
    ).toResult().getOrNull() ?: return known
    return unreadSince(
        newestFirst = history.messages.filterNotNull().map { TopicHistoryEntry(it.id, it.isOutgoing) },
        chatReadUpTo = chatReadUpTo,
    )
}

/**
 * Hranice přečtení a počet nepřečtených pro konverzaci: tématu (i nečteného, viz
 * [topicReadState]), vlákna přímých zpráv, jinak celého chatu.
 */
internal suspend fun TdlClient.conversationReadState(
    chat: Chat,
    forumTopic: TdlForumTopic?,
    directTopic: DirectMessagesChatTopic?,
): TopicReadState = when {
    forumTopic != null -> topicReadState(forumTopic)
    directTopic != null -> TopicReadState(directTopic.lastReadInboxMessageId, directTopic.unreadCount.toInt())
    else -> TopicReadState(chat.lastReadInboxMessageId, chat.unreadCount)
}

/**
 * Nepřečtené příchozí zprávy od nejnovější k hranici chatu [chatReadUpTo]. Vlastní zpráva je
 * hranice taky: kdo v tématu napsal, viděl, na co odpovídá (tak to vede i server).
 */
internal fun unreadSince(newestFirst: List<TopicHistoryEntry>, chatReadUpTo: Long): TopicReadState {
    var unread = 0
    for (message in newestFirst) {
        if (message.id <= chatReadUpTo) break
        if (message.isOutgoing) return TopicReadState(message.id, unread)
        unread++
    }
    return TopicReadState(chatReadUpTo, unread)
}

/**
 * Pro `TelegramClientHolder.changes`: `UpdateForumTopic` jednoho tématu, jen když se od
 * posledního LIŠÍ (jako [changedPerTopic]); mimo téma (`null`) nic. Pamatuje si poslední
 * update, takže se zakládá pro každý odběr znovu (uvnitř `flow { }`).
 *
 * Kdo na update téma čte znovu (`getForumTopic`), bez filtru roztočí smyčku: `getForumTopic`
 * se ptá serveru a TDLib po odpovědi pošle `UpdateForumTopic` i beze změny. V otevřeném tématu
 * tak šlo na server kolem dvanácti dotazů za vteřinu, dokud bylo téma otevřené — a odpověď
 * odeslaná před smazáním konceptu ho v TDLib vrátila zpátky („Koncept:" v řádku tématu po
 * odeslání zprávy).
 */
internal fun forumTopicChanged(chatId: Long, topicId: Int?): (Update) -> Boolean {
    var last: UpdateForumTopic? = null
    return { update ->
        topicId != null && update is UpdateForumTopic && update.chatId == chatId && update.forumTopicId == topicId &&
            (update != last).also { last = update }
    }
}

/** Kolik zpráv tématu se nejvýš projde při dopočtu; víc nepřečtených seznam stejně nerozliší. */
private const val UNREAD_SCAN_LIMIT = 100
