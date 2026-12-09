package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.showsReactors
import eu.tintera.plume.ui.model.quoteJumpTarget
import eu.tintera.plume.ui.components.visibleIndices
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.ui.model.conversationPlacements
import eu.tintera.plume.ui.model.messageMeta
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.kind
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.ChatAvatar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_bubble_24dp
import eu.tintera.plume.resources.cloud_off_24dp
import eu.tintera.plume.resources.tv_conversation_empty
import eu.tintera.plume.resources.tv_conversation_failed
import eu.tintera.plume.resources.tv_loading
import eu.tintera.plume.resources.tv_compose_button
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import eu.tintera.plume.ui.model.telegramLinkOf
import androidx.compose.runtime.CompositionLocalProvider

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
    MessageInteractionDialogs(state, interactions, title, showsReactors = info.showsReactors)
    Column(Modifier.fillMaxSize()) {
        ChatHeader(chatId, info)
        val messages = state.messages
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.failed -> MessageScreen(stringResource(Res.string.tv_conversation_failed), Res.drawable.cloud_off_24dp, error = true)
                messages == null -> LoadingScreen(stringResource(Res.string.tv_loading))
                messages.isEmpty() -> MessageScreen(stringResource(Res.string.tv_conversation_empty), Res.drawable.chat_bubble_24dp)
                // Hody kostkou: přehraje se jen čerstvý a jednou (`DiceThrows`, Stickers.kt).
                else -> CompositionLocalProvider(LocalDiceThrows provides rememberDiceThrows(chatId)) {
                    MessageList(chatId, state, messages, title, playerOpen, playingMessage, actions, interactions)
                }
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
        // do spodního odsazení. Konec byl vidět i s posunem do odsazení: zaostřenou zprávu vyšší
        // než seznam fokus dorovná ke hraně seznamu, ne odsazení (posun 16 px), a s podmínkou
        // „posun nula" nová zpráva pod ní zůstala schovaná (ověřeno na emulátoru).
        withFrameNanos { }
        // Po odeslání odsud už seznam na konec jede (`sentCount`). Druhý posun by ten první
        // přerušil a fokus vyžádaný po něm by zprávu dorovnal jen ke spodní hraně, do odsazení
        // (prstenec fokusu useknutý, ověřeno na emulátoru).
        if (listState.isScrollInProgress) return@LaunchedEffect
        val previousIndex = entries.indexOfFirst { it.key == previous }
        if (previousIndex > 0 && listState.firstVisibleItemIndex == previousIndex && listState.firstVisibleItemScrollOffset <= -listState.layoutInfo.viewportStartOffset) {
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
    HistoryListEffects(state, LOAD_AHEAD, entries.size, { listState.layoutInfo.visibleIndices() }, { listState.layoutInfo.visibleItemsInfo.map { it.key } })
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
                    val quote = state.quoteOf(entry.primary)
                    // OK na zprávě bez média, která na něco odpovídá, skočí na citovanou zprávu
                    // (ne na smazanou ani do jiného chatu — ta id v téhle konverzaci nemá).
                    val pick = if (entry.album.size > 1) remember(id) { AlbumPick() } else null
                    // OK: médium, jinak odkaz na Telegram v textu (chat, příspěvek), jinak skok na
                    // citovanou zprávu. Odkaz má přednost před citací — v odpovědi s odkazem je
                    // odkaz to nové, co zpráva nese.
                    val link = entry.primary.takeIf { it.text.isNotBlank() }?.let { telegramLinkOf(it.entities) }
                    val article = entry.album.firstNotNullOfOrNull { it.linkPreview?.takeIf { preview -> preview.instantView } }
                    val open = mediaOpenAction(chatId, entry.album, messages, actions, pick = pick)
                        ?: article?.let { preview -> { actions.openArticle(preview.url) } }
                        ?: link?.let { url -> { actions.openLink(url, id) } }
                        ?: quoteJumpTarget(entry.primary, quote)?.let { quoted -> { scope.launch { state.jumpTo(quoted) } } }
                    MessageRow(
                        album = entry.album,
                        chatTitle = chatTitle,
                        onOpen = open?.let {
                            {
                                focusTarget = id
                                it()
                            }
                        },
                        onLongPress = { interactions.actionsFor = entry.primary }.takeIf { !entry.primary.isService },
                        quote = quote,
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

/** Kolik zpráv před nejstarší načtenou se dočítá další stránka. */
private const val LOAD_AHEAD = 8
