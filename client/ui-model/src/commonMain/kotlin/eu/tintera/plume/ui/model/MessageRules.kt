package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.ui.isSameDayAs

/**
 * Pauza, po které konverzace dostane časový předěl a nový blok bublin. Telefon kreslí předěl,
 * hodinky jen začnou nový blok — dřív po deseti minutách, takže tatáž konverzace měla na
 * hodinkách jiné bloky než na telefonu.
 */
const val TIME_DIVIDER_GAP_SECONDS: Int = 60 * 60

/**
 * Navazuje tahle (novější) zpráva na [older] ve stejném bloku?
 *
 * Stejná strana, stejný odesílatel, stejný den a bez pauzy na časový předěl. Servisní oznámení
 * blok přeruší — kreslí se na střed a tvář nad ním by visela ve vzduchu. Přerušuje ho **z obou
 * stran**: dřív se hlídala jen novější zpráva, takže bublina pod oznámením měla stažené nároží,
 * jako by na něj navazovala.
 */
fun ChatMessage?.continuesBlockOf(older: ChatMessage): Boolean =
    this != null &&
        !isService &&
        !older.isService &&
        isOutgoing == older.isOutgoing &&
        senderId == older.senderId &&
        timestamp.isSameDayAs(older.timestamp) &&
        // Mezi nimi by stál časový předěl, a ten blok ukončuje stejně jako předěl dne.
        timestamp - older.timestamp < TIME_DIVIDER_GAP_SECONDS

/**
 * Délka „0:42", „12:05", „1:02:03" — hlasovka, video, kolečko, hovor. Záporná je nula.
 * Číslice textem pro uživatele nejsou, překlad nepotřebují; `String.format` záměrně ne (je jen
 * na JVM a bere číslice podle jazyka).
 */
fun formatDuration(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total / 60 % 60
    val rest = (total % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
}

/**
 * Reakce po přidání nebo odebrání [emoji] přihlášeným uživatelem — optimisticky, než dorazí
 * update ze serveru. Vlastní avatar u nově přidané reakce zatím neznáme, ukáže se jen počet.
 */
fun List<MessageReaction>.toggled(emoji: String, add: Boolean): List<MessageReaction> {
    val existing = firstOrNull { it.emoji == emoji }
    return when {
        existing == null && add -> this + MessageReaction(emoji, count = 1, isChosen = true)
        existing == null -> this
        add -> map { if (it.emoji == emoji) it.copy(count = it.count + 1, isChosen = true) else it }
        existing.count <= 1 -> filterNot { it.emoji == emoji }
        else -> map { if (it.emoji == emoji) it.copy(count = it.count - 1, isChosen = false) else it }
    }
}
