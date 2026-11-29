package eu.tintera.plume.features.forum

import kotlinx.coroutines.launch
import eu.tintera.plume.resources.forum_sidebar_topic_actions
import eu.tintera.plume.resources.forum_topic_new
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.onSecondaryClick
import eu.tintera.plume.core.ui.longPress
import eu.tintera.plume.core.ui.WithTooltip
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Alignment
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.tintera.plume.core.adaptive.LocalWindowControlsClearance
import eu.tintera.plume.core.telegram.ForumLayout
import eu.tintera.plume.core.telegram.ForumRepository
import eu.tintera.plume.core.telegram.ForumTopic
import eu.tintera.plume.core.ui.ForumTopicIcon
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.ui.model.unreadBadgeText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.forum_24dp
import eu.tintera.plume.resources.forum_filled_24dp
import eu.tintera.plume.resources.forum_sidebar_all
import eu.tintera.plume.resources.forum_sidebar_label
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Konverzace skupiny s tématy, která má zvolený **panel témat po straně**
 * ([ForumLayout.Sidebar], `Supergroup.hasForumSidebar`, u chatu s botem `UserTypeBot.hasTopicSidebar`):
 * vlevo svislý pruh se záložkou „Vše"
 * (celý chat) a tématy, vpravo konverzace vybraného tématu ([content]).
 *
 * - **Výběr je stav téhle položky navigace, ne nová položka.** Výměna položky v zásobníku by
 *   na telefonu odjela sdílenou osou i s panelem; panel má stát a měnit se jen konverzace.
 *   Zpět proto zavře celou skupinu, jako z kterékoli jiné konverzace.
 * - **ViewModel tématu žije jen po dobu výběru** ([rememberTopicViewModels]): konverzace odebírá
 *   updaty, a kdyby po každém navštíveném tématu jedna zůstala, běžely by všechny naráz.
 *   Výjimkou je téma, se kterým se položka otevřela — to má ViewModel v úložišti položky,
 *   aby se konverzace nenačítala znovu, když rozložení dorazí až po prvním snímku.
 * - **Panel stojí vedle CELÉ konverzace**, i vedle její hlavičky: hlavička je částí
 *   `ConversationScreen` a vsunout pruh pod ni by znamenalo sahat do obrazovky, která je
 *   v dexu na hraně registrů (CLAUDE.md, „Obrazovka konverzace je rozdělená do částí").
 *
 * Mimo fórum s panelem ([enabled] `false`, nebo jiné rozložení) jen zavolá [content] s tématem
 * položky a nic nepřidá.
 */
@Composable
fun TopicSidebarFrame(
    chatId: Long,
    /** Téma, se kterým se položka otevřela; `null` = celý chat. */
    initialTopicId: Int?,
    /** Smí tu panel být? Ne u vlákna komentářů, Uložených zpráv, přímých zpráv kanálu a v bočním sloupci. */
    enabled: Boolean,
    /**
     * Konverzace tématu. [viewModels] je úložiště, do kterého patří její ViewModel
     * (`koinViewModel(viewModelStoreOwner = …)`); mimo panel je to úložiště položky navigace.
     */
    content: @Composable (topicId: Int?, viewModels: ViewModelStoreOwner) -> Unit,
) {
    val entryOwner = checkNotNull(LocalViewModelStoreOwner.current) { "Úložiště ViewModelů chybí." }
    if (!enabled) {
        content(initialTopicId, entryOwner)
        return
    }
    val forums = koinInject<ForumRepository>()
    // Rozložení drží ViewModel položky: po návratu (profil nad konverzací) je známé hned. Čtené
    // znovu od `null` by na první snímek ukázalo téma položky a úklid by vybrané téma zahodil.
    val holder = viewModel(entryOwner, key = "$TOPIC_SIDEBAR_KEY-$chatId") { TopicSidebarHolder(forums, chatId, initialTopicId) }
    val layout by holder.layout.collectAsState()
    // Výběr taky: `rememberSaveable` rozložení Foldu nepřežil (položka přešla do jiné scény
    // a uložený stav se nevrátil), ViewModel položky ano.
    var selected by holder.selected
    val sidebar = layout == ForumLayout.Sidebar
    // Záložky nahoře: tentýž výběr a tatáž úložiště, jen lištu kreslí hlavička konverzace.
    val snackbarHostState = remember { SnackbarHostState() }
    val tabs = if (layout == ForumLayout.Tabs) rememberTopicTabs(chatId, selected, snackbarHostState) { selected = it } else null
    // Správce může panel vypnout za běhu; pak zbude konverzace, se kterou se položka otevřela.
    val shown = if (sidebar || tabs != null) selected else initialTopicId
    val clearance = LocalWindowControlsClearance.current
    // Zpátky na téma položky: konverzace jiného tématu už nejsou vidět, jejich ViewModely pryč.
    LaunchedEffect(holder, shown, layout) { if (layout != null && shown == initialTopicId) holder.keepOnly(initialTopicId) }
    // Hlášky správy témat z panelu i záložek (odkaz zkopírován, chyba) jdou do snackbaru rámečku
    // (`snackbarHostState` výš) — konverzace má svůj ve vlastním Scaffoldu, kam rámeček nedosáhne.
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (sidebar) {
                TopicSidebar(chatId = chatId, selected = selected, onSelect = { selected = it }, snackbarHostState = snackbarHostState)
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // Začátek okna (výřez naležato) odsadil panel; konverzace vedle něj ho už nemá.
                    .then(if (sidebar) Modifier.consumeWindowInsets(SidebarInsets.only(WindowInsetsSides.Start)) else Modifier),
            ) {
                // Semafory na Macu leží nad panelem, ne nad hlavičkou konverzace — ta jim místo nedělá.
                val inner = if (sidebar) clearance.copy(start = (clearance.start - SIDEBAR_WIDTH).coerceAtLeast(0.dp)) else clearance
                CompositionLocalProvider(LocalWindowControlsClearance provides inner, LocalTopicTabs provides tabs) {
                    if (shown == initialTopicId) {
                        content(initialTopicId, entryOwner)
                    } else {
                        key(shown) { content(shown, rememberTopicViewModels(holder, shown)) }
                    }
                }
            }
        }
        SnackbarHost(
            snackbarHostState,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
        )
    }
}

