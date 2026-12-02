package eu.tintera.plume.features.direct

import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.TopicMenuSheet
import eu.tintera.plume.core.ui.TopicListTitle
import eu.tintera.plume.core.ui.TopicListRow
import eu.tintera.plume.core.ui.TopicListRowLeadingSize
import eu.tintera.plume.core.ui.TopicPreviewText
import eu.tintera.plume.core.ui.UnreadBadge
import eu.tintera.plume.features.conversation.ProfilePaneButton
import eu.tintera.plume.core.ui.ConfirmDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.DirectTopic
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.arrow_back_24dp
import eu.tintera.plume.resources.chats_action_mark_read
import eu.tintera.plume.resources.chats_action_mark_unread
import eu.tintera.plume.resources.common_back
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.direct_topic_delete
import eu.tintera.plume.resources.direct_topic_delete_body
import eu.tintera.plume.resources.direct_topic_delete_title
import eu.tintera.plume.resources.direct_topic_unknown
import eu.tintera.plume.resources.direct_topics_empty
import eu.tintera.plume.resources.direct_topics_empty_title
import eu.tintera.plume.resources.direct_topics_subtitle
import eu.tintera.plume.resources.done_all_24dp
import eu.tintera.plume.resources.mail_24dp
import eu.tintera.plume.resources.mark_chat_unread_24dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * Přímé zprávy kanálu, jak je vidí správce: vlákno na každého, kdo kanálu napsal
 * (`DirectMessagesChatTopic`). Řádky mluví jazykem témat Uložených zpráv — blok zaoblených
 * řádků, tvář odesílatele, poslední zpráva, čas — a navíc nesou nepřečtené. Podržení nabídne
 * označení přečtení a smazání vlákna.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DirectTopicsScreen(
    viewModel: DirectTopicsViewModel,
    onBack: () -> Unit,
    onOpenTopic: (topicId: Long) -> Unit,
    onOpenProfile: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noticeText = state.notice?.resolve()
    // Snackbar mimo tělo efektu: vynulování hlášky mění klíč a zrušilo by ho.
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            viewModel.noticeShown()
            scope.launch { snackbarHostState.showSnackbar(noticeText) }
        }
    }
    var actionsFor by remember { mutableStateOf<DirectTopic?>(null) }
    var deleteTarget by remember { mutableStateOf<DirectTopic?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    TopicListTitle(
                        chatId = viewModel.chatId,
                        title = state.info?.title.orEmpty(),
                        subtitle = stringResource(Res.string.direct_topics_subtitle),
                        avatarFileId = state.info?.avatarFileId,
                        avatarShape = ChatKind.Channel.avatarShape(),
                        onOpenProfile = onOpenProfile,
                    )
                },
                navigationIcon = {
                    WindowControlsSpace {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.arrow_back_24dp), contentDescription = stringResource(Res.string.common_back))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    // Panel s profilem vedle (otevřít i zavřít), jako v hlavičce konverzace.
                    ProfilePaneButton(hasProfile = true, onToggleProfile = onOpenProfile)
                    WindowControlsEndSpace()
                },
            )
        },
        // Spodek si bere seznam (`contentPadding`): vlákna jedou pod navigační lištu.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val bottom = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues()
        val topics = state.topics
        when {
            topics == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
            topics.isEmpty() -> IntroEmptyState(
                icon = Res.drawable.mail_24dp,
                title = stringResource(Res.string.direct_topics_empty_title),
                text = state.error?.resolve() ?: stringResource(Res.string.direct_topics_empty),
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = bottom.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(topics, key = { _, topic -> topic.id }) { index, topic ->
                    DirectTopicRow(
                        topic = topic,
                        shape = groupItemShape(index, topics.size),
                        onClick = { onOpenTopic(topic.id) },
                        onLongClick = { actionsFor = topic },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
    actionsFor?.let { topic ->
        DirectTopicActionsSheet(
            topic = topic,
            onDismiss = { actionsFor = null },
            onMarkUnread = { viewModel.setMarkedAsUnread(topic, it) },
            onDelete = { deleteTarget = topic },
        )
    }
    deleteTarget?.let { topic ->
        ConfirmDialog(
            title = stringResource(Res.string.direct_topic_delete_title, topicTitle(topic)),
            text = stringResource(Res.string.direct_topic_delete_body),
            confirmLabel = stringResource(Res.string.direct_topic_delete),
            onConfirm = {
                deleteTarget = null
                viewModel.delete(topic)
            },
            onDismiss = { deleteTarget = null },
            icon = Res.drawable.delete_24dp,
            destructive = true,
        )
    }
}

/** Jméno odesílatele; prázdné, když ho TDLib ještě nezná. */
@Composable
private fun topicTitle(topic: DirectTopic): String =
    topic.title.ifBlank { stringResource(Res.string.direct_topic_unknown) }

private val DirectTopic.hasUnread: Boolean get() = unreadCount > 0 || isMarkedAsUnread

@Composable
private fun DirectTopicRow(
    topic: DirectTopic,
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = topicTitle(topic)
    TopicListRow(
        title = title,
        timestamp = topic.lastMessage?.timestamp,
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { Avatar(chatId = topic.senderId, title = title, avatarFileId = topic.avatarFileId, size = TopicListRowLeadingSize) },
        preview = {
            // Odznak je v řádku náhledu, ne vpravo přes celou výšku: vlákno nemá zmínky ani
            // reakce, jen počet, a ten patří k textu, o kterém mluví.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TopicPreviewText(
                    text = topic.lastMessage?.text?.resolve().orEmpty(),
                    entities = topic.lastMessage?.entities.orEmpty(),
                    // Nepřečtené se odlišuje barvou, ne řezem — jako v seznamu chatů.
                    color = if (topic.hasUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                // Ručně označené vlákno bez nepřečtených zpráv má jen tečku (počet 0).
                if (topic.hasUnread) UnreadBadge(topic.unreadCount)
            }
        },
        modifier = modifier,
    )
}

/** Nabídka nad vláknem: označit přečtení a smazat. */
@Composable
private fun DirectTopicActionsSheet(
    topic: DirectTopic,
    onDismiss: () -> Unit,
    onMarkUnread: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val unread = topic.hasUnread
    val actions = listOf(
        MenuAction(
            stringResource(if (unread) Res.string.chats_action_mark_read else Res.string.chats_action_mark_unread),
            if (unread) Res.drawable.done_all_24dp else Res.drawable.mark_chat_unread_24dp,
        ) { onMarkUnread(!unread) },
        MenuAction(stringResource(Res.string.direct_topic_delete), Res.drawable.delete_24dp, destructive = true, onClick = onDelete),
    )
    val title = topicTitle(topic)
    TopicMenuSheet(title = title, actions = actions, onDismiss = onDismiss) { size ->
        Avatar(chatId = topic.senderId, title = title, avatarFileId = topic.avatarFileId, size = size)
    }
}


