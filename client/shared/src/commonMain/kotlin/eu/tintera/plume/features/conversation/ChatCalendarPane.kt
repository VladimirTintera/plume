package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.BackButton
import eu.tintera.plume.core.adaptive.paneHeaderOutside
import eu.tintera.plume.core.adaptive.PaneHeader
import eu.tintera.plume.core.adaptive.PaneBandActions
import eu.tintera.plume.core.adaptive.inPaneBand
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import eu.tintera.plume.resources.keyboard_arrow_up_24dp
import androidx.compose.material3.IconToggleButton
import eu.tintera.plume.resources.apps_24dp
import eu.tintera.plume.resources.chat_calendar_year_view
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import eu.tintera.plume.core.ui.SearchPill
import eu.tintera.plume.resources.chat_calendar_member
import eu.tintera.plume.resources.chat_calendar_search
import eu.tintera.plume.resources.chat_calendar_search_empty
import eu.tintera.plume.resources.chat_calendar_search_hint
import eu.tintera.plume.resources.chat_calendar_today
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import eu.tintera.plume.resources.conversation_search_clear
import eu.tintera.plume.resources.person_search_24dp
import eu.tintera.plume.resources.search_24dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import eu.tintera.plume.core.adaptive.paneHeaderContainerColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_calendar_all
import eu.tintera.plume.resources.chat_calendar_kind_empty
import eu.tintera.plume.resources.chat_calendar_title
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.conversation_jump_to_date
import eu.tintera.plume.resources.edit_calendar_24dp
import eu.tintera.plume.resources.profile_tab_files
import eu.tintera.plume.resources.profile_tab_links
import eu.tintera.plume.resources.profile_tab_media
import eu.tintera.plume.resources.profile_tab_music
import eu.tintera.plume.resources.profile_tab_voice
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import kotlin.time.Instant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * Kalendář konverzace z ⋮: měsíce s počtem zpráv u každého dne, sytější barva = víc zpráv.
 * Ťuknutí na den skočí na jeho první zprávu (u druhu a hledání na první zprávu toho dne, která
 * sedí). Čipy přepínají mezi všemi zprávami, hledáním (výraz, člen skupiny) a druhy obsahu
 * (fotky a videa, soubory, odkazy, hlasovky, hudba); vzdálené datum jde zadat klasickým
 * kalendářem z ikony v hlavičce, „Dnes" vrátí na začátek.
 *
 * Všechny zprávy se počítají z toho, co je v zařízení, a kalendář končí tam, kam sahají — dál
 * nabízí „Načíst starší" (viz [ConversationCalendar]). Druhy a hledání počítá server celé
 * a měsíce bez nich se vynechávají.
 *
 * Je to třetí panel jako profil (`ChatCalendarRoute`): na telefonu stránka přes celou obrazovku
 * se šipkou zpět, na široké ploše panel vedle konverzace s ✕. Vedle konverzace ťuknutí na den
 * chat posune a panel zůstane otevřený — kvůli tomu panel je: listovat dny a dívat se, co se
 * v nich psalo, bez zavírání a otevírání. Podklad je plocha karty (`surface`) jako u profilu —
 * s konverzací vedle tvoří jednu kartu; dny se míchají s ní ([calendarBase]).
 */
@Composable
internal fun ChatCalendarPane(
    state: ChatCalendarState,
    calendar: ConversationCalendar,
    initialDay: Int?,
    onJumpToDay: (dayStart: Int) -> Unit,
    onJumpToMessage: (messageId: Long) -> Unit,
    onSummarizeDay: ((LocalDate) -> Unit)?,
    onClearDay: ((LocalDate) -> Unit)?,
    canFilterBySender: Boolean,
    onClose: () -> Unit,
) {
    val sideBySide = LocalPanesSideBySide.current
    // Spodek si berou seznamy měsíců do odsazení obsahu (`monthListPadding`). Vedle konverzace stojí panel
    // vpravo, takže levý výřez displeje není jeho; sám přes celou obrazovku bere obě strany.
    val sides = if (sideBySide) WindowInsetsSides.Top + WindowInsetsSides.End else WindowInsetsSides.Top + WindowInsetsSides.Horizontal
    // S hlavičkou nad kartou (`PaneHeader`) dostane plochu až obsah pod hlavičkou.
    Surface(color = if (paneHeaderOutside()) Color.Transparent else calendarBase(), modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(sides)),
        ) {
            ChatCalendarContent(state, calendar, initialDay, onJumpToDay, onJumpToMessage, onSummarizeDay, onClearDay, canFilterBySender, onClose, closeIsBack = !sideBySide)
        }
    }
}

/** Podklad kalendáře, se kterým se míchají barvy dnů (sytost podle počtu zpráv). */
@Composable
internal fun calendarBase(): Color = MaterialTheme.colorScheme.surface

