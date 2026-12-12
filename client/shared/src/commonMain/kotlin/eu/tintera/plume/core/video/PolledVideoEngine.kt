package eu.tintera.plume.core.video

import eu.tintera.plume.video.EngineCapabilities
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.EngineSource
import eu.tintera.plume.video.EngineState
import eu.tintera.plume.video.LoadOptions
import eu.tintera.plume.video.VideoEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * [VideoEngine] nad přehrávačem, který stav nehlásí, jen se dá číst ([VideoPlayer] na iOS):
 * stav se čte po [POLL_MS]. Jen most, než iOS dostane vlastní `AvVideoEngine` (krok 6 návrhu
 * docs/navrh-video-prehravac.md) — do té doby „hraje" na iOS znamená rychlost různou od nuly,
 * tedy i čekání na data.
 *
 * Vlastní čtení běží v hlavní frontě (přehrávač se smí volat jen z hlavního vlákna) od vzniku
 * do [release].
 */
internal class PolledVideoEngine(private val player: VideoPlayer) : VideoEngine {
    private val mutableState = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = mutableState.asStateFlow()

    override val capabilities = EngineCapabilities(
        streaming = videoStreamingSupported,
        fragmentedStreaming = videoFragmentedStreamingSupported,
        fragmentedNeedsHls = videoFragmentedStreamingNeedsHls,
        liveScrub = videoLiveScrubSupported,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loaded = false
    private var playWhenReady = false

    init {
        scope.launch {
            while (isActive) {
                refresh()
                delay(POLL_MS)
            }
        }
    }

    override fun position(): Long = player.positionMs

    override fun load(source: EngineSource, options: LoadOptions) {
        when (source) {
            is EngineSource.File -> player.load(source.path, loop = options.loop, muted = options.silent)
            is EngineSource.Stream -> player.loadStreaming(source.source, loop = options.loop, muted = options.silent)
        }
        loaded = true
        // Engine smí dostat `play()` před `load()`: zdroj se pak rozběhne sám.
        if (playWhenReady) player.play()
        refresh()
    }

    override fun unload() {
        player.pause()
        loaded = false
        refresh()
    }

    override fun play() {
        playWhenReady = true
        if (loaded) player.play()
        refresh()
    }

    override fun pause() {
        playWhenReady = false
        player.pause()
        refresh()
    }

    override fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        refresh()
    }

    override fun setSpeed(rate: Float) = player.setSpeed(rate)

    override fun setMuted(muted: Boolean) = player.setMuted(muted)

    override fun setScrubbing(enabled: Boolean) = player.setScrubbing(enabled)

    override fun release() {
        scope.cancel()
    }

    private fun refresh() {
        val phase = when {
            !loaded -> EnginePhase.Idle
            player.isFailed -> EnginePhase.Failed
            player.isEnded -> EnginePhase.Ended
            player.isPlaying -> EnginePhase.Playing
            playWhenReady -> EnginePhase.Buffering
            else -> EnginePhase.Paused
        }
        val previous = mutableState.value
        mutableState.value = EngineState(
            positionMs = player.positionMs,
            durationMs = player.durationMs,
            phase = phase,
            playWhenReady = playWhenReady,
            aspectRatio = player.aspectRatio,
            // Tatáž chyba, dokud trvá: session pozná novou chybu podle jiné instance.
            error = if (phase == EnginePhase.Failed) previous.error ?: IllegalStateException("Přehrávač skončil chybou.") else null,
        )
    }
}

private const val POLL_MS = 200L
