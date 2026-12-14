package eu.tintera.plume.features.profile

import eu.tintera.plume.core.coroutines.LatestJob
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.CollectibleItem
import kotlinx.coroutines.flow.distinctUntilChanged
import eu.tintera.plume.core.telegram.StoryRepository
import eu.tintera.plume.core.location.mapsSearchUrl
import eu.tintera.plume.core.location.mapsUrl
import eu.tintera.plume.core.telegram.ProfileGift
import eu.tintera.plume.core.navigation.ContactOffers
import eu.tintera.plume.core.chatcolor.ChatColors
import eu.tintera.plume.ui.tokens.ThemeColor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import eu.tintera.plume.core.bookmarks.MessageBookmarks
import eu.tintera.plume.core.bookmarks.MessageBookmark
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.audio.VoicePlayer
import eu.tintera.plume.core.audio.MusicQueue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatProfile
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.ProfileKind
import eu.tintera.plume.core.telegram.MEMBERS_PAGE_SIZE
import eu.tintera.plume.core.telegram.MemberPage
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.UrlOpener
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_failed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import eu.tintera.plume.core.files.FileOpener
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.SharedMediaCounts
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.core.telegram.ChatNotificationOption
import eu.tintera.plume.core.telegram.NotificationSettingsRepository
import eu.tintera.plume.core.notifications.NotificationPermission
import kotlin.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.jetbrains.compose.resources.StringResource

/**
 * Profil chatu: údaje se načtou jednou při otevření, živé jsou jen ztlumení a dostupnost.
 * Členové skupiny se dotahují až po profilu — jen když je server vydá.
 */
