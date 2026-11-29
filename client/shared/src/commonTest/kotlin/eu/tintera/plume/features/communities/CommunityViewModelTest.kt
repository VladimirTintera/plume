package eu.tintera.plume.features.communities

import kotlinx.coroutines.launch
import eu.tintera.plume.resources.community_ban_done
import eu.tintera.plume.resources.community_chat_added
import eu.tintera.plume.resources.community_chat_requested
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.telegram.CommunityMemberChats
import eu.tintera.plume.core.telegram.CommunityAddChat
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.CommunityChatItem
import eu.tintera.plume.core.telegram.CommunityChatRequest
import eu.tintera.plume.core.telegram.CommunityDetails
import eu.tintera.plume.core.telegram.CommunityInfo
import eu.tintera.plume.core.telegram.CommunityRole
import eu.tintera.plume.core.telegram.FakeCommunityRepository
import eu.tintera.plume.features.profile.ProfileCommunityViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModelTest {

    // `viewModelScope` běží na `Main`; bez testovacího by na iOS test visel (CLAUDE.md, Gotchas).
    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val info = CommunityInfo(
        id = COMMUNITY,
        name = "Plume test komunita",
        photoFileId = null,
        role = CommunityRole.Creator,
        canChangeInfo = true,
        canEditChats = true,
    )

    private fun chat(id: Long, title: String = "Chat $id") = CommunityChatItem(id, title, photoFileId = null, kind = ChatKind.Group)

    @Test
    fun poOtevreniNacteKomunituIPlneUdaje() = runTest {
        val repository = FakeCommunityRepository(
            communities = listOf(info),
            details = Result.success(CommunityDetails(listOf(chat(1)), administratorCount = 1, addChatRequestCount = 2, muted = true)),
        )
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("Plume test komunita", state.info?.name)
        assertEquals(listOf(1L), state.details?.chats?.map { it.chatId })
        assertEquals(2, state.details?.addChatRequestCount)
        assertTrue(state.details?.muted == true)
    }

    @Test
    fun selhaniPrvnihoNacteniUkazeChybuCeleObrazovky() = runTest {
        val repository = FakeCommunityRepository(communities = listOf(info), details = Result.failure(IllegalStateException("x")))
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadFailed)
    }

    /** Do výběru nepatří chaty, které už v komunitě jsou. */
    @Test
    fun vyberChatuVynechaChatyKomunity() = runTest {
        val repository = FakeCommunityRepository(
            communities = listOf(info),
            details = Result.success(CommunityDetails(listOf(chat(1)), 1, 0, muted = false)),
            suitable = Result.success(listOf(chat(1), chat(2))),
        )
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        viewModel.loadSuitable()
        advanceUntilIdle()

        assertEquals(listOf(2L), viewModel.state.value.suitable?.map { it.chatId })
    }

    @Test
    fun vyrizenaZadostZmiziHnedAOdeJdeNaServer() = runTest {
        val repository = FakeCommunityRepository(
            communities = listOf(info),
            requests = Result.success(listOf(CommunityChatRequest(chat(5), senderName = "Jana", date = 1))),
        )
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()
        viewModel.loadRequests()
        advanceUntilIdle()

        viewModel.processRequest(chatId = 5, approve = true)

        assertEquals(emptyList(), viewModel.state.value.requests)
        advanceUntilIdle()
        assertTrue("process $COMMUNITY 5 true" in repository.calls)
    }

    @Test
    fun prejmenovaniOrizneMezeryAStejnyNazevNeposila() = runTest {
        val repository = FakeCommunityRepository(communities = listOf(info))
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        viewModel.rename("  Plume test komunita  ")
        viewModel.rename("  Nový název ")
        advanceUntilIdle()

        assertEquals(listOf("rename $COMMUNITY Nový název"), repository.calls.filter { it.startsWith("rename") })
    }

    @Test
    fun smazaniZavreObrazovku() = runTest {
        val repository = FakeCommunityRepository(communities = listOf(info))
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        viewModel.delete()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.deleted)
    }

    /** „Založit komunitu" jen u chatu, který server vrátil mezi vhodnými. */
    @Test
    fun zalozeniSeNabidneJenVhodnemuChatu() = runTest {
        val repository = FakeCommunityRepository(suitable = Result.success(listOf(chat(7))))
        val vhodny = ProfileCommunityViewModel(chatId = 7, repository = repository)
        val jiny = ProfileCommunityViewModel(chatId = 8, repository = repository)

        vhodny.bind(communityId = null, ownedOutsideCommunity = true)
        jiny.bind(communityId = null, ownedOutsideCommunity = true)
        advanceUntilIdle()

        assertTrue(vhodny.state.value.canCreate)
        assertFalse(jiny.state.value.canCreate)
    }

    @Test
    fun zalozenaKomunitaSeOtevre() = runTest {
        val repository = FakeCommunityRepository(suitable = Result.success(listOf(chat(7))), createResult = Result.success(42L))
        val viewModel = ProfileCommunityViewModel(chatId = 7, repository = repository)
        viewModel.bind(communityId = null, ownedOutsideCommunity = true)
        advanceUntilIdle()

        viewModel.create("Komunita")
        advanceUntilIdle()

        assertEquals(42L, viewModel.state.value.open)
        assertFalse(viewModel.state.value.canCreate)
        viewModel.consumeOpen()
        assertNull(viewModel.state.value.open)
    }

    /** Člen bez práva chaty měnit chat jen navrhne — hláška to řekne a skrytý chat neposílá. */
    @Test
    fun navrhChatuOdClenaOhlasiZadost() = runTest {
        val repository = FakeCommunityRepository(
            communities = listOf(info.copy(role = CommunityRole.Member, canChangeInfo = false, canEditChats = false)),
        )
        repository.addResult = Result.success(CommunityAddChat.Requested)
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        viewModel.addChat(5)
        advanceUntilIdle()

        assertTrue("add $COMMUNITY 5 false" in repository.calls)
        assertEquals(UiText(Res.string.community_chat_requested), viewModel.state.value.notice)
    }

    @Test
    fun spravcePridaSkrytyChatAPovoliClenumPridavat() = runTest {
        val repository = FakeCommunityRepository(communities = listOf(info.copy(canBanMembers = true)))
        val viewModel = CommunityViewModel(COMMUNITY, repository)
        advanceUntilIdle()

        viewModel.addChat(5, hidden = true)
        viewModel.setMembersCanEditChats(true)
        advanceUntilIdle()

        assertTrue("add $COMMUNITY 5 true" in repository.calls)
        assertTrue("members edit $COMMUNITY true" in repository.calls)
        assertEquals(UiText(Res.string.community_chat_added), viewModel.state.value.notice)
    }

    /** Vyloučení se potvrdí až s chaty, které člen vlastní — ty z komunity zmizí. */
    @Test
    fun vylouceniZKomunityUkazeVlastneneChaty() = runTest {
        val repository = FakeCommunityRepository(communities = listOf(info.copy(canBanMembers = true)))
        repository.memberChatsResult = Result.success(CommunityMemberChats(owned = listOf(chat(9, "Jeho skupina")), joined = listOf(chat(1))))
        val viewModel = ProfileCommunityViewModel(chatId = 1, repository = repository)
        backgroundScope.launch { viewModel.community.collect {} }
        viewModel.bind(communityId = COMMUNITY, ownedOutsideCommunity = false)
        advanceUntilIdle()

        viewModel.askBan(userId = 77, name = "Jana")
        advanceUntilIdle()
        assertEquals(listOf("Jeho skupina"), viewModel.state.value.ban?.ownedChats)

        viewModel.confirmBan()
        advanceUntilIdle()
        assertTrue("ban $COMMUNITY 77 true" in repository.calls)
        assertNull(viewModel.state.value.ban)
        assertEquals(UiText(Res.string.community_ban_done, "Jana"), viewModel.state.value.notice)
    }

    private companion object {
        const val COMMUNITY = 1093171477912L
    }
}
