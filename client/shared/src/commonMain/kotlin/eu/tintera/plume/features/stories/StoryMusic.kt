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
import eu.tintera.plume.core.video.rememberClipSession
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
 * - **Hraje vlastní přehrávač** ([rememberVideoPlayer] bez obrazu) řízený `ClipSession`, ne přehrávač
 *   hlasovek a hudby v aplikaci: ten má systémové ovládání a frontu a hudba příběhu do nich nepatří.
 * - **U fotky hudbu vede příběh**: fotka stojí, dokud hudba hraje, a průběh i konec dává ona
 *   ([onProgress], [onFinished]). Šest vteřin by z úseku skladby uřízlo začátek.
 * - **U videa hudba hraje s ním** ([playing] = video hraje), dokola, a nemá vlastní audio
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
    playing: Boolean,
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
    val progress by rememberUpdatedState(onProgress)
    val finish by rememberUpdatedState(onFinished)
    // Bez konce (video) dokola; s koncem (fotka) jednou — konec hudby je konec příběhu.
    val leads = onFinished != null
    val clip = rememberClipSession(player) { state -> if (state.error != null) unavailable() else finish?.invoke() }
    // Před `play`: první načtení už musí vědět, jestli hrát a jestli bez zvuku.
    LaunchedEffect(clip, playing) { clip.setPlaying(playing) }
    LaunchedEffect(clip, muted) { clip.setMuted(muted) }
    LaunchedEffect(clip, path, restart, leads) {
        clip.play(path, loop = !leads)
        clip.state.collect { progress?.invoke(it.progress) }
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