/** Obsah kalendáře — hlavička, čipy, hledání, měsíce nebo roční přehled. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ColumnScope.ChatCalendarContent(
    state: ChatCalendarState,
    calendar: ConversationCalendar,
    initialDay: Int?,
    onJumpToDay: (dayStart: Int) -> Unit,
    onJumpToMessage: (messageId: Long) -> Unit,
    onSummarizeDay: ((LocalDate) -> Unit)?,
    onClearDay: ((LocalDate) -> Unit)?,
    canFilterBySender: Boolean,
    onClose: () -> Unit,
    /** Šipka zpět místo ✕: kalendář stojí sám přes celou obrazovku, ne jako panel vedle konverzace. */
    closeIsBack: Boolean,
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = remember { Clock.System.now().toLocalDateTime(zone).date }
    val initialMonth = remember(initialDay) {
        initialDay?.let { Instant.fromEpochSeconds(it.toLong()).toLocalDateTime(zone).date.yearMonth }
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val filter = state.filter
    // Stav seznamu patří k filtru: nový výraz nebo druh začíná nahoře, ne tam, kde byl ten minulý.
    val listState = remember(filter) { LazyListState() }
    // Roční přehled má seznam vlastní (roky místo měsíců), taky podle filtru.
    val yearListState = remember(filter) { LazyListState() }
    val scope = rememberCoroutineScope()
    val awayFromTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    var yearView by rememberSaveable { mutableStateOf(false) }
    // Měsíc, na který se má seznam po výběru v ročním přehledu posunout; seznam si ho odebere.
    val scrollTarget = remember { mutableStateOf<YearMonth?>(null) }

    // Táž lišta jako u profilu a konverzace vedle (`TopAppBar`, 64 dp): hlavičky panelů tvoří nad
    // kartami jeden pás a vlastní řádek s nadpisem sheetu (dřív) měl jiné písmo i odsazení nadpisu.
    // Insety si bere sloupec kolem (`ChatCalendarPane`), lišta žádné.
    PaneHeader {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = paneHeaderContainerColor()),
            windowInsets = WindowInsets(0),
            title = { CalendarTitle() },
            navigationIcon = {
                // Desktop: místo pro tlačítka okna, když hlavička leží v řádku s nimi.
                WindowControlsSpace {
                    // Vedle konverzace je kalendář boční panel: zavírá ho přepínač v její hlavičce
                    // (`ProfilePaneButton`), vlastní ✕ nemá. Na telefonu je to obrazovka se šipkou zpět.
                    if (closeIsBack) {
                        BackButton(onClose)
                    }
                }
            },
            actions = {
                // Roky na jedné obrazovce: kdy se psalo víc a kdy míň, a skok do vzdáleného měsíce.
                IconToggleButton(checked = yearView, onCheckedChange = { yearView = it }, shapes = IconButtonDefaults.toggleableShapes()) {
                    Icon(painterResource(Res.drawable.apps_24dp), contentDescription = stringResource(Res.string.chat_calendar_year_view))
                }
                // Na rok zpátky se roluje dlouho; konkrétní den jde zadat rovnou.
                IconButton(onClick = { pickingDate = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.edit_calendar_24dp), contentDescription = stringResource(Res.string.conversation_jump_to_date))
                }
                // Vedle konverzace jsou za nimi akce konverzace: hlavička je s ní v jednom pásu.
                PaneBandActions()
                WindowControlsEndSpace()
            },
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(if (paneHeaderOutside()) Modifier.background(calendarBase()) else Modifier)
            // Čipy by jinak narazily na horní hranu karty: dřív je odsazovala hlavička nad nimi.
            .padding(top = if (paneHeaderOutside()) 12.dp else 0.dp),
    ) {
        FilterChips(
            selected = filter,
            canFilterBySender = canFilterBySender,
            onSelect = calendar::setFilter,
            onPickSender = calendar::openMemberPicker,
            onClearSender = { calendar.setSearchSender(null) },
        )
        // Pole hledání vyjede pod čipy, ne aby celý obsah poskočil o jeho výšku. Při odchodu
        // se drží poslední hledání — filtr už hledáním není.
        val lastSearch = remember { arrayOfNulls<CalendarFilter.Search>(1) }
        (filter as? CalendarFilter.Search)?.let { lastSearch[0] = it }
        AnimatedVisibility(
            visible = filter is CalendarFilter.Search,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                shrinkVertically(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            lastSearch[0]?.let { search ->
                SearchPill(
                    initialQuery = search.query,
                    onQueryChange = calendar::setSearchQuery,
                    placeholder = stringResource(Res.string.chat_calendar_search_hint),
                    clearDescription = stringResource(Res.string.conversation_search_clear),
                    // Kdo ťukl na Hledat, chce psát; kdo vybral člena, hledá všechny jeho zprávy.
                    autoFocus = search.sender == null && search.query.isEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                )
            }
        }

        val server = state.server
        val hasActions = onSummarizeDay != null || onClearDay != null
        CalendarLegend(allMessages = filter == CalendarFilter.All, hasActions = hasActions)
        // Odrolovaný seznam zajížděl pod legendu bez předělu a text na jeho hraně vypadal jako
        // useknutý přes ni. Předěl se ukáže, jen když nad viditelnou částí něco je — v klidu
        // nahoře ho nahradí odsazení seznamu.
        val scrolledDown by remember(listState, yearListState, yearView) {
            derivedStateOf { (if (yearView) yearListState else listState).canScrollBackward }
        }
        val dividerAlpha by animateFloatAsState(
            if (scrolledDown) 1f else 0f,
            MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "calendar-divider",
        )
        HorizontalDivider(Modifier.padding(top = 12.dp).graphicsLayer { alpha = dividerAlpha })
        val dayActions = remember(zone, onJumpToDay, onSummarizeDay, onClearDay) {
            DayActions(
                onJump = { date -> onJumpToDay(date.atStartOfDayIn(zone).epochSeconds.toInt()) },
                onSummarize = onSummarizeDay,
                onClear = onClearDay,
            )
        }
        // Seznam má pevnou výšku (zbytek panelu), ne podle obsahu: měsíce přibývají postupně
        // a čip druhu s pár měsíci nebo čekání na první stránku obsah zkrátí — v sheetu, kde
        // kalendář dřív byl, pak poskakoval nahoru a dolů pod prstem mířícím na čip nebo den.
        val pickMonth = { month: YearMonth ->
            yearView = false
            scrollTarget.value = month
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // Jiný čip, roční přehled nebo první spočtená data: obsah se vymění celý, tak ať se
            // prolne, ne probliká. Hledaný výraz ani další stránka obsah nemění — ty klíčem nejsou.
            val loaded = if (filter == CalendarFilter.All) state.all.coveredFrom != null else server?.days?.isNotEmpty() == true
            FadeInOnChange(key = listOf(yearView, filter::class, (filter as? CalendarFilter.Kind)?.kind, loaded)) {
                when {
                    yearView && filter == CalendarFilter.All -> {
                        val axis = remember(state.all, today) { allAxis(state.all, today) }
                        if (axis == null) CalendarLoading() else YearOverview(axis.newest, axis.oldest, today, axis.status, yearListState, onPickMonth = pickMonth)
                    }
                    yearView && server != null -> {
                        val axis = remember(server) { serverAxis(server) }
                        if (axis == null) {
                            if (server.loading) CalendarLoading() else CalendarNote(stringResource(Res.string.chat_calendar_kind_empty))
                        } else {
                            YearOverview(axis.newest, axis.oldest, today, axis.status, yearListState, onPickMonth = pickMonth, onReachEnd = calendar::loadMoreServer)
                        }
                    }
                    filter == CalendarFilter.All -> AllMessagesMonths(state.all, calendar, today, initialMonth, dayActions, listState, scrollTarget)
                    server != null -> ServerMonths(
                        server = server,
                        thumbnails = filter == CalendarFilter.Kind(SharedMediaKind.Media),
                        today = today,
                        initialMonth = initialMonth,
                        onLoadMore = calendar::loadMoreServer,
                        // U druhu a hledání vede ťuknutí na první zprávu dne, která sedí, ne na začátek dne.
                        actions = dayActions,
                        onJumpToMessage = onJumpToMessage,
                        listState = listState,
                        scrollTarget = scrollTarget,
                    )
                    else -> CalendarNote(stringResource(Res.string.chat_calendar_search_empty))
                }
            }
            // Zpátky na nejnovější měsíc — po odrolování o roky by to jinak bylo dlouhé švihání.
            TodayButton(
                visible = awayFromTop && !yearView,
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    state.memberPicker?.let { picker ->
        MemberPickerSheet(
            picker = picker,
            onQueryChange = calendar::onMemberQuery,
            onPick = calendar::setSearchSender,
            onDismiss = calendar::closeMemberPicker,
        )
    }

    if (pickingDate) {
        JumpToDateDialog(
            initialDay = initialDay,
            onPick = { seconds ->
                pickingDate = false
                onJumpToDay(seconds)
            },
            onDismiss = { pickingDate = false },
        )
    }
}

/**
 * Obsah, který se při změně [key] objeví prolnutím. Starý obsah zmizí hned — kdyby se prolínaly
 * oba, sdílely by jeden stav seznamu (`listState` patří k filtru) a vedle sebe by se ukázaly dva
 * kalendáře z jednoho stavu.
 */
@Composable
private fun FadeInOnChange(key: Any, content: @Composable () -> Unit) {
    val spec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    key(key) {
        val alpha = remember { Animatable(0f) }
        LaunchedEffect(Unit) { alpha.animateTo(1f, spec) }
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }) { content() }
    }
}

/**
 * „Dnes" dole nad seznamem, když je odrolovaný. Ne v hlavičce: v úzkém panelu se tam nevešel,
 * nadpis se zalomil a hlavička poskočila pokaždé, když se tlačítko ukázalo.
 */
@Composable
private fun TodayButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(bottom = TODAY_BUTTON_MARGIN),
    ) {
        FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
            Icon(painterResource(Res.drawable.keyboard_arrow_up_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.chat_calendar_today))
        }
    }
}

