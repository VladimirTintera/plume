package eu.tintera.plume.wear

import eu.tintera.plume.core.ui.compactCountText
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.produceState
import androidx.compose.runtime.key
import eu.tintera.plume.core.telegram.CustomEmojiRepository
import eu.tintera.plume.core.telegram.CustomEmoji
import eu.tintera.plume.ui.model.quoteLine
import eu.tintera.plume.ui.model.quoteAuthor
import eu.tintera.plume.ui.model.siteLabel
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.resources.wear_album_more
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import eu.tintera.plume.ui.components.SameWidthStack
import eu.tintera.plume.ui.components.originText
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.origins
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clip
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.tintera.plume.ui.components.TextLinkHandlers
import eu.tintera.plume.ui.components.buildMessageText
import eu.tintera.plume.ui.components.DeliveryIcon
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.model.summaryText
import eu.tintera.plume.ui.model.delivery
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.showsSenderName
import eu.tintera.plume.ui.model.phoneOnlyText
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.ui.model.MessageMeta
import eu.tintera.plume.ui.model.messageMeta
import eu.tintera.plume.ui.model.describeText
import eu.tintera.plume.ui.components.ReactionChip
import eu.tintera.plume.ui.components.ReactionChipMetrics
import eu.tintera.plume.resources.wear_day_time
import eu.tintera.plume.resources.conversation_edited
import eu.tintera.plume.ui.model.messageKind
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.speech.SystemSpeechToText
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.core.ui.fileSizeText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.Color
import eu.tintera.plume.resources.wear_phone_unavailable
import eu.tintera.plume.resources.wear_opened_on_phone
import eu.tintera.plume.resources.wear_bot_button_phone_only
import eu.tintera.plume.core.telegram.BotButtonKind
import eu.tintera.plume.core.telegram.BotButton
import androidx.wear.compose.material3.openOnPhoneDialogCurvedText
import androidx.wear.compose.material3.OpenOnPhoneDialogDefaults
import androidx.wear.compose.material3.OpenOnPhoneDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import eu.tintera.plume.resources.wear_confirm_vote_failed
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.resources.mic_24dp
import eu.tintera.plume.resources.sticker_24dp
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.resources.location_on_filled_24dp
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.resources.call_made_24dp
import eu.tintera.plume.resources.call_missed_24dp
import eu.tintera.plume.resources.call_received_24dp
import eu.tintera.plume.core.telegram.CallOutcome
import eu.tintera.plume.core.telegram.isFailure
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.resources.content_live_location
import eu.tintera.plume.resources.wear_location_button
import eu.tintera.plume.resources.wear_sticker_button
import eu.tintera.plume.resources.cloud_off_24dp
import eu.tintera.plume.resources.wear_confirm_play_failed
import eu.tintera.plume.resources.wear_voice_record
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.SentMessageUpdate
import eu.tintera.plume.core.telegram.customEmojiIdOf
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.connection_connecting
import eu.tintera.plume.resources.conversation_history_failed
import eu.tintera.plume.resources.wear_conversation_empty
import eu.tintera.plume.resources.wear_message_failed
import eu.tintera.plume.resources.wear_message_sending
import eu.tintera.plume.resources.wear_reply
import eu.tintera.plume.resources.wear_confirm_not_sent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

private val logger = Logger.withTag("WearConversation")

/** Kolik položek od začátku seznamu (nadpis, indikátor) spustí dočtení starších zpráv. */
private const val NEAR_TOP_ITEMS = 2

/**
 * Konverzace: posledních 30 zpráv, u začátku seznamu dočítá starší, nové doplňuje živě,
 * nejnovější je dole a na ni se seznam postaví. Odpověď má nad textem citaci. Otevřený chat se TDLib ohlásí (`openChat`) a zobrazené zprávy se hlásí jako přečtené —
 * jako na telefonu, kdo ji na hodinkách viděl, ten ji četl.
 *
 * - **Odpověď** tlačítkem dole (`EdgeButton`): systémové zadávání hodinek — diktování, klávesnice,
 *   emoji a nabídnuté rychlé odpovědi (`RemoteInput` s volbami). Odeslaná zpráva se ukáže hned
 *   s dočasným id a po potvrzení se vymění za tu se skutečným ([SentMessageUpdate]).
 * - **Hlasovky**: v bublině přehrát/zastavit a délka ([VoicePlayback]); nahrát novou otevře
 *   [onRecord] (tlačítko na konci seznamu).
 * - **Nabídka nad zprávou**: ťuknutí na zprávu otevře reakce, odpověď s citací a smazání
 *   ([onReact], `MessageMenuScreen`); reakce pod bublinou jsou živé
 *   (`interactionUpdates`). Vlastní emoji hodinky nevykreslí, vynechávají se.
 */
