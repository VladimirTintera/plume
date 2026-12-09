package eu.tintera.plume.features.conversation

import eu.tintera.plume.ui.model.showsLargePreview
import eu.tintera.plume.core.ui.highlightRanges
import eu.tintera.plume.ui.model.albumPrimary
import eu.tintera.plume.ui.model.albumReactionMessage
import eu.tintera.plume.ui.model.groupAlbums as albumGroups
import eu.tintera.plume.ui.model.ConversationPlacement
import eu.tintera.plume.ui.model.conversationPlacements
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.files.opensInViewer
import eu.tintera.plume.ui.model.documentKind
import eu.tintera.plume.ui.model.DocumentKind
import eu.tintera.plume.core.telegram.composedFormatsOf
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SendFailure
import eu.tintera.plume.core.telegram.SendState

/**
 * Jedna položka seznamu konverzace: samostatná zpráva, nebo celé album.
 *
 * Album jsou v Telegramu samostatné zprávy spojené `mediaAlbumId`; konverzace je kreslí jako jednu
 * bublinu. [messages] jde stejně jako seznam zpráv **od nejnovější**.
 */
internal class MessageRow(val messages: List<ChatMessage>) {

    val newest: ChatMessage get() = messages.first()
    val oldest: ChatMessage get() = messages.last()
    val isAlbum: Boolean get() = messages.size > 1

    /** Zprávy alba v pořadí, ve kterém se čtou a kreslí v mřížce: od nejstarší. */
    val members: List<ChatMessage> get() = messages.asReversed()

    /**
     * Zpráva, ke které se v bublině vztahuje popisek, reakce, odpověď a nabídka — `albumPrimary`
     * z `:client:ui-model`, totéž co televize a hodinky.
     */
    val primary: ChatMessage = albumPrimary(messages)

    /**
     * Co bublina kreslí. U samostatné zprávy ona sama; u alba [primary] bez přílohy (tu nese
     * mřížka), s časem nejnovější zprávy, reakcemi nejstarší (`albumReactionMessage`, tam je
     * drží server) a se „nejhorším" stavem doručení — album je odeslané, až když jsou odeslané
     * všechny jeho zprávy.
     */
    val display: ChatMessage = if (!isAlbum) {
        newest
    } else {
        primary.copy(
            media = null,
            timestamp = newest.timestamp,
            reactions = albumReactionMessage(messages).reactions,
            isEdited = messages.any { it.isEdited },
            sendState = when {
                messages.any { it.sendState == SendState.Failed } -> SendState.Failed
                messages.any { it.sendState == SendState.Sending } -> SendState.Sending
                else -> primary.sendState
            },
            sendFailure = albumFailure(messages),
        )
    }

    fun contains(messageId: Long): Boolean = messages.any { it.id == messageId }
}

/**
 * Místa řádků konverzace mezi sousedy — `conversationPlacements` z `:client:ui-model` (začátek dne,
 * časový předěl, navazování v bloku, odznak „přečteno" i vyžádaný [revealedMessageId]), totéž
 * jako na televizi a hodinkách. [rows] jde od nejnovější, výsledek ve stejném pořadí.
 */
internal fun rowPlacements(rows: List<MessageRow>, revealedMessageId: Long? = null): List<ConversationPlacement> =
    conversationPlacements(rows, revealedMessageId) { it.messages }

/**
 * Spojí sousední zprávy téhož alba do jedné položky (pravidlo `groupAlbums` z `:client:ui-model`,
 * totéž seskupení jako na televizi).
 */
internal fun groupAlbums(messages: List<ChatMessage>): List<MessageRow> = albumGroups(messages).map(::MessageRow)

/**
 * Stáhne se u velkého náhledu i SOUBOR, aby snímek nebyl rozmazaný?
 *
 * Náhled od serveru má do 320 px a ve snímku přes většinu bubliny je vidět, že je malý. Originál
 * se ale stahuje sám, bez ťuknutí — proto jen obrázek, který umí nakreslit prohlížeč
 * ([opensInViewer], tedy i Coil v bublině), a jen do stropu [limit] — automatické stahování
 * souborů podle sítě (`AutoDownloadLimits.maxFileBytes`). Video, velký obrázek a formát, který neumíme, zůstanou u náhledu.
 */
internal fun MessageMedia.Document.loadsOriginalPreview(limit: Long): Boolean =
    showsLargePreview && documentKind(fileName, mimeType) == DocumentKind.Image &&
        sizeBytes in 1..limit && opensInViewer(fileName, mimeType)

