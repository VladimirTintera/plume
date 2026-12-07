package eu.tintera.plume.features.conversation

import eu.tintera.plume.features.writingstyle.WritingStyleSheet
import eu.tintera.plume.resources.menu_select
import eu.tintera.plume.core.settings.ExpressionMode
import eu.tintera.plume.core.telegram.MediaReplacement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import org.jetbrains.compose.resources.pluralStringResource
import eu.tintera.plume.core.telegram.ChatExportKind
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.location.liveLocationSharingSupported
import eu.tintera.plume.core.location.rememberDeviceLocation
import eu.tintera.plume.core.telegram.MessageSchedule
import eu.tintera.plume.core.telegram.SendOptions
import eu.tintera.plume.core.ui.EmbeddedMediaSelection
import eu.tintera.plume.core.ui.rememberEmbeddedMediaSelection
import eu.tintera.plume.core.telegram.GifItem
import eu.tintera.plume.core.telegram.StickerItem
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.confirm
import eu.tintera.plume.core.ui.reject
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.chat_import_attach_instead
import eu.tintera.plume.resources.chat_import_files
import eu.tintera.plume.resources.chat_import_confirm
import eu.tintera.plume.resources.chat_import_not_here_group
import eu.tintera.plume.resources.chat_import_not_here_private
import eu.tintera.plume.resources.chat_import_title
import eu.tintera.plume.resources.chat_import_title_group
import eu.tintera.plume.resources.replies_block_report_spam
import eu.tintera.plume.resources.replies_block_delete_all
import eu.tintera.plume.resources.replies_block_delete_message
import eu.tintera.plume.resources.replies_block_text
import eu.tintera.plume.resources.replies_block_title
import eu.tintera.plume.resources.menu_block_sender
import eu.tintera.plume.resources.block_24dp
import eu.tintera.plume.core.ui.DialogCheckRow
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.resources.conversation_location_title
import eu.tintera.plume.resources.conversation_schedule_past
import eu.tintera.plume.resources.conversation_schedule_time
import eu.tintera.plume.resources.remind_time
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/**
 * Co je nad konverzací otevřené po ťuknutí v obrazovce: výběry samolepek, galerie a místa,
 * plánování, efekty, náhled přílohy, seznam připnutých. Dialogy, které otevírá stav ViewModelu
 * (`state.sheet`, `state.dialog`…), sem nepatří — ty si řídí ViewModel sám.
 *
 * Jeden držák místo deseti proměnných v [ConversationScreen]: ta bývala v dexu na hraně registrů
 * (dnes jich má kolem 90 z 255) a každá `var … by rememberSaveable` v ní stála registry navíc.
 *
 * **Otočení přežijí jen příznaky, které ho přežívaly dřív** (ukládá je [Saver]). Plánování
 * a výběr efektu se zapomenou: [ScheduleTarget] nese samolepku nebo GIF, které uložit nejde,
 * a den bez cíle nedává smysl.
 */
@Stable
internal class ConversationSheets {
    var stickerPicker by mutableStateOf(false)
    var mediaPicker by mutableStateOf(false)

    /** Galerie pro výměnu fotky nebo videa při úpravě zprávy (jen kde je vestavěná). */
    var replacementPicker by mutableStateOf(false)

    /** Výběr GIFů pro výměnu GIFu při úpravě zprávy. */
    var gifReplacement by mutableStateOf(false)
    var locationPicker by mutableStateOf(false)
    var livePeriod by mutableStateOf(false)

    /** Příloha nad polem otevřená v náhledu; `null` = zavřený. */
    var previewAttachmentIndex by mutableStateOf<Int?>(null)

    /** Sada otevřená ťuknutím na samolepku v konverzaci. */
    var openStickerSetId by mutableStateOf<Long?>(null)

    /** Všechny připnuté zprávy (ťuknutí na seznam v pruhu připnutých). */
    var allPinned by mutableStateOf(false)

