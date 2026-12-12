package eu.tintera.plume.video

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * [VideoEngine] pro testy společné logiky: zapisuje povely a fázi mění jen tak, jak by to udělal
 * skutečný přehrávač hned po povelu (načtení → čeká na data). Zbytek (rozběhnutí, dohrání, chyba)
 * řídí test přes [emit].
 */
class FakeVideoEngine(
    liveScrub: Boolean = false,
    fragmentedStreaming: Boolean = true,
    fragmentedNeedsHls: Boolean = false,
) : VideoEngine {
    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState

    override val capabilities = EngineCapabilities(
        streaming = true,
        fragmentedStreaming = fragmentedStreaming,
        fragmentedNeedsHls = fragmentedNeedsHls,
        liveScrub = liveScrub,
    )

    val loaded = mutableListOf<EngineSource>()

    /** Volby posledního [load]. */
    var lastOptions: LoadOptions? = null
        private set
    val seeks = mutableListOf<Long>()
    var speed = 1f
        private set
    var muted = false
        private set
    var released = false
        private set

    /** Režim přetáčení (živý tah): zapnutí a vypnutí v pořadí. */
    val scrubbing = mutableListOf<Boolean>()

    /** Stav, jak by ho ohlásil přehrávač (rozběhnutí, tiknutí, dohrání, chyba). */
    fun emit(transform: (EngineState) -> EngineState) {
        mutableState.value = transform(mutableState.value)
    }

    override fun position(): Long = mutableState.value.positionMs

    override fun load(source: EngineSource, options: LoadOptions) {
        loaded += source
        lastOptions = options
        // Jako skutečné enginy: načtení ztlumení přenastaví (session ho musí zopakovat).
        muted = false
        emit { EngineState(phase = EnginePhase.Buffering, playWhenReady = it.playWhenReady) }
    }

    override fun unload() = emit { EngineState(playWhenReady = it.playWhenReady) }

    override fun play() = emit { it.copy(playWhenReady = true) }

    override fun pause() = emit {
        it.copy(playWhenReady = false, phase = if (it.phase == EnginePhase.Playing) EnginePhase.Paused else it.phase)
    }

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
        emit { it.copy(positionMs = positionMs) }
    }

    override fun setSpeed(rate: Float) {
        speed = rate
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    override fun setScrubbing(enabled: Boolean) {
        scrubbing += enabled
    }

    override fun release() {
        released = true
        mutableState.value = EngineState()
    }
}