/** Odstup „Dnes" od spodku seznamu. */
private val TODAY_BUTTON_MARGIN = 16.dp

/**
 * Spodní odsazení seznamů měsíců: konec seznamu („Začátek chatu", „Načíst starší") musí jít
 * vyrolovat nad tlačítko „Dnes", jinak pod ním zůstane schovaný — tlačítko je vidět právě tehdy,
 * když je seznam odrolovaný, tedy i na úplném konci.
 */
internal val TODAY_BUTTON_CLEARANCE = TODAY_BUTTON_MARGIN + ButtonDefaults.MinHeight + TODAY_BUTTON_MARGIN

/**
 * Čipy: všechny zprávy, hledání, člen skupiny (s hledáním se kombinuje — výraz od toho člena)
 * a druhy, které server po dnech spočítá.
 */
@Composable
private fun FilterChips(
    selected: CalendarFilter,
    canFilterBySender: Boolean,
    onSelect: (CalendarFilter) -> Unit,
    onPickSender: () -> Unit,
    onClearSender: () -> Unit,
) {
    val search = selected as? CalendarFilter.Search
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CalendarChip(stringResource(Res.string.chat_calendar_all), selected == CalendarFilter.All) { onSelect(CalendarFilter.All) }
        CalendarChip(stringResource(Res.string.chat_calendar_search), search != null, icon = Res.drawable.search_24dp) {
            onSelect(CalendarFilter.Search())
        }
        if (canFilterBySender) {
            val sender = search?.sender
            // Vybraný člen je v čipu jménem; ťuknutí ho zruší, jinak otevře výběr.
            CalendarChip(
                sender?.title ?: stringResource(Res.string.chat_calendar_member),
                sender != null,
                icon = Res.drawable.person_search_24dp,
            ) { if (sender != null) onClearSender() else onPickSender() }
        }
        CALENDAR_KINDS.forEach { kind ->
            CalendarChip(stringResource(kind.label()), selected == CalendarFilter.Kind(kind)) { onSelect(CalendarFilter.Kind(kind)) }
        }
    }
}

