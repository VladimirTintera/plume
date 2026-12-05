package eu.tintera.plume.features.conversation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.localImage
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.menu_select
import eu.tintera.plume.resources.close_24dp
import androidx.compose.runtime.remember
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.MenuAction
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.resources.add_photo_alternate_24dp
import eu.tintera.plume.resources.poll_compose_add_media
import eu.tintera.plume.resources.poll_compose_remove_media
import androidx.compose.ui.text.input.TextFieldValue
import eu.tintera.plume.core.settings.ExpressionMode
import eu.tintera.plume.core.telegram.PollDraftMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.StaticMap
import eu.tintera.plume.resources.gif_box_24dp
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.link_24dp
import eu.tintera.plume.resources.location_on_24dp
import eu.tintera.plume.resources.sticker_24dp
import eu.tintera.plume.resources.poll_media_gif
import eu.tintera.plume.resources.poll_media_link
import eu.tintera.plume.resources.poll_media_photo
import eu.tintera.plume.resources.poll_media_place
import eu.tintera.plume.resources.poll_place_title
import eu.tintera.plume.resources.poll_media_sticker
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.resources.poll_link_add
import eu.tintera.plume.resources.poll_link_hint
import eu.tintera.plume.resources.poll_link_title

/**
 * Výběr přílohy k otázce nebo odpovědi pro druhy, které nevybírá systém: GIF a samolepka (tentýž
 * výběr jako v konverzaci, jen s jedinou částí — tady se nevkládají do zprávy), odkaz a místo.
 * Fotku a video vybírá systémový výběr ([PollMediaKind.PhotoOrVideo] tu nic nekreslí). Sdílí ho
 * formulář ankety a přidání odpovědi do cizí ankety.
 */
@Composable
internal fun PollMediaChooser(
    kind: PollMediaKind,
    chatId: Long,
    places: PlaceSearcher,
    onChosen: (PollDraftMedia) -> Unit,
    onDismiss: () -> Unit,
) {
    when (kind) {
        PollMediaKind.PhotoOrVideo -> Unit
        PollMediaKind.Gif, PollMediaKind.Sticker -> {
            val mode = if (kind == PollMediaKind.Gif) ExpressionMode.Gifs else ExpressionMode.Stickers
            StickerPickerSheet(
                mode = mode,
                onModeChange = {},
                stickersAvailable = true,
                draft = TextFieldValue(),
                onDraftEdit = {},
                onPick = { sticker -> onChosen(PollDraftMedia.Sticker(sticker)) },
                chatId = chatId,
                onPickGif = { gif -> onChosen(PollDraftMedia.Gif(gif.animation)) },
                onDismiss = onDismiss,
                modes = listOf(mode),
                // Samolepka se do ankety vybírá, ne posílá.
                pickLabel = Res.string.menu_select,
            )
        }
        PollMediaKind.Link -> PollLinkDialog(onConfirm = { url -> onChosen(PollDraftMedia.Link(url)) }, onDismiss = onDismiss)
        PollMediaKind.Place -> PlacePickerHost(
            searcher = places,
            title = stringResource(Res.string.poll_place_title),
            onPick = { place -> onChosen(PollDraftMedia.Location(place)) },
            onDismiss = onDismiss,
        )
    }
}

/** Druh přílohy v nabídce u pole. */
internal enum class PollMediaKind {
    PhotoOrVideo, Gif, Sticker, Link, Place;

    companion object {
        /**
         * Co otázka a vysvětlení kvízu smí (viz `PollDraftMedia.allowedForQuestion`) — samolepku
         * a odkaz ne.
         */
        val forQuestion = listOf(PhotoOrVideo, Gif, Place)
    }
}

/**
 * Příloha pole: bez ní ikona, která otevře nabídku druhů, s ní náhled s křížkem v rohu. Ťuknutí
 * na náhled přílohu odebere — jiná akce nad ním není a vybrat jinou jde po odebrání.
 */
