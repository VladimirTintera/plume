package eu.tintera.plume.tv

import eu.tintera.plume.core.audio.VoiceSpeed
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.tintera.plume.core.connectivity.AutoDownloadPolicy
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.storage.AutoStorageCleaner
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.video.ExoVideoEngine
import eu.tintera.plume.video.HostCommand
import eu.tintera.plume.video.UpNextCountdown
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoQualityChoice
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.VideoHost
import eu.tintera.plume.video.VideoSessionDeps
import eu.tintera.plume.video.VideoSpeedStore
import eu.tintera.plume.core.telegram.ConversationRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import eu.tintera.plume.video.VideoTimings
import eu.tintera.plume.video.mediaCodecVideoDecoder
import eu.tintera.plume.ui.model.restartsInsteadOfPrevious
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.koinInject
import org.koin.core.qualifier.named


/**
 * Přehrávání videa v televizi: JEDEN ExoPlayer a jedna `MediaSession` po celou dobu, kdy je
 * přehrávač otevřený, a v nich se střídají videa z fronty. Žije v `TvNavigation`
 * ([rememberTvVideoPlayback]), obrazovka ([VideoPlayerScreen]) ho jen kreslí.
 *
 * Dřív bylo každé video z fronty nová instance celé obrazovky přehrávače (`key(fileId)`):
 * s ExoPlayerem, relací i zaostřeným boxem. Fokus se nejsnáz ztratil právě při té výměně
 * (Shield: po odpočtu dalšího videa nešlo ovládat) a karta „Právě hraje" na Google TV s každým
 * videem zanikla a vznikla znovu. Teď se mění jen [current] a session videa ([session], pravidla
 * přehrávání z `:client:video`); box s fokusem i relace zůstávají.
 *
 * Drží i to, co platí pro celé sledování, ne pro jedno video: historii pro Předchozí (fronta
 * vede jen dopředu), odpočet dalšího videa, ruční volbu kvality a zmenšení do rohu. Rychlost se
 * pamatuje v úložišti ([TvVideoSpeedStore]) a mění ji session.
 * Zavření ([close]) je všechno vrátí a přehrávač uvolní.
 */
