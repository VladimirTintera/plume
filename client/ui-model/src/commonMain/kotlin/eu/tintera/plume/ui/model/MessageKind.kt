package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Jaký druh bloku ze zprávy vznikne — totéž rozhodnutí na telefonu, televizi i hodinkách.
 *
 * Kreslí si ho každá platforma po svém (`when` nad druhem); kompilátor tak ukáže, který druh
 * platforma neumí, a ta ho vědomě nakreslí jinak (nejčastěji jako bublinu). Dřív se o tom
 * rozhodovalo třikrát: `messageItem()` na telefonu, řetěz `if` v `MessageRow` na televizi
 * a `MessageBubble` na hodinkách, každá s jinými pravidly (televize brala holé médium jen u fotky
 * a videa, hodinky nechaly samolepku bez bubliny i s citací).
 *
 * Bez bubliny se kreslí to, co je obrázek samo o sobě: pár emoji, samolepka, fotka a video,
 * náhled odkazu s velkým obrázkem. Obsah s údajem navíc (citace, přeposlání, [needsCard]) je
 * karta: snímek je nese v horním dílu karty, samolepka, kolečko a velká emoji si vynutí bublinu.
 */
sealed interface MessageKind {
    /** Servisní oznámení na střed („X se přidal"). */
    data object Service : MessageKind

    /** Servisní oznámení s dárkem — oznámení s kartou dárku. */
    data object GiftNotice : MessageKind

    /** HTML widget (Bot API 10.4). */
    data object Widget : MessageKind

    data object Poll : MessageKind

    /** Seznam úkolů. */
    data object Checklist : MessageKind

    /** Jedno až pár emoji bez ničeho dalšího — velké, bez bubliny. */
    data class LargeEmoji(val count: Int) : MessageKind

    /**
     * Fotka, video, album, poloha… na ploše bez bubliny ([showsBareMedia]); s popiskem, citací nebo
     * značkou přeposlání jako karta, ve které jde snímek od kraje ke kraji.
     */
    data object BareMedia : MessageKind

    /** Náhled odkazu jako karta ze dvou částí ([showsLinkPreviewCard]). */
    data object LinkPreviewCard : MessageKind

    /** Video kolečko bez bubliny. */
    data object VideoNote : MessageKind

    /** Samolepka, animované emoji nebo kostka bez bubliny. */
    data object Sticker : MessageKind

    /** Všechno ostatní: text, soubor, hlasovka, hudba… a to, co si bublinu vynutilo. */
    data object Bubble : MessageKind
}

/** Nejvíc emoji, které se ještě kreslí velké bez bubliny. */
const val MAX_LARGE_EMOJI: Int = 3

/**
 * Druh bloku pro zprávu (viz [MessageKind]) — JEDINÉ místo, kde se o tom rozhoduje.
 *
 * [album] nese zprávy alba (u samostatné zprávy `null`); [threadRootId] je kořen vlákna komentářů,
 * jehož citace se nekreslí, a tak bublinu nevynutí ([showsQuote]).
 */
fun messageKind(message: ChatMessage, album: List<ChatMessage>? = null, threadRootId: Long? = null): MessageKind {
    if (message.isService) return if (message.media is MessageMedia.Gift) MessageKind.GiftNotice else MessageKind.Service
    val media = message.media
    // Popisek alba z pár emoji je pořád popisek pod fotkami, ne velké emoji bez bubliny.
    // Citace i značka přeposlání jsou údaj navíc a obsah s údajem navíc je karta: bublinu si
    // vynutí, jako popisek u fotky (holý text vedle samolepky by od ní odplul).
    val card = message.needsCard(threadRootId)
    // Kolik emoji v textu je, spočítala TDLib při převodu zprávy (`ChatMessage.emojiOnlyCount`).
    val emojiCount = if (album != null || media != null || card) 0 else message.emojiOnlyCount.takeIf { it <= MAX_LARGE_EMOJI } ?: 0
    val preview = message.linkPreview
    return when {
        message.widget != null -> MessageKind.Widget
        message.poll != null -> MessageKind.Poll
        message.checklist != null -> MessageKind.Checklist
        emojiCount > 0 -> MessageKind.LargeEmoji(emojiCount)
        showsBareMedia(message, album) -> MessageKind.BareMedia
        preview != null && showsLinkPreviewCard(message, threadRootId) -> MessageKind.LinkPreviewCard
        media is MessageMedia.VideoNote && !card -> MessageKind.VideoNote
        (media is MessageMedia.Sticker || media is MessageMedia.AnimatedEmoji || media is MessageMedia.Dice) && !card ->
            MessageKind.Sticker
        else -> MessageKind.Bubble
    }
}

/**
 * Nese zpráva údaj navíc, se kterým se z obsahu stává karta — citaci ([showsQuote]) nebo značku
 * původu ([hasOriginLabel])? Samolepka, kolečko a velká emoji si pak vynutí bublinu, snímek jde
 * do horního dílu karty.
 */
fun ChatMessage.needsCard(threadRootId: Long? = null): Boolean = showsQuote(threadRootId) || hasOriginLabel

