package eu.tintera.plume.core.stories

import eu.tintera.plume.core.telegram.MessageMedia
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Přepnutí reakce na příběh (`toggleStoryReaction`) — telefon i televize. */
class StoryReactionsTest {

    private val key = StoryKey(posterChatId = 1, storyId = 7)

    private fun state(chosen: String? = null) = StoriesState(
        pages = mapOf(
            key to MessageMedia.Story(
                posterChatId = 1,
                storyId = 7,
                posterName = "Jana",
                content = null,
                caption = "",
                isLive = false,
                isAvailable = true,
                viaMention = false,
                chosenReaction = chosen,
            ),
        ),
    )

    /** Reakce je na příběhu vidět hned při volbě, ještě než odeslání vůbec začne. */
    @Test
    fun reakceSeUkazeHned() = runTest {
        var current = state()
        var sent: String? = null
        toggleStoryReaction(this, key, "👍", { current }, { current = it(current) }, { sent = it; Result.success(Unit) }, {})
        assertEquals("👍", current.pages[key]?.chosenReaction)
        assertNull(sent, "odeslání ještě neběželo")
        advanceUntilIdle()
        assertEquals("👍", sent)
    }

    /** Táž reakce podruhé ji sundá a serveru jde `null`. */
    @Test
    fun tazReakceJiSunda() = runTest {
        var current = state(chosen = "👍")
        var sent: String? = "nic"
        toggleStoryReaction(this, key, "👍", { current }, { current = it(current) }, { sent = it; Result.success(Unit) }, {})
        advanceUntilIdle()
        assertNull(sent)
        assertNull(current.pages[key]?.chosenReaction)
    }

    /** Nezdar na serveru vrátí předchozí reakci a ohlásí chybu volajícímu. */
    @Test
    fun nezdarVratiPredchoziReakci() = runTest {
        var current = state(chosen = "❤")
        var failure: Throwable? = null
        toggleStoryReaction(this, key, "👍", { current }, { current = it(current) }, { Result.failure(IllegalStateException("x")) }, { failure = it })
        advanceUntilIdle()
        assertEquals("❤", current.pages[key]?.chosenReaction)
        assertNotNull(failure)
    }
}
