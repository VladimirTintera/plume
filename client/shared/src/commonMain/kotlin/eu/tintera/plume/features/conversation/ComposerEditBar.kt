package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.editsCaption
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MediaReplacement
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.attach_file_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.conversation_cancel_edit
import eu.tintera.plume.resources.conversation_edit_keep_media
import eu.tintera.plume.resources.conversation_edit_new_audio
import eu.tintera.plume.resources.conversation_edit_new_file
import eu.tintera.plume.resources.conversation_edit_new_gif
import eu.tintera.plume.resources.conversation_edit_new_photo
import eu.tintera.plume.resources.conversation_edit_new_video
import eu.tintera.plume.resources.conversation_edit_replace_media
import eu.tintera.plume.resources.conversation_editing
import eu.tintera.plume.resources.conversation_editing_caption
import eu.tintera.plume.resources.edit_24dp
import eu.tintera.plume.resources.undo_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Hlavička úpravy nad polem **vyjíždí a zasouvá se se svým místem**, jako pruh citace
 * (`ComposerReplyBar`). Po zrušení úpravy dřív zmizela v jednom snímku a seznam nad polem
 * poskočil o její výšku (136 px, záznam emulátoru). Při zasouvání už úprava ve stavu není,
 * dobíhá se s poslední.
 */
@Composable
internal fun ColumnScope.ComposerEditBar(editing: EditingControls?) {
    var shown by remember { mutableStateOf(editing) }
    if (editing != null) shown = editing
    AnimatedVisibility(
        visible = editing != null,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        val target = shown ?: return@AnimatedVisibility
        EditingHeader(message = target.message, onCancel = target.onCancel, media = target.media)
    }
}

/**
 * Hlavička karty při úpravě zprávy.
 *
 * Vypadá jako citace (ikona, popisek, původní text), protože plní stejnou roli: říká, k čemu
 * se vztahuje to, co se píše. Původní text zůstává vidět, i když ho uživatel v poli přepíše.
 *
 * **Popisek přílohy to musí říct**: fotka v konverzaci zůstane, ať se v poli píše cokoli, takže
 * bez toho by nebylo poznat, že se upravuje popisek, a ne zpráva. U přílohy bez popisku se
 * původní text nekreslí vůbec — prázdný řádek by vypadal jako chyba vykreslení.
 */
@Composable
private fun EditingHeader(message: ChatMessage, onCancel: () -> Unit, media: EditMediaControls?) = ComposerHeader {
    val accent = composerHeaderAccent()
    val caption = message.editsCaption
    val replacement = media?.replacement
    Column(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(Res.drawable.edit_24dp),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.padding(end = 4.dp).size(16.dp),
            )
            Text(
                text = stringResource(
                    if (caption) Res.string.conversation_editing_caption else Res.string.conversation_editing,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
        // Nová příloha má přednost před původním popiskem: ten je v poli a tohle je to, co se
        // při uložení stane navíc — bez řádku by výměna nebyla vidět nikde.
        if (replacement != null) {
            Text(
                text = replacement.replacementLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
        } else if (message.text.isNotBlank()) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (media != null) {
        if (replacement != null) {
            IconButton(onClick = media.onKeep, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.undo_24dp), contentDescription = stringResource(Res.string.conversation_edit_keep_media))
            }
        } else {
            IconButton(onClick = media.onReplace, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.attach_file_24dp), contentDescription = stringResource(Res.string.conversation_edit_replace_media))
            }
        }
    }
    IconButton(onClick = onCancel, shapes = IconButtonDefaults.shapes()) {
        Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.conversation_cancel_edit))
    }
}

/**
 * Výměna přílohy při úpravě: [replacement] je vybraná nová příloha (`null` = zatím žádná),
 * [onReplace] otevře výběr, [onKeep] výměnu zahodí. Jeden objekt místo tří parametrů pole.
 */
@Immutable
data class EditMediaControls(
    val replacement: MediaReplacement?,
    val onReplace: () -> Unit,
    val onKeep: () -> Unit,
)

/** Řádek v hlavičce úpravy: čím se příloha nahradí. Rod podle druhu, proto pět vět. */
@Composable
private fun MediaReplacement.replacementLabel(): String = when (this) {
    is MediaReplacement.Gif -> stringResource(Res.string.conversation_edit_new_gif)
    is MediaReplacement.File -> when (val attachment = attachment) {
        is OutgoingAttachment.Photo -> stringResource(Res.string.conversation_edit_new_photo)
        is OutgoingAttachment.Video -> stringResource(Res.string.conversation_edit_new_video)
        is OutgoingAttachment.Audio -> stringResource(
            Res.string.conversation_edit_new_audio,
            attachment.title?.let { listOfNotNull(it, attachment.performer).joinToString(" – ") }
                ?: attachment.path.substringAfterLast('/'),
        )
        is OutgoingAttachment.Document ->
            stringResource(Res.string.conversation_edit_new_file, attachment.path.substringAfterLast('/'))
    }
}
