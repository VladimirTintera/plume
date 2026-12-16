package eu.tintera.plume.features.chats

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.ui.WithTooltip
import eu.tintera.plume.core.adaptive.LocalListPaneToggle
import eu.tintera.plume.core.telegram.SponsoredSearchChat
import eu.tintera.plume.core.settings.StoredPhotoDescription
import eu.tintera.plume.core.bookmarks.MessageBookmark
import eu.tintera.plume.resources.chats_search_ai
import eu.tintera.plume.resources.auto_awesome_24dp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import eu.tintera.plume.core.telegram.MessageSearchFilter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AppBarWithSearch
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarScrollBehavior
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_search
import eu.tintera.plume.resources.search_24dp
import eu.tintera.plume.core.telegram.ConnectionState
import eu.tintera.plume.core.ui.ConnectionStatusIcon
import eu.tintera.plume.core.ui.label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.adaptive.WindowControlsSpace
import eu.tintera.plume.core.adaptive.LocalWindowControlsClearance
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace

/**
 * Hlavička seznamu chatů: vyhledávací pilulka, na jejím konci [trailing] (hromádka příběhů)
 * a VEDLE ní [actions] (fotka účtu s menu).
 *
 * **Pilulka se nerozbaluje, jen otevře hledání** ([onOpenSearch] → `ChatSearchRoute`,
 * `ChatSearchScreen`). Hledání je vlastní obrazovka v panelu seznamu (`docs/navrh-hledani.md`):
 * dřív se z pilulky rozbalovalo na telefonu přes celou obrazovku a na široké ploše jako malý
 * panel pod pilulkou nad seznamem — popup s řadou obcházek a výsledky nacpanými do okénka.
 * Pole v pilulce proto není, jen nápověda; `AppBarWithSearch` zůstává kvůli tvaru, barvám,
 * odjíždění při scrollu a slotu pro fotku účtu.
 *
 * **Fotka účtu stojí mimo pilulku**, ve slotu `actions` baru. Dokud byla uvnitř (vzor Gmailu),
 * ťuknutí kousek vedle fotky padlo na pilulku a místo menu se otevřelo hledání: hranice
 * tlačítka uvnitř tónové plochy není vidět. Mezera mezi pilulkou a fotkou je teď mrtvá zóna
 * a fotka mohla vyrůst.
 *
 * Nahradila `LargeFlexibleTopAppBar`. Ten byl hezký jen rozbalený: sbalený přešel na
 * `surfaceContainer`, tedy pruh přes celou šířku v roli, která jinde v seznamu není, a na
 * rozloženém Foldu stál vedle 64dp hlavičky konverzace bar jiné výšky i barvy. Pilulka je
 * zaoblený blok jako skupiny chatů, bar kolem ní má barvu stránky i po odscrollování a je
 * vysoký přesně jako hlavička konverzace.
 *
 * **Při scrollu dolů bar odjede ([scrollBehavior], `enterAlways`), ale stav spojení ho přivolá
 * zpátky.** Odjetý bar by jinak schoval jediné vysvětlení, proč nic nechodí. Pás pod stavovou
 * lištou kreslí seznam chatů.
 *
 * **Stav spojení je nápověda pilulky** ([connection]) a místo lupy jeho znak
 * ([ConnectionStatusIcon]), ne nadpis ani vlastní prvek. Výjimka je úzká hlavička bez pilulky
 * ([CompactChatListHeader]), tam stojí stav i příběhy samostatně. Skoro celou dobu je `null` a pak je
 * vidět jen „Hledat v chatech"; nadpis „Chaty" by jen opakoval, co říká navigace. Fotka účtu
 * stav nenese — je to identita, ne kontrolka.
 */
