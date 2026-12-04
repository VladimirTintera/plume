package eu.tintera.plume.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.CallOutcome
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.isFailure
import eu.tintera.plume.core.telegram.title
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.call_made_24dp
import eu.tintera.plume.resources.call_missed_24dp
import eu.tintera.plume.resources.call_received_24dp
import eu.tintera.plume.resources.content_live_location
import eu.tintera.plume.resources.content_location
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.resources.smartphone_24dp
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.ui.components.originText
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.model.phoneOnlyText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

// Díly zprávy, které kreslí bublina konverzace (ConversationScreen.kt), kolečko (VideoNotes.kt)
// i příspěvek kanálu (ChannelFeed.kt): značky původu a příloha v těle zprávy. Dřív byly jen
// v konverzaci a feed kanálu přeposlání, hlasovky, soubory ani ankety neukazoval vůbec.

/**
 * Příloha zprávy v těle bubliny nebo příspěvku kanálu: přehrávač hlasovky či skladby
 * ([AudioBubbleContent]), řádek s ikonou ([TvAttachmentRow]: samolepka, poloha, kontakt, hovor),
 * nebo řádek „… · ukáže jen telefon" — i nad popiskem, aby GIF nebo soubor nezmizel beze stopy.
 * Fotku, video a kolečko kreslí volající jinde (karta se snímkem, kruh).
 *
 * Vrací `true`, když něco nakreslila; volající pak bez vlastního textu nepíše popis přílohy znovu.
 */
@Composable
internal fun messageAttachment(message: ChatMessage, content: Color, focused: Boolean, seekHint: Boolean = false): Boolean {
    val media = message.media
    if (media is MessageMedia.VoiceNote || media is MessageMedia.Audio) {
        AudioBubbleContent(message, content, seekHint)
        return true
    }
    if (media != null && TvAttachmentRow(media, content, playing = focused)) return true
    if (!message.phoneOnlyOnTv()) return false
    PhoneOnlyNotice(message.phoneOnlyText().resolve(), content)
    Spacer(Modifier.height(6.dp))
    return true
}

/**
 * Značky původu nad obsahem: „Přeposláno od **Jana**“, „přes **@gif**“ (text se jménem tučně
 * sdílený s telefonem a hodinkami, `originText` z :client:ui-components), ztlumené, s ikonou.
 */
@Composable
internal fun OriginLabels(origins: List<MessageOrigin>, content: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        origins.forEach { origin ->
            val icon = when (origin) {
                is MessageOrigin.Forwarded -> Res.drawable.forward_24dp
                is MessageOrigin.ViaBot -> Res.drawable.smart_toy_24dp
            }
            MutedLabel(icon, originText(origin), content)
        }
    }
}

/**
 * Nekreslí televize obsah téhle zprávy v bublině? Pak dostane řádek „… · ukáže jen telefon"
 * (`phoneOnlyText` z :client:ui-model). `when` bez `else`: nový druh přílohy se tu musí rozhodnout.
 */
internal fun ChatMessage.phoneOnlyOnTv(): Boolean {
    // Hlasovat, odškrtávat a widget ovládat jde jen na telefonu; popis („Anketa: …") je v řádku.
    if (poll != null || checklist != null || widget != null) return true
    return when (val attachment = media) {
        null -> false
        // Přehrávač v bublině.
        is MessageMedia.VoiceNote, is MessageMedia.Audio -> false
        // Kreslí se mimo bublinu (karta se snímkem, kolečko), sem nepřijdou.
        is MessageMedia.Photo, is MessageMedia.Video, is MessageMedia.VideoNote -> false
        // Animované emoji se kreslí jako samolepka (i v bublině), kostka zatím znakem („🎲 6").
        is MessageMedia.AnimatedEmoji, is MessageMedia.Dice -> false
        // Řádek s ikonou v bublině (`TvAttachmentRow`); samolepka i bez bubliny.
        is MessageMedia.Location, is MessageMedia.Contact, is MessageMedia.Call -> false
        // Citlivou samolepku televize odkrýt neumí.
        is MessageMedia.Sticker -> attachment.isSensitive
        is MessageMedia.Animation, is MessageMedia.Document, is MessageMedia.PaidMedia, is MessageMedia.Product,
        is MessageMedia.Attachment, is MessageMedia.Giveaway, is MessageMedia.Gift, is MessageMedia.Story -> true
    }
}

