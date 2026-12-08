package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SelfDestructType
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceRulesTest {

    private fun voice(id: Long, outgoing: Boolean = false, listened: Boolean = false, once: Boolean = false): ChatMessage =
        testMessage(id, outgoing = outgoing).copy(
            media = MessageMedia.VoiceNote(fileId = id.toInt(), durationSeconds = 3, waveform = emptyList(), isListened = listened),
            selfDestructType = if (once) SelfDestructType.Immediately else null,
        )

    @Test
    fun chainPlaysTheNearestNewerUnlistenedVoices() {
        val messages = listOf(voice(1), voice(2), testMessage(3), voice(4), voice(5, listened = true), voice(6))
        assertEquals(listOf(1L, 2L, 4L), voiceChain(messages, 1).map { it.id })
    }

    @Test
    fun chainStopsAtOwnAndAtOneTimeVoice() {
        assertEquals(listOf(1L), voiceChain(listOf(voice(1), voice(2, outgoing = true), voice(3)), 1).map { it.id })
        // Jednorázovou hlasovku by puštění spotřebovalo — otevírá se vědomě.
        assertEquals(listOf(1L), voiceChain(listOf(voice(1), voice(2, once = true), voice(3)), 1).map { it.id })
    }

    @Test
    fun nothingFollowsMusicOrTheNewestVoice() {
        val song = testMessage(1).copy(media = MessageMedia.Audio(fileId = 1, title = "song", performer = null, fileName = "a.mp3", mimeType = "audio/mpeg", durationSeconds = 60, sizeBytes = 1))
        assertNull(nextChainedVoice(listOf(song, voice(2)), 1))
        assertNull(nextChainedVoice(listOf(voice(1)), 1))
    }

    @Test
    fun orderOfMessagesDoesNotMatter() {
        assertEquals(2L, nextChainedVoice(listOf(voice(3), voice(2), voice(1)), 1)?.id)
    }

    @Test
    fun poslechSeHlásíJenUCizíNeposlechnuté() {
        assertTrue(voice(1).awaitsListening)
        assertFalse(voice(2, outgoing = true).awaitsListening)
        assertFalse(voice(3, listened = true).awaitsListening)
        assertFalse(testMessage(4).awaitsListening)
    }

    @Test
    fun délkaNahrávkySeZaokrouhlí() {
        assertEquals(2, voiceDurationSeconds(1_600))
        assertEquals(1, voiceDurationSeconds(1_400))
        assertEquals(60, voiceDurationSeconds(59_500))
    }
}