/**
 * Stav záložek nahoře ([TopicTabs]). ViewModel témat má tentýž klíč jako panel po straně —
 * je to tatáž data — a posun lišty drží rámeček, ne hlavička konverzace, která se s tématem mění.
 * Správu témat (nabídka po podržení záložky, nové téma) hostí rámeček taky: hlavička se
 * s tématem skládá znovu a otevřený sheet by s ní zmizel.
 */
@Composable
private fun rememberTopicTabs(chatId: Long, selected: Int?, snackbarHostState: SnackbarHostState, onSelect: (Int?) -> Unit): TopicTabs {
    val viewModel: ForumTopicsViewModel = koinViewModel(key = "forum-sidebar-$chatId", parameters = { parametersOf(chatId) })
    val scroll = rememberScrollState()
    val onHold = rememberTopicManagement(viewModel, selected, onSelect, snackbarHostState)
    return remember(viewModel, selected, scroll, onHold) { TopicTabs(viewModel, selected, onSelect, scroll, onHold) }
}

/**
 * Správa témat mimo obrazovku seznamu (panel po straně, záložky nahoře): sheety a potvrzení
 * z [TopicSheets], hlášky do [snackbarHostState] a výběr právě založeného tématu. Vrací, čím se
 * otevře nabídka nad tématem (podržení). Přeskládání připnutých tu není — to je režim seznamu.
 */
@Composable
private fun rememberTopicManagement(
    viewModel: ForumTopicsViewModel,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    snackbarHostState: SnackbarHostState,
): (ForumTopic) -> Unit {
    val state by viewModel.state.collectAsState()
    var actionsFor by remember { mutableStateOf<ForumTopic?>(null) }
    val scope = rememberCoroutineScope()
    val noticeText = state.notice?.resolve()
    // Snackbar mimo tělo efektu: vynulování hlášky mění klíč a zrušilo by ho (jako v seznamu).
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            viewModel.noticeShown()
            scope.launch { snackbarHostState.showSnackbar(noticeText) }
        }
    }
    // Nové téma se rovnou vybere, jako se ze seznamu rovnou otevře.
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(state.createdTopicId) {
        val created = state.createdTopicId ?: return@LaunchedEffect
        currentOnSelect(created)
        viewModel.createdTopicOpened()
    }
    TopicSheets(
        viewModel = viewModel,
        state = state,
        actionsFor = actionsFor,
        onDismissActions = { actionsFor = null },
        onReorder = null,
        snackbarHostState = snackbarHostState,
        // Smazané vybrané téma: zpátky na „Vše", jinak by zůstala konverzace tématu, které není.
        onDeleted = { topic -> if (topic.id == selected) onSelect(null) },
    )
    return remember { { topic: ForumTopic -> actionsFor = topic } }
}

