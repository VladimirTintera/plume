package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.model.ArticleSegment
import eu.tintera.plume.core.ui.bubbleTextSelectable
import eu.tintera.plume.features.conversation.quoteSelection
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.SelectionContainer
import eu.tintera.plume.core.ui.messageTextStyle
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.highlightRanges
import eu.tintera.plume.core.telegram.MessageEntityType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.ui.RichText
import eu.tintera.plume.core.ui.chatLastMessageText
import eu.tintera.plume.core.ui.QuoteBlockStyle
import eu.tintera.plume.core.ui.TextHighlights
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_edited
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.resources.stringResource

/** Průhlednost podkladu výběru textu — stejná jako výchozí `TextSelectionColors` v Material 3. */
internal const val SELECTION_BACKGROUND_ALPHA = 0.4f

/**
 * Text zprávy s formátováním a odkazy. [linkColor] podle pozadí — viz [MessageBodyScope.accent].
 *
 * Při hledání v chatu je v textu zvýrazněné hledané slovo, u každé zprávy, ne jen u ukázaného
 * výsledku: je vidět, proč se zpráva našla, i u sousedů. Zvýraznění je OBRÁCENÁ bublina —
 * podklad v barvě textu, písmo v barvě bubliny. Funguje tak na každé z nich (odchozí, příchozí,
 * zvýrazněná, popisek pod fotkou), bez jediné pevné barvy.
 */
@Composable
internal fun MessageBodyScope.MessageText(
    linkColor: Color,
    /** Výchozí je písmo zpráv z nastavení ([messageTextStyle]); velká emoji si nesou vlastní. */
    style: TextStyle = messageTextStyle(),
    /** Sbalená citace: kolik řádků je vidět, než se rozbalí. */
    maxLines: Int = Int.MAX_VALUE,
    /** Ořez posledního řádku nad [maxLines] (viz `RichText`). */
    overflow: TextOverflow = TextOverflow.Ellipsis,
    /**
     * O kolik smí pás citace přesáhnout na okraj bubliny. Nenulové jen tam, kde nad textem
     * (pod ním) opravdu nic není — viz `RichText`.
     */
    bleedTop: Dp = 0.dp,
    bleedBottom: Dp = 0.dp,
    onOverflow: ((Boolean) -> Unit)? = null,
    /** Citace je celý text zprávy — odsadí se `padding`em, viz `RichText`. */
    wholeTextQuote: Boolean = false,
    /**
     * Úsek textu místo celého textu zprávy (článek mezi médii, viz `articleSegments`), s entitami
     * posunutými na jeho začátek. `null` = celý text zprávy.
     */
    segment: ArticleSegment.Text? = null,
) {
    val query = items.chat.searchHighlight()
    // Zpráva bez vlastního textu (anketa, neznámý typ) nese náš popis; ten se překládá TADY,
    // ne při převodu zprávy — převedená zpráva přežije změnu jazyka. Entity patří jen vlastnímu textu.
    val description = message.description?.takeIf { message.text.isBlank() && segment == null }?.resolve()
    val text = segment?.text ?: description ?: message.text
    val highlights = remember(text, query) { query?.let { highlightRanges(text, it) }.orEmpty() }
    val selectable = description == null && items.chat.selectableText()
    val richText = @Composable {
        RichText(
            highlights = TextHighlights(ranges = highlights, color = bubbleColor, background = onBubbleColor),
            quote = QuoteBlockStyle(
                // Citace v textu se tónuje Z INKOUSTU, ne container rolí: `tertiaryContainer` uvnitř
                // bubliny byla druhá karta v kartě (a na odchozí `primary` bublině cizí barva). Stejná
                // úvaha jako u podkladu kódu v `RichText`.
                background = onBubbleColor.copy(alpha = QUOTE_TINT_ALPHA),
                bleedTop = bleedTop,
                bleedBottom = bleedBottom,
                bleed = MESSAGE_PADDING_H,
                padding = MESSAGE_PADDING_V,
                indentAsPadding = wholeTextQuote,
            ),
            // Na začátku textu přistává za letu ze seznamu text náhledu (jen u celého textu zprávy).
            modifier = Modifier.chatLastMessageText(frame.newestInChat?.takeIf { segment == null }, style),
            maxLines = maxLines,
            onOverflow = onOverflow,
            overflow = overflow,
            text = text,
            entities = when {
                segment != null -> segment.entities
                description != null -> emptyList()
                else -> message.entities
            },
            style = style,
            linkColor = linkColor,
            onLinkClick = { act(MessageAction.OpenLink(it)) },
            onEntityClick = { type ->
                when (type) {
                    is MessageEntityType.Mention -> act(MessageAction.OpenMention(type.username))
                    is MessageEntityType.MentionUser -> act(MessageAction.OpenUser(type.userId))
                    is MessageEntityType.Hashtag -> act(MessageAction.SearchHashtag(type.tag))
                    is MessageEntityType.BotCommand -> act(MessageAction.SendBotCommand(type.command))
                    is MessageEntityType.MediaTimestamp -> act(MessageAction.PlayMediaAt(type.seconds))
                    else -> Unit
                }
            },
            commandsClickable = items.chat.canSendCommands(),
            timestampsClickable = true,
            // S výběrem myší (desktop) nemá odkaz vlastní podržení ani pravé tlačítko: pravé
            // tlačítko na odkazu ukáže tutéž textovou nabídku jako zbytek textu.
            onLongClick = if (selectable) null else ::requestMenu,
        )
    }
    /*
     * Na desktopu jde text vybrat myší přímo v bublině (tažení, dvojklik, trojklik, Ctrl+C), viz
     * `bubbleTextSelectable`. Náš popis (anketa) vybírat nejde — není to text zprávy. Pravé
     * tlačítko nad textem ukáže běžnou textovou nabídku platformy (Kopírovat, Vybrat vše); do
     * nabídky nad zprávou se jde přes ⋮ v pilulce po najetí a ta dostane vybraný úryvek
     * ([BubbleTextSelection]) — „Kopírovat" ho zkopíruje, „Odpovědět" je „Citovat".
     */
    if (selectable) {
        val selectionState = remember { SelectionState() }
        val messageText = message.text
        DisposableEffect(textSelection, selectionState, messageText) {
            val reader = { quoteSelection(selectionState.selectedTexts, messageText) }
            textSelection.readers += reader
            onDispose { textSelection.readers -= reader }
        }
        SelectionContainer(state = selectionState) { richText() }
    } else {
        richText()
    }
}

