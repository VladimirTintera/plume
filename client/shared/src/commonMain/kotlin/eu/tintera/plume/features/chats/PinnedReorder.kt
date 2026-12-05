package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.movedByKey
import eu.tintera.plume.core.ui.pinnedOrderToSend

/**
 * Režim uspořádání připnutých chatů jedné složky: [chats] v pořadí, které uživatel právě skládá.
 * Složka se drží zvlášť — připnutí patří složce, a co se uloží, musí jít do té, ve které se
 * skládalo.
 */
data class PinnedReorder(
    val folder: ChatFolder,
    val chats: List<ChatSummary>,
    val busy: Boolean = false,
)

/**
 * Připnuté chaty seznamu v pořadí od TDLib. Sponzorovaný chat mezi ně nepatří — stojí nad nimi
 * zvlášť a připnutý není (viz [chatGroups]).
 */
fun pinnedChats(chats: List<ChatSummary>): List<ChatSummary> =
    chats.filter { it.isPinned && it.sponsor == null }

/** Pořadí jde měnit, jen když je co přeskládat. */
fun canReorderPinned(chats: List<ChatSummary>): Boolean = pinnedChats(chats).size >= 2

/** Seznam s chatem [fromId] na místě chatu [toId] ([movedByKey]). */
fun List<ChatSummary>.movedChat(fromId: Long, toId: Long): List<ChatSummary> = movedByKey(fromId, toId) { it.id }

/** Pořadí připnutých chatů k odeslání (`setPinnedChats`), srovnané s tím, co je připnuté teď ([pinnedOrderToSend]). */
fun pinnedOrderToSave(reordered: List<Long>, current: List<Long>): List<Long> = pinnedOrderToSend(reordered, current)
