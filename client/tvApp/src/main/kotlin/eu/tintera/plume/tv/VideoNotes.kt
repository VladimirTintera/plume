package eu.tintera.plume.tv

import eu.tintera.plume.ui.components.messageTimeLabel
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import eu.tintera.plume.ui.model.origins
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_play_video_note
import eu.tintera.plume.resources.play_arrow_24dp
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import androidx.compose.runtime.rememberCoroutineScope
import eu.tintera.plume.video.ClipSession
import eu.tintera.plume.video.ExoVideoEngine

private val logger = Logger.withTag("TvVideoNote")

/**
 * Které kolečko (video zpráva) právě hraje — v celé aplikaci nejvýš jedno, jako hlasovka.
 * Přehrávač sám žije v bublině ([VideoNoteBubble]): kolečko hraje na místě, kde je, a když
 * bublina odjede ze seznamu nebo se odejde z chatu, přehrávání skončí s ní.
 */
@Stable
class VideoNotePlayback {
    /** Chat a zpráva hrajícího kolečka; `null` = nehraje nic. */
    var playing by mutableStateOf<Pair<Long, Long>?>(null)

    /** OK na kolečku: pustí ho, na hrajícím zastaví. */
    fun toggle(chatId: Long, messageId: Long) {
        playing = if (playing == chatId to messageId) null else chatId to messageId
    }
}

val LocalVideoNotes = staticCompositionLocalOf<VideoNotePlayback?> { null }

