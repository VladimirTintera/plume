package eu.tintera.plume.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.audio.VoicePlayback
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.music_note_24dp
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.ui.model.formatDuration
import org.jetbrains.compose.resources.painterResource

/**
 * Obal skladby s tlačítkem v řádku skladby (hudba v profilu, záložka Hudba ve sdílených
 * médiích): obal, a když není, nota na ploše `primaryContainer`. Přes obal je ztmavení, aby
 * tlačítko bylo vidět i na světlém obrázku; při načítání vlnité kolečko, při hraní pauza.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TrackCover(audio: MessageMedia.Audio, playback: VoicePlayback?) {
    val playing = playback?.playing == true
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(TRACK_COVER_SIZE)
            .clip(RoundedCornerShape(TRACK_COVER_CORNER))
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        audio.coverFileId?.let { cover ->
            RemoteImage(fileId = cover, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = COVER_SCRIM_ALPHA)))
        }
        when {
            playback?.loading == true && !playing -> CircularWavyProgressIndicator(Modifier.size(24.dp))
            else -> Icon(
                painterResource(
                    when {
                        playing -> Res.drawable.pause_24dp
                        playback != null || audio.coverFileId != null -> Res.drawable.play_arrow_24dp
                        else -> Res.drawable.music_note_24dp
                    },
                ),
                contentDescription = null,
                tint = if (audio.coverFileId != null) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * Čas skladby v řádku: při přehrávání pozice / délka, jinak délka. Délku server znát nemusí
 * (Bot API ji u souboru bez metadat pošle jako nulu) — pak `null`.
 */
internal fun trackTime(audio: MessageMedia.Audio, playback: VoicePlayback?): String? = when {
    playback != null && playback.durationMs > 0 ->
        "${formatDuration((playback.positionMs / 1000).toInt())} / ${formatDuration((playback.durationMs / 1000).toInt())}"
    audio.durationSeconds > 0 -> formatDuration(audio.durationSeconds)
    else -> null
}

private val TRACK_COVER_SIZE = 44.dp
private val TRACK_COVER_CORNER = 8.dp
private const val COVER_SCRIM_ALPHA = 0.35f
