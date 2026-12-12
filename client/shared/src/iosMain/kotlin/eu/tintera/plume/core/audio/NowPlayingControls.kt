package eu.tintera.plume.core.audio

import eu.tintera.plume.core.video.VideoNowPlaying
import eu.tintera.plume.video.SystemControl
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommand
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusCommandFailed
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIImage
import eu.tintera.plume.ui.model.restartsInsteadOfPrevious

/**
 * Hudba na zamykací obrazovce a v Ovládacím centru: `MPNowPlayingInfoCenter` (co hraje)
 * a `MPRemoteCommandCenter` (povely ze systému, sluchátek, hodinek, CarPlay).
 *
 * Hrát na pozadí dovolí `UIBackgroundModes: audio` v Info.plist a kategorie relace Playback,
 * kterou nastavuje [AudioEngine]. Přehrávač sám pozici systému nehlásí — ten si ji dopočítává
 * z posledního hlášení a rychlosti, takže se hlásí při každé změně a za přehrávání průběžně
 * ([REFRESH_MS]); jinak by posun v bublině na zamykací obrazovce nebyl vidět.
 *
 * Centrum povelů je v procesu jedno, a tak tu je i video z prohlížeče ([VideoNowPlaying]):
 * dokud je přihlášené, povely i hlášení patří jemu, po odhlášení zase hudbě.
 */
@OptIn(ExperimentalForeignApi::class)
class NowPlayingControls(private val queue: MusicQueue, private val scope: CoroutineScope) {

    private var refresh: Job? = null
    private var artworkPath: String? = null
    private var artwork: MPMediaItemArtwork? = null

    fun start() {
        val center = MPRemoteCommandCenter.sharedCommandCenter()
        center.playCommand.handle { play() }
        center.pauseCommand.handle { pause() }
        center.togglePlayPauseCommand.handle {
            val playing = video()?.let { it.player.videoEngine.state.value.playWhenReady } ?: (queue.nowPlaying.value?.playing == true)
            if (playing) pause() else play()
        }
        center.nextTrackCommand.handle {
            video()?.onControl(SystemControl.Next) ?: queue.skipToNext()
            true
        }
        // Jako na Androidu (Media3): po třech vteřinách skladby „předchozí" skočí na její začátek.
        // Video to rozhoduje samo (fronta prohlížeče, stejně jako tlačítko Předchozí).
        center.previousTrackCommand.handle {
            val video = video()
            when {
                video != null -> video.onControl(SystemControl.Previous)
                restartsInsteadOfPrevious(queue.positionMs, hasPrevious = queue.nowPlaying.value?.previous != null) -> queue.seekTo(0)
                else -> queue.skipToPrevious()
            }
            true
        }
        center.changePlaybackPositionCommand.addTargetWithHandler { event ->
            val position = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime
                ?: return@addTargetWithHandler MPRemoteCommandHandlerStatusCommandFailed
            val positionMs = (position * 1000).toLong()
            video()?.player?.videoEngine?.seekTo(positionMs) ?: queue.seekTo(positionMs)
            publish()
            MPRemoteCommandHandlerStatusSuccess
        }

        scope.launch {
            combine(queue.nowPlaying, videoChanges()) { _, _ -> }.collect {
                publish()
                refresh?.cancel()
                if (playing()) {
                    refresh = scope.launch {
                        while (true) {
                            delay(REFRESH_MS)
                            publish()
                        }
                    }
                }
            }
        }
    }

    /** Video, které má teď Now Playing ([VideoNowPlaying]); má přednost před hudbou. */
    private fun video(): VideoNowPlaying.Entry? = VideoNowPlaying.current.value

    private fun playing(): Boolean =
        video()?.let { it.player.videoEngine.state.value.playWhenReady } ?: (queue.nowPlaying.value?.playing == true)