/**
 * Svislý pruh: „Nové téma" (smí-li uživatel zakládat), „Vše", pak témata v pořadí seznamu témat;
 * stránkuje jako seznam. Podržení tématu otevře tutéž nabídku jako v seznamu témat
 * ([TopicSheets]), jen bez přeskládání připnutých — to je režim seznamu.
 */
@Composable
private fun TopicSidebar(chatId: Long, selected: Int?, onSelect: (Int?) -> Unit, snackbarHostState: SnackbarHostState) {
    // Tentýž ViewModel jako seznam témat: stránky, změny po tématech, řazení připnutých.
    val viewModel: ForumTopicsViewModel = koinViewModel(key = "forum-sidebar-$chatId", parameters = { parametersOf(chatId) })
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val clearance = LocalWindowControlsClearance.current
    val label = stringResource(Res.string.forum_sidebar_label)
    val openActions = rememberTopicManagement(viewModel, selected, onSelect, snackbarHostState)

    // Vybrané téma z odkazu může ležet hluboko — po první stránce se na něj panel posune.
    LaunchedEffect(state.loading) {
        if (state.loading) return@LaunchedEffect
        val index = state.topics.indexOfFirst { it.id == selected }
        if (index >= 0 && listState.firstVisibleItemIndex == 0) listState.scrollToItem(index + 1)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - LOAD_MORE_THRESHOLD } }
            .distinctUntilChanged()
            .filter { it }
            .collect { viewModel.loadMore() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .width(SIDEBAR_WIDTH)
            .fillMaxHeight()
            .background(NavigationRailDefaults.ContainerColor)
            .windowInsetsPadding(SidebarInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Start + WindowInsetsSides.Bottom))
            .padding(top = if (clearance.start > 0.dp) clearance.height else 0.dp)
            .semantics { contentDescription = label }
            .selectableGroup(),
    ) {
        if (state.rights.canCreate) {
            item(key = "new") {
                val newTopic = stringResource(Res.string.forum_topic_new)
                // Hlavička pruhu je místo pro FAB (M3 navigation rail), bez stínu jako v pruhu.
                Box(Modifier.width(SIDEBAR_WIDTH).padding(vertical = ITEM_GAP), contentAlignment = Alignment.Center) {
                    WithTooltip(newTopic) {
                        FloatingActionButton(
                            onClick = viewModel::openCreate,
                            elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                        ) {
                            Icon(painterResource(Res.drawable.add_24dp), contentDescription = newTopic)
                        }
                    }
                }
            }
        }
        item(key = "all") {
            val isSelected = selected == null
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(null) },
                icon = {
                    Icon(
                        painterResource(if (isSelected) Res.drawable.forum_filled_24dp else Res.drawable.forum_24dp),
                        contentDescription = null,
                    )
                },
                label = { SidebarLabel(stringResource(Res.string.forum_sidebar_all)) },
                modifier = Modifier.padding(vertical = ITEM_GAP),
            )
        }
        items(state.topics, key = { it.id }) { topic ->
            NavigationRailItem(
                selected = selected == topic.id,
                onClick = { onSelect(topic.id) },
                icon = {
                    BadgedBox(badge = { TopicUnreadBadge(topic) }) {
                        ForumTopicIcon(icon = topic.icon, name = topic.name, isGeneral = topic.isGeneral, size = TOPIC_ICON)
                    }
                },
                label = { SidebarLabel(topic.name) },
                modifier = Modifier
                    .padding(vertical = ITEM_GAP)
                    .onHold(stringResource(Res.string.forum_sidebar_topic_actions)) { openActions(topic) },
            )
        }
    }
}

/**
 * Podržení a pravé tlačítko myši nad prvkem, který má vlastní klik (`NavigationRailItem`, `Tab`).
 * **`contextClickable` tu nejde**: vnitřní `selectable` stisk spotřebuje dřív, než ho vnější klik
 * uvidí, a podržení by se nikdy nespustilo. Gesto se proto čte v průchodu Initial (rodič dřív než
 * potomek) a po podržení se zbytek gesta spotřebuje — puštění tak téma nevybere. Pohyb přes
 * práh dotyku podržení zruší (posun pruhu). Haptiku hlásí samo, jako `RichText` u odkazu
 * (CLAUDE.md, „Haptika"). Čtečka obrazovky dostane akci podržení se jménem [label].
 */
