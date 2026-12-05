package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.first

/**
 * Náhled podržené položky výběru přes celou obrazovku ([StickerPreviewDialog], [GifPreviewDialog]):
 * [media] velké uprostřed a pod ním řada tlačítek [actions].
 *
 * Vyroste z [startScale] jako buňka, ze které přišel; ťuknutí kamkoli mimo tlačítka a zpět ho
 * zavřou. Odchod se nejdřív dohraje, teprve pak se volá [onDismiss] — zmizení bez animace
 * vypadá jako pád. Akce, která má náhled zavřít s animací, volá `close` z [actions].
 */
@Composable
internal fun HeldPreviewDialog(
    startScale: Float,
    onDismiss: () -> Unit,
    media: @Composable () -> Unit,
    actions: @Composable RowScope.(close: () -> Unit) -> Unit,
) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { shown.targetState = false }
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(shown) {
        snapshotFlow { !shown.targetState && !shown.currentState && shown.isIdle }.first { it }
        dismiss()
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null, onClick = close),
        ) {
            AnimatedVisibility(
                visibleState = shown,
                // Bez přeběhu u průhlednosti: effects spec, ne spatial.
                enter = scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = startScale) +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = startScale) +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    media()
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { actions(close) }
                }
            }
        }
    }
}