    /** Plánování: napřed den, pak čas. Cíl je rozepsaná zpráva, nebo naplánovaná k přeplánování. */
    var scheduleTarget by mutableStateOf<ScheduleTarget?>(null)
    var scheduleDay by mutableStateOf<Long?>(null)
    var effectPicker by mutableStateOf(false)

    companion object {
        val Saver: Saver<ConversationSheets, Any> = listSaver(
            save = {
                listOf(
                    it.stickerPicker, it.mediaPicker, it.locationPicker, it.livePeriod,
                    it.previewAttachmentIndex, it.openStickerSetId, it.allPinned,
                )
            },
            restore = { saved ->
                ConversationSheets().apply {
                    stickerPicker = saved[0] as Boolean
                    mediaPicker = saved[1] as Boolean
                    locationPicker = saved[2] as Boolean
                    livePeriod = saved[3] as Boolean
                    previewAttachmentIndex = saved[4] as Int?
                    openStickerSetId = saved[5] as Long?
                    allPinned = saved[6] as Boolean
                }
            },
        )
    }
}

@Composable
internal fun rememberConversationSheets(): ConversationSheets =
    rememberSaveable(saver = ConversationSheets.Saver) { ConversationSheets() }

/**
 * Dialogy a sheety nad konverzací — ty z ťuknutí v obrazovce ([sheets]) i ty, které otevírá
 * stav ViewModelu. Sheety jsou vlastní okna, takže na místě v kompozici nezáleží.
 */
