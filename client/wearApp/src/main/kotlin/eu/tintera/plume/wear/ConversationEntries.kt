package eu.tintera.plume.wear

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.ui.model.continuesBlockOf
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
     * Zpráva. [joinsPrevious] / [joinsNext]: navazuje na starší / novější zprávu ve stejném bloku
     * (stejný odesílatel a strana, stejný den, bez pauzy na časový předěl) — podle toho se kreslí těsněji,
     * se staženým rohem a bez opakovaného jména.
     */
    data class Message(val message: ChatMessage, val joinsPrevious: Boolean, val joinsNext: Boolean) : ConversationEntry {
        override val key: Any get() = message.id
    }
}

/** Zprávy (od nejstarší) proložené předěly dní a s informací o blocích. */
fun conversationEntries(messages: List<ChatMessage>, zone: ZoneId = ZoneId.systemDefault()): List<ConversationEntry> {
    val days = messages.map { Instant.ofEpochSecond(it.timestamp.toLong()).atZone(zone).toLocalDate().toEpochDay() }
    // Blok jako na telefonu (`continuesBlockOf` z :client:ui-model): stejný odesílatel a strana,
    // stejný den, pauza kratší než časový předěl (hodina; hodinky dřív končily po deseti minutách).
    fun joins(newer: Int, older: Int): Boolean = messages[newer].continuesBlockOf(messages[older])
    return buildList {
        messages.forEachIndexed { index, message ->
            if (index == 0 || days[index] != days[index - 1]) add(ConversationEntry.Day(message.timestamp, days[index]))
            add(
                ConversationEntry.Message(
                    message,
                    joinsPrevious = index > 0 && joins(index, index - 1),
                    joinsNext = index < messages.lastIndex && joins(index + 1, index),
                ),
            )
        }
    }
}
