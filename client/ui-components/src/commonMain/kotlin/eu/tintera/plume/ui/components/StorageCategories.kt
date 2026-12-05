package eu.tintera.plume.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.StorageCategory
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.folder_24dp
import eu.tintera.plume.resources.gif_box_24dp
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.mic_24dp
import eu.tintera.plume.resources.music_note_24dp
import eu.tintera.plume.resources.sticker_24dp
import eu.tintera.plume.resources.storage_category_files
import eu.tintera.plume.resources.storage_category_gifs
import eu.tintera.plume.resources.storage_category_music
import eu.tintera.plume.resources.storage_category_other
import eu.tintera.plume.resources.storage_category_photos
import eu.tintera.plume.resources.storage_category_stickers
import eu.tintera.plume.resources.storage_category_videos
import eu.tintera.plume.resources.storage_category_voice
import eu.tintera.plume.resources.videocam_24dp
import eu.tintera.plume.ui.tokens.LocalPlumeColors
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource

/** Název druhu souborů v přehledu úložiště (telefon i televize). */
val StorageCategory.label: StringResource
    get() = when (this) {
        StorageCategory.Photos -> Res.string.storage_category_photos
        StorageCategory.Videos -> Res.string.storage_category_videos
        StorageCategory.VoiceMessages -> Res.string.storage_category_voice
        StorageCategory.Music -> Res.string.storage_category_music
        StorageCategory.Files -> Res.string.storage_category_files
        StorageCategory.Gifs -> Res.string.storage_category_gifs
        StorageCategory.Stickers -> Res.string.storage_category_stickers
        StorageCategory.Other -> Res.string.storage_category_other
    }

/** Ikona druhu souborů v přehledu úložiště. */
val StorageCategory.icon: DrawableResource
    get() = when (this) {
        StorageCategory.Photos -> Res.drawable.image_24dp
        StorageCategory.Videos -> Res.drawable.videocam_24dp
        StorageCategory.VoiceMessages -> Res.drawable.mic_24dp
        StorageCategory.Music -> Res.drawable.music_note_24dp
        StorageCategory.Files -> Res.drawable.description_24dp
        StorageCategory.Gifs -> Res.drawable.gif_box_24dp
        StorageCategory.Stickers -> Res.drawable.sticker_24dp
        StorageCategory.Other -> Res.drawable.folder_24dp
    }

/**
 * Ikona v tónovaném kruhu (`secondaryContainer`) na začátku řádku přehledu — druh souborů,
 * databáze, „Ostatní chaty", na telefonu i Zařízení a přenesená data. Velikostí sedí s avatarem
 * chatu, takže se řádky druhů a chatů pod sebou srovnají.
 */
@Composable
fun CategoryIcon(icon: DrawableResource, modifier: Modifier = Modifier, size: Dp = CATEGORY_ICON_SIZE) {
    val colors = LocalPlumeColors.current
    Box(modifier.size(size).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Image(
            painterResource(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.onSecondaryContainer),
            modifier = Modifier.size(size * ICON_FRACTION),
        )
    }
}

/** Velikost kruhu: jako avatar v řádku seznamu. */
val CATEGORY_ICON_SIZE: Dp = 40.dp

/** Ikona 24 dp ve 40dp kruhu, jako `Icon` z Material uvnitř kruhu na telefonu. */
private const val ICON_FRACTION = 0.6f