    /**
     * Změny videa, které mění, co systém ukazuje: přihlášení a odhlášení, přehrát a pozastavit,
     * zjištěná délka a odchod do pozadí. Pozice ne — ta by hlásila po každém čtení přehrávače.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun videoChanges(): Flow<Any?> = VideoNowPlaying.current.flatMapLatest { entry ->
        if (entry == null) {
            flowOf(null)
        } else {
            val engine = entry.player.videoEngine.state.map { it.playWhenReady to it.durationMs }.distinctUntilChanged()
            combine(engine, entry.foreground) { state, foreground -> Triple(entry, state, foreground) }
        }
    }

    /** Video ze systému pustit jde jen s aplikací v popředí; stránka ho na pozadí pozastavuje. */
    private fun play(): Boolean {
        val video = video() ?: return true.also { queue.resume() }
        if (!video.foreground.value) return false
        video.player.videoEngine.play()
        return true
    }

    private fun pause(): Boolean {
        video()?.player?.videoEngine?.pause() ?: queue.pause()
        return true
    }

    private fun publish() {
        val video = video()
        if (video != null) publishVideo(video) else publishMusic(queue.nowPlaying.value)
    }

    private fun publishMusic(playing: NowPlaying?) {
        val commands = MPRemoteCommandCenter.sharedCommandCenter()
        listOf(commands.playCommand, commands.pauseCommand, commands.togglePlayPauseCommand, commands.previousTrackCommand, commands.changePlaybackPositionCommand)
            .forEach { it.enabled = playing != null }
        commands.nextTrackCommand.enabled = playing?.next != null

        if (playing == null) {
            MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null
            return
        }
        val info = mutableMapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to playing.track.title,
            MPNowPlayingInfoPropertyElapsedPlaybackTime to queue.positionMs / 1000.0,
            MPNowPlayingInfoPropertyPlaybackRate to if (playing.playing) playing.speed.toDouble() else 0.0,
        )
        playing.track.performer?.let { info[MPMediaItemPropertyArtist] = it }
        if (playing.durationMs > 0) info[MPMediaItemPropertyPlaybackDuration] = playing.durationMs / 1000.0
        artworkFor(playing.track.artworkPath)?.let { info[MPMediaItemPropertyArtwork] = it }
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
    }

    /**
     * Video na stránce prohlížeče: název ([VideoNowPlaying.Entry.title], tentýž co notifikace na
     * Androidu), pozice a délka. Rychlost je skutečná rychlost `AVPlayer` (i zrychlení podržením),
     * systém z ní pozici mezi hlášeními dopočítává. Další a Předchozí nabízí vždy — frontu zná
     * stránka a Předchozí bez předchozího videa skočí na začátek.
     */
    private fun publishVideo(video: VideoNowPlaying.Entry) {
        val commands = MPRemoteCommandCenter.sharedCommandCenter()
        listOf(
            commands.playCommand,
            commands.pauseCommand,
            commands.togglePlayPauseCommand,
            commands.nextTrackCommand,
            commands.previousTrackCommand,
            commands.changePlaybackPositionCommand,
        ).forEach { it.enabled = true }
        val player = video.player
        val info = mutableMapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to video.title,
            MPNowPlayingInfoPropertyElapsedPlaybackTime to player.positionMs / 1000.0,
            MPNowPlayingInfoPropertyPlaybackRate to player.playbackRate.toDouble(),
        )
        if (player.durationMs > 0) info[MPMediaItemPropertyPlaybackDuration] = player.durationMs / 1000.0
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
    }

    /** Obal se čte z disku jednou na skladbu, ne při každém hlášení pozice. */
    private fun artworkFor(path: String?): MPMediaItemArtwork? {
        if (path != artworkPath) {
            artworkPath = path
            artwork = path?.let { UIImage.imageWithContentsOfFile(it) }?.let { image ->
                MPMediaItemArtwork(boundsSize = image.size, requestHandler = { image })
            }
        }
        return artwork
    }

    private fun MPRemoteCommand.handle(action: () -> Boolean) {
        addTargetWithHandler { _ ->
            if (action()) MPRemoteCommandHandlerStatusSuccess else MPRemoteCommandHandlerStatusCommandFailed
        }
    }
}

private const val REFRESH_MS = 5_000L
