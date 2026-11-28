package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.isSameDayAs

/**
 * Místo položky konverzace mezi sousedy — totéž na telefonu, televizi i hodinkách.
 *
 * Kreslí si to každá platforma po svém (předěl nad zprávou, stažený roh bubliny, odznak pod ní),
 * ale CO kde je, se rozhoduje jednou ([conversationPlacements]). Dřív to měl telefon
 * v `conversationItems()`, televize v `Entry` a hodinky v `ConversationEntry`, každá s jinými
 * okraji (hodinky bloky po deseti minutách, televize bez časových předělů).
 */
data class ConversationPlacement(
    /** Položkou začíná nový den — nad ní patří předěl dne. U nejstarší načtené vždy. */
    val startsDay: Boolean,
    /**
     * Pauza od starší položky aspoň [TIME_DIVIDER_GAP_SECONDS] ve stejném dni — nad ní patří
     * časový předěl. Na přelomu dne ne: čas nese předěl dne a dva předěly nad sebou by nic nedodaly.
     */
    val startsTimeGap: Boolean,
    /** Navazuje na starší položku ve stejném bloku (stejný odesílatel a strana, bez předělu). */
    val joinsOlder: Boolean,
    /** Novější položka na ni navazuje ve stejném bloku. */
    val joinsNewer: Boolean,
    /** Hlásí „přečteno" (pravidlo [readBadgeItems]). */
    val readBadge: Boolean,
)

/**
 * Místa položek konverzace, ve stejném pořadí jako [items].
 *
 * [items] jdou **od nejnovější** (jako seznam konverzace); televize a hodinky, které drží zprávy
 * od nejstarší, předají `asReversed()`. Generické nad položkou platformy (řádek telefonu, skupina
 * alba na televizi, zpráva na hodinkách) — [messagesOf] vrací zprávy položky, taky od nejnovější
 * (album jich má víc, `groupAlbums` pořadí zachová).
 *
 * - **Den a pauza** se měří od nejstarší zprávy položky k nejnovější zprávě starší položky: album
 *   se posílá naráz, ale jeho zprávy můžou mít o sekundu jiný čas.
 * - **Blok** je [continuesBlockOf] nad nejnovějšími zprávami sousedů (strana, odesílatel
 *   a servisnost jsou v albu stejné). Za předělem dne nebo času začíná nový blok, i když píše
 *   tentýž člověk; servisní oznámení blok přeruší z obou stran.
 * - [revealedMessageId]: zpráva, u které si odznak přečtení vyžádal uživatel (telefon ťuknutím).
 */
fun <T> conversationPlacements(
    items: List<T>,
    revealedMessageId: Long? = null,
    messagesOf: (T) -> List<ChatMessage>,
): List<ConversationPlacement> {
    val badges = readBadgeItems(items, revealedMessageId, messagesOf)
    return items.mapIndexed { index, item ->
        val messages = messagesOf(item)
        val newest = messages.first()
        val oldest = messages.last()
        // Seznam jde od nejnovější: starší soused je o index VÝŠ, novější o index níž.
        val olderNewest = items.getOrNull(index + 1)?.let { messagesOf(it).first() }
        val newerNewest = items.getOrNull(index - 1)?.let { messagesOf(it).first() }
        val startsDay = olderNewest == null || !olderNewest.timestamp.isSameDayAs(oldest.timestamp)
        val startsTimeGap = !startsDay && olderNewest != null &&
            oldest.timestamp - olderNewest.timestamp >= TIME_DIVIDER_GAP_SECONDS
        ConversationPlacement(
            startsDay = startsDay,
            startsTimeGap = startsTimeGap,
            joinsOlder = !startsDay && !startsTimeGap && olderNewest != null && newest.continuesBlockOf(olderNewest),
            joinsNewer = newerNewest.continuesBlockOf(newest),
            readBadge = badges.any { it === item },
        )
    }
}