@Composable
internal fun MediaSlot(
    media: PollDraftMedia?,
    kinds: List<PollMediaKind>,
    onChoose: (PollMediaKind) -> Unit,
    onRemove: () -> Unit,
) {
    if (media == null) {
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    painterResource(Res.drawable.add_photo_alternate_24dp),
                    contentDescription = stringResource(Res.string.poll_compose_add_media),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveMenu(
                expanded = open,
                onDismiss = { open = false },
                groups = listOf(
                    kinds.map { kind ->
                        MenuAction(label = stringResource(kind.label()), icon = kind.icon()) { onChoose(kind) }
                    },
                ),
            )
        }
        return
    }
    val removeLabel = stringResource(Res.string.poll_compose_remove_media)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(MEDIA_SLOT)
            .clip(RoundedCornerShape(MEDIA_SLOT_CORNER))
            .background(if (media is PollDraftMedia.Sticker) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = removeLabel, onClick = onRemove)
            .semantics { contentDescription = removeLabel },
    ) {
        MediaSlotPicture(media)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(16.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = MEDIA_BADGE_SCRIM)),
        ) {
            Icon(painterResource(Res.drawable.close_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }
}

/** Obsah náhledu přílohy: obrázek, kde nějaký je, jinak ikona druhu. */
@Composable
private fun MediaSlotPicture(media: PollDraftMedia) {
    val icon: @Composable (DrawableResource) -> Unit = { drawable ->
        Icon(painterResource(drawable), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
    when (media) {
        is PollDraftMedia.File -> {
            val image = when (val file = media.attachment) {
                is OutgoingAttachment.Photo -> file.path
                is OutgoingAttachment.Video -> file.thumbnail?.path
                is OutgoingAttachment.Document, is OutgoingAttachment.Audio -> null
            }
            image?.let {
                AsyncImage(model = localImage(it), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        is PollDraftMedia.Gif -> media.animation.thumbnailFileId
            ?.let { RemoteImage(fileId = it, modifier = Modifier.fillMaxSize()) }
            ?: icon(Res.drawable.gif_box_24dp)
        is PollDraftMedia.Sticker -> (media.sticker.preview.thumbnailFileId ?: media.sticker.preview.fileId)
            ?.let {
                RemoteImage(fileId = it, contentScale = ContentScale.Fit, background = Color.Transparent, modifier = Modifier.fillMaxSize())
            }
            ?: icon(Res.drawable.sticker_24dp)
        is PollDraftMedia.Link -> icon(Res.drawable.link_24dp)
        is PollDraftMedia.Location -> StaticMap(media.place.latitude, media.place.longitude, pinSize = 18.dp, modifier = Modifier.fillMaxSize())
    }
}

private fun PollMediaKind.label(): StringResource = when (this) {
    PollMediaKind.PhotoOrVideo -> Res.string.poll_media_photo
    PollMediaKind.Gif -> Res.string.poll_media_gif
    PollMediaKind.Sticker -> Res.string.poll_media_sticker
    PollMediaKind.Link -> Res.string.poll_media_link
    PollMediaKind.Place -> Res.string.poll_media_place
}

private fun PollMediaKind.icon(): DrawableResource = when (this) {
    PollMediaKind.PhotoOrVideo -> Res.drawable.image_24dp
    PollMediaKind.Gif -> Res.drawable.gif_box_24dp
    PollMediaKind.Sticker -> Res.drawable.sticker_24dp
    PollMediaKind.Link -> Res.drawable.link_24dp
    PollMediaKind.Place -> Res.drawable.location_on_24dp
}

private val MEDIA_SLOT = 40.dp
private val MEDIA_SLOT_CORNER = 8.dp
private const val MEDIA_BADGE_SCRIM = 0.55f

/**
 * Odkaz u odpovědi. Přidat jde jen adresa, kterou [pollLinkOf] uzná — bez schématu dostane
 * `https://`, jako když se odkaz píše do zprávy.
 */
@Composable
private fun PollLinkDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    UrlDialog(
        title = stringResource(Res.string.poll_link_title),
        hint = stringResource(Res.string.poll_link_hint),
        confirmLabel = stringResource(Res.string.poll_link_add),
        target = ::pollLinkOf,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
