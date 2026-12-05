package eu.tintera.plume.features.conversation

import androidx.compose.ui.platform.LocalLocale
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.ControlledSearchPill
import androidx.compose.animation.core.animateFloatAsState
import eu.tintera.plume.resources.check_24dp
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import eu.tintera.plume.ui.components.FULL_STICKER_FRAME_RATE
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.koin.compose.koinInject
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.settings.ExpressionMode
import eu.tintera.plume.core.telegram.CustomEmojiItem
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.GifItem
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.telegram.StickerRepository
import eu.tintera.plume.core.ui.AnimatedSticker
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.VideoSticker
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_sticker
import eu.tintera.plume.resources.conversation_send
import eu.tintera.plume.resources.stickers_clear_search
import eu.tintera.plume.resources.stickers_search
import eu.tintera.plume.resources.stickers_tab_emoji
import eu.tintera.plume.resources.stickers_tab_gifs
import eu.tintera.plume.resources.stickers_tab_stickers
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Výběr samolepek v bottom sheetu.
 *
 * Sheet, ne panel místo klávesnice: výměna klávesnice za panel bez poskočení vstupního pole je
 * v Compose nejkřehčí část celé věci, a sheet ji nepotřebuje. Klávesnice se před otevřením zavře.
 *
 * Záložky jsou stránky [HorizontalPager]u: mezi sadami se dá **swipovat do stran**. Řádek záložek
 * a pager sdílejí jeden stav — swipe přepne záložku, ťuknutí na záložku posune pager.
 *
 * Stránky mají **pevnou výšku**, aby se sheet při přepínání nenatahoval a nesmršťoval podle počtu
 * samolepek. Samolepky hrají, jakmile jsou vidět — i během vyjíždění sheetu a swipu mezi sadami,
 * protože se kreslí mimo hlavní vlákno (viz `RenderedSticker`).
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun StickerPickerSheet(
    mode: ExpressionMode,
    onModeChange: (ExpressionMode) -> Unit,
    /**
     * `false` při úpravě zprávy: výběr ukáže jen emoji a přepínač schová. Uložená volba ([mode])
     * se tím nemění — po úpravě se výběr otevře zase tam, kde byl naposledy.
     */
    stickersAvailable: Boolean,
    /** Rozepsaný text, do kterého emoji vkládá. */
    draft: TextFieldValue,
    onDraftEdit: (TextFieldValue) -> Unit,
    onPick: (StickerItem) -> Unit,
    /** Chat, do kterého se hledá — GIF bot to chce vědět. */
    chatId: Long,
    onPickGif: (GifItem) -> Unit,
    onDismiss: () -> Unit,
    /**
     * Části, mezi kterými jde přepínat. Formulář ankety chce jen samolepku, nebo jen GIF —
     * s jedinou částí se přepínač nekreslí.
     */
    modes: List<ExpressionMode> = ExpressionMode.entries,
    /** Volby odeslání u podržené samolepky a GIFu; `null` = jde jen poslat ťuknutím. */
    sendMenu: SendMenuOffer? = null,
    onPickWith: (StickerItem, SendMenuChoice) -> Unit = { _, _ -> },
    onPickGifWith: (GifItem, SendMenuChoice) -> Unit = { _, _ -> },
    /** Hlavní tlačítko náhledu podržené samolepky. Formulář ankety samolepku nevysílá, vybírá. */
    pickLabel: StringResource = Res.string.conversation_send,
    /** Formátování rozepsaného textu — kvůli vlastním emoji v náhledu textu nad emoji. */
    draftFormats: List<FormatSpan> = emptyList(),
    /**
     * Vložení vlastního emoji; `null` = výběr sady vlastních emoji nenabízí (formulář ankety).
     * Bez Premium mimo Uložené zprávy je výběr nenabídne ani tak (`checkCustomEmoji`).
     */
    onCustomEmoji: ((CustomEmojiItem) -> Unit)? = null,
) {
    val viewModel: StickerPickerViewModel = koinViewModel()
    LaunchedEffect(chatId) {
        viewModel.loadGroupSet(chatId)
        viewModel.checkCustomEmoji(chatId)
    }
    val customEmojiAllowed by viewModel.customEmojiAllowed.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var searchText by rememberSaveable { mutableStateOf("") }
    /** Ťuknutá kategorie (podle názvu); s napsaným textem se vylučuje. */
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // Jazyk zařízení a angličtina jako záloha: klíčová slova samolepek bývají anglicky.
    val locale = LocalLocale.current
    val languageCodes = remember(locale) { listOf(locale.language, "en").distinct() }
    /*
     * Rovnou celý, bez napůl rozbaleného stavu. Obsah je vyšší než polovina obrazovky, takže
     * napůl rozbalený sheet schoval spodek pod okraj — tlačítko skončilo pod navigační lištou.
     */
    val sheetState = rememberExpandedSheetState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    /*
     * Samolepka otevřená podržením ve velkém náhledu (s hvězdičkou oblíbených a volbami odeslání).
     * Její buňka je pod náhledem podbarvená, ať je vidět, odkud přišla. Rotaci nepřežije — je to
     * chvilkové prohlédnutí, ne stav výběru.
     */
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }
    val previewSwipe = remember { StickerPreviewSwipe() }

    /** Sada otevřená z trendů. Sheet nad sheetem: výběr pod ní zůstává, zpátky se vrací zavřením. */
    var openSetId by rememberSaveable { mutableStateOf<Long?>(null) }

    val pick: (StickerItem) -> Unit = { sticker ->
        // Nejdřív sheet schovat, pak poslat: zmizení bez animace by vypadalo jako pád,
        // a zpráva se tak objeví až nad zavřeným sheetem.
        scope.launch { sheetState.hide() }.invokeOnCompletion { onPick(sticker) }
    }
    val pickWith: (StickerItem, SendMenuChoice) -> Unit = { sticker, choice ->
        scope.launch { sheetState.hide() }.invokeOnCompletion { onPickWith(sticker, choice) }
    }
    val favoriteIds = state.favorites.orEmpty().map { it.sendFileId }.toSet()
    val recentIds = state.recent.orEmpty().map { it.sendFileId }.toSet()
    val toggleFavorite: (StickerItem) -> Unit = { sticker ->
        haptics.toggle(on = sticker.sendFileId !in favoriteIds)
        viewModel.toggleFavorite(sticker)
    }
    // Podržení haptiku NEPOTŘEBUJE: `combinedClickable` ji u dlouhého stisku dělá samo
    // a ruční volání navíc ji zdvojí (změřeno: dvě vibrace 9 ms po sobě).
    val cells = StickerCells(
        activeStickerId = previewSticker?.id,
        favoriteFileIds = favoriteIds,
        recentFileIds = recentIds,
        onRemoveRecent = viewModel::removeRecent,
        onPick = pick,
        onPreview = { sticker -> previewSticker = sticker },
        onToggleFavorite = toggleFavorite,
        sendMenu = sendMenu,
        onPickWith = pickWith,
        playing = true,
        previewSwipe = previewSwipe,
    )

    TrendingSetSheetHost(setId = openSetId, onClose = { openSetId = null }, pick = pick)
    StickerPreviewHost(
        sticker = previewSticker,
        cells = cells,
        pickLabel = stringResource(pickLabel),
        onClose = { previewSticker = null },
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { expressionSheetInsets() },
    ) {
        /*
         * Emoji a samolepky jsou dvě části JEDNOHO sheetu, ne dva sheety: obojí se otevírá týmž
         * tlačítkem a patří k témuž psaní. Přepínač je spojená skupina přepínacích tlačítek
         * (M3 Expressive connected button group) — rovnocenné volby, ne záložky obsahu (ty má
         * každá část vlastní). Segmentová tlačítka, která tu byla, M3 Expressive nahrazuje právě
         * touhle skupinou; vybrané se zakulatí celé a dostane fajfku.
         */
        if (stickersAvailable && modes.size > 1) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            modes.forEachIndexed { index, entry ->
                val checked = mode == entry
                // Vybrané se o fajfku rozšíří, jako záložky profilu: se stejnou šířkou všech tří
                // by fajfka česky ukrojila „Samolepky".
                val weight by animateFloatAsState(
                    targetValue = if (checked) SELECTED_MODE_WEIGHT else 1f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "expression-mode-weight",
                )
                ToggleButton(
                    checked = checked,
                    onCheckedChange = { if (!checked) onModeChange(entry) },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    modifier = Modifier.weight(weight).semantics { role = Role.Tab },
                ) {
                    if (checked) {
                        Icon(
                            painterResource(Res.drawable.check_24dp),
                            contentDescription = null,
                            modifier = Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize),
                        )
                    }
                    Text(
                        when (entry) {
                            ExpressionMode.Emoji -> stringResource(Res.string.stickers_tab_emoji)
                            ExpressionMode.Stickers -> stringResource(Res.string.stickers_tab_stickers)
                            ExpressionMode.Gifs -> stringResource(Res.string.stickers_tab_gifs)
                        },
                        maxLines = 1,
                    )
                }
            }
        }

        if (mode == ExpressionMode.Emoji || !stickersAvailable) {
            EmojiPanel(
                viewModel = viewModel,
                draft = draft,
                onDraftEdit = onDraftEdit,
                languageCodes = languageCodes,
                draftFormats = draftFormats,
                onCustomEmoji = onCustomEmoji?.takeIf { customEmojiAllowed },
            )
            return@ModalBottomSheet
        }

        if (mode == ExpressionMode.Gifs) {
            GifPanel(
                chatId = chatId,
                // Jako u samolepky: nejdřív sheet schovat, pak poslat.
                onPick = { gif -> scope.launch { sheetState.hide() }.invokeOnCompletion { onPickGif(gif) } },
                sendMenu = sendMenu,
                onPickWith = { gif, choice ->
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onPickGifWith(gif, choice) }
                },
                pickLabel = pickLabel,
            )
            return@ModalBottomSheet
        }

        ControlledSearchPill(
            query = searchText,
            placeholder = stringResource(Res.string.stickers_search),
            clearDescription = stringResource(Res.string.stickers_clear_search),
            onQueryChange = {
                searchText = it
                // Psaní kategorii zruší: hledá se buď text, nebo kategorie.
                categoryName = null
                viewModel.search(it, languageCodes)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )

        StickerCategoryRow(
            categories = categories,
            selectedName = categoryName,
            onSelect = { category ->
                // Kategorie je hledání bez psaní: klávesnice by jen překryla výsledky.
                keyboard?.hide()
                focusManager.clearFocus()
                searchText = ""
                if (category.name == categoryName) {
                    categoryName = null
                    viewModel.search("", languageCodes)
                } else {
                    categoryName = category.name
                    viewModel.searchCategory(category)
                }
            },
        )

        /*
         * Hledání nahradí záložky i stránky, ale ve STEJNĚ vysoké ploše — jinak by sheet při
         * prvním písmenu poskočil. Výsledky se ukazují podle textu v poli, ne podle stavu
         * hledání: po smazání textu se záložky vrátí hned, bez čekání na debounce.
         */
        if (searchText.isNotBlank() || categoryName != null) {
            Box(Modifier.fillMaxWidth().height(STICKER_TAB_ROW_HEIGHT + STICKER_PICKER_HEIGHT + sheetBottomInset())) {
                StickerSearchResults(
                    search = search,
                    // Výsledky jsou jediná mřížka na obrazovce, hrají celé.
                    cells = cells,
                    installedSetIds = state.installedSetIds,
                    onOpenSet = { openSetId = it },
                    onInstallSet = viewModel::installSet,
                )
            }
            return@ModalBottomSheet
        }

        StickerTabsPager(
            state = state,
            viewModel = viewModel,
            cells = cells,
            onOpenSet = { openSetId = it },
        )
    }
}

