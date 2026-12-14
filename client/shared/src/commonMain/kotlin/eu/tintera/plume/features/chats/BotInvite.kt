package eu.tintera.plume.features.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.BOT_INVITE_LIMIT
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.profile.PeopleSelectionActions
import eu.tintera.plume.features.profile.PeopleSelectionPicker
import eu.tintera.plume.features.profile.PeopleSelectionState
import eu.tintera.plume.features.profile.addMemberCandidates
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bot_invite_confirm_count
import eu.tintera.plume.resources.bot_invite_failed
import eu.tintera.plume.resources.bot_invite_limit
import eu.tintera.plume.resources.bot_invite_title
import eu.tintera.plume.resources.new_chat_load_failed
import eu.tintera.plume.ui.model.ChatSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

data class BotInviteState(
    override val query: String = "",
    override val loading: Boolean = true,
    override val contacts: List<ChatSummary> = emptyList(),
    override val others: List<ChatSummary> = emptyList(),
    /** Vybraní v pořadí výběru; nejvýš [BOT_INVITE_LIMIT]. */
    override val selected: Set<Long> = emptySet(),
    val inviting: Boolean = false,
    override val error: UiText? = null,
) : PeopleSelectionState {
    override val busy: Boolean get() = inviting
}

/**
 * Pozvání lidí k vlastnímu botovi z pozvánky (`InternalLinkTypeBotInvite`, TDLib 1.8.71).
 *
 * Nabízí se tentýž okruh lidí jako při přidávání do skupiny ([addMemberCandidates]): kontakty
 * a při hledání ostatní soukromé chaty, bez Uložených zpráv a bez bota samotného. Odkaz sem vede
 * jen vlastníka ([eu.tintera.plume.core.telegram.NotBotOwnerException] pro ostatní).
 *
 * **Strop [BOT_INVITE_LIMIT] hlídá výběr, ne server**: další zaškrtnutí se neprovede a řekne
 * proč — chyba od serveru po odeslání by zahodila celý výběr.
 */
class BotInviteViewModel(
    private val botUserId: Long,
    private val chats: ChatRepository,
) : ViewModel() {

    private val logger = Logger.withTag("BotInvite")

    private val query = MutableStateFlow("")
    private val contacts = MutableStateFlow<List<ChatSummary>>(emptyList())
    private val picked = MutableStateFlow<List<ChatSummary>>(emptyList())
    private val local = MutableStateFlow(BotInviteState())
    private val search = ChatSearch(chats, viewModelScope)

    val state: StateFlow<BotInviteState> = combine(
        query,
        contacts,
        search.state,
        chats.savedMessagesChatId,
        combine(picked, local, ::Pair),
    ) { text, allContacts, searchState, savedId, (chosen, base) ->
        val (shown, others) = addMemberCandidates(text, allContacts, searchState.results, savedId, setOf(botUserId))
        base.copy(query = text, contacts = shown, others = others, selected = chosen.mapTo(LinkedHashSet()) { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BotInviteState())

    init {
        viewModelScope.launch {
            chats.contacts()
                .onSuccess { contacts.value = it }
                .onFailure { failure ->
                    logger.w(failure) { "Kontakty k pozvání se nepodařilo načíst." }
                    local.update { it.copy(error = UiText(Res.string.new_chat_load_failed)) }
                }
            local.update { it.copy(loading = false) }
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
        search.setQuery(text)
    }

    fun toggle(id: Long) {
        if (local.value.inviting) return
        if (picked.value.any { it.id == id }) {
            picked.update { list -> list.filterNot { it.id == id } }
            return
        }
        if (picked.value.size >= BOT_INVITE_LIMIT) {
            local.update { it.copy(error = UiText(Res.string.bot_invite_limit, BOT_INVITE_LIMIT)) }
            return
        }
        val summary = state.value.let { it.contacts + it.others }.firstOrNull { it.id == id } ?: return
        picked.update { it + summary }
    }

    /** Pošle pozvánky vybraným; [onDone] = odešly, obrazovka odchází. */
    fun invite(onDone: () -> Unit) {
        val ids = picked.value.map { it.id }.takeIf { it.isNotEmpty() } ?: return
        if (local.value.inviting) return
        local.update { it.copy(inviting = true) }
        viewModelScope.launch {
            chats.inviteUsersToBot(botUserId, ids)
                .onSuccess { onDone() }
                .onFailure { failure ->
                    logger.w(failure) { "Pozvánky k botovi $botUserId se nepodařilo poslat." }
                    local.update { it.copy(inviting = false, error = failure.userMessage(Res.string.bot_invite_failed)) }
                }
        }
    }

    fun consumeError() {
        local.update { it.copy(error = null) }
    }
}

/** Výběr lidí, kterým se otevře chat s botem: tentýž výběr jako přidání členů. */
@Composable
fun BotInviteScreen(
    viewModel: BotInviteViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PeopleSelectionPicker(
        title = stringResource(Res.string.bot_invite_title),
        state = state,
        actions = PeopleSelectionActions(viewModel::onQueryChange, viewModel::toggle, { viewModel.invite(onDone) }, viewModel::consumeError),
        confirmLabel = Res.string.bot_invite_confirm_count,
        onBack = onBack,
        modifier = modifier,
    )
}
