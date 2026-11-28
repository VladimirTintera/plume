package eu.tintera.plume.core.ui

import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon
import eu.tintera.plume.ui.components.AvatarPolygons
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tvary avataru v `:client:ui-components` jsou kopie z `MaterialShapes` (hodinky material3
 * nemají). Po bumpu material3 se rozjetí ozve tady, ne až pohledem na avatar, který by vedle
 * ostatních tvarů M3 v aplikaci (morfy, odznaky) vypadal jinak než ve specifikaci.
 */
class AvatarShapesTest {

    @Test
    fun skupinaJeCookie4Sided() = assertSameOutline(MaterialShapes.Cookie4Sided, AvatarPolygons.cookie4)

    @Test
    fun kanálJeSquare() = assertSameOutline(MaterialShapes.Square, AvatarPolygons.square)

    @Test
    fun člověkJeCircle() = assertSameOutline(MaterialShapes.Circle, AvatarPolygons.circle)

    private fun assertSameOutline(expected: RoundedPolygon, actual: RoundedPolygon) {
        assertEquals(expected.cubics.size, actual.cubics.size, "počet kubik")
        expected.cubics.zip(actual.cubics).forEachIndexed { index, (e, a) ->
            listOf(
                e.anchor0X to a.anchor0X, e.anchor0Y to a.anchor0Y,
                e.control0X to a.control0X, e.control0Y to a.control0Y,
                e.control1X to a.control1X, e.control1Y to a.control1Y,
                e.anchor1X to a.anchor1X, e.anchor1Y to a.anchor1Y,
            ).forEach { (x, y) -> assertEquals(x, y, 1e-5f, "kubika $index") }
        }
    }
}
