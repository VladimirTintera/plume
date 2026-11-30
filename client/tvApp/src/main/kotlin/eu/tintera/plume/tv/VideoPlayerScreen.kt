package eu.tintera.plume.tv

import androidx.media3.common.util.UnstableApi
import eu.tintera.plume.ui.model.formatDuration
import androidx.annotation.OptIn
import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import android.view.ViewGroup
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.PartialFileDataSource
import eu.tintera.plume.core.video.StreamingSource
import eu.tintera.plume.core.video.VideoQualityChoice
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.core.video.streamOriginalVideo
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.connection_connecting
import eu.tintera.plume.resources.error_24dp
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.keyboard_arrow_down_24dp
import eu.tintera.plume.resources.media_show_in_chat
import eu.tintera.plume.resources.skip_next_24dp
import eu.tintera.plume.resources.skip_previous_24dp
import eu.tintera.plume.resources.tune_24dp
import eu.tintera.plume.resources.picture_in_picture_alt_24dp
import eu.tintera.plume.resources.tv_player_minimize
import eu.tintera.plume.resources.tv_player_restore_hint
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.format_list_bulleted_24dp
import eu.tintera.plume.resources.tv_player_caption
import eu.tintera.plume.resources.tv_player_chapters
import eu.tintera.plume.resources.tv_player_ends_at
import eu.tintera.plume.resources.tv_time_chapter
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.tv_player_more
import eu.tintera.plume.resources.tv_player_next
import eu.tintera.plume.resources.tv_player_previous
import eu.tintera.plume.resources.tv_player_quality
import eu.tintera.plume.resources.tv_player_speed
import eu.tintera.plume.resources.media_pause
import eu.tintera.plume.resources.media_play
import eu.tintera.plume.resources.media_video_from_start
import eu.tintera.plume.resources.media_video_playback_failed
import eu.tintera.plume.resources.media_video_resumed
import eu.tintera.plume.resources.pause_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.replay_24dp
import eu.tintera.plume.resources.tv_seek_confirm_hint
import eu.tintera.plume.resources.tv_up_next
import eu.tintera.plume.resources.tv_video_downloading_whole
import eu.tintera.plume.resources.tv_up_next_cancel
import eu.tintera.plume.resources.tv_up_next_play
import java.io.File
import eu.tintera.plume.core.di.APP_SCOPE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import org.koin.core.qualifier.named
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private val logger = Logger.withTag("TvVideo")

/** Krok skoku šipkou vlevo / vpravo a tlačítky přetáčení na ovladači. */
private const val SEEK_STEP_MS = 10_000L

/**
 * Za jak dlouho po posledním stisku šipky nepotvrzený cíl přetáčení zmizí. Tiše se ZRUŠÍ, ne
 * potvrdí: šipka zmáčknutá omylem nesmí sama přesunout místo, kde se člověk díval.
 */
private const val SCRUB_IDLE_CANCEL_MS = 8_000L

/** Po kolika opakováních podržené šipky se přetáčí rychleji, a o kolik. */
private const val FAST_SCRUB_AFTER = 8
private const val FAST_SCRUB_STEP_MS = 30_000L

/** Jak dlouho zůstane ovládání vidět, když video hraje a nikdo nesahá na ovladač. */
private const val CONTROLS_TIMEOUT_MS = 4_000L

/** Odpočet do dalšího videa z fronty (kanál jako pořad). */
private const val UP_NEXT_MS = 6_000L
private val UP_NEXT_WIDTH = 320.dp

/** Jak dlouho je po rozběhnutí z pamatované pozice vidět „Pokračuje od…" (jako na telefonu). */
private const val RESUME_HINT_MS = 6_000L

/** Pozice se za hraní zapisuje každých 10 s (40 tiknutí po 250 ms), jako na telefonu. */
private const val SAVE_EVERY_TICKS = 40

