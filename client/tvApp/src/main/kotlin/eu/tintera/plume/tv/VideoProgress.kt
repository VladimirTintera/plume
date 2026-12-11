package eu.tintera.plume.tv

import eu.tintera.plume.video.UpNextEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import co.touchlab.kermit.Logger
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.VideoEngine

private val logger = Logger.withTag("TvVideo")

private fun monotonicMs(): Long = android.os.SystemClock.elapsedRealtime()

/**
 * Co se s hrajícím videem [item] děje v přehrávači: rozběhnutí, délka, dohrání a chyba, pozice
 * a její ukládání do Rozkoukaných videí. Čte to ze stavu enginu ([VideoEngine.state]), který
 * hlásí sám engine — tiknutí i události. Dohrání a chyba se vyřídí na PŘECHODU fáze, takže
 * jednou, ne s každým tiknutím.
 *
 * Opožděná událost předchozího videa z fronty sem nedojde: engine stav počítá z přehrávače, který
 * je po výměně videa prázdný. Dřív se to hlídalo značkou položky (`mediaId`).
 *
 * [onEnded] dostane obrazovka (zavře řadu akcí); odpočet do dalšího videa nastaví tady.
 */
@Composable
fun VideoProgressTracker(playback: TvVideoPlayback, item: VideoItemState, onEnded: () -> Unit) {
    val engine = playback.engine ?: return
    val currentOnEnded by rememberUpdatedState(onEnded)

    LaunchedEffect(engine, item) {
        var previous: EnginePhase? = null
        var previousError: Throwable? = null
        engine.state.collect { state ->
            // Pozice a průběžné zápisy (každých 10 s hraní) podle společného pravidla.
            item.progress.onTick(state.positionMs, state.durationMs, state.playing, monotonicMs())
            val phase = state.phase
            // Připravený přehrávač po výměně kvality: čekání pryč. Ne jen na přechodu — stav
            // se slučuje, takže mezikrok „čeká na data" po rychlém načtení nemusí dojít.
            if (phase == EnginePhase.Playing || phase == EnginePhase.Paused) item.loader.onSwapSettled()
            // Dohrání a chyba se vyřizují jednou. Druhá chyba (i celý soubor po streamu) má
            // jinou výjimku, takže se pozná, i kdyby se „čeká na data" mezi nimi ztratilo.
            val sameEvent = phase == previous && (phase != EnginePhase.Failed || state.error === previousError)
            previous = phase
            previousError = state.error
            if (sameEvent) return@collect
            when (phase) {
                EnginePhase.Ended -> {
                    // Dohrané se zapomene (příště od začátku), jako na telefonu.
                    item.progress.onEnded()
                    currentOnEnded()
                    // Kanál jako pořad: po dohrání odpočet do dalšího videa z fronty — ne ale
                    // uprostřed přetáčení, to by OK místo skoku na cíl pustilo další video.
                    if (item.scrubMs == null) item.upNext.onEnded(item.request.next())
                }
                EnginePhase.Failed -> onFailed(item, state.error)
                EnginePhase.Idle, EnginePhase.Buffering, EnginePhase.Playing, EnginePhase.Paused -> Unit
            }
        }
    }
    // Odchod aplikace do pozadí (tlačítko Domů), další video z fronty i zavření přehrávače.
    // Pozice z posledního tiknutí: při odchodu může být přehrávač už uvolněný.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, item) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) item.progress.save() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            item.progress.save()
        }
    }
    // Odpočet do dalšího videa z fronty (společný běh z `:client:video`).
    UpNextEffect(item.upNext) { playback.next(it) }
}

/**
 * Stream, který se nerozběhl, přejde na čekání na celý soubor (rozhodne společná logika, viz
 * `VideoLoadController.onPlaybackFailed`); jinak je to chyba.
 */
private fun onFailed(item: VideoItemState, error: Throwable?) {
    val id = item.quality?.playing?.fileId
    if (item.loader.onPlaybackFailed(hasPlayed = item.hasPlayed)) {
        logger.w(error) { "Video ${item.video.fileId} (soubor $id): stream se nerozběhl, čeká se na celý soubor." }
        return
    }
    logger.w(error) { "Video ${item.video.fileId} (soubor $id) na televizi nejde přehrát." }
    item.failed = true
}
