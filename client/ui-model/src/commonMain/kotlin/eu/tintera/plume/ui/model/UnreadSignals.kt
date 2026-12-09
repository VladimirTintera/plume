package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.alternate_email_24dp
import eu.tintera.plume.resources.ballot_24dp
import eu.tintera.plume.resources.chats_awaiting_reply
import eu.tintera.plume.resources.chats_unread_mention
import eu.tintera.plume.resources.chats_unread_poll_vote
import eu.tintera.plume.resources.chats_unread_reaction
import eu.tintera.plume.resources.favorite_filled_24dp
import eu.tintera.plume.resources.reply_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** Proč je v chatu nebo tématu něco nepřečteného, i když to počet neřekne. Pořadí = pořadí v řadě. */
enum class UnreadMark(val icon: DrawableResource, val label: StringResource) {
    PollVote(Res.drawable.ballot_24dp, Res.string.chats_unread_poll_vote),
    Reaction(Res.drawable.favorite_filled_24dp, Res.string.chats_unread_reaction),
    Mention(Res.drawable.alternate_email_24dp, Res.string.chats_unread_mention),
    AwaitingReply(Res.drawable.reply_24dp, Res.string.chats_awaiting_reply),
}

/**
 * Co o nepřečteném říkají odznaky vpravo v řádku chatu nebo tématu — JEDNO pravidlo pro telefon
 * a televizi (kreslí si je každý po svém). Dřív ho měl jen telefon v composable `UnreadBadgeRow`
 * a televize ukazovala jen počet: zmínku ve skupině se stovkou nepřečtených v ní nebylo poznat.
 *
 * - [marks]: hlasování v anketě, reakce, zmínka, čeká na odpověď — v tomhle pořadí, počet stojí
 *   za nimi u kraje. Zmínka a reakce mají vlastní odznak, protože se v počtu ztratí.
 * - [countMuted]: ztlumený chat má neutrální jen počet — zprávy tam jsou, ale nevolají. Zmínka
 *   a reakce míří na uživatele a TDLib na ně upozorní i ve ztlumeném chatu, takže akcent drží.
 * - [marksMuted]: „tichý" řádek (odložený chat) ztlumí všechno.
 * - [markedOnly]: chat ručně označený jako nepřečtený, bez počtu i značek. Telefon ho nese
 *   tučným názvem (řada odznaků je prázdná), televize tečkou.
 */
data class UnreadSignals(
    val marks: List<UnreadMark>,
    val count: Int,
    val countMuted: Boolean,
    val marksMuted: Boolean,
    val markedOnly: Boolean = false,
) {
    /** V řadě odznaků není nic (ručně označený chat bez počtu ji nemá, viz [markedOnly]). */
    val isEmpty: Boolean get() = marks.isEmpty() && count == 0
}

/** [UnreadSignals] z počtů; [quiet] = tichý řádek (odložený chat), ztlumí i značky. */
fun unreadSignals(
    count: Int,
    pollVote: Boolean = false,
    reaction: Boolean = false,
    mention: Boolean = false,
    awaitingReply: Boolean = false,
    countMuted: Boolean = false,
    quiet: Boolean = false,
    markedUnread: Boolean = false,
): UnreadSignals {
    val marks = buildList {
        if (pollVote) add(UnreadMark.PollVote)
        if (reaction) add(UnreadMark.Reaction)
        if (mention) add(UnreadMark.Mention)
        if (awaitingReply) add(UnreadMark.AwaitingReply)
    }
    return UnreadSignals(
        marks = marks,
        count = count.coerceAtLeast(0),
        countMuted = quiet || countMuted,
        marksMuted = quiet,
        markedOnly = markedUnread && count <= 0 && marks.isEmpty(),
    )
}

/** [UnreadSignals] chatu ze seznamu: ztlumený chat má neutrální jen počet. */
fun ChatSummary.unreadSignals(awaitingReply: Boolean = false, quiet: Boolean = false): UnreadSignals = unreadSignals(
    count = unreadCount,
    pollVote = unreadPollVoteCount > 0,
    reaction = unreadReactionCount > 0,
    mention = unreadMentionCount > 0,
    awaitingReply = awaitingReply,
    countMuted = isMuted,
    quiet = quiet,
    markedUnread = isMarkedAsUnread,
)
