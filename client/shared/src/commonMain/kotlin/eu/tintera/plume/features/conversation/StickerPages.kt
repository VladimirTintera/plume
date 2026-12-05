package eu.tintera.plume.features.conversation

import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.core.ui.ConfirmDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.telegram.StickerSetSample
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.stickers_add
import eu.tintera.plume.resources.stickers_added
import eu.tintera.plume.resources.stickers_favorites_empty
import eu.tintera.plume.resources.stickers_recent_clear
import eu.tintera.plume.resources.stickers_recent_clear_confirm
import eu.tintera.plume.resources.stickers_recent_clear_text
import eu.tintera.plume.resources.stickers_recent_clear_title
import eu.tintera.plume.resources.stickers_recent_empty
import eu.tintera.plume.resources.stickers_set_empty
import eu.tintera.plume.resources.stickers_trending_failed
import org.jetbrains.compose.resources.stringResource

/** Obsah jedné záložky: načítání, prázdný stav, nebo mřížka. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun StickerPage(
    tab: StickerTab,
    stickers: List<StickerItem>?,
    cells: StickerCells,
    onClearRecent: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        ClearRecentDialog(
            onConfirm = {
                confirmClear = false
                onClearRecent()
            },
            onDismiss = { confirmClear = false },
        )
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (stickers == null) {
            LoadingIndicator()
            return@Box
        }

        /*
         * Mřížka zůstává, i když je prázdná. Kdyby ji prázdný stav nahradil, zmizela by v okamžiku,
         * kdy z ní odejde poslední samolepka — a ta by nestihla odejít animací (typicky poslední
         * oblíbená odebraná hvězdičkou). Prázdný text se proto nad ní jen plynule objeví.
         */
        LazyVerticalGrid(
            columns = GridCells.Adaptive(STICKER_CELL),
            contentPadding = sheetListPadding(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            /*
             * „Vymazat" nahoře v Nedávných, jako v Telegramu. Jen tady: oblíbené se odebírají
             * hvězdičkou po jedné a sada se odebírá celá v jejím detailu.
             */
            if (tab == StickerTab.Recent && stickers.isNotEmpty()) {
                item(key = "clear-recent", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.animateItem(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { confirmClear = true }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.stickers_recent_clear))
                        }
                    }
                }
            }
            items(stickers, key = { it.id }) { sticker ->
                StickerCell(sticker, cells, animateStickerItem())
            }
        }

        AnimatedVisibility(
            visible = stickers.isEmpty(),
            enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Text(
                text = when (tab) {
                    StickerTab.Recent -> stringResource(Res.string.stickers_recent_empty)
                    StickerTab.Favorites -> stringResource(Res.string.stickers_favorites_empty)
                    StickerTab.Trending -> ""
                    is StickerTab.Set, is StickerTab.Group -> stringResource(Res.string.stickers_set_empty)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

/**
 * Potvrzení vymazání nedávných. Seznam je v cloudu, takže zmizí na všech zařízeních účtu
 * a vrátit ho nejde — proto se ptá, na rozdíl od odebrání jedné samolepky.
 */
@Composable
private fun ClearRecentDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(Res.string.stickers_recent_clear_title),
        text = stringResource(Res.string.stickers_recent_clear_text),
        confirmLabel = stringResource(Res.string.stickers_recent_clear_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        icon = Res.drawable.delete_24dp,
        destructive = true,
    )
}

/**
 * Trendy: seznam populárních sad, u každé pár samolepek na ukázku a tlačítko Přidat.
 *
 * Ťuknutí na sadu otevře její detail (celá sada, posílání, přidání) — řádek ukazuje jen ochutnávku.
 * Trendy se načítají až tady, při prvním zobrazení stránky, a pak se označí za zhlédnuté.
 */
@Composable
internal fun TrendingPage(
    viewModel: StickerPickerViewModel,
    onOpenSet: (Long) -> Unit,
) {
    val trending by viewModel.trending.collectAsStateWithLifecycle()

    LaunchedEffect(trending) {
        trending?.takeIf { it.isNotEmpty() }?.let(viewModel::markTrendingViewed)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val sets = trending
        when {
            sets == null -> LoadingIndicator()

            sets.isEmpty() -> Text(
                text = stringResource(Res.string.stickers_trending_failed),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )

            else -> LazyColumn(
                contentPadding = sheetListPadding(horizontal = 0.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(sets, key = { it.id }) { set ->
                    StickerSetRow(
                        set = set,
                        onOpen = { onOpenSet(set.id) },
                        onInstall = { viewModel.installSet(set.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun StickerSetRow(
    set: StickerSetSample,
    onOpen: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = set.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Přidaná sada ukazuje stav, ne mrtvé tlačítko. Odebírá se v detailu sady.
            if (set.isInstalled) {
                Text(
                    text = stringResource(Res.string.stickers_added),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FilledTonalButton(onClick = onInstall, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.stickers_add)) }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            set.covers.take(TRENDING_COVERS).forEach { cover ->
                StickerPreview(cover, playing = false, modifier = Modifier.size(TRENDING_COVER_SIZE))
            }
        }
    }
}

/** Kolik samolepek je v řádku trendu vidět. Pět se vejde na šířku telefonu. */
private const val TRENDING_COVERS = 5

private val TRENDING_COVER_SIZE = 56.dp
