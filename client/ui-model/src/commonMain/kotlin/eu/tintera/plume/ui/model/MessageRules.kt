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

/**
 * Sousední zprávy téhož alba v jedné skupině (pořadí zachované). Jen **sousední**: album se
 * odesílá naráz a jeho zprávy mají po sobě jdoucí id, takže mezi ně nic nepatří; kdyby se tam
 * přesto něco dostalo, rozdělí se album na dvě skupiny — lepší než přeskládat pořadí zpráv.
 * Na hraně načtené historie může být album jen z části; dotažením starší stránky se k němu
 * zbytek připojí. Telefon z nich skládá řádky konverzace, televize bubliny a karty feedu.
 */
fun groupAlbums(messages: List<ChatMessage>): List<List<ChatMessage>> {
    val groups = ArrayList<List<ChatMessage>>(messages.size)
    var current = ArrayList<ChatMessage>()
    for (message in messages) {
        val album = message.mediaAlbumId
        val continuesAlbum = album != 0L && current.isNotEmpty() && current.last().mediaAlbumId == album
        if (!continuesAlbum && current.isNotEmpty()) {
            groups += current
            current = ArrayList()
        }
        current += message
    }
    if (current.isNotEmpty()) groups += current
    return groups
}

/**
 * Hlavní zpráva položky — u alba ta, ke které se vztahuje popisek, nabídka, úprava, odpověď
 * a citace, u samostatné zprávy ona sama. Telefon, televize i hodinky (televize dřív brala
 * nejstarší zprávu, takže v nabídce alba s popiskem u druhé fotky ukazovala „Fotka").
 *
 * Ta s popiskem — tu uživatel vidí jako „text alba"; bez popisku nejstarší. **Reakce ne**: ty
 * patří [albumReactionMessage]. [album] v libovolném pořadí: rozhoduje id, zprávy alba mají id
 * po sobě jdoucí.
 */
fun albumPrimary(album: List<ChatMessage>): ChatMessage =
    album.filter { it.text.isNotBlank() }.minByOrNull { it.id } ?: album.minBy { it.id }

/**
 * Zpráva, která nese reakce položky: u alba NEJSTARŠÍ, ať je popisek u kterékoli fotky.
 *
 * **Server reakce alba drží na nejstarší zprávě**, ať se reaguje na kteroukoli: ověřeno
 * 8. 12. 2026 aktualizací `message_reaction` testovacího bota — reakce poslaná z televize
 * i z prohlížeče na telefonu na fotku s popiskem (druhou) přistála na první. Telefon dřív
 * četl reakce ze zprávy s popiskem, a u takového alba tak neukázal žádnou, ani od oficiálních
 * klientů.
 */
fun albumReactionMessage(album: List<ChatMessage>): ChatMessage = album.minBy { it.id }

/**
 * Kam poslat reakci na zprávu [messageId] (a odkud číst, kdo reagoval): u alba na jeho
 * nejstarší zprávu v [messages] ([albumReactionMessage]), jinak na ni samotnou. Okamžitá
 * změna v zobrazení se tak trefí do zprávy, ze které se reakce kreslí.
 */
fun reactionTargetId(messages: List<ChatMessage>, messageId: Long): Long = albumMemberIds(messages, messageId).min()

/**
 * Zprávy, za které stojí zpráva [messageId] z [messages]: u alba všechny jeho zprávy (stejné
 * `mediaAlbumId`), jinak jen ona. **Mazat i přeposílat se má album celé** — jinak by v bublině
 * zůstal zbytek mřížky. Telefon, televize i hodinky (hodinky dřív mazaly jen jednu fotku alba);
 * [messages] dodá klient — načtená historie, nebo okolí zprávy ([ALBUM_MAX_SIZE]).
 */
fun albumMemberIds(messages: List<ChatMessage>, messageId: Long): List<Long> {
    val album = messages.firstOrNull { it.id == messageId }?.mediaAlbumId ?: return listOf(messageId)
    if (album == 0L) return listOf(messageId)
    return messages.filter { it.mediaAlbumId == album }.map { it.id }.ifEmpty { listOf(messageId) }
}

/** Kolik zpráv nejvýš má album (Telegram); okolí zprávy o tolika na obě strany ho pokryje celé. */
const val ALBUM_MAX_SIZE: Int = 10

/**
 * Strop odznaku nepřečtených na telefonu, desktopu, televizi a ve widgetu: čtyřmístné číslo by
 * odznak roztáhlo přes čas v řádku a do pruhu témat se nevejde. Hodinky mají vlastní, menší.
 */
const val UNREAD_BADGE_MAX = 999

/**
 * Text odznaku nepřečtených: počet, nad [maxCount] „99+". Strop je věc místa (hodinky 99,
 * jinde [UNREAD_BADGE_MAX]) — proto parametr, ne konstanta v každé kopii.
 */
fun unreadBadgeText(count: Int, maxCount: Int? = null): String =
    if (maxCount != null && count > maxCount) "$maxCount+" else count.toString()
