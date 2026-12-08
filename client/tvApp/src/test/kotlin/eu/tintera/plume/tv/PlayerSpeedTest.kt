package eu.tintera.plume.tv

import eu.tintera.plume.core.audio.VoiceSpeed
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tlačítko Rychlost v řadě akcí přehrávače: stupně (`VoiceSpeed` z core) a jejich popisek. */
class PlayerSpeedTest {

    @Test
    fun speedCyclesThroughThePhoneSteps() {
        val seen = generateSequence(VoiceSpeed.Normal) { it.next() }.take(4).map { it.rate }.toList()
        assertEquals(listOf(1f, 1.5f, 2f, 1f), seen)
        assertEquals(VoiceSpeed.Normal, VoiceSpeed.of("nonsense"))
    }

    @Test
    fun labelFollowsTheLanguage() {
        assertEquals("1,25", speedLabel(1.25f, Locale.forLanguageTag("cs-CZ")))
        assertEquals("1.25", speedLabel(1.25f, Locale.ENGLISH))
        assertEquals("1", speedLabel(1f, Locale.ENGLISH))
        assertEquals("0,75", speedLabel(0.75f, Locale.forLanguageTag("cs-CZ")))
    }
}
