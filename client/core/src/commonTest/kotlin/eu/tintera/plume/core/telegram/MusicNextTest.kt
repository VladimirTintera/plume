package eu.tintera.plume.core.telegram

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Co hraje po dohrání skladby (`musicAfter`) — společné pro telefon a televizi. */
class MusicNextTest {

    private fun track(id: Long) = testMessage(id).copy(
        media = MessageMedia.Audio(fileId = id.toInt(), title = "Skladba $id", performer = null, fileName = "$id.mp3", mimeType = "audio/mpeg", durationSeconds = 5, sizeBytes = 1),
    )

    private class Neighbors(private val result: MusicNeighbors) : UnimplementedConversationRepository() {
        var asked = 0
        override suspend fun musicNeighbors(chatId: Long, messageId: Long): Result<MusicNeighbors> {
            asked++
            return Result.success(result)
        }
    }

    @Test
    fun neznamiSousedeSeDohledajiPoDohrani() = runTest {
        val repo = Neighbors(MusicNeighbors(previous = null, next = track(3)))
        assertEquals(3L, repo.musicAfter(chatId = 1, messageId = 2)?.id, "krátká skladba dohrála dřív, než sousedé dorazili")
        assertEquals(1, repo.asked)
    }

    @Test
    fun znamiSousedeSeNeptajiZnovu() = runTest {
        val repo = Neighbors(MusicNeighbors(previous = null, next = track(9)))
        assertEquals(3L, repo.musicAfter(1, 2, known = MusicNeighbors(previous = null, next = track(3)))?.id)
        assertEquals(0, repo.asked)
    }

    @Test
    fun zpravaBezSkladbyJeKonec() = runTest {
        assertNull(Neighbors(MusicNeighbors(previous = null, next = testMessage(3))).musicAfter(1, 2))
        assertNull(Neighbors(MusicNeighbors(previous = null, next = null)).musicAfter(1, 2))
    }
}
