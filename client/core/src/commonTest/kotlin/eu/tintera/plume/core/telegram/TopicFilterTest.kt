package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Filtr seznamu témat ([TopicFilter]) a jeho převod na parametry `getForumTopics`. */
class TopicFilterTest {

    private fun topic(closed: Boolean) = ForumTopic(
        chatId = 1,
        id = 2,
        name = "t",
        icon = TopicIcon(color = 0x6FB9F0, customEmojiId = null),
        isGeneral = false,
        isClosed = closed,
        isPinned = false,
        order = 1,
        isHidden = false,
    )

    @Test
    fun bezFiltruProjdeVsechno() {
        val none = TopicFilter()
        assertFalse(none.isActive)
        assertFalse(none.excludeOpen)
        assertTrue(none.accepts(topic(closed = true)))
        assertTrue(none.accepts(topic(closed = false)))
    }

    @Test
    fun uzavrenaFiltrujeServerOtevrenaAplikace() {
        val closed = TopicFilter(state = TopicStateFilter.Closed)
        assertTrue(closed.excludeOpen)
        assertTrue(closed.accepts(topic(closed = true)))
        assertFalse(closed.accepts(topic(closed = false)))
        // Jen otevřená server nefiltruje (vracel jen General), vyřadí je až aplikace.
        val open = TopicFilter(state = TopicStateFilter.Open)
        assertFalse(open.excludeOpen)
        assertTrue(open.accepts(topic(closed = false)))
        assertFalse(open.accepts(topic(closed = true)))
    }

    @Test
    fun cipStavuSeTuknutimPrepinaAVypina() {
        val open = TopicFilter().toggled(TopicStateFilter.Open)
        assertEquals(TopicStateFilter.Open, open.state)
        // Druhý čip nahradí první — oba vyloučit by nedalo žádné téma.
        assertEquals(TopicStateFilter.Closed, open.toggled(TopicStateFilter.Closed).state)
        assertEquals(TopicStateFilter.All, open.toggled(TopicStateFilter.Open).state)
    }

    @Test
    fun ikonaSeTuknutimPrepinaAVypinaAStavNecha() {
        val filter = TopicFilter(state = TopicStateFilter.Open).toggledIcon(5)
        assertEquals(5L, filter.iconCustomEmojiId)
        assertTrue(filter.isActive)
        assertEquals(7L, filter.toggledIcon(7).iconCustomEmojiId)
        val off = filter.toggledIcon(5)
        assertNull(off.iconCustomEmojiId)
        assertEquals(TopicStateFilter.Open, off.state)
    }
}
