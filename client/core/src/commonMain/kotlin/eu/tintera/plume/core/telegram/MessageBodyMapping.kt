package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimatedEmoji
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageCall
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDice
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageGame
import dev.g000sha256.tdl.dto.MessageInvoice
import dev.g000sha256.tdl.dto.MessageLiveLocation
import dev.g000sha256.tdl.dto.MessageLocation
import dev.g000sha256.tdl.dto.MessagePaidMedia
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageStakeDice
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageVenue
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.MessageWidget
import dev.g000sha256.tdl.dto.MessageGiveaway
import dev.g000sha256.tdl.dto.MessageGiveawayWinners
import dev.g000sha256.tdl.dto.MessageGroupCall
import dev.g000sha256.tdl.dto.MessageRichMessage
import dev.g000sha256.tdl.dto.RichMessage
import dev.g000sha256.tdl.dto.TextEntity
import dev.g000sha256.tdl.dto.TextEntityTypeBlockQuote
import dev.g000sha256.tdl.dto.TextEntityTypeBold
import dev.g000sha256.tdl.dto.TextEntityTypeBotCommand
import dev.g000sha256.tdl.dto.TextEntityTypeCode
import dev.g000sha256.tdl.dto.TextEntityTypeCustomEmoji
import dev.g000sha256.tdl.dto.TextEntityTypeEmailAddress
import dev.g000sha256.tdl.dto.TextEntityTypeExpandableBlockQuote
import dev.g000sha256.tdl.dto.TextEntityTypeHashtag
import dev.g000sha256.tdl.dto.TextEntityTypeItalic
import dev.g000sha256.tdl.dto.TextEntityTypeMention
import dev.g000sha256.tdl.dto.TextEntityTypeMentionName
import dev.g000sha256.tdl.dto.TextEntityTypeMediaTimestamp
import dev.g000sha256.tdl.dto.TextEntityTypeDateTime
import dev.g000sha256.tdl.dto.DateTimeFormattingType
import dev.g000sha256.tdl.dto.DateTimeFormattingTypeAbsolute
import dev.g000sha256.tdl.dto.DateTimeFormattingTypeRelative
import dev.g000sha256.tdl.dto.DateTimePartPrecision
import dev.g000sha256.tdl.dto.DateTimePartPrecisionLong
import dev.g000sha256.tdl.dto.DateTimePartPrecisionNone
import dev.g000sha256.tdl.dto.DateTimePartPrecisionShort
import dev.g000sha256.tdl.dto.TextEntityTypePhoneNumber
import dev.g000sha256.tdl.dto.TextEntityTypePre
import dev.g000sha256.tdl.dto.TextEntityTypePreCode
import dev.g000sha256.tdl.dto.TextEntityTypeSpoiler
import dev.g000sha256.tdl.dto.TextEntityTypeStrikethrough
import dev.g000sha256.tdl.dto.TextEntityTypeTextUrl
import dev.g000sha256.tdl.dto.TextEntityTypeUnderline
import dev.g000sha256.tdl.dto.TextEntityTypeUrl
import org.jetbrains.compose.resources.getString
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_audio
import eu.tintera.plume.resources.content_file
import eu.tintera.plume.resources.content_gif
import eu.tintera.plume.resources.conversation_voice_message
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.resources.media_video

/**
 * Text zprávy pro **konverzaci**, i s formátováním.
 *
 * Na rozdíl od [previewText] vrací prázdno, když zpráva žádný vlastní text nemá — v bublině je
 * vidět samotná fotka a dopisovat pod ni slovo „Fotka" by byl šum. Typ přílohy nese [messageMedia].
 *
 * Text a entity vrací **jedna funkce**, ne dvě. Entity jsou rozsahy do konkrétního řetězce;
 * kdyby se každá půlka rozhodovala zvlášť, stačilo by přidat větev do jedné z nich a rozsahy
 * by ukazovaly do jiného textu, než který se vykreslí. Stejný důvod, proč o servisních zprávách
 * rozhoduje jediná `serviceText()`.
 */
