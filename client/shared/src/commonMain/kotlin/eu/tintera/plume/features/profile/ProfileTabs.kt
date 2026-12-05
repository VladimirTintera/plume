package eu.tintera.plume.features.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.resources.profile_tab_stories
import eu.tintera.plume.resources.history_toggle_off_24dp
import eu.tintera.plume.resources.profile_tab_voice
import eu.tintera.plume.resources.mic_24dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.horizontalScroll
import eu.tintera.plume.resources.profile_tab_similar_channels
import eu.tintera.plume.resources.profile_tab_common_groups
import eu.tintera.plume.resources.profile_tab_video_notes
import eu.tintera.plume.resources.profile_tab_gifs
import eu.tintera.plume.resources.campaign_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.resources.gif_box_24dp
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.files.opensInViewer
import eu.tintera.plume.resources.profile_tab_music
import eu.tintera.plume.resources.profile_search_files
import eu.tintera.plume.resources.profile_search_links
import eu.tintera.plume.resources.profile_search_music
import eu.tintera.plume.resources.music_note_24dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import eu.tintera.plume.core.telegram.SharedMediaKind
import org.koin.compose.koinInject
import eu.tintera.plume.resources.profile_tab_files
import eu.tintera.plume.resources.profile_tab_links
import eu.tintera.plume.resources.profile_tab_media
import eu.tintera.plume.resources.profile_tab_members
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.width
import eu.tintera.plume.resources.description_filled_24dp
import eu.tintera.plume.resources.group_filled_24dp
import eu.tintera.plume.resources.link_24dp
import eu.tintera.plume.resources.perm_media_filled_24dp
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_tab_gifts
import eu.tintera.plume.resources.redeem_24dp
import eu.tintera.plume.resources.videocam_24dp
import eu.tintera.plume.features.settings.label
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Hlavička, pod ní lepící záložky a pod nimi stránky — celé to je JEDNA scrollovatelná plocha.
 *
 * **Profil kolem záložek NENÍ `LazyColumn`.** Obsah záložky je sám svislý seznam a dva svislé
 * scrolly do sebe Compose nezměří, když vnitřní dostane nekonečnou výšku. Proto je vnější sloupec
 * `verticalScroll` a pager v něm má PEVNOU výšku (plocha bez záložek): spodek pageru dosedne na
 * spodek obrazovky přesně ve chvíli, kdy hlavička odjede, a záložky tím zůstanou přilepené nahoře.
 *
 * **Hlavička se musí dát táhnout.** Dřív byla nakreslená přes stránky a posouval ji jen
 * `NestedScrollConnection` ze seznamu pod ní — tah prstem přes fotku nebo údaje nedělal nic
 * a u krátké záložky nebylo čím hlavičku sbalit. Teď ji nese vnější scroll.
 *
 * **Pořadí při scrollu dolů obrací [collapseFirst]**: napřed se sbalí hlavička, teprve zbytek
 * dostane seznam. Nahoru to platí samo — vnější scroll dostane jen to, co seznam nespotřeboval,
 * tedy až když dojede na začátek; totéž u flingu.
 */