/**
 * Řádek záložek a pod ním jejich stránky.
 *
 * Otevře se na záložce, na které byl uživatel naposledy ([AppSettings.lastStickerTab]) — kdo
 * posílá z jedné sady, nemusí k ní pokaždé dojíždět. `PagerState` proto vzniká až se seznamem
 * sad: s prvním stavem (jen Nedávné, Oblíbené, Trendy) by se výběr otevřel na Nedávných a pak
 * přeskočil na sadu. Čekání je dotaz do lokální databáze TDLib, mezitím drží místo indikátor
 * ve stejně vysoké ploše, takže sheet neposkočí.
 *
 * Pamatuje se USAZENÁ stránka, ne každá, přes kterou prst přejel. Sada, která mezitím zmizela,
 * se nenajde a výběr začne Nedávnými.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun StickerTabsPager(
    state: StickerPickerState,
    viewModel: StickerPickerViewModel,
    cells: StickerCells,
    onOpenSet: (Long) -> Unit,
) {
    if (!state.loaded) {
        Box(
            Modifier.fillMaxWidth().height(STICKER_TAB_ROW_HEIGHT + STICKER_PICKER_HEIGHT + sheetBottomInset()),
            contentAlignment = Alignment.Center,
        ) { LoadingIndicator() }
        return
    }

    val scope = rememberCoroutineScope()
    val tabs by rememberUpdatedState(state.tabs)
    // Počet stránek se mění: sada přibude nebo zmizí i za otevřeného výběru. Proto lambda, ne číslo.
    val pagerState = rememberPagerState(
        initialPage = remember { state.tabs.indexOfStored(viewModel.lastTabKey).coerceAtLeast(0) },
        pageCount = { tabs.size },
    )
    LaunchedEffect(pagerState) {
        snapshotFlow { tabs.getOrNull(pagerState.settledPage)?.storageKey() }
            .filterNotNull()
            .distinctUntilChanged()
            .collect(viewModel::rememberTab)
    }

        StickerTabRow(
            tabs = state.tabs,
            // `currentPage` se přepne v půlce swipu, takže indikátor jde s prstem, ne až po dojetí.
            selectedIndex = pagerState.currentPage.coerceIn(0, state.tabs.lastIndex),
            onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
            modifier = Modifier.height(STICKER_TAB_ROW_HEIGHT),
        )

        HorizontalPager(
            state = pagerState,
            // Klíč podle záložky, ne indexu: až dorazí sady, stránky nedávných a oblíbených zůstanou
            // tytéž a nerozsype se jim stav (pozice scrollu).
            key = { index -> state.tabs.getOrNull(index)?.storageKey() ?: index },
            modifier = Modifier.fillMaxWidth().height(STICKER_PICKER_HEIGHT + sheetBottomInset()),
        ) { page ->
            val tab = state.tabs.getOrNull(page) ?: return@HorizontalPager
            LaunchedEffect(tab) { viewModel.load(tab) }

            if (tab == StickerTab.Trending) {
                TrendingPage(
                    viewModel = viewModel,
                    onOpenSet = onOpenSet,
                )
                return@HorizontalPager
            }

            StickerPage(
                tab = tab,
                stickers = state.stickersOf(tab),
                onClearRecent = viewModel::clearRecent,
                cells = cells,
            )
        }
}

/**
 * Samolepka poslaná z detailu sady otevřeného nad výběrem. Oba sheety se zavřou: detail sám,
 * výběr přes [pick] — ten ho schová animací a pak samolepku pošle.
 */
