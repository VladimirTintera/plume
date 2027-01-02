package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Document
import dev.g000sha256.tdl.dto.Error
import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.LocalFile
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageSendingStateFailed
import dev.g000sha256.tdl.dto.RemoteFile
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_send_failed_too_old
import eu.tintera.plume.resources.conversation_send_failed_unknown
import eu.tintera.plume.resources.conversation_send_failed_upload_limit
import eu.tintera.plume.resources.error_slowmode_wait_minutes
import eu.tintera.plume.resources.error_slowmode_wait_seconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Co se z neodeslané zprávy od TDLib dá poslat znovu a jakou větou se řekne proč. */
class SendFailureTest {

    private fun failed(
        message: String = "SLOWMODE_WAIT_30",
        canRetry: Boolean = true,
        needAnotherSender: Boolean = false,
        needAnotherReplyQuote: Boolean = false,
        needDropReply: Boolean = false,
        stars: Long = 0,
        code: Int = 400,
    ) = MessageSendingStateFailed(
        error = Error(code = code, message = message),
        canRetry = canRetry,
        needAnotherSender = needAnotherSender,
        needAnotherReplyQuote = needAnotherReplyQuote,
        needDropReply = needDropReply,
        requiredPaidMessageStarCount = stars,
        retryAfter = 0.0,
    )

    @Test
    fun pomalyRezimJdeZopakovatSVetouOCekani() {
        val failure = failed().toSendFailure()
        assertTrue(failure.canRetry)
        assertEquals(UiText(Res.string.error_slowmode_wait_seconds, 30), failure.reason)
        // Pod dvě minuty sekundy (`slowModeWaitText`), nad nimi minuty nahoru.
        assertEquals(UiText(Res.string.error_slowmode_wait_seconds, 61), failed("SLOWMODE_WAIT_61").toSendFailure().reason)
        assertEquals(UiText(Res.string.error_slowmode_wait_minutes, 3), failed("SLOWMODE_WAIT_121").toSendFailure().reason)
    }

    @Test
    fun jinyOdesilatelAZahozenaOdpovedOpakovaniNebrani() {
        // Obojí udělá TDLib při opakování sám.
        assertTrue(failed(needAnotherSender = true).toSendFailure().canRetry)
        assertTrue(failed(needDropReply = true).toSendFailure().canRetry)
    }

    @Test
    fun jinaCitaceAHvezdyOpakovaniBrani() {
        // Výběr citace ani placené zprávy Plume nemá, server by zprávu odmítl znovu.
        assertFalse(failed(needAnotherReplyQuote = true).toSendFailure().canRetry)
        assertFalse(failed(stars = 10).toSendFailure().canRetry)
        assertFalse(failed(canRetry = false).toSendFailure().canRetry)
    }

    @Test
    fun pribrzdeneNahravaniJdePoslatZnovuIKdyzHoTdlibOdmita() {
        // TDLib u nahrávání přepíše kód 429 na 400, a opakování pak nepovolí.
        val upload = failed("Too Many Requests: retry after 15", canRetry = false)
        assertTrue(upload.toSendFailure(canSendAgain = true).canRetry)
        assertFalse(upload.toSendFailure(canSendAgain = false).canRetry)
        assertEquals(UiText(Res.string.conversation_send_failed_upload_limit), upload.toSendFailure(canSendAgain = true).retryReason)
        // Skutečná 429 bez opakování je třeba přeposlaná zpráva, jiná chyba 400 není limit.
        assertFalse(failed("Too Many Requests: retry after 15", canRetry = false, code = 429).toSendFailure(canSendAgain = true).canRetry)
        assertFalse(failed("FILE_PARTS_INVALID", canRetry = false).toSendFailure(canSendAgain = true).canRetry)
    }

    @Test
    fun souborSeSloziZnovuZTehozSouboruISPopiskem() {
        val caption = FormattedText(text = "Smlouva", entities = emptyArray())
        val content = MessageDocument(
            document = Document(
                fileName = "smlouva.pdf",
                mimeType = "application/pdf",
                minithumbnail = null,
                thumbnail = null,
                document = File(
                    id = 42,
                    size = 10,
                    expectedSize = 10,
                    local = LocalFile("", false, false, false, false, 0, 0, 0),
                    remote = RemoteFile("", "", false, false, 0),
                ),
            ),
            caption = caption,
        )
        val again = assertIs<InputMessageDocument>(content.toUploadAgain(selfDestructType = null))
        assertEquals(42, assertIs<InputFileId>(again.document.document).id)
        assertEquals("Smlouva", again.caption?.text)
        // Bez rozpoznávání typu: video poslané jako soubor zůstane souborem.
        assertTrue(again.document.disableContentTypeDetection)
    }

    @Test
    fun duvodUVyzvyJenKdyzHoZname() {
        assertEquals(
            UiText(Res.string.conversation_send_failed_too_old),
            failed("Message is too old to be re-sent automatically").toSendFailure().retryReason,
        )
        assertNull(failed("SOMETHING_NEW").toSendFailure().retryReason)
        // Znovu poslat nejde: důvod řekne až ťuknutí.
        assertNull(failed("SLOWMODE_WAIT_30", canRetry = false).toSendFailure().retryReason)
    }

    @Test
    fun neznamaHlaskaSeUzivateliNeukaze() {
        assertEquals(UiText(Res.string.conversation_send_failed_unknown), failed("SOMETHING_NEW").toSendFailure().reason)
    }
}
