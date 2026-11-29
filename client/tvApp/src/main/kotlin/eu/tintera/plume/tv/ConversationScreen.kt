package eu.tintera.plume.tv

import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.ui.unit.Dp
import eu.tintera.plume.core.telegram.isFailure
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.core.telegram.CallOutcome
import eu.tintera.plume.resources.content_live_location
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.resources.call_missed_24dp
import eu.tintera.plume.resources.call_received_24dp
import eu.tintera.plume.resources.call_made_24dp
import eu.tintera.plume.resources.location_on_24dp
import androidx.compose.runtime.Immutable
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.conversation_edited
import eu.tintera.plume.ui.components.DeliveryIcon
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.ui.model.delivery
import eu.tintera.plume.ui.model.conversationPlacements
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.showsSenderName
import eu.tintera.plume.ui.model.phoneOnlyText
import eu.tintera.plume.ui.model.describeText
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.origins
import eu.tintera.plume.ui.components.SameWidthStack
import eu.tintera.plume.ui.components.originText
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.ui.model.MessageMeta
import eu.tintera.plume.ui.model.messageMeta
import eu.tintera.plume.ui.model.messageKind
import eu.tintera.plume.ui.tokens.PlumeMotion
import eu.tintera.plume.ui.model.groupAlbums
import eu.tintera.plume.ui.model.hasSpoiler
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.model.kind
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.ChatAvatar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.tv.material3.Icon
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.media_play
import eu.tintera.plume.resources.play_arrow_24dp
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.RevealedSpoilers
import eu.tintera.plume.core.ui.asDayLabel
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import java.time.Instant
import java.time.ZoneId
import eu.tintera.plume.resources.chat_bubble_24dp
import eu.tintera.plume.resources.cloud_off_24dp
import eu.tintera.plume.resources.connection_connecting
import eu.tintera.plume.resources.tv_conversation_empty
import eu.tintera.plume.resources.tv_conversation_failed
import eu.tintera.plume.resources.tv_message_unsupported
import eu.tintera.plume.resources.tv_compose_button
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Konverzace jen ke čtení: hlavička s chatem, pod ní zprávy od nejstarší po nejnovější (dole),
 * text a fotky. Šipkami nahoru a dolů se jde po zprávách — každá je zaostřitelná a rámeček
 * ukazuje, kde uživatel je; seznam sám roluje za fokusem. U horního okraje se dočte starší
 * historie.
 *
 * Pod seznamem je „Napsat zprávu", kde se smí psát; odpověď a reakce jsou v nabídce podržením OK.
 */
@Composable
fun ConversationScreen(chatId: Long, playerOpen: Boolean, playingMessage: Long?, actions: MediaActions, startAt: Long? = null) {
    val state = rememberConversationState(chatId, startAt = startAt)
    val conversations = koinInject<ConversationRepository>()
    val info by produceState<ChatInfo?>(null, chatId) { value = conversations.chatInfo(chatId).getOrNull() }
    val title = chatTitle(chatId, info?.title.orEmpty())

    val interactions = remember { MessageInteractions() }
    MessageInteractionDialogs(state, interactions, title)
    Column(Modifier.fillMaxSize()) {
        ChatHeader(chatId, info)
        val messages = state.messages
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.failed -> MessageScreen(stringResource(Res.string.tv_conversation_failed), Res.drawable.cloud_off_24dp, error = true)
                messages == null -> LoadingScreen(stringResource(Res.string.connection_connecting))
                messages.isEmpty() -> MessageScreen(stringResource(Res.string.tv_conversation_empty), Res.drawable.chat_bubble_24dp)
                else -> MessageList(chatId, state, messages, title, playerOpen, playingMessage, actions, interactions)
            }
        }
        if (state.canWrite && messages != null) {
            ComposeButton(
                label = stringResource(Res.string.tv_compose_button),
                onClick = { interactions.composing = true },
                modifier = Modifier.padding(start = SAFE_HORIZONTAL, top = 8.dp, bottom = SAFE_VERTICAL + audioDockInset()),
            )
        }
    }
}

