package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.CommunityRepository
import eu.tintera.plume.core.settings.AccountSettings
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.AccountScope
import eu.tintera.plume.resources.accounts_already_signed_in
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.ui.CountdownSnackbarHost
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.width
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.chat_folder_add_chats
import androidx.compose.material3.FilledTonalButton
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.chats_empty_title
import eu.tintera.plume.features.notices.rememberNoticeLinkOpener
import androidx.compose.material3.ButtonDefaults
import org.koin.compose.koinInject
import kotlinx.coroutines.flow.map
import eu.tintera.plume.video.ContinueWatching
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.adaptive.COLLAPSED_LIST_MAX_WIDTH
import eu.tintera.plume.core.adaptive.LocalExpandListPane
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.core.ui.resolveNow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import eu.tintera.plume.core.ui.rememberShownConnection
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import eu.tintera.plume.features.conversation.DockedPlayer
import eu.tintera.plume.features.conversation.pillGlass
import eu.tintera.plume.features.conversation.PlayerDockBar
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.ui.layout.onSizeChanged
import eu.tintera.plume.core.update.rememberStartUpdate
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.features.stories.StoryStack
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.core.ui.StoryVideo
import eu.tintera.plume.core.ui.ReorderTopBar
import eu.tintera.plume.resources.chats_reorder_title
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_empty
import eu.tintera.plume.resources.chats_folder_empty
import eu.tintera.plume.resources.chats_folder_empty_title
import androidx.compose.ui.semantics.selected
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.folderIcon
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.max

