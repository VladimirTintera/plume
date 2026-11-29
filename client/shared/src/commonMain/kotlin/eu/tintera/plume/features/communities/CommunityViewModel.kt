package eu.tintera.plume.features.communities

import eu.tintera.plume.resources.edit_profile_not_photo
import eu.tintera.plume.resources.community_error_photo
import eu.tintera.plume.resources.community_chat_requested
import eu.tintera.plume.core.ui.VideoCropControl
import eu.tintera.plume.core.ui.ProfilePhotoCrop
import eu.tintera.plume.core.ui.CropRegion
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.telegram.CommunityAddChat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.CommunityChatItem
import eu.tintera.plume.core.telegram.CommunityChatRequest
import eu.tintera.plume.core.telegram.CommunityDetails
import eu.tintera.plume.core.telegram.CommunityInfo
import eu.tintera.plume.core.telegram.CommunityRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.community_chat_added
import eu.tintera.plume.resources.community_chat_removed
import eu.tintera.plume.resources.community_error_action
import eu.tintera.plume.resources.community_error_load
import eu.tintera.plume.resources.community_request_approved
import eu.tintera.plume.resources.community_request_declined
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

data class CommunityState(
    /** `null`, dokud TDLib komunitu neohlásil. */
    val info: CommunityInfo? = null,
    /** `null` = plné údaje se ještě načítají. */
    val details: CommunityDetails? = null,
    val loadFailed: Boolean = false,
    /** Chaty, které jde přidat; `null` = nenačtené (načítají se až s otevřením výběru). */
    val suitable: List<CommunityChatItem>? = null,
    /** Žádosti o přidání chatu; `null` = nenačtené (až s otevřením přehledu). */
    val requests: List<CommunityChatRequest>? = null,
    /** Právě běží akce — tlačítka se mezitím nedají ťuknout znovu. */
    val busy: Boolean = false,
    /** Komunita je smazaná: obrazovka se zavře. */
    val deleted: Boolean = false,
    /** Jednorázová hláška pro snackbar; obrazovka ji po zobrazení vynuluje. */
    val notice: UiText? = null,
)

/**
 * Detail komunity: chaty, ztlumení a správa (přejmenování, přidání a odebrání chatu, žádosti,
 * smazání). Po každé změně se plné údaje čtou znovu — přijdou i updatem, ale co server
 * opravdu udělal, ví jen on.
 */
