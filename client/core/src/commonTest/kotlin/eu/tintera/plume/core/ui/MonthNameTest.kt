package eu.tintera.plume.core.ui

import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.month_1
import eu.tintera.plume.resources.month_12
import eu.tintera.plume.resources.month_standalone_1
import eu.tintera.plume.resources.month_standalone_12
import eu.tintera.plume.resources.month_standalone_6
import eu.tintera.plume.resources.month_6
import kotlinx.datetime.Month
import kotlin.test.Test
import kotlin.test.assertEquals

/** Názvy měsíců jsou tabulka podle čísla měsíce — posun o jeden by tiše přejmenoval celý rok. */
class MonthNameTest {

    @Test
    fun mesiceVeDruhemPadePodleCisla() {
        assertEquals(Res.string.month_1, Month.JANUARY.name())
        assertEquals(Res.string.month_6, Month.JUNE.name())
        assertEquals(Res.string.month_12, Month.DECEMBER.name())
    }

    @Test
    fun mesiceVPrvnimPadePodleCisla() {
        assertEquals(Res.string.month_standalone_1, Month.JANUARY.standaloneName())
        assertEquals(Res.string.month_standalone_6, Month.JUNE.standaloneName())
        assertEquals(Res.string.month_standalone_12, Month.DECEMBER.standaloneName())
    }
}
