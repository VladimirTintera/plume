package eu.tintera.plume.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.TWO_PANE_MIN_WIDTH
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.ui.tokens.PlumeMotion
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Stav [AdaptiveModalSheet]: drží stav spodního sheetu i vysunutí postranního, ať volající
 * nemusí vědět, kterou podobu sheet zrovna má. [hide] sheet odveze, ať je vidět, kam zmizel,
 * než volající otevře, co se z něj vybralo.
 */
@Stable
class AdaptiveSheetState internal constructor(internal val bottom: SheetState) {
    /** Vysunutí postranního sheetu: 0 schovaný za pravým okrajem, 1 celý vidět. */
    internal val sideProgress = Animatable(0f)

    /** Kreslí se právě jako postranní sheet? Mění se s šířkou plochy, i za otevřeného sheetu. */
    internal var side by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3Api::class)
    suspend fun hide() {
        if (side) sideProgress.animateTo(0f, PlumeMotion.fastEffects()) else bottom.hide()
    }
}

/** Stav [AdaptiveModalSheet]; spodní podoba se otevírá rovnou celá ([rememberExpandedSheetState]). */
@Composable
fun rememberAdaptiveSheetState(): AdaptiveSheetState {
    val bottom = rememberExpandedSheetState()
    return remember(bottom) { AdaptiveSheetState(bottom) }
}

/**
 * **Modální sheet, který se na široké ploše vysune zprava** (M3 modal side sheet), jinak
 * vyjede zdola jako `ModalBottomSheet`. Pro seznamy, ze kterých se vybírá to, co se pak otevře
 * v panelu vedle seznamu (Koncepty, Záložky): na široké ploše by spodní sheet ležel uprostřed
 * přes seznam i konverzaci, postranní nechá seznam chatů vlevo vidět.
 *
 * - **Hlavičku kreslí sheet sám**: nadpis ([title], `SheetTitle`), akce ([actions]) a v postranní
 *   podobě křížek — postranní sheet nemá úchyt na stažení, zavírá se křížkem, ťuknutím vedle,
 *   zpět nebo Esc.
 * - **Široká plocha = panely vedle sebe** ([LocalPanesSideBySide]), totéž rozhodnutí jako u scény,
 *   a okno aspoň na dva panely ([TWO_PANE_MIN_WIDTH]): okno chatu (`BubbleShell`) hlásí panely
 *   vedle sebe vždycky, i jako úzká bublina na Androidu.
 * - **Je to samostatné okno** ([FullScreenDialog]), stejně jako spodní sheet: zpět dostane on,
 *   ne obrazovka pod ním. Ztmavení pod ním dává okno dialogu podle platformy.
 * - **Šířka je šířka seznamu** ([ContentWidth.Pane]; M3 dovoluje do 400 dp), plocha
 *   `surfaceContainerLow` se zaoblením na straně do obrazovky (M3 modal side sheet).
 * - **Spodní okraj si bere obsah** (`navigationBarsPadding`), stejně jako ve spodním sheetu;
 *   horní a boční inset dá postranní sheet hlavičce sám.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveModalSheet(
    title: String,
    onDismissRequest: () -> Unit,
    state: AdaptiveSheetState = rememberAdaptiveSheetState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val side = LocalPanesSideBySide.current && windowWidth >= TWO_PANE_MIN_WIDTH
    state.side = side
    if (!side) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = state.bottom) {
            AdaptiveSheetHeader(title, actions, onClose = null, Modifier.padding(start = 24.dp, end = 16.dp, bottom = 8.dp))
            content()
        }
        return
    }
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = {
        scope.launch {
            state.hide()
            onDismissRequest()
        }
    }
    // Bez překmitu (effects, ne spatial): pružina by sheet na chvíli odtrhla od pravého okraje.
    LaunchedEffect(state) { state.sideProgress.animateTo(1f, PlumeMotion.defaultEffects()) }
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    FullScreenDialog(onDismiss = dismiss, lightSystemBarIcons = surface.luminance() < 0.5f) {
        Box(Modifier.fillMaxSize()) {
            // Ťuknutí vedle sheetu ho zavře; ztmavení kreslí okno dialogu.
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = dismiss),
            )
            Surface(
                color = surface,
                shape = ShapeDefaults.Large.copy(topEnd = CornerSize(0), bottomEnd = CornerSize(0)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(ContentWidth.Pane)
                    .graphicsLayer { translationX = (1f - state.sideProgress.value) * size.width }
                    .semantics { paneTitle = title },
            ) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))) {
                    AdaptiveSheetHeader(title, actions, onClose = dismiss, Modifier.padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 8.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun AdaptiveSheetHeader(title: String, actions: @Composable RowScope.() -> Unit, onClose: (() -> Unit)?, modifier: Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        SheetTitle(title, modifier = Modifier.weight(1f))
        actions()
        if (onClose != null) {
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.common_close))
            }
        }
    }
}

