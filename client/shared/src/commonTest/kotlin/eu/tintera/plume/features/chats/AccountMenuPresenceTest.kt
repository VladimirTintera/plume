package eu.tintera.plume.features.chats

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Podmíněné položky menu účtu ([AccountMenuPresence.places]). */
class AccountMenuPresenceTest {

    private val navigation = ChatListNavigation(onChatClick = {}, onForumClick = {}, onMessageClick = { _, _, _ -> }, onOpenArchive = {})

    @Test
    fun polozkaBezObsahuChybi() {
        val places = AccountMenuPresence(lockedChats = false, communities = true, bots = false).places(navigation)
        assertNull(places.lockedChats)
        assertNotNull(places.communities)
        assertNull(places.bots)
    }

    @Test
    fun vlastniBotiUkazouMojeBoty() {
        assertNotNull(AccountMenuPresence(lockedChats = false, communities = false, bots = true).places(navigation).bots)
    }
}
