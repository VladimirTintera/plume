package eu.tintera.plume.core.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.expand_more_24dp
import org.jetbrains.compose.resources.painterResource

/**
 * Šipka u rozbalovacího prvku (řádek s nabídkou, split button, rozbalovací řádek sheetu): při
 * [expanded] se otočí o 180° pružinou z `MotionScheme`. Dřív si ji osm míst počítalo samo.
 * [animationSpec] jen tam, kde překmit šipky ruší (pruh banerů nad konverzací jede bez něj).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpandArrow(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    animationSpec: FiniteAnimationSpec<Float> = MaterialTheme.motionScheme.defaultSpatialSpec(),
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, animationSpec, label = "expand-arrow")
    Icon(
        painterResource(Res.drawable.expand_more_24dp),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer { rotationZ = rotation },
    )
}
