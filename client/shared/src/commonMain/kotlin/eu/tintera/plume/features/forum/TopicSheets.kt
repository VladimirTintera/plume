package eu.tintera.plume.features.forum

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ForumTopic
import eu.tintera.plume.features.profile.ChatNotificationSheet
import eu.tintera.plume.features.profile.ChatSoundHost
import eu.tintera.plume.features.profile.chatSoundLabel
import eu.tintera.plume.features.profile.rememberChatSounds

/**
 * Správa témat nad seznamem i nad panelem po straně: nabídka nad tématem, upozornění a zvuk,
 * smazání s potvrzením a formulář tématu (založení i úprava). Data a akce dává
 * [ForumTopicsViewModel]; co je otevřené, drží volající ([actionsFor]) a tahle funkce
 * (potvrzení smazání, výběr zvuku) — sheet je stav obrazovky, ne ViewModelu.
 *
 * [onReorder] `null` = přeskládání připnutých se nenabízí (panel ho neumí, je to režim seznamu).
 * [onDeleted] dostane smazané téma — panel podle něj zruší výběr, když zmizelo vybrané.
 */
@Composable
internal fun TopicSheets(
    viewModel: ForumTopicsViewModel,
    state: ForumTopicsState,
    actionsFor: ForumTopic?,
    onDismissActions: () -> Unit,
    onReorder: (() -> Unit)?,
    snackbarHostState: SnackbarHostState,
    onDeleted: (ForumTopic) -> Unit = {},
) {
    var deleteTarget by remember { mutableStateOf<ForumTopic?>(null) }
    actionsFor?.let { topic ->
        TopicActionsSheet(
            topic = topic,
            rights = state.rights,
            onDismiss = onDismissActions,
            onPin = { viewModel.setPinned(topic, it) },
            onMute = { viewModel.setMuted(topic, it) },
            onNotifications = { viewModel.openNotifications(topic) },
            onReorder = onReorder,
            onCopyLink = { viewModel.copyLink(topic) },
            onEdit = { viewModel.openEdit(topic) },
            onClose = { viewModel.setClosed(topic, it) },
            onHideGeneral = { viewModel.setGeneralHidden(true) },
            onDelete = { deleteTarget = topic },
        )
    }
    // Zvuk tématu: tentýž výběr jako u chatu v profilu. Téma, kterému se vybírá, si drží
    // obrazovka — sheet upozornění se při výběru zvuku zavře (dva sheety přes sebe ne).
    val sounds = rememberChatSounds(viewModel.chatId)
    val tones by sounds.tones.collectAsStateWithLifecycle()
    var soundFor by remember { mutableStateOf<ForumTopic?>(null) }
    state.notificationsFor?.let { topic ->
        state.topicNotifications?.let { prefs ->
            ChatNotificationSheet(
                prefs = prefs,
                title = topic.name,
                // Kanál konverzace je jeden na CHAT: notifikace všech témat skupiny jdou jím.
                supportsConversationSettings = false,
                onMute = viewModel::muteTopic,
                onUnmute = viewModel::unmuteTopic,
                onOption = viewModel::setTopicOption,
                onOpenConversationSettings = {},
                onReset = viewModel::resetTopicNotifications,
                onDismiss = viewModel::closeNotifications,
                soundLabel = chatSoundLabel(prefs, tones),
                onPickSound = {
                    soundFor = topic
                    viewModel.closeNotifications()
                },
            )
        }
    }
    soundFor?.let { topic ->
        val prefs by remember(topic.id) { viewModel.topicSettings(topic.id) }.collectAsStateWithLifecycle(null)
        ChatSoundHost(
            viewModel = sounds,
            chatId = viewModel.chatId,
            prefs = prefs,
            topicId = topic.id,
            open = true,
            onClose = { soundFor = null },
            snackbarHostState = snackbarHostState,
        )
    }
    deleteTarget?.let { topic ->
        DeleteTopicDialog(
            topic = topic,
            onConfirm = {
                deleteTarget = null
                viewModel.delete(topic)
                onDeleted(topic)
            },
            onDismiss = { deleteTarget = null },
            inBotChat = state.rights.inBotChat,
        )
    }
    state.editor?.let { editor ->
        TopicEditorSheet(
            editor = editor,
            icons = state.topicIcons,
            busy = state.busy,
            onChange = viewModel::updateEditor,
            onSave = viewModel::saveEditor,
            onDismiss = viewModel::closeEditor,
        )
    }
}