@Composable
private fun TrendingSetSheetHost(
    setId: Long?,
    onClose: () -> Unit,
    pick: (StickerItem) -> Unit,
) {
    setId ?: return
    StickerSetSheet(
        setId = setId,
        onPick = { sticker ->
            onClose()
            pick(sticker)
        },
        onDismiss = onClose,
    )
}

/**
 * Stabilní klíč záložky: klíč stránky pageru i hodnota pro [AppSettings.lastStickerTab]. Sada
 * podle id, ne podle pořadí — pořadí sad si uživatel mění a přidaná sada by ostatní posunula.
 */
internal fun StickerTab.storageKey(): String = when (this) {
    StickerTab.Recent -> "recent"
    StickerTab.Favorites -> "favorites"
    StickerTab.Trending -> "trending"
    is StickerTab.Set -> "set:${summary.id}"
    // Vlastní klíč, ne „set:": jinde se tatáž sada ukáže jako obyčejná, nebo vůbec.
    is StickerTab.Group -> "group:${group.set.id}"
}

/** Index záložky uložené pod [key], nebo -1 (nic uloženo, sada mezitím odebraná). */
internal fun List<StickerTab>.indexOfStored(key: String?): Int =
    if (key == null) -1 else indexOfFirst { it.storageKey() == key }

