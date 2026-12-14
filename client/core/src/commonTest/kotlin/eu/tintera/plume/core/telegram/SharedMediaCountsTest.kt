package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Převod odpovědi `getChatMessageCounts` na [SharedMediaCounts]. */
class SharedMediaCountsTest {

    @Test
    fun poradiOdpovediJePoradiDruhu() {
        // Repository se ptá v pořadí SharedMediaKind.entries; odpověď drží totéž pořadí.
        val counts = IntArray(SharedMediaKind.entries.size) { it + 1 }
        val mapped = SharedMediaCounts.of(counts)
        SharedMediaKind.entries.forEachIndexed { index, kind -> assertEquals(index + 1, mapped?.of(kind)) }
    }

    @Test
    fun lokalneNeznamyDruhZahodiCelouOdpoved() {
        // Bez sítě vrací TDLib -1 u druhu, který nezná; poloviční počty by schovaly řádek.
        val counts = IntArray(SharedMediaKind.entries.size) { 2 }.also { it[1] = -1 }
        assertNull(SharedMediaCounts.of(counts))
    }

    @Test
    fun odpovedSJinymPoctemDruhuSeNepouzije() {
        assertNull(SharedMediaCounts.of(intArrayOf(1, 2)))
    }
}
