package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Témata v chatu s botem: rozložení, práva, akce a kam vede ťuknutí v seznamu chatů. */
class BotTopicsTest {

    @Test
    fun botBezTematNemaRozlozeni() {
        // Panel bez témat TDLib neposílá (zahodí ho s chybou v logu), a kdyby, nic neznamená.
        assertNull(botForumLayout(hasTopics = false, hasTopicSidebar = true))
        assertNull(botForumLayout(hasTopics = false, hasTopicSidebar = false))
    }

    /** Bez panelu seznam, ne záložky: TDLib bota vede jako záložky, ty ale Plume nekreslí. */
    @Test
    fun botSPanelemABezNej() {
        assertEquals(ForumLayout.Sidebar, botForumLayout(hasTopics = true, hasTopicSidebar = true))
        assertEquals(ForumLayout.List, botForumLayout(hasTopics = true, hasTopicSidebar = false))
    }

    @Test
    fun zakladatAMazatJenKdyzToBotDovoli() {
        assertEquals(TopicRights(canCreate = true, canDeleteAny = true, inBotChat = true), botTopicRights(allowsUsersToCreateTopics = true))
        assertEquals(TopicRights(inBotChat = true), botTopicRights(allowsUsersToCreateTopics = false))
    }

    @Test
    fun vChatuSBotemSeNeuzaviraAleSmiPripnout() {
        val actions = topicActions(topic(isOwn = true), botTopicRights(allowsUsersToCreateTopics = true))
        assertTrue(actions.pin)
        assertFalse(actions.close)
        assertTrue(actions.rename)
        assertTrue(actions.delete)
        assertFalse(actions.hideGeneral)
    }

    /** Vlastní téma bez svolení bota smazat nejde — o mazání rozhoduje bot, ne autorství. */
    @Test
    fun vlastniTemaBezSvoleniBotaNesmazes() {
        val actions = topicActions(topic(isOwn = true), botTopicRights(allowsUsersToCreateTopics = false))
        assertFalse(actions.delete)
        assertTrue(actions.rename)
        // Témata založená botem uživatel nepřejmenuje.
        assertFalse(topicActions(topic(isOwn = false), botTopicRights(allowsUsersToCreateTopics = true)).rename)
    }

    @Test
    fun pripnutaVChatuSBotemJdePreskladat() {
        val pinned = listOf(topic(id = 1, pinned = true), topic(id = 2, pinned = true))
        assertTrue(canReorderPinned(pinned, botTopicRights(allowsUsersToCreateTopics = false)))
        assertFalse(canReorderPinned(pinned, TopicRights()))
    }

    @Test
    fun botBezPaneluSeOteviraSeznamemTemat() {
        assertTrue(summary(ChatKind.Private, isForum = true, botTopicSidebar = false).opensAsTopics)
        assertFalse(summary(ChatKind.Private, isForum = true, botTopicSidebar = true).opensAsTopics)
        assertFalse(summary(ChatKind.Private, isForum = false, botTopicSidebar = false).opensAsTopics)
    }

    /** `viewAsTopics` od TDLib je u bota vždycky `false` a o otevření nerozhoduje. */
    @Test
    fun uBotaSeViewAsTopicsNepouziva() {
        assertTrue(summary(ChatKind.Private, isForum = true, viewAsTopics = false).opensAsTopics)
        // Skupina se dál řídí volbou účtu.
        assertFalse(summary(ChatKind.Group, isForum = true, viewAsTopics = false).opensAsTopics)
        assertTrue(summary(ChatKind.Group, isForum = true, viewAsTopics = true).opensAsTopics)
    }

    private fun topic(id: Int = 7, isOwn: Boolean = false, pinned: Boolean = false) = ForumTopic(
        chatId = 8875105705,
        id = id,
        name = "Vlákno",
        icon = TopicIcon(color = TOPIC_COLORS.first(), customEmojiId = null),
        isGeneral = false,
        isClosed = false,
        isPinned = pinned,
        order = id.toLong(),
        isOwn = isOwn,
    )

    private fun summary(
        kind: ChatKind,
        isForum: Boolean,
        botTopicSidebar: Boolean = false,
        viewAsTopics: Boolean = false,
    ) = ChatSummary(
        id = 8875105705,
        title = "Bot",
        unreadCount = 0,
        lastMessagePreview = null,
        isPinned = false,
        order = 0,
        avatarFileId = null,
        isMuted = false,
        isMarkedAsUnread = false,
        kind = kind,
        lastMessageTimestamp = 0,
        lastMessageId = null,
        lastMessageOutgoing = false,
        lastMessageSendState = null,
        lastReadOutboxMessageId = 0,
        presence = null,
        activity = null,
        draft = null,
        isForum = isForum,
        botTopicSidebar = botTopicSidebar,
        viewAsTopics = viewAsTopics,
    )
}

/** Přečtení celého chatu rozdělené po tématech ([viewedByTopic]). */
class ViewedByTopicTest {

    @Test
    fun zpravyPoTematech() {
        val viewed = listOf(
            ViewedMessage(id = 10, topicId = 357, isOutgoing = false),
            ViewedMessage(id = 11, topicId = 400, isOutgoing = false),
            ViewedMessage(id = 12, topicId = 357, isOutgoing = true),
            ViewedMessage(id = 13, topicId = null, isOutgoing = false),
        )
        assertEquals(mapOf(357 to listOf(10L, 12L), 400 to listOf(11L)), viewedByTopic(viewed))
    }

    /** Téma jen s vlastními zprávami nic nepřečteného nemá; dotaz by byl navíc. */
    @Test
    fun temaJenSVlastnimiZpravamiSeNehlasi() {
        assertEquals(emptyMap(), viewedByTopic(listOf(ViewedMessage(id = 1, topicId = 357, isOutgoing = true))))
    }

    @Test
    fun zpravyMimoTemataSeTematumNehlasi() {
        assertEquals(emptyMap(), viewedByTopic(listOf(ViewedMessage(id = 1, topicId = null, isOutgoing = false))))
    }
}
