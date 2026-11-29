package eu.tintera.plume.features.communities

import eu.tintera.plume.resources.photo_camera_24dp
import eu.tintera.plume.resources.search_24dp
import eu.tintera.plume.resources.edit_profile_delete_photo_confirm
import eu.tintera.plume.resources.community_add_hidden_hint
import eu.tintera.plume.resources.community_add_hidden
import eu.tintera.plume.resources.community_members_add_chats_hint
import eu.tintera.plume.resources.community_members_add_chats
import eu.tintera.plume.resources.community_members
import eu.tintera.plume.resources.community_propose_chat
import eu.tintera.plume.resources.community_delete_photo_text
import eu.tintera.plume.resources.community_delete_photo
import eu.tintera.plume.resources.community_change_photo
import eu.tintera.plume.resources.community_search
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.core.ui.PhotoCropOverlay
import eu.tintera.plume.resources.community_collapse_hint
import eu.tintera.plume.resources.community_collapse
import eu.tintera.plume.resources.community_chat_list
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.telegram.CommunityChatItem
import eu.tintera.plume.core.telegram.CommunityChatRequest
import eu.tintera.plume.core.telegram.CommunityInfo
import eu.tintera.plume.core.telegram.CommunityRole
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.GroupEmptyRow
import eu.tintera.plume.core.ui.GroupTitle
import eu.tintera.plume.core.ui.GroupedColumn
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.arrow_back_24dp
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.common_back
import eu.tintera.plume.resources.common_more_options
import eu.tintera.plume.resources.common_try_again
import eu.tintera.plume.resources.community_add_chat
import eu.tintera.plume.resources.community_add_chat_empty
import eu.tintera.plume.resources.community_chat_count
import eu.tintera.plume.resources.community_chats
import eu.tintera.plume.resources.community_delete
import eu.tintera.plume.resources.community_delete_text
import eu.tintera.plume.resources.community_delete_title
import eu.tintera.plume.resources.community_hidden_chat
import eu.tintera.plume.resources.community_mute
import eu.tintera.plume.resources.community_name
import eu.tintera.plume.resources.community_notifications
import eu.tintera.plume.resources.community_remove
import eu.tintera.plume.resources.community_remove_chat
import eu.tintera.plume.resources.community_remove_chat_text
import eu.tintera.plume.resources.community_remove_chat_title
import eu.tintera.plume.resources.community_rename
import eu.tintera.plume.resources.community_rename_title
import eu.tintera.plume.resources.community_request_approve
import eu.tintera.plume.resources.community_request_decline
import eu.tintera.plume.resources.community_request_from
import eu.tintera.plume.resources.community_requests
import eu.tintera.plume.resources.community_requests_empty
import eu.tintera.plume.resources.community_role_administrator
import eu.tintera.plume.resources.community_role_creator
import eu.tintera.plume.resources.community_role_member
import eu.tintera.plume.resources.community_save
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.edit_24dp
import eu.tintera.plume.resources.empty_state_error_title
import eu.tintera.plume.resources.group_24dp
import eu.tintera.plume.resources.link_off_24dp
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.community_error_load
import eu.tintera.plume.ui.components.avatarShape
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Detail komunity: hlavička s fotkou a názvem, chaty (ťuknutí otevře chat vedle), ztlumení
 * a pro správce přidání a odebrání chatu, žádosti o přidání, přejmenování a smazání.
 * Viz `docs/poznatky/komunity.md`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    onOpenChat: (chatId: Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Hledání zpráv ve chatech komunity; `null` = nenabízet. */
    onSearch: ((communityId: Long, name: String) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val photoPicker = rememberAttachmentPicker(onPicked = viewModel::pickPhoto, onError = {})
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val info = state.info
    val details = state.details
    // Sheet a dialog jsou stav obrazovky, ne ViewModelu (viz CLAUDE.md, „Otevřený sheet").
    var sheet by remember { mutableStateOf<CommunitySheet?>(null) }
    var dialog by remember { mutableStateOf<CommunityDialog?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    val noticeText = state.notice?.resolve()
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            viewModel.noticeShown()
            scope.launch { snackbar.showSnackbar(noticeText) }
        }
    }
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(state.deleted) { if (state.deleted) currentOnBack() }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AccountTopAppBar(
                title = { Text(info?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.arrow_back_24dp), contentDescription = stringResource(Res.string.common_back))
                    }
                },
                actions = {
                    if (info != null && (info.canChangeInfo || info.canDelete || onSearch != null)) {
                        Box {
                            IconButton(onClick = { menuOpen = true }, shapes = IconButtonDefaults.shapes()) {
                                Icon(painterResource(Res.drawable.more_vert_24dp), contentDescription = stringResource(Res.string.common_more_options))
                            }
                            ExpressiveMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                groups = listOf(
                                    listOfNotNull(
                                        MenuAction(stringResource(Res.string.community_search), Res.drawable.search_24dp) {
                                            onSearch?.invoke(info.id, info.name)
                                        }.takeIf { onSearch != null },
                                    ),
                                    listOfNotNull(
                                        MenuAction(stringResource(Res.string.community_rename), Res.drawable.edit_24dp) {
                                            dialog = CommunityDialog.Rename
                                        }.takeIf { info.canChangeInfo },
                                        MenuAction(stringResource(Res.string.community_change_photo), Res.drawable.photo_camera_24dp) {
                                            photoPicker.pickMedia()
                                        }.takeIf { info.canChangeInfo },
                                        MenuAction(stringResource(Res.string.community_delete_photo), Res.drawable.delete_24dp) {
                                            dialog = CommunityDialog.DeletePhoto
                                        }.takeIf { info.canChangeInfo && info.photoFileId != null },
                                    ),
                                    listOfNotNull(
                                        MenuAction(stringResource(Res.string.community_delete), Res.drawable.delete_24dp, destructive = true) {
                                            dialog = CommunityDialog.Delete
                                        }.takeIf { info.canDelete },
                                    ),
                                ),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loadFailed -> IntroEmptyState(
                    icon = Res.drawable.group_24dp,
                    title = stringResource(Res.string.empty_state_error_title),
                    text = stringResource(Res.string.community_error_load),
                    action = {
                        FilledTonalButton(onClick = viewModel::retry, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.common_try_again))
                        }
                    },
                )

                info == null || details == null -> LoadingIndicator(Modifier.align(Alignment.Center))

                else -> CommunityContent(
                    info = info,
                    chats = details.chats,
                    muted = details.muted,
                    requestCount = details.addChatRequestCount,
                    busy = state.busy,
                    onOpenChat = onOpenChat,
                    onRemoveChat = { dialog = CommunityDialog.Remove(it) },
                    onAddChat = {
                        viewModel.loadSuitable()
                        sheet = CommunitySheet.AddChat
                    },
                    onOpenRequests = {
                        viewModel.loadRequests()
                        sheet = CommunitySheet.Requests
                    },
                    onMutedChange = viewModel::setMuted,
                    onCollapsedChange = viewModel::setChatsCollapsed,
                    onMembersCanEditChange = viewModel::setMembersCanEditChats,
                )
            }
        }
    }

    when (sheet) {
        CommunitySheet.AddChat -> ChatsSheet(
            title = stringResource(if (info?.addsChatsDirectly == true) Res.string.community_add_chat else Res.string.community_propose_chat),
            chats = state.suitable,
            empty = stringResource(Res.string.community_add_chat_empty),
            // Skrytý chat (jen pro správce) nabízí jen ten, kdo chaty spravuje.
            offerHidden = info?.canEditChats == true,
            onPick = { chatId, hidden ->
                sheet = null
                viewModel.addChat(chatId, hidden)
            },
            onDismiss = { sheet = null },
        )

        CommunitySheet.Requests -> RequestsSheet(
            requests = state.requests,
            onProcess = viewModel::processRequest,
            onDismiss = { sheet = null },
        )

        null -> Unit
    }

    when (val shown = dialog) {
        CommunityDialog.Rename -> CommunityNameDialog(
            title = stringResource(Res.string.community_rename_title),
            confirmLabel = stringResource(Res.string.community_save),
            initial = info?.name.orEmpty(),
            icon = Res.drawable.edit_24dp,
            onConfirm = {
                dialog = null
                viewModel.rename(it)
            },
            onDismiss = { dialog = null },
        )

        CommunityDialog.DeletePhoto -> ConfirmDialog(
            title = stringResource(Res.string.community_delete_photo),
            text = stringResource(Res.string.community_delete_photo_text),
            confirmLabel = stringResource(Res.string.edit_profile_delete_photo_confirm),
            icon = Res.drawable.delete_24dp,
            destructive = true,
            onConfirm = {
                dialog = null
                viewModel.deletePhoto()
            },
            onDismiss = { dialog = null },
        )

        CommunityDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.community_delete_title, info?.name.orEmpty()),
            text = stringResource(Res.string.community_delete_text),
            confirmLabel = stringResource(Res.string.community_delete),
            icon = Res.drawable.delete_24dp,
            destructive = true,
            onConfirm = {
                dialog = null
                viewModel.delete()
            },
            onDismiss = { dialog = null },
        )

        is CommunityDialog.Remove -> ConfirmDialog(
            title = stringResource(Res.string.community_remove_chat_title, shown.chat.title),
            text = stringResource(Res.string.community_remove_chat_text),
            confirmLabel = stringResource(Res.string.community_remove),
            icon = Res.drawable.link_off_24dp,
            destructive = true,
            onConfirm = {
                dialog = null
                viewModel.removeChat(shown.chat.chatId)
            },
            onDismiss = { dialog = null },
        )

        null -> Unit
    }

    PhotoCropOverlay(
        path = viewModel.cropping,
        onCancel = viewModel::cancelCrop,
        onConfirm = viewModel::cropPhoto,
        video = viewModel.croppingVideo,
    )
}

