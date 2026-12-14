package eu.tintera.plume.features.profile

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import eu.tintera.plume.core.telegram.OwnBotCommand
import eu.tintera.plume.core.ui.GroupEmptyRow
import eu.tintera.plume.resources.bot_edit_commands_edit
import eu.tintera.plume.resources.bot_edit_commands_edit_help
import eu.tintera.plume.resources.bot_edit_commands_edit_hint
import eu.tintera.plume.resources.bot_edit_commands_empty
import eu.tintera.plume.resources.bot_edit_commands_title
import eu.tintera.plume.resources.open_in_new_24dp
import org.jetbrains.compose.resources.painterResource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.EditablePhoto
import eu.tintera.plume.core.ui.PhotoCropOverlay
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.resources.bot_edit_delete_photo_body
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.edit_chat_delete_photo
import eu.tintera.plume.resources.edit_profile_delete_photo_confirm
import eu.tintera.plume.ui.components.avatarShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import eu.tintera.plume.core.telegram.OwnBotSetting
import eu.tintera.plume.core.telegram.OwnBotSettings
import eu.tintera.plume.core.ui.FormColumn
import eu.tintera.plume.core.ui.FormTextField
import eu.tintera.plume.core.ui.SaveActionButton
import eu.tintera.plume.core.ui.SnackbarMessage
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.core.ui.TitledGroup
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bot_edit_about
import eu.tintera.plume.resources.bot_edit_about_help
import eu.tintera.plume.resources.bot_edit_business
import eu.tintera.plume.resources.bot_edit_business_help
import eu.tintera.plume.resources.bot_edit_description
import eu.tintera.plume.resources.bot_edit_description_help
import eu.tintera.plume.resources.bot_edit_groups
import eu.tintera.plume.resources.bot_edit_guard
import eu.tintera.plume.resources.bot_edit_guard_help
import eu.tintera.plume.resources.bot_edit_guest
import eu.tintera.plume.resources.bot_edit_guest_help
import eu.tintera.plume.resources.bot_edit_inline
import eu.tintera.plume.resources.bot_edit_inline_help
import eu.tintera.plume.resources.bot_edit_inline_location
import eu.tintera.plume.resources.bot_edit_inline_placeholder
import eu.tintera.plume.resources.bot_edit_inline_placeholder_help
import eu.tintera.plume.resources.bot_edit_inline_title
import eu.tintera.plume.resources.bot_edit_join_groups
import eu.tintera.plume.resources.bot_edit_manage_bots
import eu.tintera.plume.resources.bot_edit_manage_bots_help
import eu.tintera.plume.resources.bot_edit_more
import eu.tintera.plume.resources.bot_edit_name
import eu.tintera.plume.resources.bot_edit_read_all
import eu.tintera.plume.resources.bot_edit_read_all_help
import eu.tintera.plume.resources.bot_edit_title
import eu.tintera.plume.resources.bot_edit_topic_sidebar
import eu.tintera.plume.resources.bot_edit_topics
import eu.tintera.plume.resources.bot_edit_topics_title
import eu.tintera.plume.resources.bot_edit_users_create_topics
import eu.tintera.plume.resources.edit_chat_name_required
import eu.tintera.plume.resources.edit_profile_save
import org.jetbrains.compose.resources.stringResource

/**
 * Úprava vlastního bota — to, co dřív šlo jen přes BotFathera: jméno, krátký popis, popis
 * a nastavení (`setBotSettings`, TDLib 1.8.71). Texty jdou tlačítkem Uložit, přepínače hned.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotEditScreen(
    viewModel: BotEditViewModel,
    onBack: () -> Unit,
    /** Odkaz na úpravu v BotFatherovi (příkazy); otevře ho shell jako odkaz na Telegram. */
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(viewModel.saved) { if (viewModel.saved) currentOnBack() }
    SnackbarMessage(viewModel.notice, snackbarHostState) { viewModel.noticeShown() }

    // Ořez fotky leží přes celou obrazovku, nad Scaffoldem (jako v úpravě skupiny).
    Box(modifier.fillMaxSize()) {
    ProfileSubpageScaffold(
        title = stringResource(Res.string.bot_edit_title),
        subtitle = null,
        onBack = onBack,
        actions = {
            SaveActionButton(onClick = viewModel::save, enabled = viewModel.canSave, busy = viewModel.saving) {
                Text(stringResource(Res.string.edit_profile_save))
            }
        },
        snackbarHostState = snackbarHostState,
    ) { padding ->
        val settings = viewModel.settings
        if (settings == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (!viewModel.loadFailed) LoadingIndicator()
            }
            return@ProfileSubpageScaffold
        }
        FormColumn(padding, horizontalAlignment = Alignment.CenterHorizontally) {
            BotPhoto(viewModel)
            BotTexts(viewModel)
            BotPreviewsEditor(viewModel)
            BotCommands(viewModel.commands, viewModel.editCommandsDirect) { onOpenLink(viewModel.editCommandsUrl) }
            BotSettingGroups(settings, viewModel)
        }
    }
    PhotoCropOverlay(viewModel.photoCrop, onConfirm = viewModel::cropPhoto)
    }
}