@Composable
fun ConversationScreen(
    chatId: Long,
    onReact: (messageId: Long) -> Unit,
    onRecord: () -> Unit,
    onSticker: () -> Unit,
    onLocation: () -> Unit,
) {
    val conversations = koinInject<ConversationRepository>()
    val chats = koinInject<ChatRepository>()
    val files = koinInject<FileRepository>()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val scope = rememberCoroutineScope()
    // Název a fotka podle id, ne z hlavního seznamu: chat může být otevřený z archivu nebo
    // ze složky Telegramu a v hlavním seznamu by chyběl.
    val appearance by remember(chatId) { chats.appearance(chatId) }.collectAsState(null)
    val savedMessagesId = LocalSavedMessagesChatId.current
    val title = chatTitle(chatId, appearance?.title.orEmpty())

    // Zprávy a odběry patří ViewModelu položky navigace: přežije nabídku nad zprávou i nahrávání
    // (jinak se po návratu konverzace načetla znovu a sjela dolů), viz ConversationViewModel.
    val appContext = LocalContext.current.applicationContext
    val model = viewModel(key = "conversation-$chatId") {
        ConversationViewModel(chatId, conversations, appScope, chats, files, PhoneTranscription(appContext), SystemSpeechToText(appContext))
    }
    // Tlačítko bota, u kterého se čeká na odpověď (zpráva, řádek, sloupec) — naráz jen jedno.
    var pressing by remember(chatId) { mutableStateOf<Triple<Long, Int, Int>?>(null) }
    // Odpověď bota jako poznámka pod konverzací; upozornění (alert) jako dialog k potvrzení.
    var botNote by remember(chatId) { mutableStateOf<String?>(null) }
    var botAlert by remember(chatId) { mutableStateOf<String?>(null) }
    var openedOnPhone by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Chyba odeslání, hlasování nebo přehrání jako potvrzovací dialog (FailureConfirmation).
    // Dřív to byla poznámka na konci seznamu — při hlasování ve starší anketě nebo přehrávání
    // starší hlasovky odrolovaná mimo displej, takže ji nikdo neviděl. Text zůstává i po skrytí,
    // ať dialog nezmizí prázdný.
    var problem by remember(chatId) { mutableStateOf<StringResource?>(null) }
    var problemShown by remember(chatId) { mutableStateOf(false) }
    val fail: (StringResource) -> Unit = {
        problem = it
        problemShown = true
    }
    val playback = remember { VoicePlayback() }
    // Přehrávání patří obrazovce: s odchodem z ní (i do nabídky nad zprávou) skončí.
    DisposableEffect(chatId) { onDispose { playback.stop() } }

    val phoneOnly = stringResource(Res.string.wear_bot_button_phone_only)
    val openedOnPhoneText = stringResource(Res.string.wear_opened_on_phone)
    val phoneUnavailable = stringResource(Res.string.wear_phone_unavailable)
    val openLink: (String) -> Unit = { url ->
        openOnPhone(context, url) { opened -> if (opened) openedOnPhone = true else botNote = phoneUnavailable }
    }
    val onBotButton: (ChatMessage, Int, Int, BotButton) -> Unit = { message, row, column, button ->
        when (val kind = button.kind) {
            BotButtonKind.Callback -> {
                pressing = Triple(message.id, row, column)
                scope.launch {
                    conversations.pressBotButton(chatId, message.id, row, column, button.text)
                        .onSuccess { answer ->
                            when {
                                answer.alert && answer.text.isNotBlank() -> botAlert = answer.text
                                answer.text.isNotBlank() -> botNote = answer.text
                            }
                            if (answer.url.isNotBlank()) openLink(answer.url)
                        }
                        .onFailure { logger.w(it) { "Tlačítko bota v chatu $chatId neprošlo." } }
                    pressing = null
                }
            }
            is BotButtonKind.Url -> openLink(kind.url)
            // Mini aplikace, přihlášení na web, inline dotaz, kontakt, platba… patří na telefon.
            else -> botNote = phoneOnly
        }
    }

    val openReply = rememberReplyInput { text ->
        scope.launch {
            conversations.send(chatId, text, replyToMessageId = null)
                .onSuccess { model.upsert(it) }
                .onFailure {
                    logger.w(it) { "Odpověď z hodinek do chatu $chatId neodešla." }
                    fail(Res.string.wear_confirm_not_sent)
                }
        }
    }
    val onReply = { openReply(title) }

    // Hlasovka: stažení spustí odběr souboru, poslech se ohlásí TDLib (`openContent`) jako na telefonu.
    val onPlay: (ChatMessage) -> Unit = { message ->
        val voice = message.media as? MessageMedia.VoiceNote
        if (playback.playingId == message.id) {
            playback.stop()
        } else if (voice != null) {
            scope.launch {
                val file = files.file(voice.fileId).first { it is FileState.Ready || it is FileState.Failed }
                if (file is FileState.Ready) {
                    playback.play(message.id, file.path) {
                        logger.w(it) { "Hlasovka ${message.id} se na hodinkách nepřehrála." }
                        fail(Res.string.wear_confirm_play_failed)
                    }
                    conversations.openContent(chatId, message.id)
                } else {
                    fail(Res.string.wear_confirm_play_failed)
                }
            }
        }
    }

    val current = model.messages
    when {
        model.failed && current.isNullOrEmpty() -> MessageScreen(stringResource(Res.string.conversation_history_failed), Res.drawable.cloud_off_24dp, error = true)
        current == null -> LoadingScreen(stringResource(Res.string.connection_connecting))
        else -> MessageList(
            header = ChatHeader(
                chatId = chatId,
                title = title,
                avatarFileId = appearance?.avatarFileId,
                kind = appearance?.kind ?: ChatKind.Private,
                savedMessages = chatId == savedMessagesId,
            ),
            messages = current,
            quoted = model.quoted,
            lastReadOutboxId = model.lastReadOutboxId,
            history = HistoryScroll(
                loadingOlder = model.loadingOlder,
                onNearTop = model::loadOlder,
                scrolledToId = model.scrolledToId,
                onScrolledTo = { model.scrolledToId = it },
            ),
            voice = VoiceNotes(
                playback = playback,
                transcripts = model.transcripts,
                transcribeFailures = model.transcribeFailures,
                onPlay = onPlay,
                onTranscribe = model::transcribe,
            ),
            replies = ReplyActions(
                onReply = onReply,
                onRecord = onRecord,
                onSticker = onSticker,
                onLocation = onLocation,
            ),
            bot = BotKeyboardState(
                pressing = pressing,
                note = botNote,
                onPress = onBotButton,
            ),
            onReact = onReact,
            onOpenLink = openLink,
            onVote = { messageId, answers ->
                scope.launch {
                    conversations.vote(chatId, messageId, answers)
                        .onFailure {
                            logger.w(it) { "Hlas v anketě z hodinek neodešel (chat $chatId)." }
                            fail(Res.string.wear_confirm_vote_failed)
                        }
                }
            },
        )
    }
    botAlert?.let { text ->
        AlertDialog(
            visible = true,
            onDismissRequest = { botAlert = null },
            // Nadpis dialogu má málo řádků a delší upozornění by uťal: nadpis je bot (název
            // chatu), odpověď jde do těla.
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text(text) },
            confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { botAlert = null }) },
            dismissButton = {},
        )
    }
    FailureConfirmation(
        visible = problemShown,
        text = problem?.let { stringResource(it) }.orEmpty(),
        onDismiss = { problemShown = false },
    )
    // Styl se čte v kompozici, slot zakřiveného textu už composable není.
    val curvedStyle = OpenOnPhoneDialogDefaults.curvedTextStyle
    OpenOnPhoneDialog(
        visible = openedOnPhone,
        onDismissRequest = { openedOnPhone = false },
        curvedText = { openOnPhoneDialogCurvedText(text = openedOnPhoneText, style = curvedStyle) },
    )
}

