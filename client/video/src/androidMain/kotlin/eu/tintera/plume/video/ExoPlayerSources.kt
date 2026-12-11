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

/** Hotový soubor do ExoPlayeru (telefon na Androidu i televize, [ExoVideoEngine]). */
fun ExoPlayer.setVideoFile(path: String) {
    setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
}

/**
 * Rozestavěný soubor TDLib do ExoPlayeru: místo souboru zdroj, který **čeká na data**
 * ([PartialFileDataSource]). `FileDataSource` by na konci rozestavěného souboru ohlásil konec
 * vstupu a přehrávání by skončilo po pár vteřinách.
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.setVideoStream(source: StreamingSource) {
    val factory = DataSource.Factory { PartialFileDataSource(source) }
    setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(Uri.parse("tdlib://${source.path()}"))))
}
