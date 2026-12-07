package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.ReorderHint
import eu.tintera.plume.core.ui.reorderItems
import eu.tintera.plume.core.ui.rememberPinnedReorderDrag
import eu.tintera.plume.core.accounts.BadgeAccount
import androidx.compose.foundation.lazy.LazyItemScope
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.ui.groupRow
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import eu.tintera.plume.core.ui.animatedGroupItemShape
import eu.tintera.plume.core.ui.GROUP_CORNER
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.INNER_CORNER
import eu.tintera.plume.core.ui.LocalChatRowGaps
import androidx.compose.material3.FilledTonalButton
import eu.tintera.plume.resources.error_24dp
import eu.tintera.plume.resources.empty_state_error_title
import androidx.compose.material3.ButtonDefaults
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.derivedStateOf
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eu.tintera.plume.core.adaptive.LIST_CONTENT_INSET
import eu.tintera.plume.core.ui.ReportDrawnWhen
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.ui.components.chatTitle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.ui.components.storyRingState
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.resources.chats_reorder_hint
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.telegram.opensAsTopics
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.labels_filter_empty
import eu.tintera.plume.features.chatlabels.LabelFilterRow
import eu.tintera.plume.resources.common_try_again
import androidx.compose.ui.semantics.selected
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.ui.components.avatarShape
import org.jetbrains.compose.resources.stringResource

/**
 * Seznam chatů jedné složky ve skupinách, s dotahováním dalších a stavem načítání a chyby.
 * [empty] se kreslí místo prázdného seznamu (v ploše bez odsazení Scaffoldu), [header] jsou
 * položky nad chaty (karta s aktualizací) a [headerItemCount] jejich počet.
 *
 * [scrollToChat]: seznam dojede na tenhle chat (vybraný v hledání), pokud v něm je a není celý
 * vidět, a ohlásí to [onScrolledToChat].
 */