/** Hlavička konverzace a feedu kanálu: avatar a název, vpravo [trailing] (nápověda feedu). */
@Composable
fun ChatHeader(chatId: Long, info: ChatInfo?, trailing: @Composable () -> Unit = {}) {
    val savedMessagesId = LocalSavedMessagesChatId.current
    val title = info?.let { chatTitle(chatId, it.title) }.orEmpty()
    Row(
        Modifier.fillMaxWidth().padding(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = SAFE_VERTICAL, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = (info?.kind ?: ChatKind.Private).avatarShape()
        ChatAvatar(
            chatId = chatId,
            title = title,
            photoFileId = info?.avatarFileId,
            size = 56.dp,
            savedMessages = chatId == savedMessagesId,
            shape = shape,
            modifier = Modifier.storyRing(chatId, shape, savedMessages = chatId == savedMessagesId),
        )
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun MessageList(
    chatId: Long,
    state: ConversationState,
    messages: List<ChatMessage>,
    chatTitle: String,
    playerOpen: Boolean,
    /** Zpráva, jejíž video právě hraje (s frontou přehrávače se mění); `null` = nic nehraje. */
    playingMessage: Long?,
    mediaActions: MediaActions,
    interactions: MessageInteractions,
) {
    // Obrácený seznam: index 0 je nejnovější zpráva dole a nová zpráva se přidá pod ni, aniž by
    // seznam odjel. Předěl dne stojí nad první zprávou dne, v obráceném seznamu tedy ZA ní.
    val entries = remember(messages, state.itemKeys) { conversationEntries(messages, state::keyOf) }
    val newestId = (entries.first { it is Entry.Message } as Entry.Message).album.first().id
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    // Fokus na nejnovější zprávu, po zavření videa nebo prohlížeče zpátky na zprávu, ze které
    // se otevřel: přehrávač fokus odnesl a bez vrácení skončil na jiné zprávě (ověřeno na emulátoru).
    var focusTarget by remember { mutableStateOf<Long?>(null) }
    // Po odeslání z televize fokus na novou zprávu, jinak by zůstal na té, na kterou se
    // odpovídalo, a nová by visela pod spodním okrajem (ověřeno na emulátoru). Jen po odeslání
    // odsud (`sentCount`), ne na každou novou vlastní zprávu — ta z telefonu by odrolovala čtení.
    LaunchedEffect(state.sentCount) {
        if (state.sentCount == 0) return@LaunchedEffect
        focusTarget = null
        listState.animateScrollToItem(0)
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    // Nová zpráva dole, když je konec konverzace vidět. Obrácený seznam drží kotvu PODLE KLÍČE
    // (dosavadní nejnovější zprávu u spodního okraje), takže nová zpráva vznikla pod okrajem
    // a vidět nebyla: příchozí od bota se v otevřeném chatu neukázaly vůbec, u vlastní zbyl jen
    // předěl „Dnes" nad ní. Seznam proto dojede na nový konec. Kdo čte starší historii (konec
    // vidět není), toho nová zpráva neodroluje; v okně uprostřed historie ([hasNewer]) se nové
    // zprávy nepřidávají vůbec.
    val newestKey = entries.first().key
    var shownNewestKey by remember { mutableStateOf(newestKey) }
    LaunchedEffect(newestKey) {
        val previous = shownNewestKey
        shownNewestKey = newestKey
        if (previous == newestKey || state.hasNewer) return@LaunchedEffect
        // Po snímku je rozložení nové: dosavadní nejnovější zpráva drží místo u spodního okraje
        // (kotva), jen už není první. `visibleItemsInfo` by počítal i novou zprávu, která zasahuje
        // do spodního odsazení.
        withFrameNanos { }
        // Po odeslání odsud už seznam na konec jede (`sentCount`). Druhý posun by ten první
        // přerušil a fokus vyžádaný po něm by zprávu dorovnal jen ke spodní hraně, do odsazení
        // (prstenec fokusu useknutý, ověřeno na emulátoru).
        if (listState.isScrollInProgress) return@LaunchedEffect
        val previousIndex = entries.indexOfFirst { it.key == previous }
        if (previousIndex > 0 && listState.firstVisibleItemIndex == previousIndex && listState.firstVisibleItemScrollOffset == 0) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }
    val scope = rememberCoroutineScope()
    // Kanál jako pořad: po videu hrají videa NOVĚJŠÍCH zpráv; fronta se doplní i z těch, které se
    // dočetly během přehrávání (okno uprostřed historie po skoku na zprávu).
    val latestMessages by rememberUpdatedState(messages)
    val actions = remember(mediaActions, chatId) {
        mediaActions.withMoreVideos { current -> videoQueue(chatId, latestMessages.filter { it.id > current.messageId }) }
    }
    // Během přehrávání fokus přejde na zprávu právě hrajícího videa: po zavření přehrávače stojí
    // na tom, co se dívalo naposled, ne na zprávě, odkud se pustilo. U nejnovější načtené zprávy
    // se dočtou novější (ve scope obrazovky: efekt se s dalším videem ruší, zrušené čtení by
    // v `ConversationState` nechalo viset příznak, že se čte).
    LaunchedEffect(playingMessage, entries) {
        val playing = playingMessage ?: return@LaunchedEffect
        val index = entries.indexOfFirst { it is Entry.Message && it.album.any { message -> message.id == playing } }
        if (index < 0) return@LaunchedEffect
        focusTarget = (entries[index] as Entry.Message).album.first().id
        if (index <= LOAD_AHEAD) scope.launch { state.loadNewer() }
    }
    LaunchedEffect(playerOpen) {
        if (playerOpen) return@LaunchedEffect
        // Poslední přehrané video může být mimo obrazovku (fronta šla dál): napřed k němu dorolovat.
        val target = focusTarget
        val index = if (target == null) -1 else entries.indexOfFirst { it is Entry.Message && it.album.first().id == target }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.scrollToItem(index)
            withFrameNanos { }
        }
        runCatching { focus.requestFocus() }
    }
    // Skok na zprávu (hledání, citace, Rozkoukaná videa): posun na její bublinu (album, ve kterém
    // je) a fokus na ni. Po posunu se čeká snímek, ať je položka složená a fokus má kam jít.
    val jump = state.jump
    LaunchedEffect(jump) {
        val target = jump ?: return@LaunchedEffect
        val index = entries.indexOfFirst { it is Entry.Message && it.album.any { message -> message.id == target.messageId } }
        if (index >= 0) {
            focusTarget = (entries[index] as Entry.Message).album.first().id
            listState.scrollToItem(index)
            withFrameNanos { }
            runCatching { focus.requestFocus() }
        }
        state.consumeJump()
    }
    // Dočítání starší historie, když se fokus blíží nejstarší načtené zprávě (horní okraj),
    // a novější, když je načtené okno uprostřed historie a fokus se blíží spodku.
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { last -> if (last != null && last >= entries.size - LOAD_AHEAD) state.loadOlder() }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.firstOrNull()?.index }
            .collect { first -> if (first != null && first <= LOAD_AHEAD) state.loadNewer() }
    }
    // Dole je tlačítko psaní (pak stačí malá mezera) nebo nic (bezpečný okraj a místo pro dock).
    val bottomPadding = if (state.canWrite) 8.dp else SAFE_VERTICAL + audioDockInset()
    // Zpráva vyšší než seznam se šipkou napřed odroluje (TallItemScroll).
    val tall = rememberTallItemScroll(listState, reverse = true, paddingTop = SAFE_VERTICAL, paddingBottom = bottomPadding)
    LazyColumn(
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(
            start = SAFE_HORIZONTAL,
            end = SAFE_HORIZONTAL,
            top = SAFE_VERTICAL,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().then(tall.listModifier),
    ) {
        items(entries, key = { it.key }) { entry ->
            when (entry) {
                is Entry.Day -> DayDivider(entry.timestamp)
                is Entry.Message -> {
                    val id = entry.album.first().id
                    val quotedId = entry.album.first().replyToMessageId
                    // OK na zprávě bez média, která na něco odpovídá, skočí na citovanou zprávu.
                    val pick = if (entry.album.size > 1) remember(id) { AlbumPick() } else null
                    // OK: médium, jinak odkaz na Telegram v textu (chat, příspěvek), jinak skok na
                    // citovanou zprávu. Odkaz má přednost před citací — v odpovědi s odkazem je
                    // odkaz to nové, co zpráva nese.
                    val link = entry.album.firstOrNull { it.text.isNotBlank() }?.let { telegramLinkOf(it.entities) }
                    val article = entry.album.firstNotNullOfOrNull { it.linkPreview?.takeIf { preview -> preview.instantView } }
                    val open = mediaOpenAction(chatId, entry.album, messages, actions, pick = pick)
                        ?: article?.let { preview -> { actions.openArticle(preview.url) } }
                        ?: link?.let { url -> { actions.openLink(url, id) } }
                        ?: quotedId?.let { quoted -> { scope.launch { state.jumpTo(quoted) } } }
                    MessageRow(
                        album = entry.album,
                        chatTitle = chatTitle,
                        onOpen = open?.let {
                            {
                                focusTarget = id
                                it()
                            }
                        },
                        onLongPress = { interactions.actionsFor = entry.album.first() }.takeIf { !entry.album.first().isService },
                        quote = quotedId?.let(state::quote),
                        albumPick = pick,
                        transcript = interactions.transcripts.of(entry.album.first()),
                        // Metadata pod bublinou (`messageMeta` z :client:ui-model, jako hodinky):
                        // „přečteno" jen u nejnovější vlastní zprávy (`readBadge`, jako telefon).
                        meta = messageMeta(entry.album, state.lastReadOutboxMessageId, entry.readBadge),
                        // Blok bublin téhož odesílatele (`conversationPlacements`, jako telefon a hodinky).
                        block = MessageBlock(joinsOlder = entry.joinsOlder, joinsNewer = entry.joinsNewer),
                        modifier = tall.item(entry.key).then(if (id == (focusTarget ?: newestId)) Modifier.focusRequester(focus) else Modifier),
                    )
                }
            }
        }
    }
}

/** Položka konverzace: zpráva, nebo předěl dne (klíč je den, ať dočtení historie nezmění kotvu). */
internal sealed interface Entry {
    val key: Any

    data class Day(val timestamp: Int, val epochDay: Long) : Entry {
        override val key: Any get() = "day-$epochDay"
    }

    /**
     * Zpráva, nebo album ([album] má víc zpráv se stejným `mediaAlbumId`, od nejstarší) jako jedna
     * bublina. [readBadge]: hlásí „přečteno".
     */
    data class Message(
        val album: List<ChatMessage>,
        override val key: Any,
        val readBadge: Boolean = false,
        /** Navazuje na starší / novější zprávu téhož bloku (`conversationPlacements`). */
        val joinsOlder: Boolean = false,
        val joinsNewer: Boolean = false,
    ) : Entry
}

/** Sousední zprávy téhož alba v jedné bublině (`groupAlbums` z :client:ui-model, jako telefon). */
internal fun albums(messages: List<ChatMessage>): List<List<ChatMessage>> = groupAlbums(messages)

/**
 * Zprávy od nejnovější, s předělem dne za poslední (v čase první) zprávou každého dne.
 *
 * Místo položky mezi sousedy (začátek dne, odznak přečtení) počítá `conversationPlacements`
 * z :client:ui-model, totéž jako telefon a hodinky. Bloky a časové předěly televize zatím
 * nekreslí (bubliny mají pevný tvar, čas ukazuje zaostřená zpráva).
 */
internal fun conversationEntries(messages: List<ChatMessage>, keyOf: (Long) -> Long): List<Entry> {
    val zone = ZoneId.systemDefault()
    val newestFirst = albums(messages).asReversed()
    // Skupina alba jde od nejstarší, pravidlo chce zprávy položky od nejnovější.
    val placements = conversationPlacements(newestFirst) { it.asReversed() }
    return buildList {
        newestFirst.forEachIndexed { index, group ->
            val oldest = group.first()
            val placement = placements[index]
            add(
                Entry.Message(
                    group,
                    keyOf(oldest.id),
                    readBadge = placement.readBadge,
                    joinsOlder = placement.joinsOlder,
                    joinsNewer = placement.joinsNewer,
                ),
            )
            if (placements[index].startsDay) {
                val epochDay = Instant.ofEpochSecond(oldest.timestamp.toLong()).atZone(zone).toLocalDate().toEpochDay()
                add(Entry.Day(oldest.timestamp, epochDay))
            }
        }
    }
}

/** Předěl dne: nezaostřitelný — šipka ho přeskočí, seznam ho ukáže spolu se zprávou pod ním. */
@Composable
private fun DayDivider(timestamp: Int) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(
            timestamp.asDayLabel(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MessageRow(
    album: List<ChatMessage>,
    chatTitle: String,
    onOpen: (() -> Unit)?,
    onLongPress: (() -> Unit)?,
    quote: ChatMessage?,
    modifier: Modifier,
    /** Výběr položky alba šipkami do strany; `null` = album se otevírá na první. */
    albumPick: AlbumPick? = null,
    /** Přepis hlasovky nebo kolečka pod záznamem ([Transcripts]); `null` = žádný. */
    transcript: TranscriptRequest? = null,
    /**
     * Metadata pod bublinou (čas u zaostřené, „upraveno", reakce, odznak doručení — „přečteno" jen
     * u vybraných zpráv). `null` (komentáře kanálu): z alba, bez stavu doručení.
     */
    meta: MessageMeta? = null,
    /** Místo v bloku bublin téhož odesílatele; komentáře kanálu bloky nemají. */
    block: MessageBlock = MessageBlock(),
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    // Komentáře kanálu ukazatel přečtení nemají — stav doručení se u nich nekreslí (jako dřív).
    val shownMeta = meta ?: messageMeta(album, lastReadOutboxMessageId = null, readBadge = false).copy(badge = null)
    // Popisek alba nese jen jedna z jeho zpráv; odesílatel a čas jsou z první.
    val message = album.first()
    val captioned = album.firstOrNull { it.text.isNotBlank() } ?: message
    val video = message.media as? MessageMedia.Video
    val isAlbum = album.size > 1
    // Spoiler v textu: první OK ho odkryje, teprve další dělá, co zpráva umí (médium, citace).
    var spoilersRevealed by remember(captioned.id) { mutableStateOf(false) }
    val hiddenSpoiler = !spoilersRevealed && captioned.text.isNotEmpty() && captioned.entities.hasSpoiler()
    // Fotka nebo video se spoilerem či citlivým obsahem: odkryje je totéž první OK (u alba
    // všechny položky naráz). Mizející médium se neodkrývá nikdy (HiddenMedia.kt).
    val spoilers = koinInject<RevealedSpoilers>()
    val revealedIds = revealedSpoilers()
    val hiddenMedia = album.filter { it.media.hasSpoilerCover && !it.isSelfDestruct && it.id !in revealedIds }
    val hidden = hiddenSpoiler || hiddenMedia.isNotEmpty()
    // Zpráva s médiem se OK otevře (`combinedClickable` na televizi bere i DPAD_CENTER): video se
    // pustí, fotka a album otevřou prohlížeč. PODRŽENÍ OK otevře nabídku (reakce, odpověď) —
    // `combinedClickable` dlouhý stisk klávesy pozná sám. Zpráva bez akce jen drží fokus.
    // Právě hrající hlasovka nebo skladba: šipky vlevo a vpravo ji přetáčejí. Jinde šipka do
    // strany nic nedělá (zprávy jsou pod sebou), takže ji nikomu nebere.
    val audio = LocalAudioPlayer.current
    val playingHere = audio != null && audio.current?.messageId == message.id &&
        (message.media is MessageMedia.VoiceNote || message.media is MessageMedia.Audio)
    val focusModifier = modifier
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (albumPick != null && album.size > 1) {
                // Šipky do strany vybírají položku alba (v konverzaci jinak nic nedělají, zprávy
                // jsou pod sebou); na krajích se drží, ať fokus neuteče stranou.
                Modifier.onPreviewKeyEvent { event ->
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key == Key.DirectionLeft -> { albumPick.index = (albumPick.index - 1).coerceAtLeast(0); true }
                        event.key == Key.DirectionRight -> { albumPick.index = (albumPick.index + 1).coerceAtMost(album.lastIndex); true }
                        else -> false
                    }
                }
            } else if (playingHere) {
                Modifier.onPreviewKeyEvent { event ->
                    val step = if (message.media is MessageMedia.VoiceNote) SEEK_VOICE_MS else SEEK_AUDIO_MS
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key == Key.DirectionLeft -> { audio.seekBy(-step); true }
                        event.key == Key.DirectionRight -> { audio.seekBy(step); true }
                        else -> false
                    }
                }
            } else {
                Modifier
            },
        )
        .then(
            if (onOpen != null || onLongPress != null || hidden) {
                // Bez vlnky přes celou šířku řádku: fokus nese rámeček bubliny.
                Modifier.combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = if (video != null && !isAlbum && !hidden && onOpen != null) stringResource(Res.string.media_play) else null,
                    onLongClick = onLongPress,
                    onClick = if (hidden) {
                        {
                            spoilersRevealed = true
                            hiddenMedia.forEach { spoilers.reveal(it.id) }
                        }
                    } else {
                        onOpen ?: {}
                    },
                )
            } else {
                Modifier.focusable()
            },
        )
    // Druh bloku: pravidlo `messageKind` z :client:ui-model, totéž jako telefon a hodinky.
    val kind = messageKind(message, album.takeIf { isAlbum })
    if (kind == MessageKind.Service || kind == MessageKind.GiftNotice) {
        // Dárek televize kreslí jako ostatní oznámení, textem (karta dárku je jen na telefonu).
        Box(focusModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                message.text.ifEmpty { message.description?.resolve().orEmpty() },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .focusRing(focused, RoundedCornerShape(50))
                    .background(colors.surfaceVariant, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        return
    }
    val outgoing = message.isOutgoing
    // Příchozí bublina (i karta s médiem, mizející zpráva a přepis pod kolečkem) v tlumené
    // `surfaceContainerHigh`, ne `surfaceVariant`: bez metadat jde o čtení obsahu a světlejší
    // šedá plocha přes celou šířku byla ze tří metrů nejtěžší věc na obrazovce. Text zůstává
    // `onSurfaceVariant` — na tmavší ploše má kontrastu víc, ne míň.
    val container = if (outgoing) colors.primaryContainer else TvColors.surfaces.containerHigh
    val content = if (outgoing) colors.onPrimaryContainer else colors.onSurfaceVariant
    // Jméno jen u první zprávy bloku (`showsSenderName` z :client:ui-model, jako telefon a hodinky);
    // dřív se opakovalo nad každou bublinou.
    val sender = message.senderName?.takeIf { message.showsSenderName(block.joinsOlder) }
    // Tvar bubliny v bloku: na straně odesílatele stažené rohy tam, kde navazuje soused.
    val shapes = remember(outgoing, block) { bubbleShapes(outgoing, block) }
    // Značky původu (přeposlání, „přes @bot“) sdílené s telefonem a hodinkami (`origins` z :client:ui-model).
    val origins = message.origins()
    // Odkazy a zmínky v barvě motivu; v odchozí bublině `primary` na `primaryContainer` kontrast
    // nemá, tam je barva textu a odliší je podtržení (rememberRichText).
    val accent = if (outgoing) content else colors.primary
    val richCaption = rememberRichText(captioned.text, captioned.entities, content, accent, spoilersRevealed)
    // Fotka, video a album jako na telefonu („Médium bez bubliny" v konverzace-zobrazeni.md):
    // bez popisku a citace holé na ploše, s nimi jedna karta, ve které jde snímek od kraje ke kraji.
    val visual = isAlbum || message.media is MessageMedia.Photo || video != null
    // Mizející hlasovka nebo kolečko: místo přehrávače oznámení (fotka a video jdou dál, zakryje
    // je VisualMedia).
    if (message.isSelfDestruct && !visual) {
        Box(
            focusModifier.fillMaxWidth(),
            contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            MessageWithMeta(shownMeta, outgoing, focused) {
                Column(
                    Modifier
                        .widthIn(max = BUBBLE_MAX_WIDTH)
                        .focusRing(focused, shapes.ring)
                        .clip(shapes.bubble)
                        .background(container)
                        .padding(16.dp),
                ) {
                    if (sender != null) {
                        Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        Spacer(Modifier.height(4.dp))
                    }
                    SelfDestructNotice(content)
                }
            }
        }
        return
    }
    // Kolečko: kulaté, bez bubliny, přehrává se na místě (VideoNotes.kt).
    // Jak televize druh nakreslí. Co neumí jako telefon, rozhoduje se tu VÝSLOVNĚ:
    val layout = when (kind) {
        MessageKind.VideoNote -> TvLayout.VideoNote
        // Holé médium umí televize jen u fotky, videa a alba; poloha, GIF, placené médium, příběh
        // a velký náhled souboru jdou do bubliny s popisem.
        MessageKind.BareMedia -> if (visual) TvLayout.Visual else TvLayout.Bubble
        // Samolepka a animované emoji bez bubliny jako na telefonu; citlivou samolepku televize
        // odkrýt neumí, ta jde do bubliny s řádkem „ukáže jen telefon". Kostka zatím jako znak
        // v bublině („🎲 6").
        MessageKind.Sticker -> when (val media = message.media) {
            is MessageMedia.Sticker -> if (media.isSensitive) TvLayout.Bubble else TvLayout.Sticker
            is MessageMedia.AnimatedEmoji -> TvLayout.Sticker
            else -> TvLayout.Bubble
        }
        // Velká emoji, anketa, seznam úkolů, widget a karta odkazu: zatím bublina (text, popis,
        // náhled odkazu uvnitř).
        is MessageKind.LargeEmoji, MessageKind.Poll, MessageKind.Checklist,
        MessageKind.Widget, MessageKind.LinkPreviewCard -> TvLayout.Bubble
        // Bublinu si vynutila citace, přeposlání nebo náhled odkazu u snímku. Kolečko a snímek do
        // bubliny televize dát neumí: kolečko zůstává kolečkem, snímek jde do karty (MediaCard nese
        // citaci i značku přeposlání).
        MessageKind.Bubble -> when {
            message.media is MessageMedia.VideoNote -> TvLayout.VideoNote
            visual -> TvLayout.Visual
            else -> TvLayout.Bubble
        }
        MessageKind.Service, MessageKind.GiftNotice -> error("servisní zprávy se vrátily výš")
    }
    if (layout == TvLayout.VideoNote) {
        val note = message.media as MessageMedia.VideoNote
        Box(
            focusModifier.fillMaxWidth(),
            contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Column(horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
                VideoNoteBubble(message, note, sender, focused)
                // Přepis kolečka v kartě v barvě bubliny pod ním (jako na telefonu).
                if (transcript != null) {
                    Spacer(Modifier.height(8.dp))
                    TranscriptText(
                        message,
                        transcript,
                        content,
                        Modifier
                            .widthIn(max = TRANSCRIPT_CARD_WIDTH)
                            .background(container, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
        return
    }
    if (layout == TvLayout.Sticker) {
        // Samolepka bez bubliny: na ploše stránky, prstenec fokusu po zaobleném čtverci kolem ní.
        // Animace hraje jen na zaostřené zprávě (Stickers.kt).
        val ring = Modifier.focusRing(focused, STICKER_RING_SHAPE).clip(STICKER_SHAPE)
        Box(
            focusModifier.fillMaxWidth(),
            contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            MessageWithMeta(shownMeta, outgoing, focused) {
                Column(horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
                    if (sender != null) {
                        Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    when (val media = message.media) {
                        is MessageMedia.Sticker -> TvSticker(media, STICKER_SIZE, playing = focused, modifier = ring)
                        is MessageMedia.AnimatedEmoji -> TvAnimatedEmoji(media, ANIMATED_EMOJI_SIZE, playing = focused, modifier = ring)
                        else -> error("rozložení samolepky jen pro samolepku a animované emoji")
                    }
                }
            }
        }
        return
    }
    if (layout == TvLayout.Visual) {
        Box(
            focusModifier.fillMaxWidth(),
            contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            // Přeposlané médium jde do karty: „Přeposláno od …" potřebuje plochu, na holé fotce
            // by se nedalo přečíst.
            // Vybraná položka alba se ukazuje jen na zaostřeném albu.
            val selected = albumPick?.index?.takeIf { focused && isAlbum }
            MessageWithMeta(shownMeta, outgoing, focused) {
                if (captioned.text.isBlank() && quote == null && origins.isEmpty()) {
                    BareMedia(album, sender, focused, selected, shapes)
                } else {
                    MediaCard(album, richCaption, sender, origins, quote, chatTitle, container, content, focused, selected, shapes)
                }
            }
        }
        return
    }
    Box(
        focusModifier.fillMaxWidth(),
        contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        // Odpověď je karta ze dvou částí, jako na telefonu: nahoře citace v tónované ploše, pod
        // ní odpověď v barvě bubliny, bez čáry a bez vnořené kartičky. Obě části mají šířku
        // širší z nich (`IntrinsicSize.Max`) — uvnitř bubliny není nic se `SubcomposeLayout`.
        MessageWithMeta(shownMeta, outgoing, focused) {
            Column(
                Modifier
                    .widthIn(max = BUBBLE_MAX_WIDTH)
                    .width(IntrinsicSize.Max)
                    .focusRing(focused, shapes.ring)
                    .clip(shapes.bubble)
                    .background(container),
            ) {
                if (quote != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.tertiaryContainer)
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                    ) {
                        // Má-li karta hlavičku, je jméno odesílatele v ní (jako na telefonu).
                        if (sender != null) {
                            Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.onTertiaryContainer)
                            Spacer(Modifier.height(6.dp))
                        }
                        QuoteContent(quote, chatTitle, message.replyQuote)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    if (sender != null && quote == null) {
                        Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        Spacer(Modifier.height(4.dp))
                    }
                    if (origins.isNotEmpty()) {
                        OriginLabels(origins, content)
                        Spacer(Modifier.height(6.dp))
                    }
                    val isAudio = message.media is MessageMedia.VoiceNote || message.media is MessageMedia.Audio
                    if (isAudio) {
                        AudioBubbleContent(message, content, seekHint = focused && playingHere)
                        if (transcript != null) {
                            Spacer(Modifier.height(8.dp))
                            TranscriptText(message, transcript, content)
                        }
                    }
                    // Samolepka v bublině (bublinu si vynutila citace nebo přeposlání), poloha, kontakt
                    // a hovor jako řádek s ikonou — dřív jen „ukáže jen telefon".
                    val drawnRow = message.media?.let { media -> TvAttachmentRow(media, content, playing = focused) } == true
                    // Co televize v bublině nenakreslí, ohlásí řádkem „… · ukáže jen telefon" — i nad
                    // popiskem (dřív zbyl jen popisek a GIF nebo soubor zmizel beze stopy).
                    val phoneOnly = message.phoneOnlyOnTv()
                    if (phoneOnly) {
                        PhoneOnlyNotice(message.phoneOnlyText().resolve(), content)
                        Spacer(Modifier.height(6.dp))
                    }
                    // Vlastní text s formátováním; bez něj náš popis (servisní…), popis přílohy
                    // (znak animovaného emoji, kostka) a teprve pak obecná věta.
                    val text = if (captioned.text.isNotEmpty()) {
                        richCaption
                    } else if (isAudio || phoneOnly || drawnRow) {
                        AnnotatedString("")
                    } else {
                        AnnotatedString(
                            message.description?.resolve()
                                ?: message.media?.describeText()?.resolve()?.takeIf { it.isNotBlank() }
                                ?: stringResource(Res.string.tv_message_unsupported),
                        )
                    }
                    if (text.isNotEmpty()) {
                        if (isAudio) Spacer(Modifier.height(8.dp))
                        Text(text, style = MaterialTheme.typography.bodyLarge, color = content, inlineContent = rememberCustomEmojiContent(text))
                    }
                    // Náhled odkazu (web, nadpis, popis; u článku výzva ke čtení v aplikaci).
                    captioned.linkPreview?.let { preview ->
                        Spacer(Modifier.height(8.dp))
                        LinkPreviewCard(preview, content, accent)
                    }
                }
            }
        }
    }
}

/**
 * Zpráva s metadaty MIMO bublinu, jako na telefonu: v bublině (kartě, holém snímku) je jen
 * obsah. Velké plnobarevné bubliny s časem, reakcemi a stavem uvnitř byly na televizi těžké
 * a metadata v nich rušila čtení.
 *
 * - **Čas jen u zaostřené zprávy, vedle bubliny** na vnější straně (odchozí vlevo, příchozí
 *   vpravo), u jejího spodku. Telefon ho odkrývá tahem do strany; televize tah nemá, a fokus je
 *   přesně „tahle zpráva mě zajímá". **Místo má vyhrazené** (průhledný, ne pryč), takže se při
 *   pohybu fokusu nic nepřeskládá: ani šířka bubliny, ani výška řádku.
 * - **Pod bublinou** na ploše a zarovnané k její straně: reakce (sdílený čip z
 *   `:client:ui-components`), „upraveno" (trvale — že se zpráva změnila, se odjinud nedozvíme)
 *   a u odchozí stav doručení. „Přečteno" jen u nejnovější zprávy (`readBadgeItems`), hodiny
 *   a fajfka „odesláno" u každé, vykřičník vždycky — tatáž pravidla jako na telefonu.
 * - Barvy patří PLOŠE (`onSurfaceVariant`), ne bublině.
 *
 * Prstenec fokusu kreslí bublina sama (přes `focused`), takže obepíná jen ji; zaostřitelný
 * prvek je dál celý řádek.
 */
@Composable
private fun MessageWithMeta(
    meta: MessageMeta,
    outgoing: Boolean,
    focused: Boolean,
    bubble: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (outgoing) FocusedTime(meta.timestamp, focused, outgoing = true)
            bubble()
            if (!outgoing) FocusedTime(meta.timestamp, focused, outgoing = false)
        }
        val badge = meta.badge
        if (meta.reactions.isNotEmpty() || meta.edited || badge != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
            ) {
                if (meta.reactions.isNotEmpty()) ReactionChips(meta.reactions, Modifier.widthIn(max = BUBBLE_MAX_WIDTH))
                if (meta.edited) {
                    Text(
                        stringResource(Res.string.conversation_edited),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                badge?.let { DeliveryIcon(it, tint = colors.onSurfaceVariant, failedTint = colors.error, size = DELIVERY_SIZE) }
            }
        }
    }
}

/**
 * Čas vedle bubliny, viditelný jen u zaostřené zprávy. Průhledný, ne vynechaný: místo zůstává,
 * takže se bublina při pohybu fokusu neposune. Prolnutí bez překmitu (effects spec).
 */
@Composable
private fun FocusedTime(timestamp: Int, focused: Boolean, outgoing: Boolean) {
    val alpha by animateFloatAsState(if (focused) 1f else 0f, PlumeMotion.fastEffects(), label = "focused-time")
    Text(
        timestamp.asTimeOfDay(),
        style = MaterialTheme.typography.labelMedium.tabular(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .padding(start = if (outgoing) 0.dp else TIME_GAP, end = if (outgoing) TIME_GAP else 0.dp, bottom = 10.dp)
            .graphicsLayer { this.alpha = alpha },
    )
}

/**
 * Snímek bez popisku a citace: holý na ploše konverzace, bez bubliny — bublina kolem obrázku
 * nemá co ohraničovat a jen přidává rám (jako na telefonu a v Google Zprávách). Jméno odesílatele
 * nad snímkem je odsazené jako text v bublině. Fokus nese rámeček po tvaru snímku.
 *
 * **Čas na snímku NENÍ** (dřív pilulka v rohu): leží vedle snímku jako u každé jiné zprávy
 * ([MessageWithMeta]), jen u zaostřené. Pilulka zakrývala roh fotky trvale a byla jediná
 * výjimka z pravidla „metadata mimo obsah"; snímek je pevný obdélník, takže místo vedle něj
 * funguje stejně jako u bubliny.
 */
@Composable
private fun BareMedia(album: List<ChatMessage>, sender: String?, focused: Boolean, selected: Int?, shapes: BubbleShapes) {
    val colors = MaterialTheme.colorScheme
    val message = album.first()
    Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
        if (sender != null) {
            Text(
                sender,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            )
        }
        Box(
            Modifier
                .focusRing(focused, shapes.ring)
                .clip(shapes.bubble),
        ) {
            VisualMedia(album, selected = selected)
        }
    }
}

/**
 * Snímek s popiskem, citací nebo značkou původu: JEDNA karta v barvě bubliny (anatomie karty,
 * `MessageCardParts` z :client:ui-model) — nahoře hlavička (citace v tónovém dílu, jméno, značky
 * původu), pod ní snímek od kraje ke kraji (bez vlastního zaoblení, ořezává karta) a pod ním
 * popisek. Čas a reakce jsou mimo kartu ([MessageWithMeta]).
 *
 * Hlavička a popisek mají přesně šířku snímku (`SameWidthStack` z :client:ui-components, jako
 * telefon a hodinky), jinak by se dlouhý popisek roztáhl vedle úzké fotky. Dřív to tu dělalo
 * `IntrinsicSize.Min`, které stálo na tom, že snímek má pevnou šířku.
 */
@Composable
private fun MediaCard(
    album: List<ChatMessage>,
    caption: AnnotatedString,
    sender: String?,
    origins: List<MessageOrigin>,
    quote: ChatMessage?,
    chatTitle: String,
    container: Color,
    content: Color,
    focused: Boolean,
    selected: Int?,
    shapes: BubbleShapes,
) {
    val colors = MaterialTheme.colorScheme
    SameWidthStack(
        modifier = Modifier
            .focusRing(focused, shapes.ring)
            .clip(shapes.bubble)
            .background(container),
        above = {
            Column(Modifier.fillMaxWidth()) {
                if (quote != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.tertiaryContainer)
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                    ) {
                        if (sender != null) {
                            Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.onTertiaryContainer)
                            Spacer(Modifier.height(6.dp))
                        }
                        QuoteContent(quote, chatTitle, album.firstNotNullOfOrNull { it.replyQuote })
                    }
                } else if (sender != null) {
                    Text(
                        sender,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (origins.isNotEmpty()) 0.dp else 8.dp),
                    )
                }
                if (origins.isNotEmpty()) {
                    OriginLabels(origins, content, Modifier.padding(start = 16.dp, end = 16.dp, top = if (sender != null && quote == null) 4.dp else 12.dp, bottom = 8.dp))
                }
            }
        },
        anchor = { VisualMedia(album, selected = selected) },
        below = {
            if (caption.isNotBlank()) {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = content,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
                )
            }
        },
    )
}

