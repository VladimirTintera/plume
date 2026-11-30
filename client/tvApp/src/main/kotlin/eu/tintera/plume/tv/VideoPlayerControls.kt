package eu.tintera.plume.tv

import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.chapterAt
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.keyboard_arrow_down_24dp
import eu.tintera.plume.resources.media_pause
import eu.tintera.plume.resources.media_play
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.tv_player_ends_at
import eu.tintera.plume.resources.tv_player_more
import eu.tintera.plume.ui.model.formatDuration

/**
 * Spodní pruh: popisek, tlačítko stavu, průběh a časy, vpravo hrající kvalita s šipkou nahoru
 * ([quality], `null` = video jinou kvalitu nemá). Přes video tmavý přechod kvůli čitelnosti.
 */
@Composable
fun PlayerControls(
    caption: String,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    /** Stažená část souboru jako zlomek délky ([downloadedSpan]); `null` = neví se. */
    downloaded: ClosedFloatingPointRange<Float>?,
    /** Náhled nad posuvníkem při přetáčení ([SeekPreview]); `null` = nepřetáčí se. */
    scrub: (@Composable () -> Unit)?,
    /** Řada akcí pod průběhem ([PlayerActions]); `null` = zavřená. */
    actions: (@Composable () -> Unit)?,
    /** Kapitoly videa: značky v průběhu a název té, ve které se stojí. */
    chapters: List<VideoChapter>,
    /** „Konec 21:34"; `null` = neukazuje se (krátké video). */
    endsAt: String?,
    /** Jestli se popisek do dvou řádků nevešel (tlačítko Popisek v řadě akcí). */
    onCaptionTruncated: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
            .padding(horizontal = SAFE_HORIZONTAL, vertical = SAFE_VERTICAL)
            .padding(top = 48.dp),
    ) {
        if (caption.isNotBlank()) {
            Text(
                caption,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { onCaptionTruncated(it.hasVisualOverflow) },
            )
            Spacer(Modifier.height(16.dp))
        }
        // Kapitola, ve které se stojí, a kdy video skončí — jen když je co ukázat.
        val chapterTitle = chapters.chapterAt(positionMs)?.title?.takeIf { it.isNotBlank() }
        if (chapterTitle != null || endsAt != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    chapterTitle.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (endsAt != null) {
                    Text(endsAt, style = MaterialTheme.typography.labelLarge.tabularNums(), color = Color.White.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (playing) Res.drawable.pause_24dp else Res.drawable.play_arrow_24dp),
                    contentDescription = stringResource(if (playing) Res.string.media_pause else Res.string.media_play),
                    tint = Color.Black,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(positionMs.asClock(), style = MaterialTheme.typography.labelLarge.tabularNums(), color = Color.White)
            ProgressBar(
                progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                downloaded = downloaded,
                chapterMarks = remember(chapters, durationMs) {
                    if (durationMs <= 0) emptyList() else chapters.filter { it.startMs > 0 }.map { it.startMs.toFloat() / durationMs }
                },
                scrub = scrub,
                modifier = Modifier.weight(1f),
            )
            Text(durationMs.asClock(), style = MaterialTheme.typography.labelLarge.tabularNums(), color = Color.White)
            // Že šipka dolů vysune řadu akcí, by se jinak nikdo nedozvěděl. Pilulka zůstává i při
            // otevřené řadě (jen zešedne), jinak by se průběh při otevření roztáhl.
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (actions == null) 0.15f else 0.06f))
                    .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tint = Color.White.copy(alpha = if (actions == null) 1f else 0.5f)
                Icon(painterResource(Res.drawable.keyboard_arrow_down_24dp), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Text(stringResource(Res.string.tv_player_more), style = MaterialTheme.typography.labelLarge, color = tint)
            }
        }
        if (actions != null) {
            Spacer(Modifier.height(20.dp))
            actions()
        }
    }
}

