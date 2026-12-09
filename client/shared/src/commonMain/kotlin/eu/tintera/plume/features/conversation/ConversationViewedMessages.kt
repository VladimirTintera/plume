package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.unreadMarkedIds
import eu.tintera.plume.core.telegram.viewedMessageIds

/** Zprávy, jejichž zhlédnutí něco přečte (`unreadMarkedIds` z `core`, jako televize a hodinky). */
internal fun ConversationState.unreadMarkedIds(): Set<Long> = unreadMarkedIds(messages)

/**
 * Které zprávy z viditelných položek ([visibleKeys] jsou KLÍČE, ne id) se hlásí jako zhlédnuté.
 * Pravidlo je `viewedMessageIds` z `core`, společné s televizí a hodinkami; tady jen dodá
 * klíče položek a hranici nepřečtených ([ConversationState.unreadBoundaryId]).
 */
internal fun ConversationState.messagesToView(visibleKeys: Set<Long>): List<Long> =
    viewedMessageIds(messages, visibleKeys, unreadBoundaryId, ::keyOf)
