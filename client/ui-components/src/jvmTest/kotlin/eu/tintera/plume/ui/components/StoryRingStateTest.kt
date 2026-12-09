package eu.tintera.plume.ui.components

import eu.tintera.plume.core.telegram.ActiveStories
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.StoryListKind
import eu.tintera.plume.core.telegram.StoryRef
import kotlin.test.Test
import kotlin.test.assertEquals

class StoryRingStateTest {

    private fun stories(maxRead: Int, vararg refs: StoryRef) = ActiveStories(
        chatId = 1, title = "A", avatarFileId = null, kind = ChatKind.Private, list = StoryListKind.Main,
        order = 0, maxReadStoryId = maxRead, stories = refs.toList(),
    )

    @Test
    fun nezhlédnutéJsouNovějšíNežPosledníPřečtený() {
        val ring = stories(maxRead = 2, StoryRef(1, 0), StoryRef(2, 0), StoryRef(3, 0, isForCloseFriends = true)).storyRingState()
        assertEquals(StoryRingState(total = 3, unread = 1, closeFriends = true), ring)
    }

    @Test
    fun skrytýAutorJeTichý() {
        val ring = stories(maxRead = 0, StoryRef(1, 0, isForCloseFriends = true)).storyRingState(quiet = true)
        assertEquals(StoryRingState(total = 1, unread = 0, closeFriends = false), ring)
    }

    @Test
    fun skrytýAutorJeTichýJenMimoArchiv() {
        val hidden = stories(maxRead = 0, StoryRef(1, 0)).copy(list = StoryListKind.Archive)
        assertEquals(0, hidden.storyRingStateIn(ChatFolder.Main).unread)
        assertEquals(1, hidden.storyRingStateIn(ChatFolder.Archive).unread)
        assertEquals(1, stories(maxRead = 0, StoryRef(1, 0)).storyRingStateIn(ChatFolder.Main).unread)
    }
}