/** Hlavička konverzace: název a fotka chatu, jako v seznamu chatů. */
private data class ChatHeader(
    val chatId: Long,
    val title: String,
    val avatarFileId: Int?,
    /** Druh chatu — tvar avataru jako v seznamu chatů. */
    val kind: ChatKind,
    /** Uložené zprávy — místo fotky jejich ikona. */
    val savedMessages: Boolean,
)

/** Pohyb v historii: dočítání starších zpráv a na kterou zprávu už seznam sjel. */
private data class HistoryScroll(
    /** Dočítání starší historie právě běží. */
    val loadingOlder: Boolean,
    /** Seznam je u začátku — dočíst starší zprávy. */
    val onNearTop: () -> Unit,
    /** Nejnovější zpráva, na kterou už seznam sjel; `null` = ještě nikam (otevření konverzace). */
    val scrolledToId: Long?,
    val onScrolledTo: (Long?) -> Unit,
)

/** Hlasovky v konverzaci: přehrávač, přepisy z hodinek a co s nimi jde udělat. */
private data class VoiceNotes(
    val playback: VoicePlayback,
    /** Přepisy z hodinek (telefon, hodinky) podle id zprávy; přebíjí ten ze serveru ve zprávě. */
    val transcripts: Map<Long, SpeechTranscript>,
    /** Proč nevyšel nepovedený přepis v [transcripts]. */
    val transcribeFailures: Map<Long, TranscribeFailure>,
    val onPlay: (ChatMessage) -> Unit,
    val onTranscribe: (messageId: Long) -> Unit,
)

/** Hlasovka jedné zprávy v bublině: hraje-li, její přepis a co s ní jde udělat. */
private data class VoiceNoteState(
    val playing: Boolean,
    val playback: VoicePlayback,
    val transcript: SpeechTranscript?,
    val transcribeFailure: TranscribeFailure?,
    val onPlay: () -> Unit,
    val onTranscribe: () -> Unit,
)

/** Čím na konverzaci odpovědět: text (tlačítko dole), hlasovka, samolepka a poloha. */
private data class ReplyActions(
    val onReply: () -> Unit,
    val onRecord: () -> Unit,
    val onSticker: () -> Unit,
    val onLocation: () -> Unit,
)

/** Tlačítka bota pod zprávami: které čeká na odpověď, co bot odpověděl a ťuknutí na ně. */
private data class BotKeyboardState(
    /** Tlačítko, u kterého se čeká na odpověď (zpráva, řádek, sloupec) — naráz jen jedno. */
    val pressing: Triple<Long, Int, Int>?,
    /** Odpověď bota jako poznámka pod konverzací. */
    val note: String?,
    val onPress: (ChatMessage, row: Int, column: Int, BotButton) -> Unit,
)

@Composable
private fun MessageList(
    header: ChatHeader,
    messages: List<ChatMessage>,
    quoted: Map<Long, ChatMessage?>,
    lastReadOutboxId: Long?,
    history: HistoryScroll,
    voice: VoiceNotes,
    replies: ReplyActions,
    bot: BotKeyboardState,
    onReact: (Long) -> Unit,
    onOpenLink: (String) -> Unit,
    onVote: (messageId: Long, answers: List<Int>) -> Unit,
) {
    val title = header.title
    val state = rememberTransformingLazyColumnState()
    // Zprávy se u okraje displeje zmenšují jako karty v seznamu chatů (M3 Expressive).
    val spec = rememberTransformationSpec()
    val motion = rememberItemMotion()
    // Na nejnovější zprávu (dole) při otevření a s každou novou — ale ne po návratu z výběru
    // reakce, fotky nebo nahrávání: tam pozici drží uložený stav seznamu a sjet dolů by uživatele
    // odvezlo od zprávy, na kterou reagoval.
    // Předěly dní a bloky zpráv téhož odesílatele (ConversationEntries).
    val entries = remember(messages) { conversationEntries(messages) }
    val lastId = messages.lastOrNull()?.id
    LaunchedEffect(lastId) {
        if (lastId != history.scrolledToId) {
            // Při otevření skokem; s novou zprávou v otevřené konverzaci plynule — `scrollToItem`
            // ruší animace položek, takže by nová zpráva naskočila bez prolnutí (ItemMotion).
            if (history.scrolledToId == null) state.scrollToItem(entries.size + 2) else state.animateScrollToItem(entries.size + 2)
            history.onScrolledTo(lastId)
        }
    }
    // U začátku seznamu dočíst starší zprávy. Zprávy mají klíče, takže vložené nahoře seznam
    // neposunou — uživatel zůstane na zprávě, kterou četl.
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.visibleItems.firstOrNull()?.index }
            .collect { first -> if (first != null && first <= NEAR_TOP_ITEMS) history.onNearTop() }
    }
    ScreenScaffold(
        scrollState = state,
        edgeButton = { EdgeButton(onClick = replies.onReply) { Text(stringResource(Res.string.wear_reply)) } },
    ) { contentPadding ->
        // Mezi bublinami jednoho bloku jen 2 dp; začátek bloku a předěl si přidají vlastní mezeru
        // (GROUP_GAP), takže mezi bloky zůstane výchozí odstup seznamu.
        TransformingLazyColumn(
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Top),
        ) {
            item(key = "header") {
                ListHeader(
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                ) {
                    // Fotka chatu vedle názvu, jako v seznamu chatů: je hned jasné, kde jsi.
                    ChatAvatar(chatId = header.chatId, title = title, photoFileId = header.avatarFileId, size = HEADER_AVATAR, savedMessages = header.savedMessages, shape = header.kind.avatarShape())
                    Spacer(Modifier.width(6.dp))
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (history.loadingOlder) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().transformedItem(this, spec), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
            if (messages.isEmpty()) {
                item { CenteredNote(stringResource(Res.string.wear_conversation_empty), Modifier.transformedItem(this, spec)) }
            }
            items(entries, key = { it.key }) { entry ->
                if (entry is ConversationEntry.Day) {
                    DayDivider(entry.timestamp, Modifier.transformedItem(this, spec).animateItem(motion.fadeIn, motion.placement, motion.fadeOut))
                    return@items
                }
                if (entry is ConversationEntry.Time) {
                    TimeDivider(entry.timestamp, Modifier.transformedItem(this, spec).animateItem(motion.fadeIn, motion.placement, motion.fadeOut))
                    return@items
                }
                val (message, joinsPrevious, joinsNext, readBadge, album) = entry as ConversationEntry.Message
                val replyTo = message.replyToMessageId
                MessageBubble(
                    message,
                    album = album,
                    joinsPrevious = joinsPrevious,
                    joinsNext = joinsNext,
                    // Metadata pod bublinou (`messageMeta` z :client:ui-model, jako televize). Dokud
                    // ukazatel přečtení neznáme, fajfka žádná (dřív jedna a po chvíli dvě). „Přečteno"
                    // jen u nejnovější vlastní zprávy (`readBadge`); na malém displeji i „odesláno" jen
                    // u ní — fajfka pod každou starší zprávou by říkala totéž co ta jedna dole
                    // (ukazatel přečtení jen roste) a stála by řádek. Odesílání a nezdar u každé.
                    meta = messageMeta(album, lastReadOutboxId, readBadge).let { meta ->
                        meta.copy(badge = meta.badge?.takeIf { it != Delivery.Sent || readBadge })
                    },
                    chatTitle = title,
                    quote = replyTo?.let { id -> messages.firstOrNull { it.id == id } ?: quoted[id] },
                    voice = VoiceNoteState(
                        playing = message.id == voice.playback.playingId,
                        playback = voice.playback,
                        // Přepis z hodinek (telefon, hodinky) přebíjí ten ze serveru ve zprávě.
                        transcript = voice.transcripts[message.id] ?: (message.media as? MessageMedia.VoiceNote)?.transcript,
                        transcribeFailure = voice.transcribeFailures[message.id],
                        onPlay = { voice.onPlay(message) },
                        onTranscribe = { voice.onTranscribe(message.id) },
                    ),
                    onVote = { answers -> onVote(message.id, answers) },
                    pressing = bot.pressing?.takeIf { it.first == message.id }?.let { it.second to it.third },
                    onBotButton = { row, column, button -> bot.onPress(message, row, column, button) },
                    onOpenLink = onOpenLink,
                    // Reagovat jde jen na zprávu, kterou server zná — dočasná ještě skutečné id nemá.
                    onClick = { onReact(message.id) }
                        .takeIf { !message.isService && (message.sendState == null || message.sendState == SendState.Sent) },
                    modifier = Modifier
                        .transformedItem(this, spec)
                        .animateItem(motion.fadeIn, motion.placement, motion.fadeOut)
                        .then(if (joinsPrevious) Modifier else Modifier.padding(top = GROUP_GAP)),
                )
            }
            bot.note?.let { item { CenteredNote(it, Modifier.transformedItem(this, spec)) } }
            // Hlasovka, samolepka a poloha jako řada ikon nad Odpovědět (IconActionRow): tři
            // tlačítka přes celou šířku zabrala spodek displeje a nejnovější zpráva byla vidět
            // jen kouskem.
            item {
                IconActionRow(
                    listOf(
                        IconAction(Res.drawable.mic_24dp, Res.string.wear_voice_record, replies.onRecord),
                        IconAction(Res.drawable.sticker_24dp, Res.string.wear_sticker_button, replies.onSticker),
                        IconAction(Res.drawable.location_on_24dp, Res.string.wear_location_button, replies.onLocation),
                    ),
                    Modifier.transformedItem(this, spec).padding(top = GROUP_GAP),
                )
            }
        }
    }
}

