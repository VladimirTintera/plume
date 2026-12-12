package eu.tintera.plume.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Krátké video nebo zvuk, které se pustí a dohraje: kolečko v konverzaci (telefon, desktop, iOS
 * i televize), náhled nahraného kolečka, video příběhu, hudba příběhu (u fotky vede, pod videem
 * hraje dokola) a náhled úseku hudby v editoru příběhu. Bez ovládání kromě pauzy a ztlumení —
 * přetáčení, kvality a pozice patří [VideoSession].
 *
 * Dřív měl každý povrch vlastní smyčku čtení stavu (telefon po 50 ms, náhled nahrávky po 50 ms,
 * televize po 100 ms nad vlastním ExoPlayerem) a každý jinak poznal konec: telefon z `isEnded`,
 * televize z posluchače, chybu jen televize. Teď:
 *
 * - **Průběh** ([state]) jde ze stavu enginu a dokud hraje, tiká po [tickMs] přesnou pozicí
 *   ([VideoEngine.position]) — prstenec kolem kolečka by po tiknutích enginu (250 ms) poskakoval.
 *   Stojí-li, netiká nic.
 * - **Konec i chyba** zavolají [onEnded] jednou; kolečko, které nejde přehrát, se chová jako
 *   dohrané (zvuk se vrátí, prstenec zmizí), chyba jde do logu volajícího přes [ClipState.error].
 *
 * Engine patří volajícímu; session ho jen řídí a po [close] už na něj nesahá.
 */
class ClipSession(
    private val engine: VideoEngine,
    private val scope: CoroutineScope,
    /** Délka ze zprávy, dokud ji přehrávač nezná (prstenec od prvního snímku). */
    private val knownDurationMs: Long = 0,
    private val tickMs: Long = DEFAULT_TICK_MS,
    private val onEnded: (ClipState) -> Unit = {},
) {
    private val mutableState = MutableStateFlow(ClipState(durationMs = knownDurationMs))
    val state: StateFlow<ClipState> = mutableState.asStateFlow()

    private var follow: Job? = null
    private var finished = false
    private var closed = false
    private var loaded = false
    private var playing = true
    private var muted = false
    private var endMs: Long? = null

    /**
     * Načte [path], skočí na [startMs] (pokračování, úsek skladby) a pustí, je-li [setPlaying]
     * zapnuté. [loop] = dokola bez konce (hudba pod videem příběhu); [endMs] = konec úseku, na
     * kterém klip zastaví a skončí jako dohraný (náhled úseku hudby).
     */
    fun play(path: String, startMs: Long = 0, loop: Boolean = false, endMs: Long? = null) {
        if (closed) return
        finished = false
        loaded = true
        this.endMs = endMs
        // Ztlumený klip si o fokus zvuku neřekne (`silent`); ztlumení za běhu jde přes setMuted.
        engine.load(EngineSource.File(path), LoadOptions(loop = loop, silent = muted))
        if (startMs > 0) engine.seekTo(startMs)
        if (playing) engine.play()
        follow?.cancel()
        follow = scope.launch { follow() }
    }

    /** Má klip hrát (příběh není pozastavený, video pod hudbou hraje)? Platí i pro další [play]. */
    fun setPlaying(playing: Boolean) {
        if (closed || playing == this.playing) return
        this.playing = playing
        if (!loaded || finished) return
        if (playing) engine.play() else engine.pause()
    }

    /** Ztlumení; platí i pro další [play]. */
    fun setMuted(muted: Boolean) {
        if (closed || muted == this.muted) return
        this.muted = muted
        if (loaded) engine.setMuted(muted)
    }

    /** Hrající pozastaví, stojící pustí dál. */
    fun toggle() {
        if (closed) return
        setPlaying(!engine.state.value.playWhenReady)
    }

    /** Konec sledování; engine zůstává volajícímu. */
    fun close() {
        closed = true
        follow?.cancel()
    }

    private suspend fun follow() {
        engine.state.collectLatest { current ->
            publish(current)
            while (current.phase == EnginePhase.Playing) {
                delay(tickMs)
                publish(current, engine.position())
            }
        }
    }

    private fun publish(engineState: EngineState, positionMs: Long = engineState.positionMs) {
        val previous = mutableState.value
        val clip = ClipState(
            phase = engineState.phase,
            playWhenReady = engineState.playWhenReady,
            positionMs = positionMs.coerceAtLeast(0),
            durationMs = engineState.durationMs.takeIf { it > 0 } ?: knownDurationMs,
            started = previous.started || engineState.phase == EnginePhase.Playing,
            error = engineState.error,
        )
        mutableState.value = clip
        val end = endMs
        val segmentOver = end != null && clip.positionMs >= end
        if (segmentOver && !finished) engine.pause()
        val over = segmentOver || engineState.phase == EnginePhase.Ended || engineState.phase == EnginePhase.Failed
        if (over && !finished) {
            finished = true
            onEnded(clip)
        }
    }

    companion object {
        /** Rytmus průběhu, dokud klip hraje (dřívější smyčka telefonu). */
        const val DEFAULT_TICK_MS = 50L
    }
}

/** Co klip právě dělá, pro prstenec, čas a dock. */
data class ClipState(
    val phase: EnginePhase = EnginePhase.Idle,
    /** Chce hrát (i když čeká na data) — ikona pauzy, ne přehrát. */
    val playWhenReady: Boolean = false,
    val positionMs: Long = 0,
    /** Délka od přehrávače, dokud ji nezná, tak ze zprávy; 0 = neznámá. */
    val durationMs: Long = 0,
    /** Obraz už jednou běžel — náhled pod ním se může schovat. */
    val started: Boolean = false,
    /** Chyba přehrávače (do logu, uživateli se nevypisuje). */
    val error: Throwable? = null,
) {
    /** Uběhlá část 0..1. */
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** Čeká na data, ještě před prvním snímkem. */
    val loading: Boolean get() = !started && phase != EnginePhase.Failed && phase != EnginePhase.Ended
}
