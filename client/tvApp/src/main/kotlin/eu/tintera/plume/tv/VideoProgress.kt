package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import co.touchlab.kermit.Logger
import kotlinx.coroutines.delay

private val logger = Logger.withTag("TvVideo")

private const val TICK_MS = 250L

private fun monotonicMs(): Long = android.os.SystemClock.elapsedRealtime()

/**
 * Co se s hrajícím videem [item] děje v přehrávači: rozběhnutí, délka, dohrání a chyba (události
 * ExoPlayeru), pozice (ExoPlayer ji neohlašuje, čte se tiknutím) a její ukládání do Rozkoukaných
 * videí. Události se počítají jen k položce s [VideoItemState.mediaId]: přehrávač je jeden pro
 * celou frontu a opožděná událost předchozího videa (dohrání) by jinak spustila odpočet u nového.
 *
 * [onEnded] dostane obrazovka (zavře řadu akcí); odpočet do dalšího videa nastaví tady.
 */
@Composable
fun VideoProgressTracker(playback: TvVideoPlayback, item: VideoItemState, onEnded: () -> Unit) {
    val player = playback.player ?: return
    val currentOnEnded by rememberUpdatedState(onEnded)
    val isThis = { player.currentMediaItem?.mediaId == item.mediaId }

    DisposableEffect(player, item) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && isThis()) item.progress.onPlaying()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (!isThis()) return
                if (state == Player.STATE_READY) item.loader.onSwapSettled()
                player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let(item.progress::onDuration)
                if (state == Player.STATE_ENDED) {
                    // Dohrané se zapomene (příště od začátku), jako na telefonu.
                    item.progress.onEnded()
                    currentOnEnded()
                    // Kanál jako pořad: po dohrání odpočet do dalšího videa z fronty — ne ale
                    // uprostřed přetáčení, to by OK místo skoku na cíl pustilo další video.
                    if (item.scrubMs == null) item.upNext = item.request.next()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player.currentMediaItem != null && !isThis()) return
                // Stream, který se nerozběhl, přejde na čekání na celý soubor (rozhodne společná
                // logika, viz `VideoLoadController.onPlaybackFailed`); jinak je to chyba.
                val id = item.quality?.playing?.fileId
                if (item.loader.onPlaybackFailed(hasPlayed = item.hasPlayed)) {
                    logger.w(error) { "Video ${item.video.fileId} (soubor $id): stream se nerozběhl, čeká se na celý soubor." }
                    return
                }
                logger.w(error) { "Video ${item.video.fileId} (soubor $id) na televizi nejde přehrát." }
                item.failed = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, item) {
        while (true) {
            if (isThis()) {
                // Pozice a průběžné zápisy (každých 10 s hraní) podle společného pravidla.
                item.progress.onTick(player.currentPosition, player.duration.takeIf { it != C.TIME_UNSET } ?: 0, player.isPlaying, monotonicMs())
            }
            delay(TICK_MS)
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
    // Odpočet do dalšího videa z fronty.
    LaunchedEffect(item, item.upNext) {
        val next = item.upNext ?: return@LaunchedEffect
        delay(UP_NEXT_MS)
        playback.next(next)
    }
}
