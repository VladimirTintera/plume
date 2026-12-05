package eu.tintera.plume.features.conversation

import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.foundation.lazy.rememberLazyListState
import eu.tintera.plume.core.ui.wheelScrollsHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.StickerCategory
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.telegram.StickerSetSample
import eu.tintera.plume.core.ui.AnimatedSticker
import eu.tintera.plume.ui.components.StickerPlayback
import eu.tintera.plume.core.ui.tinted
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.stickers_none_found
import eu.tintera.plume.resources.stickers_section_installed
import eu.tintera.plume.resources.stickers_section_public
import eu.tintera.plume.resources.stickers_section_sets
import eu.tintera.plume.resources.stickers_sets_show_all
import kotlinx.coroutines.flow.debounce
import org.jetbrains.compose.resources.stringResource

/**
 * Výsledky hledání, každá skupina pod svým nadpisem: sady podle názvu, samolepky z vlastních sad
 * a samolepky z veřejných sad.
 *
 * Sady stojí NAHOŘE, ale jen dvě (zbytek po ťuknutí na „Všechny sady"). Samolepek z vlastních
 * sad bývá ke slovu i přes stovku (dva dotazy po nejvýš sto) — „duck" na testovacím účtu
 * zaplnil mnoho obrazovek — a sada pod nimi by byla k nenalezení. Dvě sady zaberou zhruba
 * polovinu plochy, takže první samolepky jsou vidět hned pod nimi. Nainstalovanost sady se čte
 * z [installedSetIds] (živý seznam záložek), ne z výsledku hledání — ten je jednorázový a sada
 * přidaná tlačítkem by jinak dál nabízela Přidat.
 */
@Composable
internal fun StickerSearchResults(
    search: StickerSearchState,
    cells: StickerCells,
    installedSetIds: Set<Long>,
    onOpenSet: (Long) -> Unit,
    onInstallSet: (Long) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (search) {
            // Idle při neprázdném textu = debounce ještě neproběhl; vypadá to stejně jako hledání.
            StickerSearchState.Idle, StickerSearchState.Searching -> LoadingIndicator()

            is StickerSearchState.Results -> {
                val result = search.result
                // Nadpisy sekcí se čtou tady: `searchSection` je rozšíření `LazyGridScope`,
                // ne composable funkce.
                val installedTitle = stringResource(Res.string.stickers_section_installed)
                val publicTitle = stringResource(Res.string.stickers_section_public)
                val setsTitle = stringResource(Res.string.stickers_section_sets)
                // Rozbalení platí pro jeden výsledek; nové hledání začíná zase sbalené.
                var setsExpanded by remember(result) { mutableStateOf(false) }
                if (result.installed.isEmpty() && result.public.isEmpty() && result.sets.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.stickers_none_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                    return@Box
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(STICKER_CELL),
                    contentPadding = sheetListPadding(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    setsSection(
                        title = setsTitle,
                        sets = if (setsExpanded) result.sets else result.sets.take(SETS_COLLAPSED),
                        installedSetIds = installedSetIds,
                        onOpenSet = onOpenSet,
                        onInstallSet = onInstallSet,
                    )
                    if (!setsExpanded && result.sets.size > SETS_COLLAPSED) {
                        item(key = "sets-more", span = { GridItemSpan(maxLineSpan) }) {
                            TextButton(onClick = { setsExpanded = true }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(Res.string.stickers_sets_show_all))
                            }
                        }
                    }
                    searchSection(installedTitle, result.installed, cells)
                    searchSection(publicTitle, result.public, cells)
                }
            }
        }
    }
}

private fun LazyGridScope.searchSection(
    title: String,
    stickers: List<StickerItem>,
    cells: StickerCells,
) {
    if (stickers.isEmpty()) return

    sectionHeader(title)
    // Klíč nese sekci: tatáž samolepka se ve dvou sekcích neobjeví (veřejné se filtrují), ale
    // klíče nadpisu a samolepky musí být různého tvaru i tak.
    items(stickers, key = { "sticker-${it.id}" }) { sticker ->
        StickerCell(sticker, cells, animateStickerItem())
    }
}

