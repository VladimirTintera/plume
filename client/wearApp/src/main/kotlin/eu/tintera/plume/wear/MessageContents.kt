package eu.tintera.plume.wear

import eu.tintera.plume.ui.model.LINK_PREVIEW_TITLE_LINES
import eu.tintera.plume.core.telegram.icon
import eu.tintera.plume.core.location.mapsUrl
import eu.tintera.plume.ui.model.siteLabel
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.resources.wear_album_more
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.model.phoneOnlyText
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.core.ui.fileSizeText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.wear.compose.material3.Icon
import eu.tintera.plume.resources.location_on_filled_24dp
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.core.telegram.CallOutcome
import eu.tintera.plume.core.telegram.isFailure
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.resources.content_live_location
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.stringResource

/**
 * Soubor: ikona, jméno a velikost místo slova „Soubor". Otevřít ho na hodinkách nejde (prohlížeče
 * dokumentů tam nejsou) — ťuknutí patří bublině; jméno aspoň řekne, co přišlo.
 */
@Composable
internal fun MessageDocument(document: MessageMedia.Document, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(Res.drawable.description_24dp), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(document.fileName, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(fileSizeText(document.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Poloha: ikona, název (místo, živá poloha, nebo „Poloha") a adresa, jinak souřadnice. Mapu
 * hodinky nekreslí — `core` dává poloze prázdné tělo, protože telefon ji kreslí mapou, a bez
 * tohoto řádku byla bublina prázdná. Ťuknutí otevře mapu v telefonu ([onOpenLink], jako odkazy).
 */
@Composable
internal fun MessageLocation(location: MessageMedia.Location, outgoing: Boolean, onOpenLink: (String) -> Unit) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val title = location.title?.takeIf { it.isNotBlank() }
        ?: stringResource(if (location.isLive) Res.string.content_live_location else Res.string.content_location)
    // Souřadnice s tečkou v každém jazyce: s českou desetinnou čárkou by „50,08750, 14,42080"
    // nešlo přečíst, kde končí šířka.
    val detail = location.address?.takeIf { it.isNotBlank() }
        ?: "%.5f, %.5f".format(java.util.Locale.ROOT, location.latitude, location.longitude)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpenLink(mapsUrl(location.latitude, location.longitude)) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(Res.drawable.location_on_filled_24dp), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Kontakt: fotka (nebo iniciála), jméno a číslo. `core` mu dává prázdné tělo, protože telefon
 * ho kreslí kartou — bez řádku byla bublina na hodinkách prázdná (jako u polohy). Napsat nebo
 * přidat do kontaktů jde na telefonu.
 */
@Composable
internal fun MessageContact(contact: MessageMedia.Contact, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // Jako na telefonu: bez účtu na Telegramu nemá tvář id, iniciály a barva se berou z čísla.
        ChatAvatar(
            chatId = contact.userId ?: contact.phone.hashCode().toLong(),
            title = contact.name.ifBlank { contact.phone },
            photoFileId = contact.photoFileId,
            size = 28.dp,
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(contact.name, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (contact.phone.isNotBlank()) {
                Text(contact.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/**
 * Záznam o hovoru: ikona podle směru (zmeškaný a odmítnutý v chybové barvě), popisek z `core`
 * (`CallOutcome.title` — „Zmeškaný videohovor", tentýž jako na telefonu) a délka, když se mluvilo.
 * Prázdné tělo z `core` jako u kontaktu a polohy.
 */
@Composable
internal fun MessageCall(call: MessageMedia.Call, outgoing: Boolean) {
    val color = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    // Ikona podle výsledku (`CallOutcome.icon` z core, jako telefon a televize).
    val icon = call.outcome.icon
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (call.outcome.isFailure) MaterialTheme.colorScheme.error else color,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(stringResource(call.outcome.title(call.isVideo, call.isGroup, call.isActive)), style = MaterialTheme.typography.bodySmall, color = color)
            if (call.durationSeconds > 0) {
                Text(formatDuration(call.durationSeconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Nekreslí hodinky obsah téhle zprávy? Pak dostane řádek „… · ukáže jen telefon" (`phoneOnlyText`
 * z :client:ui-model). [photo] a [video] jsou to, co hodinky opravdu ukážou (`shownPhoto`,
 * `shownVideo` — bez spoileru, citlivého a mizejícího obsahu). `when` bez `else`: nový druh
 * přílohy se tu musí rozhodnout.
 */
internal fun ChatMessage.phoneOnlyOnWear(photo: MessageMedia.Photo?, video: MessageMedia.Video?): Boolean {
    // Seznam úkolů a widget hodinky nekreslí (anketu ano); popis je v řádku.
    if (checklist != null || widget != null) return true
    return when (val attachment = media) {
        null -> false
        // Skrytá fotka a video (spoiler, citlivé, mizející) se na hodinkách odkrýt nedají.
        is MessageMedia.Photo -> photo == null
        is MessageMedia.Video -> video == null
        is MessageMedia.Document, is MessageMedia.Location, is MessageMedia.Contact, is MessageMedia.Call,
        is MessageMedia.VoiceNote, is MessageMedia.VideoNote -> false
        // Citlivou samolepku hodinky neukážou (odkrýt ji nejde).
        is MessageMedia.Sticker -> attachment.shownSticker() == null
        // Znak („🎲 6", „👍") stačí jako text.
        is MessageMedia.AnimatedEmoji, is MessageMedia.Dice -> false
        is MessageMedia.Animation, is MessageMedia.Audio, is MessageMedia.PaidMedia, is MessageMedia.Product,
        is MessageMedia.Attachment, is MessageMedia.Giveaway, is MessageMedia.Gift, is MessageMedia.Story -> true
    }
}

/** Řádek o obsahu, který ukáže jen telefon: ikona telefonu a popis, ztlumeně jako značka původu. */
@Composable
internal fun PhoneOnlyNotice(text: String, outgoing: Boolean) {
    val color = (if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.85f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Icon(painterResource(Res.drawable.smartphone_24dp), contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Album fotek a videí jako mřížka v kartě zprávy: nejvýš čtyři dlaždice po dvou, u lichého počtu
 * poslední přes celou šířku (půlka výšky), a když je jich víc, na čtvrté „+N". Na kulatém displeji
 * víc dlaždic nedává smysl — celé album ukáže prohlížeč po ťuknutí na fotku, nebo telefon.
 */
@Composable
internal fun AlbumGrid(album: List<ChatMessage>) {
    val shown = album.take(ALBUM_TILES)
    val more = album.size - shown.size
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
        shown.chunked(2).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
                row.forEachIndexed { index, item ->
                    val last = rowIndex * 2 + index == shown.lastIndex
                    AlbumTile(
                        item.media,
                        Modifier.weight(1f).aspectRatio(if (row.size == 1) 2f else 1f),
                    ) {
                        if (last && more > 0) {
                            // Ztmavení z pozadí hodinek (černé), na něm popředí pozadí.
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                Text(stringResource(Res.string.wear_album_more, more), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Kolik dlaždic alba se na hodinkách ukáže; zbytek nese „+N". */
private const val ALBUM_TILES = 4

/** Spára mezi dlaždicemi alba. */
private val ALBUM_GAP = 2.dp

/**
 * Popis webu jako spodní díl karty odkazu (`LinkCardPart.Info`): web a titulek (bez titulku
 * popis) v ploše `tertiaryContainer` přes celou šířku karty, rovný — tvar nese celá karta.
 * Kompaktní: bez obrázku a bez delšího popisu. Ťuknutí otevře odkaz v telefonu.
 */
@Composable
internal fun LinkPreviewInfoPart(preview: LinkPreview, onOpenLink: (String) -> Unit) {
    val site = preview.siteLabel()
    val headline = preview.title?.takeIf { it.isNotBlank() } ?: preview.description?.takeIf { it.isNotBlank() }
    if (site == null && headline == null) return
    // Dvojice `onTertiaryContainer` na `tertiaryContainer`, kterou M3 garantuje (CLAUDE.md).
    val onInfo = MaterialTheme.colorScheme.onTertiaryContainer
    Column(
        Modifier
            .fillMaxWidth()
            // Plochu `tertiaryContainer` kreslí karta ([eu.tintera.plume.ui.components.SectionedCard]).
            .clickable { onOpenLink(preview.url) }
            // Vodorovně jako text v kartě (`CARD_PADDING_H`), ať se díly lícují.
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        site?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = onInfo, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        headline?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = onInfo, maxLines = LINK_PREVIEW_TITLE_LINES, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * Náhled odkazu uvnitř bubliny (u zprávy s přílohou nebo citací; jinak je zpráva kartou odkazu,
 * [LinkPreviewInfoPart]): web (název, jinak doména — `siteLabel` z :client:ui-model, jako
 * telefon a televize) a nadpis, a když ho stránka nemá, popis. Obrázek náhledu se na hodinkách
 * nestahuje (displej je malý a šly by data); celý článek otevře ťuknutí v telefonu, stejně jako
 * odkaz v textu.
 */
@Composable
internal fun LinkPreviewCard(preview: LinkPreview, outgoing: Boolean, onOpenLink: (String) -> Unit) {
    val content = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    // Akcent na tónové bublině kontrast nezaručuje (CLAUDE.md): v odchozí barva popředí bubliny.
    val accent = if (outgoing) content else MaterialTheme.colorScheme.primary
    val site = preview.siteLabel()
    val headline = preview.title?.takeIf { it.isNotBlank() } ?: preview.description?.takeIf { it.isNotBlank() }
    if (site == null && headline == null) return
    Column(
        Modifier
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(content.copy(alpha = 0.08f))
            .clickable { onOpenLink(preview.url) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        site?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        headline?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}
