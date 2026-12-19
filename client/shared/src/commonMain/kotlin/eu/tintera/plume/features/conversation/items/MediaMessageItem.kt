package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.model.hasDetails
import eu.tintera.plume.ui.model.messageCardParts
import eu.tintera.plume.ui.model.hasMediaCaption
import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.core.ui.chatLastMessageSurfaceAlpha
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Fotka, video, album, mapa polohy nebo obrázek poslaný jako soubor přímo na ploše konverzace, bez
 * bubliny (pravidlo: [showsBareMedia]).
 *
 * Bublina kolem snímku nemá co ohraničovat — je to obrázek sám o sobě. **Popisek ale na plochu
 * nepatří**: text bez pozadí by se ztratil, takže dostane kontejner v barvě bubliny.
 *
 * **Snímek s popiskem je JEDNA KARTA** ([SectionedCard] se snímkem jako kotvou), jako v Google
 * Zprávách a jako náhled odkazu: tvar bubliny nese celá karta, uvnitř nejsou spáry ani vlastní zaoblení a **popisek má přesně šířku
 * snímku** — zalomí se do ní. Dřív byly snímek a popisek dva kusy se spárou a popisek byl široký
 * jako jeho text: u krátkého čouhalo zaoblené nároží a vypadal jako další, useknutá zpráva;
 * u dlouhého se roztáhl vedle zúžené fotky.
 *
 * **Řádek snímek nezabere celý** (výchozí [MESSAGE_MAX_WIDTH_FRACTION]). Bez bubliny nemá barvu,
 * podle které by se poznal odesílatel, takže volný pruh na protější straně je tu jediné vodítko —
 * na fotku přes celou šířku se obě strany konverzace dívaly stejně.
 */