/**
 * Fotka bota: výběr s ořezem na čtverec, fotka z emoji a odebrání s potvrzením — tytéž cesty
 * jako fotka skupiny ([EditablePhoto]). Novou fotku přinese `updateUser` sám.
 */
@Composable
private fun BotPhoto(viewModel: BotEditViewModel) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showEmoji by rememberSaveable { mutableStateOf(false) }
    val picker = rememberAttachmentPicker(onPicked = viewModel::pickPhoto, onError = viewModel::reportError)
    val photo = viewModel.photo
    EditablePhoto(
        busy = viewModel.photoBusy,
        avatarSize = AVATAR_SIZE,
        onPick = picker::pickMedia,
        onEmoji = { showEmoji = true },
        onDelete = if (photo != null) ({ confirmDelete = true }) else null,
        deleteLabel = stringResource(Res.string.edit_chat_delete_photo),
    ) {
        Avatar(
            chatId = viewModel.botUserId,
            title = viewModel.name,
            avatarFileId = photo?.fileId,
            size = AVATAR_SIZE,
            shape = ChatKind.Private.avatarShape(),
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(Res.string.edit_chat_delete_photo),
            text = stringResource(Res.string.bot_edit_delete_photo_body),
            confirmLabel = stringResource(Res.string.edit_profile_delete_photo_confirm),
            onConfirm = {
                confirmDelete = false
                viewModel.deletePhoto()
            },
            onDismiss = { confirmDelete = false },
            icon = Res.drawable.delete_24dp,
            destructive = true,
        )
    }
    if (showEmoji) {
        EmojiPhotoSheet(
            forChat = true,
            previewShape = ChatKind.Private.avatarShape(),
            onSet = { file ->
                showEmoji = false
                viewModel.setEmojiPhoto(file)
            },
            onDismiss = { showEmoji = false },
        )
    }
}

