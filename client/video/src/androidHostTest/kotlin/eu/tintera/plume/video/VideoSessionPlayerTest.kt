package eu.tintera.plume.video

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoSessionPlayerTest {

    /**
     * Obalený přehrávač: přehrávání, fronta ani skok ho volat nesmějí (vyhodí) — jdou přes engine
     * a frontu aplikace. Posluchače a prázdná metadata a příkazy smí.
     */
    private val untouched = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
        when (method.name) {
            "addListener", "removeListener" -> null
            "isCommandAvailable" -> true
            "getMediaMetadata" -> MediaMetadata.EMPTY
            else -> error(method.name)
        }
    } as Player

    private val engine = FakeVideoEngine()

    @Test
    fun nextAndPreviousGoToTheQueueNotToThePlayer() {
        val controls = mutableListOf<SystemControl>()
        val player = VideoSessionPlayer(untouched, engine, { controls += it })
        player.seekToNext()
        player.seekToNextMediaItem()
        player.seekToPrevious()
        player.seekToPreviousMediaItem()
        assertEquals(listOf(SystemControl.Next, SystemControl.Next, SystemControl.Previous, SystemControl.Previous), controls)
    }

    @Test
    fun queueCommandsAreOfferedEvenWithOneVideo() {
        val player = VideoSessionPlayer(untouched, engine, {})
        for (command in listOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) {
            assertTrue(player.isCommandAvailable(command), "$command")
        }
    }

    @Test
    fun playAndPauseGoThroughTheEngine() {
        val player = VideoSessionPlayer(untouched, engine, {})
        player.play()
        assertTrue(engine.state.value.playWhenReady)
        player.setPlayWhenReady(false)
        assertFalse(engine.state.value.playWhenReady)
    }

    /** Upozornění posluchačů (`onAvailableCommandsChanged`) jde ověřit jen na zařízení: `Player.Commands` na JVM nevznikne. */
    @Test
    fun forbiddenPlayIsIgnoredAndItsCommandGone() {
        val player = VideoSessionPlayer(untouched, engine, {})
        player.setPlayAllowed(false)
        player.play()
        assertFalse(engine.state.value.playWhenReady)
        assertFalse(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE))

        player.setPlayAllowed(true)
        player.play()
        assertTrue(engine.state.value.playWhenReady)
        assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE))
    }

    @Test
    fun titleGoesToTheMetadata() {
        val player = VideoSessionPlayer(untouched, engine, {}, title = "Výlet")
        assertEquals("Výlet", player.mediaMetadata.title)
        assertEquals(null, VideoSessionPlayer(untouched, engine, {}).mediaMetadata.title)
    }
}
