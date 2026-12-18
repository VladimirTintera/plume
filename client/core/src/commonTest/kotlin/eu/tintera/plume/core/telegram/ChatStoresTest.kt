package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.ui.UiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatStoresTest {

    private val stores = ChatStores()

    @Test
    fun lastMessageProcessedBeforeTheChatIsKeptOnTheSnapshot() {
        // Startovní pořadí: `UpdateChatLastMessage` se zpracoval dřív, než se zapsal snímek
        // z `UpdateNewChat`, který poslední zprávu ještě nemá. Dřív se update zahodil.
        stores.lastMessage.set(1, storedMessage(id = 10, text = "ahoj"))
        assertNull(stores.compose(1), "bez snímku se řádek neskládá")

        stores.fill(storedSnapshot(storedChat(id = 1)))

        val row = stores.compose(1)!!
        assertEquals(UiText.Raw("ahoj"), row.lastMessagePreview)
        assertEquals(10L, row.lastMessageId)
        assertEquals(100, row.lastMessageTimestamp)
    }

    @Test
    fun staleSnapshotDoesNotRollBackUpdates() {
        stores.fill(storedSnapshot(storedChat(id = 1, title = "Starý", unread = 3)))
        stores.unread.set(1, 0)
        stores.title.set(1, "Nový")

        // Seed čtený přes desítky dotazů: pořád nepřečtený a se starým jménem.
        stores.fill(storedSnapshot(storedChat(id = 1, title = "Starý", unread = 3)))

        val row = stores.compose(1)!!
        assertEquals("Nový", row.title)
        assertEquals(0, row.unreadCount)
    }

    @Test
    fun snapshotFillsWhatNoUpdateTouched() {
        stores.title.set(1, "Z updatu")
        stores.fill(storedSnapshot(storedChat(id = 1, title = "Ze snímku", unread = 4, muted = true)))

        val row = stores.compose(1)!!
        assertEquals("Z updatu", row.title)
        assertEquals(4, row.unreadCount)
        assertTrue(row.isMuted)
    }

    @Test
    fun muteFollowingTheScopeComesFromSnapshotAndUpdate() {
        stores.fill(storedSnapshot(storedChat(id = 1).copy(muteIsDefault = true)))
        assertTrue(stores.compose(1)!!.muteIsDefault)

        // Uživatel kanál výslovně ztlumil: už nejede podle rozsahu.
        stores.muted.set(1, ChatMute(isMuted = true, isDefault = false))
        val row = stores.compose(1)!!
        assertTrue(row.isMuted)
        assertFalse(row.muteIsDefault)
    }

    @Test
    fun clearedHistoryIsNotRefilledBySnapshot() {
        stores.lastMessage.set(1, LastMessage.None)
        stores.fill(storedSnapshot(storedChat(id = 1, last = storedMessage(id = 10, text = "smazaná"))))

        assertNull(stores.compose(1)!!.lastMessagePreview)
    }

    @Test
    fun secretChatStateShowsOnlyWithoutMessage() {
        val state = UiText.Raw("Čeká na připojení")
        stores.fill(ChatSnapshot(storedChat(id = 1, secret = true), secretState = state))
        assertEquals(state, stores.compose(1)!!.lastMessagePreview)

        stores.lastMessage.set(1, storedMessage(id = 10, text = "ahoj"))
        assertEquals(UiText.Raw("ahoj"), stores.compose(1)!!.lastMessagePreview)
    }

    @Test
    fun sendConfirmationChangesOnlyTheMessageBeingSent() {
        stores.fill(storedSnapshot(storedChat(id = 1, last = storedMessage(id = 10, text = "ahoj", sendState = SendState.Sending))))

        stores.lastMessage.update(1) { it.sent(oldMessageId = 9, newId = 99, state = SendState.Sent) }
        assertEquals(10L, stores.compose(1)!!.lastMessageId)

        stores.lastMessage.update(1) { it.sent(oldMessageId = 10, newId = 11, state = SendState.Sent) }
        val row = stores.compose(1)!!
        assertEquals(11L, row.lastMessageId)
        assertEquals(SendState.Sent, row.lastMessageSendState)
    }

    @Test
    fun unreadCountersWriteTheirOwnStores() {
        stores.fill(storedSnapshot(storedChat(id = 1)))
        UnreadCounter.Mentions(2).storeIn(stores, 1)
        UnreadCounter.Reactions(3).storeIn(stores, 1)

        val row = stores.compose(1)!!
        assertEquals(2, row.unreadMentionCount)
        assertEquals(3, row.unreadReactionCount)
        assertEquals(0, row.unreadPollVoteCount)
    }

    @Test
    fun unknownPresenceLeavesRoomForLaterSnapshot() {
        stores.fill(storedSnapshot(storedChat(id = 1)))
        stores.fill(storedSnapshot(storedChat(id = 1, presence = Presence.Online)))

        assertEquals(Presence.Online, stores.compose(1)!!.presence)
    }

    @Test
    fun onlyRealChangesMarkTheChat() {
        stores.fill(storedSnapshot(storedChat(id = 1, title = "Jana")))
        assertEquals(setOf(1L), stores.takeDirty())

        stores.title.set(1, "Jana")
        stores.title.fill(1, "Jiná")
        assertTrue(stores.takeDirty().isEmpty())

        stores.positions.apply(PositionChange(1, emptyList()))
        assertTrue(stores.takeDirty().isEmpty())
    }

    @Test
    fun activityExpiryClearsOnlyTheSameActivity() {
        stores.activity.set(1, ChatActivity.Typing)
        stores.activity.update(1) { if (it == ChatActivity.RecordingVoice) null else it }
        assertEquals(ChatActivity.Typing, stores.activity[1])

        stores.activity.update(1) { if (it == ChatActivity.Typing) null else it }
        assertNull(stores.activity[1])
    }
}

internal fun storedMessage(
    id: Long,
    text: String,
    sendState: SendState? = null,
) = LastMessage.None.copy(
    preview = UiText.Raw(text),
    timestamp = 100,
    id = id,
    outgoing = sendState != null,
    sendState = sendState,
)

internal fun storedSnapshot(summary: ChatSummary) = ChatSnapshot(summary, secretState = null)

internal fun storedChat(
    id: Long,
    title: String = "Chat $id",
    unread: Int = 0,
    muted: Boolean = false,
    secret: Boolean = false,
    presence: Presence? = null,
    last: LastMessage = LastMessage.None,
) = ChatSummary(
    id = id,
    title = title,
    unreadCount = unread,
    lastMessagePreview = null,
    isPinned = false,
    order = 0,
    avatarFileId = null,
    isMuted = muted,
    isMarkedAsUnread = false,
    kind = ChatKind.Private,
    isSecret = secret,
    lastMessageTimestamp = null,
    presence = presence,
    activity = null,
    draft = null,
).withLastMessage(last)