class CommunityViewModel(
    private val communityId: Long,
    private val repository: CommunityRepository,
    /** Ořez nové fotky komunity na čtverec, stejně jako u fotky skupiny. */
    private val photoCrop: ProfilePhotoCrop? = null,
) : ViewModel() {

    private val logger = Logger.withTag("Communities")

    private val _state = MutableStateFlow(CommunityState())
    val state: StateFlow<CommunityState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.community(communityId).collect { info -> _state.update { it.copy(info = info) } }
        }
        viewModelScope.launch {
            repository.detailsChanges(communityId).collect { load() }
        }
        viewModelScope.launch { load() }
    }

    fun retry() {
        _state.update { it.copy(loadFailed = false) }
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        repository.details(communityId)
            .onSuccess { details -> _state.update { it.copy(details = details, loadFailed = false) } }
            .onFailure { failure ->
                logger.w(failure) { "Plné údaje komunity $communityId se nepodařilo načíst." }
                _state.update {
                    it.copy(loadFailed = it.details == null, notice = failure.userMessage(Res.string.community_error_load))
                }
            }
    }

    fun rename(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == _state.value.info?.name) return
        act(done = null) { repository.rename(communityId, trimmed) }
    }

    fun setMuted(muted: Boolean) {
        // Přepínač se přepne hned; když server odmítne, načte se skutečný stav znovu.
        _state.update { state -> state.copy(details = state.details?.copy(muted = muted)) }
        act(done = null) { repository.setMuted(communityId, muted) }
    }

    /**
     * Sbalí chaty komunity v seznamu chatů do jedné položky, nebo je rozbalí. Přepínač se pohne
     * hned; skutečný stav pak přijde s `updateCommunity`.
     */
    fun setChatsCollapsed(collapsed: Boolean) {
        _state.update { state -> state.copy(info = state.info?.copy(areChatsCollapsed = collapsed)) }
        act(done = null) { repository.setChatsCollapsed(communityId, collapsed) }
    }

    fun removeChat(chatId: Long) = act(done = Res.string.community_chat_removed) { repository.removeChat(communityId, chatId) }

    /** Otevřený výběr chatu: chaty, které jde přidat, kromě těch, které už v komunitě jsou. */
    fun loadSuitable() {
        _state.update { it.copy(suitable = null) }
        viewModelScope.launch {
            repository.suitableChats()
                .onSuccess { chats ->
                    val inside = _state.value.details?.chats.orEmpty().map { it.chatId }.toSet()
                    _state.update { it.copy(suitable = chats.filter { chat -> chat.chatId !in inside }) }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Chaty pro komunitu se nepodařilo načíst." }
                    _state.update { it.copy(suitable = emptyList(), notice = failure.userMessage(Res.string.community_error_load)) }
                }
        }
    }

    /**
     * Přidá chat; [hidden] = uvidí ho jen správci. Kdo seznam chatů měnit nesmí, chat jen navrhne
     * — správci dostanou žádost a hláška to řekne.
     */
    fun addChat(chatId: Long, hidden: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            repository.addChat(communityId, chatId, hidden)
                .onSuccess { outcome ->
                    val done = if (outcome == CommunityAddChat.Requested) Res.string.community_chat_requested else Res.string.community_chat_added
                    _state.update { it.copy(notice = UiText(done)) }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Chat $chatId se do komunity $communityId nepodařilo přidat." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.community_error_action)) }
                }
            load()
            _state.update { it.copy(busy = false) }
        }
    }

    /** Smějí členové přidávat chaty bez schválení? Přepínač se pohne hned. */
    fun setMembersCanEditChats(allowed: Boolean) {
        _state.update { state -> state.copy(info = state.info?.copy(membersCanEditChats = allowed)) }
        act(done = null) { repository.setMembersCanEditChats(communityId, allowed) }
    }

    /** Obrázek čekající na ořez (`PhotoCropOverlay`); `null` = ořez zavřený. */
    val cropping: String? get() = photoCrop?.image

    /** V ořezu je snímek videa. */
    val croppingVideo: VideoCropControl? get() = photoCrop?.video

    /** Z výběru příloh; bere se první fotka nebo video. */
    fun pickPhoto(attachments: List<OutgoingAttachment>) {
        val crop = photoCrop ?: return
        viewModelScope.launch {
            runCatching { crop.open(attachments) }
                .onSuccess { opened -> if (!opened) _state.update { it.copy(notice = UiText(Res.string.edit_profile_not_photo)) } }
                .onFailure { failure -> _state.update { it.copy(notice = failure.userMessage(Res.string.community_error_photo)) } }
        }
    }

    fun cancelCrop() {
        photoCrop?.cancel()
    }

    /** Ořez je hotový: fotka jde na server; komunitu s novou fotkou pošle `updateCommunity`. */
    fun cropPhoto(region: CropRegion) {
        val crop = photoCrop ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            runCatching { crop.crop(region) }
                .mapCatching { prepared -> prepared?.let { repository.setPhoto(communityId, it.file).getOrThrow() } }
                .onFailure { failure ->
                    logger.w(failure) { "Fotku komunity $communityId se nepodařilo nastavit." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.community_error_photo)) }
                }
            _state.update { it.copy(busy = false) }
        }
    }

    fun deletePhoto() = act(done = null) { repository.deletePhoto(communityId) }

    fun loadRequests() {
        _state.update { it.copy(requests = null) }
        viewModelScope.launch {
            repository.addChatRequests(communityId)
                .onSuccess { requests -> _state.update { it.copy(requests = requests) } }
                .onFailure { failure ->
                    logger.w(failure) { "Žádosti o přidání chatu se nepodařilo načíst." }
                    _state.update { it.copy(requests = emptyList(), notice = failure.userMessage(Res.string.community_error_load)) }
                }
        }
    }

    fun processRequest(chatId: Long, approve: Boolean) {
        // Vyřízená žádost zmizí hned; seznam se po odpovědi serveru načte znovu.
        _state.update { state -> state.copy(requests = state.requests?.filterNot { it.chat.chatId == chatId }) }
        act(done = if (approve) Res.string.community_request_approved else Res.string.community_request_declined) {
            repository.processAddChatRequest(communityId, chatId, approve)
        }
    }

    fun delete() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            repository.delete(communityId)
                .onSuccess { _state.update { it.copy(deleted = true) } }
                .onFailure { failure ->
                    logger.w(failure) { "Komunitu $communityId se nepodařilo smazat." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.community_error_action)) }
                }
            _state.update { it.copy(busy = false) }
        }
    }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    private fun act(done: StringResource?, action: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            action()
                .onSuccess { if (done != null) _state.update { it.copy(notice = UiText(done)) } }
                .onFailure { failure ->
                    logger.w(failure) { "Akce nad komunitou $communityId selhala." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.community_error_action)) }
                }
            load()
            _state.update { it.copy(busy = false) }
        }
    }
}