@Stable
class TvVideoPlayback(
    private val context: Context,
    /** Z čeho skládat session každého videa (volbu kvality drží přehrávání). */
    private val sessionDeps: (choice: StateFlow<VideoQualityChoice>) -> VideoSessionDeps,
    scope: CoroutineScope,
) {
    /** Hrající video; `null` = přehrávač je zavřený. */
    var current by mutableStateOf<VideoRequest?>(null)
        private set

    /** Zmenšený do rohu: video hraje v malém okně a aplikace pod ním se dá procházet. */
    var minimized by mutableStateOf(false)
        private set

    /** Ruční volba kvality; platí pro další videa z fronty, po zavření zase automatika. */
    private val qualityChoice = MutableStateFlow<VideoQualityChoice>(VideoQualityChoice.Auto)
    private val deps by lazy { sessionDeps(qualityChoice.asStateFlow()) }

    /** Zmenšení do rohu a návrat: pravidla kolem nich (přetáčení, nápověda) má session. */
    private val host = VideoHost { command ->
        when (command) {
            HostCommand.Minimize -> minimized = true
            HostCommand.Restore -> minimized = false
            HostCommand.EnterPip, HostCommand.Fullscreen -> Unit
        }
    }

    /**
     * Pravidla hrajícího videa (kvalita, soubor, pozice, přetáčení); obrazovka čte jeho stav
     * a mění ho jen povely. `null` = přehrávač je zavřený.
     */
    var session by mutableStateOf<VideoSession?>(null)
        private set

    /**
     * Kanál jako pořad: po dohrání odpočet do dalšího videa z fronty. Jeden pro celé sledování;
     * výměna videa ho zruší.
     */
    val upNext = UpNextCountdown<VideoRequest>(scope, play = ::next)

    /**
     * Přehrávač (`ExoVideoEngine` z `:client:video`), dokud je video otevřené; `null` po zavření.
     * Co dělá (hraje, čeká, dohrál), hlásí jeho `state`.
     */
    var engine by mutableStateOf<ExoVideoEngine?>(null)
        private set

    /** Fokus přehrávače: jeden po celou dobu, navigace jím umí poslat šipku na zmenšené okno. */
    val focus = FocusRequester()

    /** Videa z fronty, která už hrála (nejnovější na konci): Předchozí se vrací po nich. */
    private val history = mutableStateListOf<VideoRequest>()
    private var mediaSession: MediaSession? = null

    val isOpen: Boolean get() = current != null
    val fullScreen: Boolean get() = current != null && !minimized
    val miniShown: Boolean get() = current != null && minimized
    val hasPrevious: Boolean get() = history.isNotEmpty()

    /** Spustí video zvenčí (zpráva, karta, Rozkoukaná videa): přes celou obrazovku, bez historie. */
    fun play(request: VideoRequest) {
        history.clear()
        minimized = false
        ensurePlayer()
        show(request)
    }

    /** Další video (z odpočtu, tlačítka nebo ovladače); hrající jde do historie. */
    fun next(request: VideoRequest) {
        current?.let(history::add)
        show(request)
    }

    /** Další video z fronty hrajícího; `false`, když ve frontě nic není. */
    fun next(): Boolean {
        val upcoming = current?.next() ?: return false
        next(upcoming)
        return true
    }

    /**
     * Předchozí: do pár vteřin přehrávání předchozí video z historie (je-li), jinak zpátky na
     * začátek hrajícího — jako u hudebních přehrávačů.
     */
    fun previous() {
        val position = engine?.position() ?: 0L
        if (restartsInsteadOfPrevious(position, hasPrevious = history.isNotEmpty())) {
            session?.dispatch(VideoAction.SeekTo(0))
        } else {
            show(history.removeAt(history.lastIndex))
        }
    }

    /** Zmenšení do rohu (řada akcí); přes session, ta uklidí přetáčení a nápovědu. */
    fun minimize() {
        session?.dispatch(VideoAction.Host(HostCommand.Minimize)) ?: host.perform(HostCommand.Minimize)
    }

    fun restore() {
        session?.dispatch(VideoAction.Host(HostCommand.Restore)) ?: host.perform(HostCommand.Restore)
    }

    fun chooseQuality(choice: VideoQualityChoice) {
        qualityChoice.value = choice
    }

    /** Zavře přehrávač: všechno zpátky na začátek, přehrávač a relace se uvolní. */
    fun close() {
        endSession()
        current = null
        minimized = false
        qualityChoice.value = VideoQualityChoice.Auto
        history.clear()
        mediaSession?.release()
        mediaSession = null
        engine?.release()
        engine = null
    }

    /**
     * Výměna videa: starý zdroj pryč hned, ať nehraje, než se nový načte (soubor se může
     * stahovat). Stará session se zavře DŘÍV, než se engine vyprázdní (zapíše pozici z posledního
     * tiknutí a přestane engine sledovat); nová ho dostane prázdný, takže dohrání starého videa
     * neuvidí. Nový zdroj nastaví session, až o něm bude co vědět.
     */
    private fun show(request: VideoRequest) {
        endSession()
        val engine = engine ?: return
        engine.unload()
        // Nové video hraje samo, i když bylo předchozí pozastavené (Předchozí / Další
        // z pauzy): jako dřív, kdy každé video dostalo nový přehrávač.
        engine.play()
        session = VideoSession(
            engine = engine,
            video = request.video,
            chatId = request.chatId,
            messageId = request.messageId,
            deps = deps,
            host = host,
            onEnded = { upNext.onEnded(request.next()) },
        )
        current = request
    }

    private fun endSession() {
        upNext.cancel()
        session?.close()
        session = null
    }

    private fun ensurePlayer() {
        if (engine != null) return
        // Fokus zvuku jen na dobu přehrávání (`VideoAudioFocus` v enginu, společný s telefonem):
        // hudba se pozastaví a po pauze nebo konci videa se rozehraje, hovor video zastaví.
        // Rychlost nastaví session (pamatovaná v `TvVideoSpeedStore`).
        val created = ExoVideoEngine(context, seekStepMs = TV_VIDEO_TIMINGS.seekStepMs).apply { play() }
        engine = created
        mediaSession = MediaSession.Builder(context, QueueSessionPlayer(created.player)).setId("plume-tv-video").build()
    }

    /**
     * Přehrávač, jak ho vidí `MediaSession`: ExoPlayer má vždy jen jedno video, fronta je tady.
     * Obal nabídne „další" a „předchozí" (karta „Právě hraje", tlačítka na ovladači bez fokusu
     * v aplikaci, i se zmenšeným přehrávačem) a pošle je do fronty — jako u hudby
     * (`TvAudioPlayer`). Třída kvůli `@OptIn` (viz tamtéž).
     */
    @OptIn(UnstableApi::class)
    private inner class QueueSessionPlayer(player: Player) : ForwardingPlayer(player) {
        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().buildUpon().addAll(*QUEUE_COMMANDS).build()

        override fun isCommandAvailable(command: Int): Boolean = command in QUEUE_COMMANDS || super.isCommandAvailable(command)

        override fun seekToNext() {
            next()
        }

        override fun seekToNextMediaItem() {
            next()
        }

        override fun seekToPrevious() = previous()

        override fun seekToPreviousMediaItem() = previous()
    }

    private companion object {
        val QUEUE_COMMANDS = intArrayOf(
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
    }
}

/**
 * Časování přehrávače na televizi: výchozí ze `:client:video`, jen ovládání zůstává o vteřinu
 * déle (4 s místo 3 s) — na televizi se čte z gauče a ovladač se hledá déle než prst na displeji.
 */
val TV_VIDEO_TIMINGS = VideoTimings.Default.copy(controlsHideMs = 4_000)

/**
 * Přehrávání videa pro celou navigaci; při odchodu z kompozice se přehrávač uvolní, při odchodu
 * aplikace do pozadí (tlačítko Domů) se zapíše pozice.
 */
@Composable
fun rememberTvVideoPlayback(): TvVideoPlayback {
    val context = LocalContext.current
    val files = koinInject<FileRepository>()
    val positions = koinInject<TvVideoPositions>()
    val savedMessages = koinInject<ChatRepository>().savedMessagesChatId
    val policy = koinInject<AutoDownloadPolicy>()
    val cleaner = koinInject<AutoStorageCleaner>()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val conversations = koinInject<ConversationRepository>()
    val speed = remember { TvVideoSpeedStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val playback = remember {
        TvVideoPlayback(
            context = context.applicationContext,
            sessionDeps = { choice ->
                VideoSessionDeps(
                    files = files,
                    positions = positions,
                    accountId = { savedMessages.value },
                    // Do první zprávy od monitoru sítě se nehraje nic (viz `VideoSessionDeps`).
                    maxVideoLines = combine(policy.networkKnown, policy.limits) { known, limits ->
                        limits.maxVideoLines.takeIf { known }
                    }.distinctUntilChanged(),
                    qualityChoice = choice,
                    // Z každé velikosti ta s hardwarovým dekodérem: na slabé televizi (Chromecast)
                    // je to rozdíl mezi plynulým obrazem a trhaným.
                    decoder = { mediaCodecVideoDecoder(it.codec.orEmpty(), it.width, it.height) },
                    scope = scope,
                    // Zrušení opuštěného stahování dojede i po zavření přehrávače.
                    cleanupScope = appScope,
                    checkStorage = cleaner::requestCheck,
                    speed = speed,
                    // Kapitoly z popisku zprávy a mapa storyboardu.
                    conversations = conversations,
                    readText = { path -> withContext(Dispatchers.IO) { File(path).readText() } },
                    timings = TV_VIDEO_TIMINGS,
                )
            },
            scope = scope,
        )
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(playback, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) playback.session?.save() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.close()
        }
    }
    return playback
}

/**
 * Rychlost videa na televizi: v `SharedPreferences`, protože nastavení aplikace (`PlaybackSettings`
 * ve `shared`, synchronizované mezi zařízeními) televize nemá. Pamatuje se i po zavření
 * přehrávače, jako na telefonu.
 */
class TvVideoSpeedStore(context: Context) : VideoSpeedStore {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val value = MutableStateFlow(VoiceSpeed.of(prefs.getString(KEY_SPEED, null)))
    override val speed: StateFlow<VoiceSpeed> = value.asStateFlow()

    override fun set(speed: VoiceSpeed) {
        value.value = speed
        prefs.edit().putString(KEY_SPEED, speed.name).apply()
    }
}

private const val PREFS = "tv_playback"
private const val KEY_SPEED = "video_speed"
