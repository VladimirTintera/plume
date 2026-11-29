package eu.tintera.plume.tv

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tlačítko Rychlost v řadě akcí přehrávače: pořadí rychlostí a jejich popisek. */
class PlayerSpeedTest {

    @Test
    fun speedCyclesUpThenSlowsDownAndBack() {
        val seen = generateSequence(1f, ::nextSpeed).take(6).toList()
        assertEquals(listOf(1f, 1.25f, 1.5f, 2f, 0.75f, 1f), seen)
    }

    @Test
    fun unknownSpeedStartsFromTheBeginning() {
        assertEquals(1.25f, nextSpeed(3f))
    }

    @Test
    fun labelFollowsTheLanguage() {
        assertEquals("1,25", speedLabel(1.25f, Locale.forLanguageTag("cs-CZ")))
        assertEquals("1.25", speedLabel(1.25f, Locale.ENGLISH))
        assertEquals("1", speedLabel(1f, Locale.ENGLISH))
        assertEquals("0,75", speedLabel(0.75f, Locale.forLanguageTag("cs-CZ")))
    }
}
