package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.CollapsedCommunity

/**
 * Chaty sbalených komunit ([communities]) nahradí v seznamu jedna položka za komunitu
 * (`toggleCommunityAreChatsCollapsed`; TDLib dává jen příznak, položku skládá klient).
 *
 * - **Položka stojí na místě nejvýš položeného chatu komunity** — seznam je seřazený podle
 *   `order`, takže je to chat s nejčerstvější zprávou, a je-li některý připnutý, je komunita
 *   mezi připnutými.
 * - **Náhled je jeho poslední zpráva** s názvem chatu místo odesílatele („Chat: zpráva"),
 *   nepřečtené a zmínky jsou součet přes všechny chaty komunity v seznamu.
 * - **Ztlumená je, jen když jsou ztlumené všechny** — jinak by odznak sliboval ticho, které
 *   neplatí.
 * - **Id je umělé** ([communityRowId]) — s chatem se nesmí plést. Komunita s jediným chatem
 *   v seznamu se sbalí taky: volba se týká komunity, ne počtu chatů.
 */
fun collapseCommunities(chats: List<ChatSummary>, communities: Map<Long, CollapsedCommunity>): List<ChatSummary> {
    if (communities.isEmpty()) return chats
    val communityOf = HashMap<Long, CollapsedCommunity>()
    communities.values.forEach { community -> community.chatIds.forEach { communityOf[it] = community } }
    val members = chats.filter { it.id in communityOf }.groupBy { communityOf.getValue(it.id).id }
    if (members.isEmpty()) return chats
    val placed = HashSet<Long>()
    return chats.mapNotNull { chat ->
        val community = communityOf[chat.id] ?: return@mapNotNull chat
        if (!placed.add(community.id)) return@mapNotNull null
        communityRow(community, members.getValue(community.id))
    }
}

/** Položka komunity z jejích chatů v seznamu ([chats], první je nejvýš). */
private fun communityRow(community: CollapsedCommunity, chats: List<ChatSummary>): ChatSummary {
    val top = chats.first()
    return top.copy(
        id = communityRowId(community.id),
        title = community.name,
        avatarFileId = community.photoFileId,
        avatarColorId = community.id,
        kind = ChatKind.Group,
        unreadCount = chats.sumOf { it.unreadCount },
        unreadMentionCount = chats.sumOf { it.unreadMentionCount },
        unreadReactionCount = chats.sumOf { it.unreadReactionCount },
        unreadPollVoteCount = chats.sumOf { it.unreadPollVoteCount },
        isMarkedAsUnread = chats.any { it.isMarkedAsUnread },
        isMuted = chats.all { it.isMuted },
        lastMessageSender = top.title,
        lastMessageShowsSender = true,
        lastMessageOutgoing = false,
        lastMessageSendState = null,
        presence = null,
        activity = null,
        draft = null,
        isSecret = false,
        verification = null,
        emojiStatus = null,
        isForum = false,
        botTopicSidebar = false,
        isDirectMessages = false,
        sponsor = null,
        community = community,
    )
}

/**
 * Umělé id položky komunity: u dna rozsahu `Long`, kam žádné id chatu nesahá (soukromé chaty
 * kladné, skupiny a tajné chaty jen do −10¹³).
 */
fun communityRowId(communityId: Long): Long = Long.MIN_VALUE + communityId
