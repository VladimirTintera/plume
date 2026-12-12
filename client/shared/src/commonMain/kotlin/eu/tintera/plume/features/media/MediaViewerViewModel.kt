package eu.tintera.plume.features.media

import eu.tintera.plume.video.ShownVideoAd
import eu.tintera.plume.core.ocr.TextRecognizer
import eu.tintera.plume.core.ui.TextClipboard
import co.touchlab.kermit.Logger
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.tintera.plume.core.files.MediaSaver
import eu.tintera.plume.core.files.MediaSharer
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.navigation.NO_STORY
import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.telegram.NO_POLL_MEDIA
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.POLL_QUESTION_MEDIA
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.SelfDestructTimers
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.features.conversation.PendingDelete
import eu.tintera.plume.ui.model.toggled
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.stickers.StickerMaker
import eu.tintera.plume.core.telegram.StickerRepository
import eu.tintera.plume.core.telegram.PhotoReportReason
import eu.tintera.plume.resources.conversation_delete_failed
import eu.tintera.plume.resources.conversation_reaction_failed
import eu.tintera.plume.resources.media_photo_load_failed
import eu.tintera.plume.resources.media_unsupported
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Fotky a videa chatu přes celou obrazovku, s listováním.
 *
 * Otevírá se na jedné zprávě ([messageId]) a kolem ní se dotahují další fotky chatu — nejdřív
 * kus na obě strany, pak po stránkách, jak se uživatel blíží k okraji načteného výřezu.
 *
 * Zprávy se **načítají znovu podle id**, nepředávají se z konverzace. Routa musí být
 * serializovatelná (jinak by nepřežila zabití procesu) a celé zprávy do navigačního zásobníku
 * nepatří. Proti stahování fotek je dotaz navíc zanedbatelný.
 *
 * Nad snímkem jsou jako v Google Zprávách reakce a akce (smazat, přeposlat). Co se u zprávy smí
 * a které reakce chat nabízí, se načítá **až pro stránku, na kterou uživatel doliste** — stejný
 * důvod jako u nabídky v konverzaci: dopředu by to byly dva dotazy na každou fotku ve výřezu.
 */
