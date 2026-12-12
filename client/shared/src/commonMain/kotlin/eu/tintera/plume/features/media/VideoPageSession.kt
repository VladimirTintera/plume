package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.LocalAutoDownload
import eu.tintera.plume.core.video.PictureInPicture
import eu.tintera.plume.core.video.VideoPlayer
import eu.tintera.plume.core.video.VideoPositions
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.core.video.videoDecoder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import eu.tintera.plume.video.HostCommand
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoHost
import eu.tintera.plume.video.VideoQualityChoice
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.VideoSessionDeps
import eu.tintera.plume.video.VideoSpeedStore
import eu.tintera.plume.video.localVideo
import eu.tintera.plume.video.positionKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import org.koin.compose.koinInject
import org.koin.core.qualifier.named
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Co stránka prohlížeče hraje ([VideoPage]). */
internal sealed interface VideoPageMedia {
    val video: MessageMedia.Video

    /** Video ze zprávy: stahuje se z TDLib (i streamováním), kvalita podle sítě a volby. */
    data class Message(
        override val video: MessageMedia.Video,
        val messageId: Long,
        /** Čas v médiu z odkazu (ms); nula = odkud se přestalo, jinak od začátku. */
        val linkStartMs: Long = 0,
        /**
         * Smí se hrát rozestavěný soubor a jiná kvalita. Mizející médium ne: odpočet začíná až se
         * staženým souborem a video nesmí hrát dřív, než běží.
         */
        val streaming: Boolean = true,
        /**
         * Pamatovat si, kde se přestalo ([VideoPositions]). Mizející médium ne (podruhé se
         * neotevře) a tajný chat ne — po tajném chatu nemá v zařízení zůstat stopa.
         */
        val rememberPosition: Boolean = false,
        /**
         * Zpráva, ze které video hraje — pro seznam Rozkoukaná videa. `null` = stránka není zprávou
         * chatu (příběh, reklama, anketa, článek); pozice se pamatuje i tak.
         */
        val positionSource: VideoSource? = null,
    ) : VideoPageMedia

    /** Soubor celý na disku (sdílení, náhled přílohy): nic se nestahuje, nic se nepamatuje. */
    data class File(val path: String, val width: Int, val height: Int, val durationSeconds: Int) : VideoPageMedia {
        override val video: MessageMedia.Video get() = localVideo(width, height, durationSeconds)
    }
}

/**
 * Session videa pro stránku prohlížeče ([VideoSession] z `:client:video`, táž jako na televizi):
 * vznikne, až se stránka poprvé pustí ([started] — soused složený dopředu nestahuje), a skončí
 * s odchodem stránky z kompozice (pozice se zapíše, rozestavěné stahování se zastaví).
 *
 * [quality] je volba prohlížeče (platí pro všechna videa, dokud je otevřený); [host] provede, co
 * session chce po platformě (obraz v obraze, celá obrazovka okna).
 */
@Composable
internal fun rememberVideoPageSession(
    player: VideoPlayer,
    media: VideoPageMedia,
    started: Boolean,
    quality: VideoQualityChoice,
    host: VideoHost,
): VideoSession? {
    val scope = rememberCoroutineScope()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val files = koinInject<FileRepository>()
    val positions = koinInject<VideoPositions>()
    val speed = rememberVideoSpeedStore()
    val qualityChoice = remember { MutableStateFlow(quality) }
    qualityChoice.value = quality
    // Strop podle sítě a nastavení automatického stahování; mění se i za běhu (Wi-Fi → data).
    val autoMaxLines by rememberUpdatedState(LocalAutoDownload.current.maxVideoLines)
    val currentHost by rememberUpdatedState(host)

    /*
     * Session vzniká v efektu, ne ve výpočtu `remember`: hned při vzniku spouští korutiny a načítá
     * do enginu, a výpočet `remember` běží i v kompozici, kterou Compose pak zahodí (stránka
     * pageru). Na emulátoru tak vznikalo několik session za vteřinu a video se pořád načítalo
     * znovu; zahozená session se nikdy nezavřela. Efekt běží jen nad potvrzenou kompozicí.
     */
    var session by remember { mutableStateOf<VideoSession?>(null) }
    DisposableEffect(player, media, started) {
        if (!started) return@DisposableEffect onDispose {}
        val message = media as? VideoPageMedia.Message
        val deps = VideoSessionDeps(
            files = files,
            positions = positions.takeIf { message?.rememberPosition == true && media.video.positionKey != null },
            accountId = { message?.positionSource?.accountId },
            maxVideoLines = snapshotFlow<Int?> { autoMaxLines },
            qualityChoice = qualityChoice,
            decoder = { videoDecoder(it.codec.orEmpty(), it.width, it.height) },
            scope = scope,
            // Zrušení opuštěného stahování dojede i po zavření prohlížeče.
            cleanupScope = appScope,
            speed = speed,
            readText = ::readTextFile,
            streaming = message?.streaming ?: false,
        )
        val created = VideoSession(
            engine = player.videoEngine,
            video = media.video,
            chatId = message?.positionSource?.chatId ?: 0L,
            messageId = message?.messageId ?: 0L,
            deps = deps,
            host = { command -> currentHost.perform(command) },
            linkStartMs = message?.linkStartMs ?: 0L,
            localPath = (media as? VideoPageMedia.File)?.path,
        )
        session = created
        onDispose {
            created.close()
            session = null
        }
    }
    return session
}