class ChatProfileViewModel(
    private val slot: AccountSlot,
    val chatId: Long,
    private val profiles: ProfileRepository,
    private val chats: ChatRepository,
    private val conversations: ConversationRepository,
    private val files: FileRepository,
    private val fileOpener: FileOpener,
    private val urlOpener: UrlOpener,
    private val notificationSettings: NotificationSettingsRepository,
    private val notificationPermission: NotificationPermission,
    private val voicePlayer: VoicePlayer,
    private val musicQueue: MusicQueue,
    /** Záložky zpráv tohoto chatu; bez nich se řádek „Záložky" neukazuje. */
    private val bookmarks: MessageBookmarks? = null,
    /** Barva konverzace; bez ní se řádek „Barva konverzace" neukazuje. */
    private val chatColors: ChatColors? = null,
    /** Profil otevřený z kontaktního odkazu: „Přidat do kontaktů" jako hlavní akce. */
    contactOffers: ContactOffers? = null,
    /** Příběhy: lem kolem avataru a záložka „Příběhy"; bez nich obojí chybí. */
    private val stories: StoryRepository? = null,
) : ViewModel() {

    /** Barva, kterou uživatel konverzaci dal; `null` = barvy aplikace. */
    val chatColor: StateFlow<ThemeColor?> = (chatColors?.colors ?: flowOf(emptyMap()))
        .map { it[chatId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), chatColors?.current()?.get(chatId))

    /** Řádek „Barva konverzace" se nabízí, jen když je kam barvu uložit. */
    val supportsChatColor: Boolean = chatColors != null

    fun setChatColor(color: ThemeColor?) {
        chatColors?.set(chatId, color)
    }

    /** Záložky zpráv v tomhle chatu, nejnovější první. */
    val chatBookmarks: StateFlow<List<MessageBookmark>> = (bookmarks?.all ?: flowOf(emptyList()))
        .map { list -> list.filter { it.chatId == chatId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val logger = Logger.withTag("Profile")

    /** První stránka členů (i hledání); nová ji ruší. */
    private var membersJob: Job? = null
    private var moreMembersJob: Job? = null

    // Nabídka z kontaktního odkazu se vyzvedne hned, jednou: platí pro TENTO profil, a profil
    // otevřený příště z hlavičky už „Přidat do kontaktů" jako hlavní akci nemá (je v ⋮).
    private val _state = MutableStateFlow(ChatProfileState(offerContact = contactOffers?.consume(chatId) == true))
    val state: StateFlow<ChatProfileState> = _state.asStateFlow()

    /** Akce nad členem — viz [ProfileMemberActions]. */
    private val memberActions: ProfileMemberActions = ProfileMemberActions(
        chatId = chatId,
        state = _state,
        scope = viewModelScope,
        profiles = profiles,
        chats = chats,
        reloadMembers = { reloadMembers() },
        reloadProfile = { reloadProfile() },
        logger = logger,
    )
    fun openMember(userId: Long) = memberActions.openMember(userId)
    fun openMemberActions(userId: Long) = memberActions.openMemberActions(userId)
    fun closeMemberActions() = memberActions.closeMemberActions()
    fun openMemberRights(admin: Boolean) = memberActions.openMemberRights(admin)
    fun consumeOpenMemberRights() = memberActions.consumeOpenMemberRights()
    fun dismissAdmin() = memberActions.dismissAdmin()
    fun unrestrictMember() = memberActions.unrestrictMember()
    fun confirmBan() = memberActions.confirmBan()
    fun cancelBan() = memberActions.cancelBan()
    fun banMember(duration: Duration?) = memberActions.banMember(duration)
    fun editMemberTag() = memberActions.editMemberTag()
    fun cancelMemberTag() = memberActions.cancelMemberTag()
    fun setMemberTag(tag: String) = memberActions.setMemberTag(tag)
    fun startOwnershipTransfer() = memberActions.startOwnershipTransfer()
    fun cancelOwnershipTransfer() = memberActions.cancelOwnershipTransfer()
    fun transferOwnership(password: String) = memberActions.transferOwnership(password)

    /** Příběhy a dárky v profilu — viz [ProfileShowcase]. */
    private val showcase: ProfileShowcase = ProfileShowcase(chatId, _state, viewModelScope, profiles, stories, logger)
    fun loadMoreStories() = showcase.loadMoreStories()
    fun selectStoryAlbum(albumId: Int?) = showcase.selectStoryAlbum(albumId)
    fun loadMoreGifts() = showcase.loadMoreGifts()
    fun selectGiftCollection(collectionId: Int?) = showcase.selectGiftCollection(collectionId)

    /** Sdílený obsah a kalendář médií — viz [ProfileSharedContent]. */
    private val sharedContent = ProfileSharedContent(chatId, _state, viewModelScope, conversations, logger)
    fun loadShared(kind: SharedMediaKind) = sharedContent.loadShared(kind)
    fun jumpShared(kind: SharedMediaKind, messageId: Long, position: Int) = sharedContent.jumpShared(kind, messageId, position)
    fun loadNewerShared(kind: SharedMediaKind) = sharedContent.loadNewerShared(kind)
    fun consumeSharedScroll(kind: SharedMediaKind) = sharedContent.consumeSharedScroll(kind)
    fun searchShared(kind: SharedMediaKind, query: String) = sharedContent.searchShared(kind, query)
    fun loadMoreShared(kind: SharedMediaKind) = sharedContent.loadMoreShared(kind)
    fun openMedia(messageId: Long, articleMedia: Int = NO_ARTICLE_MEDIA) = sharedContent.openMedia(messageId, articleMedia)
    fun consumeOpenMedia() = sharedContent.consumeOpenMedia()
    fun openMediaCalendar() = sharedContent.openMediaCalendar()
    fun loadMoreCalendar() = sharedContent.loadMoreCalendar()
    fun pickCalendarDay(messageId: Long) = sharedContent.pickCalendarDay(messageId)
    fun closeMediaCalendar() = sharedContent.closeMediaCalendar()

    /** Hudba, hlasovky a soubory ze záložek, hudba v profilu — viz [ProfilePlayback]. */
    private val mediaPlayback = ProfilePlayback(slot, chatId, _state, viewModelScope, profiles, files, fileOpener, voicePlayer, musicQueue, logger)
    fun toggleMusic(messageId: Long) = mediaPlayback.toggleMusic(messageId)
    fun toggleVoice(messageId: Long) = mediaPlayback.toggleVoice(messageId)
    fun openDocument(messageId: Long) = mediaPlayback.openDocument(messageId)
    fun toggleProfileAudio(index: Int) = mediaPlayback.toggleProfileAudio(index)
    private fun syncProfileAudios(profile: ChatProfile) = mediaPlayback.syncProfileAudios(profile)

    /** Ztlumení, notifikace a automatické mazání — viz [ProfileNotifications]. */
    private val notifications = ProfileNotifications(
        slot, chatId, _state, viewModelScope, profiles, chats, notificationSettings, notificationPermission, logger,
    )
    fun toggleMute() = notifications.toggleMute()
    fun openAutoDeleteSheet() = notifications.openAutoDeleteSheet()
    fun closeAutoDeleteSheet() = notifications.closeAutoDeleteSheet()
    fun setAutoDelete(seconds: Int) = notifications.setAutoDelete(seconds)
    fun openNotificationSheet() = notifications.openNotificationSheet()
    fun closeNotificationSheet() = notifications.closeNotificationSheet()
    fun mute(duration: Duration?) = notifications.mute(duration)
    fun unmute() = notifications.unmute()
    fun setNotificationOption(option: ChatNotificationOption, value: Boolean) = notifications.setNotificationOption(option, value)
    fun resetNotifications() = notifications.resetNotifications()
    val supportsConversationSettings: Boolean get() = notifications.supportsConversationSettings
    fun openConversationSettings() = notifications.openConversationSettings()

    init {
        viewModelScope.launch {
            chats.muted(chatId).collect { muted -> _state.update { it.copy(muted = muted) } }
        }
        stories?.let { repository ->
            viewModelScope.launch {
                repository.active.map { it[chatId] }.distinctUntilChanged().collect { active ->
                    _state.update { it.copy(activeStories = active) }
                }
            }
        }
        viewModelScope.launch {
            /*
             * Změna postavení člena (i naše vlastní, i z jiného klienta) znamená přečíst seznam
             * znovu — a s ním i profil: počet členů v hlavičce by po vyhození jinak dál hlásil
             * toho, kdo už ve skupině není. `conflate`, protože „odebrat všem práva" pošle updatů
             * dávku a čtení jich snese jedno.
             */
            profiles.memberUpdates(chatId).conflate().collect { reloadProfile() }
        }
        viewModelScope.launch {
            /*
             * Přejmenování, nová fotka, změněné bio či jméno, zablokování z jiného zařízení —
             * profil se čte znovu (lokálně). Dřív se četl jen při otevření a po návratu z úpravy,
             * takže změna odjinud zůstala stará, dokud se profil neotevřel znovu. Členy to
             * nečte: o ty se stará `memberUpdates`. `conflate`, protože změna jména a fotky
             * přijdou těsně po sobě. První signál = úvodní načtení ([loadProfile]), odběr už stojí.
             */
            var loaded = false
            profiles.profileUpdates(chatId).conflate().collect { if (loaded) refreshProfile() else loadProfile().also { loaded = true } }
        }
        viewModelScope.launch {
            notificationSettings.chatSettings(chatId).collect { prefs -> _state.update { it.copy(notifications = prefs) } }
        }
        viewModelScope.launch {
            // Počty rozhodují, které záložky vůbec budou — proto hned při otevření, ne až
            // s první stránkou: napřed lokální (bez sítě, řádky jsou hned), pak ze serveru.
            // Selhání se nehlásí: profil je k užitku i bez sdíleného obsahu.
            conversations.localSharedMediaCounts(chatId)?.let { local -> _state.update { it.copy(counts = local) } }
            conversations.sharedMediaCounts(chatId)
                .onSuccess { counts -> _state.update { it.copy(counts = counts) } }
                .onFailure { failure ->
                    logger.w(failure) { "Počty sdíleného obsahu se nepodařilo načíst." }
                    _state.update { it.copy(counts = it.counts ?: SharedMediaCounts.Empty) }
                }
        }
    }

    /** Co právě hraje — tentýž přehrávač jako v konverzaci, zvuk je v aplikaci jen jeden. */
    val playback: StateFlow<VoicePlayback?> = voicePlayer.state

    /**
     * Hledání v záložce Členové. Text drží pole samo; sem jde kvůli dotazu na server, s pauzou,
     * aby se neptalo na každé písmeno. Do té doby zůstávají předchozí výsledky — seznam by jinak
     * při každém znaku problikl načítáním.
     */
    fun searchMembers(query: String) {
        _state.update { it.copy(memberQuery = query) }
        val search = query.trim()
        if (search == _state.value.members.query && membersJob?.isActive != true) return
        loadMembers(search, delayed = true)
    }

    /**
     * První stránka členů (i po obnovení). Každé volání zruší předchozí, takže pomalá odpověď na
     * „ja" nepřepíše výsledky pro „jana" — a s ní i rozdělané dotahování další stránky.
     */
    private fun loadMembers(query: String, delayed: Boolean = false, limit: Int = MEMBERS_PAGE_SIZE) {
        moreMembersJob?.cancel()
        membersJob?.cancel()
        membersJob = viewModelScope.launch {
            if (delayed) delay(MEMBER_SEARCH_DELAY)
            val result = profiles.members(chatId, query, offset = 0, limit = limit)
            // Repository chytá výjimky do `Result`, i zrušení; zrušený dotaz stav měnit nesmí.
            ensureActive()
            result
                .onSuccess { page -> _state.update { it.copy(members = it.members.withFirstPage(query, page)) } }
                // Bez členů je profil pořád k užitku; hlásit to snackbarem by jinak jen rušilo.
                .onFailure { failure ->
                    logger.w(failure) { "Členy chatu se nepodařilo načíst." }
                    _state.update { it.copy(members = it.members.withFirstPage(query, MemberPage(emptyList(), null))) }
                }
        }
    }

    /** Další stránka; spouští ji seznam, když se doroluje ke konci. */
    fun loadMoreMembers() {
        val list = _state.value.members
        val offset = list.nextOffset
        if (!list.canLoadMore || offset == null) return
        val query = list.query
        _state.update { it.copy(members = it.members.copy(loadingMore = true)) }
        moreMembersJob = viewModelScope.launch {
            val result = profiles.members(chatId, query, offset = offset)
            ensureActive()
            result
                .onSuccess { page ->
                    val before = _state.value.members.members?.size
                    _state.update { it.copy(members = it.members.withNextPage(query, offset, page)) }
                    /*
                     * Stránka bez nikoho nového (samé smazané účty, samí správci z první stránky)
                     * seznam neprodlouží, a seznam, který se neprodloužil, si o další stránku
                     * znovu neřekne. Dotahuje se proto hned tady.
                     */
                    val after = _state.value.members
                    if (after.members?.size == before) loadMoreMembers()
                }
                .onFailure { failure ->
                    logger.w(failure) { "Další členy chatu se nepodařilo načíst." }
                    _state.update { it.copy(members = it.members.withFailedPage(query, offset)) }
                }
        }
    }

    private fun observePresence() {
        viewModelScope.launch {
            conversations.presenceUpdates(chatId).collect { presence -> _state.update { it.copy(presence = presence) } }
        }
    }

    fun reportError(text: UiText) {
        _state.update { it.copy(error = text) }
    }

    /** Propojený chat z řádku v Informacích — diskusní skupina kanálu, nebo kanál skupiny. */
    fun openLinkedChat() {
        val linked = _state.value.profile?.linkedChat ?: return
        _state.update { it.copy(openChat = linked.chatId) }
    }

    /** Přímé zprávy kanálu: odběratel v nich píše, správce je čte po vláknech. */
    fun openDirectMessages() {
        val chatId = _state.value.profile?.directMessagesChatId ?: return
        _state.update { it.copy(openChat = chatId) }
    }

    fun openPersonalChannel() {
        val channel = _state.value.profile?.personalChannel ?: return
        _state.update { it.copy(openChat = channel.chatId) }
    }

    /** Člen skupiny: otevře se soukromý chat s ním (TDLib ho založí lokálně, nic se neposílá). */
    /**
     * Společné skupiny (u člověka a bota), podobné kanály (u kanálu) a podobní boti (u bota).
     * Selhání se nehlásí, jen
     * se záložka neukáže — profil je k užitku i bez nich, stejně jako bez sdíleného obsahu.
     */
    private fun loadRelatedChats(profile: ChatProfile) {
        viewModelScope.launch {
            when (profile.kind) {
                ProfileKind.User, ProfileKind.Bot -> {
                    if (profile.kind == ProfileKind.Bot && profile.hasMainWebApp) {
                        launch {
                            profiles.botMediaPreviews(profile.userId ?: chatId)
                                .onSuccess { found -> _state.update { it.copy(appPreviews = found) } }
                                .onFailure { logger.w(it) { "Ukázky mini aplikace se nepodařilo načíst." } }
                        }
                    }
                    if (profile.kind == ProfileKind.Bot) {
                        launch {
                            profiles.similarBots(profile.userId ?: chatId)
                                .onSuccess { found -> _state.update { it.copy(similarChannels = found) } }
                                .onFailure { logger.w(it) { "Podobné boty se nepodařilo načíst." } }
                        }
                    }
                    profiles.commonGroups(profile.userId ?: chatId)
                        .onSuccess { found -> _state.update { it.copy(commonGroups = found) } }
                        .onFailure { logger.w(it) { "Společné skupiny se nepodařilo načíst." } }
                }
                ProfileKind.Channel -> profiles.similarChannels(chatId)
                    .onSuccess { found -> _state.update { it.copy(similarChannels = found) } }
                    .onFailure { logger.w(it) { "Podobné kanály se nepodařilo načíst." } }
                ProfileKind.Group, ProfileKind.SavedMessages -> Unit
            }
        }
    }

    /** Adresa firmy v mapách: podle souřadnic, a když je firma nezadala, hledáním adresy. */
    fun openBusinessAddress() {
        val business = _state.value.profile?.business ?: return
        val latitude = business.latitude
        val longitude = business.longitude
        val url = when {
            latitude != null && longitude != null -> mapsUrl(latitude, longitude)
            else -> mapsSearchUrl(business.address ?: return)
        }
        openLink(url)
    }

    fun openGift(gift: ProfileGift) = _state.update { it.copy(openGift = gift) }

    fun closeGift() = _state.update { it.copy(openGift = null) }

    /**
     * Sheet „z Fragmentu" nad řádkem se jménem nebo číslem. Údaje se čtou až teď (dotaz na server
     * za každou položku), ne s profilem — většina profilů žádnou sběratelskou položku nemá.
     */
    fun openCollectible(items: List<CollectibleItem>) {
        if (items.isEmpty()) return
        _state.update { it.copy(collectible = CollectibleSheet(items)) }
        items.forEach { item ->
            viewModelScope.launch {
                val result = profiles.collectibleInfo(item)
                _state.update { state ->
                    val sheet = state.collectible?.takeIf { it.items == items } ?: return@update state
                    state.copy(
                        collectible = result.fold(
                            onSuccess = { sheet.copy(infos = sheet.infos + (item to it)) },
                            onFailure = { sheet.copy(failed = sheet.failed + item) },
                        ),
                    )
                }
            }
        }
    }

    fun closeCollectible() = _state.update { it.copy(collectible = null) }

    /** Ťuknutí na skupinu nebo kanál v záložce: otevřít ho jako konverzaci. */
    fun openRelatedChat(chatId: Long) {
        _state.update { it.copy(openChat = chatId) }
    }

    /**
     * Ťuknutí na kanál nebo bota v záložce Podobné: TDLib se dozví, odkud uživatel přišel
     * (server podle toho ladí doporučení), a chat se otevře. Bot nemusí mít chat založený,
     * proto jde přes [openMember] (`createPrivateChat`).
     */
    fun openSimilar(openedId: Long) {
        val profile = _state.value.profile ?: return
        val bots = profile.kind == ProfileKind.Bot
        viewModelScope.launch { profiles.similarOpened(if (bots) profile.userId ?: chatId else chatId, openedId, bots) }
        if (bots) openMember(openedId) else openRelatedChat(openedId)
    }

    /**
     * Po návratu z úpravy práv: role v seznamu se mohla změnit, a s ní i to, co sami smíme.
     *
     * Čte se tolik členů, kolik už jich bylo vidět ([MemberList.reloadLimit]) — s jedinou stránkou
     * by seznam pod člověkem, se kterým se zrovna něco dělalo, zmizel. A s dotazem, který je
     * v poli, ne s tím, na který se naposledy odpovědělo: rozepsané hledání se tím nezahodí.
     */
    fun reloadMembers() {
        if (_state.value.profile?.canListMembers != true) return
        val state = _state.value
        loadMembers(state.memberQuery.trim(), limit = state.members.reloadLimit)
    }

    private var composedOnce = false

    /**
     * Profil se znovu skládá po návratu z obrazovky nad ním (úprava chatu, správa členů) —
     * NavDisplay kreslí jen horní scénu. Změny chodí i updaty (`profileUpdates`), tohle je
     * pojistka pro to, co se při úpravě změní bez updatu, který by profil hlídal (převod
     * základní skupiny na supergroupu mění celý chat). Poprvé nic: první načtení dělá `init`.
     */
    fun refreshOnReturn() {
        if (!composedOnce) {
            composedOnce = true
            return
        }
        reloadProfile()
    }

    private val profileReload = LatestJob(viewModelScope)
    private fun reloadProfile() = profileReload.launch { refreshProfile().also { reloadMembers() } }

    /** Úvodní načtení i se vším, co z profilu plyne (členové, příběhy, dárky…). */
    private suspend fun loadProfile() {
        profiles.profile(chatId)
            .onSuccess { profile ->
                _state.update { it.copy(profile = profile, loading = false) }
                syncProfileAudios(profile)
                if (profile.canListMembers) loadMembers(query = "")
                if (profile.kind == ProfileKind.User) observePresence()
                loadRelatedChats(profile)
                if (profile.giftCount > 0) loadMoreGifts()
                // Uložené zprávy profil s příběhy nemají; vlastní příběhy jsou v prohlížeči.
                if (profile.kind != ProfileKind.SavedMessages) loadMoreStories()
            }
            .onFailure { failure ->
                _state.update { it.copy(loading = false, error = failure.reported(Res.string.profile_failed)) }
            }
    }

    /** Jen profil, bez členů. Selhání se nehlásí — na obrazovce zůstane, co tam bylo. */
    private suspend fun refreshProfile() {
        profiles.profile(chatId).onSuccess { profile ->
            _state.update { it.copy(profile = profile) }
            syncProfileAudios(profile)
        }
    }

    fun openLink(url: String) {
        urlOpener.open(url)
    }

    fun consumeOpenChat() {
        _state.update { it.copy(openChat = null) }
    }

    fun consumeError() {
        _state.update { it.copy(error = null) }
    }

    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }
}

/** Pauza v psaní, po které se hledání členů zeptá serveru. */
private const val MEMBER_SEARCH_DELAY = 300L
