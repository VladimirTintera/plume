package eu.tintera.plume.video

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession

/**
 * Systémové ovládání videa na televizi: `MediaSession` nad přehrávačem enginu po celou dobu,
 * kdy je přehrávač otevřený — videa z fronty se v ní střídají, karta „Právě hraje" na Google TV
 * s každým nevzniká znovu. [release] ji ukončí spolu s enginem. Telefon má relaci ve službě
 * s notifikací (`VideoPlaybackService` ve `shared`), přehrávač relace ([VideoSessionPlayer]) je
 * týž.
 *
 * Jen jedna relace s týmž [id] smí v procesu žít naráz (`IllegalStateException: Session ID
 * must be unique`): kdo ji zakládá znovu, starou napřed uvolní.
 */
class VideoMediaSession(context: Context, engine: ExoVideoEngine, id: String, onControl: (SystemControl) -> Unit) {
    private val player = VideoSessionPlayer(engine.player, engine, onControl)
    private val session = MediaSession.Builder(context, player).setId(id).build()

    /** Název hrajícího videa na kartě „Právě hraje" ([VideoSessionPlayer.setTitle]). */
    fun setTitle(title: String?) = player.setTitle(title)

    fun release() {
        session.release()
    }
}

/**
 * Přehrávač, jak ho vidí `MediaSession` (karta „Právě hraje" na televizi, notifikace, zamčená
 * obrazovka, hodinky a sluchátka na telefonu). ExoPlayer má vždy jen jedno video, fronta je
 * v aplikaci: obal nabídne „další" a „předchozí" a pošle je [onControl] — jako u hudby
 * (`TvAudioPlayer`).
 *
 * - **Přehrát a pozastavit jdou přes [engine]** (`ExoVideoEngine.play`), ne rovnou do [player]:
 *   engine po chybě zdroj znovu otevře, dohrané video pustí od začátku a za hovoru video nepustí.
 * - **[setPlayAllowed] `false` přehrávání z relace zakáže** (telefon na pozadí: video tam stojí,
 *   viz „MediaSession pro video" v `docs/poznatky/prohlizec-medii.md`). Tlačítko Přehrát
 *   z notifikace a zamčené obrazovky zmizí — `MediaSession` se o změně příkazů dozví
 *   z `onAvailableCommandsChanged`, které obal pošle svým posluchačům sám.
 * - **Název ([setTitle], na začátku `title`)** jde do metadat (název v notifikaci, na zamčené
 *   obrazovce a na kartě „Právě hraje"); `null` = co má přehrávač (u souboru bez metadat nic).
 *   Mění se s videem z fronty, relace zůstává.
 *
 * Třída kvůli `@OptIn` (`ForwardingPlayer` je nestabilní API media3).
 */
@OptIn(UnstableApi::class)
class VideoSessionPlayer(
    player: Player,
    private val engine: VideoEngine,
    private val onControl: (SystemControl) -> Unit,
    title: String? = null,
) : ForwardingPlayer(player) {
    private var title = title
    private var playAllowed = true
    private val listeners = mutableListOf<Player.Listener>()

    /** Smí relace video pustit? Změna obnoví tlačítka v notifikaci a na zamčené obrazovce. */
    fun setPlayAllowed(allowed: Boolean) {
        if (allowed == playAllowed) return
        playAllowed = allowed
        if (listeners.isEmpty()) return
        val commands = availableCommands
        listeners.toList().forEach { it.onAvailableCommandsChanged(commands) }
    }

    /** Název videa; změna jde hned do metadat relace (`onMediaMetadataChanged`). */
    fun setTitle(title: String?) {
        if (title == this.title) return
        this.title = title
        if (listeners.isEmpty()) return
        val metadata = mediaMetadata
        listeners.toList().forEach { it.onMediaMetadataChanged(metadata) }
    }

    override fun addListener(listener: Player.Listener) {
        listeners += listener
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners -= listener
        super.removeListener(listener)
    }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands().buildUpon().addAll(*QUEUE_COMMANDS)
        if (!playAllowed) commands.remove(Player.COMMAND_PLAY_PAUSE)
        return commands.build()
    }

    override fun isCommandAvailable(command: Int): Boolean = when {
        command in QUEUE_COMMANDS -> true
        command == Player.COMMAND_PLAY_PAUSE && !playAllowed -> false
        else -> super.isCommandAvailable(command)
    }

    override fun play() {
        if (playAllowed) engine.play()
    }

    override fun pause() = engine.pause()

    override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) play() else pause()

    override fun getMediaMetadata(): MediaMetadata {
        val metadata = super.getMediaMetadata()
        val title = title ?: return metadata
        return metadata.buildUpon().setTitle(title).setDisplayTitle(title).build()
    }

    override fun seekToNext() = onControl(SystemControl.Next)

    override fun seekToNextMediaItem() = onControl(SystemControl.Next)

    override fun seekToPrevious() = onControl(SystemControl.Previous)

    override fun seekToPreviousMediaItem() = onControl(SystemControl.Previous)

    private companion object {
        val QUEUE_COMMANDS = intArrayOf(
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
    }
}
