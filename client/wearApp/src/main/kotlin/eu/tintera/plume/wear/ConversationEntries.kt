package eu.tintera.plume.wear

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.ui.model.conversationPlacements
import java.time.Instant
import java.time.ZoneId

/** Položka konverzace na hodinkách: předěl dne, nebo zpráva se svým místem v bloku. */
sealed interface ConversationEntry {
    val key: Any

    /**
     * Předěl nad první zprávou dne. Klíč je číslo dne, ne id zprávy: dočtením starší historie
     * téhož dne by se první zpráva změnila, předěl by dostal nový klíč a seznam by ztratil kotvu.
     */
    data class Day(val timestamp: Int, val epochDay: Long) : ConversationEntry {
        override val key: Any get() = "day-$epochDay"
    }

    /**
     * Časový předěl po pauze aspoň hodinu ve stejném dni (`startsTimeGap`, jako na telefonu). Čas
     * v bublině na hodinkách není, takže ho nesou předěly; klíč je id zprávy pod ním.
     */
    data class Time(val timestamp: Int, val messageId: Long) : ConversationEntry {
        override val key: Any get() = "time-$messageId"
    }

    /**
     * Zpráva. [joinsPrevious] / [joinsNext]: navazuje na starší / novější zprávu ve stejném bloku
     * (stejný odesílatel a strana, stejný den, bez pauzy na časový předěl) — podle toho se kreslí
     * těsněji, se staženým rohem a bez opakovaného jména. [readBadge]: hlásí „přečteno".
     */
    data class Message(
        val message: ChatMessage,
        val joinsPrevious: Boolean,
        val joinsNext: Boolean,
        val readBadge: Boolean,
    ) : ConversationEntry {
        override val key: Any get() = message.id
    }
}

/**
 * Zprávy (od nejstarší) proložené předěly dní a s informací o blocích.
 *
 * Místo zprávy mezi sousedy (den, blok, odznak přečtení) počítá `conversationPlacements`
 * z :client:ui-model, totéž jako telefon a televize; hodinky jen z výsledku skládají položky
 * od nejstarší. Čas v bublině není (metadata mimo bublinu), takže ho nesou předěly: předěl dne
 * s časem první zprávy a časový předěl po hodinové pauze.
 */
fun conversationEntries(messages: List<ChatMessage>, zone: ZoneId = ZoneId.systemDefault()): List<ConversationEntry> {
    // Pravidlo chce seznam od nejnovější, hodinky ho drží od nejstarší.
    val placements = conversationPlacements(messages.asReversed()) { listOf(it) }.asReversed()
    return buildList {
        messages.forEachIndexed { index, message ->
            val placement = placements[index]
            if (placement.startsDay) {
                val epochDay = Instant.ofEpochSecond(message.timestamp.toLong()).atZone(zone).toLocalDate().toEpochDay()
                add(ConversationEntry.Day(message.timestamp, epochDay))
            }
            if (placement.startsTimeGap) add(ConversationEntry.Time(message.timestamp, message.id))
            add(
                ConversationEntry.Message(
                    message,
                    joinsPrevious = placement.joinsOlder,
                    joinsNext = placement.joinsNewer,
                    readBadge = placement.readBadge,
                ),
            )
        }
    }
}