private enum class CommunitySheet { AddChat, Requests }

private sealed interface CommunityDialog {
    data object Rename : CommunityDialog
    data object Delete : CommunityDialog
    data object DeletePhoto : CommunityDialog
    data class Remove(val chat: CommunityChatItem) : CommunityDialog
}

@Composable
private fun CommunityContent(
    info: CommunityInfo,
    chats: List<CommunityChatItem>,
    muted: Boolean,
    requestCount: Int,
    busy: Boolean,
    onOpenChat: (Long) -> Unit,
    onRemoveChat: (CommunityChatItem) -> Unit,
    onAddChat: () -> Unit,
    onOpenRequests: () -> Unit,
    onMutedChange: (Boolean) -> Unit,
    onCollapsedChange: (Boolean) -> Unit,
    onMembersCanEditChange: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .widthIn(max = ContentWidth.Reading)
            .verticalScroll(rememberRestoringScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CommunityHeader(info, chatCount = chats.size)
        Spacer(Modifier.height(8.dp))
        GroupTitle(stringResource(Res.string.community_chats))
        GroupedColumn {
            chats.forEach { chat ->
                CommunityChatRow(
                    chat = chat,
                    onClick = { onOpenChat(chat.chatId) },
                    trailing = if (info.canEditChats) {
                        {
                            IconButton(onClick = { onRemoveChat(chat) }, enabled = !busy, shapes = IconButtonDefaults.shapes()) {
                                Icon(
                                    painterResource(Res.drawable.link_off_24dp),
                                    contentDescription = stringResource(Res.string.community_remove_chat),
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
            }
            // Člen bez práva chaty měnit chat jen navrhne — správci dostanou žádost.
            if (info.isMember) {
                ListItem(
                    leadingContent = { Icon(painterResource(Res.drawable.add_24dp), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = !busy, onClick = onAddChat),
                ) { Text(stringResource(if (info.addsChatsDirectly) Res.string.community_add_chat else Res.string.community_propose_chat)) }
            }
        }
        if (info.canEditChats && requestCount > 0) {
            GroupedColumn {
                ListItem(
                    trailingContent = {
                        Badge { Text(requestCount.toString(), style = MaterialTheme.typography.labelSmall.tabularNumbers()) }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onOpenRequests),
                ) { Text(stringResource(Res.string.community_requests)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        GroupTitle(stringResource(Res.string.community_notifications))
        GroupedColumn {
            SwitchListItem(stringResource(Res.string.community_mute), checked = muted, onCheckedChange = onMutedChange)
        }
        if (info.canBanMembers) {
            Spacer(Modifier.height(8.dp))
            GroupTitle(stringResource(Res.string.community_members))
            GroupedColumn {
                SwitchListItem(
                    headline = stringResource(Res.string.community_members_add_chats),
                    checked = info.membersCanEditChats,
                    supporting = stringResource(Res.string.community_members_add_chats_hint),
                    onCheckedChange = onMembersCanEditChange,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        GroupTitle(stringResource(Res.string.community_chat_list))
        GroupedColumn {
            SwitchListItem(
                headline = stringResource(Res.string.community_collapse),
                checked = info.areChatsCollapsed,
                supporting = stringResource(Res.string.community_collapse_hint),
                onCheckedChange = onCollapsedChange,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CommunityHeader(info: CommunityInfo, chatCount: Int) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(chatId = info.id, title = info.name, avatarFileId = info.photoFileId, size = HEADER_AVATAR_SIZE)
        Text(
            info.name,
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
        val role = when (info.role) {
            CommunityRole.Creator -> stringResource(Res.string.community_role_creator)
            CommunityRole.Administrator -> stringResource(Res.string.community_role_administrator)
            else -> stringResource(Res.string.community_role_member)
        }
        Text(
            pluralStringResource(Res.plurals.community_chat_count, chatCount, chatCount) + " · " + role,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CommunityChatRow(
    chat: CommunityChatItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val hidden = stringResource(Res.string.community_hidden_chat)
    ListItem(
        supportingContent = (supporting ?: hidden.takeIf { chat.isHidden })?.let { { Text(it) } },
        leadingContent = {
            Avatar(
                chatId = chat.chatId,
                title = chat.title,
                avatarFileId = chat.photoFileId,
                size = ROW_AVATAR_SIZE,
                shape = chat.kind.avatarShape(),
            )
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    ) { Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Výběr chatu k přidání; `chats == null` = načítá se. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatsSheet(
    title: String,
    chats: List<CommunityChatItem>?,
    empty: String,
    /** Nabídnout „Jen pro správce" (skrytý chat, `addCommunityChat.is_hidden`). */
    offerHidden: Boolean,
    onPick: (chatId: Long, hidden: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var hidden by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberRestoringScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetTitle(title)
            if (offerHidden && !chats.isNullOrEmpty()) {
                GroupedColumn {
                    SwitchListItem(
                        headline = stringResource(Res.string.community_add_hidden),
                        checked = hidden,
                        supporting = stringResource(Res.string.community_add_hidden_hint),
                        onCheckedChange = { hidden = it },
                    )
                }
            }
            when {
                chats == null -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                chats.isEmpty() -> GroupEmptyRow(empty)
                else -> GroupedColumn {
                    chats.forEach { chat -> CommunityChatRow(chat = chat, onClick = { onPick(chat.chatId, hidden && offerHidden) }) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequestsSheet(
    requests: List<CommunityChatRequest>?,
    onProcess: (chatId: Long, approve: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberRestoringScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetTitle(stringResource(Res.string.community_requests))
            when {
                requests == null -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                requests.isEmpty() -> GroupEmptyRow(stringResource(Res.string.community_requests_empty))
                else -> GroupedColumn {
                    requests.forEach { request ->
                        CommunityChatRow(
                            chat = request.chat,
                            onClick = {},
                            supporting = request.senderName.takeIf { it.isNotBlank() }
                                ?.let { stringResource(Res.string.community_request_from, it) },
                            trailing = {
                                Row {
                                    IconButton(onClick = { onProcess(request.chat.chatId, false) }, shapes = IconButtonDefaults.shapes()) {
                                        Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.community_request_decline))
                                    }
                                    IconButton(onClick = { onProcess(request.chat.chatId, true) }, shapes = IconButtonDefaults.shapes()) {
                                        Icon(painterResource(Res.drawable.check_24dp), contentDescription = stringResource(Res.string.community_request_approve))
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Název komunity: přejmenování i založení z profilu skupiny. */
@Composable
internal fun CommunityNameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    icon: org.jetbrains.compose.resources.DrawableResource,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    ConfirmDialog(
        title = title,
        text = text,
        confirmLabel = confirmLabel,
        icon = icon,
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onConfirm(name.trim()) },
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(MAX_NAME_LENGTH) },
            label = { Text(stringResource(Res.string.community_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val HEADER_AVATAR_SIZE = 96.dp
private val ROW_AVATAR_SIZE = 40.dp

/** Strop délky názvu jako u názvu skupiny; přesný limit komunity TDLib nedokumentuje. */
private const val MAX_NAME_LENGTH = 128
