package eu.tintera.plume.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MessageTextTest {

    private val link = Color.Blue
    private val text = Color.Black

    private fun build(value: String, vararg entities: MessageEntity, handlers: TextLinkHandlers = TextLinkHandlers(), markInert: Boolean = false, revealed: Boolean = false) =
        buildMessageText(value, entities.toList(), linkColor = link, overlayColor = text, spoilersRevealed = revealed, handlers = handlers, markInertEntities = markInert)

    @Test
    fun odkazBezObsluhyJenVypadáJakoOdkaz() {
        val built = build("viz t.me/x", MessageEntity(4, 6, MessageEntityType.Link("https://t.me/x")))
        assertTrue(built.getLinkAnnotations(0, built.length).isEmpty())
        val style = built.spanStyles.single()
        assertEquals(link, style.item.color)
        assertEquals(TextDecoration.Underline, style.item.textDecoration)
    }

    @Test
    fun odkazSObsluhouJeKlikatelný() {
        var opened: String? = null
        val built = build("viz t.me/x", MessageEntity(4, 6, MessageEntityType.Link("https://t.me/x")), handlers = TextLinkHandlers(onLink = { opened = it }))
        val annotation = built.getLinkAnnotations(0, built.length).single().item as LinkAnnotation.Url
        annotation.linkInteractionListener?.onClick(annotation)
        assertEquals("https://t.me/x", opened)
    }

    @Test
    fun neklikatelnáZmínkaJeObyčejnýText() {
        val mention = MessageEntity(0, 5, MessageEntityType.Mention("jana"))
        assertTrue(build("@jana", mention).spanStyles.isEmpty())
        assertEquals(link, build("@jana", mention, markInert = true).spanStyles.single().item.color)
    }

    @Test
    fun zakrytýSpoilerJeNečitelnýIBezObsluhy() {
        val built = build("tajné", MessageEntity(0, 5, MessageEntityType.Spoiler))
        val style = built.spanStyles.single().item
        assertEquals(Color.Transparent, style.color)
        assertEquals(text, style.background)
    }

    @Test
    fun rozsahMimoTextSeOřízne() {
        val built = build("ab", MessageEntity(1, 10, MessageEntityType.Bold))
        assertEquals(1, built.spanStyles.single().start)
        assertEquals(2, built.spanStyles.single().end)
    }
}