@Composable
internal fun ConversationDialogs(
    state: ConversationState,
    viewModel: ConversationViewModel,
    sheets: ConversationSheets,
    composer: ComposerDraft,
    mediaSelection: EmbeddedMediaSelection,
    summary: ChatSummaryViewModel,
    startSummary: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var draft by composer
    /** Poslední otevřená část výběru — uložená v nastavení, takže platí i po restartu aplikace. */
    val expressionMode by viewModel.expressionMode.collectAsStateWithLifecycle()
    val summaryState by summary.state.collectAsStateWithLifecycle()
    val summarySourceState by summary.source.collectAsStateWithLifecycle()

    /*
     * Výměna přílohy má VLASTNÍ paměť výběru: zaškrtnutí patří vyměňované fotce, ne přílohám nad
     * polem — se společnou by se v galerii ukázaly zaškrtnuté přílohy rozepsané zprávy.
     */
    val replacementSelection = rememberEmbeddedMediaSelection()
    if (sheets.replacementPicker) {
        MediaPickerSheet(
            selection = replacementSelection,
            pickedPaths = listOfNotNull((state.editReplacement as? MediaReplacement.File)?.attachment?.path),
            allowPhotos = state.content.photos,
            allowVideos = state.content.videos,
            onPicked = viewModel::replaceEditMedia,
            // Odznačená nová příloha = zpátky k původní.
            onUnpicked = { viewModel.keepEditMedia() },
            onError = viewModel::reportError,
            onDismiss = { sheets.replacementPicker = false },
            single = true,
        )
    }

    if (sheets.mediaPicker) {
        MediaPickerSheet(
            selection = mediaSelection,
            pickedPaths = state.attachments.map { state.galleryPath(it.path) },
            allowPhotos = state.content.photos,
            allowVideos = state.content.videos,
            onPicked = viewModel::addAttachments,
            onUnpicked = viewModel::removeAttachments,
            onError = viewModel::reportError,
            onDismiss = { sheets.mediaPicker = false },
        )
    }

    state.sheet<ContactPicker>()?.let { picker ->
        ContactPickerSheet(
            picker = picker,
            onQueryChange = viewModel::searchContacts,
            onPick = viewModel::pickContact,
            onDismiss = viewModel::dismissContactPicker,
        )
    }

    state.sheet<RecentFilesSheet>()?.let { sheet ->
        RecentFilesPicker(
            sheet = sheet,
            onQueryChange = viewModel::searchRecentFiles,
            onToggle = viewModel::toggleRecentFile,
            onSend = {
                haptics.confirm()
                viewModel.sendRecentFiles()
            },
            onDismiss = viewModel::dismissRecentFiles,
        )
    }

    state.dialog<ConversationDialog.ShareContact>()?.contact?.let { contact ->
        ContactConfirmDialog(
            contact = contact,
            onConfirm = {
                haptics.confirm()
                viewModel.confirmContact()
            },
            onDismiss = viewModel::cancelContact,
        )
    }

    if (sheets.locationPicker) {
        PlacePickerHost(
            searcher = viewModel.places,
            title = stringResource(Res.string.conversation_location_title),
            onPick = { place ->
                sheets.locationPicker = false
                haptics.confirm()
                viewModel.sendLocation(place)
            },
            onDismiss = { sheets.locationPicker = false },
            autoFocusSearch = false,
            // Živou polohu jen tam, kde ji platforma umí posouvat, a ne v kanálu — příspěvek
            // kanálu s polohou, která se hýbe, oficiální klienti nenabízejí.
            onShareLive = {
                sheets.locationPicker = false
                sheets.livePeriod = true
            }.takeIf { liveLocationSharingSupported && state.info?.isChannel != true },
        )
    }

    // Přesná: živá poloha se sleduje na mapě, kilometrová přesnost by z ní udělala šum.
    val liveLocation = rememberDeviceLocation(precise = true)
    state.dialog<ConversationDialog.ProximityAlert>()?.prompt?.let { prompt ->
        ProximityAlertSheet(
            currentRadius = prompt.currentRadius,
            onPick = viewModel::setProximityAlert,
            onDismiss = viewModel::dismissProximityAlert,
        )
    }
    if (sheets.livePeriod) {
        LiveLocationPeriodSheet(
            onPick = { period ->
                sheets.livePeriod = false
                haptics.confirm()
                liveLocation.request { point -> viewModel.shareLiveLocation(point, period) }
            },
            onDismiss = { sheets.livePeriod = false },
        )
    }

    if (sheets.gifReplacement) {
        // Tentýž výběr jako při psaní, jen s GIFy: GIF se vyměňuje zase GIFem.
        StickerPickerSheet(
            mode = ExpressionMode.Gifs,
            onModeChange = {},
            stickersAvailable = true,
            draft = TextFieldValue(),
            onDraftEdit = {},
            onPick = {},
            chatId = viewModel.chatId,
            onPickGif = { gif ->
                sheets.gifReplacement = false
                viewModel.replaceEditGif(gif)
            },
            onDismiss = { sheets.gifReplacement = false },
            modes = listOf(ExpressionMode.Gifs),
            // GIF se tu vybírá, neposílá — odejde až s uložením úpravy.
            pickLabel = Res.string.menu_select,
        )
    }

    if (sheets.stickerPicker) {
        StickerPickerSheet(
            mode = expressionMode,
            onModeChange = viewModel::setExpressionMode,
            // Při úpravě zprávy jen emoji: samolepku do upravované zprávy vložit nejde.
            stickersAvailable = state.editing == null && state.content.stickers,
            draft = draft,
            // Úprava z výběru emoji je psaní jako každé jiné: ukládá koncept i hlásí „píše…".
            onDraftEdit = {
                draft = it
                viewModel.onDraftChanged(composer.composed)
            },
            draftFormats = composer.formats,
            onCustomEmoji = {
                composer.insertCustomEmoji(it.emoji, it.id)
                viewModel.onDraftChanged(composer.composed)
            },
            onPick = { sticker ->
                sheets.stickerPicker = false
                haptics.confirm()
                viewModel.sendSticker(sticker)
            },
            sendMenu = sendMenuOffer(state).copy(effects = false),
            onPickWith = { sticker, choice ->
                sheets.stickerPicker = false
                when (choice) {
                    SendMenuChoice.Silent -> {
                        haptics.confirm()
                        viewModel.sendSticker(sticker, SendOptions(silent = true))
                    }
                    SendMenuChoice.WhenOnline -> {
                        haptics.confirm()
                        viewModel.sendSticker(sticker, SendOptions(schedule = MessageSchedule.WhenOnline))
                    }
                    SendMenuChoice.Schedule -> sheets.scheduleTarget = ScheduleTarget.Sticker(sticker)
                }
            },
            chatId = viewModel.chatId,
            onPickGif = { gif ->
                sheets.stickerPicker = false
                haptics.confirm()
                viewModel.sendGif(gif)
            },
            onPickGifWith = { gif, choice ->
                sheets.stickerPicker = false
                when (choice) {
                    SendMenuChoice.Silent -> {
                        haptics.confirm()
                        viewModel.sendGif(gif, SendOptions(silent = true))
                    }
                    SendMenuChoice.WhenOnline -> {
                        haptics.confirm()
                        viewModel.sendGif(gif, SendOptions(schedule = MessageSchedule.WhenOnline))
                    }
                    SendMenuChoice.Schedule -> sheets.scheduleTarget = ScheduleTarget.Gif(gif)
                }
            },
            onDismiss = { sheets.stickerPicker = false },
        )
    }

    // Sada z odkazu `t.me/addstickers/…` otevře týž sheet jako ťuknutí na samolepku.
    LaunchedEffect(state.openStickerSet) {
        val setId = state.openStickerSet ?: return@LaunchedEffect
        viewModel.consumeOpenStickerSet()
        sheets.openStickerSetId = setId
    }

    // Styl psaní z odkazu: náhled s příkladem a „Přidat". Otevřený drží obrazovka, ne ViewModel
    // (viz „Otevřený sheet je stav obrazovky").
    var writingStyle by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.openWritingStyle) {
        val name = state.openWritingStyle ?: return@LaunchedEffect
        viewModel.consumeOpenWritingStyle()
        writingStyle = name
    }
    writingStyle?.let { name -> WritingStyleSheet(name = name, onDismiss = { writingStyle = null }) }

    state.memberPicker?.let { picker ->
        MemberPickerSheet(
            picker = picker,
            onQueryChange = viewModel::onMemberQuery,
            onPick = viewModel::setSearchSender,
            onDismiss = viewModel::closeMemberPicker,
        )
    }

    state.sheet<InviteSheetState>()?.let { invite ->
        InviteSheet(invite = invite, onJoin = viewModel::joinInvite, onDismiss = viewModel::dismissInvite)
    }

    state.sheet<FolderInviteSheetState>()?.let { invite ->
        FolderInviteSheet(
            invite = invite,
            onToggle = viewModel::toggleFolderInviteChat,
            onAdd = viewModel::addFolderInvite,
            onDismiss = viewModel::dismissFolderInvite,
        )
    }

    state.dialog<ConversationDialog.BotLogin>()?.request?.let { request ->
        LoginUrlDialog(prompt = request.prompt, onConfirm = viewModel::confirmLogin, onDismiss = viewModel::dismissLogin)
    }
    state.dialog<ConversationDialog.WebLogin>()?.login?.let { login ->
        LoginUrlDialog(
            prompt = login.prompt,
            onConfirm = viewModel::confirmExternalLogin,
            onDismiss = viewModel::dismissExternalLogin,
        )
    }

    state.dialog<ConversationDialog.ConfirmLink>()?.url?.let { url ->
        OpenLinkDialog(url = url, onOpen = viewModel::openConfirmedLink, onDismiss = viewModel::dismissLink)
    }

    state.dialog<ConversationDialog.LoginWarning>()?.kind?.let { kind ->
        LoginLinkWarningDialog(kind = kind, onDismiss = viewModel::dismissLoginWarning)
    }

    state.dialog<ConversationDialog.DeepLink>()?.info?.let { info ->
        DeepLinkInfoDialog(info = info, onLinkClick = viewModel::openDeepLinkInfoLink, onDismiss = viewModel::dismissDeepLinkInfo)
    }

    if (state.dialog is ConversationDialog.DeclineSuggestedPost) {
        DeclineSuggestedPostDialog(
            onConfirm = viewModel::declineSuggestedPost,
            onDismiss = viewModel::cancelDeclineSuggestedPost,
        )
    }

    state.dialog<ConversationDialog.BotAlert>()?.text?.let { text ->
        BotAlertDialog(text = text, onDismiss = viewModel::dismissBotAlert)
    }

    if (state.dialog == ConversationDialog.SharePhone) {
        SharePhoneDialog(onShare = viewModel::sharePhone, onDismiss = viewModel::dismissSharePhone)
    }
    // Přesná: bot polohou volá taxi nebo kurýra, kilometrová přesnost tam nic neřekne.
    val keyboardLocation = rememberDeviceLocation(precise = true)
    if (state.dialog == ConversationDialog.ShareLocation) {
        ShareLocationDialog(
            onShare = {
                viewModel.dismissShareLocation()
                keyboardLocation.request(viewModel::sendKeyboardLocation)
            },
            onDismiss = viewModel::dismissShareLocation,
        )
    }

    sheets.openStickerSetId?.let { setId ->
        StickerSetSheet(
            setId = setId,
            onPick = { sticker ->
                sheets.openStickerSetId = null
                haptics.confirm()
                viewModel.sendSticker(sticker)
            },
            onDismiss = { sheets.openStickerSetId = null },
        )
    }

    if (summaryState != ChatSummaryState.Idle) {
        // Porovnání modelů se čte až s otevřeným sheetem — bez něj nemá kde být vidět.
        val comparison by summary.comparison.collectAsStateWithLifecycle()
        val canCompare by summary.canCompare.collectAsStateWithLifecycle()
        val mainProvider by summary.mainProvider.collectAsStateWithLifecycle()
        ChatSummarySheet(
            state = summaryState,
            source = summarySourceState,
            onRetry = { summary.retry(startSummary) },
            onDismiss = summary::dismiss,
            comparison = comparison,
            canCompare = canCompare,
            onCompare = summary::compare,
            mainProvider = mainProvider,
        )
    }

    state.sheet<ChatImportOffer>()?.let { offer ->
        ChatImportDialog(
            offer,
            onConfirm = viewModel::confirmChatImport,
            onAttachInstead = viewModel::attachChatExportInstead,
            onDismiss = viewModel::dismissChatImport,
        )
    }

    state.dialog<ConversationDialog.BlockFromReplies>()?.messageId?.let {
        RepliesBlockDialog(
            onConfirm = viewModel::confirmBlockFromReplies,
            onDismiss = viewModel::dismissBlockFromReplies,
        )
    }

    state.sheet<MessageInfoSheet>()?.let { sheet ->
        MessageInfoSheet(
            sheet = sheet,
            onCopyLink = viewModel::copyMessageLink,
            onDismiss = viewModel::dismissMessageInfo,
            onOpenAuthor = viewModel::openMessageAuthor,
            onOpenStatistics = { viewModel.openPostStatistics(sheet.message.id) },
        )
    }

    state.sheet<TranslationSheet>()?.let { sheet ->
        TranslationSheet(
            sheet = sheet,
            onCopy = viewModel::copyTranslation,
            onLanguageChange = viewModel::changeTranslationLanguage,
            onDismiss = viewModel::dismissTranslation,
            onOnDeviceChange = viewModel::setTranslateOnDevice,
            onDownload = viewModel::downloadTranslationModels,
            onServer = viewModel::translateOnServer,
        )
    }

    state.sheet<SelectTextSheet>()?.message?.let { message ->
        SelectTextSheet(message = message, onDismiss = viewModel::dismissTextSelection)
    }

    state.sheet<ReactionDetails>()?.let { details ->
        ReactionDetailsSheet(
            details = details,
            onFilter = viewModel::filterReactionDetails,
            onDismiss = viewModel::dismissReactionDetails,
            onDeleteFrom = viewModel::deleteReactionsFrom,
            onReportFrom = viewModel::reportReactionsFrom,
        )
    }

    if (state.dialog is ConversationDialog.AddPollOption) {
        AddPollOptionDialog(
            chatId = viewModel.chatId,
            places = viewModel.places,
            onConfirm = viewModel::addPollOption,
            onError = viewModel::reportError,
            onDismiss = viewModel::dismissAddPollOption,
        )
    }

    state.dialog<ConversationDialog.AddChecklistTask>()?.let { adding ->
        AddChecklistTaskDialog(
            maxLength = adding.maxLength,
            onConfirm = viewModel::addChecklistTask,
            onDismiss = viewModel::dismissAddChecklistTask,
        )
    }

    state.sheet<GiveawaySheet>()?.let { sheet ->
        GiveawayStatusSheet(
            sheet = sheet,
            onCopyCode = viewModel::copyGiftCode,
            onDismiss = viewModel::dismissGiveaway,
        )
    }

    state.sheet<PollVotersSheet>()?.messageId?.let { messageId ->
        state.messages.firstOrNull { it.id == messageId }?.poll?.let { poll ->
            PollVotersSheet(
                chatId = viewModel.chatId,
                messageId = messageId,
                poll = poll,
                onOpenVoter = viewModel::openPollVoter,
                onDismiss = viewModel::dismissPollVoters,
            )
        }
    }

    if (state.dialog is ConversationDialog.StopPoll) {
        StopPollDialog(onConfirm = viewModel::confirmStopPoll, onDismiss = viewModel::cancelStopPoll)
    }

    state.dialog<ConversationDialog.DeletePollOption>()?.pending?.let { pending ->
        DeletePollOptionDialog(text = pending.text, onConfirm = viewModel::confirmDeletePollOption, onDismiss = viewModel::cancelDeletePollOption)
    }


    state.dialog<ConversationDialog.Pin>()?.pending?.let { pending ->
        PinMessageDialog(
            pending = pending,
            partnerName = state.partnerTitle,
            onConfirm = viewModel::confirmPin,
            onDismiss = viewModel::cancelPin,
        )
    }

    state.dialog<ConversationDialog.Delete>()?.pending?.let { pending ->
        MessageDeleteDialog(
            pending = pending,
            partnerName = state.partnerTitle,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }

    state.sheet<ReplyThreadSheet>()?.let { sheet ->
        ReplyThreadSheet(
            sheet = sheet,
            partnerName = state.partnerTitle,
            onPick = viewModel::pickReplyThreadMessage,
            onScanMore = viewModel::scanReplyThreadMore,
            onDismiss = viewModel::closeReplyThread,
        )
    }

    state.sheet<ScheduledSheet>()?.messages?.let { scheduled ->
        ScheduledMessagesSheet(
            messages = scheduled,
            onSendNow = { message -> viewModel.reschedule(message.id, null) },
            onReschedule = { message -> sheets.scheduleTarget = ScheduleTarget.Existing(message.id) },
            onDelete = { message -> viewModel.deleteScheduled(message.id) },
            onDismiss = viewModel::closeScheduled,
        )
    }


    state.sheet<RemindRequest>()?.let { request ->
        val messageId = request.messageId
        RemindSheet(
            suggested = request.suggestedAt,
            suggesting = request.suggesting,
            fromModel = request.fromModel,
            onRemind = { at ->
                haptics.confirm()
                viewModel.remind(messageId, at)
            },
            // Přesný čas jde týmiž dialogy jako plánování zprávy.
            onPickTime = {
                viewModel.closeRemind()
                sheets.scheduleTarget = ScheduleTarget.Reminder(messageId)
            },
            onDismiss = viewModel::closeRemind,
        )
    }

    if (sheets.scheduleTarget != null && sheets.scheduleDay == null) {
        FutureDayDialog(
            now = Clock.System.now().epochSeconds,
            maxAheadSeconds = MAX_SCHEDULE_AHEAD_SECONDS,
            onPick = { day -> sheets.scheduleDay = day },
            onDismiss = {
                // Hlasovka čekala pozastavená; bez času se nahrává dál.
                if (sheets.scheduleTarget == ScheduleTarget.Voice) viewModel.resumeRecording()
                sheets.scheduleTarget = null
            },
        )
    }
    val target = sheets.scheduleTarget
    val day = sheets.scheduleDay
    if (target != null && day != null) {
        TimeOfDayDialog(
            title = stringResource(
                if (target is ScheduleTarget.Reminder) Res.string.remind_time else Res.string.conversation_schedule_time,
            ),
            // Nabídne se za hodinu od teď — nejčastěji se plánuje „na později dnes".
            initial = Clock.System.now().epochSeconds + SCHEDULE_DEFAULT_AHEAD_SECONDS,
            onPick = { hour, minute ->
                sheets.scheduleTarget = null
                sheets.scheduleDay = null
                val at = closeDateOf(day, hour, minute, TimeZone.currentSystemDefault())
                if (!scheduleValid(at, Clock.System.now().epochSeconds)) {
                    haptics.reject()
                    viewModel.reportError(UiText(Res.string.conversation_schedule_past))
                    if (target == ScheduleTarget.Voice) viewModel.resumeRecording()
                    return@TimeOfDayDialog
                }
                val schedule = MessageSchedule.At(at)
                when (target) {
                    ScheduleTarget.Draft -> {
                        haptics.confirm()
                        viewModel.send(composer.sending, SendOptions(schedule = schedule))
                        draft = TextFieldValue()
                    }
                    ScheduleTarget.Voice -> {
                        haptics.confirm()
                        viewModel.sendRecording(SendOptions(schedule = schedule))
                    }
                    is ScheduleTarget.Existing -> viewModel.reschedule(target.messageId, schedule)
                    is ScheduleTarget.Reminder -> {
                        haptics.confirm()
                        viewModel.remind(target.messageId, at)
                    }
                    is ScheduleTarget.Sticker -> {
                        haptics.confirm()
                        viewModel.sendSticker(target.sticker, SendOptions(schedule = schedule))
                    }
                    is ScheduleTarget.Gif -> {
                        haptics.confirm()
                        viewModel.sendGif(target.gif, SendOptions(schedule = schedule))
                    }
                }
            },
            onDismiss = {
                if (sheets.scheduleTarget == ScheduleTarget.Voice) viewModel.resumeRecording()
                sheets.scheduleTarget = null
                sheets.scheduleDay = null
            },
        )
    }

    if (sheets.effectPicker) {
        val effects by viewModel.effectChoices.collectAsStateWithLifecycle()
        EffectPickerSheet(
            effects = effects,
            onPick = { effect ->
                sheets.effectPicker = false
                haptics.confirm()
                viewModel.send(composer.sending, SendOptions(effectId = effect.id))
                draft = TextFieldValue()
            },
            onDismiss = { sheets.effectPicker = false },
        )
    }

    if (sheets.allPinned && state.pinned.isNotEmpty()) {
        PinnedMessagesSheet(
            messages = state.pinned,
            canUnpin = state.canUnpin,
            onOpen = { message -> viewModel.jumpToMessage(message.id, anchor = ScrollAnchor.Top) },
            onUnpin = viewModel::unpin,
            onUnpinAll = viewModel::unpinAll,
            onDismiss = { sheets.allPinned = false },
        )
    }
}

