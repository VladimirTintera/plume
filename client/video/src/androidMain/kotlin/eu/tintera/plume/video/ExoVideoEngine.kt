package eu.tintera.plume.video

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [VideoEngine] nad ExoPlayerem — jeden pro telefon i televizi (televize od kroku 1 návrhu,
 * telefon od kroku 6: jeho `VideoPlayer` ve `shared` je obal nad tímhle enginem, viz
 * docs/navrh-video-prehravac.md).
 *
 * - **Stav se počítá z přehrávače**, ne z jednotlivých událostí: po každé události i tiknutí se
 *   přečte celý ([refresh]). Opožděná událost předchozího videa (dohrání) tak po [unload] nic
 *   nespustí — přehrávač už je prázdný a stav vyjde [EnginePhase.Idle]. Dřív si to televize
 *   hlídala značkou položky (`mediaId`).
 * - **Pozici ExoPlayer neohlašuje**, takže engine tiká sám po [TICK_MS], ale jen dokud hraje
 *   nebo čeká na data. Podle odběratelů se tikání nevypíná: kdo by se přihlásil uprostřed
 *   přehrávání, dostal by pozici až s další událostí.
 * - **Fokus zvuku řídí [VideoAudioFocus]** (přechodný, jen na dobu přehrávání); bez
 *   [audioFocus] se o něj nežádá (zvuk, který pokryje fokus jiného přehrávače: hudba u video
 *   příběhu), u [LoadOptions.silent] taky ne.
 *
 * [player] je venku jen pro kreslení obrazu (`PlayerView`) a `MediaSession`; povely jdou přes
 * engine.
 */
@OptIn(UnstableApi::class)
class ExoVideoEngine(
    context: Context,
    /** Krok skoku pro systémové ovládání (`MediaSession`: přetočit zpět / vpřed). */
    seekStepMs: Long = 10_000,
    audioFocus: Boolean = true,
) : VideoEngine {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setSeekBackIncrementMs(seekStepMs)
        .setSeekForwardIncrementMs(seekStepMs)
        .build()

    private val focus: VideoAudioFocus? =
        player.useVideoAudioFocus(if (audioFocus) context.getSystemService(AudioManager::class.java) else null)

    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    override val capabilities = EngineCapabilities(
        streaming = true,
        fragmentedStreaming = true,
        fragmentedNeedsHls = false,
        liveScrub = true,
    )

    private val handler = Handler(player.applicationLooper)
    private var ticking = false
    private var released = false

    /** Načtený obsah je bez zvuku ([LoadOptions.silent]). */
    private var silent = false

    private val tick = object : Runnable {
        override fun run() {
            ticking = false
            refresh()
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    init {
        player.addListener(listener)
    }

    override fun position(): Long = player.currentPosition.coerceAtLeast(0)

    override fun load(source: EngineSource, options: LoadOptions) {
        player.repeatMode = if (options.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.volume = if (options.silent) 0f else 1f
        /*
         * Obsah bez zvuku o fokus NEŽÁDÁ. Dokud fokus řešil ExoPlayer, řekl si o něj i při nulové
         * hlasitosti — a když ho nedostal, přehrávání potlačil: GIF v bublině stál na nule.
         */
        silent = options.silent
        focus?.silent = options.silent
        // Vytažená sluchátka video pozastaví (jinak by hrálo nahlas z reproduktoru); GIF bez zvuku ne.
        player.setHandleAudioBecomingNoisy(!options.silent)
        when (source) {
            is EngineSource.File -> player.setVideoFile(source.path)
            is EngineSource.Stream -> player.setVideoStream(source.source)
        }
        player.prepare()
        refresh()
    }

    override fun unload() {
        player.stop()
        player.clearMediaItems()
        refresh()
    }

    override fun play() {
        // Po chybě přehrávač stojí v `STATE_IDLE` a `play()` sám nic nezmění; `prepare()` zdroj
        // otevře znovu (u streamu z aktuální cesty) a pokračuje z místa, kde chyba nastala.
        if (player.playerError != null) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        // Fokus nedostaneme jen za hovoru; pak video nepustit, ozvalo by se přes telefonát.
        // Bez zdroje (televize pouští přehrávač před prvním videem) se nežádá: fokus by se hned
        // zase vrátil a hudba by jen škytla; o fokus si řekne [VideoAudioFocus] po načtení.
        val hasSource = player.playbackState != Player.STATE_IDLE
        if (!silent && hasSource && focus?.request() == false) {
            refresh()
            return
        }
        player.play()
        refresh()
    }

    override fun pause() {
        player.pause()
        refresh()
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0))
        refresh()
    }

    override fun setSpeed(rate: Float) = player.setPlaybackSpeed(rate)

    override fun setMuted(muted: Boolean) {
        player.volume = if (muted) 0f else 1f
    }

    /**
     * Režim přetáčení Media3: skoky, které další předběhl, zahodí, kodek nevyprazdňuje a zvuk
     * vypne. Přehrávání v něm POTLAČÍ, ale `playWhenReady` zůstává, takže po vypnutí hrající
     * video pokračuje z nového místa samo (fázi viz [phase]).
     */
    override fun setScrubbing(enabled: Boolean) {
        if (player.isScrubbingModeEnabled != enabled) player.setScrubbingModeEnabled(enabled)
        refresh()
    }

    override fun release() {
        if (released) return
        released = true
        handler.removeCallbacks(tick)
        player.removeListener(listener)
        focus?.release()
        player.release()
        mutableState.value = EngineState()
    }

    /** Přečte stav přehrávače; hraje-li nebo čeká, naplánuje další tiknutí. */
    private fun refresh() {
        if (released) return
        val phase = phase()
        val size = player.videoSize
        mutableState.value = EngineState(
            positionMs = position(),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0,
            phase = phase,
            playWhenReady = player.playWhenReady,
            aspectRatio = size.takeIf { it.width > 0 && it.height > 0 }?.let { it.width * it.pixelWidthHeightRatio / it.height },
            error = player.playerError,
        )
        val moving = phase == EnginePhase.Playing || phase == EnginePhase.Buffering
        if (moving && !ticking) {
            ticking = true
            handler.postDelayed(tick, TICK_MS)
        }
    }

    private fun phase(): EnginePhase = when {
        player.playerError != null -> EnginePhase.Failed
        player.playbackState == Player.STATE_IDLE -> EnginePhase.Idle
        player.playbackState == Player.STATE_ENDED -> EnginePhase.Ended
        player.playbackState == Player.STATE_BUFFERING -> EnginePhase.Buffering
        player.isPlaying -> EnginePhase.Playing
        // V režimu přetáčení je přehrávání potlačené: hraje, co hrát MÁ — ikona by po dobu tahu
        // přeskočila na „přehrát" a ovládání by se přestalo samo schovávat.
        player.isScrubbingModeEnabled && player.playWhenReady -> EnginePhase.Playing
        else -> EnginePhase.Paused
    }

    private companion object {
        /** Rytmus čtení pozice za hraní (posuvník, čas, zápis do Rozkoukaných videí). */
        const val TICK_MS = 250L
    }
}
