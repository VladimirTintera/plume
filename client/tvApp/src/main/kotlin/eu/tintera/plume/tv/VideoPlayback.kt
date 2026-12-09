package eu.tintera.plume.tv

import eu.tintera.plume.core.audio.VoiceSpeed
import android.media.AudioManager
import eu.tintera.plume.video.VideoAudioFocus
import eu.tintera.plume.video.useVideoAudioFocus
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import eu.tintera.plume.video.VideoQualityChoice

/** Krok skoku šipkou vlevo / vpravo a tlačítky přetáčení na ovladači. */
const val VIDEO_SEEK_STEP_MS = 10_000L

/** Do kolika ms přehrávání vede Předchozí na předchozí video; potom na začátek toho, co hraje. */
private const val RESTART_INSTEAD_OF_PREVIOUS_MS = 3_000L

/**
 * Přehrávání videa v televizi: JEDEN ExoPlayer a jedna `MediaSession` po celou dobu, kdy je
 * přehrávač otevřený, a v nich se střídají videa z fronty. Žije v `TvNavigation`
 * ([rememberTvVideoPlayback]), obrazovka ([VideoPlayerScreen]) ho jen kreslí.
 *
 * Dřív bylo každé video z fronty nová instance celé obrazovky přehrávače (`key(fileId)`):
 * s ExoPlayerem, relací i zaostřeným boxem. Fokus se nejsnáz ztratil právě při té výměně
 * (Shield: po odpočtu dalšího videa nešlo ovládat) a karta „Právě hraje" na Google TV s každým
 * videem zanikla a vznikla znovu. Teď se mění jen [current] a stav jednoho videa
 * ([VideoItemState]); box s fokusem i relace zůstávají.
 *
 * Drží i to, co platí pro celé sledování, ne pro jedno video: historii pro Předchozí (fronta
 * vede jen dopředu), rychlost, ruční volbu kvality a zmenšení do rohu. Zavření ([close]) je
 * všechno vrátí a přehrávač uvolní.
 */
@Stable
class TvVideoPlayback(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Hrající video; `null` = přehrávač je zavřený. */
    var current by mutableStateOf<VideoRequest?>(null)
        private set

    /** Zmenšený do rohu: video hraje v malém okně a aplikace pod ním se dá procházet. */
    var minimized by mutableStateOf(false)
        private set

    /**
     * Rychlost přehrávání — stupně společné s telefonem (`VoiceSpeed` z `core`). Pamatuje se
     * i po zavření, jako na telefonu: kdo se dívá na 1,5×, chce tak i na další video.
     */
    var speed by mutableStateOf(VoiceSpeed.of(prefs.getString(KEY_SPEED, null)))
        private set

    /** Ruční volba kvality; platí pro další videa z fronty, po zavření zase automatika. */
    var qualityChoice by mutableStateOf<VideoQualityChoice>(VideoQualityChoice.Auto)
        private set

    /** Přehrávač, dokud je video otevřené; `null` po zavření. */
    var player by mutableStateOf<ExoPlayer?>(null)
        private set

    /** Hraje teď (pro ovládání); ExoPlayer to hlásí sám. */
    var playing by mutableStateOf(false)
        private set

    /** Stav přehrávače (`Player.STATE_*`). */
    var playbackState by mutableIntStateOf(Player.STATE_IDLE)
        private set

    /** Fokus přehrávače: jeden po celou dobu, navigace jím umí poslat šipku na zmenšené okno. */
    val focus = FocusRequester()

    /** Videa z fronty, která už hrála (nejnovější na konci): Předchozí se vrací po nich. */
    private val history = mutableStateListOf<VideoRequest>()
    private var session: MediaSession? = null
    private var audioFocus: VideoAudioFocus? = null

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
        val position = player?.currentPosition ?: 0L
        if (history.isNotEmpty() && position < RESTART_INSTEAD_OF_PREVIOUS_MS) {
            show(history.removeAt(history.lastIndex))
        } else {
            player?.seekTo(0)
        }
    }

    fun minimize() {
        minimized = true
    }

    fun restore() {
        minimized = false
    }

    fun changeSpeed(value: VoiceSpeed) {
        speed = value
        player?.setPlaybackSpeed(value.rate)
        prefs.edit().putString(KEY_SPEED, value.name).apply()
    }

    fun chooseQuality(choice: VideoQualityChoice) {
        qualityChoice = choice
    }

    /** Zavře přehrávač: všechno zpátky na začátek, přehrávač a relace se uvolní. */
    fun close() {
        current = null
        minimized = false
        qualityChoice = VideoQualityChoice.Auto
        history.clear()
        session?.release()
        session = null
        audioFocus?.release()
        audioFocus = null
        player?.release()
        player = null
        playing = false
        playbackState = Player.STATE_IDLE
    }

    /**
     * Výměna videa: starý zdroj pryč hned, ať nehraje, než se nový načte (soubor se může
     * stahovat). Nový zdroj nastaví [VideoSourceLoader], až o něm bude co vědět.
     */
    private fun show(request: VideoRequest) {
        player?.run {
            stop()
            clearMediaItems()
            // Nové video hraje samo, i když bylo předchozí pozastavené (Předchozí / Další
            // z pauzy): jako dřív, kdy každé video dostalo nový přehrávač.
            playWhenReady = true
        }
        current = request
    }

    private fun ensurePlayer() {
        if (player != null) return
        val created = ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(VIDEO_SEEK_STEP_MS)
            .setSeekForwardIncrementMs(VIDEO_SEEK_STEP_MS)
            .build()
            .apply {
                // Fokus zvuku jen na dobu přehrávání (`VideoAudioFocus`, společný s telefonem):
                // hudba se pozastaví a po pauze nebo konci videa se rozehraje, hovor video zastaví.
                audioFocus = useVideoAudioFocus(context.getSystemService(AudioManager::class.java))
                playWhenReady = true
                setPlaybackSpeed(speed.rate)
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        this@TvVideoPlayback.playing = isPlaying
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        this@TvVideoPlayback.playbackState = state
                    }
                })
            }
        player = created
        session = MediaSession.Builder(context, QueueSessionPlayer(created)).setId("plume-tv-video").build()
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

/** Přehrávání videa pro celou navigaci; při odchodu z kompozice se přehrávač uvolní. */
@Composable
fun rememberTvVideoPlayback(): TvVideoPlayback {
    val context = LocalContext.current
    val playback = remember { TvVideoPlayback(context.applicationContext) }
    DisposableEffect(playback) { onDispose { playback.close() } }
    return playback
}

private const val PREFS = "tv_playback"
private const val KEY_SPEED = "video_speed"