/** Co se plánuje: rozepsaná zpráva z pole, nebo už naplánovaná, které se mění čas. */
internal sealed interface ScheduleTarget {
    data object Draft : ScheduleTarget

    /** Nahrávaná hlasovka, po dobu výběru času pozastavená. */
    data object Voice : ScheduleTarget
    data class Existing(val messageId: Long) : ScheduleTarget

    /** Připomínka zprávy (`RemindSheet` → „Vybrat datum a čas"). */
    data class Reminder(val messageId: Long) : ScheduleTarget

    /** Samolepka z výběru, naplánovaná z nabídky u podržené samolepky. */
    data class Sticker(val sticker: StickerItem) : ScheduleTarget

    /** GIF z výběru, naplánovaný z nabídky u podrženého GIFu. */
    data class Gif(val gif: GifItem) : ScheduleTarget
}

/** Výchozí čas ve výběru hodiny při plánování: za hodinu od teď. */
private const val SCHEDULE_DEFAULT_AHEAD_SECONDS = 60L * 60

/**
 * Zablokování odesílatele z chatu Odpovědi. Smazat zprávu je zaškrtnuté předem (kdo blokuje,
 * zprávu nechce), smazat vše od něj a nahlásit spam ne — to jsou silnější kroky.
 */
@Composable
private fun RepliesBlockDialog(
    onConfirm: (deleteMessage: Boolean, deleteAll: Boolean, reportSpam: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var deleteMessage by rememberSaveable { mutableStateOf(true) }
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    var reportSpam by rememberSaveable { mutableStateOf(false) }
    ConfirmDialog(
        title = stringResource(Res.string.replies_block_title),
        text = stringResource(Res.string.replies_block_text),
        confirmLabel = stringResource(Res.string.menu_block_sender),
        onConfirm = { onConfirm(deleteMessage, deleteAll, reportSpam) },
        onDismiss = onDismiss,
        icon = Res.drawable.block_24dp,
        destructive = true,
    ) {
        DialogCheckRow(label = stringResource(Res.string.replies_block_delete_message), checked = deleteMessage, onChange = { deleteMessage = it })
        DialogCheckRow(label = stringResource(Res.string.replies_block_delete_all), checked = deleteAll, onChange = { deleteAll = it })
        DialogCheckRow(label = stringResource(Res.string.replies_block_report_spam), checked = reportSpam, onChange = { reportSpam = it })
    }
}

/**
 * Import chatu z jiné aplikace. Věta k potvrzení je od serveru (`getMessageImportConfirmationText`)
 * — říká, co import udělá (zprávy se objeví jako staré, s jejich daty). Do chatu, kam import
 * nejde, server větu nevydá a dialog to jen oznámí.
 */
@Composable
private fun ChatImportDialog(offer: ChatImportOffer, onConfirm: () -> Unit, onAttachInstead: () -> Unit, onDismiss: () -> Unit) {
    val (title, notHere) = when (val kind = offer.kind) {
        is ChatExportKind.Private -> stringResource(Res.string.chat_import_title, kind.name) to Res.string.chat_import_not_here_private
        is ChatExportKind.Group -> stringResource(Res.string.chat_import_title_group, kind.title) to Res.string.chat_import_not_here_group
    }
    val confirmation = offer.confirmation
    if (confirmation == null) {
        // Import sem nejde; export se dá aspoň poslat jako soubor, jak by šel bez rozpoznání.
        ConfirmDialog(
            title = title,
            text = stringResource(notHere),
            confirmLabel = stringResource(Res.string.chat_import_attach_instead),
            onConfirm = onAttachInstead,
            onDismiss = onDismiss,
            icon = Res.drawable.download_24dp,
        )
        return
    }
    ConfirmDialog(
        title = title,
        text = confirmation,
        confirmLabel = stringResource(Res.string.chat_import_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        icon = Res.drawable.download_24dp,
        confirmEnabled = !offer.importing,
    ) {
        if (offer.attachedFiles.isNotEmpty()) {
            Text(
                pluralStringResource(Res.plurals.chat_import_files, offer.attachedFiles.size, offer.attachedFiles.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (offer.importing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