internal suspend fun Message.captionBody(
    /** Celý článek, když ho repository dočetla (`getFullRichMessage`); jinak se bere, co přišlo. */
    fullArticle: RichMessage? = null,
    hideSensitive: Boolean = false,
): MessageBody = when (val content = this.content) {
    is MessageText -> content.text.toBody()
    is MessagePhoto -> content.caption.toBody()
    is MessageVideo -> content.caption.toBody()
    is MessageAnimation -> content.caption.toBody()
    is MessageDocument -> content.caption.toBody()
    is MessageAudio -> content.caption.toBody()
    is MessageVoiceNote -> content.caption.toBody()
    // Samolepka se kreslí, ne popisuje — její emoji by pod obrázkem bylo zdvojení.
    is MessageSticker -> MessageBody.Empty

    /*
     * Samotné emoji NENÍ textová zpráva.
     *
     * Telegram ho posílá jako `MessageAnimatedEmoji` s animovanou podobou navíc, takže spadlo
     * do větve `else` a v bublině z něj bylo slovo „Zpráva".
     *
     * Když je animace `.tgs`, kreslí se jako příloha (`MessageMedia.AnimatedEmoji`) a text zůstává
     * prázdný — jinak by pod animací stál ještě jednou jako znak. Bez animace, nebo v jiném formátu
     * (prémiová emoji můžou být cokoli), se vrací unicode znak: ten se vykreslí sám a chytí se
     * na něj vykreslení velkých emoji.
     */
    is MessageAnimatedEmoji ->
        if (content.animationFileId() != null) MessageBody.Empty else MessageBody(content.emoji)

    // Hod s animací je příloha a výsledek je v ní nakreslený; text by ho zdvojil.
    is MessageDice -> if (content.toDiceMedia() != null) MessageBody.Empty else MessageBody(content.diceText())
    // Bez animace zůstává popis „Kostka se sázkou" (`describe`), s ní je hod i sázka v příloze.
    is MessageStakeDice -> if (content.toDiceMedia() != null) MessageBody.Empty else MessageBody(text = "", description = previewText())

    // Typy, které mají v bublině vlastní přílohu s popiskem — text by ho zdvojil.
    is MessageVideoNote, is MessageGame, is MessageInvoice -> MessageBody.Empty
    // Soutěž je karta s výhrou a podmínkami; „Soutěž" jako text by ji jen pojmenovala podruhé.
    is MessageGiveaway, is MessageGiveawayWinners -> MessageBody.Empty
    // Hovor je řádek s ikonou a názvem; text by ho zdvojil.
    is MessageCall, is MessageGroupCall -> MessageBody.Empty
    // Kontakt je karta se jménem a číslem; „Kontakt: Jana" by ho zdvojil.
    is MessageContact -> MessageBody.Empty
    // Mapa s názvem místa pod sebou; „Poloha" jako text by ji jen popisovala podruhé.
    is MessageLocation, is MessageLiveLocation, is MessageVenue -> MessageBody.Empty
    is MessagePaidMedia -> content.caption.toBody()
    // Widget je příloha a popisek pod ní (nebo nad ní) je text zprávy jako u fotky. Bez popisku
    // zůstane popis „Widget" pro citaci, připnutou zprávu a místa, kde se widget nekreslí.
    is MessageWidget -> content.caption.toBody().takeIf { it.text.isNotBlank() }
        ?: MessageBody(text = "", description = previewText())
    // Článek jako text s formátováním; ze samých obrázků je prázdný, pak zůstane náš popis.
    is MessageRichMessage -> (fullArticle ?: content.message).articleBody(hideSensitive)
        .takeIf { it.text.isNotBlank() }
        ?: MessageBody(text = "", description = previewText())

    /*
     * Zbytek nemá vlastní text, jen náš popis — a ten žádné entity nenese.
     *
     * Připojit k němu entity z původní zprávy by znamenalo rozsahy posunuté do jiného řetězce:
     * v lepším případě nesmyslně obarvené slovo, v horším pád na indexu mimo text.
     */
    else -> MessageBody(text = "", description = previewText())
}

/**
 * Článek jako text s formátováním; média v něm jsou štítky („[Fotka]") na svém místě. Sdílí ho
 * zpráva v konverzaci ([captionBody]) i rozepsaná odpověď bota ([pendingBody]).
 */
internal suspend fun RichMessage.articleBody(hideSensitive: Boolean): MessageBody =
    blocks.toRichBody(richMediaLabels(), isFull = isFull, hideSensitive = hideSensitive)

/** Slova za média článku v aktuálním jazyce — text bubliny i citace z něj ([toRichQuoteSource]). */
internal suspend fun richMediaLabels() = RichMediaLabels(
    photo = getString(Res.string.media_photo),
    video = getString(Res.string.media_video),
    gif = getString(Res.string.content_gif),
    audio = getString(Res.string.content_audio),
    voice = getString(Res.string.conversation_voice_message),
    file = getString(Res.string.content_file),
)

/**
 * Text rozepsané odpovědi bota. TDLib ji posílá jen jako `messageText` nebo `messageRichMessage`;
 * cokoli jiného je prázdné, a taková odpověď se pak nekreslí.
 */
internal suspend fun MessageContent.pendingBody(): MessageBody = when (this) {
    is MessageText -> text.toBody()
    is MessageRichMessage -> message.articleBody(hideSensitive = false)
    else -> MessageBody.Empty
}

/**
 * Text zprávy i s rozsahy formátování.
 *
 * Drží se pohromadě proto, aby se ty dvě věci nemohly rozejít — entity bez svého textu jsou
 * jen dvojice čísel a špatně spárované ukazují jinam, než by měly.
 */
