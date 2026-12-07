package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateChatUnreadMentionCount
import dev.g000sha256.tdl.dto.UpdateChatUnreadPollVoteCount
import dev.g000sha256.tdl.dto.UpdateChatUnreadReactionCount
import dev.g000sha256.tdl.dto.UpdateMessageContainsUnreadPollVotes
import dev.g000sha256.tdl.dto.UpdateMessageMentionRead
import dev.g000sha256.tdl.dto.UpdateMessageUnreadReactions

/** Počet nepřečtených zmínek, reakcí nebo hlasů v anketách, jak ho nese update. */
internal sealed interface UnreadCounter {
    /** Zapíše počet do jeho úložiště v [stores]. */
    fun storeIn(stores: ChatStores, chatId: Long)

    data class Mentions(val count: Int) : UnreadCounter {
        override fun storeIn(stores: ChatStores, chatId: Long) = stores.mentions.set(chatId, count)
    }

    data class Reactions(val count: Int) : UnreadCounter {
        override fun storeIn(stores: ChatStores, chatId: Long) = stores.reactions.set(chatId, count)
    }

    data class PollVotes(val count: Int) : UnreadCounter {
        override fun storeIn(stores: ChatStores, chatId: Long) = stores.pollVotes.set(chatId, count)
    }
}

/**
 * Chat a počet, nebo `null`, když update žádný nenese.
 *
 * Každý počet nesou DVA updaty: jen počet (`UpdateChatUnread…Count`) a změna u jedné zprávy
 * i s novým počtem. Oba píšou totéž pole, takže se musí zpracovat jedním odběrem v pořadí od
 * TDLib — dokud byly sloučené `merge` ze dvou proudů, mohl starší počet přepsat novější
 * a odznak zmínky by po přečtení zůstal svítit (viz „Akce nad chatem" v
 * `docs/poznatky/seznam-chatu.md`).
 */
internal fun Update.unreadCounter(): Pair<Long, UnreadCounter>? = when (this) {
    is UpdateChatUnreadMentionCount -> chatId to UnreadCounter.Mentions(unreadMentionCount)
    is UpdateMessageMentionRead -> chatId to UnreadCounter.Mentions(unreadMentionCount)
    is UpdateChatUnreadReactionCount -> chatId to UnreadCounter.Reactions(unreadReactionCount)
    is UpdateMessageUnreadReactions -> chatId to UnreadCounter.Reactions(unreadReactionCount)
    is UpdateChatUnreadPollVoteCount -> chatId to UnreadCounter.PollVotes(unreadPollVoteCount)
    is UpdateMessageContainsUnreadPollVotes -> chatId to UnreadCounter.PollVotes(unreadPollVoteCount)
    else -> null
}