@Composable
internal fun ChatListContent(
    viewModel: ChatsViewModel,
    /** Sheety nad chaty [viewModel] — podržení řádku a tah otevírají jeho nabídky. */
    sheets: ChatSheets,
    selectedChatId: Long?,
    /** Účet vybraného chatu: totéž id může mít chat v jiném účtu. `null` = jen podle id. */
    selectedChatSlot: AccountSlot? = null,
    onChatClick: (Long) -> Unit,
    onForumClick: (Long) -> Unit,
    padding: PaddingValues,
    empty: @Composable BoxScope.() -> Unit,
    /** Položka sbalené komunity (`ChatSummary.community`); id komunity, ne chatu. */
    onCommunityClick: (Long) -> Unit = {},
    scrollToChat: Long? = null,
    onScrolledToChat: () -> Unit = {},
    headerItemCount: Int = 0,
    listState: LazyListState = rememberLazyListState(),
    /** Ťuknutí na avatar s kroužkem příběhů; `null` = avatar se ťuká jako zbytek řádku. */
    onOpenStories: ((Long) -> Unit)? = null,
    header: LazyListScope.() -> Unit = {},
) {
    // Seznam se sbalenými komunitami (jedna položka za komunitu, viz `collapseCommunities`).
    val state by viewModel.shownState.collectAsStateWithLifecycle()
    val storyRings by viewModel.storyRings.collectAsStateWithLifecycle()
    // Start je hotový, až seznam ukazuje chaty (nebo že žádné nejsou), ne s prvním snímkem.
    ReportDrawnWhen { state !is ChatListState.Loading }
    val rowGaps = LocalChatRowGaps.current
    val savedMessagesChatId by viewModel.savedMessagesChatId.collectAsStateWithLifecycle()
    val swipeActions by viewModel.swipeActions.collectAsStateWithLifecycle()
    val hiddenSavedMessagesChatId by viewModel.hiddenSavedMessagesChatId.collectAsStateWithLifecycle()

    // Režim uspořádání připnutých: zpět ho zruší bez uložení, teprve další zpět odejde.
    val reorder by viewModel.reorder.collectAsStateWithLifecycle()
    val dragState = rememberPinnedReorderDrag(
        listState = listState,
        movableIds = reorder?.chats?.map { it.id },
        onMove = { from, to -> viewModel.moveInReorder(from as Long, to as Long) },
        onCancel = viewModel::cancelReorder,
    )
    // Výběr víc chatů: zpět ho ukončí, teprve další zpět odejde (jako výběr zpráv).
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selection != null,
        onBackCompleted = viewModel::closeSelection,
    )

    // Dotažení dalších chatů, jakmile se uživatel blíží ke konci. TDLib pak pošle updaty a seznam
    // se doplní sám — proto se tu nečeká na návratovou hodnotu.
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadMore }
            .collect { if (it) viewModel.loadMore() }
    }


    val snoozes by viewModel.snoozeState.collectAsStateWithLifecycle()
    val chatColors by viewModel.chatColors.collectAsStateWithLifecycle()
    val awaitingReply by viewModel.awaitingReply.collectAsStateWithLifecycle()
    val labels by viewModel.labels.collectAsStateWithLifecycle()
    val chatLabels by viewModel.chatLabels.collectAsStateWithLifecycle()
    val chatAccents = rememberChatAccents(chatColors.values.toSet())
    val rows = ChatRowsContext(
        viewModel = viewModel,
        sheets = sheets,
        selection = selection,
        savedMessagesChatId = savedMessagesChatId,
        swipeActions = swipeActions,
        snoozes = snoozes,
        awaitingReply = awaitingReply,
        storyRings = storyRings,
        chatColors = chatColors,
        chatAccents = chatAccents,
        rowGaps = rowGaps,
        labels = chatLabels,
    )
    // Filtr podle štítku: jen chaty s ním (z načtených). Smazaný štítek filtr zruší sám.
    val labelFilter = viewModel.labelFilter.collectAsStateWithLifecycle().value?.takeIf { id -> labels.any { it.id == id } }
    val showLabelFilter = chatLabels.isNotEmpty() && reorder == null
    val groups = (state as? ChatListState.Ready)?.chats?.let { chats ->
        remember(chats, hiddenSavedMessagesChatId, snoozes.due, labelFilter, chatLabels) {
            val shown = if (labelFilter == null) chats else chats.filter { chat -> chatLabels[chat.id].orEmpty().any { it.id == labelFilter } }
            chatGroups(shown, hiddenSavedMessagesChatId, snoozes.due)
        }
    }.orEmpty()

    /*
     * Dojetí na chat vybraný v hledání. Index se počítá ze skupin, protože `LazyListState` klíč
     * položky mimo obrazovku na index nepřevede: kotva, hlavička, pak chaty skupinu po skupině.
     * Chat, který je celý vidět, se nehýbe — skok by jen zbytečně odsunul to, na co uživatel
     * kouká. Chat v seznamu není (archiv, mimo složky): požadavek se jen zahodí.
     */
    // Chat otevřený zkratkou z klávesnice: seznam za ním dojede stejně jako za chatem z hledání.
    var shortcutTarget by remember { mutableStateOf<Long?>(null) }
    ChatSwitchShortcuts(
        enabled = reorder == null && selection == null,
        chats = groups,
        key = { it.id },
        selected = selectedChatId,
        sponsored = { it.sponsor != null },
        onOpen = { chat ->
            shortcutTarget = chat.id
            val community = chat.community
            when {
                community != null -> onCommunityClick(community.id)
                chat.opensAsTopics -> onForumClick(chat.id)
                else -> onChatClick(chat.id)
            }
        },
    )

    LaunchedEffect(scrollToChat ?: shortcutTarget, groups) {
        val chatId = scrollToChat ?: shortcutTarget ?: return@LaunchedEffect
        if (groups.isEmpty()) return@LaunchedEffect
        val position = groups.flatten().indexOfFirst { it.id == chatId }
        if (position >= 0) {
            val info = listState.layoutInfo
            val fullyVisible = info.visibleItemsInfo.any {
                it.key == chatId && it.offset >= info.viewportStartOffset + info.beforeContentPadding &&
                    it.offset + it.size <= info.viewportEndOffset - info.afterContentPadding
            }
            if (!fullyVisible) listState.animateScrollToItem(1 + headerItemCount + (if (showLabelFilter) 1 else 0) + position)
        }
        if (scrollToChat != null) onScrolledToChat() else shortcutTarget = null
    }

    when (val current = state) {
        ChatListState.Loading -> Box(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            LoadingIndicator()
        }

        is ChatListState.Failed -> IntroEmptyState(
            icon = Res.drawable.error_24dp,
            title = stringResource(Res.string.empty_state_error_title),
            text = current.message.resolve(),
            modifier = Modifier.padding(padding),
            action = {
                FilledTonalButton(onClick = viewModel::loadMore, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.common_try_again))
                }
            },
        )

        is ChatListState.Ready -> if (current.chats.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), content = empty)
        } else {
            // Uspořádání mezery nechává vždycky: tažený řádek je samostatný kus, ne část panelu.
            val itemSpacing = if (rowGaps || reorder != null) GROUP_ITEM_SPACING else 0.dp
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    // Kotva i rozestup za ní jdou z horního odsazení, první chat tak
                    // zůstane tam, kde byl bez ní.
                    top = padding.calculateTopPadding() + 8.dp - TOP_ANCHOR_HEIGHT - itemSpacing,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                    start = LIST_CONTENT_INSET,
                    end = LIST_CONTENT_INSET,
                ),
                // Rozestup UVNITŘ skupiny. Mezera mezi skupinami se přidává u její první
                // položky — seznam o sousedech položky nic neví.
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
            ) {
                /*
                 * Kotva nahoře. `LazyColumn` drží pozici podle klíče první viditelné
                 * položky; bez kotvy je to první chat, a když nad něj vyskočí jiný (nová
                 * zpráva, připnutí), seznam jde za tím původním a nový skončí nad horní
                 * hranou. S kotvou je první viditelná položka ona, takže seznam u vršku
                 * zůstane u vršku. Výška nesmí být nulová — položku bez výšky seznam
                 * za viditelnou nepovažuje.
                 */
                item(key = TOP_ANCHOR_KEY, contentType = TOP_ANCHOR_KEY) {
                    Spacer(Modifier.fillMaxWidth().height(TOP_ANCHOR_HEIGHT))
                }

                /*
                 * Uspořádání ukazuje jen připnuté: ostatní chaty se přeskládat nedají a karty
                 * nad seznamem by jen odsouvaly to, s čím se pracuje. Stejně jako u témat.
                 */
                reorder?.let { current ->
                    item(key = REORDER_HINT_KEY, contentType = REORDER_HINT_KEY) {
                        ReorderHint(stringResource(Res.string.chats_reorder_hint), Modifier.padding(top = 8.dp))
                    }
                    reorderItems(
                        items = current.chats,
                        key = { it.id },
                        dragState = dragState,
                        onMove = { moved, target -> viewModel.moveInReorder(moved.id, target.id) },
                        title = { chatTitle(it.id, it.title) },
                    ) { chat ->
                        Avatar(
                            chatId = chat.avatarColorId,
                            title = chat.title,
                            avatarFileId = chat.avatarFileId,
                            size = REORDER_AVATAR_SIZE,
                            isSavedMessages = isSavedMessages(chat.id),
                            shape = chat.kind.avatarShape(),
                            backdrop = MaterialTheme.colorScheme.groupRow,
                        )
                    }
                    return@LazyColumn
                }

                header()

                if (showLabelFilter) {
                    item(key = LABEL_FILTER_KEY, contentType = LABEL_FILTER_KEY) {
                        LabelFilterRow(
                            labels = labels.filter { label -> chatLabels.values.any { list -> list.any { it.id == label.id } } },
                            selected = labelFilter,
                            onSelect = viewModel::setLabelFilter,
                        )
                    }
                    if (groups.isEmpty()) {
                        item(key = LABEL_FILTER_EMPTY_KEY) {
                            Text(
                                stringResource(Res.string.labels_filter_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }

                groups.forEachIndexed { groupIndex, group ->
                    itemsIndexed(group, key = { _, chat -> chat.id }) { index, chat ->
                        ChatListItem(
                            rows = rows,
                            chat = chat,
                            position = GroupPosition(index, group.size, groupIndex),
                            // Komunita je vybraná, když je vedle otevřený některý z jejích chatů.
                            selected = (chat.id == selectedChatId || chat.community?.chatIds?.contains(selectedChatId) == true) &&
                                (selectedChatSlot == null || selectedChatSlot == LocalAccount.current.slot),
                            onOpen = {
                                val community = it.community
                                when {
                                    community != null -> onCommunityClick(community.id)
                                    it.opensAsTopics -> onForumClick(it.id)
                                    else -> onChatClick(it.id)
                                }
                            },
                            onOpenStories = onOpenStories,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Řádek seznamu chatů: tah do stran, tvar v bloku, značky a akce. Sdílí ho seznam jednoho účtu
 * ([ChatListContent]) i společný seznam víc účtů ([MergedChatListContent]); co patří účtu řádku
 * (ViewModel, odložení, barvy, příběhy), nese [rows].
 */
@Composable
internal fun LazyItemScope.ChatListItem(
    rows: ChatRowsContext,
    chat: ChatSummary,
    position: GroupPosition,
    /** Chat je otevřený v detailu vedle seznamu. */
    selected: Boolean,
    onOpen: (ChatSummary) -> Unit,
    onOpenStories: ((Long) -> Unit)?,
    /** Odznaky účtů spojené společné skupiny; `null` = účet z [rows]. */
    accounts: List<BadgeAccount>? = null,
) {
    // Ve výběru zvýrazňuje řádek výběr, ne chat otevřený v detailu vedle —
    // dvě různé barvy pro „vybraný" by se v jednom seznamu pletly.
    val selecting = rows.selection != null
    val picked = rows.selection?.ids?.contains(chat.id) == true
    val highlighted = if (selecting) picked else selected
    // Krajní položky skupiny nesou její zaoblení, prostřední se drží u sebe;
    // stisknutý řádek se z bloku vyčlení (M3 Expressive). Stisk hlásí klikání
    // řádku, v posouvaném seznamu se zpožděním, takže scroll tvar nemění.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = animatedGroupItemShape(
        first = position.index == 0,
        last = position.index == position.size - 1,
        selected = highlighted,
        pressed = pressed,
        inner = if (rows.rowGaps) INNER_CORNER else 0.dp,
    )
    SwipeableChat(
        // Ve výběru tah nejde: akce jdou lištou a tah by mířil jen na jeden chat.
        // Co tah s chatem udělá (a jestli vůbec), řeší `chatSwipeEffect`.
        right = chatSwipeEffect(rows.swipeActions.right, chat, rows.savedMessagesChatId, chat.id in rows.snoozes.sleeping).takeUnless { selecting },
        left = chatSwipeEffect(rows.swipeActions.left, chat, rows.savedMessagesChatId, chat.id in rows.snoozes.sleeping).takeUnless { selecting },
        shape = shape,
        // Odložení si dobu vybírá v sheetu, ostatní tahy jsou rovnou akce.
        onSwipe = { effect -> if (effect == ChatSwipeEffect.Snooze) rows.sheets.snooze = chat else rows.viewModel.swipe(chat, effect) },
        // Animace přeskládání při změně pořadí — bez toho by chaty
        // při nové zprávě skákaly. `animateItem` musí být na kořeni
        // položky, takže sedí na tahu, ne na řádku uvnitř.
        modifier = Modifier
            .animateItem()
            .padding(
                top = if (position.index == 0 && position.groupIndex > 0) GROUP_SPACING
                else 0.dp,
            )
            // Bez mezer drží panel podklad: v rozích stisknutého a vybraného
            // řádku má prosvítat on, ne stránka.
            .then(
                if (rows.rowGaps) {
                    Modifier
                } else {
                    Modifier.background(
                        MaterialTheme.colorScheme.groupRow,
                        RoundedCornerShape(
                            topStart = if (position.index == 0) GROUP_CORNER else 0.dp,
                            topEnd = if (position.index == 0) GROUP_CORNER else 0.dp,
                            bottomStart = if (position.index == position.size - 1) GROUP_CORNER else 0.dp,
                            bottomEnd = if (position.index == position.size - 1) GROUP_CORNER else 0.dp,
                        ),
                    )
                },
            ),
    ) { swipeSemantics ->
        ChatRow(
            chat = chat,
            selected = highlighted,
            marks = ChatRowMarks(
                selectionMark = picked.takeIf { selecting && chat.isSelectable() },
                snooze = when {
                    chat.id in rows.snoozes.due -> RowSnooze.Due
                    else -> rows.snoozes.sleeping[chat.id]?.let(RowSnooze::Sleeping)
                },
                // Odznak patří poslední zprávě, nad kterou to model řekl; nová
                // zpráva ho schová, dokud se neposoudí znovu.
                awaitingReply = chat.unreadCount > 0 &&
                    chat.lastMessageId != null && rows.awaitingReply[chat.id] == chat.lastMessageId,
                accounts = accounts ?: listOfNotNull(rows.account?.let(::BadgeAccount)),
                labels = rows.labels[chat.id].orEmpty(),
                stories = rows.storyRings[chat.id]?.let {
                    // Skrytý autor se mimo archiv nehlásí: lem jen tenký a šedý,
                    // jako by bylo zhlédnuté — příběhy jdou otevřít, ale nevolají.
                    it.storyRingState(quiet = it.isHidden && rows.viewModel.folder != ChatFolder.Archive)
                },
            ),
            shape = shape,
            interactionSource = interaction,
            accent = rows.chatColors[chat.id]?.let(rows.chatAccents::get),
            onClick = {
                if (!selecting && chat.community == null) rows.viewModel.opened(chat.id)
                if (selecting) rows.viewModel.toggleSelected(chat) else onOpen(chat)
            },
            // Ve výběru i dlouhý stisk jen přepíná — nabídka nad jedním chatem
            // by z výběru vytrhla.
            onLongClick = {
                when {
                    selecting -> rows.viewModel.toggleSelected(chat)
                    // Položka komunity chatem není — nabídka chatu by mířila na umělé id.
                    chat.community != null -> onOpen(chat)
                    else -> rows.sheets.actions = chat
                }
            },
            // Ve výběru avatar přepíná výběr jako zbytek řádku.
            onAvatarClick = onOpenStories
                ?.takeIf { !selecting && chat.id in rows.storyRings }
                ?.let { open -> { open(chat.id) } },
            // Akce tahu pro čtečku obrazovky — na uzel řádku, ne na obal.
            modifier = swipeSemantics,
        )
    }
}

/** Kolik položek před koncem už spustí dotažení další dávky. */
private const val LOAD_MORE_THRESHOLD = 5

/** Mezera mezi skupinami. */
internal val GROUP_SPACING = 14.dp

/** Klíč neviditelné kotvy nad prvním chatem. */
private const val TOP_ANCHOR_KEY = "top-anchor"
private const val REORDER_HINT_KEY = "reorder-hint"
private val REORDER_AVATAR_SIZE = 40.dp

/** Výška kotvy — nejmenší, se kterou ji seznam ještě počítá za viditelnou. */
private val TOP_ANCHOR_HEIGHT = 1.dp

private const val LABEL_FILTER_KEY = "label-filter"
private const val LABEL_FILTER_EMPTY_KEY = "label-filter-empty"
