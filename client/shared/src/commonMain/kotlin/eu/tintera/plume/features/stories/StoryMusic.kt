package eu.tintera.plume.features.stories

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.video.rememberVideoPlayer
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.music_note_24dp
import eu.tintera.plume.resources.story_music
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Hudba příběhu (`Story.music`, TDLib 1.8.70): úsek skladby do 60 s, který hraje spolu s příběhem.
 *
 * - **Hraje vlastní přehrávač** ([rememberVideoPlayer] bez obrazu), ne přehrávač hlasovek a hudby
 *   v aplikaci: ten má systémové ovládání a frontu a hudba příběhu do nich nepatří.
 * - **U fotky hudbu vede příběh**: fotka stojí, dokud hudba hraje, a průběh i konec dává ona
 *   ([onProgress], [onFinished]). Šest vteřin by z úseku skladby uřízlo začátek.
 * - **U videa hudba hraje s ním** ([shouldPlay] = video hraje), dokola, a nemá vlastní audio
 *   focus ([audioFocus] `false`) — druhá žádost o focus by video pozastavila.
 * - **Ztlumení příběhu ztlumí i hudbu** ([muted]); tlačítko zvuku v hlavičce je proto i u fotky
 *   s hudbou.
 * - **Kde přehrávač nehraje** (desktop) nebo soubor nejde stáhnout, ozve se [onUnavailable]:
 *   fotka pak jede svých šest vteřin, jinak by příběh stál navždy.
 */
@Composable
internal fun StoryMusic(
    music: MessageMedia.Audio,
    restart: Int,
    muted: Boolean,
    audioFocus: Boolean,
    shouldPlay: () -> Boolean,
    onProgress: ((Float) -> Unit)? = null,
    onFinished: (() -> Unit)? = null,
    onUnavailable: () -> Unit = {},
) {
    val file = rememberFileState(music.fileId)
    val unavailable by rememberUpdatedState(onUnavailable)
    if (file is FileState.Failed) {
        LaunchedEffect(music.fileId) { unavailable() }
        return
    }
    val path = (file as? FileState.Ready)?.path ?: return
    val player = rememberVideoPlayer(audioFocus = audioFocus)
    val currentMuted by rememberUpdatedState(muted)
    val play by rememberUpdatedState(shouldPlay)
    val progress by rememberUpdatedState(onProgress)
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(player, muted) { player.setMuted(muted) }
    LaunchedEffect(player, path, restart) {
        // Bez konce (video) dokola; s koncem (fotka) jednou — konec hudby je konec příběhu.
        player.load(path, loop = finish == null, muted = currentMuted)
        while (true) {
            withFrameMillis { }
            if (player.isFailed) {
                unavailable()
                break
            }
            val shouldPlayNow = play()
            if (!shouldPlayNow && player.isPlaying) player.pause()
            if (shouldPlayNow && !player.isPlaying && !player.isEnded) player.play()
            val duration = player.durationMs
            if (duration > 0) progress?.invoke((player.positionMs.toFloat() / duration).coerceIn(0f, 1f))
            if (player.isEnded) {
                finish?.invoke()
                break
            }
        }
    }
}

/**
 * Štítek pod jménem autora: co v příběhu hraje („♪ Interpret — Skladba"). Bez něj by hudba
 * u fotky přišla odnikud a nebylo by poznat, že ji tlačítko zvuku ztlumí.
 */
@Composable
internal fun StoryMusicLabel(music: MessageMedia.Audio, color: Color, modifier: Modifier = Modifier) {
    val title = music.title.orEmpty().ifBlank { null }
    val text = listOfNotNull(music.performer, title).joinToString(" — ").ifBlank { stringResource(Res.string.story_music) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(painterResource(Res.drawable.music_note_24dp), contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
