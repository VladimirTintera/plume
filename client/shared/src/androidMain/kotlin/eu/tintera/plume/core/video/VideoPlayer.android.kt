package eu.tintera.plume.core.video

import eu.tintera.plume.video.VideoDecoder
import eu.tintera.plume.video.mediaCodecVideoDecoder
import eu.tintera.plume.video.setVideoFile
import eu.tintera.plume.video.setVideoStream
import eu.tintera.plume.video.VideoAudioFocus
import eu.tintera.plume.video.useVideoAudioFocus
import android.media.AudioManager
import android.graphics.Color
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import androidx.media3.common.VideoSize

/**
 * Android: Media3 ExoPlayer, audio focus si drží sám ([VideoAudioFocus]) — video hudbu jiné
 * aplikace pozastaví jen na dobu přehrávání a po pauze ji pustí zpátky.
 */
actual class VideoPlayer(internal val exo: ExoPlayer, audioManager: AudioManager?) {

    // Fokus drží [VideoAudioFocus] (`:client:video`, společný s televizí), ne ExoPlayer — ten si
    // říká o trvalý a drží ho i v pauze.
    private val focus = exo.useVideoAudioFocus(audioManager)

    /** Ztlumený obsah (GIF, tichá smyčka) o fokus nežádá vůbec, viz [load]. */
    private var muted = false

    actual fun load(path: String, loop: Boolean, muted: Boolean) {
        exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.volume = if (muted) 0f else 1f
        /*
         * Ztlumený obsah o AUDIO FOCUS NEŽÁDÁ ([play]). Dokud fokus řešil ExoPlayer, řekl si o něj
         * i při nulové hlasitosti — a když ho nedostal, přehrávání POTLAČIL: `isPlaying` zůstal
         * `false` a pozice stála na nule. Přesně tak se GIF v bublině nehýbal. Ztlumený GIF navíc
         * nemá co ztišit hudbu uživatele.
         */
        this.muted = muted
        focus?.silent = muted
        /*
         * Vytažená sluchátka video POZASTAVÍ (`ACTION_AUDIO_BECOMING_NOISY`), jinak by hrálo dál
         * nahlas z reproduktoru. Ztlumený obsah ne: GIF v bublině by se po vytažení sluchátek
         * zastavil, přestože žádný zvuk nemá.
         */
        exo.setHandleAudioBecomingNoisy(!muted)
        exo.setVideoFile(path)
        exo.prepare()
    }

    /**
     * Streamování: místo souboru dostane ExoPlayer zdroj, který **čeká na data**.
     *
     * `FileDataSource` by na konci rozestavěného souboru ohlásil konec vstupu a přehrávání by
     * skončilo po pár vteřinách. [PartialFileDataSource] místo toho počká, až `downloadedPrefixSize`
     * povyroste.
     */
    actual fun loadStreaming(source: StreamingSource, loop: Boolean, muted: Boolean) {
        exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.volume = if (muted) 0f else 1f
        this.muted = muted
        focus?.silent = muted
        exo.setHandleAudioBecomingNoisy(!muted)
        // Zdroj nad rozestavěným souborem je společný s televizí (`:client:video`).
        exo.setVideoStream(source)
        exo.prepare()
    }

    actual fun play() {
        // Po chybě přehrávač stojí v `STATE_IDLE` a `play()` sám nic nezmění; `prepare()` zdroj
        // otevře znovu (u streamu z aktuální cesty) a pokračuje z místa, kde chyba nastala.
        if (isFailed) exo.prepare()
        if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
        // Fokus nedostaneme jen za hovoru; pak video nepustit, ozvalo by se přes telefonát.
        if (!muted && focus?.request() == false) return
        exo.play()
    }

    actual fun pause() = exo.pause()

    /** Uvolní přehrávač i fokus (odchod z kompozice). */
    internal fun release() {
        focus?.release()
        exo.release()
    }

    actual fun seekTo(positionMs: Long) = exo.seekTo(positionMs)

    /**
     * Režim přetáčení Media3 (`setScrubbingModeEnabled`, od 1.8): skoky, které další předběhl,
     * zahodí, kodek nevyprazdňuje a zvuk vypne. Přehrávání v něm POTLAČÍ
     * (`PLAYBACK_SUPPRESSION_REASON_SCRUBBING`) — `playWhenReady` zůstává, takže po vypnutí
     * hrající video pokračuje z nového místa samo.
     */
    @OptIn(UnstableApi::class)
    actual fun setScrubbing(enabled: Boolean) {
        if (exo.isScrubbingModeEnabled != enabled) exo.setScrubbingModeEnabled(enabled)
    }

    actual fun setSpeed(rate: Float) = exo.setPlaybackSpeed(rate)

    actual fun setMuted(muted: Boolean) {
        exo.volume = if (muted) 0f else 1f
    }

    actual val positionMs: Long get() = exo.currentPosition

    actual val durationMs: Long get() = exo.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0

    /*
     * V režimu přetáčení je přehrávání potlačené a `isPlaying` by bylo `false`: ikona by po dobu
     * tahu přeskočila na „přehrát" a ovládání by se přestalo samo schovávat. Hraje, co hrát MÁ.
     */
    @OptIn(UnstableApi::class)
    actual val isPlaying: Boolean
        get() = exo.isPlaying ||
            (exo.isScrubbingModeEnabled && exo.playWhenReady && exo.playbackState != Player.STATE_ENDED)

    actual val isEnded: Boolean get() = exo.playbackState == Player.STATE_ENDED

    actual val isFailed: Boolean get() = exo.playerError != null

    actual val aspectRatio: Float? get() = exo.videoSize.displayAspectRatio()
}

