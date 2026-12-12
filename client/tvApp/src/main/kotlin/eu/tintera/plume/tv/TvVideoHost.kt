package eu.tintera.plume.tv

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.tintera.plume.video.ExoVideoEngine
import eu.tintera.plume.video.HostCommand
import eu.tintera.plume.video.SystemControl
import eu.tintera.plume.video.VideoHost
import eu.tintera.plume.video.VideoMediaSession

/**
 * Služby televize pro přehrávač videa (krok 5 návrhu `docs/navrh-video-prehravac.md`):
 * zmenšení do rohu ([minimized], povely [HostCommand.Minimize] / [HostCommand.Restore] od
 * session, která před zmenšením uklidí přetáčení a nápovědu) a systémové ovládání
 * (`VideoMediaSession` z `:client:video`, po celou dobu, kdy je přehrávač otevřený).
 * Obraz v obraze ani celou obrazovku okna televize nemá.
 */
@Stable
class TvVideoHost(private val context: Context, private val onControl: (SystemControl) -> Unit) : VideoHost {
    /** Zmenšený do rohu: video hraje v malém okně a aplikace pod ním se dá procházet. */
    var minimized by mutableStateOf(false)
        private set

    private var mediaSession: VideoMediaSession? = null

    override fun perform(command: HostCommand) {
        when (command) {
            HostCommand.Minimize -> minimized = true
            HostCommand.Restore -> minimized = false
            HostCommand.EnterPip, HostCommand.Fullscreen -> Unit
        }
    }

    /** Přehrávač se otevřel: systémové ovládání nad jeho enginem (jeden na celé sledování). */
    fun attach(engine: ExoVideoEngine) {
        mediaSession?.release()
        mediaSession = VideoMediaSession(context, engine, id = "plume-tv-video", onControl = onControl)
    }

    /** Hraje [title] (z `videoTitle` v ui-model): název na kartě „Právě hraje"; `null` = bez názvu. */
    fun showing(title: String?) {
        mediaSession?.setTitle(title)
    }

    /** Přehrávač se zavřel: relace pryč, příště se otevře přes celou obrazovku. */
    fun release() {
        mediaSession?.release()
        mediaSession = null
        minimized = false
    }
}
