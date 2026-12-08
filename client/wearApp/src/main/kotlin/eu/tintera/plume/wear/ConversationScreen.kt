package eu.tintera.plume.wear

import eu.tintera.plume.ui.model.replyQuote
import eu.tintera.plume.ui.components.LoadNearEdges
import androidx.compose.runtime.key
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.ui.model.messageMeta
import eu.tintera.plume.resources.wear_day_time
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.core.speech.SystemSpeechToText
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.resources.mic_24dp
import eu.tintera.plume.resources.sticker_24dp
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.resources.wear_location_button
import eu.tintera.plume.resources.wear_sticker_button
import eu.tintera.plume.resources.cloud_off_24dp
import eu.tintera.plume.resources.wear_confirm_play_failed
import eu.tintera.plume.resources.wear_voice_record
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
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
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.SentMessageUpdate
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.connection_connecting
import eu.tintera.plume.resources.conversation_history_failed
import eu.tintera.plume.resources.wear_conversation_empty
import eu.tintera.plume.resources.wear_reply
import eu.tintera.plume.resources.wear_confirm_not_sent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

private val logger = Logger.withTag("WearConversation")

/** Kolik položek od začátku seznamu (nadpis, indikátor) spustí dočtení starších zpráv. */
private const val NEAR_TOP_ITEMS = 3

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
                .onSuccess { model.add(it) }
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

/**
 * U začátku seznamu dočíst starší zprávy (sdílené pravidlo [LoadNearEdges], i telefon
 * a televize; znovu i s každou dočtenou stránkou, [loaded]). Zprávy mají klíče, takže vložené
 * nahoře seznam neposunou — uživatel zůstane na zprávě, kterou četl.
 */
@Composable
private fun LoadOlderNearTop(state: TransformingLazyColumnState, loaded: Int, onNearTop: () -> Unit) {
    LoadNearEdges(
        ahead = NEAR_TOP_ITEMS,
        visible = { state.visibleIndices() },
        itemCount = { state.layoutInfo.totalItemsCount },
        loaded = { loaded },
        onNearStart = { onNearTop() },
    )
}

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
    LoadOlderNearTop(state, loaded = messages.size, onNearTop = history.onNearTop)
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
                    // Citace: `replyQuote` z ui-model (smazaná zástupně, jiný chat a příběh), jako telefon a TV.
                    quote = replyQuote(message, threadRootId = null, messages, quoted),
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
internal fun CenteredNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
    )
}

private val HEADER_AVATAR = 20.dp

/** Mezera nad začátkem bloku zpráv (a nad předělem); uvnitř bloku jen odstup seznamu 2 dp. */
private val GROUP_GAP = 2.dp