/** Poměr stran obrazu i s poměrem pixelu; `null`, dokud ExoPlayer rozměry nezná. */
private fun VideoSize.displayAspectRatio(): Float? =
    if (width > 0 && height > 0) width * pixelWidthHeightRatio / height else null

@Composable
actual fun rememberVideoPlayer(audioFocus: Boolean): VideoPlayer {
    val context = LocalContext.current
    val player = remember {
        VideoPlayer(
            ExoPlayer.Builder(context.applicationContext).build(),
            context.getSystemService(AudioManager::class.java).takeIf { audioFocus },
        )
    }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}

/**
 * `TextureView` v `AspectRatioFrameLayout`, ne `PlayerView`.
 *
 * `PlayerView` kreslí do `SurfaceView`, a ten je samostatné okno pod aplikací: nepohne se
 * s `graphicsLayer` posunem, takže by video při tahu na zavření zůstalo stát a odjelo by jen
 * ovládání. `TextureView` je obyčejná vrstva a posouvá se s ostatními. Ovládání kreslí Compose
 * nad ním; dotyky view nebere, jdou do gest prohlížeče.
 */
@Composable
actual fun VideoSurface(player: VideoPlayer, modifier: Modifier) {
    val listener = remember { arrayOfNulls<Player.Listener>(1) }
    AndroidView(
        factory = { context ->
            val texture = TextureView(context)
            AspectRatioFrameLayout(context).apply {
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(Color.TRANSPARENT)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(texture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                val frame = this
                fun applySize(size: VideoSize) {
                    size.displayAspectRatio()?.let(frame::setAspectRatio)
                }
                applySize(player.exo.videoSize)
                listener[0] = object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) = applySize(videoSize)
                }.also(player.exo::addListener)
                player.exo.setVideoTextureView(texture)
            }
        },
        onRelease = { frame ->
            listener[0]?.let(player.exo::removeListener)
            (frame.getChildAt(0) as? TextureView)?.let(player.exo::clearVideoTextureView)
        },
        modifier = modifier,
    )
}

/** Android streamovat umí — čtení rozestavěného souboru řeší [PartialFileDataSource]. */
actual val videoStreamingSupported: Boolean = true

actual val videoLiveScrubSupported: Boolean = true

/** ExoPlayer fragmentované MP4 přehraje i rozestavěné (délku má z `mehd`). */
actual val videoFragmentedStreamingSupported: Boolean = true

/** ExoPlayer čte fragmentované MP4 sám, HLS seznam nepotřebuje. */
actual val videoFragmentedStreamingNeedsHls: Boolean = false

/** Dekodér podle `MediaCodecList` ([mediaCodecVideoDecoder] v `core`, sdílí ho televize). */
actual fun videoDecoder(codec: String, width: Int, height: Int): VideoDecoder = mediaCodecVideoDecoder(codec, width, height)
