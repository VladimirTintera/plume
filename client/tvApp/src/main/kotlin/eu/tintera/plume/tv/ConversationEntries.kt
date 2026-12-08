package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.conversationPlacements
import eu.tintera.plume.ui.model.albumPrimary
import eu.tintera.plume.ui.model.groupAlbums
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.asDayLabel
import java.time.Instant
import java.time.ZoneId

/** Položka konverzace: zpráva, nebo předěl dne (klíč je den, ať dočtení historie nezmění kotvu). */
internal sealed interface Entry {
    val key: Any

    data class Day(val timestamp: Int, val epochDay: Long) : Entry {
        override val key: Any get() = "day-$epochDay"
    }

    /**
     * Zpráva, nebo album ([album] má víc zpráv se stejným `mediaAlbumId`, od nejstarší) jako jedna
     * bublina. [readBadge]: hlásí „přečteno".
     */
    data class Message(
        val album: List<ChatMessage>,
        override val key: Any,
        val readBadge: Boolean = false,
        /** Navazuje na starší / novější zprávu téhož bloku (`conversationPlacements`). */
        val joinsOlder: Boolean = false,
        val joinsNewer: Boolean = false,
    ) : Entry {
        /** Popisek, reakce, odpověď a nabídka patří hlavní zprávě alba (`albumPrimary`, jako telefon). */
        val primary: ChatMessage get() = albumPrimary(album)
    }
}

/** Sousední zprávy téhož alba v jedné bublině (`groupAlbums` z :client:ui-model, jako telefon). */
internal fun albums(messages: List<ChatMessage>): List<List<ChatMessage>> = groupAlbums(messages)

/**
 * Zprávy od nejnovější, s předělem dne za poslední (v čase první) zprávou každého dne.
 *
 * Místo položky mezi sousedy (začátek dne, odznak přečtení) počítá `conversationPlacements`
 * z :client:ui-model, totéž jako telefon a hodinky. Bloky a časové předěly televize zatím
 * nekreslí (bubliny mají pevný tvar, čas ukazuje zaostřená zpráva).
 */
internal fun conversationEntries(messages: List<ChatMessage>, keyOf: (Long) -> Long): List<Entry> {
    val zone = ZoneId.systemDefault()
    val newestFirst = albums(messages).asReversed()
    // Skupina alba jde od nejstarší, pravidlo chce zprávy položky od nejnovější.
    val placements = conversationPlacements(newestFirst) { it.asReversed() }
    return buildList {
        newestFirst.forEachIndexed { index, group ->
            val oldest = group.first()
            val placement = placements[index]
            add(
                Entry.Message(
                    group,
                    keyOf(oldest.id),
                    readBadge = placement.readBadge,
                    joinsOlder = placement.joinsOlder,
                    joinsNewer = placement.joinsNewer,
                ),
            )
            if (placements[index].startsDay) {
                val epochDay = Instant.ofEpochSecond(oldest.timestamp.toLong()).atZone(zone).toLocalDate().toEpochDay()
                add(Entry.Day(oldest.timestamp, epochDay))
            }
        }
    }
}

/** Předěl dne: nezaostřitelný — šipka ho přeskočí, seznam ho ukáže spolu se zprávou pod ním. */
@Composable
internal fun DayDivider(timestamp: Int) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            timestamp.asDayLabel(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