/**
 * Animace položek konverzace: nová zpráva se objeví prolnutím a ostatní k ní plynule popojedou,
 * místo aby seznam skočil. Specifikace z `MotionScheme` Wear M3; posun bez překmitu (effects, ne
 * spatial) — pružina by při každé nové zprávě rozhoupala celou konverzaci.
 */
private class ItemMotion(
    val fadeIn: FiniteAnimationSpec<Float>,
    val placement: FiniteAnimationSpec<IntOffset>,
    val fadeOut: FiniteAnimationSpec<Float>,
)

@Composable
private fun rememberItemMotion(): ItemMotion {
    val scheme = MaterialTheme.motionScheme
    return remember(scheme) {
        ItemMotion(scheme.defaultEffectsSpec(), scheme.defaultEffectsSpec(), scheme.fastEffectsSpec())
    }
}

/**
 * Předěl dne nad první zprávou dne: „Dnes", „Včera", jinak datum. Bez něj ukazovaly bubliny jen
 * hodinu a u starší historie nebylo poznat, jestli je zpráva z dneška, nebo z minulého týdne.
 */
@Composable
private fun DayDivider(timestamp: Int, modifier: Modifier) {
    // S časem první zprávy dne: v bublině čas není a odkrýt ho tahem hodinky nemůžou (tah do
    // strany je systémové zpět).
    Text(
        stringResource(Res.string.wear_day_time, timestamp.asDayLabel(), timestamp.asTimeOfDay()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(top = GROUP_GAP + 4.dp, bottom = 2.dp),
    )
}

/** Časový předěl po hodinové pauze: čas první zprávy nového bloku, stejně tichý jako předěl dne. */
@Composable
private fun TimeDivider(timestamp: Int, modifier: Modifier) {
    Text(
        timestamp.asTimeOfDay(),
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(top = GROUP_GAP + 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    /** Zprávy alba fotek a videí od nejstarší; u samostatné zprávy jen [message]. */
    album: List<ChatMessage> = listOf(message),
    joinsPrevious: Boolean,
    joinsNext: Boolean,
    meta: MessageMeta,
    chatTitle: String,
    quote: ChatMessage?,
    voice: VoiceNoteState,
    onVote: (List<Int>) -> Unit,
    pressing: Pair<Int, Int>?,
    onBotButton: (Int, Int, BotButton) -> Unit,
    onOpenLink: (String) -> Unit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Slovy kreslí `text`, a když je prázdný (fotka bez popisku, anketa…), popis obsahu.
    // Samotné emoji a hod kostkou nemají ani jedno: znak nese příloha, kterou telefon animuje
    // (bez toho byla odpověď „👍" z hodinek prázdná bublina).
    val emoji = (message.media as? MessageMedia.AnimatedEmoji)?.emoji ?: (message.media as? MessageMedia.Dice)?.emoji
    // Bez textu i bez našeho popisu (`MessageBody.Empty`: fotka se spoilerem, citlivá, mizející,
    // GIF, hra, faktura…) popis přílohy (`describeText`) — jinak z ní na hodinkách, které ji
    // nenakreslí, zbyla prázdná bublina jen s časem.
    val text = message.text.ifEmpty { emoji ?: message.description?.resolve() ?: message.media.describeText().resolve() }
    // Druh bloku: pravidlo `messageKind` z :client:ui-model, totéž jako telefon a televize.
    val kind = messageKind(message)
    if (kind == MessageKind.Service || kind == MessageKind.GiftNotice) {
        CenteredNote(text, modifier)
        return
    }
    val outgoing = message.isOutgoing
    // Samolepka a kolečko bez bubliny, jen s časem pod nimi (jako na telefonu).
    val sticker = message.media?.shownSticker()
    val videoNote = message.media as? MessageMedia.VideoNote
    // Jak hodinky druh nakreslí. Co neumí jako telefon, rozhoduje se tu VÝSLOVNĚ:
    val bare = when (kind) {
        // Animované emoji a kostka jsou v bublině znakem, citlivá samolepka popisem.
        MessageKind.Sticker -> sticker != null
        MessageKind.VideoNote -> true
        // Citace nebo přeposlání: telefon samolepku a kolečko dá do bubliny, hodinky je do bubliny
        // vložit neumí — zůstávají holé (citace a značka se u nich neukáže).
        MessageKind.Bubble -> sticker != null || videoNote != null
        // Velká emoji, fotka, poloha, anketa, seznam úkolů, widget a karta odkazu: bublina
        // (příloha uvnitř, nebo popis).
        is MessageKind.LargeEmoji, MessageKind.BareMedia, MessageKind.Poll, MessageKind.Checklist,
        MessageKind.Widget, MessageKind.LinkPreviewCard -> false
        MessageKind.Service, MessageKind.GiftNotice -> error("servisní zprávy se vrátily výš")
    }
    if (bare) {
        Column(
            modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
        ) {
            if (sticker != null) MessageSticker(sticker)
            if (videoNote != null) {
                MessageVideoNote(videoNote)
                // Přepis řeči, když ho server udělal (o přepis se na hodinkách nežádá).
                (videoNote.transcript as? SpeechTranscript.Done)?.text?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            MessageMetaRow(meta, message.sendState)
        }
        return
    }
    // Jméno odesílatele jen tam, kde ho `core` vyplní (cizí zpráva ve skupině), a jen u první zprávy
    // bloku — pravidlo `showsSenderName` z :client:ui-model, totéž jako telefon a televize.
    val sender = message.senderName?.takeIf { message.showsSenderName(joinsOlder = joinsPrevious) }
    // Anatomie karty jako na telefonu a televizi (`MessageCardParts` z :client:ui-model): hlavička
    // (citace v tónovém dílu, jméno, značky původu), kotva (fotka nebo video od kraje ke kraji, bez
    // vlastního zaoblení — ořezává celá karta) a tělo (soubor, poloha, hlasovka, text…). Dřív byla
    // citace řádek s proužkem, přeposlání kurzívou a fotka odsazená v rámečku uvnitř bubliny.
    val origins = message.origins()
    // Album fotek a videí je jedna karta s mřížkou místo bublin pod sebou (`AlbumGrid`).
    val isAlbum = album.size > 1
    val photo = if (isAlbum) null else message.media?.shownPhoto()
    val video = if (isAlbum || photo != null) null else message.media?.shownVideo()
    val document = message.media as? MessageMedia.Document
    val location = message.media as? MessageMedia.Location
    val contact = message.media as? MessageMedia.Contact
    val call = message.media as? MessageMedia.Call
    val poll = message.poll
    val voiceNote = message.media as? MessageMedia.VoiceNote
    // U hlasovky a ukázané fotky je popis („Hlasová zpráva", „Fotka") zbytečný — kreslí se jen
    // případný popisek. Anketa se kreslí celá — `text` u ní nese jen „Anketa: otázka".
    // Co hodinky nenakreslí, ohlásí řádkem „… · ukáže jen telefon" — i nad popiskem (dřív zbyl jen
    // popisek a GIF nebo hudba zmizely beze stopy).
    val phoneOnly = !isAlbum && message.phoneOnlyOnWear(photo, video)
    val showsText = poll == null && (
        (!phoneOnly && !isAlbum && voiceNote == null && photo == null && video == null && document == null && location == null && contact == null && call == null) ||
            message.text.isNotEmpty()
        )
    val keyboard = message.keyboard
    // Náhled odkazu (dřív na hodinkách vůbec nebyl, zpráva s odkazem byla jen text).
    val linkPreview = message.linkPreview
    val hasHeader = quote != null || sender != null || origins.isNotEmpty()
    val hasBody = phoneOnly || linkPreview != null || document != null || location != null || contact != null || call != null || poll != null || voiceNote != null || showsText || keyboard != null
    val header: @Composable () -> Unit = {
        if (hasHeader) {
            Column(Modifier.fillMaxWidth()) {
                if (quote != null) {
                    // Citace je horní, tónový díl karty; jméno odesílatele (je-li) v něm, jako na telefonu.
                    QuotePart(quote, sender, chatTitle, snippet = message.replyQuote)
                } else if (sender != null) {
                    Text(
                        sender,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = CARD_PADDING_H, end = CARD_PADDING_H, top = 6.dp),
                    )
                }
                if (origins.isNotEmpty()) {
                    OriginLabels(origins, outgoing, Modifier.padding(start = CARD_PADDING_H, end = CARD_PADDING_H, top = 4.dp))
                }
                // Nad snímkem kousek místa (tónový díl citace má vlastní okraj); nad tělem ne — to
                // si odsazení nese samo.
                if (quote == null && (photo != null || video != null || isAlbum)) Spacer(Modifier.height(4.dp))
            }
        }
    }
    val body: @Composable () -> Unit = {
        if (hasBody) {
            Column(Modifier.fillMaxWidth().padding(horizontal = CARD_PADDING_H, vertical = 6.dp)) {
                if (phoneOnly) PhoneOnlyNotice(message.phoneOnlyText().resolve(), outgoing)
                if (document != null) MessageDocument(document, outgoing)
                if (location != null) MessageLocation(location, outgoing, onOpenLink)
                if (contact != null) MessageContact(contact, outgoing)
                if (call != null) MessageCall(call, outgoing)
                if (poll != null) MessagePoll(poll, outgoing, onVote)
                if (voiceNote != null) {
                    VoiceNoteRow(
                        voiceNote,
                        outgoing = outgoing,
                        playing = voice.playing,
                        onPlay = voice.onPlay,
                        progress = voice.playback::progress,
                        elapsedSeconds = voice.playback::elapsedSeconds,
                        transcript = voice.transcript,
                        failure = voice.transcribeFailure,
                        onTranscribe = voice.onTranscribe,
                    )
                }
                if (showsText) {
                    val textColor = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    // Odkaz na tónové bublině: akcent jen v příchozí, v odchozí barva popředí bubliny —
                    // `primary` na `primaryContainer` kontrast nezaručuje (CLAUDE.md). Odlišení nese
                    // podtržení v obou.
                    val linkColor = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                    // Spoiler se odkryje ťuknutím, celá zpráva naráz (jako na telefonu); recyklovaná
                    // položka seznamu začíná zase zakrytá.
                    var spoilersRevealed by remember(message.id) { mutableStateOf(false) }
                    val rich = remember(message.text, message.entities, linkColor, textColor, spoilersRevealed) {
                        // Formátování jako na telefonu a televizi (`buildMessageText` z :client:ui-components).
                        // Klikat jde jen na odkaz (otevře se v telefonu) a zakrytý spoiler; zmínka ani tag
                        // by na hodinkách neměly kam vést a zůstávají obyčejným textem.
                        buildMessageText(
                            text = message.text,
                            entities = message.entities,
                            linkColor = linkColor,
                            overlayColor = textColor,
                            spoilersRevealed = spoilersRevealed,
                            handlers = TextLinkHandlers(onLink = onOpenLink, onSpoiler = { spoilersRevealed = true }),
                        )
                    }
                    Text(
                        if (message.text.isNotEmpty()) rich else AnnotatedString(text),
                        style = if (emoji != null && message.text.isEmpty()) MaterialTheme.typography.displaySmall else MaterialTheme.typography.bodyMedium,
                        color = textColor,
                    )
                }
                linkPreview?.let { LinkPreviewCard(it, outgoing, onOpenLink) }
                keyboard?.let { MessageBotKeyboard(it, pressing, onBotButton) }
            }
        }
    }
    // Bublina nese obsah, metadata (reakce, „upraveno", doručení) leží pod ní na ploše — pravidlo
    // pro všechny klienty (docs/poznatky/sdilene-ui.md, „Metadata zprávy").
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
        val card = Modifier
            .fillMaxWidth(BUBBLE_WIDTH)
            .clip(bubbleShape(outgoing, joinsPrevious, joinsNext))
            .background(if (outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        if (photo != null || video != null || isAlbum) {
            // Hlavička a tělo přesně v šířce snímku (`SameWidthStack` z :client:ui-components).
            SameWidthStack(
                modifier = card,
                above = header,
                anchor = {
                    if (isAlbum) AlbumGrid(album)
                    if (photo != null) MessagePhoto(photo, shape = RectangleShape)
                    if (video != null) MessageVideo(video, shape = RectangleShape)
                },
                below = body,
            )
        } else {
            Column(card) {
                header()
                body()
            }
        }
        MessageMetaRow(meta, message.sendState)
    }
}

/**
 * Metadata pod bublinou (nebo pod samolepkou a kolečkem), na ploše: reakce, „upraveno" a stav
 * doručení. Řádek je jen tehdy, když má co říct — u většiny zpráv žádný (čas nesou předěly, fajfka
 * je jen u nejnovější vlastní zprávy). Odesílání a nezdar slovy, jako dřív v bublině.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageMetaRow(meta: MessageMeta, sendState: SendState?) {
    val reactions = meta.reactions
    val status = when (sendState) {
        SendState.Sending -> stringResource(Res.string.wear_message_sending)
        SendState.Failed -> stringResource(Res.string.wear_message_failed)
        SendState.Sent, null -> null
    }
    val badge = meta.badge?.takeIf { it == Delivery.Sent || it == Delivery.Read }
    if (reactions.isEmpty() && !meta.edited && status == null && badge == null) return
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        reactions.forEach { reaction ->
            // Čip reakce sdílený s telefonem a televizí (`ReactionChip` z :client:ui-components),
            // menší: na hodinkách stojí pod bublinou na černé ploše.
            ReactionChip(
                count = reaction.count,
                chosen = reaction.isChosen,
                onClick = null,
                // Odznak menším písmem a zkráceně („4,7 tis."): `labelSmall` hodinek je na odznak velké
                // a u kanálu čtyřmístný počet zakryl horní půlku emoji.
                countStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp, fontFeatureSettings = "tnum"),
                metrics = WEAR_REACTION_CHIP,
                countText = compactCountText(reaction.count),
            ) {
                ReactionEmoji(reaction.emoji)
            }
        }
        if (meta.edited) {
            Text(stringResource(Res.string.conversation_edited), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        status?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = if (sendState == SendState.Failed) colors.error else colors.onSurfaceVariant, maxLines = 1)
        }
        // Jedna = odesláno, dvě = přečteno (`DeliveryIcon`, jako na telefonu); tvar, ne barva.
        badge?.let { DeliveryIcon(it, tint = colors.onSurfaceVariant) }
    }
}

/** Čip reakce na hodinkách: menší než na telefonu (30 dp), bez stínu na černé ploše. */
private val WEAR_REACTION_CHIP = ReactionChipMetrics(
    chip = 24.dp,
    // Víc místa nad kolečkem: odznak s počtem leží nad ním, ne přes emoji.
    badgeRoom = 8.dp,
    elevation = 0.dp,
    badgeVerticalPadding = 0.dp,
    emojiSize = 12.sp,
    customEmojiSize = 16.dp,
)

/**
 * Emoji reakce v čipu. Vlastní emoji (prémiová reakce) jako statický obrázek z TDLib
 * (`CustomEmojiRepository`, `stillFileId`: `.webp` nebo náhled animace — animace hodinky
 * nepřehrávají, jako televize), dokud se nestáhne náhradní emoji, za které stojí (zná ho až
 * repository; reakce nese jen id, proto do té doby hvězdička). Dřív hodinky reakce vlastními emoji
 * vynechávaly úplně a čip chyběl.
 */
@Composable
private fun ReactionEmoji(emoji: String) {
    val customId = customEmojiIdOf(emoji)
    if (customId == null) {
        Text(emoji, style = WEAR_REACTION_CHIP.emojiStyle)
        return
    }
    // Klíč podle id: `produceState` s klíči restartuje jen producenta a hodnota by zůstala
    // z minulého emoji (recyklovaná položka seznamu).
    key(customId) {
        val repository = koinInject<CustomEmojiRepository>()
        val custom by produceState<CustomEmoji?>(null) { value = repository.customEmoji(customId) }
        val sizePx = with(LocalDensity.current) { WEAR_REACTION_CHIP.customEmojiSize.roundToPx() }
        val image = custom?.stillFileId?.let { rememberPhotoBitmap(it, sizePx) }
        if (image != null) {
            Image(
                image,
                contentDescription = custom?.emoji,
                contentScale = ContentScale.Fit,
                // Jednobarevné emoji (`needsRepainting`) dostane barvu popředí, jinak by bylo neviditelné.
                colorFilter = if (custom?.tinted == true) ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else null,
                modifier = Modifier.size(WEAR_REACTION_CHIP.customEmojiSize),
            )
        } else {
            Text(custom?.emoji ?: CUSTOM_REACTION_FALLBACK, style = WEAR_REACTION_CHIP.emojiStyle)
        }
    }
}

/** Náhradní znak vlastního emoji v reakci, dokud repository neřekne, za které emoji stojí. */
private const val CUSTOM_REACTION_FALLBACK = "⭐"

/**
 * Soubor: ikona, jméno a velikost místo slova „Soubor". Otevřít ho na hodinkách nejde (prohlížeče
 * dokumentů tam nejsou) — ťuknutí patří bublině; jméno aspoň řekne, co přišlo.
 */
@Composable
private fun MessageDocument(document: MessageMedia.Document, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(Res.drawable.description_24dp), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(document.fileName, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(fileSizeText(document.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Poloha: ikona, název (místo, živá poloha, nebo „Poloha") a adresa, jinak souřadnice. Mapu
 * hodinky nekreslí — `core` dává poloze prázdné tělo, protože telefon ji kreslí mapou, a bez
 * tohoto řádku byla bublina prázdná. Ťuknutí otevře mapu v telefonu ([onOpenLink], jako odkazy).
 */
@Composable
private fun MessageLocation(location: MessageMedia.Location, outgoing: Boolean, onOpenLink: (String) -> Unit) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val title = location.title?.takeIf { it.isNotBlank() }
        ?: stringResource(if (location.isLive) Res.string.content_live_location else Res.string.content_location)
    // Souřadnice s tečkou v každém jazyce: s českou desetinnou čárkou by „50,08750, 14,42080"
    // nešlo přečíst, kde končí šířka.
    val detail = location.address?.takeIf { it.isNotBlank() }
        ?: "%.5f, %.5f".format(java.util.Locale.ROOT, location.latitude, location.longitude)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpenLink("https://maps.google.com/?q=${location.latitude},${location.longitude}") }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(Res.drawable.location_on_filled_24dp), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Kontakt: fotka (nebo iniciála), jméno a číslo. `core` mu dává prázdné tělo, protože telefon
 * ho kreslí kartou — bez řádku byla bublina na hodinkách prázdná (jako u polohy). Napsat nebo
 * přidat do kontaktů jde na telefonu.
 */
@Composable
private fun MessageContact(contact: MessageMedia.Contact, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // Jako na telefonu: bez účtu na Telegramu nemá tvář id, iniciály a barva se berou z čísla.
        ChatAvatar(
            chatId = contact.userId ?: contact.phone.hashCode().toLong(),
            title = contact.name.ifBlank { contact.phone },
            photoFileId = contact.photoFileId,
            size = 28.dp,
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(contact.name, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (contact.phone.isNotBlank()) {
                Text(contact.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/**
 * Záznam o hovoru: ikona podle směru (zmeškaný a odmítnutý v chybové barvě), popisek z `core`
 * (`CallOutcome.title` — „Zmeškaný videohovor", tentýž jako na telefonu) a délka, když se mluvilo.
 * Prázdné tělo z `core` jako u kontaktu a polohy.
 */
@Composable
private fun MessageCall(call: MessageMedia.Call, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val icon = when (call.outcome) {
        CallOutcome.Outgoing, CallOutcome.Cancelled -> Res.drawable.call_made_24dp
        CallOutcome.Incoming -> Res.drawable.call_received_24dp
        CallOutcome.Missed, CallOutcome.Declined -> Res.drawable.call_missed_24dp
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (call.outcome.isFailure) MaterialTheme.colorScheme.error else color,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(stringResource(call.outcome.title(call.isVideo, call.isGroup, call.isActive)), style = MaterialTheme.typography.bodySmall, color = color)
            if (call.durationSeconds > 0) {
                Text(formatDuration(call.durationSeconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Citace jako horní, tónový díl karty (`tertiaryContainer`, jako na televizi; na telefonu
 * `QuotePart`): kdo a co jedním řádkem. Má-li karta jméno odesílatele, je v tomhle dílu nad
 * citací — jako první řádek bubliny. Dřív řádek s proužkem uvnitř bubliny, jehož akcent musel
 * počítat s barvou bubliny; tónový díl má vlastní plochu i popředí.
 */
@Composable
private fun QuotePart(quote: ChatMessage, sender: String?, chatTitle: String, snippet: String?) {
    val colors = MaterialTheme.colorScheme
    // Autor a řádek citace: pravidla `quoteAuthor` a `quoteLine` z :client:ui-model (jako telefon
    // a televize); [snippet] je úryvek, který odpovídající vybral.
    val name = quote.quoteAuthor(chatTitle).resolve()
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.tertiaryContainer)
            .padding(start = CARD_PADDING_H, end = CARD_PADDING_H, top = 6.dp, bottom = 6.dp),
    ) {
        if (sender != null) {
            Text(sender, style = MaterialTheme.typography.labelSmall, color = colors.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (name.isNotBlank()) {
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onTertiaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            quote.quoteLine(snippet).resolve(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onTertiaryContainer.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Značky původu v hlavičce karty: „Přeposláno od **Jana**", „přes **@gif**" (text se jménem tučně
 * sdílený s telefonem a televizí, `originText` z :client:ui-components), ztlumené, s ikonou.
 * Dřív jen přeposlání, kurzívou a bez ikony.
 */
@Composable
private fun OriginLabels(origins: List<MessageOrigin>, outgoing: Boolean, modifier: Modifier = Modifier) {
    val color = (if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.85f)
    Column(modifier) {
        origins.forEach { origin ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when (origin) {
                    is MessageOrigin.Forwarded -> Res.drawable.forward_24dp
                    is MessageOrigin.ViaBot -> Res.drawable.smart_toy_24dp
                }
                Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(originText(origin), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Vodorovné odsazení dílů karty (hlavička, tělo); snímek mezi nimi jde od kraje ke kraji. */
private val CARD_PADDING_H = 10.dp

@Composable
private fun CenteredNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
    )
}

private const val BUBBLE_WIDTH = 0.85f

private val HEADER_AVATAR = 20.dp

/** Mezera nad začátkem bloku zpráv (a nad předělem); uvnitř bloku jen odstup seznamu 2 dp. */
private val GROUP_GAP = 2.dp

private val BUBBLE_CORNER = 16.dp
private val JOINED_CORNER = 4.dp

/**
 * Bublina v bloku má na straně odesílatele stažený roh tam, kde na ni navazuje sousední zpráva
 * — blok se čte jako jeden celek, jako na telefonu.
 */
private fun bubbleShape(outgoing: Boolean, joinsPrevious: Boolean, joinsNext: Boolean): RoundedCornerShape {
    val top = if (joinsPrevious) JOINED_CORNER else BUBBLE_CORNER
    val bottom = if (joinsNext) JOINED_CORNER else BUBBLE_CORNER
    return if (outgoing) {
        RoundedCornerShape(topStart = BUBBLE_CORNER, topEnd = top, bottomEnd = bottom, bottomStart = BUBBLE_CORNER)
    } else {
        RoundedCornerShape(topStart = top, topEnd = BUBBLE_CORNER, bottomEnd = BUBBLE_CORNER, bottomStart = bottom)
    }
}



/**
 * Nekreslí hodinky obsah téhle zprávy? Pak dostane řádek „… · ukáže jen telefon" (`phoneOnlyText`
 * z :client:ui-model). [photo] a [video] jsou to, co hodinky opravdu ukážou (`shownPhoto`,
 * `shownVideo` — bez spoileru, citlivého a mizejícího obsahu). `when` bez `else`: nový druh
 * přílohy se tu musí rozhodnout.
 */
internal fun ChatMessage.phoneOnlyOnWear(photo: MessageMedia.Photo?, video: MessageMedia.Video?): Boolean {
    // Seznam úkolů a widget hodinky nekreslí (anketu ano); popis je v řádku.
    if (checklist != null || widget != null) return true
    return when (val attachment = media) {
        null -> false
        // Skrytá fotka a video (spoiler, citlivé, mizející) se na hodinkách odkrýt nedají.
        is MessageMedia.Photo -> photo == null
        is MessageMedia.Video -> video == null
        is MessageMedia.Document, is MessageMedia.Location, is MessageMedia.Contact, is MessageMedia.Call,
        is MessageMedia.VoiceNote, is MessageMedia.VideoNote -> false
        // Citlivou samolepku hodinky neukážou (odkrýt ji nejde).
        is MessageMedia.Sticker -> attachment.shownSticker() == null
        // Znak („🎲 6", „👍") stačí jako text.
        is MessageMedia.AnimatedEmoji, is MessageMedia.Dice -> false
        is MessageMedia.Animation, is MessageMedia.Audio, is MessageMedia.PaidMedia, is MessageMedia.Product,
        is MessageMedia.Attachment, is MessageMedia.Giveaway, is MessageMedia.Gift, is MessageMedia.Story -> true
    }
}

/** Řádek o obsahu, který ukáže jen telefon: ikona telefonu a popis, ztlumeně jako značka původu. */
@Composable
private fun PhoneOnlyNotice(text: String, outgoing: Boolean) {
    val color = (if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.85f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(painterResource(Res.drawable.smartphone_24dp), contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Album fotek a videí jako mřížka v kartě zprávy: nejvýš čtyři dlaždice po dvou, u lichého počtu
 * poslední přes celou šířku (půlka výšky), a když je jich víc, na čtvrté „+N". Na kulatém displeji
 * víc dlaždic nedává smysl — celé album ukáže prohlížeč po ťuknutí na fotku, nebo telefon.
 */
@Composable
private fun AlbumGrid(album: List<ChatMessage>) {
    val shown = album.take(ALBUM_TILES)
    val more = album.size - shown.size
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
        shown.chunked(2).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
                row.forEachIndexed { index, item ->
                    val last = rowIndex * 2 + index == shown.lastIndex
                    AlbumTile(
                        item.media,
                        Modifier.weight(1f).aspectRatio(if (row.size == 1) 2f else 1f),
                    ) {
                        if (last && more > 0) {
                            // Ztmavení z pozadí hodinek (černé), na něm popředí pozadí.
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                Text(stringResource(Res.string.wear_album_more, more), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Kolik dlaždic alba se na hodinkách ukáže; zbytek nese „+N". */
private const val ALBUM_TILES = 4

/** Spára mezi dlaždicemi alba. */
private val ALBUM_GAP = 2.dp

/**
 * Náhled odkazu pod textem: web (název, jinak doména — `siteLabel` z :client:ui-model, jako
 * telefon a televize) a nadpis, a když ho stránka nemá, popis. Obrázek náhledu se na hodinkách
 * nestahuje (displej je malý a šly by data); celý článek otevře ťuknutí v telefonu, stejně jako
 * odkaz v textu.
 */
@Composable
private fun LinkPreviewCard(preview: LinkPreview, outgoing: Boolean, onOpenLink: (String) -> Unit) {
    val content = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    // Akcent na tónové bublině kontrast nezaručuje (CLAUDE.md): v odchozí barva popředí bubliny.
    val accent = if (outgoing) content else MaterialTheme.colorScheme.primary
    val site = preview.siteLabel()
    val headline = preview.title?.takeIf { it.isNotBlank() } ?: preview.description?.takeIf { it.isNotBlank() }
    if (site == null && headline == null) return
    Column(
        Modifier
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(content.copy(alpha = 0.08f))
            .clickable { onOpenLink(preview.url) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        site?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        headline?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}
