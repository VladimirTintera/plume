package eu.tintera.plume.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test

/** Kaskádová podnabídka na desktopu (skiko scéna bez okna) a myš. */
@OptIn(ExperimentalTestApi::class)
class SubmenuHoverTest {

    private fun action(label: String) = MenuAction(label, onClick = {})

    private val groups = listOf(
        listOf(action("Nahoře")),
        listOf(
            MenuAction(
                "Podnabídka",
                submenu = listOf(
                    listOf(action("Jedna"), action("Dvě")),
                    listOf(action("Tři"), action("Čtyři")),
                    listOf(action("Pět")),
                ),
                onClick = {},
            ),
        ),
    )

    private fun SemanticsNodeInteraction.window(): Rect = fetchSemanticsNode().boundsInWindow

    /**
     * Podnabídka otevřená NAJETÍM drží jen díky hoveru na jejím okně. Kdyby se hlídal jen na
     * skupinách (vzor z material3), mezera mezi skupinami by vyslala `Exit` a podnabídka by se
     * na ní zavřela — v mezeře se proto stojí přes celou zavírací animaci.
     */
    @Test
    fun podnabidkaOtevrenaNajetimPrezijeMezeryMeziSkupinami() = runComposeUiTest {
        setContent {
            MaterialTheme {
                ExpressiveMenu(expanded = true, onDismiss = {}, groups = groups)
            }
        }
        val row = onNodeWithText("Podnabídka")
        val origin = row.window().topLeft
        var at = row.window().center
        // Myš jede po krocích v souřadnicích okna (podnabídka je jiné okno než řádek).
        fun glide(target: Offset, steps: Int = 12) {
            val from = at
            for (i in 1..steps) {
                val p = from + (target - from) * (i / steps.toFloat())
                row.performMouseInput { moveTo(p - origin) }
                mainClock.advanceTimeBy(16)
            }
            at = target
        }
        fun assertOpen() = onAllNodesWithText("Pět").assertCountEquals(1)

        row.performMouseInput { moveTo(at - origin) }
        waitForIdle()
        assertOpen()
        val two = onNodeWithText("Dvě").window()
        val three = onNodeWithText("Tři").window()
        val four = onNodeWithText("Čtyři").window()
        val five = onNodeWithText("Pět").window()

        glide(onNodeWithText("Jedna").window().center)
        glide(Offset(two.center.x, (two.bottom + three.top) / 2))
        mainClock.advanceTimeBy(1000)
        assertOpen()
        glide(three.center)
        glide(Offset(four.center.x, (four.bottom + five.top) / 2))
        mainClock.advanceTimeBy(1000)
        assertOpen()
        glide(five.center)
        assertOpen()
    }
}