@Composable
fun ChatListScreen(
    viewModel: ChatsViewModel,
    selectedChatId: Long?,
    navigation: ChatListNavigation,
    /** Účet chatu otevřeného vedle seznamu; totéž id může mít chat v jiném účtu. */
    selectedChatSlot: AccountSlot? = null,
    /**
     * Chat, na který má seznam dojet (vybraný v hledání, `AppNavigation.chatListScroll`); po
     * dojetí [onScrolledToChat].
     */
    scrollToChat: Long? = null,
    onScrolledToChat: () -> Unit = {},
    /** Vedle seznamu je otevřená konverzace (dvoupanel) — hudbu pak ukazuje její dock. */
    conversationOpen: Boolean = false,
    nowPlayingViewModel: NowPlayingViewModel = koinViewModel(),
    modifier: Modifier = Modifier,
) {

    /*
     * Víc účtů: společný seznam (režim Vše, `docs/navrh-vice-uctu.md`, „Společný seznam
     * chatů"); zapíná se v menu účtu. Obrazovka zůstává obrazovkou výchozího účtu — hledání, složky,
     * menu a karty nahoře jsou jeho —, společné jsou jen řádky. Výběr víc chatů a uspořádání
     * připnutých patří jednomu účtu: po dobu, co běží, ukazuje seznam jen chaty toho účtu.
     */
    val screenAccount = LocalAccount.current
    val accounts = koinInject<Accounts>()
    val mergedChats = rememberMergedChats(ChatFolder.Main)
    val sources = mergedChats.sources
    val busySource = mergedChats.busy
    val merged = mergedChats.merged
    // Čí řádky ukazuje seznam jednoho účtu: obrazovky, nebo účtu, ve kterém běží výběr.
    val listViewModel = busySource?.viewModel ?: viewModel
    val listAccount = busySource?.account ?: screenAccount
    // Otevřené sheety nad chatem, každý ViewModel svoje (viz [ChatSheets]).
    val sheets = remember(viewModel) { ChatSheets() }
    val listSheets = busySource?.sheets ?: sheets
    val storyStack by viewModel.storyStack.collectAsStateWithLifecycle()
    val storyNotice by viewModel.storyNotice.collectAsStateWithLifecycle()
    val storyVideoSupported = koinInject<StoryVideo>().supported
    // Výběr fotky nebo videa pro nový příběh; otevírá se až po kontrole limitu (`startStory`).
    val storyPicker = rememberAttachmentPicker(
        onPicked = { picked ->
            when (val first = picked.firstOrNull()) {
                is OutgoingAttachment.Photo -> navigation.onComposeStory?.invoke(first.path, false)
                // Video převede jen platforma s kodérem (desktop ho nemá).
                is OutgoingAttachment.Video ->
                    if (storyVideoSupported) navigation.onComposeStory?.invoke(first.path, true) else viewModel.storyNeedsPhoto()
                null -> Unit
                else -> viewModel.storyNeedsPhoto()
            }
        },
        onError = viewModel::storyError,
    )
    val onNewStory: (() -> Unit)? = navigation.onComposeStory
        ?.takeIf { viewModel.canComposeStory }
        ?.let { { viewModel.startStory(storyPicker::pickMedia) } }
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val shownConnection = rememberShownConnection(connection)
    val savedMessagesChatId by viewModel.savedMessagesChatId.collectAsStateWithLifecycle()
    val hiddenSavedMessagesChatId by viewModel.hiddenSavedMessagesChatId.collectAsStateWithLifecycle()
    val updateCard by viewModel.updateCard.collectAsStateWithLifecycle()
    val freeze by viewModel.freeze.collectAsStateWithLifecycle()
    val suggestion by viewModel.suggestion.collectAsStateWithLifecycle()
    val birthdays by viewModel.birthdays.collectAsStateWithLifecycle()
    val awaitingCard by viewModel.awaitingReplyCard.collectAsStateWithLifecycle()
    val accountPhone by viewModel.accountPhone.collectAsStateWithLifecycle()
    val openNoticeLink = rememberNoticeLinkOpener()
    val unconfirmedLogin by viewModel.unconfirmedLogin.collectAsStateWithLifecycle()
    val newFolderChats by viewModel.newFolderChats.collectAsStateWithLifecycle()
    val cards = ChatListCards(
        freeze = freeze,
        unconfirmedLogin = unconfirmedLogin,
        birthdays = birthdays,
        awaitingReply = awaitingCard,
        suggestion = suggestion,
        accountPhone = accountPhone,
        newFolderChats = newFolderChats,
        update = updateCard,
    )
    val account by viewModel.account.collectAsStateWithLifecycle()
    val archiveUnread by viewModel.archiveUnread.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    /*
     * Otevřené sheety (a FAB menu níž) jsou `remember`, ne ve ViewModelu ani `rememberSaveable`:
     * obojí přežije odchod seznamu z kompozice a sheet by se vrátil s prvním složením seznamu —
     * i jen v náhledu gesta zpět z konverzace otevřené zvenčí. Proč to vadí, viz [ChatSheets].
     * Koncepty, záložky a Můj QR kód jsou navigační destinace (`SheetRoute`), otevírá je shell.
     */
    val bookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
    // Rozkoukaná videa účtu: položka v menu jen tehdy, když nějaká jsou (jako koncepty a záložky).
    val continueWatching = koinInject<ContinueWatching>()
    val watchingCount by remember(continueWatching) { continueWatching.positions.map { it.size } }.collectAsStateWithLifecycle(0)
    var showFolderSuggestions by remember { mutableStateOf(false) }
    var showNewFolderChats by remember { mutableStateOf(false) }
    // Složky jsou po účtech na serveru; společný seznam je jen hlavní seznam, pilulky nemá.
    val folderTabs = viewModel.folderTabs.collectAsStateWithLifecycle().value.takeIf { sources.isEmpty() }.orEmpty()
    val folderSuggestions by viewModel.folderSuggestions.collectAsStateWithLifecycle()
    val reorder by listViewModel.reorder.collectAsStateWithLifecycle()
    val selection by listViewModel.selection.collectAsStateWithLifecycle()
    val selectionActions by listViewModel.selectionActions.collectAsStateWithLifecycle()
    val allSelected by listViewModel.allSelected.collectAsStateWithLifecycle()
    val folderActions = remember(viewModel, navigation) {
        FolderTabActions(
            onReadAll = viewModel::readFolder,
            onEdit = navigation.onEditFolder,
            onManage = navigation.onManageFolders,
            onDelete = viewModel::deleteFolder,
        )
    }
    // Vybraná složka Telegramu (ne celý seznam) — kvůli prázdnému stavu.
    val selectedFolder = folderTabs.firstOrNull { it.selected && it.id != null }
    val startUpdate = rememberStartUpdate(viewModel.appUpdates)
    // Hledání při scrollu dolů odjede a při scrollu nahoru se vrátí.
    val scrollBehavior = SearchBarDefaults.enterAlwaysSearchBarScrollBehavior()
    /*
     * Návrat z hledání (`SearchMorph`): pole už couvlo do pilulky, obsah seznamu se prolne
     * (druhá polovina fade through). Jindy, třeba při startu, je seznam vidět rovnou.
     */
    val searchMorph = LocalSearchMorph.current
    val returnAlpha = remember { Animatable(if (searchMorph?.consumeReturning() == true) 0f else 1f) }
    val returnSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(Unit) { returnAlpha.animateTo(1f, returnSpec) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(storyNotice) {
        val message = storyNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.resolveNow())
        viewModel.storyNoticeShown()
    }
    val scope = rememberCoroutineScope()

    /*
     * Hudba, která hraje dál po odchodu z konverzace (viz `docs/poznatky/prohlizec-medii.md`, „Přehrávač nad seznamem
     * chatů"). Tentýž řádek jako dock v konverzaci; při zasouvání kreslí poslední skladbu.
     */
    val nowPlaying by nowPlayingViewModel.nowPlaying.collectAsStateWithLifecycle()
    val shownPlayer = nowPlaying?.takeIf { !conversationOpen }?.let {
        DockedPlayer(
            key = it.key,
            music = true,
            title = it.track.title,
            label = it.track.performer,
            coverFileId = it.track.coverFileId,
            hasNext = it.next != null,
        )
    }
    val lastPlayer = remember { arrayOf<DockedPlayer?>(null) }
    if (shownPlayer != null) lastPlayer[0] = shownPlayer
    var playerHeight by remember { mutableIntStateOf(0) }
    val listHaze = rememberHazeState()

    val listState = rememberLazyListState()
    /*
     * Lišta složek při scrollu dolů zajede do FAB a při scrollu nahoru (a na vršku seznamu) zase
     * vyjede — stejně jako pilulka hledání nahoře, aby nezakrývala chaty, které uživatel čte.
     */
    var folderToolbarHidden by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        var previous = 0 to 0
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { position ->
                val (index, offset) = position
                folderToolbarHidden = when {
                    index == 0 && offset == 0 -> false
                    index < previous.first || (index == previous.first && offset < previous.second) -> false
                    index > previous.first || offset > previous.second -> true
                    else -> folderToolbarHidden
                }
                previous = position
            }
    }
    /*
     * FAB menu „Vytvořit" (viz `docs/poznatky/seznam-chatu.md`, „Složky místo filtrů a FAB"). Zpět ho napřed zavře,
     * teprve další zpět odejde z aplikace; `NavigationBackHandler`, ne `BackHandler` (zabil by
     * predictive back).
     */
    var fabMenuExpanded by remember { mutableStateOf(false) }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = fabMenuExpanded,
        onBackCompleted = { fabMenuExpanded = false },
    )

    ChatActionsHost(
        viewModel,
        sheets,
        snackbarHostState,
        onArchived = navigation.onChatArchived?.let { archived -> { change -> archived(screenAccount.slot, change) } },
        onOpenProxySettings = navigation.onOpenProxySettings,
    )
    // Nabídka nad chatem a hlášky z řádků společného seznamu: každý účet má svůj ViewModel.
    MergedChatActionsHosts(sources, snackbarHostState, navigation.onChatArchived, navigation.onOpenProxySettings)
    // Nové chaty patří vybrané složce: jiná složka (i vyřízené nové chaty) sheet zavře, jinak by
    // se sám otevřel nad kartou další složky.
    LaunchedEffect(newFolderChats?.folderId) { showNewFolderChats = false }
    newFolderChats?.takeIf { showNewFolderChats }?.let { folderChats ->
        NewFolderChatsSheet(
            state = folderChats,
            onToggle = viewModel::toggleNewFolderChat,
            onJoin = { viewModel.processNewFolderChats(join = true) },
            onDismiss = { showNewFolderChats = false },
        )
    }
    folderSuggestions?.takeIf { showFolderSuggestions }?.let { suggestions ->
        FolderSuggestionsSheet(
            state = suggestions,
            onAdd = { folder ->
                viewModel.addRecommendedFolder(folder, onAdded = { showFolderSuggestions = false })
                // Přidaná složka se rovnou vybere — začít od vršku jejího seznamu.
                scope.launch { listState.scrollToItem(0) }
            },
            onCreate = {
                showFolderSuggestions = false
                navigation.onCreateFolder()
            },
            onManage = {
                showFolderSuggestions = false
                navigation.onManageFolders()
            },
            onDismiss = { showFolderSuggestions = false },
        )
    }

    /*
     * Chat, na který má plný seznam dojet po rozbalení ze sbaleného sloupce (kotva přechodu).
     * Chat vybraný v hledání přichází zvenku ([scrollToChat], drží ho navigace).
     */
    var anchorScroll by rememberSaveable { mutableStateOf<Long?>(null) }

    // Obchod se ptá při otevření seznamu i při návratu do popředí — tak se po restartu připomene
    // i stažená, ale nenainstalovaná aktualizace.
    LifecycleResumeEffect(Unit) {
        viewModel.checkForUpdate()
        onPauseOrDispose { }
    }

    val accountSwitcher = rememberAccountSwitcher()
    val lockedChats = koinInject<AccountSettings>().lockedChats.collectAsStateWithLifecycle().value.orEmpty()
    val communities by koinInject<CommunityRepository>().joined.collectAsStateWithLifecycle()
    // Přidávaný účet už v aplikaci je: přihlášení se zahodilo, tak to říct, ať uživatel neváhá.
    LaunchedEffect(accounts) {
        accounts.alreadySignedIn.collect { snackbarHostState.showSnackbar(getString(Res.string.accounts_already_signed_in)) }
    }
    // Avatar účtu přeletí mezi plným seznamem a sbaleným sloupcem (`collapseFlight`).
    val accountMenu: @Composable () -> Unit = {
        Box(Modifier.collapseFlight("account")) {
        AccountMenu(
            account = account,
            archiveUnread = archiveUnread,
            onSavedMessages = { viewModel.openSavedMessages(navigation.onChatClick) },
            onArchive = navigation.onOpenArchive,
            onLockedChats = navigation.onOpenLockedChats.takeIf { lockedChats.isNotEmpty() },
            onCommunities = navigation.onOpenCommunities.takeIf { communities.isNotEmpty() },
            onCalls = navigation.onOpenCalls,
            onDownloads = navigation.onOpenDownloads,
            onGallery = navigation.onOpenGallery,
            onContinueWatching = navigation.onOpenContinueWatching.takeIf { watchingCount > 0 },
            onMyStories = navigation.onOpenMyStories,
            draftCount = drafts?.size ?: 0,
            onDrafts = navigation.onOpenDrafts,
            bookmarkCount = bookmarks.size,
            onBookmarks = navigation.onOpenBookmarks,
            onMyQrCode = navigation.onOpenMyQrCode,
            onChannelDigest = navigation.onOpenChannelDigest,
            onSettings = navigation.onOpenSettings,
            switcher = accountSwitcher,
        )
        }
    }

    /*
     * Seznam sbalený táhlem na úzký sloupec. Rozhoduje šířka, ne zvolená kotva: během tahu se
     * prochází všemi šířkami a řádek s názvem by byl nečitelný dávno před sbalenou kotvou.
     * Sheety a hlášky výš zůstávají společné, takže se při přepnutí nezavřou.
     */
    val expandListPane = LocalExpandListPane.current
    BoxWithConstraints(modifier) {
        /*
         * Plný seznam a sbalený sloupec v jednom `AnimatedContent`: prvky, které mají obě podoby
         * (účet, lupa, Vytvořit, avatary chatů), přeletí na nové místo, zbytek se prolne
         * (`ListCollapseTransition.kt`). Přechod se spustí přejetím prahu a dojede sám, i když
         * táhlo zůstává v ruce; přejetí zpět ho obrátí.
         */
        val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        val collapsedNow = maxWidth < COLLAPSED_LIST_MAX_WIDTH
        // Sloupec si drží pozici sám; při přepnutí dojede na chat, který byl nahoře v odcházející
        // podobě (spočítá se v okamžiku přepnutí, dokud je odcházející seznam ještě rozložený).
        val collapsedListState = rememberLazyListState()
        // Kde stály létající prvky v obou podobách — odtud při přepnutí vyletí (`collapseFlight`).
        val collapseFlights = remember { CollapseFlights() }
        val collapseAnchor = remember(collapsedNow) { firstVisibleChatKey(if (collapsedNow) listState else collapsedListState) }
        LaunchedEffect(collapsedNow) {
            // Plný seznam po rozbalení dojede na chat ze sloupce (existující dojetí z hledání; jen
            // jeden účet, společný seznam víc účtů si pozici nechá).
            if (!collapsedNow && !merged) (collapseAnchor as? Long)?.let { anchorScroll = it }
        }
        AnimatedContent(
            targetState = collapsedNow,
            transitionSpec = { fadeIn(enterSpec) togetherWith fadeOut(exitSpec) using null },
            label = "list-collapse",
        ) { collapsed ->
            CompositionLocalProvider(
                LocalListCollapseScope provides this,
                LocalCollapseFlights provides collapseFlights,
                LocalCollapseSide provides if (collapsed) CollapseSide.Column else CollapseSide.Full,
            ) {
                if (collapsed) {
                    CollapsedChatList(
                        viewModel = listViewModel,
                        sheets = listSheets,
                        listState = collapsedListState,
                        anchorKey = collapseAnchor,
                        accounts = CollapsedAccounts(
                            sources = if (merged) sources else emptyList(),
                            listAccount = listAccount,
                            selected = selectedChatId?.let { id -> (selectedChatSlot ?: screenAccount.slot) to id },
                            onOpen = { slot, chat -> navigation.openRow(slot, chat) },
                        ),
                        onSearch = {
                            expandListPane?.invoke()
                            navigation.onOpenSearch()
                        },
                        onNewChat = navigation.onNewChat,
                        onNewGroup = navigation.onNewGroup,
                        onNewChannel = navigation.onNewChannel,
                        onNewStory = onNewStory,
                        snackbarHostState = snackbarHostState,
                        account = accountMenu,
                        // V pořadí karet nad seznamem (níž, `header`): první čekající je nejdůležitější.
                        pendingCard = when {
                            freeze != null -> PendingCard.Freeze
                            unconfirmedLogin != null -> PendingCard.Login
                            birthdays.isNotEmpty() -> PendingCard.Birthdays
                            suggestion != null -> PendingCard.Suggestion
                            newFolderChats != null -> PendingCard.FolderChats
                            updateCard != null -> PendingCard.Update
                            else -> null
                        },
                        onShowCards = {
                            expandListPane?.invoke()
                            // Karty jsou na vršku seznamu; ten se teprve složí, proto žádost, ne posun.
                            listState.requestScrollToItem(0)
                        },
                        // Při rozbalování se sloupec ještě chvíli prolíná v širším panelu: zůstane
                        // u levého kraje ve své šířce, jinak by se vystředil a avatary, lupa
                        // a Vytvořit by letěly ze středu panelu.
                        modifier = Modifier.widthIn(max = COLLAPSED_LIST_MAX_WIDTH),
                    )
                    return@CompositionLocalProvider
                }

                /*
                 * FAB a snackbar nejsou ve slotech Scaffoldu: FAB je součástí plovoucího toolbaru dole
                 * a snackbar musí stát NAD ním — Scaffold by FAB dal do rohu a snackbar pod toolbar.
                 */
                Scaffold(
                    // Při sbalování se plný seznam ještě chvíli prolíná v úzkém panelu: drží šířku
                    // aspoň na prahu (u levého kraje, zbytek ořízne panel), jinak by se pilulka
                    // a řádky zmáčkly a prvky letěly ze zmačkaných míst.
                    modifier = Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .requiredWidth(max(maxWidth, COLLAPSED_LIST_MAX_WIDTH))
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        reorder?.let { current ->
                            ReorderTopBar(
                                title = stringResource(Res.string.chats_reorder_title),
                                busy = current.busy,
                                onCancel = listViewModel::cancelReorder,
                                onDone = listViewModel::saveReorder,
                            )
                            return@Scaffold
                        }
                        selection?.let { current ->
                            ChatSelectionTopBar(
                                count = current.count,
                                allSelected = allSelected,
                                onSelectAll = listViewModel::selectAll,
                                onClose = listViewModel::closeSelection,
                            )
                            return@Scaffold
                        }
                        // Hlavička pod otevřeným FAB menu ztlumená a neťukací, stejně jako seznam.
                        Box {
                            ChatSearchBar(
                                connection = shownConnection,
                                scrollBehavior = scrollBehavior,
                                // Hledání je vlastní obrazovka v panelu seznamu (`ChatSearchScreen`).
                                onOpenSearch = navigation.onOpenSearch,
                                stories = { rim ->
                                    StoryStack(
                                        posters = storyStack,
                                        rim = rim,
                                        onOpen = navigation.onOpenStories,
                                    )
                                },
                                actions = { accountMenu() },
                            )
                            FabMenuScrim(
                                visible = fabMenuExpanded,
                                onDismiss = { fabMenuExpanded = false },
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    },
                ) { scaffoldPadding ->
                    // Poslední chat se musí dát odscrollovat nad FAB, jinak by pod ním zůstal schovaný.
                    val padding = PaddingValues(
                        top = scaffoldPadding.calculateTopPadding(),
                        bottom = scaffoldPadding.calculateBottomPadding() +
                            FAB_CLEARANCE +
                            with(LocalDensity.current) { playerHeight.toDp() },
                    )
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = returnAlpha.value }) {
                        Box(Modifier.fillMaxSize().hazeSource(listHaze)) {
                            val emptyContent: @Composable BoxScope.() -> Unit = {
                                    /*
                                     * Prázdná SLOŽKA je jiný stav než prázdný účet: chaty jsou, jen ne tyhle (třeba
                                     * „Nepřečtené" se vším přečteným). Tentýž animovaný stav jako archiv, s ikonou
                                     * složky; klíč podle složky, aby se úvodní animace pustila u každé zvlášť.
                                     */
                                    if (selectedFolder != null) {
                                        key(selectedFolder.id) {
                                            IntroEmptyState(
                                                icon = folderIcon(selectedFolder.iconName),
                                                title = stringResource(Res.string.chats_folder_empty_title),
                                                text = stringResource(Res.string.chats_folder_empty),
                                                // Cesta dál, ne slepá ulička: editor složky začíná výběrem chatů.
                                                action = selectedFolder.id?.let { id ->
                                                    {
                                                        FilledTonalButton(onClick = { navigation.onEditFolder(id) }, shapes = ButtonDefaults.shapes()) {
                                                            Icon(painterResource(Res.drawable.add_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                                                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                                            Text(stringResource(Res.string.chat_folder_add_chats))
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    } else {
                                        // Prázdný účet (čerstvě založený): tentýž stav, s cestou dál — tlačítkem
                                        // Nová zpráva v rohu.
                                        IntroEmptyState(
                                            icon = Res.drawable.chat_24dp,
                                            title = stringResource(Res.string.chats_empty_title),
                                            text = stringResource(Res.string.chats_empty),
                                        )
                                    }
                                }
                            if (merged) {
                                MergedChatListContent(
                                    sources = sources,
                                    selectedChat = selectedChatId?.let { id -> selectedChatSlot?.let { it to id } },
                                    onOpen = { slot, chat -> navigation.openRow(slot, chat) },
                                    onOpenStories = navigation.onOpenStories,
                                    storiesSlot = screenAccount.slot,
                                    padding = padding,
                                    listState = listState,
                                    headerItemCount = cards.count,
                                    empty = emptyContent,
                                ) {
                                    chatListHeaderCards(cards, viewModel, navigation, openNoticeLink, startUpdate, onShowNewFolderChats = { showNewFolderChats = true })
                                }
                            } else AccountScope(listAccount) {
                                // Výběr nebo uspořádání v jiném účtu: chat se otevírá v jeho účtu.
                                val otherAccount = listAccount.slot != screenAccount.slot
                                ChatListContent(
                                    viewModel = listViewModel,
                                    sheets = listSheets,
                                    selectedChatId = selectedChatId,
                                    selectedChatSlot = selectedChatSlot,
                                    onChatClick = if (otherAccount) { id -> navigation.onAccountChatClick(listAccount.slot, id) } else navigation.onChatClick,
                                    onForumClick = if (otherAccount) { id -> navigation.onAccountForumClick(listAccount.slot, id) } else navigation.onForumClick,
                                    onCommunityClick = { id -> navigation.onOpenCommunity(listAccount.slot, id) },
                                    onOpenStories = navigation.onOpenStories.takeUnless { otherAccount },
                                    padding = padding,
                                    scrollToChat = anchorScroll ?: scrollToChat,
                                    onScrolledToChat = { if (anchorScroll != null) anchorScroll = null else onScrolledToChat() },
                                    listState = listState,
                                    // Položky hlavičky: nové přihlášení a karta s aktualizací.
                                    headerItemCount = cards.count,
                                    empty = emptyContent,
                                ) {
                                    chatListHeaderCards(cards, viewModel, navigation, openNoticeLink, startUpdate, onShowNewFolderChats = { showNewFolderChats = true })
                                }
                            }

                        }

                        /*
                         * Závoj pod stavovou lištou. Odjetý bar ji odkryje a chaty by pod ní jezdily bez
                         * pozadí, přes hodiny a ikony. Leží nad seznamem, ale pod barem — Scaffold kreslí
                         * `topBar` přes obsah.
                         *
                         * Přechod do průhledna, ne plná barva: s plným pásem končily chaty o výšku lišty
                         * pod horním okrajem ostrou hranou, jako useknuté. Takhle jedou až nahoru a jen
                         * se pod lištou vytrácejí; u horního okraje, kde jsou ikony, je závoj skoro plný.
                         */
                        val surface = MaterialTheme.colorScheme.surface
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .windowInsetsTopHeight(WindowInsets.statusBars)
                                .background(
                                    Brush.verticalGradient(
                                        0f to surface,
                                        0.6f to surface.copy(alpha = 0.85f),
                                        1f to surface.copy(alpha = 0f),
                                    ),
                                ),
                        )

                        FabMenuScrim(visible = fabMenuExpanded, onDismiss = { fabMenuExpanded = false })

                        /*
                         * Nad navigační lištou A nad klávesnicí. Scaffold dává do paddingu jen systémové
                         * lišty, takže vysunutá klávesnice (hledání, dvoupanel s psaním vpravo) FAB
                         * i snackbar překryla. Sjednocení (`union`) bere větší z obou, jinak by se lišta
                         * a klávesnice sečetly.
                         *
                         * Insety, ne `padding(scaffoldPadding)` + `consumeWindowInsets(PaddingValues)`.
                         * Hodnota `PaddingValues` se mění s rozložením Foldu, a to ve chvíli, kdy NavDisplay
                         * přesouvá seznam do list-detail scény: `update` modifikátoru pak běží nad
                         * odpojeným uzlem a Compose 1.12 spadne („visitSubtreeIf called on an unattached
                         * node"). Insety jsou popis, ne čísla, takže se modifikátor při rozložení nemění.
                         *
                         * FAB a snackbar nejsou ve slotech Scaffoldu: Scaffold by je postavil jen nad
                         * systémové lišty, ne nad klávesnici.
                         *
                         * **Shora končí pod hlavičkou.** Obsah Scaffoldu sahá až pod hledání, takže FAB
                         * menu si myslelo, že má celou výšku, a na telefonu naležato horní položka (Nový
                         * příběh) vyjela pod lištu hledání, kde na ni nešlo ťuknout. S výškou jen pod
                         * hlavičkou menu pozná, že se nevejde, a rozroluje se samo (material3 to umí).
                         * Obyčejný `padding`, ne modifikátor insetů — past s rozložením Foldu výš se ho
                         * netýká.
                         */
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(top = scaffoldPadding.calculateTopPadding())
                                .windowInsetsPadding(
                                    ScaffoldDefaults.contentWindowInsets
                                        .only(WindowInsetsSides.Bottom)
                                        .union(WindowInsets.ime),
                                ),
                        ) {
                            SnackbarHost(snackbarHostState, Modifier.fillMaxWidth()) { CountdownSnackbarHost(it) }
                            // Lišta výběru stojí MÍSTO FAB menu, uprostřed: zakládat nový chat uprostřed
                            // vybírání nedává smysl a obojí by se o spodek obrazovky přetahovalo.
                            ChatSelectionToolbar(
                                actions = selectionActions,
                                callbacks = listViewModel.selectionCallbacks,
                                count = selection?.count ?: 0,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                            /*
                             * Složky v plovoucí liště s FAB (viz `docs/poznatky/seznam-chatu.md`, „Složky
                             * chatů"). Celá lišta je „tlačítko" FAB menu a přepínací FAB sedí v jejím slotu:
                             * položky menu tak vyjedou nad lištou a FAB je pořád jeden. Při scrollu dolů
                             * a při otevřeném menu se lišta sbalí do FAB.
                             */
                            if (reorder == null && selection == null) NewChatFabMenu(
                                expanded = fabMenuExpanded,
                                onExpandedChange = { fabMenuExpanded = it },
                                onNewChat = navigation.onNewChat,
                                onNewGroup = navigation.onNewGroup,
                                onNewChannel = navigation.onNewChannel,
                                onNewStory = onNewStory,
                                toolbar = if (folderTabs.isEmpty()) null else { fab ->
                                    ChatFolderToolbar(
                                        tabs = folderTabs,
                                        expanded = !fabMenuExpanded && !folderToolbarHidden,
                                        onSelect = { id ->
                                            viewModel.selectFolder(id)
                                            /*
                                             * Jiná složka = jiný seznam; začít od jeho vršku. V obsluze ťuknutí,
                                             * NE v efektu nad složkou: ten by se spustil i při každém návratu
                                             * seznamu do kompozice (z konverzace na telefonu) a odjel nahoru.
                                             */
                                            scope.launch { listState.scrollToItem(0) }
                                        },
                                        onAdd = {
                                            viewModel.loadFolderSuggestions()
                                            showFolderSuggestions = true
                                        },
                                        actions = folderActions,
                                        floatingActionButton = fab,
                                    )
                                },
                            )
                            /*
                             * Pod FAB, u palce, jako u hudebních aplikací — a hlavně mimo lištu hledání, která
                             * při scrollu odjíždí. Seznam se odsazuje o jeho výšku, poslední chat je nad ním.
                             */
                            AnimatedVisibility(
                                visible = shownPlayer != null,
                                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                                exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                                modifier = Modifier.onSizeChanged { playerHeight = it.height },
                            ) {
                                lastPlayer[0]?.let { player ->
                                    PlayerDockBar(
                                        player = player,
                                        playback = { nowPlayingViewModel.playback.value?.takeIf { it.key == player.key } },
                                        reveal = { 1f },
                                        onToggle = nowPlayingViewModel::togglePlaying,
                                        onNext = nowPlayingViewModel::skipToNext,
                                        onStop = nowPlayingViewModel::stop,
                                        // Chat skladby v jejím účtu (fronta je přes všechny účty jedna).
                                        onShow = {
                                            val slot = nowPlaying?.slot ?: screenAccount.slot
                                            navigation.onAccountMessageClick(slot, player.key.chatId, player.key.messageId, null)
                                        },
                                        glass = pillGlass(listHaze),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Odsazení FAB od okraje obrazovky — výchozí M3 (FAB menu si ho dává samo). */
private val FAB_MARGIN = 16.dp

/**
 * O kolik se prodlužuje spodek seznamu kvůli FAB: jeho pás (80 dp, se složkami i bez nich, viz
 * `NewChatFabMenu`), odsazení od okraje a trochu vzduchu, aby poslední chat nekončil těsně pod ním.
 */
private val FAB_CLEARANCE = TOOLBAR_FAB_COLLAPSED_SIZE + FAB_MARGIN + 8.dp