@Immutable
internal data class MediaMessageItem(
    override val frame: MessageFrameData,
    /** Zprávy alba od nejstarší; u samostatné fotky nebo videa `null`. */
    val album: List<ChatMessage>?,
    /** Citovaná zpráva — horní díl karty, nad značkou přeposlání. */
    val quoted: ChatMessage? = null,
    /** Koho citace uvede v soukromém chatu, kde TDLib jméno odesílatele nevyplňuje. */
    val partnerName: String? = null,
) : MessageItem {

    override fun containsMessage(messageId: Long): Boolean =
        frame.message.id == messageId || album?.any { it.id == messageId } == true

    @Composable
    override fun MessageBodyScope.Body() {
        val location = (message.media as? MessageMedia.Location)?.takeIf { it.hasDetails }
        // Příběh má pod snímkem vždycky, čí je — bez toho by vypadal jako fotka od odesílatele.
        val story = message.media as? MessageMedia.Story
        // Soubor s velkým náhledem má pod snímkem vždycky název a velikost — bez nich by vypadal
        // jako fotka a nebylo by poznat, že ťuknutí otevře soubor.
        val document = if (album == null) message.media as? MessageMedia.Document else null
        // Živou polohu posouvá úprava zprávy; „upraveno" by u ní svítilo pořád.
        val edited = message.isEdited && !message.isLiveLocation
        // „Upraveno" samo popisek nedělá: pruh v barvě bubliny jen s tímhle slovem vypadal jako
        // useknutá zpráva. Bez popisku stojí pod snímkem na ploše, jako u samolepky.
        val hasCaption = message.hasMediaCaption(inAlbum = album != null)
        // Přeposlaná fotka nese značku v hlavičce téže karty — patří k obsahu, ne vedle něj.
        // Citace nad ní, stejně jako u odpovědi v bublině; jméno odesílatele s hlavičkou v ní.
        // Díly karty: `messageCardParts` z ui-model, totéž co televize a hodinky.
        val parts = messageCardParts(message, quoted = quoted != null)
        val hasHeader = parts.hasHeader
        val isCard = parts.isCard(hasCaption)
        // S popiskem nebo hlavičkou ořezává karta celá; snímek si přesto nese nároží karty, do
        // kterých sahá — kvůli letu do prohlížeče (viz [cardMediaShape]). Jinak nese tvar snímek.
        val mediaShape = if (isCard) cardMediaShape(shape, hasHeader = hasHeader, hasCaption = hasCaption) else shape

        Column(
            // Karta se srovnává ke straně odesílatele.
            horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
        ) {
            // Nad holým snímkem si jméno musí odsazení přinést samo — i do strany: zpráva je
            // ořezaná tvarem bubliny a zaoblené nároží by jinak ukouslo první písmeno. S hlavičkou
            // je jméno v ní (CardHeader).
            if (!hasHeader) SenderName(Modifier.padding(horizontal = MESSAGE_PADDING_H).padding(bottom = 2.dp))

            val media: @Composable () -> Unit = {
                if (album != null) {
                    Album(members = album, accent = surfaceAccent, shape = mediaShape)
                } else {
                    message.media?.let {
                        Attachment(
                            media = it,
                            // Snímek leží na ploše, takže jeho akcent (průběh, ikony) patří k ní.
                            accent = surfaceAccent,
                            mediaShape = mediaShape,
                            // Popisek má šířku fotky; s ním využije celou nabízenou šířku.
                            // Mapa má šířku stálou — s názvem místa i bez něj stejně velká.
                            // Soubor jen s textem zprávy: řádek s názvem má každý, a kvůli
                            // němu by se roztahoval každý náhled.
                            fillWidth = when (it) {
                                is MessageMedia.Location -> false
                                // Příběh je na výšku; přes celou šířku by z něj zbyl ořezaný pruh.
                                is MessageMedia.Story -> false
                                is MessageMedia.Document -> message.text.isNotBlank()
                                else -> hasCaption
                            },
                        )
                    }
                }
            }
            if (!isCard) {
                media()
            } else {
                val inset = insetColor
                // Karta z dílů ([SectionedCard]): šířku dává snímek (kotva), hlavička a popisek
                // se do ní zalomí. Plochy dílů se za letu ze seznamu dobarvují jako bublina.
                SectionedCard(
                    shape = shape,
                    color = bubbleColor,
                    backgroundAlpha = chatLastMessageSurfaceAlpha(frame.newestInChat),
                ) {
                    if (hasHeader) {
                        quoted?.let { quote -> section(inset) { QuotePart(quote, partnerName) } }
                        section { CardHeader(withName = true) }
                    }
                    section(Color.Transparent, anchor = true, content = media)
                    if (hasCaption) {
                        section {
                            OnBubble {
                                PaddedColumn {
                                    location?.let { LocationDetails(it, color = onBubbleColor, onStop = stopLiveLocation(), onProximityAlert = setProximityAlert()) }
                                    story?.let { StoryDetails(it, color = onBubbleColor) }
                                    document?.let { DocumentCaption(it, color = onBubbleColor) }
                                    if (message.text.isNotBlank()) MessageText(linkColor = accent)
                                    if (edited) EditedLabel(color = onBubbleColor, modifier = Modifier.align(Alignment.End))
                                }
                            }
                        }
                    }
                }
            }
            if (edited && !hasCaption) {
                EditedLabel(
                    color = LocalContentColor.current,
                    // S reakcemi pod sebou místo na jejich čipy, které leží na spodní hraně zprávy.
                    modifier = Modifier.align(Alignment.End).padding(horizontal = MESSAGE_PADDING_H)
                        .padding(top = 2.dp, bottom = (contentBottom - MESSAGE_PADDING_V).coerceAtLeast(0.dp)),
                )
            }
        }
    }
}


/**
 * Tvar snímku uvnitř karty s popiskem nebo hlavičkou: nároží karty tam, kam snímek sahá (nahoře
 * bez hlavičky, dole bez popisku), jinak rovné hrany.
 *
 * V klidu ořezává karta celá a snímek by tvar nepotřeboval. **Sdílený prvek se ale během letu
 * do prohlížeče a zpátky kreslí v překryvu, mimo kartu** (viz `sharedNavElement`), takže s
 * hranatým snímkem fotka, video i obrázek poslaný jako soubor letěly a dosedaly s ostrými rohy
 * a zaoblily se až po dosednutí. Tatáž úvaha jako u dlaždic alba ([albumTileShape]).
 */
internal fun cardMediaShape(card: Shape, hasHeader: Boolean, hasCaption: Boolean): Shape =
    albumTileShape(card, top = !hasHeader, bottom = !hasCaption, start = true, end = true)