/**
 * Samolepka ve výběru.
 *
 * Bez [playing] **nehraje** a kreslí se nejlevnější dostupnou podobou: rastrový náhled, pak statická
 * `.webp`, a teprve když není ani jedno, první snímek `.tgs` (ten znamená rozbalit a rozparsovat
 * animaci). Tak se kreslí všude, kde je vedle sebe víc sad naráz — obálky v záložkách, ukázky
 * v trendech.
 *
 * [playing] ji rozhýbe — mřížku jedné sady, nebo podrženou samolepku. Do načtení animace drží místo
 * tentýž statický náhled, takže se samolepka rozběhne na místě, bez probliknutí. Statická `.webp`
 * nemá co přehrát a zůstane stát. Videosamolepka `.webm` hraje přes [VideoSticker] (na iOS
 * zůstane náhledem).
 */
@Composable
internal fun StickerPreview(
    sticker: MessageMedia.Sticker,
    playing: Boolean,
    modifier: Modifier = Modifier,
    maxFrameRate: Int = FULL_STICKER_FRAME_RATE,
) {
    val still = sticker.thumbnailFileId ?: sticker.fileId
    val description = sticker.emoji.ifBlank { stringResource(Res.string.media_sticker) }
    val animation = sticker.animationFileId
    val video = sticker.videoFileId

    val stillImage: @Composable () -> Unit = {
        if (still != null) {
            RemoteImage(
                fileId = still,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                background = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
                placeholderContent = { StickerOutline(sticker) },
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmojiFallback(sticker.emoji) }
        }
    }

    when {
        animation != null && playing -> AnimatedSticker(
            fileId = animation,
            contentDescription = description,
            maxFrameRate = maxFrameRate,
            modifier = modifier,
            placeholder = stillImage,
        )

        // Videosamolepka hraje jen tam, kde má hrát; jinak (a na iOS) zůstane náhledem.
        video != null && playing -> VideoSticker(
            fileId = video,
            contentDescription = description,
            modifier = modifier,
            placeholder = stillImage,
        )

        // Bez náhledu je první snímek animace pořád lepší než emoji.
        animation != null && still == null -> AnimatedSticker(
            fileId = animation,
            contentDescription = description,
            isPlaying = false,
            modifier = modifier,
            placeholder = stillImage,
        )

        else -> Box(modifier) { stillImage() }
    }
}