data class MessageBody(
    val text: String,
    val entities: List<MessageEntity> = emptyList(),
    /**
     * Náš popis zprávy, která vlastní text nemá (servisní oznámení, „Anketa: otázka", „Tenhle
     * typ zatím neumíme zobrazit"). [text] je pak prázdný: popis se překládá až tam, kde se
     * kreslí, jinak by po změně jazyka zůstal v tom starém.
     */
    val description: UiText? = null,
    /** U článku: kde v [text] stojí média a jestli je článek celý. Offsety platí jen pro [text]. */
    val article: Article? = null,
) {
    companion object {
        val Empty = MessageBody(text = "")
    }
}

internal fun FormattedText.toBody(): MessageBody =
    MessageBody(text = text, entities = entities.mapNotNull { it.toEntity(text) })

/**
 * Převod jedné entity z TDLib.
 *
 * `null` znamená „tenhle typ zatím nevykreslujeme" — text po něm zůstane obyčejný. Přeskakují se
 * cashtagy: obarvit je umíme, ale kliknutí by nemělo kam vést.
 * Viz [MessageEntityType].
 */
private fun TextEntity.toEntity(text: String): MessageEntity? {
    val mapped = when (val type = this.type) {
        // Adresa je přímo v textu. Bez schématu by ji `UrlOpener` nevzal.
        is TextEntityTypeUrl -> MessageEntityType.Link(text.range(this).withScheme())
        // Text je popisek, adresa přišla zvlášť — a ta už schéma má vždycky.
        is TextEntityTypeTextUrl -> MessageEntityType.Link(type.url)
        is TextEntityTypeEmailAddress -> MessageEntityType.Link("mailto:${text.range(this)}")
        is TextEntityTypePhoneNumber -> MessageEntityType.Link("tel:${text.range(this)}")
        is TextEntityTypeMention -> MessageEntityType.Mention(text.range(this).removePrefix("@"))
        is TextEntityTypeMentionName -> MessageEntityType.MentionUser(type.userId)
        is TextEntityTypeHashtag -> MessageEntityType.Hashtag(text.range(this))
        is TextEntityTypeBotCommand -> MessageEntityType.BotCommand(text.range(this))
        is TextEntityTypeMediaTimestamp -> MessageEntityType.MediaTimestamp(type.mediaTimestamp)
        // Bez formátu má text zůstat, jak ho pisatel napsal.
        is TextEntityTypeDateTime -> type.formattingType?.let {
            MessageEntityType.DateTime(unixTime = type.unixTime.toLong(), format = it.toFormat())
        }

        is TextEntityTypeBold -> MessageEntityType.Bold
        is TextEntityTypeItalic -> MessageEntityType.Italic
        is TextEntityTypeUnderline -> MessageEntityType.Underline
        is TextEntityTypeStrikethrough -> MessageEntityType.Strikethrough
        // Inline kód i celý blok se kreslí stejně; blok stojí na vlastních řádcích.
        is TextEntityTypeCode -> MessageEntityType.Code()
        is TextEntityTypePre -> MessageEntityType.Code(block = true)
        is TextEntityTypePreCode -> MessageEntityType.Code(block = true, language = type.language)
        is TextEntityTypeSpoiler -> MessageEntityType.Spoiler
        is TextEntityTypeCustomEmoji -> MessageEntityType.CustomEmoji(type.customEmojiId)
        // Sbalitelná citace se zatím kreslí celá; příznak se drží kvůli „Zobrazit víc".
        is TextEntityTypeBlockQuote -> MessageEntityType.Quote(expandable = false)
        is TextEntityTypeExpandableBlockQuote -> MessageEntityType.Quote(expandable = true)

        else -> null
    }

    return mapped?.let { MessageEntity(offset = offset, length = length, type = it) }
}

internal fun DateTimeFormattingType.toFormat(): DateTimeFormat = when (this) {
    is DateTimeFormattingTypeRelative -> DateTimeFormat.Relative
    is DateTimeFormattingTypeAbsolute -> DateTimeFormat.Absolute(
        time = timePrecision.toPrecision(),
        date = datePrecision.toPrecision(),
        dayOfWeek = showDayOfWeek,
    )
}

private fun DateTimePartPrecision.toPrecision(): DateTimePrecision = when (this) {
    is DateTimePartPrecisionNone -> DateTimePrecision.None
    is DateTimePartPrecisionShort -> DateTimePrecision.Short
    is DateTimePartPrecisionLong -> DateTimePrecision.Long
}

/**
 * Úsek textu, na který entita ukazuje.
 *
 * Rozsahy se ořezávají do délky textu. Server posílá platné hodnoty, ale `substring` mimo rozsah
 * je pád aplikace kvůli jedné zprávě — a to je cena, kterou za důvěru platit nechceme.
 */
private fun String.range(entity: TextEntity): String {
    val start = entity.offset.coerceIn(0, length)
    val end = (entity.offset + entity.length).coerceIn(start, length)
    return substring(start, end)
}

/**
 * Doplní schéma odkazu psanému bez něj.
 *
 * TDLib označí za odkaz i holé `example.com`; `UrlOpener` by z toho na Androidu udělal relativní
 * URI bez schématu a intent by nikam nevedl.
 */
private fun String.withScheme(): String = if (contains("://")) this else "https://$this"
