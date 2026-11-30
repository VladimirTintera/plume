package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.video.VideoSource
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

private val logger = Logger.withTag("TvVideo")

/** Pozice se za hraní zapisuje každých 10 s (40 tiknutí po 250 ms), jako na telefonu. */
private const val SAVE_EVERY_TICKS = 40
private const val TICK_MS = 250L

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
    val positions = koinInject<TvVideoPositions>()
    val accountId by koinInject<ChatRepository>().savedMessagesChatId.collectAsState()
    val currentOnEnded by rememberUpdatedState(onEnded)
    val save = { at: Long ->
        val key = item.video.fileKey
        if (item.hasPlayed && key != null) {
            val source = accountId?.let { VideoSource(it, item.request.chatId, item.request.messageId) }
            positions.record(key, at, item.durationMs, source)
        }
    }
    val isThis = { player.currentMediaItem?.mediaId == item.mediaId }

    DisposableEffect(player, item) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && isThis()) item.hasPlayed = true
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (!isThis()) return
                if (state == Player.STATE_READY) item.switching = false
                player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { item.durationMs = it }
                if (state == Player.STATE_ENDED) {
                    // Dohrané se zapomene (příště od začátku), jako na telefonu.
                    save(item.durationMs)
                    currentOnEnded()
                    // Kanál jako pořad: po dohrání odpočet do dalšího videa z fronty — ne ale
                    // uprostřed přetáčení, to by OK místo skoku na cíl pustilo další video.
                    if (item.scrubMs == null) item.upNext = item.request.next()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player.currentMediaItem != null && !isThis()) return
                /*
                 * Stream se nerozběhl: místo chyby počkat na celý soubor a pustit ho od místa, kde
                 * stream skončil (jako telefon, `VideoPage`). Týká se hlavně MP4 bez příznaku
                 * streamování, které se streamuje taky (`streamOriginalVideo`). Jednou na soubor —
                 * selže-li i hotový, je to chyba. Chyba po rozběhnutí zůstává chybou: bývá to
                 * výpadek sítě a čekání na celé video by trvalo.
                 */
                val id = item.quality?.playing?.fileId
                if (item.streamingLoaded && !item.hasPlayed && id != null && item.streamFailedFor != id) {
                    logger.w(error) { "Video ${item.video.fileId} (soubor $id): stream se nerozběhl, čeká se na celý soubor." }
                    item.streamFailedAtMs = player.currentPosition.takeIf { it > 0 }
                    item.streamingLoaded = false
                    item.loaded = false
                    item.switching = false
                    item.streamFailedFor = id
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
        var ticks = 0
        while (true) {
            if (isThis()) {
                item.positionMs = player.currentPosition.coerceAtLeast(0)
                // Každých 10 s hraní: proces může zabít systém, nebo televize usne.
                if (player.isPlaying && ++ticks % SAVE_EVERY_TICKS == 0) save(item.positionMs)
            }
            delay(TICK_MS)
        }
    }
    // Odchod aplikace do pozadí (tlačítko Domů), další video z fronty i zavření přehrávače.
    // Pozice z posledního tiknutí: při odchodu může být přehrávač už uvolněný.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, item) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) save(item.positionMs) }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            save(item.positionMs)
        }
    }
    // Odpočet do dalšího videa z fronty.
    LaunchedEffect(item, item.upNext) {
        val next = item.upNext ?: return@LaunchedEffect
        delay(UP_NEXT_MS)
        playback.next(next)
    }
}
