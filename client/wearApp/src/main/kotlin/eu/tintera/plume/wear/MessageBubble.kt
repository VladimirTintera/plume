package eu.tintera.plume.wear

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.ui.model.linkCardParts
import eu.tintera.plume.ui.model.LinkCardPart
import eu.tintera.plume.ui.model.messageCardParts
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
import androidx.compose.foundation.layout.height
import eu.tintera.plume.ui.components.SameWidthStack
import eu.tintera.plume.ui.components.originText
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.origins
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clip
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.ui.components.TextLinkHandlers
import eu.tintera.plume.ui.components.buildMessageText
import eu.tintera.plume.ui.components.DeliveryIcon
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.showsSenderName
import eu.tintera.plume.ui.model.phoneOnlyText
import eu.tintera.plume.ui.model.MessageMeta
import eu.tintera.plume.ui.model.describeText
import eu.tintera.plume.ui.components.ReactionChip
import eu.tintera.plume.ui.components.ReactionChipMetrics
import eu.tintera.plume.resources.conversation_edited
import eu.tintera.plume.ui.model.messageKind
import eu.tintera.plume.core.telegram.SpeechTranscript
import androidx.compose.ui.text.AnnotatedString
import eu.tintera.plume.core.telegram.BotButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.wear.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.customEmojiIdOf
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.wear_message_failed
import eu.tintera.plume.resources.wear_message_sending
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun MessageBubble(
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
        BareMessage(sticker, videoNote, outgoing, meta, message.sendState, onClick, modifier)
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
    // Karta odkazu ze dvou částí ([LinkCardParts]); u zprávy s přílohou nebo citací zůstává náhled
    // v bublině jako tónovaný blok, stejně jako na telefonu.
    val linkCard = linkPreview?.takeIf { kind == MessageKind.LinkPreviewCard }
    // Hlavička karty (`messageCardParts` z ui-model, jako telefon a TV); hodinky do ní dávají i jméno.
    val hasHeader = messageCardParts(message, quoted = quote != null).hasHeader || sender != null
    val hasBody = phoneOnly || (linkPreview != null && linkCard == null) || document != null || location != null || contact != null || call != null || poll != null || voiceNote != null || showsText || keyboard != null
    // Jméno (bez citace) a značky původu na ploše bubliny; citace je díl karty sám o sobě.
    val labels: @Composable () -> Unit = {
        if (hasHeader) {
            Column(Modifier.fillMaxWidth()) {
                if (quote == null && sender != null) {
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
                if (linkCard == null) linkPreview?.let { LinkPreviewCard(it, outgoing, onOpenLink) }
                keyboard?.let { MessageBotKeyboard(it, pressing, onBotButton) }
            }
        }
    }
    // Bublina nese obsah, metadata (reakce, „upraveno", doručení) leží pod ní na ploše — pravidlo
    // pro všechny klienty (docs/poznatky/sdilene-ui.md, „Metadata zprávy").
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
        val bubbleColor = if (outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
        val shape = bubbleShape(outgoing, joinsPrevious, joinsNext)
        val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        if (photo != null || video != null || isAlbum) {
            // Hlavička a tělo přesně v šířce snímku (`SameWidthStack` z :client:ui-components).
            SameWidthStack(
                modifier = Modifier.fillMaxWidth(BUBBLE_WIDTH).clip(shape).background(bubbleColor).then(click),
                // Citace je horní, tónový díl karty; jméno odesílatele (je-li) v něm, jako na telefonu.
                above = { Column(Modifier.fillMaxWidth()) { if (quote != null) QuotePart(quote, sender, chatTitle, snippet = message.replyQuote); labels() } },
                anchor = {
                    if (isAlbum) AlbumGrid(album)
                    if (photo != null) MessagePhoto(photo, shape = RectangleShape)
                    if (video != null) MessageVideo(video, shape = RectangleShape)
                },
                below = body,
            )
        } else {
            PartsCard(
                shape = shape,
                color = bubbleColor,
                inner = click,
                quote = quote?.let { quoted -> { QuotePart(quoted, sender, chatTitle, snippet = message.replyQuote, plate = false) } },
                message = { labels(); body() },
                linkCard = linkCard,
                onOpenLink = onOpenLink,
            )
        }
        MessageMetaRow(meta, message.sendState)
    }
}

/**
 * Karta zprávy z dílů ([SectionedCard], jako telefon a televize): [quote] v tónové ploše, [message]
 * (značky a tělo) v barvě bubliny, u karty odkazu popis webu (díly a pořadí z `linkCardParts`
 * z :client:ui-model). Kompaktní karta odkazu je bez obrázku (displej je malý a obrázek by se musel
 * stahovat). Dřív byl popis webu tónovaný blok uvnitř bubliny (karta v kartě).
 */
@Composable
private fun PartsCard(
    shape: Shape,
    color: Color,
    inner: Modifier,
    quote: (@Composable () -> Unit)?,
    message: @Composable () -> Unit,
    linkCard: LinkPreview?,
    onOpenLink: (String) -> Unit,
) {
    val inset = MaterialTheme.colorScheme.tertiaryContainer
    SectionedCard(shape = shape, color = color, modifier = Modifier.fillMaxWidth(BUBBLE_WIDTH), inner = inner) {
        if (quote != null) section(inset, quote)
        val parts = if (linkCard != null) linkCardParts(linkCard, largePhoto = false, thumbnail = false) else listOf(LinkCardPart.Message)
        parts.forEach { part ->
            when (part) {
                LinkCardPart.Message -> section(content = message)
                LinkCardPart.Info -> linkCard?.let { preview -> section(inset) { LinkPreviewInfoPart(preview, onOpenLink) } }
                // Velký obrázek hodinky nekreslí (`largePhoto = false`), do dílů se nedostane.
                LinkCardPart.Photo -> Unit
            }
        }
    }
}

/** Samolepka nebo kolečko bez bubliny, jen s metadaty pod nimi (jako na telefonu). */
@Composable
private fun BareMessage(
    sticker: MessageMedia.Sticker?,
    videoNote: MessageMedia.VideoNote?,
    outgoing: Boolean,
    meta: MessageMeta,
    sendState: SendState?,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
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
        MessageMetaRow(meta, sendState)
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
 * Citace jako horní, tónový díl karty (`tertiaryContainer`, jako na televizi; na telefonu
 * `QuotePart`): kdo a co jedním řádkem. Má-li karta jméno odesílatele, je v tomhle dílu nad
 * citací — jako první řádek bubliny. Dřív řádek s proužkem uvnitř bubliny, jehož akcent musel
 * počítat s barvou bubliny; tónový díl má vlastní plochu i popředí.
 */
@Composable
private fun QuotePart(quote: ChatMessage, sender: String?, chatTitle: String, snippet: String?, plate: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    // Autor a řádek citace: pravidla `quoteAuthor` a `quoteLine` z :client:ui-model (jako telefon
    // a televize); [snippet] je úryvek, který odpovídající vybral.
    val name = quote.quoteAuthor(chatTitle).resolve()
    Column(
        Modifier
            .fillMaxWidth()
            // V dílu [SectionedCard] plochu kreslí karta.
            .then(if (plate) Modifier.background(colors.tertiaryContainer) else Modifier)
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
        // Smazaná citovaná zpráva řádek nemá (`quoteLine` je `null`), vše řekne jméno.
        quote.quoteLine(snippet)?.let { line ->
            Text(
                line.resolve(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onTertiaryContainer.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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

/** Vodorovné odsazení dílů karty (hlavička, tělo); snímek mezi nimi jde od kraje ke kraji. */
private val CARD_PADDING_H = 10.dp

private const val BUBBLE_WIDTH = 0.85f

private val BUBBLE_CORNER = 16.dp
private val JOINED_CORNER = 4.dp