@Composable
internal fun ProfileTabs(
    state: ChatProfileState,
    tabs: List<ProfileTab>,
    viewModel: ChatProfileViewModel,
    scrollState: ScrollState,
    header: @Composable () -> Unit,
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenMessage: (messageId: Long) -> Unit,
    onOpenStories: (storyIds: List<Int>, startStoryId: Int) -> Unit,
) {
    /*
     * Počet stránek i klíč čtou TÝŽ stav. Pager je uvnitř `BoxWithConstraints`
     * (`SubcomposeLayout`), takže počet se zapíše hned v rekompozici, ale klíče se přepočítají
     * až v subkompozici při layoutu — a mezi tím by se nový počet potkal se starým seznamem.
     */
    val currentTabs by rememberUpdatedState(tabs)
    val pagerState = rememberPagerState { currentTabs.size }
    val density = LocalDensity.current
    var tabsHeight by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val collapseFirst = remember(scrollState) { collapseFirst(scrollState) }

    // Hlavní záložka, kterou zvolil člověk nebo správci kanálu: profil na ni přeskočí, jakmile
    // se objeví (záložky přibývají, jak dorážejí počty a dárky). Jen jednou a jen dokud uživatel
    // sám nepřepnul — jinak by mu záložka pod rukama uskočila.
    val mainTab = state.profile?.mainTab?.toProfileTab()
    var mainTabDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(mainTab, tabs) {
        if (mainTabDone || mainTab == null) return@LaunchedEffect
        if (pagerState.currentPage != 0) {
            mainTabDone = true
            return@LaunchedEffect
        }
        val index = tabs.indexOf(mainTab)
        if (index >= 0) {
            pagerState.scrollToPage(index)
            mainTabDone = true
        }
    }

    // Záložka vyžádaná zvenčí („Všechna média" v prohlížeči): má přednost před hlavní záložkou.
    ProfileTabRequestEffect(
        requests = koinInject(),
        chatId = viewModel.chatId,
        tabs = tabs,
        pagerState = pagerState,
        scrollState = scrollState,
        onHandled = { mainTabDone = true },
    )

    // Stránky začínají pod záložkami a mají vzduch od okrajů, jako skupiny v seznamu chatů.
    val contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 8.dp,
        bottom = bottomPadding,
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageHeight = (maxHeight - topPadding - with(density) { tabsHeight.toDp() }).coerceAtLeast(0.dp)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = topPadding),
        ) {
            header()
            ProfileTabSelector(
                tabs = currentTabs,
                selected = pagerState.currentPage,
                onSelect = { scope.launch { pagerState.animateScrollToPage(it) } },
                modifier = Modifier.onSizeChanged { tabsHeight = it.height },
            )
            HorizontalPager(
                state = pagerState,
                key = { currentTabs.getOrNull(it)?.key ?: it.toString() },
                // Stránky nesahají k sobě; při swipu je mezi bloky vidět mezera.
                pageSpacing = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pageHeight)
                    .nestedScroll(collapseFirst),
            ) { page ->
                val tab = currentTabs.getOrNull(page) ?: return@HorizontalPager
                // Stránka se načte, až když se poprvé ukáže; pager skládá jen viditelné.
                LaunchedEffect(tab) {
                    if (tab is ProfileTab.Shared) viewModel.loadShared(tab.kind)
                }
                TabContent(
                    tab = tab,
                    state = state,
                    viewModel = viewModel,
                    contentPadding = contentPadding,
                    onOpenMessage = onOpenMessage,
                    onOpenStory = { storyId ->
                        onOpenStories(state.profileStories?.items.orEmpty().map { it.storyId }, storyId)
                    },
                )
            }
        }
    }
}

/**
 * Scroll dolů (obsah jede nahoru) si napřed vezme vnější plocha, dokud hlavička neodjede.
 *
 * Bez toho by se nejdřív scrolloval seznam v záložce a hlavička by zůstala stát, dokud by seznam
 * nedojel na konec — u dlouhé mřížky médií nikdy.
 */
private fun collapseFirst(outer: ScrollState) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y >= 0f) return Offset.Zero
        val consumed = outer.dispatchRawDelta(-available.y)
        return Offset(0f, -consumed)
    }
}

