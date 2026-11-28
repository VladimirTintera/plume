package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatPoll
import eu.tintera.plume.core.telegram.PollRestriction
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.poll_kind_closed
import eu.tintera.plume.resources.poll_kind_public
import eu.tintera.plume.resources.poll_no_votes
import eu.tintera.plume.resources.poll_restricted_country
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BadgeAndAlbumRulesTest {

    @Test
    fun stropOdznaku() {
        assertEquals("120", unreadBadgeText(120))
        assertEquals("99+", unreadBadgeText(120, maxCount = 99))
        assertEquals("99", unreadBadgeText(99, maxCount = 99))
    }

    @Test
    fun albaJenZeSousedníchZpráv() {
        val a1 = testMessage(1, album = 7)
        val a2 = testMessage(2, album = 7)
        val other = testMessage(3)
        val a3 = testMessage(4, album = 7)
        assertEquals(listOf(listOf(a1, a2), listOf(other), listOf(a3)), groupAlbums(listOf(a1, a2, other, a3)))
        assertEquals(emptyList(), groupAlbums(emptyList()))
    }

    private fun poll(closed: Boolean = false, restriction: PollRestriction? = null) = ChatPoll(
        question = "?", options = emptyList(), totalVoters = 0, isAnonymous = false, multipleAnswers = false,
        allowsRevoting = false, isClosed = closed, canSeeResults = true, canGetVoters = false, restriction = restriction,
    )

    @Test
    fun podtitulAPočetAnkety() {
        assertEquals(UiText(Res.string.poll_kind_closed), poll(closed = true).subtitleText(nowSeconds = 0))
        assertEquals(UiText(Res.string.poll_kind_public), poll().subtitleText(nowSeconds = 0))
        assertEquals(UiText(Res.string.poll_no_votes), poll().votesText())
    }

    @Test
    fun omezeníJenKdyžHlasovatNejde() {
        assertEquals(Res.string.poll_restricted_country, poll(restriction = PollRestriction.CountryRestricted).restrictionText)
        assertNull(poll(restriction = PollRestriction.Closed).restrictionText)
        assertNull(poll().restrictionText)
    }
}
