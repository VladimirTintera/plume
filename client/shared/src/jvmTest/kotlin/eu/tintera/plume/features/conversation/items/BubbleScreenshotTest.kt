package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.core.telegram.MessageTimeline
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ForwardOrigin
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.features.conversation.ConversationState
import eu.tintera.plume.screenshots.BothThemes
import eu.tintera.plume.screenshots.assertScreenshot
import kotlin.test.Test

/**
 * Snímky bublin telefonu: zprávy projdou skutečným builderem ([conversationItems]) a kreslí je
 * bloky konverzace ([ConversationItemContent]) v obráceném `LazyColumn` jako na obrazovce —
 * tvar bubliny v bloku, barvy stran, jméno a tvář ve skupině, hlavička karty (citace, přeposlání),
 * formátování textu a odznak doručení. Obrazovka ani ViewModel ve hře nejsou ([StillItemScope]).
 *
 * **Bez předělů dne a času**: datum se píše vůči dnešku („Dnes", „Včera") a čas v pásmu systému,
 * takže by se snímek měnil s datem a strojem. Předěly hlídá `ConversationItemsTest`.
 */
class BubbleScreenshotTest {

    /**
     * Soukromý chat: bloky obou stran, dlouhý text, odesílaná, odeslaná a přečtená zpráva —
     * u přečtené odznak, jako po ťuknutí na ni (`readReceiptFor`).
     */
    @Test
    fun privateChat() = assertConversation(
        name = "bubbles-private",
        info = info(),
        height = 440.dp,
        // Od nejnovější, jako v obráceném seznamu.
        message(8, outgoing = true, text = "Sending now", sendState = SendState.Sending),
        message(7, outgoing = true, text = "Sent, not read yet"),
        message(6, outgoing = true, text = "Great, see you there"),
        message(5, text = "A longer message that wraps onto several lines, so the bubble reaches its maximum width"),
        message(4, text = "Are you coming tonight?"),
        message(3, text = "Hi"),
        message(2, outgoing = true, text = "Read message"),
        message(1, outgoing = true, text = "Hello"),
        lastRead = 6,
        readReceipt = 6,
    )

    /** Skupina: jméno a tvář u prvního bloku, citace, přeposlání, upravená zpráva. */
    @Test
    fun groupChat() = assertConversation(
        name = "bubbles-group",
        info = info(isGroup = true),
        height = 510.dp,
        message(6, outgoing = true, text = "Thanks, both of you", replyTo = 4),
        message(5, senderId = 3, sender = "Petr Svoboda", text = "This was shared in another chat", forwardedFrom = "Plume news"),
        message(4, senderId = 3, sender = "Petr Svoboda", text = "I can bring the projector"),
        message(3, senderId = 2, sender = "Jana Nováková", text = "Edited: the meeting moved to Friday", edited = true),
        message(2, senderId = 2, sender = "Jana Nováková", text = "Welcome to the group", replyTo = 1),
        message(1, outgoing = true, text = "Who is in for Thursday?"),
        lastRead = 6,
    )

    /** Formátování textu v bublinách obou stran: tučné, kurzíva, kód, odkaz, citace v textu. */
    @Test
    fun formattedText() = assertConversation(
        name = "bubbles-formatting",
        info = info(),
        height = 250.dp,
        formatted(2, outgoing = true),
        formatted(1, outgoing = false),
        lastRead = 2,
    )

    private fun assertConversation(
        name: String,
        info: ChatInfo,
        height: Dp,
        vararg messages: ChatMessage,
        lastRead: Long,
        readReceipt: Long? = null,
    ) = assertScreenshot(name) {
        BothThemes {
            val state = ConversationState(
                timeline = MessageTimeline(messages = messages.toList()),
                info = info,
                // Builder čte přečtení ze stavu, ne z `ChatInfo`; dokud je `null`, odznaky se nekreslí.
                lastReadOutboxMessageId = lastRead,
                readReceiptFor = readReceipt,
            )
            Conversation(state, height)
        }
    }

    @Composable
    private fun Conversation(state: ConversationState, height: Dp) {
        val items = remember(state) { conversationItems(state).filterNot { it is DayDividerItem || it is TimeDividerItem } }
        val scope = remember { StillItemScope(CHAT_ID) }
        // Rozestup uvnitř skupiny dává na obrazovce seznam (`ConversationContent`), ne bublina —
        // bez něj by na sebe bubliny jednoho bloku na snímku dosedly.
        LazyColumn(
            Modifier.size(width = WIDTH, height = height),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(MESSAGE_SPACING),
        ) {
            items(items, key = { it.key }, contentType = { it.contentType }) { item -> ConversationItemContent(item, scope) }
        }
    }

    private fun info(isGroup: Boolean = false) = ChatInfo(
        id = CHAT_ID,
        title = if (isGroup) "Weekend trip" else "Jana Nováková",
        lastReadOutboxMessageId = 0L,
        lastReadInboxMessageId = 0L,
        unreadCount = 0,
        avatarFileId = null,
        isGroup = isGroup,
        isChannel = false,
        isSavedMessages = false,
        draftText = null,
        draftReplyToMessageId = null,
    )

    private fun message(
        id: Long,
        text: String,
        outgoing: Boolean = false,
        senderId: Long = if (outgoing) SELF_ID else 2L,
        sender: String? = null,
        sendState: SendState? = if (outgoing) SendState.Sent else null,
        replyTo: Long? = null,
        forwardedFrom: String? = null,
        edited: Boolean = false,
        entities: List<MessageEntity> = emptyList(),
    ) = ChatMessage(
        id = id,
        isOutgoing = outgoing,
        senderName = sender,
        senderAvatarFileId = null,
        senderId = senderId,
        text = text,
        entities = entities,
        media = null,
        linkPreview = null,
        reactions = emptyList(),
        sendState = sendState,
        replyToMessageId = replyTo,
        isService = false,
        // Minuta mezi zprávami: bloky se nepřeruší časovým předělem.
        timestamp = BASE_TIME + id.toInt() * 60,
        isEdited = edited,
        forwardOrigin = forwardedFrom?.let { ForwardOrigin.Hidden(it) },
    )

    private fun formatted(id: Long, outgoing: Boolean): ChatMessage {
        val text = "Bold, italic and code\nwith a link to plume.example\nQuoted line in the text"
        fun span(part: String, type: MessageEntityType) = MessageEntity(offset = text.indexOf(part), length = part.length, type = type)
        return message(
            id = id,
            outgoing = outgoing,
            text = text,
            entities = listOf(
                span("Bold", MessageEntityType.Bold),
                span("italic", MessageEntityType.Italic),
                span("code", MessageEntityType.Code()),
                span("plume.example", MessageEntityType.Link("https://plume.example")),
                span("Quoted line in the text", MessageEntityType.Quote(expandable = false)),
            ),
        )
    }

    private companion object {
        const val CHAT_ID = 100L
        const val SELF_ID = 1L

        /** Pevný čas (14. 11. 2023, poledne UTC): nic se nepočítá vůči dnešku. */
        const val BASE_TIME = 1_699_963_200

        /** Šířka telefonu; zpráva má nejvýš podíl řádku (`MESSAGE_MAX_WIDTH_FRACTION`). */
        val WIDTH = 360.dp
    }
}
