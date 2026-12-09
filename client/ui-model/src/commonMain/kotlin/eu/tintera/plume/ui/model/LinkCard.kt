package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.LinkPreview

/**
 * Díl karty odkazu ([showsLinkPreviewCard]): text zprávy v barvě bubliny, velký obrázek přes
 * celou šířku, popis webu (web, titulek, popis) v tónované ploše.
 *
 * Karta je **jedna plocha rozdělená na díly, bez spár** — tvar bubliny nese celá karta, díly
 * uvnitř jsou rovné. Telefon, televize i hodinky; televize a hodinky do prosince 2026 vkládaly
 * popis webu do bubliny jako další tónovaný blok (karta v kartě).
 */
enum class LinkCardPart { Message, Photo, Info }

/** Obrázek náhledu přes celou šířku karty (server ho chce velký), ne čtvereček v popisu. */
val LinkPreview.showsLargePhoto: Boolean get() = largePhoto && photo != null && !roundPhoto

/** Má náhled co napsat do popisu webu (název, titulek, popis)? */
val LinkPreview.hasInfo: Boolean get() = siteName != null || title != null || description != null

/**
 * Díly karty odkazu v pořadí shora. `showAboveText` (odesílatel chtěl náhled NAD textem) obrátí
 * pořadí: obrázek a popis nahoře, text zprávy dole; jinak text, obrázek, popis.
 *
 * - [largePhoto]: platforma velký obrázek kreslí (hodinky ne — kompaktní karta).
 * - [thumbnail]: malý obrázek v popisu (čtvereček vpravo); bez něj má popis díl, jen když má text.
 * - Text zprávy je v seznamu vždy; prázdný díl si platforma vynechá sama (jméno a značka
 *   přeposlání ho na telefonu drží i bez textu).
 */
fun linkCardParts(
    preview: LinkPreview,
    largePhoto: Boolean = preview.showsLargePhoto,
    thumbnail: Boolean = true,
): List<LinkCardPart> {
    val info = preview.hasInfo || (thumbnail && preview.photo != null && !largePhoto)
    val parts = listOfNotNull(LinkCardPart.Photo.takeIf { largePhoto }, LinkCardPart.Info.takeIf { info })
    return if (preview.showAboveText) parts + LinkCardPart.Message else listOf(LinkCardPart.Message) + parts
}

/** Kolik řádků má titulek webu v popisu náhledu (telefon, televize i hodinky). */
const val LINK_PREVIEW_TITLE_LINES = 2

/** Kolik řádků má popis webu v náhledu (telefon a televize; hodinky popis neukazují). */
const val LINK_PREVIEW_DESCRIPTION_LINES = 3
