package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatInfo
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Kdo reagoval (`showsReactors`, `namesReactors`) — telefon i televize. */
class ReactorRulesTest {

    private fun info(group: Boolean = false, channel: Boolean = false, direct: Boolean = false) = ChatInfo(
        id = 1,
        title = "Chat",
        lastReadOutboxMessageId = 0,
        lastReadInboxMessageId = 0,
        unreadCount = 0,
        avatarFileId = null,
        isGroup = group,
        isChannel = channel,
        isSavedMessages = false,
        draftText = null,
        draftReplyToMessageId = null,
        isDirectMessages = direct,
    )

    /** V kanálu jsou reakce anonymní: seznam se nenabízí; ve skupině a soukromém chatu ano. */
    @Test
    fun seznamReagujicichMimoKanal() {
        assertFalse(info(group = true, channel = true).showsReactors)
        assertTrue(info(group = true).showsReactors)
        assertTrue(info().showsReactors)
        // Dokud se informace o chatu nenačtou, nabízí se.
        assertTrue((null as ChatInfo?).showsReactors)
    }

    /** Jména u reakcí jen ve skupině, ne v soukromém chatu, kanálu ani přímých zprávách kanálu. */
    @Test
    fun jmenaJenVeSkupine() {
        assertTrue(info(group = true).namesReactors)
        assertFalse(info().namesReactors)
        assertFalse(info(group = true, channel = true).namesReactors)
        assertFalse(info(group = true, direct = true).namesReactors)
        assertFalse((null as ChatInfo?).namesReactors)
    }
}
