package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.SnackbarMessage
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.platform.chatWindowsSupported
import eu.tintera.plume.core.platform.openChatWindow
import eu.tintera.plume.features.conversation.ClearHistorySheet
import eu.tintera.plume.core.ui.UNDO_COUNTDOWN_MS
import eu.tintera.plume.core.ui.showCountdownSnackbar
import eu.tintera.plume.resources.chats_deleted
import eu.tintera.plume.resources.chats_left
import eu.tintera.plume.resources.chats_deleted_many
import eu.tintera.plume.resources.chats_left_many
import eu.tintera.plume.core.telegram.canBeArchived
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.core.ui.resolveNow
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.core.telegram.isPrivate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.features.report.ReportHost
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.resources.Res
import eu.tintera.plume.features.chatlabels.ChatLabelsSheet
import eu.tintera.plume.resources.chats_archived
import eu.tintera.plume.resources.chats_archived_many
import eu.tintera.plume.resources.chats_unarchived_many
import eu.tintera.plume.resources.chats_undo
import eu.tintera.plume.resources.chats_blocked
import eu.tintera.plume.resources.chats_unblocked
import eu.tintera.plume.resources.chats_unarchived
import kotlinx.coroutines.launch

/**
 * Nabídka akcí po dlouhém stisku, průvodce nahlášením a snackbary (chyba, „Vrátit" po archivaci).
 * Společné pro hlavní seznam i archiv — liší se jen tím, co archivace znamená, a to ví chat sám
 * ([ChatSummary.folder]).
 */