/**
 * Video přes celou obrazovku. Hraje už během stahování: nad rozestavěným souborem TDLib čte
 * [PartialFileDataSource] z `:client:core` (tentýž, který používá telefon) a když přehrávač
 * chce data mimo stažený úsek (`moov` na konci souboru, skok), přesune tam stahování.
 *
 * Ovládání ovladačem: OK / Přehrát-Pozastavit přepíná, šipky vlevo a vpravo posouvají cíl
 * přetáčení po 10 s (OK na něj skočí, Zpět ho zruší), tlačítka přetáčení na ovladači skáčou
 * o 10 s hned, Zpět zavře. Ovládací prvky se po čtyřech vteřinách přehrávání schovají a vrátí se s každým
 * stiskem. `MediaSession` dává přehrávač systému — tlačítka médií na ovladači a karta
 * „Právě hraje" na Google TV fungují i bez fokusu v aplikaci.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    request: VideoRequest,
    /** Ruční volba kvality; drží ji navigace, ať platí i pro další videa z fronty. */
    qualityChoice: VideoQualityChoice,
    onQualityChoice: (VideoQualityChoice) -> Unit,
    /** Rychlost přehrávání; drží ji navigace jako kvalitu. */
    speed: Float,
    onSpeed: (Float) -> Unit,
    onNext: (VideoRequest) -> Unit,
    /** Předchozí video z fronty, které už hrálo; `null` = žádné (Předchozí vrátí na začátek). */
    onPrevious: (() -> Unit)?,
    /** Zavře přehrávač a otevře chat na zprávě s tímhle videem. */
    onShowInChat: (VideoRequest) -> Unit,
    /**
     * Přehrávač zmenšený do rohu: video hraje v malém okně, aplikace pod ním se dá procházet
     * a fokus na okno vede šipkou (OK ho vrátí přes celou obrazovku, [onRestore]).
     */
    /** Fokus přehrávače; drží ho navigace, aby na zmenšené okno uměla poslat šipku doprava. */
    focus: FocusRequester,
    minimized: Boolean,
    onMinimize: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    val video = request.video
    // Popisek zprávy, a když není, název souboru — jen když o videu něco říká (`meaningfulFileName`).
    val caption = request.caption.ifBlank { meaningfulFileName(video.fileName).orEmpty() }
    // Odkud video je (chat, odesílatel, den) pro hlavičku vlevo nahoře.
    val origin = rememberVideoOrigin(request.chatId, request.messageId, video.durationSeconds * 1000L)
    // Kapitoly z časů v popisku (značky v průběhu, název v náhledu přetáčení, akce Kapitoly).
    val chapters = origin?.chapters.orEmpty()
    val context = LocalContext.current
    val files = koinInject<FileRepository>()
    val positions = koinInject<TvVideoPositions>()
    val accountId by koinInject<ChatRepository>().savedMessagesChatId.collectAsState()
    // Odkud začít: pamatovaná pozice (i z telefonu, viz TvPositionSync), jinak čas, od kterého
    // video poslal odesílatel. Čte se jednou — během sledování se pozice přepisuje.
    val remembered = remember { video.fileKey?.let(positions::of)?.positionMs }
    val startMs = remember { remembered ?: (video.startSeconds * 1000L) }
    val scope = rememberCoroutineScope()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    // Zmenšený přehrávač Zpět nebere: patří aplikaci pod ním (zavře ho navigace, až Zpět nic
    // jiného nechce).
    BackHandler(enabled = !minimized, onBack = onClose)
    // Kterou kvalitu hrát (automatika podle sítě, nebo ruční volba); `null`, dokud se neví.
    val quality = rememberPlayedQuality(video, qualityChoice)
    val chosen = quality?.playing
    val chosenId = chosen?.fileId
    var choosingQuality by remember { mutableStateOf(false) }
    var choosingChapter by remember { mutableStateOf(false) }
    var showingCaption by remember { mutableStateOf(false) }
    // Popisek se do dvou řádků v liště nevešel: v řadě akcí je tlačítko Popisek s celým textem.
    var captionTruncated by remember { mutableStateOf(false) }
    // Otevřený dialog (vlastní okno): fokus si po zavření vrací sám, ovládání zůstává vidět.
    val dialogOpen = choosingQuality || choosingChapter || showingCaption
    // Zavřené video (i opuštěná kvalita) se přestane stahovat: odběr `files.file` stahování
    // spustil a sám ho nezruší. Televize mívají kolem 8 GB, a náhled pár vteřin dlouhého videa
    // z kanálu by jinak stáhl celé. V aplikačním scope: scope kompozice je při zavření už zrušený.
    DisposableEffect(chosenId) {
        onDispose {
            val id = chosenId ?: return@onDispose
            appScope.launch {
                if (files.observe(id).first() is FileState.Downloading) files.cancelDownload(id)
            }
        }
    }

    val player = remember {
        ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(SEEK_STEP_MS)
            .setSeekForwardIncrementMs(SEEK_STEP_MS)
            .build()
            .apply {
                // Fokus zvuku řeší ExoPlayer: hudba z jiné aplikace se ztiší, hovor video zastaví.
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                    /* handleAudioFocus = */ true,
                )
                playWhenReady = true
            }
    }
    DisposableEffect(player) {
        val session = MediaSession.Builder(context, player).setId("plume-tv-video").build()
        onDispose {
            session.release()
            player.release()
        }
    }

    // Stav souboru čte vlákno přehrávače, proto `MutableStateFlow`, ne Compose stav. Pro každou
    // kvalitu nový: se sdíleným by zdroj nové kvality na okamžik viděl stav STARÉHO souboru
    // (jeho cestu a velikost) — past, na kterou narazil telefon (`produceState` bez klíče).
    val fileState = remember(chosenId) { MutableStateFlow<FileState>(FileState.Pending) }
    LaunchedEffect(chosenId) {
        val id = chosenId ?: return@LaunchedEffect
        files.file(id).collect { fileState.value = it }
    }
    var failed by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    // Výměna kvality za běhu: od přepnutí do rozběhnutí nové se točí čekání.
    var switching by remember { mutableStateOf(false) }
    // Hraje se z rozestavěného souboru (stream)? Selže-li stream dřív, než video poprvé hrálo,
    // čeká se na celý soubor ([streamFailedFor] = soubor, u kterého se už nestreamuje).
    var streamingLoaded by remember { mutableStateOf(false) }
    var streamFailedFor by remember { mutableStateOf<Int?>(null) }
    var streamFailedAtMs by remember { mutableStateOf<Long?>(null) }
    val currentChosenId by rememberUpdatedState(chosenId)
    LaunchedEffect(chosenId, streamFailedFor) {
        val playedQuality = chosen ?: return@LaunchedEffect
        val fileId = playedQuality.fileId
        val waitForFile = streamFailedFor == fileId
        logger.i {
            "Video ${video.fileId}: hraje ${playedQuality.lines}p ${playedQuality.codec ?: "původní"} (soubor $fileId, " +
                "kvalit ${quality?.options?.size}, volba ${quality?.choice})"
        }
        // První kvalita začíná od pamatované pozice, další (ruční volba, změna sítě) tam, kde
        // předchozí zrovna byla; hrálo-li video, hraje dál (`playWhenReady` se nemění).
        // Po neúspěšném streamu tam, kde stream skončil.
        val resumeAt = when {
            waitForFile -> streamFailedAtMs ?: startMs
            loaded -> player.currentPosition
            else -> startMs
        }
        if (loaded) switching = true
        // Přepočítaná kvalita je fragmentované MP4, to ExoPlayer streamuje vždycky.
        val canStream = !waitForFile && (!playedQuality.isOriginal || streamOriginalVideo(video.supportsStreaming, video.mimeType))
        val first = fileState.first { state ->
            state is FileState.Ready || state is FileState.Failed ||
                (canStream && state is FileState.Downloading && state.path != null && state.totalSize > 0)
        }
        when (first) {
            is FileState.Ready -> player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(first.path))))
            is FileState.Downloading -> {
                val source = StreamingSource(
                    // Hotový soubor TDLib přesune z `temp/`; zdroj si cestu čte při každém otevření.
                    path = { fileState.value.currentPath() ?: first.path.orEmpty() },
                    totalSize = first.totalSize,
                    downloaded = {
                        when (val state = fileState.value) {
                            is FileState.Downloading -> state.downloaded
                            is FileState.Ready -> 0L until Long.MAX_VALUE
                            else -> LongRange.EMPTY
                        }
                    },
                    requestFrom = { offset -> scope.launch { files.downloadFrom(fileId, offset) } },
                )
                val factory = DataSource.Factory { PartialFileDataSource(source) }
                player.setMediaSource(
                    ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.parse("tdlib://${first.path}"))),
                )
            }
            else -> {
                failed = true
                return@LaunchedEffect
            }
        }
        streamingLoaded = first is FileState.Downloading
        if (resumeAt > 0) player.seekTo(resumeAt)
        player.prepare()
        loaded = true
    }

    LaunchedEffect(player, speed) { player.setPlaybackSpeed(speed) }

    // Stav přehrávače pro ovládání; pozice se čte tiknutím, ExoPlayer ji neohlašuje.
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(video.durationSeconds * 1000L) }
    // Přetáčení šipkami: kam se míří (`null` = nepřetáčí se). Šipka jen posouvá cíl, skočí se
    // až na OK, Zpět přetáčení zruší (jako Netflix). Dřív se skočilo samo 0,7 s po posledním
    // stisku a šipku zmáčknutou omylem nešlo vzít zpátky. Video mezitím hraje dál a náhled
    // snímku ze storyboardu ukazuje, kam se dojde. Bez stisku cíl po chvíli zmizí.
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var scrubPressedAt by remember { mutableLongStateOf(0L) }
    val storyboard = rememberTvStoryboard(video.storyboard)
    LaunchedEffect(scrubPressedAt) {
        if (scrubMs == null) return@LaunchedEffect
        delay(SCRUB_IDLE_CANCEL_MS)
        scrubMs = null
    }
    // Předchozí: po pár vteřinách přehrávání zpátky na začátek videa, jinak předchozí video
    // z fronty (je-li), jako u hudebních přehrávačů.
    val previous = {
        scrubMs = null
        if (onPrevious != null && player.currentPosition < RESTART_INSTEAD_OF_PREVIOUS_MS) onPrevious() else player.seekTo(0)
    }
    val commitScrub = {
        scrubMs?.let { target ->
            player.seekTo(target)
            positionMs = target
        }
        scrubMs = null
    }

    // Další video z fronty, na které běží odpočet po dohrání; `null` = žádný odpočet.
    var upNext by remember { mutableStateOf<VideoRequest?>(null) }
    LaunchedEffect(upNext) {
        val next = upNext ?: return@LaunchedEffect
        delay(UP_NEXT_MS)
        onNext(next)
    }
    // Zpět během odpočtu ho jen zruší (video zůstane na konci); složeno po Zpět přehrávače, má přednost.
    BackHandler(enabled = upNext != null && !minimized) { upNext = null }
    // Zpět během přetáčení zruší cíl, video hraje dál od místa, kde bylo; zavře až další Zpět.
    BackHandler(enabled = scrubMs != null) { scrubMs = null }
    // Řada akcí pod průběhem (šipka dolů): Předchozí, Další, Rychlost, Kvalita, Ukázat v chatu.
    // Je to jediné místo, kde má přehrávač tlačítka jako cíle fokusu; jinak bere klávesy celý.
    var actionsOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = actionsOpen) { actionsOpen = false }
    // Pozice se zapisuje jen u videa, které opravdu hrálo: otevření a zavření bez puštění by
    // zapsalo začátek, a tím pamatovanou pozici (třeba z telefonu) smazalo.
    var hasPlayed by remember { mutableStateOf(false) }
    val save = { at: Long ->
        val key = video.fileKey
        if (hasPlayed && key != null) {
            val source = accountId?.let { VideoSource(it, request.chatId, request.messageId) }
            positions.record(key, at, durationMs, source)
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) hasPlayed = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
                if (state == Player.STATE_READY) switching = false
                player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { durationMs = it }
                // Dohrané se zapomene (příště od začátku), jako na telefonu.
                if (state == Player.STATE_ENDED) {
                    save(durationMs)
                    actionsOpen = false
                    // Kanál jako pořad: po dohrání odpočet do dalšího videa z fronty — ne ale
                    // uprostřed přetáčení, to by OK místo skoku na cíl pustilo další video.
                    if (scrubMs == null) upNext = request.next()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                /*
                 * Stream se nerozběhl: místo chyby počkat na celý soubor a pustit ho od místa, kde
                 * stream skončil (jako telefon, `VideoPage`). Týká se hlavně MP4 bez příznaku
                 * streamování, které se streamuje taky (`streamOriginalVideo`). Jednou na soubor —
                 * selže-li i hotový, je to chyba. Chyba po rozběhnutí zůstává chybou: bývá to
                 * výpadek sítě a čekání na celé video by trvalo.
                 */
                val id = currentChosenId
                if (streamingLoaded && !hasPlayed && id != null && streamFailedFor != id) {
                    logger.w(error) { "Video ${video.fileId} (soubor $id): stream se nerozběhl, čeká se na celý soubor." }
                    streamFailedAtMs = player.currentPosition.takeIf { it > 0 }
                    streamingLoaded = false
                    loaded = false
                    switching = false
                    streamFailedFor = id
                    return
                }
                logger.w(error) { "Video ${video.fileId} (soubor $id) na televizi nejde přehrát." }
                failed = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        var ticks = 0
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            // Každých 10 s hraní: proces může zabít systém, nebo televize usne.
            if (playing && ++ticks % SAVE_EVERY_TICKS == 0) save(positionMs)
            delay(250)
        }
    }
    // Zavření přehrávače a odchod aplikace do pozadí (tlačítko Domů). Pozice z posledního
    // tiknutí: při odchodu z kompozice může být přehrávač už uvolněný.
    val latestPosition by rememberUpdatedState(positionMs)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) save(latestPosition) }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            save(latestPosition)
        }
    }

    // „Pokračuje od 12:34" a Od začátku na OK, dokud je nápis vidět (jako „Přeskočit úvod"
    // u streamovacích služeb). Odpočet běží od rozběhnutí, ne od otevření.
    var resumeHint by remember { mutableStateOf(remembered != null) }
    LaunchedEffect(hasPlayed) {
        if (hasPlayed && resumeHint) {
            delay(RESUME_HINT_MS)
            resumeHint = false
        }
    }

    // Ovládání: vidět při pauze, čekání a chvíli po každém stisku.
    var lastInteraction by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    // Během přetáčení zůstává vidět i s náhledem, dokud se cíl nepotvrdí nebo nezruší.
    val scrubbing = scrubMs != null
    LaunchedEffect(playing, lastInteraction, scrubbing, actionsOpen) {
        controlsVisible = true
        if (playing && !scrubbing && !actionsOpen) {
            delay(CONTROLS_TIMEOUT_MS)
            controlsVisible = false
        }
    }

    // Zmenšení do rohu (tlačítko v řadě akcí): zavře, co je v přehrávači otevřené.
    val minimize = {
        actionsOpen = false
        scrubMs = null
        resumeHint = false
        onMinimize()
    }
    // Fokus si přehrávač bere přes celou obrazovku (i po návratu z rohu); zmenšený ne — další
    // video z fronty v rohu by jinak fokus vzalo seznamu, ve kterém se zrovna listuje.
    /*
     * Klávesy bere jen zaostřený box přehrávače. Na Shieldu se stalo, že video hrálo dál, ale
     * na ovladač nereagovalo vůbec — ani lištu ovládání neukázalo, takže stisk do přehrávače
     * nedošel: fokus utekl jinam, nejspíš do obrazovky POD přehrávačem (konverzace nebo feed
     * zůstávají v kompozici a fokus brát smějí). Kudy přesně, se ověřit nepodařilo, proto
     * dvojí pojistka: skupina fokusu fokus ven nepustí (`onExit` zruší i výslovné
     * `requestFocus` jinam, ověřeno ve zdrojích Compose 1.12, `performCustomClearFocus`)
     * a kdyby přesto odešel, přehrávač si ho vezme zpátky a nahlásí to (Crashlytics).
     */
    var focused by remember { mutableStateOf(false) }
    var everFocused by remember { mutableStateOf(false) }
    // Otevřená řada akcí: fokus na první tlačítko (až je složené); zavřená: zpátky na box.
    val firstAction = remember { FocusRequester() }
    LaunchedEffect(actionsOpen) {
        if (actionsOpen) {
            withFrameNanos { }
            runCatching { firstAction.requestFocus() }
        } else if (everFocused && !minimized) {
            runCatching { focus.requestFocus() }
        }
    }
    var focusLossReported by remember { mutableStateOf(false) }
    LaunchedEffect(focused, dialogOpen, minimized) {
        if (focused) {
            everFocused = true
            return@LaunchedEffect
        }
        // Výběr kvality, kapitoly a popisek jsou dialogy (vlastní okno), fokus si po zavření vrací samy.
        // Zmenšený přehrávač fokus pouští: aplikace pod ním se dá procházet.
        if (dialogOpen || minimized) return@LaunchedEffect
        if (everFocused && !focusLossReported) {
            focusLossReported = true
            logger.e(IllegalStateException("Přehrávač na televizi ztratil fokus")) {
                "Video ${video.fileId}: přehrávač ztratil fokus (hraje=$playing, ovládání=$controlsVisible), beru ho zpátky."
            }
        }
        /*
         * Fokus se bere, dokud ho přehrávač nemá — i když ho ještě NIKDY neměl. Dřív si nová
         * instance (další video z fronty) řekla jednou a pojistka se zapínala až po prvním
         * fokusu: když ta jediná žádost nevyšla, fokus neměl nikdo, klávesy nešly nikam a pomohl
         * až Zpět, který fokus dal prvnímu zaostřitelnému prvku (Shield, kanál jako pořad).
         * Napřed několik pokusů po snímcích (box starého videa právě mizí), pak každou půlvteřinu.
         */
        var attempt = 0
        while (true) {
            if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            attempt++
            if (attempt == INITIAL_FOCUS_ATTEMPTS && !everFocused) {
                logger.e(IllegalStateException("Nový přehrávač na televizi nedostal fokus")) {
                    "Video ${video.fileId}: přehrávač nedostal fokus ani po $attempt pokusech, zkouším dál."
                }
            }
            if (attempt < INITIAL_FOCUS_ATTEMPTS) withFrameNanos { } else delay(FOCUS_RETRY_MS)
        }
    }
    // Ztratí-li fokus celé okno (systémový panel, cizí okno), klávesy do aplikace nechodí vůbec;
    // aspoň stopa v záznamu, ať se to od úniku fokusu uvnitř aplikace pozná.
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (!windowFocused && !dialogOpen) logger.w { "Video ${video.fileId}: okno aplikace ztratilo fokus." }
    }
    Box(
        Modifier
            .then(
                if (minimized) {
                    // Okno v pravém dolním rohu, v bezpečných okrajích televize.
                    Modifier
                        .fillMaxSize()
                        .wrapContentSize(Alignment.BottomEnd)
                        .padding(end = SAFE_HORIZONTAL, bottom = SAFE_VERTICAL)
                        .size(MINI_WIDTH, MINI_HEIGHT)
                } else {
                    Modifier.fillMaxSize()
                },
            )
            .background(Color.Black)
            // Zaostřené okno v rohu má prstenec (SurfaceView zaoblení neořízne, proto hranaté).
            .then(if (minimized && focused) Modifier.border(3.dp, Color.White) else Modifier)
            .focusProperties { onExit = { if (!minimized) cancelFocusChange() } }
            .focusGroup()
            .focusRequester(focus)
            // `hasFocus`, ne `isFocused`: tlačítko v řadě akcí je potomek boxu a fokus na něm
            // je pořád fokus přehrávače — jinak by si ho pojistka vzala zpátky.
            .onFocusChanged { focused = it.hasFocus }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInteraction = System.nanoTime()
                val key = event.nativeKeyEvent.keyCode
                // Zaostřené okno v rohu: OK ho vrátí přes celou obrazovku, tlačítka médií jdou
                // dál jako vždycky, šipky a Zpět patří aplikaci (fokus jimi z okna odejde).
                if (minimized) {
                    when (key) {
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onRestore()
                            return@onPreviewKeyEvent true
                        }
                        in MEDIA_KEYS -> Unit
                        else -> return@onPreviewKeyEvent false
                    }
                }
                // Otevřená řada akcí: šipky do strany a OK patří tlačítkům, nahoru řadu zavře.
                // Tlačítka médií jdou dál jako vždycky.
                if (actionsOpen) {
                    when (key) {
                        // Zpět se musí chytit tady, ne v `BackHandler`: s fokusem na tlačítku ho
                        // Compose převede na pohyb fokusu ven (`FocusDirection.Exit`, fokus
                        // skočil na box přehrávače) a událost spotřebuje dřív, než dojde
                        // k aktivitě. Řada pak zůstala otevřená bez fokusu (ověřeno na emulátoru).
                        AndroidKeyEvent.KEYCODE_BACK, AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                            actionsOpen = false
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> return@onPreviewKeyEvent true
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                        -> return@onPreviewKeyEvent false
                    }
                }
                if (key == AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                    previous()
                    return@onPreviewKeyEvent true
                }
                // Další video: OK během odpočtu, nebo kdykoli tlačítko „další" na ovladači.
                val queued = upNext ?: request.next()
                if (key == AndroidKeyEvent.KEYCODE_MEDIA_NEXT && queued != null) {
                    onNext(queued)
                    return@onPreviewKeyEvent true
                }
                val confirm = key == AndroidKeyEvent.KEYCODE_DPAD_CENTER || key == AndroidKeyEvent.KEYCODE_ENTER ||
                    key == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                // OK potvrdí cíl přetáčení (před „Od začátku" i odpočtem, ty během přetáčení nejsou vidět).
                if (scrubMs != null && confirm) {
                    commitScrub()
                    return@onPreviewKeyEvent true
                }
                if (upNext != null) {
                    if (key == AndroidKeyEvent.KEYCODE_DPAD_CENTER || key == AndroidKeyEvent.KEYCODE_ENTER) {
                        onNext(queued!!)
                        return@onPreviewKeyEvent true
                    }
                    // Cokoli jiného (skok zpět, pauza) odpočet zruší a udělá, co dělá vždycky.
                    upNext = null
                }
                if (resumeHint && (key == AndroidKeyEvent.KEYCODE_DPAD_CENTER || key == AndroidKeyEvent.KEYCODE_ENTER)) {
                    player.seekTo(0)
                    resumeHint = false
                    return@onPreviewKeyEvent true
                }
                when (key) {
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_SPACE -> {
                        // První stisk při schovaném ovládání ho jen ukáže, jako u systémových přehrávačů.
                        if (controlsVisible || !playing) player.togglePlayback()
                        true
                    }
                    // Tlačítka médií přepínají vždycky: klávesa se tu spotřebuje a `MediaSession`
                    // ji už nedostane, takže pauza z ovladače by jinak napoprvé jen ukázala ovládání.
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        player.togglePlayback()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        player.play()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        player.pause()
                        true
                    }
                    // Tlačítka přetáčení na ovladači skáčou hned: jsou vyhrazená, omylem se nemačkají
                    // (a přes `MediaSession` z karty „Právě hraje" skáčou hned tak jako tak).
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND, AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        val from = scrubMs ?: player.currentPosition.coerceAtLeast(0)
                        val end = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
                        val target = (from + if (key == AndroidKeyEvent.KEYCODE_MEDIA_REWIND) -SEEK_STEP_MS else SEEK_STEP_MS).coerceIn(0, end)
                        scrubMs = target
                        commitScrub()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val back = key == AndroidKeyEvent.KEYCODE_DPAD_LEFT
                        // Podržená šipka po chvíli zrychlí (30 s na krok), jinak by hodinové
                        // video šlo přetáčet minuty.
                        val step = if (event.nativeKeyEvent.repeatCount >= FAST_SCRUB_AFTER) FAST_SCRUB_STEP_MS else SEEK_STEP_MS
                        val from = scrubMs ?: player.currentPosition.coerceAtLeast(0)
                        val end = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
                        scrubMs = (from + if (back) -step else step).coerceIn(0, end)
                        scrubPressedAt = System.nanoTime()
                        true
                    }
                    // Číslice 0–9 míří na 0–90 % délky (jako YouTube); jako šipky jen posouvají cíl
                    // přetáčení, skočí se až na OK — číslice se na ovladači mačkají omylem snadno.
                    in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> {
                        if (durationMs > 0) {
                            scrubMs = durationMs * (key - AndroidKeyEvent.KEYCODE_0) / 10
                            scrubPressedAt = System.nanoTime()
                        }
                        true
                    }
                    // Šipka nahoru při vidět ovládání otevře výběr kvality (nápověda je v liště),
                    // jinak šipky nahoru a dolů jen ukážou ovládání; jinam fokus nemá kam jít.
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                        if (controlsVisible && (quality?.options?.size ?: 0) > 1) choosingQuality = true
                        true
                    }
                    // Šipka dolů vysune řadu akcí (Předchozí, Další, Rychlost…).
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!failed) actionsOpen = true
                        true
                    }
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    // Fokus Androidu nesmí dostat ani on, ani nic v něm (má FOCUS_AFTER_DESCENDANTS):
                    // klávesy pošle `AndroidComposeView` do Compose jen s fokusem na sobě.
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    isFocusable = false
                    isFocusableInTouchMode = false
                    useController = false
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (minimized) {
            MiniPlayerOverlay(
                focused = focused,
                progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
            )
        } else when {
            failed -> MessageScreen(
                stringResource(Res.string.media_video_playback_failed),
                Res.drawable.error_24dp,
                error = true,
            )
            // Čeká se na celý soubor (stream se nerozběhl): kolik je staženo, ať to není nekonečné kolečko.
            !loaded && streamFailedFor != null && streamFailedFor == chosenId -> {
                val state by fileState.collectAsState()
                val percent = ((state as? FileState.Downloading)?.progress ?: 0f).times(100).toInt().coerceIn(0, 100)
                LoadingScreen(stringResource(Res.string.tv_video_downloading_whole, percent))
            }
            !loaded || switching || (buffering && !playing && !hasPlayed) ->
                LoadingScreen(stringResource(Res.string.connection_connecting))
        }
        val seekHint = stringResource(Res.string.tv_seek_confirm_hint)
        // Hlavička se ukazuje a schovává spolu s ovládáním dole; přes video tmavý přechod shora.
        AnimatedVisibility(
            visible = !minimized && origin != null && (controlsVisible || dialogOpen || actionsOpen) && !failed && upNext == null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
                    .padding(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = SAFE_VERTICAL, bottom = 48.dp),
            ) {
                origin?.let { PlayerHeader(it) }
            }
        }
        AnimatedVisibility(
            // Během odpočtu do dalšího videa ovládání ustoupí kartě (jinak by ji překrývalo).
            visible = !minimized && (controlsVisible || dialogOpen || actionsOpen) && !failed && upNext == null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            // Stav souboru se čte jen při vidět ovládání: updaty stahování chodí často a jinde
            // by přehrávač zbytečně překresloval.
            val file by fileState.collectAsState()
            // Kdy video skončí (s rychlostí přehrávání); u krátkých videí by jen zabíralo místo.
            val endsAt = if (durationMs >= ENDS_AT_MIN_DURATION_MS) {
                val remainingMs = ((durationMs - positionMs).coerceAtLeast(0) / speed).toLong()
                stringResource(Res.string.tv_player_ends_at, ((System.currentTimeMillis() + remainingMs) / 1000).toInt().asTimeOfDay())
            } else {
                null
            }
            PlayerControls(
                caption = caption,
                playing = playing,
                positionMs = scrubMs ?: positionMs,
                durationMs = durationMs,
                downloaded = downloadedSpan(file),
                chapters = chapters,
                endsAt = endsAt,
                onCaptionTruncated = { captionTruncated = it },
                scrub = scrubMs?.let { at ->
                    {
                        // V náhledu přetáčení i název kapitoly, kam se skočí.
                        val title = chapters.chapterAt(at)?.title?.takeIf { it.isNotBlank() }
                        val label = title?.let { stringResource(Res.string.tv_time_chapter, at.asClock(), it) } ?: at.asClock()
                        SeekPreview(storyboard, at, label, hint = seekHint)
                    }
                },
                actions = if (!actionsOpen) null else {
                    {
                        val next = upNext ?: request.next()
                        PlayerActions(
                            firstFocus = firstAction,
                            onPrevious = previous,
                            onNext = next?.let { { onNext(it) } },
                            speed = speed,
                            onSpeed = { onSpeed(nextSpeed(speed)) },
                            quality = chosen?.takeIf { (quality?.options?.size ?: 0) > 1 }?.let { qualityLabel(it) },
                            onQuality = { choosingQuality = true },
                            onChapters = if (chapters.isEmpty()) null else { { choosingChapter = true } },
                            onCaption = if (!captionTruncated) null else { { showingCaption = true } },
                            onShowInChat = { onShowInChat(request) },
                            onMinimize = minimize,
                        )
                    }
                },
            )
        }
        AnimatedVisibility(
            visible = !minimized && resumeHint && hasPlayed && !failed,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            // Pod úrovní hlavičky vlevo nahoře, ať se s ní nepřekrývá.
            modifier = Modifier.align(Alignment.TopCenter).padding(top = SAFE_VERTICAL + PLAYER_HEADER_HEIGHT + 16.dp),
        ) {
            ResumeHint(remembered ?: 0L)
        }
        upNext?.takeIf { !minimized }?.let { next ->
            UpNextCard(next, Modifier.align(Alignment.BottomEnd).padding(end = SAFE_HORIZONTAL, bottom = SAFE_VERTICAL))
        }
    }
    // Zavření dialogu z řady akcí: zavře i řadu a fokus jde na přehrávač.
    val closeDialog = {
        choosingChapter = false
        showingCaption = false
        actionsOpen = false
        lastInteraction = System.nanoTime()
        runCatching { focus.requestFocus() }
        Unit
    }
    if (choosingChapter) {
        ChaptersDialog(
            chapters = chapters,
            current = chapters.chapterAt(positionMs),
            onChoose = { chapter ->
                scrubMs = null
                player.seekTo(chapter.startMs)
                positionMs = chapter.startMs
                closeDialog()
            },
            onDismiss = closeDialog,
        )
    }
    if (showingCaption) CaptionDialog(caption, onDismiss = closeDialog)
    if (choosingQuality && quality != null) {
        val close = {
            choosingQuality = false
            actionsOpen = false
            lastInteraction = System.nanoTime()
            runCatching { focus.requestFocus() }
            Unit
        }
        VideoQualityDialog(
            quality = quality,
            onChoose = { choice ->
                onQualityChoice(choice)
                close()
            },
            onDismiss = close,
        )
    }
}