/**
 * Snímek zprávy bez vlastního rámu (tvar dává holý snímek nebo karta): album jako mřížka,
 * fotka, nebo video.
 */
@Composable
private fun VisualMedia(album: List<ChatMessage>, selected: Int? = null) {
    val message = album.first()
    when {
        album.size > 1 -> AlbumGrid(album, selected)
        message.media is MessageMedia.Photo -> MessagePhoto(
            message.media as MessageMedia.Photo,
            mediaCover(message.id, message.media, message.isSelfDestruct),
            RectangleShape,
        )
        message.media is MessageMedia.Video -> MessageVideo(
            message.media as MessageMedia.Video,
            RectangleShape,
            cover = mediaCover(message.id, message.media, message.isSelfDestruct),
        )
    }
}

/**
 * Album v bublině: až čtyři náhledy ve dvou řadách po dvou, u posledního „+N" za ostatní.
 * Celé album se prochází v prohlížeči (OK na bublině), mřížka jen ukazuje, co v něm je.
 */
@Composable
private fun AlbumGrid(album: List<ChatMessage>, selected: Int?) {
    val media = album.filter { it.media != null }
    val shown = media.take(ALBUM_TILES)
    // Vybraná položka za posledním náhledem („+N") zvýrazní poslední náhled; které to je, říká
    // počítadlo nahoře.
    val highlighted = selected?.coerceAtMost(shown.lastIndex)
    Box {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEachIndexed { column, item ->
                        val position = row * 2 + column
                        AlbumTile(
                            item.media!!,
                            mediaCover(item.id, item.media, item.isSelfDestruct),
                            more = if (position == shown.lastIndex) media.size - shown.size else 0,
                            selected = position == highlighted,
                        )
                    }
                }
            }
        }
        if (selected != null) {
            Text(
                "${selected + 1} / ${media.size}",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun AlbumTile(media: MessageMedia, cover: MediaCover?, more: Int, selected: Boolean) {
    // Zakryté médium se ani nestahuje: dekódovaný obrázek by čekal v paměti na odkrytí.
    val fileId = when (media) {
        is MessageMedia.Photo -> media.fileId
        is MessageMedia.Video -> media.thumbnailFileId
        else -> null
    }?.takeIf { cover == null }
    val targetPx = with(LocalDensity.current) { ALBUM_TILE_HEIGHT.roundToPx() }
    val image = rememberImage(fileId, targetPx)
    Box(
        Modifier
            .width(ALBUM_TILE_WIDTH)
            .height(ALBUM_TILE_HEIGHT)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (cover != null) {
            MediaCoverBox(cover, media.minithumbnail, isVideo = media is MessageMedia.Video, modifier = Modifier.fillMaxSize(), hint = false)
        }
        if (selected) {
            Box(Modifier.fillMaxSize().border(4.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)))
        }
        if (media is MessageMedia.Video && cover == null) {
            Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        if (more > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Text("+$more", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
        }
    }
}

/**
 * Fotka v bublině: varianta pro bublinu (ne největší), zmenšená na šířku bubliny. Zakrytá
 * ([cover]) se nestahuje a místo ní je zakrytí v poměru stran fotky.
 */
@Composable
private fun MessagePhoto(photo: MessageMedia.Photo, cover: MediaCover?, shape: Shape = RoundedCornerShape(12.dp)) {
    if (cover != null) {
        val ratio = if (photo.width > 0 && photo.height > 0) photo.width.toFloat() / photo.height else 1f
        MediaCoverBox(
            cover,
            photo.minithumbnail,
            isVideo = false,
            modifier = Modifier.height(PHOTO_HEIGHT).width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f)).clip(shape),
        )
        return
    }
    val targetPx = with(LocalDensity.current) { PHOTO_HEIGHT.roundToPx() }
    val image = rememberImage(photo.fileId, targetPx)
    Box(
        Modifier
            .height(PHOTO_HEIGHT)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        image?.let {
            val ratio = it.width.toFloat() / it.height.coerceAtLeast(1)
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.height(PHOTO_HEIGHT).width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f)),
            )
        } ?: Spacer(Modifier.size(PHOTO_HEIGHT))
    }
}

