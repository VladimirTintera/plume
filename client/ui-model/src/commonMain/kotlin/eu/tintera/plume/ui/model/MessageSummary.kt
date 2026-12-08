package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.ProductKind
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.orText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_contact
import eu.tintera.plume.resources.content_game
import eu.tintera.plume.resources.content_gif
import eu.tintera.plume.resources.content_gift
import eu.tintera.plume.resources.content_giveaway
import eu.tintera.plume.resources.content_giveaway_winners
import eu.tintera.plume.resources.content_invoice
import eu.tintera.plume.resources.content_live_location
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.resources.content_paid
import eu.tintera.plume.resources.content_story
import eu.tintera.plume.resources.content_video_note
import eu.tintera.plume.resources.conversation_voice_message
import eu.tintera.plume.resources.media_photo
import eu.tintera.plume.resources.media_sticker
import eu.tintera.plume.resources.media_video

/**
 * Zpráva jedním řádkem — citace, nadpis nabídky nad zprávou, pruh připnutých, náhled chatu na
 * televizi: vlastní text, jinak náš popis (anketa, servisní oznámení, `description`), jinak popis
 * přílohy ([describeText]). Telefon, televize i hodinky ho dřív skládaly každý jinak: hodinky
 * u fotky bez popisku nechaly prázdno, televize u souboru psala „Soubor" místo jména.
 *
 * - **Spoiler je zamaskovaný** ([maskSpoilers]): řádek se kreslí bez stylů a odkrýt ho tu nejde.
 *   Televize to dělala, telefon v pruhu připnutých ne.
 * - **Bílé znaky jsou jedna mezera**, zalomení by řádek usekl hned za prvním odstavcem.
 */
fun ChatMessage.summaryText(): UiText {
    val own = maskSpoilers(text, entities).replace(WHITESPACE, " ").trim()
    return if (own.isNotEmpty()) UiText.Raw(own) else description ?: media.describeText()
}

/**
 * Popis přílohy jako [UiText] („Fotka", jméno souboru, „Hlasová zpráva"…) — i mimo kompozici, kde
 * se překládá `resolveNow` (kopírování výběru s časem a jménem).
 */
fun MessageMedia?.describeText(): UiText = when (this) {
    is MessageMedia.Photo -> UiText(Res.string.media_photo)
    is MessageMedia.Attachment -> label
    // Vedle náhledu samolepky stojí její emoji (bez náhledu je to jediné, co o ní víme).
    is MessageMedia.Sticker -> emoji.orText(Res.string.media_sticker)
    is MessageMedia.AnimatedEmoji -> UiText.Raw(emoji)
    is MessageMedia.Dice -> UiText.Raw(label)
    is MessageMedia.VoiceNote -> UiText(Res.string.conversation_voice_message)
    is MessageMedia.Video -> UiText(Res.string.media_video)
    is MessageMedia.Animation -> UiText(Res.string.content_gif)
    is MessageMedia.VideoNote -> UiText(Res.string.content_video_note)
    is MessageMedia.Audio -> UiText.Raw(listOfNotNull(performer, title).joinToString(" – "))
    is MessageMedia.Document -> UiText.Raw(fileName)
    is MessageMedia.Location -> title?.let(UiText::Raw)
        ?: UiText(if (isLive) Res.string.content_live_location else Res.string.content_location)
    is MessageMedia.Call -> UiText(outcome.title(isVideo, isGroup, isActive))
    is MessageMedia.Contact -> UiText(Res.string.content_contact, name.ifBlank { phone })
    is MessageMedia.PaidMedia -> UiText(Res.string.content_paid)
    is MessageMedia.Giveaway -> UiText(
        if (results == null) Res.string.content_giveaway else Res.string.content_giveaway_winners,
    )
    is MessageMedia.Gift -> UiText(Res.string.content_gift)
    is MessageMedia.Story -> UiText(Res.string.content_story)
    is MessageMedia.Product -> UiText(
        when (kind) {
            ProductKind.Invoice -> Res.string.content_invoice
            ProductKind.Game -> Res.string.content_game
        },
        title,
    )
    null -> UiText.Raw("")
}

/**
 * Text s nahrazeným obsahem spoilerů ([SPOILER_MASK] za každý znak kromě mezer) — pro místa, kde
 * se text kreslí bez stylů (jeden řádek zprávy, karta příspěvku ve feedu televize). Bez toho by
 * tam spoiler byl čitelný.
 */
fun maskSpoilers(text: String, entities: List<MessageEntity>): String {
    if (!entities.hasSpoiler()) return text
    val chars = text.toCharArray()
    for (entity in entities) {
        if (entity.type != MessageEntityType.Spoiler) continue
        val start = entity.offset.coerceIn(0, chars.size)
        val end = (entity.offset + entity.length).coerceIn(start, chars.size)
        for (i in start until end) if (!chars[i].isWhitespace()) chars[i] = SPOILER_MASK
    }
    return chars.concatToString()
}

/**
 * Náhled poslední zprávy chatu jedním řádkem — seznam chatů, hledání, karty a dlaždice na
 * telefonu, televizi i hodinkách a widget na ploše. [text] je přeložený náhled
 * (`ChatSummary.lastMessagePreview`), [entities] jeho entity (`lastMessagePreviewEntities`).
 *
 * - **Spoiler je zamaskovaný** ([maskSpoilers]). Dřív to dělal jen telefon v seznamu chatů
 *   a televize; hodinky, dlaždice, widget na ploše (i na zamčené obrazovce) a karta „čeká
 *   na odpověď" text spoileru ukázaly.
 * - **Zalomení a tabulátory jsou mezery**, znak za znak: zalomení by řádek usekl hned za
 *   prvním odstavcem a délka zůstává, takže offsety entit (vlastní emoji) sedí dál.
 */
fun chatPreviewLine(text: String, entities: List<MessageEntity>): String =
    maskSpoilers(text, entities).map { if (it.isWhitespace()) ' ' else it }.joinToString("")

/** Je v textu spoiler, který by se musel odkrýt. */
fun List<MessageEntity>.hasSpoiler(): Boolean = any { it.type == MessageEntityType.Spoiler }

private const val SPOILER_MASK = '▒'

private val WHITESPACE = Regex("\\s+")
