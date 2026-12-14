package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.BOT_INVITE_LIMIT
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.FakeChatRepository
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bot_invite_failed
import eu.tintera.plume.resources.bot_invite_limit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Výběr lidí k pozvání k botovi ([BotInviteViewModel]). */
class BotInviteViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val botId = 500L

    private fun person(id: Long) = ChatSummary(
        id = id,
        title = "Člověk $id",
        unreadCount = 0,
        lastMessagePreview = null,
        isPinned = false,
        order = id,
        avatarFileId = null,
        isMuted = false,
        isMarkedAsUnread = false,
        kind = ChatKind.Private,
        lastMessageTimestamp = null,
        presence = null,
        activity = null,
        draft = null,
    )

    private class InvitingRepository(
        contacts: List<ChatSummary>,
        private val result: Result<Unit> = Result.success(Unit),
    ) : FakeChatRepository(contactsResult = Result.success(contacts)) {
        val invited = mutableListOf<Pair<Long, List<Long>>>()

        override suspend fun inviteUsersToBot(botUserId: Long, userIds: List<Long>): Result<Unit> {
            invited += botUserId to userIds
            return result
        }
    }

    @Test
    fun botSamNeniMeziKandidaty() = runTest {
        val repo = InvitingRepository(listOf(person(1), person(botId)))
        val viewModel = BotInviteViewModel(botId, repo)

        val state = viewModel.state.first { !it.loading }
        assertEquals(listOf(1L), state.contacts.map { it.id })
    }

    @Test
    fun jedenactyVybranyNeprojdeAHlasiStrop() = runTest {
        val people = (1L..BOT_INVITE_LIMIT + 1L).map(::person)
        val viewModel = BotInviteViewModel(botId, InvitingRepository(people))
        viewModel.state.first { !it.loading && it.contacts.size == people.size }

        people.forEach { viewModel.toggle(it.id) }
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(BOT_INVITE_LIMIT, state.selected.size)
        assertFalse(people.last().id in state.selected)
        assertEquals(UiText(Res.string.bot_invite_limit, BOT_INVITE_LIMIT), state.error)
    }

    @Test
    fun odznaceniUvolniMistoProDalsiho() = runTest {
        val people = (1L..BOT_INVITE_LIMIT + 1L).map(::person)
        val viewModel = BotInviteViewModel(botId, InvitingRepository(people))
        viewModel.state.first { !it.loading && it.contacts.size == people.size }

        people.take(BOT_INVITE_LIMIT).forEach { viewModel.toggle(it.id) }
        viewModel.toggle(people.first().id)
        viewModel.toggle(people.last().id)
        advanceUntilIdle()

        assertTrue(people.last().id in viewModel.state.value.selected)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun pozvaniPosleVybraneAOdejde() = runTest {
        val repo = InvitingRepository(listOf(person(1), person(2)))
        val viewModel = BotInviteViewModel(botId, repo)
        viewModel.state.first { !it.loading && it.contacts.size == 2 }

        viewModel.toggle(2)
        viewModel.toggle(1)
        var done = false
        viewModel.invite { done = true }
        advanceUntilIdle()

        assertTrue(done)
        assertEquals(listOf(botId to listOf(2L, 1L)), repo.invited)
    }

    @Test
    fun chybaServeruNechaVyberAUkazeHlasku() = runTest {
        val repo = InvitingRepository(listOf(person(1)), result = Result.failure(RuntimeException("INTERNAL")))
        val viewModel = BotInviteViewModel(botId, repo)
        viewModel.state.first { !it.loading && it.contacts.size == 1 }

        viewModel.toggle(1)
        var done = false
        viewModel.invite { done = true }
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(done)
        assertFalse(state.inviting)
        assertEquals(setOf(1L), state.selected)
        assertEquals(UiText(Res.string.bot_invite_failed), state.error)
    }
}