/**
 * Karta dalšího videa vpravo dole: náhled, popisek, odpočet a „Přehrát hned" (OK) / „Zrušit"
 * (Zpět). Jako u streamovacích služeb: tlačítka nejsou samostatný fokus, klávesy bere přehrávač.
 */
@Composable
private fun UpNextCard(next: VideoRequest, modifier: Modifier) {
    var elapsed by remember(next) { mutableLongStateOf(0L) }
    LaunchedEffect(next) {
        while (elapsed < UP_NEXT_MS) {
            delay(100)
            elapsed += 100
        }
    }
    val seconds = ((UP_NEXT_MS - elapsed + 999) / 1000).toInt().coerceAtLeast(0)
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
            Box(Modifier.fillMaxWidth(elapsed.toFloat() / UP_NEXT_MS).height(3.dp).background(Color.White))
        }
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(Res.string.tv_up_next, seconds),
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
                Row(
                    Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                    Text(stringResource(Res.string.tv_up_next_play), style = MaterialTheme.typography.labelLarge, color = Color.Black)
                }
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
private fun ResumeHint(fromMs: Long) {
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
        Row(
            Modifier.clip(CircleShape).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.replay_24dp), contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.media_video_from_start), style = MaterialTheme.typography.labelLarge, color = Color.Black)
        }
    }
}