/** Rychlost videa v nastavení aplikace (synchronizuje se mezi zařízeními), pro session. */
@Composable
private fun rememberVideoSpeedStore(): VideoSpeedStore {
    val settings = koinInject<AppSettings>()
    return remember(settings) {
        object : VideoSpeedStore {
            override val speed: StateFlow<VoiceSpeed> = settings.videoSpeed

            override fun set(speed: VoiceSpeed) = settings.setVideoSpeed(speed)
        }
    }
}

/** Mapa storyboardu a HLS seznam: malé textové soubory, čtou se mimo hlavní vlákno. */
private suspend fun readTextFile(path: String): String =
    withContext(Dispatchers.Default) { FileSystem.SYSTEM.read(path.toPath()) { readUtf8() } }

/**
 * Služby platformy pro session stránky: obraz v obraze ([pip]) a celá obrazovka okna
 * ([fullscreen], desktop). Zmenšení do rohu je televize, tady nic.
 */
internal fun videoPageHost(pip: () -> PictureInPicture?, fullscreen: () -> VideoFullscreen?): VideoHost =
    VideoHost { command ->
        when (command) {
            HostCommand.EnterPip -> pip()?.enter()
            HostCommand.Fullscreen -> fullscreen()?.let { it.onWindowChange?.invoke(!it.window) }
            HostCommand.Minimize, HostCommand.Restore -> Unit
        }
    }

/**
 * Odchod na pozadí bez okénka i zavřené okénko obrazu v obraze video pozastaví (proces pod ním
 * žije dál) a zapíše pozici. Po návratu (zapnutý displej, zpátky z jiné aplikace) se HRAJÍCÍ
 * video pustí samo ([resume]: stránka je vybraná a video načtené), jako ve Files od Google nebo
 * na YouTube — pozastavené uživatelem zůstane stát. Zavřené okénko obrazu v obraze ne: uživatel
 * tím video zavřel, a okénko zmizí těsně před `ON_STOP`, takže se hlídá i chvíle po něm
 * ([PIP_DISMISS_WINDOW]).
 */
@Composable
internal fun PauseInBackground(session: VideoSession?, inPip: Boolean, resume: Boolean) {
    var resumeOnStart by remember { mutableStateOf(false) }
    var leftPipAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var wasInPip by remember { mutableStateOf(false) }
    LaunchedEffect(inPip) {
        if (inPip) {
            wasInPip = true
        } else if (wasInPip) {
            wasInPip = false
            leftPipAt = TimeSource.Monotonic.markNow()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val pipJustClosed = inPip || leftPipAt?.let { it.elapsedNow() < PIP_DISMISS_WINDOW } == true
        resumeOnStart = resume && session?.state?.value?.playing == true && !pipJustClosed
        session?.dispatch(VideoAction.Pause)
        session?.save()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (resumeOnStart && resume) session?.dispatch(VideoAction.Play)
        resumeOnStart = false
    }
}

/** Jak dlouho po zavření okénka obrazu v obraze se `ON_STOP` bere jako jeho zavření, ne odchod. */
private val PIP_DISMISS_WINDOW = 2.seconds