@Composable
internal fun ChatSearchBar(
    connection: ConnectionState?,
    scrollBehavior: SearchBarScrollBehavior,
    onOpenSearch: () -> Unit,
    /** Hromádka příběhů na konci pilulky, v úzké hlavičce samostatně; [Color] je plocha pod ní (lem). */
    stories: @Composable (rim: Color) -> Unit,
    /** Vedle pilulky, na ploše stránky (menu účtu). */
    actions: @Composable RowScope.() -> Unit,
) {
    // `AppBarWithSearch` stav chce; pole v pilulce není, takže se nikdy nerozbalí.
    val searchBarState = rememberSearchBarState()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    // Bar má barvu stránky i nad odscrollovaným seznamem — tónovaný pruh přes celou šířku byl
    // to, co vadilo na sbaleném velkém baru. Odstup od obsahu nese pilulka.
    val colors = SearchBarDefaults.appBarWithSearchColors(
        scrolledAppBarContainerColor = MaterialTheme.colorScheme.surface,
    )

    // Výpadek spojení bar vrátí, i když je odjetý.
    LaunchedEffect(connection != null) {
        val scroll = scrollBehavior.scrollState
        if (connection != null && scroll.scrollOffset != 0f) {
            animate(scroll.scrollOffset, 0f, animationSpec = spatial) { value, _ ->
                scroll.scrollOffset = value
            }
        }
    }

    val searchLabel = stringResource(Res.string.chats_search)
    val morph = LocalSearchMorph.current
    // Pilulka zmizela (sbalený sloupec, jiná obrazovka): pole by jinak rostlo ze staré polohy.
    DisposableEffect(morph) { onDispose { morph?.pill = null } }
    val pill = @Composable {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchBarDefaults.InputFieldHeight)
                // Odtud vyroste pole hledání (`SearchMorph`).
                .onGloballyPositioned { coordinates -> morph?.pill = Rect(coordinates.positionInRoot(), coordinates.size.toSize()) }
                .clip(SearchBarDefaults.inputFieldShape)
                .clickable(onClickLabel = searchLabel, role = Role.Button, onClick = onOpenSearch),
        ) {
            /*
             * Lupa, nebo bez spojení jeho znak. Prolnutí, ne fade through jako u nápovědy: dvě
             * malé ikony přes sebe se nepletou jako dva texty. Klíč je jen „je výpadek": mezi
             * stavy výpadku se přechod nespouští (ten si řeší znak sám) a odcházející znak si
             * nechá poslední stav, ne `null`.
             */
            val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            Box(Modifier.padding(start = 4.dp).size(48.dp), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = connection,
                    transitionSpec = { fadeIn(effects) togetherWith fadeOut(fastEffects) },
                    contentAlignment = Alignment.Center,
                    contentKey = { it != null },
                    label = "search-leading",
                ) { shown ->
                    if (shown != null) {
                        ConnectionStatusIcon(shown)
                    } else {
                        Icon(
                            painterResource(Res.drawable.search_24dp),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            /*
             * Nápověda nese stav spojení (znak místo lupy ukazuje, ŽE něco není v pořádku, text
             * CO). Výměna je fade through, ne `Crossfade`: dva texty na témže místě napůl
             * průhledné přes sebe („Čekání na síť" přes „Připojování") se nedají přečíst
             * a vypadají jako chyba vykreslení — tatáž úvaha jako u přechodů mezi obrazovkami.
             */
            val hint = connection?.label() ?: Res.string.chats_search
            AnimatedContent(
                targetState = hint,
                transitionSpec = {
                    fadeIn(tween(HINT_FADE_IN_MS, delayMillis = HINT_FADE_OUT_MS, easing = LinearOutSlowInEasing)) togetherWith
                        fadeOut(tween(HINT_FADE_OUT_MS, easing = FastOutLinearInEasing))
                },
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            ) {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.padding(end = 4.dp)) { stories(MaterialTheme.colorScheme.surfaceContainerHigh) }
        }
    }

    // Barva stránky výslovně. Bar ji má mít sám (`appBarContainerColor`), ale bez scroll
    // behavior ji v téhle alphě nenakreslil a chaty pod ním prosvítaly.
    BoxWithConstraints(
        Modifier
            .background(MaterialTheme.colorScheme.surface)
            .then(scrollBehavior.searchBarScrollBehaviorModifier),
    ) {
        // Desktop: v řádku se semafory jim pilulka nechá místo (`LocalWindowControlsClearance`).
        val clearance = LocalWindowControlsClearance.current
        val windowControls = clearance.start > 0.dp
        // Vedle konverzace přepínač sbalení seznamu před pilulkou, na Macu hned za semafory.
        val listToggle = LocalListPaneToggle.current
        /*
         * Okraj navíc, aby pilulka a fotka účtu stály na hraně bloků seznamu (16 dp), ne 8 dp od
         * kraje, jak je to v `AppBarWithSearch` výchozí. Ne před přepínačem seznamu (holá ikona
         * má odsazení svoje) a ne vpravo pod tlačítky Windows. Za semafory Macu ano: šířka
         * semaforů je laděná na holou ikonu a pilulka bez toho přilehla ([FilledShapeGap]).
         */
        val edgeStart = if (listToggle != null) 0.dp else HEADER_EDGE
        val edgeEnd = if (clearance.end > 0.dp) 0.dp else HEADER_EDGE
        /*
         * Kolik by zbylo na pilulku: řádek bez tlačítek okna, přepínače, fotky účtu a okrajů baru.
         * Pod prahem je z pilulky lupa a stav spojení i příběhy stojí samostatně
         * ([CompactChatListHeader]). Na telefonu místo je, tam zůstává pilulka.
         */
        val pillRoom = maxWidth - clearance.start - clearance.end - HEADER_BUTTON * 2 -
            (if (listToggle != null) HEADER_BUTTON else 0.dp) - HEADER_PADDING - edgeStart - edgeEnd
        val compact = pillRoom < PILL_MIN_WIDTH
        val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = compact,
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
            label = "chat-list-header",
        ) { iconOnly ->
            if (iconOnly) {
                CompactChatListHeader(
                    connection = connection,
                    onOpenSearch = onOpenSearch,
                    stories = stories,
                    actions = actions,
                    edge = PaddingValues(start = edgeStart, end = edgeEnd),
                )
                return@AnimatedContent
            }
            AppBarWithSearch(
                state = searchBarState,
                inputField = pill,
                navigationIcon = if (windowControls || listToggle != null) {
                    { WindowControlsSpace { listToggle?.let { ListPaneToggleButton(it, collapsed = false) } } }
                } else {
                    null
                },
                actions = {
                    actions()
                    WindowControlsEndSpace()
                },
                colors = colors,
                contentPadding = PaddingValues(start = edgeStart, end = edgeEnd),
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
            )
        }
    }
}

