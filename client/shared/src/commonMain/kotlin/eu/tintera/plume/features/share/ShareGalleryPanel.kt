package eu.tintera.plume.features.share

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.share_to_collapse_gallery
import eu.tintera.plume.resources.share_to_expand_gallery
import org.jetbrains.compose.resources.stringResource

/**
 * Galerie pod popiskem jako v Google Zprávách: panel se zaoblenými horními rohy a úchytem.
 *
 * **Sbalený jen vykukuje** — náhled mřížky, ve kterém jde vybírat, ale ne posouvat (tak se
 * vestavěný picker ve sbaleném stavu chová sám). Rozbalený sahá až pod hlavičku a listuje se
 * v něm.
 *
 * **Úchyt je úchyt, ne tlačítko.** Panel jede s prstem (výška sleduje tah) a po puštění dosedne
 * tam, kam patří: podle rychlosti švihnutí, a když žádné není, podle toho, kam ho uživatel
 * dotáhl — přes půl cesty nahoře, jinak dole. **Polohy jsou jen dvě, zavřít tahem nejde**:
 * galerie k obrazovce patří a nemá kam zmizet. Ťuknutí prstem nedělá nic;
 * první verze úchytem jen přepínala, a úchyt, který nejde táhnout, je tlačítko převlečené za
 * něco jiného. Čtečka obrazovky tahat neumí, proto má rozbalení a sbalení jako akci.
 *
 * **Tah se chytá jen na úchytu**, ne na mřížce: tu kreslí cizí okno (`SurfaceView`), které si
 * dotyky bere samo a k nám je nepustí.
 */
@Composable
internal fun GalleryPanel(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    collapsedHeight: Dp,
    expandedHeight: Dp,
    modifier: Modifier = Modifier,
    picker: @Composable (Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val height = remember { Animatable(collapsedHeight, Dp.VectorConverter) }
    var dragging by remember { mutableStateOf(false) }
    val expandedNow by rememberUpdatedState(expanded)

    // Změna zvenku (šipka v hlavičce, gesto zpět, jiná velikost okna) panel dopraví na místo.
    // Během tahu ne — tam výšku drží prst.
    LaunchedEffect(expanded, collapsedHeight, expandedHeight) {
        if (!dragging) height.animateTo(if (expanded) expandedHeight else collapsedHeight, spec)
    }

    fun settle(velocity: Float) {
        val current = height.value
        val fling = with(density) { GALLERY_FLING_VELOCITY.toPx() }
        val expand = when {
            velocity < -fling -> true
            velocity > fling -> false
            else -> current > (collapsedHeight + expandedHeight) / 2
        }
        onExpandedChange(expand)
        scope.launch { height.animateTo(if (expand) expandedHeight else collapsedHeight, spec) }
    }

    val expandLabel = stringResource(Res.string.share_to_expand_gallery)
    val collapseLabel = stringResource(Res.string.share_to_collapse_gallery)
    Surface(
        shape = RoundedCornerShape(topStart = GALLERY_CORNER, topEnd = GALLERY_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Pružina přestřelí; záporná výška by layout shodila.
        modifier = modifier.fillMaxWidth().height(height.value.coerceAtLeast(0.dp)),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(GALLERY_HANDLE_AREA)
                    .semantics {
                        // Jen pro čtečku obrazovky, dotyk přepínat nemá.
                        if (expandedNow) {
                            collapse { onExpandedChange(false); true }
                        } else {
                            expand { onExpandedChange(true); true }
                        }
                        customActions = listOf(
                            CustomAccessibilityAction(if (expandedNow) collapseLabel else expandLabel) {
                                onExpandedChange(!expandedNow)
                                true
                            },
                        )
                    }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            val next = height.value - with(density) { delta.toDp() }
                            // Mezi dvěma polohami, nikam dál.
                            scope.launch { height.snapTo(next.coerceIn(collapsedHeight, expandedHeight)) }
                        },
                        onDragStarted = { dragging = true },
                        onDragStopped = { velocity ->
                            dragging = false
                            settle(velocity)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 32.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }
            picker(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

private val GALLERY_CORNER = 28.dp
private val GALLERY_HANDLE_AREA = 36.dp
/** Rychlost švihnutí (za sekundu), od které rozhoduje směr, a ne to, kam panel dojel. */
private val GALLERY_FLING_VELOCITY = 400.dp