/**
 * Spodní pruh: popisek, tlačítko stavu, průběh a časy, vpravo hrající kvalita s šipkou nahoru
 * ([quality], `null` = video jinou kvalitu nemá). Přes video tmavý přechod kvůli čitelnosti.
 */
@Composable
private fun PlayerControls(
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

/**
 * Řada akcí pod průběhem (šipka dolů): Předchozí, Další, Rychlost, Kvalita (jen má-li video víc
 * kvalit), Ukázat v chatu. Tlačítka jsou cíle fokusu, chodí se mezi nimi šipkami a OK je spustí;
 * šipka nahoru nebo Zpět řadu zavře (obsluhuje přehrávač).
 */
@Composable
private fun PlayerActions(
    firstFocus: FocusRequester,
    onPrevious: () -> Unit,
    /** `null` = ve frontě nic dalšího není (tlačítko zešedne). */
    onNext: (() -> Unit)?,
    speed: Float,
    onSpeed: () -> Unit,
    /** Hrající kvalita, `null` = video jinou nemá (tlačítko chybí). */
    quality: String?,
    onQuality: () -> Unit,
    /** `null` = video kapitoly nemá (tlačítko chybí). */
    onChapters: (() -> Unit)?,
    /** `null` = popisek se do lišty vešel celý (tlačítko chybí). */
    onCaption: (() -> Unit)?,
    onShowInChat: () -> Unit,
    onMinimize: () -> Unit,
) {
    // Osm tlačítek se na šířku televize nemusí vejít: řada roluje a zaostřené tlačítko si
    // do obrazu dosune sama (bring into view). Rolovací kontejner ale ořezává na své hranice
    // a zaostřené tlačítko z tv-material se zvětší (asi o 10 %) — krajní pak bylo useknuté
    // (Shield: levé zaostřené vlevo, pravé vpravo). Řada je proto o okraj širší, než kolik jí
    // dává rozvržení, a okraj vrací jako odsazení obsahu: tlačítka zůstanou zarovnaná
    // s průběhem nad nimi a zvětšené krajní se do okraje vejde.
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .layout { measurable, constraints ->
                val extra = ACTION_ROW_BLEED.roundToPx()
                val wider = constraints.copy(maxWidth = constraints.maxWidth + 2 * extra, minWidth = constraints.minWidth)
                val placeable = measurable.measure(wider)
                layout((placeable.width - 2 * extra).coerceAtLeast(0), placeable.height) { placeable.place(-extra, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ACTION_ROW_BLEED),
    ) {
        PlayerActionButton(Res.drawable.skip_previous_24dp, stringResource(Res.string.tv_player_previous), onPrevious, Modifier.focusRequester(firstFocus))
        PlayerActionButton(Res.drawable.skip_next_24dp, stringResource(Res.string.tv_player_next), onNext ?: {}, enabled = onNext != null)
        if (onChapters != null) PlayerActionButton(Res.drawable.format_list_bulleted_24dp, stringResource(Res.string.tv_player_chapters), onChapters)
        val locale = LocalConfiguration.current.locales[0]
        PlayerActionButton(null, stringResource(Res.string.tv_player_speed, speedLabel(speed, locale)), onSpeed)
        if (quality != null) PlayerActionButton(Res.drawable.tune_24dp, stringResource(Res.string.tv_player_quality, quality), onQuality)
        if (onCaption != null) PlayerActionButton(Res.drawable.description_24dp, stringResource(Res.string.tv_player_caption), onCaption)
        PlayerActionButton(Res.drawable.picture_in_picture_alt_24dp, stringResource(Res.string.tv_player_minimize), onMinimize)
        PlayerActionButton(Res.drawable.chat_24dp, stringResource(Res.string.media_show_in_chat), onShowInChat)
    }
}

@Composable
private fun PlayerActionButton(
    icon: DrawableResource?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Zaostřené tlačítko se do obrazu dosouvá i s okrajem: výchozí posun řady ho dorovná ke
    // kraji podle NEzvětšené velikosti a zvětšené pak přeteklo a uřízlo se (ověřeno na emulátoru
    // u posledního tlačítka; na Shieldu u krajních).
    val bring = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { ACTION_ROW_BLEED.toPx() }
    // Vypnuté tlačítko (Další bez fronty) tv-material nechává zaostřitelné: šipka na něm uvízla
    // a OK nic nedělalo (ověřeno na emulátoru). Fokus ho přeskočí.
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .bringIntoViewRequester(bring)
            .onSizeChanged { size = it }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch { bring.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat())) }
                }
            }
            .focusProperties { canFocus = enabled },
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge.tabularNums(), maxLines = 1)
    }
}