@Composable
private fun CalendarChip(label: String, selected: Boolean, icon: DrawableResource? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = CHIP_LABEL_MAX)) },
        leadingIcon = when {
            selected -> {
                { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            }
            icon != null -> {
                { Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            }
            else -> null
        },
        shapes = FilterChipDefaults.shapes(),
    )
}

/** Jméno člena v čipu se zkrátí — dlouhé by čipy vytlačilo z obrazovky. */
private val CHIP_LABEL_MAX = 160.dp

private val CALENDAR_KINDS = listOf(
    SharedMediaKind.Media,
    SharedMediaKind.Files,
    SharedMediaKind.Links,
    SharedMediaKind.Voice,
    SharedMediaKind.Music,
)

private fun SharedMediaKind.label(): StringResource = when (this) {
    SharedMediaKind.Media -> Res.string.profile_tab_media
    SharedMediaKind.Files -> Res.string.profile_tab_files
    SharedMediaKind.Links -> Res.string.profile_tab_links
    SharedMediaKind.Voice -> Res.string.profile_tab_voice
    SharedMediaKind.Music -> Res.string.profile_tab_music
    else -> Res.string.profile_tab_media
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CalendarLoading() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
internal fun CalendarNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
    )
}

internal const val DAYS_IN_WEEK = 7

/**
 * Měsíc nejvýš na šířku formuláře, uprostřed: na rozloženém Foldu by široká plocha natáhla dny
 * do kruhů přes 90 dp a měsíc by se nevešel na obrazovku.
 */
internal val MonthModifier = Modifier
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = ContentWidth.Form)
    .padding(horizontal = 16.dp)

/** Průhlednost `primary` za dnem podle úrovně; nejvyšší je plná barva. */
internal val HEAT_ALPHA = floatArrayOf(0f, 0.18f, 0.36f, 0.62f, 1f)

/** Nadpis kalendáře; v pásu vedle konverzace žádný, jako každý boční panel (`ProfileSubpageTopBar`). */
@Composable
private fun CalendarTitle() {
    if (!inPaneBand()) {
        Text(stringResource(Res.string.chat_calendar_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
