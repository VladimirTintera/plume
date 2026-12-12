package eu.tintera.plume.video

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession

/**
 * Systémové ovládání videa na Androidu (televize; telefon až v samostatném kroku po 7. kroku návrhu
 * `docs/navrh-video-prehravac.md`): `MediaSession` nad přehrávačem enginu po celou dobu, kdy
 * je přehrávač otevřený — videa z fronty se v ní střídají, karta „Právě hraje" na Google TV
 * s každým nevzniká znovu. [release] ji ukončí spolu s enginem.
 *
 * Jen jedna relace s týmž [id] smí v procesu žít naráz (`IllegalStateException: Session ID
 * must be unique`): kdo ji zakládá znovu, starou napřed uvolní.
 */
class VideoMediaSession(context: Context, engine: ExoVideoEngine, id: String, onControl: (SystemControl) -> Unit) {
    private val session = MediaSession.Builder(context, QueueSessionPlayer(engine.player, onControl)).setId(id).build()

    fun release() {
        session.release()
    }
}

/**
 * Přehrávač, jak ho vidí `MediaSession`: ExoPlayer má vždy jen jedno video, fronta je v aplikaci.
 * Obal nabídne „další" a „předchozí" (karta „Právě hraje", tlačítka na ovladači bez fokusu
 * v aplikaci, i se zmenšeným přehrávačem) a pošle je [onControl] — jako u hudby
 * (`TvAudioPlayer`). Třída kvůli `@OptIn` (`ForwardingPlayer` je nestabilní API media3).
 */
@OptIn(UnstableApi::class)
internal class QueueSessionPlayer(player: Player, private val onControl: (SystemControl) -> Unit) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon().addAll(*QUEUE_COMMANDS).build()

    override fun isCommandAvailable(command: Int): Boolean = command in QUEUE_COMMANDS || super.isCommandAvailable(command)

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