/**
 * „Upraveno". Čas v bublině není — datum nese předěl dne a plovoucí datum, čas tah doleva —,
 * ale že se zpráva změnila, se jinde nedozvíme.
 */
@Composable
internal fun MessageBodyScope.EditedLabel(color: Color, modifier: Modifier = Modifier) {
    if (!message.isEdited) return
    Text(
        text = stringResource(Res.string.conversation_edited),
        style = MaterialTheme.typography.labelSmall,
        color = color.copy(alpha = 0.7f),
        modifier = modifier,
    )
}

/**
 * Příloha zprávy s obsluhou napojenou na [ConversationItemScope].
 *
 * [mediaShape] je tvar fotky a videa bez bubliny; `null` znamená přílohu uvnitř bubliny.
 */
@Composable
internal fun MessageBodyScope.Attachment(
    media: MessageMedia,
    accent: Color,
    mediaShape: Shape? = null,
    fillWidth: Boolean = false,
) {
    val id = message.id
    MessageAttachment(
        media = media,
        messageId = id,
        onOpen = { openMedia(media) },
        onRequestMenu = ::requestMenu,
        file = FileTransfer(
            uploading = message.sendState == SendState.Sending,
            onCancelUpload = { act(MessageAction.CancelUpload) },
            documentProgress = items.chat::documentProgress,
            onOpenDocument = { act(MessageAction.OpenDocument) },
        ),
        accent = accent,
        mediaShape = mediaShape,
        fillWidth = fillWidth,
        emoji = EmojiPlay(
            // Rozhoduje se jednou za život položky: po odscrollování a návratu už je vidět výsledek.
            diceThrow = remember(frame.key) {
                media is MessageMedia.Dice && items.motion.claimDiceThrow(frame.key, message.timestamp)
            },
            diceCelebrate = message.isOutgoing,
            bursts = items.motion.emojiBursts(),
            isOutgoing = message.isOutgoing,
        ),
        videoNote = VideoNoteHandlers(
            sounding = { items.playback.videoNoteSounding(id) },
            onToggleSound = { act(MessageAction.ToggleVideoNoteSound) },
            shared = { items.playback.soundingVideoNote(id) },
        ),
        voice = VoiceHandlers(
            playback = { items.playback.voicePlayback(id) },
            speed = { items.playback.voiceSpeed() },
            onToggle = { act(MessageAction.ToggleVoice) },
            onSeek = { fraction -> act(MessageAction.SeekVoice(fraction)) },
            onCycleSpeed = { act(MessageAction.CycleVoiceSpeed) },
            accent = accent,
            onAccent = voiceOnAccent,
            transcript = (media as? MessageMedia.VoiceNote)?.let { rememberTranscript(it.transcript, it.durationSeconds) },
        ),
        onAction = { action -> act(action) },
    )
}