/**
 * Kolečko v konverzaci: kulatý náhled bez bubliny, délka a čas dole. Hrající ukazuje video
 * přímo v kruhu (se zvukem) a kolem něj prstenec průběhu. Fokus nese obrys kruhu.
 *
 * Obraz jde do `TextureView`, ne `SurfaceView` (to dělá `PlayerView`): `SurfaceView` je
 * samostatná vrstva okna a oříznutí do kruhu by nerespektoval.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoNoteBubble(
    message: ChatMessage,
    note: MessageMedia.VideoNote,
    sender: String?,
    focused: Boolean,
    /** Citovaná zpráva nad kruhem (kolečko jako odpověď); `null` = žádná. */
    quote: ChatMessage? = null,
    chatTitle: String = "",
    /** Citace a značky původu nad kruhem; detail příspěvku kanálu je má ve vlastní hlavičce. */
    header: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val playback = LocalVideoNotes.current
    val playingIn = playback?.playing?.takeIf { it.second == message.id }
    var progress by remember { mutableFloatStateOf(0f) }
    var positionSeconds by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var rendering by remember { mutableStateOf(false) }
    Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
        if (sender != null) {
            Text(sender, style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp))
        }
        if (header) NoteHeader(message, quote, chatTitle)
        val ring = colors.primary
        Box(
            Modifier
                .size(NOTE_SIZE)
                // Prstenec průběhu kolem kruhu; fokus má vlastní prstenec vně (focusRing).
                .drawWithContent {
                    drawContent()
                    if (playingIn != null) {
                        val stroke = 6.dp.toPx()
                        drawArc(
                            color = ring,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke),
                        )
                    }
                }
                .focusRing(focused, CircleShape)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val px = with(LocalDensity.current) { NOTE_SIZE.roundToPx() }
            val thumbnail = rememberImage(note.thumbnailFileId, px)
            Box(Modifier.fillMaxSize().background(colors.surfaceVariant))
            if (playingIn != null) {
                VideoNoteSurface(
                    chatId = playingIn.first,
                    message = message,
                    note = note,
                    onLoading = { loading = it },
                    onRendering = { rendering = it },
                    onProgress = { fraction, seconds ->
                        progress = fraction
                        positionSeconds = seconds
                    },
                    onEnded = { if (playback.playing == playingIn) playback.playing = null },
                )
            }
            // Náhled zůstává nad obrazem, dokud nepřijde první snímek — jinak by kruh probliknul
            // prázdnou plochou.
            if (thumbnail != null && !(playingIn != null && rendering)) {
                Image(thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            when {
                playingIn != null && loading -> LoadingIndicator(color = Color.White, modifier = Modifier.size(64.dp))
                playingIn == null -> Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(Res.drawable.play_arrow_24dp),
                        contentDescription = stringResource(Res.string.conversation_play_video_note),
                        tint = Color.White,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            // Délka (hrající: uběhlý čas) dole uprostřed, čas odeslání pod kruhem.
            val seconds = if (playingIn != null) positionSeconds ?: 0 else note.durationSeconds
            Text(
                seconds.asDuration(),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(messageTimeLabel(message), style = MaterialTheme.typography.labelSmall.tabular(), color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
        message.reactions.takeIf { it.isNotEmpty() }?.let {
            Spacer(Modifier.height(6.dp))
            ReactionChips(it)
        }
    }
}

/**
 * Citace a „Přeposláno od …" nad kolečkem. Kolečko do bubliny nejde, takže stojí nad kruhem na
 * ploše; dřív je kolečko ztratilo, přestože právě kvůli nim telefon dělá z kolečka kartu.
 */
@Composable
private fun NoteHeader(message: ChatMessage, quote: ChatMessage?, chatTitle: String) {
    if (quote != null) {
        QuoteCard(quote, chatTitle, Modifier.width(NOTE_SIZE).padding(bottom = 8.dp))
    }
    val origins = message.origins()
    if (origins.isNotEmpty()) {
        OriginLabels(origins, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.widthIn(max = NOTE_SIZE).padding(start = 16.dp, end = 16.dp, bottom = 6.dp))
    }
}

/**
 * Přehrávač hrajícího kolečka. Soubor se stáhne celý (kolečko má jednotky MB a nejvýš minutu),
 * pak hraje. Engine je `ExoVideoEngine` (fokus zvuku jako u videa: hlasovka nebo hudba se
 * pozastaví a po kolečku rozehraje), průběh, konec i chybu počítá [ClipSession] z `:client:video`
 * — tatáž jako u kolečka na telefonu. Příchozí nezhlédnuté kolečko se po spuštění nahlásí jako
 * zhlédnuté.
 */
@Composable
private fun VideoNoteSurface(
    chatId: Long,
    message: ChatMessage,
    note: MessageMedia.VideoNote,
    onLoading: (Boolean) -> Unit,
    onRendering: (Boolean) -> Unit,
    onProgress: (Float, Int) -> Unit,
    onEnded: () -> Unit,
) {
    val context = LocalContext.current
    val files = koinInject<FileRepository>()
    val conversations = koinInject<ConversationRepository>()
    val scope = rememberCoroutineScope()
    val engine = remember { ExoVideoEngine(context) }
    val clip = remember(engine) {
        ClipSession(engine, scope, knownDurationMs = note.durationSeconds * 1000L) { finished ->
            finished.error?.let { logger.w(it) { "Kolečko ${message.id} na televizi nejde přehrát." } }
            onEnded()
        }
    }
    DisposableEffect(engine) {
        onDispose {
            clip.close()
            engine.release()
            onRendering(false)
            onLoading(false)
            onProgress(0f, 0)
        }
    }
    LaunchedEffect(clip) {
        onLoading(true)
        val ready = files.file(note.fileId).first { it is FileState.Ready || it is FileState.Failed }
        onLoading(false)
        val path = (ready as? FileState.Ready)?.path ?: run {
            logger.w { "Kolečko ${message.id} se na televizi nestáhlo." }
            onEnded()
            return@LaunchedEffect
        }
        clip.play(path)
        if (!message.isOutgoing && !note.isViewed) {
            conversations.openContent(chatId, message.id)
                .onFailure { logger.w(it) { "Zhlédnutí kolečka ${message.id} se nenahlásilo." } }
        }
        clip.state.collect { state ->
            onRendering(state.started)
            onProgress(state.progress, (state.positionMs / 1000).toInt())
        }
    }
    AndroidView(
        factory = { TextureView(it) },
        update = { engine.player.setVideoTextureView(it) },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Průměr kolečka na televizi — jako fotka v bublině, ať se dá dívat z gauče. */
private val NOTE_SIZE = 300.dp