/**
 * Obrys samolepky (`getStickerOutlineSvgPath`), dokud se nenačte — tvar místo prázdného místa,
 * jako u oficiálních klientů. Souřadnice jsou v rozměrech samolepky, takže se zmenší stejně jako
 * obrázek (`ContentScale.Fit`, na střed). Neznámý obrys = nic.
 */
@Composable
private fun StickerOutline(sticker: MessageMedia.Sticker) {
    val repository = koinInject<StickerRepository>()
    val svg by produceState("", sticker.stickerFileId) { value = repository.outline(sticker.stickerFileId) }
    val path = remember(svg) { svg.takeIf { it.isNotBlank() }?.let { runCatching { PathParser().parsePathString(it).toPath() }.getOrNull() } }
        ?: return
    val color = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(Modifier.fillMaxSize()) {
        val width = sticker.width.takeIf { it > 0 } ?: return@Canvas
        val height = sticker.height.takeIf { it > 0 } ?: return@Canvas
        val scale = minOf(size.width / width, size.height / height)
        translate(left = (size.width - width * scale) / 2f, top = (size.height - height * scale) / 2f) {
            scale(scale, pivot = Offset.Zero) { drawPath(path, color) }
        }
    }
}

@Composable
private fun EmojiFallback(emoji: String) {
    Text(emoji, style = MaterialTheme.typography.headlineMedium)
}

/** Buňka mřížky. Na telefonu pět sloupců, jako v Telegramu. */
internal val STICKER_CELL = 76.dp

/** Kolikrát je vybraný režim (Emoji / Samolepky / GIFy) širší než ostatní — místo na fajfku. */
private const val SELECTED_MODE_WEIGHT = 1.4f
