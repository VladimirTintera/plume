package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.ui.ExpandableCaption
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.features.conversation.SpeedChip
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_mute
import eu.tintera.plume.resources.media_picture_in_picture
import eu.tintera.plume.resources.media_unmute
import eu.tintera.plume.resources.media_video_ends_at
import eu.tintera.plume.resources.picture_in_picture_alt_24dp
import eu.tintera.plume.resources.volume_off_24dp
import eu.tintera.plume.resources.volume_up_24dp
import eu.tintera.plume.video.HostCommand
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoProgress
import eu.tintera.plume.video.VideoState
import eu.tintera.plume.video.endsAtEpochSeconds
import kotlin.time.Clock
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Řádek nad posuvníkem na celé obrazovce: název videa (`videoCaption`, nejvýš dva řádky), pod
 * ním kapitola ([VideoChapterButton]) a vpravo „Konec 21:34"
 * ([VideoFeature.EndsAt][eu.tintera.plume.video.VideoFeature.EndsAt]) — totéž, co ukazuje
 * přehrávač na televizi. Bez názvu, kapitol i konce (krátké video bez popisku) se nekreslí nic.
 */
@Composable
internal fun VideoBarTitle(title: String, progress: VideoProgress, state: VideoState, dispatch: (VideoAction) -> Unit) {
    val endsAt = endsAtLabel(progress)
    if (title.isBlank() && endsAt == null && state.chapters.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            // Dlouhý popisek se ťuknutím otevře celý, jako tlačítko Popisek na televizi.
            if (title.isNotBlank()) {
                ExpandableCaption(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2)
            }
            VideoChapterButton(state, progress.chapter, dispatch)
        }
        if (endsAt != null) {
            Text(
                endsAt,
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
}

/** „Konec 21:34" z [VideoProgress.remainingMs] a hodin; `null` u krátkých videí. */
@Composable
private fun endsAtLabel(progress: VideoProgress): String? {
    val seconds = progress.endsAtEpochSeconds(Clock.System.now().toEpochMilliseconds()) ?: return null
    return stringResource(Res.string.media_video_ends_at, seconds.toInt().asTimeOfDay())
}

/**
 * Tlačítka za posuvníkem: kvalita, rychlost, obraz v obraze a zvuk — bílé na tmavém přechodu
 * karty. Každé ťuknutí drží ovládání na očích (`ShowControls`).
 */
@Composable
internal fun RowScope.VideoBarExtras(
    qualityMenu: VideoQualityMenu?,
    qualityMenuOpen: Boolean,
    onQualityMenuOpenChange: (Boolean) -> Unit,
    speed: VoiceSpeed,
    pipSupported: Boolean,
    mute: VideoMute?,
    dispatch: (VideoAction) -> Unit,
) {
    qualityMenu?.let { menu ->
        VideoQualityChip(
            menu = menu,
            expanded = qualityMenuOpen,
            onExpandedChange = { open ->
                onQualityMenuOpenChange(open)
                dispatch(VideoAction.HoldControls(open))
            },
        )
    }
    // Rychlost a zvuk za časem, jako u hlasovky; bílé na tmavém přechodu karty.
    SpeedChip(
        speed = speed,
        accent = Color.White,
        onAccent = Color.Black,
        onClick = {
            dispatch(VideoAction.CycleSpeed)
            dispatch(VideoAction.ShowControls)
        },
    )
    if (pipSupported) {
        IconButton(
            onClick = { dispatch(VideoAction.Host(HostCommand.EnterPip)) },
            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(
                painterResource(Res.drawable.picture_in_picture_alt_24dp),
                contentDescription = stringResource(Res.string.media_picture_in_picture),
            )
        }
    }
    mute?.onToggle?.let { toggle ->
        val muted = mute.muted
        IconButton(
            onClick = {
                toggle()
                dispatch(VideoAction.ShowControls)
            },
            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(
                painterResource(if (muted) Res.drawable.volume_off_24dp else Res.drawable.volume_up_24dp),
                contentDescription = stringResource(if (muted) Res.string.media_unmute else Res.string.media_mute),
            )
        }
    }
}
