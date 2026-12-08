package eu.tintera.plume.wear

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.ui.model.conversationPlacements
import eu.tintera.plume.ui.model.albumPrimary
import eu.tintera.plume.ui.model.groupAlbums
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
     *
     * [album] jsou zprávy alba fotek a videí od nejstarší (jedna bublina s mřížkou); u samostatné
     * zprávy jen [message]. [message] je zpráva, ke které se vztahuje popisek, odpověď a nabídka —
     * u alba ta s popiskem, jinak první, jako na telefonu.
     */
    data class Message(
        val message: ChatMessage,
        val joinsPrevious: Boolean,
        val joinsNext: Boolean,
        val readBadge: Boolean,
        val album: List<ChatMessage> = listOf(message),
    ) : ConversationEntry {
        // Klíč podle nejstarší zprávy alba (u samostatné zprávy ona sama), jako na televizi.
        override val key: Any get() = album.first().id
    }
}

/**
 * Zprávy (od nejstarší) proložené předěly dní a s informací o blocích.
 *
 * Místo zprávy mezi sousedy (den, blok, odznak přečtení) počítá `conversationPlacements`
 * z :client:ui-model, totéž jako telefon a televize; hodinky jen z výsledku skládají položky
 * od nejstarší. Čas v bublině není (metadata mimo bublinu), takže ho nesou předěly: předěl dne
 * s časem první zprávy a časový předěl po hodinové pauze.
 *
 * **Album fotek a videí je jedna položka** (`groupAlbums` z :client:ui-model, jako telefon
 * a televize) — dřív bylo album deseti fotek deset bublin pod sebou. Album souborů nebo hudby
 * hodinky neseskupují: jejich řádky v bublině se kreslí po jedné zprávě.
 */
fun conversationEntries(messages: List<ChatMessage>, zone: ZoneId = ZoneId.systemDefault()): List<ConversationEntry> {
    val groups = groupAlbums(messages).flatMap { group ->
        if (group.size > 1 && group.all { it.media is MessageMedia.Photo || it.media is MessageMedia.Video }) listOf(group) else group.map(::listOf)
    }
    // Pravidlo chce položky od nejnovější a zprávy v nich taky; hodinky drží obojí od nejstarší.
    val placements = conversationPlacements(groups.asReversed()) { it.asReversed() }.asReversed()
    return buildList {
        groups.forEachIndexed { index, group ->
            val placement = placements[index]
            val first = group.first()
            if (placement.startsDay) {
                val epochDay = Instant.ofEpochSecond(first.timestamp.toLong()).atZone(zone).toLocalDate().toEpochDay()
                add(ConversationEntry.Day(first.timestamp, epochDay))
            }
            if (placement.startsTimeGap) add(ConversationEntry.Time(first.timestamp, first.id))
            add(
                ConversationEntry.Message(
                    // Hlavní zpráva alba (popisek, reakce, nabídka) — `albumPrimary`, jako telefon a TV.
                    message = albumPrimary(group),
                    joinsPrevious = placement.joinsOlder,
                    joinsNext = placement.joinsNewer,
                    readBadge = placement.readBadge,
                    album = group,
                ),
            )
        }
    }
}
