package eu.tintera.plume.video

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import eu.tintera.plume.core.video.PartialFileDataSource
import eu.tintera.plume.core.video.StreamingSource
import java.io.File

/**
 * Hotový soubor do ExoPlayeru (telefon na Androidu i televize). [mediaId] označí položku, aby se
 * události přehrávače, který střídá víc videí, daly přiřadit tomu správnému.
 */
fun ExoPlayer.setVideoFile(path: String, mediaId: String? = null) {
    setMediaItem(mediaItem(Uri.fromFile(File(path)), mediaId))
}

/**
 * Rozestavěný soubor TDLib do ExoPlayeru: místo souboru zdroj, který **čeká na data**
 * ([PartialFileDataSource]). `FileDataSource` by na konci rozestavěného souboru ohlásil konec
 * vstupu a přehrávání by skončilo po pár vteřinách.
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.setVideoStream(source: StreamingSource, mediaId: String? = null) {
    val factory = DataSource.Factory { PartialFileDataSource(source) }
    setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(mediaItem(Uri.parse("tdlib://${source.path()}"), mediaId)))
}

private fun mediaItem(uri: Uri, mediaId: String?): MediaItem =
    MediaItem.Builder().setUri(uri).apply { if (mediaId != null) setMediaId(mediaId) }.build()

/**
 * ExoPlayer jako [VideoSink] pro [VideoLoadController] (televize; telefon má vlastní obal
 * s fokusem zvuku). Načtení přehrávač i připraví; [mediaId] dostane každá načtená položka.
 */
class ExoVideoSink(private val player: ExoPlayer, private val mediaId: String? = null) : VideoSink {
    override val positionMs: Long get() = player.currentPosition
    override val isPlaying: Boolean get() = player.isPlaying

    override fun loadFile(path: String) {
        player.setVideoFile(path, mediaId)
        player.prepare()
    }

    override fun loadStream(source: StreamingSource) {
        player.setVideoStream(source, mediaId)
        player.prepare()
    }

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun play() = player.play()
}
