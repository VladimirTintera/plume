package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.telegram.POLL_EXPLANATION_MEDIA
import eu.tintera.plume.core.telegram.POLL_QUESTION_MEDIA
import eu.tintera.plume.core.telegram.PollAttachment
import eu.tintera.plume.core.telegram.attachmentAt
import eu.tintera.plume.core.telegram.PhotoPosition
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_photo_load_failed
import eu.tintera.plume.resources.media_profile_photos_none
import eu.tintera.plume.resources.story_unavailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Zdroje prohlížeče, které nejsou fotky a videa chatu: příloha ankety, médium článku, příběh,
 * reklama a profilové fotky. Každý je jediná stránka (profilovky výjimkou) bez listování.
 *
 * Část [MediaViewerViewModel] — ten podle routy zavolá jeden z `load…` a deleguje na ni.
 */
internal class ViewerSources(
    private val chatId: Long,
    private val messageId: Long,
    private val pollMedia: Int,
    private val articleMedia: Int,
    private val storyId: Int,
    private val repository: ConversationRepository,
    private val profileRepository: ProfileRepository,
    private val state: MutableStateFlow<MediaViewerState>,
    private val appScope: CoroutineScope,
    private val logger: Logger,
) {
    /**
     * Příloha ankety: jediná stránka, bez listování a bez akcí. Fotky v anketě mezi fotkami chatu
     * nejsou (`SearchMessagesFilterPhotoAndVideo` je nenajde), a pořadí „N z M" by se počítalo
     * mezi fotkami, kam nepatří — stejně jako u souboru.
     */
    suspend fun loadPollMedia() {
        repository.message(chatId, messageId)
            .onSuccess { message ->
                val poll = message.poll
                val media = poll?.attachmentAt(pollMedia)?.let { (it as? PollAttachment.Media)?.media }
                val shown = when (media) {
                    is MessageMedia.Photo, is MessageMedia.Video -> media
                    is MessageMedia.Document -> media.asViewerMedia()
                    else -> null
                }
                val caption = when {
                    poll == null -> ""
                    pollMedia == POLL_QUESTION_MEDIA -> poll.question
                    pollMedia == POLL_EXPLANATION_MEDIA -> poll.quiz?.explanation.orEmpty()
                    else -> poll.options.firstOrNull { it.index == pollMedia }?.text.orEmpty()
                }
                val item = shown?.let {
                    ViewerItem(
                        messageId = message.id,
                        media = it,
                        caption = caption,
                        isOutgoing = message.isOutgoing,
                        senderName = message.senderName,
                        timestamp = message.timestamp,
                        fileName = media?.originalFileName,
                    )
                }
                state.update { it.singlePage(item) }
            }
            .onFailure { failure ->
                logger.w(failure) { "Příloha ankety $messageId/$pollMedia se nepodařila načíst." }
                state.update {
                    it.copy(loading = false, error = failure.userMessage(Res.string.media_photo_load_failed))
                }
            }
    }

    /**
     * Médium článku: jediná stránka bez listování a bez akcí, ze stejného důvodu jako příloha
     * ankety. Napřed z uložené zprávy (lokálně, hned — let z bubliny má kam dosednout); celý
     * článek (`fullArticle`, dotaz na server) jen tehdy, když médium leží až v části, kterou TDLib
     * u dlouhého článku neposlal.
     */
    suspend fun loadArticleMedia() {
        val local = repository.message(chatId, messageId).getOrNull()
            ?.takeIf { message -> message.article?.media.orEmpty().any { it.index == articleMedia } }
        (local?.let { Result.success(it) } ?: repository.fullArticle(chatId, messageId))
            .onSuccess { message ->
                val anchor = message.article?.media?.firstOrNull { it.index == articleMedia }
                val shown = when (val media = anchor?.media) {
                    is MessageMedia.Photo, is MessageMedia.Video -> media
                    else -> null
                }
                val item = shown?.let {
                    ViewerItem(
                        messageId = message.id,
                        media = it,
                        caption = anchor?.caption.orEmpty(),
                        isOutgoing = message.isOutgoing,
                        senderName = message.senderName,
                        timestamp = message.timestamp,
                        fileName = null,
                    )
                }
                state.update { it.singlePage(item) }
            }
            .onFailure { failure ->
                logger.w(failure) { "Médium článku $messageId/$articleMedia se nepodařilo načíst." }
                state.update {
                    it.copy(loading = false, error = failure.userMessage(Res.string.media_photo_load_failed))
                }
            }
    }

    /**
     * Příběh podle autora a id (odpověď na příběh, odkaz na příběh): jediná stránka bez
     * listování a bez akcí, jako příloha ankety. Zpráva, ke které by patřil, není — reagovat,
     * přeposlat ani smazat se odsud nedá. Konverzace sem posílá jen příběh s obsahem; kdyby
     * mezitím vypršel, prohlížeč to řekne místo prázdné stránky.
     */
    suspend fun loadStory() {
        val story = repository.story(chatId, storyId)
        val item = story.content
            ?.takeIf { it is MessageMedia.Photo || it is MessageMedia.Video }
            ?.let {
                ViewerItem(
                    // Stránka není zpráva; klíč je id z routy (0), na kterém pager startuje.
                    messageId = messageId,
                    media = it,
                    caption = story.caption,
                    isOutgoing = false,
                    senderName = story.posterName,
                    timestamp = story.postedAt,
                )
            }
        state.update { it.singlePage(item, missing = Res.string.story_unavailable) }
    }

    /**
     * Médium reklamy (video na celé obrazovce): jediná stránka bez listování a bez akcí, jako
     * příloha ankety. Reklama v historii chatu není; seznam reklam drží TDLib pět minut v keši,
     * takže druhý dotaz vrátí tutéž reklamu se stejným id, aniž by šel na server. Pod snímkem
     * je tlačítko reklamy ([MediaViewerState.sponsored], [openSponsoredLink]).
     */
    suspend fun loadSponsored() {
        repository.sponsoredMessages(chatId)
            .onSuccess { ads ->
                val ad = ads.firstOrNull { it.messageId == messageId }
                val item = ad?.media
                    ?.takeIf { it is MessageMedia.Photo || it is MessageMedia.Video }
                    ?.let {
                        ViewerItem(
                            messageId = messageId,
                            media = it,
                            caption = ad.text,
                            isOutgoing = false,
                            senderName = ad.title,
                            timestamp = 0,
                        )
                    }
                state.update {
                    it.singlePage(item).copy(
                        sponsored = ad?.takeIf { item != null }?.let { ViewerSponsored(it.buttonText, it.url, it.isRecommended) },
                    )
                }
            }
            .onFailure { failure ->
                logger.w(failure) { "Reklama $messageId se nepodařila načíst." }
                state.update {
                    it.copy(loading = false, error = failure.userMessage(Res.string.media_photo_load_failed))
                }
            }
    }

    /**
     * Tlačítko reklamy na celé obrazovce: kliknutí se hlásí s `fromFullscreen` a vrátí se odkaz,
     * který otevře konverzace pod prohlížečem. Hlášení jede v [appScope] — prohlížeč se hned
     * zavírá a [scope] by ho zrušil.
     */
    fun openSponsoredLink(): String? {
        val sponsored = state.value.sponsored ?: return null
        appScope.launch {
            repository.reportSponsoredClick(chatId, messageId, fromFullscreen = true)
                .onFailure { logger.w(it) { "Kliknutí na reklamu $messageId se nepodařilo nahlásit." } }
        }
        return sponsored.url
    }

    /**
     * Historie profilových fotek chatu (ťuknutí na fotku v profilu). Pager jde od nejstarší
     * k nejnovější jako u fotek chatu, takže se otevírá vpravo na té, kterou chat má teď.
     *
     * Stránka je fotka, ne zpráva: klíčem je id fotky, popisek žádný a z akcí jen uložení
     * a sdílení — reagovat, přeposlat ani smazat se profilovka odsud nedá.
     */
    suspend fun loadProfilePhotos() {
        val own = profileRepository.isOwnAccount(chatId)
        // Vlastní fotky se nehlásí; cizí jen tam, kde to TDLib dovolí (`canBeReported`).
        val reportable = !own && profileRepository.canReportPhotos(chatId)
        profileRepository.profilePhotos(chatId)
            .onSuccess { photos ->
                val items = photos.asReversed().map { photo ->
                    ViewerItem(
                        messageId = photo.id,
                        media = photo.media,
                        caption = "",
                        isOutgoing = false,
                        senderName = null,
                        timestamp = photo.addedDate,
                    )
                }
                state.update {
                    it.copy(
                        items = items,
                        initialMessageId = items.lastOrNull()?.messageId ?: it.initialMessageId,
                        initialPosition = items.size.takeIf { size -> size > 0 }?.let { size -> PhotoPosition(size, size) },
                        actions = items.associate { item -> item.messageId to PROFILE_PHOTO_ACTIONS },
                        ownProfilePhotos = own,
                        reportablePhotos = if (reportable) {
                            photos.mapNotNull { photo -> photo.reportFileId?.let { photo.id to it } }.toMap()
                        } else {
                            emptyMap()
                        },
                        reachedOldest = true,
                        reachedNewest = true,
                        loading = false,
                        error = if (items.isEmpty()) UiText(Res.string.media_profile_photos_none) else null,
                    )
                }
            }
            .onFailure { failure ->
                logger.w(failure) { "Profilové fotky chatu $chatId se nepodařilo načíst." }
                state.update {
                    it.copy(loading = false, error = failure.userMessage(Res.string.media_photo_load_failed))
                }
            }
    }

    private companion object {
        /**
         * Profilovka jde uložit a sdílet, jako v oficiálních klientech; ochranu obsahu jako
         * zprávy v kanálu nemá.
         */
        val PROFILE_PHOTO_ACTIONS = MessageActions(
            canReply = false,
            canCopy = false,
            canDeleteForSelf = false,
            canDeleteForAll = false,
            canEdit = false,
            canPin = false,
            canForward = false,
            canSave = true,
        )
    }
}
