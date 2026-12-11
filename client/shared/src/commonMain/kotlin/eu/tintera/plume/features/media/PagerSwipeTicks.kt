package eu.tintera.plume.features.media

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.tintera.plume.core.ui.tick

/**
 * Dosednutí na jinou fotku po tahu prstem tikne (procházení po dílcích). Jen po TAHU:
 * programový posun (smazaná fotka, skok na konkrétní fotku, Předchozí / Další video) gestem
 * uživatele není.
 */
@Composable
internal fun PagerSwipeTicks(pagerState: PagerState) {
    val haptics = LocalHapticFeedback.current
    val pagerDragged by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pagerState) {
        var swiped = false
        var settled = pagerState.settledPage
        snapshotFlow { Triple(pagerDragged, pagerState.isScrollInProgress, pagerState.settledPage) }
            .collect { (dragged, scrolling, page) ->
                if (dragged) swiped = true
                if (scrolling || dragged) return@collect
                // Dosedlo: na jinou stránku po tahu tikne; tah zpátky na tutéž se zapomene.
                if (page != settled && swiped) haptics.tick()
                settled = page
                swiped = false
            }
    }
}