/**
 * Záložky jako spojená skupina přepínacích tlačítek (M3 Expressive connected button group).
 *
 * Klasický `PrimaryTabRow` s podtržením je vzhled z M2 a v profilu, kde je všechno ostatní
 * zaoblený blok, působil jako cizí prvek. Vybraná záložka je plná `primary` a zakulatí se celá,
 * takže se pozná tvarem i barvou. Pozadí má barvu stránky: přilepené nahoře překrývá nic.
 *
 * **Vybraná záložka si přianimuje ikonu a o ni se rozšíří** (váha 1 → [SELECTED_TAB_WEIGHT]).
 * Se stejnou šířkou všech by se ikona do čtvrtiny řádku vešla jen na úkor popisku („Čle…").
 * Ikona i šířka jedou jednou pružinou (`defaultSpatialSpec`), aby se text nepřeskládal skokem.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileTabSelector(
    tabs: List<ProfileTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.size <= MAX_FITTING_TABS) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            modifier = modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = TABS_PADDING, vertical = 8.dp)
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { index, tab ->
                val weight by animateFloatAsState(
                    targetValue = if (index == selected && tabs.size > 1) SELECTED_TAB_WEIGHT else 1f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "profile-tab-weight",
                )
                ProfileTabButton(tabs, index, tab, selected, onSelect, Modifier.weight(weight))
            }
        }
        return
    }

    /*
     * Víc než čtyři záložky: každé tlačítko má svoji šířku. Když se vejdou, rozdělí se zbylé
     * místo rovným dílem (řada s mezerou vpravo vypadala nedodělaně); když ne, řada se posouvá
     * do strany a vybraná se po změně — i tahem pageru — posune do viditelné části.
     */
    val rowScroll = rememberScrollState()
    val tabStarts = remember { mutableMapOf<Int, Int>() }
    val margin = with(LocalDensity.current) { TABS_PADDING.roundToPx() }
    LaunchedEffect(selected) {
        tabStarts[selected]?.let { rowScroll.animateScrollTo((it - margin).coerceAtLeast(0)) }
    }
    BoxWithConstraints(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        val viewport = constraints.maxWidth
        Layout(
            content = {
                tabs.forEachIndexed { index, tab -> ProfileTabButton(tabs, index, tab, selected, onSelect) }
            },
            modifier = Modifier
                .horizontalScroll(rowScroll)
                .padding(horizontal = TABS_PADDING, vertical = 8.dp)
                .selectableGroup(),
        ) { measurables, _ ->
            val gap = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx()
            val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
            val available = viewport - 2 * TABS_PADDING.roundToPx() - gap * (measurables.size - 1)
            val extra = ((available - natural.sum()) / measurables.size).coerceAtLeast(0)
            val placeables = measurables.mapIndexed { index, measurable ->
                val width = natural[index] + extra
                measurable.measure(Constraints(minWidth = width, maxWidth = width))
            }
            val width = placeables.sumOf { it.width } + gap * (placeables.size - 1)
            layout(width, placeables.maxOf { it.height }) {
                var x = 0
                placeables.forEachIndexed { index, placeable ->
                    tabStarts[index] = x
                    placeable.placeRelative(x, 0)
                    x += placeable.width + gap
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileTabButton(
    tabs: List<ProfileTab>,
    index: Int,
    tab: ProfileTab,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val checked = index == selected
    ToggleButton(
        checked = checked,
        onCheckedChange = { onSelect(index) },
        shapes = when {
            tabs.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
            index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            index == tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        // Čtyři popisky se na telefon vejdou jen s užším vnitřním odsazením.
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = modifier.semantics { role = Role.Tab },
    ) {
        AnimatedVisibility(
            visible = checked,
            enter = expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Icon(
                painterResource(tab.icon()),
                contentDescription = null,
                modifier = Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize),
            )
        }
        Text(stringResource(tab.label()), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TabContent(
    tab: ProfileTab,
    state: ChatProfileState,
    viewModel: ChatProfileViewModel,
    contentPadding: PaddingValues,
    /** GIF a kolečko: zavřít profil a skočit na zprávu, prohlížeč je neumí. */
    onOpenMessage: (messageId: Long) -> Unit,
    onOpenStory: (storyId: Int) -> Unit,
) {
    when (tab) {
        ProfileTab.Stories -> ProfileStoriesGrid(
            stories = state.profileStories ?: ProfileStories(),
            contentPadding = contentPadding,
            onOpen = onOpenStory,
            onLoadMore = viewModel::loadMoreStories,
            onSelectAlbum = viewModel::selectStoryAlbum,
        )

        ProfileTab.CommonGroups -> RelatedChatsList(
            chats = state.commonGroups.orEmpty(),
            contentPadding = contentPadding,
            onOpen = viewModel::openRelatedChat,
        )

        is ProfileTab.Similar -> RelatedChatsList(
            chats = state.similarChannels.orEmpty(),
            contentPadding = contentPadding,
            onOpen = viewModel::openSimilar,
        )

        ProfileTab.Gifts -> ProfileGiftsGrid(
            gifts = state.gifts ?: ProfileGifts(),
            contentPadding = contentPadding,
            onOpen = viewModel::openGift,
            onLoadMore = viewModel::loadMoreGifts,
            onSelectCollection = viewModel::selectGiftCollection,
        )

        ProfileTab.Members -> ProfileMembersList(
            list = state.members,
            contentPadding = contentPadding,
            onOpen = viewModel::openMember,
            onManage = viewModel::openMemberActions,
            onLoadMore = viewModel::loadMoreMembers,
            hidden = state.profile?.membersHidden == true,
            search = if (state.memberSearchAvailable) {
                MemberSearch(query = state.memberQuery, onQueryChange = viewModel::searchMembers)
            } else {
                null
            },
        )

        is ProfileTab.Shared -> SharedTabFrame(
            search = if (state.sharedSearchAvailable(tab.kind)) {
                SharedSearch(
                    query = state.sharedQueries[tab.kind].orEmpty(),
                    placeholder = stringResource(tab.kind.searchPlaceholder()),
                    onQueryChange = { viewModel.searchShared(tab.kind, it) },
                )
            } else {
                null
            },
            nothingFound = state.shared[tab.kind]?.let { it.query.isNotEmpty() && it.messages.isEmpty() && !it.loading } == true,
            contentPadding = contentPadding,
            onOpenCalendar = viewModel::openMediaCalendar.takeIf {
                tab.kind == SharedMediaKind.Media && offersMediaCalendar(state.counts?.media ?: 0)
            },
        ) {
            val data = state.shared[tab.kind]
            val messages = data?.messages.orEmpty()
            val loading = data?.loading != false
            when (tab.kind) {
                SharedMediaKind.Media -> SharedMediaGrid(
                    messages = messages,
                    loading = loading,
                    contentPadding = contentPadding,
                    onOpen = viewModel::openMedia,
                    onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                    positions = state.mediaPositions,
                    onJump = { target -> viewModel.jumpShared(tab.kind, target.messageId, target.position) },
                    scrollTo = data?.scrollTo,
                    onScrolledTo = { viewModel.consumeSharedScroll(tab.kind) },
                    onLoadNewer = { viewModel.loadNewerShared(tab.kind) },
                    canLoadNewer = data?.canLoadNewer == true,
                )

                SharedMediaKind.Files -> SharedFilesList(
                    messages = messages,
                    loading = loading,
                    downloads = state.documentDownloads,
                    contentPadding = contentPadding,
                    // Obrázek a video, které prohlížeč umí, se otevřou v něm, jako v konverzaci;
                    // ostatní soubory (a co prohlížeč neumí, třeba HEIC na iOS) dostane systém.
                    onOpen = { messageId ->
                        val document = messages.firstOrNull { it.id == messageId }?.media as? MessageMedia.Document
                        if (document != null && opensInViewer(document.fileName, document.mimeType)) {
                            viewModel.openMedia(messageId)
                        } else {
                            viewModel.openDocument(messageId)
                        }
                    },
                    onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                )

                SharedMediaKind.Music -> {
                    val playback by viewModel.playback.collectAsStateWithLifecycle()
                    SharedMusicList(
                        messages = messages,
                        loading = loading,
                        playback = playback,
                        chatId = state.profile?.chatId ?: 0L,
                        contentPadding = contentPadding,
                        onToggle = viewModel::toggleMusic,
                        onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                    )
                }

                SharedMediaKind.Links -> SharedLinksList(
                    messages = messages,
                    loading = loading,
                    contentPadding = contentPadding,
                    onOpen = viewModel::openLink,
                    onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                )

                SharedMediaKind.Voice -> {
                    val playback by viewModel.playback.collectAsStateWithLifecycle()
                    SharedVoiceList(
                        messages = messages,
                        loading = loading,
                        playback = playback,
                        chatId = state.profile?.chatId ?: 0L,
                        contentPadding = contentPadding,
                        onToggle = viewModel::toggleVoice,
                        onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                    )
                }

                SharedMediaKind.Gifs, SharedMediaKind.VideoNotes -> SharedClipsGrid(
                    messages = messages,
                    loading = loading,
                    contentPadding = contentPadding,
                    onOpen = onOpenMessage,
                    onLoadMore = { viewModel.loadMoreShared(tab.kind) },
                )
            }
        }
    }
}

/** Nápověda v poli hledání záložky; média hledání nemají (viz [offersSharedSearch]). */
private fun SharedMediaKind.searchPlaceholder(): StringResource = when (this) {
    SharedMediaKind.Media, SharedMediaKind.Files, SharedMediaKind.Gifs, SharedMediaKind.VideoNotes, SharedMediaKind.Voice ->
        Res.string.profile_search_files
    SharedMediaKind.Music -> Res.string.profile_search_music
    SharedMediaKind.Links -> Res.string.profile_search_links
}

/** Klíč stránky pageru; podle indexu by se stránkám po změně záložek rozsypal scroll. */
private val ProfileTab.key: String
    get() = when (this) {
        ProfileTab.Members -> "members"
        is ProfileTab.Shared -> kind.name
        ProfileTab.CommonGroups -> "common-groups"
        is ProfileTab.Similar -> "similar"
        ProfileTab.Gifts -> "gifts"
        ProfileTab.Stories -> "stories"
    }

/** Ikona vybrané záložky; vyplněná varianta tam, kde ji Material Symbols má. */
private fun ProfileTab.icon(): DrawableResource = when (this) {
    ProfileTab.Members -> Res.drawable.group_filled_24dp
    is ProfileTab.Shared -> kind.tab.icon
    ProfileTab.CommonGroups -> Res.drawable.group_filled_24dp
    is ProfileTab.Similar -> if (bots) Res.drawable.smart_toy_24dp else Res.drawable.campaign_24dp
    ProfileTab.Gifts -> Res.drawable.redeem_24dp
    // Přerušovaný kruh — tvar, kterým Telegram příběhy značí.
    ProfileTab.Stories -> Res.drawable.history_toggle_off_24dp
}

/** Kolik záložek se vejde do řady na telefon; s víc má každá svou šířku a řada se může posouvat. */
private const val MAX_FITTING_TABS = 4

/** Odsazení řady záložek od kraje, stejné jako u stránek pod ní. */
private val TABS_PADDING = 16.dp

/** O kolik je vybraná záložka širší než ostatní — přesně tolik, aby se vešla ikona. */
private const val SELECTED_TAB_WEIGHT = 1.4f

private fun ProfileTab.label(): StringResource = when (this) {
    ProfileTab.Members -> Res.string.profile_tab_members
    is ProfileTab.Shared -> kind.tab.label
    ProfileTab.CommonGroups -> Res.string.profile_tab_common_groups
    is ProfileTab.Similar -> Res.string.profile_tab_similar_channels
    ProfileTab.Gifts -> Res.string.profile_tab_gifts
    ProfileTab.Stories -> Res.string.profile_tab_stories
}

/** Ikona (vyplněná, kde ji Material Symbols má) a popisek záložky sdílených médií v jedné tabulce. */
private class SharedTab(val icon: DrawableResource, val label: StringResource)

private val SharedMediaKind.tab: SharedTab
    get() = when (this) {
        SharedMediaKind.Media -> SharedTab(Res.drawable.perm_media_filled_24dp, Res.string.profile_tab_media)
        SharedMediaKind.Files -> SharedTab(Res.drawable.description_filled_24dp, Res.string.profile_tab_files)
        SharedMediaKind.Music -> SharedTab(Res.drawable.music_note_24dp, Res.string.profile_tab_music)
        SharedMediaKind.Links -> SharedTab(Res.drawable.link_24dp, Res.string.profile_tab_links)
        SharedMediaKind.Gifs -> SharedTab(Res.drawable.gif_box_24dp, Res.string.profile_tab_gifs)
        SharedMediaKind.VideoNotes -> SharedTab(Res.drawable.videocam_24dp, Res.string.profile_tab_video_notes)
        SharedMediaKind.Voice -> SharedTab(Res.drawable.mic_24dp, Res.string.profile_tab_voice)
    }
