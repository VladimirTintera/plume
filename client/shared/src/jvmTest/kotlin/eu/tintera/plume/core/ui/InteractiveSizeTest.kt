package eu.tintera.plume.core.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.app.root.presentation.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Desktop: minimální plocha prvku je 40 dp (myš), ne 48 dp (prst). Ikonové tlačítko M3 má
 * 40 dp, takže kolem něj nezůstane neviditelný okraj.
 */
@OptIn(ExperimentalTestApi::class)
class InteractiveSizeTest {

    private val dot = ImageVector.Builder("dot", 24.dp, 24.dp, 24f, 24f)
        .path { moveTo(12f, 12f); lineTo(13f, 13f) }
        .build()

    @Test
    fun ikonoveTlacitkoBezOkrajeNavic() = runComposeUiTest {
        var minimum = Dp.Unspecified
        setContent {
            AppTheme {
                minimum = LocalMinimumInteractiveComponentSize.current
                IconButton(onClick = {}, modifier = Modifier.testTag("button")) {
                    Icon(dot, contentDescription = null)
                }
            }
        }
        waitForIdle()

        assertEquals(40.dp, minimum)
        val bounds = onNodeWithTag("button").getUnclippedBoundsInRoot()
        assertEquals(40.dp, bounds.right - bounds.left)
        assertEquals(40.dp, bounds.bottom - bounds.top)
    }
}