/** Náhled videa v bublině: první snímek, uprostřed tlačítko přehrát, v rohu délka. */
@Composable
internal fun MessageVideo(
    video: MessageMedia.Video,
    shape: Shape = RoundedCornerShape(12.dp),
    /** Spoiler, citlivé nebo mizející: místo náhledu zakrytí ([MediaCoverBox]), délka zůstává. */
    cover: MediaCover? = null,
) {
    val targetPx = with(LocalDensity.current) { PHOTO_HEIGHT.roundToPx() }
    val thumbnail = rememberImage(video.thumbnailFileId.takeIf { cover == null }, targetPx)
    val watched = rememberWatched(video)
    val ratio = if (video.width > 0 && video.height > 0) video.width.toFloat() / video.height else 16f / 9f
    Box(
        Modifier
            .height(PHOTO_HEIGHT)
            .width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f))
            .clip(shape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        thumbnail?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (cover != null) {
            MediaCoverBox(cover, video.minithumbnail, isVideo = true, modifier = Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }
        // Rozkoukané: kde se skončilo i číslem — u hodinového videa je proužek po minutě
        // sledování pár bodů (jako na telefonu).
        Text(
            watched?.progressLabel() ?: video.durationSeconds.asDuration(),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        watched?.let { WatchedBar(it, Modifier.align(Alignment.BottomCenter)) }
    }
}

internal fun Int.asDuration(): String = formatDuration(this)

/** Zaoblení bubliny; stažený roh v bloku je [JOINED_CORNER]. */
internal val BUBBLE_CORNER = 20.dp
internal val JOINED_CORNER = 6.dp
private val BUBBLE_MAX_WIDTH = 720.dp

/** Mezera mezi bublinou a časem vedle ní. */
private val TIME_GAP = 12.dp

/** Ikona doručení pod bublinou — větší než na telefonu (16 dp), čte se ze tří metrů. */
private val DELIVERY_SIZE = 20.dp
private val PHOTO_HEIGHT = 240.dp
private val ALBUM_TILE_WIDTH = 220.dp
private val ALBUM_TILE_HEIGHT = 150.dp
private const val ALBUM_TILES = 4

/** Kolik zpráv před nejstarší načtenou se dočítá další stránka. */
private const val LOAD_AHEAD = 8

/**
 * Značky původu nad obsahem: „Přeposláno od **Jana**“, „přes **@gif**“ (text se jménem tučně
 * sdílený s telefonem a hodinkami, `originText` z :client:ui-components), ztlumené, s ikonou.
 */
@Composable
private fun OriginLabels(origins: List<MessageOrigin>, content: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        origins.forEach { origin ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when (origin) {
                    is MessageOrigin.Forwarded -> Res.drawable.forward_24dp
                    is MessageOrigin.ViaBot -> Res.drawable.smart_toy_24dp
                }
                Icon(painterResource(icon), contentDescription = null, tint = content.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(originText(origin), style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Šířka karty s přepisem pod kolečkem (širší než kolečko, užší než bublina). */
private val TRANSCRIPT_CARD_WIDTH = 420.dp

/** Jak televize nakreslí druh zprávy (`MessageKind` z :client:ui-model) — viz `MessageRow`. */
private enum class TvLayout { VideoNote, Visual, Sticker, Bubble }

/**
 * Nekreslí televize obsah téhle zprávy v bublině? Pak dostane řádek „… · ukáže jen telefon"
 * (`phoneOnlyText` z :client:ui-model). `when` bez `else`: nový druh přílohy se tu musí rozhodnout.
 */
internal fun ChatMessage.phoneOnlyOnTv(): Boolean {
    // Hlasovat, odškrtávat a widget ovládat jde jen na telefonu; popis („Anketa: …") je v řádku.
    if (poll != null || checklist != null || widget != null) return true
    return when (val attachment = media) {
        null -> false
        // Přehrávač v bublině.
        is MessageMedia.VoiceNote, is MessageMedia.Audio -> false
        // Kreslí se mimo bublinu (karta se snímkem, kolečko), sem nepřijdou.
        is MessageMedia.Photo, is MessageMedia.Video, is MessageMedia.VideoNote -> false
        // Animované emoji se kreslí jako samolepka (i v bublině), kostka zatím znakem („🎲 6").
        is MessageMedia.AnimatedEmoji, is MessageMedia.Dice -> false
        // Řádek s ikonou v bublině (`TvAttachmentRow`); samolepka i bez bubliny.
        is MessageMedia.Location, is MessageMedia.Contact, is MessageMedia.Call -> false
        // Citlivou samolepku televize odkrýt neumí.
        is MessageMedia.Sticker -> attachment.isSensitive
        is MessageMedia.Animation, is MessageMedia.Document, is MessageMedia.PaidMedia, is MessageMedia.Product,
        is MessageMedia.Attachment, is MessageMedia.Giveaway, is MessageMedia.Gift, is MessageMedia.Story -> true
    }
}

/** Řádek o obsahu, který ukáže jen telefon: ikona telefonu a popis, ztlumeně jako značka původu. */
@Composable
private fun PhoneOnlyNotice(text: String, content: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(Res.drawable.smartphone_24dp), contentDescription = null, tint = content.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


/** Místo zprávy v bloku bublin téhož odesílatele (`ConversationPlacement` z :client:ui-model). */
@Immutable
internal data class MessageBlock(val joinsOlder: Boolean = false, val joinsNewer: Boolean = false)

/** Tvar bubliny a k ní soustředný tvar prstence fokusu. */
@Immutable
internal data class BubbleShapes(val bubble: Shape, val ring: Shape)

/**
 * Tvar bubliny v bloku jako na telefonu a hodinkách: na straně odesílatele stažený roh nahoře,
 * když navazuje starší zpráva, a dole, když navazuje novější. Prstenec fokusu má rohy soustředné
 * s každým zvlášť. Mezera mezi bublinami zůstává 8 dp — prstenec sahá 6 dp za okraj a potřebuje
 * ji; blok nese tvar, ne těsnější řazení.
 */
internal fun bubbleShapes(outgoing: Boolean, block: MessageBlock): BubbleShapes {
    val top = if (block.joinsOlder) JOINED_CORNER else BUBBLE_CORNER
    val bottom = if (block.joinsNewer) JOINED_CORNER else BUBBLE_CORNER
    val (topStart, topEnd, bottomEnd, bottomStart) = if (outgoing) {
        listOf(BUBBLE_CORNER, top, bottom, BUBBLE_CORNER)
    } else {
        listOf(top, BUBBLE_CORNER, BUBBLE_CORNER, bottom)
    }
    return BubbleShapes(
        bubble = RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart),
        ring = focusRingShape(topStart, topEnd, bottomEnd, bottomStart),
    )
}

/**
 * Příloha, kterou televize v bublině nakreslí jako řádek nebo obrázek: samolepka a animované emoji
 * (v bublině, když si ji vynutila citace nebo přeposlání; animace hraje jen s [playing]), poloha,
 * kontakt a hovor. Vrací `true`, když něco
 * nakreslila — pak se pod ní nepíše popis přílohy znovu jako text. Dřív tyhle druhy dostaly jen
 * „ukáže jen telefon".
 */
@Composable
private fun TvAttachmentRow(media: MessageMedia, content: Color, playing: Boolean): Boolean {
    when (media) {
        is MessageMedia.Sticker -> if (media.isSensitive) return false else TvSticker(media, STICKER_IN_BUBBLE_SIZE, playing)
        is MessageMedia.AnimatedEmoji -> TvAnimatedEmoji(media, STICKER_IN_BUBBLE_SIZE, playing)
        is MessageMedia.Location -> {
            val title = media.title?.takeIf { it.isNotBlank() }
                ?: stringResource(if (media.isLive) Res.string.content_live_location else Res.string.content_location)
            // Souřadnice s tečkou v každém jazyce: s desetinnou čárkou by nešlo přečíst, kde končí šířka.
            val detail = media.address?.takeIf { it.isNotBlank() }
                ?: "%.5f, %.5f".format(java.util.Locale.ROOT, media.latitude, media.longitude)
            AttachmentRow(Res.drawable.location_on_24dp, title, detail, content)
        }
        is MessageMedia.Contact -> Row(verticalAlignment = Alignment.CenterVertically) {
            // Bez účtu na Telegramu nemá tvář id; iniciály a barva se berou z čísla (jako telefon).
            ChatAvatar(
                chatId = media.userId ?: media.phone.hashCode().toLong(),
                title = media.name.ifBlank { media.phone },
                photoFileId = media.photoFileId,
                size = 48.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(media.name.ifBlank { media.phone }, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (media.phone.isNotBlank() && media.name.isNotBlank()) {
                    Text(media.phone, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 1)
                }
            }
        }
        is MessageMedia.Call -> {
            val icon = when (media.outcome) {
                CallOutcome.Outgoing, CallOutcome.Cancelled -> Res.drawable.call_made_24dp
                CallOutcome.Incoming -> Res.drawable.call_received_24dp
                CallOutcome.Missed, CallOutcome.Declined -> Res.drawable.call_missed_24dp
            }
            AttachmentRow(
                icon,
                stringResource(media.outcome.title(media.isVideo, media.isGroup, media.isActive)),
                media.durationSeconds.takeIf { it > 0 }?.let(::formatDuration),
                content,
                iconTint = if (media.outcome.isFailure) MaterialTheme.colorScheme.error else content,
            )
        }
        else -> return false
    }
    return true
}

/** Řádek přílohy v bublině: ikona, nadpis a pod ním podrobnost (adresa, délka hovoru). */
@Composable
private fun AttachmentRow(icon: DrawableResource, title: String, detail: String?, content: Color, iconTint: Color = content) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Samolepka bez bubliny a v bublině (tam menší, nese ji citace nad ní). */
private val STICKER_SIZE = 180.dp
private val STICKER_IN_BUBBLE_SIZE = 140.dp

/** Animované emoji bez bubliny: menší než samolepka, jako na telefonu (112 dp proti 160). */
private val ANIMATED_EMOJI_SIZE = 128.dp
private val STICKER_SHAPE = RoundedCornerShape(16.dp)
private val STICKER_RING_SHAPE = focusRingShape(16.dp)
