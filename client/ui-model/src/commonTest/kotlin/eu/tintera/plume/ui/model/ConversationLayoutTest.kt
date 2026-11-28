package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConversationLayoutTest {

    private val base = 1_000_000

    /** Zpráva v čase [base] + [minutes] minut; id roste s časem. */
    private fun at(minutes: Int, outgoing: Boolean = false, sender: Long = 7L, album: Long = 0L, service: Boolean = false): ChatMessage {
        val time = base + minutes * 60
        return testMessage(time.toLong(), outgoing = outgoing, album = album).copy(senderId = sender, isService = service, timestamp = time)
    }

    /** Místa pro zprávy zadané od NEJSTARŠÍ (čitelnější v testu), vrácená také od nejstarší. */
    private fun placements(vararg oldestFirst: ChatMessage): List<ConversationPlacement> =
        conversationPlacements(oldestFirst.toList().asReversed()) { listOf(it) }.asReversed()

    @Test
    fun nejstaršíNačtenáZačínáDen() {
        val (first, second) = placements(at(0), at(5))
        assertTrue(first.startsDay)
        assertFalse(second.startsDay)
    }

    @Test
    fun stejnýOdesílatelBezPauzyJeJedenBlok() {
        val (older, newer) = placements(at(0), at(5))
        assertTrue(older.joinsNewer)
        assertTrue(newer.joinsOlder)
        assertFalse(older.joinsOlder)
        assertFalse(newer.joinsNewer)
    }

    @Test
    fun jinýOdesílatelNebojináStranaBlokUkončí() {
        val (a, b) = placements(at(0), at(5, sender = 8L))
        assertFalse(a.joinsNewer)
        assertFalse(b.joinsOlder)
        val (c, d) = placements(at(0), at(5, outgoing = true))
        assertFalse(c.joinsNewer)
        assertFalse(d.joinsOlder)
    }

    @Test
    fun poHodinovéPauzeČasovýPředělANovýBlok() {
        val (older, newer) = placements(at(0), at(TIME_DIVIDER_GAP_SECONDS / 60))
        assertTrue(newer.startsTimeGap)
        assertFalse(newer.joinsOlder)
        assertFalse(older.joinsNewer)
        // Těsně pod hodinou předěl ne.
        val (_, close) = placements(at(0), at(59))
        assertFalse(close.startsTimeGap)
        assertTrue(close.joinsOlder)
    }

    @Test
    fun naPřelomuDneNeseČasPředělDneNeČasovýPředěl() {
        val (_, nextDay) = placements(at(0), at(30 * 60))
        assertTrue(nextDay.startsDay)
        assertFalse(nextDay.startsTimeGap)
        assertFalse(nextDay.joinsOlder)
    }

    @Test
    fun servisníOznámeníPřerušíBlokZObouStran() {
        val (before, notice, after) = placements(at(0), at(1, service = true), at(2))
        assertFalse(before.joinsNewer)
        assertFalse(notice.joinsOlder)
        assertFalse(notice.joinsNewer)
        assertFalse(after.joinsOlder)
    }

    @Test
    fun pauzaSeUAlbaMěříOdJehoNejstaršíZprávy() {
        // Album se posílá naráz, ale jeho zprávy můžou mít o chvíli jiný čas.
        val older = at(0)
        val album = listOf(at(61, album = 9L), at(59, album = 9L)) // od nejnovější
        val result = conversationPlacements(listOf(album, listOf(older))) { it }
        assertFalse(result[0].startsTimeGap)
    }

    @Test
    fun přečtenoJenUNejnovějšíVlastníZprávy() {
        val result = placements(at(0, outgoing = true), at(1, outgoing = true), at(2, outgoing = true))
        assertEquals(listOf(false, false, true), result.map { it.readBadge })
        // Když po mně napsal protějšek, nehlásí přečteno nikdo.
        val answered = placements(at(0, outgoing = true), at(1))
        assertEquals(listOf(false, false), answered.map { it.readBadge })
    }

    @Test
    fun vyžádanéPřečtenoPřibudeKAutomatickému() {
        val messages = listOf(at(0, outgoing = true), at(1, outgoing = true), at(2, outgoing = true))
        val result = conversationPlacements(messages.asReversed(), revealedMessageId = messages[0].id) { listOf(it) }.asReversed()
        assertEquals(listOf(true, false, true), result.map { it.readBadge })
    }

    @Test
    fun prázdnýSeznamNemáMísta() {
        assertTrue(conversationPlacements(emptyList<ChatMessage>()) { listOf(it) }.isEmpty())
    }
}
