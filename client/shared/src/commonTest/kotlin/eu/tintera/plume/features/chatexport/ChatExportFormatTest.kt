package eu.tintera.plume.features.chatexport

import eu.tintera.plume.core.telegram.ForwardOrigin
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.testMessage
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatExportFormatTest {

    private val zone = TimeZone.UTC

    private fun parse(message: ExportMessage): JsonObject = Json.parseToJsonElement(messageJson(message, zone)).jsonObject

    @Test
    fun peerIdsFollowTelegramDesktop() {
        assertEquals("user42", peerJsonId(42))
        assertEquals("channel1234567890", peerJsonId(-1_001_234_567_890))
        assertEquals("chat987", peerJsonId(-987))
        assertEquals(1_234_567_890, chatJsonId(-1_001_234_567_890))
        assertEquals(42, chatJsonId(42))
    }

    @Test
    fun messageIdsAreServerNumbers() {
        assertEquals(1, serverMessageId(1_048_576))
        assertEquals(91, serverMessageId(91L shl 20))
        assertEquals(5, serverMessageId(5), "místní zpráva bez posunu zůstane")
        val reply = testMessage(3L shl 20).copy(replyToMessageId = 2L shl 20, isOutgoing = true, senderId = -1_000_000_000_123)
            .toExportMessage(from = "Já", description = null, mediaLabel = null, photo = null, myUserId = 77)
        val json = parse(reply)
        assertEquals(3, json.getValue("id").jsonPrimitive.content.toInt())
        assertEquals(2, json.getValue("reply_to_message_id").jsonPrimitive.content.toInt())
        assertEquals("user77", json.getValue("from_id").jsonPrimitive.content, "vlastní zpráva nese účet, ne chat")
    }

    @Test
    fun plainMessageHasStringText() {
        val message = testMessage(1_700_000_000, text = "Ahoj").copy(senderId = 5, isEdited = true, editDate = 1_700_000_060)
            .toExportMessage(from = "Jana", description = null, mediaLabel = null, photo = null)
        val json = parse(message)
        assertEquals("message", json.getValue("type").jsonPrimitive.content)
        assertEquals("2023-11-14T22:13:20", json.getValue("date").jsonPrimitive.content)
        assertEquals("1700000000", json.getValue("date_unixtime").jsonPrimitive.content)
        assertEquals("2023-11-14T22:14:20", json.getValue("edited").jsonPrimitive.content)
        assertEquals("Jana", json.getValue("from").jsonPrimitive.content)
        assertEquals("user5", json.getValue("from_id").jsonPrimitive.content)
        assertEquals(JsonPrimitive("Ahoj"), json.getValue("text"))
        assertEquals("plain", json.getValue("text_entities").jsonArray.single().jsonObject.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun formattedTextIsArrayWithEntities() {
        val text = "Viz web tady"
        val entities = listOf(
            MessageEntity(4, 3, MessageEntityType.Link("https://example.com")),
            MessageEntity(4, 3, MessageEntityType.Bold),
            MessageEntity(8, 4, MessageEntityType.Italic),
        )
        val message = testMessage(1, text = text).copy(entities = entities)
            .toExportMessage(from = "Jana", description = null, mediaLabel = null, photo = null)
        val json = parse(message)
        val parts = json.getValue("text").jsonArray
        assertEquals(JsonPrimitive("Viz "), parts[0])
        val link = parts[1].jsonObject
        assertEquals("text_link", link.getValue("type").jsonPrimitive.content, "odkaz má přednost před tučným")
        assertEquals("https://example.com", link.getValue("href").jsonPrimitive.content)
        assertEquals("italic", parts[3].jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals(4, json.getValue("text_entities").jsonArray.size)
    }

    @Test
    fun runsSplitOverlappingEntities() {
        val runs = textRuns(
            "abcdef",
            listOf(MessageEntity(0, 4, MessageEntityType.Bold), MessageEntity(2, 4, MessageEntityType.Italic), MessageEntity(5, 10, MessageEntityType.Underline)),
        )
        assertEquals(listOf("ab", "cd", "e", "f"), runs.map { it.text })
        assertEquals(listOf(MessageEntityType.Bold, MessageEntityType.Italic), runs[1].entities)
        assertEquals(listOf(MessageEntityType.Italic, MessageEntityType.Underline), runs[3].entities, "entita přes konec textu se ořízne")
    }

    @Test
    fun photoServiceAndReactions() {
        val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 2, width = 800, height = 600)
        val withPhoto = testMessage(10, text = "").copy(
            media = photo,
            reactions = listOf(MessageReaction("👍", 3, isChosen = false)),
            forwardOrigin = ForwardOrigin.User(1, "Petr"),
        ).toExportMessage(from = "Já", description = null, mediaLabel = "Fotka", photo = ExportPhoto("photos/p.jpg", 800, 600))
        val json = parse(withPhoto)
        assertEquals("photos/p.jpg", json.getValue("photo").jsonPrimitive.content)
        assertEquals("Petr", json.getValue("forwarded_from").jsonPrimitive.content)
        assertEquals("👍", json.getValue("reactions").jsonArray.single().jsonObject.getValue("emoji").jsonPrimitive.content)

        val missing = withPhoto.copy(photo = ExportPhoto(null, 800, 600))
        assertEquals(FILE_NOT_INCLUDED, parse(missing).getValue("photo").jsonPrimitive.content)

        val service = testMessage(11, text = "").copy(isService = true)
            .toExportMessage(from = "Jana", description = "Jana vytvořila skupinu", mediaLabel = null, photo = null)
        val serviceJson = parse(service)
        assertEquals("service", serviceJson.getValue("type").jsonPrimitive.content)
        assertEquals("Jana", serviceJson.getValue("actor").jsonPrimitive.content)
        assertEquals(JsonPrimitive("Jana vytvořila skupinu"), serviceJson.getValue("text"))
    }

    @Test
    fun documentIsJsonValid() {
        val messages = (1L..3L).map { testMessage(it).toExportMessage(from = "A", description = null, mediaLabel = null, photo = null) }
        val root = Json.parseToJsonElement(exportJsonDocument(ExportChat(-1_000_000_000_777, "Skupina \"X\"", ExportChatType.Group), messages, zone)).jsonObject
        assertEquals("Skupina \"X\"", root.getValue("name").jsonPrimitive.content)
        assertEquals("private_group", root.getValue("type").jsonPrimitive.content)
        assertEquals(777, root.getValue("id").jsonPrimitive.content.toInt())
        assertEquals(3, (root.getValue("messages") as JsonArray).size)
    }

    @Test
    fun htmlEscapesAndBlocksScriptLinks() {
        val html = textHtml(
            "<b>klik</b> sem",
            listOf(MessageEntity(12, 3, MessageEntityType.Link("javascript:alert(1)")), MessageEntity(0, 4, MessageEntityType.Bold)),
        )
        assertTrue(html.startsWith("<b>&lt;b&gt;k</b>lik&lt;/b&gt;"), html)
        assertFalse("javascript" in html, "nebezpečný odkaz z cizí zprávy se nevloží")
        assertTrue("<a href=\"https://example.com\"" in textHtml("x", listOf(MessageEntity(0, 1, MessageEntityType.Link("example.com")))))
    }

    @Test
    fun archiveNameIsSafe() {
        assertEquals("Jana a b 2023-11-14.zip", archiveName("Jana: a/b", 1_700_000_000, zone))
        assertEquals("Chat 2023-11-14.zip", archiveName("  ", 1_700_000_000, zone))
    }
}
