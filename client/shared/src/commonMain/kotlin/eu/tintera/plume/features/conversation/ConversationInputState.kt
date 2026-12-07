package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ChatReplyMarkup
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.MentionCandidate
import eu.tintera.plume.core.telegram.SenderInfo

/** Členové napovídaní ke zmínce, a ke kterému dotazu patří. */
data class MentionSuggestions(val query: String, val candidates: List<MentionCandidate>)

/** Dříve použité hashtagy (bez `#`) napovídané k rozepsanému `#…`, a ke kterému dotazu patří. */
data class HashtagSuggestions(val query: String, val hashtags: List<String>)

/**
 * Text, který má obrazovka vložit do vstupního pole.
 *
 * [onlyIfEmpty] u konceptu z TDLib: než dorazí, mohl uživatel začít psát a přepsat mu to by bylo
 * horší než o koncept přijít. Úprava zprávy a návrat z ní pole naopak přepisují vždycky.
 */
data class InputFill(
    val text: String,
    val onlyIfEmpty: Boolean,
    /** Ruční formátování [text] (koncept, upravovaná zpráva). */
    val formats: List<FormatSpan> = emptyList(),
)

/** Otevřený výběr člena: dotaz a nalezení členové. */
data class MemberPicker(val query: String = "", val members: List<SenderInfo> = emptyList(), val loading: Boolean = true)

/** Odpověď na zprávu [messageId] z chatu [chatTitle] — pruh nad polem ho jmenuje místo tohoto chatu. */
data class ReplyElsewhere(val messageId: Long, val chatTitle: String?)

/**
 * Nápověda do prázdného pole, kterou si přeje bot; `null` = výchozí. U vynucené odpovědi jen
 * tehdy, když se opravdu odpovídá na tu zprávu — jinak by nápověda mluvila o něčem jiném.
 */
val ConversationState.inputPlaceholder: String?
    get() = when (val markup = replyMarkup) {
        is ChatReplyMarkup.Keyboard -> markup.placeholder.ifEmpty { null }
        is ChatReplyMarkup.ForceReply -> markup.placeholder.takeIf { it.isNotEmpty() && replyingTo?.id == markup.messageId }
        null -> null
    }

internal fun ConversationState.replyConsumedBy(sent: ReplyRequest): Boolean =
    replyingTo?.id == sent.messageId
