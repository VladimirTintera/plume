package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Rozložení témat z příznaků supergroupy ([forumLayout]). */
class ForumLayoutTest {

    @Test
    fun bezTematNeniRozlozeni() {
        assertNull(forumLayout(isForum = false, hasForumTabs = true, hasForumSidebar = true))
    }

    @Test
    fun seznamZalozkyAPanel() {
        assertEquals(ForumLayout.List, forumLayout(isForum = true, hasForumTabs = false, hasForumSidebar = false))
        assertEquals(ForumLayout.Tabs, forumLayout(isForum = true, hasForumTabs = true, hasForumSidebar = false))
        assertEquals(ForumLayout.Sidebar, forumLayout(isForum = true, hasForumTabs = false, hasForumSidebar = true))
    }

    /** Server nastavuje záložky spolu s panelem; kdyby je TDLib neschovala, vyhraje panel. */
    @Test
    fun panelMaPrednostPredZalozkami() {
        assertEquals(ForumLayout.Sidebar, forumLayout(isForum = true, hasForumTabs = true, hasForumSidebar = true))
    }
}