@Composable
private fun BotTexts(viewModel: BotEditViewModel) {
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    FormTextField(
        value = viewModel.name,
        onValueChange = { viewModel.name = it.take(NAME_MAX_LENGTH) },
        label = { Text(stringResource(Res.string.bot_edit_name)) },
        singleLine = true,
        isError = viewModel.name.isBlank(),
        supportingText = if (viewModel.name.isBlank()) ({ Text(stringResource(Res.string.edit_chat_name_required)) }) else null,
        keyboardOptions = sentences,
        modifier = Modifier.fillMaxWidth(),
    )
    FormTextField(
        value = viewModel.about,
        onValueChange = { viewModel.about = it.take(ABOUT_MAX_LENGTH) },
        label = { Text(stringResource(Res.string.bot_edit_about)) },
        minLines = 2,
        supportingText = { Text(stringResource(Res.string.bot_edit_about_help)) },
        keyboardOptions = sentences,
        modifier = Modifier.fillMaxWidth(),
    )
    FormTextField(
        value = viewModel.description,
        onValueChange = { viewModel.description = it.take(DESCRIPTION_MAX_LENGTH) },
        label = { Text(stringResource(Res.string.bot_edit_description)) },
        minLines = 3,
        supportingText = { Text(stringResource(Res.string.bot_edit_description_help)) },
        keyboardOptions = sentences,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Příkazy bota jen ke čtení a cesta do BotFathera: `setCommands` smí volat jen bot sám, vlastník
 * z aplikace ne. Server k tomu dává odkaz (`editCommandsLink`), oficiální klienti jdou stejně.
 */
@Composable
private fun BotCommands(commands: List<OwnBotCommand>, direct: Boolean, onEdit: () -> Unit) {
    TitledGroup(Res.string.bot_edit_commands_title) {
        if (commands.isEmpty()) {
            GroupEmptyRow(stringResource(Res.string.bot_edit_commands_empty))
        }
        commands.forEach { command ->
            ListItem(
                headlineContent = { Text(command.text) },
                supportingContent = command.description.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
        // Bez odkazu od serveru jen chat s BotFatherem — nápověda pak řekne, kterým příkazem.
        ListItem(
            headlineContent = { Text(stringResource(Res.string.bot_edit_commands_edit)) },
            supportingContent = {
                Text(stringResource(if (direct) Res.string.bot_edit_commands_edit_help else Res.string.bot_edit_commands_edit_hint))
            },
            leadingContent = { Icon(painterResource(Res.drawable.open_in_new_24dp), contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onEdit),
        )
    }
}

/** Přepínače po skupinách; závislé volby (poloha u inline, zakládání témat) až když je hlavní zapnutá. */
@Composable
private fun BotSettingGroups(settings: OwnBotSettings, viewModel: BotEditViewModel) {
    val toggle = viewModel::toggle
    TitledGroup(Res.string.bot_edit_groups) {
        SwitchListItem(stringResource(Res.string.bot_edit_join_groups), settings.canJoinGroups) { toggle(OwnBotSetting.JoinGroups(it)) }
        SwitchListItem(
            stringResource(Res.string.bot_edit_read_all),
            settings.canReadAllGroupMessages,
            supporting = stringResource(Res.string.bot_edit_read_all_help),
        ) { toggle(OwnBotSetting.ReadAllGroupMessages(it)) }
        SwitchListItem(
            stringResource(Res.string.bot_edit_guard),
            settings.isGuard,
            supporting = stringResource(Res.string.bot_edit_guard_help),
        ) { toggle(OwnBotSetting.Guard(it)) }
    }
    TitledGroup(Res.string.bot_edit_inline_title) {
        SwitchListItem(
            stringResource(Res.string.bot_edit_inline),
            settings.isInline,
            supporting = stringResource(Res.string.bot_edit_inline_help),
        ) { toggle(OwnBotSetting.Inline(it)) }
        if (settings.isInline) {
            SwitchListItem(stringResource(Res.string.bot_edit_inline_location), settings.needLocation) { toggle(OwnBotSetting.NeedLocation(it)) }
        }
        SwitchListItem(
            stringResource(Res.string.bot_edit_guest),
            settings.supportsGuestQueries,
            supporting = stringResource(Res.string.bot_edit_guest_help),
        ) { toggle(OwnBotSetting.GuestQueries(it)) }
    }
    if (settings.isInline) {
        FormTextField(
            value = viewModel.placeholder,
            onValueChange = { viewModel.placeholder = it.take(PLACEHOLDER_MAX_LENGTH) },
            label = { Text(stringResource(Res.string.bot_edit_inline_placeholder)) },
            singleLine = true,
            supportingText = { Text(stringResource(Res.string.bot_edit_inline_placeholder_help)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    TitledGroup(Res.string.bot_edit_topics_title) {
        SwitchListItem(stringResource(Res.string.bot_edit_topics), settings.hasTopics) { toggle(OwnBotSetting.Topics(it)) }
        if (settings.hasTopics) {
            SwitchListItem(stringResource(Res.string.bot_edit_users_create_topics), settings.allowsUsersToCreateTopics) {
                toggle(OwnBotSetting.UsersCreateTopics(it))
            }
            SwitchListItem(stringResource(Res.string.bot_edit_topic_sidebar), settings.hasTopicSidebar) { toggle(OwnBotSetting.TopicSidebar(it)) }
        }
    }
    TitledGroup(Res.string.bot_edit_more) {
        SwitchListItem(
            stringResource(Res.string.bot_edit_business),
            settings.canConnectToBusiness,
            supporting = stringResource(Res.string.bot_edit_business_help),
        ) { toggle(OwnBotSetting.ConnectToBusiness(it)) }
        SwitchListItem(
            stringResource(Res.string.bot_edit_manage_bots),
            settings.canManageBots,
            supporting = stringResource(Res.string.bot_edit_manage_bots_help),
        ) { toggle(OwnBotSetting.ManageBots(it)) }
    }
}

private val AVATAR_SIZE = 112.dp

/** Limity BotFathera: jméno 64, krátký popis 120, popis 512 znaků. */
private const val NAME_MAX_LENGTH = 64
private const val ABOUT_MAX_LENGTH = 120
private const val DESCRIPTION_MAX_LENGTH = 512
private const val PLACEHOLDER_MAX_LENGTH = 64
