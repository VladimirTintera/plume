package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Název země od platformy (`countryNameOrNull`): kód místo názvu je „nevím". */
class CountryNameTest {

    @Test
    fun kódMístoNázvuNení() {
        assertEquals("Česko", countryNameOrNull("Česko", "CZ"))
        assertNull(countryNameOrNull("XQ", "xq"))
        assertNull(countryNameOrNull(" ", "CZ"))
        assertNull(countryNameOrNull(null, "CZ"))
    }
}
