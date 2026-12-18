package eu.tintera.plume.tv

import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.ui.model.messageCardParts
import eu.tintera.plume.ui.model.hasSpoilerCover
import eu.tintera.plume.ui.model.isSelfDestruct
import androidx.compose.runtime.Immutable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.conversation_edited
import eu.tintera.plume.ui.components.DeliveryIcon
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.showsSenderName
import eu.tintera.plume.ui.model.describeText
import eu.tintera.plume.ui.model.origins
import eu.tintera.plume.ui.model.MessageMeta
import eu.tintera.plume.ui.model.albumPrimary
import eu.tintera.plume.ui.model.messageMeta
import eu.tintera.plume.ui.model.messageKind
import eu.tintera.plume.ui.tokens.PlumeMotion
import eu.tintera.plume.ui.model.hasSpoiler
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.kind
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Shape
import eu.tintera.plume.resources.media_play
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.RevealedSpoilers
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.tv_message_unsupported
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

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
    // Popisek alba nese jeho hlavní zpráva (`albumPrimary`, jako telefon); odesílatel a médium
    // první položky.
    val message = album.first()
    val captioned = albumPrimary(album)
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
        SideRow(focusModifier, outgoing) {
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
        // odkrýt neumí, ta jde do bubliny s řádkem „ukáže jen telefon". Hod kostkou jako animace
        // (`DiceLayers`); bez animace a se sázkou (pilulku s vkladem televize nekreslí) znakem
        // v bublině („🎲 6").
        MessageKind.Sticker -> when (val media = message.media) {
            is MessageMedia.Sticker -> if (media.isSensitive) TvLayout.Bubble else TvLayout.Sticker
            is MessageMedia.AnimatedEmoji -> TvLayout.Sticker
            is MessageMedia.Dice -> if (media.layers.isNotEmpty() && media.stake == null) TvLayout.Sticker else TvLayout.Bubble
            else -> TvLayout.Bubble
        }
        // Karta odkazu ze dvou částí jako na telefonu (LinkCard.kt).
        MessageKind.LinkPreviewCard -> TvLayout.LinkCard
        // Velká emoji, anketa, seznam úkolů a widget: zatím bublina (text, popis).
        is MessageKind.LargeEmoji, MessageKind.Poll, MessageKind.Checklist,
        MessageKind.Widget -> TvLayout.Bubble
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
        SideRow(focusModifier, outgoing) {
            Column(horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
                VideoNoteBubble(message, note, sender, focused, quote = quote, chatTitle = chatTitle)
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
        SideRow(focusModifier, outgoing) {
            MessageWithMeta(shownMeta, outgoing, focused) {
                Column(horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
                    if (sender != null) {
                        Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    }
                    BareSticker(message, playing = focused, modifier = ring)
                }
            }
        }
        return
    }
    val linkPreview = captioned.linkPreview
    if (layout == TvLayout.LinkCard && linkPreview != null) {
        SideRow(focusModifier, outgoing) {
            MessageWithMeta(shownMeta, outgoing, focused) {
                LinkPreviewSplitCard(
                    linkPreview, richCaption, sender, origins, container, content, shapes.bubble,
                    Modifier.widthIn(max = BUBBLE_MAX_WIDTH).focusRing(focused, shapes.ring),
                )
            }
        }
        return
    }
    if (layout == TvLayout.Visual) {
        SideRow(focusModifier, outgoing) {
            // Přeposlané médium jde do karty: „Přeposláno od …" potřebuje plochu, na holé fotce
            // by se nedalo přečíst.
            // Vybraná položka alba se ukazuje jen na zaostřeném albu.
            val selected = albumPick?.index?.takeIf { focused && isAlbum }
            MessageWithMeta(shownMeta, outgoing, focused) {
                // Holé médium, nebo karta: `messageCardParts` z ui-model, totéž co telefon a hodinky.
                if (!messageCardParts(message, quoted = quote != null).isCard(hasCaption = captioned.text.isNotBlank())) {
                    BareMedia(album, sender, focused, selected, shapes)
                } else {
                    MediaCard(album, richCaption, sender, origins, quote, chatTitle, container, content, focused, selected, shapes)
                }
            }
        }
        return
    }
    SideRow(focusModifier, outgoing) {
        // Odpověď je karta ze dvou částí ([SectionedCard], jako na telefonu): nahoře citace
        // v tónované ploše, pod ní odpověď v barvě bubliny, bez čáry a bez vnořené kartičky. Obě
        // části mají šířku širší z nich (`IntrinsicSize.Max`) — uvnitř bubliny není nic se
        // `SubcomposeLayout`.
        MessageWithMeta(shownMeta, outgoing, focused) {
            SectionedCard(
                shape = shapes.bubble,
                color = container,
                modifier = Modifier
                    .widthIn(max = BUBBLE_MAX_WIDTH)
                    .width(IntrinsicSize.Max)
                    .focusRing(focused, shapes.ring),
            ) {
                if (quote != null) section(colors.tertiaryContainer) { ReplyQuoteHeader(sender, quote, chatTitle, message.replyQuote, plate = false) }
                section { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    if (sender != null && quote == null) {
                        Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        Spacer(Modifier.height(4.dp))
                    }
                    if (origins.isNotEmpty()) {
                        OriginLabels(origins, content)
                        Spacer(Modifier.height(6.dp))
                    }
                    // Hlasovka, řádek s ikonou, nebo „… · ukáže jen telefon" (MessageParts.kt, totéž
                    // má příspěvek kanálu).
                    val isAudio = message.media is MessageMedia.VoiceNote || message.media is MessageMedia.Audio
                    val drewAttachment = messageAttachment(message, content, focused, seekHint = focused && playingHere)
                    if (isAudio && transcript != null) {
                        Spacer(Modifier.height(8.dp))
                        TranscriptText(message, transcript, content)
                    }
                    // Vlastní text s formátováním; bez něj náš popis (servisní…), popis přílohy
                    // (znak animovaného emoji, kostka) a teprve pak obecná věta.
                    val text = if (captioned.text.isNotEmpty()) {
                        richCaption
                    } else if (drewAttachment) {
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
                    // Náhled odkazu u zprávy s přílohou nebo citací zůstává v bublině jako tónovaný
                    // blok (jako na telefonu); bez nich je zpráva kartou odkazu (LinkCard.kt).
                    captioned.linkPreview?.let { preview ->
                        Spacer(Modifier.height(8.dp))
                        LinkPreviewCard(preview, content, accent)
                    }
                } }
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

/** Jak televize nakreslí druh zprávy (`MessageKind` z :client:ui-model) — viz `MessageRow`. */
private enum class TvLayout { VideoNote, Visual, Sticker, Bubble, LinkCard }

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

/** Samolepka bez bubliny (v bublině menší, `STICKER_IN_BUBBLE_SIZE` v MessageParts.kt). */
private val STICKER_SIZE = 180.dp

/** Animované emoji bez bubliny: menší než samolepka, jako na telefonu (112 dp proti 160). */
private val ANIMATED_EMOJI_SIZE = 128.dp
private val STICKER_SHAPE = RoundedCornerShape(16.dp)
private val STICKER_RING_SHAPE = focusRingShape(16.dp)

/**
 * Horní část karty odpovědi: citace v ploše `tertiaryContainer` přes celou šířku karty.
 * Má-li karta hlavičku, je jméno odesílatele [sender] v ní (jako na telefonu), ne nad odpovědí.
 */
@Composable
internal fun ReplyQuoteHeader(sender: String?, quote: ChatMessage, chatTitle: String, snippet: String?, plate: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            // V dílu [SectionedCard] plochu kreslí karta.
            .then(if (plate) Modifier.background(colors.tertiaryContainer) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
    ) {
        if (sender != null) {
            Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.onTertiaryContainer)
            Spacer(Modifier.height(6.dp))
        }
        QuoteContent(quote, chatTitle, snippet)
    }
}

/** Řádek zprávy přes celou šířku, obsah na straně odesílatele (odchozí vpravo, příchozí vlevo). */
@Composable
private fun SideRow(modifier: Modifier, outgoing: Boolean, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) { content() }
}

/** Zaoblení bubliny; stažený roh v bloku je [JOINED_CORNER]. */
internal val BUBBLE_CORNER = 20.dp
internal val JOINED_CORNER = 6.dp
private val BUBBLE_MAX_WIDTH = 720.dp

/** Mezera mezi bublinou a časem vedle ní. */
private val TIME_GAP = 12.dp

/** Šířka karty s přepisem pod kolečkem (širší než kolečko, užší než bublina). */
private val TRANSCRIPT_CARD_WIDTH = 420.dp

/** Ikona doručení pod bublinou — větší než na telefonu (16 dp), čte se ze tří metrů. */
private val DELIVERY_SIZE = 20.dp

/**
 * Samolepka, animované emoji nebo hod kostkou bez bubliny (rozvržení `TvLayout.Sticker`).
 * Animace samolepky hraje jen na zaostřené zprávě ([playing]); hod se rozhoduje jednou za život
 * řádku ([LocalDiceThrows]) — po odjetí a návratu je vidět výsledek.
 */
@Composable
private fun BareSticker(message: ChatMessage, playing: Boolean, modifier: Modifier) {
    when (val media = message.media) {
        is MessageMedia.Sticker -> TvSticker(media, STICKER_SIZE, playing = playing, modifier = modifier)
        is MessageMedia.AnimatedEmoji -> TvAnimatedEmoji(media, ANIMATED_EMOJI_SIZE, playing = playing, modifier = modifier)
        is MessageMedia.Dice -> {
            val throws = LocalDiceThrows.current
            val throwNow = remember(message.id) { throws?.claim(message.id, message.timestamp) == true }
            TvDice(media, STICKER_SIZE, throwNow, modifier = modifier)
        }
        else -> error("rozložení samolepky jen pro samolepku, animované emoji a hod")
    }
}
