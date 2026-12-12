package eu.tintera.plume.video

import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QueueSessionPlayerTest {

    /** Obalený přehrávač: fronta ho nesmí volat (vyhodí), jinak by ExoPlayer skočil sám. */
    private val untouched = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
        error(method.name)
    } as Player

    @Test
    fun nextAndPreviousGoToTheQueueNotToThePlayer() {
        val controls = mutableListOf<SystemControl>()
        val player = QueueSessionPlayer(untouched) { controls += it }
        player.seekToNext()
        player.seekToNextMediaItem()
        player.seekToPrevious()
        player.seekToPreviousMediaItem()
        assertEquals(listOf(SystemControl.Next, SystemControl.Next, SystemControl.Previous, SystemControl.Previous), controls)
    }

    @Test
    fun queueCommandsAreOfferedEvenWithOneVideo() {
        val player = QueueSessionPlayer(untouched) {}
        for (command in listOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) {
            assertTrue(player.isCommandAvailable(command), "$command")
        }
    }
}
