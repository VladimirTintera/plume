package eu.tintera.plume.tv

import eu.tintera.plume.video.UpNextCountdown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import eu.tintera.plume.resources.media_speed_boost
import eu.tintera.plume.resources.media_video_from_start
import eu.tintera.plume.resources.media_video_resumed
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.replay_24dp
import eu.tintera.plume.resources.tv_player_restore_hint
import eu.tintera.plume.resources.tv_up_next
import eu.tintera.plume.resources.tv_up_next_cancel
import eu.tintera.plume.resources.tv_up_next_newer
import eu.tintera.plume.resources.tv_up_next_older
import eu.tintera.plume.resources.tv_up_next_play
import eu.tintera.plume.ui.model.meaningfulFileName
import eu.tintera.plume.ui.model.QueueOrder

/**
 * Karta dalšího videa vpravo dole: náhled, popisek, odpočet (v kanálu i se směrem pořadu)
 * a „Přehrát hned" (OK) / „Zrušit" (Zpět). Jako u streamovacích služeb: tlačítka nejsou samostatný fokus, klávesy bere přehrávač.
 */
@Composable
fun UpNextCard(next: VideoRequest, countdown: UpNextCountdown<VideoRequest>, modifier: Modifier) {
    // Tiká po snímcích; sbírá se tady, ať se překresluje jen karta.
    val state by countdown.state.collectAsState()
    val thumbnail = rememberImage(next.video.thumbnailFileId, with(LocalDensity.current) { UP_NEXT_WIDTH.roundToPx() })
    Column(
        modifier
            .width(UP_NEXT_WIDTH)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.8f)),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.DarkGray)) {
            thumbnail?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Text(
                next.video.durationSeconds.asDuration(),
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        // Odpočet jako proužek přes celou šířku karty.
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(state.progress).height(3.dp).background(Color.White))
        }
        Column(Modifier.padding(16.dp)) {
            Text(
                // V kanálu říká i směr: „další" tam může být novější i starší příspěvek (`ChannelShow.kt`).
                stringResource(
                    when (next.order) {
                        QueueOrder.Newer -> Res.string.tv_up_next_newer
                        QueueOrder.Older -> Res.string.tv_up_next_older
                        null -> Res.string.tv_up_next
                    },
                    state.remainingSeconds,
                ),
                style = MaterialTheme.typography.labelLarge.tabularNums(),
                color = Color.White.copy(alpha = 0.75f),
            )
            val title = next.caption.ifBlank { meaningfulFileName(next.video.fileName).orEmpty() }
                .lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            if (title.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OkPill(Res.drawable.play_arrow_24dp, stringResource(Res.string.tv_up_next_play), horizontalPadding = 14.dp, spacing = 6.dp)
                Text(
                    stringResource(Res.string.tv_up_next_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Pilulka „Pokračuje od 12:34" s tlačítkem Od začátku, které bere OK, dokud je vidět. */
@Composable
fun ResumeHint(fromMs: Long) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(start = 24.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(Res.string.media_video_resumed, fromMs.asClock()),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        OkPill(Res.drawable.replay_24dp, stringResource(Res.string.media_video_from_start), horizontalPadding = 16.dp, spacing = 8.dp)
    }
}

/**
 * „Rychlost 2×" nahoře uprostřed, dokud je podržené OK (`VideoState.boosting`); na místě
 * „Pokračuje od…", spolu být nemůžou (s nápovědou podržení nezrychlí).
 */
@Composable
fun BoxScope.BoostHint(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(300)),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = SAFE_VERTICAL + PLAYER_HEADER_HEIGHT + 16.dp),
    ) {
        Text(
            stringResource(Res.string.media_speed_boost),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

/**
 * Bílá pilulka s ikonou: akce, kterou v překryvu přehrávače vezme OK (přehrát další, od
 * začátku). Není zaostřitelná — fokus drží přehrávač a OK se mu posílá, dokud je pilulka vidět;
 * bílá na černém je jako ovládání v prohlížeči médií na telefonu.
 */
@Composable
private fun OkPill(icon: DrawableResource, label: String, horizontalPadding: Dp, spacing: Dp) {
    Row(
        Modifier.clip(CircleShape).background(Color.White).padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.Black)
    }
}

/**
 * Obsah zmenšeného přehrávače přes video: tenký průběh dole a u zaostřeného okna nápověda, že
 * OK ho vrátí přes celou obrazovku. Nic víc — okno má být malé a nepřekážet.
 */
@Composable
fun BoxScope.MiniPlayerOverlay(focused: Boolean, progress: Float) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.3f))) {
        Box(Modifier.fillMaxWidth(progress).height(4.dp).background(MaterialTheme.colorScheme.primary))
    }
    if (focused) {
        Text(
            stringResource(Res.string.tv_player_restore_hint),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

private val UP_NEXT_WIDTH = 320.dp

/** Velikost okna zmenšeného přehrávače (16 : 9, asi třetina šířky televize). */
val MINI_WIDTH = 320.dp
val MINI_HEIGHT = 180.dp

/** Je vidět zmenšený přehrávač? Seznamy pod ním pak nechávají místo dole ([audioDockInset]). */
val LocalMiniPlayerShown = compositionLocalOf { false }

/** Kolik místa dole nechají seznamy pod zmenšeným přehrávačem (okno a mezera nad ním). */
val MINI_PLAYER_INSET = MINI_HEIGHT + 16.dp