/**
 * Kreslí se příloha zprávy přímo na plochu konverzace, bez bubliny?
 *
 * Fotka, video a mapa polohy jsou obrázek samy o sobě — bublina kolem nich nemá co ohraničovat a jen přidává
 * rám, ze kterého konverzace ztěžkne. Stejně to dělá Google Messages. Popisek pod snímkem bublinu
 * naopak dostane vlastní: text na holé ploše by se ztratil.
 *
 * **Citace bublinu nevynutí**: je horním dílem karty snímku, nad značkou přeposlání (viz
 * `MediaMessageItem`). Dřív si bublinu vynutila a snímek v ní ležel odsazený s vlastním
 * zaoblením jako fotka v rámečku, zatímco přeposlaný snímek šel od kraje ke kraji.
 * **Náhled odkazu** ano — u zprávy s přílohou zůstává v bublině (viz [showsLinkPreviewCard]).
 *
 * Ostatní přílohy bublinu potřebují dál: soubor, hlasovka i samolepkový popis jsou řádky s textem
 * a ikonou, ne obrázek. [album] nese zprávy alba, u samostatné zprávy `null`.
 */
fun showsBareMedia(message: ChatMessage, album: List<ChatMessage>?): Boolean {
    if (message.linkPreview != null) return false
    // Obrázek nebo video poslané jako soubor jde na plochu jen samo — album souborů je seznam.
    if (album == null && (message.media as? MessageMedia.Document)?.showsLargePreview == true) return true
    val media = album?.map { it.media } ?: listOf(message.media)
    return media.isNotEmpty() && media.all {
        it is MessageMedia.Photo || it is MessageMedia.Video || it is MessageMedia.Animation ||
            it is MessageMedia.Location || it is MessageMedia.PaidMedia || it is MessageMedia.Story
    }
}

/**
 * Kreslí se soubor jako VELKÝ náhled — snímek jako fotka, pod ním název a velikost — místo
 * řádku s ikonou?
 *
 * Jen obrázek a video ([documentKind]) s náhledem od serveru: rozměry souboru TDLib u dokumentu
 * nedává, takže rámeček stojí na poměru stran náhledu, a bez něj by nebylo co kreslit. HEIC
 * náhled nemá (ověřeno botem), zůstává tedy řádkem. **Citlivý soubor taky** — řádek ho umí
 * rozostřit a odkrýt (`SensitiveBox` na telefonu); velký náhled by ho ukázal dřív, než o to kdo požádal.
 */
val MessageMedia.Document.showsLargePreview: Boolean
    get() = !isSensitive && thumbnailFileId != null && thumbnailWidth > 0 && thumbnailHeight > 0 &&
        documentKind(fileName, mimeType) != DocumentKind.Other

/**
 * Kreslí se náhled odkazu jako **karta ze dvou částí** — nahoře text zprávy v barvě bubliny,
 * dole popis webu v tónované ploše — místo kousku uvnitř bubliny?
 *
 * Platí pro každý náhled, který má co ukázat (obrázek, nebo aspoň web, titulek či popis), u zprávy
 * bez přílohy a bez citace. S velkým obrázkem stojí obrázek mezi textem a popisem
 * (`LinkPreview.showsLargePhoto` na telefonu), malý obrázek je čtvereček v popisu.
 *
 * Náhled u zprávy s přílohou nebo citací zůstává v bublině, jako celá ta zpráva: karta by se
 * s přílohou i s citací přela o to, co je hlavní obsah.
 */
fun showsLinkPreviewCard(message: ChatMessage, threadRootId: Long? = null): Boolean {
    val preview = message.linkPreview ?: return false
    val hasContent = preview.photo != null || preview.siteName != null || preview.title != null || preview.description != null ||
        preview.stickers.isNotEmpty()
    return hasContent && message.media == null && !message.showsQuote(threadRootId)
}

/**
 * Kreslí se nad zprávou citace — tedy odpovídá na něco, co v téhle konverzaci NENÍ jen kořen
 * vlákna?
 *
 * **Ve vlákně komentářů odpovídá kořeni (příspěvku kanálu) skoro každý komentář** — TDLib mu
 * `replyTo` vyplní, i když nikdo „Odpovědět" neťukl. Citace kořene se tam nekreslí (stál by nad
 * každým komentářem znovu), takže si nesmí vynutit ani bublinu: dokud pravidla hleděla jen na
 * `replyToMessageId != null`, šly fotky, videa i samolepky v komentářích do prázdné bubliny.
 *
 * Odpověď na zprávu z jiného chatu (`externalReply`, i odpověď na příběh) citaci kreslí taky,
 * přestože `replyToMessageId` nemá.
 */
fun ChatMessage.showsQuote(threadRootId: Long?): Boolean {
    val replyTo = replyToMessageId
    return (replyTo != null && replyTo != threadRootId) || externalReply != null
}

/** Nese zpráva údaj o původu (přeposlání, inline bot)? Obsah s ním je karta, ne holý obsah. */
val ChatMessage.hasOriginLabel: Boolean get() = forwardOrigin != null || viaBot != null

