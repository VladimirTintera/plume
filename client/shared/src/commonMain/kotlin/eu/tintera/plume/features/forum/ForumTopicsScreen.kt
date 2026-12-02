package eu.tintera.plume.features.forum

import eu.tintera.plume.core.ui.TopicListTitle
import eu.tintera.plume.core.ui.TopicListRow
import eu.tintera.plume.core.ui.TopicListRowLeadingSize
import eu.tintera.plume.core.ui.TopicPreviewText
import eu.tintera.plume.core.ui.TopicRowIcon
import eu.tintera.plume.core.ui.UnreadBadgeRow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.shape.CircleShape
import eu.tintera.plume.resources.forum_bot_all_messages
import eu.tintera.plume.resources.forum_bot_all_messages_hint
import eu.tintera.plume.resources.forum_bot_topics_empty
import eu.tintera.plume.features.conversation.ProfilePaneButton
import androidx.compose.foundation.layout.width
import eu.tintera.plume.resources.search_off_24dp
import eu.tintera.plume.core.ui.GroupEmptyRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.IconButtonDefaults
import kotlinx.coroutines.launch
import eu.tintera.plume.resources.visibility_24dp
import eu.tintera.plume.resources.chats_search_clear
import eu.tintera.plume.resources.forum_topics_search
import eu.tintera.plume.resources.forum_topics_nothing_found
import eu.tintera.plume.resources.forum_topic_show_general
import eu.tintera.plume.resources.forum_topic_new
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.core.ui.SearchPill
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.background
import eu.tintera.plume.features.conversation.JoinRequestsBar
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ForumTopic
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.telegram.canReorderPinned
import eu.tintera.plume.core.ui.ReorderRow
import eu.tintera.plume.core.ui.ReorderTopBar
import eu.tintera.plume.core.ui.draggedItem
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.rememberDragReorderState
import eu.tintera.plume.resources.forum_topics_reorder_title
import eu.tintera.plume.resources.forum_topics_reorder_hint
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.ForumTopicIcon
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.arrow_back_24dp
import eu.tintera.plume.resources.chats_draft_prefix
import eu.tintera.plume.resources.chats_muted
import eu.tintera.plume.resources.common_back
import eu.tintera.plume.resources.forum_24dp
import eu.tintera.plume.resources.forum_topic_closed
import eu.tintera.plume.resources.forum_topics_empty
import eu.tintera.plume.resources.forum_topics_empty_title
import eu.tintera.plume.resources.forum_topics_subtitle
import eu.tintera.plume.resources.forum_view_as_messages
import eu.tintera.plume.resources.format_list_bulleted_24dp
import eu.tintera.plume.resources.lock_24dp
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.profile_more
import eu.tintera.plume.resources.sender_you
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * Seznam témat skupiny s tématy. Řádky mluví jazykem seznamu chatů: blok zaoblených řádků,
 * tučný název jen u nepřečteného, pod ním kdo naposledy psal a co, vpravo čas a odznaky.
 *
 * Ikona tématu (`ForumTopicIcon`) stojí na místě avataru. Hlavička nese fotku a název skupiny
 * — letí sem ze seznamu chatů stejně jako do konverzace, a ťuknutí na ni otevře profil skupiny.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ForumTopicsScreen(
    viewModel: ForumTopicsViewModel,
    onBack: () -> Unit,
    onOpenTopic: (topicId: Int) -> Unit,
    onOpenProfile: () -> Unit,
    /** Celá skupina jako jedna konverzace, jak ji znají klienti bez témat. */
    onViewAsMessages: () -> Unit,
    /** Pruh s čekajícími žádostmi o vstup: otevře jejich seznam. */
    onOpenJoinRequests: () -> Unit = {},
    /**
     * Chat s botem: celý chat nad seznamem (řádek „Všechny zprávy"). Zprávy mimo vlákna —
     * i celá historie z doby před zapnutím vláken — jinde v seznamu vidět nejsou.
     */
    onOpenAllMessages: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noticeText = state.notice?.resolve()
    // Snackbar mimo tělo efektu: vynulování hlášky mění klíč a zrušilo by ho (viz „Vrátit").
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            viewModel.noticeShown()
            scope.launch { snackbarHostState.showSnackbar(noticeText) }
        }
    }
    val currentOnOpenTopic by rememberUpdatedState(onOpenTopic)
    LaunchedEffect(state.createdTopicId) {
        val created = state.createdTopicId ?: return@LaunchedEffect
        currentOnOpenTopic(created)
        viewModel.createdTopicOpened()
    }
    val joinRequests by viewModel.joinRequests.collectAsStateWithLifecycle()
    // ✕ schová pruh do další žádosti, stejně jako nad konverzací (pamatuje se počet).
    var joinRequestsHiddenAt by rememberSaveable(viewModel.chatId) { mutableIntStateOf(0) }
    var actionsFor by remember { mutableStateOf<ForumTopic?>(null) }

    // Režim uspořádání připnutých: zpět ho zruší bez uložení, teprve další zpět odejde.
    val reorder = state.reorder
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = reorder != null,
        onBackCompleted = viewModel::cancelReorder,
    )
    val listState = rememberLazyListState()
    val reorderIds = reorder?.map { it.id }.orEmpty()
    val dragState = rememberDragReorderState(
        listState = listState,
        canMove = { key -> key in reorderIds },
        onMove = { from, to -> viewModel.moveInReorder(from as Int, to as Int) },
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.rights.canCreate && reorder == null) {
                // Obsahová varianta, ne `text`/`icon`: ta popisek skrývá před čtečkou obrazovky
                // (`clearAndSetSemantics`) a tlačítko by nemělo žádný název.
                ExtendedFloatingActionButton(
                    onClick = viewModel::openCreate,
                    // Nad navigační lištou: Scaffold tu insety nemá (`contentWindowInsets = 0`).
                    modifier = Modifier.navigationBarsPadding(),
                ) {
                    Icon(painterResource(Res.drawable.add_24dp), contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(Res.string.forum_topic_new))
                }
            }
        },
        topBar = {
            if (reorder != null) {
                ReorderTopBar(
                    title = stringResource(Res.string.forum_topics_reorder_title),
                    busy = state.busy,
                    onCancel = viewModel::cancelReorder,
                    onDone = viewModel::saveReorder,
                )
            } else TopAppBar(
                title = {
                    state.info?.let { info ->
                        TopicListTitle(
                            chatId = info.id,
                            title = info.title,
                            subtitle = stringResource(Res.string.forum_topics_subtitle),
                            avatarFileId = info.avatarFileId,
                            // Bot s tématy má tvar soukromého chatu — stejný, s jakým přiletěl ze seznamu.
                            avatarShape = (if (info.isGroup) ChatKind.Group else ChatKind.Private).avatarShape(),
                            onOpenProfile = onOpenProfile,
                        )
                    }
                },
                navigationIcon = {
                    WindowControlsSpace {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.arrow_back_24dp), contentDescription = stringResource(Res.string.common_back))
                        }
                    }
                },
                actions = {
                    // Panel s profilem vedle (otevřít i zavřít), jako v hlavičce konverzace.
                    ProfilePaneButton(hasProfile = true, onToggleProfile = onOpenProfile)
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { expanded = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.more_vert_24dp), contentDescription = stringResource(Res.string.profile_more))
                        }
                        ExpressiveMenu(
                            expanded = expanded,
                            onDismiss = { expanded = false },
                            groups = listOf(
                                listOfNotNull(
                                    MenuAction(
                                        stringResource(Res.string.forum_view_as_messages),
                                        Res.drawable.format_list_bulleted_24dp,
                                        onClick = {
                                            expanded = false
                                            viewModel.viewAsMessages(onViewAsMessages)
                                        },
                                    ),
                                    // Skryté obecné téma v seznamu není, takže se vrací odsud.
                                    MenuAction(
                                        stringResource(Res.string.forum_topic_show_general),
                                        Res.drawable.visibility_24dp,
                                        onClick = {
                                            expanded = false
                                            viewModel.setGeneralHidden(false)
                                        },
                                    ).takeIf { state.general?.isHidden == true && state.rights.canManage },
                                ),
                            ),
                        )
                    }
                    WindowControlsEndSpace()
                },
                // Sbalený bar barvu nemění — tónovaný pruh přes celou šířku je to, co z hlavičky
                // seznamu chatů vyhnalo velký bar.
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
            )
        },
        // Spodek si bere seznam (`contentPadding`): témata jedou pod navigační lištu.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val bottom = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues()
        when {
            state.loading && state.topics.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            state.topics.isEmpty() -> IntroEmptyState(
                icon = Res.drawable.forum_24dp,
                title = stringResource(Res.string.forum_topics_empty_title),
                text = state.error?.resolve()
                    ?: stringResource(if (state.rights.inBotChat) Res.string.forum_bot_topics_empty else Res.string.forum_topics_empty),
                modifier = Modifier.padding(padding),
                action = if (state.rights.inBotChat) {
                    {
                        FilledTonalButton(onClick = onOpenAllMessages, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.forum_bot_all_messages))
                        }
                    }
                } else null,
            )
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    // Místo na tlačítko nového tématu, jinak by zakrylo poslední téma.
                    bottom = bottom.calculateBottomPadding() + if (state.rights.canCreate) FAB_CLEARANCE else 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
                modifier = Modifier.fillMaxSize(),
            ) {
                /*
                 * Hledání podle názvu jako první položka seznamu, ne v liště: odjede s obsahem
                 * a u pár témat nepřekáží. Hledá server (`getForumTopics` s dotazem), takže
                 * najde i téma, které ještě není načtené.
                 */
                if (reorder != null) {
                    item(key = "reorder-hint") {
                        Text(
                            stringResource(Res.string.forum_topics_reorder_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        )
                    }
                    itemsIndexed(reorder, key = { _, topic -> topic.id }) { index, topic ->
                        val dragged = dragState.draggedKey == topic.id
                        ReorderRow(
                            key = topic.id,
                            title = topic.name,
                            shape = groupItemShape(index, reorder.size),
                            dragState = dragState,
                            onMoveUp = reorder.getOrNull(index - 1)?.let { above -> { viewModel.moveInReorder(topic.id, above.id) } },
                            onMoveDown = reorder.getOrNull(index + 1)?.let { below -> { viewModel.moveInReorder(topic.id, below.id) } },
                            // Tažená položka jede pod prstem; animace umístění by se s tím prala.
                            modifier = Modifier
                                .then(if (dragged) Modifier else Modifier.animateItem())
                                .draggedItem(dragState, topic.id),
                        ) {
                            ForumTopicIcon(icon = topic.icon, name = topic.name, isGeneral = topic.isGeneral, size = TopicListRowLeadingSize)
                        }
                    }
                    return@LazyColumn
                }
                // Žádosti o vstup nad hledáním: čekají na rozhodnutí správce, jako nad konverzací.
                // Blok seznamu, ne plovoucí pruh — seznam témat nad sebou nic nescrolluje.
                joinRequests?.takeIf { it.count > joinRequestsHiddenAt }?.let { requests ->
                    item(key = "join-requests") {
                        JoinRequestsBar(
                            requests = requests,
                            onClick = onOpenJoinRequests,
                            onHide = { joinRequestsHiddenAt = requests.count },
                            glass = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            floating = false,
                            modifier = Modifier.animateItem().padding(bottom = 12.dp),
                        )
                    }
                }
                item(key = "search") {
                    SearchPill(
                        initialQuery = "",
                        onQueryChange = viewModel::search,
                        placeholder = stringResource(Res.string.forum_topics_search),
                        clearDescription = stringResource(Res.string.chats_search_clear),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    )
                }
                if (state.rights.inBotChat && state.searchResults == null) {
                    item(key = "all-messages") {
                        AllMessagesRow(onClick = onOpenAllMessages, modifier = Modifier.animateItem().padding(bottom = 12.dp))
                    }
                }
                val shown = state.searchResults ?: state.topics
                if (state.searchResults?.isEmpty() == true) {
                    item(key = "nothing") {
                        GroupEmptyRow(stringResource(Res.string.forum_topics_nothing_found), icon = Res.drawable.search_off_24dp)
                    }
                }
                itemsIndexed(shown, key = { _, topic -> topic.id }) { index, topic ->
                    TopicRow(
                        topic = topic,
                        shape = groupItemShape(index, shown.size),
                        onClick = { onOpenTopic(topic.id) },
                        onLongClick = { actionsFor = topic },
                        modifier = Modifier.animateItem(),
                    )
                    // Dotažení další stránky, když se seznam blíží ke konci. Skládání položky je
                    // spolehlivější než `layoutInfo` (viz „Sdílená média v profilu").
                    if (state.searchResults == null && index >= state.topics.size - LOAD_MORE_THRESHOLD && state.next != null) {
                        LaunchedEffect(state.topics.size) { viewModel.loadMore() }
                    }
                }
            }
        }
    }
    TopicSheets(
        viewModel = viewModel,
        state = state,
        actionsFor = actionsFor,
        onDismissActions = { actionsFor = null },
        onReorder = viewModel::startReorder.takeIf { canReorderPinned(state.topics, state.rights) },
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Celý chat s botem jako jeden proud — samostatný blok nad tématy, jako „Vše" v panelu po
 * straně. Bez něj by zprávy mimo vlákna byly vidět jen přes ⋮ → Zobrazit jako zprávy.
 */
@Composable
private fun AllMessagesRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = groupItemShape(0, 1)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.groupRow,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(TopicListRowLeadingSize).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(Res.drawable.forum_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.forum_bot_all_messages), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(Res.string.forum_bot_all_messages_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TopicRow(
    topic: ForumTopic,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopicListRow(
        title = topic.name,
        timestamp = listOfNotNull(topic.lastMessage?.timestamp, topic.draft?.timestamp).maxOrNull(),
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { ForumTopicIcon(icon = topic.icon, name = topic.name, isGeneral = topic.isGeneral, size = TopicListRowLeadingSize) },
        preview = { TopicPreview(topic) },
        modifier = modifier,
        pinned = topic.isPinned,
        unread = topic.hasUnread,
        titleIcons = {
            // Uzavřené téma: psát do něj smí jen správci — zámek to řekne dřív, než se otevře.
            if (topic.isClosed) TopicRowIcon(Res.drawable.lock_24dp, stringResource(Res.string.forum_topic_closed))
            if (topic.isMuted) TopicRowIcon(Res.drawable.notifications_off_24dp, stringResource(Res.string.chats_muted))
        },
        trailing = {
            // Ztlumené téma má neutrální jen počet, jako ztlumený chat v seznamu.
            UnreadBadgeRow(
                count = topic.unreadCount,
                reaction = topic.unreadReactionCount > 0,
                mention = topic.unreadMentionCount > 0,
                countMuted = topic.isMuted,
            )
        },
    )
}

/**
 * Koncept > poslední zpráva. U zprávy kdo psal: téma má víc pisatelů, a bez jména by náhled
 * nepoznal, jestli odpověděl ten, na koho se čeká.
 */
@Composable
private fun TopicPreview(topic: ForumTopic) {
    val contentColor = MaterialTheme.colorScheme.onSurface
    val draftLabelColor = accentOn(MaterialTheme.colorScheme.groupRow, MaterialTheme.colorScheme.tertiary, contentColor)
    val you = stringResource(Res.string.sender_you)
    val draftPrefix = stringResource(Res.string.chats_draft_prefix)
    val color = if (topic.hasUnread) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
    val draft = topic.draft
    val message = topic.lastMessage
    when {
        draft != null -> TopicPreviewText(
            text = draft.text,
            entities = draft.entities,
            color = color,
            prefix = buildAnnotatedString { withStyle(SpanStyle(color = draftLabelColor)) { append(draftPrefix) } },
        )
        message != null -> {
            val sender = when {
                !message.showsSender -> null
                message.isOutgoing -> you
                else -> message.senderName
            }
            TopicPreviewText(
                text = message.text.resolve(),
                entities = message.entities,
                color = color,
                prefix = sender?.let { buildAnnotatedString { withStyle(SpanStyle(color = contentColor)) { append("$it: ") } } },
            )
        }
    }
}

private const val LOAD_MORE_THRESHOLD = 5

/** Místo pod posledním tématem na rozšířené tlačítko nového tématu (56 dp + odstup). */
private val FAB_CLEARANCE = 88.dp
