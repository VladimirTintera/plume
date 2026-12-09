package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ContentAccess
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.telegram.canWriteTo
import eu.tintera.plume.core.telegram.contentAccessOf
import eu.tintera.plume.ui.model.readOnlyReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pravidlo práva psát (`canWriteTo`, `contentAccessOf` z core a `readOnlyReason` z ui-model),
 * společné pro telefon, televizi a hodinky. Test leží tady kvůli `testChatInfo`.
 */
class ChatWriteRightsTest {

    @Test
    fun dokudHlavickaNedorazilaPiseSe() {
        assertTrue(canWriteTo(null, peerBlocked = false))
        assertEquals(ContentAccess.All, contentAccessOf(null))
    }

    @Test
    fun zablokovanyProtejsekPrijdeOPole() {
        assertFalse(canWriteTo(null, peerBlocked = true))
        assertFalse(canWriteTo(testChatInfo(), peerBlocked = true))
    }

    @Test
    fun kanalBezPravaAChatKamSeMusiPridat() {
        assertTrue(canWriteTo(testChatInfo(), peerBlocked = false))
        assertFalse(canWriteTo(testChatInfo().copy(writeAccess = WriteAccess.ChannelReadOnly), peerBlocked = false))
        assertFalse(canWriteTo(testChatInfo().copy(canJoin = true), peerBlocked = false))
    }

    @Test
    fun kazdyDuvodKromeKanaluMaVetu() {
        WriteAccess.entries.forEach { access ->
            when (access) {
                WriteAccess.Allowed, WriteAccess.ChannelReadOnly -> assertNull(readOnlyReason(access), "$access")
                else -> assertNotNull(readOnlyReason(access), "$access")
            }
        }
    }
}