/**
 * Hlavička seznamu, na jehož pilulku nezbývá místo (desktop vedle konverzace: semafory, přepínač
 * a fotka účtu z 360 dp sebraly přes polovinu). Lupa jako akce, ze které pole hledání vyroste
 * stejně jako z pilulky ([SearchMorph]), a co pilulka nesla, stojí samostatně: stav spojení
 * (znak a věta, jinak by výpadek nebylo vidět) a hromádka příběhů.
 */
@Composable
private fun CompactChatListHeader(
    connection: ConnectionState?,
    onOpenSearch: () -> Unit,
    stories: @Composable (rim: Color) -> Unit,
    actions: @Composable RowScope.() -> Unit,
    /** Okraj navíc ke kraji řádku, jako u pilulky (hrana bloků seznamu). */
    edge: PaddingValues,
) {
    val morph = LocalSearchMorph.current
    val listToggle = LocalListPaneToggle.current
    val searchLabel = stringResource(Res.string.chats_search)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .height(TopAppBarDefaults.TopAppBarExpandedHeight)
            .padding(edge)
            .padding(horizontal = 4.dp),
    ) {
        WindowControlsSpace { listToggle?.let { ListPaneToggleButton(it, collapsed = false) } }
        Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = connection,
                transitionSpec = { fadeIn(effects) togetherWith fadeOut(fastEffects) },
                contentKey = { it != null },
                label = "compact-connection",
            ) { shown ->
                if (shown != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ConnectionStatusIcon(shown, size = 20.dp)
                        shown.label()?.let { label ->
                            Text(
                                stringResource(label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        stories(MaterialTheme.colorScheme.surface)
        WithTooltip(label = searchLabel, position = TooltipAnchorPosition.Below) {
            IconButton(
                onClick = onOpenSearch,
                shapes = IconButtonDefaults.shapes(),
                // Odtud vyroste pole hledání, jako z pilulky.
                modifier = Modifier.onGloballyPositioned { coordinates ->
                    morph?.pill = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
                },
            ) {
                Icon(
                    painterResource(Res.drawable.search_24dp),
                    contentDescription = searchLabel,
                    modifier = Modifier.collapseFlight("search"),
                )
            }
        }
        actions()
        WindowControlsEndSpace()
    }
}

/** Nejužší pilulka, ve které se vejde lupa, „Hledat v chatech" a hromádka příběhů. */
private val PILL_MIN_WIDTH = 220.dp

/** Tlačítko v řádku hlavičky (přepínač seznamu, fotka účtu). */
private val HEADER_BUTTON = 48.dp

/** Okraje a mezery, které si `AppBarWithSearch` dává kolem pilulky. */
private val HEADER_PADDING = 32.dp

/**
 * Okraj navíc k výchozímu odsazení `AppBarWithSearch`: pilulka (8 + 8 dp) a fotka účtu
 * (4 + 8 dp k terči, 4 dp terč k fotce) pak končí na 16 dp, na hraně bloků seznamu, lišty
 * složek a FAB. S výchozími 8 dp hlavička přečnívala seznam na obou stranách.
 */
private val HEADER_EDGE = 8.dp

/**
 * Co pilulka a výsledky hlásí hledání ([ChatSearch]): dotaz, rozbalení, filtr a další stránku
 * zpráv.
 */
internal data class ChatSearchControls(
    val onQueryChange: (String) -> Unit,
    /** Návrhy (nejčastější, historie) se načítají jen při otevřeném hledání. */
    val onExpandedChange: (Boolean) -> Unit,
    val onFilterChange: (MessageSearchFilter) -> Unit,
    /** Další stránka zpráv, jakmile se ve výsledcích listuje ke konci. */
    val onLoadMoreMessages: () -> Unit,
)

/** Co hledání prochází v zařízení, ne na serveru: záložky zpráv a fotky popsané modelem. */
internal data class LocalSearchSources(
    /** Záložky zpráv napříč chaty; ty, jejichž text sedí na dotaz, mají vlastní blok výsledků. */
    val bookmarks: List<MessageBookmark> = emptyList(),
    /** Názvy chatů záložek i popsaných fotek. */
    val chatTitles: Map<Long, String> = emptyMap(),
    /** Fotky popsané modelem v zařízení; hledání je najde podle popisu. */
    val describedPhotos: List<StoredPhotoDescription> = emptyList(),
)

/** Co udělá ťuknutí na výsledek hledání (`ChatSearchScreen`). */
internal data class SearchResultClicks(
    val onPick: (chatId: Long, slot: AccountSlot?) -> Unit,
    val onMessageClick: (chatId: Long, messageId: Long, topicId: Int?, slot: AccountSlot?) -> Unit,
    /** Hledaný výraz nebo hashtag z historie: hledá se znovu, jako by ho uživatel napsal. */
    val onPickQuery: (String) -> Unit,
    val onPickSponsored: (SponsoredSearchChat) -> Unit,
)

/** Výměna nápovědy pilulky: stará zmizí, nová se objeví až potom (stejná čísla jako fade through obrazovek). */
private const val HINT_FADE_OUT_MS = 90
private const val HINT_FADE_IN_MS = 210

/** Ikona „Hledat s AI"; během čtení modelem se místo ní točí indikátor. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AiSearchButton(busy: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !busy, shapes = IconButtonDefaults.shapes()) {
        if (busy) {
            LoadingIndicator(Modifier.size(24.dp))
        } else {
            Icon(
                painterResource(Res.drawable.auto_awesome_24dp),
                contentDescription = stringResource(Res.string.chats_search_ai),
            )
        }
    }
}
