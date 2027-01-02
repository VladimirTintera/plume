package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kdy se přibrzděné nahrávání naváže samo a kdy se nechá na uživateli. */
class UploadRetriesTest {

    private val retries = UploadRetries()
    private val upload = FailedUpload(chatId = 1, messageId = 10)

    private fun entry(transferred: Long) = UploadRetries.Entry(file = "/video.mp4", transferred = transferred, total = 100)

    @Test
    fun dokudSeNahravaniHybeZkousiSeDal() {
        repeat(20) { attempt ->
            // Každý pokus je nová zpráva s novým id, soubor zůstává.
            val next = FailedUpload(1, attempt.toLong())
            assertEquals(15, retries.failed(next, entry(transferred = attempt + 1L), waitSeconds = 15))
            assertTrue(retries.startResend(next))
            retries.finished(next)
        }
        assertTrue(retries.waiting.isEmpty())
    }

    @Test
    fun bezPostupuPoPetiPokusechSkonci() {
        assertEquals(1, retries.failed(upload, entry(50), waitSeconds = 0))
        repeat(4) { assertEquals(1, retries.failed(upload, entry(50), waitSeconds = 1)) }
        retries.finished(upload)
        assertNull(retries.failed(upload, entry(50), waitSeconds = 1))
        assertTrue(retries.waiting.isEmpty())
    }

    @Test
    fun dlouhouPauzuNechaNaUzivateli() {
        assertNull(retries.failed(upload, entry(50), waitSeconds = 3600))
        assertTrue(retries.waiting.isEmpty())
    }

    @Test
    fun smazanaZpravaSeUzNeposle() {
        retries.failed(upload, entry(50), waitSeconds = 15)
        retries.deleted(upload)
        assertFalse(retries.startResend(upload))
    }

    @Test
    fun behemCekaniJePrenosPoradAktivni() {
        val idle = TransferActivity.Idle.copy(started = 3)
        assertTrue(retries.summary(idle).isIdle)
        retries.failed(upload, entry(50), waitSeconds = 15)
        assertEquals(TransferActivity(files = 1, transferredBytes = 50, totalBytes = 100, started = 3, cancellable = 1), retries.summary(idle))
        // Smazání při opakování je od nás: přenos drží, dokud nenaskočí nové nahrávání.
        retries.startResend(upload)
        retries.deleted(upload)
        assertFalse(retries.summary(idle).isIdle)
        assertEquals(0, retries.summary(idle).cancellable)
        retries.finished(upload)
        assertTrue(retries.summary(idle).isIdle)
    }
}
