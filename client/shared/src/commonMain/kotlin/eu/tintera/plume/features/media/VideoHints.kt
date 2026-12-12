package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularWavyProgressIndicator
import eu.tintera.plume.resources.media_video_downloading_whole
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ShapeDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_up_next
import eu.tintera.plume.resources.common_cancel
import androidx.compose.foundation.layout.displayCutout
import eu.tintera.plume.core.ui.statusBarArea
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.foundation.layout.width
import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.tabularNumbers
import org.jetbrains.compose.resources.painterResource

/**
 * Jas při tahu: ikona slunce a úroveň, bílé na tmavé pilulce jako [VideoHintPill]. Úroveň je
 * tentýž indikátor jako posuvník videa ([VideoSeekTrack]: tloušťka, mezera, zakončení), jen
 * rovný — vlna tam znamená „hraje", jas se nehýbe. Dřív tu byl tenký hladký pruh z jiné rodiny.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LevelPill(icon: DrawableResource, description: String, level: () -> Float) {
    Row(
        Modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f), CircleCornerShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
        LinearWavyProgressIndicator(
            progress = level,
            color = Color.White,
            trackColor = TRACK_COLOR,
            amplitude = { 0f },
            modifier = Modifier.width(BRIGHTNESS_BAR_WIDTH),
        )
    }
}

/** Krátká hláška přes video (skok, zrychlení): bílý text na tmavé pilulce. */
@Composable
internal fun VideoHintPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
        color = Color.White,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f), CircleCornerShape)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * Pilulka pod tlačítky uprostřed videa: co se děje a jedna akce k tomu — „Pokračuje od 1:38 ·
 * Od začátku", „Další video za 5 s · Zrušit". Obě leží na témže místě, nikdy ne současně
 * (jedna na začátku přehrávání, druhá po dohrání).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoActionPill(text: String, action: String, detail: String? = null, onAction: () -> Unit) {
    Row(
        Modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f), if (detail == null) CircleCornerShape else UpNextCardShape)
            .padding(start = 16.dp, end = 4.dp, top = if (detail == null) 0.dp else 8.dp, bottom = if (detail == null) 0.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(max = UP_NEXT_TITLE_MAX_WIDTH)) {
            Text(text = text, style = MaterialTheme.typography.labelLarge.tabularNumbers(), color = Color.White)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        TextButton(
            onClick = onAction,
            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(action)
        }
    }
}

/**
 * Odpočet do dalšího videa po dohrání: „Další video za 5 s", pod tím název dalšího videa
 * ([VideoSkip.titleOf], jako karta na televizi) a Zrušit. Zrušení nechá dohrané video stát.
 */
@Composable
internal fun UpNextPill(skip: VideoSkip?) {
    val upNext = skip?.upNext ?: return
    val state by upNext.state.collectAsState()
    // Drží poslední cíl i během mizení, kdy už odpočet doběhl a `next` je pryč.
    var lastTitle by remember { mutableStateOf<String?>(null) }
    state.next?.let { lastTitle = skip.titleOf(it) }
    VideoActionPill(
        text = stringResource(Res.string.media_up_next, state.remainingSeconds),
        action = stringResource(Res.string.common_cancel),
        detail = lastTitle,
    ) { upNext.cancel() }
}

/** Nejširší text odpočtu s názvem: dlouhý název se zalomí, karta nepřeroste přes obraz. */
private val UP_NEXT_TITLE_MAX_WIDTH = 240.dp

/** Karta odpočtu s názvem má dva řádky — pilulka by byla na výšku kulatá. */
private val UpNextCardShape = ShapeDefaults.Large

/**
 * Čekání uprostřed videa do jeho rozběhnutí: neurčité kolečko, nebo průběh stahování
 * ([progress]). Když se stream nerozběhl a stahuje se celé video ([wholeFilePercent],
 * `VideoState.downloadingWhole`), řekne to pod kolečkem i s procenty — jako televize; jinak
 * by dlouhé čekání vypadalo jako zaseknuté přehrávání.
 */
@Composable
internal fun BoxScope.VideoLoadingIndicator(progress: Float?, wholeFilePercent: Int?) {
    Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f), CircleCornerShape),
            contentAlignment = Alignment.Center,
        ) {
            if (progress == null) {
                CircularWavyProgressIndicator(color = Color.White, modifier = Modifier.size(48.dp))
            } else {
                CircularWavyProgressIndicator(progress = { progress }, color = Color.White, modifier = Modifier.size(48.dp))
            }
        }
        if (wholeFilePercent != null) {
            Spacer(Modifier.height(16.dp))
            VideoHintPill(text = stringResource(Res.string.media_video_downloading_whole, wholeFilePercent))
        }
    }
}

/** Nápověda u horního okraje videa (zrychlení podržením, jas, hlasitost) — pod stavovou lištou a výřezem. */
@Composable
internal fun BoxScope.TopHint(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .windowInsetsPadding(statusBarArea().union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
            .padding(top = 24.dp),
    ) { content() }
}

/**
 * Úroveň tahem (jas, hlasitost) jako [TopHint]; [level] `null` = tah neběží. Úroveň se drží
 * i během mizení, kdy už může být vrácená.
 */
@Composable
internal fun BoxScope.LevelHint(
    visible: Boolean,
    level: Float?,
    icon: (Float) -> DrawableResource,
    description: String,
) {
    TopHint(visible = visible && level != null) {
        var lastLevel by remember { mutableFloatStateOf(0f) }
        level?.let { lastLevel = it }
        LevelPill(icon = icon(lastLevel), description = description, level = { lastLevel })
    }
}

private val CircleCornerShape = androidx.compose.foundation.shape.CircleShape

/** Šířka pruhu úrovně v [LevelPill]. */
private val BRIGHTNESS_BAR_WIDTH = 96.dp