/** Přepis záznamu téhle zprávy: co nabídnout, rozhoduje [ConversationItemScope.transcribeOffer]. */
@Composable
internal fun MessageBodyScope.rememberTranscript(transcript: SpeechTranscript?, durationSeconds: Int): TranscriptState =
    rememberTranscriptState(
        key = message.id,
        // Přepis od serveru nese zpráva; z telefonu leží zvlášť (`LocalTranscripts`), stejně
        // jako přepis opravený modelem Telegramu — ten přebíjí i přepis od serveru.
        transcript = items.playback.localTranscript(message.id)
            ?.takeIf { it is SpeechTranscript.Done && it.fixedByAi }
            ?: transcript
            ?: items.playback.localTranscript(message.id),
        offer = items.playback.transcribeOffer(durationSeconds),
        onTranscribe = { act(MessageAction.Transcribe) },
        onDownloadLanguage = { act(MessageAction.DownloadSpeechLanguage) },
        fix = TranscriptFix(
            available = items.playback.canFixTranscript(),
            running = items.playback.fixingTranscript(message.id),
            onFix = { act(MessageAction.FixTranscript) },
        ),
    )

/** Mřížka (nebo seznam) alba. [shape] je tvar mřížky bez bubliny; `null` uvnitř bubliny. */
@Composable
internal fun MessageBodyScope.Album(members: List<ChatMessage>, accent: Color, shape: Shape? = null) {
    AlbumContent(
        members = members,
        // Ťuknutí míří na KONKRÉTNÍ zprávu alba, ne na blok.
        onOpen = { id -> act(MessageAction.OpenMedia, id) },
        onRequestMenu = ::requestMenuFor,
        onCancelUpload = { id -> act(MessageAction.CancelUpload, id) },
        documentProgress = items.chat::documentProgress,
        onOpenDocument = { id -> act(MessageAction.OpenDocument, id) },
        accent = accent,
        shape = shape,
    )
}

/** Ťuknutí na samolepku otevře její sadu, na mapu mapy platformy, na fotku a video prohlížeč. */
private fun MessageBodyScope.openMedia(media: MessageMedia) {
    when (media) {
        is MessageMedia.Sticker -> if (media.setId != 0L) act(MessageAction.OpenStickerSet(media.setId))
        is MessageMedia.Location -> act(MessageAction.OpenLink(media.mapUrl))
        // „Napsat zprávu" u kontaktu na Telegramu: soukromý chat s ním.
        is MessageMedia.Contact -> media.userId?.let { act(MessageAction.OpenUser(it)) }
        // Nezaplacené médium do prohlížeče nemůže — soubor server nevydá. Aspoň vysvětlení.
        is MessageMedia.PaidMedia -> act(MessageAction.ExplainPaidMedia)
        // Soutěž do prohlížeče nemůže; ťuknutí ukáže, jak je na tom tenhle účet.
        is MessageMedia.Giveaway -> act(MessageAction.ShowGiveaway)
        // Příběh s fotkou nebo videem jde do prohlížeče; živé vysílání do prohlížeče příběhů,
        // kde ho umíme přehrát, jinak vysvětlí, proč ne (rozhoduje `ConversationLinks.openStory`).
        is MessageMedia.Story -> when {
            media.content != null -> act(MessageAction.OpenMedia)
            media.isLive -> act(MessageAction.OpenStory(media.posterChatId, media.storyId))
            else -> Unit
        }
        else -> act(MessageAction.OpenMedia)
    }
}