/**
 * Sbalí se citace na pár řádků a nabídne pod sebou rozbalovač?
 *
 * Telegram zná sbalitelnou citaci (`TextEntityTypeExpandableBlockQuote`) a ostatní klienti ji
 * kreslí na pár řádků se „Zobrazit víc". Sbalit ji jde ale JEN tehdy, když je citace celý text
 * zprávy: `maxLines` platí pro celý `Text`, takže by ořízl i větu pod citací — a rozdělit zprávu
 * na víc `Text`ů nejde, protože zvýraznění hledání, spoilery i dlouhý stisk nad odkazem se
 * počítají nad jedním layoutem. Sbalitelná citace uvnitř delší zprávy se proto kreslí celá.
 */
internal fun collapsesQuote(message: ChatMessage): Boolean {
    val quote = message.entities.singleOrNull { it.type is MessageEntityType.Quote } ?: return false
    return (quote.type as MessageEntityType.Quote).expandable &&
        quote.offset == 0 &&
        quote.offset + quote.length >= message.text.length
}

/**
 * Smí se dlouhý text zprávy sbalit (viz `LongText`)? Ne u článku — ten má vlastní „Číst celý
 * článek" — a ne u zprávy s nálezem hledání [searchQuery]: nález by mohl ležet ve schované
 * části a skok na něj by ukázal zprávu bez něj.
 */
internal fun collapsesLongText(message: ChatMessage, searchQuery: String?): Boolean =
    message.article == null && (searchQuery == null || highlightRanges(message.text, searchQuery).isEmpty())

/** Na kolik řádků se sbalená citace ořízne. */
internal const val COLLAPSED_QUOTE_LINES = 3

/** Velký obrázek přes celou šířku karty; o velikosti rozhoduje odesílatel (`largePhoto`). */
internal val LinkPreview.showsLargePhoto: Boolean get() = largePhoto && photo != null && !roundPhoto

/**
 * Text zprávy pro schránku.
 *
 * Animované emoji má prázdný text (kreslí se jako příloha), ale zkopírovat se má pořád jeho znak —
 * dřív, když bylo textovou zprávou, to šlo. Hod kostkou totéž, i s výsledkem.
 */
/**
 * Hotový přepis hlasovky nebo kolečka: od serveru ve zprávě, jinak z telefonu ([local],
 * `LocalTranscripts` — ten zpráva nenese). `null`, dokud hotový není, a u jiné zprávy.
 */
internal fun ChatMessage.doneTranscript(local: SpeechTranscript?): String? {
    val server = when (val media = media) {
        is MessageMedia.VoiceNote -> media.transcript
        is MessageMedia.VideoNote -> media.transcript
        else -> return null
    }
    return ((server as? SpeechTranscript.Done) ?: (local as? SpeechTranscript.Done))?.text?.takeIf { it.isNotBlank() }
}

internal fun ChatMessage.copyableText(): String = text.ifBlank {
    when (val media = media) {
        is MessageMedia.AnimatedEmoji -> media.emoji
        is MessageMedia.Dice -> media.label
        // Kontakt kopíruje jméno a číslo — to jediné, co z karty jde odnést jinam.
        is MessageMedia.Contact -> listOf(media.name, media.phone).filter { it.isNotBlank() }.joinToString("\n")
        // Hotový přepis hlasovky a kolečka je text — jde zkopírovat, vybrat i přeložit.
        is MessageMedia.VoiceNote -> (media.transcript as? SpeechTranscript.Done)?.text.orEmpty()
        is MessageMedia.VideoNote -> (media.transcript as? SpeechTranscript.Done)?.text.orEmpty()
        else -> ""
    }
}

/**
 * Proč album neodešlo: znovu poslat jde, jen když jde každá jeho neodeslaná zpráva — posílá se
 * celé najednou. `null`, když neodešlo nic.
 */
internal fun albumFailure(messages: List<ChatMessage>): SendFailure? {
    val failures = messages.mapNotNull { it.sendFailure }
    if (failures.isEmpty()) return null
    // Důvod té, kvůli které to nejde — uživatel se ptá, proč album nejde poslat znovu.
    val blocking = failures.firstOrNull { !it.canRetry }
    return SendFailure(canRetry = blocking == null, reason = (blocking ?: failures.first()).reason)
}

/**
 * Co poslat znovu po ťuknutí na [messageId]: ta zpráva, a když je z alba, všechny neodeslané
 * zprávy toho alba. Album poslané po kouskách by se rozpadlo na samostatné fotky. Prázdné, když
 * zpráva neodeslaná není (mezitím odešla nebo zmizela).
 */
internal fun failedGroup(messages: List<ChatMessage>, messageId: Long): List<ChatMessage> {
    val message = messages.firstOrNull { it.id == messageId } ?: return emptyList()
    val group = if (message.mediaAlbumId != 0L) {
        messages.filter { it.mediaAlbumId == message.mediaAlbumId }
    } else {
        listOf(message)
    }
    return group.filter { it.sendState == SendState.Failed }.sortedBy { it.id }
}