/** Sady podle názvu: řádky jako v trendech, přes celou šířku mřížky. */
private fun LazyGridScope.setsSection(
    title: String,
    sets: List<StickerSetSample>,
    installedSetIds: Set<Long>,
    onOpenSet: (Long) -> Unit,
    onInstallSet: (Long) -> Unit,
) {
    if (sets.isEmpty()) return

    sectionHeader(title)
    items(sets, key = { "set-${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { set ->
        StickerSetRow(
            set = set.copy(isInstalled = set.id in installedSetIds),
            onOpen = { onOpenSet(set.id) },
            onInstall = { onInstallSet(set.id) },
            // Mřížka má vlastní odsazení po stranách; řádek ho nepotřebuje znovu celé.
            horizontalPadding = 4.dp,
        )
    }
}

private fun LazyGridScope.sectionHeader(title: String) {
    item(key = "header-$title", span = { GridItemSpan(maxLineSpan) }) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
        )
    }
}

/**
 * Kategorie pod polem hledání (láska, pozdrav, smích…): ťuknutí hledá bez psaní, druhé ťuknutí
 * hledání zruší.
 *
 * Tlačítko nese JEN ikonu, jako v Telegramu. Název od Telegramu je jen pro čtečku obrazovky: server
 * ho lokalizuje podle jazykového balíčku Telegramu (`language_pack_id`, nastavuje ho
 * `syncLanguagePack`), jenže zrovna tyhle názvy česky nemá — v české aplikaci přijde „Love",
 * „Approval" i s českým balíčkem (německy už „Liebe"; ověřeno sondou). Ikony (srdce, palec,
 * úsměv) se čtou bez jazyka a vejde se jich na řádek víc.
 *
 * Řádek se objeví až s načtenými kategoriemi; bez nich (bez sítě při prvním otevření) by byl
 * jen prázdný pruh.
 */
@Composable
internal fun StickerCategoryRow(
    categories: List<StickerCategory>,
    selectedName: String?,
    onSelect: (StickerCategory) -> Unit,
) {
    AnimatedVisibility(
        visible = categories.isNotEmpty(),
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
            fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
            fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
    ) {
        val categoryRow = rememberLazyListState()
        LazyRow(
            state = categoryRow,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.fillMaxWidth().height(CATEGORY_ROW_HEIGHT).wheelScrollsHorizontally(categoryRow),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(categories, key = { it.name }) { category ->
                // Tónové přepínací tlačítko, ne obrysový čip: výběr jedné ikony z řady je v M3
                // Expressive přepínač s tvarem (vybraný se vyplní a zaoblí), jako formátování
                // nebo ztlumení v hovoru. Široké, aby cíl pro prst zůstal jako u čipu.
                val selected = category.name == selectedName
                FilledTonalIconToggleButton(
                    checked = selected,
                    onCheckedChange = { onSelect(category) },
                    shapes = IconButtonDefaults.toggleableShapes(),
                    modifier = Modifier
                        .size(IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide))
                        .semantics { contentDescription = category.name },
                ) {
                    StickerCategoryIcon(category, selected = selected)
                }
            }
        }
    }
}

/**
 * Ikona kategorie: jednobarevné vlastní emoji Telegramu.
 *
 * Stojí na POSLEDNÍM snímku a po výběru se jednou přehraje. Animace ikon kategorií se kreslí
 * z prázdna, takže první snímek je prázdný, a statický náhled od Telegramu taky (viz
 * `TdlStickerRepository.categories`). Smyčka u deseti ikon vedle sebe by byla neklid.
 *
 * Barví se barvou obsahu tlačítka, takže se s výběrem přebarví spolu s plochou.
 */
@Composable
private fun StickerCategoryIcon(category: StickerCategory, selected: Boolean) {
    val tint = LocalContentColor.current
    val modifier = Modifier
        .size(CATEGORY_ICON_SIZE)
        .then(if (category.iconTinted) Modifier.tinted(tint) else Modifier)
    val animation = category.icon.animationFileId

    if (animation == null) {
        StickerPreview(category.icon, playing = false, modifier = modifier)
        return
    }
    AnimatedSticker(
        fileId = animation,
        // Popis nese popisek čipu.
        contentDescription = null,
        playback = if (selected) StickerPlayback.Once else StickerPlayback.LastFrame,
        modifier = modifier,
        placeholder = {},
    )
}

/** Kolik sad je ve výsledcích vidět, než je uživatel rozbalí. */
private const val SETS_COLLAPSED = 2

/** Ikona v tlačítku kategorie. O kus větší než ikona vedle popisku (18 dp) — popisek tu chybí. */
private val CATEGORY_ICON_SIZE = 20.dp

/** Řádek kategorií: malé tlačítko (40 dp) a kousek vzduchu nad záložkami. */
private val CATEGORY_ROW_HEIGHT = 44.dp