/** Řádek o obsahu, který ukáže jen telefon: ikona telefonu a popis, ztlumeně jako značka původu. */
@Composable
private fun PhoneOnlyNotice(text: String, content: Color) = MutedLabel(Res.drawable.smartphone_24dp, text, content, maxLines = 2)

/**
 * Ztlumený řádek s ikonou nad obsahem nebo pod kartou: značka původu, „ukáže jen telefon",
 * příloha příspěvku kanálu. Údaj O zprávě, ne její obsah — proto popředí plochy s průhledností.
 */
@Composable
internal fun MutedLabel(icon: DrawableResource, text: AnnotatedString, content: Color, maxLines: Int = 1) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = content.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.8f), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MutedLabel(icon: DrawableResource, text: String, content: Color, maxLines: Int = 1) =
    MutedLabel(icon, AnnotatedString(text), content, maxLines)

/**
 * Příloha, kterou televize v bublině nakreslí jako řádek nebo obrázek: samolepka a animované emoji
 * (v bublině, když si ji vynutila citace nebo přeposlání; animace hraje jen s [playing]), poloha,
 * kontakt a hovor. Vrací `true`, když něco
 * nakreslila — pak se pod ní nepíše popis přílohy znovu jako text. Dřív tyhle druhy dostaly jen
 * „ukáže jen telefon".
 */
@Composable
private fun TvAttachmentRow(media: MessageMedia, content: Color, playing: Boolean): Boolean {
    when (media) {
        is MessageMedia.Sticker -> if (media.isSensitive) return false else TvSticker(media, STICKER_IN_BUBBLE_SIZE, playing)
        is MessageMedia.AnimatedEmoji -> TvAnimatedEmoji(media, STICKER_IN_BUBBLE_SIZE, playing)
        is MessageMedia.Location -> {
            val title = media.title?.takeIf { it.isNotBlank() }
                ?: stringResource(if (media.isLive) Res.string.content_live_location else Res.string.content_location)
            // Souřadnice s tečkou v každém jazyce: s desetinnou čárkou by nešlo přečíst, kde končí šířka.
            val detail = media.address?.takeIf { it.isNotBlank() }
                ?: "%.5f, %.5f".format(java.util.Locale.ROOT, media.latitude, media.longitude)
            AttachmentRow(Res.drawable.location_on_24dp, title, detail, content)
        }
        is MessageMedia.Contact -> Row(verticalAlignment = Alignment.CenterVertically) {
            // Bez účtu na Telegramu nemá tvář id; iniciály a barva se berou z čísla (jako telefon).
            ChatAvatar(
                chatId = media.userId ?: media.phone.hashCode().toLong(),
                title = media.name.ifBlank { media.phone },
                photoFileId = media.photoFileId,
                size = 48.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(media.name.ifBlank { media.phone }, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (media.phone.isNotBlank() && media.name.isNotBlank()) {
                    Text(media.phone, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 1)
                }
            }
        }
        is MessageMedia.Call -> {
            val icon = when (media.outcome) {
                CallOutcome.Outgoing, CallOutcome.Cancelled -> Res.drawable.call_made_24dp
                CallOutcome.Incoming -> Res.drawable.call_received_24dp
                CallOutcome.Missed, CallOutcome.Declined -> Res.drawable.call_missed_24dp
            }
            AttachmentRow(
                icon,
                stringResource(media.outcome.title(media.isVideo, media.isGroup, media.isActive)),
                media.durationSeconds.takeIf { it > 0 }?.let(::formatDuration),
                content,
                iconTint = if (media.outcome.isFailure) MaterialTheme.colorScheme.error else content,
            )
        }
        else -> return false
    }
    return true
}

/** Řádek přílohy v bublině: ikona, nadpis a pod ním podrobnost (adresa, délka hovoru). */
@Composable
private fun AttachmentRow(icon: DrawableResource, title: String, detail: String?, content: Color, iconTint: Color = content) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Samolepka v bublině (menší než bez bubliny, nese ji citace nad ní). */
private val STICKER_IN_BUBBLE_SIZE = 140.dp