/** Rychlosti, mezi kterými tlačítko Rychlost přepíná dokola (od 1× nahoru, pak zpomalení). */
private val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)

internal fun nextSpeed(current: Float): Float = SPEEDS[(SPEEDS.indexOf(current).coerceAtLeast(0) + 1) % SPEEDS.size]

/** „1,25" česky, „1.25" anglicky — číslo podle jazyka aplikace, bez zbytečných nul. */
internal fun speedLabel(speed: Float, locale: java.util.Locale): String =
    java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(speed)

/**
 * Obsah zmenšeného přehrávače přes video: tenký průběh dole a u zaostřeného okna nápověda, že
 * OK ho vrátí přes celou obrazovku. Nic víc — okno má být malé a nepřekážet.
 */
@Composable
private fun BoxScope.MiniPlayerOverlay(focused: Boolean, progress: Float) {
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

/** Kolikrát po snímcích si přehrávač zkusí vzít fokus, než přejde na [FOCUS_RETRY_MS]. */
private const val INITIAL_FOCUS_ATTEMPTS = 10
private const val FOCUS_RETRY_MS = 500L

/** Velikost okna zmenšeného přehrávače (16 : 9, asi třetina šířky televize). */
private val MINI_WIDTH = 320.dp
private val MINI_HEIGHT = 180.dp

/** Je vidět zmenšený přehrávač? Seznamy pod ním pak nechávají místo dole ([audioDockInset]). */
val LocalMiniPlayerShown = compositionLocalOf { false }

/** Kolik místa dole nechají seznamy pod zmenšeným přehrávačem (okno a mezera nad ním). */
val MINI_PLAYER_INSET = MINI_HEIGHT + 16.dp

/** Tlačítka médií, která zmenšený přehrávač obsluhuje dál (ostatní klávesy patří aplikaci). */
private val MEDIA_KEYS = setOf(
    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_MEDIA_PLAY, AndroidKeyEvent.KEYCODE_MEDIA_PAUSE,
    AndroidKeyEvent.KEYCODE_MEDIA_NEXT, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS,
    AndroidKeyEvent.KEYCODE_MEDIA_REWIND, AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
)

/** Od jaké délky se ukazuje, kdy video skončí. */
private const val ENDS_AT_MIN_DURATION_MS = 60_000L

/** O kolik řada akcí přesahuje do stran, aby se do ní vešlo zvětšené zaostřené krajní tlačítko. */
private val ACTION_ROW_BLEED = 24.dp

/** Šířka předělu kapitol v průběhu. */
private val CHAPTER_GAP = 3.dp

/** Do kolika ms přehrávání vede Předchozí na předchozí video; potom na začátek toho, co hraje. */
private const val RESTART_INSTEAD_OF_PREVIOUS_MS = 3_000L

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
private fun downloadedSpan(state: FileState): ClosedFloatingPointRange<Float>? = when (state) {
    is FileState.Ready -> 0f..1f
    is FileState.Downloading -> state.totalSize.takeIf { it > 0 }?.let { total ->
        val start = (state.downloadOffset.toFloat() / total).coerceIn(0f, 1f)
        val end = ((state.downloadOffset + state.downloadedPrefixSize).toFloat() / total).coerceIn(start, 1f)
        start..end
    }
    else -> null
}

private fun Player.togglePlayback() {
    if (playbackState == Player.STATE_ENDED) seekTo(0)
    if (isPlaying) pause() else play()
}

/** Cesta k souboru, stažený je, nebo se stahuje (zdroj streamu videa i skladby). */
internal fun FileState.currentPath(): String? = when (this) {
    is FileState.Ready -> path
    is FileState.Downloading -> path
    else -> null
}

/** Čas přehrávání: `m:ss`, u hodinových videí `h:mm:ss`. */
private fun Long.asClock(): String = formatDuration((this / 1000).toInt())

private fun androidx.compose.ui.text.TextStyle.tabularNums() = copy(fontFeatureSettings = "tnum")

/** Bezpečné okraje obrazovky televize (Google: 5 % — 58 dp po stranách, 28 dp nahoře a dole). */
val SAFE_HORIZONTAL = 58.dp
val SAFE_VERTICAL = 28.dp