class MediaViewerViewModel(
    private val chatId: Long,
    private val messageId: Long,
    /**
     * Příloha ankety (`POLL_QUESTION_MEDIA`, nebo PŮVODNÍ index odpovědi) místo přílohy zprávy;
     * `NO_POLL_MEDIA` = běžná zpráva. Viz [ViewerSources.loadPollMedia].
     */
    private val pollMedia: Int = NO_POLL_MEDIA,
    /** Profilové fotky chatu místo médií ze zpráv — viz [ViewerSources.loadProfilePhotos]; [messageId] je pak 0. */
    private val profilePhotos: Boolean = false,
    /** Médium článku (`ArticleMedia.index`) místo přílohy zprávy — viz [ViewerSources.loadArticleMedia]. */
    private val articleMedia: Int = NO_ARTICLE_MEDIA,
    /** Příběh podle autora ([chatId]) a id místo přílohy zprávy — viz [ViewerSources.loadStory]. */
    private val storyId: Int = NO_STORY,
    /** Médium sponzorované zprávy [messageId] (video reklamy) — viz [ViewerSources.loadSponsored]. */
    private val sponsored: Boolean = false,
    private val repository: ConversationRepository,
    private val profileRepository: ProfileRepository,
    private val files: FileRepository,
    private val saver: MediaSaver,
    private val sharer: MediaSharer,
    private val timers: SelfDestructTimers,
    /** Nahlášení zhlédnutého jednorázového média musí doběhnout i po zrušení [viewModelScope]. */
    private val appScope: CoroutineScope,
    /** Text z fotky; bez něj se tlačítko nenabízí. */
    private val textRecognizer: TextRecognizer? = null,
    /** Samolepka z fotky; bez ní (iOS, desktop) se „Vytvořit samolepku" nenabízí. */
    private val stickerMaker: StickerMaker? = null,
    /** Text z fotky do schránky. */
    private val clipboard: TextClipboard? = null,
    /** Popis fotky modelem v telefonu; bez něj (nebo bez [settings]) se nenabízí. */
    private val onDeviceAi: OnDeviceAi? = null,
    private val settings: AppSettings? = null,
    /** Hotové popisy fotek: uložit, aby je měla bublina pro čtečku, a příště ukázat bez modelu. */
    private val photoDescriptions: PhotoDescriptions? = null,
    /** Sady samolepek nalepených na fotku nebo video; bez něj se položka nenabízí. */
    private val stickers: StickerRepository? = null,
) : ViewModel() {

    private val logger = Logger.withTag("MediaViewer")

    private val _state = MutableStateFlow(MediaViewerState(initialMessageId = messageId))
    val state: StateFlow<MediaViewerState> = _state.asStateFlow()

    /** Stažení originálu pro uložení, kopírování a další akce — průběh a zrušení. */
    private val downloads = ViewerDownloads(files, _state, viewModelScope, logger)

    /** Probíhající dotahování. Stránkuje se z `onPageChanged`, které chodí při každém posunu. */
    private var loadingOlder = false
    private var loadingNewer = false

    /**
     * Reklamy nad videem z kanálu na celé obrazovce ([ViewerVideoAds]). Jen u médií chatu —
     * profilové fotky, příběh, anketa, článek ani reklama samotná je nemají.
     */
    private val videoAds = ViewerVideoAds(
        chatId = chatId,
        enabled = pollMedia == NO_POLL_MEDIA && !profilePhotos && articleMedia == NO_ARTICLE_MEDIA &&
            storyId == NO_STORY && !sponsored,
        scope = viewModelScope,
        appScope = appScope,
        repository = repository,
        logger = logger,
    )

    /** Reklama nad hrajícím videem; `null` = žádná. */
    val videoAd: StateFlow<ShownVideoAd?> = videoAds.shown

    /** Průvodce nahlášením reklamy nad videem; kreslí ho obrazovka. */
    val videoAdReportFlow get() = videoAds.reportFlow

    /** Které video hraje na celé obrazovce (`null` = žádné) — čas reklam běží jen při přehrávání. */
    fun onVideoPlaying(messageId: Long?) = videoAds.setPlaying(messageId)

    fun closeVideoAd() = videoAds.close()

    /** Ťuknutí na reklamu nad videem: nahlásí kliknutí a vrátí odkaz inzerenta. */
    fun openVideoAd(): String? = videoAds.open()

    fun reportVideoAd() = videoAds.report()

    /** U reklamy je otevřená nabídka nebo informace o sponzorovi — nesmí se zatím skrýt. */
    fun holdVideoAd(held: Boolean) = videoAds.setHeld(held)

    /**
     * Otevřený je soubor (obrázek nebo video poslané jako dokument). Listuje se jen fotkami
     * a videi, mezi které nepatří, takže se ukazuje sám a bez pořadí „N z M" — TDLib by ho
     * počítala mezi fotkami.
     */
    private var single = false

    /** Zprávy, u kterých se podrobnosti (reakce, práva) už načítají nebo načetly. */
    private val detailsRequested = mutableSetOf<Long>()

    private val isPollMedia: Boolean get() = pollMedia != NO_POLL_MEDIA

    private val isArticleMedia: Boolean get() = articleMedia != NO_ARTICLE_MEDIA

    /**
     * Stránky nejsou zprávy chatu (příloha ankety, profilovky): žádné pořadí fotek chatu,
     * reakce, úpravy ani mazání se jich netýkají.
     */
    private val isStory: Boolean get() = storyId != NO_STORY

    private val notMessages: Boolean get() = isPollMedia || isArticleMedia || profilePhotos || isStory || sponsored

    /** Text z fotky a její popis modelem — viz [ViewerPhotoReading]. */
    private val photoReading: ViewerPhotoReading = ViewerPhotoReading(
        chatId = chatId,
        fromMessages = !notMessages,
        state = _state,
        scope = viewModelScope,
        downloads = downloads,
        textRecognizer = textRecognizer,
        clipboard = clipboard,
        onDeviceAi = onDeviceAi,
        settings = settings,
        photoDescriptions = photoDescriptions,
        logger = logger,
    )
    fun recognizeText(messageId: Long) = photoReading.recognizeText(messageId)
    fun closeRecognizedText() = photoReading.closeRecognizedText()
    fun toggleTextLine(index: Int) = photoReading.toggleTextLine(index)
    fun clearTextSelection() = photoReading.clearTextSelection()
    fun copyRecognizedText() = photoReading.copyRecognizedText()
    fun describePhoto(messageId: Long) = photoReading.describePhoto(messageId)
    fun closePhotoDescription() = photoReading.closePhotoDescription()
    fun copyPhotoDescription() = photoReading.copyPhotoDescription()

    /** Samolepka z fotky a samolepky nalepené na médiu — viz [ViewerStickers]. */
    private val stickerPart: ViewerStickers = ViewerStickers(_state, viewModelScope, downloads, stickers, logger)
    fun makeSticker(messageId: Long) = stickerPart.makeSticker(messageId)
    fun stickerSourceHandled() = stickerPart.stickerSourceHandled()
    fun hasAttachedStickers(item: ViewerItem): Boolean = stickerPart.hasAttachedStickers(item)
    fun showAttachedStickers(messageId: Long) = stickerPart.showAttachedStickers(messageId)
    fun openStickerSet(setId: Long) = stickerPart.openStickerSet(setId)
    fun dismissAttachedStickers() = stickerPart.dismissAttachedStickers()

    /** Hlavní, nahlášení a smazání profilové fotky — viz [ViewerProfilePhotos]. */
    private val profilePhotoPart: ViewerProfilePhotos = ViewerProfilePhotos(
        chatId = chatId,
        state = _state,
        scope = viewModelScope,
        profileRepository = profileRepository,
        reloadPhotos = { sources.loadProfilePhotos() },
        logger = logger,
    )
    fun setMainProfilePhoto(photoId: Long) = profilePhotoPart.setMainProfilePhoto(photoId)
    fun requestReportProfilePhoto(photoId: Long) = profilePhotoPart.requestReportProfilePhoto(photoId)
    fun dismissReportProfilePhoto() = profilePhotoPart.dismissReportProfilePhoto()
    fun reportProfilePhoto(reason: PhotoReportReason, text: String) = profilePhotoPart.reportProfilePhoto(reason, text)
    fun requestDeleteProfilePhoto(photoId: Long) = profilePhotoPart.requestDeleteProfilePhoto(photoId)
    fun dismissDeleteProfilePhoto() = profilePhotoPart.dismissDeleteProfilePhoto()
    fun confirmDeleteProfilePhoto() = profilePhotoPart.confirmDeleteProfilePhoto()

    /** Mizející médium: odpočet, jednorázové zhlédnutí, spotřebování — viz [ViewerSelfDestruct]. */
    private val selfDestruct = ViewerSelfDestruct(chatId, messageId, repository, files, timers, _state, viewModelScope, appScope, logger)

    /** Anketa, článek, příběh, reklama a profilovky místo fotek chatu — viz [ViewerSources]. */
    private val sources = ViewerSources(
        chatId, messageId, pollMedia, articleMedia, storyId, repository, profileRepository, _state, appScope, logger,
    )

    /** Tlačítko reklamy na celé obrazovce, viz [ViewerSources.openSponsoredLink]. */
    fun openSponsoredLink(): String? = sources.openSponsoredLink()

    /** Uložení, kopírování a sdílení média — viz [ViewerMediaActions]. */
    private val mediaActions = ViewerMediaActions(_state, viewModelScope, downloads, saver, sharer, clipboard)
    fun save(messageId: Long) = mediaActions.save(messageId)
    fun canCopy(item: ViewerItem): Boolean = mediaActions.canCopy(item)
    fun copy(messageId: Long, guard: Boolean = true) = mediaActions.copy(messageId, guard)
    fun share(messageId: Long) = mediaActions.share(messageId)
    suspend fun prepareSaveAs(messageId: Long): PreparedMedia? = mediaActions.prepareSaveAs(messageId)
    fun onSavedAs(messageId: Long, saved: Boolean?) = mediaActions.onSavedAs(messageId, saved)
    fun onSaveDenied() = mediaActions.onSaveDenied()

    init {
        photoReading.watchPhotoDescription()
        viewModelScope.launch {
            when {
                profilePhotos -> sources.loadProfilePhotos()
                isPollMedia -> sources.loadPollMedia()
                isArticleMedia -> sources.loadArticleMedia()
                isStory -> sources.loadStory()
                sponsored -> sources.loadSponsored()
                else -> loadInitial()
            }
        }
        if (!notMessages) viewModelScope.launch {
            repository.visualMediaPosition(chatId, messageId)
                .onSuccess { position -> if (!single) _state.update { it.copy(initialPosition = position) } }
        }
        viewModelScope.launch {
            // Název chatu je titulek u příchozích fotek v soukromém chatu, kde TDLib jméno
            // odesílatele nevyplňuje.
            repository.chatInfo(chatId).onSuccess { info -> _state.update { it.copy(chatTitle = info.title) } }
        }
        // Příběh není zpráva chatu — úpravy ani mazání zpráv autora se ho netýkají.
        if (!profilePhotos && !isStory && !sponsored) observeMessages()
    }

    /** Změny zpráv, na kterých prohlížeč stojí: reakce, úprava, vypršení a smazání. */
    private fun observeMessages() {
        viewModelScope.launch {
            repository.interactionUpdates(chatId).collect { update ->
                updateItem(update.messageId) { it.copy(reactions = update.reactions) }
            }
        }
        viewModelScope.launch {
            repository.editedMessages(chatId).collect { message ->
                if (message.id == messageId && message.media == null && _state.value.isSelfDestruct) {
                    // Vypršela platnost v TDLib (MessageExpiredPhoto)
                    _state.update { it.copy(closed = true) }
                } else if (!isPollMedia && !isArticleMedia) {
                    // U ankety je text zprávy „Anketa: otázka"; popiskem přílohy je otázka
                    // nebo odpověď. U článku je text celý článek, popiskem popisek média.
                    // Příběh text zprávy nemá, popiskem je text příběhu.
                    val caption = (message.media as? MessageMedia.Story)?.caption ?: message.text
                    updateItem(message.id) { it.copy(caption = caption) }
                }
            }
        }
        viewModelScope.launch {
            // Smazání odjinud i odsud: fotka z listování zmizí, pager se posune na sousední.
            repository.deletedMessages(chatId).collect { ids ->
                val removed = ids.toSet()
                _state.update { state ->
                    val left = state.items.filterNot { it.messageId in removed }
                    // Smazaná poslední fotka: prohlížeč nemá co ukázat a zavře se.
                    state.copy(items = left, closed = state.items.isNotEmpty() && left.isEmpty())
                }
            }
        }
    }

    private suspend fun loadInitial() {
        val initialMessage = repository.message(chatId, messageId).getOrNull()
        val isSecret = initialMessage != null && (
            (initialMessage.media as? MessageMedia.Photo)?.isSecret == true ||
                (initialMessage.media as? MessageMedia.Video)?.isSecret == true ||
                initialMessage.selfDestructType != null
        )

        if (initialMessage != null && isSecret) {
            single = true
            selfDestruct.open(initialMessage, initialMessage.toViewerItem())
            return
        }

        /*
         * Otevřená fotka se ukáže HNED, sousedé pro listování se dotáhnou pod ní. Výřez jde
         * přes `searchChatMessages`, a to trvá (v chatu se čtyřiceti fotkami stovky ms); dokud
         * se čekalo na něj, neměla fotka letící z bubliny kam dosednout — zmizela, bliklo
         * načítání a pak se objevila. Pager drží stránku podle klíče, takže když se výřez kolem
         * ní rozšíří, zůstane na ní. Okraje jsou do té doby „dosažené", aby listování nezačalo
         * dotahovat od jediné fotky souběžně s výřezem.
         */
        val initialItem = initialMessage?.toViewerItem()
        /*
         * Sdílený příběh mezi fotkami chatu není (`SearchMessagesFilterPhotoAndVideo` ho nenajde)
         * a „N z M" by se počítalo mezi nimi — ukáže se sám, jako soubor nebo příloha ankety.
         */
        if (initialMessage?.media is MessageMedia.Story) {
            single = true
            _state.update { it.singlePage(initialItem) }
            if (initialItem != null) loadDetails(messageId)
            return
        }
        if (initialItem != null) {
            _state.update {
                it.copy(items = listOf(initialItem), reachedOldest = true, reachedNewest = true, loading = false)
            }
            loadDetails(messageId)
        }

        repository.visualMedia(chatId, messageId, older = PAGE_SIZE, newer = PAGE_SIZE)
            .onSuccess { messages ->
                val items = messages.mapNotNull { it.toViewerItem() }
                if (items.none { it.messageId == messageId }) {
                    // Otevřená zpráva mezi fotkami není — jiný typ média, nebo ji vyhledávání
                    // ještě nezná. Pak se aspoň zkusí ukázat samotná.
                    loadSingle()
                    return
                }
                _state.update {
                    it.copy(items = items, reachedOldest = false, reachedNewest = false, loading = false)
                }
                loadDetails(messageId)
            }
            .onFailure { loadSingle() }
    }

    /** Záloha bez listování: jen otevřená zpráva, stejně jako před zavedením listování. */
    private suspend fun loadSingle() {
        repository.message(chatId, messageId)
            .onSuccess { message ->
                val photo = message.toViewerItem()
                val document = message.media is MessageMedia.Document
                if (document) single = true
                _state.update {
                    it.copy(
                        initialPosition = if (document) null else it.initialPosition,
                        items = listOfNotNull(photo),
                        reachedOldest = true,
                        reachedNewest = true,
                        loading = false,
                        // Jiný typ média zatím neumíme; prázdný stav by vypadal jako chyba
                        // načítání, tak se to řekne rovnou.
                        error = if (photo == null) UiText(Res.string.media_unsupported) else null,
                    )
                }
                if (photo != null) loadDetails(messageId)
            }
            .onFailure { failure ->
                logger.w(failure) { "Médium $messageId se nepodařilo načíst." }
                _state.update {
                    it.copy(loading = false, error = failure.userMessage(Res.string.media_photo_load_failed))
                }
            }
    }

    /** Pager se posunul. U okraje načteného výřezu se dotáhne další stránka. */
    fun onPageChanged(index: Int) {
        val items = _state.value.items
        if (items.isEmpty()) return
        items.getOrNull(index)?.let { loadDetails(it.messageId) }
        // Zvýrazněný text patří fotce, ze které se odlistovalo; po návratu by překvapil.
        if (_state.value.recognizedText?.messageId != items.getOrNull(index)?.messageId) closeRecognizedText()
        if (_state.value.photoDescription?.messageId != items.getOrNull(index)?.messageId) closePhotoDescription()
        if (index <= PRELOAD_DISTANCE) loadOlder()
        if (index >= items.lastIndex - PRELOAD_DISTANCE) loadNewer()
    }

    /**
     * Pruh náhledů ([Filmstrip]) ukazuje stránky [first]..[last]. U okraje načteného výřezu se
     * dotáhne další, stejně jako při listování — jinak by pruh skončil po dvaceti fotkách.
     */
    fun onStripVisible(first: Int, last: Int) {
        val items = _state.value.items
        if (items.isEmpty()) return
        if (first <= PRELOAD_DISTANCE) loadOlder()
        if (last >= items.lastIndex - PRELOAD_DISTANCE) loadNewer()
    }

    /**
     * Nabízené reakce a práva ke zprávě, na které uživatel stojí. Obojí **současně** a jen
     * jednou za zprávu; selhání jednoho druhé nezahodí — bez reakcí jde pořád smazat a naopak.
     */
    private fun loadDetails(messageId: Long) {
        // Reakce, sdílení, přeposlání i smazání by šly na CELOU anketu, ne na obrázek v ní —
        // přeposlat fotku z odpovědi by odeslalo anketu a smazat by smazalo anketu. Profilovka
        // zprávou není vůbec; co s ní jde, určuje [PROFILE_PHOTO_ACTIONS].
        if (notMessages) return
        if (!detailsRequested.add(messageId)) return
        viewModelScope.launch {
            val reactions = async { repository.availableReactions(chatId, messageId) }
            val actions = async { repository.messageActions(chatId, messageId) }
            val available = reactions.await().getOrNull()?.emoji
            val allowed = actions.await().getOrNull()
            _state.update {
                it.copy(
                    availableReactions = if (available != null) it.availableReactions + (messageId to available) else it.availableReactions,
                    actions = if (allowed != null) it.actions + (messageId to allowed) else it.actions,
                )
            }
        }
    }

    /**
     * Přepne reakci. Jako v konverzaci se stav **mění lokálně hned** a při selhání vrátí;
     * autoritativní stav stejně dorazí `interactionUpdates`.
     */
    fun toggleReaction(messageId: Long, emoji: String) {
        val item = _state.value.items.firstOrNull { it.messageId == messageId } ?: return
        val add = item.reactions.firstOrNull { it.emoji == emoji }?.isChosen != true
        val before = item.reactions
        updateItem(messageId) { it.copy(reactions = before.toggled(emoji, add)) }

        viewModelScope.launch {
            repository.setReaction(chatId, messageId, emoji, add).onFailure { failure ->
                updateItem(messageId) { it.copy(reactions = before) }
                _state.update { it.copy(notice = failure.reported(Res.string.conversation_reaction_failed)) }
            }
        }
    }

    /** Koš v horní liště: potvrzovací dialog, pokud server mazání vůbec dovolí. */
    fun requestDelete(messageId: Long) {
        val actions = _state.value.actions[messageId] ?: return
        if (!actions.canDeleteForSelf && !actions.canDeleteForAll) return
        _state.update {
            it.copy(
                pendingDelete = PendingDelete(
                    messageId = messageId,
                    canDeleteForSelf = actions.canDeleteForSelf,
                    canDeleteForAll = actions.canDeleteForAll,
                ),
            )
        }
    }

    fun dismissDelete() {
        _state.update { it.copy(pendingDelete = null) }
    }

    /**
     * Smaže fotku, na které uživatel stojí. **Jen tu jednu**, i když je z alba: v prohlížeči je
     * každá fotka samostatná stránka. Ze seznamu ji odebere až `deletedMessages` — předběhnout
     * server by znamenalo riskovat, že zmizí z obrazovky a na serveru zůstane.
     */
    fun confirmDelete(revoke: Boolean) {
        val pending = _state.value.pendingDelete ?: return
        _state.update { it.copy(pendingDelete = null) }
        viewModelScope.launch {
            repository.deleteMessages(chatId, pending.messageIds, revoke).onFailure { failure ->
                _state.update { it.copy(notice = failure.reported(Res.string.conversation_delete_failed)) }
            }
        }
    }

    /** Zruší akci, která čeká na stažení (kolečko na místě tlačítka, „Zrušit" v hlášce). */
    fun cancelTask(messageId: Long) = downloads.cancel(messageId)

    /** Umí platforma text z fotky — jinak tlačítko v liště nebude. */
    val canRecognizeText: Boolean get() = textRecognizer != null

    val canMakeSticker: Boolean get() = stickerMaker != null

    fun dismissNotice() {
        _state.update { it.copy(notice = null, noticeAction = null) }
    }

    private fun loadOlder() {
        val current = _state.value
        if (loadingOlder || current.reachedOldest) return
        val oldest = current.items.firstOrNull() ?: return
        loadingOlder = true

        viewModelScope.launch {
            repository.visualMedia(chatId, oldest.messageId, older = PAGE_SIZE, newer = 0)
                .onSuccess { messages ->
                    // Výsledek obsahuje i výchozí zprávu, ta se zahodí.
                    val older = messages.filter { it.id < oldest.messageId }.mapNotNull { it.toViewerItem() }
                    _state.update {
                        it.copy(
                            items = older + it.items,
                            // Konec se pozná jen podle prázdné odpovědi, příznak TDLib nedává.
                            reachedOldest = older.isEmpty(),
                        )
                    }
                }
            loadingOlder = false
        }
    }

    private fun loadNewer() {
        val current = _state.value
        if (loadingNewer || current.reachedNewest) return
        val newest = current.items.lastOrNull() ?: return
        loadingNewer = true

        viewModelScope.launch {
            repository.visualMedia(chatId, newest.messageId, older = 0, newer = PAGE_SIZE)
                .onSuccess { messages ->
                    val newer = messages.filter { it.id > newest.messageId }.mapNotNull { it.toViewerItem() }
                    _state.update {
                        it.copy(
                            items = it.items + newer,
                            reachedNewest = newer.isEmpty(),
                        )
                    }
                }
            loadingNewer = false
        }
    }

    private fun updateItem(messageId: Long, transform: (ViewerItem) -> ViewerItem) {
        _state.update { state ->
            if (state.items.none { it.messageId == messageId }) return@update state
            state.copy(items = state.items.map { if (it.messageId == messageId) transform(it) else it })
        }
    }

    /** Surovou příčinu do logu, uživateli naše věta. Server řekl ne — očekávané selhání, proto `w`. */
    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }

    private fun ChatMessage.toViewerItem(): ViewerItem? {
        val story = this.media as? MessageMedia.Story
        val media = when (val media = media) {
            is MessageMedia.Photo, is MessageMedia.Video -> media
            is MessageMedia.Document -> media.asViewerMedia() ?: return null
            // Sdílený příběh je fotka nebo video; prohlížeč ukáže to, popiskem je text příběhu.
            is MessageMedia.Story -> media.content?.takeIf { it is MessageMedia.Photo || it is MessageMedia.Video }
                ?: return null
            else -> return null
        }
        return ViewerItem(
            messageId = id,
            media = media,
            caption = story?.caption ?: text,
            isOutgoing = isOutgoing,
            senderName = senderName,
            timestamp = timestamp,
            reactions = reactions,
            fileName = this.media?.originalFileName,
        )
    }

    /** Uživatel zavírá prohlížeč (gestem, křížkem, tlačítkem Zpět). */
    fun onDismiss() = selfDestruct.onDismiss()

    override fun onCleared() = selfDestruct.onCleared()


    fun focusShown() {
        _state.update { it.copy(focusMessageId = null) }
    }

    private companion object {
        /** Kolik fotek se dotahuje najednou na každou stranu. */
        const val PAGE_SIZE = 20

        /** Jak blízko okraje načteného výřezu se začne dotahovat další stránka. */
        const val PRELOAD_DISTANCE = 3
    }
}