@Composable
private fun ProgressBar(
    progress: Float,
    downloaded: ClosedFloatingPointRange<Float>?,
    /** Začátky kapitol jako zlomek délky (bez první od nuly). */
    chapterMarks: List<Float>,
    scrub: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    // Náhled leží nad pruhem mimo ořez (ořezává se jen pruh sám), místo v řádku nebere.
    Box(modifier.height(6.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.3f))
                // Stažený úsek světlejší než zbytek podkladu, jako u YouTube: je vidět, kam se dá
                // skočit bez čekání. Přehraná část se kreslí přes něj.
                .drawBehind {
                    val span = downloaded ?: return@drawBehind
                    val start = span.start * size.width
                    drawRect(
                        color = Color.White.copy(alpha = DOWNLOADED_ALPHA),
                        topLeft = Offset(start, 0f),
                        size = Size(span.endInclusive * size.width - start, size.height),
                    )
                },
        ) {
            Box(Modifier.fillMaxWidth(progress).height(6.dp).background(MaterialTheme.colorScheme.primary))
            // Předěly kapitol jako mezery v pruhu (jako YouTube), přes přehranou část i podklad.
            if (chapterMarks.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) {
                    val gap = CHAPTER_GAP.toPx()
                    for (mark in chapterMarks) {
                        drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(mark * size.width - gap / 2, 0f), size = Size(gap, size.height))
                    }
                }
            }
        }
        if (scrub != null) Box(Modifier.seekPreviewAbove(progress, gap = 16.dp)) { scrub() }
    }
}

/** Kolik bílé přidá stažený úsek k podkladu pruhu (ten má 0,3). */
private const val DOWNLOADED_ALPHA = 0.35f

/**
 * Stažená část souboru jako zlomek jeho velikosti: hotový soubor celý, rozestavěný SOUVISLÝ
 * úsek od místa, odkud TDLib stahuje (`downloadOffset` + `downloadedPrefixSize`) — tedy to,
 * z čeho jde hrát hned. Po skoku za stažené místo TDLib stahuje odtamtud a úsek se ukáže tam.
 *
 * TDLib počítá bajty, ne čas, takže je to odhad: u proměnlivého datového toku nebo s indexem
 * (`moov`) na konci souboru se úsek proti času trochu posune. Na „kam skočit bez čekání"
 * stačí. Vyrovnávací paměť ExoPlayeru se nebere — drží jen pár desítek vteřin dopředu.
 */
fun downloadedSpan(state: FileState): ClosedFloatingPointRange<Float>? = when (state) {
    is FileState.Ready -> 0f..1f
    is FileState.Downloading -> state.totalSize.takeIf { it > 0 }?.let { total ->
        val start = (state.downloadOffset.toFloat() / total).coerceIn(0f, 1f)
        val end = ((state.downloadOffset + state.downloadedPrefixSize).toFloat() / total).coerceIn(start, 1f)
        start..end
    }
    else -> null
}

/** Šířka předělu kapitol v průběhu. */
private val CHAPTER_GAP = 3.dp

/** Od jaké délky se ukazuje, kdy video skončí. */
private const val ENDS_AT_MIN_DURATION_MS = 60_000L

/**
 * „Konec 21:34": kdy video dohraje při právě nastavené rychlosti; u krátkých videí (pod minutu)
 * `null` — jen by zabíralo místo.
 */
@Composable
fun endsAtLabel(positionMs: Long, durationMs: Long, speed: Float): String? {
    if (durationMs < ENDS_AT_MIN_DURATION_MS) return null
    val remainingMs = ((durationMs - positionMs).coerceAtLeast(0) / speed).toLong()
    return stringResource(Res.string.tv_player_ends_at, ((System.currentTimeMillis() + remainingMs) / 1000).toInt().asTimeOfDay())
}

/** Čas přehrávání: `m:ss`, u hodinových videí `h:mm:ss`. */
internal fun Long.asClock(): String = formatDuration((this / 1000).toInt())

internal fun TextStyle.tabularNums() = copy(fontFeatureSettings = "tnum")
