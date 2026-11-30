package eu.tintera.plume.core.video

import eu.tintera.plume.video.VideoSink

/**
 * Přehrávač telefonu ([VideoPlayer]: ExoPlayer, AVPlayer, desktop) jako [VideoSink] pro společnou
 * logiku načítání (`VideoLoadController` z `:client:video`). Ztlumení a rychlost si stránka
 * nastavuje sama po načtení — `load` je přenastaví.
 */
class PlayerVideoSink(private val player: VideoPlayer) : VideoSink {
    override val positionMs: Long get() = player.positionMs
    override val isPlaying: Boolean get() = player.isPlaying

    override fun loadFile(path: String) = player.load(path)

    override fun loadStream(source: StreamingSource) = player.loadStreaming(source)

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun play() = player.play()
}