@Composable
internal fun ChatActionsHost(
    viewModel: ChatsViewModel,
    sheets: ChatSheets,
    snackbarHostState: SnackbarHostState,
    onArchived: ((ArchiveChange) -> Unit)? = null,
    /** Nabídka nad chatem od provozovatele proxy vede do nastavení proxy (jen hlavní seznam). */
    onOpenProxySettings: () -> Unit = {},
) {
    val actions by viewModel.actions.collectAsStateWithLifecycle()
    val savedMessagesChatId by viewModel.savedMessagesChatId.collectAsStateWithLifecycle()
    val chatFolders by viewModel.chatFolders.collectAsStateWithLifecycle()
    // Průvodce nahlášením žije ve ViewModelu, takže se s odchodem seznamu ruší ručně; ostatní
    // sheety jsou v [sheets] a zaniknou samy (viz [ChatSheets]). Host má hlavní seznam, archiv
    // i každý účet společného seznamu, takže tady to platí pro všechny.
    DisposableEffect(viewModel) { onDispose { viewModel.cancelReportOnLeave() } }
    // Snackbar s „Vrátit" běží mimo efekt: ten se nulováním události restartuje a zrušil by ho
    // (stejná past jako „Vrátit" u odepnuté zprávy v konverzaci).
    val snackbarScope = rememberCoroutineScope()

    // Bez tohohle by neúspěšná akce (typicky překročený limit připnutých chatů) zmizela beze stopy
    // a vypadalo by to, že se nic nestalo.
    LaunchedEffect(actions.error) {
        val message = actions.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.resolveNow())
        viewModel.dismissError()
    }

    SnackbarMessage(actions.notice, snackbarHostState) { viewModel.dismissNotice() }

    LaunchedEffect(actions.archived) {
        val change = actions.archived ?: return@LaunchedEffect
        viewModel.consumeArchived()
        onArchived?.invoke(change)
        snackbarScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = when {
                    change.chatIds.size > 1 -> getPluralString(
                        if (change.archived) Res.plurals.chats_archived_many else Res.plurals.chats_unarchived_many,
                        change.chatIds.size,
                        change.chatIds.size,
                    )
                    change.archived -> getString(Res.string.chats_archived)
                    else -> getString(Res.string.chats_unarchived)
                },
                actionLabel = getString(Res.string.chats_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoArchive(change)
        }
    }

    /*
     * Zablokování v seznamu nic vidět nezmění (chat zůstává), takže je snackbar jediné potvrzení,
     * že se něco stalo — a zároveň nahrazuje potvrzovací dialog před vratnou akcí. Běží mimo efekt
     * ze stejného důvodu jako u archivace.
     */
    LaunchedEffect(actions.blocked) {
        val change = actions.blocked ?: return@LaunchedEffect
        viewModel.consumeBlocked()
        snackbarScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = getString(if (change.blocked) Res.string.chats_blocked else Res.string.chats_unblocked),
                actionLabel = getString(Res.string.chats_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoBlock(change)
        }
    }

    /*
     * Smazání a opuštění s „Vrátit": chat už ze seznamu zmizel, smazání čeká na konec lhůty
     * (`PendingChatDeletes`). Běží mimo efekt ze stejného důvodu jako u archivace.
     */
    LaunchedEffect(actions.deleted) {
        val change = actions.deleted ?: return@LaunchedEffect
        viewModel.consumeDeleted()
        snackbarScope.launch {
            val count = change.chatIds.size
            // Předchozí snackbar pryč: odpočet se rozběhne, až je tenhle vidět, a ve frontě za
            // jiným by smazání doběhlo dřív, než by se „Vrátit" vůbec ukázalo.
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showCountdownSnackbar(
                message = when {
                    count > 1 -> getPluralString(
                        if (change.left) Res.plurals.chats_left_many else Res.plurals.chats_deleted_many,
                        count,
                        count,
                    )
                    change.left -> getString(Res.string.chats_left)
                    else -> getString(Res.string.chats_deleted)
                },
                actionLabel = getString(Res.string.chats_undo),
                durationMs = UNDO_COUNTDOWN_MS,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(change)
        }
    }

    val listState by viewModel.state.collectAsStateWithLifecycle()
    val chats = (listState as? ChatListState.Ready)?.chats.orEmpty()

    val snoozeState by viewModel.snoozeState.collectAsStateWithLifecycle()
    // Doby odložení po tahu chatem.
    sheets.snooze?.let { chat ->
        SnoozeSheet(
            chat = chat,
            onSnooze = { option ->
                sheets.snooze = null
                viewModel.snooze(chat, option)
            },
            onDismiss = { sheets.snooze = null },
        )
    }
    // Nabídka jedná za účet, ve kterém se skládá (ve společném seznamu účet řádku).
    val actionsSlot = LocalAccount.current.slot
    sheets.actions?.let { chat ->
        // Co nabídnout, se dočítá až teď; položka se ukáže, až odpověď dorazí.
        LaunchedEffect(chat.id) { viewModel.loadActionDetails(chat) }
        val details = viewModel.actionDetails.collectAsStateWithLifecycle().value?.takeIf { it.chatId == chat.id }
        val folderChoices = remember(details?.folders, chatFolders) {
            folderChoices(chatFolders, details?.folders)
        }
        // Akce nabídku zavře hned po ťuknutí; výsledek (chyba, „Vrátit") dorazí snackbarem.
        val close = { sheets.actions = null }
        ChatActionsSheet(
            chat = chat,
            spam = SpamControls(
                offer = details?.spam,
                onSetBlocked = { blocked -> close(); viewModel.setBlocked(chat, blocked) },
                onReport = { close(); viewModel.report(chat) },
            ),
            onOpenProxySettings = onOpenProxySettings,
            onTogglePinned = { close(); viewModel.togglePinned(chat) },
            onReorderPinned = if (canReorderPinned(chats)) {
                { close(); viewModel.startReorder() }
            } else null,
            onSelect = { close(); viewModel.startSelection(chat) },
            quiet = QuietActions(
                onMute = { duration -> close(); viewModel.mute(chat, duration) },
                onUnmute = { close(); viewModel.unmute(chat) },
                snoozedUntil = snoozeState.sleeping[chat.id],
                onSnooze = if (viewModel.canSnooze) {
                    { option -> close(); viewModel.snooze(chat, option) }
                } else null,
                onUnsnooze = { close(); viewModel.unsnooze(chat) },
            ),
            onToggleUnread = { close(); viewModel.toggleUnread(chat) },
            // Uložené zprávy a chat Telegramu archivovat nejdou — TDLib by to odmítl (`canBeArchived`).
            onToggleArchived = if (!chat.isArchived && !chat.canBeArchived(savedMessagesChatId)) null else {
                { close(); viewModel.toggleArchived(chat) }
            },
            folders = folderChoices,
            // Do složek se přidává často do víc po sobě, takže nabídka zůstává otevřená.
            onToggleFolder = { id -> viewModel.toggleFolder(chat, id) },
            onLabels = {
                close()
                sheets.labels = chat
            },
            onAddToHomeScreen = if (viewModel.canAddToHomeScreen) {
                { close(); viewModel.addToHomeScreen(chat) }
            } else null,
            onOpenInWindow = if (chatWindowsSupported) {
                { close(); openChatWindow(actionsSlot, chat.id) }
            } else null,
            onClearHistory = details?.clearHistory?.let { rights ->
                {
                    close()
                    sheets.clearHistory = ClearHistoryTarget(chat, rights)
                }
            },
            onDelete = { cleanup -> close(); viewModel.delete(chat, cleanup) },
            onDismiss = close,
        )
    }
    sheets.labels?.let { chat -> ChatLabelsSheet(chatId = chat.id, onDismiss = { sheets.labels = null }) }
    // Tentýž sheet jako ⋮ v konverzaci — dvě podoby téhož kroku by se rozešly.
    sheets.clearHistory?.let { target ->
        ClearHistorySheet(
            rights = target.rights,
            peerName = chatTitle(target.chat.id, target.chat.title).takeIf { target.chat.isPrivate },
            onConfirm = { from, to, forAll ->
                sheets.clearHistory = null
                viewModel.clearHistory(target.chat, from, to, forAll)
            },
            onDismiss = { sheets.clearHistory = null },
        )
    }

    ReportHost(viewModel.reportFlow, snackbarHostState)
}