@Composable
internal fun Modifier.onHold(label: String, onHold: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentOnHold by rememberUpdatedState(onHold)
    return this
        .semantics { onLongClick(label) { currentOnHold(); true } }
        .onSecondaryClick { currentOnHold() }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                // Puštění, posun přes práh nebo konec gesta před limitem = obyčejné ťuknutí / posun.
                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) break
                    }
                    true
                }
                val held = ended == null
                if (!held) return@awaitEachGesture
                haptics.longPress()
                currentOnHold()
                // Zbytek gesta (puštění) patří podržení, ne výběru tématu.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
}

@Composable
private fun SidebarLabel(text: String) {
    Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

/**
 * Počet nepřečtených, a bez něj tečka za zmínku nebo reakci — do úzkého pruhu se tři odznaky
 * seznamu témat nevejdou. Ztlumené téma má odznak neutrální, jako v seznamu.
 */
@Composable
internal fun TopicUnreadBadge(topic: ForumTopic) {
    val muted = topic.isMuted
    val container = if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    val contentColor = if (muted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
    when {
        topic.unreadCount > 0 -> Badge(containerColor = container, contentColor = contentColor) {
            Text(unreadBadgeText(topic.unreadCount, MAX_BADGE), style = LocalTextStyle.current.tabularNumbers())
        }
        topic.unreadMentionCount > 0 || topic.unreadReactionCount > 0 ->
            Badge(containerColor = MaterialTheme.colorScheme.primary, modifier = Modifier.size(BADGE_DOT))
    }
}

/**
 * Úložiště ViewModelů jednoho tématu, které se při výběru jiného tématu vyprázdní
 * ([TopicSidebarHolder.keepOnly]). Drží ho ViewModel položky navigace, takže přežije i odchod
 * položky z kompozice (profil nad konverzací na telefonu).
 *
 * **Úložiště se předává jen hlavnímu ViewModelu konverzace, `LocalViewModelStoreOwner` se
 * nepřepisuje.** S poskytovatelem pod sebou četl `TopicSidebarFrame` při samostatném přeskládání
 * jako úložiště položky to tématové z minulého kola: každé kolo založilo nová úložiště o patro
 * hlouběji a s nimi novou konverzaci, dokola, desetkrát za vteřinu (ověřeno sondou na
 * emulátoru, Compose 1.13 s `GapComposer`). Vedlejší ViewModely konverzace (návrhy odpovědí,
 * shrnutí) mají klíč podle chatu a jsou tématům společné.
 */
@Composable
private fun rememberTopicViewModels(holder: TopicSidebarHolder, topicId: Int?): ViewModelStoreOwner {
    val owner = remember(holder, topicId) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = holder.store(topicId)
        }
    }
    LaunchedEffect(holder, topicId) { holder.keepOnly(topicId) }
    return owner
}

/** Stav panelu, který patří položce navigace: rozložení skupiny a úložiště ViewModelů témat. */
private class TopicSidebarHolder(forums: ForumRepository, chatId: Long, initialTopicId: Int?) : ViewModel() {

    val layout: StateFlow<ForumLayout?> = forums.layoutUpdates(chatId).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Vybrané téma v panelu; `null` = „Vše". */
    val selected = mutableStateOf(initialTopicId)

    private val stores = mutableMapOf<Int?, ViewModelStore>()

    fun store(topicId: Int?): ViewModelStore = stores.getOrPut(topicId) { ViewModelStore() }

    /** Zahodí ViewModely všech témat kromě [topicId] — jejich konverzace už nejsou vidět. */
    fun keepOnly(topicId: Int?) {
        stores.keys.filter { it != topicId }.forEach { stores.remove(it)?.clear() }
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

/** Okraje okna, které panel u kraje obrazovky odsadí: lišty a výřez. */
private val SidebarInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** Šířka navigačního pruhu M3. */
private val SIDEBAR_WIDTH = 80.dp

/** Ikona tématu v indikátoru pruhu (32 dp vysokém) — o kus větší než ikona 24 dp, emoji jsou drobná. */
private val TOPIC_ICON = 28.dp

private val ITEM_GAP = 6.dp

private val BADGE_DOT = 8.dp

/** Do pruhu širokého 80 dp se čtyřmístné číslo nad ikonou nevejde (strop jako na televizi). */
private const val MAX_BADGE = 999

private const val LOAD_MORE_THRESHOLD = 5

private const val TOPIC_SIDEBAR_KEY = "topic-sidebar"
