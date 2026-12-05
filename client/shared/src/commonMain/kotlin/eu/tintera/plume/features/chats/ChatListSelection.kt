package eu.tintera.plume.features.chats

import co.touchlab.kermit.Logger
import androidx.lifecycle.ViewModel
import eu.tintera.plume.core.telegram.ChatFolderRepository
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope

/**
 * Výběr víc chatů v seznamu a hromadné akce nad ním: archivace, ztlumení, přečtení, připnutí,
 * přidání do složky a smazání.
 *
 * Část [ChatsViewModel] — ten na ni deleguje.
 */
internal class ChatListSelection(
    private val scope: CoroutineScope,
    private val state: StateFlow<ChatListState>,
    private val repository: ChatRepository,
    private val folderRepository: ChatFolderRepository?,
    private val pendingDeletes: PendingChatDeletes?,
    private val chatActions: MutableStateFlow<ChatActionsState>,
    private val readChatEverywhere: suspend (Long) -> Result<Unit>,
    /** Odloží smazání s „Vrátit"; `false` = odložit nejde a maže se hned. */
    private val scheduleDelete: (List<ChatSummary>) -> Boolean,
    private val reportFailure: (Throwable) -> Unit,
    private val logger: Logger,
) {
    private val _selection = MutableStateFlow<ChatSelection?>(null)

    /** Výběr víc chatů; `null` = seznam jako obvykle. */
    val selection: StateFlow<ChatSelection?> = _selection.asStateFlow()

    /** Co lišta výběru nabídne; `null` mimo výběr. */
    val selectionActions: StateFlow<ChatSelectionActions?> =
        combine(_selection, state, repository.savedMessagesChatId, repository.chatFolders) { selection, state, savedId, folders ->
            selection ?: return@combine null
            // Do složky jen tam, kde složky jdou upravovat (`folderRepository`).
            chatSelectionActions(selectedChats(selection, state), savedId, folders.folders.takeIf { folderRepository != null }.orEmpty())
        }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Jsou vybrané všechny chaty, které seznam ukazuje? Pak „Vybrat vše" zšedne. */
    val allSelected: StateFlow<Boolean> = combine(_selection, state) { selection, state ->
        val chats = (state as? ChatListState.Ready)?.chats ?: return@combine true
        selection?.hasAll(chats) ?: false
    }.stateIn(scope, SharingStarted.Eagerly, false)

    /** Co lišta a hlavička výběru volají — jedna instance na ViewModel (viz [ChatSelectionCallbacks]). */
    internal val selectionCallbacks = ChatSelectionCallbacks(
        onArchive = ::archiveSelected,
        onPin = ::pinSelected,
        onMute = ::muteSelected,
        onRead = ::readSelected,
        onAddToFolder = ::addSelectedToFolder,
        onDelete = ::deleteSelected,
    )

    init {
        // Chat, který ze seznamu odešel (archivace jinde, opuštěná skupina), z výběru vypadne;
        // poslední odchozí výběr ukončí.
        scope.launch {
            state.collect { current ->
                val chats = (current as? ChatListState.Ready)?.chats ?: return@collect
                _selection.update { it?.within(chats) }
            }
        }
    }

    /** „Vybrat" z nabídky nad chatem: zavře nabídku a začne výběr tímhle chatem. */
    fun startSelection(chat: ChatSummary) {
        chatActions.value = ChatActionsState()
        if (chat.isSelectable()) _selection.value = ChatSelection(setOf(chat.id))
    }

    fun toggleSelected(chat: ChatSummary) {
        if (!chat.isSelectable()) return
        _selection.update { it?.toggled(chat.id) }
    }

    fun closeSelection() {
        _selection.value = null
    }

    fun archiveSelected() {
        val (actions, selected) = selectionNow() ?: return
        if (!actions.canArchive) return
        runOnSelection(actions.archiveTargets(selected), onDone = { done ->
            chatActions.update { it.copy(archived = ArchiveChange(done, actions.archive)) }
        }) { repository.setArchived(it.id, actions.archive) }
    }

    /** Ztlumení z výběru je natrvalo, jako „Ztlumit" bez doby; zrušit jde stejnou lištou. */
    fun muteSelected() {
        val (actions, selected) = selectionNow() ?: return
        runOnSelection(actions.muteTargets(selected)) { repository.setMuted(it.id, actions.mute) }
    }

    fun readSelected() {
        val (actions, selected) = selectionNow() ?: return
        runOnSelection(actions.readTargets(selected)) {
            if (actions.read) readChatEverywhere(it.id) else repository.setMarkedAsUnread(it.id, true)
        }
    }

    /**
     * Připnutí z výběru, přepínač podle všech vybraných jako ostatní akce. Strop připnutých hlídá
     * server: chat nad strop selže s vlastní hláškou (`userMessage`) a ty před ním zůstanou připnuté.
     */
    fun pinSelected() {
        val (actions, selected) = selectionNow() ?: return
        runOnSelection(actions.pinTargets(selected)) { repository.setPinned(it.id, it.folder, actions.pin) }
    }

    /**
     * Přidá vybrané do složky. Chat, který tam už je, TDLib přijme bez chyby; chat, který do
     * složky nejde (strop chatů ve složce), selže a ohlásí se.
     */
    fun addSelectedToFolder(folderId: Int) {
        val repo = folderRepository ?: return
        val (_, selected) = selectionNow() ?: return
        runOnSelection(selected) { repo.addChat(folderId, it.id) }
    }

    /**
     * Smaže soukromé chaty a opustí skupiny a kanály ve výběru — tatáž operace jako „Smazat" /
     * „Opustit" u jednoho chatu ([ChatRepository.deleteOrLeave]), potvrzená dialogem lišty.
     * Uložené zprávy ve výběru akci zakážou ([ChatSelectionActions.canDelete]).
     */
    fun deleteSelected() {
        val (actions, selected) = selectionNow() ?: return
        if (!actions.canDelete) return
        if (selected.isNotEmpty() && pendingDeletes != null) {
            _selection.value = null
            scheduleDelete(selected)
            return
        }
        runOnSelection(selected) { repository.deleteOrLeave(it.id) }
    }

    /** „Vybrat vše" v hlavičce výběru: všechny načtené chaty seznamu, které jde vybrat. */
    fun selectAll() {
        val chats = (state.value as? ChatListState.Ready)?.chats ?: return
        _selection.update { it?.withAll(chats) }
    }

    private fun selectionNow(): Pair<ChatSelectionActions, List<ChatSummary>>? {
        val selection = _selection.value ?: return null
        val selected = selectedChats(selection, state.value)
        return chatSelectionActions(selected, repository.savedMessagesChatId.value) to selected
    }

    private fun selectedChats(selection: ChatSelection, state: ChatListState): List<ChatSummary> =
        (state as? ChatListState.Ready)?.chats?.filter { it.id in selection.ids }.orEmpty()

    /**
     * Akce nad celým výběrem: výběr se ukončí hned (jako po akci v Gmailu), chaty jdou postupně
     * a selhání jednoho ostatní nezastaví — co prošlo, prošlo, a chyba se ohlásí na konci.
     * Stav se lokálně nepřepisuje, stejně jako u [run].
     */
    private fun runOnSelection(
        targets: List<ChatSummary>,
        onDone: (List<Long>) -> Unit = {},
        action: suspend (ChatSummary) -> Result<Unit>,
    ) {
        _selection.value = null
        chatActions.value = ChatActionsState()
        if (targets.isEmpty()) return
        scope.launch {
            var failure: Throwable? = null
            val done = targets.mapNotNull { chat ->
                action(chat).fold(
                    onSuccess = { chat.id },
                    onFailure = { failure = failure ?: it; null },
                )
            }
            if (done.isNotEmpty()) onDone(done)
            failure?.let {
                logger.w(it) { "Akce nad vybranými chaty selhala." }
                reportFailure(it)
            }
        }
    }
}
